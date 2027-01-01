package com.fengshao.school.ui.jw

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fengshao.school.ui.schedule.MenuButton
import com.fengshao.school.ui.theme.InkDark
import com.fengshao.school.ui.theme.IsDark
import com.fengshao.school.ui.theme.appBackground
import kotlin.math.roundToInt

// ==================== 共用样式 ====================

private val CARD: Color get() = if (IsDark) Color(0xFF1C1C20) else Color(0xFFFFFFFF)
private val CARD_SOFT: Color get() = if (IsDark) Color(0xFF26262C) else Color(0xFFF3F4F6)
private val SHEET_BG: Color get() = if (IsDark) Color(0xFF1C1C20) else Color.White
private val TEXT_MAIN: Color get() = if (IsDark) Color(0xFFE8E9EE) else Color(0xFF1F2430)
private val TEXT_SUB: Color get() = if (IsDark) Color(0xFFA9B0BC) else Color(0xFF5B6472)
private val TEXT_WEAK: Color get() = if (IsDark) Color(0xFF828A9A) else Color(0xFF9AA3B2)
private val INDIGO = Color(0xFF4E6EF2)
private val GREEN = Color(0xFF179669)
private val AMBER = Color(0xFFB7791F)
private val RED = Color(0xFFD43C3C)
private val BLUE = Color(0xFF3B82F6)

@Composable
private fun JwPageHeader(
    title: String,
    subtitle: String,
    headerModifier: Modifier,
    onMenuClick: (() -> Unit)?,
    loading: Boolean,
    onRefresh: () -> Unit,
) {
    Row(
        headerModifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
            .padding(top = 6.dp)
            .height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                color = InkDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle,
                fontSize = 11.sp,
                color = TEXT_WEAK,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        if (loading) {
            Text("加载中…", fontSize = 12.sp, color = TEXT_WEAK, modifier = Modifier.padding(end = 10.dp))
        } else {
            Text(
                "刷新",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = INDIGO,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onRefresh)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
        if (onMenuClick != null) {
            Spacer(Modifier.width(6.dp))
            MenuButton(onClick = onMenuClick)
        }
    }
}

@Composable
private fun JwCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(CARD)
            .then(modifier)
            .padding(16.dp)
    ) { content() }
}

@Composable
private fun Pill(text: String, color: Color) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = if (IsDark) 0.22f else 0.12f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1)
    }
}

