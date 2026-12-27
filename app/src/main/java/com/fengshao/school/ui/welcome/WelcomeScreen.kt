package com.fengshao.school.ui.welcome
import com.fengshao.school.i18n.I18n
import com.fengshao.school.ui.glass.*
import com.fengshao.school.i18n.Text

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fengshao.school.SyncScheduler
import com.fengshao.school.R
import kotlinx.coroutines.delay
import com.fengshao.school.data.TermCalculator
import com.fengshao.school.ui.MainUiState
import com.fengshao.school.ui.MainViewModel
import com.fengshao.school.ui.login.TeachingLoginForm
import com.fengshao.school.ui.navigation.LocalPredictiveBack
import com.fengshao.school.ui.navigation.PageStack
import com.fengshao.school.ui.navigation.PageMotion
import com.fengshao.school.ui.profile.*
import com.fengshao.school.ui.washer.WasherLogin
import com.fengshao.school.ui.washer.WasherViewModel
import com.fengshao.school.ui.theme.*
import com.fengshao.school.ui.service.LifeCard
import com.fengshao.school.ui.service.LifeTheme
import com.fengshao.school.ui.service.ServiceMessage
import com.fengshao.school.ui.xuexitong.XuexitongLogin
import com.fengshao.school.ui.xuexitong.XuexitongNotificationPermissionEffect
import com.fengshao.school.ui.xuexitong.XuexitongViewModel

/** 标记引导页里是否有输入框正在编辑；滑动翻页据此让位，避免抢走光标移动。 */
internal val LocalWelcomeFieldFocused = androidx.compose.runtime.staticCompositionLocalOf { false }

/** 供各登录表单上报「当前有输入框获得焦点」。 */
@Composable
internal fun WelcomeFieldFocusTracker(): Modifier {
    var focused by remember { mutableStateOf(false) }
    val setter = LocalWelcomeFieldFocusedSetter.current
    LaunchedEffect(focused) { setter(focused) }
    DisposableEffect(Unit) { onDispose { setter(false) } }
    return Modifier.onFocusChanged { focused = it.isFocused }
}

private val LocalWelcomeFieldFocusedSetter = androidx.compose.runtime.staticCompositionLocalOf<(Boolean) -> Unit> { {} }

private enum class WelcomeStep(
    private val labelRes: Int, private val titleRes: Int, private val subtitleRes: Int,
) {
    INTRO(R.string.i18n_1309, R.string.i18n_1310, R.string.i18n_1311),
    TEACHING(R.string.i18n_1312, R.string.i18n_1313, R.string.i18n_1314),
    SERVICES(R.string.i18n_1315, R.string.i18n_1316, R.string.i18n_1317),
    PREFERENCES(R.string.i18n_1318, R.string.i18n_1319, R.string.i18n_1320),
    PERMISSIONS(R.string.i18n_1321, R.string.i18n_1322, R.string.i18n_1323),
    READY(R.string.i18n_1324, R.string.i18n_1325, R.string.i18n_1326);

    val label: String get() = I18n.t(labelRes)
    val title: String get() = I18n.t(titleRes)
    val subtitle: String get() = I18n.t(subtitleRes)
}

