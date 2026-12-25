package com.fengshao.school.data.log

import android.content.Context
import android.os.SystemClock
import android.util.Log as AndroidLog
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * 应用统一日志：
 * - 同时写 Android Logcat 与内部按天日志文件（files/logs/yyyy-MM-dd.log），进程被杀后仍可追溯当天记录。
 * - 任何业务模块都可以继续用 `Log.i(tag, msg)` 的习惯，通过导入别名接入（import ... AppLog as Log）。
 * - 附带全局未捕获异常记录，保证崩溃栈也会落到当天日志里。
 */
object AppLog {

    private val lock = Any()
    private val timeFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")
    private val dayFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private const val KEEP_DAYS = 7L
    private const val DEDUPE_WINDOW_MS = 2000L
    private val recentAt = HashMap<String, Long>()
    private val recentCount = HashMap<String, Int>()

    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        if (appContext != null) return
        val app = context.applicationContext
        appContext = app
        runCatching {
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching { e("Crash", "uncaught thread=${thread.name} msg=${throwable.message}", throwable) }
                previous?.uncaughtException(thread, throwable)
            }
        }
        Thread { runCatching { cleanOldLogs() } }.start()
    }

    private fun logDir(): File? {
        val ctx = appContext ?: return null
        return File(ctx.filesDir, "logs").apply { if (!exists()) mkdirs() }
    }

    fun logFileFor(date: LocalDate): File? = logDir()?.let { File(it, "${date.format(dayFmt)}.log") }

    fun todayFile(): File? = logFileFor(LocalDate.now())

    private fun write(level: String, tag: String, msg: String, tr: Throwable?) {
        val priority = when (level) {
            "V" -> AndroidLog.VERBOSE
            "D" -> AndroidLog.DEBUG
            "W" -> AndroidLog.WARN
            "E" -> AndroidLog.ERROR
            else -> AndroidLog.INFO
        }
        val detail = if (tr == null) msg else "$msg\n${AndroidLog.getStackTraceString(tr)}"
        val key = "$level|$tag|$msg"
        val now = SystemClock.elapsedRealtime()
        synchronized(lock) {
            val last = recentAt[key]
            val repeat = if (last != null && now - last in 0..DEDUPE_WINDOW_MS) {
                (recentCount[key] ?: 1) + 1
            } else {
                1
            }
            recentAt[key] = now
            recentCount[key] = repeat
            if (recentAt.size > 256) {
                val it = recentAt.entries.iterator()
                while (it.hasNext()) {
                    if (now - it.next().value > 60_000L) it.remove()
                }
                if (recentAt.size > 256) {
                    recentAt.clear()
                    recentCount.clear()
                }
            }
            // 同一级别/标签/内容 2 秒内重复：保留第 1 次与之后的第 11、21…次，中间重复折叠
            if (repeat > 1 && repeat < 11) return
            if (repeat >= 11 && (repeat - 1) % 10 != 0) return
            val note = if (repeat > 1) "（相同日志 2s 内重复第 $repeat 次）" else ""
            runCatching { AndroidLog.println(priority, tag, detail + note) }
            val line = "${LocalDateTime.now().format(timeFmt)} $level/$tag: $detail$note\n"
            runCatching { todayFile()?.appendText(line, Charsets.UTF_8) }
        }
    }

    fun v(tag: String, msg: String) = write("V", tag, msg, null)
    fun d(tag: String, msg: String) = write("D", tag, msg, null)
    fun i(tag: String, msg: String) = write("I", tag, msg, null)
    fun w(tag: String, msg: String, tr: Throwable? = null) = write("W", tag, msg, tr)
    fun e(tag: String, msg: String, tr: Throwable? = null) = write("E", tag, msg, tr)

    /** 结构化事件：event=xxx key=value key=value，便于后续按字段 grep 或汇总 */
    fun event(tag: String, event: String, vararg fields: Pair<String, Any?>) {
        val body = fields
            .filter { it.second != null && it.second.toString().isNotEmpty() }
            .joinToString(" ") { "${it.first}=${it.second}" }
        write("I", tag, if (body.isEmpty()) "event=$event" else "event=$event $body", null)
    }

    fun read(file: File): String = runCatching {
        if (file.exists()) file.readText(Charsets.UTF_8) else ""
    }.getOrDefault("")

    private fun cleanOldLogs() {
        val cutoff = LocalDate.now().minusDays(KEEP_DAYS)
        val dir = logDir() ?: return
        dir.listFiles()?.forEach { f ->
            val date = runCatching { LocalDate.parse(f.name.removeSuffix(".log"), dayFmt) }.getOrNull()
            if (date != null && date.isBefore(cutoff)) runCatching { f.delete() }
        }
    }
}
