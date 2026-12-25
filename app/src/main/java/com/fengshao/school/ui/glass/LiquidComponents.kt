package com.fengshao.school.ui.glass

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fengshao.school.ui.theme.GlassSurfaceColor
import com.fengshao.school.ui.theme.IsDark
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow

/** 当前页面注册的玻璃折射源（背景层 / 滚动底图）；无则为 null，自动退回轻量玻璃材质。 */
val LocalLiquidBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/** 液态按钮轮廓：完整椭圆胶囊，四角弧度连续对称，不再出现“聊天气泡尖角”。 */
private val DropletShape = RoundedCornerShape(percent = 50)

private fun liquidRimBrush(dark: Boolean): Brush = Brush.linearGradient(
    listOf(
        Color.White.copy(alpha = if (dark) 0.34f else 0.88f),
        Color.White.copy(alpha = if (dark) 0.08f else 0.22f),
        Color.White.copy(alpha = if (dark) 0.20f else 0.58f),
    )
)

/**
 * 液态水滴按钮：统一替代 Material3 Button。
 * 保留调用方原有的尺寸/颜色/内边距参数，外观统一为水滴轮廓 + 玻璃高光 + 弹簧按压。
 */
@Composable
fun LiquidButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.shape,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    elevation: androidx.compose.material3.ButtonElevation? = null,
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) {
    LiquidButtonSurface(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        colors = colors,
        contentPadding = contentPadding,
        interactionSource = interactionSource,
        content = content,
    )
}

/** 文本按钮的液态水滴版本：透明玻璃水滴 + 水润描边。 */
@Composable
fun LiquidTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.shape,
    colors: ButtonColors = ButtonDefaults.textButtonColors(),
    elevation: androidx.compose.material3.ButtonElevation? = null,
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.TextButtonContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) {
    LiquidButtonSurface(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        colors = colors,
        contentPadding = contentPadding,
        interactionSource = interactionSource,
        content = content,
    )
}

/** 描边按钮的液态水滴版本。 */
@Composable
fun LiquidOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.shape,
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    elevation: androidx.compose.material3.ButtonElevation? = null,
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) {
    LiquidButtonSurface(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        colors = colors,
        contentPadding = contentPadding,
        interactionSource = interactionSource,
        content = content,
    )
}

@Composable
private fun LiquidButtonSurface(
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    colors: ButtonColors,
    contentPadding: PaddingValues,
    interactionSource: MutableInteractionSource?,
    content: @Composable RowScope.() -> Unit,
) {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 300f),
        label = "liquidButtonScale",
    )
    val dark = IsDark
    val backdrop = LocalLiquidBackdrop.current
    val container = if (enabled) colors.containerColor else colors.disabledContainerColor
    val contentColor = if (enabled) colors.contentColor else colors.disabledContentColor
    val transparent = container.alpha < 0.02f
    val density = LocalDensity.current
    val surfaceFill = when {
        transparent -> if (dark) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.30f)
        else -> container.copy(alpha = (container.alpha * 0.86f).coerceAtLeast(0.68f))
    }
    val topColor = if (transparent) {
        if (dark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.48f)
    } else container.copy(alpha = container.alpha * 0.95f)
    val bottomColor = if (transparent) {
        if (dark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.24f)
    } else container.copy(alpha = (container.alpha * 0.82f).coerceAtLeast(0.55f))
    val shapeModifier = if (backdrop != null) {
        val blurPx = with(density) { 10.dp.toPx() }
        val lensPx = with(density) { 14.dp.toPx() }
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { DropletShape },
            effects = {
                vibrancy()
                blur(blurPx)
                lens(lensPx, lensPx, chromaticAberration = true)
            },
            highlight = {
                Highlight.Default.copy(
                    alpha = if (!enabled) 0.15f else if (dark) 0.32f else 0.88f
                )
            },
            shadow = { Shadow(alpha = 0f) },
            onDrawSurface = {
                drawRect(surfaceFill)
                drawRect(
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = if (dark) 0.16f else 0.34f),
                            Color.Transparent,
                        )
                    )
                )
            },
        )
    } else {
        Modifier
            .clip(DropletShape)
            .drawBehind {
                drawRect(Brush.verticalGradient(listOf(topColor, bottomColor)))
                drawRect(
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = if (dark) 0.16f else 0.36f),
                            Color.Transparent,
                        ),
                        0f,
                        size.height * 0.42f,
                    )
                )
            }
            .border(1.dp, liquidRimBrush(dark), DropletShape)
    }
    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.82f
            }
            .then(shapeModifier)
            .clickable(
                interactionSource = source,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(contentPadding),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            content()
        }
    }
}

