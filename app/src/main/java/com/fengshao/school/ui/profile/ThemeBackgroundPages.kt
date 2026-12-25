package com.fengshao.school.ui.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import com.fengshao.school.ui.glass.LiquidTextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fengshao.school.R
import com.fengshao.school.data.local.AppSettings
import com.fengshao.school.i18n.I18n
import com.fengshao.school.i18n.Text
import com.fengshao.school.ui.MainViewModel
import com.fengshao.school.ui.components.DRAWER_BG_FILE
import com.fengshao.school.ui.components.SPLASH_IMG_FILE
import com.fengshao.school.ui.components.ThemeBackgroundImage
import com.fengshao.school.ui.components.ThemeBackgroundMedia
import com.fengshao.school.ui.components.pageBackgroundFile
import com.fengshao.school.ui.components.rememberThemeBackground
import com.fengshao.school.ui.components.rememberThemeLivePath
import com.fengshao.school.ui.components.removeThemeImage
import com.fengshao.school.ui.components.saveThemeMedia
import com.fengshao.school.ui.schedule.CourseCardStylePreview
import com.fengshao.school.ui.theme.BrandGreen
import com.fengshao.school.ui.theme.InkDark
import com.fengshao.school.ui.theme.InkGray
import com.fengshao.school.ui.theme.IsDark
import com.fengshao.school.ui.theme.appBackground
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** 主题 · 抽拉卡片背景 */
@Composable
internal fun ThemeDrawerBackgroundPage(settings: AppSettings, model: MainViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bg = rememberThemeBackground(DRAWER_BG_FILE, settings.drawerBackgroundVersion)
    val bgLive = rememberThemeLivePath(DRAWER_BG_FILE, settings.drawerBackgroundVersion)
    var alpha by remember(settings.drawerBackgroundAlpha) { mutableStateOf(settings.drawerBackgroundAlpha) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) { saveThemeMedia(context, uri, DRAWER_BG_FILE) }
                if (ok) model.setDrawerBackground(System.currentTimeMillis())
            }
        }
    }
    SettingsSection(I18n.t(R.string.i18n_1530)) {
        Column(Modifier.fillMaxWidth()) {
            if (bg != null || bgLive != null) {
                ThemeBackgroundMedia(
                    bitmap = bg,
                    livePath = bgLive,
                    fit = settings.drawerBackgroundFit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .padding(top = 14.dp)
                        .height(140.dp)
                        .clip(RoundedCornerShape(16.dp)),
                    alpha = alpha,
                )
                ImageFitSelector(settings.drawerBackgroundFit, { model.setImageFit("drawer", it) })
                ImageAlphaSlider(alpha, { alpha = it }, { model.setImageAlpha("drawer", alpha) })
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LiquidTextButton(onClick = {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                }) { Text(I18n.t(R.string.i18n_1531), color = BrandGreen) }
                if (settings.drawerBackgroundVersion > 0L) {
                    LiquidTextButton(onClick = {
                        scope.launch {
                            withContext(Dispatchers.IO) { removeThemeImage(context, DRAWER_BG_FILE) }
                            model.setDrawerBackground(0L)
                        }
                    }) { Text(I18n.t(R.string.i18n_1532), color = DangerFg) }
                }
            }
            if (bg == null && bgLive == null) {
                Text(
                    I18n.t(R.string.i18n_1533),
                    fontSize = 12.sp,
                    color = InkGray,
                    modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp),
                )
            }
        }
    }
}

