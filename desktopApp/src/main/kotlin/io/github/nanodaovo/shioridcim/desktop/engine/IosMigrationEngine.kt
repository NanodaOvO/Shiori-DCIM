package io.github.nanodaovo.shioridcim.desktop.engine

import io.github.nanodaovo.shioridcim.core.domain.LocalDateTimeParts
import io.github.nanodaovo.shioridcim.core.domain.ResolvedTimestamp
import io.github.nanodaovo.shioridcim.core.engine.motionphoto.MotionPhotoSpec
import io.github.nanodaovo.shioridcim.core.engine.mp4.FileRandomAccessByteStore
import io.github.nanodaovo.shioridcim.core.engine.mp4.Mp4BoxPatcher
import io.github.nanodaovo.shioridcim.core.engine.repair.TimestampResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.io.FileOutputStream

/**
 * ============================================================================
 * iOS 源头保真迁移引擎（Windows 桌面端主力模块）
 *
 * 严格整合了我们在 M0 小米真机验收通过 + BUG-001 修复后的全部黄金规范：
 * 1. 智能配对与分组：
 *    - 自动配对 iOS 实况照片（优先按苹果 `ContentIdentifier` UUID，兜底按同名配对）-> 合成动态照片 `MVIMG_*.jpg`；
 *    - 识别独立 iPhone `.MOV` -> `ffmpeg -c copy` 零画质损失重封装 `.mp4` + 双写 UTC 时间与 GPS（安卓相册可认城市）；
 *    - 识别独立 `.HEIC` -> 可选转为保留全量 EXIF/GPS/Display P3 色彩的 JPG 或保留原 HEIC；
 *    - 自动识别并忽略无用的 `.AAE` 苹果编辑指令文件（并提示已存在 `IMG_E*` 编辑成品）。
 * 2. 强制落实 BUG-001 教训：
 *    - 所有任务一律经过共享核心引擎 `TimestampResolver` 的 **5 级兜底时间链**；
 *    - 实况合成严守【先算 MP4 字节长度 -> 拼接前给 JPG 补写 EXIF + V1/V2 MotionPhoto XMP -> 拼接字节 -> 拼接后改文件 mtime/CreationTime】！
 * ============================================================================
 */
object IosMigrationEngine {

    private val lenientJson = Json { ignoreUnknownKeys = true }

    /** 迁移任务类型 */
    enum class MigrationTaskType(val labelZh: String) {
        LIVE_PHOTO("实况 → 动态照片"),
        MOV_TO_MP4("MOV → MP4"),
        HEIC_PHOTO("HEIC → JPG"),
    }

    /** 单个预检出来的迁移任务（用于界面预览） */
    data class MigrationTaskItem(
        val id: String,
        val type: MigrationTaskType,
        val primaryFile: File,
        val companionVideoFile: File? = null,
        val pairMethod: String = "",
        val resolvedTime: ResolvedTimestamp?,
        val outputFileName: String,
    )

    /** 目录预检分析总览 */
    data class MigrationAnalysis(
        val tasks: List<MigrationTaskItem>,
        val ignoredAaeCount: Int,
        val otherSkippedCount: Int,
    )

    /** 迁移选项（M4.1.1：三大转换开关默认全开，关闭任意项后完全跳过该类文件，既不转换也不复制） */
    data class MigrationOptions(
        /** 是否将实况照片（HEIC/JPG + MOV）合成为动态照片 MVIMG_*.jpg */
        val enableLivePhotoToMotion: Boolean = true,
        /** 是否将 MOV 无损封装为 MP4 */
        val enableMovToMp4: Boolean = true,
        /** 是否将 HEIC 转为保留 EXIF/GPS/色彩配置的 JPG */
        val enableHeicToJpg: Boolean = true,
        /** 默认本地时区偏移（分钟），默认 +08:00 */
        val tzOffsetMinutes: Int = LocalDateTimeParts.DEFAULT_TZ_OFFSET_MINUTES,
    ) {
        fun isEnabled(type: MigrationTaskType): Boolean = when (type) {
            MigrationTaskType.LIVE_PHOTO -> enableLivePhotoToMotion
            MigrationTaskType.MOV_TO_MP4 -> enableMovToMp4
            MigrationTaskType.HEIC_PHOTO -> enableHeicToJpg
        }
    }

