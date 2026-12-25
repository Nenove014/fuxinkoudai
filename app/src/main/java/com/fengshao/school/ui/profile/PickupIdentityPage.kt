package com.fengshao.school.ui.profile
import com.fengshao.school.i18n.I18n
import com.fengshao.school.R

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fengshao.school.i18n.Text
import com.fengshao.school.ui.glass.liquidPress
import com.fengshao.school.ui.glass.whiteGlassCard
import com.fengshao.school.ui.schedule.DrawerPageHeader
import com.fengshao.school.ui.schedule.MenuButton
import com.fengshao.school.ui.theme.GlassEdge
import com.fengshao.school.ui.theme.InkDark
import com.fengshao.school.ui.theme.InkMid
import com.fengshao.school.ui.theme.InkGray
import com.fengshao.school.ui.theme.IsDark
import com.fengshao.school.ui.theme.appBackground

/**
 * 课程左侧抽屉 · 第三栏：取件身份码。
 *
 * 从「我的」页整体搬过来，并升级为整页卡片：点一下直接跳淘宝 / 拼多多
 * 的身份码页亮码取件（复用 [openPickupTarget] 的三级兜底）。
 */
@Composable
fun PickupIdentityPage(
    modifier: Modifier = Modifier,
    headerModifier: Modifier = Modifier,
    onMenuClick: () -> Unit = {},
) {
    val context = LocalContext.current
    fun launch(target: PickupTarget) {
        if (!context.openPickupTarget(target)) {
            Toast.makeText(context, I18n.t(R.string.i18n_0389), Toast.LENGTH_SHORT).show()
        }
    }
    Column(
        modifier
            .fillMaxSize()
            .background(appBackground())
            .statusBarsPadding()
    ) {
        DrawerPageHeader(
            title = I18n.t(R.string.i18n_0387),
            modifier = headerModifier,
            trailing = { MenuButton(onClick = onMenuClick) },
        )
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 6.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PickupHeroCard()
            PickupTargetCard(
                title = PickupTarget.TAOBAO.title,
                subtitle = PickupTarget.TAOBAO.subtitle,
                iconRes = R.drawable.ic_pickup_taobao,
                accent = Color(0xFFFF5000),
                onClick = { launch(PickupTarget.TAOBAO) },
            )
            PickupTargetCard(
                title = PickupTarget.PINDUODUO.title,
                subtitle = PickupTarget.PINDUODUO.subtitle,
                iconRes = R.drawable.ic_pickup_pdd,
                accent = Color(0xFFE02E24),
                onClick = { launch(PickupTarget.PINDUODUO) },
            )
        }
    }
}

@Composable
private fun PickupHeroCard() {
    val shape = RoundedCornerShape(28.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .whiteGlassCard(shape)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(62.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF1C9168).copy(alpha = if (IsDark) 0.26f else 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Outlined.QrCode2,
                    contentDescription = null,
                    tint = Color(0xFF1C9168),
                    modifier = Modifier.size(34.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    I18n.t(R.string.i18n_0387),
                    color = InkDark,
                    fontSize = 21.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    I18n.t(R.string.i18n_1525),
                    color = InkMid,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                )
            }
        }
    }
}

@Composable
private fun PickupTargetCard(
    title: String,
    subtitle: String,
    icon: ImageVector? = null,
    iconRes: Int? = null,
    accent: Color,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    val cardBg = if (IsDark) Color(0xFF1C1C22) else Color.White
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cardBg)
            .border(1.dp, GlassEdge, shape)
            .liquidPress(pressedScale = 0.97f, onClick = onClick)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            // 有 App 图标资源时直接显示官方彩色图标（保持原始配色，不叠色也不加底色）
            Box(
                Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (iconRes != null) Color.Transparent else accent.copy(alpha = if (IsDark) 0.22f else 0.10f)),
                contentAlignment = Alignment.Center,
            ) {
                if (iconRes != null) {
                    Image(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(46.dp),
                    )
                } else if (icon != null) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(26.dp))
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    color = InkDark,
                    fontSize = 17.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    subtitle,
                    color = InkGray,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(accent)
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        I18n.t(R.string.i18n_1527),
                        color = Color.White,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.width(2.dp))
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}