/** 主题 · 页面背景入口：课程 / 电费 / 洗衣机 / 抽拉卡片各进独立美化页 */
@Composable
internal fun ThemePageBackgroundsPage(
    settings: AppSettings,
    model: MainViewModel,
    onOpen: (ProfilePage) -> Unit,
) {
    val subtitle = I18n.tri(
        "自定义背景图、契合度与透明度",
        "Custom image, fit mode and opacity",
        "ภาพพื้นหลัง โหมดพอดี และความทึบ",
    )
    SettingsSection {
        SettingsItem(
            I18n.t(R.string.i18n_0175), Icons.Outlined.Image,
            subtitle = subtitle, divider = true,
        ) { onOpen(ProfilePage.THEME_PAGE_SCHEDULE) }
        SettingsItem(
            I18n.t(R.string.i18n_0176), Icons.Outlined.Image,
            subtitle = subtitle, divider = true,
        ) { onOpen(ProfilePage.THEME_PAGE_ELEC) }
        SettingsItem(
            I18n.t(R.string.i18n_0170), Icons.Outlined.Image,
            subtitle = subtitle, divider = true,
        ) { onOpen(ProfilePage.THEME_PAGE_WASHER) }
        SettingsItem(
            I18n.tri("抽拉卡片", "Drawer card", "การ์ดเลื่อน"),
            Icons.Outlined.Wallpaper,
            subtitle = subtitle,
        ) { onOpen(ProfilePage.THEME_DRAWER) }
    }
    SettingsHint(
        I18n.tri(
            "每个页面和抽拉卡片都有独立美化页，默认已配好预设背景，可大图预览、更换图片、选择契合度并拖动透明度。设置页的头像背景请在设置页右上角菜单里更换。",
            "Each page and the drawer card has its own beautify screen with a preset background, large preview, fit mode and opacity. Change the cover behind your avatar from the menu at the top right of the settings page.",
            "แต่ละหน้าและการ์ดเลื่อนมีหน้าตกแต่งแยกพร้อมภาพพื้นหลังตั้งต้น ตัวอย่างขนาดใหญ่ โหมดพอดี และความทึบ เปลี่ยนภาพพื้นหลังด้านหลังรูปโปรไฟล์ได้จากเมนูมุมขวาบนของหน้าตั้งค่า",
        )
    )
}

/** 单个底栏页的美化页：大预览 + 选图/移除 + 契合度 + 透明度（实时预览） */
@Composable
internal fun PageBeautifyDetailPage(
    settings: AppSettings,
    model: MainViewModel,
    page: Int,
    which: String,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val version = when (page) {
        1 -> settings.pageBgElecVersion
        2 -> settings.pageBgWasherVersion
        3 -> settings.pageBgProfileVersion
        else -> settings.pageBgScheduleVersion
    }
    val fit = when (page) {
        1 -> settings.pageBgElecFit
        2 -> settings.pageBgWasherFit
        3 -> settings.pageBgProfileFit
        else -> settings.pageBgScheduleFit
    }
    val savedAlpha = when (page) {
        1 -> settings.pageBgElecAlpha
        2 -> settings.pageBgWasherAlpha
        3 -> settings.pageBgProfileAlpha
        else -> settings.pageBgScheduleAlpha
    }
    var alpha by remember(savedAlpha) { mutableStateOf(savedAlpha) }
    val bg = rememberThemeBackground(pageBackgroundFile(page), version)
    val bgLive = rememberThemeLivePath(pageBackgroundFile(page), version)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    saveThemeMedia(context, uri, pageBackgroundFile(page))
                }
                if (ok) model.setPageBackground(page, System.currentTimeMillis())
            }
        }
    }
    val title = when (page) {
        1 -> I18n.tri("电费页美化", "Electricity page", "ตกแต่งหน้าไฟฟ้า")
        2 -> I18n.tri("洗衣机页美化", "Washer page", "ตกแต่งหน้าเครื่องซักผ้า")
        3 -> I18n.tri("我的页美化", "Profile page", "ตกแต่งหน้าฉัน")
        else -> I18n.tri("课程页美化", "Schedule page", "ตกแต่งหน้าเรียน")
    }
    SettingsSection(I18n.tri("实时预览", "Live preview", "ตัวอย่างแบบเรียลไทม์")) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(230.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(appBackground())
            ) {
                if (bg != null || bgLive != null) {
                    ThemeBackgroundMedia(
                        bitmap = bg,
                        livePath = bgLive,
                        fit = fit,
                        modifier = Modifier.matchParentSize(),
                        alpha = alpha,
                    )
                    val veil = (if (IsDark) 0.28f else 0.16f) * (1f - alpha.coerceIn(0f, 1f))
                    Box(
                        Modifier.matchParentSize().background(
                            if (IsDark) Color.Black.copy(alpha = veil) else Color.White.copy(alpha = veil)
                        )
                    )
                }
                // 模拟页面内容（标题条 + 半透明卡片），方便判断背景观感
                Column(Modifier.fillMaxSize().padding(14.dp)) {
                    Box(
                        Modifier.width(76.dp).height(18.dp).clip(RoundedCornerShape(6.dp))
                            .background(if (IsDark) Color(0xFF23232A).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.88f))
                    )
                    Spacer(Modifier.height(5.dp))
                    Box(
                        Modifier.width(126.dp).height(10.dp).clip(RoundedCornerShape(5.dp))
                            .background(if (IsDark) Color(0xFF23232A).copy(alpha = 0.7f) else Color.White.copy(alpha = 0.7f))
                    )
                    Spacer(Modifier.height(14.dp))
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (IsDark) Color(0xFF1C1C20).copy(alpha = 0.78f)
                                else Color.White.copy(alpha = 0.78f)
                            )
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            Modifier.width(110.dp).height(12.dp).clip(RoundedCornerShape(4.dp))
                                .background(if (IsDark) Color(0xFF34363D) else Color(0xFFE6E9EF))
                        )
                        Box(
                            Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(10.dp))
                                .background(if (IsDark) Color(0xFF2C2E35) else Color(0xFFEEF1F5))
                        )
                        Box(
                            Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(10.dp))
                                .background(if (IsDark) Color(0xFF2C2E35) else Color(0xFFEEF1F5))
                        )
                    }
                }
                if (bg == null && bgLive == null) {
                    Box(Modifier.matchParentSize(), contentAlignment = Alignment.Center) {
                        Text(I18n.t(R.string.i18n_1539), fontSize = 12.sp, color = InkGray)
                    }
                }
            }
        }
    }
    SettingsSection(title) {
        Column(Modifier.fillMaxWidth()) {
            if (bg != null || bgLive != null) {
                ImageFitSelector(fit, { model.setImageFit(which, it) })
                ImageAlphaSlider(alpha, { alpha = it }, { model.setImageAlpha(which, alpha) })
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LiquidTextButton(onClick = {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                }) { Text(I18n.t(R.string.i18n_1531), color = BrandGreen) }
                if (version > 0L) {
                    LiquidTextButton(onClick = {
                        scope.launch {
                            withContext(Dispatchers.IO) { removeThemeImage(context, pageBackgroundFile(page)) }
                            model.setPageBackground(page, 0L)
                        }
                    }) { Text(I18n.t(R.string.i18n_1532), color = DangerFg) }
                }
            }
            if (bg == null && bgLive == null) {
                Text(
                    I18n.t(R.string.i18n_1539),
                    fontSize = 12.sp,
                    color = InkGray,
                    modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp),
                )
            }
        }
    }
}

