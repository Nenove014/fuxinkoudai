package com.fengshao.school.ui.xuexitong
import com.fengshao.school.i18n.I18n
import com.fengshao.school.R

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import com.fengshao.school.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fengshao.school.data.model.CourseBlock
import com.fengshao.school.data.xuexitong.ChangeKind
import com.fengshao.school.data.xuexitong.NoticeFormat
import com.fengshao.school.data.xuexitong.ScheduleChange
import com.fengshao.school.data.xuexitong.TaskItem
import com.fengshao.school.data.xuexitong.TaskKind
import com.fengshao.school.data.xuexitong.TaskStatus
import com.fengshao.school.data.xuexitong.XuexitongNotice
import com.fengshao.school.ui.glass.liquidPress
import com.fengshao.school.ui.theme.IsDark

/**
 * 待办卡：一张卡 = 同一份作业/考试的所有提醒（可能 1~3 条通知）。
 *
 * 对照稿的三行结构，一屏能塞下 2.5 张：
 *  ① 课程色圆点 + 课程名（左）｜ 倒计时高亮胶囊（右）
 *  ② 16sp 粗体标题
 *  ③ 截止时间（左）｜ 「标记完成」唯一操作（右）
 */
@Composable
fun TaskCard(
    task: TaskItem,
    courses: List<CourseBlock>,
    now: Long,
    onOpenChaoxing: () -> Unit,
    done: Boolean = false,
    /** 学习通作业列表同步到的状态：待批阅 / 已完成 / 未提交…（空表示未匹配到） */
    homeworkStatus: String? = null,
    batchSelecting: Boolean = false,
    onToggleDone: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val visual = remember(task.courseName, courses) {
        courseVisual(NoticeFormat.shortCourse(task.courseName).ifBlank { task.title })
    }
    val closed = task.status == TaskStatus.CLOSED
    val urgent = task.status == TaskStatus.URGENT && !done && !closed
    val countdown = TaskFormat.countdownText(task, now)
    val hasCountdown = !done && !closed && countdown.isNotBlank()
    val remoteStatus = homeworkStatus?.takeIf { it.isNotBlank() }

    // 划线进度：已完成直接停在 1（回看已完成项不重播动画）
    val strike = remember { Animatable(if (done) 1f else 0f) }
    LaunchedEffect(done) {
        strike.snapTo(if (done) 1f else 0f)
    }
    var titleLayout by remember { mutableStateOf<TextLayoutResult?>(null) }

    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(if (done) NoticeCapsule else NoticeCard)
            .border(
                1.dp,
                if (done) Color.Transparent else if (IsDark) NoticeHairline else Color.White,
                RoundedCornerShape(20.dp),
            )
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            // ── ① 课程归属 ＋ 倒计时
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (done || closed) NoticeFaint else visual.base)
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    visual.courseName.ifBlank { I18n.t(R.string.i18n_0131) },
                    color = if (done) NoticeMeta else NoticeSub,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    // 只留这一个权重：课程名吃掉所有余量，右侧状态胶囊才能钉在行尾。
                    // 之前这里 fill=false 再补一个 Spacer(weight(1f))，两段权重平分余量，
                    //「已完成」胶囊的位置就随课程名长短左右漂移。
                    modifier = Modifier.weight(1f),
                )
                // 「考试」这种类型才单独打标；「作业」是绝大多数，每张卡都打一遍就是噪音
                if (!done && !closed && task.kind == TaskKind.EXAM) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        I18n.t(R.string.i18n_0102),
                        color = NoticeBlue,
                        fontSize = 10.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(NoticeBlueSoft)
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                }
                Spacer(Modifier.width(6.dp))
                when {
                    // 已完成/学习通状态统一放到右下角，标题行尾只保留倒计时/已结束
                    done -> Unit
                    closed -> StatusTag(I18n.t(R.string.i18n_1414), NoticeMeta, NoticeCapsule)
                    hasCountdown -> StatusTag(
                        if (urgent) "⏰ $countdown" else countdown,
                        if (urgent) Color(0xFFE94814) else NoticeSub,
                        if (urgent) Color(0xFFFFF1EC) else NoticeCapsule,
                        borderColor = if (urgent) Color(0x33E94814) else null,
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            // ── ② 标题：完成时画一条从左往右滑过的删除线（逐行绘制，折行标题也能划到位）
            Text(
                task.title.ifBlank { I18n.t(R.string.i18n_1415) },
                color = if (done) NoticeFaint else NoticeInk,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 23.sp,
                // 整页抽屉里给足行数：作业名再长也尽量完整展示，不用去猜后面是什么
                maxLines = 5,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { titleLayout = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .drawWithContent {
                        drawContent()
                        val progress = strike.value
                        if (progress <= 0f) return@drawWithContent
                        val layout = titleLayout ?: return@drawWithContent
                        val lineCount = layout.lineCount.coerceAtLeast(1)
                        val stroke = 1.6.dp.toPx()
                        for (i in 0 until lineCount) {
                            val segStart = i.toFloat() / lineCount
                            val segEnd = (i + 1).toFloat() / lineCount
                            val local = ((progress - segStart) / (segEnd - segStart)).coerceIn(0f, 1f)
                            if (local <= 0f) continue
                            val left = layout.getLineLeft(i)
                            val right = layout.getLineRight(i)
                            if (right <= left) continue
                            val y = (layout.getLineTop(i) + layout.getLineBottom(i)) / 2f
                            drawLine(
                                color = if (done) NoticeFaint else NoticeMeta,
                                start = Offset(left, y),
                                end = Offset(left + (right - left) * local, y),
                                strokeWidth = stroke,
                                cap = StrokeCap.Round,
                            )
                        }
                    },
            )

            Spacer(Modifier.height(8.dp))

            // ── ③ 截止时间（左）｜ 标记完成（右）
            // 按钮必须待在这一行：它是这张卡唯一的操作，占满标题行右端会把
            // 两行正文都挤窄，长作业名更容易折行。已完成项不再显示撤销按钮，
            // 撤销入口统一放到完成后的底部轻提示里，避免列表里一排撤销按钮。
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    TaskFormat.deadlineText(task),
                    color = NoticeFaint,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (!batchSelecting) {
                    Spacer(Modifier.width(10.dp))
                    when {
                        done -> if (remoteStatus != null && isHomeworkDoneStatus(remoteStatus)) {
                            StatusTag(remoteStatus, NoticeMeta, NoticeCapsule)
                        }
                        remoteStatus == null -> DoneToggle(onToggleDone)
                        remoteStatus != null && isHomeworkDoneStatus(remoteStatus) -> {
                            // 模糊匹配到的已完成只作状态提示，不自动扣除；仍保留手动完成入口
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                StatusTag(remoteStatus, NoticeMeta, NoticeCapsule)
                                DoneToggle(onToggleDone)
                            }
                        }
                        else -> {
                            // 学习通接口已明确给出提交状态时不再要求手动标记，统一放右下角展示
                            StatusTag(
                                remoteStatus,
                                Color(0xFFE94814),
                                Color(0xFFFFF1EC),
                                borderColor = Color(0x33E94814),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 *「标记完成」胶囊：替代原来标题左侧的圆形勾选框。
 *
 * 勾选框会给每张卡的标题前面留 32dp 空白，作业名和时间就不在一条左边线上；
 * 改成底部行尾的胶囊后，左边缘干净，右边缘也稳定。
 */
@Composable
private fun DoneToggle(onToggle: () -> Unit) {
    // 外观与「去提交 ↗」完全同一套（浅蓝底 + 蓝粗体），否则灰底灰字看起来像标签、
    // 不像按钮，用户不会去点它。
    Text(
        I18n.t(R.string.i18n_1417),
        color = Color(0xFF1560BD),
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0xFFE5F2FF))
            .liquidPress(pressedScale = 0.92f, onClick = onToggle)
            .padding(horizontal = 13.dp, vertical = 6.dp),
    )
}

private fun isHomeworkDoneStatus(status: String): Boolean =
    listOf("已完成", "已提交", "待批阅", "已批阅", "已批改").any { status.contains(it) }

/** 右上角状态胶囊：11sp 粗体，浅底细边，和对照稿的 rounded-full 一致。 */
@Composable
private fun StatusTag(
    text: String,
    fg: Color,
    bg: Color,
    borderColor: Color? = null,
) {
    Text(
        text,
        color = fg,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .then(
                if (borderColor != null) Modifier.border(1.dp, borderColor, RoundedCornerShape(50))
                else Modifier
            )
            .padding(horizontal = 9.dp, vertical = 3.dp),
    )
}

/**
 * 课表异动卡。
 *
 * 左下「查看原文」就地弹出原文面板（不再把用户扔进浏览器），右下「改课表」
 * 固定为主操作。是否真的能改，仍由 `change.applicable` 决定：不能改时点「改课表」
 * 会走 onApply 里的原文回退，但按钮位置与外观不再随之漂移。
 *
 * 对照稿把变化本身画成一块「原定 → 新安排」的对比条，而不是让用户去读句子。
 */
@Composable
fun ChangeCard(
    change: ScheduleChange,
    onApply: () -> Unit,
    onOpenChaoxing: () -> Unit,
    applied: Boolean = false,
) {
    var showRaw by remember(change.noticeId) { mutableStateOf(false) }
    val visual = remember(change.courseName) {
        courseVisual(
            NoticeFormat.shortCourse(change.courseName).ifBlank {
                change.courseName.ifBlank { I18n.t(R.string.i18n_0175) }
            }
        )
    }
    val (badgeText, accent) = when (change.kind) {
        ChangeKind.MOVE -> I18n.t(R.string.i18n_1418) to NoticeBlue
        ChangeKind.SWAP -> I18n.t(R.string.i18n_0114) to Color(0xFFB7791F)
        ChangeKind.CANCEL -> I18n.t(R.string.i18n_1419) to NoticeDangerFg
        ChangeKind.SYNC_HINT -> I18n.t(R.string.i18n_1420) to NoticeMeta
    }

    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(NoticeCard)
            .border(1.dp, if (IsDark) NoticeHairline else Color.White, RoundedCornerShape(20.dp))
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            // ── ① 课程色圆点 + 课程名 + 异动类型（左）｜ 发布日期（右）
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(visual.base)
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    visual.courseName,
                    color = NoticeSub,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    badgeText,
                    color = accent,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(accent.copy(alpha = 0.10f))
                        .border(1.dp, accent.copy(alpha = 0.20f), RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    NoticeFormat.relativeTime(change.notice.timeMillis),
                    color = NoticeFaint,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                )
            }

            Spacer(Modifier.height(6.dp))

            // ── ② 大标题
            Text(
                changeHeadline(change),
                color = NoticeInk,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 22.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            // ── ③ 变更对比块 / 待确认横幅
            Spacer(Modifier.height(10.dp))
            when (change.kind) {
                ChangeKind.MOVE -> CompareBlock(
                    oldLabel = I18n.t(R.string.i18n_1421),
                    oldTime = change.oldTimeText(),
                    newLabel = I18n.t(R.string.i18n_1422),
                    newTime = change.newTimeText(),
                    newPlace = change.place.ifBlank { I18n.t(R.string.i18n_1423) },
                )
                // 互调没有「原定 → 新时间」这一层：新时间还没定，只把受影响的原场次和结论说清
                ChangeKind.SWAP -> CompareBlock(
                    oldLabel = I18n.t(R.string.i18n_1424),
                    oldTime = change.oldTimeText(),
                    newLabel = I18n.t(R.string.i18n_1425),
                    newTime = I18n.t(R.string.i18n_1426),
                    newPlace = I18n.t(R.string.i18n_1427),
                )
                ChangeKind.CANCEL -> CancelBlock(change)
                ChangeKind.SYNC_HINT -> Text(
                    "⚠︎ ${change.excerpt.ifBlank { "原文未给出具体时间，需到教务系统确认" }}",
                    color = Color(0xFF92400E),
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFFEF6E7))
                        .border(1.dp, Color(0x33B7791F), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                )
            }

            Spacer(Modifier.height(10.dp))

            // ── ④ 查看原文（左）｜ 改课表（右，始终是主操作）
            // 「看原文」以前直接跳浏览器，把用户扔出 App；现在是就地弹一层面板，
            // 用户的上下文不丢，读完关掉还在这一页。右下的「改课表」固定不变，
            // 不给它随数据在两种文案/两种颜色间漂移。
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    I18n.t(R.string.i18n_1428),
                    color = NoticeBlue,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(NoticeBlueSoft)
                        .liquidPress(pressedScale = 0.94f, onClick = { showRaw = true })
                        .padding(horizontal = 13.dp, vertical = 6.dp),
                )
                Spacer(Modifier.weight(1f))
                Text(
                    if (applied) I18n.t(R.string.i18n_1429) else I18n.t(R.string.i18n_1430),
                    color = if (applied) Color(0xFF047857) else Color.White,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (applied) Color(0xFFECFDF5) else NoticeBlue)
                        .then(
                            if (applied) Modifier
                            else Modifier.liquidPress(pressedScale = 0.94f, onClick = onApply)
                        )
                        .padding(horizontal = 13.dp, vertical = 6.dp),
                )
            }
        }
    }

    if (showRaw) {
        NoticeRawDialog(notice = change.notice, onDismiss = { showRaw = false })
    }
}