    /**
     * 第一步：预检扫描 iOS 源目录，自动配对实况照片、找出所有 MOV / HEIC，并提前展示每个文件推断出的时间来源！
     */
    suspend fun analyzeDirectory(
        sourceDir: File,
        toolChain: ToolChainStatus,
        options: MigrationOptions = MigrationOptions(),
        recursive: Boolean = false,
    ): MigrationAnalysis = withContext(Dispatchers.IO) {
        if (!sourceDir.exists() || !sourceDir.isDirectory) {
            return@withContext MigrationAnalysis(emptyList(), 0, 0)
        }
        val allFiles = if (recursive) {
            sourceDir.walkTopDown()
                .onEnter { dir ->
                    !dir.name.equals("Shiori_DCIM_Output", ignoreCase = true) &&
                        !dir.name.equals("MediaTimeFixer_Output", ignoreCase = true)
                }
                .filter { it.isFile }
                .sortedBy { it.canonicalPath.lowercase() }
                .toList()
        } else {
            sourceDir.listFiles()?.filter { it.isFile }?.sortedBy { it.name.lowercase() } ?: emptyList()
        }
        analyzeFiles(allFiles, toolChain, options)
    }

    /**
     * 对直接拖拽进窗口的一组散装 iOS 文件（例如单独拖入一对实况 JPG + MOV，或几个 MOV 视频）进行自动配对与预检！
     */
    suspend fun analyzeFiles(
        files: List<File>,
        toolChain: ToolChainStatus,
        options: MigrationOptions = MigrationOptions(),
    ): MigrationAnalysis = withContext(Dispatchers.IO) {
        val allFiles = files
            .filter { it.exists() && it.isFile }
            .distinctBy { it.canonicalPath.lowercase() }
            .sortedBy { it.name.lowercase() }
        if (allFiles.isEmpty()) return@withContext MigrationAnalysis(emptyList(), 0, 0)
        var ignoredAae = 0
        val imageExts = setOf("heic", "heif", "jpg", "jpeg")
        val movExts = setOf("mov")

        val images = mutableListOf<File>()
        val movs = mutableListOf<File>()
        var otherCount = 0

        for (f in allFiles) {
            when (f.extension.lowercase()) {
                "aae" -> ignoredAae++
                in imageExts -> images.add(f)
                in movExts -> movs.add(f)
                else -> otherCount++
            }
        }

        // 用一次批量 ExifTool 读取全部候选文件的 ContentIdentifier UUID + EXIF 拍摄时间（极快！）
        val metaMap = if (toolChain.hasExifTool && (images.isNotEmpty() || movs.isNotEmpty())) {
            batchInspectForPairing(toolChain.exifToolPath!!, images + movs)
        } else {
            emptyMap()
        }

        // 建立 MOV 索引（UUID -> File 与 小写纯文件名 -> File）
        val movByUuid = mutableMapOf<String, File>()
        val movByBase = mutableMapOf<String, File>()
        for (v in movs) {
            movByBase[v.nameWithoutExtension.lowercase()] = v
            val uuid = metaMap[v.canonicalPath.lowercase()]?.contentId
            if (!uuid.isNullOrBlank()) {
                movByUuid[uuid] = v
            }
        }

        val tasks = mutableListOf<MigrationTaskItem>()
        val consumedMovPaths = mutableSetOf<String>()

        // 1. 优先配对实况照片（HEIC/JPG + MOV）
        for (img in images) {
            val imgKey = img.canonicalPath.lowercase()
            val imgMeta = metaMap[imgKey]
            var matchedMov: File? = null
            var pairMethod = ""

            if (!imgMeta?.contentId.isNullOrBlank() && movByUuid.containsKey(imgMeta!!.contentId)) {
                matchedMov = movByUuid[imgMeta.contentId]
                pairMethod = "UUID 精准配对"
            } else {
                val byName = movByBase[img.nameWithoutExtension.lowercase()]
                if (byName != null && byName.canonicalPath.lowercase() !in consumedMovPaths) {
                    matchedMov = byName
                    pairMethod = "同名配对"
                }
            }

            if (matchedMov != null) {
                consumedMovPaths.add(matchedMov.canonicalPath.lowercase())
                if (options.enableLivePhotoToMotion) {
                    val resolved = resolvePairTimestamp(img, matchedMov, metaMap, options.tzOffsetMinutes)
                    tasks.add(
                        MigrationTaskItem(
                            id = "live_${img.name}",
                            type = MigrationTaskType.LIVE_PHOTO,
                            primaryFile = img,
                            companionVideoFile = matchedMov,
                            pairMethod = pairMethod,
                            resolvedTime = resolved,
                            outputFileName = MotionPhotoSpec.buildMotionPhotoFileName(img.nameWithoutExtension),
                        )
                    )
                } else {
                    otherCount++
                }
            } else if (img.extension.lowercase() in setOf("heic", "heif")) {
                if (options.enableHeicToJpg) {
                    val resolved = resolvePairTimestamp(img, null, metaMap, options.tzOffsetMinutes)
                    tasks.add(
                        MigrationTaskItem(
                            id = "heic_${img.name}",
                            type = MigrationTaskType.HEIC_PHOTO,
                            primaryFile = img,
                            resolvedTime = resolved,
                            outputFileName = "${img.nameWithoutExtension}.jpg",
                        )
                    )
                } else {
                    otherCount++
                }
            } else {
                otherCount++
            }
        }

        // 2. 剩下的未配对 .MOV 都是普通 iPhone 视频 -> 无损转 .MP4（关闭开关则完全跳过）
        for (v in movs) {
            if (v.canonicalPath.lowercase() in consumedMovPaths) continue
            if (options.enableMovToMp4) {
                val resolved = resolvePairTimestamp(null, v, metaMap, options.tzOffsetMinutes)
                tasks.add(
                    MigrationTaskItem(
                        id = "mov_${v.name}",
                        type = MigrationTaskType.MOV_TO_MP4,
                        primaryFile = v,
                        resolvedTime = resolved,
                        outputFileName = "${v.nameWithoutExtension}.mp4",
                    )
                )
            } else {
                otherCount++
            }
        }

        MigrationAnalysis(
            tasks = tasks,
            ignoredAaeCount = ignoredAae,
            otherSkippedCount = otherCount,
        )
    }