/** 主题 · 开屏启动图（未设置时保持现状，不显示任何启动图） */
@Composable
internal fun ThemeSplashPage(settings: AppSettings, model: MainViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bg = rememberThemeBackground(SPLASH_IMG_FILE, settings.splashVersion)
    val bgLive = rememberThemeLivePath(SPLASH_IMG_FILE, settings.splashVersion)
    var alpha by remember(settings.splashAlpha) { mutableStateOf(settings.splashAlpha) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    saveThemeMedia(context, uri, SPLASH_IMG_FILE, maxSide = 2000, quality = 90)
                }
                if (ok) model.setSplashImage(System.currentTimeMillis())
            }
        }
    }
    SettingsSection(I18n.t(R.string.i18n_1536)) {
        Column(Modifier.fillMaxWidth()) {
            if (bg != null || bgLive != null) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .padding(top = 14.dp)
                        .height(180.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black)
                ) {
                    ThemeBackgroundMedia(
                        bitmap = bg,
                        livePath = bgLive,
                        fit = settings.splashFit,
                        modifier = Modifier.matchParentSize(),
                        alpha = alpha,
                    )
                }
                ImageFitSelector(settings.splashFit, { model.setImageFit("splash", it) })
                ImageAlphaSlider(alpha, { alpha = it }, { model.setImageAlpha("splash", alpha) })
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LiquidTextButton(onClick = {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                }) { Text(I18n.t(R.string.i18n_1540), color = BrandGreen) }
                if (settings.splashVersion > 0L) {
                    LiquidTextButton(onClick = {
                        scope.launch {
                            withContext(Dispatchers.IO) { removeThemeImage(context, SPLASH_IMG_FILE) }
                            model.setSplashImage(0L)
                        }
                    }) { Text(I18n.t(R.string.i18n_1532), color = DangerFg) }
                }
            }
            Text(
                I18n.t(R.string.i18n_1537),
                fontSize = 12.sp,
                color = InkGray,
                modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp),
            )
        }
    }
}

