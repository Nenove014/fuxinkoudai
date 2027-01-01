package com.fengshao.school.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.fengshao.school.MainActivity

/** Widget 点击链路：根区域打开 App；课程区打开课程详情（deep link extras） */
object WidgetClicks {

    const val ACTION_OPEN_COURSE = "com.fengshao.school.widget.OPEN_COURSE"
    const val EXTRA_COURSE_KEY = "com.fengshao.school.widget.EXTRA_COURSE_KEY"

    /** 取件码快捷小组件点击：值为 "pinduoduo" / "taobao" */
    const val EXTRA_OPEN_PICKUP = "com.fengshao.school.widget.EXTRA_OPEN_PICKUP"

    /** 点击小组件直接打开课程页右侧抽屉指定栏（0 课表 / 1 通知 / 2 德育分 / 3 洞察 / … / 9 抖音 / 10 豆包） */
    const val EXTRA_OPEN_DRAWER = "com.fengshao.school.widget.EXTRA_OPEN_DRAWER"

    private const val RC_OPEN_APP = 1001
    private const val RC_OPEN_COURSE_BASE = 2000

    private val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

    /** 打开课程表 App（切到课程页并定位当前日期） */
    fun openApp(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            RC_OPEN_APP,
            Intent(context, MainActivity::class.java)
                .setAction(Intent.ACTION_MAIN)
                .putExtra("goto", "course")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            FLAGS,
        )

    /** 打开指定课程详情：用 data URI 区分不同课程，避免 hashCode 冲突导致串课 */
    fun openCourse(context: Context, courseKey: String): PendingIntent =
        PendingIntent.getActivity(
            context,
            RC_OPEN_COURSE_BASE,
            Intent(context, MainActivity::class.java)
                .setAction(ACTION_OPEN_COURSE)
                .setData(
                    android.net.Uri.Builder()
                        .scheme("fxt")
                        .authority("course")
                        .appendPath(courseKey)
                        .build()
                )
                .putExtra(EXTRA_COURSE_KEY, courseKey)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            FLAGS,
        )
}
