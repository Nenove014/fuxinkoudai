package com.fengshao.school.data.notice

import com.fengshao.school.data.xuexitong.*

import android.content.Context
import android.content.SharedPreferences
import com.fengshao.school.data.local.Crypto
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.json.JSONArray
import org.json.JSONObject

/** 学习通已保存账号（多账号切换列表展示用） */
data class XuexitongAccount(
    val phone: String,
    val loggedIn: Boolean,
    val expired: Boolean = false,
)

/** 从学习通作业列表同步到的单份作业状态 */
data class HomeworkStatusRecord(
    val courseName: String,
    val title: String,
    val status: String,
    val done: Boolean,
    val updatedAt: Long,
)

/**
 * 学习通账号、Cookie 与通知缓存；与教务、电费、洗衣机的凭据完全隔离。
 *
 * 多账号：当前激活账号的数据仍在原有键里，另外把每个账号的快照存进
 * `accounts_json`（对象：phone → 账号级键的 JSON）。切换 = 先落盘当前账号，
 * 再把目标账号快照装载回激活键；通知/已读/归档/已完成待办等账号级状态互不串号。
 */
class XuexitongStore(context: Context) {

    private val prefs = context.getSharedPreferences("xuexitong_account", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    fun phone(): String = prefs.getString(KEY_PHONE, "").orEmpty()

    fun password(): String? = prefs.getString(KEY_PASSWORD, null)
        ?.let { runCatching { Crypto.decrypt(it) }.getOrNull() }
        ?.takeIf { it.isNotBlank() }

    fun saveLogin(phone: String, password: String, cookiesJson: String) {
        val cur = phone()
        val map = readAccounts()
        if (cur.isNotBlank()) map.put(cur, snapshotActive(cur))
        val editor = prefs.edit()
        if (cur != phone) {
            clearAccountScoped(editor)
            // 目标账号以前保存过：先恢复它的通知/已读等状态，再覆盖凭据
            map.optJSONObject(phone)?.let { restoreSnapshot(editor, it) }
        }
        editor.putString(KEY_PHONE, phone)
            .putString(KEY_PASSWORD, runCatching { Crypto.encrypt(password) }.getOrDefault(""))
            .putString(KEY_COOKIES, runCatching { Crypto.encrypt(cookiesJson) }.getOrDefault(""))
            .putBoolean(KEY_SESSION_EXPIRED, false)
        check(editor.commit()) { "学习通登录信息保存失败，请重试" }
        map.put(phone, snapshotActive(phone))
        writeAccounts(map)
    }

    fun cookies(): String = prefs.getString(KEY_COOKIES, null)
        ?.let { runCatching { Crypto.decrypt(it) }.getOrNull() }
        .orEmpty()

    fun saveCookies(cookiesJson: String) {
        prefs.edit()
            .putString(KEY_COOKIES, runCatching { Crypto.encrypt(cookiesJson) }.getOrDefault(""))
            .apply()
    }

    private fun encNotices(raw: String): String =
        runCatching { "enc:" + Crypto.encrypt(raw) }.getOrDefault(raw)

    private fun decNotices(raw: String): String = if (raw.startsWith("enc:")) {
        runCatching { Crypto.decrypt(raw.removePrefix("enc:")) }.getOrElse { _ -> "[]" }
    } else raw

    fun notices(): List<XuexitongNotice> = runCatching {
        json.decodeFromString(
            ListSerializer(XuexitongNotice.serializer()),
            decNotices(prefs.getString(KEY_NOTICES, "[]").orEmpty()),
        )
    }.getOrDefault(emptyList())

    fun saveNotices(notices: List<XuexitongNotice>) {
        val encoded = runCatching {
            json.encodeToString(ListSerializer(XuexitongNotice.serializer()), notices.take(200))
        }.getOrDefault("[]")
        prefs.edit().putString(KEY_NOTICES, encNotices(encoded)).apply()
    }

    fun localReadIds(): Set<String> =
        prefs.getStringSet(KEY_LOCAL_READ, emptySet()).orEmpty().toSet()

    fun markLocallyRead(ids: Collection<String>) {
        if (ids.isEmpty()) return
        val merged = localReadIds().toMutableSet().apply { addAll(ids) }
        // 只保留仍存在的通知，避免集合无限增长。
        val known = notices().mapTo(mutableSetOf()) { it.id }
        merged.retainAll(known + ids)
        prefs.edit().putStringSet(KEY_LOCAL_READ, merged).apply()
    }

    /** 归档：不再出现在默认列表，但仍保留在「归档」筛选里可还原。 */
    fun archivedIds(): Set<String> = prefs.getStringSet(KEY_ARCHIVED, emptySet()).orEmpty().toSet()

    fun setArchived(ids: Collection<String>) {
        val known = notices().mapTo(mutableSetOf()) { it.id }
        val kept = ids.toSet().filterTo(mutableSetOf()) { it in known }
        prefs.edit().putStringSet(KEY_ARCHIVED, kept).apply()
    }

    /**
     * 已完成的待办：只存合并后待办的稳定 key（同一作业的多条提醒共用一个 key），
     * 这样重新抓取、提醒数量变化都不会把「已完成」状态弄丢。
     */
    fun doneTaskKeys(): Set<String> = prefs.getStringSet(KEY_DONE_TASKS, emptySet()).orEmpty().toSet()

    /** 每件已完成待办的完成时间（毫秒），用于已完成区按完成时间降序排列 */
    fun doneTaskTimes(): Map<String, Long> = runCatching {
        val o = JSONObject(prefs.getString(KEY_DONE_TIMES, "{}").orEmpty())
        buildMap {
            val keys = o.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                put(k, o.optLong(k, 0L))
            }
        }
    }.getOrDefault(emptyMap())

