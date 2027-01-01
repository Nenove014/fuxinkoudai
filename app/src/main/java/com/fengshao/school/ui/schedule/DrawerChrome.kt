package com.fengshao.school.ui.schedule
import com.fengshao.school.i18n.I18n
import com.fengshao.school.R

import android.graphics.Bitmap
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Assignment
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fengshao.school.i18n.Text
import com.fengshao.school.ui.glass.liquidPress
import com.fengshao.school.ui.theme.BrandGreen
import com.fengshao.school.ui.theme.GlassEdge
import com.fengshao.school.ui.theme.InkDark
import com.fengshao.school.ui.theme.IsDark
import com.fengshao.school.ui.xuexitong.NoticeBlue

/**
 * 右上角圆形菜单按钮（两条横线的「=」图标）：
 * 点开从右侧拉出抽屉菜单（替代原来的「+」按钮，也不再常驻图标挡视线）。
 */
@Composable
fun MenuButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showBadge: Boolean = false,
) {
    val surface = if (IsDark) Color(0xFF23232A) else Color.White
    Box(
        modifier
            .size(44.dp)
            .shadow(4.dp, CircleShape, clip = false)
            .clip(CircleShape)
            .background(surface)
            .border(1.dp, GlassEdge, CircleShape)
            .liquidPress(pressedScale = 0.92f, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(Modifier.width(17.dp).height(2.4.dp).clip(RoundedCornerShape(50)).background(InkDark))
            Box(Modifier.width(17.dp).height(2.4.dp).clip(RoundedCornerShape(50)).background(InkDark))
        }
        if (showBadge) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 7.dp, end = 7.dp)
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFF3B30))
                    .border(1.5.dp, surface, CircleShape)
            )
        }
    }
}

/**
 * 右侧抽屉菜单：图标 + 文字标签（课表 / 通知中心 / 我的德育分 / 课程表洞察 / 总评成绩 / 日常成绩 / 我的考勤 / 报修 / 取件身份码 / 抖音无水印 / 豆包无水印）。
 * 背景可在「我的 → 主题 → 抽拉卡片背景」自定义图片，未设置时使用默认纯色卡片。
 * 悬停展开状态由 ScheduleScreen 控制，点击遮罩或选中任一栏后收起。
 */
