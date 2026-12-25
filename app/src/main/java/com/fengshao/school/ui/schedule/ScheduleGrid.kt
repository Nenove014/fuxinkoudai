package com.fengshao.school.ui.schedule
import com.fengshao.school.i18n.I18n
import com.fengshao.school.R

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import com.fengshao.school.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fengshao.school.data.model.CourseBlock
import com.fengshao.school.data.model.PeriodTime
import com.fengshao.school.ui.theme.BrandGreen
import com.fengshao.school.ui.theme.CoursePalette
import com.fengshao.school.ui.theme.IsDark
import com.fengshao.school.ui.theme.InkDark
import com.fengshao.school.ui.theme.InkGray
import com.fengshao.school.ui.theme.InkMid
import com.fengshao.school.ui.theme.paletteFor
import java.time.LocalDate

private val DAY_CHARS: List<String>
    get() = listOf(I18n.t(R.string.i18n_0342), I18n.t(R.string.i18n_0343), I18n.t(R.string.i18n_0344), I18n.t(R.string.i18n_0345), I18n.t(R.string.i18n_0346), I18n.t(R.string.i18n_0347), I18n.t(R.string.i18n_0348))
private val MONTH_EN = listOf(
    "JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC"
)

private val RowHeight = 64.dp

/** 供排课面板把课表滚到当前草稿时段用（网格行高 + 表头高度） */
internal val ScheduleRowHeight = RowHeight
private val LeftColumnWidth = 58.dp
/** 横轴（表头）行高：配合表头文字的显式 lineHeight 收紧，由原 60dp 降到 46dp */
private val HeaderHeight = 46.dp
internal val ScheduleHeaderHeight = HeaderHeight

/** 今日强调（示例图的暖红） */
private val TodayAccent: Color
    get() = if (IsDark) Color(0xFFF08A8A) else Color(0xFFD95F5F)

/** 白色网格底 + 浅灰网格线 */
private val GridBg: Color
    get() = if (IsDark) Color(0xFF1B1B20) else Color.White
private val GridLine: Color
    get() = if (IsDark) Color.White.copy(alpha = 0.08f) else Color(0xFFF1F1F3)

/**
 * 二维网格（对照参考图）：
 * - 交叉角：月份（数字 + 英文缩写），强调色
 * - 横轴：单字星期 + 日期 + 圆点；周六/周日使用强调色；今日为“今” + 暖红点
 * - 纵轴：无底色，大节次号 + 紧凑起止时间
 * - 白色网格底 + 浅灰网格线；课程为马卡龙色块，教师/教室沉底浅色遮罩内居中
 *
 * [pinnedHeader] = true 时表头（星期栏）固定不滚，只有网格主体滚动——用户要求的
 * 「往下滑看课时 11Nov 那一行星期表头始终可见」。
 */
@Composable
fun ScheduleGrid(
    weekCourses: List<CourseBlock>,
    weekStart: LocalDate,
    today: LocalDate?,
    periodTimes: List<PeriodTime>,
    paletteMap: Map<String, CoursePalette> = emptyMap(),
    showWeekend: Boolean = true,
    draft: GridDraft? = null,
    onCourseClick: (CourseBlock) -> Unit,
    modifier: Modifier = Modifier,
    pinnedHeader: Boolean = false,
    scrollState: ScrollState? = null,
    bottomSpacer: Dp = 0.dp,
    /** 每节课行高：默认 64dp；首页会按可视高度自适应压缩，保证一屏看完整张课表 */
    rowHeight: Dp = RowHeight,
    /** 课程卡版式：a 清新马卡龙 / c 玻璃描边 / d 撞色顶栏 / e 手账便签（默认） */
    cardStyle: String = "e",
    /** 自定义背景页：整张课表卡片统一透明度（外层容器提供唯一底，内部全部透明/同 alpha） */
    cardTranslucent: Boolean = false,
    cardAlpha: Float = 1f,
) {
    // 只由设置决定：勾选“显示周六 / 周日”就恒显示 7 列（即使当周末没课），
    // 避免列数随周次忽宽忽窄、也避免开关看起来“失灵”。
    val shownDays = if (showWeekend) 1..7 else 1..5
    val maxPeriod = maxOf(8, weekCourses.maxOfOrNull { it.endPeriod } ?: 8)
    val narrow = shownDays.last > 5

    val header: @Composable () -> Unit = {
        GridHeaderRow(
            weekStart = weekStart,
            shownDays = shownDays,
            today = today,
            cardTranslucent = cardTranslucent,
        )
    }

    if (pinnedHeader) {
        val ss = scrollState ?: rememberScrollState()
        Column(modifier.fillMaxHeight()) {
            header()
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(ss)
            ) {
                GridBody(
                    weekCourses = weekCourses,
                    weekStart = weekStart,
                    today = today,
                    periodTimes = periodTimes,
                    paletteMap = paletteMap,
                    shownDays = shownDays,
                    maxPeriod = maxPeriod,
                    narrow = narrow,
                    draft = draft,
                    onCourseClick = onCourseClick,
                    rowHeight = rowHeight,
                    cardStyle = cardStyle,
                    cardTranslucent = cardTranslucent,
                    cardAlpha = cardAlpha,
                )
                if (bottomSpacer > 0.dp) Spacer(Modifier.height(bottomSpacer))
            }
        }
    } else {
        Column(modifier) {
            header()
            GridBody(
                weekCourses = weekCourses,
                weekStart = weekStart,
                today = today,
                periodTimes = periodTimes,
                paletteMap = paletteMap,
                shownDays = shownDays,
                maxPeriod = maxPeriod,
                narrow = narrow,
                draft = draft,
                onCourseClick = onCourseClick,
                rowHeight = rowHeight,
                cardStyle = cardStyle,
                cardTranslucent = cardTranslucent,
                cardAlpha = cardAlpha,
            )
        }
    }
}