/** 图标按钮的液态水滴版本：圆形水珠 + 高光描边。 */
@Composable
fun LiquidIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.iconButtonColors(),
    interactionSource: MutableInteractionSource? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 300f),
        label = "liquidIconButtonScale",
    )
    val dark = IsDark
    val backdrop = LocalLiquidBackdrop.current
    val container = if (enabled) colors.containerColor else colors.disabledContainerColor
    val contentColor = if (enabled) colors.contentColor else colors.disabledContentColor
    val transparent = container.alpha < 0.02f
    val density = LocalDensity.current
    val surfaceFill = if (transparent) {
        if (dark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.28f)
    } else container.copy(alpha = (container.alpha * 0.86f).coerceAtLeast(0.62f))
    val topColor = if (transparent) {
        if (dark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.44f)
    } else container.copy(alpha = container.alpha * 0.94f)
    val bottomColor = if (transparent) {
        if (dark) Color.White.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.22f)
    } else container.copy(alpha = (container.alpha * 0.78f).coerceAtLeast(0.5f))
    val shapeModifier = if (backdrop != null) {
        val blurPx = with(density) { 10.dp.toPx() }
        val lensPx = with(density) { 14.dp.toPx() }
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { CircleShape },
            effects = {
                vibrancy()
                blur(blurPx)
                lens(lensPx, lensPx, chromaticAberration = true)
            },
            highlight = {
                Highlight.Default.copy(
                    alpha = if (!enabled) 0.15f else if (dark) 0.32f else 0.86f
                )
            },
            shadow = { Shadow(alpha = 0f) },
            onDrawSurface = {
                drawRect(surfaceFill)
                drawRect(
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = if (dark) 0.16f else 0.32f),
                            Color.Transparent,
                        )
                    )
                )
            },
        )
    } else {
        Modifier
            .clip(CircleShape)
            .drawBehind {
                drawRect(Brush.verticalGradient(listOf(topColor, bottomColor)))
            }
            .border(1.dp, liquidRimBrush(dark), CircleShape)
    }
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 40.dp, minHeight = 40.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.82f
            }
            .then(shapeModifier)
            .clickable(
                interactionSource = source,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            content()
        }
    }
}

/**
 * 液态玻璃面板：半透明折射底 + 顶部高光 + 底部冷反射 + 细白边。
 * 用于课表卡片、电费/洗衣机卡片、设置分组等大面积容器。
 */