@Composable
fun WelcomeScreen(mainModel: MainViewModel) {
    val main by mainModel.state.collectAsStateWithLifecycle()
    // Same activity-scoped models as the bottom navigation and account settings.
    val washerModel: WasherViewModel = viewModel()
    val xuexitongModel: XuexitongViewModel = viewModel()
    val washer by washerModel.state.collectAsStateWithLifecycle()
    val xuexitong by xuexitongModel.state.collectAsStateWithLifecycle()
    XuexitongNotificationPermissionEffect(xuexitongModel)
    var step by rememberSaveable { mutableIntStateOf(main.settings.welcomeStep) }
    var service by rememberSaveable { mutableStateOf<String?>(null) }
    var editor by rememberSaveable { mutableStateOf<String?>(null) }
    val holder = rememberSaveableStateHolder()
    val keyboard = LocalSoftwareKeyboardController.current
    val busy = main.loginBusy || main.firstFetchActive || main.welcomeSaving ||
        washer.busy || xuexitong.busy

    fun go(next: Int) {
        keyboard?.hide()
        service = null
        step = next.coerceIn(0, WelcomeStep.entries.lastIndex)
        mainModel.setWelcomeStep(step)
    }
    fun back() {
        keyboard?.hide()
        if (!main.loginBusy && !main.firstFetchActive && !main.welcomeSaving) {
            if (service != null) service = null else go(step - 1)
        }
    }
    LaunchedEffect(washer.loggedIn, xuexitong.loggedIn) {
        if ((service == "washer" && washer.loggedIn) ||
            (service == "xuexitong" && xuexitong.loggedIn)
        ) {
            service = null
        }
    }

    // 账号密码登录成功（或首次拉取完成）后从「登录教务」页自动进入下一步，不需要用户再点按钮
    LaunchedEffect(main.loggedIn, main.firstFetchActive, step) {
        if (step == WelcomeStep.TEACHING.ordinal && main.loggedIn && !main.firstFetchActive) {
            go(WelcomeStep.TEACHING.ordinal + 1)
        }
    }

    val pages = WelcomeStep.entries.take(step + 1).map { it.name } + listOfNotNull(service)
    // 输入框是否正在编辑（由教学号/密码、悠洗、学习通等表单上报）
    var fieldEditing by remember { mutableStateOf(false) }
    val setFieldEditing: (Boolean) -> Unit = { fieldEditing = it }
    LifeTheme {
        CompositionLocalProvider(
            LocalPredictiveBack provides main.settings.predictiveBack,
            // 引导页有整页插画背景：卡片走「自定义背景」分支，只保留折射与高光，不糊成白雾
            com.fengshao.school.ui.components.LocalPageSurfaceAlpha provides 0.78f,
            LocalWelcomeFieldFocused provides fieldEditing,
            LocalWelcomeFieldFocusedSetter provides setFieldEditing,
        ) {
            val isService = service != null
            val current = WelcomeStep.entries[step]
            val canContinue = !busy && (current != WelcomeStep.TEACHING ||
                (main.loggedIn && !main.firstFetchFailed))
            WelcomeLayout(
                step = current,
                onBack = if (current == WelcomeStep.INTRO) null else ::back,
                backEnabled = !main.loginBusy && !main.firstFetchActive && !main.welcomeSaving,
                onLanguage = { editor = "language" },
                nextLabel = when {
                    isService -> I18n.t(R.string.i18n_1327)
                    current == WelcomeStep.INTRO -> I18n.t(R.string.i18n_1328)
                    current == WelcomeStep.READY -> if (main.loggedIn) I18n.t(R.string.i18n_1329) else I18n.t(R.string.i18n_1330)
                    else -> I18n.t(R.string.i18n_0966)
                },
                nextEnabled = if (isService) !busy else canContinue,
                saving = main.welcomeSaving,
                onNext = {
                    if (isService) { keyboard?.hide(); service = null }
                    else if (current == WelcomeStep.READY) mainModel.finishWelcome()
                    else go(current.ordinal + 1)
                },
                skip = if (current == WelcomeStep.TEACHING && !main.loggedIn && !busy)
                    ({ go(current.ordinal + 1) }) else null,
                error = main.welcomeError,
                servicePage = isService,
            ) {
                PageStack(pages, ::back, motion = PageMotion.WELCOME, transparent = true) { page ->
                    holder.SaveableStateProvider(page) {
                        val current = if (page == "washer" || page == "xuexitong") WelcomeStep.SERVICES else WelcomeStep.valueOf(page)
                        WelcomeBody(step = current,
                            title = when (page) {
                                "washer" -> I18n.t(R.string.i18n_1204)
                                "xuexitong" -> I18n.t(R.string.i18n_1331)
                                else -> current.title
                            },
                            subtitle = when (page) {
                                "washer" -> I18n.t(R.string.i18n_1332)
                                "xuexitong" -> I18n.t(R.string.i18n_1333)
                                else -> if (current == WelcomeStep.READY && !main.loggedIn)
                                    I18n.t(R.string.i18n_1334) else current.subtitle
                            },
                            isService = page == "washer" || page == "xuexitong",
                        ) {
                            CompositionLocalProvider(
                                LocalWelcomeFieldFocused provides fieldEditing,
                                LocalWelcomeFieldFocusedSetter provides setFieldEditing,
                            ) {
                            when (page) {
                                "washer" -> {
                                    WasherLogin(washer, washerModel, showHeading = false, submitLabel = I18n.t(R.string.i18n_1204))
                                    ServiceMessage(washer.message, washer.error)
                                }
                                "xuexitong" -> {
                                    XuexitongLogin(xuexitong, xuexitongModel, showHeading = false, submitLabel = I18n.t(R.string.i18n_0999))
                                    ServiceMessage(xuexitong.message, xuexitong.error)
                                }
                                else -> when (current) {
                                    WelcomeStep.INTRO -> WelcomeIntro()
                                    WelcomeStep.TEACHING -> TeachingSetup(main, mainModel)
                                    WelcomeStep.SERVICES -> {
                                        SettingsSection {
                                            SetupAccountItem(I18n.t(R.string.i18n_0375), Icons.Outlined.LocalLaundryService,
                                                if (washer.loggedIn) maskAccount(washer.phone) else I18n.t(R.string.i18n_1335),
                                                washer.loggedIn, washer.busy) { service = "washer" }
                                            SettingsDivider()
                                            SetupAccountItem(I18n.t(R.string.i18n_0377), Icons.Outlined.Notifications,
                                                if (xuexitong.loggedIn) maskAccount(xuexitong.phone) else I18n.t(R.string.i18n_1336),
                                                xuexitong.loggedIn && !xuexitong.sessionExpired, xuexitong.busy) { service = "xuexitong" }
                                        }
                                    }
                                    WelcomeStep.PREFERENCES -> {
                                        SettingsSection {
                                            SettingsSwitchItem(I18n.t(R.string.i18n_0411), Icons.Outlined.DateRange,
                                                I18n.t(R.string.i18n_1337), main.settings.showWeekend,
                                                mainModel::setShowWeekend, divider = true, subtitleColor = InkMid)
                                            SettingsSwitchItem(I18n.t(R.string.i18n_0416), Icons.Outlined.Sync,
                                                "启动时同步，每 ${SyncScheduler.PERIOD_HOURS} 小时后台更新",
                                                main.settings.autoSync, mainModel::setAutoSync, subtitleColor = InkMid)
                                        }
                                        SettingsSection(I18n.t(R.string.i18n_1338)) {
                                            val term = main.term ?: TermCalculator.autoTerm()
                                            SettingsItem(I18n.t(R.string.i18n_0414), Icons.Outlined.Event,
                                                value = mainModel.termStartOf(main.settings, term).toString(), divider = true, valueColor = InkMid) { editor = "date" }
                                            SettingsItem(I18n.t(R.string.i18n_0443), Icons.Outlined.CalendarMonth,
                                                value = "${main.settings.termWeeks} 周", divider = true, valueColor = InkMid) { editor = "weeks" }
                                            SettingsItem(I18n.t(R.string.i18n_0370), Icons.Outlined.Schedule,
                                                I18n.t(R.string.i18n_1339)) { editor = "periods" }
                                        }
                                        if (main.settings.passwordEnc.isBlank())
                                            SettingsHint(I18n.t(R.string.i18n_1340))
                                    }
                                    WelcomeStep.PERMISSIONS -> {
                                        WelcomePermissions()
                                    }
                                    WelcomeStep.READY -> {
                                        ReadyMark()
                                        SettingsSection(I18n.t(R.string.i18n_1341)) {
                                            SetupStatus(I18n.t(R.string.i18n_1342), if (main.loggedIn) I18n.t(R.string.i18n_1008) else I18n.t(R.string.i18n_1343), main.loggedIn)
                                            SetupStatus(I18n.t(R.string.i18n_0375), if (washer.loggedIn) I18n.t(R.string.i18n_0208) else I18n.t(R.string.i18n_1343), washer.loggedIn)
                                            SetupStatus(I18n.t(R.string.i18n_0377), if (xuexitong.loggedIn) I18n.t(R.string.i18n_0208) else I18n.t(R.string.i18n_1343), xuexitong.loggedIn && !xuexitong.sessionExpired)
                                        }
                                        SettingsSection(I18n.t(R.string.i18n_1344)) {
                                            SettingsValue(I18n.t(R.string.i18n_0411), if (main.settings.showWeekend) I18n.t(R.string.i18n_1345) else I18n.t(R.string.i18n_0257), InkMid)
                                            SettingsValue(I18n.t(R.string.i18n_1346), if (main.settings.autoSync) I18n.t(R.string.i18n_1345) else I18n.t(R.string.i18n_0257), InkMid)
                                            SettingsValue("学期周数", "${main.settings.termWeeks} 周", InkMid)
                                        }
                                        SettingsHint(I18n.t(R.string.i18n_1347))
                                    }
                                }
                            }
                            }
                        }
                    }
                }
            }
        }

        ProfileEditors(editor, main.settings,
            mainModel.termStartOf(main.settings, main.term ?: TermCalculator.autoTerm()), mainModel) { editor = null }
    }
}

