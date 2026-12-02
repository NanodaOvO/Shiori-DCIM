package io.github.nanodaovo.shioridcim.core.engine.mp4

import io.github.nanodaovo.shioridcim.core.domain.GeoLocation
import io.github.nanodaovo.shioridcim.core.domain.LocalDateTimeParts
import io.github.nanodaovo.shioridcim.core.engine.geo.GeoCoordinateUtils
import kotlin.math.abs

/**
 * ============================================================================
 * MP4 / MOV 极速原位字节修补引擎（In-Place Box Patcher）
 *
 * 【为什么自己写这个引擎？】
 * 如果用 FFmpeg 重新封装一个 4GB 的 4K 视频来改拍摄时间，要复制 4GB 数据，慢且费空间。
 * 而 MP4/MOV 是树状的 Box（Atom）结构，视频流正文在 `mdat` 盒子里，时间信息在 `moov` 盒子里：
 *   - 遍历顶层盒子时直接跳过整个 `mdat`（哪怕 10GB 也只用 0.01 毫秒）；
 *   - 进入 `moov` -> 定位 `mvhd` / `trak->tkhd` / `mdia->mdhd` 里的固定长度时间戳字段；
 *   - 直接原地覆写那 4~8 个字节！
 *
 * 【绝对安全承诺】
 * 本引擎【严格不改变任何 Box 长度和文件总大小】，因此绝对不会破坏 `stco` / `co64` 视频帧偏移表！
 * （注：如果视频原本压根没有 GPS 块需要“新增字节”，则交由 Windows ExifTool 或 Android MediaMuxer 处理）
 * ============================================================================
 */

/**
 * 随机读写抽象接口：
 * - 在 Windows / Android 真实运行时，由 `java.io.RandomAccessFile` 实现（零内存拷贝，10ms 改 10GB 视频）；
 * - 在单元测试中，可由纯内存 `ByteArray` 实现，毫秒级跑完测试！
 */
interface RandomAccessByteStore {
    /** 文件总字节数 */
    val length: Long

    /** 从指定字节偏移量读取最多 len 个字节到 buffer 中，返回实际读取字节数 */
    fun readAt(offset: Long, buffer: ByteArray, dstOffset: Int = 0, len: Int = buffer.size): Int

    /** 向指定字节偏移量原地覆写字节数组（不改变文件长度） */
    fun writeAt(offset: Long, data: ByteArray)
}

/**
 * 内存字节数组版实现（专用于跨平台单元测试与小文件处理）
 */
class InMemoryByteStore(val bytes: ByteArray) : RandomAccessByteStore {
    override val length: Long get() = bytes.size.toLong()

    override fun readAt(offset: Long, buffer: ByteArray, dstOffset: Int, len: Int): Int {
        if (offset < 0 || offset >= bytes.size) return 0
        val count = minOf(len, (bytes.size - offset).toInt())
        bytes.copyInto(buffer, destinationOffset = dstOffset, startIndex = offset.toInt(), endIndex = offset.toInt() + count)
        return count
    }

    override fun writeAt(offset: Long, data: ByteArray) {
        require(offset >= 0 && offset + data.size <= bytes.size) { "写入越界：offset=$offset, len=${data.size}, total=${bytes.size}" }
        data.copyInto(bytes, destinationOffset = offset.toInt())
    }
}

/**
 * MP4 / MOV 元数据只读体检结果
 */
data class Mp4InspectResult(
    /** 是否识别为有效的 MP4/MOV 容器（找到 moov 盒子） */
    val isValidMp4: Boolean,
    /** mvhd 中的创建时间换算为标准 Unix UTC 秒数（若原值为 0 即 1904 年则返回 null） */
    val mvhdCreationUtcEpochSeconds: Long?,
    /** mvhd 中的修改时间换算为标准 Unix UTC 秒数 */
    val mvhdModificationUtcEpochSeconds: Long?,
    /** 扫描到的苹果 Keys:CreationDate 原文（例如 "2026-10-22T14:11:45+0800"），无则为 null */
    val appleCreationDateRaw: String?,
    /** 扫描到的地理坐标（WGS-84，来自 udta/©xyz 或 Keys:GPSCoordinates），无则为 null */
    val location: GeoLocation?,
    /** 找到的可原位修补时间盒子数量（mvhd + 各轨道 tkhd + mdhd） */
    val patchableHeaderBoxCount: Int,
    /** 是否包含苹果实况照片绑定标记 `com.apple.quicktime.content.identifier` */
    val hasAppleContentIdentifier: Boolean = false,
    /** MP4 容器内嵌编码器信息（如 `udta/meta/ilst/©too` 中的 `Lavf59.27.100`），无则为 null */
    val encoderRaw: String? = null,
    /** MP4 容器内嵌描述信息（如 `udta/meta/ilst/©des` / `desc` 中的 `Packed by Bilibili XCoder`），无则为 null */
    val descriptionRaw: String? = null,
)

