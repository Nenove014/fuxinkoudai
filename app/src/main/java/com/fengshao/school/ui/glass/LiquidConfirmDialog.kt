package com.fengshao.school.ui.glass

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fengshao.school.i18n.I18n
import com.fengshao.school.i18n.Text
import com.fengshao.school.ui.theme.InkDark
import com.fengshao.school.ui.theme.InkGray
import com.fengshao.school.ui.theme.InkMid
import com.fengshao.school.ui.theme.IsDark

/**
 * 液态玻璃模态确认弹窗：居中弹出、黑色蒙版阻断页面操作，必须二选一。
 * 关闭返回键与外点关闭，避免误触跳过确认。
 */
@Composable
fun LiquidConfirmDialog(
    title: String,
    message: String? = null,
    confirmText: String,
    dismissText: String,
    danger: Boolean = true,
    enabled: Boolean = true,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val dark = IsDark
    val shape = RoundedCornerShape(28.dp)
    var appear by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appear = true }
    val scale by animateFloatAsState(
        targetValue = if (appear) 1f else 0.86f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f),
        label = "confirmDialogScale",
    )
    val alpha by animateFloatAsState(
        targetValue = if (appear) 1f else 0f,
        animationSpec = tween(160),
        label = "confirmDialogAlpha",
    )
    val topColor = if (dark) Color(0xFF2B2B34).copy(alpha = 0.96f) else Color.White.copy(alpha = 0.96f)
    val bottomColor = if (dark) Color(0xFF23232B).copy(alpha = 0.94f) else Color(0xFFF3F1FF).copy(alpha = 0.94f)
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
    ) {
        // 弹窗窗口里没有页面折射源：统一走液态玻璃的渐变高光回退材质
        CompositionLocalProvider(LocalLiquidBackdrop provides null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.52f * alpha))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    Modifier
                        .padding(horizontal = 34.dp)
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
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = InkDark,
                        textAlign = TextAlign.Center,
                    )
                    if (!message.isNullOrBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            message,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = InkMid,
                            textAlign = TextAlign.Center,
                        )
                    }
                    Spacer(Modifier.height(22.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        LiquidButton(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f).height(46.dp),
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (dark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.80f),
                                contentColor = InkDark,
                            ),
                        ) {
                            Text(dismissText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                        LiquidButton(
                            onClick = { if (enabled) onConfirm() },
                            enabled = enabled,
                            modifier = Modifier.weight(1f).height(46.dp),
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (danger) Color(0xFFE5484D) else Color(0xFF6C5CE7),
                                contentColor = Color.White,
                            ),
                        ) {
                            Text(confirmText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

/**
 * 退出登录文字按钮 + 二次确认弹窗：所有退出登录入口统一走这里。
 */
@Composable
fun LogoutConfirmTextButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = InkGray,
    fontSize: androidx.compose.ui.unit.TextUnit = 13.sp,
    contentPadding: PaddingValues = ButtonDefaults.TextButtonContentPadding,
    onConfirm: () -> Unit,
) {
    var ask by remember { mutableStateOf(false) }
    LiquidTextButton(
        onClick = { ask = true },
        modifier = modifier,
        enabled = enabled,
        contentPadding = contentPadding,
    ) {
        Text(text, fontSize = fontSize, color = color)
    }
    if (ask) {
        LogoutConfirmDialog(
            enabled = enabled,
            onConfirm = {
                ask = false
                onConfirm()
            },
            onDismiss = { ask = false },
        )
    }
}

/** 统一的退出登录确认弹窗文案 */
@Composable
fun LogoutConfirmDialog(
    enabled: Boolean = true,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    LiquidConfirmDialog(
        title = I18n.tri("确认退出登录？", "Sign out?", "ยืนยันออกจากระบบหรือไม่?"),
        message = I18n.tri(
            "退出后将清除当前账号的登录状态，需要重新登录才能继续使用。",
            "Your sign-in state will be cleared and you will need to sign in again.",
            "ออกจากระบบแล้วสถานะการเข้าสู่ระบบจะถูกล้าง ต้องเข้าสู่ระบบอีกครั้งจึงจะใช้งานต่อได้",
        ),
        confirmText = I18n.tri("确认退出", "Sign out", "ออกจากระบบ"),
        dismissText = I18n.tri("取消", "Cancel", "ยกเลิก"),
        danger = true,
        enabled = enabled,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}