@Composable
private fun WelcomeLayout(
    step: WelcomeStep, onBack: (() -> Unit)?, backEnabled: Boolean,
    onLanguage: () -> Unit,
    nextLabel: String, nextEnabled: Boolean, saving: Boolean, onNext: () -> Unit,
    skip: (() -> Unit)?, error: String?, servicePage: Boolean, content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .98f else 1f, tween(if (pressed) 80 else 160), label = "welcome-button")
    val kbVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    // 输入框是否正在编辑，由外层 CompositionLocal 提供（表单内上报）
    val fieldEditing = LocalWelcomeFieldFocused.current
    Box(Modifier.fillMaxSize()) {
    // 整页背景：竖版插画铺满全屏，上面压一层白色渐变保证文字可读
    Image(
        painter = painterResource(R.drawable.welcome_bg),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
    )
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    // 只在顶部压一点白，保证标题可读；中下部留出插画本身
                    0f to Color.White.copy(alpha = 0.55f),
                    0.30f to Color.White.copy(alpha = 0.18f),
                    0.62f to Color.White.copy(alpha = 0.00f),
                    1f to Color.White.copy(alpha = 0.10f),
                )
            ),
    )
        Box(Modifier.fillMaxSize().then(swipeToAdvance(
            enabled = nextEnabled,
            onPrevEnabled = onBack != null && backEnabled,
            onNext = onNext,
            onPrev = { if (onBack != null && backEnabled) onBack() },
        ))) {
        Column(Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .navigationBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                    if (onBack != null) LiquidIconButton(onClick = onBack, enabled = backEnabled) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, I18n.t(R.string.i18n_0969), tint = InkDark)
                    }
                }
                Text(I18n.t(R.string.i18n_1348), color = InkMid, fontSize = 13.sp, modifier = Modifier.weight(1f))
                WelcomeLanguageButton(onLanguage)
            }
            WelcomeStepCounter(step)
            Box(Modifier.weight(1f).fillMaxWidth()) { content() }
            if (!kbVisible) Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 16.dp)) {
            if (error != null) Text(error, color = MaterialTheme.colorScheme.error, fontSize = 12.sp,
                modifier = Modifier.padding(bottom = 8.dp))
            if (saving) Box(Modifier.fillMaxWidth().height(44.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(22.dp), color = BrandGreen, strokeWidth = 2.dp)
            }
            Box(Modifier.fillMaxWidth().heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
                if (step == WelcomeStep.INTRO && !servicePage) {
                    // 第一引导页：白底液态玻璃「下一步」，与其他页底部操作保持一致的视觉份量
                    LiquidButton(
                        onClick = onNext,
                        enabled = nextEnabled,
                        interactionSource = interaction,
                        modifier = Modifier.fillMaxWidth().height(52.dp).graphicsLayer { scaleX = scale; scaleY = scale },
                        shape = RoundedCornerShape(26.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White.copy(alpha = 0.88f),
                            contentColor = InkDark,
                            disabledContainerColor = Color.White.copy(alpha = 0.55f),
                            disabledContentColor = InkMid,
                        ),
                    ) {
                        Text(nextLabel, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.width(10.dp))
                        Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(18.dp))
                    }
                } else if (skip != null) {
                    LiquidTextButton(onClick = skip) { Text(I18n.t(R.string.i18n_1349), color = InkMid) }
                } else {
                    val hint = when {
                        servicePage -> I18n.t(R.string.i18n_1350)
                        step == WelcomeStep.SERVICES -> I18n.t(R.string.i18n_1351)
                        else -> null
                    }
                    if (hint != null) Text(hint, color = InkMid, fontSize = 12.sp)
                }
            }
        }
        }
        }
    }
}

