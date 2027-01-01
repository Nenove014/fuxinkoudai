package com.fengshao.school

import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import com.fengshao.school.ui.MainScaffold
import com.fengshao.school.ui.MainViewModel
import com.fengshao.school.ui.login.FetchProgressScreen
import com.fengshao.school.ui.login.LoginScreen
import com.fengshao.school.ui.profile.openPickupTarget
import com.fengshao.school.ui.theme.SageBg
import com.fengshao.school.ui.theme.TimetableTheme
import com.fengshao.school.ui.welcome.WelcomeScreen
import com.fengshao.school.widget.WidgetClicks
import com.fengshao.school.widget.WidgetUpdater

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.fengshao.school.data.log.AppLog.i("MainActivity", "onCreate action=${intent?.action} extras=${intent?.extras?.keySet()?.joinToString(",")}")
        com.fengshao.school.data.guard.StartupCheck.ensure(this)
        // 分屏/小窗下系统会按 navigationBarColor 铺底：enableEdgeToEdge 默认浅色 scrim 是 90% 白，
        // 会在手势条那一行盖出一条白带。这里状态栏/导航栏都设透明，并关闭系统对比度蒙层，
        // 让页面背景直接延伸到手势条下方（各页面已自行用 navigationBarsPadding 避让）。
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        applyMaxRefreshRate()
        handleWidgetIntent(intent)
        com.fengshao.school.i18n.I18n.updateContext(this)
        setContent {
            TimetableTheme {
                AppRoot(viewModel)
            }
        }
    }

    /** 解锁屏幕最高刷新率（如 120/144/165Hz），避免系统默认锁在 60Hz 导致切换动画发涩 */
    private fun applyMaxRefreshRate() {
        runCatching {
            // 省电模式或电量 ≤20% 时不再强制高刷，避免低端机发热/耗电飙升
            val pm = getSystemService(android.os.PowerManager::class.java)
            if (pm?.isPowerSaveMode == true) return
            val bm = getSystemService(android.os.BatteryManager::class.java)
            val cap = bm?.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
            if (cap in 0..20) return
            val disp = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                display ?: windowManager.defaultDisplay
            } else windowManager.defaultDisplay
            val best = disp.supportedModes.maxByOrNull { it.refreshRate } ?: return
            val current = disp.mode
            if (current != null && current.refreshRate >= best.refreshRate - 0.5f) return
            window.attributes = window.attributes.apply {
                preferredDisplayModeId = best.modeId
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        com.fengshao.school.data.log.AppLog.i("MainActivity", "onNewIntent action=${intent.action} extras=${intent.extras?.keySet()?.joinToString(",")}")
        handleWidgetIntent(intent)
    }

    override fun onPause() {
        com.fengshao.school.data.log.AppLog.i("MainActivity", "onPause")
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        com.fengshao.school.data.log.AppLog.i("MainActivity", "onResume")
        // 打开 App 即回写桌面 Widget（数据可能因同步/设置变化而过期）
        WidgetUpdater.requestUpdateAll(this)
        // 每次打开/回到前台静默检查更新（24 小时节流，失败 1 小时后才重试）：最新或失败不打扰，有新版本才弹窗
        viewModel.autoCheckUpdate()
    }

    /** 桌面 Widget / 学习通通知深链 */
    private fun handleWidgetIntent(intent: Intent?) {
        if (intent == null) return
        // 课程 / 电费 / 洗衣机 / 我的 小组件点击：切到对应底部 Tab
        when (intent.getStringExtra("goto")) {
            "course" -> viewModel.setTab(0)
            "elec" -> viewModel.setTab(1)
            "washer" -> viewModel.setTab(2)
            "profile" -> viewModel.setTab(3)
        }
        intent.removeExtra("goto")
        // 拼多多 / 淘宝取件码小组件：进 App 后立即拉起对应 App 身份码页
        intent.getStringExtra(WidgetClicks.EXTRA_OPEN_PICKUP)?.takeIf { it.isNotBlank() }?.let { target ->
            val t = if (target == "taobao") com.fengshao.school.ui.profile.PickupTarget.TAOBAO
            else com.fengshao.school.ui.profile.PickupTarget.PINDUODUO
            openPickupTarget(t)
            intent.removeExtra(WidgetClicks.EXTRA_OPEN_PICKUP)
        }
        // 德育分 / 洞察 / 抖音 / 豆包等小组件：打开课程页并直接滑到对应抽屉栏
        intent.getIntExtra(WidgetClicks.EXTRA_OPEN_DRAWER, -1).takeIf { it >= 0 }?.let { page ->
            viewModel.requestOpenDrawer(page)
            intent.removeExtra(WidgetClicks.EXTRA_OPEN_DRAWER)
        }
        when (intent.action) {
            WidgetClicks.ACTION_OPEN_COURSE -> {
                val key = intent.getStringExtra(WidgetClicks.EXTRA_COURSE_KEY)
                if (!key.isNullOrBlank()) viewModel.openCourseFromWidget(key)
            }
            com.fengshao.school.data.notice.XuexitongNotifier.ACTION_OPEN_NOTICES ->
                viewModel.requestOpenNotices()
            com.fengshao.school.notify.NoteReminders.ACTION_OPEN_NOTES ->
                intent.getStringExtra(com.fengshao.school.notify.NoteReminders.EXTRA_COURSE)
                    ?.takeIf { it.isNotBlank() }
                    ?.let { viewModel.openNotesForCourse(it) }
        }
    }
}

