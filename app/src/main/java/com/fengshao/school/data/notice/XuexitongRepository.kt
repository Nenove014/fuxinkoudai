package com.fengshao.school.data.notice

import com.fengshao.school.data.xuexitong.*

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException

sealed interface XuexitongRefresh {
    data class Success(
        val notices: List<XuexitongNotice>,
        val unreadCount: Int,
        val newUnread: List<XuexitongNotice>,
        /** 本次是首次抓取，只建立基线，不推系统通知。 */
        val firstBaseline: Boolean,
    ) : XuexitongRefresh

    data class NeedLogin(val message: String) : XuexitongRefresh
    data class Failure(val message: String) : XuexitongRefresh
    data object NotConfigured : XuexitongRefresh
}

/**
 * 学习通通知仓库：登录态、通知拉取、本地已读与「新通知」判定。
 *
 * 已读状态只在本机维护，不改动服务端状态，避免与学习通官方状态冲突。
 * 因此「全部已读」是本地覆盖，下一次抓取仍以服务端未读
 * 为准，但已被本地标记的通知不会再计入未读。
 */
class XuexitongRepository(context: Context) {

    private val store = XuexitongStore(context)
    private val cookieJar = XuexitongCookieJar(store.cookies()) { store.saveCookies(it) }
    private val api = XuexitongApi(cookieJar = cookieJar)
    private val mutex = Mutex()

    fun phone(): String = store.phone()

    fun hasSession(): Boolean = store.phone().isNotBlank() && store.cookies().isNotBlank()

    /** 已保存的学习通账号列表（多账号切换用） */
    fun accounts(): List<XuexitongAccount> = store.accounts()

