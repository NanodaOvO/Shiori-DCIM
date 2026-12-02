package io.github.nanodaovo.shioridcim.core

import io.github.nanodaovo.shioridcim.core.domain.GeoLocation
import io.github.nanodaovo.shioridcim.core.domain.LocalDateTimeParts
import io.github.nanodaovo.shioridcim.core.domain.MediaAnomaly
import io.github.nanodaovo.shioridcim.core.domain.MediaFileItem
import io.github.nanodaovo.shioridcim.core.domain.MediaKind
import io.github.nanodaovo.shioridcim.core.domain.TimeSource
import io.github.nanodaovo.shioridcim.core.engine.geo.GeoCoordinateUtils
import io.github.nanodaovo.shioridcim.core.engine.mp4.InMemoryByteStore
import io.github.nanodaovo.shioridcim.core.engine.mp4.Mp4BoxPatcher
import io.github.nanodaovo.shioridcim.core.engine.repair.BatchRepairPlanner
import io.github.nanodaovo.shioridcim.core.engine.repair.FilenameTimeParser
import io.github.nanodaovo.shioridcim.core.engine.repair.TimeSyncMode
import io.github.nanodaovo.shioridcim.core.engine.repair.TimestampResolver
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * ============================================================================
 * 共享核心引擎全量单元测试
 *
 * 运行命令：.\gradlew.bat :shared:jvmTest
 * 覆盖：日期 UTC 换算、文件名反推、BUG-001 5级时间兜底、批量计划/锚点插值、GPS 坐标互转、MP4 原位字节修补
 * ============================================================================
 */
class CoreEnginesTest {

    @Test
    fun testLocalDateTimeUtcRoundTrip() {
        // 用 M0 真实样本时间验证：北京时间 2026-10-22 14:11:45 (+08:00) == UTC 2026-10-22 06:11:45 == 1792649505
        val dt = LocalDateTimeParts(2026, 10, 22, 14, 11, 45)
        val utcSec = dt.toUtcEpochSeconds(tzOffsetMinutes = 8 * 60)
        assertEquals(1_792_649_505L, utcSec)

        // 换算成 MP4 1904 纪元秒数必须与真实 iPhone .MOV 中的 mvhd 完全一致！
        assertEquals(3_875_494_305L, utcSec + Mp4BoxPatcher.EPOCH_OFFSET_1904_TO_1970_SECONDS)

        // 反向还原回北京时间应零误差
        val restored = LocalDateTimeParts.fromUtcEpochSeconds(utcSec, tzOffsetMinutes = 8 * 60)
        assertEquals(dt, restored)
    }

    @Test
    fun testFilenameTimeParser_StandardDateTimeAndVariants() {
        // 1. 标准日期/时间格式（下划线、横杠、点号等全分隔符）
        val stdUnderscore = FilenameTimeParser.parse("2026_10_28_10_30_36_IMG_4449.MP4")
        assertNotNull(stdUnderscore)
        assertEquals("2026-10-28 10:30:36", stdUnderscore.localTime.toDisplayString())

        val stdDot = FilenameTimeParser.parse("2026.11.12_14.30.22.mov")
        assertNotNull(stdDot)
        assertEquals("2026-11-12 14:30:22", stdDot.localTime.toDisplayString())

        // 2. 标准纯日期格式兜底（无时分秒，前后带乱码文字/空格/点号，自动补 12:00:00）
        val dateDash = FilenameTimeParser.parse("2026-11-12")
        assertNotNull(dateDash)
        assertEquals("2026-11-12 12:00:00", dateDash.localTime.toDisplayString())
        assertTrue(dateDash.isDateOnly)

        val dateNoiseDot = FilenameTimeParser.parse("adawdadaw2026.11.12")
        assertNotNull(dateNoiseDot)
        assertEquals("2026-11-12 12:00:00", dateNoiseDot.localTime.toDisplayString())

        val dateNoiseSpace = FilenameTimeParser.parse("adawdadaw2026_11_12    dawdada.mp4")
        assertNotNull(dateNoiseSpace)
        assertEquals("2026-11-12 12:00:00", dateNoiseSpace.localTime.toDisplayString())

        // 3. 同秒连拍括号后缀 (1) 自动顺延 +1 秒
        val burst = FilenameTimeParser.parse("2024_05_01_14_30_22(1).jpg", offsetDuplicateSeconds = true)
        assertNotNull(burst)
        assertEquals("2024-05-01 14:30:23", burst.localTime.toDisplayString())
        assertEquals(1, burst.duplicateIndex)

        // 4. 微信 13 位 Unix 毫秒时间戳
        val wx = FilenameTimeParser.parse("mmexport1714545022000.jpg")
        assertNotNull(wx)
        assertEquals("2024-05-01 14:30:22", wx.localTime.toDisplayString())

        // 5. 用户自定义可视化模板
        val custom = FilenameTimeParser.parseWithCustomTemplate("Trip_2025-08-15_093000.mov", "yyyy-MM-dd_HHmmss")
        assertNotNull(custom)
        assertEquals("2025-08-15 09:30:00", custom.localTime.toDisplayString())

        // 6. 非法随机编号必须拦截返回 null（防误判！）
        assertNull(FilenameTimeParser.parse("IMG_99999999.jpg"))
        assertNull(FilenameTimeParser.parse("2024_02_30_12_00_00.mp4")) // 2 月没有 30 号
    }