/**
 * 引导页滑动手势：向右滑 = 上一页，向左滑 = 下一页，阈值取屏幕宽度的一小段。
 *
 * 挂在整页容器上而不是内容区：内容区的 verticalScroll 和文本框会把横向拖动吃掉，
 * 挂在父层用 PointerEventPass.Initial 先一步读到位移再决定是否消费，
 * 纵向滚动照常交给子节点，点击也不受影响（只有横向位移足够才 consume）。
 */
@Composable
private fun swipeToAdvance(
    enabled: Boolean,
    onPrevEnabled: Boolean,
    onNext: () -> Unit,
    onPrev: () -> Unit,
): Modifier {
    // pointerInput 的 key 固定，手势协程不会因布尔抖动重启；
    // 用 rememberUpdatedState 持有最新回调，避免执行旧重组捕获的 go(旧 step)。
    val nextNow by rememberUpdatedState(onNext)
    val prevNow by rememberUpdatedState(onPrev)
    val canNextNow by rememberUpdatedState(enabled)
    val canPrevNow by rememberUpdatedState(onPrevEnabled)
    return Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var totalX = 0f
            var totalY = 0f
            var decided = false
            var horizontal = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                val dx = change.positionChange().x
                val dy = change.positionChange().y
                totalX += dx
                totalY += dy
                if (!decided && (kotlin.math.abs(totalX) > 24f || kotlin.math.abs(totalY) > 24f)) {
                    decided = true
                    horizontal = kotlin.math.abs(totalX) > kotlin.math.abs(totalY)
                }
                if (decided && horizontal) {
                    // 吃掉横向位移，避免它再去滚列表 / 拖光标
                    change.consume()
                }
            }
            if (decided && horizontal) {
                val threshold = size.width * 0.10f
                // 右滑（手指往右，X 增大）= 上一页；左滑（X 减小）= 下一页
                if (totalX > threshold && canPrevNow) prevNow()
                else if (totalX < -threshold && canNextNow) nextNow()
            }
        }
    }
}

