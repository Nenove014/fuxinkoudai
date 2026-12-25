package com.fengshao.school.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fengshao.school.i18n.Text
import com.fengshao.school.ui.glass.LocalLiquidBackdrop
import com.fengshao.school.ui.theme.Hairline
import com.fengshao.school.ui.theme.InkDark
import com.fengshao.school.ui.theme.InkMid
import com.fengshao.school.ui.theme.IsDark
import com.fengshao.school.ui.theme.appBackground
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow

/** 大标题收起阈值：滚动距离（px）走完这段，标题完全收进顶部导航栏 */
private val CollapseDistance = 56.dp
private val BarHeight = 56.dp
private const val LargeTitleSp = 34f
private const val InlineTitleSp = 20f
/** 展开态标题行（40dp 高）的垂直中心（相对状态栏下沿） */
private val TitleCenterExpanded = 40.dp
/** 收起态标题在 56dp 导航栏里的垂直中心 */
private val TitleCenterCollapsed = 28.dp

/**
 * 可折叠大标题页面骨架（iOS Large Title 风格）：
 * - 大标题字号 34sp → 20sp、位置从内容顶部连续滑入顶部 56dp 导航栏；
 * - 导航栏背景随滚动距离从全透明连续过渡到毛玻璃（backdrop blur + 半透明底 + 细线）；
 * - 副标题随滚动淡出上移，右侧操作入口同步上移收进导航栏。
 * 滚动状态只在 graphicsLayer / offset lambda 中读取，避免逐帧重组内容。
 */