    @Test
    fun testTimestampResolver_ReproducesAndFixesBug001() {
        // 复现 BUG-001 真实场景：网图实况 JPG 无 EXIF、MOV 无 Keys:CreationDate，但 MOV 有 mvhd UTC 04:00:55
        val mvhdUtc = LocalDateTimeParts(2026, 10, 24, 12, 0, 55).toUtcEpochSeconds(8 * 60)
        val resolved = TimestampResolver.resolve(
            TimestampResolver.TimeEvidence(
                fileName = "2026_10_24_12_00_55_IMG_4369.JPG",
                imageExifDateRaw = null,
                videoAppleCreationDateRaw = null,
                videoMvhdUtcEpochSeconds = mvhdUtc,
                sourceFileModifiedTimes = listOf(LocalDateTimeParts(2026, 10, 24, 12, 0, 55)),
            )
        )
        assertNotNull(resolved)
        assertEquals("2026-10-24 12:00:55", resolved.localTime.toDisplayString())
        assertEquals(TimeSource.VIDEO_MP4_MVHD, resolved.source)
        // 标记原图没有内嵌 EXIF，提醒后续转换器主动回填 EXIF！
        assertEquals(false, resolved.sourceHadEmbeddedCaptureTime)

        // 如果连 mvhd 也是 0（1904-01-01），自动降级到优先级 4：文件名反推
        val fallbackFilename = TimestampResolver.resolve(
            TimestampResolver.TimeEvidence(
                fileName = "2026_10_28_10_30_36_IMG_4449.MP4",
                imageExifDateRaw = "0000:00:00 00:00:00",
                videoMvhdUtcEpochSeconds = null,
            )
        )
        assertNotNull(fallbackFilename)
        assertEquals("2026-10-28 10:30:36", fallbackFilename.localTime.toDisplayString())
        assertEquals(TimeSource.FILENAME, fallbackFilename.source)
    }

    @Test
    fun testBatchRepairPlanner_AnchorInterpolationAndRangeAndAnomaly() {
        val shanghai = GeoLocation(31.2304, 121.4737)
        val items = listOf(
            MediaFileItem("p1", "IMG_4021.JPG", MediaKind.IMAGE, 1000, LocalDateTimeParts(2024, 5, 1, 14, 10, 0), location = shanghai),
            MediaFileItem("p2", "IMG_4022.MOV", MediaKind.VIDEO, 5000, embeddedCaptureTime = null, fileModifiedTime = LocalDateTimeParts(2026, 11, 29, 18, 0, 0)),
            MediaFileItem("p3", "IMG_4023.MOV", MediaKind.VIDEO, 5000, embeddedCaptureTime = null, fileModifiedTime = LocalDateTimeParts(2026, 11, 29, 18, 0, 0)),
            MediaFileItem("p4", "IMG_4024.JPG", MediaKind.IMAGE, 1000, LocalDateTimeParts(2024, 5, 1, 14, 25, 0)),
        )

        // 1. 测试异常体检：两个无内嵌时间的视频应被检出
        val checked = BatchRepairPlanner.detectAnomalies(items, sameMinuteClusterMinSize = 2)
        assertTrue(MediaAnomaly.MISSING_CAPTURE_TIME in checked[1].anomalies)
        assertTrue(MediaAnomaly.CLUSTERED_SAME_MINUTE in checked[1].anomalies)

        // 2. 测试锚点序号插值 + 自动继承前锚点照片 GPS
        val plan = BatchRepairPlanner.planByAnchorInterpolation(items, inheritAnchorLocation = true)
        assertEquals(false, plan[0].willModify)
        assertEquals("2024-05-01 14:15:00", plan[1].newTime?.toDisplayString())
        assertEquals(shanghai, plan[1].newLocation) // 自动继承了 IMG_4021 的上海 GPS！
        assertEquals("2024-05-01 14:20:00", plan[2].newTime?.toDisplayString())
        assertEquals(false, plan[3].willModify)

        // 3. 测试大致时间区间均匀分布（3 个视频均匀铺在 10:00 ~ 12:00）
        val rangePlan = BatchRepairPlanner.planByTimeRangeDistribution(
            items = items.take(3),
            startTime = LocalDateTimeParts(2024, 10, 1, 10, 0, 0),
            endTime = LocalDateTimeParts(2024, 10, 1, 12, 0, 0),
        )
        assertEquals("2024-10-01 10:00:00", rangePlan[0].newTime?.toDisplayString())
        assertEquals("2024-10-01 11:00:00", rangePlan[1].newTime?.toDisplayString())
        assertEquals("2024-10-01 12:00:00", rangePlan[2].newTime?.toDisplayString())
    }

