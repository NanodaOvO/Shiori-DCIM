package io.github.nanodaovo.shioridcim.core.engine.mp4

import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile

/**
 * ============================================================================
 * Windows (JVM) 端基于 RandomAccessFile 的零拷贝文件随机读写器
 *
 * 作用：直接把磁盘上的 MP4/MOV 视频接入共享引擎 `Mp4BoxPatcher`，
 * 无论视频是 10MB 还是 10GB，都只读写 moov 里的那几个字节，毫秒级生效且零额外空间占用！
 * ============================================================================
 */
class FileRandomAccessByteStore(
    file: File,
    readOnly: Boolean = false,
) : RandomAccessByteStore, Closeable {

    // "r" = 只读体检模式；"rw" = 原位修补模式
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