/** 主题 · 课程卡片版式选择 + 是否显示周末 */
@Composable
internal fun ThemeCourseCardsPage(settings: AppSettings, model: MainViewModel) {
    val styles = listOf(
        "a" to I18n.tri("A 清新马卡龙", "A Fresh Macaron", "A มาร์คารอนสดใส"),
        "c" to I18n.tri("C 玻璃描边卡", "C Glass Outline", "C การ์ดขอบแก้ว"),
        "d" to I18n.tri("D 撞色顶栏卡", "D Color Header", "D การ์ดหัวสี"),
        "e" to I18n.tri("E 手账便签卡（默认）", "E Notebook Note (Default)", "E การ์ดโน้ต (ค่าเริ่มต้น)"),
    )
    SettingsSection(I18n.t(R.string.i18n_1541)) {
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Text(
                I18n.tri("预览", "Preview", "ตัวอย่าง"),
                fontSize = 12.sp,
                color = InkGray,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
            )
            CourseCardStylePreview(
                style = settings.courseCardStyle,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
            )
            styles.forEach { (key, label) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { model.setCourseCardStyle(key) }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(
                        selected = settings.courseCardStyle == key,
                        onClick = { model.setCourseCardStyle(key) },
                    )
                    Text(label, fontSize = 15.sp, color = InkDark)
                }
            }
        }
    }
    SettingsSection {
        SettingsSwitchItem(
            I18n.t(R.string.i18n_1543), Icons.Outlined.DateRange,
            I18n.t(R.string.i18n_1544), settings.showWeekend, { model.setShowWeekend(it) },
        )
    }
}

/** 自定义图片契合度选择：填充 / 适应 / 拉伸 / 平铺 / 居中 / 跨区 */
@Composable
private fun ImageFitSelector(current: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    val options = listOf(
        "fill" to I18n.tri("填充", "Fill", "เต็มความกว้าง"),
        "fit" to I18n.tri("适应", "Fit", "พอดี"),
        "stretch" to I18n.tri("拉伸", "Stretch", "ยืด"),
        "tile" to I18n.tri("平铺", "Tile", "ปูกระเบื้อง"),
        "center" to I18n.tri("居中", "Center", "กึ่งกลาง"),
        "crop" to I18n.tri("跨区", "Cover", "ครอบคลุม"),
    )
    Column(modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(top = 10.dp)) {
        Text(
            I18n.tri("契合度", "Fit mode", "โหมดพอดี"),
            fontSize = 12.5.sp,
            color = InkGray,
        )
        Spacer(Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { (key, label) ->
                val selected = current == key
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (selected) BrandGreen
                            else if (IsDark) Color(0xFF2A2B31) else Color(0xFFF1F3F6)
                        )
                        .clickable { onSelect(key) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        label,
                        fontSize = 12.sp,
                        color = if (selected) Color.White else InkDark,
                    )
                }
            }
        }
    }
}

/** 背景图透明度滑块（拖动时预览实时变化，松手才持久化） */
@Composable
private fun ImageAlphaSlider(
    alpha: Float,
    onChange: (Float) -> Unit,
    onFinished: () -> Unit,
    label: String = I18n.tri("透明度", "Opacity", "ความทึบ"),
    hint: String = I18n.tri("越高背景图越明显", "Higher means more visible", "ยิ่งสูงภาพพื้นหลังยิ่งชัด"),
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(top = 10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                fontSize = 12.5.sp,
                color = InkGray,
                modifier = Modifier.weight(1f),
            )
            Text(
                "${(alpha.coerceIn(0f, 1f) * 100).roundToInt()}%",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = BrandGreen,
            )
        }
        Slider(
            value = alpha.coerceIn(0f, 1f),
            onValueChange = { onChange(it.coerceIn(0f, 1f)) },
            onValueChangeFinished = onFinished,
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(
                thumbColor = BrandGreen,
                activeTrackColor = BrandGreen,
            ),
        )
        Text(
            hint,
            fontSize = 11.sp,
            color = InkGray,
        )
    }
}
