package com.fengshao.school.ui
import com.fengshao.school.i18n.I18n
import com.fengshao.school.R

import android.app.Application
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fengshao.school.TimetableApp
import com.fengshao.school.SyncScheduler
import com.fengshao.school.data.ScheduleRepository
import com.fengshao.school.data.TermCalculator
import com.fengshao.school.data.TermSpec
import com.fengshao.school.data.fjpit.FjpitApi
import com.fengshao.school.data.local.AppSettings
import com.fengshao.school.data.log.AppLog as Log
import com.fengshao.school.data.model.CachedSchedule
import com.fengshao.school.data.model.PeriodTime
import com.fengshao.school.data.model.CourseChange
import com.fengshao.school.widget.WidgetUpdater
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

@androidx.compose.runtime.Immutable
data class MainUiState(
    val bootstrapped: Boolean = false,
    val loggedIn: Boolean = false,
    val selectedTab: Int = 0,
    val settings: AppSettings = AppSettings(),
    /** 当前展示的学期 */
    val term: TermSpec? = null,
    /** 当前展示的周次 */
    val week: Int = 1,
    /** 当前学期的课表缓存 */
    val schedule: CachedSchedule? = null,
    val syncing: Boolean = false,
    val backgroundSyncing: Boolean = false,
    val backgroundSyncError: String? = null,
    val courseChanges: List<CourseChange> = emptyList(),
    val courseChangesLoaded: Boolean = false,
    /** 课程笔记（作业 / 笔记 / 考点），全量常驻：一门课几十条，没必要按需查盘 */
    val courseNotes: List<com.fengshao.school.data.model.CourseNote> = emptyList(),
    val courseNotesLoaded: Boolean = false,
    val syncMessage: String? = null,
    /** 最近一次同步失败是不是「凭据问题」（密码错/登录过期/锁定），用于把重试换成重新输入密码 */
    val authFailed: Boolean = false,
    /** 需要回到登录页重新输入密码（保留学号预填） */
    val forceRelogin: Boolean = false,
    /** 正在从账号管理页「添加其他教务账号」（保留原账号，仅显示登录表单） */
    val addingTeachingAccount: Boolean = false,
    val loginBusy: Boolean = false,
    val loginError: String? = null,
    /** 登录后的首次课表获取：进行中（获取完才进入主界面） */
    val firstFetchActive: Boolean = false,
    /** 首次获取失败（停留进度页，可重试/跳过） */
    val firstFetchFailed: Boolean = false,
    /** 获取过程日志（进度页展示） */
    val fetchLogs: List<String> = emptyList(),
    /** 来自桌面 Widget 深链的课程 stableKey，打开详情后即消费置空 */
    val widgetCourseKey: String? = null,
    /** 点击学习通通知 → 首页自动打开通知中心抽屉 */
    val openNoticesRequested: Boolean = false,
    /** 点击小组件 → 首页自动滑到右侧抽屉指定栏（打开后即消费置空） */
    val openDrawerPageRequested: Int? = null,
    /** 点击笔记提醒 → 打开对应课程详情（值为课程名） */
    val noteCourseRequested: String? = null,
    val welcomeSaving: Boolean = false,
    val welcomeError: String? = null,
    /** 正在检查更新 */
    val updateChecking: Boolean = false,
    /** 查到新版本且用户没选「不再提示」时才非空：驱动首页弹窗 */
    val updateAvailable: com.fengshao.school.data.update.UpdateInfo? = null,
    /** 手动检查更新的一次性提示（已是最新 / 检查失败），显示在关于页 */
    val updateHint: String? = null,
    /** 居中液态玻璃更新弹窗是否显示（手动检查或自动发现新版本） */
    val updateDialogVisible: Boolean = false,
    /** 一次性提示是否为错误色 */
    val updateHintError: Boolean = false,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val container get() = (getApplication() as TimetableApp).container

    private val _state = MutableStateFlow(MainUiState())
    val state: StateFlow<MainUiState> = _state.asStateFlow()

    private val today: LocalDate get() = TermCalculator.today()
    private var manualTermSelection = false
    private var updateCheckJob: kotlinx.coroutines.Job? = null
    private var updateCheckToken = 0

    init {
        bootstrap()
        observeStoredSettings()
        viewModelScope.launch {
            container.backgroundSyncError.collect { error ->
                _state.update { it.copy(backgroundSyncError = error) }
            }
        }
        viewModelScope.launch {
            WorkManager.getInstance(app).getWorkInfosForUniqueWorkFlow(SyncScheduler.WORK_NAME).collect { work ->
                _state.update { it.copy(backgroundSyncing = work.any { item -> item.state == WorkInfo.State.RUNNING } && it.settings.autoSync && it.loggedIn) }
            }
        }
    }

    /** 观察原有设置与后台同步结果，不创建新的同步任务。 */
    private fun observeStoredSettings() = viewModelScope.launch {
        state.filter { it.bootstrapped }.first()
        container.settings.flow.catch { e ->
            // DataStore 读失败不能让启动协程直接崩掉
            com.fengshao.school.data.log.AppLog.w("MainViewModel", "observe settings failed: ${e.message}")
        }.collect { settings ->
            com.fengshao.school.ui.theme.ThemePreference.mode =
                com.fengshao.school.ui.theme.ThemeMode.of(settings.themeMode)
            val previous = _state.value.settings
            val fresh = if (settings.lastSyncAt > 0 && settings.lastSyncAt != previous.lastSyncAt && settings.account == previous.account) {
                withContext(Dispatchers.IO) { container.cache.load() }
            } else null
            _state.update {
                val selectedTerm = it.term
                val freshTerm = fresh?.let { schedule -> TermSpec(schedule.xnm, schedule.term) }
                val adopt = freshTerm != null && (selectedTerm == freshTerm ||
                    (!manualTermSelection && (selectedTerm == null || freshTerm.rank > selectedTerm.rank)))
                val shownTerm = if (adopt) freshTerm else selectedTerm
                it.copy(settings = settings, term = shownTerm,
                    week = freshTerm?.takeIf { adopt }?.let { term ->
                        TermCalculator.weekOf(termStartOf(settings, term), today).coerceIn(1, settings.termWeeks)
                    } ?: it.week,
                    schedule = if (adopt) fresh else it.schedule,
                    syncMessage = if (adopt) null else it.syncMessage)
            }
        }
    }

    fun loadCourseChanges() = viewModelScope.launch {
        val changes = withContext(Dispatchers.IO) { container.changes.load() }
        _state.update { it.copy(courseChanges = changes, courseChangesLoaded = true) }
    }

    fun loadCourseNotes() = viewModelScope.launch {
        val notes = withContext(Dispatchers.IO) { container.notes.all() }
        _state.update { it.copy(courseNotes = notes, courseNotesLoaded = true) }
    }

    /** 新增或覆盖一条课程笔记。 */
    fun saveCourseNote(note: com.fengshao.school.data.model.CourseNote) = viewModelScope.launch {
        withContext(Dispatchers.IO) {
            container.notes.upsert(note)
            // 提醒落库后立刻重排闹钟，否则设了提醒也不会响
            com.fengshao.school.notify.NoteReminders.reschedule(getApplication())
        }
        loadCourseNotes()
    }

    fun deleteCourseNote(id: String) = viewModelScope.launch {
        withContext(Dispatchers.IO) {
            container.notes.delete(id)
            com.fengshao.school.notify.NoteReminders.reschedule(getApplication())
        }
        loadCourseNotes()
    }

    fun setCourseNoteDone(id: String, done: Boolean) = viewModelScope.launch {
        withContext(Dispatchers.IO) {
            container.notes.setDone(id, done)
            // 已完成的提醒要撤掉，未完成的要重新排队
            com.fengshao.school.notify.NoteReminders.reschedule(getApplication())
        }
        loadCourseNotes()
    }

    /** 把相册选中的图片复制进私有目录，返回落盘后的绝对路径。 */
    suspend fun importNoteImage(bytes: ByteArray): String? =
        withContext(Dispatchers.IO) { container.notes.addImageBytes(bytes) }

    private fun bootstrap() = viewModelScope.launch {
        var s = container.settings.first()
        val cached = withContext(Dispatchers.IO) { container.cache.load() }
        if (!s.welcomeInitialized) {
            container.settings.initializeWelcome(s.account.isNotBlank() || cached != null)
            s = container.settings.first()
        }
        val calendarTerm = TermCalculator.autoTerm(today)
        val currentCache = container.cache.load(calendarTerm)
        // Keep showing the last good semester until the new one has actual courses.
        val schedule = listOfNotNull(currentCache?.takeIf { it.courses.isNotEmpty() }, cached)
            .maxWithOrNull(compareBy { schedule: CachedSchedule -> TermSpec(schedule.xnm, schedule.term).rank })
        val term = schedule?.let { TermSpec(it.xnm, it.term) } ?: calendarTerm
        _state.update {
            it.copy(
                bootstrapped = true,
                loggedIn = s.account.isNotBlank(),
                settings = s,
                term = term,
                week = TermCalculator.weekOf(termStartOf(s, term), today).coerceIn(1, s.termWeeks),
                schedule = schedule,
            )
        }
        if (s.account.isNotBlank()) {
            SyncScheduler.ensure(getApplication())
            if (s.autoSync) sync()
        }
        // 老用户的启动图还没预缩放缓存时，在后台补生成一份供下次冷启动使用
        if (s.splashVersion > 0L) prepareSplashCache()
        refreshWidgets()
    }

    /** 课表/设置变化后同步桌面 Widget 显示 */
    private fun refreshWidgets() = WidgetUpdater.requestUpdateAll(getApplication())

    fun setWelcomeStep(step: Int) = viewModelScope.launch {
        try {
            container.settings.setWelcomeStep(step)
            _state.update { it.copy(welcomeError = null) }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: Exception) { _state.update { it.copy(welcomeError = I18n.t(R.string.i18n_0178)) } }
    }

    fun finishWelcome() {
        if (_state.value.welcomeSaving) return
        _state.update { it.copy(welcomeSaving = true, welcomeError = null) }
        viewModelScope.launch {
            try {
                container.settings.completeWelcome()
                val settings = container.settings.first()
                _state.update { it.copy(settings = settings, selectedTab = 0) }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { _state.update { it.copy(welcomeError = I18n.t(R.string.i18n_0179)) } }
            finally { _state.update { it.copy(welcomeSaving = false) } }
        }
    }

    fun reopenWelcome() = viewModelScope.launch {
        container.settings.restartWelcome()
        val settings = container.settings.first()
        _state.update { it.copy(settings = settings, welcomeError = null) }
    }

    fun termStartOf(s: AppSettings, term: TermSpec): LocalDate =
        s.termStartFor(term)

    // ------------------------------------------------------------ 登录/登出

    fun login(account: String, password: String, baseUrl: String, remember: Boolean) {
        if (_state.value.loginBusy || _state.value.firstFetchActive || _state.value.syncing) return
        if (account.isBlank() || password.isBlank()) {
            _state.update { it.copy(loginError = I18n.t(R.string.i18n_0180)) }
            return
        }
        Log.event("MainLogin", "login_start", "remember" to remember)
        _state.update { it.copy(loginBusy = true, loginError = null) }
        viewModelScope.launch {
            // 1) 先用输入的学号密码真实登录一次，验证通过才落盘。
            //    密码错了不保存凭据，避免后台自动同步拿错密码反复撞教务触发「连错 5 次锁号」。
            val api = FjpitApi()
            val session = try {
                withContext(Dispatchers.IO) {
                    if (api.captchaRequired()) throw IllegalStateException(I18n.t(R.string.i18n_0181))
                    api.login(account, password)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("MainLogin", "login_fail ${e.javaClass.simpleName}: ${e.message}")
                _state.update { it.copy(loginBusy = false, loginError = e.message ?: I18n.t(R.string.i18n_0182)) }
                return@launch
            }
            Log.event("MainLogin", "login_ok")
            // 2) 验证通过：此时才保存账号密码与刚拿到的登录态（换号时 saveCredentials 会把旧账号
            //    快照与课表缓存保留到各自命名空间）
            container.settings.saveCredentials(account, password, baseUrl, remember)
            container.settings.saveFjpitSession(session.token, session.device)
            container.cache.clear()
            val s = container.settings.first()
            val term = TermCalculator.autoTerm(today)
            _state.update {
                it.copy(
                    loggedIn = true, loginBusy = false, addingTeachingAccount = false,
                    settings = s, term = term,
                    week = TermCalculator.weekOf(termStartOf(s, term), today),
                    firstFetchActive = true, firstFetchFailed = false, fetchLogs = emptyList(),
                    forceRelogin = false, authFailed = false, loginError = null,
                )
            }
            SyncScheduler.ensure(getApplication())
            logTo(I18n.t(R.string.i18n_0183))
            // 自动模式（requested=null）：仓库内部按时间定位学期、逐候选回退，并附带校历抓取
            val outcome = doSync(null) { msg -> logTo(msg) }
            if (outcome is ScheduleRepository.SyncOutcome.Failure) {
                logTo("获取失败：${outcome.message}")
                _state.update { it.copy(firstFetchActive = false, firstFetchFailed = true) }
            } else {
                // 校历开学日期可能在本次同步中自动填入，重算当前周
                reloadSettings()
                jumpToday()
                _state.update { it.copy(firstFetchActive = false, firstFetchFailed = false) }
            }
            refreshWidgets()
        }
    }

    /** 首次获取失败后重试 */
    fun retryFirstFetch() {
        if (_state.value.firstFetchActive) return
        // 凭据类失败（密码错 / 登录过期 / 锁定 / 开了验证码）用同一份错误密码再跑一次
        // 必然还是同样结果，还可能把账号推向 5 次锁定，所以直接退回登录页让用户重填。
        if (_state.value.authFailed) {
            askRelogin()
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(firstFetchActive = true, firstFetchFailed = false, fetchLogs = emptyList()) }
            logTo(I18n.t(R.string.i18n_0184))
            // 自动模式：附带校历抓取（同首次登录）
            val outcome = doSync(null) { msg -> logTo(msg) }
            if (outcome is ScheduleRepository.SyncOutcome.Failure) {
                logTo("获取失败：${outcome.message}")
                _state.update { it.copy(firstFetchActive = false, firstFetchFailed = true) }
            } else {
                // 校历开学日期可能在本次同步中自动填入，重算当前周
                reloadSettings()
                jumpToday()
                _state.update { it.copy(firstFetchActive = false, firstFetchFailed = false) }
            }
            refreshWidgets()
        }
    }

    /**
     * 退回登录页重新输入密码。
     *
     * 只清教务登录态与记住的密码，**保留学号**做预填；课表缓存留着，
     * 这样即使新密码还是错的，回主界面仍能看到上次的课。
     */
    fun askRelogin() {
        viewModelScope.launch {
            container.settings.clearFjpitSession()
            container.settings.saveCredentials(
                account = _state.value.settings.account,
                password = null,
                baseUrl = _state.value.settings.baseUrl,
                remember = false,
            )
            _state.update {
                it.copy(
                    loggedIn = false, forceRelogin = true,
                    firstFetchActive = false, firstFetchFailed = false,
                    syncing = false, authFailed = false, syncMessage = null,
                    loginError = I18n.t(R.string.i18n_0185),
                )
            }
        }
    }

    /** 首次获取失败后跳过（使用本地缓存/空数据进入应用） */
    fun skipFirstFetch() = _state.update { it.copy(firstFetchActive = false, firstFetchFailed = false) }

    private fun logTo(msg: String) =
        _state.update { s -> s.copy(fetchLogs = (s.fetchLogs + msg).takeLast(10)) }

    fun logout() {
        Log.event("MainLogin", "logout")
        viewModelScope.launch {
            container.backgroundSyncError.value = null
            // 先清当前账号命名空间的课表缓存，再让 Store 把账号从已保存列表移除
            container.cache.clear()
            com.fengshao.school.data.local.JwWidgetCache.clear(getApplication())
            container.settings.logout()
            val fresh = container.settings.first()
            _state.update {
                MainUiState(
                    bootstrapped = true,
                    loggedIn = false,
                    settings = fresh,
                )
            }
            refreshWidgets()
        }
    }

    /** 「添加其他教务账号」：保留当前账号与课表，仅切到登录表单 */
    fun beginAddTeachingAccount() {
        val s = _state.value
        if (s.loginBusy || s.syncing || s.firstFetchActive) return
        _state.update {
            it.copy(addingTeachingAccount = true, loginError = null, forceRelogin = false)
        }
    }

    /** 取消添加教务账号，回到原账号 */
    fun cancelAddTeachingAccount() {
        if (_state.value.loginBusy) return
        viewModelScope.launch {
            manualTermSelection = false
            val s = container.settings.first()
            val cached = withContext(Dispatchers.IO) { container.cache.load() }
            val term = cached?.let { TermSpec(it.xnm, it.term) } ?: TermCalculator.autoTerm(today)
            _state.update {
                it.copy(
                    addingTeachingAccount = false,
                    loggedIn = s.account.isNotBlank(),
                    settings = s, term = term,
                    week = TermCalculator.weekOf(termStartOf(s, term), today).coerceIn(1, s.termWeeks),
                    schedule = cached, syncMessage = null, loginError = null,
                )
            }
            refreshWidgets()
        }
    }

    /** 切换已保存的教务账号：换号、换缓存命名空间并加载该账号的课表 */
    fun switchTeachingAccount(account: String) {
        val s0 = _state.value
        if (s0.loginBusy || s0.firstFetchActive || s0.syncing) return
        if (account.isBlank() || account == s0.settings.account) return
        viewModelScope.launch {
            container.backgroundSyncError.value = null
            if (!container.settings.switchAccount(account)) {
                _state.update { it.copy(syncMessage = I18n.t(R.string.i18n_0186)) }
                return@launch
            }
            manualTermSelection = false
            val s = container.settings.first()
            val cached = withContext(Dispatchers.IO) { container.cache.load() }
            val term = cached?.let { TermSpec(it.xnm, it.term) } ?: TermCalculator.autoTerm(today)
            _state.update {
                it.copy(
                    loggedIn = s.account.isNotBlank(),
                    settings = s, term = term,
                    week = TermCalculator.weekOf(termStartOf(s, term), today).coerceIn(1, s.termWeeks),
                    schedule = cached, syncMessage = null, authFailed = false,
                    firstFetchActive = false, firstFetchFailed = false, loginError = null,
                    forceRelogin = false,
                )
            }
            SyncScheduler.ensure(getApplication())
            if (s.autoSync) sync()
            refreshWidgets()
        }
    }

    /** 移除已保存的教务账号（移除当前账号会自动切到剩余第一个账号） */
    fun removeTeachingAccount(account: String) {
        val s0 = _state.value
        if (s0.loginBusy || s0.firstFetchActive || s0.syncing) return
        viewModelScope.launch {
            container.backgroundSyncError.value = null
            container.settings.removeSavedAccount(account)
            manualTermSelection = false
            val s = container.settings.first()
            val cached = withContext(Dispatchers.IO) { container.cache.load() }
            val term = cached?.let { TermSpec(it.xnm, it.term) } ?: TermCalculator.autoTerm(today)
            _state.update {
                it.copy(
                    loggedIn = s.account.isNotBlank(),
                    settings = s, term = term,
                    week = TermCalculator.weekOf(termStartOf(s, term), today).coerceIn(1, s.termWeeks),
                    schedule = cached, syncMessage = null, authFailed = false,
                )
            }
            if (s.account.isNotBlank()) {
                SyncScheduler.ensure(getApplication())
                if (s.autoSync) sync()
            }
            refreshWidgets()
        }
    }

    // ------------------------------------------------------------ 同步

    /** 刷新当前展示的学期课表 */
    fun refresh() {
        sync(_state.value.term)
    }

    fun selectTerm(term: TermSpec) {
        if (term == _state.value.term) return
        manualTermSelection = true
        val s = _state.value.settings
        val cached = container.cache.load(term)
        if (cached == null) {
            // Do not blank a working timetable while an uncached term is loading.
            sync(term)
            return
        }
        _state.update {
            it.copy(
                term = term,
                week = TermCalculator.weekOf(termStartOf(s, term), today),
                schedule = cached,
                syncMessage = null,
            )
        }
        sync(term)
    }

    /** 后台静默同步（定期/手动刷新），无进度页 */
    fun sync(term: TermSpec? = null) = viewModelScope.launch { doSync(term) }

    /** 可等待的同步：供登录后的首次获取 await 使用；onLog 输出阶段日志 */
    private suspend fun doSync(
        term: TermSpec? = null,
        onLog: (String) -> Unit = {},
    ): ScheduleRepository.SyncOutcome {
        if (_state.value.syncing) {
            return ScheduleRepository.SyncOutcome.Failure(I18n.t(R.string.i18n_0187))
        }
        Log.i("MainViewModel", "sync start term=$term")
        _state.update { it.copy(syncing = true, syncMessage = null, authFailed = false) }
        val outcome = container.repository.sync(term, onLog)
        when (outcome) {
            is ScheduleRepository.SyncOutcome.Success -> {
                Log.i("MainViewModel", "sync ok term=${term ?: outcome.schedule.term} courses=${outcome.schedule.courses.size}")
                container.backgroundSyncError.value = null
                val s = container.settings.first()
                val fresh = outcome.schedule
                _state.update {
                    val freshTerm = TermSpec(fresh.xnm, fresh.term)
                    val adopt = term != null || (!manualTermSelection && (it.term == null || freshTerm.rank >= it.term.rank))
                    val show = if (adopt) fresh else it.schedule
                    val shownTerm = if (adopt) freshTerm else it.term
                    it.copy(syncing = false, settings = s, term = shownTerm,
                        week = if (adopt) TermCalculator.weekOf(termStartOf(s, freshTerm), today).coerceIn(1, s.termWeeks) else it.week,
                        schedule = show, syncMessage = null)
                }
                refreshWidgets()
            }
            is ScheduleRepository.SyncOutcome.Failure -> {
                Log.w("MainViewModel", "sync fail: ${outcome.message}")
                // 凭据类失败（密码错 / 登录过期 / 账号锁定）重试无意义，标记出来让 UI 换成「重新输入密码」
                val auth = outcome.message.contains("登录") || outcome.message.contains("密码") ||
                    outcome.message.contains("锁定") || outcome.message.contains("验证码") ||
                    outcome.message.contains("凭据") || outcome.message.contains("账号")
                _state.update {
                    it.copy(syncing = false, syncMessage = outcome.message, authFailed = auth)
                }
            }
        }
        return outcome
    }

    // ------------------------------------------------------------ UI 状态操作

    fun setTab(index: Int) {
        val next = index.coerceIn(0, 3)
        val prev = _state.value.selectedTab
        if (next != prev) Log.i("MainViewModel", "switchTab $prev -> $next")
        _state.update { it.copy(selectedTab = next) }
    }

    /** 桌面 Widget 点击课程 → 打开详情 */
    fun openCourseFromWidget(key: String) =
        _state.update { it.copy(selectedTab = 0, widgetCourseKey = key) }

    fun consumeWidgetCourseKey() =
        _state.update { it.copy(widgetCourseKey = null) }

    /** 系统通知点击 → 首页打开学习通通知中心 */
    fun requestOpenNotices() = _state.update { it.copy(selectedTab = 0, openNoticesRequested = true) }

    fun consumeOpenNotices() = _state.update { it.copy(openNoticesRequested = false) }

    /** 桌面小组件点击 → 打开课程页并滑到指定抽屉栏 */
    fun requestOpenDrawer(page: Int) =
        _state.update { it.copy(selectedTab = 0, openDrawerPageRequested = page) }

    fun consumeOpenDrawerPage() =
        _state.update { it.copy(openDrawerPageRequested = null) }

    /** 笔记提醒通知点击 → 首页打开该课程详情 */
    fun openNotesForCourse(course: String) =
        _state.update { it.copy(selectedTab = 0, noteCourseRequested = course) }

    fun consumeNoteCourseRequest() =
        _state.update { it.copy(noteCourseRequested = null) }

    fun selectWeek(week: Int) =
        _state.update { it.copy(week = week.coerceIn(1, it.settings.termWeeks), syncMessage = null) }

    fun changeWeek(delta: Int) = selectWeek(_state.value.week + delta)

    fun jumpToday() {
        val s = _state.value.settings
        val term = _state.value.term ?: return
        _state.update {
            it.copy(week = TermCalculator.weekOf(termStartOf(s, term), today).coerceIn(1, s.termWeeks))
        }
    }

    fun setAutoSync(value: Boolean) {
        viewModelScope.launch {
            container.settings.setAutoSync(value)
            reloadSettings()
        }
    }

    fun setPredictiveBack(value: Boolean) = viewModelScope.launch {
        container.settings.setPredictiveBack(value)
    }

    fun setThemeMode(mode: com.fengshao.school.ui.theme.ThemeMode) {
        // 先落内存偏好，界面立即切换；随后写入设置供冷启动读取。
        com.fengshao.school.ui.theme.ThemePreference.mode = mode
        viewModelScope.launch { container.settings.setThemeMode(mode.stored) }
    }

    fun setBaseUrl(value: String) {
        viewModelScope.launch {
            container.settings.setBaseUrl(value.trim())
            reloadSettings()
        }
    }

    fun setTermStartEpochDay(value: Long) {
        viewModelScope.launch {
            val term = _state.value.term ?: TermCalculator.autoTerm()
            container.settings.setTermStartEpochDay(value, term)
            reloadSettings()
            jumpToday()
        }
    }

    fun setPeriodTimes(list: List<PeriodTime>) {
        viewModelScope.launch {
            container.settings.setPeriodTimes(list)
            reloadSettings()
        }
    }

    /** 学期周数（4..30），调整后回到“当前周” */
    fun setTermWeeks(weeks: Int) {
        viewModelScope.launch {
            container.settings.setTermWeeks(weeks)
            reloadSettings()
            jumpToday()
        }
    }

    /** 是否在课表中显示周六周日 */
    fun setShowWeekend(value: Boolean) {
        viewModelScope.launch {
            container.settings.setShowWeekend(value)
            reloadSettings()
        }
    }

    /** 课表顶部自定义资料：名称、文案；avatarVersion / mottoMode / avatarCorner / 旋转参数 非空时同时更新 */
    fun setProfileHeader(
        name: String,
        motto: String,
        avatarVersion: Long? = null,
        mottoMode: String? = null,
        avatarCorner: Int? = null,
        avatarSpinSpeed: Int? = null,
        avatarSpinClockwise: Boolean? = null,
    ) {
        viewModelScope.launch {
            container.settings.setProfileHeader(
                name, motto, avatarVersion, mottoMode, avatarCorner, avatarSpinSpeed, avatarSpinClockwise,
            )
            reloadSettings()
        }
    }

    /** 「我的」页个性签名（独立于课程首页的自定义文案） */
    fun setProfileSignature(signature: String) {
        viewModelScope.launch {
            container.settings.setProfileSignature(signature)
            reloadSettings()
        }
    }

    /** 「我的」页头像背景（封面图）版本戳（0 = 移除） */
    fun setProfileCover(version: Long) {
        viewModelScope.launch {
            container.settings.setProfileCover(version)
            reloadSettings()
        }
    }

    /** 性别：male / female / secret */
    fun setProfileGender(gender: String) {
        viewModelScope.launch {
            container.settings.setProfileGender(gender)
            reloadSettings()
        }
    }

    /** 抽拉卡片背景图版本戳（0 = 移除/恢复默认纯色） */
    fun setDrawerBackground(version: Long) {
        viewModelScope.launch {
            container.settings.setDrawerBackground(version)
            reloadSettings()
        }
    }

    /** 页面背景图：0=课程 1=电费 2=洗衣机 3=我的（0 版本 = 恢复默认） */
    fun setPageBackground(page: Int, version: Long) {
        viewModelScope.launch {
            container.settings.setPageBackground(page, version)
            reloadSettings()
        }
    }

    /** 开屏启动图版本戳（0 = 移除，不显示启动图） */
    fun setSplashImage(version: Long) {
        viewModelScope.launch {
            container.settings.setSplashImage(version)
            reloadSettings()
        }
        // 设置/更换启动图后立刻在后台按屏幕尺寸预缩放缓存
        if (version > 0L) prepareSplashCache()
    }

    /** 后台生成启动图预缩放缓存（已是最新则直接跳过） */
    fun prepareSplashCache() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { com.fengshao.school.ui.components.prepareSplashCache(getApplication()) }
        }
    }

    /** 课程卡片版式：a/c/d/e，默认 e（手账便签） */
    fun setCourseCardStyle(style: String) {
        viewModelScope.launch {
            container.settings.setCourseCardStyle(style)
            reloadSettings()
        }
    }

    /** 自定义图片契合度：drawer / schedule / elec / washer / profile / splash */
    fun setImageFit(which: String, fit: String) {
        viewModelScope.launch {
            container.settings.setImageFit(which, fit)
            reloadSettings()
        }
    }

    /** 自定义背景图透明度（0..1，越高越明显） */
    fun setImageAlpha(which: String, alpha: Float) {
        viewModelScope.launch {
            container.settings.setImageAlpha(which, alpha)
            reloadSettings()
        }
    }

    fun setSchoolName(name: String) {
        viewModelScope.launch {
            container.settings.setSchoolName(name)
            reloadSettings()
        }
    }

    fun setGraduationDay(epochDay: Long) {
        viewModelScope.launch {
            container.settings.setGraduationDay(epochDay)
            reloadSettings()
        }
    }

    fun setBirthdayDay(epochDay: Long) {
        viewModelScope.launch {
            container.settings.setBirthdayDay(epochDay)
            reloadSettings()
        }
    }

    /** 隐藏/恢复一门课（仅本地显示，不影响同步） */
    fun toggleCourseHidden(key: String) {
        viewModelScope.launch {
            val s = container.settings.first()
            val next = if (key in s.hiddenCourses) s.hiddenCourses - key else s.hiddenCourses + key
            container.settings.setHiddenCourses(next)
            reloadSettings()
        }
    }

    /** 统计页：设置课程标签（类型/学分/硬核） */
    fun setCourseMeta(fullName: String, meta: com.fengshao.school.data.model.CourseMeta) = viewModelScope.launch {
        container.settings.setCourseMeta(fullName, meta)
        reloadSettings()
    }

    /** 统计页：设置总学费（元） */
    fun setTuitionFee(fee: Int) = viewModelScope.launch {
        container.settings.setTuitionFee(fee)
        reloadSettings()
    }

    /** 添加用户手动课程（本地存储，与教务课表合并显示） */
    fun addCustomCourse(c: com.fengshao.school.data.model.CustomCourse) = viewModelScope.launch {
        container.settings.addCustomCourse(c)
        reloadSettings()
    }

    /** 删除用户手动课程 */
    fun removeCustomCourse(c: com.fengshao.school.data.model.CustomCourse) = viewModelScope.launch {
        container.settings.removeCustomCourse(c)
        reloadSettings()
    }

    /** 恢复全部被隐藏的课程 */
    fun restoreAllCourses() {
        viewModelScope.launch {
            container.settings.setHiddenCourses(emptySet())
            reloadSettings()
        }
    }

    /** 统计页「空闲时间块分析」：添加每周重复的事务占用 */
    fun addBusyBlock(title: String, dayOfWeek: Int, startMin: Int, endMin: Int) {
        if (title.isBlank() || endMin <= startMin) return
        viewModelScope.launch {
            val s = container.settings.first()
            val nextId = (s.busyBlocks.maxOfOrNull { it.id } ?: 0L) + 1
            val block = com.fengshao.school.data.model.BusyBlock(
                id = nextId,
                title = title.trim(),
                dayOfWeek = dayOfWeek.coerceIn(1, 7),
                startMin = startMin.coerceIn(0, 24 * 60),
                endMin = endMin.coerceIn(0, 24 * 60),
            )
            container.settings.setBusyBlocks(s.busyBlocks + block)
            reloadSettings()
        }
    }

    /** 统计页「空闲时间块分析」：删除事务占用 */
    fun removeBusyBlock(id: Long) {
        viewModelScope.launch {
            val s = container.settings.first()
            container.settings.setBusyBlocks(s.busyBlocks.filterNot { it.id == id })
            reloadSettings()
        }
    }

    private suspend fun reloadSettings() {
        val s = container.settings.first()
        _state.update { it.copy(settings = s) }
        refreshWidgets()
    }

    // ---------------- 检查更新 ----------------

    /**
     * 检查 GitHub 上是否有更新的 Release。
     *
     * @param manual 手动点「检查更新」：结果要回显（已是最新 / 失败）；
     * 自动检查只在后台默默失败（断网、被墙、GitHub 抽风时弹错误框只会吓人）。
     */
    fun checkUpdate(manual: Boolean = false) {
        // 自动检查进行中不重复发起；手动点击时取消旧请求重新查，避免两个回调互相覆盖状态
        if (updateCheckJob?.isActive == true) {
            if (!manual) return
            updateCheckToken++
            updateCheckJob?.cancel()
            updateCheckJob = null
        }
        val token = ++updateCheckToken
        _state.update {
            it.copy(
                updateChecking = true,
                updateDialogVisible = if (manual) true else it.updateDialogVisible,
                updateHint = if (manual) null else it.updateHint,
                updateHintError = if (manual) false else it.updateHintError,
            )
        }
        updateCheckJob = viewModelScope.launch {
            val current = com.fengshao.school.BuildConfig.VERSION_NAME
            val checker = com.fengshao.school.data.update.UpdateChecker(currentVersion = current)
            val result = checker.check()
            val found0 = result.getOrNull()
            Log.i(
                "UpdateCheck",
                "manual=$manual ok=${result.isSuccess} version=${found0?.version} newer=${found0?.newer} err=${result.exceptionOrNull()?.message}",
            )
            // 结果回来前用户已关闭弹窗/发起了新请求：丢弃这次结果，避免弹窗自己弹回来
            if (token != updateCheckToken) return@launch
            val now = System.currentTimeMillis()
            // 按「尝试时间」节流：成功记满 24h；失败也记 1h 内不重试，避免断网时每次回前台都打网络
            val stamp = if (result.isSuccess) now else now - (23 * 60 * 60 * 1000L)
            runCatching { container.settings.setLastUpdateCheckAt(stamp) }
            val found = result.getOrNull()
            val settings = if (found != null && found.newer && !manual) container.settings.first() else null
            _state.update { st ->
                when {
                    found == null -> st.copy(
                        updateChecking = false,
                        updateDialogVisible = if (manual) true else st.updateDialogVisible,
                        updateHint = if (manual) {
                            result.exceptionOrNull()?.message ?: I18n.t(R.string.i18n_0192)
                        } else null,
                        updateHintError = manual,
                    )
                    !found.newer -> st.copy(
                        updateChecking = false,
                        updateDialogVisible = if (manual) true else false,
                        updateHint = if (manual) {
                            I18n.tri("已是最新版本 $current", "You're up to date · $current", "เป็นเวอร์ชันล่าสุด · $current")
                        } else null,
                        updateHintError = false,
                        updateAvailable = null,
                    )
                    // 用户关闭过这个版本的更新弹窗：自动检查不再打扰，等新版本或用户主动检查
                    !manual && found.version == settings?.skippedUpdateVersion -> st.copy(
                        updateChecking = false,
                        updateDialogVisible = false,
                        updateHint = null,
                        updateHintError = false,
                        updateAvailable = null,
                    )
                    else -> st.copy(
                        updateChecking = false,
                        updateDialogVisible = true,
                        updateHint = null,
                        updateHintError = false,
                        updateAvailable = found,
                    )
                }
            }
            if (token == updateCheckToken) updateCheckJob = null
        }
    }

    /** 关闭更新弹窗：取消进行中的检查并让迟到结果失效；若弹窗展示的是新版本，记住该版本不再自动弹窗 */
    fun dismissUpdatePrompt() {
        val skippedVersion = _state.value.updateAvailable?.version?.takeIf { it.isNotBlank() }
        updateCheckToken++
        updateCheckJob?.cancel()
        updateCheckJob = null
        _state.update {
            it.copy(
                updateAvailable = null,
                updateDialogVisible = false,
                updateChecking = false,
                updateHint = null,
                updateHintError = false,
            )
        }
        if (skippedVersion != null) {
            viewModelScope.launch { runCatching { container.settings.skipUpdateVersion(skippedVersion) } }
        }
    }

    /** 自动检查：每天最多检查一次（成功 24h、失败 1h 内不重试） */
    fun autoCheckUpdate() {
        // 在线更新总开关关闭时不检查
        if (!com.fengshao.school.data.update.UpdateChecker.UPDATE_ENABLED) return
        viewModelScope.launch {
            val s = container.settings.first()
            val now = System.currentTimeMillis()
            if (now - s.lastUpdateCheckAt < 24 * 60 * 60 * 1000L) return@launch
            checkUpdate(manual = false)
        }
    }
}