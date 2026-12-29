package com.yiyan.qiyin.data

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelFileDescriptor
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import moe.shizuku.server.IRemoteProcess
import moe.shizuku.server.IShizukuService
import rikka.shizuku.Shizuku

data class ShizukuStatus(
    val supported: Boolean = false,
    val installed: Boolean = false,
    val running: Boolean = false,
    val authorized: Boolean = false,
)

data class BodianKwmFile(val name: String, val size: Long, val mtime: Long)

data class KwmConvertResult(
    val sourceName: String,
    val outputName: String? = null,
    val outputPath: String? = null,
    val format: String = "",
    val sizeBytes: Long = 0,
    /** 从 KWM 头部解析出的资源 ID，用来按 ID 取封面 / 歌词 */
    val resourceId: String = "",
    val sourceDeleted: Boolean = false,
    val warning: String? = null,
    val error: String? = null,
)

/**
 * Shizuku 读取波点音乐下载目录并解密 `.kwm`。
 *
 * Android 11+ 即使有「所有文件访问」也进不去别的应用的 Android/data，
 * 所以通过 Shizuku 以 shell（uid 2000）身份代读；目录写死，只接受纯文件名。
 * 解密在原生侧流式完成：`cat` 输出的字节经 32 字节循环 XOR 后直接写入 Qiyin/bodian。
 */
object ShizukuKwm {
    const val BODIAN_MUSIC_DIR = "/storage/emulated/0/Android/data/cn.wenyu.bodian/files/BodianMusic/music"

    /** Shizuku App 的包名是 privileged.api；权限名前缀才是 manager，两者别混 */
    private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    private const val REQUEST_CODE = 4207
    private const val MAX_SHELL_OUTPUT = 4 * 1024 * 1024
    private const val COPY_BUFFER = 64 * 1024

    private val LIST_SCRIPT = listOf(
        "dir=\"\$1\"",
        "if [ ! -d \"\$dir\" ]; then echo '波点音乐下载目录不存在' >&2; exit 3; fi",
        "cd \"\$dir\" || exit 4",
        "for f in *.kwm; do",
        "  [ -f \"\$f\" ] || continue",
        "  stat -c '%s\t%Y\t%n' \"./\$f\" 2>/dev/null || true",
        "done",
        "exit 0",
    ).joinToString("\n")

    private const val CAT_SCRIPT = "exec /system/bin/cat \"\$1\""

    private val DELETE_SCRIPT = listOf(
        "if [ ! -f \"\$1\" ]; then echo '文件不存在或已被删除' >&2; exit 4; fi",
        "rm \"\$1\"",
    ).joinToString("\n")

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var pendingPermission: ((Boolean) -> Unit)? = null

    @Volatile
    private var listenerRegistered = false

