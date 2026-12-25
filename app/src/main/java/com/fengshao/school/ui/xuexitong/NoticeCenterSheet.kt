package com.fengshao.school.ui.xuexitong
import com.fengshao.school.i18n.I18n
import com.fengshao.school.R

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import com.fengshao.school.ui.glass.LiquidButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import com.fengshao.school.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fengshao.school.data.model.CourseBlock
import com.fengshao.school.data.xuexitong.NoticeCategory
import com.fengshao.school.data.xuexitong.NoticeExtract
import com.fengshao.school.data.xuexitong.NoticeFormat
import com.fengshao.school.data.xuexitong.ScheduleChange
import com.fengshao.school.data.xuexitong.TaskItem
import com.fengshao.school.ui.components.DustDisintegrationBox
import com.fengshao.school.ui.glass.liquidPress
import com.fengshao.school.ui.schedule.MenuButton
import com.fengshao.school.data.xuexitong.TaskStatus
import com.fengshao.school.data.xuexitong.XuexitongNotice
import com.fengshao.school.notify.LocalAlert
import com.fengshao.school.notify.LocalAlertKind
import com.fengshao.school.ui.theme.BrandGreen
import com.fengshao.school.ui.theme.IsDark
import kotlinx.coroutines.delay

private data class UndoSnack(val key: String, val title: String, val id: Int)

private enum class NoticeFilter(private val labelRes: Int) {
    ALL(R.string.i18n_0352),
    UNREAD(R.string.i18n_1371),
    HOMEWORK(R.string.i18n_1372),
    SIGNIN(R.string.i18n_0150),
    ANNOUNCEMENT(R.string.i18n_1373),
    ARCHIVED(R.string.i18n_1374);

    val label: String get() = I18n.t(labelRes)
}

private enum class SheetTab(private val labelRes: Int) {
    TODO(R.string.i18n_1375),
    CHANGE(R.string.i18n_1376),
    RAW(R.string.i18n_1377);

    val label: String get() = I18n.t(labelRes)
}

/** 关键字匹配：课程名、标题、正文、发送者、附件名任一命中即可（不区分大小写）。 */
private fun XuexitongNotice.matches(keyword: String): Boolean {
    val needle = keyword.removeWhitespace().lowercase()
    if (needle.isEmpty()) return true
    val haystack = listOf(title, content, sender, attachmentName, deadline.orEmpty())
        .joinToString("\n")
        .removeWhitespace()
        .lowercase()
    return haystack.contains(needle)
}

private fun String.removeWhitespace(): String = filterNot { it.isWhitespace() }

/** 待办的关键字匹配：课程名 + 作业名 + 最新一条通知的标题。 */
private fun TaskItem.matches(keyword: String): Boolean {
    val needle = keyword.removeWhitespace().lowercase()
    if (needle.isEmpty()) return true
    return listOf(courseName, title, latest.title, latest.content)
        .joinToString("\n")
        .removeWhitespace()
        .lowercase()
        .contains(needle)
}

/** 课表异动的关键字匹配：课程名 + 原文摘要 + 地点。 */
private fun ScheduleChange.matches(keyword: String): Boolean {
    val needle = keyword.removeWhitespace().lowercase()
    if (needle.isEmpty()) return true
    return listOf(courseName, excerpt, place, notice.title)
        .joinToString("\n")
        .removeWhitespace()
        .lowercase()
        .contains(needle)
}

