package com.fengshao.school.ui.schedule
import com.fengshao.school.i18n.I18n
import com.fengshao.school.R

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.LocationCity
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Notes
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import com.fengshao.school.i18n.Text
import com.fengshao.school.ui.glass.LiquidTextButton
import com.fengshao.school.ui.glass.LiquidButton
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import com.fengshao.school.data.TermCalculator
import com.fengshao.school.data.model.CourseBlock
import com.fengshao.school.data.model.CourseNote
import com.fengshao.school.data.model.PeriodTime
import com.fengshao.school.ui.MainViewModel
import com.fengshao.school.ui.LocalArrangeMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import com.fengshao.school.ui.glass.GlassElevation
import com.fengshao.school.ui.glass.liquidGlassSurface
import com.fengshao.school.ui.glass.liquidPress
import com.fengshao.school.ui.GlassBarState
import com.fengshao.school.ui.theme.BrandGreen
import com.fengshao.school.ui.theme.IsDark
import com.fengshao.school.ui.theme.GlassControlColor
import com.fengshao.school.ui.theme.GlassEdge
import com.fengshao.school.ui.theme.GlassSelectedColor
import com.fengshao.school.ui.theme.SheetColor
import com.fengshao.school.ui.theme.GlassSurfaceColor
import com.fengshao.school.ui.theme.InkDark
import com.fengshao.school.ui.theme.InkGray
import com.fengshao.school.ui.theme.InkMid
import com.fengshao.school.ui.theme.appBackground
import com.fengshao.school.ui.profile.PROFILE_AVATAR_FILE
import com.fengshao.school.ui.theme.brandGradient
import com.fengshao.school.ui.theme.CoursePalette
import com.fengshao.school.ui.theme.paletteFor
import com.fengshao.school.ui.theme.paletteMapForCourses
import com.fengshao.school.ui.service.ServiceMessage
import com.fengshao.school.ui.profile.PickupIdentityPage
import com.fengshao.school.ui.xuexitong.NextClassUi
import com.fengshao.school.ui.xuexitong.NoticeCenterPage
import com.fengshao.school.ui.xuexitong.XuexitongLauncher
import com.fengshao.school.ui.xuexitong.XuexitongLogin
import com.fengshao.school.ui.xuexitong.XuexitongViewModel
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlin.math.roundToInt
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.collectLatest

private val DAY_NAMES: List<String>
    get() = listOf(I18n.t(R.string.i18n_0987), I18n.t(R.string.i18n_0988), I18n.t(R.string.i18n_0989), I18n.t(R.string.i18n_0990), I18n.t(R.string.i18n_0991), I18n.t(R.string.i18n_0992), I18n.t(R.string.i18n_0993))

// 学期/周次选框 chip 配色（浅/暗自适应，保证深色下可读）
private val ChipBg get() = if (IsDark) Color(0xFF3A3A42) else Color(0xFFEFF0F3)
private val ChipSelBg get() = if (IsDark) Color(0xFF2E5AAC) else Color(0xFFD8E2FF)
private val ChipText get() = if (IsDark) Color(0xFFE6E6ED) else Color(0xFF3C3C43)
private val ChipSelText get() = if (IsDark) Color(0xFFFFFFFF) else Color(0xFF0B2666)

private fun periodRangeText(pts: List<PeriodTime>, s: Int, e: Int): String {
    val st = pts.getOrNull(s - 1)?.startText() ?: "--:--"
    val en = pts.getOrNull(e - 1)?.endText() ?: "--:--"
    return "$st – $en"
}

/** 单节写「第3节」，连堂写「3-5节」：手动加的课常常只有一节，写 3-3 节读起来很怪。 */
private fun periodSpanText(start: Int, end: Int): String =
    if (end <= start) "第${start}节" else "${start}-${end}节"