    private val permissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode != REQUEST_CODE) return@OnRequestPermissionResultListener
        val cb = pendingPermission
        pendingPermission = null
        cb?.invoke(grantResult == PackageManager.PERMISSION_GRANTED)
    }

    fun register(context: Context) {
        appContext = context.applicationContext
        ensureListener()
    }

    private fun ensureListener() {
        if (listenerRegistered) return
        runCatching {
            Shizuku.addRequestPermissionResultListener(permissionListener)
            listenerRegistered = true
        }
    }

    private fun isPackageInstalled(): Boolean {
        val ctx = appContext ?: return false
        return try {
            @Suppress("DEPRECATION")
            ctx.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun status(): ShizukuStatus {
        var running = false
        var authorized = false
        try {
            running = Shizuku.pingBinder()
            if (running) {
                authorized = Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
            }
        } catch (_: Throwable) {
            running = false
            authorized = false
        }
        // binder 活着就说明 Shizuku 必然装着；包可见性被系统限制时也不会误报「未安装」
        val installed = isPackageInstalled() || running
        return ShizukuStatus(
            supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N,
            installed = installed,
            running = running,
            authorized = authorized,
        )
    }

    fun requestPermission(onResult: (Boolean) -> Unit) {
        try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
                onResult(false)
                return
            }
            if (!status().installed) {
                onResult(false)
                return
            }
            if (!Shizuku.pingBinder()) {
                onResult(false)
                return
            }
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                onResult(true)
                return
            }
            ensureListener()
            pendingPermission = onResult
            Shizuku.requestPermission(REQUEST_CODE)
        } catch (_: Throwable) {
            pendingPermission = null
            onResult(false)
        }
    }

    /** 列出波点下载目录里的 .kwm（按修改时间倒序） */
    fun listMusic(): List<BodianKwmFile> {
        requireService()
        val res = execShell(LIST_SCRIPT, BODIAN_MUSIC_DIR)
        if (res.exitCode != 0) {
            val msg = res.stderr.ifBlank {
                if (res.exitCode == 3) "波点音乐下载目录不存在" else "读取目录失败（exit ${res.exitCode}）"
            }
            throw IllegalStateException(msg)
        }
        val entries = ArrayList<BodianKwmFile>()
        res.stdout.lineSequence().forEach { line ->
            if (line.isBlank()) return@forEach
            val t1 = line.indexOf('\t')
            if (t1 <= 0) return@forEach
            val t2 = line.indexOf('\t', t1 + 1)
            if (t2 <= t1 + 1) return@forEach
            val size = line.substring(0, t1).trim().toLongOrNull() ?: return@forEach
            val mtime = line.substring(t1 + 1, t2).trim().toLongOrNull() ?: return@forEach
            var name = line.substring(t2 + 1)
            if (name.startsWith("./")) name = name.substring(2)
            if (!isValidKwmName(name)) return@forEach
            entries.add(BodianKwmFile(name, size, mtime))
        }
        return entries.sortedWith(compareByDescending<BodianKwmFile> { it.mtime }.thenByDescending { it.name })
    }

    /**
     * 解密单个 .kwm 到 outDir；结果成功落盘后才按 deleteSource 决定是否删源。
     * 阻塞 IO，调用方需放在 IO 线程。
     */
    fun convert(
        sourceName: String,
        outDir: File,
        deleteSource: Boolean,
        expectedSize: Long = 0L,
        onProgress: (Float) -> Unit = {},
    ): KwmConvertResult {
        if (!isValidKwmName(sourceName)) return KwmConvertResult(sourceName, error = "非法文件名")
        if (!outDir.exists() && !outDir.mkdirs()) return KwmConvertResult(sourceName, error = "无法创建输出目录")

        val tmp = File(outDir, ".tmp_${UUID.randomUUID()}.kwm")
        var proc: RemoteProc? = null
        val errRef = AtomicReference("")
        try {
            proc = startShell(CAT_SCRIPT, "$BODIAN_MUSIC_DIR/$sourceName")
            val errThread = Thread {
                try {
                    proc.error().use { errRef.set(readAll(it, MAX_SHELL_OUTPUT).toString(Charsets.UTF_8)) }
                } catch (_: Throwable) {
                    // 错误流读不到不影响主流程
                }
            }
            errThread.start()

            var written = 0L
            var resourceId = ""
            var sniffHead: ByteArray
            proc.output().use { input ->
                val head = ByteArray(KwmCodec.HEADER_SIZE)
                val got = readFully(input, head)
                if (got < KwmCodec.HEADER_SIZE) {
                    val exit = proc.waitFor()
                    errThread.join(1000)
                    val err = errRef.get().trim()
                    throw KwmCodec.KwmException(err.ifBlank { "文件太小，不像是 KWM 音频（exit $exit）" })
                }
                val info = KwmCodec.parseHeader(head)
                resourceId = info.resourceId
                val sniff = ByteArrayOutputStream(4096)
                var audioOffset = 0L
                val buf = ByteArray(COPY_BUFFER)
                FileOutputStream(tmp).use { out ->
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        if (n == 0) continue
                        KwmCodec.decryptChunk(buf, n, info.mask, audioOffset)
                        if (sniff.size() < 4096) {
                            val take = minOf(4096 - sniff.size(), n)
                            sniff.write(buf, 0, take)
                        }
                        out.write(buf, 0, n)
                        written += n
                        audioOffset += n
                        if (expectedSize > 0) {
                            val ratio = (KwmCodec.HEADER_SIZE + audioOffset).toFloat() / expectedSize.toFloat()
                            onProgress(ratio.coerceIn(0f, 1f))
                        }
                    }
                }
                sniffHead = sniff.toByteArray()
            }
            val exit = proc.waitFor()
            errThread.join(3000)
            if (exit != 0) {
                throw IllegalStateException("读取失败：${errRef.get().trim().ifBlank { "exit $exit" }}")
            }
            if (written <= 0) throw KwmCodec.KwmException("KWM 里没有音频数据")
            val sniffed = KwmCodec.sniffFormat(sniffHead)
            if (sniffed.isEmpty()) {
                throw KwmCodec.KwmException("解出来的内容不是可识别的音频（文件可能损坏）")
            }
            val base = KwmCodec.outputBaseName(sourceName)
            val target = uniqueTarget(outDir, base, sniffed)
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = false)
                tmp.delete()
            }
            var deleted = false
            var warning: String? = null
            if (deleteSource) {
                try {
                    deleteSourceFile(sourceName)
                    deleted = true
                } catch (t: Throwable) {
                    warning = "源文件删除失败：${friendlyError(t)}"
                }
            }
            onProgress(1f)
            return KwmConvertResult(
                sourceName = sourceName,
                outputName = target.name,
                outputPath = target.absolutePath,
                format = sniffed,
                sizeBytes = target.length(),
                resourceId = resourceId,
                sourceDeleted = deleted,
                warning = warning,
            )
        } catch (t: Throwable) {
            tmp.delete()
            return KwmConvertResult(sourceName, error = friendlyError(t))
        } finally {
            runCatching { proc?.destroy() }
        }
    }

    private fun deleteSourceFile(name: String) {
        requireService()
        val res = execShell(DELETE_SCRIPT, "$BODIAN_MUSIC_DIR/$name")
        if (res.exitCode != 0) {
            throw IllegalStateException(res.stderr.ifBlank { "删除失败（exit ${res.exitCode}）" })
        }
    }

    private fun uniqueTarget(dir: File, base: String, ext: String): File {
        var f = File(dir, "$base.$ext")
        var i = 2
        while (f.exists()) {
            f = File(dir, "$base ($i).$ext")
            i++
        }
        return f
    }

    // ==================== Shizuku 进程 / 工具 ====================

    private data class ShellResult(val exitCode: Int, val stdout: String, val stderr: String)

    private fun requireService(): IShizukuService {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            throw IllegalStateException("系统版本过低：Shizuku 需要 Android 7.0 及以上")
        }
        if (!isPackageInstalled() && !Shizuku.pingBinder()) throw IllegalStateException("未安装 Shizuku")
        if (!Shizuku.pingBinder()) throw IllegalStateException("Shizuku 服务未运行，请先启动 Shizuku")
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            throw SecurityException("尚未在 Shizuku 中授权本应用")
        }
        val binder = Shizuku.getBinder() ?: throw IllegalStateException("Shizuku 服务未运行，请先启动 Shizuku")
        return IShizukuService.Stub.asInterface(binder)
    }

    private fun startShell(script: String, arg: String): RemoteProc {
        val service = requireService()
        val cmd = arrayOf("/system/bin/sh", "-c", script, "sh", arg)
        return RemoteProc(service.newProcess(cmd, null, null))
    }

    private fun execShell(script: String, arg: String): ShellResult {
        val proc = startShell(script, arg)
        val errRef = AtomicReference("")
        val errThread = Thread {
            try {
                proc.error().use { errRef.set(readAll(it, MAX_SHELL_OUTPUT).toString(Charsets.UTF_8)) }
            } catch (_: Throwable) {
                // 忽略
            }
        }
        try {
            errThread.start()
            val stdout = proc.output().use { readAll(it, MAX_SHELL_OUTPUT).toString(Charsets.UTF_8) }
            val exit = proc.waitFor()
            errThread.join(3000)
            return ShellResult(exit, stdout, errRef.get().trim())
        } finally {
            proc.destroy()
        }
    }

    private fun readAll(input: InputStream, limit: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(COPY_BUFFER)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            if (n == 0) continue
            if (out.size() + n > limit) throw IllegalStateException("命令输出过大")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun readFully(input: InputStream, buf: ByteArray): Int {
        var off = 0
        while (off < buf.size) {
            val n = input.read(buf, off, buf.size - off)
            if (n < 0) break
            if (n == 0) continue
            off += n
        }
        return off
    }

    private fun isValidKwmName(name: String): Boolean {
        if (name.isEmpty() || name.length > 255) return false
        if (name == "." || name == "..") return false
        if (name.contains('/') || name.contains('\\') || name.contains('\u0000')) return false
        return name.endsWith(".kwm")
    }

    private fun friendlyError(t: Throwable): String {
        var cur: Throwable? = t
        while (cur != null) {
            val msg = cur.message
            if (!msg.isNullOrBlank()) return msg
            cur = cur.cause
        }
        return "Shizuku 操作失败"
    }

    /** 对 IRemoteProcess 的最小包装，等价于官方 ShizukuRemoteProcess 的流处理部分 */
    private class RemoteProc(private val remote: IRemoteProcess) {
        fun output(): InputStream = ParcelFileDescriptor.AutoCloseInputStream(remote.getInputStream())
        fun error(): InputStream = ParcelFileDescriptor.AutoCloseInputStream(remote.getErrorStream())
        fun waitFor(): Int = remote.waitFor()
        fun destroy() {
            runCatching { remote.destroy() }
        }
    }
}