    /**
     * 第二步：执行全部选中的保真迁移任务（输出到独立目标目录，绝不改动源文件！）
     */
    suspend fun executeTasks(
        tasks: List<MigrationTaskItem>,
        outputDir: File,
        toolChain: ToolChainStatus,
        options: MigrationOptions = MigrationOptions(),
        onProgress: (done: Int, total: Int, logLine: String) -> Unit = { _, _, _ -> },
    ): Pair<List<File>, Int> = withContext(Dispatchers.IO) {
        val activeTasks = tasks.filter { options.isEnabled(it.type) }
        if (activeTasks.isEmpty()) return@withContext emptyList<File>() to 0
        if (!outputDir.exists()) outputDir.mkdirs()
        val producedFiles = mutableListOf<File>()
        var failCount = 0

        activeTasks.forEachIndexed { idx, task ->
            onProgress(idx, activeTasks.size, "处理中 (${idx + 1}/${activeTasks.size}): ${task.primaryFile.name} -> ${task.outputFileName}")
            val res = when (task.type) {
                MigrationTaskType.MOV_TO_MP4 -> convertMovToMp4(task, outputDir, toolChain, options)
                MigrationTaskType.LIVE_PHOTO -> convertLivePhotoToMotionPhoto(task, outputDir, toolChain, options)
                MigrationTaskType.HEIC_PHOTO -> convertHeicToJpg(task, outputDir, toolChain)
            }
            if (res.first != null) {
                producedFiles.add(res.first!!)
                onProgress(idx + 1, activeTasks.size, "[成功] ${task.outputFileName} — ${res.second}")
            } else {
                failCount++
                onProgress(idx + 1, activeTasks.size, "[失败] ${task.primaryFile.name} — ${res.second}")
            }
        }
        producedFiles to failCount
    }

