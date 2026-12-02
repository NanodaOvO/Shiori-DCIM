package io.github.nanodaovo.shioridcim.desktop.engine

import io.github.nanodaovo.shioridcim.core.domain.GeoLocation
import io.github.nanodaovo.shioridcim.core.engine.geo.GeoCoordinateUtils
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.awt.Desktop
import java.net.InetSocketAddress
import java.net.URI
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors

/**
 * ============================================================================
 * 本地双源交互式地图选点服务（高德地图 + Google Maps + OpenStreetMap）
 *
 * 【为什么这样设计？】
 * 1. 零第三方依赖、零收费 API Key：使用 JDK 17 内置的 `HttpServer` 在本地环回地址 `127.0.0.1`
 *    随机空闲端口起一个轻量网页，点击按钮自动在默认浏览器打开 Leaflet 地图页面。
 * 2. 坐标系绝对精准：
 *    - 在「高德地图」上选点 -> 页面标记 `coordType = "GCJ02"` -> 本服务收到后自动调用
 *      `GeoCoordinateUtils.gcj02ToWgs84()` 反算成国际标准 **WGS-84** 再回填给桌面软件！
 *    - 在「Google Maps / Google Satellite」或「OpenStreetMap」上选点 -> 本身就是标准 **WGS-84** -> 直接原样回填！
 * 3. 用户在浏览器点“确认选用此地点”后，桌面端输入框会**秒级自动同步更新**，无需手动抄写经纬度！
 * ============================================================================
 */