/** 横轴表头：交叉角月份（强调色）+ 单字星期 + 日期 + 圆点。 */
@Composable
private fun GridHeaderRow(
    weekStart: LocalDate,
    shownDays: IntRange,
    today: LocalDate?,
    cardTranslucent: Boolean = false,
) {
    val headerBg = if (cardTranslucent) Color.Transparent else if (IsDark) Color(0xFF1C1C20) else Color.White
    val weekendColor = BrandGreen
    Row(
        Modifier
            .fillMaxWidth()
            .height(HeaderHeight)
            .background(headerBg)
    ) {
        Box(
            Modifier
                .width(LeftColumnWidth)
                .fillMaxHeight(),
            // 月份始终居中于两轴交点
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "${weekStart.monthValue}",
                    fontSize = 20.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.Bold,
                    color = BrandGreen,
                )
                Text(
                    MONTH_EN[weekStart.monthValue - 1],
                    fontSize = 8.sp,
                    lineHeight = 10.sp,
                    letterSpacing = 1.sp,
                    color = BrandGreen.copy(alpha = 0.65f),
                )
            }
        }
        shownDays.forEach { day ->
            val date = weekStart.plusDays((day - 1).toLong())
            val isToday = today != null && today == date
            val isWeekend = day >= 6
            val dayColor = when {
                isToday -> TodayAccent
                isWeekend -> weekendColor
                else -> InkMid
            }
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (isToday) I18n.t(R.string.i18n_0984) else DAY_CHARS[day - 1],
                        // 横轴字号：14.3sp 调小 20% → 11.44sp
                        fontSize = 11.44.sp,
                        lineHeight = 13.sp,
                        fontWeight = if (isToday || isWeekend) FontWeight.SemiBold else FontWeight.Medium,
                        color = dayColor,
                    )
                    Text(
                        "${date.dayOfMonth}",
                        // 横轴字号：10.4sp 调小 20% → 8.32sp
                        fontSize = 8.32.sp,
                        lineHeight = 10.sp,
                        color = when {
                            isToday -> TodayAccent
                            isWeekend -> weekendColor.copy(alpha = 0.75f)
                            else -> InkGray
                        },
                    )
                    Spacer(Modifier.height(2.dp))
                    Box(
                        Modifier
                            .size(3.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isToday -> TodayAccent
                                    else -> InkGray.copy(alpha = 0.35f)
                                }
                            )
                    )
                }
            }
        }
    }
}