    // ==================== 三大核心转换实现 ====================

    /** 1. iOS .MOV 无损换壳 .MP4 + 双写时间（UTC 换算）与 GPS（udta/©xyz + Keys） */
    private suspend fun convertMovToMp4(
        task: MigrationTaskItem,
        outputDir: File,
        toolChain: ToolChainStatus,
        options: MigrationOptions,
    ): Pair<File?, String> {
        if (!toolChain.hasFfmpeg || !toolChain.hasExifTool) {
            return null to "需要 FFmpeg 与 ExifTool 才能执行 MOV 保真转换"
        }
        val outFile = File(outputDir, task.outputFileName)
        val tmpFile = File(outputDir, "${task.outputFileName}.tmp.mp4")

        try {
            // 第一步：FFmpeg -c copy 零损换壳（保留视频+音频，滤掉苹果私有不兼容轨道）
            val ffRes = ExternalTools.runProcess(
                listOf(
                    toolChain.ffmpegPath!!,
                    "-y", "-hide_banner", "-loglevel", "error",
                    "-i", task.primaryFile.absolutePath,
                    "-c", "copy",
                    "-map", "0:v", "-map", "0:a?",
                    "-map_metadata", "0",
                    "-movflags", "use_metadata_tags+faststart",
                    tmpFile.absolutePath,
                )
            )
            if (!ffRes.isSuccess || !tmpFile.exists()) {
                return null to "FFmpeg 重封装失败: ${ffRes.combinedOutput}"
            }

            // 第二步：ExifTool 双写 GPS + 5级兜底推断出的拍摄时间（QuickTimeUTC 自动换算防差 8 小时）
            val args = mutableListOf(
                "-overwrite_original",
                "-api", "QuickTimeUTC",
                "-TagsFromFile", task.primaryFile.absolutePath,
                "-UserData:GPSCoordinates<GPSCoordinates",
                "-Keys:GPSCoordinates<GPSCoordinates",
                "-Keys:Make<Make",
                "-Keys:Model<Model",
            )
            val rt = task.resolvedTime
            if (rt != null) {
                val exifTz = rt.localTime.toExifWithTzString(rt.tzOffsetMinutes)
                args += listOf(
                    "-Keys:CreationDate=$exifTz",
                    "-QuickTime:CreateDate=$exifTz",
                    "-QuickTime:ModifyDate=$exifTz",
                    "-QuickTime:TrackCreateDate=$exifTz",
                    "-QuickTime:TrackModifyDate=$exifTz",
                    "-QuickTime:MediaCreateDate=$exifTz",
                    "-QuickTime:MediaModifyDate=$exifTz",
                )
            }
            args += tmpFile.absolutePath
            ExternalTools.runExifTool(toolChain.exifToolPath!!, args)

            // 原子替换成最终成品
            if (outFile.exists()) outFile.delete()
            if (!tmpFile.renameTo(outFile)) {
                tmpFile.copyTo(outFile, overwrite = true)
                tmpFile.delete()
            }

            // 同步修改日期与创建日期
            if (rt != null) {
                ExternalTools.setFileTimestamps(outFile, rt.localTime, rt.tzOffsetMinutes)
            }
            val timeNote = rt?.let { "${it.localTime.toDisplayString()} (${it.detail})" } ?: "无历史时间"
            return outFile to "无损换壳完成 | $timeNote"
        } catch (e: Exception) {
            return null to "MOV 转换异常: ${e.message}"
        } finally {
            if (tmpFile.exists()) tmpFile.delete()
        }
    }