/** 课表卡片四角统一大圆角：底部给悬浮玻璃底栏让出空间后，整张卡不再贴屏幕底 */
private val CardShape = RoundedCornerShape(28.dp)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ScheduleScreen(viewModel: MainViewModel, xuexitongModel: XuexitongViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val xuexitong by xuexitongModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var showWeekSheet by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var showPlusSheet by remember { mutableStateOf(false) }
    var askLogout by remember { mutableStateOf(false) }
    // 画布排课模式：复用主课表本身做编辑器（不是再弹一个填表抽屉）
    var arrange by remember { mutableStateOf<ArrangeState?>(null) }
    // ---- 课程页右侧抽屉：0 课表 / 1 通知中心 / 2 我的德育分 / 3 课程表洞察 / 4 总评成绩 / 5 日常成绩 / 6 我的考勤 / 7 报修 / 8 取件身份码 / 9 抖音无水印 / 10 豆包无水印 ----
    // 进度以「页」为单位：0=课表；向左滑时后续栏从右侧滑入，向右滑回上一栏。
    val drawerProgress = remember { Animatable(0f) }
    val drawerScope = rememberCoroutineScope()
    val drawerWidthPx = remember { floatArrayOf(1f) }
    // 只在真正切换目标时改 activePage，避免动画过程中反复重组整页
    var activePage by remember { mutableIntStateOf(0) }
    val maxDrawerPage = 10
    // 抽屉各栏按需组合：只有真正滑到过（含拖动露头）的栏才创建，
    // 避免进入课表页时一次性把 5 个页面全部组合出来造成切页卡顿
    val visitedPanes = remember { mutableStateListOf(0) }
    fun markPaneVisited(index: Int) {
        for (i in 0..index.coerceIn(0, maxDrawerPage)) {
            if (i !in visitedPanes) visitedPanes.add(i)
        }
    }
    fun animateDrawerTo(target: Int) {
        markPaneVisited(target)
        activePage = target
        drawerScope.launch {
            // 用轻量 tween 取代带回弹的长 spring：帧率更稳，也不会多抖几段
            drawerProgress.animateTo(
                target.toFloat(),
                tween(durationMillis = 260, easing = FastOutSlowInEasing),
            )
        }
    }
    fun settleDrawer(velocity: Float) {
        val cur = drawerProgress.value
        // 页面从右侧滑入：手指向右（正速度）把当前页推回去（上一栏），向左（负速度）进入下一栏
        val target = when {
            velocity > 900f -> kotlin.math.floor(cur).coerceAtLeast(0f)
            velocity < -900f -> kotlin.math.ceil(cur).coerceAtMost(maxDrawerPage.toFloat())
            else -> cur.roundToInt().toFloat()
        }
        markPaneVisited(target.toInt())
        activePage = target.toInt()
        drawerScope.launch {
            drawerProgress.animateTo(
                target,
                tween(durationMillis = 240, easing = FastOutSlowInEasing),
            )
        }
    }
    val drawerDrag = rememberDraggableState { delta ->
        val w = drawerWidthPx[0]
        if (w > 0f) {
            drawerScope.launch {
                val next = (drawerProgress.value - delta / w).coerceIn(0f, maxDrawerPage.toFloat())
                drawerProgress.snapTo(next)
                markPaneVisited(kotlin.math.ceil(next).toInt())
            }
        }
    }
    val drawerDragModifier = Modifier.draggable(
        state = drawerDrag,
        orientation = Orientation.Horizontal,
        onDragStopped = { v -> settleDrawer(v) },
    )
    // 排课模式下让底栏让位，否则液态玻璃底栏会压住底部表单
    val setArrangeMode = LocalArrangeMode.current
    LaunchedEffect(arrange != null) {
        setArrangeMode(arrange != null)
        // 排课必须停留在课表页，不能留在抽屉里
        if (arrange != null) {
            activePage = 0
            drawerProgress.snapTo(0f)
        }
    }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { setArrangeMode(false) }
    }
    // 打开右侧抽屉里的二级页（通知中心 / 取件码 / 豆包 / 抖音）时隐藏底栏
    val bottomBar = com.fengshao.school.ui.LocalBottomBarVisibility.current
    LaunchedEffect(activePage) { bottomBar.set("scheduleDrawer", activePage > 0) }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { bottomBar.set("scheduleDrawer", false) }
    }
    // 右侧抽屉菜单（由右上角「=」按钮打开）
    var menuOpen by remember { mutableStateOf(false) }
    // 课程页失去焦点（切到其他底栏页）时收尾：关菜单、回课表栏、释放抽屉里其他栏的组合
    val scheduleActive = com.fengshao.school.ui.navigation.LocalPageActive.current
    LaunchedEffect(scheduleActive) {
        if (!scheduleActive) {
            menuOpen = false
            if (activePage != 0 || drawerProgress.value != 0f) {
                activePage = 0
                drawerProgress.snapTo(0f)
            }
            if (visitedPanes.size > 1) {
                visitedPanes.clear()
                visitedPanes.add(0)
            }
        }
    }
    BackHandler(enabled = scheduleActive && menuOpen) { menuOpen = false }
    BackHandler(enabled = scheduleActive && activePage > 0) { animateDrawerTo(0) }
    var showXuexitongLogin by remember { mutableStateOf(false) }
    // 本机服务提醒（电费不足 / 洗衣机洗完）：切到通知中心栏时从落盘仓库读一次
    var serviceAlerts by remember { mutableStateOf<List<com.fengshao.school.notify.LocalAlert>>(emptyList()) }
    LaunchedEffect(activePage) {
        if (activePage == 1) {
            serviceAlerts = com.fengshao.school.notify.LocalAlertStore.list(context)
        }
    }
    var detailCourse by remember { mutableStateOf<CourseBlock?>(null) }
    // 「改课表」预填：从课表异动卡把新时间/地点带进添加课程表单，用户确认后才落库
    var pendingChange by remember { mutableStateOf<com.fengshao.school.data.notice.ScheduleChange?>(null) }

    LaunchedEffect(Unit) { xuexitongModel.enter() }
    LaunchedEffect(state.openNoticesRequested) {
        if (state.openNoticesRequested) {
            animateDrawerTo(1)
            viewModel.consumeOpenNotices()
        }
    }
    LaunchedEffect(state.openDrawerPageRequested) {
        val page = state.openDrawerPageRequested ?: return@LaunchedEffect
        viewModel.consumeOpenDrawerPage()
        if (page in 0..maxDrawerPage) animateDrawerTo(page)
    }
    LaunchedEffect(xuexitong.loggedIn, xuexitong.sessionExpired) {
        if (xuexitong.loggedIn && !xuexitong.sessionExpired) showXuexitongLogin = false
    }

    val settings = state.settings
    val term = state.term ?: TermCalculator.autoTerm()
    val termStart = viewModel.termStartOf(settings, term)
    // 教务课表 + 用户手动添加课程（本地）合并展示
    val courses = (state.schedule?.courses.orEmpty()) + state.settings.customCourses.map { it.toCourseBlock() }
    val paletteMap = remember(courses) { paletteMapForCourses(courses) }
    val today = TermCalculator.today()

    // 桌面 Widget 深链：点击 Widget 课程 → 打开对应课程详情
    LaunchedEffect(state.widgetCourseKey) {
        val key = state.widgetCourseKey ?: return@LaunchedEffect
        viewModel.consumeWidgetCourseKey()
        courses.firstOrNull { it.stableKey == key }?.let { detailCourse = it }
    }

    // 笔记提醒通知深链：点通知 → 打开对应课程详情，看笔记
    LaunchedEffect(state.noteCourseRequested) {
        val name = state.noteCourseRequested ?: return@LaunchedEffect
        viewModel.consumeNoteCourseRequest()
        courses.firstOrNull { it.name == name }?.let { detailCourse = it }
    }

    // 课程笔记一次载入常驻：几十条的小文件，进详情页再读会有可见的空白闪一下
    LaunchedEffect(Unit) {
        if (!state.courseNotesLoaded) viewModel.loadCourseNotes()
    }

    // 平潭校区实时天气（Open-Meteo，无Key；失败自动隐藏）：大 emoji 与详情行都由天气决定
    var weather by remember { mutableStateOf<WeatherNow?>(null) }
    LaunchedEffect(Unit) { weather = fetchCampusWeather() }

    // 「我的 → 主题」里自定义的首页头像；未设置时仍显示随时间变化的 emoji
    var profileAvatar by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(settings.profileAvatarVersion) {
        profileAvatar = withContext(Dispatchers.IO) {
            if (settings.profileAvatarVersion <= 0L) null
            else runCatching {
                android.graphics.BitmapFactory.decodeFile(
                    java.io.File(context.filesDir, PROFILE_AVATAR_FILE).absolutePath
                )
            }.getOrNull()
        }
    }

    // 抽拉卡片背景图：未自定义时回退到内置预设图（我的 → 主题 → 页面背景 → 抽拉卡片）
    val drawerBg = com.fengshao.school.ui.components.rememberThemeBackground(
        com.fengshao.school.ui.components.DRAWER_BG_FILE,
        settings.drawerBackgroundVersion,
    )
    val drawerBgLive = com.fengshao.school.ui.components.rememberThemeLivePath(
        com.fengshao.school.ui.components.DRAWER_BG_FILE,
        settings.drawerBackgroundVersion,
    )
    // 「我的 → 主题 → 页面背景」里给课程页设置的背景图（支持实况）
    val scheduleBg = com.fengshao.school.ui.components.rememberThemeBackground(
        com.fengshao.school.ui.components.PAGE_BG_SCHEDULE_FILE,
        settings.pageBgScheduleVersion,
    )
    val scheduleBgLive = com.fengshao.school.ui.components.rememberThemeLivePath(
        com.fengshao.school.ui.components.PAGE_BG_SCHEDULE_FILE,
        settings.pageBgScheduleVersion,
    )
    // 整张课表卡片的真实玻璃折射源：背景纯色 + 页面背景图
    val glassBackdrop = rememberLayerBackdrop()

    // 卡片内容的折射源（与底栏完全同机制）

    // 轻量问候（弱化信息）：三字名取后两字，两字名用全名，无名用“同学”
    val rawName = state.schedule?.student?.name?.trim().orEmpty()
    val displayName = if (rawName.length >= 3) rawName.takeLast(2) else rawName.ifEmpty { I18n.t(R.string.i18n_0994) }
    // 一级信息：正在上 / 下一节课状态（每 30 秒刷新）；问候语随小时同步更新
    val nowClock by produceState(initialValue = java.time.LocalTime.now()) {
        while (true) {
            kotlinx.coroutines.delay(30_000)
            value = java.time.LocalTime.now()
        }
    }
    val hour = nowClock.hour
    val (greetEmoji, greetingText) = when (hour) {
        in 5..8 -> "☀️" to "早安，$displayName。"
        in 9..11 -> "🌞" to "上午好，$displayName。"
        in 12..13 -> "🍃" to "午安，$displayName。"
        in 14..17 -> "🌤️" to "下午好，$displayName。"
        in 18..19 -> "🌆" to "傍晚好，$displayName。"
        in 20..21 -> "🌙" to "晚上好，$displayName。"
        in 22..22 -> "🌃" to "晚安，$displayName。"
        else -> "🌌" to "夜深了，$displayName。"
    }
    // 待办倒计时也要跟着走：「还剩 3 小时」不能停在打开页面的那一刻
    val nowMillis by produceState(initialValue = System.currentTimeMillis()) {
        while (true) {
            kotlinx.coroutines.delay(60_000)
            value = System.currentTimeMillis()
        }
    }
    val courseStatus = remember(nowClock, courses, settings) {
        computeCourseStatus(
            courses = courses,
            hidden = settings.hiddenCourses,
            today = TermCalculator.today(),
            now = nowClock,
            termStart = termStart,
            termWeeks = settings.termWeeks,
            pts = settings.periodTimes(),
        )
    }
    val nextClassUi = courseStatus?.let {
        NextClassUi(
            statusTitle = it.title,
            courseName = it.name,
            timeText = it.timeText,
            place = it.place,
            startTime = it.timeText.substringBefore("–").substringBefore("-").trim(),
            teacher = it.teacher,
            dayPeriod = it.dayPeriod,
            autoFocus = it.autoFocus,
        )
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // 页面从右侧滑入（菜单在右上角，点开从右边拉出）：页 i 的偏移 = (i - 进度) * 宽度
        val pageWidthPx = constraints.maxWidth.toFloat()
        drawerWidthPx[0] = pageWidthPx
        val menuWidth = minOf(maxWidth * 0.78f, 320.dp)

        Box(
            Modifier
                .fillMaxSize()
                .clipToBounds()
        ) {
        // ---- 第一栏：课表（默认页）----
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { translationX = (0f - drawerProgress.value) * pageWidthPx }
        ) {
        Box(Modifier.fillMaxSize()) {
        // 背景层单独注册为玻璃折射源：纯色 + 自定义背景图（供整张课表卡片 blur/lens/vibrancy 折射）
        Box(
            Modifier
                .matchParentSize()
                .layerBackdrop(glassBackdrop)
                .background(if (scheduleBg == null) appBackground() else androidx.compose.ui.graphics.SolidColor(Color.Transparent))
        ) {
            com.fengshao.school.ui.components.PageBackgroundLayer(
                bitmap = scheduleBg,
                fit = settings.pageBgScheduleFit,
                alpha = settings.pageBgScheduleAlpha.coerceIn(0f, 1f),
                modifier = Modifier.matchParentSize(),
                livePath = scheduleBgLive,
                active = scheduleActive,
            )
        }
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
        if (arrange == null) {
        Spacer(Modifier.height(2.dp))

        // ---- 头部：紧凑版（通知中心卡片已移到抽屉第二栏，课表整体上提）----
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val avatar = profileAvatar
            if (avatar != null) {
                // 头像匀速旋转：速度与方向来自「主题 → 个人信息」；页面不在前台时停转，避免后台空耗帧
                val spinState = com.fengshao.school.ui.profile.rememberAvatarSpinAngleState(
                    speedDegPerSec = settings.profileAvatarSpinSpeed,
                    clockwise = settings.profileAvatarSpinClockwise,
                    enabled = scheduleActive,
                )
                Image(
                    bitmap = avatar.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(40.dp)
                        .graphicsLayer { rotationZ = spinState.value }
                        .clip(RoundedCornerShape(percent = settings.profileAvatarCorner.coerceIn(0, 50))),
                )
            } else {
                Text(
                    greetEmoji,
                    fontSize = 29.sp,
                    // ColorOS 等把 emoji 渲染成方形单色字形：强制用系统彩色 emoji 字体
                    fontFamily = FontFamily(android.graphics.Typeface.create("sans-serif-emoji", android.graphics.Typeface.NORMAL)),
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    settings.profileName.ifBlank { greetingText },
                    fontSize = 19.sp,
                    lineHeight = 23.sp,
                    fontWeight = FontWeight.Bold,
                    color = InkDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    com.fengshao.school.data.SpecialDates.captionFor(
                        mode = settings.profileMottoMode,
                        customMotto = settings.profileMotto,
                        weatherLine = weather?.line,
                        graduationDay = settings.graduationEpochDay,
                        birthdayDay = settings.birthdayEpochDay,
                    ),
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    color = InkGray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // 右上角菜单按钮（「=」图标，替代原「+」）：点开从右侧拉出图标+文字抽屉
            MenuButton(onClick = { menuOpen = true }, showBadge = xuexitong.unreadCount > 0)
        }

        // ---- 周次条（液态玻璃）：像智慧教务一样直接点选任意一周；默认把当前周滚到最左侧 ----
        val weekListState = rememberLazyListState()
        LaunchedEffect(state.week, settings.termWeeks) {
            val idx = (state.week - 1).coerceIn(0, (settings.termWeeks - 1).coerceAtLeast(0))
            weekListState.animateScrollToItem(idx)
        }
        val realWeek = TermCalculator.weekOf(termStart, today)
        LazyRow(
            state = weekListState,
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(settings.termWeeks.coerceAtLeast(1), key = { it }) { idx ->
                val w = idx + 1
                val ws = TermCalculator.weekStart(termStart, w)
                val we = ws.plusDays(6)
                val selected = w == state.week
                LiquidButton(
                    onClick = { viewModel.selectWeek(w) },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (selected) BrandGreen.copy(alpha = 0.88f) else Color.Transparent,
                        contentColor = if (selected) Color.White else InkDark,
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            if (w == realWeek) "第 ${w} 周 · 本周" else "第 ${w} 周",
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                        Text(
                            "${ws.monthValue}/${ws.dayOfMonth}-${we.monthValue}/${we.dayOfMonth}",
                            fontSize = 9.sp,
                            lineHeight = 11.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
            item {
                Text(term.label, fontSize = 10.sp, color = InkGray, modifier = Modifier.padding(horizontal = 4.dp))
            }
        }
        } else {
            // 排课模式下顶替问候与智能卡的窄条：把可视高度全部让给课表
            ArrangeTopBar(onExit = { arrange = null })
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "第 ${state.week} 周",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = InkDark,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    I18n.t(R.string.i18n_0995),
                    fontSize = 11.sp,
                    color = InkGray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // ---- 课表卡片：底部给悬浮玻璃底栏让位，课表自适应压缩成一屏；左右拖拽切换周次 ----
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = if (arrange == null) 74.dp else 0.dp)
        ) {
            // 整张课表卡片 = 一块真实 Liquid Glass：对背景层做 blur + lens 折射 + vibrancy 饱和透射，
            // 内部时间栏 / 日期表头 / 网格全透明，单节课程卡保持原本配色不做玻璃处理
            val schedCardAlpha = if (scheduleBg != null) 0.78f else 1f
            Column(
                Modifier
                    .fillMaxSize()
                    .liquidGlassSurface(
                        backdrop = glassBackdrop,
                        elevation = GlassElevation.Chrome,
                        // 自定义背景图时不做整卡模糊，否则背景透明度拉满仍会雾蒙蒙；
                        // 保留 lens 边缘折射 + 高光，背景图保持清晰
                        blurDp = if (scheduleBg != null) 0f else 8f,
                        lensDp = 22.dp,
                        chromatic = true,
                        corner = 28.dp,
                        shadowAlpha = 0f,
                        highlightAlpha = if (IsDark) 0f else 0.85f,
                        edgeColor = if (IsDark) Color.Transparent else GlassEdge,
                        onSurface = {
                            drawRect(
                                if (IsDark) Color(0xFF17171B).copy(alpha = if (scheduleBg != null) 0.16f else 0.36f)
                                else Color.White.copy(alpha = if (scheduleBg != null) 0.06f else 0.22f)
                            )
                        },
                    )
                    .clip(CardShape) // 子元素背景（表头/网格）不越过圆角
                    // 排课时不能再左右拖周次：横向手势要让给"拖着色块换天"
                    .then(
                        if (arrange == null) Modifier.pointerDragWeekSwitch { delta -> viewModel.changeWeek(delta) }
                        else Modifier
                    )
            ) {
                WeekAnimatedGrid(
                    state = state,
                    courses = courses,
                    paletteMap = paletteMap,
                    termStart = termStart,
                    today = today,
                    draft = arrange?.let { a ->
                        GridDraft(
                            slots = a.slots,
                            activeIndex = a.activeIndex,
                            conflictIndexes = a.conflictIndexes,
                            label = a.name,
                            place = a.place,
                            onGesture = a::onGesture,
                        )
                    },
                    onCourseClick = { if (arrange == null) detailCourse = it },
                    fitToHeight = arrange == null,
                    cardStyle = settings.courseCardStyle,
                    cardTranslucent = true,
                    cardAlpha = schedCardAlpha,
                )
            }
        }

        // 底部精简表单：只填"课程信息"，时间已经在上面拖好了
        arrange?.let { a ->
            ArrangePanel(
                state = a,
                periodTimes = settings.periodTimes(),
                onCancel = { arrange = null },
                onSave = {
                    a.build().forEach { viewModel.addCustomCourse(it) }
                    arrange = null
                    val label = a.name.trim()
                    Toast.makeText(context, "已排入课表：$label", Toast.LENGTH_SHORT).show()
                },
            )
        }
        } // 课表 Column
        } // 第一栏外层 Box
        } // 第一栏页 Box

        // ---- 第二栏：通知中心（整页，作业全文可读；从右侧滑入）----
        if (1 in visitedPanes) Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { translationX = (1f - drawerProgress.value) * pageWidthPx }
        ) {
            NoticeCenterPage(
                notices = xuexitong.notices,
                doneTaskKeys = xuexitong.doneTaskKeys,
                doneTaskTimes = xuexitong.doneTaskTimes,
                serviceAlerts = serviceAlerts,
                nextClass = nextClassUi?.takeIf {
                    it.statusTitle.startsWith("下一节课") || it.statusTitle.startsWith("正在上课")
                },
                unreadCount = xuexitong.unreadCount,
                lastFetchAt = xuexitong.lastFetchAt,
                loggedIn = xuexitong.loggedIn,
                sessionExpired = xuexitong.sessionExpired,
                busy = xuexitong.busy,
                courses = courses,
                headerModifier = drawerDragModifier,
                onMenuClick = { menuOpen = true },
                onRefresh = { xuexitongModel.refresh() },
                dismissedTaskKeys = xuexitong.dismissedTaskKeys,
                homeworkStatusByTaskKey = xuexitong.homeworkStatusByTaskKey,
                onTaskDone = { key, done -> xuexitongModel.setTaskDone(key, done) },
                onTasksDismiss = { keys -> xuexitongModel.dismissTasks(keys) },
                onAlertRead = { id ->
                    com.fengshao.school.notify.LocalAlertStore.markRead(context, id)
                    serviceAlerts = com.fengshao.school.notify.LocalAlertStore.list(context)
                },
                onAlertDismiss = { id ->
                    com.fengshao.school.notify.LocalAlertStore.remove(context, id)
                    serviceAlerts = com.fengshao.school.notify.LocalAlertStore.list(context)
                },
                onOpenService = { kind ->
                    animateDrawerTo(0)
                    when (kind) {
                        com.fengshao.school.notify.LocalAlertKind.ELEC_LOW -> viewModel.setTab(1)
                        com.fengshao.school.notify.LocalAlertKind.WASHER_DONE -> viewModel.setTab(2)
                    }
                },
                onConnect = {
                    animateDrawerTo(0)
                    showXuexitongLogin = true
                },
                onOpenChaoxing = { XuexitongLauncher.open(context) },
                now = nowMillis,
            )
        }

        // ---- 第三栏：我的德育分（智慧教务 /student/moralEdu + /student/moralEdu/recordList）----
        if (2 in visitedPanes) Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { translationX = (2f - drawerProgress.value) * pageWidthPx }
        ) {
            com.fengshao.school.ui.jw.JwMoralEduPage(
                headerModifier = drawerDragModifier,
                onMenuClick = { menuOpen = true },
            )
        }

        // ---- 第四栏：课程表洞察（课程异动 + 课表统计；从抽拉卡片进入）----
        if (3 in visitedPanes) Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { translationX = (3f - drawerProgress.value) * pageWidthPx }
        ) {
            com.fengshao.school.ui.discover.DiscoverScreen(
                viewModel,
                headerModifier = drawerDragModifier,
                onMenuClick = { menuOpen = true },
            )
        }

        // ---- 第五栏：总评成绩查询（智慧教务 /student/myTotalScore + totalScoreStat）----
        if (4 in visitedPanes) Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { translationX = (4f - drawerProgress.value) * pageWidthPx }
        ) {
            com.fengshao.school.ui.jw.JwTotalScorePage(
                headerModifier = drawerDragModifier,
                onMenuClick = { menuOpen = true },
            )
        }

        // ---- 第六栏：日常成绩查询（智慧教务 /student/score）----
        if (5 in visitedPanes) Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { translationX = (5f - drawerProgress.value) * pageWidthPx }
        ) {
            com.fengshao.school.ui.jw.JwDailyScorePage(
                headerModifier = drawerDragModifier,
                onMenuClick = { menuOpen = true },
            )
        }

        // ---- 第七栏：我的考勤（智慧教务 /student_server/student_attendance）----
        if (6 in visitedPanes) Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { translationX = (6f - drawerProgress.value) * pageWidthPx }
        ) {
            com.fengshao.school.ui.jw.JwAttendancePage(
                headerModifier = drawerDragModifier,
                onMenuClick = { menuOpen = true },
            )
        }

        // ---- 第八栏：报修（智慧教务 /repair/list + /repair/statistics）----
        if (7 in visitedPanes) Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { translationX = (7f - drawerProgress.value) * pageWidthPx }
        ) {
            com.fengshao.school.ui.jw.JwRepairPage(
                headerModifier = drawerDragModifier,
                onMenuClick = { menuOpen = true },
            )
        }

        // ---- 第九栏：取件身份码（从「我的」页迁入；从右侧滑入）----
        if (8 in visitedPanes) Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { translationX = (8f - drawerProgress.value) * pageWidthPx }
        ) {
            PickupIdentityPage(
                headerModifier = drawerDragModifier,
                onMenuClick = { menuOpen = true },
            )
        }

        // ---- 第十栏：抖音无水印（解析分享链接 → 预览并保存视频 / 图片 / 实况；从右侧滑入）----
        if (9 in visitedPanes) Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { translationX = (9f - drawerProgress.value) * pageWidthPx }
        ) {
            com.fengshao.school.ui.douyin.DouyinNoWmPage(
                headerModifier = drawerDragModifier,
                onMenuClick = { menuOpen = true },
            )
        }

        // ---- 第十一栏：豆包无水印（粘贴豆包分享链接 → 解析无水印原图；从右侧滑入）----
        if (10 in visitedPanes) Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { translationX = (10f - drawerProgress.value) * pageWidthPx }
        ) {
            com.fengshao.school.ui.doubao.DoubaoNoWmPage(
                headerModifier = drawerDragModifier,
                onMenuClick = { menuOpen = true },
            )
        }

        } // 页面区域 Box

        // ---- 右侧抽屉菜单：点右上角「=」拉出图标 + 文字标签 ----
        AnimatedVisibility(
            visible = menuOpen,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.32f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { menuOpen = false }
            )
        }
        AnimatedVisibility(
            visible = menuOpen,
            enter = slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { it },
            exit = slideOutHorizontally(tween(200)) { it },
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            RightMenuDrawer(
                active = activePage,
                unreadCount = xuexitong.unreadCount,
                onSelect = { index ->
                    menuOpen = false
                    if (index != activePage) animateDrawerTo(index)
                },
                modifier = Modifier.width(menuWidth),
                background = drawerBg,
                backgroundLive = drawerBgLive,
                backgroundFit = settings.drawerBackgroundFit,
                backgroundAlpha = settings.drawerBackgroundAlpha,
                backgroundActive = scheduleActive,
            )
        }
    }

    // ---- 学习通登录 ----
    if (showXuexitongLogin) {
        ModalBottomSheet(
            onDismissRequest = { showXuexitongLogin = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SheetColor,
        ) {
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 28.dp)) {
                XuexitongLogin(
                    state = xuexitong,
                    model = xuexitongModel,
                    showHeading = true,
                    submitLabel = if (xuexitong.sessionExpired) I18n.t(R.string.i18n_0998) else I18n.t(R.string.i18n_0999),
                )
                ServiceMessage(xuexitong.message, xuexitong.error)
            }
        }
    }

    // ---- "+" 面板 ----
    if (showPlusSheet) {
        ModalBottomSheet(
            onDismissRequest = { showPlusSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SheetColor,
        ) {
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 28.dp)) {
                Text(I18n.t(R.string.i18n_1000), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = InkDark)
                Spacer(Modifier.height(8.dp))
                PlusAction(Icons.Outlined.Checkroom, I18n.t(R.string.i18n_1001)) {
                    showPlusSheet = false
                    arrange = buildArrangeState(null, courses, settings.termWeeks, termStart)
                }
                PlusAction(Icons.Filled.Search, I18n.t(R.string.i18n_1002)) { showPlusSheet = false; showSearch = true }
                PlusAction(Icons.Outlined.CalendarMonth, I18n.t(R.string.i18n_1003)) { showPlusSheet = false; showWeekSheet = true }
                PlusAction(Icons.Filled.Refresh, I18n.t(R.string.i18n_1004)) { showPlusSheet = false; viewModel.refresh() }
                PlusAction(Icons.Filled.Today, I18n.t(R.string.i18n_1005)) { showPlusSheet = false; viewModel.jumpToday() }
                HorizontalDivider(color = if (IsDark) Color(0xFF2C2C32) else Color(0xFFE0E0E0))
                PlusAction(Icons.AutoMirrored.Outlined.Logout, I18n.t(R.string.i18n_0211), tint = Color(0xFFD64541)) {
                    showPlusSheet = false
                    askLogout = true
                }
            }
        }
    }
    if (askLogout) {
        com.fengshao.school.ui.glass.LogoutConfirmDialog(
            onConfirm = {
                askLogout = false
                viewModel.logout()
            },
            onDismiss = { askLogout = false },
        )
    }

    // ---- 学期 / 周次选择 ----
    if (showWeekSheet) {
        ModalBottomSheet(
            onDismissRequest = { showWeekSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SheetColor,
        ) {
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
                Text(I18n.t(R.string.i18n_1006), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = InkDark)
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TermCalculator.selectableTerms(term).forEach { t ->
                        FilterChip(
                            selected = t == term,
                            onClick = {
                                viewModel.selectTerm(t)
                                showWeekSheet = false
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = ChipBg,
                                selectedContainerColor = ChipSelBg,
                                labelColor = ChipText,
                                selectedLabelColor = ChipSelText,
                            ),
                            label = { Text("${t.xnm}-${(t.xnm + 1) % 100} 第${t.term}学期") },
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(I18n.t(R.string.i18n_1007), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = InkDark)
                    Spacer(Modifier.weight(1f))
                    LiquidTextButton(onClick = {
                        viewModel.jumpToday()
                        showWeekSheet = false
                    }) { Text(I18n.t(R.string.i18n_1005), color = BrandGreen) }
                }
                val realWeek = TermCalculator.weekOf(termStart, today)
                if (today.isBefore(termStart) || realWeek > settings.termWeeks) {
                    Text(
                        if (today.isBefore(termStart)) "本学期尚未开始" else "本学期已结束（共 ${settings.termWeeks} 周）",
                        fontSize = 12.sp,
                        color = InkGray,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (w in 1..settings.termWeeks) {
                        FilterChip(
                            selected = w == state.week,
                            onClick = {
                                viewModel.selectWeek(w)
                                showWeekSheet = false
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = ChipBg,
                                selectedContainerColor = ChipSelBg,
                                labelColor = ChipText,
                                selectedLabelColor = ChipSelText,
                            ),
                            label = {
                                Text(if (w == realWeek && !today.isBefore(termStart)) "本周($w)" else "$w")
                            },
                        )
                    }
                }
            }
        }
    }

    // ---- 搜索 ----
    if (showSearch) {
        SearchSheet(
            courses = courses,
            paletteMap = paletteMap,
            periodTimes = settings.periodTimes(),
            onDismiss = { showSearch = false },
            onPick = {
                showSearch = false
                detailCourse = it
            },
        )
    }

    // ---- 添加课程（可带「课表异动」预填） ----

    // ---- 课程详情 ----
    detailCourse?.let { course ->
        var noteEditor by remember(course.stableKey) { mutableStateOf<CourseNote?>(null) }
        var noteEditorOpen by remember(course.stableKey) { mutableStateOf(false) }
        // 查看与编辑分两层：点笔记先看（大图/全文），要改再点笔进编辑器
        var noteView by remember(course.stableKey) { mutableStateOf<CourseNote?>(null) }
        val courseNotes = state.courseNotes.filter { it.course == course.name }
        // 详情页在「查看/编辑」开着时收起：两层 BottomSheet 叠在一起，下层卡片会透上来，
        // 看起来像渲染错位；关掉上层（保存/返回）详情页会原样回来
        if (!noteEditorOpen && noteView == null) {
            CourseDetailSheet(
                course = course,
                periodTimes = settings.periodTimes(),
                notes = courseNotes,
                onDismiss = { detailCourse = null },
                onAddNote = {
                    noteEditor = null
                    noteEditorOpen = true
                },
                onOpenNote = { noteView = it },
                onToggleNoteDone = { viewModel.setCourseNoteDone(it.id, !it.done) },
            )
        }
        noteView?.let { viewed ->
            // 笔记可能刚被删除或改了勾选状态，永远按 id 取最新一份
            val live = state.courseNotes.firstOrNull { it.id == viewed.id } ?: viewed
            NoteViewSheet(
                courseName = course.name,
                note = live,
                onDismiss = { noteView = null },
                onEdit = {
                    noteEditor = live
                    noteView = null
                    noteEditorOpen = true
                },
                onDelete = {
                    viewModel.deleteCourseNote(live.id)
                    noteView = null
                },
            )
        }
        if (noteEditorOpen) {
            NoteEditorSheet(
                courseName = course.name,
                existing = noteEditor,
                onDismiss = { noteEditorOpen = false },
                onSave = {
                    viewModel.saveCourseNote(it)
                    noteEditorOpen = false
                    Toast.makeText(context, I18n.t(R.string.i18n_1008), Toast.LENGTH_SHORT).show()
                },
                onDelete = {
                    viewModel.deleteCourseNote(it)
                    noteEditorOpen = false
                },
                onImportImage = { bytes -> viewModel.importNoteImage(bytes) },
            )
        }
    }
}

// ---------------------------------------------------------------- 周视图网格

@Composable
private fun WeekAnimatedGrid(
    state: com.fengshao.school.ui.MainUiState,
    courses: List<CourseBlock>,
    paletteMap: Map<String, CoursePalette>,
    termStart: LocalDate,
    today: LocalDate,
    draft: GridDraft? = null,
    onCourseClick: (CourseBlock) -> Unit,
    /** 首页默认开启：按可视高度压缩行高，9 节/晚自习也能一屏看全，不用下滑 */
    fitToHeight: Boolean = false,
    cardStyle: String = "e",
    cardTranslucent: Boolean = false,
    cardAlpha: Float = 1f,
) {
    val settings = state.settings
    AnimatedContent(
        targetState = state.week,
        transitionSpec = {
            val dir = if (targetState > initialState) 1 else -1
            val move = tween<IntOffset>(300, easing = FastOutSlowInEasing)
            (slideInHorizontally(move) { it * dir } + fadeIn(tween(180))) togetherWith
                (slideOutHorizontally(move) { -it * dir } + fadeOut(tween(180)))
        },
        label = "weekSlide",
    ) { week ->
        val ws = TermCalculator.weekStart(termStart, week)
        val wc = courses.filter { it.coversWeek(week) && it.stableKey !in settings.hiddenCourses }
        val we = ws.plusDays(6)
        val dow = today.takeIf { !it.isBefore(ws) && !it.isAfter(we) }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val density = androidx.compose.ui.platform.LocalDensity.current
            val maxPeriod = maxOf(8, wc.maxOfOrNull { it.endPeriod } ?: 8)
            val rowHeight = if (fitToHeight) {
                val headerPx = with(density) { ScheduleHeaderHeight.toPx() }
                val fitDp = with(density) { ((constraints.maxHeight - headerPx) / maxPeriod).toDp() } - 1.dp
                fitDp.coerceIn(36.dp, 76.dp)
            } else {
                ScheduleRowHeight
            }
            val listScroll = rememberScrollState()
            SyncBarScrim(listScroll)
            // 排课时把草稿时段滚进视野：点「加时段」会挑一段最近的空闲时间（常在 9-11 节），
            // 它可能落在屏幕外，不滚过去用户会以为按钮点了没反应
            val draftTop = draft?.slots?.getOrNull(draft.activeIndex)?.start
            LaunchedEffect(draftTop) {
                if (draftTop == null) return@LaunchedEffect
                val rowPx = with(density) { rowHeight.toPx() }
                // 往上留一行做上下文，别把草稿卡顶到表头下面
                val target = ((draftTop - 2) * rowPx).toInt().coerceAtLeast(0)
                listScroll.animateScrollTo(target)
            }
            // 星期表头默认锁定：表头固定在上，只有网格主体上下滚动（用户要求下滑看课不丢表头）
            ScheduleGrid(
                weekCourses = wc,
                weekStart = ws,
                today = dow,
                periodTimes = settings.periodTimes(),
                paletteMap = paletteMap,
                showWeekend = settings.showWeekend,
                draft = draft,
                onCourseClick = onCourseClick,
                modifier = Modifier.fillMaxSize(),
                pinnedHeader = true,
                scrollState = listScroll,
                // 首页已给底栏让出空间且自适应行高，不再需要底部大留白
                bottomSpacer = if (fitToHeight) 0.dp else 116.dp,
                rowHeight = rowHeight,
                cardStyle = cardStyle,
                cardTranslucent = cardTranslucent,
                cardAlpha = cardAlpha,
            )
        }
    }
}

