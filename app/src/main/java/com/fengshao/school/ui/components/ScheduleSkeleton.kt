package com.fengshao.school.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.fengshao.school.ui.theme.IsDark
import com.fengshao.school.ui.theme.appBackground

/**
 * 启动加载骨架屏：按课表首页真实布局摆出灰色占位块（头像/名称/周次/十二节课表网格与课程块），
 * 再叠一道高光从左往右匀速扫过并循环（BlendMode.SrcATop 只作用于占位块）。
 */
@Composable
fun ScheduleSkeletonLoader() {
    val block = if (IsDark) Color(0xFF2C2E35) else Color(0xFFE6E9EF)
    val inner = if (IsDark) Color(0xFF3A3D46) else Color(0xFFF3F5F8)
    val cardBg = if (IsDark) Color(0xFF1B1B20) else Color.White
    val transition = rememberInfiniteTransition(label = "skeletonShimmer")
    val shimmer by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing)),
        label = "skeletonShimmerProgress",
    )

    Box(Modifier.fillMaxSize().background(appBackground())) {
        Box(
            Modifier
                .fillMaxSize()
                .drawWithContent {
                    drawContent()
                    val w = size.width
                    val bandW = w * 0.55f
                    val x = -bandW + (w + bandW) * shimmer
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = if (IsDark) 0.16f else 0.72f),
                                Color.Transparent,
                            ),
                            startX = x,
                            endX = x + bandW,
                        ),
                        blendMode = BlendMode.SrcAtop,
                    )
                }
        ) {
            Column(
                Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp)
            ) {
                Spacer(Modifier.height(2.dp))
                // 顶栏：头像 + 名称 + 文案 + 右侧菜单按钮
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(block))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Box(Modifier.width(104.dp).height(18.dp).clip(RoundedCornerShape(6.dp)).background(block))
                        Spacer(Modifier.height(6.dp))
                        Box(Modifier.width(150.dp).height(11.dp).clip(RoundedCornerShape(5.dp)).background(block))
                    }
                    Box(Modifier.size(44.dp).clip(CircleShape).background(block))
                }
                Spacer(Modifier.height(8.dp))
                // 周次行
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(76.dp).height(15.dp).clip(RoundedCornerShape(5.dp)).background(block))
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.width(112.dp).height(10.dp).clip(RoundedCornerShape(5.dp)).background(block))
                }
                // 课表卡片骨架
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(bottom = 18.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(cardBg)
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        val left = 58.dp.toPx()
                        val header = 46.dp.toPx()
                        val rows = 12
                        val cols = 7
                        val rowH = (size.height - header) / rows
                        val colW = (size.width - left) / cols
                        val r6 = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                        val r3 = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                        // 表头：月份 + 7 天
                        drawRoundRect(block, Offset(14.dp.toPx(), 10.dp.toPx()), Size(30.dp.toPx(), 26.dp.toPx()), r6)
                        for (c in 0 until cols) {
                            val cx = left + c * colW + colW / 2f
                            drawRoundRect(block, Offset(cx - 8.dp.toPx(), 9.dp.toPx()), Size(16.dp.toPx(), 9.dp.toPx()), r3)
                            drawRoundRect(block.copy(alpha = 0.62f), Offset(cx - 6.dp.toPx(), 22.dp.toPx()), Size(12.dp.toPx(), 7.dp.toPx()), r3)
                            drawCircle(block.copy(alpha = 0.5f), 1.6.dp.toPx(), Offset(cx, 36.dp.toPx()))
                        }
                        // 网格线
                        val lineColor = if (IsDark) Color.White.copy(alpha = 0.08f) else Color(0xFFF2F3F6)
                        for (r in 0..rows) {
                            val y = header + r * rowH
                            drawLine(lineColor, Offset(left, y), Offset(size.width, y), 1.dp.toPx())
                        }
                        for (c in 0..cols) {
                            val x = left + c * colW
                            drawLine(lineColor, Offset(x, header), Offset(x, size.height), 1.dp.toPx())
                        }
                        // 左侧节次与时间占位
                        for (r in 0 until rows) {
                            val y = header + r * rowH + rowH * 0.22f
                            drawRoundRect(block, Offset(22.dp.toPx(), y), Size(14.dp.toPx(), 11.dp.toPx()), r3)
                            drawRoundRect(block.copy(alpha = 0.6f), Offset(18.dp.toPx(), y + 15.dp.toPx()), Size(22.dp.toPx(), 6.dp.toPx()), r3)
                            drawRoundRect(block.copy(alpha = 0.42f), Offset(18.dp.toPx(), y + 24.dp.toPx()), Size(22.dp.toPx(), 6.dp.toPx()), r3)
                        }
                        // 课程占位块（按真实课表的两节连堂排布）
                        val sample = listOf(
                            Triple(0, 0, 2), Triple(0, 2, 2), Triple(1, 2, 2), Triple(1, 6, 2), Triple(1, 8, 2),
                            Triple(3, 0, 2), Triple(3, 2, 2), Triple(3, 6, 2), Triple(4, 2, 2), Triple(4, 6, 2),
                            Triple(4, 10, 2),
                        )
                        val cardRadius = CornerRadius(9.dp.toPx(), 9.dp.toPx())
                        sample.forEachIndexed { idx, (day, start, span) ->
                            val x = left + day * colW + 2.5.dp.toPx()
                            val y = header + start * rowH + 3.dp.toPx()
                            val w = colW - 5.dp.toPx()
                            val h = span * rowH - 6.dp.toPx()
                            drawRoundRect(
                                block.copy(alpha = if (idx % 3 == 0) 0.95f else 0.8f),
                                Offset(x, y), Size(w, h), cardRadius,
                            )
                            // 课程名/老师/教室的占位条
                            drawRoundRect(inner, Offset(x + w * 0.16f, y + 7.dp.toPx()), Size(w * 0.68f, 8.dp.toPx()), r3)
                            drawRoundRect(inner, Offset(x + w * 0.3f, y + 19.dp.toPx()), Size(w * 0.4f, 7.dp.toPx()), r3)
                            drawRoundRect(inner, Offset(x + w * 0.26f, y + h - 21.dp.toPx()), Size(w * 0.48f, 7.dp.toPx()), r3)
                            drawRoundRect(inner, Offset(x + w * 0.2f, y + h - 11.dp.toPx()), Size(w * 0.6f, 6.dp.toPx()), r3)
                        }
                    }
                }
            }
        }
    }
}