    @Test
    fun testGeoCoordinateUtils_Iso6709AndGcj02RoundTrip() {
        val loc = GeoCoordinateUtils.parseIso6709("+31.7126+119.8226+002.808/")
        assertNotNull(loc)
        assertEquals(31.7126, loc.latitude, 1e-6)
        assertEquals(119.8226, loc.longitude, 1e-6)
        assertEquals(2.808, loc.altitude!!, 1e-6)

        val formatted = GeoCoordinateUtils.formatIso6709(loc)
        assertEquals("+31.7126+119.8226+2.808/", formatted)

        // 测试 WGS-84 -> GCJ-02 -> WGS-84 反算精度（误差应小于 1e-6 度，即 10 厘米以内）
        val gcj = GeoCoordinateUtils.wgs84ToGcj02(31.2304, 121.4737)
        val wgsRestored = GeoCoordinateUtils.gcj02ToWgs84(gcj.latitude, gcj.longitude)
        assertTrue(abs(wgsRestored.latitude - 31.2304) < 1e-6)
        assertTrue(abs(wgsRestored.longitude - 121.4737) < 1e-6)
    }

    @Test
    fun testMp4BoxPatcher_InPlaceOnSyntheticMp4() {
        // 构造一个迷你合法 MP4（ftyp + mdat + moov(mvhd v0 + trak(tkhd v0 + mdia(mdhd v1)))）
        val mvhd = buildFullBox("mvhd", version = 0, payloadAfterVersionFlags = ByteArray(20))
        val tkhd = buildFullBox("tkhd", version = 0, payloadAfterVersionFlags = ByteArray(20))
        val mdhd = buildFullBox("mdhd", version = 1, payloadAfterVersionFlags = ByteArray(24))
        val mdia = buildContainerBox("mdia", mdhd)
        val trak = buildContainerBox("trak", tkhd + mdia)
        val moov = buildContainerBox("moov", mvhd + trak)
        val ftyp = buildContainerBox("ftyp", ByteArray(8))
        val mdat = buildContainerBox("mdat", ByteArray(64))
        val fakeMp4 = ftyp + mdat + moov

        val originalSize = fakeMp4.size
        val store = InMemoryByteStore(fakeMp4)

        // 修改前 mvhd 为 0 -> inspect 应识别为有效 MP4 但无有效时间
        val before = Mp4BoxPatcher.inspect(store)
        assertTrue(before.isValidMp4)
        assertNull(before.mvhdCreationUtcEpochSeconds)
        assertEquals(3, before.patchableHeaderBoxCount)

        // 原位写入北京时间 2026-10-28 10:30:36 (+08:00)
        val targetUtc = LocalDateTimeParts(2026, 10, 28, 10, 30, 36).toUtcEpochSeconds(8 * 60)
        val patchRes = Mp4BoxPatcher.patchCreationTimeInPlace(store, targetUtc)
        assertTrue(patchRes.success)
        assertEquals(3, patchRes.patchedBoxes)
        // 严格保证零字节增减（不破坏 stco/co64！）
        assertEquals(originalSize, store.bytes.size)

        // 读回校验必须与写入值分秒不差
        val after = Mp4BoxPatcher.inspect(store)
        assertEquals(targetUtc, after.mvhdCreationUtcEpochSeconds)
        assertEquals(targetUtc, after.mvhdModificationUtcEpochSeconds)
    }

