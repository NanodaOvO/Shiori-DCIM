package io.github.nanodaovo.shioridcim.core.engine.mp4

import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile

/**
 * ============================================================================
 * Android 手机端基于 RandomAccessFile 的零拷贝文件随机读写器
 *
 * 作用：在小米手机授予所有文件访问权限（MANAGE_EXTERNAL_STORAGE）后，
 * 直接原地修改 `/sdcard/DCIM/...` 下 4K 视频的 `mvhd/tkhd/mdhd` 拍摄时间字节！
 * ============================================================================
 */
class FileRandomAccessByteStore(
    file: File,
    readOnly: Boolean = false,
) : RandomAccessByteStore, Closeable {

    private val raf = RandomAccessFile(file, if (readOnly) "r" else "rw")

    override val length: Long
        get() = raf.length()

    override fun readAt(offset: Long, buffer: ByteArray, dstOffset: Int, len: Int): Int {
        if (offset < 0 || offset >= raf.length()) return 0
        raf.seek(offset)
        val n = raf.read(buffer, dstOffset, len)
        return if (n < 0) 0 else n
    }

    override fun writeAt(offset: Long, data: ByteArray) {
        raf.seek(offset)
        raf.write(data)
    }

    override fun close() {
        raf.close()
    }
}