/**
 * MP4 / MOV 原位改写执行结果
 */
data class Mp4PatchResult(
    val success: Boolean,
    /** 实际覆写成功的盒子数量（通常为 1 个 mvhd + 2 个 tkhd + 2 个 mdhd = 5 个） */
    val patchedBoxes: Int,
    val message: String,
    /** 同步原位覆写的已有苹果带时区时间 (`com.apple.quicktime.creationdate` 等) 数量 */
    val patchedAppleDateTags: Int = 0,
)

object Mp4BoxPatcher {

    /**
     * MP4/QuickTime 标准时间纪元为 1904-01-01 00:00:00 UTC，
     * 它与 Unix 纪元（1970-01-01 00:00:00 UTC）之间精确相差 2,082,844,800 秒（66年含17个闰日）！
     */
    const val EPOCH_OFFSET_1904_TO_1970_SECONDS: Long = 2_082_844_800L

    // 需要递归钻进去寻找时间头部的容器盒子
    private val CONTAINER_BOXES = setOf("moov", "trak", "mdia")

    // 包含标准 creation_time & modification_time 的目标头部盒子
    private val TIMESTAMP_HEADER_BOXES = setOf("mvhd", "tkhd", "mdhd")

    // 在 moov/meta 或 moov/udta 文本区中快速提取苹果带时区时间（+HHMM / +HH:MM / Z）与 ISO-6709 GPS 的正则
    private val ISO_DATE_IN_META = Regex("""((?:19|20)\d{2}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(?:[+\-]\d{2}:?\d{2}|Z))""")
    private val ISO_GPS_IN_META = Regex("""([+\-]\d{2}\.\d{3,}[+\-]\d{2,3}\.\d{3,}[^/\u0000]{0,12}/)""")

    /** 描述一个已定位到的定长时间戳盒子（便于只读体检与原位覆写复用同一套遍历逻辑） */
    private data class TimestampBoxSlot(
        val type: String,
        val version: Int,
        /** creation_time 字段的绝对字节偏移量 */
        val creationOffset: Long,
        /** modification_time 字段的绝对字节偏移量 */
        val modificationOffset: Long,
    )

    /**
     * 极速只读体检：扫描视频的 `moov` 区域（跳过整个 `mdat` 画面正文），
     * 毫秒级读取拍摄时间（mvhd + 苹果 Keys:CreationDate）和 GPS 地理位置！
     */
    fun inspect(store: RandomAccessByteStore): Mp4InspectResult {
        val slots = mutableListOf<TimestampBoxSlot>()
        var foundMoov = false
        var appleDateRaw: String? = null
        var location: GeoLocation? = null
        var hasContentId = false
        var encoderRaw: String? = null
        var descriptionRaw: String? = null

        scanBoxes(store, startOffset = 0L, endOffset = store.length) { type, payloadStart, boxEnd ->
            when (type) {
                "moov" -> {
                    foundMoov = true
                    // 从 moov 内部（通常只有几十 KB~几 MB）提取文本型苹果时间、GPS、实况标记与 Encoder/Description，绝不触碰几 GB 的 mdat！
                    val moovSize = boxEnd - payloadStart
                    if (moovSize in 1..(16 * 1024 * 1024)) {
                        val metaScan = scanMetaStringsInRegion(store, payloadStart, boxEnd)
                        if (appleDateRaw == null) appleDateRaw = metaScan.appleDate
                        if (location == null) location = metaScan.location
                        if (metaScan.hasContentId) hasContentId = true
                        if (encoderRaw == null) encoderRaw = metaScan.encoder
                        if (descriptionRaw == null) descriptionRaw = metaScan.description
                    }
                    true // 继续深入递归查找 mvhd / trak / mdia
                }

                in CONTAINER_BOXES -> true

                in TIMESTAMP_HEADER_BOXES -> {
                    parseTimestampSlot(store, type, payloadStart, boxEnd)?.let { slots.add(it) }
                    false
                }

                else -> false // 跳过 mdat / free / ftyp 等其他所有盒子，极速！
            }
        }

        val mvhdSlot = slots.firstOrNull { it.type == "mvhd" }
        val mvhdCreationUtc = mvhdSlot?.let { readMp4EpochAsUnixUtc(store, it.creationOffset, it.version) }
        val mvhdModUtc = mvhdSlot?.let { readMp4EpochAsUnixUtc(store, it.modificationOffset, it.version) }

        return Mp4InspectResult(
            isValidMp4 = foundMoov,
            mvhdCreationUtcEpochSeconds = mvhdCreationUtc,
            mvhdModificationUtcEpochSeconds = mvhdModUtc,
            appleCreationDateRaw = appleDateRaw,
            location = location,
            patchableHeaderBoxCount = slots.size,
            hasAppleContentIdentifier = hasContentId,
            encoderRaw = encoderRaw,
            descriptionRaw = descriptionRaw,
        )
    }

