package com.fengshao.school.data.log

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.fengshao.school.BuildConfig
import com.fengshao.school.data.local.ElecReading
import com.fengshao.school.data.local.ElecUsageStore
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.TimeZone

/**
 * 导出当天使用日志到公共「下载」目录，方便普通用户直接通过文件管理找到并发给开发者。
 *
 * 导出内容不只是 logcat，还包含：应用版本/包名/签名、设备与系统、网络/电量、相关第三方 App 版本、
 * 当天 AppLog 持久化日志、以及本进程当天的 logcat 快照（闭源模块与系统组件日志也在其中）。
 */
object LogExporter {

    data class Result(
        val ok: Boolean,
        val path: String = "",
        val fileName: String = "",
        val error: String = "",
        val needsStoragePermission: Boolean = false,
    )

    private const val MAX_APP_LOG_BYTES = 3_500_000
    private const val MAX_LOGCAT_BYTES = 1_500_000

    private const val SECRET_FIELDS =
        "password|passwd|pwd|id_token|idToken|token|authorization|smscode|sms_code|captchaCode|authCode|wxCode|openid|unionid|session|sessionId|phone|mobile|account|username|userName|studentId|roomVerify"
    private val jsonSecret = Regex(
        "(?i)\"($SECRET_FIELDS)\"\\s*:\\s*\"[^\"]*\""
    )
    private val querySecret = Regex(
        "(?i)\\b($SECRET_FIELDS)=([^&\\s\"']+)"
    )
    private val headerSecret = Regex(
        "(?im)^(.*(?:authorization|x-id-token|cookie|set-cookie)\\s*:\\s*).+$"
    )

    fun exportToday(context: Context): Result {
        val app = context.applicationContext
        val now = LocalDateTime.now()
        val date = now.toLocalDate()
        val stamp = now.format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
        val fileName = "fuxinkoudai-log-$stamp.txt"
        return try {
            AppLog.i("LogExport", "开始导出当天日志 date=$date fileName=$fileName")
            val content = buildReport(app, date, now)
            val bytes = content.toByteArray(Charsets.UTF_8)
            val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                writeToDownloads(app, fileName, bytes)
            } else {
                if (ContextCompat.checkSelfPermission(app, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
                    PackageManager.PERMISSION_GRANTED
                ) {
                    return Result(
                        ok = false,
                        error = "需要存储权限才能保存日志到「下载」文件夹",
                        needsStoragePermission = true,
                    )
                }
                writeLegacy(app, fileName, bytes)
            }
            AppLog.i("LogExport", "导出完成 ok=${result.ok} path=${result.path} error=${result.error}")
            result
        } catch (e: Exception) {
            AppLog.e("LogExport", "导出失败: ${e.javaClass.simpleName}: ${e.message}", e)
            Result(ok = false, error = e.message ?: "导出失败")
        }
    }