@Composable
private fun WelcomeLanguageButton(onClick: () -> Unit) {
    val translating by com.fengshao.school.i18n.DynamicTranslator.translating.collectAsState()
    // 统一用全球通用的 "Language"，不随当前语言变化，外国用户一眼能认出来
    LiquidTextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        colors = ButtonDefaults.textButtonColors(containerColor = BrandGreenSoft),
    ) {
        if (translating) {
            CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = BrandGreen)
            Spacer(Modifier.width(6.dp))
        }
        Icon(Icons.Outlined.Language, null, tint = BrandGreen, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text("Language", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = BrandGreen)
    }
}

@Composable
private fun WelcomeStepCounter(step: WelcomeStep) {
    val total = WelcomeStep.entries.size
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(top = 4.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            I18n.tri("第", "Step ", "ขั้นที่ "),
            color = InkDark,
            fontSize = 16.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.width(7.dp))
        AnimatedContent(
            targetState = step.ordinal + 1,
            transitionSpec = {
                (slideInVertically(tween(220)) { it / 2 } + fadeIn(tween(180))) togetherWith
                    (slideOutVertically(tween(180)) { -it / 2 } + fadeOut(tween(120)))
            },
            contentAlignment = Alignment.Center,
            label = "welcome-step-number",
        ) { number ->
            Text(
                "$number",
                color = BrandGreen,
                fontSize = 36.sp,
                lineHeight = 40.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.width(7.dp))
        Text(
            "/",
            color = InkGray.copy(alpha = 0.65f),
            fontSize = 22.sp,
            lineHeight = 26.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            "$total",
            color = InkGray,
            fontSize = 22.sp,
            lineHeight = 26.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.width(7.dp))
        Text(
            I18n.tri("步", "", " ขั้น"),
            color = InkDark,
            fontSize = 16.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun WelcomeBody(step: WelcomeStep, title: String, subtitle: String, isService: Boolean,
    content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val centered = !isService && step == WelcomeStep.INTRO
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight)
            .padding(horizontal = 24.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp, if (centered) Alignment.CenterVertically else Alignment.Top)) {
            if (step != WelcomeStep.INTRO) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(title, color = InkDark, fontSize = 27.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f))
                    if (step == WelcomeStep.SERVICES && !isService) Text(I18n.t(R.string.i18n_1353), color = BrandGreen, fontSize = 12.sp,
                        modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(BrandGreenSoft).padding(horizontal = 10.dp, vertical = 5.dp))
                }
                Text(subtitle, color = InkMid, fontSize = 14.sp, lineHeight = 22.sp)
            }
            content()
        }
    }
}