    /**
     * 极速原位改写 MP4/MOV 视频拍摄时间！
     * 1. 将 `mvhd`、`tkhd`、`mdhd` 中的 creation_time 和 modification_time 原地覆写为指定 UTC Unix 秒数；
     * 2. 若原视频已存在定长苹果带时区时间（`com.apple.quicktime.creationdate` 等 ISO-8601 文本），
     *    严格保持原字节长度不变，1ms 同步原地覆写，确保导回 iOS / macOS 照片 App 也精准同步！
     *
     * @param store           可随机读写的视频文件句柄
     * @param utcEpochSeconds 目标拍摄时间对应的标准 Unix UTC 秒数（由 LocalDateTimeParts.toUtcEpochSeconds 计算）
     * @param tzOffsetMinutes 目标时区偏移分钟数（可选；用于覆写已有苹果带时区日期字符串；留空则沿用原字符串中的时区）
     */
    fun patchCreationTimeInPlace(
        store: RandomAccessByteStore,
        utcEpochSeconds: Long,
        tzOffsetMinutes: Int? = null,
    ): Mp4PatchResult {
        val mp4EpochSeconds = utcEpochSeconds + EPOCH_OFFSET_1904_TO_1970_SECONDS
        if (mp4EpochSeconds < 0L) {
            return Mp4PatchResult(false, 0, "时间早于 1904-01-01，超出 MP4 容器规范范围")
        }

        val slots = mutableListOf<TimestampBoxSlot>()
        val appleDateSlots = mutableListOf<Pair<Long, String>>()
        scanBoxes(store, startOffset = 0L, endOffset = store.length) { type, payloadStart, boxEnd ->
            when (type) {
                "moov" -> {
                    val moovSize = boxEnd - payloadStart
                    if (moovSize in 1..(16 * 1024 * 1024)) {
                        appleDateSlots += findAppleDateSlotsInMoov(store, payloadStart, boxEnd)
                    }
                    true
                }
                in CONTAINER_BOXES -> true
                in TIMESTAMP_HEADER_BOXES -> {
                    parseTimestampSlot(store, type, payloadStart, boxEnd)?.let { slots.add(it) }
                    false
                }
                else -> false
            }
        }

        if (slots.isEmpty()) {
            return Mp4PatchResult(false, 0, "未在文件中找到可修改的 mvhd/tkhd/mdhd 盒子（可能不是标准 MP4/MOV）")
        }

        var patchedCount = 0
        for (slot in slots) {
            when (slot.version) {
                0 -> {
                    // version 0 使用 32 位无符号整数（支持到公元 2040 年 2 月）
                    if (mp4EpochSeconds > 0xFFFF_FFFFL) {
                        return Mp4PatchResult(false, patchedCount, "年份超过 2040 年，version=0 的 32 位盒子无法容纳")
                    }
                    val bytes4 = encodeUInt32BE(mp4EpochSeconds)
                    store.writeAt(slot.creationOffset, bytes4)
                    store.writeAt(slot.modificationOffset, bytes4)
                    patchedCount++
                }
                1 -> {
                    // version 1 使用 64 位无符号整数
                    val bytes8 = encodeInt64BE(mp4EpochSeconds)
                    store.writeAt(slot.creationOffset, bytes8)
                    store.writeAt(slot.modificationOffset, bytes8)
                    patchedCount++
                }
            }
        }

        // 同步 1ms 原位覆写已存在的定长苹果带时区日期字符串（严格保证 0 字节长度变化，绝不破坏 stco/co64！）
        var patchedAppleDates = 0
        for ((absOffset, existingText) in appleDateSlots) {
            val replacement = formatSameLengthIsoDate(utcEpochSeconds, tzOffsetMinutes, existingText) ?: continue
            val bytes = replacement.encodeToByteArray()
            if (bytes.size == existingText.length) {
                store.writeAt(absOffset, bytes)
                patchedAppleDates++
            }
        }

        val appleNote = if (patchedAppleDates > 0) " + $patchedAppleDates 处苹果带时区时间" else ""
        return Mp4PatchResult(
            success = true,
            patchedBoxes = patchedCount,
            message = "原位修补成功：已更新 $patchedCount 个时间盒子$appleNote（零复制、未改变文件大小）",
            patchedAppleDateTags = patchedAppleDates,
        )
    }

