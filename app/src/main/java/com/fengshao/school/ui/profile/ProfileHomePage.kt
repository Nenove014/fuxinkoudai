package com.fengshao.school.ui.profile

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fengshao.school.R
import com.fengshao.school.data.local.AppSettings
import com.fengshao.school.i18n.I18n
import com.fengshao.school.i18n.Text
import com.fengshao.school.ui.MainViewModel
import com.fengshao.school.ui.components.PROFILE_COVER_FILE
import com.fengshao.school.ui.components.ThemeBackgroundMedia
import com.fengshao.school.ui.components.rememberThemeBackground
import com.fengshao.school.ui.components.rememberThemeLivePath
import com.fengshao.school.ui.components.removeThemeImage
import com.fengshao.school.ui.components.saveThemeMedia
import com.fengshao.school.ui.navigation.LocalPageActive
import com.fengshao.school.ui.theme.BrandGreen
import com.fengshao.school.ui.theme.InkDark
import com.fengshao.school.ui.theme.InkGray
import com.fengshao.school.ui.theme.IsDark
import com.fengshao.school.ui.theme.appBackground
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val CoverTabs: List<Triple<Int, String, String>> get() = listOf(
    Triple(0, I18n.tri("外观", "Appearance", "รูปลักษณ์"), I18n.t(R.string.theme_title)),
    Triple(1, I18n.tri("校园服务", "Campus", "บริการ campus"), I18n.t(R.string.i18n_0385)),
    Triple(2, I18n.tri("其他", "Others", "อื่นๆ"), I18n.t(R.string.i18n_0391)),
)