/**
 * 原文面板：把学习通抓到的通知正文原样摊在用户面前。
 *
 * 用 Dialog 而不是再叠一层 BottomSheet——异动页本身已经是 ModalBottomSheet，
 * 两层 sheet 叠在一起在部分机型上会抢 drag handle。
 */
@Composable
private fun NoticeRawDialog(notice: XuexitongNotice, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(if (IsDark) NoticeCard else Color.White)
                .padding(18.dp),
        ) {
            Text(
                NoticeFormat.cleanTitle(notice.title, notice.category).ifBlank { I18n.t(R.string.i18n_1377) },
                color = NoticeInk,
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "${notice.sender} · ${NoticeFormat.relativeTime(notice.timeMillis)}",
                color = NoticeMeta,
                fontSize = 11.5.sp,
                lineHeight = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(12.dp))
            // 原文可选中复制：用户常常要拿作业要求去别处粘贴
            SelectionContainer {
                Text(
                    NoticeFormat.cleanContent(notice.content, notice.title).ifBlank { I18n.t(R.string.i18n_1431) },
                    color = NoticeSub,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Text(
                    I18n.t(R.string.i18n_0257),
                    color = NoticeBlue,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(NoticeBlueSoft)
                        .liquidPress(pressedScale = 0.94f, onClick = onDismiss)
                        .padding(horizontal = 18.dp, vertical = 7.dp),
                )
            }
        }
    }
}

