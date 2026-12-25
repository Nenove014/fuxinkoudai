package com.fengshao.school.ui.profile
import com.fengshao.school.i18n.I18n
import com.fengshao.school.ui.glass.*
import com.fengshao.school.i18n.Text
import com.fengshao.school.R

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fengshao.school.ui.glass.liquidGlassPanel
import com.fengshao.school.ui.theme.*

internal val DangerBg: Color get() = if (IsDark) Color(0x33C0392B) else Color(0xFFFFF1F0)
internal val DangerFg: Color get() = if (IsDark) Color(0xFFFF9B95) else Color(0xFFD64541)

@Composable
internal fun SettingsTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(primary = BrandGreen, onPrimary = Color.White,
        surface = CardWhite, onSurface = InkDark, onSurfaceVariant = InkMid, background = SageBg, onBackground = InkDark), content = content)
}

@Composable
internal fun SettingsPage(
    title: String,
    onBack: (() -> Unit)? = null,
    background: android.graphics.Bitmap? = null,
    backgroundFit: String = "crop",
    backgroundAlpha: Float = 0.85f,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (onBack == null) {
        // 底栏一级页：大标题随滚动连续收进顶部导航栏，导航栏同步渐变为毛玻璃
        com.fengshao.school.ui.components.CollapsibleLargeTitlePage(
            title = title,
            scrollState = rememberScrollState(),
            horizontalPadding = 16.dp,
            contentSpacing = 16.dp,
            bottomPadding = 116.dp,
            background = background,
            backgroundFit = backgroundFit,
            backgroundAlpha = backgroundAlpha,
            content = content,
        )
        return
    }
    Column(Modifier.fillMaxSize().background(appBackground()).statusBarsPadding().imePadding()
        .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            LiquidIconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, I18n.t(R.string.i18n_0193), tint = InkDark, modifier = Modifier.size(24.dp))
            }
            Text(title, color = InkDark, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        content()
    }
}

@Composable
internal fun SettingsSection(title: String? = null, danger: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val surfaceAlpha = com.fengshao.school.ui.components.LocalPageSurfaceAlpha.current
    Column {
        if (title != null) Text(title, color = InkGray, fontSize = 13.sp,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 8.dp))
        Column(
            Modifier.fillMaxWidth().liquidGlassPanel(
                shape = RoundedCornerShape(18.dp),
                tint = if (danger) DangerBg else CardWhite.copy(alpha = 0.92f),
                tintAlpha = surfaceAlpha.coerceIn(0.55f, 1f),
            ),
            content = content,
        )
    }
}

@Composable
internal fun SettingsItem(title: String, icon: ImageVector, subtitle: String? = null, value: String? = null,
    enabled: Boolean = true, danger: Boolean = false, divider: Boolean = false,
    valueColor: Color = InkGray, iconTint: Color = Color.Unspecified, showLoading: Boolean = false,
    iconRes: Int? = null, coloredIconRes: Int? = null, onClick: () -> Unit) {
    SettingsRow(title, icon, subtitle, enabled, danger, onClick, iconTint = iconTint, iconRes = iconRes, coloredIconRes = coloredIconRes) {
        if (showLoading) {
            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = BrandGreen)
            Spacer(Modifier.width(6.dp))
        }
        if (value != null) Text(value, color = valueColor, fontSize = 12.sp)
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = if (danger) DangerFg else InkGray, modifier = Modifier.size(20.dp))
    }
    if (divider) SettingsDivider()
}

@Composable
internal fun SettingsSwitchItem(title: String, icon: ImageVector, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit,
    enabled: Boolean = true, divider: Boolean = false, subtitleColor: Color = InkGray) {
    SettingsRow(title, icon, subtitle, enabled, false, { onChange(!checked) }, subtitleColor) {
        Switch(checked, onChange, enabled = enabled, colors = SwitchDefaults.colors(checkedTrackColor = BrandGreen))
    }
    if (divider) SettingsDivider()
}

@Composable
internal fun AccountItem(title: String, icon: ImageVector, account: String, loggedIn: Boolean, busy: Boolean, onClick: () -> Unit, divider: Boolean = false) {
    // 未登录时不展示残留手机号，右侧胶囊已标明「未登录」
    SettingsRow(title, icon, if (loggedIn && account.isNotBlank()) account else null, true, false, onClick) {
        val tint = if (loggedIn) BrandGreen else InkGray
        if (busy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = BrandGreen)
        else Text(if (loggedIn) I18n.t(R.string.i18n_0208) else I18n.t(R.string.i18n_0435), color = tint, fontSize = 11.sp,
            modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(tint.copy(alpha = 0.10f)).padding(horizontal = 9.dp, vertical = 5.dp))
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = InkGray, modifier = Modifier.size(20.dp))
    }
    if (divider) SettingsDivider()
}

private val SettingsIconColors = listOf(
    Color(0xFF7C5CFC), Color(0xFFE86A8A), Color(0xFFF08A3C), Color(0xFFD4A017),
    Color(0xFFA55CF0), Color(0xFFD6577A), Color(0xFFC97A4B), Color(0xFF3FA7B8),
)