@Composable
fun CollapsibleLargeTitlePage(
    title: String,
    subtitle: String? = null,
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
    actions: (@Composable () -> Unit)? = null,
    horizontalPadding: Dp = 20.dp,
    contentSpacing: Dp = 18.dp,
    bottomPadding: Dp = 120.dp,
    background: android.graphics.Bitmap? = null,
    backgroundLive: String? = null,
    backgroundFit: String = "crop",
    backgroundAlpha: Float = 0.85f,
    content: @Composable ColumnScope.() -> Unit,
) {
    val pageActive = com.fengshao.school.ui.navigation.LocalPageActive.current
    val density = LocalDensity.current
    val backdrop = rememberLayerBackdrop()
    val glassBackdrop = rememberLayerBackdrop()
    val statusBarDp = with(density) { WindowInsets.statusBars.getTop(density).toDp() }
    val collapsePx = with(density) { CollapseDistance.toPx() }
    // 展开态头部占位：大标题区 + 与首个内容块的间距（保持与旧版视觉节奏一致）
    val headerSpace = if (subtitle != null) 100.dp else 76.dp
    // 操作按钮（约 34dp 高）在展开态与收起态的中心位置
    val actionTopExpanded = 23.dp
    val actionTopCollapsed = 11.dp

    Box(modifier.fillMaxSize().imePadding()) {
        // 页面背景（纯色 + 自定义背景图）注册为玻璃折射源，供卡片做真实 blur/lens/vibrancy 折射
        Box(
            Modifier
                .matchParentSize()
                .layerBackdrop(glassBackdrop)
                .background(appBackground())
        ) {
            PageBackgroundLayer(
                bitmap = background,
                fit = backgroundFit,
                alpha = backgroundAlpha,
                modifier = Modifier.matchParentSize(),
                livePath = backgroundLive,
                active = pageActive,
            )
        }
        // 滚动内容注册为毛玻璃的模糊源
        Column(
            Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
                .verticalScroll(scrollState)
        ) {
            Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
            Spacer(Modifier.height(headerSpace))
            androidx.compose.runtime.CompositionLocalProvider(
                LocalPageSurfaceAlpha provides if (background != null || backgroundLive != null) 0.78f else 1f,
                LocalLiquidBackdrop provides glassBackdrop,
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = horizontalPadding),
                    verticalArrangement = Arrangement.spacedBy(contentSpacing),
                    content = content,
                )
            }
            Spacer(Modifier.height(bottomPadding))
        }

        // ① 顶部导航栏背景：透明 → 毛玻璃（模糊滚动到下面的内容）
        Box(
            Modifier
                .fillMaxWidth()
                .height(statusBarDp + BarHeight)
                .graphicsLayer {
                    val p = ((scrollState.value - 4f) / (collapsePx - 4f)).coerceIn(0f, 1f)
                    alpha = p
                }
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { RectangleShape },
                    effects = {
                        vibrancy()
                        blur(26.dp.toPx())
                    },
                    highlight = { Highlight.Default.copy(alpha = 0f) },
                    shadow = { Shadow(alpha = 0f) },
                    innerShadow = { InnerShadow(radius = 0.dp, alpha = 0f) },
                    onDrawSurface = {
                        drawRect(
                            if (IsDark) Color(0xFF17171B).copy(alpha = 0.72f)
                            else Color.White.copy(alpha = 0.74f)
                        )
                    },
                )
        )

        // ② 标题层：字号与位置连续跟随滚动距离变化
        // 英文/泰文标题更长：按长度缩小展开态大标题，并与右侧操作入口同行排布、用 weight 让出宽度，
        // 避免 "Washing machine" 这类长标题压到右侧按钮上，也避免按钮文字被挤成竖排。
        val largeTitleSp = when {
            title.length <= 9 -> LargeTitleSp
            title.length <= 15 -> 27f
            else -> 22f
        }
        Box(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(BarHeight)
        ) {
            Row(
                Modifier.fillMaxWidth().height(BarHeight),
                verticalAlignment = Alignment.Top,
            ) {
                // 标题（大字号 → 20sp；中心 40dp → 28dp；左对齐缩放，不遮挡内容点击）
                Box(
                    Modifier
                        .weight(1f)
                        .padding(start = horizontalPadding, end = 10.dp)
                        .offset(y = TitleCenterExpanded - 20.dp)
                        .height(40.dp)
                        .graphicsLayer {
                            val p = (scrollState.value / collapsePx).coerceIn(0f, 1f)
                            val scale = 1f - (1f - InlineTitleSp / largeTitleSp) * p
                            scaleX = scale
                            scaleY = scale
                            transformOrigin = TransformOrigin(0f, 0.5f)
                            translationY = ((TitleCenterCollapsed - TitleCenterExpanded) * p).toPx()
                        },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        title,
                        fontSize = largeTitleSp.sp,
                        lineHeight = (largeTitleSp * 1.18f).sp,
                        letterSpacing = 0.3.sp,
                        fontWeight = FontWeight.Bold,
                        color = InkDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false,
                        translate = false,
                    )
                }

                // 右侧操作入口：同步上移收进导航栏；不参与标题压缩，保持单行
                if (actions != null) {
                    Box(
                        Modifier
                            .offset(y = actionTopExpanded)
                            .padding(end = horizontalPadding)
                            .graphicsLayer {
                                val p = (scrollState.value / collapsePx).coerceIn(0f, 1f)
                                translationY = ((actionTopCollapsed - actionTopExpanded) * p).toPx()
                            }
                    ) {
                        CompositionLocalProvider(LocalLiquidBackdrop provides glassBackdrop) {
                            actions()
                        }
                    }
                }
            }

            // 副标题：随滚动快速淡出并上移
            if (subtitle != null) {
                Text(
                    subtitle,
                    modifier = Modifier
                        .offset(x = horizontalPadding, y = 64.dp)
                        .padding(end = horizontalPadding)
                        .graphicsLayer {
                            val p = (scrollState.value / collapsePx).coerceIn(0f, 1f)
                            alpha = (1f - p * 1.8f).coerceIn(0f, 1f)
                            translationY = (-p * 10.dp.toPx())
                        },
                    fontSize = 14.sp,
                    color = InkMid,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // ③ 导航栏底缘细线：随毛玻璃一起淡入
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = statusBarDp + BarHeight)
                .height(0.5.dp)
                .graphicsLayer {
                    val p = ((scrollState.value - 4f) / (collapsePx - 4f)).coerceIn(0f, 1f)
                    alpha = p
                }
                .background(Hairline)
        )
    }
}
