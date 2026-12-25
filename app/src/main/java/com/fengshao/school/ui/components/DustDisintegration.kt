package com.fengshao.school.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.pow
import kotlin.random.Random

private const val DUST_STAGGER_MS = 400f
private const val DUST_MIN_FLIGHT_MS = 600f
private const val DUST_MAX_FLIGHT_MS = 900f
private const val DUST_TOTAL_MS = DUST_STAGGER_MS + DUST_MAX_FLIGHT_MS
private const val DUST_EASE_POWER = 2.1f

private data class DustParticle(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val color: Color,
    val delayMs: Float,
    val flightMs: Float,
    val dx: Float,
    val dy: Float,
)

/**
 * 灰飞消散（Dust disintegration）容器。
 *
 * [disintegrating] 变为 true 时先把当前内容录成位图，再按 5dp 网格（设计稿 5px）
 * 取样成扁椭圆沙粒，从左往右错峰 0.4s 脱离，每粒飞行 0.6~0.9s 向右上飘散，
 * 过半后淡出，缓动为 `1 - (1 - p)^2.1`，随机数使用固定种子。
 * 动画播完后回调 [onFinished]，由调用方在回调里真正提交状态变更。
 */
@Composable
fun DustDisintegrationBox(
    disintegrating: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    seed: Int = 20261222,
    fallbackColors: List<Color> = emptyList(),
    /** 取样网格：默认 5dp；批量多张卡同时消散时由调用方调大，降低总沙粒数防掉帧 */
    cellDp: Dp = 5.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current
    val cellPx = with(density) { cellDp.toPx() }.coerceAtLeast(5f)
    val layer = rememberGraphicsLayer()
    val progress = remember { Animatable(0f) }
    var sizePx by remember { mutableStateOf(IntSize.Zero) }
    var particles by remember { mutableStateOf<List<DustParticle>>(emptyList()) }
    // 动画结束后保持透明：批量删除要等所有卡片都跑完再统一落库，先跑完的不能重新露出来
    var finished by remember { mutableStateOf(false) }
    val latestFinished by rememberUpdatedState(onFinished)
    val latestFallback by rememberUpdatedState(fallbackColors)

    LaunchedEffect(disintegrating) {
        if (!disintegrating) {
            finished = false
            return@LaunchedEffect
        }
        finished = false
        if (sizePx.width <= 0 || sizePx.height <= 0) {
            latestFinished()
            return@LaunchedEffect
        }
        // 等两帧：第一帧把当前内容录进 GraphicsLayer，第二帧再取快照
        withFrameNanos { }
        withFrameNanos { }
        val snapshot = runCatching { layer.toImageBitmap() }.getOrNull()
        // HARDWARE 位图不能 getPixel，先复制成软件 ARGB_8888 再取样
        val androidBitmap = snapshot?.let { bmp ->
            runCatching {
                val raw = bmp.asAndroidBitmap()
                if (raw.config == Bitmap.Config.HARDWARE) {
                    raw.copy(Bitmap.Config.ARGB_8888, false)
                } else raw
            }.getOrNull()
        }
        particles = runCatching {
            buildParticles(
                bitmap = androidBitmap,
                width = sizePx.width.toFloat(),
                height = sizePx.height.toFloat(),
                cell = cellPx,
                seed = seed,
                fallbackColors = latestFallback,
            )
        }.getOrDefault(emptyList())
        progress.snapTo(0f)
        progress.animateTo(1f, tween(durationMillis = DUST_TOTAL_MS.toInt(), easing = LinearEasing))
        particles = emptyList()
        finished = true
        latestFinished()
    }

    Box(
        modifier
            .onGloballyPositioned { sizePx = it.size }
            .drawWithContent {
                if (disintegrating && finished) return@drawWithContent
                if (!disintegrating || particles.isEmpty()) {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                    return@drawWithContent
                }
                val elapsed = progress.value * DUST_TOTAL_MS
                for (p in particles) {
                    val raw = (elapsed - p.delayMs) / p.flightMs
                    if (raw >= 1f) continue
                    val local = raw.coerceAtLeast(0f)
                    val eased = 1f - (1f - local).pow(DUST_EASE_POWER)
                    val fade = if (local <= 0.5f) 1f else ((1f - local) / 0.5f).coerceIn(0f, 1f)
                    if (fade <= 0.01f) continue
                    val cx = p.x + p.dx * eased
                    val cy = p.y - p.dy * eased
                    drawOval(
                        color = p.color.copy(alpha = p.color.alpha * fade),
                        topLeft = Offset(cx - p.width / 2f, cy - p.height / 2f),
                        size = Size(p.width, p.height),
                    )
                }
            },
        content = content,
    )
}

private fun buildParticles(
    bitmap: Bitmap?,
    width: Float,
    height: Float,
    cell: Float,
    seed: Int,
    fallbackColors: List<Color>,
): List<DustParticle> {
    val rnd = Random(seed)
    // 单张卡沙粒总数封顶，超高卡片自动放粗网格，避免逐帧画上万个椭圆
    val maxParticles = 1400
    var effCell = cell
    while (ceil(width / effCell).toInt() * ceil(height / effCell).toInt() > maxParticles) {
        effCell *= 1.15f
    }
    val cols = ceil(width / effCell).toInt().coerceAtLeast(1)
    val rows = ceil(height / effCell).toInt().coerceAtLeast(1)
    val palette = fallbackColors.ifEmpty {
        listOf(Color(0xFFFFFFFF), Color(0xFFF1F5F9), Color(0xFFCBD5E1), Color(0xFF94A3B8))
    }
    val scaleX = if (bitmap != null && bitmap.width > 0) bitmap.width / width else 1f
    val scaleY = if (bitmap != null && bitmap.height > 0) bitmap.height / height else 1f
    val out = ArrayList<DustParticle>(cols * rows)
    for (row in 0 until rows) {
        for (col in 0 until cols) {
            val cx = (col + 0.5f) * effCell
            val cy = (row + 0.5f) * effCell
            if (cx > width + 1f || cy > height + 1f) continue
            val color = if (bitmap != null) {
                val px = (cx * scaleX).toInt().coerceIn(0, bitmap.width - 1)
                val py = (cy * scaleY).toInt().coerceIn(0, bitmap.height - 1)
                val argb = bitmap.getPixel(px, py)
                val alpha = (argb ushr 24) and 0xFF
                if (alpha < 12) continue
                Color(argb)
            } else {
                palette[rnd.nextInt(palette.size)]
            }
            val xFrac = (cx / width).coerceIn(0f, 1f)
            out += DustParticle(
                x = cx,
                y = cy,
                width = effCell * (1.15f + rnd.nextFloat() * 0.45f),
                height = effCell * (0.62f + rnd.nextFloat() * 0.28f),
                color = color,
                delayMs = xFrac * DUST_STAGGER_MS,
                flightMs = DUST_MIN_FLIGHT_MS + rnd.nextFloat() * (DUST_MAX_FLIGHT_MS - DUST_MIN_FLIGHT_MS),
                dx = width * (0.08f + rnd.nextFloat() * 0.20f) + effCell * 1.5f,
                dy = height * (0.35f + rnd.nextFloat() * 0.55f) + effCell * (1.5f + rnd.nextFloat() * 2.5f),
            )
        }
    }
    return out
}