    @Test
    fun testM332Mp4BoxPatcherAppleCreationDateInPlaceAndIlstExtraction() {
        // 1. 验证纯 UTC GPSDateStamp / GPSTimeStamp 换算（含跨日回退）
        val seoul = LocalDateTimeParts(2026, 8, 26, 14, 48, 20)
        assertEquals("2026:08:26", seoul.toUtcGpsDateStamp(9 * 60))
        assertEquals("05:48:20", seoul.toUtcGpsTimeStamp(9 * 60))
        val earlyBeijing = LocalDateTimeParts(2026, 8, 26, 2, 10, 5)
        assertEquals("2026:08:25", earlyBeijing.toUtcGpsDateStamp(8 * 60))
        assertEquals("18:10:05", earlyBeijing.toUtcGpsTimeStamp(8 * 60))

        // 2. 构造同时带有定长苹果 Keys:CreationDate（24B +0900 & 25B +09:00）以及 udta/meta/ilst Encoder+Description 的迷你 MP4
        fun buildIlstTextAtom(fourCc: String, text: String): ByteArray {
            val utf8 = text.encodeToByteArray()
            val dataPayload = ByteArray(8 + utf8.size)
            dataPayload[3] = 1 // UTF-8 dataType
            utf8.copyInto(dataPayload, destinationOffset = 8)
            val dataBox = buildContainerBox("data", dataPayload)
            return buildContainerBox(fourCc, dataBox)
        }

        val mvhd = buildFullBox("mvhd", version = 0, payloadAfterVersionFlags = ByteArray(20))
        val metaPayload = ("com.apple.quicktime.creationdate\u0000" +
            "2026-08-26T14:48:20+0900\u0000" +
            "2026-08-26T14:48:20+09:00").encodeToByteArray()
        val appleMetaBox = buildContainerBox("meta", ByteArray(4) + metaPayload)

        val encoderAtom = buildIlstTextAtom("\u00A9too", "Lavf59.27.100")
        val descAtom = buildIlstTextAtom("\u00A9des", "Packed by Bilibili XCoder v2.0.2")
        val ilstBox = buildContainerBox("ilst", encoderAtom + descAtom)
        val udtaMetaBox = buildContainerBox("meta", ByteArray(4) + ilstBox)
        val udtaBox = buildContainerBox("udta", udtaMetaBox)

        val moov = buildContainerBox("moov", mvhd + appleMetaBox + udtaBox)
        val fakeMp4 = buildContainerBox("ftyp", ByteArray(8)) + buildContainerBox("mdat", ByteArray(32)) + moov
        val originalSize = fakeMp4.size
        val store = InMemoryByteStore(fakeMp4)

        val before = Mp4BoxPatcher.inspect(store)
        assertTrue(before.isValidMp4)
        assertEquals("2026-08-26T14:48:20+0900", before.appleCreationDateRaw)
        assertEquals("Lavf59.27.100", before.encoderRaw)
        assertEquals("Packed by Bilibili XCoder v2.0.2", before.descriptionRaw)

        // 3. 原位改写为北京时间 2026-12-01 20:30:45 (+08:00)：严格零字节增减并同步改写两处苹果带时区日期！
        val newLocal = LocalDateTimeParts(2026, 12, 1, 20, 30, 45)
        val newUtc = newLocal.toUtcEpochSeconds(8 * 60)
        val patchRes = Mp4BoxPatcher.patchCreationTimeInPlace(store, newUtc, tzOffsetMinutes = 8 * 60)
        assertTrue(patchRes.success, patchRes.message)
        assertEquals(1, patchRes.patchedBoxes)
        assertEquals(2, patchRes.patchedAppleDateTags)
        assertEquals(originalSize, store.bytes.size)

        val after = Mp4BoxPatcher.inspect(store)
        assertEquals(newUtc, after.mvhdCreationUtcEpochSeconds)
        assertEquals("2026-12-01T20:30:45+0800", after.appleCreationDateRaw)
        val rawLatin1 = CharArray(store.bytes.size) { i -> (store.bytes[i].toInt() and 0xFF).toChar() }.concatToString()
        assertTrue(rawLatin1.contains("2026-12-01T20:30:45+08:00"))
        assertEquals("Lavf59.27.100", after.encoderRaw)
        assertEquals("Packed by Bilibili XCoder v2.0.2", after.descriptionRaw)

        // 4. 【M3.3.3 BUG-007 验证】原位清零容器时间盒（回滚原本无内嵌拍摄时间的视频），严格零字节增减！
        val clearRes = Mp4BoxPatcher.clearCreationTimeInPlace(store)
        assertTrue(clearRes.success, clearRes.message)
        assertEquals(1, clearRes.patchedBoxes)
        assertEquals(originalSize, store.bytes.size)
        val cleared = Mp4BoxPatcher.inspect(store)
        assertNull(cleared.mvhdCreationUtcEpochSeconds)
        assertNull(cleared.mvhdModificationUtcEpochSeconds)
    }