@Composable
private fun AppRoot(viewModel: MainViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // 启动图同步解码：系统启动画面结束后第一帧就盖上用户启动图，
    // 不再先闪骨架屏/加载页，再延迟弹出启动图。
    val splashBitmap = remember {
        val src = java.io.File(context.filesDir, com.fengshao.school.ui.components.SPLASH_IMG_FILE)
        val cache = java.io.File(context.filesDir, com.fengshao.school.ui.components.SPLASH_CACHE_FILE)
        val useCache = cache.isFile && cache.length() > 0L &&
            (!src.isFile || cache.lastModified() >= src.lastModified())
        val file = when {
            useCache -> cache
            src.isFile -> src
            else -> null
        }
        file?.let { f ->
            runCatching {
                // 按屏幕尺寸降采样解码，避免全尺寸大图在首帧阻塞并占用大量内存
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(f.absolutePath, bounds)
                val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
                var sample = 1
                while (maxDim / sample > 1600) sample *= 2
                BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
            }.getOrNull()
        }
    }
    val splashLive = remember(state.settings.splashVersion) {
        java.io.File(
            context.filesDir,
            com.fengshao.school.ui.components.liveFileFor(com.fengshao.school.ui.components.SPLASH_IMG_FILE),
        ).takeIf { it.isFile && it.length() > 0L }?.absolutePath
    }
    var splashVisible by remember { mutableStateOf(splashBitmap != null || splashLive != null) }
    var splashMinElapsed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (splashBitmap != null || splashLive != null) {
            delay(900)
            splashMinElapsed = true
        }
    }
    // 至少展示 900ms，并等本地设置/缓存初始化完成后再淡出，避免露出中间加载页
    LaunchedEffect(state.bootstrapped, splashMinElapsed) {
        if ((splashBitmap != null || splashLive != null) && state.bootstrapped && splashMinElapsed) {
            splashVisible = false
        }
    }
    Box(Modifier.fillMaxSize()) {
        when {
            !state.bootstrapped -> Box(
                Modifier.fillMaxSize().background(SageBg),
                contentAlignment = Alignment.Center,
            ) { com.fengshao.school.ui.components.ScheduleSkeletonLoader() }

            !state.settings.welcomeCompleted -> WelcomeScreen(viewModel)

            // 添加其他教务账号：保留原账号和课表，只显示登录表单（验证中/失败都留在登录页）
            state.addingTeachingAccount && !state.firstFetchActive && !state.firstFetchFailed -> LoginScreen(viewModel)

            !state.loggedIn -> LoginScreen(viewModel)

            // 登录后的首次课表获取：进度页（含日志），获取完成才进入主界面
            state.firstFetchActive || state.firstFetchFailed -> FetchProgressScreen(
                logs = state.fetchLogs,
                failed = state.firstFetchFailed,
                authFailed = state.authFailed,
                onRetry = viewModel::retryFirstFetch,
                onSkip = viewModel::skipFirstFetch,
            )

            else -> MainScaffold(viewModel)
        }

        AnimatedVisibility(
            visible = splashVisible,
            enter = EnterTransition.None,
            exit = fadeOut(tween(320)),
        ) {
            val bmp = splashBitmap
            if (bmp != null || splashLive != null) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    com.fengshao.school.ui.components.ThemeBackgroundMedia(
                        bitmap = bmp,
                        livePath = splashLive,
                        fit = state.settings.splashFit,
                        modifier = Modifier.fillMaxSize(),
                        active = splashVisible,
                        alpha = state.settings.splashAlpha.coerceIn(0f, 1f),
                    )
                }
            }
        }
    }
}