    /** 切换学习通账号（CookieJar 同步换成目标账号的 cookie） */
    suspend fun switchAccount(target: String): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            val ok = store.switchAccount(target)
            if (ok) reloadCookieJar()
            ok
        }
    }

    /** 移除已保存账号 */
    suspend fun removeAccount(target: String): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            val ok = store.removeAccount(target)
            if (ok) reloadCookieJar()
            ok
        }
    }

    private fun reloadCookieJar() {
        // 只清内存不落盘：store 此时已切到目标账号，落盘 "[]" 会把刚恢复的 cookie 抹掉
        cookieJar.clear(persist = false)
        val c = store.cookies()
        if (c.isNotBlank()) cookieJar.load(c)
    }

    fun sessionExpired(): Boolean = store.sessionExpired()

    fun notices(): List<XuexitongNotice> = store.notices()

    fun localReadIds(): Set<String> = store.localReadIds()

    fun unreadCount(): Int {
        val read = store.localReadIds()
        val archived = store.archivedIds()
        val tasks = NoticeExtract.buildTasks(store.notices(), System.currentTimeMillis())
        val remoteDone = homeworkAutoDoneByTask(tasks).keys
        val done = store.doneTaskKeys() + remoteDone
        val dismissed = store.dismissedTaskKeys()
        val notices = store.notices()
        val byId = notices.associateBy { it.id }
        // 角标只数通知中心里还看得见的未完成/未删除提醒，不再把已完成、已删除或
        // 已被过滤掉的原始未读通知算进来（否则清完列表角标仍挂着一串旧数字）。
        return tasks.count { task ->
            task.key !in done && task.key !in dismissed &&
                task.noticeIds.any { id ->
                    val n = byId[id]
                    n != null && n.serverUnread && id !in read && id !in archived
                }
        }
    }

    // ==================== 学习通作业状态 ====================

    private fun normText(value: String): String =
        value.lowercase().replace(Regex("[\\s\\-_/\\\\（）()《》【】\\[\\]·.,，。:：]"), "")

    private fun nameMatches(a: String, b: String): Boolean {
        val na = normText(a)
        val nb = normText(b)
        if (na.isBlank() || nb.isBlank()) return false
        if (na == nb) return true
        if (minOf(na.length, nb.length) < 2) return false
        return na.contains(nb) || nb.contains(na)
    }

    private fun titleMatches(a: String, b: String): Boolean {
        val na = normText(a)
        val nb = normText(b)
        if (na.isBlank() || nb.isBlank()) return false
        if (na == nb) return true
        if (minOf(na.length, nb.length) < 4) return false
        return na.contains(nb) || nb.contains(na)
    }

    private fun matchRecord(task: TaskItem, records: List<HomeworkStatusRecord>): HomeworkStatusRecord? =
        records.filter { r ->
            val courseOk = nameMatches(task.courseName, r.courseName) ||
                nameMatches(task.title, r.courseName)
            val titleOk = titleMatches(task.title, r.title)
            courseOk && titleOk
        }.maxByOrNull { r ->
            var score = 0
            if (normText(task.title) == normText(r.title)) score += 3
            if (normText(task.courseName) == normText(r.courseName)) score += 2
            if (titleMatches(task.title, r.title)) score += 1
            score
        }

    private fun courseMatches(task: TaskItem, record: HomeworkStatusRecord): Boolean =
        nameMatches(task.courseName, record.courseName) ||
            nameMatches(task.title, record.courseName)

    /** 自动完成只认标题归一化后完全相等，避免「第三章作业」被「第三章作业（补交）」误扣。 */
    private fun exactTitleMatches(a: String, b: String): Boolean {
        val na = normText(a)
        val nb = normText(b)
        return na.isNotBlank() && na == nb
    }

    /** 当前通知待办 → 学习通作业状态（raw 状态文本与是否已完成），用于展示状态徽标。 */
    fun homeworkStatusByTask(
        tasks: List<TaskItem> = NoticeExtract.buildTasks(store.notices(), System.currentTimeMillis()),
    ): Map<String, HomeworkStatusRecord> {
        val records = store.homeworkStatuses()
        if (records.isEmpty()) return emptyMap()
        return tasks.mapNotNull { task ->
            matchRecord(task, records)?.let { task.key to it }
        }.toMap()
    }

    /**
     * 仅返回可自动从待办扣除的远端已完成项：课程名可模糊匹配，
     * 但标题必须归一化后完全相等；互含模糊匹配只用于展示，不参与自动完成。
     */
    fun homeworkAutoDoneByTask(
        tasks: List<TaskItem> = NoticeExtract.buildTasks(store.notices(), System.currentTimeMillis()),
    ): Map<String, HomeworkStatusRecord> {
        val done = store.homeworkStatuses().filter { it.done }
        if (done.isEmpty()) return emptyMap()
        return tasks.mapNotNull { task ->
            val hit = done.filter { r ->
                courseMatches(task, r) && exactTitleMatches(task.title, r.title)
            }.maxByOrNull { r ->
                var score = 0
                if (normText(task.courseName) == normText(r.courseName)) score += 2
                score
            }
            hit?.let { task.key to it }
        }.toMap()
    }

    private fun withRelogin(block: () -> List<XxtCourse>): List<XxtCourse> {
        return try {
            block()
        } catch (first: XuexitongSessionExpired) {
            val phone = store.phone()
            val password = store.password() ?: throw first
            val result = api.login(phone, password)
            if (!result.ok) throw XuexitongSessionExpired("学习通登录已失效，请重新登录")
            store.saveCookies(cookieJar.dump())
            block()
        }
    }

    /**
     * 拉取当前待办涉及课程的作业状态：先取课程列表，再只查有匹配待办的课程，
     * 避免每次刷新把几十门课全请求一遍。失败不影响通知抓取。
     */
    private suspend fun syncHomeworkStatuses(notices: List<XuexitongNotice>, force: Boolean) {
        val now = System.currentTimeMillis()
        val tasks = NoticeExtract.buildTasks(notices, now)
        if (tasks.isEmpty()) return
        val last = store.homeworkFetchedAt()
        if (!force && last > 0L && now - last < 30 * 60 * 1000L) return
        val dismissed = store.dismissedTaskKeys()
        val hints = tasks.filter { it.key !in dismissed }
            .flatMap { listOf(it.courseName, it.title) }
            .filter { it.isNotBlank() }
        val courses = withRelogin { api.fetchCourses() }
        val matched = courses.filter { course -> hints.any { nameMatches(it, course.name) } }
        val records = store.homeworkStatuses()
            .associateBy { normText(it.courseName) + "|" + normText(it.title) }
            .toMutableMap()
        for (course in matched) {
            val fetched = runCatching { api.fetchHomeworks(course) }.getOrNull() ?: continue
            val cNorm = normText(course.name)
            records.entries.removeAll { normText(it.value.courseName) == cNorm }
            fetched.forEach { hw ->
                val rec = HomeworkStatusRecord(
                    courseName = course.name,
                    title = hw.title,
                    status = hw.status,
                    done = hw.done,
                    updatedAt = now,
                )
                records[normText(rec.courseName) + "|" + normText(rec.title)] = rec
            }
            kotlinx.coroutines.delay(120)
        }
        store.saveHomeworkStatuses(records.values.toList())
        store.setHomeworkFetchedAt(now)
    }

    fun lastFetchAt(): Long = store.lastFetchAt()

    fun homeworkFetchedAt(): Long = store.homeworkFetchedAt()

    fun notifyEnabled(): Boolean = store.notifyEnabled()

    fun setNotifyEnabled(value: Boolean) = store.setNotifyEnabled(value)

    fun markRead(id: String) {
        store.markLocallyRead(listOf(id))
    }

    fun markAllRead() {
        store.markLocallyRead(store.notices().map { it.id })
    }

    // ---------------------------------------------------------------- 归档 / 已完成

    fun archivedIds(): Set<String> = store.archivedIds()

    /** 归档一条通知：同时视为已读，否则未读角标会一直挂着一条看不见的通知。 */
    fun archive(id: String) {
        store.setArchived(store.archivedIds() + id)
        store.markLocallyRead(listOf(id))
    }

    fun unarchive(id: String) {
        store.setArchived(store.archivedIds() - id)
    }

    /** 归档「全部已读」：把当前所有未读一次性收进归档，列表立刻清爽。 */
    fun archiveAllRead() {
        val read = store.localReadIds()
        val targets = store.notices()
            .filter { !it.serverUnread || it.id in read }
            .map { it.id }
        if (targets.isEmpty()) return
        store.setArchived(store.archivedIds() + targets)
    }

    fun doneTaskKeys(): Set<String> = store.doneTaskKeys()

    /** 每件已完成待办的完成时间（毫秒），已完成区按它降序排 */
    fun doneTaskTimes(): Map<String, Long> = store.doneTaskTimes()

    private fun noticeIdsForTasks(taskKeys: Set<String>): Set<String> {
        if (taskKeys.isEmpty()) return emptySet()
        return NoticeExtract.buildTasks(store.notices(), System.currentTimeMillis())
            .filter { it.key in taskKeys }
            .flatMap { it.noticeIds }
            .toSet()
    }

    fun setTaskDone(key: String, done: Boolean) {
        store.setTaskDone(key, done)
        if (done) {
            val ids = noticeIdsForTasks(setOf(key))
            if (ids.isNotEmpty()) store.markLocallyRead(ids.toList())
        }
    }

    fun dismissedTaskKeys(): Set<String> = store.dismissedTaskKeys()

    fun dismissTasks(keys: Set<String>) {
        store.dismissTasks(keys)
        val ids = noticeIdsForTasks(keys)
        if (ids.isNotEmpty()) store.markLocallyRead(ids.toList())
    }

    suspend fun login(account: String, password: String): Result<Unit> = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                val name = account.trim()
                if (name.isBlank() || password.isBlank()) {
                    throw IOException("请输入学习通账号和密码")
                }
                val switching = store.phone().isNotBlank() && store.phone() != name
                val previousCookies = cookieJar.dump()
                if (switching) cookieJar.clear(persist = false)
                val result = api.login(name, password)
                if (!result.ok) {
                    // 换号失败时恢复旧账号的登录态，避免把原有会话一并清掉。
                    if (switching) {
                        cookieJar.load(previousCookies)
                        store.saveCookies(previousCookies)
                    }
                    throw IOException(result.message)
                }
                store.saveLogin(name, password, cookieJar.dump())
                store.setSessionExpired(false)
            }
        }
    }

    suspend fun refresh(forceHomework: Boolean = false): XuexitongRefresh = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!hasSession()) return@withLock XuexitongRefresh.NotConfigured
            try {
                val first = !store.baselineDone()
                // 首次多取一页建立较完整的历史；日常轮询只取第一页，减少请求次数与流量。
                val fetched = fetchWithRelogin(if (first) 2 else 1)
                val old = store.notices()
                val read = store.localReadIds()
                val merged = mergeNotices(fetched, old, read, first)
                store.saveNotices(merged.notices)
                store.setLastFetchAt(System.currentTimeMillis())
                if (fetched.isNotEmpty()) store.setBaselineDone()
                store.setSessionExpired(false)
                // 作业状态是增强信息：拉取失败/超时不影响通知中心正常刷新。
                runCatching { syncHomeworkStatuses(merged.notices, force = forceHomework) }
                XuexitongRefresh.Success(
                    notices = merged.notices,
                    unreadCount = merged.unreadCount,
                    newUnread = merged.newUnread,
                    firstBaseline = first,
                )
            } catch (e: XuexitongSessionExpired) {
                store.setSessionExpired(true)
                XuexitongRefresh.NeedLogin(e.message ?: "学习通登录已失效，请重新登录")
            } catch (e: Exception) {
                XuexitongRefresh.Failure(e.message ?: "学习通通知抓取失败")
            }
        }
    }

    private fun fetchWithRelogin(pages: Int): List<XuexitongNotice> {
        return try {
            api.fetchNotices(maxPages = pages)
        } catch (first: XuexitongSessionExpired) {
            val phone = store.phone()
            val password = store.password() ?: throw first
            val result = api.login(phone, password)
            if (!result.ok) throw XuexitongSessionExpired("学习通登录已失效，请重新登录")
            store.saveCookies(cookieJar.dump())
            api.fetchNotices(maxPages = pages)
        }
    }

    suspend fun logout() = withContext(Dispatchers.IO) {
        mutex.withLock {
            store.logoutActive()
            reloadCookieJar()
        }
    }
}
