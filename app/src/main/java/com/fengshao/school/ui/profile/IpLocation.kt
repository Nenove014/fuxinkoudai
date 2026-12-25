package com.fengshao.school.ui.profile

import android.content.Context
import com.fengshao.school.i18n.I18n
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.Charset

/** IP 属地查询：结果内存缓存 + SharedPreferences 缓存 24 小时，多源兜底，失败时由界面回退默认值 */
internal object IpLocation {
    private const val TTL_MS = 24 * 60 * 60 * 1000L
    private const val PREFS = "ip_location"
    private const val FAIL_TTL_MS = 10 * 60 * 1000L

    @Volatile
    private var cached: String? = null

    @Volatile
    private var lastFailAt = 0L

    fun cached(context: Context): String {
        cached?.let { return it }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val ts = prefs.getLong("ts", 0L)
        val value = prefs.getString("value", null).orEmpty()
        if (value.isNotBlank() && System.currentTimeMillis() - ts < TTL_MS) {
            cached = value
            return value
        }
        return ""
    }

    /** 同步查询（在 IO 线程调用）：有有效缓存直接返回，否则依次请求多个公开 IP 接口 */
    fun fetchIfNeeded(context: Context): String {
        val hit = cached(context)
        if (hit.isNotBlank()) return hit
        // 失败负缓存 10 分钟，离线时避免每次进入页面都重试外网请求
        if (System.currentTimeMillis() - lastFailAt < FAIL_TTL_MS) return ""
        // 任何第三方接口都可能返回 200 的 HTML/劫持页/脚本错误页，解析异常必须全部吞掉，
        // 否则会冲出 withContext 直接把 App 崩掉。
        val value = runCatching {
            fetchFromPconline()
                ?: fetchFromIpWho()
                ?: fetchFromIpInfo()
                ?: fetchFromIpSb()
                ?: ""
        }.getOrDefault("")
        if (value.isBlank()) lastFailAt = System.currentTimeMillis()
        if (value.isNotBlank()) {
            cached = value
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("value", value)
                .putLong("ts", System.currentTimeMillis())
                .apply()
        }
        return value
    }

    private fun get(url: String, charset: Charset = Charsets.UTF_8): String? = runCatching {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 2500
            readTimeout = 2500
            requestMethod = "GET"
            setRequestProperty("User-Agent", "Mozilla/5.0")
            setRequestProperty("Accept", "application/json,text/plain,*/*")
        }
        try {
            if (conn.responseCode !in 200..299) return@runCatching null
            val bytes = conn.inputStream.use { it.readBytes() }
            String(bytes, charset)
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    /** 太平洋网络 IP 接口（国内可达，返回中文省份，GBK 编码） */
    private fun fetchFromPconline(): String? = runCatching {
        val body = get("https://whois.pconline.com.cn/ipJson.jsp?json=true", Charset.forName("GBK")) ?: return@runCatching null
        val start = body.indexOf('{')
        val end = body.lastIndexOf('}')
        if (start < 0 || end <= start) return@runCatching null
        val json = JSONObject(body.substring(start, end + 1))
        val pro = json.optString("pro").trim().removeSuffix("省")
        if (pro.isNotBlank()) return@runCatching pro
        val city = json.optString("city").trim().removeSuffix("市")
        city.ifBlank { null }
    }.getOrNull()

    /** ipwho.is（支持 IPv6，海外可达） */
    private fun fetchFromIpWho(): String? = runCatching {
        val body = get("https://ipwho.is/") ?: return@runCatching null
        val json = JSONObject(body)
        if (!json.optBoolean("success", true)) return@runCatching null
        normalizeRegion(json.optString("region").trim(), json.optString("country").trim())
    }.getOrNull()

    /** ipinfo.io */
    private fun fetchFromIpInfo(): String? = runCatching {
        val body = get("https://ipinfo.io/json") ?: return@runCatching null
        val json = JSONObject(body)
        normalizeRegion(json.optString("region").trim(), json.optString("country").trim())
    }.getOrNull()

    /** ip.sb */
    private fun fetchFromIpSb(): String? = runCatching {
        val body = get("https://api.ip.sb/geoip") ?: return@runCatching null
        val json = JSONObject(body)
        normalizeRegion(json.optString("region").trim(), json.optString("country").trim())
    }.getOrNull()

    private fun normalizeRegion(region: String, country: String): String? {
        if (region.isBlank() && country.isBlank()) return null
        if (I18n.currentLang() != "zh") return region.ifBlank { country }
        PROVINCE_ZH[region]?.let { return it }
        COUNTRY_ZH[country]?.let { if (region.isBlank()) return it }
        return region.ifBlank { COUNTRY_ZH[country] ?: country }
    }

    private val PROVINCE_ZH = mapOf(
        "Beijing" to "北京", "Tianjin" to "天津", "Shanghai" to "上海", "Chongqing" to "重庆",
        "Hebei" to "河北", "Shanxi" to "山西", "Liaoning" to "辽宁", "Jilin" to "吉林",
        "Heilongjiang" to "黑龙江", "Jiangsu" to "江苏", "Zhejiang" to "浙江", "Anhui" to "安徽",
        "Fujian" to "福建", "Jiangxi" to "江西", "Shandong" to "山东", "Henan" to "河南",
        "Hubei" to "湖北", "Hunan" to "湖南", "Guangdong" to "广东", "Hainan" to "海南",
        "Sichuan" to "四川", "Guizhou" to "贵州", "Yunnan" to "云南", "Shaanxi" to "陕西",
        "Gansu" to "甘肃", "Qinghai" to "青海", "Taiwan" to "台湾", "Inner Mongolia" to "内蒙古",
        "Guangxi" to "广西", "Tibet" to "西藏", "Ningxia" to "宁夏", "Xinjiang" to "新疆",
        "Hong Kong" to "香港", "Macau" to "澳门",
    )

    private val COUNTRY_ZH = mapOf(
        "China" to "中国", "Taiwan" to "台湾", "Hong Kong" to "香港", "Macau" to "澳门",
        "United States" to "美国", "Japan" to "日本", "South Korea" to "韩国",
        "Singapore" to "新加坡", "Malaysia" to "马来西亚", "Thailand" to "泰国",
    )
}