    /**
     * 极速原位归零 MP4/MOV 容器时间盒（供「时光机」回滚原本缺失内嵌拍摄时间 `0000:00:00 00:00:00` 的视频！）：
     * 将所有 `mvhd`、`tkhd`、`mdhd` 的 `creation_time` 和 `modification_time` 原位写回 0（1904-01-01），
     * 严格零字节长度变化，确保系统 MediaStore 与 EXIF 编辑器彻底回到修复前的原始状态！
     */
    fun clearCreationTimeInPlace(
        store: RandomAccessByteStore,
    ): Mp4PatchResult {
        val slots = mutableListOf<TimestampBoxSlot>()
        scanBoxes(store, startOffset = 0L, endOffset = store.length) { type, payloadStart, boxEnd ->
            when (type) {
                in CONTAINER_BOXES -> true
                in TIMESTAMP_HEADER_BOXES -> {
                    parseTimestampSlot(store, type, payloadStart, boxEnd)?.let { slots.add(it) }
                    false
                }
                else -> false
            }
        }
        if (slots.isEmpty()) {
            return Mp4PatchResult(false, 0, "未在文件中找到可归零的 mvhd/tkhd/mdhd 盒子")
        }
        val zero4 = ByteArray(4)
        val zero8 = ByteArray(8)
        var cleared = 0
        for (slot in slots) {
            when (slot.version) {
                0 -> {
                    store.writeAt(slot.creationOffset, zero4)
                    store.writeAt(slot.modificationOffset, zero4)
                    cleared++
                }
                1 -> {
                    store.writeAt(slot.creationOffset, zero8)
                    store.writeAt(slot.modificationOffset, zero8)
                    cleared++
                }
            }
        }
        return Mp4PatchResult(
            success = true,
            patchedBoxes = cleared,
            message = "原位归零成功：已将 $cleared 个容器时间盒还原为无拍摄时间（0000:00:00）",
        )
    }

    // ==================== 底层 Box 遍历与字节编解码 ====================

    /**
     * 通用 ISO BMFF / QuickTime 盒子遍历器
     * 回调返回 true 表示“请递归进入这个容器盒子的内部继续扫”，返回 false 表示“直接跳到下一个兄弟盒子”。
     */
    private fun scanBoxes(
        store: RandomAccessByteStore,
        startOffset: Long,
        endOffset: Long,
        onBox: (type: String, payloadStart: Long, boxEnd: Long) -> Boolean,
    ) {
        val header8 = ByteArray(8)
        val extSize8 = ByteArray(8)
        var pos = startOffset

        while (pos + 8 <= endOffset) {
            if (store.readAt(pos, header8, 0, 8) < 8) break

            val size32 = decodeUInt32BE(header8, 0)
            val type = buildString(4) {
                for (i in 4..7) append(header8[i].toInt().and(0xFF).toChar())
            }

            val headerLen: Long
            val boxSize: Long
            when (size32) {
                0L -> {
                    // size == 0 表示此盒子一直延伸到父容器结尾
                    headerLen = 8L
                    boxSize = endOffset - pos
                }
                1L -> {
                    // size == 1 表示后面紧跟 8 字节的 64 位大盒子长度（常见于 >4GB 的 4K 视频 mdat）
                    if (pos + 16 > endOffset) break
                    if (store.readAt(pos + 8, extSize8, 0, 8) < 8) break
                    headerLen = 16L
                    boxSize = decodeInt64BE(extSize8, 0)
                }
                else -> {
                    headerLen = 8L
                    boxSize = size32
                }
            }

            // 防御畸形盒子造成死循环
            if (boxSize < headerLen || pos + boxSize > endOffset) break

            val payloadStart = pos + headerLen
            val boxEnd = pos + boxSize
            val shouldRecurse = onBox(type, payloadStart, boxEnd)
            if (shouldRecurse) {
                scanBoxes(store, payloadStart, boxEnd, onBox)
            }

            pos = boxEnd
        }
    }

