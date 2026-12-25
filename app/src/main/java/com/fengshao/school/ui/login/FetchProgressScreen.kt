package com.fengshao.school.ui.login
import com.fengshao.school.i18n.I18n
import com.fengshao.school.R

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.ErrorOutline
import com.fengshao.school.ui.glass.LiquidButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import com.fengshao.school.ui.glass.LiquidOutlinedButton
import com.fengshao.school.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fengshao.school.ui.theme.BrandGreen
import com.fengshao.school.ui.glass.liquidGlassPanel
import com.fengshao.school.ui.theme.CardWhite
import com.fengshao.school.ui.theme.InkDark
import com.fengshao.school.ui.theme.InkGray
import com.fengshao.school.ui.theme.InkMid
import com.fengshao.school.ui.theme.SageBg

/**
 * 登录后的首次课表获取进度页：进度条 + 实时日志，获取完成才进入主界面。
 * 失败时停留本页，提供「重试」与「跳过（用缓存进入）」。
 */
@Composable
fun FetchProgressScreen(
    logs: List<String>,
    failed: Boolean,
    authFailed: Boolean = false,
    onRetry: () -> Unit,
    onSkip: () -> Unit,
) {
    // 日志区自动滚到最底部（最新一条始终可见）
    val logScroll = rememberScrollState()
    LaunchedEffect(logs.size) {
        if (logs.isNotEmpty()) logScroll.animateScrollTo(logScroll.maxValue)
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(SageBg)
            .statusBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 26.dp)
                .clip(RoundedCornerShape(24.dp))
                .liquidGlassPanel(shape = RoundedCornerShape(24.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (failed) {
                Box(
                    Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFDECEC)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = Color(0xFFD64545),
                        modifier = Modifier.size(30.dp),
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(if (authFailed) I18n.t(R.string.i18n_0288) else I18n.t(R.string.i18n_0289), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = InkDark)
                Text(
                    if (authFailed) I18n.t(R.string.i18n_0290)
                    else I18n.t(R.string.i18n_0291),
                    fontSize = 13.sp, color = InkMid,
                )
            } else {
                Box(
                    Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(com.fengshao.school.ui.theme.BrandGreenSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.CloudDownload,
                        contentDescription = null,
                        tint = BrandGreen,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(I18n.t(R.string.i18n_0292), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = InkDark)
                Text(I18n.t(R.string.i18n_0293), fontSize = 13.sp, color = InkMid)
            }

            Spacer(Modifier.height(18.dp))
            if (!failed) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = BrandGreen,
                    trackColor = if (com.fengshao.school.ui.theme.IsDark) Color(0xFF2A2D36) else Color(0xFFE8ECDF),
                )
            } else {
                LinearProgressIndicator(
                    progress = { 1f },
                    modifier = Modifier.fillMaxWidth(),
                    color = Color(0xFFD64545),
                    trackColor = if (com.fengshao.school.ui.theme.IsDark) Color(0xFF2A2D36) else Color(0xFFE8ECDF),
                )
            }

            // 实时日志（最新在底部，自动滚动）
            Spacer(Modifier.height(14.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (com.fengshao.school.ui.theme.IsDark) Color(0xFF1C1C20) else Color(0xFFF6F8F1))
                    .verticalScroll(logScroll)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .height(132.dp),
                verticalArrangement = Arrangement.Bottom,
            ) {
                val shown = remember(logs) { logs.takeLast(8) }
                shown.forEachIndexed { i, line ->
                    Text(
                        line,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        fontFamily = FontFamily.Monospace,
                        color = if (i == shown.lastIndex) InkDark else InkGray,
                        fontWeight = if (i == shown.lastIndex) FontWeight.Medium else FontWeight.Normal,
                    )
                    Spacer(Modifier.height(3.dp))
                }
            }

            if (failed) {
                Spacer(Modifier.height(20.dp))
                Row(Modifier.fillMaxWidth()) {
                    LiquidOutlinedButton(
                        onClick = onSkip,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(I18n.t(R.string.i18n_0294), color = InkMid)
                    }
                    Spacer(Modifier.size(12.dp))
                    LiquidButton(
                        onClick = onRetry,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = BrandGreen),
                    ) {
                        Text(if (authFailed) I18n.t(R.string.i18n_0295) else I18n.t(R.string.i18n_0296))
                    }
                }
            } else {
                Spacer(Modifier.height(16.dp))
                CircularProgressIndicator(
                    color = BrandGreen,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}