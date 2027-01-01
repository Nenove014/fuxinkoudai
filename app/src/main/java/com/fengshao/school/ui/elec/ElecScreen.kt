package com.fengshao.school.ui.elec
import com.fengshao.school.i18n.I18n
import com.fengshao.school.R

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Schedule
import com.fengshao.school.ui.glass.LiquidButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.fengshao.school.ui.glass.LiquidOutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import com.fengshao.school.i18n.Text
import com.fengshao.school.ui.glass.LiquidTextButton
import com.fengshao.school.ui.glass.LogoutConfirmTextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.widget.Toast
import com.fengshao.school.data.local.ElecDayUsage
import com.fengshao.school.data.local.ElecUsageStats
import com.fengshao.school.ui.glass.liquidGlassPanel
import com.fengshao.school.ui.theme.CardWhite
import com.fengshao.school.ui.theme.InkDark
import com.fengshao.school.ui.theme.InkGray
import com.fengshao.school.ui.theme.InkMid
import com.fengshao.school.ui.theme.IsDark
import com.fengshao.school.ui.theme.ServiceWash
import com.fengshao.school.ui.service.LifeCard
import com.fengshao.school.ui.service.LifePage
import com.fengshao.school.ui.service.ServiceMessage
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.window.Dialog
import java.text.SimpleDateFormat
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 校园电费（完美校园云缴费 · 支付宝小程序同款网关）。
 *
 * 宿舍电费由学校云缴费服务托管，本页面采用原生 Compose 呈现。
 *
 * 流程：登录（支持验证码/密码）→ 选房间（楼栋→楼层→房间）→ 显示电量。
 */
@Composable
fun ElecScreen(model: ElecViewModel = viewModel(), embedded: Boolean = false, background: android.graphics.Bitmap? = null, backgroundLive: String? = null, backgroundFit: String = "crop", backgroundAlpha: Float = 0.85f) {
    val s by model.state.collectAsStateWithLifecycle()
    // 统一可滚动：电量卡片下方现在还有用电统计与柱状图，小屏也能完整滑动查看
    val pageScroll = rememberScrollState()
    // 切到选房间/充值面板、选完房间回到电量卡时自动回到顶部，避免停在旧滚动位置
    LaunchedEffect(s.picking, s.recharging) {
        pageScroll.scrollTo(0)
    }
    LifePage(
        embedded = embedded,
        scroll = true,
        scrollState = pageScroll,
        title = I18n.t(R.string.i18n_0176),
        subtitle = I18n.t(R.string.i18n_0206),
        background = background,
        backgroundLive = backgroundLive,
        backgroundFit = backgroundFit,
        backgroundAlpha = backgroundAlpha,
        actions = {
            // 历史清单入口（本地 AES 加密留痕）
            if (s.loggedIn) {
                LiquidTextButton(onClick = model::openHistory) {
                    Text(
                        I18n.t(R.string.i18n_0207),
                        color = ServiceWash.ink,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        },
    ) {
        if (!s.loggedIn) {
            ElecLogin(s, model)
        } else if (s.picking) {
            // 房间选择器：楼栋 → 楼层 → 房间 逐级下钻
            RoomPicker(s, model)
        } else if (s.recharging) {
            // 充值面板：金额选择 + 三渠道支付
            RechargePanel(s, model)
        } else if (!s.hasRoom) {
            // 已登录但还没选房间：引导去选（仅首次；选过之后 roomVerify 持久化，
            // 下次进本页直接走下面的电量卡片，并由 init 自动刷新出当前房间电量）
            LifeCard {
                Text(I18n.t(R.string.i18n_0208), fontSize = 21.sp, fontWeight = FontWeight.Bold, color = InkDark)
                Spacer(Modifier.height(8.dp))
                Text(I18n.t(R.string.i18n_0209),
                    color = InkGray, fontSize = 13.sp)
                Spacer(Modifier.height(18.dp))
                LiquidButton(
                    onClick = model::openPicker,
                    enabled = !s.busy,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ServiceWash.action, contentColor = Color.White,
                    ),
                ) {
                    if (s.busy) CircularProgressIndicator(
                        Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White,
                    ) else Text(I18n.t(R.string.i18n_0210), fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(I18n.tri("账号 ${s.phone}", "Account ${s.phone}", "บัญชี ${s.phone}"), fontSize = 12.sp, color = InkGray)
                    LogoutConfirmTextButton(text = I18n.t(R.string.i18n_0211), fontSize = 12.sp, color = InkGray, onConfirm = model::logout)
                }
                if (s.message != null) {
                    Spacer(Modifier.height(8.dp))
                    ServiceMessage(s.message, s.error, retry = false, busy = s.busy)
                }
            }
        } else {
            // 已登录且已选房间：电量卡片 + 用电统计（参考新版样式）
            ElecQuantitySection(s, model)
        }
        if (s.historyDialog) {
            ElecHistoryDialog(s, model)
        }
    }
}

/**
 * 已选房间后的电费主视图：
 * 剩余电量 + 「数据截至 MM/dd HH:mm」+ 可用天数 / 本月已用两张小卡 + 近 7 天可滑动柱状图 + 充值入口。
 */
@Composable
private fun ElecQuantitySection(s: ElecUiState, model: ElecViewModel) {
    val stats = s.usage
    val updatedAt = if (stats.latestAt > 0) stats.latestAt else s.updatedAt
    val timeText = if (updatedAt > 0) {
        SimpleDateFormat("MM/dd HH:mm", Locale.CHINA).format(Date(updatedAt))
    } else I18n.t(R.string.i18n_0212)
    val low = s.quantity.isNotBlank() && s.quantity.toDoubleOrNull()?.let { it <= 5.0 } == true
    val devMode = com.fengshao.school.data.local.FullMode.isFullMode()

    LifeCard {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(I18n.t(R.string.i18n_0029), fontSize = 15.sp, color = InkMid)
                val room = s.roomDesc.ifBlank { s.roomVerify }
                if (room.isNotBlank()) {
                    Text(" · $room", fontSize = 12.sp, color = InkGray, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            }
            LiquidTextButton(onClick = model::refresh, enabled = !s.busy) {
                Text(if (s.busy) I18n.t(R.string.i18n_0213) else I18n.t(R.string.i18n_0214), fontSize = 13.sp, color = ServiceWash.action)
            }
        }
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                s.quantity.ifBlank { "--" },
                fontSize = 46.sp,
                fontWeight = FontWeight.Bold,
                color = if (low) Color(0xFFD64545) else InkDark,
            )
            Spacer(Modifier.size(6.dp))
            Text(s.unit.ifBlank { I18n.t(R.string.i18n_0019) }, fontSize = 18.sp, color = InkMid)
        }
        Spacer(Modifier.height(8.dp))
        Surface(shape = RoundedCornerShape(50), color = ServiceWash.soft) {
            Row(
                Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Outlined.Schedule, null, tint = ServiceWash.ink, modifier = Modifier.size(14.dp))
                Text(I18n.tri("数据截至 $timeText", "As of $timeText", "ข้อมูล ณ $timeText"), fontSize = 12.sp, color = ServiceWash.ink)
            }
        }
        if (s.message != null) {
            Spacer(Modifier.height(8.dp))
            ServiceMessage(s.message, s.error, retry = s.error, busy = s.busy, onRetry = model::refresh)
        }
    }

    // 两张小卡：可用天数 / 本月已用
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val daysLeft = stats.daysLeft
        val daysValue = when {
            daysLeft == null -> "--"
            daysLeft < 1.0 -> "<1"
            else -> daysLeft.roundToInt().coerceAtMost(99).toString()
        }
        ElecStatCard(
            modifier = Modifier.weight(1f),
            value = daysValue,
            unit = if (daysLeft != null) I18n.t(R.string.i18n_0215) else "",
            label = I18n.t(R.string.i18n_0216),
        )
        ElecStatCard(
            modifier = Modifier.weight(1f),
            value = stats.monthUsed?.let { "%.2f".format(it) } ?: "--",
            unit = if (stats.monthUsed != null) I18n.t(R.string.i18n_0019) else "",
            label = I18n.t(R.string.i18n_0217),
        )
    }

    ElecUsageChartCard(stats)

    if (devMode) {
        LiquidButton(
            onClick = model::openRecharge,
            enabled = !s.busy,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.White, contentColor = ServiceWash.action,
            ),
        ) {
            Text(I18n.t(R.string.i18n_0218), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    } else {
        // 普通用户：充值通道暂不可用，置灰按钮并弹 Toast 提示
        val toastCtx = androidx.compose.ui.platform.LocalContext.current
        LiquidButton(
            onClick = {
                android.widget.Toast.makeText(
                    toastCtx,
                    I18n.tri("充值电费暂不可用", "Electricity recharge is unavailable", "การเติมค่าไฟฟ้ายังใช้ไม่ได้"),
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
            },
            enabled = true,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (IsDark) Color(0xFF2C2C33) else Color(0xFFE6E6EC),
                contentColor = if (IsDark) Color(0x99FFFFFF) else Color(0xFF9B9BA3),
            ),
        ) {
            Text(
                I18n.tri("充值电费（暂不可用）", "Recharge (Unavailable)", "เติมค่าไฟ (ไม่พร้อมใช้งาน)"),
                fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            )
        }
    }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LiquidTextButton(onClick = model::openPicker, enabled = !s.busy) {
            Text(I18n.t(R.string.i18n_0219), fontSize = 13.sp, color = InkGray)
        }
        LogoutConfirmTextButton(text = I18n.t(R.string.i18n_0211), enabled = !s.busy, fontSize = 13.sp, color = InkGray, onConfirm = model::logout)
    }
}

