package com.fengshao.school.ui.profile
import com.fengshao.school.i18n.I18n
import com.fengshao.school.ui.glass.*
import com.fengshao.school.i18n.Text
import com.fengshao.school.R

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel as composeViewModel
import com.fengshao.school.SyncScheduler
import com.fengshao.school.data.TermCalculator
import com.fengshao.school.ui.MainViewModel
import com.fengshao.school.ui.discover.DiscoverScreen
import com.fengshao.school.ui.elec.ElecViewModel
import com.fengshao.school.ui.washer.WasherViewModel
import com.fengshao.school.ui.xuexitong.XuexitongAccountPage
import com.fengshao.school.ui.xuexitong.XuexitongViewModel
import com.fengshao.school.ui.theme.*
import com.fengshao.school.ui.navigation.PageStack
import androidx.compose.ui.res.stringResource

@Composable
fun ProfileScreen(
    viewModel: MainViewModel,
    washerModel: WasherViewModel,
    elecModel: ElecViewModel,
    xuexitongModel: XuexitongViewModel,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val washer by washerModel.state.collectAsStateWithLifecycle()
    val elec by elecModel.state.collectAsStateWithLifecycle()
    val xuexitong by xuexitongModel.state.collectAsStateWithLifecycle()
    val infoModel: ProfileInfoViewModel = composeViewModel()
    val context = LocalContext.current
    val pageStateHolder = rememberSaveableStateHolder()
    var stack by rememberSaveable { mutableStateOf(listOf(ProfilePage.HOME.name)) }
    fun go(next: ProfilePage) { stack = pushProfilePage(stack, next) }
    fun back() { stack = popProfilePage(stack) }
    LaunchedEffect(stack.lastOrNull()) {
        com.fengshao.school.data.log.AppLog.i("ProfilePage", "page=${stack.lastOrNull()} stack=${stack.joinToString(">")}")
    }
    // 进入「设置」二级页面（主题、个人信息等）时隐藏底栏，返回首页后恢复
    val bottomBar = com.fengshao.school.ui.LocalBottomBarVisibility.current
    val isSubPage = stack.size > 1
    LaunchedEffect(isSubPage) { bottomBar.set("profile", isSubPage) }
    DisposableEffect(Unit) { onDispose { bottomBar.set("profile", false) } }
    var editor by rememberSaveable { mutableStateOf<String?>(null) }
    var confirm by rememberSaveable { mutableStateOf<String?>(null) }
    val s = state.settings
    val student = state.schedule?.student
    val name = student?.name?.takeIf { it.isNotBlank() } ?: s.account.ifBlank { I18n.t(R.string.i18n_0381) }
    val studentId = student?.studentId?.takeIf { it.isNotBlank() } ?: s.account
    val term = state.term ?: TermCalculator.autoTerm()
    val start = viewModel.termStartOf(s, term)
    val today = TermCalculator.today()
    val week = TermCalculator.weekOf(start, today)
    val weekText = when {
        today.isBefore(start) -> "尚未开学 · 共 ${s.termWeeks} 周"
        week > s.termWeeks -> "学期已结束 · 共 ${s.termWeeks} 周"
        else -> "当前第 $week 周 · 共 ${s.termWeeks} 周"
    }
    SettingsTheme {
        PageStack(stack, ::back) { key ->
        val page = ProfilePage.valueOf(key)
        if (page == ProfilePage.INSIGHTS) DiscoverScreen(viewModel, onBack = ::back)
        else if (page == ProfilePage.DOUBAO_NO_WM) {
            com.fengshao.school.ui.doubao.DoubaoNoWmPage(onBack = ::back)
        } else if (page == ProfilePage.DOUYIN_NO_WM) {
            com.fengshao.school.ui.douyin.DouyinNoWmPage(onBack = ::back)
        } else if (page == ProfilePage.DORM) {
            com.fengshao.school.ui.dorm.DormAccountManagePage(onBack = ::back)
        }
        else pageStateHolder.SaveableStateProvider(page.name) {
        if (page == ProfilePage.HOME) {
            // 设置首页：仿网易云「我」页（封面 + 可旋转头像 + 名称/签名 + 性别图标/IP 属地 + 竖排列表）
            // 设置页不使用自定义页面背景图
            ProfileHomePage(
                settings = s,
                displayName = s.profileName.ifBlank { name },
                model = viewModel,
                onOpen = { go(it) },
                onEditLanguage = { editor = "language" },
            )
        } else SettingsPage(page.title, ::back) {
            when (page) {
                ProfilePage.ACCOUNT -> {
                    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        StudentAvatar(name, large = true)
                        Text(name, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = InkDark)
                        Text("学号 ${studentId.ifBlank { "暂无信息" }}", color = InkGray, fontSize = 13.sp)
                    }
                    SettingsSection {
                        SettingsItem(I18n.t(R.string.i18n_0366), Icons.Outlined.Person, divider = true) { go(ProfilePage.PERSONAL_INFO) }
                        SettingsItem(I18n.t(R.string.i18n_0367), Icons.Outlined.School) { go(ProfilePage.TEACHING_ACCOUNT) }
                    }
                    SettingsSection(danger = true) {
                        SettingsItem(I18n.t(R.string.i18n_0392), Icons.AutoMirrored.Outlined.Logout, danger = true,
                            enabled = !state.syncing && !state.backgroundSyncing) { confirm = "user" }
                    }
                    if (state.syncing || state.backgroundSyncing) SettingsHint(I18n.t(R.string.i18n_0393))
                }
                ProfilePage.PERSONAL_INFO -> {
                    SettingsSection {
                        SettingsValue(I18n.t(R.string.i18n_0394), student?.name.orEmpty()); SettingsValue(I18n.t(R.string.i18n_0229), studentId)
                        SettingsValue(I18n.t(R.string.i18n_0395), student?.major.orEmpty()); SettingsValue(I18n.t(R.string.i18n_0396), student?.grade.orEmpty())
                        SettingsValue(I18n.t(R.string.i18n_0397), student?.department.orEmpty()); SettingsValue(I18n.t(R.string.i18n_0398), student?.className.orEmpty())
                    }
                    SettingsSection(I18n.t(R.string.personal_identity_title)) {
                        SettingsItem(
                            I18n.t(R.string.personal_school), Icons.Outlined.School,
                            value = s.schoolName.ifBlank { I18n.t(R.string.school_default) },
                            divider = true,
                        ) { editor = "school" }
                        SettingsItem(
                            I18n.t(R.string.personal_grad_date), Icons.Outlined.Event,
                            value = if (s.graduationEpochDay > 0L) com.fengshao.school.data.SpecialDates.fullDateText(s.graduationEpochDay)
                                else I18n.t(R.string.personal_not_set),
                            divider = true,
                        ) { editor = "graduation" }
                        SettingsItem(
                            I18n.t(R.string.personal_birthday), Icons.Outlined.Cake,
                            value = if (s.birthdayEpochDay > 0L) com.fengshao.school.data.SpecialDates.fullDateText(s.birthdayEpochDay)
                                else I18n.t(R.string.personal_not_set),
                        ) { editor = "birthday" }
                    }
                    SettingsHint(if (student == null) I18n.t(R.string.i18n_0399) else I18n.t(R.string.i18n_0400))
                }
                ProfilePage.TEACHING_ACCOUNT -> {
                    SettingsSection {
                        SettingsValue(I18n.t(R.string.i18n_0191), maskAccount(s.account)); SettingsValue(I18n.t(R.string.i18n_0329), if (state.loggedIn) I18n.t(R.string.i18n_0401) else I18n.t(R.string.i18n_0402))
                        SettingsValue(I18n.t(R.string.i18n_0403), if (s.passwordEnc.isNotBlank()) I18n.t(R.string.i18n_0404) else I18n.t(R.string.i18n_0405))
                    }
                    SavedAccountsSection(
                        entries = s.savedAccounts.map { acc ->
                            AccountEntryRow(
                                id = acc.account,
                                title = maskAccount(acc.account),
                                subtitle = when {
                                    acc.account == s.account && state.loggedIn -> I18n.t(R.string.i18n_0208)
                                    acc.hasCredential -> I18n.t(R.string.i18n_0406)
                                    else -> I18n.t(R.string.i18n_0324)
                                },
                                active = acc.account == s.account,
                                loggedIn = acc.hasCredential,
                            )
                        },
                        busy = state.syncing || state.loginBusy || state.firstFetchActive,
                        title = I18n.t(R.string.i18n_0407),
                        onSwitch = viewModel::switchTeachingAccount,
                        onRemove = viewModel::removeTeachingAccount,
                    )
                    SettingsSection {
                        SettingsItem(
                            I18n.t(R.string.i18n_0408), Icons.Outlined.Add,
                            subtitle = I18n.t(R.string.i18n_0409),
                            enabled = !state.syncing && !state.loginBusy,
                        ) { viewModel.beginAddTeachingAccount() }
                    }
                    SettingsHint(I18n.t(R.string.i18n_0410))
                }
                ProfilePage.SCHEDULE -> {
                    SettingsSection {
                        SettingsItem(I18n.t(R.string.i18n_0369), Icons.Outlined.CalendarMonth, weekText, divider = true) { go(ProfilePage.TERM) }
                        SettingsItem(I18n.t(R.string.i18n_0370), Icons.Outlined.Schedule, divider = true) { go(ProfilePage.PERIODS) }
                        SettingsSwitchItem(I18n.t(R.string.i18n_0411), Icons.Outlined.DateRange, I18n.t(R.string.i18n_0412), s.showWeekend, viewModel::setShowWeekend)
                    }
                    SettingsSection { SettingsItem(I18n.t(R.string.i18n_0371), Icons.AutoMirrored.Outlined.List) { go(ProfilePage.COURSES) } }
                }
                ProfilePage.TERM -> {
                    SettingsSection {
                        SettingsValue(I18n.t(R.string.i18n_0413), term.label)
                        SettingsItem(I18n.t(R.string.i18n_0414), Icons.Outlined.Event, value = start.toString(), divider = true) { editor = "date" }
                        SettingsItem("学期周数", Icons.Outlined.DateRange, value = "${s.termWeeks} 周") { editor = "weeks" }
                    }
                    SettingsHint(weekText)
                }
                ProfilePage.PERIODS -> {
                    SettingsSection {
                        s.periodTimes().forEach { SettingsValue("第 ${it.period} 节", "${it.startText()} – ${it.endText()}") }
                        SettingsItem(I18n.t(R.string.i18n_0415), Icons.Outlined.Edit) { editor = "periods" }
                    }
                }
                ProfilePage.COURSES -> CourseManagement(state, viewModel)
                ProfilePage.SYNC -> {
                    SyncSummary(state, viewModel::refresh, viewModel::askRelogin)
                    SettingsSection {
                        SettingsSwitchItem(I18n.t(R.string.i18n_0416), Icons.Outlined.Sync,
                            "启动时自动同步，并每 ${SyncScheduler.PERIOD_HOURS} 小时后台更新", s.autoSync, viewModel::setAutoSync, divider = true)
                        SettingsItem(I18n.t(R.string.i18n_0373), Icons.Outlined.School, divider = true) { go(ProfilePage.TEACHING_SYNC) }
                        SettingsItem(I18n.t(R.string.i18n_0194), Icons.Outlined.Insights, I18n.t(R.string.i18n_0195)) { go(ProfilePage.INSIGHTS) }
                    }
                }
                ProfilePage.TEACHING_SYNC -> {
                    SettingsSection {
                        SettingsValue(I18n.t(R.string.i18n_0417), maskAccount(s.account)); SettingsValue(I18n.t(R.string.i18n_0418), I18n.t(R.string.i18n_0419))
                        SettingsItem(I18n.t(R.string.i18n_0420), Icons.Outlined.Language, value = hostOf(s.baseUrl)) { editor = "url" }
                    }
                    SettingsHint(I18n.t(R.string.i18n_0421))
                    SettingsHint(I18n.t(R.string.i18n_0422))
                    SettingsHint(I18n.t(R.string.i18n_0423))
                }
                ProfilePage.SERVICES -> {
                    SettingsSection(I18n.t(R.string.i18n_0381)) {
                        SettingsItem(I18n.t(R.string.i18n_0366), Icons.Outlined.Person, "${name.ifBlank { "未同步姓名" }} · 学号 ${studentId.ifBlank { "暂无信息" }}") { go(ProfilePage.ACCOUNT) }
                    }
                    SettingsSection {
                        AccountItem(I18n.t(R.string.i18n_0367), Icons.Outlined.School, maskAccount(s.account), state.loggedIn, state.syncing, { go(ProfilePage.TEACHING_ACCOUNT) }, divider = true)
                        AccountItem(I18n.t(R.string.i18n_0376), Icons.Outlined.Bolt, maskAccount(elec.phone), elec.loggedIn, elec.busy, { go(ProfilePage.ELEC) }, divider = true)
                        AccountItem(I18n.t(R.string.i18n_0375), Icons.Outlined.LocalLaundryService, maskAccount(washer.phone), washer.loggedIn, washer.busy, { go(ProfilePage.WASHER) }, divider = true)
                        AccountItem(I18n.t(R.string.i18n_0377), Icons.Outlined.Notifications, maskAccount(xuexitong.phone), xuexitong.loggedIn && !xuexitong.sessionExpired, xuexitong.busy, { go(ProfilePage.XUEXITONG) }, divider = true)
                        val dormToken = remember(stack) { com.fengshao.school.data.dorm.DormCheckInStore(context).token() }
                        AccountItem(
                            I18n.tri("数字福信", "Digital FJPIT", "Digital FJPIT"),
                            Icons.Outlined.School,
                            if (dormToken.isNotBlank()) I18n.tri("已登录", "Signed in", "เข้าสู่ระบบแล้ว") else "",
                            dormToken.isNotBlank(),
                            false,
                            { go(ProfilePage.DORM) },
                        )
                    }
                    SettingsHint(I18n.t(R.string.i18n_0424))
                }
                ProfilePage.WASHER -> WasherAccountPage(washer, washerModel, { confirm = it }) {
                    if (!washer.busy) {
                        washerModel.beginAddAccount()
                        viewModel.setTab(2)
                    }
                }
                ProfilePage.ELEC -> ElecAccountPage(elec, elecModel) {
                    if (!elec.busy && !elec.paying) {
                        elecModel.beginAddAccount()
                        viewModel.setTab(1)
                    }
                }
                ProfilePage.XUEXITONG -> XuexitongAccountPage(xuexitong, xuexitongModel)
                ProfilePage.THEME -> {
                    // 主题二级页：首页个人信息 / 界面外观 / 页面背景（含抽拉卡片） / 开屏启动图；预测性返回手势放最后
                    SettingsSection {
                        SettingsItem(
                            I18n.t(R.string.theme_profile_title), Icons.Outlined.Person,
                            subtitle = I18n.t(R.string.theme_profile_subtitle),
                            iconRes = R.drawable.ic_theme_profile, divider = true,
                        ) { go(ProfilePage.THEME_PROFILE) }
                        SettingsItem(
                            I18n.t(R.string.theme_appearance_title), Icons.Outlined.Palette,
                            subtitle = I18n.t(R.string.theme_appearance_subtitle),
                            value = ThemeMode.of(s.themeMode).label, divider = true,
                        ) { editor = "theme" }
                        SettingsItem(
                            I18n.t(R.string.i18n_1534), Icons.Outlined.Image,
                            subtitle = I18n.t(R.string.i18n_1535), divider = true,
                        ) { go(ProfilePage.THEME_PAGES) }
                        SettingsItem(
                            I18n.t(R.string.i18n_1541), Icons.Outlined.DateRange,
                            subtitle = I18n.t(R.string.i18n_1542), value = s.courseCardStyle.uppercase(), divider = true,
                        ) { go(ProfilePage.THEME_CARDS) }
                        SettingsItem(
                            I18n.t(R.string.i18n_1536), Icons.Outlined.PlayCircleOutline,
                            subtitle = I18n.t(R.string.i18n_1537),
                        ) { go(ProfilePage.THEME_SPLASH) }
                    }
                    SettingsSection {
                        SettingsSwitchItem(
                            I18n.t(R.string.i18n_0430), Icons.Outlined.Swipe,
                            I18n.t(R.string.i18n_0431), s.predictiveBack, viewModel::setPredictiveBack,
                        )
                    }
                }
                ProfilePage.THEME_PROFILE -> ProfileThemePage(s, viewModel)
                ProfilePage.THEME_DRAWER -> ThemeDrawerBackgroundPage(s, viewModel)
                ProfilePage.THEME_PAGES -> ThemePageBackgroundsPage(s, viewModel) { go(it) }
                ProfilePage.THEME_PAGE_SCHEDULE -> PageBeautifyDetailPage(s, viewModel, 0, "schedule")
                ProfilePage.THEME_PAGE_ELEC -> PageBeautifyDetailPage(s, viewModel, 1, "elec")
                ProfilePage.THEME_PAGE_WASHER -> PageBeautifyDetailPage(s, viewModel, 2, "washer")
                ProfilePage.THEME_PAGE_PROFILE -> PageBeautifyDetailPage(s, viewModel, 3, "profile")
                ProfilePage.THEME_CARDS -> ThemeCourseCardsPage(s, viewModel)
                ProfilePage.THEME_SPLASH -> ThemeSplashPage(s, viewModel)
                ProfilePage.APP -> {
                    SettingsSection {
                        com.fengshao.school.ui.welcome.PermissionExplainer()
                    }
                }
                ProfilePage.ABOUT -> AboutPage(
                    openLicenses = { go(ProfilePage.LICENSES) },
                    state = state,
                    onCheckUpdate = { viewModel.checkUpdate(manual = true) },
                    onOpenUpdate = { com.fengshao.school.ui.update.openUpdatePage(context, it) },
                )
                ProfilePage.LICENSES -> LicensesPage(infoModel)
                ProfilePage.INSIGHTS, ProfilePage.DOUBAO_NO_WM, ProfilePage.DOUYIN_NO_WM, ProfilePage.DORM -> Unit
            }
        }
        }
        }
        ProfileEditors(editor, s, start, viewModel) { editor = null }
        confirm?.let { action ->
            val user = action == "user"
            val washerAction = action.startsWith("washer")
            val relogin = action.endsWith("login")
            val service = I18n.t(R.string.i18n_0170)
            val busy = if (user) state.syncing || state.backgroundSyncing else washer.busy
            com.fengshao.school.ui.glass.LiquidConfirmDialog(
                title = if (user) "确认退出当前用户？" else if (relogin) "重新登录${service}账户？" else "退出${service}账户？",
                message = if (user) I18n.t(R.string.i18n_0433)
                    else "仅移除${service}服务的登录凭据，保留同一账户的默认设备，其他账户不受影响。",
                confirmText = if (relogin) I18n.t(R.string.i18n_0336) else I18n.t(R.string.i18n_0434),
                dismissText = I18n.t(R.string.i18n_0204),
                danger = !relogin,
                enabled = !busy,
                onConfirm = {
                    confirm = null
                    if (user) viewModel.logout() else if (washerAction) washerModel.logout()
                },
                onDismiss = { confirm = null },
            )
        }
    }
}

private fun hostOf(url: String) = runCatching { java.net.URI(url).host ?: url }.getOrDefault(url)

/** 「其他-语言」右侧显示当前语言；跟随系统时给出系统语言名 */
@Composable
internal fun languageValue(): String {
    val context = androidx.compose.ui.platform.LocalContext.current
    val tag = com.fengshao.school.i18n.AppLocale.currentTag(context)
    return when {
        tag.isBlank() -> stringResource(com.fengshao.school.R.string.lang_follow_system)
        tag == "zh" -> stringResource(com.fengshao.school.R.string.lang_zh)
        tag == "th" -> stringResource(com.fengshao.school.R.string.lang_th)
        else -> stringResource(com.fengshao.school.R.string.lang_en)
    }
}