    fun setTaskDone(key: String, done: Boolean, at: Long = System.currentTimeMillis()) {
        val keys = doneTaskKeys().toMutableSet()
        val times = doneTaskTimes().toMutableMap()
        if (done) {
            keys += key
            times[key] = at
        } else {
            keys -= key
            times -= key
        }
        val json = JSONObject()
        times.forEach { (k, v) -> json.put(k, v) }
        prefs.edit()
            .putStringSet(KEY_DONE_TASKS, keys)
            .putString(KEY_DONE_TIMES, json.toString())
            .apply()
    }

    /** 在通知中心批量删除的待办：不再显示，直到账号退出或清除数据 */
    fun dismissedTaskKeys(): Set<String> =
        prefs.getStringSet(KEY_DISMISSED_TASKS, emptySet()).orEmpty().toSet()

    fun dismissTasks(keys: Set<String>) {
        if (keys.isEmpty()) return
        val merged = dismissedTaskKeys() + keys
        prefs.edit().putStringSet(KEY_DISMISSED_TASKS, merged).apply()
    }

    fun homeworkStatuses(): List<HomeworkStatusRecord> = runCatching {
        val arr = JSONArray(prefs.getString(KEY_HOMEWORK_STATUS, "[]").orEmpty())
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val courseName = o.optString("course")
                val title = o.optString("title")
                if (courseName.isBlank() || title.isBlank()) continue
                add(
                    HomeworkStatusRecord(
                        courseName = courseName,
                        title = title,
                        status = o.optString("status"),
                        done = o.optBoolean("done", false),
                        updatedAt = o.optLong("updated_at", 0L),
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    fun saveHomeworkStatuses(records: List<HomeworkStatusRecord>) {
        val arr = JSONArray()
        records.take(400).forEach { r ->
            arr.put(
                JSONObject()
                    .put("course", r.courseName)
                    .put("title", r.title)
                    .put("status", r.status)
                    .put("done", r.done)
                    .put("updated_at", r.updatedAt)
            )
        }
        prefs.edit().putString(KEY_HOMEWORK_STATUS, arr.toString()).apply()
    }

    fun homeworkFetchedAt(): Long = prefs.getLong(KEY_HOMEWORK_FETCH, 0L)

    fun setHomeworkFetchedAt(value: Long) {
        prefs.edit().putLong(KEY_HOMEWORK_FETCH, value).apply()
    }

    fun baselineDone(): Boolean = prefs.getBoolean(KEY_BASELINE_DONE, false)

    fun setBaselineDone() {
        prefs.edit().putBoolean(KEY_BASELINE_DONE, true).apply()
    }

    fun lastFetchAt(): Long = prefs.getLong(KEY_LAST_FETCH, 0L)

    fun setLastFetchAt(value: Long) {
        prefs.edit().putLong(KEY_LAST_FETCH, value).apply()
    }

    fun notifyEnabled(): Boolean = prefs.getBoolean(KEY_NOTIFY_ENABLED, true)

    fun setNotifyEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFY_ENABLED, value).apply()
    }

    fun sessionExpired(): Boolean = prefs.getBoolean(KEY_SESSION_EXPIRED, false)

    fun setSessionExpired(value: Boolean) {
        prefs.edit().putBoolean(KEY_SESSION_EXPIRED, value).apply()
    }

    // ==================== 多账号 ====================

    fun accounts(): List<XuexitongAccount> {
        val map = readAccounts()
        val active = phone()
        val out = mutableListOf<XuexitongAccount>()
        if (active.isNotBlank()) {
            out.add(XuexitongAccount(active, cookies().isNotBlank(), sessionExpired()))
        }
        for (key in map.keys()) {
            if (key.isBlank() || key == active) continue
            val o = map.optJSONObject(key) ?: continue
            val cookiesEnc = o.optString("cookies_enc")
            val expired = o.optBoolean("session_expired", false)
            out.add(XuexitongAccount(key, cookiesEnc.isNotBlank(), expired))
        }
        return out
    }

    /** 切换账号：先落盘当前账号，再装载目标账号快照 */
    fun switchAccount(target: String): Boolean {
        if (target.isBlank() || target == phone()) return false
        val map = readAccounts()
        val cur = phone()
        if (cur.isNotBlank()) map.put(cur, snapshotActive(cur))
        val dest = map.optJSONObject(target) ?: return false
        val editor = prefs.edit()
        clearAccountScoped(editor)
        restoreSnapshot(editor, dest)
        editor.putString(KEY_PHONE, target)
        editor.commit()
        writeAccounts(map)
        return true
    }

    /** 移除账号；若移除的是当前账号则自动切到剩余第一个账号，没有则清空当前态 */
    fun removeAccount(target: String): Boolean {
        val map = readAccounts()
        val had = map.has(target) || phone() == target
        if (!had) return false
        map.remove(target)
        if (phone() == target) {
            val editor = prefs.edit()
            clearAccountScoped(editor)
            val nextKey = map.keys().asSequence().firstOrNull()
            if (nextKey != null) {
                map.optJSONObject(nextKey)?.let { restoreSnapshot(editor, it) }
                editor.putString(KEY_PHONE, nextKey)
            }
            editor.commit()
        }
        writeAccounts(map)
        return true
    }

    /** 退出当前账号：清当前账号数据并把该账号从列表移除；有其它账号则自动切换 */
    fun logoutActive() {
        val cur = phone()
        val map = readAccounts()
        if (cur.isNotBlank()) map.remove(cur)
        val editor = prefs.edit()
        clearAccountScoped(editor)
        val nextKey = map.keys().asSequence().firstOrNull()
        if (nextKey != null) {
            map.optJSONObject(nextKey)?.let { restoreSnapshot(editor, it) }
            editor.putString(KEY_PHONE, nextKey)
        }
        editor.commit()
        writeAccounts(map)
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    // ---------- 内部 ----------

    private fun clearAccountScoped(editor: SharedPreferences.Editor) {
        editor.remove(KEY_PHONE)
            .remove(KEY_PASSWORD)
            .remove(KEY_COOKIES)
            .remove(KEY_NOTICES)
            .remove(KEY_LOCAL_READ)
            .remove(KEY_ARCHIVED)
            .remove(KEY_DONE_TASKS)
            .remove(KEY_DONE_TIMES)
            .remove(KEY_DISMISSED_TASKS)
            .remove(KEY_HOMEWORK_STATUS)
            .remove(KEY_HOMEWORK_FETCH)
            .remove(KEY_BASELINE_DONE)
            .remove(KEY_LAST_FETCH)
            .remove(KEY_SESSION_EXPIRED)
    }

    private fun snapshotActive(phone: String): JSONObject {
        val o = JSONObject()
        o.put("phone", phone)
        prefs.getString(KEY_PASSWORD, null)?.let { o.put(KEY_PASSWORD, it) }
        prefs.getString(KEY_COOKIES, null)?.let { o.put(KEY_COOKIES, it) }
        prefs.getString(KEY_NOTICES, "[]")?.let { o.put(KEY_NOTICES, encNotices(decNotices(it))) }
        o.put(KEY_LOCAL_READ, JSONArray(prefs.getStringSet(KEY_LOCAL_READ, emptySet()).orEmpty().toList()))
        o.put(KEY_ARCHIVED, JSONArray(prefs.getStringSet(KEY_ARCHIVED, emptySet()).orEmpty().toList()))
        o.put(KEY_DONE_TASKS, JSONArray(prefs.getStringSet(KEY_DONE_TASKS, emptySet()).orEmpty().toList()))
        o.put(KEY_DONE_TIMES, prefs.getString(KEY_DONE_TIMES, "{}").orEmpty())
        o.put(KEY_DISMISSED_TASKS, JSONArray(prefs.getStringSet(KEY_DISMISSED_TASKS, emptySet()).orEmpty().toList()))
        o.put(KEY_HOMEWORK_STATUS, prefs.getString(KEY_HOMEWORK_STATUS, "[]").orEmpty())
        o.put(KEY_HOMEWORK_FETCH, prefs.getLong(KEY_HOMEWORK_FETCH, 0L))
        o.put(KEY_BASELINE_DONE, prefs.getBoolean(KEY_BASELINE_DONE, false))
        o.put(KEY_LAST_FETCH, prefs.getLong(KEY_LAST_FETCH, 0L))
        o.put(KEY_SESSION_EXPIRED, prefs.getBoolean(KEY_SESSION_EXPIRED, false))
        return o
    }

    private fun restoreSnapshot(editor: SharedPreferences.Editor, o: JSONObject) {
        val pw = o.optString(KEY_PASSWORD)
        if (pw.isBlank()) editor.remove(KEY_PASSWORD) else editor.putString(KEY_PASSWORD, pw)
        val ck = o.optString(KEY_COOKIES)
        if (ck.isBlank()) editor.remove(KEY_COOKIES) else editor.putString(KEY_COOKIES, ck)
        if (o.has(KEY_NOTICES)) {
            editor.putString(KEY_NOTICES, encNotices(decNotices(o.optString(KEY_NOTICES, "[]"))))
        }
        editor.putStringSet(KEY_LOCAL_READ, toSet(o.optJSONArray(KEY_LOCAL_READ)))
        editor.putStringSet(KEY_ARCHIVED, toSet(o.optJSONArray(KEY_ARCHIVED)))
        editor.putStringSet(KEY_DONE_TASKS, toSet(o.optJSONArray(KEY_DONE_TASKS)))
        val times = o.optString(KEY_DONE_TIMES)
        if (times.isBlank()) editor.remove(KEY_DONE_TIMES) else editor.putString(KEY_DONE_TIMES, times)
        editor.putStringSet(KEY_DISMISSED_TASKS, toSet(o.optJSONArray(KEY_DISMISSED_TASKS)))
        val hw = o.optString(KEY_HOMEWORK_STATUS)
        if (hw.isBlank()) editor.remove(KEY_HOMEWORK_STATUS) else editor.putString(KEY_HOMEWORK_STATUS, hw)
        editor.putLong(KEY_HOMEWORK_FETCH, o.optLong(KEY_HOMEWORK_FETCH, 0L))
        editor.putBoolean(KEY_BASELINE_DONE, o.optBoolean(KEY_BASELINE_DONE, false))
        editor.putLong(KEY_LAST_FETCH, o.optLong(KEY_LAST_FETCH, 0L))
        editor.putBoolean(KEY_SESSION_EXPIRED, o.optBoolean(KEY_SESSION_EXPIRED, false))
    }

    private fun toSet(arr: JSONArray?): Set<String> {
        if (arr == null) return emptySet()
        val out = mutableSetOf<String>()
        for (i in 0 until arr.length()) out.add(arr.optString(i))
        return out
    }

    private fun readAccounts(): JSONObject = runCatching {
        JSONObject(prefs.getString(KEY_ACCOUNTS, "{}").orEmpty())
    }.getOrDefault(JSONObject())

    private fun writeAccounts(obj: JSONObject) {
        prefs.edit().putString(KEY_ACCOUNTS, obj.toString()).commit()
    }

    private companion object {
        const val KEY_PHONE = "phone"
        const val KEY_PASSWORD = "password_enc"
        const val KEY_COOKIES = "cookies_enc"
        const val KEY_NOTICES = "notices_json"
        const val KEY_LOCAL_READ = "local_read"
        const val KEY_ARCHIVED = "archived_ids"
        const val KEY_DONE_TASKS = "done_task_keys"
        const val KEY_DONE_TIMES = "done_task_times_json"
        const val KEY_DISMISSED_TASKS = "dismissed_task_keys"
        const val KEY_HOMEWORK_STATUS = "homework_status_json"
        const val KEY_HOMEWORK_FETCH = "homework_fetch_at"
        const val KEY_BASELINE_DONE = "baseline_done"
        const val KEY_LAST_FETCH = "last_fetch_at"
        const val KEY_NOTIFY_ENABLED = "notify_enabled"
        const val KEY_SESSION_EXPIRED = "session_expired"
        const val KEY_ACCOUNTS = "accounts_json"
    }
}