    private fun buildReport(context: Context, date: LocalDate, now: LocalDateTime): String {
        val sb = StringBuilder()
        sb.appendLine("福信口袋 使用日志")
        sb.appendLine("========================================")
        sb.appendLine("导出时间：${now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))}")
        sb.appendLine("日志日期：$date")
        sb.appendLine("日志来源：AppLog 持久化文件 + 本进程 logcat 快照")
        sb.appendLine("说明：日志带本地完整日期时间；密码/token/授权头已自动脱敏；分享前仍请自行检查个人路径等信息；导出大小上限 6 MB，超大时省略中间部分并保留摘要与最近日志。")
        sb.appendLine("应用版本：${BuildConfig.VERSION_NAME} (versionCode ${BuildConfig.VERSION_CODE}) · ${BuildConfig.BUILD_TYPE}")
        sb.appendLine("包名：${context.packageName}")
        sb.appendLine("安装来源：${runCatching { context.packageManager.getInstallerPackageName(context.packageName) }.getOrNull() ?: "未知"}")
        sb.appendLine("应用签名 MD5：${signatureMd5(context)}")
        sb.appendLine("设备：${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})")
        sb.appendLine("系统：Android ${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}")
        sb.appendLine("语言/地区：${Locale.getDefault()} · 时区：${TimeZone.getDefault().id}")
        sb.appendLine("网络：${networkSummary(context)}")
        sb.appendLine("电量：${batterySummary(context)}")
        val file = AppLog.logFileFor(date)
        sb.appendLine("当天日志文件：${file?.absolutePath ?: "（不可用）"} · ${file?.length() ?: 0} bytes")
        sb.appendLine()
        sb.appendLine("相关应用版本：")
        for ((pkg, label) in listOf(
            "com.tencent.mm" to "微信",
            "com.zhishan.washer" to "悠生活",
            "com.newcapec.mobile.ncp" to "完美校园",
            "com.eg.android.AlipayGphone" to "支付宝",
        )) {
            sb.appendLine("- $label ($pkg)：${appDetail(context, pkg)}")
        }
        sb.appendLine()
        sb.appendLine("主题媒体文件（仅内部文件名/大小/修改时间）：")
        val themeFiles = themeMediaFiles(context)
        if (themeFiles.isEmpty()) {
            sb.appendLine("- 无")
        } else {
            val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
            themeFiles.forEach { f ->
                val mtime = LocalDateTime.ofInstant(Instant.ofEpochMilli(f.lastModified()), ZoneId.systemDefault()).format(fmt)
                sb.appendLine("- ${f.name} · ${f.length()} B · $mtime")
            }
        }
        sb.appendLine()
        sb.appendLine("电费读数记录（本机，仅脱敏统计，不含账号/房间）：")
        sb.appendLine(electricUsageSummary(context))
        sb.appendLine()
        val appLogRaw = AppLog.read(file ?: File(""))
        val logcatRaw = logcatSnapshot()
        sb.appendLine("================ 零、日志摘要 ================")
        sb.appendLine(buildSummary(appLogRaw, logcatRaw))
        sb.appendLine()
        sb.appendLine("================ 一、当天应用日志（00:00 至今） ================")
        val appLog = clipText(redact(appLogRaw), MAX_APP_LOG_BYTES, "应用日志")
        sb.appendLine(appLog.ifBlank { "（今天暂无应用日志）" })
        if (sb.isNotEmpty() && sb[sb.length - 1] != '\n') sb.appendLine()
        sb.appendLine()
        sb.appendLine("================ 二、系统 logcat 快照（本应用进程，仅当天） ================")
        sb.appendLine(clipText(redact(logcatRaw), MAX_LOGCAT_BYTES, "logcat 快照"))
        return sb.toString()
    }

    private fun clipText(text: String, maxBytes: Int, what: String): String {
        val bytes = text.toByteArray(Charsets.UTF_8)
        if (bytes.size <= maxBytes) return text
        val headBudget = minOf(262_144, maxBytes / 5)
        val tailBudget = maxBytes - headBudget - 512
        var headEnd = headBudget
        while (headEnd > 0 && bytes[headEnd - 1] != '\n'.code.toByte()) headEnd--
        val head = if (headEnd > 0) String(bytes, 0, headEnd, Charsets.UTF_8)
        else String(bytes, 0, headBudget, Charsets.UTF_8)
        var tailStart = bytes.size - tailBudget
        while (tailStart < bytes.size && bytes[tailStart] != '\n'.code.toByte()) tailStart++
        if (tailStart < bytes.size) tailStart++
        val tail = String(bytes, tailStart, bytes.size - tailStart, Charsets.UTF_8)
        return "$head\n...（$what 过大，已省略中间 ${bytes.size - headBudget - tailBudget} 字节，保留开头与最近日志）...\n$tail"
    }

