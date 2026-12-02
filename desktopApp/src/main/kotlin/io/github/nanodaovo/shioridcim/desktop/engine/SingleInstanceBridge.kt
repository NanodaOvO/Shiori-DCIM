package io.github.nanodaovo.shioridcim.desktop.engine

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.UUID

/**
 * ============================================================================
 * M4.3.2 桌面端单实例本机回环唤醒通道（零 C 盘写入，锁文件存放在 `<dataRoot>/tmp/`）
 *
 * 当 Shiori DCIM 已打开时，用户在资源管理器再次右键菜单点击某个照片或文件夹：
 * 1. 新拉起的短命进程读取 `instance.lock` 并将带鉴权 token 的 `DesktopLaunchIntent` 发往已运行窗口；
 * 2. 已运行窗口立刻置顶并自动切页载入目标路径，短命进程瞬间退出，绝不重复打开第二个窗口！
 * ============================================================================
 */
object SingleInstanceBridge {

    @Serializable
    private data class InstanceLockInfo(
        val port: Int,
        val token: String,
        val pid: Long = ProcessHandle.current().pid(),
    )

    private val json = Json { ignoreUnknownKeys = true }

    fun defaultLockFile(): File = File(DesktopAppPaths.tempDir(), "instance.lock")

    /**
     * 尝试把启动意图转发给已运行的桌面实例；返回 true 表示已成功移交（当前进程可直接退出）
     */
    fun tryForwardToRunningInstance(
        intent: DesktopLaunchIntent,
        lockFile: File = defaultLockFile(),
    ): Boolean {
        if (!lockFile.exists() || !lockFile.isFile) return false
        val info = runCatching {
            json.decodeFromString<InstanceLockInfo>(lockFile.readText(StandardCharsets.UTF_8))
        }.getOrNull() ?: return false

        return runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(InetAddress.getByName("127.0.0.1"), info.port), 600)
                socket.soTimeout = 1_500
                val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8))
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))
                writer.write(info.token)
                writer.newLine()
                writer.write(json.encodeToString(intent))
                writer.newLine()
                writer.flush()
                reader.readLine()?.trim() == "OK"
            }
        }.getOrDefault(false)
    }

    /**
     * 启动本机 `127.0.0.1` 守护监听端口，接收来自资源管理器右键菜单的唤醒指令
     */
    class Listener(
        private val lockFile: File = defaultLockFile(),
        private val onIntentReceived: (DesktopLaunchIntent) -> Unit,
    ) {
        private val token = UUID.randomUUID().toString()
        @Volatile
        private var serverSocket: ServerSocket? = null
        private var workerThread: Thread? = null

        fun start(): Int? {
            return runCatching {
                val ss = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
                serverSocket = ss
                lockFile.parentFile?.mkdirs()
                lockFile.writeText(
                    json.encodeToString(InstanceLockInfo(port = ss.localPort, token = token)),
                    StandardCharsets.UTF_8,
                )
                val t = Thread({
                    while (!ss.isClosed) {
                        try {
                            val client = ss.accept()
                            handleClient(client)
                        } catch (_: Exception) {
                            if (ss.isClosed) break
                        }
                    }
                }, "shiori-single-instance").apply {
                    isDaemon = true
                    start()
                }
                workerThread = t
                ss.localPort
            }.getOrNull()
        }

        private fun handleClient(client: Socket) {
            runCatching {
                client.use { sock ->
                    sock.soTimeout = 1_500
                    val reader = BufferedReader(InputStreamReader(sock.getInputStream(), StandardCharsets.UTF_8))
                    val writer = BufferedWriter(OutputStreamWriter(sock.getOutputStream(), StandardCharsets.UTF_8))
                    val receivedToken = reader.readLine()?.trim().orEmpty()
                    val payloadLine = reader.readLine()?.trim().orEmpty()
                    if (receivedToken != token || payloadLine.isBlank()) {
                        writer.write("DENIED\n")
                        writer.flush()
                        return
                    }
                    val intent = json.decodeFromString<DesktopLaunchIntent>(payloadLine)
                    writer.write("OK\n")
                    writer.flush()
                    onIntentReceived(intent)
                }
            }
        }

        fun stop() {
            runCatching { serverSocket?.close() }
            serverSocket = null
            runCatching {
                if (lockFile.exists()) {
                    val existing = runCatching {
                        json.decodeFromString<InstanceLockInfo>(lockFile.readText(StandardCharsets.UTF_8))
                    }.getOrNull()
                    if (existing == null || existing.token == token) {
                        lockFile.delete()
                    }
                }
            }
        }
    }
}