// ---------------------------------------------------------------- 通用组件

@Composable
private fun GlassCircleButton(
    icon: ImageVector,
    contentDescription: String,
    backdrop: Backdrop,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(stiffness = 500f),
        label = "glassBtnScale",
    )
    Box(
        Modifier
            .size(44.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .liquidGlassSurface(backdrop = backdrop, elevation = GlassElevation.Control)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, Modifier.size(20.dp), tint = InkDark)
    }
}

@Composable
private fun PlusAction(
    icon: ImageVector,
    title: String,
    tint: Color = InkDark,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = if (tint == InkDark) BrandGreen else tint)
        Spacer(Modifier.width(12.dp))
        Text(title, fontSize = 14.sp, color = tint)
    }
}

/** 课表滚动 → 底栏遮罩联动（滚动时加深，静止回透） */
@Composable
private fun SyncBarScrim(scrollState: androidx.compose.foundation.ScrollState) {
    LaunchedEffect(scrollState) {
        snapshotFlow { scrollState.isScrollInProgress }
            .collectLatest { scrolling ->
                animate(
                    initialValue = GlassBarState.scrimBoost,
                    targetValue = if (scrolling) 1f else 0f,
                    animationSpec = tween(400),
                ) { v, _ -> GlassBarState.scrimBoost = v }
            }
    }
}

