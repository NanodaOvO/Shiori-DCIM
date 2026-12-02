package io.github.nanodaovo.shioridcim.core.engine.geo

import io.github.nanodaovo.shioridcim.core.domain.GeoLocation
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * ============================================================================
 * 地理位置工具：ISO-6709 视频坐标解析/生成 + 中国火星坐标系（GCJ-02 <-> WGS-84）互转
 *
 * 【重要避坑原则】
 * 1. iPhone 拍摄的照片/视频里原始存的就是国际标准 WGS-84 坐标；
 *    小米相册在地图上展示时会自动做国内纠偏。
 *    所以迁移 iOS 原始素材时【严禁】把 WGS-84 转成 GCJ-02，直接原样搬运即可！
 * 2. 只有当用户在 Windows 端高德/腾讯地图上手动点选地点给老视频打标时，
 *    才需要调用 `gcj02ToWgs84()` 把地图返回的火星坐标反算回 WGS-84 后再写入文件！
 * ============================================================================
 */
object GeoCoordinateUtils {

    // 匹配标准 ISO-6709 坐标串，例如："+31.7126+119.8226+002.808/" 或 "+31.7126+119.8226/"
    private val ISO6709_REGEX = Regex("""([+\-]\d{1,2}(?:\.\d+)?)([+\-]\d{1,3}(?:\.\d+)?)([+\-]\d+(?:\.\d+)?)?/?""")

    /**
     * 解析 iPhone / Android 视频中的 ISO-6709 坐标字符串为 [GeoLocation]
     */
    fun parseIso6709(raw: String?): GeoLocation? {
        if (raw.isNullOrBlank()) return null
        val m = ISO6709_REGEX.find(raw.trim()) ?: return null
        val lat = m.groupValues[1].toDoubleOrNull() ?: return null
        val lng = m.groupValues[2].toDoubleOrNull() ?: return null
        val alt = m.groupValues[3].takeIf { it.isNotEmpty() }?.toDoubleOrNull()
        val loc = GeoLocation(lat, lng, alt)
        return if (loc.isValid()) loc else null
    }

    /**
     * 将 [GeoLocation] 格式化为 Android/小米相册 `udta/©xyz` 严格认可的 ISO-6709 格式：
     * - 必须显式带 `+` 或 `-` 号；
     * - 末尾必须带 `/` 结束符；
     * 示例："+31.7126+119.8226/" 或 "+31.7126+119.8226+002.808/"
     */
    fun formatIso6709(location: GeoLocation): String {
        val latStr = formatSignedDecimal(location.latitude, intDigits = 2, fracDigits = 4)
        val lngStr = formatSignedDecimal(location.longitude, intDigits = 3, fracDigits = 4)
        val altStr = location.altitude?.let { formatSignedDecimal(it, intDigits = 1, fracDigits = 3) } ?: ""
        return "$latStr$lngStr$altStr/"
    }

    /**
     * 将国际标准 WGS-84 转换为中国火星坐标 GCJ-02（供国内地图底图展示标点）
     */
    fun wgs84ToGcj02(wgsLat: Double, wgsLng: Double): GeoLocation {
        if (isOutOfChina(wgsLat, wgsLng)) return GeoLocation(wgsLat, wgsLng)
        val (dLat, dLng) = computeOffset(wgsLat, wgsLng)
        return GeoLocation(wgsLat + dLat, wgsLng + dLng)
    }

    /**
     * 将高德/腾讯地图选点得到的火星坐标 GCJ-02 反算回国际标准 WGS-84（用于写入照片/视频）
     * 采用迭代逼近法，精度可达厘米级（误差 < 1e-7 度）
     */
    fun gcj02ToWgs84(gcjLat: Double, gcjLng: Double): GeoLocation {
        if (isOutOfChina(gcjLat, gcjLng)) return GeoLocation(gcjLat, gcjLng)
        var wgsLat = gcjLat
        var wgsLng = gcjLng
        // 迭代 5 次即可收敛到 1e-8 度以内（约 1 毫米）
        repeat(5) {
            val projected = wgs84ToGcj02(wgsLat, wgsLng)
            val errLat = projected.latitude - gcjLat
            val errLng = projected.longitude - gcjLng
            wgsLat -= errLat
            wgsLng -= errLng
            if (abs(errLat) < 1e-8 && abs(errLng) < 1e-8) return GeoLocation(wgsLat, wgsLng)
        }
        return GeoLocation(wgsLat, wgsLng)
    }

    // ==================== 内部数学辅助函数 ====================

    private const val EARTH_AXIS_A = 6378245.0
    private const val EARTH_EE = 0.00669342162296594323

    private fun isOutOfChina(lat: Double, lng: Double): Boolean {
        return lng < 72.004 || lng > 137.8347 || lat < 0.8293 || lat > 55.8271
    }

    private fun computeOffset(lat: Double, lng: Double): Pair<Double, Double> {
        var dLat = transformLat(lng - 105.0, lat - 35.0)
        var dLng = transformLng(lng - 105.0, lat - 35.0)
        val radLat = lat / 180.0 * PI
        var magic = sin(radLat)
        magic = 1 - EARTH_EE * magic * magic
        val sqrtMagic = sqrt(magic)
        dLat = (dLat * 180.0) / ((EARTH_AXIS_A * (1 - EARTH_EE)) / (magic * sqrtMagic) * PI)
        dLng = (dLng * 180.0) / (EARTH_AXIS_A / sqrtMagic * cos(radLat) * PI)
        return dLat to dLng
    }

    private fun transformLat(x: Double, y: Double): Double {
        var ret = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y + 0.2 * sqrt(abs(x))
        ret += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
        ret += (20.0 * sin(y * PI) + 40.0 * sin(y / 3.0 * PI)) * 2.0 / 3.0
        ret += (160.0 * sin(y / 12.0 * PI) + 320.0 * sin(y * PI / 30.0)) * 2.0 / 3.0
        return ret
    }

    private fun transformLng(x: Double, y: Double): Double {
        var ret = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y + 0.1 * sqrt(abs(x))
        ret += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
        ret += (20.0 * sin(x * PI) + 40.0 * sin(x / 3.0 * PI)) * 2.0 / 3.0
        ret += (150.0 * sin(x / 12.0 * PI) + 300.0 * sin(x / 30.0 * PI)) * 2.0 / 3.0
        return ret
    }

    /** 纯 Kotlin 格式化带正负号的定点数（跨平台兼容，不依赖 String.format） */
    private fun formatSignedDecimal(value: Double, intDigits: Int, fracDigits: Int): String {
        val sign = if (value >= 0.0) "+" else "-"
        val scale = 10.0.pow(fracDigits)
        val scaled = kotlin.math.round(abs(value) * scale).toLong()
        val intPart = scaled / scale.toLong()
        val fracPart = scaled % scale.toLong()
        val intStr = intPart.toString().padStart(intDigits, '0')
        val fracStr = fracPart.toString().padStart(fracDigits, '0')
        return "$sign$intStr.$fracStr"
    }
}