    /** 2. iOS 实况照片（HEIC/JPG + MOV）-> 动态照片（严格遵循 BUG-001 顺序与 3 处时间对齐） */
    private suspend fun convertLivePhotoToMotionPhoto(
        task: MigrationTaskItem,
        outputDir: File,
        toolChain: ToolChainStatus,
        options: MigrationOptions,
    ): Pair<File?, String> {
        val imgFile = task.primaryFile
        val movFile = task.companionVideoFile ?: return null to "缺少配对实况视频"
        if (!toolChain.hasFfmpeg || !toolChain.hasExifTool) {
            return null to "需要 FFmpeg 与 ExifTool 才能合成动态照片"
        }

        val workJpg = File(outputDir, "${imgFile.nameWithoutExtension}.work.jpg")
        val workMp4 = File(outputDir, "${imgFile.nameWithoutExtension}.work.mp4")
        val finalMotionJpg = File(outputDir, task.outputFileName)
        val rt = task.resolvedTime

        try {
            // 步骤 A：先将配对的 3 秒 .MOV 无损换壳为 .mp4，写入推断出的拍摄时间与 GPS，以算出精确字节长度
            val ffRes = ExternalTools.runProcess(
                listOf(
                    toolChain.ffmpegPath!!,
                    "-y", "-hide_banner", "-loglevel", "error",
                    "-i", movFile.absolutePath,
                    "-c", "copy",
                    "-map", "0:v", "-map", "0:a?",
                    "-map_metadata", "0",
                    "-movflags", "use_metadata_tags+faststart",
                    workMp4.absolutePath,
                )
            )
            if (!ffRes.isSuccess || !workMp4.exists()) {
                return null to "实况视频重封装失败: ${ffRes.combinedOutput}"
            }

            // 【TODO-3 补齐】同独立 MOV->MP4 规范一致，内嵌实况 MP4 亦同步克隆 Make/Model 与双写 GPS！
            val mp4Args = mutableListOf(
                "-overwrite_original", "-api", "QuickTimeUTC",
                "-TagsFromFile", movFile.absolutePath,
                "-UserData:GPSCoordinates<GPSCoordinates",
                "-Keys:GPSCoordinates<GPSCoordinates",
                "-Keys:Make<Make",
                "-Keys:Model<Model",
            )
            if (rt != null) {
                val exifTz = rt.localTime.toExifWithTzString(rt.tzOffsetMinutes)
                mp4Args += listOf(
                    "-Keys:CreationDate=$exifTz",
                    "-QuickTime:CreateDate=$exifTz",
                    "-QuickTime:ModifyDate=$exifTz",
                    "-QuickTime:TrackCreateDate=$exifTz",
                    "-QuickTime:TrackModifyDate=$exifTz",
                    "-QuickTime:MediaCreateDate=$exifTz",
                    "-QuickTime:MediaModifyDate=$exifTz",
                )
            }
            mp4Args += workMp4.absolutePath
            ExternalTools.runExifTool(toolChain.exifToolPath!!, mp4Args)

            val mp4Bytes = workMp4.readBytes()
            val mp4Len = mp4Bytes.size.toLong()

            // 步骤 B：准备高质量主图 JPG（HEIC 用 ImageMagick 解码，JPG 直接复制）
            if (imgFile.extension.lowercase() in setOf("heic", "heif")) {
                if (!toolChain.hasMagick) {
                    return null to "源图是 HEIC 格式，需要安装 ImageMagick (magick.exe)"
                }
                val mkRes = ExternalTools.runProcess(
                    listOf(toolChain.magickPath!!, imgFile.absolutePath, "-quality", "95", workJpg.absolutePath)
                )
                if (!mkRes.isSuccess || !workJpg.exists()) {
                    return null to "HEIC 转 JPG 失败: ${mkRes.combinedOutput}"
                }
            } else {
                imgFile.copyTo(workJpg, overwrite = true)
            }

            // 步骤 C：在拼接【之前】把原图 EXIF/GPS/ICC 全量克隆到 JPG + 补写网图缺失的 EXIF 拍摄时间 + 写入 MotionPhoto V1+V2 XMP！
            val xmpArgs = mutableListOf(
                "-overwrite_original",
                "-TagsFromFile", imgFile.absolutePath,
                "-all:all",
            )
            if (rt != null && !rt.sourceHadEmbeddedCaptureTime) {
                val exifStr = rt.localTime.toExifString()
                val tzStr = LocalDateTimeParts.formatTzOffset(rt.tzOffsetMinutes)
                xmpArgs += listOf(
                    "-EXIF:DateTimeOriginal=$exifStr",
                    "-EXIF:CreateDate=$exifStr",
                    "-EXIF:ModifyDate=$exifStr",
                    "-EXIF:OffsetTimeOriginal=$tzStr",
                    "-EXIF:OffsetTimeDigitized=$tzStr",
                    "-EXIF:OffsetTime=$tzStr",
                )
            }
            xmpArgs += MotionPhotoSpec.buildExifToolXmpArgs(mp4Len)
            xmpArgs += workJpg.absolutePath

            val xmpRes = ExternalTools.runExifTool(toolChain.exifToolPath!!, xmpArgs)
            if (!xmpRes.isSuccess) {
                return null to "写入动态照片 XMP 失败: ${xmpRes.combinedOutput}"
            }

            // 步骤 D：二进制拼接 [JPG] + [MP4]
            val jpgBytes = workJpg.readBytes()
            FileOutputStream(finalMotionJpg).use { fos ->
                fos.write(jpgBytes)
                fos.write(mp4Bytes)
            }

            // 步骤 E：拼接完成后，强制把成品文件的修改日期与创建日期同步为推断出的历史时间！（绝不再跑 ExifTool！）
            if (rt != null) {
                ExternalTools.setFileTimestamps(finalMotionJpg, rt.localTime, rt.tzOffsetMinutes)
            }
            val timeNote = rt?.let { "${it.localTime.toDisplayString()} (${it.detail})" } ?: "无历史时间"
            return finalMotionJpg to "动态照片合成成功 (内嵌 ${mp4Len / 1024} KB) | $timeNote"
        } catch (e: Exception) {
            return null to "实况合成异常: ${e.message}"
        } finally {
            if (workJpg.exists()) workJpg.delete()
            if (workMp4.exists()) workMp4.delete()
        }
    }

