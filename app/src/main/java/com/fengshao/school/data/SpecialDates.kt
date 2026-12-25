package com.fengshao.school.data

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * 毕业 / 生日等纪念日计算与文案。
 * 首页头部、主题页预览、桌面倒计时小组件共用同一套逻辑，保证三处显示一致。
 */
object SpecialDates {

    const val DEFAULT_SCHOOL = "福建信息职业技术学院"

    /** 离毕业还有多少天（0=今天，负数=已过，null=未设置） */
    fun daysUntilGraduation(epochDay: Long, today: LocalDate = LocalDate.now()): Long? =
        if (epochDay <= 0L) null else ChronoUnit.DAYS.between(today, LocalDate.ofEpochDay(epochDay))

    /** 距离下一次生日还有多少天（当天 0；只取月日，年份不影响；null=未设置） */
    fun daysUntilBirthday(epochDay: Long, today: LocalDate = LocalDate.now()): Long? {
        if (epochDay <= 0L) return null
        val b = LocalDate.ofEpochDay(epochDay)
        val next = nextBirthday(b.monthValue, b.dayOfMonth, today)
        return ChronoUnit.DAYS.between(today, next)
    }

    /** 下一次生日日期（今年已过则取明年；2/29 在平年按 2/28 处理） */
    fun nextBirthday(month: Int, day: Int, today: LocalDate = LocalDate.now()): LocalDate {
        val thisYear = runCatching { LocalDate.of(today.year, month, day) }
            .getOrElse { LocalDate.of(today.year, 2, 28) }
        if (!thisYear.isBefore(today)) return thisYear
        return runCatching { LocalDate.of(today.year + 1, month, day) }
            .getOrElse { LocalDate.of(today.year + 1, 2, 28) }
    }

    fun graduationCaption(epochDay: Long, today: LocalDate = LocalDate.now()): String {
        if (epochDay <= 0L) return "预计毕业：未设置"
        val g = LocalDate.ofEpochDay(epochDay)
        val days = ChronoUnit.DAYS.between(today, g)
        return when {
            days > 0 -> "预计毕业：${g.year}年${g.monthValue}月${g.dayOfMonth}日 · 还有 $days 天"
            days == 0L -> "预计毕业：${g.monthValue}月${g.dayOfMonth}日 · 就是今天 🎓"
            else -> "已于 ${g.year}年${g.monthValue}月${g.dayOfMonth}日 毕业"
        }
    }

    fun birthdayCaption(epochDay: Long, today: LocalDate = LocalDate.now()): String {
        if (epochDay <= 0L) return "生日：未设置"
        val days = daysUntilBirthday(epochDay, today) ?: return "生日：未设置"
        return if (days == 0L) "今天是你的生日 🎂"
        else "距离生日还有 $days 天 · ${birthdayShort(epochDay)}"
    }

    /** "6月30日" */
    fun birthdayShort(epochDay: Long): String {
        val b = LocalDate.ofEpochDay(epochDay)
        return "${b.monthValue}月${b.dayOfMonth}日"
    }

    /** "2029年06月30日" */
    fun fullDateText(epochDay: Long): String {
        if (epochDay <= 0L) return ""
        val d = LocalDate.ofEpochDay(epochDay)
        return "${d.year}年%02d月%02d日".format(d.monthValue, d.dayOfMonth)
    }

    /** 顶部名称下方文案：按用户选的模式解析（weather/custom/graduation/birthday） */
    fun captionFor(
        mode: String,
        customMotto: String,
        weatherLine: String?,
        graduationDay: Long,
        birthdayDay: Long,
        today: LocalDate = LocalDate.now(),
    ): String = when (mode) {
        "custom" -> customMotto.ifBlank { weatherLine.orEmpty() }
        "graduation" -> graduationCaption(graduationDay, today)
        "birthday" -> birthdayCaption(birthdayDay, today)
        else -> weatherLine.orEmpty()
    }
}