/** 网格主体：时间轴（无底色）+ 白色网格 + 课程卡 + 排课草稿/手势层。 */
@Composable
private fun GridBody(
    weekCourses: List<CourseBlock>,
    @Suppress("UNUSED_PARAMETER") weekStart: LocalDate,
    @Suppress("UNUSED_PARAMETER") today: LocalDate?,
    periodTimes: List<PeriodTime>,
    paletteMap: Map<String, CoursePalette>,
    shownDays: IntRange,
    maxPeriod: Int,
    narrow: Boolean,
    draft: GridDraft?,
    onCourseClick: (CourseBlock) -> Unit,
    rowHeight: Dp = RowHeight,
    cardStyle: String = "e",
    cardTranslucent: Boolean = false,
    cardAlpha: Float = 1f,
) {
    // 自定义背景页：网格线也跟随课表卡片透明度一起变淡，避免透底后白线刺眼
    val lineColor = if (cardTranslucent) {
        GridLine.copy(alpha = (if (IsDark) 0.08f else 1f) * cardAlpha.coerceIn(0f, 1f))
    } else GridLine
    Box(
        Modifier
            .fillMaxWidth()
            .height(rowHeight * maxPeriod)
    ) {
        Row(Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .width(LeftColumnWidth)
                    .fillMaxHeight()
            ) {
                for (p in 1..maxPeriod) {
                    val pt = periodTimes.getOrNull(p - 1)
                    Box(
                        Modifier.fillMaxWidth().height(rowHeight),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            // 节次号：主信息
                            Text(
                                "$p",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = InkDark,
                            )
                            Spacer(Modifier.height(1.dp))
                            // 上课 / 下课时间紧凑排列
                            Text(
                                pt?.startText() ?: " ",
                                fontSize = 9.sp,
                                lineHeight = 10.sp,
                                color = InkMid,
                            )
                            Text(
                                pt?.endText() ?: " ",
                                fontSize = 9.sp,
                                lineHeight = 10.sp,
                                color = InkGray,
                            )
                        }
                    }
                }
            }

            shownDays.forEach { day ->
                // 竖向网格线
                Box(
                    Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(lineColor)
                )
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(if (cardTranslucent) Color.Transparent else GridBg)
                ) {
                    // 横向网格线（底层）
                    Column(Modifier.fillMaxSize()) {
                        repeat(maxPeriod) {
                            Box(Modifier.fillMaxWidth().height(rowHeight)) {
                                HorizontalDivider(thickness = 1.dp, color = lineColor)
                            }
                        }
                    }
                    // 课程卡：位置与高度严格由节次决定
                    weekCourses
                        .filter { it.dayOfWeek == day }
                        .forEach { course ->
                            val top = ((course.startPeriod - 1) * rowHeight.value).dp + 3.dp
                            val cardHeight =
                                ((course.endPeriod - course.startPeriod + 1) * rowHeight.value).dp - 6.dp
                            CourseCard(
                                course = course,
                                narrow = narrow,
                                span = course.endPeriod - course.startPeriod + 1,
                                style = cardStyle,
                                cardTranslucent = cardTranslucent,
                                cardAlpha = cardAlpha,
                                paletteMap = paletteMap,
                                modifier = Modifier
                                    .offset(y = top)
                                    .height(cardHeight)
                                    .padding(horizontal = 2.5.dp),
                                onClick = { onCourseClick(course) },
                            )
                        }
                    // 排课草稿：半透明幽灵卡，压在真课程上面才看得见冲突
                    draft?.slots?.forEachIndexed { index, slot ->
                        if (slot.day != day) return@forEachIndexed
                        val top = ((slot.start - 1) * rowHeight.value).dp + 3.dp
                        val cardHeight =
                            ((slot.end - slot.start + 1) * rowHeight.value).dp - 6.dp
                        GhostCard(
                            title = draft.label.ifBlank { I18n.t(R.string.i18n_0985) },
                            place = draft.place,
                            day = slot.day,
                            start = slot.start,
                            end = slot.end,
                            conflict = index in draft.conflictIndexes,
                            active = index == draft.activeIndex,
                            narrow = narrow,
                            modifier = Modifier
                                .offset(y = top)
                                .height(cardHeight)
                                .padding(horizontal = 2.dp),
                        )
                    }
                }
            }
        }

        // 手势层：整个网格一块画布，按坐标换算成「周几 + 第几节」
        if (draft != null) {
            val density = LocalDensity.current
            val leftPx = with(density) { LeftColumnWidth.toPx() }
            val rowPx = with(density) { rowHeight.toPx() }
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(draft, rowPx, leftPx) {
                        fun hit(pos: Offset): Pair<Int, Int>? {
                            val x = pos.x - leftPx
                            if (x < 0f) return null
                            val colW = size.width - leftPx
                            if (colW <= 0f) return null
                            val day = (x / (colW / shownDays.count())).toInt() + 1
                            val period = (pos.y / rowPx).toInt() + 1
                            return day.coerceIn(shownDays.first, shownDays.last) to
                                period.coerceIn(1, maxPeriod)
                        }

                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val at = hit(down.position) ?: return@awaitEachGesture
                            // 命中的是不是已有草稿块？靠几何判断，不额外铺热区
                            val y = down.position.y
                            val draftHit = draft.slots.indexOfFirst { s ->
                                s.day == at.first &&
                                    y >= ((s.start - 1) * rowPx) && y < (s.end * rowPx)
                            }
                            val mode = when {
                                draftHit < 0 -> ArrangeDragMode.NEW
                                y - (draft.slots[draftHit].start - 1) * rowPx < rowPx * 0.45f ->
                                    ArrangeDragMode.TOP
                                (draft.slots[draftHit].end * rowPx) - y < rowPx * 0.45f ->
                                    ArrangeDragMode.BOTTOM
                                else -> ArrangeDragMode.MOVE
                            }
                            draft.onGesture(
                                GridGesture.Down(
                                    at.first,
                                    at.second,
                                    draftHit.takeIf { it >= 0 },
                                    mode,
                                )
                            )
                            var moved = false
                            drag(down.id) { change ->
                                change.consume()
                                hit(change.position)?.let {
                                    moved = true
                                    draft.onGesture(GridGesture.Drag(it.first, it.second))
                                }
                            }
                            if (!moved) {
                                // 只是点了一下空白格：按一下的范围当两节连堂
                                draft.onGesture(
                                    GridGesture.Drag(at.first, (at.second + 1).coerceAtMost(maxPeriod))
                                )
                            }
                            draft.onGesture(GridGesture.Up)
                        }
                    }
            )
        }
    }
}