private fun settingsIconColor(title: String): Color {
    val idx = ((title.hashCode() % SettingsIconColors.size) + SettingsIconColors.size) % SettingsIconColors.size
    return SettingsIconColors[idx]
}

@Composable
private fun SettingsRow(title: String, icon: ImageVector, subtitle: String?, enabled: Boolean, danger: Boolean,
    onClick: () -> Unit, subtitleColor: Color = InkGray, iconTint: Color = Color.Unspecified,
    iconRes: Int? = null, coloredIconRes: Int? = null, trailing: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).heightIn(min = if (subtitle == null) 56.dp else 72.dp)
        .padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val accent = when {
            danger -> DangerFg
            iconTint != Color.Unspecified -> iconTint
            else -> settingsIconColor(title)
        }
        val iconColor = accent.copy(alpha = if (enabled) 1f else .4f)
        Box(
            Modifier.size(34.dp).clip(RoundedCornerShape(10.dp))
                .background(accent.copy(alpha = if (enabled) 0.15f else 0.07f)),
            contentAlignment = Alignment.Center,
        ) {
            when {
                // 官方彩色图标（豆包/抖音）：原样展示，不做单色 tint
                coloredIconRes != null -> Image(
                    painter = painterResource(coloredIconRes),
                    contentDescription = null,
                    modifier = Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)),
                )
                iconRes != null -> Icon(painterResource(iconRes), null, tint = iconColor, modifier = Modifier.size(20.dp))
                else -> Icon(icon, null, tint = iconColor, modifier = Modifier.size(20.dp))
            }
        }
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = if (danger) DangerFg else InkDark)
            if (!subtitle.isNullOrBlank()) Text(subtitle, fontSize = 12.sp, lineHeight = 17.sp, color = subtitleColor, modifier = Modifier.padding(top = 3.dp))
        }
        trailing()
    }
}

@Composable
internal fun SettingsDivider() { HorizontalDivider(Modifier.padding(start = 52.dp), thickness = .5.dp, color = Hairline) }

@Composable
internal fun SettingsValue(label: String, value: String, valueColor: Color = InkGray) {
    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, color = InkMid, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(value.ifBlank { I18n.t(R.string.i18n_0436) }, color = valueColor, fontSize = 13.sp, modifier = Modifier.weight(1.5f))
    }
}

@Composable
internal fun SettingsHint(text: String, error: Boolean = false) {
    Text(text, color = if (error) MaterialTheme.colorScheme.error else InkGray, fontSize = 12.sp, lineHeight = 18.sp,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp))
}

/** 「已保存账号」列表的一行展示数据（各服务账号页共用） */
internal data class AccountEntryRow(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val active: Boolean = false,
    val loggedIn: Boolean = true,
)

/**
 * 「已保存账号」切换区：当前账号标「当前」，其它账号可一键切换或移除。
 * 教务 / 电费 / 洗衣机 / 学习通 四个账号页共用同一套交互。
 */
@Composable
internal fun SavedAccountsSection(
    entries: List<AccountEntryRow>,
    busy: Boolean,
    title: String = I18n.t(R.string.i18n_0437),
    onSwitch: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    if (entries.isEmpty()) return
    SettingsSection(title) {
        entries.forEachIndexed { idx, e ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    if (e.active) Icons.Outlined.CheckCircle else Icons.Outlined.AccountCircle,
                    null,
                    tint = if (e.active) BrandGreen else InkGray,
                    modifier = Modifier.size(22.dp),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        e.title,
                        fontSize = 14.sp,
                        fontWeight = if (e.active) FontWeight.SemiBold else FontWeight.Normal,
                        color = InkDark,
                    )
                    val sub = listOfNotNull(
                        e.subtitle.takeIf { it.isNotBlank() },
                        if (e.active) I18n.t(R.string.i18n_0438) else null,
                    ).joinToString(" · ")
                    if (sub.isNotBlank()) {
                        Text(sub, fontSize = 11.sp, color = InkGray, modifier = Modifier.padding(top = 2.dp))
                    }
                }
                if (!e.active) {
                    LiquidTextButton(onClick = { if (!busy) onSwitch(e.id) }, enabled = !busy) {
                        Text(I18n.t(R.string.i18n_0439), fontSize = 12.sp, color = BrandGreen)
                    }
                }
                LiquidIconButton(onClick = { if (!busy) onRemove(e.id) }, enabled = !busy) {
                    Icon(Icons.Outlined.Delete, I18n.t(R.string.i18n_0440), tint = InkGray, modifier = Modifier.size(18.dp))
                }
            }
            if (idx < entries.lastIndex) SettingsDivider()
        }
    }
}

@Composable
internal fun StudentAvatar(name: String, large: Boolean = false) {
    Box(Modifier.size(if (large) 76.dp else 52.dp).clip(CircleShape).background(BrandGreen), contentAlignment = Alignment.Center) {
        Text(name.trim().take(1).ifBlank { I18n.t(R.string.i18n_0441) }, color = Color.White, fontSize = if (large) 30.sp else 22.sp, fontWeight = FontWeight.Bold)
    }
}