@Composable
private fun ElecStatCard(modifier: Modifier, value: String, unit: String, label: String) {
    val surfaceAlpha = com.fengshao.school.ui.components.LocalPageSurfaceAlpha.current
    Column(
        modifier.liquidGlassPanel(
            shape = RoundedCornerShape(22.dp),
            tintAlpha = surfaceAlpha.coerceIn(0.55f, 1f),
        ).padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = InkDark)
            if (unit.isNotBlank()) {
                Spacer(Modifier.size(4.dp))
                Text(unit, fontSize = 13.sp, color = InkMid, modifier = Modifier.padding(bottom = 3.dp))
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(label, fontSize = 12.sp, color = InkGray)
    }
}

/** 用电统计卡片：右上角 7天/30天 切换；7 天用柱状图，30 天用日历热力图 */
@Composable
private fun ElecUsageChartCard(stats: ElecUsageStats) {
    var range by rememberSaveable { mutableStateOf(7) }
    val tri = com.fengshao.school.i18n.I18n
    LifeCard {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val avg = (if (range == 30) stats.avg30 else stats.avg7)?.let { "%.2f".format(it) } ?: "--"
            Text(
                if (range == 30) {
                    tri.tri("近 30 日均量 $avg 度", "30-day avg $avg kWh", "เฉลี่ย 30 วัน $avg หน่วย")
                } else {
                    tri.tri("近 7 日均量 $avg 度", "7-day avg $avg kWh", "เฉลี่ย 7 วัน $avg หน่วย")
                },
                fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = InkDark,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
            UsageRangeToggle(range) { range = it }
        }
        Spacer(Modifier.height(10.dp))
        val emptyHint = if (range == 30) {
            tri.tri(
                "暂无近 30 天用电数据。电量每次刷新（或后台每 6 小时巡检）都会记一条读数，积累两天后即可生成日历热力图与可用天数。",
                "No usage data for the last 30 days yet. Each refresh (or 6-hour background check) records a reading; after two days the calendar heatmap and days left will appear.",
                "ยังไม่มีข้อมูลการใช้ไฟฟ้า 30 วัน ระบบจะบันทึกค่าทุกครั้งที่รีเฟรช (หรือทุก 6 ชั่วโมงเบื้องหลัง) สะสมครบสองวันจะแสดงปฏิทินความร้อนและจำนวนวันที่ใช้ได้",
            )
        } else {
            I18n.t(R.string.i18n_0220)
        }
        if (range == 30) {
            if (stats.days30.none { (it.used ?: 0.0) > 0.0 }) {
                Text(emptyHint, fontSize = 12.sp, color = InkGray, lineHeight = 18.sp)
            } else {
                ElecUsageHeatmap(stats.days30)
            }
        } else {
            if (!stats.hasChartData) {
                Text(emptyHint, fontSize = 12.sp, color = InkGray, lineHeight = 18.sp)
            } else {
                ElecUsageBars(stats.days)
            }
        }
    }
}