    private fun electricUsageSummary(context: Context): String {
        val prefs = runCatching { context.getSharedPreferences("elec_usage", Context.MODE_PRIVATE) }.getOrNull()
            ?: return "- 无"
        val map = runCatching { JSONObject(prefs.getString("usage_by_scope", "{}").orEmpty()) }.getOrNull()
            ?: return "- 无"
        if (map.length() == 0) return "- 无"
        val now = System.currentTimeMillis()
        val fmt = DateTimeFormatter.ofPattern("MM-dd HH:mm")
        val sb = StringBuilder()
        var idx = 0
        for (key in map.keys()) {
            val arr = map.optJSONArray(key) ?: continue
            if (arr.length() == 0) continue
            val readings = ArrayList<ElecReading>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val q = o.optDouble("q", Double.NaN)
                if (!q.isNaN() && q > 0.0) readings.add(ElecReading(o.optLong("t"), q))
            }
            if (readings.isEmpty()) continue
            readings.sortBy { it.at }
            val stats = ElecUsageStore.computeStats(readings, now)
            idx++
            val daysText = stats.days.joinToString(" ") { d ->
                val v = d.used?.let { "%.2f".format(it) } ?: "--"
                "${d.date.monthValue}/${d.date.dayOfMonth}=$v"
            }
            val recent = readings.takeLast(12).joinToString(" ") { r ->
                "${Instant.ofEpochMilli(r.at).atZone(ZoneId.systemDefault()).format(fmt)}=%.2f".format(r.qty)
            }
            sb.appendLine("- 记录组 #$idx：读数 ${readings.size} 条；${fmt.format(Instant.ofEpochMilli(readings.first().at).atZone(ZoneId.systemDefault()))} ~ ${fmt.format(Instant.ofEpochMilli(readings.last().at).atZone(ZoneId.systemDefault()))}")
            sb.appendLine("  近7天：$daysText（均量 ${stats.avg7?.let { "%.2f".format(it) } ?: "--"}；可用天数 ${stats.daysLeft?.let { "%.1f".format(it) } ?: "--"}；本月已用 ${stats.monthUsed?.let { "%.2f".format(it) } ?: "--"}）")
            sb.appendLine("  最近读数(${readings.takeLast(12).size})：$recent")
        }
        return sb.toString().trimEnd().ifBlank { "- 无" }
    }

    /** 错误/警告摘要：按标签聚合、高频模式 Top、最近错误列表，方便先看重点再翻全文 */
    private fun buildSummary(appLog: String, logcat: String): String {
        val sb = StringBuilder()
        val header = Regex("^(\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}\\.\\d{3}) ([VDIWE])/([^:]+): (.*)$")
        val levelCount = linkedMapOf("V" to 0, "D" to 0, "I" to 0, "W" to 0, "E" to 0)
        val errorByTag = HashMap<String, Int>()
        val warnByTag = HashMap<String, Int>()
        val errorPatterns = HashMap<String, Pair<Int, String>>()
        val warnPatterns = HashMap<String, Pair<Int, String>>()
        val recentErrors = ArrayDeque<String>()
        var firstTime: String? = null
        var lastTime: String? = null
        for (line in appLog.lineSequence()) {
            val m = header.matchEntire(line) ?: continue
            val time = m.groupValues[1]
            val lv = m.groupValues[2]
            val tag = m.groupValues[3]
            val msg = m.groupValues[4]
            levelCount[lv] = (levelCount[lv] ?: 0) + 1
            if (firstTime == null) firstTime = time
            lastTime = time
            if (lv == "E" || lv == "W") {
                val byTag = if (lv == "E") errorByTag else warnByTag
                byTag[tag] = (byTag[tag] ?: 0) + 1
                val norm = msg
                    .replace(Regex("[0-9a-fA-F]{8,}"), "<ID>")
                    .replace(Regex("\\d+"), "<N>")
                    .take(160)
                val key = "$tag | $norm"
                val patterns = if (lv == "E") errorPatterns else warnPatterns
                val old = patterns[key]
                patterns[key] = ((old?.first ?: 0) + 1) to (old?.second ?: msg.take(140))
                if (lv == "E") {
                    recentErrors.addLast("$time E/$tag: ${msg.take(180)}")
                    if (recentErrors.size > 10) recentErrors.removeFirst()
                }
            }
        }
        val total = levelCount.values.sum()
        sb.appendLine("应用日志：${total} 条（V=${levelCount["V"]} D=${levelCount["D"]} I=${levelCount["I"]} W=${levelCount["W"]} E=${levelCount["E"]}）")
        sb.appendLine("时间范围：${firstTime ?: "无"} ~ ${lastTime ?: "无"}")
        sb.appendLine("错误标签：${formatTagCounts(errorByTag)}")
        sb.appendLine("警告标签：${formatTagCounts(warnByTag)}")
        val topErrors = errorPatterns.entries.sortedByDescending { it.value.first }.take(10)
        if (topErrors.isNotEmpty()) {
            sb.appendLine("高频错误 Top ${topErrors.size}：")
            topErrors.forEachIndexed { i, e ->
                sb.appendLine("  ${i + 1}. [${e.value.first}] ${e.key.substringBefore(" | ")}: ${e.value.second}")
            }
        }
        val topWarns = warnPatterns.entries.sortedByDescending { it.value.first }.take(5)
        if (topWarns.isNotEmpty()) {
            sb.appendLine("高频警告 Top ${topWarns.size}：")
            topWarns.forEachIndexed { i, e ->
                sb.appendLine("  ${i + 1}. [${e.value.first}] ${e.key.substringBefore(" | ")}: ${e.value.second}")
            }
        }
        if (recentErrors.isNotEmpty()) {
            sb.appendLine("最近错误（最多 10 条）：")
            recentErrors.forEach { sb.appendLine("  - $it") }
        }
        val logcatLines = logcat.lineSequence().count { it.isNotBlank() }
        val fatalLines = logcat.lineSequence().count {
            it.contains("FATAL EXCEPTION") || it.contains("AndroidRuntime") && it.contains(" E ")
        }
        sb.appendLine("系统 logcat 快照：$logcatLines 行（FATAL/AndroidRuntime E 行=$fatalLines，完整内容见第二节）")
        return sb.toString().trimEnd()
    }

    private fun formatTagCounts(map: Map<String, Int>): String =
        if (map.isEmpty()) "无"
        else map.entries.sortedByDescending { it.value }.take(12).joinToString("，") { "${it.key}=${it.value}" }

    internal fun redact(text: String): String = text
        .replace(jsonSecret) { m -> "\"${m.groupValues[1]}\":\"***\"" }
        .replace(querySecret, "$1=***")
        .replace(headerSecret) { m -> "${m.groupValues[1]}***" }

    private fun signatureMd5(context: Context): String = runCatching {
        val pm = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
        }
        val certs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners ?: info.signingInfo?.signingCertificateHistory
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        }
        val bytes = certs?.firstOrNull()?.toByteArray() ?: return@runCatching ""
        MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it) }
    }.getOrDefault("读取失败")

    private fun themeMediaFiles(context: Context): List<File> {
        val prefixes = listOf(
            "profile_cover", "profile_avatar", "drawer_bg",
            "page_bg_", "splash_image", "splash_cache",
        )
        return runCatching {
            context.filesDir.listFiles()
                ?.filter { f -> f.isFile && prefixes.any { f.name.startsWith(it) } }
                ?.sortedBy { it.name }
                .orEmpty()
        }.getOrDefault(emptyList())
    }

    private fun appVersion(context: Context, pkg: String): String = runCatching {
        val info = context.packageManager.getPackageInfo(pkg, 0)
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
        "${info.versionName ?: "?"} ($code)"
    }.getOrDefault("未安装")

    /** 任意包的签名证书 MD5（用于判断宿主 App 是否为官方签名 / 是否被改包、分身） */
    private fun packageSigMd5(context: Context, pkg: String): String = runCatching {
        val pm = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES)
        }
        val certs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners ?: info.signingInfo?.signingCertificateHistory
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        }
        val bytes = certs?.firstOrNull()?.toByteArray() ?: return@runCatching "?"
        MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it) }
    }.getOrDefault("?")

    /** 版本 + 签名 MD5 + uid/用户号（用户号≠0 表示装在系统分身/多开空间，微信支付易判包名/环境不一致） */
    private fun appDetail(context: Context, pkg: String): String = runCatching {
        val pm = context.packageManager
        val info = pm.getPackageInfo(pkg, 0)
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
        val sig = packageSigMd5(context, pkg)
        val uid = runCatching { pm.getPackageUid(pkg, 0) }.getOrDefault(-1)
        val user = if (uid >= 0) uid / 100000 else -1
        "${info.versionName ?: "?"} ($code) · 签名MD5 $sig · uid $uid（用户$user）"
    }.getOrDefault("未安装")

    private fun networkSummary(context: Context): String = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return@runCatching "未知"
        val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val transport = when {
            caps == null -> "无活动网络"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WiFi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "移动网络"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "以太网"
            else -> "其他"
        }
        "$transport · 计量=${cm.isActiveNetworkMetered}"
    }.getOrDefault("未知")

    private fun batterySummary(context: Context): String = runCatching {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        if (level >= 0 && scale > 0) "${level * 100 / scale}%" else "未知"
    }.getOrDefault("未知")

    private fun logcatSnapshot(): String {
        val pid = android.os.Process.myPid()
        val today = LocalDate.now().format(DateTimeFormatter.ofPattern("MM-dd"))
        val attempts = listOf(
            arrayOf("logcat", "-d", "-v", "threadtime", "--pid=$pid"),
            arrayOf("logcat", "-d", "-v", "threadtime"),
        )
        for (args in attempts) {
            val text = runCatching { runLogcat(args, pid, today) }.getOrNull()
            if (!text.isNullOrBlank()) return text
        }
        return "（未读取到 logcat 快照）"
    }

    /** 读取 logcat 并只保留当天、本进程的日志（fallback 时按 pid 列过滤），最多保留最近 4000 行；连续相同内容折叠 */
    private fun runLogcat(args: Array<String>, pid: Int, today: String): String {
        val process = ProcessBuilder(*args).redirectErrorStream(true).start()
        val keep = ArrayDeque<String>()
        val pidPattern = Regex("^\\d{2}-\\d{2}\\s+\\d{2}:\\d{2}:\\d{2}\\.\\d+\\s+$pid\\s+")
        val payloadPattern = Regex("^\\d{2}-\\d{2}\\s+\\d{2}:\\d{2}:\\d{2}\\.\\d+\\s+\\d+\\s+\\d+\\s+")
        val filteredByPid = args.any { it.startsWith("--pid=") }
        var keepLine = false
        var lastPayload = ""
        var lastLine = ""
        var repeat = 0
        fun push(line: String) {
            keep.addLast(line)
            if (keep.size > 4000) keep.removeFirst()
        }
        fun flushRepeat() {
            if (repeat == 2) {
                push(lastLine)
            } else if (repeat > 2) {
                val prefix = lastLine.take(19)
                push("$prefix（上一行连续重复 ${repeat - 1} 次，已折叠，最后出现于 ${lastLine.take(18)}）")
            }
            repeat = 0
        }
        process.inputStream.bufferedReader().useLines { lines ->
            for (line in lines) {
                val isHeader = line.length >= 18 && line[2] == '-' && line[5] == ' ' && line[8] == ':'
                if (isHeader) {
                    val sameDay = line.startsWith(today)
                    keepLine = sameDay && (filteredByPid || pidPattern.containsMatchIn(line))
                    if (keepLine) {
                        val payload = line.replaceFirst(payloadPattern, "")
                        if (payload == lastPayload) {
                            repeat++
                            lastLine = line
                        } else {
                            flushRepeat()
                            lastPayload = payload
                            lastLine = line
                            repeat = 1
                            push(line)
                        }
                    }
                } else if (keepLine) {
                    flushRepeat()
                    lastPayload = ""
                    push(line)
                }
            }
        }
        flushRepeat()
        process.waitFor()
        return keep.joinToString("\n")
    }

    private fun writeToDownloads(context: Context, fileName: String, bytes: ByteArray): Result {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("无法在下载目录创建文件")
        try {
            resolver.openOutputStream(uri)?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: throw IllegalStateException("无法写入下载目录")
            val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
        val publicPath = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            fileName,
        ).absolutePath
        return Result(ok = true, path = publicPath, fileName = fileName)
    }

    private fun writeLegacy(context: Context, fileName: String, bytes: ByteArray): Result {
        val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        if (!dir.exists()) dir.mkdirs()
        val file = File(dir, fileName)
        file.writeBytes(bytes)
        runCatching {
            MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf("text/plain"), null)
        }
        return Result(ok = true, path = file.absolutePath, fileName = fileName)
    }
}
