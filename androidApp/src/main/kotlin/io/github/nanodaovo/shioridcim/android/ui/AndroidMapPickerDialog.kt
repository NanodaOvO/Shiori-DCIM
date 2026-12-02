package io.github.nanodaovo.shioridcim.android.ui

import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.nanodaovo.shioridcim.core.domain.GeoLocation
import io.github.nanodaovo.shioridcim.core.engine.geo.GeoCoordinateUtils

/**
 * ============================================================================
 * Android 端内嵌高德 / Google Maps / Google Satellite 双源地图选点弹窗
 *
 * 与桌面端 `LocalMapPickerServer` 遵循完全一致的坐标系铁律：
 * - 在高德地图上选点（GCJ-02 火星坐标）-> 自动通过 `:shared` `GeoCoordinateUtils.gcj02ToWgs84` 反算回标准 WGS-84；
 * - 在 Google Maps / Google Satellite / OpenStreetMap 选点 -> 原样保留国际标准 WGS-84！
 * ============================================================================
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AndroidMapPickerDialog(
    initialLocation: GeoLocation?,
    onDismiss: () -> Unit,
    onLocationPicked: (wgs84: GeoLocation, providerName: String) -> Unit,
) {
    val a = LocalAndroidStrings.current
    val initLat = initialLocation?.latitude ?: 31.2304
    val initLng = initialLocation?.longitude ?: 121.4737
    val htmlContent = remember(initLat, initLng, a.language) { buildAndroidMapHtml(initLat, initLng, a) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(AndroidUiIcons.Close, contentDescription = a.mapCloseDesc)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(a.mapDialogTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = a.mapDialogSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                AndroidView(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            webViewClient = WebViewClient()
                            webChromeClient = WebChromeClient()
                            addJavascriptInterface(
                                object {
                                    @JavascriptInterface
                                    fun onPick(lat: Double, lng: Double, coordType: String, provider: String) {
                                        val wgs = if (coordType.equals("GCJ02", ignoreCase = true)) {
                                            GeoCoordinateUtils.gcj02ToWgs84(lat, lng)
                                        } else {
                                            GeoLocation(lat, lng)
                                        }
                                        post {
                                            if (wgs.isValid()) {
                                                onLocationPicked(wgs, provider)
                                            }
                                        }
                                    }
                                },
                                "MtfAndroidBridge",
                            )
                            loadDataWithBaseURL("https://localhost/", htmlContent, "text/html", "UTF-8", null)
                        }
                    },
                )
            }
        }
    }
}

private fun buildAndroidMapHtml(initLat: Double, initLng: Double, a: AndroidStrings): String {
    val gaodeLabel = a.mapGaodeLabel.replace("'", "\\'")
    val tapPrompt = a.mapTapPrompt
    val confirmBtn = a.mapConfirmBtn
    val hintGcj = a.mapHintGcj02.replace("'", "\\'")
    val hintWgs = a.mapHintWgs84.replace("'", "\\'")
    return """
<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="UTF-8" />
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
<link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css" />
<script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
<style>
  html, body, #map { margin: 0; padding: 0; width: 100%; height: 100%; font-family: system-ui, sans-serif; }
  .toolbar {
    position: fixed; top: 10px; left: 10px; right: 10px; z-index: 1000;
    display: flex; flex-wrap: wrap; gap: 6px; justify-content: center;
    background: rgba(20, 24, 32, 0.88); padding: 8px; border-radius: 14px;
    backdrop-filter: blur(8px);
  }
  .btn {
    border: 1px solid rgba(255,255,255,0.22); background: rgba(255,255,255,0.1);
    color: #fff; padding: 6px 10px; border-radius: 999px; font-size: 12px; cursor: pointer;
  }
  .btn.active { background: #1867C0; border-color: #1867C0; font-weight: 600; }
  .confirm-bar {
    position: fixed; bottom: 16px; left: 14px; right: 14px; z-index: 1000;
    display: flex; align-items: center; justify-content: space-between; gap: 10px;
    background: rgba(20, 24, 32, 0.92); color: #fff; padding: 12px 14px; border-radius: 16px;
    box-shadow: 0 6px 20px rgba(0,0,0,0.35);
  }
  .coord-text { font-size: 12px; line-height: 1.4; }
  .confirm-btn {
    border: none; background: #1867C0; color: #fff; padding: 10px 16px;
    border-radius: 12px; font-size: 13px; font-weight: 600; white-space: nowrap;
  }
</style>
</head>
<body>
<div class="toolbar">
  <button id="b-gaode" class="btn active" onclick="switchLayer('gaode')">$gaodeLabel</button>
  <button id="b-gmap" class="btn" onclick="switchLayer('gmap')">Google Maps</button>
  <button id="b-gsat" class="btn" onclick="switchLayer('gsat')">Google Satellite</button>
  <button id="b-osm" class="btn" onclick="switchLayer('osm')">OpenStreetMap</button>
</div>
<div id="map"></div>
<div class="confirm-bar">
  <div class="coord-text" id="coordBox">$tapPrompt</div>
  <button class="confirm-btn" onclick="confirmPick()">$confirmBtn</button>
</div>
<script>
  const layers = {
    gaode: {
      name: '$gaodeLabel', coordType: 'GCJ02',
      layer: L.tileLayer('https://webrd0{s}.is.autonavi.com/appmaptile?lang=zh_cn&size=1&scale=1&style=8&x={x}&y={y}&z={z}', { subdomains: ['1','2','3','4'], maxZoom: 18 })
    },
    gmap: {
      name: 'Google Maps', coordType: 'WGS84',
      layer: L.tileLayer('https://mt{s}.google.com/vt/lyrs=m&x={x}&y={y}&z={z}', { subdomains: ['0','1','2','3'], maxZoom: 20 })
    },
    gsat: {
      name: 'Google Satellite', coordType: 'WGS84',
      layer: L.tileLayer('https://mt{s}.google.com/vt/lyrs=y&x={x}&y={y}&z={z}', { subdomains: ['0','1','2','3'], maxZoom: 20 })
    },
    osm: {
      name: 'OpenStreetMap', coordType: 'WGS84',
      layer: L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', { maxZoom: 19 })
    }
  };

  let activeKey = 'gaode';
  let pickedLat = $initLat;
  let pickedLng = $initLng;

  const map = L.map('map', { zoomControl: false }).setView([pickedLat, pickedLng], 12);
  layers.gaode.layer.addTo(map);
  let marker = L.marker([pickedLat, pickedLng]).addTo(map);

  function updateBox() {
    const info = layers[activeKey];
    const hint = info.coordType === 'GCJ02' ? '$hintGcj' : '$hintWgs';
    document.getElementById('coordBox').innerText =
      info.name + ' · ' + pickedLat.toFixed(5) + ', ' + pickedLng.toFixed(5) + '\n' + hint;
  }
  updateBox();

  map.on('click', function(e) {
    pickedLat = e.latlng.lat;
    pickedLng = e.latlng.lng;
    marker.setLatLng([pickedLat, pickedLng]);
    updateBox();
  });

  function switchLayer(key) {
    if (key === activeKey) return;
    map.removeLayer(layers[activeKey].layer);
    activeKey = key;
    layers[activeKey].layer.addTo(map);
    document.querySelectorAll('.btn').forEach(b => b.classList.remove('active'));
    document.getElementById('b-' + key).classList.add('active');
    updateBox();
  }

  function confirmPick() {
    const info = layers[activeKey];
    if (window.MtfAndroidBridge) {
      window.MtfAndroidBridge.onPick(pickedLat, pickedLng, info.coordType, info.name);
    }
  }
</script>
</body>
</html>
    """.trimIndent()
}