@Composable
private fun WelcomeIntro() {
    IntroReveal(70) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_playstore),
                contentDescription = I18n.t(R.string.i18n_1354),
                modifier = Modifier.size(96.dp).clip(RoundedCornerShape(24.dp)),
            )
            Text(WelcomeStep.INTRO.title, color = InkDark, fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            Text(WelcomeStep.INTRO.subtitle, color = InkMid, fontSize = 14.sp, lineHeight = 22.sp,
                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        }
    }
    IntroReveal(140) {
        SettingsSection {
            WelcomeFeature(I18n.t(R.string.i18n_0175), I18n.t(R.string.i18n_1355), Icons.Outlined.CalendarMonth)
            WelcomeFeature(I18n.tri("悠洗", "U-Wash", "ยูวอช"), I18n.tri("查看设备与价目、下单支付", "Check machines and prices, pay in app", "ดูเครื่องและราคา สั่งซื้อและชำระเงิน"), Icons.Outlined.LocalLaundryService)
            WelcomeFeature(I18n.tri("学习通", "Xuexitong", "เสวี่ยซีทง"), I18n.tri("作业提醒", "Assignment reminders", "แจ้งเตือนการบ้าน"), Icons.Outlined.Notifications)
            WelcomeFeature(I18n.tri("完美校园", "Perfect Campus", "เพอร์เฟกต์แคมปัส"), I18n.tri("当前剩余电费", "Remaining electricity balance", "ค่าไฟคงเหลือ"), Icons.Outlined.Bolt)
        }
    }
    IntroReveal(200) {
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                I18n.tri("向左滑动继续，或点下方下一步", "Swipe left to continue, or tap Next below", "ปัดไปทางซ้ายเพื่อไปต่อ หรือแตะถัดไปด้านล่าง"),
                color = InkMid, fontSize = 12.sp,
            )
            Spacer(Modifier.width(6.dp))
            Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(14.dp), tint = InkMid)
        }
    }
}

