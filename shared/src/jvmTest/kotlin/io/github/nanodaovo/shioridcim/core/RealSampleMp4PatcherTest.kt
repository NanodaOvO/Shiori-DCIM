package io.github.nanodaovo.shioridcim.core

import io.github.nanodaovo.shioridcim.core.domain.LocalDateTimeParts
import io.github.nanodaovo.shioridcim.core.engine.mp4.FileRandomAccessByteStore
import io.github.nanodaovo.shioridcim.core.engine.mp4.Mp4BoxPatcher
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * ============================================================================
 * 真实样本冒烟测试（JVM 端）：
 * 如果本机 M0 样本目录里存在真实的标准日期/时间格式 .MP4 或 iPhone .MOV，
 * 自动复制到临时文件（绝不触碰原文件！）验证我们的纯 Kotlin `Mp4BoxPatcher`
 * 能否在真实视频上毫秒级读出 GPS/时间并完成零复制原位修改！
 * ============================================================================
 */
class RealSampleMp4PatcherTest {

    @Test
    fun testInspectAndPatchRealSamplesIfPresent() {
        // Gradle 在 :shared 子模块跑测试时工作目录通常是 MediaTimeFixer/shared，向上找一层定位到 m0_verify
        val candidatesRoot = listOf(
            File("../m0_verify/samples"),
            File("m0_verify/samples"),
        ).firstOrNull { it.exists() } ?: return

        // 1. 验证读取真实 iPhone .MOV 的苹果拍摄时间与 GPS
        val iosMov = File(candidatesRoot, "2_ios_mov").listFiles()
            ?.firstOrNull { it.extension.equals("mov", ignoreCase = true) }
        if (iosMov != null) {
            FileRandomAccessByteStore(iosMov, readOnly = true).use { store ->
                val info = Mp4BoxPatcher.inspect(store)
                assertTrue(info.isValidMp4, "应正确识别真实 iPhone MOV")
                assertNotNull(info.mvhdCreationUtcEpochSeconds, "应读出 mvhd 时间")
                assertNotNull(info.appleCreationDateRaw, "应读出苹果带时区拍摄时间")
                assertNotNull(info.location, "应读出 iPhone MOV 内嵌 GPS 经纬度")
                assertTrue(info.patchableHeaderBoxCount >= 3)
            }
        }

        // 2. 验证对标准日期/时间格式命名但丢时间的真实 .MP4 进行临时副本原位修补（零字节增减）
        val standardNamedMp4 = File(candidatesRoot, "1_filename_fix").listFiles()
            ?.firstOrNull { it.extension.equals("mp4", ignoreCase = true) }
        if (standardNamedMp4 != null) {
            val tmpCopy = Files.createTempFile("mtf_patch_test_", ".mp4").toFile()
            try {
                standardNamedMp4.copyTo(tmpCopy, overwrite = true)
                val originalLen = tmpCopy.length()
                val targetUtc = LocalDateTimeParts(2026, 10, 28, 10, 30, 36).toUtcEpochSeconds(8 * 60)

                val startNs = System.nanoTime()
                FileRandomAccessByteStore(tmpCopy, readOnly = false).use { store ->
                    val res = Mp4BoxPatcher.patchCreationTimeInPlace(store, targetUtc)
                    assertTrue(res.success, res.message)
                    assertTrue(res.patchedBoxes >= 1)

                    val verify = Mp4BoxPatcher.inspect(store)
                    assertEquals(targetUtc, verify.mvhdCreationUtcEpochSeconds)
                }
                val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
                println("[RealSampleMp4PatcherTest] 原位修补真实 MP4 (${standardNamedMp4.name}) 耗时: ${elapsedMs}ms")
                assertEquals(originalLen, tmpCopy.length(), "原位修补严禁改变文件总字节数")
            } finally {
                tmpCopy.delete()
            }
        }
    }
}