/** 7 天 / 30 天极简苹果开关：胶囊轨道 + 翠绿开启态 + 高阻尼白滑块 + 按压微拉伸 + 环境光 */
@Composable
private fun UsageRangeToggle(range: Int, onChange: (Int) -> Unit) {
    val tri = com.fengshao.school.i18n.I18n
    val options = listOf(
        7 to tri.tri("7天", "7D", "7 วัน"),
        30 to tri.tri("30天", "30D", "30 วัน"),
    )
    val selectedIndex = if (range == 30) 1 else 0
    val progress = remember { Animatable(selectedIndex.toFloat()) }
    LaunchedEffect(selectedIndex) {
        progress.animateTo(
            targetValue = selectedIndex.toFloat(),
            animationSpec = spring(dampingRatio = 0.64f, stiffness = 380f),
        )
    }
    val interactions = remember { List(2) { MutableInteractionSource() } }
    val pressed0 by interactions[0].collectIsPressedAsState()
    val pressed1 by interactions[1].collectIsPressedAsState()
    val stretch by animateFloatAsState(
        targetValue = if (pressed0 || pressed1) 1.08f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 520f),
        label = "rangeThumbStretch",
    )
    val pillShape = RoundedCornerShape(percent = 50)
    val trackWidth = 118.dp
    val trackHeight = 36.dp
    val pad = 3.dp
    val thumbWidth = 56.dp
    val thumbHeight = 30.dp
    Box(
        Modifier
            .width(trackWidth)
            .height(trackHeight)
            .clip(pillShape)
            .drawBehind {
                // 7天 / 30天 统一白底轨道（不用绿底），只靠白色胶囊滑块位置区分状态
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        if (IsDark) listOf(Color(0xFF2A2F38), Color(0xFF333B48), Color(0xFF3D4656))
                        else listOf(Color(0xFFD9DDE5), Color(0xFFE8EBF1), Color(0xFFF1F3F7))
                    ),
                    cornerRadius = CornerRadius(size.height / 2f),
                )
                // 轻微内描边，让轨道更接近实体开关质感
                drawRoundRect(
                    color = Color.Black.copy(alpha = 0.05f),
                    cornerRadius = CornerRadius(size.height / 2f),
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
    ) {
        // 白色胶囊滑块：高阻尼弹簧跟手滑到右侧，按压时轻微横向拉伸
        Box(
            Modifier
                .width(thumbWidth)
                .height(thumbHeight)
                .align(Alignment.CenterStart)
                .graphicsLayer {
                    val p = progress.value.coerceIn(0f, 1f)
                    translationX = pad.toPx() + (trackWidth - pad * 2 - thumbWidth).toPx() * p
                    scaleX = stretch
                    scaleY = stretch
                }
                .shadow(6.dp, pillShape, clip = false)
                .background(
                    Brush.verticalGradient(listOf(Color.White, Color(0xFFF7F8FA), Color(0xFFE6E9F0))),
                    pillShape,
                )
                .border(0.8.dp, Color.White.copy(alpha = 0.92f), pillShape)
        )
        Row(Modifier.fillMaxSize()) {
            options.forEachIndexed { index, (value, label) ->
                val slotActive = index == selectedIndex
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = interactions[index],
                            indication = null,
                        ) { onChange(value) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        fontSize = 12.sp,
                        fontWeight = if (slotActive) FontWeight.SemiBold else FontWeight.Medium,
                        // 滑块始终是白色胶囊：选中文字固定深色，深色模式下才不会白字压白底
                        color = if (slotActive) Color(0xFF1C1C1E)
                        else if (IsDark) Color(0xFF9AA3B0) else Color(0xFF8A919E),
                    )
                }
            }
        }
    }
}

/**
 * 近 30 天用电日历热力图：按星期对齐的方格矩阵，颜色越深用电越多；
 * 比 30 根柱子更直观地看出哪几天高、哪几天低（比如每周固定高耗电日）。
 * 点选任意格子，下方胶囊显示当天日期与精确度数。
 */