@Composable
fun RightMenuDrawer(
    active: Int,
    unreadCount: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    background: Bitmap? = null,
    backgroundLive: String? = null,
    backgroundFit: String = "crop",
    backgroundAlpha: Float = 0.85f,
    backgroundActive: Boolean = true,
) {
    val surface = if (IsDark) Color(0xFF17171C) else Color.White
    val shape = RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp)
    Box(
        modifier
            .fillMaxHeight()
            .shadow(18.dp, shape, clip = false)
            .clip(shape)
            .background(surface)
    ) {
        if (background != null || backgroundLive != null) {
            com.fengshao.school.ui.components.ThemeBackgroundMedia(
                bitmap = background,
                livePath = backgroundLive,
                fit = backgroundFit,
                modifier = Modifier.matchParentSize(),
                active = backgroundActive,
                alpha = backgroundAlpha.coerceIn(0f, 1f),
            )
            // 半透明主题色蒙层：保留背景图质感，同时保证浅/深色下文字都可读
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                surface.copy(alpha = 0.42f),
                                surface.copy(alpha = 0.80f),
                            )
                        )
                    )
            )
        }
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            DrawerMenuItem(
                icon = Icons.Outlined.CalendarMonth,
                label = I18n.t(R.string.i18n_0175),
                selected = active == 0,
                onClick = { onSelect(0) },
            )
            DrawerMenuItem(
                icon = Icons.Outlined.Notifications,
                label = I18n.t(R.string.i18n_0132),
                selected = active == 1,
                badgeCount = unreadCount,
                onClick = { onSelect(1) },
            )
            DrawerMenuItem(
                icon = Icons.Outlined.Star,
                label = "我的德育分",
                selected = active == 2,
                onClick = { onSelect(2) },
            )
            DrawerMenuItem(
                icon = Icons.Outlined.Insights,
                label = I18n.t(R.string.i18n_0194),
                selected = active == 3,
                onClick = { onSelect(3) },
            )
            DrawerMenuItem(
                icon = Icons.Outlined.School,
                label = "总评成绩查询",
                selected = active == 4,
                onClick = { onSelect(4) },
            )
            DrawerMenuItem(
                icon = Icons.Outlined.Assignment,
                label = "日常成绩查询",
                selected = active == 5,
                onClick = { onSelect(5) },
            )
            DrawerMenuItem(
                icon = Icons.Outlined.EventAvailable,
                label = "我的考勤",
                selected = active == 6,
                onClick = { onSelect(6) },
            )
            DrawerMenuItem(
                icon = Icons.Outlined.Build,
                label = "报修",
                selected = active == 7,
                onClick = { onSelect(7) },
            )
            DrawerMenuItem(
                icon = Icons.Outlined.QrCode2,
                label = I18n.t(R.string.i18n_0387),
                selected = active == 8,
                onClick = { onSelect(8) },
            )
            DrawerMenuItem(
                iconRes = R.drawable.douyin_icon,
                label = I18n.tri("抖音无水印", "Douyin No-Watermark", "Douyin ไร้ลายน้ำ"),
                selected = active == 9,
                onClick = { onSelect(9) },
            )
            DrawerMenuItem(
                iconRes = R.drawable.doubao_icon,
                label = I18n.tri("豆包无水印", "Doubao No-Watermark", "โต้วเปาไร้ลายน้ำ"),
                selected = active == 10,
                onClick = { onSelect(10) },
            )
            Spacer(Modifier.weight(1f))
            Text(
                I18n.t(R.string.i18n_1526),
                color = InkDark.copy(alpha = 0.35f),
                fontSize = 11.sp,
                lineHeight = 15.sp,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            )
        }
        // 最上层细描边，避免被背景图盖住
        Box(Modifier.matchParentSize().border(1.dp, GlassEdge, shape))
    }
}

@Composable
private fun DrawerMenuItem(
    icon: ImageVector? = null,
    @DrawableRes iconRes: Int? = null,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    badgeCount: Int = 0,
    dimmed: Boolean = false,
) {
    val tint = when {
        dimmed -> InkDark.copy(alpha = 0.42f)
        selected -> Color.White
        else -> InkDark
    }
    Row(
        Modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) BrandGreen else Color.Transparent)
            .liquidPress(pressedScale = 0.97f, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            when {
                iconRes != null -> Image(
                    painter = painterResource(iconRes),
                    contentDescription = label,
                    modifier = Modifier.size(24.dp).clip(CircleShape),
                )
                icon != null -> Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
            }
        }
        Spacer(Modifier.width(14.dp))
        Text(
            label,
            color = tint,
            fontSize = 16.sp,
            lineHeight = 20.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (badgeCount > 0) {
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(if (selected) Color.White.copy(alpha = 0.92f) else NoticeBlue)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (badgeCount > 99) "99+" else "$badgeCount",
                    color = if (selected) BrandGreen else Color.White,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/**
 * 第二栏（通知中心）、第三栏（取件身份码）共用的顶部栏：
 * 标题 + 未读徽标 + 右侧操作区（刷新 / 菜单按钮）。
 */
@Composable
fun DrawerPageHeader(
    title: String,
    modifier: Modifier = Modifier,
    badgeCount: Int = 0,
    onBack: (() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            com.fengshao.school.ui.glass.LiquidIconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = I18n.t(R.string.i18n_0193),
                    tint = InkDark,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
        }
        Text(
            title,
            color = InkDark,
            fontSize = 21.sp,
            lineHeight = 26.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        if (badgeCount > 0) {
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .height(19.dp)
                    .widthIn(min = 19.dp)
                    .clip(CircleShape)
                    .background(NoticeBlue)
                    .padding(horizontal = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (badgeCount > 99) "99+" else "$badgeCount",
                    color = Color.White,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        trailing?.invoke(this)
    }
}