    /** 解析 FullBox（mvhd/tkhd/mdhd）的版本号及时间戳字段绝对偏移量 */
    private fun parseTimestampSlot(
        store: RandomAccessByteStore,
        type: String,
        payloadStart: Long,
        boxEnd: Long,
    ): TimestampBoxSlot? {
        if (boxEnd - payloadStart < 12) return null
        val verBuf = ByteArray(1)
        if (store.readAt(payloadStart, verBuf, 0, 1) < 1) return null
        val version = verBuf[0].toInt() and 0xFF
        return when (version) {
            0 -> {
                if (boxEnd - payloadStart < 12) null
                else TimestampBoxSlot(type, 0, payloadStart + 4, payloadStart + 8)
            }
            1 -> {
                if (boxEnd - payloadStart < 20) null
                else TimestampBoxSlot(type, 1, payloadStart + 4, payloadStart + 12)
            }
            else -> null
        }
    }

    /** 读取 1904 纪元时间戳并转为 Unix UTC 秒数（原值为 0 表示未设置，返回 null） */
    private fun readMp4EpochAsUnixUtc(store: RandomAccessByteStore, offset: Long, version: Int): Long? {
        val rawMp4Sec = when (version) {
            0 -> {
                val b = ByteArray(4)
                if (store.readAt(offset, b, 0, 4) < 4) return null
                decodeUInt32BE(b, 0)
            }
            1 -> {
                val b = ByteArray(8)
                if (store.readAt(offset, b, 0, 8) < 8) return null
                decodeInt64BE(b, 0)
            }
            else -> return null
        }
        if (rawMp4Sec == 0L) return null
        return rawMp4Sec - EPOCH_OFFSET_1904_TO_1970_SECONDS
    }

    private data class MetaStringScanResult(
        val appleDate: String?,
        val location: GeoLocation?,
        val hasContentId: Boolean,
        val encoder: String?,
        val description: String?,
    )

    /** 在 `moov` 元数据区内的 `meta` / `udta` 盒子中扫描苹果 ISO 时间、GPS 坐标、实况标识以及 iTunes ilst 的 Encoder/Description */
    private fun scanMetaStringsInRegion(
        store: RandomAccessByteStore,
        moovPayloadStart: Long,
        moovEnd: Long,
    ): MetaStringScanResult {
        var foundDate: String? = null
        var foundGps: GeoLocation? = null
        var foundContentId = false
        var foundEncoder: String? = null
        var foundDescription: String? = null

        scanBoxes(store, moovPayloadStart, moovEnd) { type, payloadStart, boxEnd ->
            if (type == "meta" || type == "udta") {
                val len = (boxEnd - payloadStart).toInt()
                if (len in 1..(2 * 1024 * 1024)) {
                    val buf = ByteArray(len)
                    val read = store.readAt(payloadStart, buf, 0, len)
                    if (read > 0) {
                        val latin1 = CharArray(read) { i -> (buf[i].toInt() and 0xFF).toChar() }.concatToString()
                        if (foundDate == null) {
                            foundDate = ISO_DATE_IN_META.find(latin1)?.groupValues?.get(1)
                        }
                        if (foundGps == null) {
                            ISO_GPS_IN_META.find(latin1)?.groupValues?.get(1)?.let { gpsRaw ->
                                foundGps = GeoCoordinateUtils.parseIso6709(gpsRaw)
                            }
                        }
                        if (!foundContentId && latin1.contains("com.apple.quicktime.content.identifier")) {
                            foundContentId = true
                        }
                        // 解析 udta/meta/ilst 里的 ©too (Encoder) 与 ©des/desc/©cmt (Description)
                        if (foundEncoder == null || foundDescription == null) {
                            val (enc, desc) = extractIlstEncoderAndDescription(buf, read)
                            if (foundEncoder == null && enc != null) foundEncoder = enc
                            if (foundDescription == null && desc != null) foundDescription = desc
                        }
                    }
                }
            }
            false
        }
        return MetaStringScanResult(foundDate, foundGps, foundContentId, foundEncoder, foundDescription)
    }