    @Test
    fun testM34BatchRepairStrategy6TimeSyncAlignment() {
        val tCap = LocalDateTimeParts(2024, 10, 1, 14, 30, 0)
        val tMtime = LocalDateTimeParts(2026, 11, 20, 9, 0, 0)
        val items = listOf(
            // 0: 有内嵌拍摄时间，mtime 不同步（常见复制/网盘恢复后的照片）
            MediaFileItem("f1", "IMG_001.JPG", MediaKind.IMAGE, 1000, embeddedCaptureTime = tCap, fileModifiedTime = tMtime),
            // 1: 内嵌拍摄时间与 mtime 已完全一致
            MediaFileItem("f2", "IMG_002.JPG", MediaKind.IMAGE, 1000, embeddedCaptureTime = tCap, fileModifiedTime = tCap),
            // 2: 缺少内嵌拍摄时间，仅有 mtime（常见截图/微信下载/丢头视频）
            MediaFileItem("f3", "VID_003.MP4", MediaKind.VIDEO, 5000, embeddedCaptureTime = null, fileModifiedTime = tMtime),
        )

        // 1. 拍摄时间 -> 文件修改时间 (mtime)
        val capToMtime = BatchRepairPlanner.planByTimeSyncAlignment(items, TimeSyncMode.CAPTURE_TO_MTIME)
        assertEquals(true, capToMtime[0].willModify)
        assertEquals(tCap, capToMtime[0].newTime)
        assertEquals(TimeSource.TIME_SYNC, capToMtime[0].source)
        assertEquals(false, capToMtime[1].willModify) // 已一致跳过
        assertEquals(false, capToMtime[2].willModify) // 无拍摄时间跳过

        // 2. 文件修改时间 (mtime) -> 拍摄时间（默认仅补全缺失项，保护原图）
        val mtimeFillOnly = BatchRepairPlanner.planByTimeSyncAlignment(
            items = items,
            mode = TimeSyncMode.MTIME_TO_CAPTURE,
            onlyFillMissingCapture = true,
        )
        assertEquals(false, mtimeFillOnly[0].willModify) // 保护已有拍摄时间的原图
        assertEquals(false, mtimeFillOnly[1].willModify)
        assertEquals(true, mtimeFillOnly[2].willModify)  // 补全缺失项
        assertEquals(tMtime, mtimeFillOnly[2].newTime)
        assertEquals(TimeSource.TIME_SYNC, mtimeFillOnly[2].source)

        // 3. 文件修改时间 (mtime) -> 拍摄时间（允许覆写不一致项）
        val mtimeOverwrite = BatchRepairPlanner.planByTimeSyncAlignment(
            items = items,
            mode = TimeSyncMode.MTIME_TO_CAPTURE,
            onlyFillMissingCapture = false,
        )
        assertEquals(true, mtimeOverwrite[0].willModify) // 覆写不一致项
        assertEquals(tMtime, mtimeOverwrite[0].newTime)
        assertEquals(false, mtimeOverwrite[1].willModify) // 已一致跳过
        assertEquals(true, mtimeOverwrite[2].willModify) // 补全缺失项
        assertEquals(tMtime, mtimeOverwrite[2].newTime)
    }

    private fun buildContainerBox(type: String, content: ByteArray): ByteArray {
        val total = 8 + content.size
        val out = ByteArray(total)
        out[0] = ((total ushr 24) and 0xFF).toByte()
        out[1] = ((total ushr 16) and 0xFF).toByte()
        out[2] = ((total ushr 8) and 0xFF).toByte()
        out[3] = (total and 0xFF).toByte()
        for (i in 0..3) out[4 + i] = type[i].code.toByte()
        content.copyInto(out, destinationOffset = 8)
        return out
    }

    private fun buildFullBox(type: String, version: Int, payloadAfterVersionFlags: ByteArray): ByteArray {
        val body = ByteArray(4 + payloadAfterVersionFlags.size)
        body[0] = version.toByte()
        payloadAfterVersionFlags.copyInto(body, destinationOffset = 4)
        return buildContainerBox(type, body)
    }
}
