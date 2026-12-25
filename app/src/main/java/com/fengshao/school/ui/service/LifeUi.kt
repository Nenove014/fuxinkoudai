package com.fengshao.school.ui.service

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import com.fengshao.school.i18n.Text
import com.fengshao.school.ui.glass.LiquidTextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fengshao.school.ui.theme.BrandGreen
import com.fengshao.school.ui.theme.BrandGreenSoft
import com.fengshao.school.ui.theme.CardWhite
import com.fengshao.school.ui.theme.InkDark
import com.fengshao.school.ui.theme.InkMid
import com.fengshao.school.ui.theme.IsDark
import com.fengshao.school.ui.glass.LocalLiquidBackdrop
import com.fengshao.school.ui.glass.liquidGlassPanel
import com.fengshao.school.ui.theme.SageBg
import com.fengshao.school.ui.theme.appBackground
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/** 电费 / 洗衣机 / 首次引导共用的生活服务页骨架 */
@Composable
internal fun LifePage(
    embedded: Boolean = false,
    scroll: Boolean = true,
    scrollState: ScrollState? = null,
    title: String? = null,
    subtitle: String? = null,
    actions: (@Composable () -> Unit)? = null,
    background: android.graphics.Bitmap? = null,
    backgroundLive: String? = null,
    backgroundFit: String = "crop",
    backgroundAlpha: Float = 0.85f,
    content: @Composable ColumnScope.() -> Unit,
) {
    val state = scrollState ?: rememberScrollState()
    if (title != null && !embedded && scroll) {
        com.fengshao.school.ui.components.CollapsibleLargeTitlePage(
            title = title,
            subtitle = subtitle,
            scrollState = state,
            actions = actions,
            horizontalPadding = 20.dp,
            contentSpacing = 18.dp,
            bottomPadding = 120.dp,
            background = background,
            backgroundLive = backgroundLive,
            backgroundFit = backgroundFit,
            backgroundAlpha = backgroundAlpha,
            content = content,
        )
        return
    }
    val glassBackdrop = rememberLayerBackdrop()
    Box(Modifier.fillMaxSize().imePadding()) {
        Box(
            Modifier
                .matchParentSize()
                .layerBackdrop(glassBackdrop)
                .background(appBackground())
        )
        CompositionLocalProvider(LocalLiquidBackdrop provides glassBackdrop) {
            Column(
                Modifier.fillMaxSize()
                    .then(if (embedded) Modifier else Modifier.statusBarsPadding())
                    .then(if (scroll) Modifier.verticalScroll(state) else Modifier)
                    .padding(horizontal = 20.dp)
                    .padding(top = if (embedded) 10.dp else 12.dp, bottom = 120.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp), content = content,
            )
        }
    }
}

@Composable
internal fun LifeCard(content: @Composable ColumnScope.() -> Unit) {
    val surfaceAlpha = com.fengshao.school.ui.components.LocalPageSurfaceAlpha.current
    Column(
        Modifier.fillMaxWidth()
            .liquidGlassPanel(
                shape = RoundedCornerShape(24.dp),
                tintAlpha = surfaceAlpha.coerceIn(0.55f, 1f),
            )
            .padding(20.dp),
        content = content,
    )
}

/** 首次引导 / 服务页用的品牌主题 */
@Composable
internal fun LifeTheme(content: @Composable () -> Unit) {
    val ink = if (IsDark) Color(0xFFA8CFFF) else BrandGreen
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme.copy(
            primary = BrandGreen, onPrimary = if (IsDark) Color(0xFF1C1C20) else Color.White,
            primaryContainer = BrandGreenSoft, onPrimaryContainer = ink,
            surface = CardWhite, onSurface = InkDark, onSurfaceVariant = InkMid,
            background = SageBg, onBackground = InkDark,
        ),
        content = content,
    )
}

@Composable
internal fun ServiceMessage(
    message: String?,
    error: Boolean,
    retry: Boolean = false,
    busy: Boolean = false,
    onRetry: () -> Unit = {},
) {
    if (message != null) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                .background(if (error) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                message,
                color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onPrimaryContainer,
                fontSize = 14.sp,
                modifier = Modifier.weight(1f),
            )
            if (retry) LiquidTextButton(onClick = onRetry, enabled = !busy) { Text("重试", fontSize = 12.sp) }
        }
    }
}