    /** 定位 `moov/meta` 与 `moov/udta` 中所有已存在的定长苹果 ISO-8601 日期字符串（返回绝对文件偏移与原文） */
    private fun findAppleDateSlotsInMoov(
        store: RandomAccessByteStore,
        moovPayloadStart: Long,
        moovEnd: Long,
    ): List<Pair<Long, String>> {
        val hits = mutableListOf<Pair<Long, String>>()
        scanBoxes(store, moovPayloadStart, moovEnd) { type, payloadStart, boxEnd ->
            if (type == "meta" || type == "udta") {
                val len = (boxEnd - payloadStart).toInt()
                if (len in 1..(2 * 1024 * 1024)) {
                    val buf = ByteArray(len)
                    val read = store.readAt(payloadStart, buf, 0, len)
                    if (read > 0) {
                        val latin1 = CharArray(read) { i -> (buf[i].toInt() and 0xFF).toChar() }.concatToString()
                        ISO_DATE_IN_META.findAll(latin1).forEach { m ->
                            val raw = m.groupValues[1]
                            hits.add((payloadStart + m.range.first) to raw)
                        }
                    }
                }
            }
            false
        }
        return hits
    }

    /** 按原 ISO-8601 字符串的完全相同格式与字节长度生成替换日期（支持 24 字节 +HHMM、25 字节 +HH:MM、20 字节 Z） */
    private fun formatSameLengthIsoDate(
        utcEpochSeconds: Long,
        targetTzMinutes: Int?,
        existingText: String,
    ): String? {
        if (existingText.length == 20 && existingText.endsWith("Z")) {
            val p = LocalDateTimeParts.fromUtcEpochSeconds(utcEpochSeconds, 0)
            return "${pad4(p.year)}-${pad2(p.month)}-${pad2(p.day)}T${pad2(p.hour)}:${pad2(p.minute)}:${pad2(p.second)}Z"
        }
        val useColon = existingText.length == 25 && existingText[22] == ':'
        val noColon = existingText.length == 24 && (existingText[19] == '+' || existingText[19] == '-')
        if (!useColon && !noColon) return null

        val effectiveTz = targetTzMinutes ?: parseExistingIsoTzMinutes(existingText) ?: 0
        val p = LocalDateTimeParts.fromUtcEpochSeconds(utcEpochSeconds, effectiveTz)
        val sign = if (effectiveTz < 0) "-" else "+"
        val absMin = abs(effectiveTz)
        val tzH = pad2((absMin / 60).coerceIn(0, 14))
        val tzM = pad2(absMin % 60)
        val tzSuffix = if (useColon) "$sign$tzH:$tzM" else "$sign$tzH$tzM"
        val formatted = "${pad4(p.year)}-${pad2(p.month)}-${pad2(p.day)}T${pad2(p.hour)}:${pad2(p.minute)}:${pad2(p.second)}$tzSuffix"
        return formatted.takeIf { it.length == existingText.length }
    }

    private fun parseExistingIsoTzMinutes(iso: String): Int? {
        if (iso.length < 24) return null
        val sign = when (iso[19]) {
            '+' -> 1
            '-' -> -1
            else -> return null
        }
        val digits = iso.substring(20).replace(":", "")
        if (digits.length != 4) return null
        val h = digits.substring(0, 2).toIntOrNull() ?: return null
        val m = digits.substring(2, 4).toIntOrNull() ?: return null
        return sign * (h * 60 + m)
    }