    /** 3. HEIC 照片转保真 JPG（保留全量 EXIF/GPS/Display P3 色彩配置并对齐时间戳） */
    private suspend fun convertHeicToJpg(
        task: MigrationTaskItem,
        outputDir: File,
        toolChain: ToolChainStatus,
    ): Pair<File?, String> {
        val outFile = File(outputDir, task.outputFileName)
        val rt = task.resolvedTime

        return try {
            if (!toolChain.hasMagick || !toolChain.hasExifTool) {
                return null to "HEIC 转 JPG 需要 ImageMagick 与 ExifTool"
            }
            val mkRes = ExternalTools.runProcess(
                listOf(toolChain.magickPath!!, task.primaryFile.absolutePath, "-quality", "95", outFile.absolutePath)
            )
            if (!mkRes.isSuccess || !outFile.exists()) {
                return null to "HEIC 转 JPG 失败: ${mkRes.combinedOutput}"
            }
            val args = mutableListOf(
                "-overwrite_original",
                "-TagsFromFile", task.primaryFile.absolutePath,
                "-all:all",
            )
            if (rt != null && !rt.sourceHadEmbeddedCaptureTime) {
                val exifStr = rt.localTime.toExifString()
                val tzStr = LocalDateTimeParts.formatTzOffset(rt.tzOffsetMinutes)
                args += listOf(
                    "-EXIF:DateTimeOriginal=$exifStr",
                    "-EXIF:CreateDate=$exifStr",
                    "-EXIF:ModifyDate=$exifStr",
                    "-EXIF:OffsetTimeOriginal=$tzStr",
                )
            }
            args += outFile.absolutePath
            ExternalTools.runExifTool(toolChain.exifToolPath!!, args)

            if (rt != null) {
                ExternalTools.setFileTimestamps(outFile, rt.localTime, rt.tzOffsetMinutes)
            }
            val timeNote = rt?.let { "${it.localTime.toDisplayString()} (${it.detail})" } ?: "无历史时间"
            outFile to "HEIC → JPG 完成 | $timeNote"
        } catch (e: Exception) {
            null to "HEIC 转换异常: ${e.message}"
        }
    }