/** 排课草稿卡：半透明底 + 虚线感描边，与真课程明显区分；撞课转红 */
@Composable
private fun GhostCard(
    title: String,
    place: String,
    day: Int,
    start: Int,
    end: Int,
    conflict: Boolean,
    active: Boolean,
    narrow: Boolean,
    modifier: Modifier = Modifier,
) {
    val base = if (conflict) Color(0xFFFFE4E6) else BrandGreen
    val ink = if (conflict) Color(0xFFBE123C) else BrandGreen
    Column(
        modifier
            .fillMaxWidth()
            .alpha(if (active) 0.96f else 0.80f)
            .clip(RoundedCornerShape(5.dp))
            .background(base.copy(alpha = if (conflict) 0.92f else 0.14f))
            .border(
                width = if (active) 1.5.dp else 1.dp,
                color = ink.copy(alpha = if (active) 0.95f else 0.45f),
                shape = RoundedCornerShape(5.dp),
            )
            .padding(horizontal = 2.dp, vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            if (conflict) I18n.t(R.string.i18n_0986) else title,
            fontSize = if (narrow) 9.sp else 10.5.sp,
            lineHeight = if (narrow) 11.sp else 12.5.sp,
            fontWeight = FontWeight.Bold,
            color = ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Text(
            "周${DAY_CHARS[(day - 1).coerceIn(0, 6)]} $start-${end}节",
            fontSize = 8.sp,
            lineHeight = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = ink.copy(alpha = 0.85f),
            maxLines = 1,
        )
        Spacer(Modifier.weight(1f))
        if (place.isNotBlank()) {
            Text(
                place,
                fontSize = 8.sp,
                lineHeight = 10.sp,
                color = ink.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.White.copy(alpha = 0.55f))
                    .padding(horizontal = 2.dp, vertical = 1.dp),
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * 设置页「课程卡片样式」实时预览：直接复用课表同一套 [CourseCard]，
 * 用几张示例课程按 3 天 × 2 大节铺成迷你课表，切换 A/C/D/E 样式立即重绘。
 */
@Composable
fun CourseCardStylePreview(style: String, modifier: Modifier = Modifier) {
    val samples = remember {
        listOf(
            CourseBlock("高等数学", "阶梯A203", "周老师", "", 1, 1, 2, listOf(1), "第1周"),
            CourseBlock("大学英语", "1-101", "林老师", "", 2, 1, 1, listOf(1), "第1周"),
            CourseBlock("程序设计", "机房B302", "黄老师", "", 2, 2, 2, listOf(1), "第1周"),
            CourseBlock("大学体育", "田径场", "许老师", "", 3, 1, 1, listOf(1), "第1周"),
            CourseBlock("大学美育", "2-204", "陈老师", "", 3, 2, 2, listOf(1), "第1周"),
        )
    }
    val board = if (IsDark) Color(0xFF17171C) else Color(0xFFF6F7F9)
    Column(modifier.fillMaxWidth()) {
        Text(
            I18n.tri("周一 · 周二 · 周三", "Mon · Tue · Wed", "จ. · อ. · พ."),
            fontSize = 10.sp,
            lineHeight = 13.sp,
            color = InkGray,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(board)
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(Modifier.weight(1f).height(132.dp)) {
                CourseCard(
                    course = samples[0],
                    narrow = true,
                    span = 2,
                    style = style,
                    paletteMap = emptyMap(),
                    modifier = Modifier.fillMaxSize(),
                    onClick = {},
                )
            }
            Column(
                Modifier.weight(1f).height(132.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    CourseCard(
                        course = samples[1],
                        narrow = true,
                        span = 1,
                        style = style,
                        paletteMap = emptyMap(),
                        modifier = Modifier.fillMaxSize(),
                        onClick = {},
                    )
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    CourseCard(
                        course = samples[2],
                        narrow = true,
                        span = 1,
                        style = style,
                        paletteMap = emptyMap(),
                        modifier = Modifier.fillMaxSize(),
                        onClick = {},
                    )
                }
            }
            Column(
                Modifier.weight(1f).height(132.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    CourseCard(
                        course = samples[3],
                        narrow = true,
                        span = 1,
                        style = style,
                        paletteMap = emptyMap(),
                        modifier = Modifier.fillMaxSize(),
                        onClick = {},
                    )
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    CourseCard(
                        course = samples[4],
                        narrow = true,
                        span = 1,
                        style = style,
                        paletteMap = emptyMap(),
                        modifier = Modifier.fillMaxSize(),
                        onClick = {},
                    )
                }
            }
        }
    }
}

/** 教室名瘦身：去掉括号里的校区/楼栋补充说明，展开态标题不换行成一团 */
private fun compactPlace(place: String): String {
    val stripped = place.replace(Regex("[（(][^）)]*[）)]"), "").trim()
    return stripped.ifBlank { place.trim() }
}

/**
 * 课程卡（多版式，主题里可选）：都保留「课程名 + 老师名 + 精简教室」。
 * - a 清新马卡龙：淡彩底 + 白蒙层沉底
 * - c 玻璃描边：同色系描边 + 半透明底
 * - d 撞色顶栏：彩色顶栏白字课名 + 白底信息区
 * - e 手账便签（默认）：便签底纹 + 虚线分隔
 */
@Composable
private fun CourseCard(
    course: CourseBlock,
    narrow: Boolean,
    span: Int,
    style: String,
    paletteMap: Map<String, CoursePalette>,
    modifier: Modifier = Modifier,
    cardTranslucent: Boolean = false,
    cardAlpha: Float = 1f,
    onClick: () -> Unit,
) {
    // 单节课程卡始终保持原有不透明配色，不随整张课表玻璃化而变透/加阴影
    val factor = 1f
    val pal = paletteMap[course.name] ?: paletteFor(course.name)
    val single = span <= 1
    val placeText = compactPlace(course.place)
    val teacherText = com.fengshao.school.i18n.I18n.personName(course.teacher)
    val titleSize = when {
        single -> 9.6.sp
        narrow -> 10.5.sp
        else -> 11.5.sp
    }
    val titleLine = when {
        single -> 11.sp
        narrow -> 12.5.sp
        else -> 13.5.sp
    }
    val titleMax = if (single) 2 else if (narrow) 3 else 2
    val hasMeta = teacherText.isNotBlank() || placeText.isNotBlank()

    when (style) {
        "a" -> Column(
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(pal.container.copy(alpha = factor))
                .clickable(onClick = onClick)
        ) {
            Text(
                course.name,
                fontSize = titleSize,
                lineHeight = titleLine,
                fontWeight = FontWeight.Bold,
                color = pal.title,
                maxLines = titleMax,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 3.dp, vertical = if (single) 1.5.dp else 4.dp),
            )
            Spacer(Modifier.weight(1f).heightIn(min = 1.dp))
            if (hasMeta) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(Color.White.copy(alpha = 0.55f * factor))
                        .padding(horizontal = 2.dp, vertical = if (single) 1.dp else 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (teacherText.isNotBlank()) Text(
                        teacherText,
                        fontSize = if (single) 8.2.sp else 9.sp,
                        lineHeight = if (single) 9.sp else 10.5.sp,
                        color = pal.body,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                    if (placeText.isNotBlank()) Text(
                        placeText,
                        fontSize = if (single) 8.sp else 9.sp,
                        lineHeight = if (single) 8.8.sp else 10.5.sp,
                        color = pal.body.copy(alpha = 0.9f),
                        maxLines = if (single) 1 else 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        "c" -> Column(
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(pal.container.copy(alpha = 0.42f * factor))
                .border(1.2.dp, pal.title.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
        ) {
            Text(
                course.name,
                fontSize = titleSize,
                lineHeight = titleLine,
                fontWeight = FontWeight.Bold,
                color = pal.title,
                maxLines = titleMax,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 3.dp, vertical = if (single) 4.dp else 6.dp),
            )
            Spacer(Modifier.weight(1f).heightIn(min = 1.dp))
            if (hasMeta) {
                val metaText = listOf(teacherText, placeText).filter { it.isNotBlank() }.joinToString(" · ")
                Text(
                    metaText,
                    fontSize = if (single) 8.sp else 8.8.sp,
                    lineHeight = if (single) 9.sp else 10.5.sp,
                    color = pal.body.copy(alpha = 0.88f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 3.dp, vertical = if (single) 2.dp else 4.dp),
                )
            }
        }

        "d" -> {
            val bodyColor = if (IsDark) Color(0xFF23232A) else Color.White
            val teacherColor = if (IsDark) Color(0xFFE6E8EE) else Color(0xFF3D4553)
            val placeColor = if (IsDark) Color(0xFF9AA3B2) else Color(0xFF7B8494)
            Column(
                modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(bodyColor.copy(alpha = factor))
                    .clickable(onClick = onClick)
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(pal.title.copy(alpha = factor))
                        .padding(horizontal = 3.dp, vertical = if (single) 3.dp else 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        course.name,
                        fontSize = if (single) 9.2.sp else titleSize,
                        lineHeight = if (single) 10.5.sp else titleLine,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = titleMax,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.weight(1f).heightIn(min = 1.dp))
                if (hasMeta) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp, vertical = if (single) 1.5.dp else 3.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (teacherText.isNotBlank()) Text(
                            teacherText,
                            fontSize = if (single) 8.2.sp else 9.sp,
                            lineHeight = if (single) 9.sp else 10.5.sp,
                            color = teacherColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                        if (placeText.isNotBlank()) Text(
                            placeText,
                            fontSize = if (single) 8.sp else 9.sp,
                            lineHeight = if (single) 8.8.sp else 10.5.sp,
                            color = placeColor,
                            maxLines = if (single) 1 else 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }

        else -> Column(
            // e 手账便签（默认）
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(pal.container.copy(alpha = factor))
                .drawBehind {
                    val step = 6.dp.toPx()
                    var y = step
                    while (y < size.height) {
                        drawLine(
                            Color.White.copy(alpha = 0.28f * factor),
                            Offset(0f, y),
                            Offset(size.width, y),
                            strokeWidth = 1.dp.toPx(),
                        )
                        y += step
                    }
                }
                .clickable(onClick = onClick)
        ) {
            Text(
                course.name,
                fontSize = if (single) 9.4.sp else titleSize,
                lineHeight = if (single) 10.8.sp else titleLine,
                fontWeight = FontWeight.Bold,
                color = pal.title,
                maxLines = titleMax,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 3.dp, vertical = if (single) 2.dp else 4.dp),
            )
            Spacer(Modifier.weight(1f).heightIn(min = 1.dp))
            if (hasMeta) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 3.dp, vertical = if (single) 1.5.dp else 3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .drawBehind {
                                drawLine(
                                    pal.body.copy(alpha = 0.28f),
                                    Offset(0f, 0f),
                                    Offset(size.width, 0f),
                                    strokeWidth = 1.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(
                                        floatArrayOf(3.dp.toPx(), 3.dp.toPx()), 0f
                                    ),
                                )
                            }
                    )
                    Spacer(Modifier.height(1.5.dp))
                    if (teacherText.isNotBlank()) Text(
                        teacherText,
                        fontSize = if (single) 8.2.sp else 8.8.sp,
                        lineHeight = if (single) 8.8.sp else 10.sp,
                        color = pal.body,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                    if (placeText.isNotBlank()) Text(
                        placeText,
                        fontSize = if (single) 8.sp else 8.8.sp,
                        lineHeight = if (single) 8.6.sp else 10.sp,
                        color = pal.body.copy(alpha = 0.86f),
                        maxLines = if (single) 1 else 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}