/**「原定 → 新安排」并排对比块：左半边划线置灰，右半边高亮。 */
@Composable
private fun CompareBlock(    oldLabel: String,
    oldTime: String,
    newLabel: String,
    newTime: String,
    newPlace: String,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (IsDark) NoticeCapsule else Color(0xFFF5F7FA))
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                oldLabel,
                color = NoticeFaint,
                fontSize = 10.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                oldTime.ifBlank { I18n.t(R.string.i18n_1432) },
                color = NoticeFaint,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textDecoration = TextDecoration.LineThrough,
            )
        }
        Box(
            Modifier
                .padding(horizontal = 6.dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(if (IsDark) NoticeCard else Color.White),
            contentAlignment = Alignment.Center,
        ) {
            Text("➔", color = NoticeFaint, fontSize = 11.sp, lineHeight = 13.sp)
        }
        Column(
            Modifier
                .weight(1.45f)
                .clip(RoundedCornerShape(12.dp))
                .background(if (IsDark) Color(0xFF16324F) else Color(0xFFEFF6FF))
                .border(1.dp, NoticeBlue.copy(alpha = 0.22f), RoundedCornerShape(12.dp))
                .padding(horizontal = 8.dp, vertical = 7.dp),
        ) {
            Text(
                newLabel,
                color = NoticeBlue,
                fontSize = 10.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                newTime.ifBlank { I18n.t(R.string.i18n_1423) },
                color = NoticeInk,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                newPlace,
                color = if (IsDark) NoticeBlueSoft else Color(0xFF1D4ED8),
                fontSize = 11.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 停课：受影响场次划线 → 右侧「暂停/取消」胶囊。 */
@Composable
private fun CancelBlock(change: ScheduleChange) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (IsDark) NoticeCapsule else Color(0xFFF5F7FA))
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                I18n.t(R.string.i18n_1433),
                color = NoticeFaint,
                fontSize = 10.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                buildString {
                    append(change.oldTimeText().ifBlank { I18n.t(R.string.i18n_1434) })
                    if (change.place.isNotBlank()) append(" · ${change.place}")
                },
                color = NoticeSub,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textDecoration = TextDecoration.LineThrough,
            )
        }
        Text("➔", color = NoticeFaint, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 8.dp))
        Text(
            I18n.t(R.string.i18n_1435),
            color = NoticeDangerFg,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(NoticeDangerBg)
                .border(1.dp, NoticeDangerFg.copy(alpha = 0.20f), RoundedCornerShape(12.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

/** 课程视觉：圆点用原始课程色，胶囊用同色降饱和底 + 加深文字。 */
private fun courseVisual(name: String): NoticeCourseVisual {
    val base = courseBaseColor(name)
    return NoticeCourseVisual(
        courseName = name,
        base = base,
        pillBg = lerp(base, if (IsDark) Color.Black else Color.White, 0.55f),
        pillText = lerp(base, if (IsDark) Color.White else Color.Black, 0.48f),
    )
}

/**「改到 3-5节 · 9月23日 周三」这类一句话标题，让用户一眼看出改成什么。 */
private fun changeHeadline(change: ScheduleChange): String = when (change.kind) {
    ChangeKind.MOVE -> {
        val date = TaskFormat.dateText(change.toDate)
        val period = TaskFormat.periodText(change.toStartPeriod, change.toEndPeriod)
        listOf(I18n.t(R.string.i18n_1436), date, period).filter { it.isNotBlank() }.joinToString(" ")
            .ifBlank { I18n.t(R.string.i18n_1437) }
    }
    ChangeKind.SWAP -> "《${change.courseName.ifBlank { "课程" }}》与另一门课互调"
    ChangeKind.CANCEL -> I18n.t(R.string.i18n_1438)
    ChangeKind.SYNC_HINT -> I18n.t(R.string.i18n_1439)
}

/** 原定节次：只报「第 X-Y 节」，日期交给标题，避免同一行说两遍。 */
private fun ScheduleChange.oldTimeText(): String {
    val period = TaskFormat.periodText(fromStartPeriod, fromEndPeriod)
    if (period.isNotBlank()) return period
    // 原文没写原定节次时，退回「周三上午」这种粒度，别把「未给出」摆到对比块里当信息
    return excerpt.lineSequence()
        .firstOrNull { it.contains("周") || it.contains("上午") || it.contains("下午") }
        ?.take(14)?.trim().orEmpty()
}

private fun ScheduleChange.newTimeText(): String {
    val date = TaskFormat.dateText(toDate)
    val period = TaskFormat.periodText(toStartPeriod, toEndPeriod)
    return listOf(date, period).filter { it.isNotBlank() }.joinToString(" ").ifBlank { I18n.t(R.string.i18n_1423) }
}