    // ==================== 配对与 5 级时间兜底辅助 ====================

    private data class PairingMeta(
        val contentId: String?,
        val exifDateRaw: String?,
        val appleKeysDateRaw: String?,
    )

    private suspend fun batchInspectForPairing(
        exifToolPath: String,
        files: List<File>,
    ): Map<String, PairingMeta> {
        val map = mutableMapOf<String, PairingMeta>()
        for (chunk in files.chunked(200)) {
            val args = listOf(
                "-json", "-q", "-api", "QuickTimeUTC",
                "-ContentIdentifier",
                "-DateTimeOriginal",
                "-CreateDate",
                "-Keys:CreationDate",
            ) + chunk.map { it.absolutePath }

            val cmd = ExternalTools.runExifTool(exifToolPath, args)
            if (cmd.stdout.isBlank()) continue

            runCatching {
                val arr = lenientJson.parseToJsonElement(cmd.stdout).jsonArray
                for (elem in arr) {
                    val obj = elem.jsonObject
                    val src = obj["SourceFile"]?.jsonPrimitive?.contentOrNull ?: continue
                    val key = File(src).canonicalPath.lowercase()
                    map[key] = PairingMeta(
                        contentId = obj["ContentIdentifier"]?.jsonPrimitive?.contentOrNull,
                        exifDateRaw = obj["DateTimeOriginal"]?.jsonPrimitive?.contentOrNull
                            ?: obj["CreateDate"]?.jsonPrimitive?.contentOrNull,
                        appleKeysDateRaw = obj["CreationDate"]?.jsonPrimitive?.contentOrNull,
                    )
                }
            }
        }
        return map
    }

    /** 统一走共享核心模块 TimestampResolver 的 5 级兜底链（彻底防范 BUG-001！） */
    private fun resolvePairTimestamp(
        imgFile: File?,
        vidFile: File?,
        metaMap: Map<String, PairingMeta>,
        tzOffsetMinutes: Int,
    ): ResolvedTimestamp? {
        val imgMeta = imgFile?.let { metaMap[it.canonicalPath.lowercase()] }
        val vidMeta = vidFile?.let { metaMap[it.canonicalPath.lowercase()] }

        // 用纯 Kotlin Mp4BoxPatcher 毫秒级读出视频容器的 mvhd UTC 与苹果 Keys 时间（就算没装 ExifTool 也能读出！）
        var mvhdUtc: Long? = null
        var binaryAppleDate: String? = null
        if (vidFile != null) {
            runCatching {
                FileRandomAccessByteStore(vidFile, readOnly = true).use { store ->
                    val info = Mp4BoxPatcher.inspect(store)
                    mvhdUtc = info.mvhdCreationUtcEpochSeconds
                    binaryAppleDate = info.appleCreationDateRaw
                }
            }
        }

        val mtimes = listOfNotNull(imgFile, vidFile).map { f ->
            LocalDateTimeParts.fromUtcEpochSeconds(f.lastModified() / 1_000L, tzOffsetMinutes)
        }

        return TimestampResolver.resolve(
            TimestampResolver.TimeEvidence(
                fileName = (imgFile ?: vidFile)?.name ?: "",
                imageExifDateRaw = imgMeta?.exifDateRaw,
                videoAppleCreationDateRaw = vidMeta?.appleKeysDateRaw ?: binaryAppleDate,
                videoMvhdUtcEpochSeconds = mvhdUtc,
                sourceFileModifiedTimes = mtimes,
                defaultTzOffsetMinutes = tzOffsetMinutes,
                offsetDuplicateSeconds = false,
            )
        )
    }
}
