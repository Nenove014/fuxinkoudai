package com.fengshao.school.ui.xuexitong
import com.fengshao.school.i18n.I18n
import com.fengshao.school.R

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fengshao.school.TimetableApp
import com.fengshao.school.data.notice.NoticeExtract
import com.fengshao.school.data.notice.ScheduleChange
import com.fengshao.school.data.notice.TaskItem
import com.fengshao.school.data.notice.TaskStatus
import com.fengshao.school.data.notice.XuexitongAccount
import com.fengshao.school.data.xuexitong.XuexitongNotice
import com.fengshao.school.data.notice.XuexitongNoticeScheduler
import com.fengshao.school.data.notice.XuexitongNotifier
import com.fengshao.school.data.notice.XuexitongRefresh
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@androidx.compose.runtime.Immutable
data class XuexitongUiState(
    val initialized: Boolean = false,
    val phone: String = "",
    val loggedIn: Boolean = false,
    val sessionExpired: Boolean = false,
    val busy: Boolean = false,
    val message: String? = null,
    val error: Boolean = false,
    val notices: List<XuexitongNotice> = emptyList(),
    /** 由通知二次抽取并合并后的待办列表。 */
    val tasks: List<TaskItem> = emptyList(),
    /** 从课程公告里抽出的课表异动。 */
    val changes: List<ScheduleChange> = emptyList(),
    val locallyReadIds: Set<String> = emptySet(),
    /** 已归档的通知：默认不出现在列表里，可在「归档」筛选里还原。 */
    val archivedIds: Set<String> = emptySet(),
    /** 已手动标记完成的待办（合并后的 key）。 */
    val doneTaskKeys: Set<String> = emptySet(),
    /** 每件已完成待办的完成时间（毫秒），已完成区按它降序排。 */
    val doneTaskTimes: Map<String, Long> = emptyMap(),
    /** 已从通知中心批量删除的待办 key。 */
    val dismissedTaskKeys: Set<String> = emptySet(),
    /** 学习通作业列表同步到的原始提交状态（待批阅 / 已完成 / 未提交…），按待办 key 映射。 */
    val homeworkStatusByTaskKey: Map<String, String> = emptyMap(),
    val unreadCount: Int = 0,
    val lastFetchAt: Long = 0L,
    val notifyEnabled: Boolean = true,
    val loginAccount: String = "",
    val loginPassword: String = "",
    /** 已保存的学习通账号（多账号切换） */
    val accounts: List<XuexitongAccount> = emptyList(),
    /** 正在添加其他学习通账号（保留原账号，仅显示登录表单） */
    val addingAccount: Boolean = false,
) {
    /** 首页卡正面要显示的「最近一件要交的事」；长期考试、已截止、已手动完成的都不算。 */
    val nextTask: TaskItem?
        get() = tasks.firstOrNull {
            !it.longWindow && it.key !in doneTaskKeys && it.key !in dismissedTaskKeys &&
                (it.status == TaskStatus.URGENT || it.status == TaskStatus.OPEN)
        }
}