/**
 * 通知中心（课程左侧抽屉 · 第二栏）整页视图。
 *
 * 从原来的 80% 高度底部弹窗改为整页：标题栏由 [DrawerPageHeader] 提供，
 * 正文区域加高、卡片放宽行数，长作业不必再点开也能读完整。
 *
 * 不止学习通：「提醒」页汇总下一节课、电费不足、洗衣机洗完与学习通待办
 * （同一作业的 3 条提醒合并成 1 张卡），「课表异动」看调课停课，
 * 「通知原文」保留逐条流水的原始视图——不丢信息，只是默认折起来。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoticeCenterPage(
    notices: List<XuexitongNotice>,
    doneTaskKeys: Set<String>,
    doneTaskTimes: Map<String, Long> = emptyMap(),
    /** 本机服务提醒：电费不足、洗衣机洗完 */
    serviceAlerts: List<LocalAlert> = emptyList(),
    /** 下一节课 / 正在上课（仅在上课相关状态时传非空） */
    nextClass: NextClassUi? = null,
    unreadCount: Int,
    lastFetchAt: Long,
    loggedIn: Boolean,
    sessionExpired: Boolean,
    busy: Boolean,
    courses: List<CourseBlock>,
    now: Long,
    onRefresh: () -> Unit,
    headerModifier: Modifier = Modifier,
    onMenuClick: () -> Unit = {},
    dismissedTaskKeys: Set<String> = emptySet(),
    /** 学习通作业列表同步到的状态（待批阅/已完成/未提交…），按待办 key 映射 */
    homeworkStatusByTaskKey: Map<String, String> = emptyMap(),
    onTaskDone: (String, Boolean) -> Unit,
    onTasksDismiss: (Set<String>) -> Unit = {},
    onAlertRead: (String) -> Unit = {},
    onAlertDismiss: (String) -> Unit = {},
    onOpenService: (LocalAlertKind) -> Unit = {},
    onConnect: () -> Unit,
    onOpenChaoxing: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    // 任务筛选：0 全部 / 1 进行中 / 2 已完成 / 3 已结束未完成；默认停在「进行中」
    var taskFilter by rememberSaveable { mutableStateOf(1) }

    // 批量选择模式：底部滑出操作栏，选中的行可批量已读（移入已完成）/ 删除
    var batchMode by remember { mutableStateOf(false) }
    var selectedTokens by remember { mutableStateOf<Set<String>>(emptySet()) }

    // 待办完成动画：卡片先灰飞消散，动画结束才真正落库并重排
    var dustingTaskKey by remember { mutableStateOf<String?>(null) }
    // 批量删除：所有勾选行一起灰飞烟灭，全部播完再统一落库（先播完的保持透明不闪回）
    var dustingTokens by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingBatchDelete by remember { mutableStateOf<Set<String>?>(null) }
    val listState = rememberLazyListState()
    // 落库重排后要把视口钉回的那个「非本次点击」的可见项（key 与它在视口里的像素偏移）
    var pendingAnchor by remember { mutableStateOf<Pair<Any, Int>?>(null) }

    // 底部撤销轻提示：同时只保留一条，8 秒后自动下滑消失
    var undoSnack by remember { mutableStateOf<UndoSnack?>(null) }
    var undoSnackShowing by remember { mutableStateOf(false) }
    var undoSnackId by remember { mutableStateOf(0) }
    val undoSnackProgress = remember { Animatable(0f) }

    fun showUndoSnack(key: String, title: String) {
        undoSnackId += 1
        undoSnack = UndoSnack(key, title, undoSnackId)
        undoSnackShowing = true
    }

    LaunchedEffect(undoSnack?.id, undoSnackShowing) {
        val current = undoSnack ?: return@LaunchedEffect
        if (!undoSnackShowing) return@LaunchedEffect
        undoSnackProgress.snapTo(0f)
        undoSnackProgress.animateTo(1f, tween(durationMillis = 8_000, easing = LinearEasing))
        if (undoSnack?.id == current.id && undoSnackShowing) undoSnackShowing = false
    }
    LaunchedEffect(undoSnackShowing) {
        if (!undoSnackShowing && undoSnack != null) {
            delay(280)
            if (!undoSnackShowing) undoSnack = null
        }
    }

    val keyword = query.trim()

    // 通知中心只保留「提醒待办」一层：搜索 + 消息列表，干净直接
    val tasks = remember(notices, now) { NoticeExtract.buildTasks(notices, now) }
    val activeTasks = remember(tasks, dismissedTaskKeys) {
        tasks.filter { it.key !in dismissedTaskKeys }
    }
    val visibleTasks = remember(activeTasks, keyword, doneTaskKeys, doneTaskTimes, taskFilter) {
        val byStatus = when (taskFilter) {
            1 -> activeTasks.filter { it.key !in doneTaskKeys && it.status != TaskStatus.CLOSED }
            2 -> activeTasks.filter { it.key in doneTaskKeys }
            3 -> activeTasks.filter { it.key !in doneTaskKeys && it.status == TaskStatus.CLOSED }
            else -> activeTasks
        }
        val matched = if (keyword.isEmpty()) byStatus else byStatus.filter { it.matches(keyword) }
        // 已完成的沉到最后，并按其完成时间倒序（最近完成的排最上面）
        val (open, done) = matched.partition { it.key !in doneTaskKeys }
        open + done.sortedByDescending { doneTaskTimes[it.key] ?: Long.MIN_VALUE }
    }
    val visibleAlerts = remember(serviceAlerts, keyword, taskFilter) {
        if (taskFilter != 0) emptyList()
        else if (keyword.isEmpty()) serviceAlerts
        else serviceAlerts.filter { it.title.contains(keyword, true) || it.body.contains(keyword, true) }
    }
    // 当前列表里可勾选的全部行（服务提醒 + 待办），供底部「全选」一次勾满
    val selectableTokens = remember(visibleAlerts, visibleTasks, loggedIn) {
        buildSet {
            visibleAlerts.forEach { add("alert:${it.id}") }
            if (loggedIn) visibleTasks.forEach { add("task:${it.key}") }
        }
    }
    val visibleNextClass = remember(nextClass, keyword, taskFilter) {
        val nc = nextClass
        when {
            nc == null || taskFilter != 0 -> null
            keyword.isEmpty() -> nc
            listOf(nc.courseName, nc.place, nc.teacher, nc.timeText, nc.statusTitle, nc.dayPeriod)
                .any { it.contains(keyword, true) } -> nc
            else -> null
        }
    }
    // LazyColumn 的完整 key 顺序（锚点回滚时按它把 key 换算成真实下标）
    val remindKeys = remember(visibleNextClass, visibleAlerts, loggedIn, sessionExpired, visibleTasks) {
        buildList {
            if (visibleNextClass != null) add("remind-next-class")
            visibleAlerts.forEach { add(it.id) }
            if (!loggedIn) add("remind-connect")
            else {
                if (sessionExpired) add("remind-expired")
                visibleTasks.forEach { add(it.key) }
                add("remind-footer")
            }
        }
    }
    // 完成落库后列表重排：把视口钉回原锚点，避免 LazyColumn 跟着被移到底部的卡片整页跳走
    LaunchedEffect(remindKeys, pendingAnchor) {
        val anchor = pendingAnchor ?: return@LaunchedEffect
        val idx = remindKeys.indexOf(anchor.first)
        if (idx >= 0) {
            listState.scrollToItem(idx, -anchor.second)
            pendingAnchor = null
        }
    }
    // 切换筛选后平滑回到列表顶部，避免瞬间跳变打断保留行的收拢动画
    LaunchedEffect(taskFilter) {
        if (batchMode) {
            batchMode = false
            selectedTokens = emptySet()
        }
        runCatching { listState.animateScrollToItem(0) }
    }

    fun toggleToken(token: String) {
        selectedTokens = if (token in selectedTokens) selectedTokens - token else selectedTokens + token
    }

    fun exitBatch() {
        batchMode = false
        selectedTokens = emptySet()
    }

    fun commitPendingDelete() {
        val tokens = pendingBatchDelete ?: return
        pendingBatchDelete = null
        dustingTokens = emptySet()
        val taskKeys = tokens
            .filter { it.startsWith("task:") }
            .map { it.removePrefix("task:") }
            .toSet()
        val alertIds = tokens
            .filter { it.startsWith("alert:") }
            .map { it.removePrefix("alert:") }
            .toSet()
        if (taskKeys.isNotEmpty()) onTasksDismiss(taskKeys)
        alertIds.forEach { onAlertDismiss(it) }
        exitBatch()
    }

    // 多张卡同时消散时放大取样网格，控制总沙粒数，保证不掉帧
    val dustCell = when {
        dustingTokens.size <= 1 -> 5.dp
        dustingTokens.size == 2 -> 6.5.dp
        dustingTokens.size == 3 -> 8.dp
        else -> 10.dp
    }
    // 所有卡片动画结束（或兜底超时）后统一落库
    LaunchedEffect(dustingTokens, pendingBatchDelete) {
        if (pendingBatchDelete != null && dustingTokens.isEmpty()) commitPendingDelete()
    }
    LaunchedEffect(pendingBatchDelete) {
        val pending = pendingBatchDelete ?: return@LaunchedEffect
        delay(1500)
        if (pendingBatchDelete == pending) commitPendingDelete()
    }
    Box(Modifier.fillMaxSize()) {
    Column(
        Modifier
            .fillMaxSize()
            .background(NoticeBg)
            .statusBarsPadding()
    ) {
        // 标题栏：标题 + 未读徽标 + 右上角「一键已读」与菜单按钮；抓取时间移到标题下方
        Column(
            Modifier
                .fillMaxWidth()
                .then(headerModifier)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    I18n.t(R.string.i18n_0132),
                    color = NoticeInk,
                    fontSize = 21.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
                if (unreadCount > 0) {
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
                            if (unreadCount > 99) "99+" else "$unreadCount",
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
                val canBatch = batchMode || visibleTasks.isNotEmpty() || visibleAlerts.isNotEmpty()
                Row(
                    Modifier
                        .clip(RoundedCornerShape(11.dp))
                        .background(if (canBatch) NoticeBlue else NoticeCard)
                        .border(
                            1.dp,
                            if (canBatch) NoticeBlue else NoticeHairline,
                            RoundedCornerShape(11.dp),
                        )
                        .liquidPress(
                            enabled = canBatch,
                            onClick = {
                                if (batchMode) exitBatch()
                                else {
                                    selectedTokens = emptySet()
                                    batchMode = true
                                }
                            },
                        )
                        .padding(horizontal = 11.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (batchMode) I18n.tri("完成", "Done", "เสร็จ")
                        else I18n.tri("批量操作", "Batch", "เลือกหลายรายการ"),
                        color = if (canBatch) Color.White else NoticeMeta,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                Spacer(Modifier.width(8.dp))
                MenuButton(onClick = onMenuClick)
            }
            // 抓取时间 + 刷新：放在标题行下方左侧，点按仍可手动刷新
            Row(
                Modifier
                    .padding(start = 14.dp, end = 18.dp, bottom = 4.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .liquidPress(enabled = loggedIn && !busy, onClick = onRefresh)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (busy) I18n.t(R.string.i18n_1378) else NoticeFormat.fetchAge(lastFetchAt),
                    color = NoticeMeta,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                    softWrap = false,
                )
                Spacer(Modifier.width(3.dp))
                Icon(
                    Icons.Outlined.Refresh,
                    I18n.t(R.string.i18n_1379),
                    tint = NoticeMeta,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        // 任务筛选行：位于一键已读/抓取时间下方、搜索框上方
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 2.dp, bottom = 4.dp)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterPill(I18n.tri("全部", "All", "ทั้งหมด"), taskFilter == 0) { taskFilter = 0 }
            FilterPill(I18n.tri("进行中", "Ongoing", "กำลังดำเนินการ"), taskFilter == 1) { taskFilter = 1 }
            FilterPill(I18n.tri("已完成", "Done", "เสร็จแล้ว"), taskFilter == 2) { taskFilter = 2 }
            FilterPill(I18n.tri("已结束未完成", "Ended, undone", "สิ้นสุดแต่ยังไม่เสร็จ"), taskFilter == 3) { taskFilter = 3 }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .navigationBarsPadding()
        ) {
            Spacer(Modifier.height(8.dp))

            // 关键字搜索：课程名 / 作业标题 / 服务提醒 / 下一节课
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .height(42.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(NoticeCard)
                    .border(1.dp, NoticeHairline, RoundedCornerShape(13.dp))
                    .padding(horizontal = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Outlined.Search,
                    null,
                    tint = NoticeFaint,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(7.dp))
                // 自绘输入框：M3 TextField 有 56dp 最小高度，会被容器裁掉文字
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(I18n.t(R.string.i18n_1380), color = NoticeMeta, fontSize = 13.sp, lineHeight = 18.sp, maxLines = 1)
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it.take(50) },
                        singleLine = true,
                        textStyle = TextStyle(color = NoticeInk, fontSize = 13.sp, lineHeight = 18.sp),
                        cursorBrush = SolidColor(NoticeBlue),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotEmpty()) {
                    Icon(
                        Icons.Outlined.Close,
                        I18n.t(R.string.i18n_1381),
                        tint = NoticeFaint,
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .liquidPress(pressedScale = 0.9f) { query = "" },
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            val remindEmpty = visibleNextClass == null &&
                visibleAlerts.isEmpty() && visibleTasks.isEmpty()
            val rowPlacement = spring<androidx.compose.ui.unit.IntOffset>(
                dampingRatio = 0.82f,
                stiffness = Spring.StiffnessMediumLow,
            )
            // 空状态也留在 LazyColumn 里：筛选切换时列表容器不重建，
            // 保留的行用 animateItem 平滑收拢/重排，而不是整页瞬间替换。
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    bottom = if (undoSnack != null) 96.dp else 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (loggedIn && remindEmpty && !sessionExpired) {
                    item(key = "remind-empty") {
                        Box(
                            Modifier
                                .fillParentMaxSize()
                                .animateItem(
                                    fadeInSpec = tween(220),
                                    fadeOutSpec = tween(160),
                                    placementSpec = rowPlacement,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            EmptyState(
                                text = when {
                                    keyword.isNotEmpty() -> "没有匹配「$keyword」的提醒"
                                    taskFilter != 0 -> "这个筛选下暂无任务"
                                    else -> "暂无提醒"
                                },
                                hint = when {
                                    keyword.isNotEmpty() -> I18n.t(R.string.i18n_1382)
                                    taskFilter != 0 -> I18n.tri("换个筛选条件看看", "Try another filter", "ลองเปลี่ยนตัวกรอง")
                                    else -> I18n.t(R.string.i18n_1383)
                                },
                            )
                        }
                    }
                } else {
                    visibleNextClass?.let { nc ->
                        item(key = "remind-next-class") {
                            Box(
                                Modifier.animateItem(
                                    fadeInSpec = tween(240),
                                    fadeOutSpec = tween(200),
                                    placementSpec = rowPlacement,
                                )
                            ) { NextClassReminderCard(nextClass = nc) }
                        }
                    }
                    items(visibleAlerts, key = { it.id }) { alert ->
                        val token = "alert:${alert.id}"
                        Box(
                            Modifier.animateItem(
                                fadeInSpec = tween(240),
                                fadeOutSpec = tween(200),
                                placementSpec = rowPlacement,
                            )
                        ) {
                            DustDisintegrationBox(
                                disintegrating = token in dustingTokens,
                                onFinished = {
                                    if (token in dustingTokens) dustingTokens = dustingTokens - token
                                },
                                cellDp = dustCell,
                                modifier = Modifier.fillMaxWidth(),
                                fallbackColors = listOf(NoticeCard, NoticeCapsule, NoticeSub, NoticeInk),
                            ) {
                                BatchSelectableRow(
                                    batchMode = batchMode,
                                    selected = token in selectedTokens,
                                    onToggle = { toggleToken(token) },
                                ) {
                                    ServiceAlertCard(
                                        alert = alert,
                                        batchSelecting = batchMode,
                                        onClick = {
                                            if (!alert.read) onAlertRead(alert.id)
                                            onOpenService(alert.kind)
                                        },
                                        onDismiss = { onAlertDismiss(alert.id) },
                                    )
                                }
                            }
                        }
                    }
                    if (!loggedIn) {
                        item(key = "remind-connect") {
                            Box(Modifier.animateItem(placementSpec = rowPlacement)) {
                                ConnectInlineCard(onConnect = onConnect)
                            }
                        }
                    } else {
                        if (sessionExpired) {
                            item(key = "remind-expired") {
                                Box(Modifier.animateItem(placementSpec = rowPlacement)) {
                                    SessionExpiredBanner(onConnect = onConnect)
                                }
                            }
                        }
                        items(visibleTasks, key = { it.key }) { task ->
                            val done = task.key in doneTaskKeys
                            val token = "task:${task.key}"
                            DustDisintegrationBox(
                                disintegrating = dustingTaskKey == task.key || token in dustingTokens,
                                onFinished = {
                                    if (dustingTaskKey == task.key) {
                                        dustingTaskKey = null
                                        onTaskDone(task.key, true)
                                        val title = task.title.ifBlank { task.courseName }
                                            .ifBlank { I18n.t(R.string.i18n_1415) }
                                        showUndoSnack(task.key, title)
                                    } else if (token in dustingTokens) {
                                        dustingTokens = dustingTokens - token
                                    }
                                },
                                modifier = Modifier.animateItem(
                                    fadeInSpec = tween(260),
                                    fadeOutSpec = tween(220),
                                    placementSpec = rowPlacement,
                                ),
                                fallbackColors = listOf(NoticeCard, NoticeCapsule, NoticeSub, NoticeInk),
                                cellDp = if (token in dustingTokens) dustCell else 5.dp,
                            ) {
                                BatchSelectableRow(
                                    batchMode = batchMode,
                                    selected = token in selectedTokens,
                                    onToggle = { toggleToken(token) },
                                ) {
                                    TaskCard(
                                        task = task,
                                        courses = courses,
                                        now = now,
                                        done = done,
                                        homeworkStatus = homeworkStatusByTaskKey[task.key],
                                        batchSelecting = batchMode,
                                        onOpenChaoxing = onOpenChaoxing,
                                        onToggleDone = {
                                            if (!done && !batchMode && dustingTaskKey == null) {
                                                // 记下「除这张卡之外」的可见项做锚点：重排后视口钉回它
                                                pendingAnchor = listState.layoutInfo.visibleItemsInfo
                                                    .firstOrNull { it.key != task.key }
                                                    ?.let { it.key to it.offset }
                                                dustingTaskKey = task.key
                                            }
                                        },
                                    )
                                }
                            }
                        }
                        item(key = "remind-footer") {
                            val doneCount = visibleTasks.count { it.key in doneTaskKeys }
                            Box(
                                Modifier.animateItem(
                                    fadeInSpec = tween(240),
                                    fadeOutSpec = tween(180),
                                    placementSpec = rowPlacement,
                                )
                            ) {
                                SheetFooter(
                                    when {
                                        visibleTasks.isEmpty() ->
                                            I18n.t(R.string.i18n_1384)
                                        doneCount == 0 ->
                                            I18n.t(R.string.i18n_1385)
                                        else ->
                                            "已完成 $doneCount 件按完成时间排在底部 · 仅保存在本机"
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
        // 底部撤销轻提示：只保留一条，不挡导航栏，底部光线走完 8 秒后向下滑出
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            AnimatedVisibility(
                visible = undoSnackShowing && undoSnack != null && !batchMode,
                enter = slideInVertically(tween(220)) { it } + fadeIn(tween(160)),
                exit = slideOutVertically(tween(240)) { it } + fadeOut(tween(180)),
            ) {
                undoSnack?.let { snack ->
                    UndoSnackbarBar(
                        title = snack.title,
                        progress = { undoSnackProgress.value },
                        onUndo = {
                            onTaskDone(snack.key, false)
                            undoSnackShowing = false
                        },
                    )
                }
            }
        }
        // 批量操作悬浮栏：勾选多行后从底部滑出，支持批量已读 / 删除 / 取消
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            AnimatedVisibility(
                visible = batchMode,
                enter = slideInVertically(tween(260)) { it } + fadeIn(tween(180)),
                exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(160)),
            ) {
                BatchActionBar(
                    count = selectedTokens.size,
                    busy = pendingBatchDelete != null,
                    allSelected = selectableTokens.isNotEmpty() && selectedTokens.containsAll(selectableTokens),
                    canSelectAll = selectableTokens.isNotEmpty() && pendingBatchDelete == null,
                    onToggleSelectAll = {
                        selectedTokens = if (selectedTokens.containsAll(selectableTokens)) {
                            selectedTokens - selectableTokens
                        } else {
                            selectedTokens + selectableTokens
                        }
                    },
                    onRead = {
                        val taskKeys = selectedTokens
                            .filter { it.startsWith("task:") }
                            .map { it.removePrefix("task:") }
                            .toSet()
                        val alertIds = selectedTokens
                            .filter { it.startsWith("alert:") }
                            .map { it.removePrefix("alert:") }
                            .toSet()
                        taskKeys.forEach { onTaskDone(it, true) }
                        alertIds.forEach { onAlertRead(it) }
                        exitBatch()
                    },
                    onDelete = {
                        if (pendingBatchDelete == null && selectedTokens.isNotEmpty()) {
                            val tokens = selectedTokens
                            pendingBatchDelete = tokens
                            dustingTokens = dustingTokens + tokens
                        }
                    },
                    onCancel = { exitBatch() },
                )
            }
        }
    }
}

@Composable
private fun BatchSelectableRow(
    batchMode: Boolean,
    selected: Boolean,
    onToggle: () -> Unit,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(20.dp),
    content: @Composable () -> Unit,
) {
    if (!batchMode) {
        Box(Modifier.fillMaxWidth()) { content() }
        return
    }
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(if (selected) NoticeBlue else NoticeCard)
                .border(1.5.dp, if (selected) NoticeBlue else NoticeFaint, CircleShape)
                .liquidPress(pressedScale = 0.88f, onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Text(
                    "✓",
                    color = Color.White,
                    fontSize = 13.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            content()
            Box(
                Modifier
                    .matchParentSize()
                    .clip(shape)
                    .background(if (selected) NoticeBlue.copy(alpha = 0.06f) else Color.Transparent)
                    .then(if (selected) Modifier.border(1.5.dp, NoticeBlue, shape) else Modifier)
                    .clickable(onClick = onToggle)
            )
        }
    }
}

@Composable
private fun BatchActionBar(
    count: Int,
    busy: Boolean,
    allSelected: Boolean,
    canSelectAll: Boolean,
    onToggleSelectAll: () -> Unit,
    onRead: () -> Unit,
    onDelete: () -> Unit,
    onCancel: () -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    val enabled = count > 0 && !busy
    val bg = if (IsDark) Color(0xFF23252C) else Color.White
    val fg = if (IsDark) Color(0xFFECEDF2) else NoticeInk
    Row(
        Modifier
            .fillMaxWidth()
            .shadow(10.dp, shape, clip = false)
            .clip(shape)
            .background(bg)
            .border(1.dp, NoticeHairline, shape)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            I18n.tri(
                "$count 项已选中",
                "$count selected",
                "เลือกแล้ว $count รายการ",
            ),
            color = fg,
            fontSize = 13.sp,
            lineHeight = 17.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            if (allSelected) I18n.tri("取消全选", "Unselect all", "ยกเลิกเลือกทั้งหมด")
            else I18n.tri("全选", "Select all", "เลือกทั้งหมด"),
            color = if (canSelectAll) NoticeBlue else NoticeMeta.copy(alpha = 0.5f),
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .liquidPress(enabled = canSelectAll, pressedScale = 0.94f, onClick = onToggleSelectAll)
                .padding(horizontal = 7.dp, vertical = 7.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            I18n.tri("已读", "Read", "อ่านแล้ว"),
            color = if (enabled) Color.White else Color.White.copy(alpha = 0.45f),
            fontSize = 12.5.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(if (enabled) NoticeBlue else NoticeBlue.copy(alpha = 0.45f))
                .liquidPress(enabled = enabled, pressedScale = 0.94f, onClick = onRead)
                .padding(horizontal = 12.dp, vertical = 7.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            I18n.tri("删除", "Delete", "ลบ"),
            color = if (enabled) {
                if (IsDark) Color(0xFFFF8A80) else Color(0xFFD92D20)
            } else {
                NoticeMeta.copy(alpha = 0.5f)
            },
            fontSize = 12.5.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(
                    if (enabled) {
                        if (IsDark) Color(0xFF3D2427) else Color(0xFFFFECEC)
                    } else {
                        if (IsDark) Color(0xFF2B2D35) else Color(0xFFF2F4F8)
                    }
                )
                .liquidPress(enabled = enabled, pressedScale = 0.94f, onClick = onDelete)
                .padding(horizontal = 12.dp, vertical = 7.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            I18n.tri("取消", "Cancel", "ยกเลิก"),
            color = NoticeSub,
            fontSize = 12.5.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .liquidPress(pressedScale = 0.94f, onClick = onCancel)
                .padding(horizontal = 9.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun UndoSnackbarBar(
    title: String,
    progress: () -> Float,
    onUndo: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .shadow(10.dp, shape, clip = false)
            .clip(shape)
            .background(if (IsDark) Color(0xFF2A2C34) else Color(0xFF1F2430))
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title,
                color = Color.White,
                fontSize = 13.5.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                I18n.tri("撤销", "Undo", "ยกเลิก"),
                color = Color(0xFF9CC2FF),
                fontSize = 13.5.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .liquidPress(pressedScale = 0.94f, onClick = onUndo)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
        // 底部光线：从左侧 0 匀速延伸到右侧 1，走到头轻提示就下滑结束
        Box(
            Modifier
                .fillMaxWidth()
                .height(2.5.dp)
                .drawBehind {
                    drawRect(color = Color.White.copy(alpha = 0.10f), topLeft = Offset.Zero, size = size)
                    val fraction = progress().coerceIn(0f, 1f)
                    if (fraction > 0f) {
                        val w = size.width * fraction
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color(0x00FFFFFF), Color(0x88FFFFFF), Color.White),
                                startX = 0f,
                                endX = w,
                            ),
                            topLeft = Offset.Zero,
                            size = Size(w, size.height),
                        )
                    }
                }
        )
    }
}

@Composable
private fun SessionExpiredBanner(onConnect: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(NoticeDangerBg)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            I18n.t(R.string.i18n_1395),
            color = NoticeDangerFg,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            modifier = Modifier.weight(1f),
        )
        Text(
            I18n.t(R.string.i18n_0336),
            color = NoticeBlue,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .liquidPress(pressedScale = 0.94f, onClick = onConnect)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun SheetFooter(text: String) {
    Text(
        text,
        color = NoticeMeta,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
    )
}

@Composable
private fun FilterPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Text(
        label,
        color = if (selected) Color.White else NoticeSub,
        fontSize = 11.5.sp,
        lineHeight = 16.sp,
        maxLines = 1,
        softWrap = false,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier
            .clip(shape)
            .background(if (selected) NoticeBlue else NoticeCard)
            .border(1.dp, if (selected) NoticeBlue else NoticeHairline, shape)
            .liquidPress(pressedScale = 0.95f, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
    )
}

/** 通知中心里的「下一节课 / 正在上课」卡：实时来自课表，点开无需登录也能看。 */
@Composable
private fun NextClassReminderCard(nextClass: NextClassUi) {
    val inClass = nextClass.statusTitle.startsWith("正在上课")
    val accent = if (IsDark) Color(0xFF7FD9BC) else Color(0xFF11644B)
    val soft = if (IsDark) Color(0xFF12332B) else Color(0xFFE6FAF3)
    val shape = RoundedCornerShape(20.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(NoticeCard)
            .border(1.dp, if (IsDark) NoticeHairline else Color.White, shape),
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (inClass) I18n.t(R.string.i18n_0997) else I18n.t(R.string.i18n_0996),
                    color = accent,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(soft)
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    nextClass.dayPeriod.ifBlank { nextClass.statusTitle },
                    color = NoticeSub,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (nextClass.startTime.isNotBlank()) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "${nextClass.startTime} 开始",
                        color = accent,
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                nextClass.courseName.ifBlank { I18n.t(R.string.i18n_1021) },
                color = NoticeInk,
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOf(
                NoticeFormat.shortPlace(nextClass.place),
                com.fengshao.school.i18n.I18n.personName(nextClass.teacher),
                nextClass.timeText,
            ).filter { it.isNotBlank() }.joinToString(" · ")
            if (meta.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    meta,
                    color = NoticeSub,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 本机服务提醒卡：电费快用完 / 洗衣机洗完。点卡片去对应页面，「知道了」仅清除这条。 */
@Composable
private fun ServiceAlertCard(
    alert: LocalAlert,
    batchSelecting: Boolean = false,
    onClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    val (accent, label) = when (alert.kind) {
        LocalAlertKind.ELEC_LOW -> Color(0xFFE94814) to I18n.t(R.string.i18n_1396)
        LocalAlertKind.WASHER_DONE -> NoticeBlue to I18n.t(R.string.i18n_0170)
    }
    val shape = RoundedCornerShape(20.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(NoticeCard)
            .border(1.dp, if (IsDark) NoticeHairline else Color.White, shape)
            .liquidPress(pressedScale = 0.985f, onClick = onClick),
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    label,
                    color = accent,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(accent.copy(alpha = 0.12f))
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    NoticeFormat.relativeTime(alert.time),
                    color = NoticeFaint,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                if (!alert.read) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(NoticeBlue))
                    Spacer(Modifier.width(6.dp))
                }
                if (!batchSelecting) {
                    Text(
                        I18n.t(R.string.i18n_1397),
                        color = NoticeMeta,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .liquidPress(pressedScale = 0.94f, onClick = onDismiss)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                alert.title,
                color = if (alert.read) NoticeSub else NoticeInk,
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                alert.body,
                color = NoticeSub,
                fontSize = 12.5.sp,
                lineHeight = 19.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 未登录学习通时在提醒列表里的轻引导卡（下一节课/电费/洗衣提醒不受登录影响）。 */
@Composable
private fun ConnectInlineCard(onConnect: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(NoticeCard)
            .border(1.dp, NoticeHairline, RoundedCornerShape(18.dp))
            .padding(14.dp),
    ) {
        Text(
            I18n.t(R.string.i18n_1398),
            color = NoticeInk,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            I18n.t(R.string.i18n_1399),
            color = NoticeMeta,
            fontSize = 12.sp,
            lineHeight = 18.sp,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            I18n.t(R.string.i18n_1400),
            color = Color.White,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(BrandGreen)
                .liquidPress(pressedScale = 0.94f, onClick = onConnect)
                .padding(horizontal = 14.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun ConnectState(onConnect: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 36.dp),
        ) {
            Text(I18n.t(R.string.i18n_1401), color = NoticeInk, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(
                I18n.t(R.string.i18n_1402),
                color = NoticeMeta,
                fontSize = 13.sp,
                lineHeight = 20.sp,
            )
            Spacer(Modifier.height(20.dp))
            LiquidButton(
                onClick = onConnect,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = BrandGreen, contentColor = Color.White),
            ) {
                Text(I18n.t(R.string.i18n_1400), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun EmptyState(text: String, hint: String?) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text, color = NoticeSub, fontSize = 14.sp, lineHeight = 20.sp)
            if (!hint.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(hint, color = NoticeMeta, fontSize = 11.sp, lineHeight = 16.sp)
            }
        }
    }
}

@Composable
private fun NoticeItemCard(
    notice: XuexitongNotice,
    courses: List<CourseBlock>,
    unread: Boolean,
    expanded: Boolean,
    archived: Boolean,
    onToggle: () -> Unit,
    onMarkRead: () -> Unit,
    onArchive: () -> Unit,
    onUnarchive: () -> Unit,
    onOpenChaoxing: () -> Unit,
) {
    val visual = noticeCourseVisual(notice, courses)
    val shape = RoundedCornerShape(18.dp)
    val content = remember(notice.content, notice.title, notice.attachmentName) {
        NoticeFormat.cleanContent(notice.content, notice.title, notice.attachmentName)
    }
    val title = remember(notice.title, notice.category) {
        NoticeFormat.cleanTitle(notice.title, notice.category).ifBlank { I18n.t(R.string.i18n_0153) }
    }
        Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(NoticeCard)
            .animateContentSize()
            .liquidPress(pressedScale = 0.985f, onClick = onToggle)
    ) {
        Box(Modifier.matchParentSize()) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(visual.base)
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = 13.dp, end = 14.dp, top = 12.dp, bottom = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CoursePill(visual)
                Spacer(Modifier.width(8.dp))
                val sender = NoticeFormat.senderLabel(notice.sender).ifBlank { I18n.t(R.string.i18n_0131) }
                val time = NoticeFormat.relativeTime(notice.timeMillis)
                Text(
                    listOf(sender, time).filter { it.isNotBlank() }.joinToString(" · "),
                    color = NoticeMeta,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (unread) {
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.size(6.dp).clip(CircleShape).background(NoticeBlue))
                }
            }
            Spacer(Modifier.height(7.dp))
            Text(
                title,
                color = NoticeInk,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 22.sp,
                maxLines = if (expanded) Int.MAX_VALUE else 4,
                overflow = TextOverflow.Ellipsis,
            )
            if (content.isNotBlank()) {
                Spacer(Modifier.height(5.dp))
                Text(
                    content,
                    color = NoticeSub,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    maxLines = if (expanded) Int.MAX_VALUE else 6,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            AnimatedVisibility(
                visible = expanded &&
                    notice.category == NoticeCategory.HOMEWORK &&
                    !notice.deadline.isNullOrBlank(),
                enter = expandVertically(animationSpec = androidx.compose.animation.core.tween(220)) + fadeIn(),
                exit = shrinkVertically(animationSpec = androidx.compose.animation.core.tween(180)) + fadeOut(),
            ) {
                Box(Modifier.padding(top = 8.dp)) { DeadlineChip(notice.deadline.orEmpty()) }
            }
            // 底部同行：左附件 / 右操作按钮，避免多占一行高度
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val attachment = notice.attachmentName.takeIf { it.isNotBlank() }
                if (attachment != null) {
                    Text(
                        buildString {
                            append("📎 ")
                            append(attachment)
                            if (notice.attachmentSize.isNotBlank()) append("（${notice.attachmentSize}）")
                        },
                        color = NoticeBlue,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                } else {
                    Spacer(Modifier.width(0.dp))
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 归档 / 已读是「整理」动作，用描边次级按钮；
                    // 去学习通是主操作，保持浅蓝实底，视线自然落在最右。
                    NoticeChipButton(
                        label = if (archived) I18n.t(R.string.i18n_1403) else I18n.t(R.string.i18n_1374),
                        onClick = if (archived) onUnarchive else onArchive,
                    )
                    if (unread) {
                        NoticeChipButton(label = I18n.t(R.string.i18n_1404), onClick = onMarkRead)
                    }
                }
            }
        }
    }
}

@Composable
private fun NoticeChipButton(label: String, onClick: () -> Unit) {
    Text(
        label,
        color = NoticeSub,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(NoticeCard)
            .border(1.dp, NoticeHairline, RoundedCornerShape(50))
            .liquidPress(pressedScale = 0.94f, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
private fun CoursePill(visual: NoticeCourseVisual) {
    Text(
        visual.courseName.ifBlank { I18n.t(R.string.i18n_0131) },
        color = visual.pillText,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .widthIn(max = 160.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(visual.pillBg)
            .padding(horizontal = 9.dp, vertical = 4.dp),
    )
}

@Composable
private fun DeadlineChip(deadline: String) {
    Row(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(NoticeDangerBg)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("⏰", fontSize = 11.sp, lineHeight = 16.sp)
        Spacer(Modifier.width(5.dp))
        Text(
            "截止：$deadline",
            color = NoticeDangerFg,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