    /**
     * 轻量解析 MP4 `udta / meta / ilst` 中的标准文本原子：
     * - `©too` (0xA9 't' 'o' 'o') -> Encoder（如 `Lavf59.27.100`）
     * - `©des` / `desc` / `©cmt` -> Description（如 `Packed by Bilibili XCoder v2.0.2`）
     */
    private fun extractIlstEncoderAndDescription(buf: ByteArray, limit: Int): Pair<String?, String?> {
        var encoder: String? = null
        var description: String? = null
        var commentFallback: String? = null

        fun readBoxType(pos: Int): String = buildString(4) {
            for (i in 0..3) append((buf[pos + i].toInt() and 0xFF).toChar())
        }

        fun extractDataBoxUtf8(itemStart: Int, itemEnd: Int): String? {
            var p = itemStart
            while (p + 8 <= itemEnd) {
                val szLong = decodeUInt32BE(buf, p)
                if (szLong < 8L || p.toLong() + szLong > itemEnd.toLong()) break
                val sz = szLong.toInt()
                val t = readBoxType(p + 4)
                if (t == "data" && sz > 16) {
                    // iTunes `data` box: 8B header + 4B dataType + 4B locale + UTF-8 payload
                    val textStart = p + 16
                    val textLen = sz - 16
                    val raw = buf.copyOfRange(textStart, textStart + textLen).decodeToString().trim('\u0000', ' ', '\r', '\n')
                    if (raw.isNotEmpty()) return raw
                }
                p += sz
            }
            return null
        }

        fun walk(start: Int, end: Int, depth: Int) {
            if (depth > 5) return
            var p = start
            while (p + 8 <= end) {
                val szLong = decodeUInt32BE(buf, p)
                if (szLong < 8L || p.toLong() + szLong > end.toLong()) break
                val sz = szLong.toInt()
                val t = readBoxType(p + 4)
                val childStart = p + 8
                val childEnd = p + sz
                when (t) {
                    "meta" -> {
                        // ISO BMFF `meta` 是 FullBox（前 4 字节为 version/flags），QuickTime 有时省略这 4 字节，自动兼容！
                        val nextStart = if (childStart + 12 <= childEnd &&
                            buf[childStart] == 0.toByte() && buf[childStart + 1] == 0.toByte() &&
                            buf[childStart + 2] == 0.toByte() && buf[childStart + 3] == 0.toByte()
                        ) childStart + 4 else childStart
                        walk(nextStart, childEnd, depth + 1)
                    }
                    "udta", "ilst" -> walk(childStart, childEnd, depth + 1)
                    "\u00A9too" -> if (encoder == null) encoder = extractDataBoxUtf8(childStart, childEnd)
                    "\u00A9des", "desc" -> if (description == null) description = extractDataBoxUtf8(childStart, childEnd)
                    "\u00A9cmt" -> if (commentFallback == null) commentFallback = extractDataBoxUtf8(childStart, childEnd)
                }
                p = childEnd
            }
        }

        // buf 本身已是 `meta` 或 `udta` 的 payload；若为 ISO FullBox `meta` 的 payload，前 4 字节为 0
        val initOffset = if (limit >= 12 &&
            buf[0] == 0.toByte() && buf[1] == 0.toByte() &&
            buf[2] == 0.toByte() && buf[3] == 0.toByte()
        ) 4 else 0
        walk(initOffset, limit, 0)
        return encoder to (description ?: commentFallback)
    }

    private fun pad2(v: Int): String = v.toString().padStart(2, '0')
    private fun pad4(v: Int): String = v.toString().padStart(4, '0')

    private fun decodeUInt32BE(b: ByteArray, offset: Int): Long {
        return ((b[offset].toLong() and 0xFF) shl 24) or
            ((b[offset + 1].toLong() and 0xFF) shl 16) or
            ((b[offset + 2].toLong() and 0xFF) shl 8) or
            (b[offset + 3].toLong() and 0xFF)
    }

    private fun decodeInt64BE(b: ByteArray, offset: Int): Long {
        var result = 0L
        for (i in 0 until 8) {
            result = (result shl 8) or (b[offset + i].toLong() and 0xFF)
        }
        return result
    }

    private fun encodeUInt32BE(value: Long): ByteArray = byteArrayOf(
        ((value ushr 24) and 0xFF).toByte(),
        ((value ushr 16) and 0xFF).toByte(),
        ((value ushr 8) and 0xFF).toByte(),
        (value and 0xFF).toByte(),
    )

    private fun encodeInt64BE(value: Long): ByteArray = ByteArray(8) { i ->
        ((value ushr ((7 - i) * 8)) and 0xFF).toByte()
    }
}