@Composable
private fun StatCell(label: String, value: String, color: Color = TEXT_MAIN, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = color, maxLines = 1)
        Text(label, fontSize = 10.sp, color = TEXT_WEAK, maxLines = 1, modifier = Modifier.padding(top = 3.dp))
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    if (value.isBlank()) return
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Text(label, fontSize = 12.sp, color = TEXT_WEAK, modifier = Modifier.width(68.dp))
        Text(value, fontSize = 12.sp, color = TEXT_SUB, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun StateCard(text: String, action: String? = null, onAction: (() -> Unit)? = null) {
    JwCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text, fontSize = 13.sp, color = TEXT_SUB, modifier = Modifier.weight(1f))
            if (action != null && onAction != null) {
                Text(
                    action,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = INDIGO,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onAction)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun SemesterRow(semesters: List<JwSemester>, selected: String, onSelect: (String) -> Unit) {
    if (semesters.isEmpty()) return
    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(semesters, key = { it.value }) { sem ->
            val active = sem.value == selected
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (active) INDIGO else CARD)
                    .clickable { onSelect(sem.value) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            ) {
                Text(
                    sem.label,
                    fontSize = 12.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    color = if (active) Color.White else TEXT_SUB,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun PageList(content: LazyListScope.() -> Unit) {
    LazyColumn(
        Modifier
            .fillMaxSize()
            .background(appBackground())
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
private fun PrimaryButton(
    text: String,
    enabled: Boolean = true,
    color: Color = INDIGO,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White),
        modifier = modifier,
    ) { Text(text, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
}

// ==================== 1. 报修 ====================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JwRepairPage(
    headerModifier: Modifier = Modifier,
    onMenuClick: (() -> Unit)? = null,
    model: JwCampusViewModel = viewModel(),
) {
    val state by model.repair.collectAsStateWithLifecycle()
    val detail by model.repairDetail.collectAsStateWithLifecycle()
    val detailLoading by model.repairDetailLoading.collectAsStateWithLifecycle()
    val busy by model.repairActionBusy.collectAsStateWithLifecycle()
    var showSubmit by remember { mutableStateOf(false) }
    var detailId by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(Unit) { model.loadRepair() }
    PageList {
        item {
            JwPageHeader(
                title = "报修",
                subtitle = "宿舍报修记录与处理进度",
                headerModifier = headerModifier,
                onMenuClick = onMenuClick,
                loading = state.loading,
                onRefresh = { model.loadRepair(force = true) },
            )
        }
        item {
            Box(
                Modifier
                    .padding(horizontal = 16.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(INDIGO)
                    .clickable {
                        model.loadRepairTypes()
                        showSubmit = true
                    }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("＋ 申请报修", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (state.error != null && state.items.isEmpty()) {
            item { StateCard("加载失败：${state.error}", "重试") { model.loadRepair(force = true) } }
        } else if (state.loading && !state.loaded) {
            item { StateCard("正在加载报修记录…") }
        } else if (state.items.isEmpty()) {
            item { StateCard("暂无报修记录，点上方「申请报修」提交") }
        } else {
            state.stat?.let { stat ->
                item {
                    JwCard {
                        Row(Modifier.fillMaxWidth()) {
                            StatCell("总报修", "${stat.total}", modifier = Modifier.weight(1f))
                            StatCell("待处理", "${stat.pending}", AMBER, Modifier.weight(1f))
                            StatCell("维修中", "${stat.repairing}", BLUE, Modifier.weight(1f))
                            StatCell("已完成", "${stat.completed}", GREEN, Modifier.weight(1f))
                        }
                        if (stat.avgHours > 0.0) {
                            Text(
                                "平均处理时长 ${stat.avgHours} 小时",
                                fontSize = 11.sp,
                                color = TEXT_WEAK,
                                modifier = Modifier.padding(top = 10.dp),
                            )
                        }
                        if (stat.typeStats.isNotEmpty()) {
                            Row(
                                Modifier.fillMaxWidth().padding(top = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                stat.typeStats.take(3).forEach { (name, count) ->
                                    Pill("$name ×$count", INDIGO)
                                }
                            }
                        }
                    }
                }
            }
            items(state.items, key = { it.id }) { item ->
                JwCard(modifier = Modifier.clickable {
                    detailId = item.id
                    model.loadRepairDetail(item.id)
                }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            item.type.ifBlank { "报修" },
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = TEXT_MAIN,
                            modifier = Modifier.weight(1f),
                        )
                        val statusColor = when (item.status) {
                            2 -> GREEN
                            1 -> BLUE
                            0 -> AMBER
                            else -> TEXT_SUB
                        }
                        Pill(item.statusText, statusColor)
                    }
                    if (item.desc.isNotBlank()) {
                        Text(
                            item.desc,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = TEXT_SUB,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    InfoRow("报修地点", item.address)
                    InfoRow("报修时间", item.reportTime)
                    InfoRow("维修人员", item.worker)
                    InfoRow("完成时间", item.finishTime)
                    Row(
                        Modifier.fillMaxWidth().padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (item.status == 2 && !item.rated) {
                            Text("维修已完工，点击卡片评价 ›", fontSize = 11.sp, color = AMBER, modifier = Modifier.weight(1f))
                        } else if (item.rated) {
                            Text("已评价", fontSize = 11.sp, color = TEXT_WEAK, modifier = Modifier.weight(1f))
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                        Text("查看详情 ›", fontSize = 11.sp, color = INDIGO)
                    }
                }
            }
        }
    }

    if (showSubmit) {
        RepairSubmitSheet(
            model = model,
            lastItem = state.items.firstOrNull(),
            onDismiss = { showSubmit = false },
        )
    }
    val did = detailId
    if (did != null) {
        RepairDetailSheet(
            model = model,
            detailId = did,
            detail = detail,
            loading = detailLoading,
            busy = busy,
            onDismiss = {
                detailId = null
                model.clearRepairDetail()
            },
        )
    }
}

@Composable
private fun PickerRow(text: String, selected: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) INDIGO.copy(alpha = 0.16f) else CARD_SOFT)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            fontSize = 13.sp,
            color = if (selected) INDIGO else TEXT_MAIN,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1f),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RepairSubmitSheet(
    model: JwCampusViewModel,
    lastItem: JwRepairItem?,
    onDismiss: () -> Unit,
) {
    val types by model.repairTypes.collectAsStateWithLifecycle()
    val buildings by model.buildings.collectAsStateWithLifecycle()
    val rooms by model.rooms.collectAsStateWithLifecycle()
    val loading by model.pickerLoading.collectAsStateWithLifecycle()
    val busy by model.repairActionBusy.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val campuses = model.campuses
    var type by remember { mutableStateOf("") }
    var typeName by remember { mutableStateOf("") }
    var site by remember {
        mutableStateOf(
            lastItem?.takeIf { it.siteCode.isNotBlank() }?.let {
                JwSite(it.siteCode, it.siteName, it.campusCode, it.campusName, it.buildingCode, it.buildingName)
            }
        )
    }
    var phone by remember { mutableStateOf(lastItem?.phone.orEmpty()) }
    var desc by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    // 房间层级选择（校区 → 楼栋 → 房间）
    var pickerOpen by remember { mutableStateOf(false) }
    var campusCode by remember { mutableStateOf("") }
    var campusName by remember { mutableStateOf("") }
    var buildingCode by remember { mutableStateOf("") }
    var buildingName by remember { mutableStateOf("") }
    // 期望上门时间（滚轮选择）与故障图片
    var expectedTime by remember { mutableStateOf<Long?>(null) }
    var timePickerOpen by remember { mutableStateOf(false) }
    var attachments by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    val uploading by model.uploading.collectAsStateWithLifecycle()
    val timeFmt = remember { java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.CHINA) }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null && attachments.size < 6) {
            model.uploadRepairImage(uri) { ok, url, name, msg ->
                if (ok) {
                    attachments = attachments + (url to name)
                    Toast.makeText(context, "上传成功", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    LaunchedEffect(Unit) { model.loadRepairTypes() }
    ModalBottomSheet(
        onDismissRequest = {
            model.clearPicker()
            onDismiss()
        },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SHEET_BG,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp)
        ) {
            if (timePickerOpen) {
                WheelTimePickerContent(
                    initialMillis = expectedTime ?: System.currentTimeMillis(),
                    onCancel = { timePickerOpen = false },
                    onConfirm = {
                        expectedTime = it
                        timePickerOpen = false
                    },
                )
            } else if (pickerOpen) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("选择房间", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TEXT_MAIN, modifier = Modifier.weight(1f))
                    Text(
                        "返回",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = INDIGO,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                pickerOpen = false
                                model.clearPicker()
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                if (campusCode.isNotBlank()) {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            campusName,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = INDIGO,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(INDIGO.copy(alpha = 0.12f))
                                .clickable {
                                    // 回到校区选择
                                    campusCode = ""
                                    campusName = ""
                                    buildingCode = ""
                                    buildingName = ""
                                    model.clearPicker()
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                        if (buildingCode.isNotBlank()) {
                            Text(" › ", fontSize = 13.sp, color = TEXT_WEAK)
                            Text(
                                buildingName,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = INDIGO,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(INDIGO.copy(alpha = 0.12f))
                                    .clickable {
                                        buildingCode = ""
                                        buildingName = ""
                                        model.loadBuildings(campusCode)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
                when {
                    campusCode.isBlank() -> {
                        Text("选择校区", fontSize = 13.sp, color = TEXT_SUB, modifier = Modifier.padding(top = 10.dp))
                        campuses.forEach { (code, name) ->
                            PickerRow(name) {
                                campusCode = code
                                campusName = name
                                buildingCode = ""
                                buildingName = ""
                                model.loadBuildings(code)
                            }
                        }
                    }
                    buildingCode.isBlank() -> {
                        Text("选择楼栋", fontSize = 13.sp, color = TEXT_SUB, modifier = Modifier.padding(top = 10.dp))
                        if (loading) {
                            Text("正在加载楼栋…", fontSize = 12.sp, color = TEXT_WEAK, modifier = Modifier.padding(top = 10.dp))
                        } else if (buildings.isEmpty()) {
                            Text("该校区暂无楼栋数据", fontSize = 12.sp, color = TEXT_WEAK, modifier = Modifier.padding(top = 10.dp))
                        } else {
                            LazyColumn(Modifier.fillMaxWidth().height(320.dp)) {
                                items(buildings, key = { it.first }) { (code, name) ->
                                    PickerRow(name) {
                                        buildingCode = code
                                        buildingName = name
                                        model.loadBuildingRooms(code)
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        Text("选择房间", fontSize = 13.sp, color = TEXT_SUB, modifier = Modifier.padding(top = 10.dp))
                        if (loading) {
                            Text("正在加载房间…", fontSize = 12.sp, color = TEXT_WEAK, modifier = Modifier.padding(top = 10.dp))
                        } else if (rooms.isEmpty()) {
                            Text("该楼栋暂无房间数据", fontSize = 12.sp, color = TEXT_WEAK, modifier = Modifier.padding(top = 10.dp))
                        } else {
                            LazyColumn(Modifier.fillMaxWidth().height(320.dp)) {
                                items(rooms, key = { it.siteCode }) { r ->
                                    PickerRow(r.siteName, selected = site?.siteCode == r.siteCode) {
                                        site = JwSite(
                                            siteCode = r.siteCode,
                                            siteName = r.siteName,
                                            campusCode = campusCode,
                                            campusName = campusName,
                                            buildingCode = buildingCode,
                                            buildingName = buildingName,
                                        )
                                        pickerOpen = false
                                        model.clearPicker()
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Text("申请报修", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TEXT_MAIN)
                Spacer(Modifier.height(10.dp))
                Text("报修类型", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TEXT_SUB)
                LazyRow(
                    Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(types, key = { it.first }) { (v, label) ->
                        val active = v == type
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (active) INDIGO else CARD_SOFT)
                                .clickable { type = v; typeName = label }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Text(
                                label,
                                fontSize = 12.sp,
                                color = if (active) Color.White else TEXT_SUB,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("报修房间", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TEXT_SUB)
                site?.let { s ->
                    Text(
                        "${s.campusName} / ${s.buildingName} / ${s.siteName}",
                        fontSize = 13.sp,
                        color = TEXT_MAIN,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                } ?: Text(
                    "未选择房间",
                    fontSize = 12.sp,
                    color = TEXT_WEAK,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Spacer(Modifier.height(8.dp))
                PrimaryButton(
                    text = "选择房间",
                    modifier = Modifier.fillMaxWidth().height(42.dp),
                ) {
                    pickerOpen = true
                    error = null
                    // 默认从已有房间的校区开始，直接看楼栋列表
                    val cur = site
                    if (cur != null && cur.campusCode.isNotBlank()) {
                        campusCode = cur.campusCode
                        campusName = cur.campusName
                        buildingCode = ""
                        buildingName = ""
                        model.loadBuildings(cur.campusCode)
                    } else {
                        campusCode = ""
                        campusName = ""
                        buildingCode = ""
                        buildingName = ""
                        model.clearPicker()
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.filter { c -> c.isDigit() }.take(20) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("联系电话") },
                    singleLine = true,
                )
                Spacer(Modifier.height(12.dp))
                Text("期望上门时间", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TEXT_SUB)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(CARD_SOFT)
                        .clickable {
                            error = null
                            timePickerOpen = true
                        }
                        .padding(horizontal = 12.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        expectedTime?.let { timeFmt.format(java.util.Date(it)) } ?: "请选择期望上门时间",
                        fontSize = 13.sp,
                        color = if (expectedTime != null) TEXT_MAIN else TEXT_WEAK,
                        modifier = Modifier.weight(1f),
                    )
                    Text("›", fontSize = 18.sp, color = TEXT_WEAK)
                }
                Spacer(Modifier.height(12.dp))
                Text("故障描述", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TEXT_SUB)
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it.take(500) },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    placeholder = {
                        Text(
                            "请详细描述故障情况，如：宿舍某某位置灯不亮，某某位置的水管漏水等",
                            fontSize = 13.sp,
                            color = TEXT_WEAK,
                        )
                    },
                    minLines = 5,
                )
                Text(
                    "${desc.length}/500",
                    fontSize = 11.sp,
                    color = TEXT_WEAK,
                    textAlign = TextAlign.End,
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                )
                Spacer(Modifier.height(10.dp))
                Text("故障图片", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TEXT_SUB)
                Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (uploading || attachments.size >= 6) TEXT_WEAK else Color(0xFF4CAF50))
                            .clickable(enabled = !uploading && attachments.size < 6) {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (uploading) "上传中…" else "上传照片",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text("支持 jpg、png", fontSize = 11.sp, color = TEXT_WEAK)
                }
                if (attachments.isEmpty()) {
                    Text(
                        "暂无附件",
                        fontSize = 12.sp,
                        color = TEXT_WEAK,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(CARD_SOFT)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                } else {
                    attachments.forEachIndexed { idx, (_, name) ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(CARD_SOFT)
                                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                name,
                                fontSize = 12.sp,
                                color = TEXT_MAIN,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                "删除",
                                fontSize = 12.sp,
                                color = RED,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable {
                                        attachments = attachments.toMutableList().also { it.removeAt(idx) }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
                error?.let {
                    Text(it, color = RED, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                }
                Spacer(Modifier.height(12.dp))
                PrimaryButton(
                    text = if (busy) "提交中…" else "提交报修申请",
                    enabled = !busy && !uploading,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                ) {
                    val s = site
                    when {
                        type.isBlank() -> error = "请选择报修类型"
                        s == null -> error = "请先选择报修房间"
                        expectedTime == null -> error = "请选择期望上门时间"
                        desc.isBlank() -> error = "请填写故障描述"
                        else -> {
                            error = null
                            val exp = timeFmt.format(java.util.Date(expectedTime!!))
                            model.submitRepair(type, typeName, s, desc, phone, exp, attachments) { ok, msg ->
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                if (ok) onDismiss()
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 期望上门时间滚轮选择：年/月/日/时/分 五列上下滚动 */
@Composable
private fun WheelTimePickerContent(
    initialMillis: Long,
    onCancel: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    val cal = remember(initialMillis) {
        java.util.Calendar.getInstance().apply { timeInMillis = initialMillis }
    }
    val year0 = cal.get(java.util.Calendar.YEAR)
    val years = remember(year0) { (year0..year0 + 2).toList() }
    var year by remember { mutableStateOf(cal.get(java.util.Calendar.YEAR)) }
    var month by remember { mutableStateOf(cal.get(java.util.Calendar.MONTH) + 1) }
    var day by remember { mutableStateOf(cal.get(java.util.Calendar.DAY_OF_MONTH)) }
    var hour by remember { mutableStateOf(cal.get(java.util.Calendar.HOUR_OF_DAY)) }
    var minute by remember { mutableStateOf(cal.get(java.util.Calendar.MINUTE)) }
    val maxDay = remember(year, month) {
        java.util.Calendar.getInstance().apply { set(year, month - 1, 1) }
            .getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
    }
    LaunchedEffect(maxDay) { if (day > maxDay) day = maxDay }
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "取消",
                fontSize = 15.sp,
                color = TEXT_SUB,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onCancel)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
            Text(
                "选择期望时间",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = TEXT_MAIN,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            Text(
                "完成",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = INDIGO,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable {
                        val c = java.util.Calendar.getInstance().apply {
                            set(year, month - 1, day.coerceAtMost(maxDay), hour, minute, 0)
                            set(java.util.Calendar.MILLISECOND, 0)
                        }
                        onConfirm(c.timeInMillis)
                    }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(CARD_SOFT)
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WheelColumn(
                labels = years.map { it.toString() },
                initialIndex = years.indexOf(year).coerceAtLeast(0),
                onSelected = { year = years[it] },
                modifier = Modifier.weight(1.6f),
            )
            WheelColumn(
                labels = (1..12).map { "%02d".format(it) },
                initialIndex = (month - 1).coerceAtLeast(0),
                onSelected = { month = it + 1 },
                modifier = Modifier.weight(1f),
            )
            key(maxDay) {
                WheelColumn(
                    labels = (1..maxDay).map { "%02d".format(it) },
                    initialIndex = (day - 1).coerceIn(0, (maxDay - 1).coerceAtLeast(0)),
                    onSelected = { day = it + 1 },
                    modifier = Modifier.weight(1f),
                )
            }
            WheelColumn(
                labels = (0..23).map { "%02d".format(it) },
                initialIndex = hour.coerceIn(0, 23),
                onSelected = { hour = it },
                modifier = Modifier.weight(1f),
            )
            WheelColumn(
                labels = (0..59).map { "%02d".format(it) },
                initialIndex = minute.coerceIn(0, 59),
                onSelected = { minute = it },
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "%d-%02d-%02d %02d:%02d".format(year, month, day.coerceAtMost(maxDay), hour, minute),
            fontSize = 12.sp,
            color = TEXT_WEAK,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun WheelColumn(
    labels: List<String>,
    initialIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state = rememberLazyListState(
        initialFirstVisibleItemIndex = initialIndex.coerceIn(0, (labels.size - 1).coerceAtLeast(0))
    )
    val fling = rememberSnapFlingBehavior(lazyListState = state)
    val selected by remember {
        derivedStateOf {
            state.firstVisibleItemIndex.coerceIn(0, (labels.size - 1).coerceAtLeast(0))
        }
    }
    LaunchedEffect(selected) { onSelected(selected) }
    LazyColumn(
        state = state,
        flingBehavior = fling,
        modifier = modifier.height(160.dp),
        contentPadding = PaddingValues(vertical = 60.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items(labels.size, key = { it }) { idx ->
            val isSel = idx == selected
            Box(Modifier.height(40.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    labels[idx],
                    fontSize = if (isSel) 20.sp else 16.sp,
                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                    color = if (isSel) TEXT_MAIN else TEXT_WEAK,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RepairDetailSheet(
    model: JwCampusViewModel,
    detailId: Long,
    detail: JwRepairDetail?,
    loading: Boolean,
    busy: Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var noteText by remember { mutableStateOf("") }
    var rating by remember { mutableStateOf(0) }
    var comment by remember { mutableStateOf("") }
    var cancelReason by remember { mutableStateOf("") }
    var showCancel by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(detail?.id, detail?.rating) {
        detail?.let {
            if (it.rating > 0) {
                rating = it.rating
                comment = it.comment
            }
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SHEET_BG,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("报修详情", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TEXT_MAIN, modifier = Modifier.weight(1f))
                detail?.let { d ->
                    val c = when (d.status) {
                        2 -> GREEN
                        1 -> BLUE
                        0 -> AMBER
                        else -> TEXT_SUB
                    }
                    Pill(d.statusText, c)
                }
            }
            if (loading || detail == null) {
                if (loading) {
                    Text("正在加载详情…", fontSize = 13.sp, color = TEXT_SUB, modifier = Modifier.padding(top = 16.dp))
                } else {
                    Text("详情加载失败", fontSize = 13.sp, color = RED, modifier = Modifier.padding(top = 16.dp))
                    Spacer(Modifier.height(8.dp))
                    PrimaryButton("重试") { model.loadRepairDetail(detailId) }
                }
            } else {
                InfoRow("报修类型", detail.type)
                InfoRow("报修地点", listOf(detail.campus, detail.address).filter { it.isNotBlank() }.joinToString(" "))
                InfoRow("故障描述", detail.desc)
                InfoRow("报修时间", detail.reportTime)
                InfoRow("期望上门", detail.expectedTime)
                InfoRow("报修人", listOf(detail.applicant, detail.phone).filter { it.isNotBlank() }.joinToString(" "))
                InfoRow("接单时间", detail.acceptTime)
                InfoRow("维修人员", listOf(detail.worker, detail.workerPhone).filter { it.isNotBlank() }.joinToString(" "))
                InfoRow("处理说明", detail.workNote)
                InfoRow("完成时间", detail.finishTime)
                InfoRow("使用材料", detail.material)
                if (detail.materials.isNotEmpty()) {
                    detail.materials.forEach { m ->
                        Text("· $m", fontSize = 12.sp, color = TEXT_SUB, modifier = Modifier.padding(top = 2.dp))
                    }
                }
                if (detail.notes.isNotEmpty()) {
                    Text("追加记录", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TEXT_MAIN, modifier = Modifier.padding(top = 10.dp))
                    detail.notes.forEach { n ->
                        Column(Modifier.padding(top = 4.dp)) {
                            Text("${n.user} ${n.time}", fontSize = 11.sp, color = TEXT_WEAK)
                            Text(n.note, fontSize = 12.sp, color = TEXT_SUB)
                        }
                    }
                }
                if (detail.rating > 0) {
                    Text(
                        "我的评价：${"★".repeat(detail.rating)}${"☆".repeat((5 - detail.rating).coerceAtLeast(0))}",
                        fontSize = 13.sp,
                        color = AMBER,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                    if (detail.comment.isNotBlank()) {
                        Text(detail.comment, fontSize = 12.sp, color = TEXT_SUB, modifier = Modifier.padding(top = 2.dp))
                    }
                }

                // 追加说明
                Spacer(Modifier.height(12.dp))
                Text("追加说明", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TEXT_MAIN)
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    label = { Text("补充故障说明或新情况") },
                    minLines = 2,
                )
                Spacer(Modifier.height(8.dp))
                PrimaryButton("追加说明", enabled = !busy, modifier = Modifier.fillMaxWidth().height(44.dp)) {
                    if (noteText.isBlank()) {
                        error = "请填写追加内容"
                    } else {
                        error = null
                        model.appendRepairNote(detail.id, noteText) { ok, msg ->
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            if (ok) noteText = ""
                        }
                    }
                }

                // 已完工：评价
                if (detail.status == 2) {
                    Spacer(Modifier.height(14.dp))
                    Text("服务评价", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TEXT_MAIN)
                    Row(Modifier.padding(top = 4.dp)) {
                        (1..5).forEach { i ->
                            Text(
                                if (i <= rating) "★" else "☆",
                                fontSize = 26.sp,
                                color = AMBER,
                                modifier = Modifier
                                    .clickable { rating = i }
                                    .padding(end = 6.dp),
                            )
                        }
                    }
                    OutlinedTextField(
                        value = comment,
                        onValueChange = { comment = it },
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        label = { Text("评价内容（可选）") },
                        singleLine = true,
                    )
                    Spacer(Modifier.height(8.dp))
                    PrimaryButton(
                        if (detail.rating > 0) "修改评价" else "提交评价",
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                    ) {
                        if (rating !in 1..5) {
                            error = "请选择 1 至 5 星评价"
                        } else {
                            error = null
                            model.evaluateRepair(detail.id, rating, comment) { ok, msg ->
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }

                // 待处理且本人：撤销
                if (detail.status == 0 && detail.isOwner) {
                    Spacer(Modifier.height(14.dp))
                    if (!showCancel) {
                        PrimaryButton("撤销报修", enabled = !busy, color = RED, modifier = Modifier.fillMaxWidth().height(44.dp)) {
                            showCancel = true
                        }
                    } else {
                        OutlinedTextField(
                            value = cancelReason,
                            onValueChange = { cancelReason = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("撤销说明") },
                            singleLine = true,
                        )
                        Spacer(Modifier.height(8.dp))
                        PrimaryButton("确认撤销", enabled = !busy, color = RED, modifier = Modifier.fillMaxWidth().height(44.dp)) {
                            if (cancelReason.isBlank()) {
                                error = "请填写撤销说明"
                            } else {
                                error = null
                                model.cancelRepair(detail.id, cancelReason) { ok, msg ->
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    if (ok) showCancel = false
                                }
                            }
                        }
                    }
                }
                error?.let {
                    Text(it, color = RED, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
    }
}

// ==================== 2. 日常成绩查询 ====================

@Composable
fun JwDailyScorePage(
    headerModifier: Modifier = Modifier,
    onMenuClick: (() -> Unit)? = null,
    model: JwCampusViewModel = viewModel(),
) {
    val state by model.daily.collectAsStateWithLifecycle()
    val semesters by model.semesters.collectAsStateWithLifecycle()
    val selected by model.selectedSemester.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { model.loadDailyScores() }
    val filtered = state.items.filter { item ->
        val q = query.trim()
        (q.isBlank() || item.course.contains(q, true) || item.itemName.contains(q, true) || item.teacher.contains(q, true)) &&
            (filter.isBlank() || (filter == "pass" && item.pass) || (filter == "fail" && !item.pass))
    }
    PageList {
        item {
            JwPageHeader(
                title = "日常成绩查询",
                subtitle = "过程性考核成绩（实践/作业/测验等）",
                headerModifier = headerModifier,
                onMenuClick = onMenuClick,
                loading = state.loading,
                onRefresh = { model.loadDailyScores(force = true) },
            )
        }
        item { SemesterRow(semesters, selected) { model.selectSemester(it) } }
        if (state.error != null && state.items.isEmpty()) {
            item { StateCard("加载失败：${state.error}", "重试") { model.loadDailyScores(force = true) } }
        } else if (state.loading && !state.loaded) {
            item { StateCard("正在加载日常成绩…") }
        } else if (state.items.isEmpty()) {
            item { StateCard("该学期暂无日常成绩记录") }
        } else {
            item {
                JwCard {
                    Row(Modifier.fillMaxWidth()) {
                        StatCell("任务数", "${state.rws}", modifier = Modifier.weight(1f))
                        StatCell("已出成绩", "${state.cjs}", modifier = Modifier.weight(1f))
                        StatCell("平均分", state.pjf.ifBlank { "-" }, INDIGO, Modifier.weight(1f))
                        StatCell("不及格", "${state.bjgs}", if (state.bjgs > 0) RED else TEXT_MAIN, Modifier.weight(1f))
                    }
                }
            }
            item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("搜索课程 / 项目 / 教师", fontSize = 13.sp) },
                        singleLine = true,
                    )
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("" to "全部", "pass" to "通过", "fail" to "不及格").forEach { (v, label) ->
                            val active = filter == v
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (active) INDIGO else CARD)
                                    .clickable { filter = v }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text(label, fontSize = 12.sp, color = if (active) Color.White else TEXT_SUB, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                            }
                        }
                    }
                }
            }
            if (filtered.isEmpty()) {
                item { StateCard("没有匹配的成绩记录") }
            } else {
                items(filtered, key = { "${it.course}|${it.itemName}|${it.scoreType}|${it.submitTime}" }) { item ->
                    JwCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    item.course.ifBlank { "未知课程" },
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TEXT_MAIN,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (item.scoreType.isNotBlank()) {
                                    Text(
                                        item.scoreType,
                                        fontSize = 11.sp,
                                        color = TEXT_WEAK,
                                        modifier = Modifier.padding(top = 2.dp),
                                    )
                                }
                            }
                            Text(
                                item.score.ifBlank { "-" },
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (item.pass) GREEN else RED,
                            )
                        }
                        if (item.itemName.isNotBlank()) {
                            Text(
                                item.itemName,
                                fontSize = 13.sp,
                                color = TEXT_SUB,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        InfoRow("绩点", item.gpa)
                        if (item.credit.isNotBlank() && item.credit != "0") InfoRow("学分", item.credit)
                        InfoRow("课程性质", item.courseNature)
                        InfoRow("指导教师", item.teacher)
                        InfoRow("考核时间", item.examTime)
                        InfoRow("提交时间", item.submitTime)
                        InfoRow("班级", item.className)
                    }
                }
            }
        }
    }
}

// ==================== 3. 总评成绩查询 ====================

@Composable
fun JwTotalScorePage(
    headerModifier: Modifier = Modifier,
    onMenuClick: (() -> Unit)? = null,
    model: JwCampusViewModel = viewModel(),
) {
    val state by model.total.collectAsStateWithLifecycle()
    val semesters by model.semesters.collectAsStateWithLifecycle()
    val selected by model.selectedSemester.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { model.loadTotalScores() }
    val filtered = state.items.filter { item ->
        val q = query.trim()
        (q.isBlank() || item.course.contains(q, true) || item.teacher.contains(q, true)) &&
            (filter.isBlank() || (filter == "pass" && item.pass) || (filter == "fail" && !item.pass))
    }
    PageList {
        item {
            JwPageHeader(
                title = "总评成绩查询",
                subtitle = "课程总评成绩、绩点与学分",
                headerModifier = headerModifier,
                onMenuClick = onMenuClick,
                loading = state.loading,
                onRefresh = { model.loadTotalScores(force = true) },
            )
        }
        item { SemesterRow(semesters, selected) { model.selectSemester(it) } }
        if (state.error != null && state.items.isEmpty()) {
            item { StateCard("加载失败：${state.error}", "重试") { model.loadTotalScores(force = true) } }
        } else if (state.loading && !state.loaded) {
            item { StateCard("正在加载总评成绩…") }
        } else if (state.items.isEmpty()) {
            item { StateCard("该学期暂无总评成绩记录") }
        } else {
            item {
                JwCard {
                    Row(Modifier.fillMaxWidth()) {
                        StatCell("任务数", "${state.rws}", modifier = Modifier.weight(1f))
                        StatCell("平均分", state.pjf.ifBlank { "-" }, INDIGO, Modifier.weight(1f))
                        StatCell("平均绩点", state.pjjd.ifBlank { "-" }, INDIGO, Modifier.weight(1f))
                        StatCell("总学分", state.xf.ifBlank { "-" }, modifier = Modifier.weight(1f))
                    }
                    if (state.bjgs > 0) {
                        Text(
                            "不及格 ${state.bjgs} 门",
                            fontSize = 11.sp,
                            color = RED,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                    }
                }
            }
            item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("搜索课程 / 教师", fontSize = 13.sp) },
                        singleLine = true,
                    )
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("" to "全部", "pass" to "通过", "fail" to "不及格").forEach { (v, label) ->
                            val active = filter == v
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (active) INDIGO else CARD)
                                    .clickable { filter = v }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text(label, fontSize = 12.sp, color = if (active) Color.White else TEXT_SUB, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                            }
                        }
                    }
                }
            }
            if (filtered.isEmpty()) {
                item { StateCard("没有匹配的成绩记录") }
            } else {
                items(filtered, key = { "${it.course}|${it.nature}|${it.scoreKind}|${it.submitTime}|${it.teacher}" }) { item ->
                    JwCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    item.course.ifBlank { "未知课程" },
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TEXT_MAIN,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(
                                    Modifier.padding(top = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (item.nature.isNotBlank()) Pill(item.nature, INDIGO)
                                    if (item.scoreKind.isNotBlank()) Pill(item.scoreKind, BLUE)
                                }
                            }
                            Text(
                                item.score.ifBlank { "-" },
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (item.pass) GREEN else RED,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        InfoRow("绩点", item.gpa)
                        if (item.credit.isNotBlank()) InfoRow("学分", item.credit)
                        InfoRow("指导教师", item.teacher)
                        InfoRow("提交时间", item.submitTime)
                        InfoRow("班级", item.className)
                    }
                }
            }
        }
    }
}

// ==================== 4. 我的考勤 ====================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JwAttendancePage(
    headerModifier: Modifier = Modifier,
    onMenuClick: (() -> Unit)? = null,
    model: JwCampusViewModel = viewModel(),
) {
    val state by model.attendance.collectAsStateWithLifecycle()
    val semesters by model.semesters.collectAsStateWithLifecycle()
    val selected by model.selectedSemester.collectAsStateWithLifecycle()
    val busy by model.repairActionBusy.collectAsStateWithLifecycle()
    var picked by remember { mutableStateOf<JwAttendanceItem?>(null) }
    var applyReason by remember { mutableStateOf("") }
    var applyError by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    LaunchedEffect(Unit) { model.loadAttendance() }
    PageList {
        item {
            JwPageHeader(
                title = "我的考勤",
                subtitle = "课堂考勤记录与出勤统计",
                headerModifier = headerModifier,
                onMenuClick = onMenuClick,
                loading = state.loading,
                onRefresh = { model.loadAttendance(force = true) },
            )
        }
        item { SemesterRow(semesters, selected) { model.selectSemester(it) } }
        if (state.error != null && state.items.isEmpty()) {
            item { StateCard("加载失败：${state.error}", "重试") { model.loadAttendance(force = true) } }
        } else if (state.loading && !state.loaded) {
            item { StateCard("正在加载考勤记录…") }
        } else if (state.items.isEmpty()) {
            item { StateCard("该学期暂无考勤记录") }
        } else {
            val total = state.items.size
            val normal = state.items.count { it.statusName == "出勤" }
            val late = state.items.count { it.statusName == "迟到" || it.statusName == "早退" }
            val leave = state.items.count { it.statusName == "请假" }
            val absent = state.items.count { it.statusName == "旷课" }
            val rate = if (total > 0) ((normal + late) * 1000 / total) / 10.0 else 0.0
            item {
                JwCard {
                    Row(Modifier.fillMaxWidth()) {
                        StatCell("总记录", "$total", modifier = Modifier.weight(1f))
                        StatCell("出勤", "$normal", GREEN, Modifier.weight(1f))
                        StatCell("迟到/早退", "$late", AMBER, Modifier.weight(1f))
                        StatCell("请假", "$leave", BLUE, Modifier.weight(1f))
                        StatCell("旷课", "$absent", if (absent > 0) RED else TEXT_MAIN, Modifier.weight(1f))
                    }
                    Text(
                        "出勤率 ${((rate * 10).roundToInt() / 10.0)}%",
                        fontSize = 11.sp,
                        color = TEXT_WEAK,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
            }
            items(state.items, key = { it.id }) { item ->
                JwCard(modifier = Modifier.clickable {
                    picked = item
                    applyReason = ""
                    applyError = null
                }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                item.course.ifBlank { "未知课程" },
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = TEXT_MAIN,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                listOf(
                                    item.date,
                                    if (item.period.isNotBlank()) "第${item.period}节" else "",
                                    if (item.week > 0) "第${item.week}周" else "",
                                ).filter { it.isNotBlank() }.joinToString(" · "),
                                fontSize = 11.sp,
                                color = TEXT_WEAK,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        val statusColor = when (item.statusName) {
                            "出勤" -> GREEN
                            "迟到", "早退" -> AMBER
                            "旷课" -> RED
                            "请假" -> BLUE
                            else -> TEXT_SUB
                        }
                        Pill(item.statusName, statusColor)
                    }
                    Spacer(Modifier.height(4.dp))
                    InfoRow("任课教师", item.teacher)
                    InfoRow("打卡时间", item.checkTime)
                    InfoRow("备注", item.remark)
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (item.statusName != "出勤") {
                            Text("点击可申请补课 ›", fontSize = 11.sp, color = AMBER, modifier = Modifier.weight(1f))
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                        Text("查看详情 ›", fontSize = 11.sp, color = INDIGO)
                    }
                }
            }
        }
    }
    val item = picked
    if (item != null) {
        ModalBottomSheet(
            onDismissRequest = { picked = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SHEET_BG,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("考勤详情", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TEXT_MAIN, modifier = Modifier.weight(1f))
                    val statusColor = when (item.statusName) {
                        "出勤" -> GREEN
                        "迟到", "早退" -> AMBER
                        "旷课" -> RED
                        "请假" -> BLUE
                        else -> TEXT_SUB
                    }
                    Pill(item.statusName, statusColor)
                }
                Spacer(Modifier.height(6.dp))
                InfoRow("课程名称", item.course)
                InfoRow("上课日期", item.date)
                InfoRow("节次", if (item.period.isNotBlank()) "第${item.period}节" else "")
                InfoRow("周次", if (item.week > 0) "第${item.week}周" else "")
                InfoRow("任课教师", item.teacher)
                InfoRow("打卡时间", item.checkTime)
                InfoRow("备注", item.remark)
                if (item.statusName != "出勤") {
                    Spacer(Modifier.height(12.dp))
                    Text("非出勤补课申请", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TEXT_MAIN)
                    if (state.kqsqts.isNotBlank()) {
                        Text(
                            "非出勤记录可在 ${state.kqsqts} 天内申请补课",
                            fontSize = 11.sp,
                            color = TEXT_WEAK,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    OutlinedTextField(
                        value = applyReason,
                        onValueChange = { applyReason = it },
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        label = { Text("申请原因") },
                        minLines = 2,
                    )
                    applyError?.let {
                        Text(it, color = RED, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                    PrimaryButton("提交补课申请", enabled = !busy, modifier = Modifier.fillMaxWidth().height(44.dp)) {
                        if (applyReason.isBlank()) {
                            applyError = "请填写申请原因"
                        } else {
                            applyError = null
                            model.applyAttendanceMakeup(item.id, applyReason) { ok, msg ->
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                if (ok) {
                                    applyReason = ""
                                    picked = null
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==================== 5. 我的德育分 ====================

@Composable
fun JwMoralEduPage(
    headerModifier: Modifier = Modifier,
    onMenuClick: (() -> Unit)? = null,
    model: JwCampusViewModel = viewModel(),
) {
    val state by model.moralEdu.collectAsStateWithLifecycle()
    val semesters by model.semesters.collectAsStateWithLifecycle()
    val selected by model.selectedSemester.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { model.loadMoralEdu() }
    PageList {
        item {
            JwPageHeader(
                title = "我的德育分",
                subtitle = "德育测评分、综测分与明细记录",
                headerModifier = headerModifier,
                onMenuClick = onMenuClick,
                loading = state.loading,
                onRefresh = { model.loadMoralEdu(force = true) },
            )
        }
        item { SemesterRow(semesters, selected) { model.selectSemester(it) } }
        if (state.error != null && state.items.isEmpty()) {
            item { StateCard("加载失败：${state.error}", "重试") { model.loadMoralEdu(force = true) } }
        } else if (state.loading && !state.loaded) {
            item { StateCard("正在加载德育分…") }
        } else if (state.items.isEmpty()) {
            item { StateCard("该学期暂无德育分记录") }
        } else {
            items(state.items, key = { it.id }) { item ->
                JwCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("德育分", fontSize = 12.sp, color = TEXT_WEAK)
                            Text(
                                item.score,
                                fontSize = 34.sp,
                                fontWeight = FontWeight.Bold,
                                color = INDIGO,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Pill(
                                if (item.rank > 0) "德育排名 第${item.rank}名" else "暂无德育排名",
                                if (item.rank > 0) AMBER else TEXT_SUB,
                            )
                            if (item.recordTime.isNotBlank()) {
                                Text(
                                    item.recordTime,
                                    fontSize = 11.sp,
                                    color = TEXT_WEAK,
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth()) {
                        StatCell("自评分", item.selfScore.ifBlank { "-" }, modifier = Modifier.weight(1f))
                        StatCell("互评分", item.mutualScore.ifBlank { "-" }, modifier = Modifier.weight(1f))
                        StatCell("活动分", item.activityScore.ifBlank { "-" }, GREEN, Modifier.weight(1f))
                        StatCell("明细分", item.detailScore.ifBlank { "-" }, modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    InfoRow("德育加分", item.compensateScore.takeIf { it != "0.00" }.orEmpty())
                    InfoRow("综测分", item.comprehensiveScore)
                    InfoRow("综测排名", if (item.comprehensiveRank > 0) "第${item.comprehensiveRank}名" else "")
                    InfoRow("年级分", item.gradeScore)
                    InfoRow("年级排名", if (item.gradeRank > 0) "第${item.gradeRank}名" else "")
                    InfoRow("必修成绩分", item.requiredScore)
                    InfoRow("必修排名", if (item.requiredRank > 0) "第${item.requiredRank}名" else "")
                    InfoRow("奖学金等级", item.scholarshipLevel)
                    InfoRow("操作人", item.operatorName)
                }
            }
            item {
                Text(
                    "德育明细记录（${state.recordTotal}）",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = InkDark,
                    modifier = Modifier.padding(horizontal = 18.dp).padding(top = 4.dp),
                )
            }
            if (state.records.isEmpty()) {
                item { StateCard("暂无德育明细记录") }
            } else {
                items(state.records, key = { it.id }) { rec ->
                    JwCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    rec.title,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TEXT_MAIN,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (rec.type.isNotBlank()) {
                                    Text(rec.type, fontSize = 11.sp, color = TEXT_WEAK, modifier = Modifier.padding(top = 2.dp))
                                }
                            }
                            if (rec.score.isNotBlank()) {
                                Pill(rec.score, GREEN)
                            }
                        }
                        InfoRow("登记时间", rec.time)
                        InfoRow("备注", rec.remark)
                    }
                }
            }
        }
    }
}