/** 左右拖拽切换上一周/下一周 */
private fun Modifier.pointerDragWeekSwitch(onSwitch: (Int) -> Unit): Modifier =
    pointerInput(Unit) {
        var acc = 0f
        detectHorizontalDragGestures(
            onDragStart = { acc = 0f },
            onDragEnd = {
                if (acc < -90f) onSwitch(1) else if (acc > 90f) onSwitch(-1)
            },
        ) { change, dragAmount ->
            acc += dragAmount
            change.consume()
        }
    }

// ---------------------------------------------------------------- 课程详情

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CourseDetailSheet(
    course: CourseBlock,
    periodTimes: List<PeriodTime>,
    notes: List<CourseNote>,
    onDismiss: () -> Unit,
    onAddNote: () -> Unit,
    onOpenNote: (CourseNote) -> Unit,
    onToggleNoteDone: (CourseNote) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SheetColor,
    ) {
        Column(
            Modifier
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // 用课程自己的配色和首字做图标：与课表网格里的色块对得上，
                // 比所有课共用一个蓝色书本更能让人确认「点对了哪门课」
                CourseMonogram(course.name, size = 58.dp, corner = 17.dp, fontSize = 23.sp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        course.name,
                        fontSize = 19.sp,
                        lineHeight = 25.sp,
                        fontWeight = FontWeight.Bold,
                        color = InkDark,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "${course.teacher.takeIf { it.isNotBlank() }?.let { I18n.personName(it) } ?: "教师待定"} · ${course.place.ifBlank { "教室待定" }}",
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = InkMid,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            DetailInfoRow(
                Icons.Outlined.Schedule, I18n.t(R.string.i18n_1009),
                "${DAY_NAMES.getOrElse(course.dayOfWeek - 1) { "" }} ${periodRangeText(periodTimes, course.startPeriod, course.endPeriod)}（${periodSpanText(course.startPeriod, course.endPeriod)}）",
            )
            DetailInfoRow(Icons.Outlined.Notes, I18n.t(R.string.i18n_1007), course.weeksText.ifBlank { course.weeks.joinToString(I18n.t(R.string.i18n_1010)) })
            DetailInfoRow(Icons.Outlined.LocationOn, I18n.t(R.string.i18n_1011), course.place.ifBlank { "—" })
            DetailInfoRow(Icons.Outlined.Person, I18n.t(R.string.i18n_0758), course.teacher.takeIf { it.isNotBlank() }?.let { I18n.personName(it) } ?: "—")
            DetailInfoRow(Icons.Outlined.LocationCity, I18n.t(R.string.i18n_1012), course.campus.ifBlank { "—" })
            DetailInfoRow(Icons.Outlined.School, I18n.t(R.string.i18n_1013), course.className.ifBlank { "—" })

            Spacer(Modifier.height(18.dp))
            CourseNotesSection(
                notes = notes,
                onAdd = onAddNote,
                onOpen = onOpenNote,
                onToggleDone = onToggleNoteDone,
            )
        }
    }
}

