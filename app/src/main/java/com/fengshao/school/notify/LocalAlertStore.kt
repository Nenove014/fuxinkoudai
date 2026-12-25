package com.fengshao.school.notify

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** 本机服务提醒类型：电费不足、洗衣机洗完。 */
enum class LocalAlertKind(val id: String) {
    ELEC_LOW("elec_low"),
    WASHER_DONE("washer_done"),
}

data class LocalAlert(
    val id: String,
    val kind: LocalAlertKind,
    val title: String,
    val body: String,
    val time: Long,
    val read: Boolean = false,
)

/**
 * 本机服务提醒（电费不足 / 洗衣机洗完）的落盘仓库，供通知中心统一展示。
 *
 * 系统通知只在触发那一刻弹一次，用户划掉就没了；这里额外留一条记录，
 * 打开通知中心仍能看到最近发生过什么。只保留最近 30 条。
 */
object LocalAlertStore {

    private const val PREF = "local_alerts"
    private const val KEY_LIST = "items_json"
    private const val MAX_ITEMS = 30

    fun list(context: Context): List<LocalAlert> = runCatching {
        val arr = JSONArray(prefs(context).getString(KEY_LIST, "[]").orEmpty())
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val kind = LocalAlertKind.entries.firstOrNull { it.id == o.optString("kind") } ?: continue
                add(
                    LocalAlert(
                        id = o.optString("id"),
                        kind = kind,
                        title = o.optString("title"),
                        body = o.optString("body"),
                        time = o.optLong("time", 0L),
                        read = o.optBoolean("read", false),
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    /**
     * 新增一条提醒。同类型的旧提醒会被新提醒替换（电费只留最近一次告警，
     * 洗衣机只留最近一次洗完），避免重复轰炸通知中心。
     */
    fun add(context: Context, kind: LocalAlertKind, title: String, body: String, time: Long = System.currentTimeMillis()) {
        val kept = list(context).filter { it.kind != kind }
        val alert = LocalAlert(
            id = "${kind.id}_$time",
            kind = kind,
            title = title,
            body = body,
            time = time,
        )
        save(context, (listOf(alert) + kept).take(MAX_ITEMS))
    }

    fun markRead(context: Context, id: String) {
        save(context, list(context).map { if (it.id == id) it.copy(read = true) else it })
    }

    fun markAllRead(context: Context) {
        save(context, list(context).map { it.copy(read = true) })
    }

    fun remove(context: Context, id: String) {
        save(context, list(context).filter { it.id != id })
    }

    /** 条件解除时清掉对应类型（例如电费充值后回到阈值以上）。 */
    fun removeKind(context: Context, kind: LocalAlertKind) {
        val current = list(context)
        val kept = current.filter { it.kind != kind }
        if (kept.size != current.size) save(context, kept)
    }

    fun clearAll(context: Context) {
        save(context, emptyList())
    }

    private fun save(context: Context, items: List<LocalAlert>) {
        val arr = JSONArray()
        items.forEach { a ->
            arr.put(
                JSONObject()
                    .put("id", a.id)
                    .put("kind", a.kind.id)
                    .put("title", a.title)
                    .put("body", a.body)
                    .put("time", a.time)
                    .put("read", a.read)
            )
        }
        prefs(context).edit().putString(KEY_LIST, arr.toString()).apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
}