class LocalMapPickerServer(
    /** 当用户在浏览器地图上点击“确认选用”时触发，回调参数一定是已转换好的标准 WGS-84 坐标与地图源名称 */
    private val onLocationPicked: (wgs84: GeoLocation, providerName: String) -> Unit,
) {

    @Serializable
    private data class PickPayload(
        val lat: Double,
        val lng: Double,
        val coordType: String = "WGS84",
        val provider: String = "地图选点",
    )

    private val json = Json { ignoreUnknownKeys = true }
    private var server: HttpServer? = null

    /** 当前监听的本地端口号（未启动时为 -1） */
    val port: Int
        get() = server?.address?.port ?: -1

    /** 启动本地环回 HTTP 地图服务（幂等，重复调用不会重复绑定） */
    @Synchronized
    fun ensureStarted(): Int {
        server?.let { return it.address.port }
        val http = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        http.createContext("/") { exchange -> handleMapHtml(exchange) }
        http.createContext("/api/pick") { exchange -> handlePickApi(exchange) }
        http.executor = Executors.newCachedThreadPool()
        http.start()
        server = http
        return http.address.port
    }

    /**
     * 启动服务并用系统默认浏览器打开双源地图选点页，可传入当前初始经纬度（WGS-84）定位
     */
    fun openInBrowser(initialWgs84: GeoLocation? = null): String {
        val p = ensureStarted()
        val query = if (initialWgs84 != null && initialWgs84.isValid()) {
            "?lat=${initialWgs84.latitude}&lng=${initialWgs84.longitude}"
        } else {
            ""
        }
        val url = "http://127.0.0.1:$p/$query"
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            Desktop.getDesktop().browse(URI(url))
        }
        return url
    }

    /** 关闭窗口时释放端口 */
    @Synchronized
    fun stop() {
        server?.stop(0)
        server = null
    }

    // ==================== HTTP 路由处理 ====================

    private fun handleMapHtml(exchange: HttpExchange) {
        val bytes = MAP_PICKER_HTML.toByteArray(StandardCharsets.UTF_8)
        exchange.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
        exchange.sendResponseHeaders(200, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    private fun handlePickApi(exchange: HttpExchange) {
        if (!exchange.requestMethod.equals("POST", ignoreCase = true)) {
            sendJson(exchange, 405, """{"ok":false,"message":"仅支持 POST"}""")
            return
        }
        val body = exchange.requestBody.bufferedReader(StandardCharsets.UTF_8).readText()
        val payload = runCatching { json.decodeFromString<PickPayload>(body) }.getOrNull()
        if (payload == null) {
            sendJson(exchange, 400, """{"ok":false,"message":"坐标参数格式无效"}""")
            return
        }

        // 核心坐标换算：高德选点为火星坐标 GCJ-02 -> 必须反算回国际标准 WGS-84；Google/OSM 直接保留 WGS-84
        val wgs84 = if (payload.coordType.equals("GCJ02", ignoreCase = true)) {
            GeoCoordinateUtils.gcj02ToWgs84(payload.lat, payload.lng)
        } else {
            GeoLocation(payload.lat, payload.lng)
        }

        if (!wgs84.isValid()) {
            sendJson(exchange, 400, """{"ok":false,"message":"经纬度超出合法地球范围"}""")
            return
        }

        onLocationPicked(wgs84, payload.provider)

        val respJson = """{"ok":true,"wgsLat":${"%.6f".format(wgs84.latitude)},"wgsLng":${"%.6f".format(wgs84.longitude)}}"""
        sendJson(exchange, 200, respJson)
    }

    private fun sendJson(exchange: HttpExchange, code: Int, jsonBody: String) {
        val bytes = jsonBody.toByteArray(StandardCharsets.UTF_8)
        exchange.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
        exchange.sendResponseHeaders(code, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    companion object {
        /**
         * 内置完整 Leaflet 双源交互式地图页（国内高德标准/卫星 + 国外 Google 标准/卫星 + OpenStreetMap 备用）
         */
        private val MAP_PICKER_HTML = """
<!DOCTYPE html>
<html lang="zh-CN">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>Shiori DCIM 拍摄地点地图选点（高德 / Google）</title>
  <link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css" />
  <style>
    * { box-sizing: border-box; }
    body, html { margin: 0; padding: 0; width: 100%; height: 100%; font-family: "Microsoft YaHei", system-ui, sans-serif; background: #f5f6fa; }
    #topbar {
      position: fixed; top: 12px; left: 12px; right: 12px; z-index: 1000;
      display: flex; flex-wrap: wrap; align-items: center; gap: 8px;
      background: rgba(255,255,255,0.96); backdrop-filter: blur(8px);
      padding: 10px 14px; border-radius: 12px; box-shadow: 0 4px 18px rgba(0,0,0,0.14);
    }
    .title { font-weight: 700; font-size: 15px; color: #1f2937; margin-right: 4px; }
    .btn {
      border: 1px solid #d1d5db; background: #fff; color: #374151;
      padding: 6px 12px; border-radius: 8px; cursor: pointer; font-size: 13px; transition: all 0.15s;
    }
    .btn:hover { border-color: #6366f1; background: #eef2ff; }
    .btn.active { border-color: #4f46e5; background: #4f46e5; color: #fff; font-weight: 600; }
    .btn.confirm { border-color: #059669; background: #059669; color: #fff; font-weight: 600; padding: 7px 16px; }
    .btn.confirm:hover { background: #047857; }
    .btn.confirm:disabled { opacity: 0.45; cursor: not-allowed; }
    #searchBox {
      border: 1px solid #d1d5db; border-radius: 8px; padding: 6px 10px; font-size: 13px; width: 185px; outline: none;
    }
    #searchBox:focus { border-color: #4f46e5; }
    #statusBar {
      position: fixed; bottom: 14px; left: 14px; right: 14px; z-index: 1000;
      display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: 10px;
      background: rgba(255,255,255,0.96); padding: 10px 16px; border-radius: 12px;
      box-shadow: 0 4px 18px rgba(0,0,0,0.14); font-size: 13px; color: #1f2937;
    }
    .coord-pill { background: #f3f4f6; padding: 4px 10px; border-radius: 6px; font-family: Consolas, monospace; }
    .toast-ok { color: #059669; font-weight: 700; }
    #map { width: 100%; height: 100%; }
  </style>
</head>
<body>
  <div id="topbar">
    <span class="title">📍 拍摄地点选点</span>
    <button class="btn active" id="btnGaode" onclick="switchProvider('gaode')">高德地图</button>
    <button class="btn" id="btnGaodeSat" onclick="switchProvider('gaode_sat')">高德卫星</button>
    <button class="btn" id="btnGoogle" onclick="switchProvider('google')">Google Maps</button>
    <button class="btn" id="btnGoogleSat" onclick="switchProvider('google_sat')">Google Satellite</button>
    <button class="btn" id="btnOsm" onclick="switchProvider('osm')">OpenStreetMap</button>
    <input id="searchBox" type="text" placeholder="搜地名/景点（回车定位）" onkeydown="if(event.key==='Enter') searchPlace()" />
    <button class="btn" onclick="searchPlace()">搜索定位</button>
    <button class="btn confirm" id="btnConfirm" disabled onclick="confirmPick()">✓ 确认选用此地点</button>
  </div>

  <div id="map"></div>

  <div id="statusBar">
    <div>
      <span>点击地图任意位置落针：</span>
      <span class="coord-pill" id="coordDisplay">尚未选点</span>
      <span id="coordModeHint" style="margin-left:8px; color:#6b7280;">当前底图：高德地图（GCJ-02，回传软件时自动转标准 WGS-84）</span>
    </div>
    <div id="resultMsg"></div>
  </div>

  <script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
  <script>
    // URL 参数可带入软件当前 WGS-84 初始坐标
    const params = new URLSearchParams(window.location.search);
    const initLat = parseFloat(params.get('lat')) || 31.2304;
    const initLng = parseFloat(params.get('lng')) || 121.4737;

    const map = L.map('map', { zoomControl: false }).setView([initLat, initLng], 12);
    L.control.zoom({ position: 'bottomright' }).addTo(map);

    // 5 套地图源定义（高德 + Google + OpenStreetMap）
    const providers = {
      gaode: {
        name: '高德地图',
        coordType: 'GCJ02',
        btnId: 'btnGaode',
        layers: [L.tileLayer('https://webrd0{s}.is.autonavi.com/appmaptile?lang=zh_cn&size=1&scale=1&style=8&x={x}&y={y}&z={z}', { subdomains: ['1','2','3','4'], maxZoom: 18 })]
      },
      gaode_sat: {
        name: '高德卫星',
        coordType: 'GCJ02',
        btnId: 'btnGaodeSat',
        layers: [
          L.tileLayer('https://webst0{s}.is.autonavi.com/appmaptile?style=6&x={x}&y={y}&z={z}', { subdomains: ['1','2','3','4'], maxZoom: 18 }),
          L.tileLayer('https://webst0{s}.is.autonavi.com/appmaptile?style=8&x={x}&y={y}&z={z}', { subdomains: ['1','2','3','4'], maxZoom: 18 })
        ]
      },
      google: {
        name: 'Google Maps',
        coordType: 'WGS84',
        btnId: 'btnGoogle',
        layers: [L.tileLayer('https://mt{s}.google.com/vt/lyrs=m&hl=zh-CN&x={x}&y={y}&z={z}', { subdomains: ['0','1','2','3'], maxZoom: 20 })]
      },
      google_sat: {
        name: 'Google Satellite',
        coordType: 'WGS84',
        btnId: 'btnGoogleSat',
        layers: [L.tileLayer('https://mt{s}.google.com/vt/lyrs=y&hl=zh-CN&x={x}&y={y}&z={z}', { subdomains: ['0','1','2','3'], maxZoom: 20 })]
      },
      osm: {
        name: 'OpenStreetMap',
        coordType: 'WGS84',
        btnId: 'btnOsm',
        layers: [L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', { maxZoom: 19 })]
      }
    };

    let currentKey = 'gaode';
    let activeLayers = [];
    let marker = null;
    let pickedLatLng = null;

    function switchProvider(key) {
      activeLayers.forEach(l => map.removeLayer(l));
      currentKey = key;
      const p = providers[key];
      activeLayers = p.layers;
      activeLayers.forEach(l => l.addTo(map));

      Object.values(providers).forEach(item => document.getElementById(item.btnId).classList.remove('active'));
      document.getElementById(p.btnId).classList.add('active');

      const hint = p.coordType === 'GCJ02'
        ? '当前底图：' + p.name + '（GCJ-02，确认后自动反算为国际标准 WGS-84）'
        : '当前底图：' + p.name + '（国际标准 WGS-84，直接精准写入）';
      document.getElementById('coordModeHint').innerText = hint;
    }

    switchProvider('gaode');

    // 点击地图任意位置放置/移动选点图钉
    map.on('click', function(e) {
      pickedLatLng = e.latlng;
      if (!marker) {
        marker = L.marker(pickedLatLng, { draggable: true }).addTo(map);
        marker.on('dragend', function() {
          pickedLatLng = marker.getLatLng();
          updateCoordText();
        });
      } else {
        marker.setLatLng(pickedLatLng);
      }
      updateCoordText();
      document.getElementById('btnConfirm').disabled = false;
      document.getElementById('resultMsg').innerHTML = '';
    });

    function updateCoordText() {
      if (!pickedLatLng) return;
      document.getElementById('coordDisplay').innerText =
        pickedLatLng.lat.toFixed(6) + ', ' + pickedLatLng.lng.toFixed(6);
    }

    async function searchPlace() {
      const q = document.getElementById('searchBox').value.trim();
      if (!q) return;
      document.getElementById('resultMsg').innerText = '正在搜索「' + q + '」...';
      try {
        const resp = await fetch('https://nominatim.openstreetmap.org/search?format=json&limit=1&q=' + encodeURIComponent(q));
        const list = await resp.json();
        if (list && list.length > 0) {
          const lat = parseFloat(list[0].lat);
          const lon = parseFloat(list[0].lon);
          map.setView([lat, lon], 14);
          document.getElementById('resultMsg').innerText = '已定位至：' + list[0].display_name.slice(0, 40) + '（请再点击地图精准落针）';
        } else {
          document.getElementById('resultMsg').innerText = '未搜到该地名，可尝试换个城市名或手动拖动地图定位。';
        }
      } catch (err) {
        document.getElementById('resultMsg').innerText = '地名搜索暂不可用（可手动拖动地图缩放选点）。';
      }
    }

    async function confirmPick() {
      if (!pickedLatLng) return;
      const p = providers[currentKey];
      try {
        const resp = await fetch('/api/pick', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            lat: pickedLatLng.lat,
            lng: pickedLatLng.lng,
            coordType: p.coordType,
            provider: p.name
          })
        });
        const data = await resp.json();
        if (data.ok) {
          document.getElementById('resultMsg').innerHTML =
            '<span class="toast-ok">✓ 已同步回桌面软件！WGS-84: ' + data.wgsLat + ', ' + data.wgsLng + '（可切回软件继续操作）</span>';
        } else {
          document.getElementById('resultMsg').innerText = '回传失败：' + data.message;
        }
      } catch (err) {
        document.getElementById('resultMsg').innerText = '无法连接桌面软件，请确认 Shiori DCIM 窗口未关闭。';
      }
    }
  </script>
</body>
</html>
""".trimIndent()
    }
}