@Composable
private fun DetailInfoRow(icon: ImageVector, label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(17.dp), tint = InkGray)
        Spacer(Modifier.width(10.dp))
        Text(label, fontSize = 13.sp, color = InkGray, modifier = Modifier.width(44.dp))
        Text(
            value,
            fontSize = 13.sp,
            color = InkDark,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
    }
}

// ---------------------------------------------------------------- 搜索

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchSheet(
    courses: List<CourseBlock>,
    paletteMap: Map<String, CoursePalette>,
    periodTimes: List<PeriodTime>,
    onDismiss: () -> Unit,
    onPick: (CourseBlock) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SheetColor,
    ) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it.take(50) },
                placeholder = { Text(I18n.t(R.string.i18n_1014)) },
                leadingIcon = { Icon(Icons.Filled.Search, null, tint = InkGray) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            val trimmed = query.trim()
            val results = if (trimmed.isEmpty()) emptyList() else courses.filter {
                it.name.contains(trimmed, true) ||
                    it.teacher.contains(trimmed, true) ||
                    it.place.contains(trimmed, true)
            }
            if (results.isEmpty()) {
                Text(
                    if (trimmed.isEmpty()) I18n.t(R.string.i18n_1015) else I18n.t(R.string.i18n_1016),
                    fontSize = 13.sp,
                    color = InkGray,
                    modifier = Modifier.padding(vertical = 18.dp).fillMaxWidth(),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            } else {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    results.forEach { c ->
                        SearchResultRow(c, periodTimes, paletteMap, onClick = { onPick(c) })
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultRow(
    course: CourseBlock,
    periodTimes: List<PeriodTime>,
    paletteMap: Map<String, CoursePalette>,
    onClick: () -> Unit,
) {
    val pal = paletteMap[course.name] ?: paletteFor(course.name)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(pal.container))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(course.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = InkDark)
            Text(
                "${periodRangeText(periodTimes, course.startPeriod, course.endPeriod)} · ${course.place}",
                fontSize = 12.sp,
                color = InkMid,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(DAY_NAMES.getOrElse(course.dayOfWeek - 1) { "" }, fontSize = 12.sp, color = InkGray)
        Spacer(Modifier.width(8.dp))
        Text("第${course.startPeriod}-${course.endPeriod}节", fontSize = 12.sp, color = InkGray)
    }
}



// ---------------------------------------------------------------- 动态课程状态

private data class CourseStatus(
    val title: String,
    val name: String,
    val timeText: String,
    val place: String,
    /** 任课老师：首页卡把它和教室并排做成两个小胶囊。 */
    val teacher: String = "",
    /** 「周一 第2-3节」：直接给课表格子里的坐标，比纯时间更容易对上课程表。 */
    val dayPeriod: String = "",
    /** 正在上课或距上课 ≤ 30 分钟：首页卡片自动切到课程模式。 */
    val autoFocus: Boolean = false,
)

private fun durationText(minutes: Long): String =
    if (minutes < 60) "${minutes}分钟"
    else "${minutes / 60}小时" + (if (minutes % 60 > 0) "${minutes % 60}分钟" else "")

private fun computeCourseStatus(
    courses: List<CourseBlock>,
    hidden: Set<String>,
    today: LocalDate,
    now: LocalTime,
    termStart: LocalDate,
    termWeeks: Int,
    pts: List<PeriodTime>,
): CourseStatus? {
    if (courses.isEmpty() || pts.isEmpty()) return null
    val realWeek = TermCalculator.weekOf(termStart, today)
    val inTerm = !today.isBefore(termStart) && realWeek <= termWeeks

    fun startOf(p: Int) = pts.getOrNull(p - 1)?.let { LocalTime.of(it.startHour, it.startMinute) }
    fun endOf(p: Int) = pts.getOrNull(p - 1)?.let { LocalTime.of(it.endHour, it.endMinute) }
    fun dayCourses(day: LocalDate, week: Int): List<CourseBlock> =
        courses.filter {
            it.dayOfWeek == day.dayOfWeek.value && week in it.weeks && it.stableKey !in hidden
        }.sortedBy { it.startPeriod }

    // 卡片上「周一 第2-3节」这两个信息来自课表格子本身，用户对着课表能立刻定位
    fun dayPeriodOf(day: LocalDate, c: CourseBlock): String {
        val wd = DAY_NAMES.getOrElse(day.dayOfWeek.value - 1) { "" }
        val start = c.startPeriod
        val end = c.endPeriod
        // DAY_NAMES 本身已带「周」字（周一…周日），此处不再重复加前缀；节次片段三语取词
        val period = if (end > start) {
            I18n.tri("第${start}-${end}节", "Periods $start–$end", "คาบ $start–$end")
        } else {
            I18n.tri("第${start}节", "Period $start", "คาบที่ $start")
        }
        return "$wd $period"
    }

    if (inTerm) {
        val list = dayCourses(today, realWeek)
        for (c in list) {
            val st = startOf(c.startPeriod)
            val en = endOf(c.endPeriod)
            if (st != null && en != null && !now.isBefore(st) && !now.isAfter(en)) {
                val mins = java.time.Duration.between(now, en).toMinutes().coerceAtLeast(0)
                return CourseStatus(
                    "正在上课 · 还有${durationText(mins)}下课", c.name, "$st–$en", c.place,
                    teacher = c.teacher,
                    dayPeriod = dayPeriodOf(today, c),
                    autoFocus = true,
                )
            }
        }
        for (c in list) {
            val st = startOf(c.startPeriod) ?: continue
            if (now.isBefore(st)) {
                val mins = java.time.Duration.between(now, st).toMinutes()
                return CourseStatus(
                    "下一节课 · ${durationText(mins)}后", c.name, "$st–${endOf(c.endPeriod)}", c.place,
                    teacher = c.teacher,
                    dayPeriod = dayPeriodOf(today, c),
                    autoFocus = mins <= 30,
                )
            }
        }
    }
    for (d in 1..7L) {
        val day = today.plusDays(d)
        val week = TermCalculator.weekOf(termStart, day)
        if (week < 1 || week > termWeeks) continue
        val first = dayCourses(day, week).firstOrNull() ?: continue
        val st = startOf(first.startPeriod) ?: continue
        val dayLabel = if (d == 1L) "明天" else DAY_NAMES.getOrElse(day.dayOfWeek.value - 1) { "" }
        return CourseStatus(
            "下一节课 · $dayLabel $st", first.name, "$st–${endOf(first.endPeriod)}", first.place,
            teacher = first.teacher,
            dayPeriod = dayPeriodOf(day, first),
        )
    }
    return if (inTerm) CourseStatus(I18n.t(R.string.i18n_1018), I18n.t(R.string.i18n_1019), "", "")
    else CourseStatus(I18n.t(R.string.i18n_1020), I18n.t(R.string.i18n_1021), "", "")
}

// ---------------------------------------------------------------- 平潭校区天气

@Serializable
private data class CampusWeatherResp(
    val current: Current? = null,
    @Suppress("PropertyName") val minutely_15: Minutely? = null,
)

@Serializable
private data class Current(val temperature_2m: Double = 0.0, val weather_code: Int = 0)

@Serializable
private data class Minutely(@Suppress("PropertyName") val precipitation: List<Double> = emptyList())

private object WeatherHttp {
    val client = com.fengshao.school.data.net.NetworkCore.client.newBuilder()
        .callTimeout(4, TimeUnit.SECONDS)
        .build()
}

/** 拉取福信平潭校区（福建平潭，25.50N 119.79E）当前天气与未来两小时降水；任何失败返回 null 并隐藏天气行 */
private data class WeatherNow(val emoji: String, val line: String)

private suspend fun fetchCampusWeather(): WeatherNow? = withContext(Dispatchers.IO) {
    runCatching {
        val url = "https://api.open-meteo.com/v1/forecast" +
            com.fengshao.school.data.local.CampusLocation.WEATHER_QUERY +
            "&current=temperature_2m,weather_code" +
            "&minutely_15=precipitation&forecast_minutely_15=8" +
            "&timezone=Asia%2FShanghai"
        WeatherHttp.client.newCall(Request.Builder().url(url).build()).execute().use { resp ->
            val body = resp.body?.string() ?: return@withContext null
            val w = Json { ignoreUnknownKeys = true }.decodeFromString(CampusWeatherResp.serializer(), body)
            val cur = w.current ?: return@withContext null
            val (emoji, desc) = when (cur.weather_code) {
                0 -> "☀️" to I18n.t(R.string.i18n_1022)
                1 -> "🌤️" to I18n.t(R.string.i18n_1023)
                2 -> "⛅" to I18n.t(R.string.i18n_1024)
                3 -> "☁️" to I18n.t(R.string.i18n_1025)
                45, 48 -> "🌫️" to I18n.t(R.string.i18n_1026)
                in 51..57 -> "🌦️" to I18n.t(R.string.i18n_1027)
                in 61..67, in 80..82 -> "🌧️" to I18n.t(R.string.i18n_1028)
                in 71..77, in 85..86 -> "❄️" to I18n.t(R.string.i18n_1029)
                in 95..99 -> "⛈️" to I18n.t(R.string.i18n_1030)
                else -> "⛅" to I18n.t(R.string.i18n_1024)
            }
            val slots = w.minutely_15?.precipitation.orEmpty().take(8)
            val firstRain = slots.indexOfFirst { it > 0.05 }
            val advice = when {
                firstRain == 0 -> I18n.t(R.string.i18n_1031)
                firstRain > 0 -> "约${firstRain * 15}分钟后有雨"
                else -> ""
            }
            val line = listOf("$emoji ${cur.temperature_2m.roundToInt()}°", desc, advice)
                .filter { it.isNotBlank() }
                .joinToString(" · ")
            WeatherNow(emoji, line)
        }
    }.getOrNull()
}



/**
 * 进入画布排课模式：
 * - 从「课表异动」进来时，通知里写明的新时间直接作为幽灵块涂在课表上，用户确认即可；
 *   互调 / 停课 / 待确认的原文没写新时间，就留一个空格让他自己点。
 * - 从「+ 添加课程」进来时，自动找当天最近的一个空位作为起点。
 */
private fun buildArrangeState(
    change: com.fengshao.school.data.notice.ScheduleChange?,
    courses: List<CourseBlock>,
    termWeeks: Int,
    termStart: LocalDate,
): ArrangeState {
    val known = change != null && change.applicable
    val day = if (known) change?.toDate?.dayOfWeek?.value else null
    val start = if (known) change?.toStartPeriod else null
    val end = if (known) change?.toEndPeriod else null
    val slot = if (day != null && start != null) {
        ArrangeSlot(day, start, (end ?: start).coerceAtLeast(start))
    } else {
        // 没有指定时间：从今天这一列往下找一段两节的空位
        val todayDay = TermCalculator.today().dayOfWeek.value
        firstFreeSlot(courses, todayDay)
    }
    val week = if (known) {
        TermCalculator.weekOf(termStart, change?.toDate ?: TermCalculator.today())
            .coerceIn(1, termWeeks)
    } else null
    return ArrangeState(
        courses = courses,
        termWeeks = termWeeks,
        prefillName = change?.courseName.orEmpty(),
        prefillPlace = if (known) change?.place.orEmpty() else "",
        prefillSlots = listOf(slot),
        prefillWeek = week,
    )
}

/** 从指定那天开始，找第一段没被占用的两节课 */
private fun firstFreeSlot(courses: List<CourseBlock>, preferredDay: Int): ArrangeSlot {
    val days = listOf(preferredDay, 1, 3, 5, 2, 4, 6, 7).map { ((it - 1) % 7) + 1 }.distinct()
    for (d in days) {
        for (s in 1..11 step 2) {
            val e = s + 1
            val clash = courses.any { c ->
                c.dayOfWeek == d && !(e < c.startPeriod || s > c.endPeriod)
            }
            if (!clash) return ArrangeSlot(d, s, e)
        }
    }
    return ArrangeSlot(preferredDay, 1, 2)
}
