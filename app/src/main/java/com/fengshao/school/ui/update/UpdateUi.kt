package com.fengshao.school.ui.update
import com.fengshao.school.i18n.I18n
import com.fengshao.school.R

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.fengshao.school.i18n.Text
import com.fengshao.school.ui.MainUiState
import com.fengshao.school.ui.glass.LiquidButton
import com.fengshao.school.ui.glass.LiquidTextButton
import com.fengshao.school.ui.glass.LocalLiquidBackdrop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fengshao.school.BuildConfig
import com.fengshao.school.data.update.UpdateInfo
import com.fengshao.school.ui.theme.BrandGreen
import com.fengshao.school.ui.theme.BrandGreenSoft
import com.fengshao.school.ui.theme.CardWhite
import com.fengshao.school.ui.theme.InkDark
import com.fengshao.school.ui.theme.InkGray
import com.fengshao.school.ui.theme.InkMid
import com.fengshao.school.ui.theme.IsDark

/**
 * 关于页里那行「检查更新 / 有新版本」入口。
 */
@Composable
fun UpdateRow(
    checking: Boolean,
    latest: UpdateInfo?,
    hint: String?,
    hintError: Boolean,
    onCheck: () -> Unit,
) {
    val context = LocalContext.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CardWhite)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                when {
                    checking -> I18n.t(R.string.i18n_1186)
                    latest != null -> I18n.tri(
                        "发现新版本 ${latest.version}",
                        "New version ${latest.version}",
                        "พบเวอร์ชันใหม่ ${latest.version}",
                    )
                    else -> I18n.t(R.string.i18n_1187)
                },
                color = if (latest != null) BrandGreen else InkDark,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            )
            val sub = when {
                latest != null -> I18n.tri(
                    "当前 ${BuildConfig.VERSION_NAME} · 点击查看更新内容",
                    "Current ${BuildConfig.VERSION_NAME} · Tap to view what's new",
                    "ปัจจุบัน ${BuildConfig.VERSION_NAME} · แตะเพื่อดูบันทึกการอัปเดต",
                )
                checking -> I18n.t(R.string.i18n_1188)
                hint != null -> hint
                else -> I18n.tri(
                    "当前版本 ${BuildConfig.VERSION_NAME}",
                    "Current ${BuildConfig.VERSION_NAME}",
                    "เวอร์ชันปัจจุบัน ${BuildConfig.VERSION_NAME}",
                )
            }
            Text(
                sub,
                color = if (hintError) InkMid else InkGray,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
        Spacer(Modifier.padding(horizontal = 4.dp))
        LiquidTextButton(onClick = onCheck, enabled = !checking) {
            Text(
                if (latest != null) I18n.t(R.string.i18n_1189) else I18n.t(R.string.i18n_1190),
                color = if (checking) InkGray else BrandGreen,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (checking) BrandGreenSoft.copy(alpha = 0.4f) else BrandGreenSoft)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

/** 打开发布页 / 直连 APK：优先浏览器打开，交给系统下载器与浏览器处理；无可用浏览器时给出提示 */
fun openUpdatePage(context: android.content.Context, info: UpdateInfo): Boolean {
    val url = info.apkUrl ?: info.pageUrl
    return runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrElse {
        android.widget.Toast.makeText(
            context,
            I18n.tri("未找到可用浏览器，无法打开下载页", "No browser available to open the download page", "ไม่พบเบราว์เซอร์สำหรับเปิดหน้าดาวน์โหลด"),
            android.widget.Toast.LENGTH_SHORT,
        ).show()
        false
    }
}

/**
 * Release 正文是 Markdown 原文，这里只剥离标记符号、保留文字：
 * 标题的 `#`、列表的 `- `、行内 `**粗体**`、`` `代码` ``、`[文字](链接)` 都还原成纯文本，
 * 上下文里塞一个 Markdown 渲染器不值得，字数也不多。
 */
private val mdLink = Regex("""\[([^\]]*)]\(([^)]*)\)""")

internal fun cleanNotes(raw: String): String = raw.lineSequence()
    .map { line ->
        line
            // 列表符号必须先转成「·」，否则下一步会把 `*` 当强调符号吃掉
            .replace(Regex("""^\s*[-*+]\s+"""), "· ")
            .replace(Regex("""^\s*#{1,6}\s*"""), "")
            .let { mdLink.replace(it, "$1") }
            .replace(Regex("""(\*\*|__|\*|`|~~)"""), "")
            .trim()
    }
    .filter { it.isNotBlank() }
    .joinToString("\n")


/**
 * 检查更新结果弹窗：居中液态玻璃卡片 + 黑色蒙版阻断页面操作。
 * 卡片展示更新日志与修复内容，底部固定一个醒目的 X 关闭按钮，必须由用户明确点击关闭。
 */
@Composable
fun UpdateNoticeDialog(
    state: MainUiState,
    onClose: () -> Unit,
    onOpenDownload: (UpdateInfo) -> Unit,
) {
    val dark = IsDark
    val shape = RoundedCornerShape(28.dp)
    var appear by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appear = true }
    val scale by animateFloatAsState(
        targetValue = if (appear) 1f else 0.86f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f),
        label = "updateDialogScale",
    )
    val alpha by animateFloatAsState(
        targetValue = if (appear) 1f else 0f,
        animationSpec = tween(160),
        label = "updateDialogAlpha",
    )
    val info = state.updateAvailable
    val checking = state.updateChecking
    val title = when {
        checking -> I18n.tri("检查更新", "Check for updates", "ตรวจสอบการอัปเดต")
        info != null -> I18n.tri("发现新版本 ${info.version}", "New version ${info.version}", "พบเวอร์ชันใหม่ ${info.version}")
        state.updateHintError -> I18n.tri("检查更新失败", "Update check failed", "ตรวจสอบการอัปเดตไม่สำเร็จ")
        else -> I18n.tri("已是最新版本", "You're up to date", "เป็นเวอร์ชันล่าสุดแล้ว")
    }
    val subtitle = if (info != null) {
        I18n.tri(
            "当前版本 ${BuildConfig.VERSION_NAME} → ${info.version}",
            "Current ${BuildConfig.VERSION_NAME} → ${info.version}",
            "เวอร์ชันปัจจุบัน ${BuildConfig.VERSION_NAME} → ${info.version}",
        )
    } else {
        I18n.tri(
            "当前版本 ${BuildConfig.VERSION_NAME}",
            "Current ${BuildConfig.VERSION_NAME}",
            "เวอร์ชันปัจจุบัน ${BuildConfig.VERSION_NAME}",
        )
    }
    val topColor = if (dark) Color(0xFF2B2B34).copy(alpha = 0.97f) else Color.White.copy(alpha = 0.97f)
    val bottomColor = if (dark) Color(0xFF23232B).copy(alpha = 0.95f) else Color(0xFFF3F1FF).copy(alpha = 0.95f)

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
    ) {
        CompositionLocalProvider(LocalLiquidBackdrop provides null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.58f * alpha))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    Modifier
                        .padding(horizontal = 28.dp)
                        .fillMaxWidth()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            this.alpha = alpha
                        }
                        .clip(shape)
                        .background(Brush.verticalGradient(listOf(topColor, bottomColor)))
                        .border(
                            1.dp,
                            Brush.verticalGradient(
                                listOf(
                                    Color.White.copy(alpha = if (dark) 0.40f else 0.95f),
                                    Color.White.copy(alpha = if (dark) 0.08f else 0.35f),
                                    Color.White.copy(alpha = if (dark) 0.18f else 0.55f),
                                )
                            ),
                            shape,
                        )
                        .padding(horizontal = 24.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        title,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = InkDark,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(subtitle, fontSize = 12.sp, color = InkGray)
                    Spacer(Modifier.height(16.dp))

                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp)
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        when {
                            checking -> {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(28.dp),
                                    color = BrandGreen,
                                    strokeWidth = 3.dp,
                                )
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    I18n.tri(
                                        "正在获取最新版本信息…",
                                        "Fetching the latest release…",
                                        "กำลังดึงข้อมูลเวอร์ชันล่าสุด…",
                                    ),
                                    fontSize = 13.sp,
                                    color = InkMid,
                                    textAlign = TextAlign.Center,
                                )
                            }
                            info != null -> {
                                Text(
                                    I18n.tri(
                                        "更新日志与修复内容",
                                        "What's new & fixed",
                                        "บันทึกการอัปเดตและการแก้ไข",
                                    ),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = InkDark,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    cleanNotes(info.notes).ifBlank { I18n.t(R.string.i18n_1181) },
                                    fontSize = 13.sp,
                                    lineHeight = 20.sp,
                                    color = InkMid,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            state.updateHintError -> Text(
                                state.updateHint ?: I18n.t(R.string.i18n_0192),
                                fontSize = 13.sp,
                                lineHeight = 20.sp,
                                color = InkMid,
                                textAlign = TextAlign.Center,
                            )
                            else -> Text(
                                I18n.tri(
                                    "当前已是最新版本，暂无新的更新日志。",
                                    "You're on the latest version. No new release notes.",
                                    "คุณใช้เวอร์ชันล่าสุดแล้ว ไม่มีบันทึกการอัปเดตใหม่",
                                ),
                                fontSize = 13.sp,
                                lineHeight = 20.sp,
                                color = InkMid,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }

                    if (info != null && !checking) {
                        Spacer(Modifier.height(18.dp))
                        LiquidButton(
                            onClick = { onOpenDownload(info) },
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (dark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.85f),
                                contentColor = InkDark,
                            ),
                        ) {
                            Text(
                                if (info.apkUrl != null) I18n.t(R.string.i18n_1182) else I18n.t(R.string.i18n_1183),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    LiquidButton(
                        onClick = onClose,
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color(0xFF1D1D1F),
                        ),
                    ) {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = I18n.tri("关闭", "Close", "ปิด"),
                            modifier = Modifier.size(26.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            I18n.tri("关闭", "Close", "ปิด"),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}