@Composable
private fun ElecUsageHeatmap(days: List<ElecDayUsage>) {
    val tri = com.fengshao.school.i18n.I18n
    var selected by remember(days) { mutableStateOf(days.lastOrNull()) }
    val maxUsed = (days.mapNotNull { it.used }.maxOrNull() ?: 0.0).coerceAtLeast(0.01)
    val dayNames = listOf(
        I18n.t(R.string.i18n_0342), I18n.t(R.string.i18n_0343), I18n.t(R.string.i18n_0344),
        I18n.t(R.string.i18n_0345), I18n.t(R.string.i18n_0346), I18n.t(R.string.i18n_0347),
        I18n.t(R.string.i18n_0348),
    )
    val lead = (days.firstOrNull()?.date?.dayOfWeek?.value ?: 1) - 1
    val cells: List<ElecDayUsage?> = List(lead) { null } + days
    val rows = cells.chunked(7)

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        dayNames.forEach { n ->
            Text(
                n,
                modifier = Modifier.weight(1f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                fontSize = 10.sp,
                color = InkGray,
            )
        }
    }
    Spacer(Modifier.height(4.dp))

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { day ->
                    if (day == null) {
                        Spacer(Modifier.weight(1f).aspectRatio(1f))
                    } else {
                        val used = day.used
                        val hasValue = used != null && used > 0.0
                        val ratio: Float = used?.let { ((it / maxUsed).coerceIn(0.0, 1.0)).toFloat() } ?: 0f
                        val isSel = selected?.date == day.date
                        val strong = hasValue && ratio > 0.5f
                        val cellBg = if (hasValue) {
                            ServiceWash.action.copy(alpha = 0.15f + 0.85f * ratio)
                        } else if (IsDark) {
                            Color.White.copy(alpha = 0.06f)
                        } else {
                            Color(0xFFEFF2F2)
                        }
                        val dayColor = if (strong) Color.White else InkDark
                        val valColor = if (strong) Color.White.copy(alpha = 0.9f) else ServiceWash.ink.copy(alpha = 0.85f)
                        Column(
                            Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(cellBg)
                                .then(
                                    if (isSel) Modifier.border(
                                        1.5.dp,
                                        if (strong) Color.White else ServiceWash.action,
                                        RoundedCornerShape(8.dp),
                                    ) else Modifier
                                )
                                .clickable { selected = day },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                "${day.date.dayOfMonth}",
                                fontSize = 10.sp,
                                lineHeight = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = dayColor,
                            )
                            Text(
                                // 小量（<1 度）保留两位，避免今天 0.04 度显示成 0.0
                                if (used != null) (if (used < 1.0) "%.2f" else "%.1f").format(used) else "–",
                                fontSize = 8.5.sp,
                                lineHeight = 10.sp,
                                color = if (used != null) valColor else InkGray.copy(alpha = 0.7f),
                                maxLines = 1,
                            )
                        }
                    }
                }
                // 最后一行不满 7 列时补空位，保持列宽一致
                repeat(7 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(tri.tri("少", "Low", "น้อย"), fontSize = 10.sp, color = InkGray)
        Spacer(Modifier.width(4.dp))
        listOf(0.2f, 0.4f, 0.6f, 0.8f, 1f).forEach { a ->
            Box(
                Modifier
                    .padding(end = 2.dp)
                    .size(11.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(ServiceWash.action.copy(alpha = a)),
            )
        }
        Spacer(Modifier.width(2.dp))
        Text(tri.tri("多（度）", "High (kWh)", "มาก (หน่วย)"), fontSize = 10.sp, color = InkGray)
    }
    Spacer(Modifier.height(8.dp))
    selected?.let { day ->
        Surface(shape = RoundedCornerShape(50), color = ServiceWash.soft) {
            Text(
                "${day.date.format(DateTimeFormatter.ofPattern("MM-dd"))} · " +
                    (day.used?.let { I18n.t(R.string.i18n_0221).format(it) } ?: I18n.t(R.string.i18n_0222)),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                fontSize = 12.sp, color = ServiceWash.ink, fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun ElecUsageBars(days: List<ElecDayUsage>) {
    val scroll = rememberScrollState()
    var selected by remember(days) { mutableStateOf(days.lastOrNull()) }
    val maxUsed = (days.mapNotNull { it.used }.maxOrNull() ?: 0.0).coerceAtLeast(0.01)

    LaunchedEffect(days) {
        // 默认滚到最新一天
        withFrameNanos { }
        runCatching { scroll.animateScrollTo(scroll.maxValue) }
    }

    Row(
        Modifier.fillMaxWidth().horizontalScroll(scroll),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        days.forEach { day ->
            val isSel = selected?.date == day.date
            val used = day.used
            val barHeight = if (used != null && used > 0.0) {
                (used / maxUsed * 84.0).coerceIn(6.0, 84.0).roundToInt().dp
            } else 6.dp
            Column(
                Modifier.width(36.dp).clickable { selected = day },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.height(88.dp), contentAlignment = Alignment.BottomCenter) {
                    Box(
                        Modifier
                            .width(if (isSel) 22.dp else 20.dp)
                            .height(barHeight)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSel) ServiceWash.action else if (IsDark) Color(0xFF2F3038) else Color(0xFFDDE4E4)),
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    day.date.format(DateTimeFormatter.ofPattern("MM-dd")),
                    fontSize = 9.sp,
                    color = if (isSel) ServiceWash.ink else InkGray,
                    fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    selected?.let { day ->
        Surface(shape = RoundedCornerShape(50), color = ServiceWash.soft) {
            Text(
                "${day.date.format(DateTimeFormatter.ofPattern("MM-dd"))} · " +
                    (day.used?.let { I18n.t(R.string.i18n_0221).format(it) } ?: I18n.t(R.string.i18n_0222)),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                fontSize = 12.sp, color = ServiceWash.ink, fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/** 房间选择器（楼栋→楼层→房间） */
@Composable
private fun RoomPicker(s: ElecUiState, model: ElecViewModel) {
    // 已有有效电量时，选择器是「换房间」入口，可取消退回电量卡；
    // 否则选择器是默认首屏，没处可退，右上角改为退出登录。
    val canCancelToCard = s.quantity.isNotBlank()
    val devMode = com.fengshao.school.data.local.FullMode.isFullMode()
    var confirmRoom by remember { mutableStateOf<ElecRoom?>(null) }
    LifeCard {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(I18n.t(R.string.i18n_0210), fontSize = 21.sp, fontWeight = FontWeight.Bold, color = InkDark)
            if (canCancelToCard) {
                LiquidTextButton(onClick = model::closePicker, enabled = !s.busy) {
                    Text(I18n.t(R.string.i18n_0204), fontSize = 13.sp, color = InkGray)
                }
            } else {
                LogoutConfirmTextButton(text = I18n.t(R.string.i18n_0211), enabled = !s.busy, fontSize = 13.sp, color = InkGray, onConfirm = model::logout)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            I18n.t(R.string.i18n_0223),
            color = InkGray, fontSize = 12.sp,
        )
        if (!canCancelToCard) {
            Spacer(Modifier.height(4.dp))
            Text(I18n.tri("账号 ${s.phone}", "Account ${s.phone}", "บัญชี ${s.phone}"), fontSize = 12.sp, color = InkGray)
        }
        Spacer(Modifier.height(14.dp))
        PickerLevel(title = I18n.t(R.string.i18n_0224), items = s.buildList, picked = s.pickedBuild, busy = s.busy) {
            model.pickBuild(it)
        }
        if (s.pickedBuild != null) {
            Spacer(Modifier.height(12.dp))
            PickerLevel(title = I18n.t(R.string.i18n_0225), items = s.levelList, picked = s.pickedLevel, busy = s.busy) {
                model.pickLevel(it)
            }
        }
        if (s.pickedLevel != null) {
            Spacer(Modifier.height(12.dp))
            PickerLevel(title = I18n.t(R.string.i18n_0226), items = s.roomList, picked = s.pickedRoom, busy = s.busy) { room ->
                // 已有房间时换房间会改写计费 scope，先二次确认
                if (canCancelToCard && room.id.trim() != s.roomVerify) confirmRoom = room else model.pickRoom(room)
            }
        }
        confirmRoom?.let { room ->
            AlertDialog(
                onDismissRequest = { confirmRoom = null },
                title = { Text(I18n.tri("更换房间", "Change room", "เปลี่ยนห้อง"), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = InkDark) },
                text = {
                    Text(
                        I18n.tri(
                            "确认切换到「${room.name}」？切换后将改为查询该房间的电量，原房间用量统计仍按原房间独立保留。",
                            "Switch to \"${room.name}\"? Electricity usage will be queried for the new room.",
                            "ยืนยันเปลี่ยนเป็น \"${room.name}\"?",
                        ),
                        fontSize = 14.sp, color = InkMid,
                    )
                },
                confirmButton = {
                    LiquidTextButton(onClick = { confirmRoom = null; model.pickRoom(room) }) {
                        Text(I18n.tri("确认更换", "Confirm", "ยืนยัน"), color = ServiceWash.ink, fontWeight = FontWeight.SemiBold)
                    }
                },
                dismissButton = {
                    LiquidTextButton(onClick = { confirmRoom = null }) {
                        Text(I18n.tri("取消", "Cancel", "ยกเลิก"), color = InkGray)
                    }
                },
                containerColor = CardWhite,
            )
        }
        // 选中房间后，剩余电量就地显示在房间列表下方（一页看完，不跳独立卡片）
        if (s.pickedRoom != null && !s.busy) {
            Spacer(Modifier.height(18.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(I18n.t(R.string.i18n_0029), fontSize = 15.sp, color = InkMid)
                Text(s.pickedRoom.name, fontSize = 13.sp, color = InkGray)
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    s.quantity.ifBlank { "--" },
                    fontSize = 40.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (s.quantity.isNotBlank() && s.quantity.toDoubleOrNull()
                            ?.let { it <= 5.0 } == true) Color(0xFFD64545) else InkDark,
                )
                Spacer(Modifier.size(6.dp))
                Text(s.unit.ifBlank { I18n.t(R.string.i18n_0019) }, fontSize = 17.sp, color = InkMid)
            }
            if (devMode) {
                Spacer(Modifier.height(14.dp))
                LiquidButton(
                    onClick = model::openRecharge,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ServiceWash.action, contentColor = Color.White,
                    ),
                ) { Text(I18n.t(R.string.i18n_0218), fontWeight = FontWeight.SemiBold) }
            } else {
                // 普通用户：换房间页的充值按钮同样改为灰色「充值电费（暂不可用）」，点击弹 Toast
                Spacer(Modifier.height(14.dp))
                val toastCtx = androidx.compose.ui.platform.LocalContext.current
                LiquidButton(
                    onClick = {
                        android.widget.Toast.makeText(
                            toastCtx,
                            I18n.tri("充值电费暂不可用", "Electricity recharge is unavailable", "การเติมค่าไฟฟ้ายังใช้ไม่ได้"),
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    },
                    enabled = true,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (IsDark) Color(0xFF2C2C33) else Color(0xFFE6E6EC),
                        contentColor = if (IsDark) Color(0x99FFFFFF) else Color(0xFF9B9BA3),
                    ),
                ) {
                    Text(
                        I18n.tri("充值电费（暂不可用）", "Recharge (Unavailable)", "เติมค่าไฟ (ไม่พร้อมใช้งาน)"),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        if (s.busy) {
            Spacer(Modifier.height(14.dp))
            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = ServiceWash.action)
        }
        if (s.message != null) {
            Spacer(Modifier.height(8.dp))
            ServiceMessage(s.message, s.error, retry = false, busy = s.busy)
        }
    }
}

/** 选择器单层列表 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun PickerLevel(
    title: String,
    items: List<ElecRoom>,
    picked: ElecRoom?,
    busy: Boolean,
    onSelect: (ElecRoom) -> Unit,
) {
    Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = InkMid)
    Spacer(Modifier.height(6.dp))
    if (items.isEmpty()) {
        Text(I18n.t(R.string.i18n_0227), fontSize = 12.sp, color = InkGray)
    } else {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items.forEach { room ->
                val selected = picked?.id == room.id
                Surface(
                    onClick = { if (!busy) onSelect(room) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) ServiceWash.action
                            else if (IsDark) Color(0xFF2F3038) else Color(0xFFF2F3F5),
                    contentColor = if (selected) Color.White else InkDark,
                ) {
                    Text(
                        room.name,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        fontSize = 14.sp,
                    )
                }
            }
        }
    }
}

/** 沿 ContextWrapper 链向上找宿主 Activity（Compose 的 LocalContext 可能是包装过的 Context） */
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * 充值面板。
 *
 * 金额：预设 5/10/20/50/80/100 元 + 自定义（服务端 payamt 单位为**元**，
 * 内部由 CloudPayApi 原样传 callWapCashDeskData，无需换算成分）。
 *
 * 三个渠道按可用性排序展示：
 *
 *
 *  - 官方收银台：兜底，跳出本应用由完美校园完成，两渠道通吃
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun RechargePanel(s: ElecUiState, model: ElecViewModel) {
    val presets = listOf(5, 10, 20, 50, 80, 100)
    // 支付宝 SDK 的 PayTask 构造需要 Activity，沿 ContextWrapper 链向上找宿主 Activity
    val context = LocalContext.current
    val activity = context.findActivity()
    LifeCard {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(I18n.t(R.string.i18n_0228), fontSize = 21.sp, fontWeight = FontWeight.Bold, color = InkDark)
            LiquidTextButton(onClick = model::closeRecharge, enabled = !s.paying) {
                Text(I18n.t(R.string.i18n_0193), fontSize = 13.sp, color = InkGray)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "${s.roomDesc.ifBlank { s.roomVerify }} · " + I18n.tri(
                "当前剩余 ${s.quantity.ifBlank { "--" }} ${s.unit}",
                "Remaining ${s.quantity.ifBlank { "--" }} ${s.unit}",
                "คงเหลือ ${s.quantity.ifBlank { "--" }} ${s.unit}",
            ),
            fontSize = 12.sp, color = InkGray,
        )

        Spacer(Modifier.height(16.dp))
        Text(I18n.t(R.string.i18n_0229), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = InkMid)
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            s.idserial, model::idserial, label = { Text(I18n.t(R.string.i18n_0230)) },
            singleLine = true, enabled = !s.paying,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        Text(I18n.t(R.string.i18n_0231), fontSize = 11.sp, color = InkGray,
            modifier = Modifier.padding(top = 4.dp))

        Spacer(Modifier.height(18.dp))
        Text(I18n.t(R.string.i18n_0232), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = InkMid)
        Spacer(Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            presets.forEach { amt ->
                val selected = s.pickedAmount == amt
                Surface(
                    onClick = { if (!s.paying) model.pickAmount(amt) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) ServiceWash.action
                            else if (IsDark) Color(0xFF2F3038) else Color(0xFFF2F3F5),
                    contentColor = if (selected) Color.White else InkDark,
                ) {
                    Text("$amt", modifier = Modifier.padding(horizontal = 18.dp, vertical = 7.dp),
                        fontSize = 15.sp)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            s.amountInput, model::amountInput, label = { Text(I18n.t(R.string.i18n_0232)) },
            singleLine = true, enabled = !s.paying,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(20.dp))
        val amtText = s.amountYuan
        val ready = s.validAmount && s.idserial.isNotBlank() && !s.paying
        val devMode = com.fengshao.school.data.local.FullMode.isFullMode()

        if (devMode) {
            // 开发者模式：保留三渠道（微信 / 官方收银台 / 支付宝）
            // 未装完美校园：微信支付与官方收银台都依赖完美校园的支付通道，先给出明确引导。
            // （不要用「宿主用户对接异常」这类看不懂的话；写清楚为什么需要、去哪装。）
            if (!s.hostCashierReady) {
                Surface(
                    color = if (IsDark) Color(0xFF3A301E) else Color(0xFFFFF7E6),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text(I18n.t(R.string.i18n_0233), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = InkDark)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            I18n.tri(
                                "学校云缴费的微信支付与官方收银台都通过完美校园的支付通道完成，本机未检测到完美校园。",
                                "WeChat Pay and the campus cashier for school cloud payment both go through Wanmei Campus; it was not detected on this phone.",
                                "WeChat Pay และแคชเชียร์ของระบบชำระเงินโรงเรียน ต้องผ่านแอป Wanmei Campus ซึ่งไม่พบในเครื่องนี้",
                            ) + "\n" + I18n.t(R.string.i18n_0235),
                            fontSize = 12.sp, color = InkMid, lineHeight = 18.sp,
                        )
                        Spacer(Modifier.height(8.dp))
                        LiquidOutlinedButton(
                            onClick = {
                                val opened = runCatching {
                                    context.startActivity(
                                        Intent(
                                            Intent.ACTION_VIEW,
                                            android.net.Uri.parse("market://details?id=com.newcapec.mobile.ncp"),
                                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }.isSuccess
                                if (!opened) {
                                    Toast.makeText(context, I18n.t(R.string.i18n_0236), Toast.LENGTH_SHORT).show()
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                        ) { Text(I18n.t(R.string.i18n_0237), fontSize = 13.sp) }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            if (s.wxHostReady) {
                LiquidButton(
                    onClick = { model.pay(ElecViewModel.PayChannel.WECHAT) },
                    enabled = ready,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ServiceWash.action, contentColor = Color.White,
                    ),
                ) {
                    if (s.paying) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp,
                        color = Color.White)
                    else Text(I18n.tri("微信支付 ￥$amtText", "WeChat Pay ¥$amtText", "WeChat Pay ¥$amtText"), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(10.dp))
            } else {
                // 未装微信或完美校园时保留占位按钮，点不了但能看到缺失项
                LiquidOutlinedButton(
                    onClick = { model.pay(ElecViewModel.PayChannel.WECHAT) },
                    enabled = ready && s.wxHostReady,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                ) { Text(I18n.t(R.string.i18n_0238), fontSize = 14.sp) }
                Spacer(Modifier.height(10.dp))
            }
            // 官方收银台：两渠道都能走，代价是跳出应用由完美校园完成支付
            if (s.wxHostReady) {
                LiquidOutlinedButton(
                    onClick = { model.pay(ElecViewModel.PayChannel.HOST) },
                    enabled = ready && s.hostCashierReady,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                ) { Text(I18n.t(R.string.i18n_0239), fontSize = 14.sp) }
            } else {
                LiquidButton(
                    onClick = { model.pay(ElecViewModel.PayChannel.HOST) },
                    enabled = ready && s.hostCashierReady,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ServiceWash.action, contentColor = Color.White,
                    ),
                ) {
                    if (s.paying) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp,
                        color = Color.White)
                    else Text(if (ready) I18n.tri("官方收银台 ￥$amtText", "Campus Cashier ¥$amtText", "แคชเชียร์ ¥$amtText")
                        else I18n.tri("官方收银台（微信/支付宝）", "Campus Cashier (WeChat/Alipay)", "แคชเชียร์ (WeChat/Alipay)"),
                        fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(Modifier.height(10.dp))
            LiquidOutlinedButton(
                onClick = { model.pay(ElecViewModel.PayChannel.ALIPAY, activity) },
                enabled = ready,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text(I18n.tri("支付宝支付 ￥$amtText（通道可能不可用）", "Alipay ¥$amtText (channel may be unavailable)", "Alipay ¥$amtText (ช่องทางอาจใช้ไม่ได้)"), fontSize = 14.sp)
            }
        } else {
            // 普通用户：支付宝通道暂不可用（小程序 token 限制），置灰提示
            LiquidButton(
                onClick = {
                    android.widget.Toast.makeText(
                        context,
                        I18n.tri("充值电费暂不可用", "Electricity recharge is unavailable", "การเติมค่าไฟฟ้ายังใช้ไม่ได้"),
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                },
                enabled = true,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (IsDark) Color(0xFF2C2C33) else Color(0xFFE6E6EC),
                    contentColor = if (IsDark) Color(0x99FFFFFF) else Color(0xFF9B9BA3),
                ),
            ) {
                Text(
                    I18n.tri("充值电费（暂不可用）", "Recharge (Unavailable)", "เติมค่าไฟ (ไม่พร้อมใช้งาน)"),
                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                )
            }
        }
        if (devMode) {
            Spacer(Modifier.height(4.dp))
            Text(
                I18n.t(R.string.i18n_0240),
                fontSize = 11.sp, color = InkGray,
            )
        }

        if (s.payResult != null) {
            Spacer(Modifier.height(14.dp))
            Text(s.payResult, fontSize = 13.sp, color = InkMid)
            Spacer(Modifier.height(8.dp))
            LiquidButton(
                onClick = model::confirmPaid,
                enabled = !s.busy && !s.paying && !s.checkingOrder,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (IsDark) Color(0xFF2F3038) else Color(0xFFF2F3F5),
                    contentColor = InkDark,
                ),
            ) {
                if (s.checkingOrder) CircularProgressIndicator(Modifier.size(18.dp),
                    strokeWidth = 2.dp, color = InkGray)
                else Text(I18n.t(R.string.i18n_0241), fontSize = 14.sp)
            }
        }

        if (s.message != null) {
            Spacer(Modifier.height(10.dp))
            ServiceMessage(s.message, s.error, retry = false, busy = s.paying)
        }

        Spacer(Modifier.height(12.dp))
        Text(
            I18n.t(R.string.i18n_0242),
            fontSize = 11.sp, color = InkGray,
        )
    }
}

/**
 * 电费登录卡。
 *
 * 默认验证码登录（忘记密码也能用）；下面是账号密码登录的切换入口。
 */
@Composable
private fun ElecLogin(s: ElecUiState, model: ElecViewModel) {
    val smsSec by model.smsSeconds.collectAsStateWithLifecycle()
    LifeCard {
        Text(I18n.t(R.string.i18n_0243), fontSize = 21.sp, fontWeight = FontWeight.Bold, color = InkDark)
        if (s.addingAccount) {
            Spacer(Modifier.height(6.dp))
            Text(I18n.t(R.string.i18n_0244), color = InkGray, fontSize = 12.sp)
        }
        Spacer(Modifier.height(22.dp))
        OutlinedTextField(
            s.phone, model::phone,
            label = { Text(if (s.usePassword) I18n.t(R.string.i18n_0191) else I18n.t(R.string.i18n_0246)) },
            singleLine = true,
            enabled = !s.busy,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        if (s.usePassword) {
            OutlinedTextField(
                s.password, model::password, label = { Text(I18n.t(R.string.i18n_0188)) }, singleLine = true,
                enabled = !s.busy,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            LiquidButton(
                onClick = model::login,
                enabled = !s.busy && s.validPhone && s.password.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ServiceWash.action, contentColor = Color.White,
                ),
            ) {
                if (s.busy) CircularProgressIndicator(
                    Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White,
                ) else Text(I18n.t(R.string.i18n_0143), fontWeight = FontWeight.SemiBold)
            }
            // 密码登录被服务端判定「新设备」→ needSms=true，就地展开验证码分支，
            // 让用户能当场收到并填入短信码，而不是干等一条没处填的验证码。
            if (s.needSms) {
                Spacer(Modifier.height(14.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        s.smsCode, model::smsCode, label = { Text(I18n.t(R.string.i18n_0248)) }, singleLine = true,
                        enabled = !s.busy,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    LiquidTextButton(
                        onClick = model::sendSms,
                        enabled = !s.busy && smsSec == 0,
                        modifier = Modifier.height(56.dp),
                    ) {
                        Text(
                            if (smsSec > 0) I18n.tri("${smsSec}s 后重发", "Resend in ${smsSec}s", "ส่งอีกครั้งใน ${smsSec}s") else I18n.tri("发送验证码", "Send code", "ส่งรหัส"),
                            fontSize = 12.sp, maxLines = 1, softWrap = false,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                LiquidButton(
                    onClick = model::loginWithSms,
                    enabled = !s.busy && s.validPhone && s.smsCode.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ServiceWash.action, contentColor = Color.White,
                    ),
                ) {
                    if (s.busy) CircularProgressIndicator(
                        Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White,
                    ) else Text(I18n.t(R.string.i18n_0249), fontWeight = FontWeight.SemiBold)
                }
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    s.smsCode, model::smsCode, label = { Text(I18n.t(R.string.i18n_0248)) }, singleLine = true,
                    enabled = !s.busy,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                LiquidTextButton(
                    onClick = model::sendSms,
                    enabled = !s.busy && smsSec == 0,
                    modifier = Modifier.height(56.dp),
                ) {
                    Text(
                        if (smsSec > 0) I18n.tri("${smsSec}s 后重发", "Resend in ${smsSec}s", "ส่งอีกครั้งใน ${smsSec}s") else I18n.tri("发送验证码", "Send code", "ส่งรหัส"),
                        fontSize = 12.sp, maxLines = 1, softWrap = false,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            LiquidButton(
                onClick = model::loginWithSms,
                enabled = !s.busy && s.validPhone && s.smsCode.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ServiceWash.action, contentColor = Color.White,
                ),
            ) {
                if (s.busy) CircularProgressIndicator(
                    Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White,
                ) else Text(I18n.t(R.string.i18n_0250), fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(10.dp))
        LiquidTextButton(
            onClick = model::switchMode,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                if (s.usePassword) I18n.t(R.string.i18n_0251) else I18n.t(R.string.i18n_0252),
                fontSize = 12.sp,
                color = InkGray,
            )
        }
        if (s.message != null) {
            Spacer(Modifier.height(8.dp))
            ServiceMessage(s.message, s.error, retry = s.error, busy = s.busy, onRetry = model::sendSms)
        }
        if (s.addingAccount) {
            LiquidTextButton(
                onClick = model::cancelAddAccount,
                enabled = !s.busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(I18n.t(R.string.i18n_0253), fontSize = 12.sp, color = InkGray) }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            I18n.t(R.string.i18n_0254),
            color = InkGray, fontSize = 11.sp,
        )
    }
}

/**
 * 电费充值历史弹窗。数据源：本地 [com.fengshao.school.data.local.ElecStore.payRecords]
 * （AES-GCM 加密存储，密钥在 Android Keystore）。
 *
 * 历史由 App 在确认已付后自行留痕
 */
@Composable
internal fun ElecHistoryDialog(s: ElecUiState, model: ElecViewModel) {
    Dialog(onDismissRequest = model::closeHistory) {
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.padding(18.dp).heightIn(max = 560.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(I18n.t(R.string.i18n_0255), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = InkDark)
                    Spacer(Modifier.weight(1f))
                    if (s.historyLoading) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = ServiceWash.ink)
                    } else {
                        Surface(onClick = model::loadHistory, shape = RoundedCornerShape(10.dp), color = ServiceWash.soft) {
                            Text(I18n.t(R.string.i18n_0214), Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                color = ServiceWash.ink, fontSize = 12.sp)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (s.historyItems.length() == 0) {
                    Text(I18n.t(R.string.i18n_0256), color = InkMid, fontSize = 12.sp)
                } else {
                    LazyColumn(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(s.historyItems.length()) { idx ->
                            val o = s.historyItems.optJSONObject(idx)
                            if (o != null) ElecHistoryRow(o)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                LiquidButton(
                    onClick = model::closeHistory,
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ServiceWash.action, contentColor = Color.White),
                ) { Text(I18n.t(R.string.i18n_0257), fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

@Composable
private fun ElecHistoryRow(o: org.json.JSONObject) {
    val amt = o.optString("amt")
    val whenText = o.optString("t")
    val rawRoom = o.optString("l").trim()
    // 旧版本曾把网关字段标签「剩余电量」当房间名存进历史，这里过滤掉，避免出现空文案
    val room = if (rawRoom == "剩余电量" || rawRoom == "电量") "" else rawRoom
    val state = o.optString("s")
    val refunded = o.optInt("r", 0) != 0
    Surface(color = when {
        refunded -> if (IsDark) Color(0xFF3A2426) else Color(0xFFFFF4F4)
        IsDark -> Color(0xFF25262C)
        else -> Color(0xFFF7F8FA)
    }, shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.fillMaxWidth().padding(11.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(I18n.tri("充值 ¥$amt", "Top-up ¥$amt", "เติมเงิน ¥$amt"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    color = if (refunded) Color(0xFF9E9E9E) else InkDark, modifier = Modifier.weight(1f))
                val stateText = when {
                    refunded -> I18n.tri("已退款", "Refunded", "คืนเงินแล้ว")
                    state == "已支付" -> I18n.tri("已支付", "Paid", "จ่ายแล้ว")
                    else -> state
                }
                Text(stateText, fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
                    color = if (refunded) Color(0xFFE53935) else if (state == "已支付") com.fengshao.school.ui.theme.BrandGreen else ServiceWash.ink)
            }
            if (room.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(room, fontSize = 11.sp, color = InkMid, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(3.dp))
            Text(whenText, fontSize = 11.sp, color = InkGray)
        }
    }
}
