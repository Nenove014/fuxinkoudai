package com.fengshao.school.data.local

/**
 * 统一输入校验/清洗工具：金额、时间、教务地址等输入只走这里，避免各页面各写一套规则。
 */
object InputSanitizers {

    private val AMOUNT_RE = Regex("""^\d+(\.\d{1,2})?$""")
    private val TIME_RE = Regex("""^([01]?\d|2[0-3]):[0-5]\d$""")
    private val PHONE_RE = Regex("""^1\d{10}$""")

    /** 金额输入清洗：仅保留数字与第一个小数点；前导小数点补 0，小数最多 2 位，整数最多 maxIntDigits 位 */
    fun sanitizeAmount(raw: String, maxIntDigits: Int = 6): String {
        val filtered = raw.filter { it.isDigit() || it == '.' }
        val dot = filtered.indexOf('.')
        return if (dot < 0) {
            filtered.take(maxIntDigits)
        } else {
            val intPart = filtered.substring(0, dot).take(maxIntDigits).ifBlank { "0" }
            val dec = filtered.substring(dot + 1).filter { it.isDigit() }.take(2)
            "$intPart.$dec"
        }
    }

    /** 金额格式校验：必须为 123 或 123.4 / 123.45，拒绝 ".5"、"10."、"1.2.3" 等形态 */
    fun isValidAmount(raw: String): Boolean = AMOUNT_RE.matches(raw.trim())

    /** 手机号格式校验：11 位、1 开头（电费/洗衣机登录共用） */
    fun isValidPhone(raw: String): Boolean = PHONE_RE.matches(raw.trim())

    /** 时间输入清洗（HH:mm）：仅数字与冒号，最多 5 位 */
    fun sanitizeTime(raw: String): String = raw.filter { it.isDigit() || it == ':' }.take(5)

    /** 时间格式校验：接受 H:mm 或 HH:mm（00:00 ~ 23:59） */
    fun isValidTime(raw: String): Boolean = TIME_RE.matches(raw.trim())

    /** 是否为本机/内网/链路本地地址（用于禁止把教务地址填成内网或回环） */
    fun isPrivateHost(host: String): Boolean {
        val h = host.trim().lowercase().removePrefix("[").removeSuffix("]")
        if (h == "localhost" || h == "::1" || h == "0:0:0:0:0:0:0:1") return true
        if (h.startsWith("127.") || h.startsWith("10.") || h.startsWith("192.168.") ||
            h.startsWith("169.254.") || h.startsWith("0.")
        ) return true
        if (Regex("""^172\.(1[6-9]|2\d|3[01])\.""").containsMatchIn(h)) return true
        if (h.startsWith("fc") || h.startsWith("fd") || h.startsWith("fe80:")) return true
        return false
    }
}