/** 学习通账户与通知的共享状态（首页卡片、通知抽屉、设置页、初次设置共用）。 */
class XuexitongViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = (application as TimetableApp).container.xuexitong
    private val _state = MutableStateFlow(snapshot())
    val state = _state.asStateFlow()

    private var lastAutoRefreshAt = 0L

    init {
        if (repository.hasSession() && repository.notifyEnabled()) {
            XuexitongNoticeScheduler.ensure(application)
        }
    }

    private fun snapshot(message: String? = null, error: Boolean = false): XuexitongUiState {
        val read = repository.localReadIds()
        val notices = repository.notices()
        val tasks = NoticeExtract.buildTasks(notices)
        val homework = repository.homeworkStatusByTask(tasks)
        val hwAutoDone = repository.homeworkAutoDoneByTask(tasks)
        val hwDoneKeys = hwAutoDone.keys
        val hwDoneTimes = hwAutoDone.mapValues { it.value.updatedAt }
        return XuexitongUiState(
            initialized = true,
            phone = repository.phone(),
            loggedIn = repository.hasSession(),
            sessionExpired = repository.sessionExpired(),
            notices = notices,
            tasks = tasks,
            changes = NoticeExtract.buildChanges(notices),
            locallyReadIds = read,
            archivedIds = repository.archivedIds(),
            doneTaskKeys = repository.doneTaskKeys() + hwDoneKeys,
            doneTaskTimes = hwDoneTimes + repository.doneTaskTimes(),
            dismissedTaskKeys = repository.dismissedTaskKeys(),
            homeworkStatusByTaskKey = homework.mapValues { it.value.status },
            unreadCount = repository.unreadCount(),
            lastFetchAt = repository.lastFetchAt(),
            notifyEnabled = repository.notifyEnabled(),
            loginAccount = repository.phone(),
            accounts = repository.accounts(),
            message = message,
            error = error,
        )
    }

    /** 「添加其他学习通账号」：保留当前账号，仅切到登录表单 */
    fun beginAddAccount() {
        if (_state.value.busy) return
        _state.update {
            it.copy(
                addingAccount = true, loginAccount = "", loginPassword = "",
                message = null, error = false,
            )
        }
    }

    /** 取消添加，回到原学习通账号 */
    fun cancelAddAccount() {
        if (_state.value.busy) return
        syncState()
    }

    /** 切换已保存的学习通账号 */
    fun switchAccount(phone: String) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, message = null, error = false) }
        viewModelScope.launch {
            try {
                val ok = repository.switchAccount(phone)
                if (ok) {
                    if (repository.hasSession() && repository.notifyEnabled()) {
                        XuexitongNoticeScheduler.ensure(getApplication())
                    }
                    syncState(message = I18n.t(R.string.i18n_1465))
                } else {
                    syncState()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                syncState(e.message ?: I18n.t(R.string.i18n_1466), error = true)
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    /** 移除已保存的学习通账号 */
    fun removeAccount(phone: String) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, message = null, error = false) }
        viewModelScope.launch {
            try {
                val ok = repository.removeAccount(phone)
                if (ok) {
                    if (!repository.hasSession()) XuexitongNoticeScheduler.cancel(getApplication())
                    syncState(message = I18n.t(R.string.i18n_1467))
                } else {
                    syncState()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                syncState(e.message ?: I18n.t(R.string.i18n_1468), error = true)
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    private fun syncState(message: String? = null, error: Boolean = false) {
        val old = _state.value
        val next = snapshot(message, error).copy(
            busy = old.busy,
            loginAccount = old.loginAccount,
            loginPassword = old.loginPassword,
        )
        _state.value = next
        val topTitle = next.tasks.firstOrNull {
            it.key !in next.doneTaskKeys && it.key !in next.dismissedTaskKeys
        }?.title.orEmpty()
        XuexitongNotifier.syncBadge(getApplication(), next.unreadCount, topTitle)
    }

    fun account(value: String) {
        _state.update { it.copy(loginAccount = value.filter { c -> c.isDigit() }.take(20), message = null, error = false) }
    }

    fun password(value: String) {
        _state.update { it.copy(loginPassword = value.take(64), message = null, error = false) }
    }

    fun clearMessage() {
        _state.update { it.copy(message = null, error = false) }
    }

    /** 进入首页时调用：缓存够新就不打网络，避免每次启动都登录/抓取。 */
    fun enter() {
        if (!repository.hasSession() || _state.value.busy) return
        // 后台 Worker 可能已经抓取过；先回读本地缓存，再决定是否需要联网。
        syncState()
        val now = System.currentTimeMillis()
        val stale = now - repository.lastFetchAt() > 10 * 60_000L
        val homeworkMissing = repository.homeworkFetchedAt() == 0L && repository.notices().isNotEmpty()
        if ((stale || homeworkMissing) && now - lastAutoRefreshAt > 60_000L) {
            lastAutoRefreshAt = now
            refresh(silent = true)
        }
    }

    fun login() {
        val current = _state.value
        if (current.busy) return
        if (current.loginAccount.isBlank() || current.loginPassword.isBlank()) {
            _state.update { it.copy(message = I18n.t(R.string.i18n_0157), error = true) }
            return
        }
        com.fengshao.school.data.log.AppLog.event("Xuexitong", "login_start")
        _state.update { it.copy(busy = true, message = null, error = false) }
        viewModelScope.launch {
            try {
                repository.login(current.loginAccount, current.loginPassword).getOrThrow()
                com.fengshao.school.data.log.AppLog.event("Xuexitong", "login_ok")
                XuexitongNoticeScheduler.ensure(getApplication())
                val result = repository.refresh(forceHomework = true)
                com.fengshao.school.data.log.AppLog.event("Xuexitong", "login_refresh", "result" to result.javaClass.simpleName)
                val message = when (result) {
                    is XuexitongRefresh.Success -> I18n.t(R.string.i18n_1469)
                    is XuexitongRefresh.NeedLogin -> result.message
                    is XuexitongRefresh.Failure -> "已连接，通知暂未取到：${result.message}"
                    XuexitongRefresh.NotConfigured -> I18n.t(R.string.i18n_1469)
                }
                syncState(message = message, error = result is XuexitongRefresh.NeedLogin)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                com.fengshao.school.data.log.AppLog.w("Xuexitong", "login_fail ${e.javaClass.simpleName}: ${e.message}")
                _state.update { it.copy(message = e.message ?: I18n.t(R.string.i18n_1470), error = true) }
            } finally {
                _state.update { it.copy(busy = false, loginPassword = "") }
            }
        }
    }

    fun refresh(silent: Boolean = false) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = !silent, message = if (silent) it.message else null, error = false) }
        viewModelScope.launch {
            try {
                val result = repository.refresh(forceHomework = !silent)
                val summary = when (result) {
                    is XuexitongRefresh.Success -> "ok unread=${result.newUnread.size} baseline=${result.firstBaseline}"
                    is XuexitongRefresh.NeedLogin -> "need_login"
                    is XuexitongRefresh.Failure -> "fail ${result.message.take(80)}"
                    XuexitongRefresh.NotConfigured -> "not_configured"
                }
                com.fengshao.school.data.log.AppLog.event("Xuexitong", "refresh", "silent" to silent, "result" to summary)
                when (result) {
                    is XuexitongRefresh.Success -> {
                        if (!result.firstBaseline && result.newUnread.isNotEmpty()) {
                            XuexitongNotifier.notifyNew(getApplication(), result.newUnread)
                        }
                        syncState(if (silent) null else I18n.t(R.string.i18n_1471))
                    }
                    is XuexitongRefresh.NeedLogin -> syncState(result.message, error = true)
                    is XuexitongRefresh.Failure -> syncState(result.message, error = true)
                    XuexitongRefresh.NotConfigured -> syncState(I18n.t(R.string.i18n_1472), error = true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                com.fengshao.school.data.log.AppLog.w("Xuexitong", "refresh_fail ${e.javaClass.simpleName}: ${e.message}")
                syncState(e.message ?: I18n.t(R.string.i18n_0158), error = true)
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    fun markRead(id: String) {
        repository.markRead(id)
        syncState()
    }

    fun markAllRead() {
        repository.markAllRead()
        syncState(I18n.t(R.string.i18n_1473))
    }

    fun archive(id: String) {
        repository.archive(id)
        syncState()
    }

    fun unarchive(id: String) {
        repository.unarchive(id)
        syncState()
    }

    /**
     * 「归档已读」：把已经读过的一批一次性收起来，留下真正待看的。
     * 这是用户最常用的那个动作——已读的留着只会把新通知顶下去。
     */
    fun archiveRead() {
        repository.archiveAllRead()
        syncState()
    }

    fun setTaskDone(key: String, done: Boolean) {
        repository.setTaskDone(key, done)
        syncState()
    }

    fun dismissTasks(keys: Set<String>) {
        repository.dismissTasks(keys)
        syncState()
    }

    fun setNotifyEnabled(value: Boolean) {
        repository.setNotifyEnabled(value)
        if (value && repository.hasSession()) {
            XuexitongNoticeScheduler.ensure(getApplication())
        } else {
            XuexitongNoticeScheduler.cancel(getApplication())
        }
        syncState()
    }

    fun notifyPermissionDenied() {
        repository.setNotifyEnabled(false)
        XuexitongNoticeScheduler.cancel(getApplication())
        syncState(I18n.t(R.string.i18n_1474), error = true)
    }

    fun logout() {
        if (_state.value.busy) return
        com.fengshao.school.data.log.AppLog.event("Xuexitong", "logout")
        _state.update { it.copy(busy = true, message = null, error = false) }
        viewModelScope.launch {
            try {
                repository.logout()
                // 退出当前账号后若还有其它已保存账号，Store 会自动切到一个
                if (repository.hasSession() && repository.notifyEnabled()) {
                    XuexitongNoticeScheduler.ensure(getApplication())
                } else {
                    XuexitongNoticeScheduler.cancel(getApplication())
                }
                syncState(
                    message = if (repository.hasSession()) I18n.t(R.string.i18n_1475)
                    else I18n.t(R.string.i18n_1476),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, message = e.message ?: I18n.t(R.string.i18n_1477), error = true) }
            }
        }
    }
}