@Composable
fun Modifier.liquidGlassPanel(
    shape: Shape = RoundedCornerShape(24.dp),
    tint: Color = GlassSurfaceColor,
    tintAlpha: Float = 1f,
    shadowElevation: Dp = 8.dp,
): Modifier {
    val dark = IsDark
    val alpha = tintAlpha.coerceIn(0.15f, 1f)
    // 页面有自定义背景图时（LocalPageSurfaceAlpha=0.78），面板不做磨砂模糊，只保留边缘折射与高光，
    // 避免整块卡片把背景图糊成白雾
    val hasCustomBg = tintAlpha < 0.85f
    val backdrop = LocalLiquidBackdrop.current
    if (backdrop != null) {
        val blurPx = with(LocalDensity.current) { (if (hasCustomBg) 0f else 18f).dp.toPx() }
        val lensPx = with(LocalDensity.current) { 16.dp.toPx() }
        val surfaceAlpha = if (hasCustomBg) {
            // 深色自定义背景下卡片需要更实的深色底，避免浅色背景图穿透导致文字发白看不清
            if (dark) 0.40f else 0.06f
        } else {
            if (dark) 0.30f * alpha else 0.22f * alpha
        }
        return this
            .drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    vibrancy()
                    if (blurPx > 0f) blur(blurPx)
                    lens(lensPx, lensPx, chromaticAberration = true)
                },
                highlight = { Highlight.Default.copy(alpha = if (dark) 0.24f else 0.82f) },
                shadow = { Shadow(alpha = 0f) },
                onDrawSurface = {
                    drawRect(
                        if (dark) Color(0xFF17171B).copy(alpha = surfaceAlpha)
                        else Color.White.copy(alpha = surfaceAlpha)
                    )
                    drawRect(
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = (if (dark) 0.08f else if (hasCustomBg) 0.10f else 0.22f) * alpha),
                                Color.Transparent,
                            )
                        )
                    )
                },
            )
            .border(1.dp, liquidRimBrush(dark), shape)
    }
    val top = tint.copy(alpha = (tint.alpha * 0.94f * alpha).coerceIn(0f, 1f))
    val bottom = tint.copy(alpha = (tint.alpha * 0.78f * alpha).coerceIn(0f, 1f))
    return this
        .clip(shape)
        .background(Brush.verticalGradient(listOf(top, bottom)))
        .border(1.dp, liquidRimBrush(dark), shape)
}

/**
 * 纯白液态玻璃卡片：抽屉内各页顶部介绍卡统一用这个。
 * 页面注册了折射源时走真实 backdrop（高白度玻璃表面 + 高光/折射），
 * 否则用白色玻璃渐变 + 顶部受光高光 + 高光描边回退，亮色下呈纯白玻璃质感。
 */
@Composable
fun Modifier.whiteGlassCard(shape: Shape = RoundedCornerShape(28.dp)): Modifier {
    val dark = IsDark
    val backdrop = LocalLiquidBackdrop.current
    if (backdrop != null) {
        val density = LocalDensity.current
        val blurPx = with(density) { 14.dp.toPx() }
        val lensPx = with(density) { 16.dp.toPx() }
        return this
            .drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    vibrancy()
                    blur(blurPx)
                    lens(lensPx, lensPx, chromaticAberration = true)
                },
                highlight = { Highlight.Default.copy(alpha = if (dark) 0.28f else 0.92f) },
                shadow = { Shadow(alpha = 0f) },
                onDrawSurface = {
                    drawRect(
                        if (dark) Color(0xFF1E1E26).copy(alpha = 0.84f)
                        else Color.White.copy(alpha = 0.90f)
                    )
                    drawRect(
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = if (dark) 0.10f else 0.46f),
                                Color.Transparent,
                            )
                        )
                    )
                },
            )
            .border(1.dp, liquidRimBrush(dark), shape)
    }
    val top = if (dark) Color(0xFF262630).copy(alpha = 0.94f) else Color.White.copy(alpha = 0.98f)
    val bottom = if (dark) Color(0xFF1D1D24).copy(alpha = 0.92f) else Color.White.copy(alpha = 0.88f)
    return this
        .clip(shape)
        .background(Brush.verticalGradient(listOf(top, bottom)))
        .drawBehind {
            // 顶部受光高光：模拟液态玻璃表面的柔和反射
            drawRect(
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = if (dark) 0.10f else 0.60f),
                        Color.Transparent,
                    ),
                    0f,
                    size.height * 0.45f,
                )
            )
        }
        .border(1.dp, liquidRimBrush(dark), shape)
}