/** 设置首页（仿网易云「我」页）：封面 + 可旋转头像 + 名称/签名 + 性别图标/IP 属地 + 竖排列表 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileHomePage(
    settings: AppSettings,
    displayName: String,
    model: MainViewModel,
    onOpen: (ProfilePage) -> Unit,
    onEditLanguage: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cover = rememberThemeBackground(PROFILE_COVER_FILE, settings.profileCoverVersion)
    val coverLive = rememberThemeLivePath(PROFILE_COVER_FILE, settings.profileCoverVersion)
    var avatar by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(settings.profileAvatarVersion) {
        avatar = withContext(Dispatchers.IO) {
            if (settings.profileAvatarVersion <= 0L) null
            else runCatching {
                BitmapFactory.decodeFile(File(context.filesDir, PROFILE_AVATAR_FILE).absolutePath)
            }.getOrNull()
        }
    }
    val active = LocalPageActive.current
    val spin = rememberAvatarSpinAngleState(
        speedDegPerSec = settings.profileAvatarSpinSpeed,
        clockwise = settings.profileAvatarSpinClockwise,
        enabled = avatar != null && active,
    )
    var sheetOpen by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var ip by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val fetched = withContext(Dispatchers.IO) { IpLocation.fetchIfNeeded(context) }
        if (fetched.isNotBlank()) ip = fetched
    }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
                com.fengshao.school.data.log.AppLog.event("ThemeMedia", "profile_cover_pick", "mime" to mime.ifBlank { "?" })
                val ok = withContext(Dispatchers.IO) {
                    saveThemeMedia(context, uri, PROFILE_COVER_FILE, maxSide = 1600, quality = 88)
                }
                com.fengshao.school.data.log.AppLog.event("ThemeMedia", "profile_cover_save_result", "ok" to ok)
                if (ok) model.setProfileCover(System.currentTimeMillis())
                else com.fengshao.school.data.log.AppLog.w("ThemeMedia", "profile_cover_save_failed")
            }
        }
    }
    val signature = settings.profileSignature.trim()
    val avatarShape = RoundedCornerShape(percent = settings.profileAvatarCorner.coerceIn(0, 50))
    // 封面固定高度 260dp：「校园服务」「外观」整页正好一屏放完；
    // 内容更高的页面自然滚动到底，不再硬钳滚动偏移，短屏/大字体也能点到最底部选项
    val scrollState = rememberScrollState()

    Box(Modifier.fillMaxSize().background(appBackground())) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scrollState, overscrollEffect = null)
                .padding(bottom = 116.dp)
        ) {
            Box(Modifier.fillMaxWidth().height(356.dp)) {
                // 封面（头像背景）：整块拉长铺满上半屏，无自定义图时用浅翠绿渐变兜底
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
                ) {
                    if (cover != null || coverLive != null) {
                        ThemeBackgroundMedia(
                            bitmap = cover,
                            livePath = coverLive,
                            fit = "crop",
                            modifier = Modifier.matchParentSize(),
                            active = active,
                        )
                    } else {
                        Box(
                            Modifier
                                .matchParentSize()
                                .background(
                                    if (IsDark) Brush.verticalGradient(
                                        listOf(Color(0xFF1E3A2C), Color(0xFF23262B), Color(0xFF1B1D21))
                                    ) else Brush.verticalGradient(
                                        listOf(Color(0xFFBFE8CF), Color(0xFFDDF2E4), Color(0xFFF1F6F2))
                                    )
                                )
                        )
                    }
                    // 深色渐变压底，保证白色按钮与头像轮廓清晰
                    Box(
                        Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.04f), Color.Black.copy(alpha = 0.26f))
                                )
                            )
                    )
                }
                // 头像：中上位置，可旋转（速度/方向来自「编辑资料」）
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 206.dp)
                        .size(108.dp)
                        .shadow(
                            10.dp,
                            avatarShape,
                            ambientColor = Color.Black.copy(alpha = 0.16f),
                            spotColor = Color.Black.copy(alpha = 0.20f),
                        )
                        .background(if (IsDark) Color(0xFF2A2C31) else Color.White, avatarShape)
                        .padding(4.dp)
                        .clip(avatarShape)
                        .background(if (IsDark) Color(0xFF2C2C32) else Color(0xFFEFF0F3)),
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = avatar
                    if (bmp != null) {
                        Image(
                            bmp.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { rotationZ = spin.value },
                        )
                    } else {
                        Text(
                            displayName.trim().take(1).ifBlank { "福" },
                            fontSize = 34.sp,
                            fontWeight = FontWeight.Bold,
                            color = BrandGreen,
                        )
                    }
                }
            }

            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    displayName,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = InkDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    translate = false,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    signature.ifBlank { I18n.tri("这个人很懒，什么都没写", "Nothing here yet", "ยังไม่มีคำแนะนำตัว") },
                    fontSize = 13.sp,
                    color = InkGray,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    translate = false,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val gender = when (settings.profileGender) {
                        "male" -> "♂" to Color(0xFF4A9DFF)
                        "female" -> "♀" to Color(0xFFFF6B9A)
                        else -> null
                    }
                    if (gender != null) {
                        Box(
                            Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(gender.second.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(gender.first, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = gender.second)
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(Icons.Outlined.LocationOn, null, tint = InkGray, modifier = Modifier.size(14.dp))
                        Text(
                            I18n.tri("IP属地：${ip.ifBlank { "未知" }}", "IP: ${ip.ifBlank { "Unknown" }}", "IP: ${ip.ifBlank { "ไม่ทราบ" }}"),
                            fontSize = 12.sp,
                            color = InkGray,
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            // 竖排 Tab：外观 / 校园服务 / 其他
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                CoverTabs.forEach { (index, label, _) ->
                    val selected = tab == index
                    Column(
                        Modifier
                            .weight(1f)
                            .clickable { tab = index }
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            label,
                            fontSize = 15.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) InkDark else InkGray,
                        )
                        Spacer(Modifier.height(5.dp))
                        Box(
                            Modifier
                                .width(20.dp)
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(if (selected) BrandGreen else Color.Transparent)
                        )
                    }
                }
            }

            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                when (tab) {
                    0 -> SettingsSection {
                        SettingsItem(
                            I18n.t(R.string.theme_title), Icons.Outlined.Palette,
                            subtitle = I18n.t(R.string.theme_subtitle),
                            divider = true,
                        ) { onOpen(ProfilePage.THEME) }
                        SettingsItem(
                            I18n.tri("编辑资料", "Edit profile", "แก้ไขโปรไฟล์"), Icons.Outlined.Edit,
                            subtitle = I18n.tri("头像、名称、个性签名与性别", "Avatar, name, motto and gender", "รูปโปรไฟล์ ชื่อ คำโปรย และเพศ"),
                        ) { onOpen(ProfilePage.THEME_PROFILE) }
                    }
                    1 -> SettingsSection {
                        SettingsItem(I18n.t(R.string.i18n_0374), Icons.Outlined.LocalLaundryService, I18n.t(R.string.i18n_0386), divider = true) { onOpen(ProfilePage.SERVICES) }
                        SettingsItem(I18n.t(R.string.i18n_0368), Icons.Outlined.CalendarMonth, I18n.t(R.string.i18n_0383), divider = true) { onOpen(ProfilePage.SCHEDULE) }
                        SettingsItem(I18n.t(R.string.i18n_0372), Icons.Outlined.Sync, I18n.t(R.string.i18n_0384)) { onOpen(ProfilePage.SYNC) }
                    }
                    else -> SettingsSection {
                        SettingsItem(
                            I18n.tri("豆包无水印", "Doubao No-Watermark", "โต้วเปาไร้ลายน้ำ"),
                            Icons.Outlined.AutoAwesome,
                            subtitle = I18n.tri("粘贴豆包分享链接，保存无水印原图", "Paste a Doubao share link to save original images", "วางลิงก์แชร์ Doubao เพื่อบันทึกภาพต้นฉบับ"),
                            divider = true,
                            coloredIconRes = R.drawable.doubao_icon,
                        ) { onOpen(ProfilePage.DOUBAO_NO_WM) }
                        SettingsItem(
                            I18n.tri("抖音无水印", "Douyin No-Watermark", "Douyin ไร้ลายน้ำ"),
                            Icons.Outlined.Movie,
                            subtitle = I18n.tri("解析抖音分享链接，保存无水印视频/图片", "Parse a Douyin share link to save videos or images", "แยกลิงก์แชร์ Douyin เพื่อบันทึกวิดีโอหรือภาพ"),
                            divider = true,
                            coloredIconRes = R.drawable.douyin_icon,
                        ) { onOpen(ProfilePage.DOUYIN_NO_WM) }
                        SettingsItem(I18n.t(R.string.notify_perms_title), Icons.Outlined.Settings, divider = true) { onOpen(ProfilePage.APP) }
                        val translating by com.fengshao.school.i18n.DynamicTranslator.translating.collectAsState()
                        SettingsItem(
                            I18n.t(R.string.lang_title),
                            Icons.Outlined.Language,
                            subtitle = I18n.t(R.string.lang_subtitle),
                            value = languageValue(), divider = true, showLoading = translating,
                        ) { onEditLanguage() }
                        SettingsItem(
                            I18n.tri("检查更新", "Check for updates", "ตรวจสอบการอัปเดต"),
                            Icons.Outlined.SystemUpdate,
                            subtitle = I18n.tri(
                                "当前版本 ${com.fengshao.school.BuildConfig.VERSION_NAME} · 从 GitHub 检查最新版本",
                                "Current ${com.fengshao.school.BuildConfig.VERSION_NAME} · Check GitHub for the latest release",
                                "เวอร์ชันปัจจุบัน ${com.fengshao.school.BuildConfig.VERSION_NAME} · ตรวจสอบเวอร์ชันล่าสุดบน GitHub",
                            ),
                            divider = true,
                        ) { model.checkUpdate(manual = true) }
                        SettingsItem(I18n.t(R.string.i18n_0380), Icons.Outlined.Info) { onOpen(ProfilePage.ABOUT) }
                    }
                }
            }
        }

        // 右上角三个点：固定悬浮在封面之上
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 8.dp, end = 14.dp)
                .size(38.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.22f))
                .clickable { sheetOpen = true },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Outlined.MoreVert,
                contentDescription = I18n.tri("更多", "More", "เพิ่มเติม"),
                tint = Color.White,
                modifier = Modifier.size(22.dp),
            )
        }
    }

    if (sheetOpen) {
        ModalBottomSheet(
            onDismissRequest = { sheetOpen = false },
            sheetState = sheetState,
            containerColor = if (IsDark) Color(0xFF1C1C20) else Color.White,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    I18n.tri("更多操作", "More actions", "เพิ่มเติม"),
                    fontSize = 13.sp,
                    color = InkGray,
                    modifier = Modifier.padding(start = 6.dp, bottom = 2.dp),
                )
                SettingsSection {
                    SettingsItem(
                        I18n.tri("编辑资料", "Edit profile", "แก้ไขโปรไฟล์"),
                        Icons.Outlined.Edit,
                        divider = true,
                    ) {
                        sheetOpen = false
                        onOpen(ProfilePage.THEME_PROFILE)
                    }
                    SettingsItem(
                        I18n.tri("更换头像背景", "Change avatar cover", "เปลี่ยนภาพพื้นหลังรูปโปรไฟล์"),
                        Icons.Outlined.Image,
                    ) {
                        sheetOpen = false
                        coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                    }
                }
                if (settings.profileCoverVersion > 0L) {
                    SettingsSection(danger = true) {
                        SettingsItem(
                            I18n.tri("移除头像背景", "Remove avatar cover", "ลบภาพพื้นหลังรูปโปรไฟล์"),
                            Icons.Outlined.Delete,
                            danger = true,
                        ) {
                            sheetOpen = false
                            scope.launch {
                                withContext(Dispatchers.IO) { removeThemeImage(context, PROFILE_COVER_FILE) }
                                model.setProfileCover(0L)
                            }
                        }
                    }
                }
            }
        }
    }
}
