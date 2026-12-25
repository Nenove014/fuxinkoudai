package com.fengshao.school.ui.washer
import com.fengshao.school.i18n.I18n
import com.fengshao.school.R

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.LocalLaundryService
import androidx.compose.material.icons.outlined.Refresh
import com.fengshao.school.ui.glass.LiquidButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import com.fengshao.school.ui.glass.LiquidIconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import com.fengshao.school.i18n.Text
import com.fengshao.school.ui.glass.LiquidTextButton
import com.fengshao.school.ui.glass.LogoutConfirmTextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import android.content.Context
import android.content.ContextWrapper
import android.app.Activity
import com.fengshao.school.data.washer.WasherDevice
import com.fengshao.school.data.washer.WasherMode
import com.fengshao.school.data.washer.WasherState
import com.fengshao.school.ui.components.DustDisintegrationBox
import com.fengshao.school.ui.navigation.LocalPageActive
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
import androidx.compose.foundation.lazy.items

/**
 * 把设备位置显示成「学校 · 校区 + 楼栋楼层房号」，替代服务端 location 里的「无区」前缀。
 * 不同学校设备可能出现在同一列表且价目不同，显示归属学校/校区可避免误下单。
 */
internal fun WasherDevice.campusLocation(): String {
    val raw = location.ifBlank { "$building ${floor}层 $roomNum".trim() }
    val stripped = raw.removePrefix("无区").trim()
    val campus = listOf(office.trim(), branchOffice.trim()).filter { it.isNotBlank() }.joinToString(" · ")
    return when {
        campus.isBlank() -> raw
        stripped.isBlank() -> campus
        else -> "$campus $stripped"
    }
}

/**
 * 校园洗衣机（悠生活 ULife）。
 *
 * 学校只有付费洗衣机，数据全部来自 api.ulife.group 实时查询，不做任何本地伪造：
 * 设备编号、位置、状态、价目、余额都来自服务端当前状态。
 */
