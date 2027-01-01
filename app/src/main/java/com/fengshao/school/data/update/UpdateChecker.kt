package com.fengshao.school.data.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import com.fengshao.school.i18n.I18n
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/** 一个 GitHub Release 里我们关心的字段。 */
data class UpdateInfo(
    /** 去掉前缀 v 的版本号，如 1.2.0 */
    val version: String,
    /** Release 标题，取不到就退回 tag */
    val title: String,
    /** Release 说明正文（Markdown 原文） */
    val notes: String,
    /** 浏览器可打开的发布页 */
    val pageUrl: String,
    /** 直连 APK（有这个就优先给直接下载） */
    val apkUrl: String?,
    /** 是否比当前安装的版本新 */
    val newer: Boolean,
)

/**
 * 检查更新：读 GitHub 的 releases/latest。
 *
 * 用 `/releases/latest` 而不是列表接口 —— 它本身就排除了 draft 和 prerelease，
 * 不会把测试版推给普通用户。
 */
class UpdateChecker(
    private val apiBase: String = "https://api.github.com",
    // 更新仓库：如仓库名变更，改这里的两处常量即可。
    private val owner: String = OWNER,
    private val repo: String = REPO,
    private val currentVersion: String,
) {

    private val http get() = sharedClient

    suspend fun check(): Result<UpdateInfo> = withContext(Dispatchers.IO) {
        if (!UPDATE_ENABLED) return@withContext Result.failure(IOException(I18n.tri("暂未开放在线更新", "Online update is not available", "ยังไม่เปิดให้ตรวจสอบอัปเดตออนไลน์")))
        val request = Request.Builder()
            .url("$apiBase/repos/$owner/$repo/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "fuxinkoudai-android/$currentVersion")
            .build()
        val response = try {
            http.newCall(request).execute()
        } catch (e: IOException) {
            return@withContext Result.failure(IOException(I18n.tri("网络连接失败，请检查网络后重试", "Network error. Check your connection and try again.", "เครือข่ายขัดข้อง โปรดตรวจสอบการเชื่อมต่อแล้วลองใหม่")))
        }
        response.use { resp ->
            // 尚未发布 Release 时 GitHub 返回 404：按当前已是最新版本处理
            if (resp.code == 404) {
                return@withContext Result.success(
                    UpdateInfo(
                        version = currentVersion,
                        title = "",
                        notes = "",
                        pageUrl = "https://github.com/$owner/$repo/releases",
                        apkUrl = null,
                        newer = false,
                    )
                )
            }
            if (!resp.isSuccessful) {
                val msg = when (resp.code) {
                    403, 429 -> I18n.tri("请求太频繁，请稍后再试", "Too many requests. Try again later.", "คำขอถี่เกินไป โปรดลองใหม่ภายหลัง")
                    else -> I18n.tri("GitHub 返回 ${resp.code}", "GitHub returned ${resp.code}", "GitHub ตอบกลับ ${resp.code}")
                }
                return@withContext Result.failure(IOException(msg))
            }
            val body = resp.body?.string().orEmpty()
            return@withContext runCatching {
                val json = JSONObject(body)
                val tag = json.optString("tag_name").ifBlank { json.optString("name") }
                val version = normalizeVersion(tag)
                if (version.isBlank()) throw IOException(I18n.tri("版本号无法识别", "Unrecognized version number", "ไม่รู้จักหมายเลขเวอร์ชัน"))
                UpdateInfo(
                    version = version,
                    title = json.optString("name").ifBlank { "福信口袋 $version" },
                    notes = json.optString("body").trim(),
                    pageUrl = json.optString("html_url").ifBlank { "https://github.com/$owner/$repo/releases" },
                    apkUrl = json.optJSONArray("assets")
                        ?.let { assets ->
                            (0 until assets.length())
                                .map { assets.getJSONObject(it) }
                                .firstOrNull { it.optString("name").endsWith(".apk", ignoreCase = true) }
                                ?.optString("browser_download_url")
                                ?.takeIf { it.isNotBlank() }
                        },
                    newer = isNewer(version, currentVersion),
                )
            }.recoverCatching { e ->
                throw IOException(e.message?.takeIf { it.contains("版本") || it.contains("version", true) } ?: I18n.tri("版本信息解析失败", "Failed to parse release info", "แยกวิเคราะห์ข้อมูลเวอร์ชันไม่สำเร็จ"))
            }
        }
    }

    companion object {
        /** 复用一个连接池/线程池，避免每次检查都新建 OkHttpClient */
        private val sharedClient: OkHttpClient by lazy {
            com.fengshao.school.data.net.NetworkCore.client.newBuilder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .build()
        }

        /** 在线更新总开关 */
        const val UPDATE_ENABLED = true

        /** GitHub 账户与仓库名（仓库改名时只改这两行） */
        const val OWNER = "Nenove014"
        const val REPO = "fuxinkoudai"

        /** "v1.2.0" / "1.2.0-beta" -> "1.2.0" */
        fun normalizeVersion(raw: String): String =
            raw.trim().removePrefix("v").removePrefix("V")
                .takeWhile { it.isDigit() || it == '.' }
                .trimEnd('.')

        /**
         * 语义化比较：逐段比数字，缺的段按 0 算，所以 1.3 比 1.2.9 新。
         * 解析不出来时退回 false（宁可漏报，也不给用户推一个假更新）。
         */
        fun isNewer(candidate: String, current: String): Boolean {
            val a = candidate.split('.').map { it.toIntOrNull() ?: return false }
            val b = current.split('.').map { it.toIntOrNull() ?: return false }
            for (i in 0 until maxOf(a.size, b.size)) {
                val x = a.getOrElse(i) { 0 }
                val y = b.getOrElse(i) { 0 }
                if (x != y) return x > y
            }
            return false
        }
    }
}
