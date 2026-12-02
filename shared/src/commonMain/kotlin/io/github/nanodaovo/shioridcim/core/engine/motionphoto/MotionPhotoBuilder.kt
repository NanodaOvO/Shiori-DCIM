package io.github.nanodaovo.shioridcim.core.engine.motionphoto

/**
 * ============================================================================
 * Android 动态照片（Google Motion Photo V1 + V2）拼装工具
 *
 * 【核心规范提醒】
 * 1. 动态照片本质是：[标准 JPG 字节（头部包含 Motion Photo XMP）] + [完整 MP4 字节直接拼在 JPG 尾部]。
 * 2. 必须严格按以下顺序操作：
 *    ① 先生成最终内嵌 MP4，量出它的精确字节数 `mp4ByteLength`（差 1 字节都播不出来）；
 *    ② 在拼接【之前】，把 `mp4ByteLength` 写进 JPG 的 XMP（同时写 V1 MicroVideo + V2 Container:Directory 兼容主流 Android / Google 相册）；
 *    ③ 把 JPG 和 MP4 二进制拼接成 `MVIMG_xxx.jpg`；
 *    ④ 拼接【之后】只能改文件系统的 mtime/CreationTime，绝对不能再对成品跑 ExifTool（否则会截断尾部视频）！
 * ============================================================================
 */
object MotionPhotoSpec {

    /**
     * 生成传给 ExifTool 的 Motion Photo V1 + V2 双标准 XMP 参数列表
     *
     * @param mp4ByteLength 内嵌 MP4 文件的精确字节长度
     */
    fun buildExifToolXmpArgs(mp4ByteLength: Long): List<String> {
        require(mp4ByteLength > 0L) { "内嵌 MP4 字节长度必须大于 0" }
        return listOf(
            // V1 兼容标签（旧版 Android 相册 / Google Photos）
            "-XMP-GCamera:MicroVideo=1",
            "-XMP-GCamera:MicroVideoVersion=1",
            "-XMP-GCamera:MicroVideoOffset=$mp4ByteLength",
            "-XMP-GCamera:MicroVideoPresentationTimestampUs=0",
            // V2 标准标签（Android 通用动态照片标准）
            "-XMP-GCamera:MotionPhoto=1",
            "-XMP-GCamera:MotionPhotoVersion=1",
            "-XMP-GCamera:MotionPhotoPresentationTimestampUs=0",
            "-XMP-Container:Directory=[{Item={Mime=image/jpeg,Semantic=Primary}},{Item={Length=$mp4ByteLength,Mime=video/mp4,Padding=0,Semantic=MotionPhoto}}]",
        )
    }

    /**
     * 生成兼容主流 Android 相册的动态照片文件名（加上 MVIMG_ 前缀，避免重复叠加前缀）
     */
    fun buildMotionPhotoFileName(sourceBaseName: String): String {
        return if (sourceBaseName.startsWith("MVIMG_", ignoreCase = true)) {
            "$sourceBaseName.jpg"
        } else {
            "MVIMG_$sourceBaseName.jpg"
        }
    }
}