@Composable
fun WasherScreen(model: WasherViewModel = viewModel(), embedded: Boolean = false, background: android.graphics.Bitmap? = null, backgroundLive: String? = null, backgroundFit: String = "crop", backgroundAlpha: Float = 0.85f) {
    val s by model.state.collectAsStateWithLifecycle()
    val active = LocalPageActive.current
    LifecycleResumeEffect(active) {
        if (active) model.enter()
        onPauseOrDispose { }
    }
    // 副标题位置以悠生活返回的设备位置为准，不再写死校区
    val place = (s.device ?: s.devices.firstOrNull())?.campusLocation()?.takeIf { it.isNotBlank() }
    LifePage(
        embedded = embedded,
        title = I18n.t(R.string.i18n_0170),
        subtitle = if (place != null) "悠生活 · $place" else "悠生活",
        background = background,
        backgroundLive = backgroundLive,
        backgroundFit = backgroundFit,
        backgroundAlpha = backgroundAlpha,
        actions = {
            // 历史入口（原 App 的订单列表页）
            if (s.loggedIn) {
                Surface(
                    onClick = model::openHistory,
                    shape = RoundedCornerShape(12.dp),
                    color = ServiceWash.soft,
                ) {
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(I18n.t(R.string.i18n_0207), color = ServiceWash.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
    ) {
        if (!s.loggedIn) {
            WasherLogin(s, model)
        } else {
            // 运行进度只在设备卡片内显示一条进度条（WasherDevicePicker 里），不再叠顶部卡片
            WasherDevicePicker(s, model)
            WasherModePicker(s, model)
            WasherPayCard(s, model)
            if (com.fengshao.school.data.guard.FullMode.isFullMode()) WasherRechargeCard(s, model)
        }
        ServiceMessage(s.message, s.error, false, s.busy)
        if (s.addDeviceDialog) {
            AddDeviceDialog(s, model)
        }
        if (s.removeDeviceDialog) {
            RemoveDeviceDialog(s, model)
        }
        if (s.historyDialog) {
            WasherHistoryDialog(s, model)
        }
    }
}

/**
 * 洗衣历史清单弹窗（数据源 `POST /washer/order/list`）。
 *
 * 字段取自服务端原始 JSON，与 `/washer/order/state` 同构。展示顺序：
 * 订单名（模式）→ 金额 → 设备位置 → 起止时间 → 状态标签。
 * 退款单额外标出来（refundState != 0），方便核对"钱退回钱包"。
 */
@Composable
internal fun WasherHistoryDialog(s: WasherUiState, model: WasherViewModel) {
    Dialog(onDismissRequest = model::closeHistory) {
        Surface(shape = RoundedCornerShape(20.dp), color = CardWhite) {
            Column(Modifier.padding(18.dp).heightIn(max = 560.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(I18n.t(R.string.i18n_1191), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = InkDark)
                    Spacer(Modifier.weight(1f))
                    if (s.historyLoading) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = ServiceWash.ink)
                    } else {
                        LiquidTextButton(onClick = model::loadHistory) {
                            Text(I18n.t(R.string.i18n_0214), color = ServiceWash.ink, fontSize = 12.sp)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                when {
                    s.historyError.isNotBlank() -> Text(s.historyError, color = Color(0xFFE53935), fontSize = 12.sp)
                    s.historyItems.isEmpty() && !s.historyLoading ->
                        Text(I18n.t(R.string.i18n_1192), color = InkMid, fontSize = 12.sp)
                    else -> {
                        LazyColumn(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(s.historyItems) { o -> HistoryRow(o) }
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

/** 单条历史记录：订单名/金额/位置/时间/状态 */
@Composable
private fun HistoryRow(o: org.json.JSONObject) {
    val title = o.optString("orderName").ifBlank {
        o.optString("modelName").ifBlank { I18n.t(R.string.i18n_1193) }
    }
    val price = o.optDouble("price", 0.0)
    val location = o.optString("location").ifBlank { o.optString("deviceName") }
    val payTime = o.optString("payTime").ifBlank { o.optString("orderTime") }
    val stateName = o.optString("orderStateName").ifBlank {
        // payState/state 兜底翻译（服务端偶尔不回 orderStateName）
        when {
            o.optInt("refundState", 0) != 0 -> I18n.t(R.string.i18n_0281)
            o.optInt("payState", 0) == 0 -> I18n.t(R.string.i18n_0070)
            o.optInt("state", 0) == 1 -> I18n.t(R.string.i18n_0970)
            else -> I18n.t(R.string.i18n_1194)
        }
    }
    val refunded = o.optInt("refundState", 0) != 0
    val payWayName = o.optString("payWayName").ifBlank {
        when (o.optInt("payWay", -1)) {
            0 -> I18n.t(R.string.i18n_1195)
            1 -> I18n.t(R.string.i18n_1196)
            3, 21 -> I18n.t(R.string.i18n_1197)
            4 -> I18n.t(R.string.i18n_1198)
            5 -> I18n.t(R.string.i18n_1199)
            25, 7, 13, 23 -> I18n.t(R.string.i18n_1200)
            else -> ""
        }
    }
    Surface(color = when {
        refunded -> if (IsDark) Color(0xFF3A2426) else Color(0xFFFFF4F4)
        IsDark -> Color(0xFF25262C)
        else -> Color(0xFFF7F8FA)
    }, shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.fillMaxWidth().padding(11.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = InkDark, modifier = Modifier.weight(1f))
                Text(I18n.t(R.string.i18n_0322).format(price), fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    color = if (refunded) Color(0xFF9E9E9E) else InkDark)
            }
            Spacer(Modifier.height(4.dp))
            if (location.isNotBlank()) {
                Text(location, fontSize = 11.sp, color = InkMid, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(payTime, fontSize = 11.sp, color = InkGray, modifier = Modifier.weight(1f))
                if (payWayName.isNotBlank()) {
                    Text(payWayName, fontSize = 10.sp, color = InkGray)
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    stateName,
                    fontSize = 10.sp,
                    color = when {
                        refunded -> Color(0xFFE53935)
                        stateName == "已完成" -> com.fengshao.school.ui.theme.BrandGreen
                        else -> ServiceWash.ink
                    },
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/** 移除设备弹窗：仅从本机列表移除，不影响账号与余额 */
@Composable
internal fun RemoveDeviceDialog(s: WasherUiState, model: WasherViewModel) {
    var dustingImei by remember { mutableStateOf<String?>(null) }
    val rowSurface = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    Dialog(onDismissRequest = model::closeRemoveDevice) {
        Surface(shape = RoundedCornerShape(20.dp), color = CardWhite) {
            Column(Modifier.padding(20.dp).heightIn(max = 540.dp)) {
                Text(I18n.tri("移除设备", "Remove device", "ลบอุปกรณ์"), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = InkDark)
                Spacer(Modifier.height(6.dp))
                Text(
                    I18n.tri(
                        "仅从本机列表移除，不影响账号余额；之后可用「添加设备」重新加回",
                        "Removed from this device's list only; balances are unaffected. Re-add by code anytime.",
                        "ลบออกจากรายการในเครื่องนี้เท่านั้น ไม่กระทบยอดเงิน เพิ่มกลับได้ด้วยรหัสอุปกรณ์",
                    ),
                    fontSize = 12.sp, color = InkMid,
                )
                Spacer(Modifier.height(12.dp))
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    s.devices.forEach { d ->
                        DustDisintegrationBox(
                            disintegrating = dustingImei == d.imei,
                            onFinished = {
                                if (dustingImei == d.imei) {
                                    dustingImei = null
                                    model.removeDevice(d.imei)
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            fallbackColors = listOf(rowSurface, InkDark, InkMid, InkGray),
                        ) {
                            Row(
                                Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(rowSurface)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(d.deviceName.ifBlank { d.imei }, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = InkDark)
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        d.campusLocation(),
                                        fontSize = 12.sp, color = InkMid,
                                    )
                                    Text(d.stateName, fontSize = 11.sp, color = if (d.available) ServiceWash.action else InkGray)
                                }
                                LiquidTextButton(
                                    onClick = { if (dustingImei == null) dustingImei = d.imei },
                                    enabled = !s.busy && dustingImei == null,
                                ) {
                                    Text(
                                        I18n.tri("移除", "Remove", "ลบ"),
                                        fontSize = 13.sp, color = Color(0xFFE53935), fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                LiquidButton(
                    onClick = model::closeRemoveDevice,
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ServiceWash.action, contentColor = Color.White),
                ) { Text(I18n.t(R.string.i18n_0257), fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

/** 添加设备弹窗：输入机身上的编码（原 App 的「输入编码」方式，不是靠近识别） */
@Composable
internal fun AddDeviceDialog(s: WasherUiState, model: WasherViewModel) {
    Dialog(onDismissRequest = model::closeAddDevice) {
        Surface(shape = RoundedCornerShape(20.dp), color = CardWhite) {
            Column(Modifier.padding(20.dp)) {
                Text(I18n.t(R.string.i18n_1201), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = InkDark)
                Spacer(Modifier.height(6.dp))
                Text(I18n.t(R.string.i18n_1202), fontSize = 12.sp, color = InkMid)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = s.addDeviceCode,
                    onValueChange = model::setAddDeviceCode,
                    label = { Text(I18n.t(R.string.i18n_1203)) },
                    singleLine = true,
                    supportingText = { Text("${s.addDeviceCode.length}/6", fontSize = 11.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LiquidTextButton(onClick = model::closeAddDevice, modifier = Modifier.weight(1f)) {
                        Text(I18n.t(R.string.i18n_0204), color = InkGray)
                    }
                    LiquidButton(
                        onClick = model::submitAddDevice,
                        enabled = !s.busy && s.addDeviceCode.length == 6,
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ServiceWash.action, contentColor = Color.White),
                    ) {
                        if (s.busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                        else Text(I18n.t(R.string.i18n_0948))
                    }
                }
            }
        }
    }
}

@Composable
internal fun WasherLogin(
    s: WasherUiState,
    model: WasherViewModel,
    showHeading: Boolean = true,
    submitLabel: String = I18n.t(R.string.i18n_1204),
) {
    // 人机校验按常规做法收进弹窗：界面上只留一个短信验证码框，
    // 点「发送验证码」时才弹出来问一次图形码。
    if (s.captchaDialog) CaptchaDialog(s, model)
    LifeCard {
        if (showHeading) {
            Text(
                if (s.addingAccount) I18n.t(R.string.i18n_1205) else I18n.t(R.string.i18n_1204),
                fontSize = 21.sp, fontWeight = FontWeight.Bold, color = InkDark,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                if (s.addingAccount) I18n.t(R.string.i18n_1206)
                else I18n.t(R.string.i18n_1207),
                color = InkGray, fontSize = 12.sp,
            )
            Spacer(Modifier.height(22.dp))
        }

        OutlinedTextField(
            s.phone, model::phone, label = { Text(I18n.t(R.string.i18n_0246)) }, singleLine = true, enabled = !s.busy,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                s.smsCode, model::sms, label = { Text(I18n.t(R.string.i18n_0248)) }, singleLine = true, enabled = !s.busy,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            LiquidTextButton(
                onClick = model::sendSms,
                enabled = !s.sendingSms && s.smsSeconds == 0,
                modifier = Modifier.height(56.dp),
            ) {
                if (s.sendingSms) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = ServiceWash.ink)
                } else {
                    Text(
                        if (s.smsSeconds > 0) I18n.tri("${s.smsSeconds}s 后重发", "Resend in ${s.smsSeconds}s", "ส่งอีกครั้งใน ${s.smsSeconds}s")
                        else I18n.tri("发送验证码", "Send code", "ส่งรหัส"),
                        fontSize = 12.sp,
                    )
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        LiquidButton(
            onClick = model::login,
            enabled = !s.busy && !s.sendingSms && s.validPhone && s.smsCode.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = ServiceWash.action, contentColor = Color.White),
        ) {
            if (s.busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
            else Text(submitLabel, fontWeight = FontWeight.SemiBold)
        }
        if (s.addingAccount) {
            LiquidTextButton(
                onClick = model::cancelAddAccount,
                enabled = !s.busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(I18n.t(R.string.i18n_0253), fontSize = 12.sp, color = InkGray) }
        }
        Spacer(Modifier.height(12.dp))
        Text(I18n.t(R.string.i18n_1208), color = InkGray, fontSize = 12.sp)
    }
}

/**
 * 人机校验弹窗。
 *
 * 悠生活服务端发短信强制要图形验证码，但把它跟短信验证码并列摆在界面上
 * 会让用户以为是两道多余的关卡。按常规做法收进弹窗：只在点「发送验证码」
 * 时出现一次，输入正确就关掉并发短信。
 */
@Composable
private fun CaptchaDialog(s: WasherUiState, model: WasherViewModel) {
    Dialog(
        onDismissRequest = model::dismissCaptcha,
        properties = DialogProperties(usePlatformDefaultWidth = true),
    ) {
        Surface(color = CardWhite, shape = RoundedCornerShape(24.dp)) {
            Column(Modifier.padding(20.dp)) {
                Text(I18n.t(R.string.i18n_1209), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = InkDark)
                Spacer(Modifier.height(4.dp))
                Text(I18n.t(R.string.i18n_1210), fontSize = 12.sp, color = InkMid)
                Spacer(Modifier.height(14.dp))

                Box(
                    modifier = Modifier
                        .size(width = 160.dp, height = 64.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .clickable(enabled = !s.loadingCaptcha) { model.refreshCaptcha(keepCode = true) },
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        s.loadingCaptcha || s.captchaImage.isBlank() ->
                            CircularProgressIndicator(
                                Modifier.size(20.dp), strokeWidth = 2.dp, color = ServiceWash.ink,
                            )
                        else -> {
                            val bitmap = remember(s.captchaImage) { decodeCaptcha(s.captchaImage)?.asImageBitmap() }
                            if (bitmap != null) {
                                Image(
                                    bitmap = bitmap, contentDescription = I18n.t(R.string.i18n_1211),
                                    modifier = Modifier.fillMaxSize().padding(3.dp),
                                )
                            } else {
                                Text(I18n.t(R.string.i18n_1212), fontSize = 12.sp, color = ServiceWash.ink)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    I18n.t(R.string.i18n_1213),
                    fontSize = 11.sp, color = InkGray,
                    modifier = Modifier.clickable(enabled = !s.loadingCaptcha) {
                        model.refreshCaptcha(keepCode = true)
                    },
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    s.captchaCode, model::captchaInput,
                    label = { Text(I18n.t(R.string.i18n_1211)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (s.message != null && s.error) {
                    Spacer(Modifier.height(10.dp))
                    Text(s.message.orEmpty(), fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LiquidTextButton(
                        onClick = model::dismissCaptcha,
                        modifier = Modifier.weight(1f).height(46.dp),
                    ) { Text(I18n.t(R.string.i18n_0204), fontSize = 14.sp, color = InkGray) }
                    LiquidButton(
                        onClick = model::confirmCaptcha,
                        enabled = !s.sendingSms && !s.loadingCaptcha && s.captchaCode.isNotBlank(),
                        modifier = Modifier.weight(1.6f).height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ServiceWash.action, contentColor = Color.White,
                        ),
                    ) {
                        if (s.sendingSms) CircularProgressIndicator(
                            Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White,
                        ) else Text(I18n.t(R.string.i18n_1214), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

/** 把服务端返回的 base64 JPEG 解成 Bitmap，失败返回 null（由 UI 显示「点击刷新」） */
private fun decodeCaptcha(base64: String): android.graphics.Bitmap? = runCatching {
    val clean = base64.substringAfter("base64,", base64)
    val bytes = android.util.Base64.decode(clean, android.util.Base64.DEFAULT)
    android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
}.getOrNull()

/** 顶部概览：账号余额 + 校区 */
@Composable
private fun WasherOverview(s: WasherUiState, model: WasherViewModel) {
    LifeCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(ServiceWash.soft),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.LocalLaundryService, null, Modifier.size(28.dp), tint = ServiceWash.ink) }
            Spacer(Modifier.size(16.dp))
            Column(Modifier.weight(1f)) {
                Text(s.user?.userName?.ifBlank { I18n.t(R.string.i18n_0375) } ?: I18n.t(R.string.i18n_0375), color = InkMid, fontSize = 13.sp)
                Spacer(Modifier.height(4.dp))
                Text(I18n.t(R.string.i18n_1215).format(s.user?.total ?: 0.0), fontSize = 21.sp, fontWeight = FontWeight.Bold, color = InkDark)
                if ((s.user?.giftBalance ?: 0.0) > 0.0) {
                    Text(I18n.t(R.string.i18n_1216).format(s.user!!.giftBalance), color = InkGray, fontSize = 11.sp)
                }
            }
            LiquidIconButton(onClick = model::refresh, enabled = !s.busy) {
                if (s.busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Icon(Icons.Outlined.Refresh, I18n.t(R.string.i18n_0214), tint = InkMid)
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(I18n.t(R.string.i18n_1217), color = InkGray, fontSize = 12.sp)
        Spacer(Modifier.height(10.dp))
        LogoutConfirmTextButton(
            text = I18n.t(R.string.i18n_1218),
            enabled = !s.busy,
            color = InkGray,
            fontSize = 12.sp,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
            onConfirm = model::logout,
        )
    }
}

/** 设备选择：机号 + 位置 + 状态 */
@Composable
private fun WasherDevicePicker(s: WasherUiState, model: WasherViewModel) {
    if (s.devices.isEmpty()) {
        LifeCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(I18n.t(R.string.i18n_1219), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = InkDark, modifier = Modifier.weight(1f))
                LiquidTextButton(onClick = model::openAddDevice, enabled = !s.busy) {
                    Text(I18n.t(R.string.i18n_1222), fontSize = 13.sp, color = ServiceWash.action, maxLines = 1, softWrap = false)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(I18n.t(R.string.i18n_1220), color = InkGray, fontSize = 12.sp)
        }
        return
    }
    LifeCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                I18n.tri("选择洗衣机", "Choose machine", "เลือกเครื่องซักผ้า"),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = InkDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            // 移除设备（仅从本机列表移除）
            LiquidTextButton(onClick = model::openRemoveDevice, enabled = !s.busy) {
                Text(I18n.tri("移除设备", "Remove", "ลบ"), fontSize = 13.sp, color = InkMid, maxLines = 1, softWrap = false)
            }
            // 添加设备（输入机身编码，与原 App 一致）
            LiquidTextButton(onClick = model::openAddDevice, enabled = !s.busy) {
                Text(I18n.tri("添加设备", "Add", "เพิ่ม"), fontSize = 13.sp, color = ServiceWash.action, maxLines = 1, softWrap = false)
            }
            LiquidIconButton(onClick = model::refresh, enabled = !s.busy) {
                if (s.busy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                else Icon(Icons.Outlined.Refresh, I18n.t(R.string.i18n_1223), tint = InkMid, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        s.devices.forEach { device ->
            WasherDeviceRow(device, device.imei == s.selectedImei, s.busy) { model.select(device.imei) }
            Spacer(Modifier.height(8.dp))
        }
        // 选中的机器工作中：底部提示文案自动换成进度条 + 剩余倒计时
        val working = s.devices.firstOrNull { it.imei == s.selectedImei }
            ?.takeIf { it.state == WasherState.WORKING || it.state == WasherState.CLEANING }
        if (working != null) {
            WasherDeviceProgress(s)
        }
    }
}

/** 设备卡片内的运行进度条：显示已洗进度 + 剩余时间（工作中自动出现） */
@Composable
private fun WasherDeviceProgress(s: WasherUiState) {
    val total = s.totalSeconds
    val remain = s.remainingSeconds
    Column(Modifier.fillMaxWidth().padding(top = 2.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(I18n.t(R.string.i18n_1225), fontSize = 12.sp, color = ServiceWash.ink, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Text(
                if (remain > 0) I18n.t(R.string.i18n_1226).format(remain / 60, remain % 60) else I18n.t(R.string.i18n_1227),
                fontSize = 12.sp,
                color = ServiceWash.ink,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.height(6.dp))
        // 始终用确定进度，避免 Material 不确定进度条渲染成断续的几段
        val progress = if (total > 0) {
            if (remain > 0) ((total - remain).toFloat() / total.toFloat()).coerceIn(0f, 1f) else 1f
        } else 0f
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
            color = ServiceWash.action,
        )
    }
}

@Composable
private fun WasherDeviceRow(device: WasherDevice, selected: Boolean, busy: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .background(if (selected) ServiceWash.soft else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .clickable(enabled = !busy, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(device.deviceName.ifBlank { device.imei }, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = InkDark)
                Spacer(Modifier.size(8.dp))
                Text(
                    device.stateName,
                    fontSize = 11.sp,
                    color = if (device.available) ServiceWash.action else InkGray,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(3.dp))
            Text(device.campusLocation(), color = InkMid, fontSize = 12.sp)
            if (device.model.isNotBlank()) {
                Text("机型 ${device.model}", color = InkGray, fontSize = 11.sp)
            }
        }
        if (selected) Icon(Icons.Outlined.Check, I18n.t(R.string.i18n_1228), Modifier.size(20.dp), tint = ServiceWash.ink)
    }
}

/** 模式选择：完美洗 / 标准洗 / 快速洗 / 单脱水 / 桶自洁 */
@Composable
private fun WasherModePicker(s: WasherUiState, model: WasherViewModel) {
    if (s.modes.isEmpty()) return
    LifeCard {
        Text(I18n.t(R.string.i18n_1229), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = InkDark)
        Spacer(Modifier.height(12.dp))
        s.modes.forEach { mode ->
            WasherModeRow(mode, mode.modelCode == s.selectedModel, s.busy) { model.pickModel(mode.modelCode) }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun WasherModeRow(mode: WasherMode, selected: Boolean, busy: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .background(if (selected) ServiceWash.soft else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .clickable(enabled = !busy, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(mode.modelName, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = InkDark)
            if (mode.modelTips.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(mode.modelTips, color = InkGray, fontSize = 11.sp)
            }
            // 模式时长不再单独展示：服务端 workMinute 与本地倒计时口径不一致（自洁给 4 实跑 3），且与名称/提示重复
        }
        Text(mode.priceText, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = if (selected) ServiceWash.ink else InkDark)
    }
}

/** 结算卡片 */
@Composable
private fun WasherPayCard(s: WasherUiState, model: WasherViewModel) {
    // s.device / s.mode 是派生属性（自定义 getter），智能转换不成立，先取到局部变量
    val device = s.device
    val mode = s.mode
    val pageCtx = LocalContext.current
    val authorDevice = com.fengshao.school.data.guard.FullMode.isFullMode()
    LifeCard {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = if (authorDevice) Alignment.CenterVertically else Alignment.Top,
        ) {
            Column(Modifier.weight(1f)) {
                Text(if (s.pendingStart) I18n.t(R.string.i18n_1230) else I18n.t(R.string.i18n_1231), color = InkMid, fontSize = 13.sp)
                Spacer(Modifier.height(4.dp))
                Text(s.mode?.priceText ?: "—", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = InkDark)
            }
            Column(horizontalAlignment = Alignment.End) {
                // 钱包余额（真实值）：原来这里显示「已消费 ￥x」——那是本次要付的价格，
                // 不是消费记录，读着像"已经花掉多少钱"，与事实不符。改显示真实余额。
                Text(
                    s.balanceYuan?.let { I18n.t(R.string.i18n_1232).format(it) } ?: I18n.t(R.string.i18n_1233),
                    color = InkMid, fontSize = 12.sp,
                )
                val payCtx = LocalContext.current
                // 未支付订单（设备待支付）在 3 次尝试内允许继续支付同一笔订单
                val waitPayRetry = device != null && device.state == WasherState.WAIT_PAY && s.payFailAttempts < 3
                val canPay = !s.busy && !s.payChecking && !s.pendingStart && s.mode != null &&
                    (s.mode?.price ?: 0.0) > 0.0 && (s.device?.available == true || waitPayRetry)
                if (authorDevice) {
                    // 作者设备：保持原样（微信/支付宝两个小按钮都可点）
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        // 锁定态点击给出原因反馈，避免灰按钮静默 no-op
                        fun onPayTap(channel: Int) {
                            if (canPay) {
                                model.orderAndPay(channel, findActivity(payCtx))
                            } else {
                                val reason = when {
                                    device != null && device.state == WasherState.WAIT_PAY -> com.fengshao.school.i18n.I18n.tri(
                                        "支付未成功已尝试 3 次，订单超时后设备会自动释放，请稍后刷新再试",
                                        "Payment failed 3 times. The device will be released after the order expires — refresh later.",
                                        "ชำระเงินไม่สำเร็จ 3 ครั้ง อุปกรณ์จะว่างเมื่อคำสั่งซื้อหมดอายุ กรุณารีเฟรชภายหลัง",
                                    )
                                    device != null && !device.available -> com.fengshao.school.i18n.I18n.tri(
                                        "设备${device.stateName}，暂不可用",
                                        "Device ${device.stateName} is unavailable",
                                        "อุปกรณ์ ${device.stateName} ใช้งานไม่ได้",
                                    )
                                    device == null -> I18n.t(R.string.i18n_1238)
                                    mode == null -> I18n.t(R.string.i18n_1239)
                                    else -> com.fengshao.school.i18n.I18n.tri(
                                        "请稍候再试",
                                        "Please try again shortly",
                                        "กรุณาลองใหม่ภายหลัง",
                                    )
                                }
                                model.message(reason)
                            }
                        }
                        // 微信支付小按钮（常驻，支付完也不消失）
                        Surface(
                            onClick = { onPayTap(0) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (canPay) Color(0xFF07C160) else Color(0xFFBDBDBD),
                        ) {
                            Text(I18n.t(R.string.i18n_1195), modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        // 支付宝小按钮
                        Surface(
                            onClick = { onPayTap(1) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (canPay) Color(0xFF1677FF) else Color(0xFFBDBDBD),
                        ) {
                            Text(I18n.t(R.string.i18n_1196), modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                } else {
                    // 普通用户：原微信/支付宝小按钮改为灰色标签「微信支付」「钱包支付」（点击弹 Toast 说明暂不可用）
                    // （支付宝直付改由主按钮承担；微信与钱包通道暂不可用，恢复后再点亮）
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val greyBg = if (IsDark) Color(0xFF33333A) else Color(0xFFDADAE1)
                        val greyFg = if (IsDark) Color(0x99FFFFFF) else Color(0xFF8C8C96)
                        val toastCtx = LocalContext.current
                        Surface(
                            onClick = {
                                android.widget.Toast.makeText(
                                    toastCtx,
                                    I18n.tri(
                                        "微信支付暂不可用，请使用支付宝支付",
                                        "WeChat Pay is unavailable here. Please use Alipay.",
                                        "WeChat Pay ใช้ไม่ได้ กรุณาใช้ Alipay",
                                    ),
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = greyBg,
                        ) {
                            Text(I18n.t(R.string.i18n_1195), modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                color = greyFg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Surface(
                            onClick = {
                                android.widget.Toast.makeText(
                                    toastCtx,
                                    I18n.tri(
                                        "钱包充值维护中，暂不可用，请使用支付宝支付",
                                        "Ulife wallet top-up is under maintenance. Please use Alipay.",
                                        "การเติมเงินกระเป๋าอยู่ระหว่างปรับปรุง กรุณาใช้ Alipay",
                                    ),
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = greyBg,
                        ) {
                            Text(I18n.tri("钱包支付", "Wallet pay", "จ่ายด้วยกระเป๋าเงิน"),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                color = greyFg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        if (s.pendingStart) {
            // 支付已确认但自动启动还没确认：这里只是兜底重试入口（官方流程由服务端自动启动）
            LiquidButton(
                onClick = model::startNow,
                enabled = !s.busy,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ServiceWash.action, contentColor = Color.White),
            ) {
                if (s.busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                else Text(I18n.t(R.string.i18n_1234), fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            }
            Spacer(Modifier.height(10.dp))
            Text(
                I18n.t(R.string.i18n_1235),
                color = InkGray, fontSize = 11.sp,
            )
        } else {
            // 设备「待支付」且失败次数 < 3：允许继续点击支付同一笔未支付订单
            val waitPayRetry = device != null && device.state == WasherState.WAIT_PAY && s.payFailAttempts < 3
            val ready2 = !s.busy && !s.payChecking && device != null && mode != null && (device.available || waitPayRetry)
            val isFree = (mode?.price ?: 0.0) <= 0.0
            // 主按钮：免费模式=直接下单并启动；有余额=余额支付；否则提示用右上角微信/支付宝
            val balanceEnough = (s.user?.total ?: 0.0) >= (mode?.price ?: 0.0) && (mode?.price ?: 0.0) > 0.0
            if (s.payChecking) {
                Row(
                    Modifier.fillMaxWidth().height(44.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = ServiceWash.action)
                    Spacer(Modifier.width(10.dp))
                    Text(I18n.t(R.string.i18n_1236), color = InkMid, fontSize = 14.sp)
                }
                LiquidTextButton(
                    onClick = model::recheckPay,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(I18n.t(R.string.i18n_1237), color = ServiceWash.action, fontSize = 13.sp) }
                Spacer(Modifier.height(4.dp))
            }
            LiquidButton(
                onClick = {
                    if (isFree) model.startFreeWash(findActivity(pageCtx))
                    else if (authorDevice) model.orderAndPay(-1, null)
                    else model.orderAndPay(1, findActivity(pageCtx))
                },
                enabled = if (authorDevice) ready2 && (isFree || balanceEnough) else ready2,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (authorDevice) ServiceWash.action else Color(0xFF1677FF),
                    contentColor = Color.White,
                    disabledContainerColor = if (authorDevice) Color.White.copy(alpha = 0.88f)
                        else if (IsDark) Color(0xFF2C2C33) else Color(0xFFE6E6EC),
                    disabledContentColor = if (authorDevice) InkDark
                        else if (IsDark) Color(0x99FFFFFF) else Color(0xFF9B9BA3),
                ),
            ) {
                if (s.busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                else Text(
                    when {
                        device == null -> I18n.t(R.string.i18n_1238)
                        mode == null -> I18n.t(R.string.i18n_1239)
                        device.state == WasherState.WAIT_PAY && s.payFailAttempts >= 3 ->
                            I18n.tri("设备未支付，暂不可用", "Device unpaid, unavailable", "อุปกรณ์ยังไม่ชำระ ใช้งานไม่ได้")
                        !device.available && !waitPayRetry -> "设备${device.stateName}，暂不可用"
                        isFree -> I18n.t(R.string.i18n_1240)
                        !authorDevice -> I18n.tri("支付宝支付", "Alipay", "ชำระด้วย Alipay")
                        balanceEnough -> "余额支付 ${mode.priceText}"
                        else -> I18n.t(R.string.i18n_1241)
                    },
                    fontWeight = FontWeight.SemiBold,
                    fontSize = if (authorDevice && !isFree && !balanceEnough && device != null && mode != null && !device.available && !waitPayRetry) 14.sp else 16.sp,
                )
            }
            // 普通用户主按钮下方不再显示说明文案；作者设备保留原说明
            if (authorDevice) {
                Spacer(Modifier.height(10.dp))
                Text(I18n.t(R.string.i18n_1242), color = InkMid, fontSize = 11.sp)
            }
        }
        if (s.orderNo.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text("订单号 ${s.orderNo}", color = InkGray, fontSize = 11.sp)
            // 已下单但未确认支付时，给一个手动查单入口（避免取消支付后干等）
            if (!s.pendingStart && !s.payChecking) {
                LiquidTextButton(onClick = model::recheckPay, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                    Text(I18n.t(R.string.i18n_1243), color = ServiceWash.action, fontSize = 12.sp)
                }
            }
        }
    }
}

/** 找 Activity：Compose 里拿不到 Activity 时沿 ContextWrapper 链向上找（支付宝/微信支付要用） */
private fun findActivity(context: Context): Activity? {
    var ctx = context
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

/**
 * 钱包充值卡：微信 / 支付宝充值。
 *
 * 悠生活原生只支持余额支付洗衣机，钱不够必须先充钱包。
 *
 */
@Composable
internal fun WasherRechargeCard(s: WasherUiState, model: WasherViewModel) {
    val context = LocalContext.current
    LifeCard {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(I18n.t(R.string.i18n_1244), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = InkDark)
                    Text(
                        s.balanceYuan?.let { I18n.t(R.string.i18n_1245).format(it) } ?: I18n.t(R.string.i18n_1246),
                        fontSize = 12.sp, color = InkMid,
                    )
                }
                LiquidTextButton(onClick = { model.toggleRecharge() }) {
                    Text(if (s.rechargePanel) I18n.t(R.string.i18n_1247) else I18n.t(R.string.i18n_1248), color = ServiceWash.action, fontWeight = FontWeight.SemiBold)
                }
            }
            if (s.rechargePanel) {
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("5", "10", "20", "50", "100").forEach { v ->
                        val selected = s.rechargeAmount == v
                        Surface(
                            onClick = { model.setRechargeAmount(v) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) ServiceWash.action else CardWhite,
                            border = null,
                        ) {
                            Text(
                                "￥$v",
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                color = if (selected) Color.White else InkDark,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 14.sp,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = s.rechargeAmount,
                    onValueChange = model::setRechargeAmount,
                    label = { Text(I18n.t(R.string.i18n_0232)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                LiquidButton(
                    onClick = { model.recharge(0, findActivity(context)) },
                    enabled = !s.recharging,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF07C160), contentColor = Color.White),
                ) {
                    if (s.recharging) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                    else Text("微信充值 ￥${s.rechargeAmount}", fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(8.dp))
                LiquidButton(
                    onClick = { model.recharge(1, findActivity(context)) },
                    enabled = !s.recharging,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1677FF), contentColor = Color.White),
                ) {
                    Text("支付宝充值 ￥${s.rechargeAmount}", fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(8.dp))
                // 钱包余额支付（payWay=3）：服务端直接扣悠生活钱包，不弹收银台。
                // 余额不足时按钮禁用并提示差额（悠洗原 App 也是余额 >= 金额才显示该项）。
                val walletBal = s.balanceYuan ?: 0.0
                val rechargeAmt = s.rechargeAmount.toDoubleOrNull() ?: 0.0
                val walletEnough = walletBal >= rechargeAmt && rechargeAmt > 0
                LiquidButton(
                    onClick = { model.recharge(3, findActivity(context)) },
                    enabled = !s.recharging && walletEnough,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF9500), contentColor = Color.White),
                ) {
                    Text("钱包余额支付 ￥${s.rechargeAmount}（余 %.2f）".format(walletBal), fontWeight = FontWeight.SemiBold)
                }
                if (!walletEnough && rechargeAmt > 0) {
                    Text(
                        I18n.t(R.string.i18n_1249).format(
                            (rechargeAmt - walletBal).coerceAtLeast(0.0)),
                        color = InkGray, fontSize = 11.sp,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    I18n.t(R.string.i18n_1250),
                    color = InkGray, fontSize = 11.sp,
                )
            }
        }
    }
}