@Composable
private fun IntroReveal(delayMillis: Long, scale: Boolean = false, content: @Composable () -> Unit) {
    var appeared by rememberSaveable { mutableStateOf(false) }
    val reveal = remember { Animatable(if (appeared) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!appeared) {
            appeared = true
            delay(delayMillis)
            reveal.animateTo(1f, tween(360, easing = FastOutSlowInEasing))
        }
    }
    Box(Modifier.fillMaxWidth().graphicsLayer {
        alpha = reveal.value
        translationY = (1f - reveal.value) * 16.dp.toPx()
        scaleX = if (scale) .96f + .04f * reveal.value else 1f
        scaleY = scaleX
    }) { content() }
}

@Composable
private fun WelcomeFeature(title: String, detail: String, icon: ImageVector) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Icon(icon, null, tint = BrandGreen, modifier = Modifier.size(22.dp))
        Text(title, color = InkDark, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Text(detail, color = InkMid, fontSize = 13.sp, lineHeight = 20.sp, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun TeachingSetup(state: MainUiState, model: MainViewModel) {
    when {
        state.firstFetchActive -> LifeCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(Modifier.size(22.dp), color = BrandGreen, strokeWidth = 2.dp)
                Text(I18n.t(R.string.i18n_1357), color = InkDark, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.height(12.dp))
            Text(state.fetchLogs.lastOrNull() ?: I18n.t(R.string.i18n_1358), color = InkMid, fontSize = 13.sp, lineHeight = 20.sp)
        }
        state.loggedIn && !state.firstFetchFailed -> {
            LifeCard {
                Icon(Icons.Outlined.CheckCircle, null, tint = BrandGreen, modifier = Modifier.size(36.dp))
                Spacer(Modifier.height(12.dp))
                Text(if (state.schedule != null) I18n.t(R.string.i18n_1359) else I18n.t(R.string.i18n_1360),
                    color = InkDark, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(state.schedule?.student?.name?.takeIf { it.isNotBlank() } ?: maskAccount(state.settings.account),
                    color = InkMid, modifier = Modifier.padding(top = 6.dp))
                Text(if (state.schedule != null) I18n.t(R.string.i18n_1361) else I18n.t(R.string.i18n_1362),
                    color = InkGray, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
        else -> {
            if (state.firstFetchFailed) LifeCard {
                Text(I18n.t(R.string.i18n_1363), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Medium)
                Text(state.fetchLogs.lastOrNull() ?: I18n.t(R.string.i18n_1364), color = InkMid, fontSize = 12.sp,
                    lineHeight = 18.sp, modifier = Modifier.padding(top = 8.dp))
                Row {
                    LiquidTextButton(onClick = model::retryFirstFetch) { Text(I18n.t(R.string.i18n_1365)) }
                    LiquidTextButton(onClick = model::skipFirstFetch) { Text(I18n.t(R.string.i18n_1366)) }
                }
            }
            TeachingLoginForm(model, if (state.firstFetchFailed) I18n.t(R.string.i18n_1367) else I18n.t(R.string.i18n_1368))
            SettingsHint(I18n.t(R.string.i18n_1369))
        }
    }
}

@Composable
private fun SetupAccountItem(title: String, icon: ImageVector, subtitle: String,
    connected: Boolean, busy: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(enabled = !connected && !busy, onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, tint = BrandGreen, modifier = Modifier.size(26.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, color = InkDark, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = InkMid, fontSize = 13.sp, lineHeight = 20.sp)
        }
        if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
        else if (connected) Icon(Icons.Outlined.CheckCircle, I18n.t(R.string.i18n_0208), tint = BrandGreen, modifier = Modifier.size(22.dp))
        else Text(I18n.t(R.string.i18n_0143), color = BrandGreen, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ReadyMark() {
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(80.dp), contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.ic_launcher_playstore), null, modifier = Modifier.size(64.dp))
            Icon(Icons.Outlined.CheckCircle, I18n.t(R.string.i18n_1370), tint = BrandGreen,
                modifier = Modifier.align(Alignment.BottomEnd).size(24.dp).clip(CircleShape).background(CardWhite))
        }
    }
}

@Composable
private fun SetupStatus(title: String, status: String, connected: Boolean) {
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = InkDark, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(status, color = if (connected) BrandGreen else InkMid, fontSize = 13.sp)
    }
}
