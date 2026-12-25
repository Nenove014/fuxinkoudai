package com.fengshao.school.ui.dorm

import android.content.Context
import android.widget.Toast
import com.fengshao.school.data.log.AppLog
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fengshao.school.R
import com.fengshao.school.data.dorm.DormAuthApi
import com.fengshao.school.i18n.I18n
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

private enum class DormLoginMode { SMS, CODE }

private val AccentOrange = Color(0xFFFF6032)
private val HintGray = Color(0xFFB6BAC0)
private val BtnDisabledBg = Color(0xFFF1F3F6)

/**
 * 数字福信手机验证码登录页；登录成功后回传 idToken。
 */
@Composable
fun DormLoginPage(
    onCancel: () -> Unit,
    onToken: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var mode by remember { mutableStateOf(DormLoginMode.SMS) }
    var phone by remember { mutableStateOf("") }
    var smsCode by remember { mutableStateOf("") }
    var smsNonce by remember { mutableStateOf("") }
    var countdown by remember { mutableIntStateOf(0) }
    var agreed by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showAgreement by remember { mutableStateOf(false) }
    var pendingAgreeAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var policyDialog by remember { mutableStateOf<Int?>(null) }
    var showHelp by remember { mutableStateOf(false) }

    val prefs = remember { context.getSharedPreferences("dorm_device", Context.MODE_PRIVATE) }
    val deviceId = remember {
        prefs.getString("device_id", null) ?: UUID.randomUUID().toString().replace("-", "").take(24).also {
            prefs.edit().putString("device_id", it).apply()
        }
    }
    val clientId = remember {
        prefs.getString("client_id", null) ?: UUID.randomUUID().toString().replace("-", "").also {
            prefs.edit().putString("client_id", it).apply()
        }
    }
    val api = remember { DormAuthApi(deviceId = deviceId, clientId = clientId) }

    fun requireAgree(action: () -> Unit) {
        if (agreed) action() else {
            pendingAgreeAction = action
            showAgreement = true
        }
    }

    fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()

    fun sendSms(resend: Boolean = false) {
        if (loading) return
        val mobile = phone.trim()
        if (!resend && !Regex("^1\\d{10}$").matches(mobile)) {
            val msg = I18n.tri("请输入正确的手机号", "Enter a valid phone number", "กรุณากรอกหมายเลขโทรศัพท์ให้ถูกต้อง")
            errorMsg = msg
            toast(msg)
            return
        }
        loading = true
        errorMsg = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    if (resend) {
                        api.smsSend(mobile, smsNonce)
                    } else {
                        val initNonce = api.smsInit()
                        api.smsSend(mobile, initNonce)
                    }
                }
            }
            loading = false
            result.onSuccess { newNonce ->
                smsNonce = newNonce
                smsCode = ""
                countdown = 60
                mode = DormLoginMode.CODE
            }.onFailure {
                val raw = it.message.orEmpty()
                AppLog.w("DormLogin", "sendSms fail: ${it.javaClass.simpleName}: $raw")
                errorMsg = raw.takeIf { m -> m.isNotBlank() }
                    ?: I18n.tri("发送验证码失败", "Failed to send code", "ส่งรหัสไม่สำเร็จ")
            }
        }
    }

    fun submitCode() {
        if (loading) return
        val code = smsCode.trim()
        if (code.length < 4) {
            errorMsg = I18n.tri("请输入4位验证码", "Enter the 4-digit code", "กรุณากรอกรหัส 4 หลัก")
            return
        }
        loading = true
        errorMsg = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { api.smsLogin(phone.trim(), code, smsNonce) }
            }
            loading = false
            result.onSuccess { onToken(it.idToken) }
                .onFailure {
                    val raw = it.message.orEmpty()
                    AppLog.w("DormLogin", "smsLogin fail: ${it.javaClass.simpleName}: $raw")
                    errorMsg = when {
                        raw.contains("请求无效") || raw.contains("Invalid") ->
                            I18n.tri("验证码错误或已过期，请重新获取", "Code incorrect or expired, request a new one", "รหัสไม่ถูกต้องหรือหมดอายุ กรุณาขอรหัสใหม่")
                        raw.isNotBlank() -> raw
                        else -> I18n.tri("验证码错误", "Incorrect code", "รหัสไม่ถูกต้อง")
                    }
                    smsCode = ""
                }
        }
    }

    LaunchedEffect(countdown) {
        if (countdown > 0) {
            delay(1000)
            countdown--
        }
    }

    LaunchedEffect(smsCode, mode) {
        if (mode == DormLoginMode.CODE && smsCode.length == 4 && !loading) {
            submitCode()
        }
    }

    if (mode == DormLoginMode.CODE) {
        SmsCodeScreen(
            phone = phone,
            code = smsCode,
            onCodeChange = { v ->
                smsCode = v.filter { it.isDigit() }.take(4)
                errorMsg = null
            },
            countdown = countdown,
            loading = loading,
            errorMsg = errorMsg,
            onBack = {
                if (!loading) {
                    mode = DormLoginMode.SMS
                    smsCode = ""
                    errorMsg = null
                }
            },
            onResend = { if (countdown == 0 && !loading) sendSms(resend = true) },
        )
        return
    }

    Box(Modifier.fillMaxSize().imePadding()) {
        Image(
            painter = painterResource(R.drawable.dorm_login_bg),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.18f)))

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 8.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).clickable { if (!loading) onCancel() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = I18n.tri("返回", "Back", "กลับ"),
                        tint = Color.White.copy(alpha = 0.92f),
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    I18n.tri("手机验证码登录", "Phone verification", "เข้าสู่ระบบด้วยรหัสโทรศัพท์"),
                    color = Color.White,
                    fontSize = 30.sp,
                    modifier = Modifier.padding(start = 25.dp, top = 18.dp),
                )
                Spacer(Modifier.height(30.dp))
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 25.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        I18n.tri("国家地区", "Region", "ประเทศ/ภูมิภาค"),
                        color = Color.White,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(vertical = 15.dp),
                    )
                    Text(
                        I18n.tri("中国", "China", "จีน"),
                        color = Color.White,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(start = 10.dp, top = 15.dp, bottom = 15.dp),
                    )
                }
                Spacer(Modifier.height(5.dp))
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 25.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("+86", color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(vertical = 15.dp))
                    Spacer(Modifier.width(10.dp))
                    LoginField(
                        value = phone,
                        onValueChange = { v ->
                            phone = v.filter { it.isDigit() }.take(11)
                            errorMsg = null
                        },
                        hint = I18n.tri("请输入手机号", "Enter phone number", "กรุณากรอกหมายเลขโทรศัพท์"),
                        keyboardType = KeyboardType.Phone,
                        fontSize = 14,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(30.dp))
                LoginButton(
                    text = I18n.tri("登 录", "Sign in", "เข้าสู่ระบบ"),
                    ready = phone.length == 11,
                    loading = loading,
                    onClick = { requireAgree { sendSms() } },
                )
                errorMsg?.let {
                    Text(
                        it,
                        color = Color(0xFFFFD7CE),
                        fontSize = 13.sp,
                        modifier = Modifier.padding(start = 25.dp, end = 25.dp, top = 10.dp),
                    )
                }
                Text(
                    I18n.tri("登录遇到问题", "Login help", "พบปัญหาในการเข้าสู่ระบบ"),
                    color = Color.White,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clickable { showHelp = true }
                        .padding(20.dp),
                )
            }

            Column(Modifier.fillMaxWidth()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .clickable { agreed = !agreed },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        painter = painterResource(
                            if (agreed) R.drawable.dorm_login_privacy_select else R.drawable.dorm_login_privacy_normal
                        ),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        I18n.tri(
                            "我已阅读并同意《用户协议》和《隐私政策指引》",
                            "I agree to the User Agreement and Privacy Policy",
                            "ฉันได้อ่านและยอมรับข้อตกลงผู้ใช้และนโยบายความเป็นส่วนตัว",
                        ),
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showAgreement) {
        AgreementDialog(
            onDismiss = {
                showAgreement = false
                pendingAgreeAction = null
            },
            onAgree = {
                agreed = true
                showAgreement = false
                val action = pendingAgreeAction
                pendingAgreeAction = null
                action?.invoke()
            },
            onOpenPolicy = { policyDialog = it },
        )
    }

    policyDialog?.let { type ->
        AlertDialog(
            onDismissRequest = { policyDialog = null },
            title = {
                Text(
                    if (type == 0) I18n.tri("用户协议", "User Agreement", "ข้อตกลงผู้ใช้")
                    else I18n.tri("隐私政策指引", "Privacy Policy", "นโยบายความเป็นส่วนตัว"),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    if (type == 0) I18n.tri(
                        "本应用仅用于福建信息职业技术学院在校学生查询个人课表、电费、洗衣机与归寝打卡等校园服务。登录数字福信即表示你同意仅将账号用于本人校园服务查询，不用于任何其他用途。",
                        "This app is only for Fujian Polytechnic of Information Technology students to access personal timetable, electricity, laundry and dorm check-in services. Signing in to Digital FJPIT means you agree to use the account only for your own campus services.",
                        "แอปนี้ใช้สำหรับนักศึกษาในการดูตารางเรียน ค่าไฟฟ้า เครื่องซักผ้า และเช็คอินหอพักเท่านั้น การเข้าสู่ระบบหมายถึงคุณยินยอมใช้บัญชีเพื่อบริการส่วนตัวของคุณเท่านั้น",
                    )
                    else I18n.tri(
                        "登录数字福信时仅使用学校统一身份认证返回的登录凭证；本应用不会上传、保存你的账号密码与短信验证码，登录凭证仅保存在本机用于访问学校服务。",
                        "Signing in to Digital FJPIT only uses the credential returned by the school's unified authentication. This app does not upload or store your password or SMS code; the credential is kept locally only for campus services.",
                        "การเข้าสู่ระบบใช้เพียงข้อมูลรับรองที่ได้จากระบบยืนยันตัวตนของโรงเรียน แอปไม่ส่งหรือบันทึกรหัสผ่านและรหัส SMS ของคุณ ข้อมูลรับรองถูกเก็บไว้ในเครื่องเพื่อใช้บริการของโรงเรียนเท่านั้น",
                    ),
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = { policyDialog = null }) {
                    Text(I18n.tri("知道了", "Got it", "รับทราบ"))
                }
            },
        )
    }

    if (showHelp) {
        AlertDialog(
            onDismissRequest = { showHelp = false },
            title = { Text(I18n.tri("登录遇到问题", "Login help", "พบปัญหาในการเข้าสู่ระบบ"), fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    I18n.tri(
                        "1. 收不到短信验证码：请确认手机号已绑定学工账号，或稍后重试。\n2. 手机号未绑定：请联系学校信息中心处理。\n3. 登录失败或频繁提示验证码错误：请稍后重新获取验证码。\n4. 也可以尝试切换网络（Wi-Fi / 移动数据）后重试。",
                        "1. No SMS code: make sure your phone number is bound to your student account, or try again later.\n2. Phone not bound: contact the school IT center.\n3. Too many wrong-code errors: request a new code later.\n4. You can also switch network (Wi-Fi / mobile data) and retry.",
                        "1. ไม่ได้รับรหัส SMS: โปรดตรวจสอบว่าหมายเลขโทรศัพท์ผูกกับบัญชีนักศึกษาแล้ว หรือลองใหม่ภายหลัง\n2. ยังไม่ได้ผูกหมายเลข: ติดต่อศูนย์ไอทีของโรงเรียน\n3. กรอกรหัสผิดหลายครั้ง: โปรดขอรหัสใหม่ภายหลัง\n4. ลองเปลี่ยนเครือข่าย (Wi-Fi / ข้อมูลมือถือ) แล้วลองใหม่",
                    ),
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = { showHelp = false }) {
                    Text(I18n.tri("知道了", "Got it", "รับทราบ"))
                }
            },
        )
    }
}

@Composable
private fun LoginField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    fontSize: Int = 16,
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = TextStyle(
            color = Color.White,
            fontSize = fontSize.sp,
            fontWeight = FontWeight.Normal,
        ),
        cursorBrush = SolidColor(Color.White),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = modifier,
        decorationBox = { innerTextField ->
            Box(
                Modifier.fillMaxWidth().height(52.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) {
                    Text(hint, color = HintGray, fontSize = fontSize.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                innerTextField()
            }
        },
    )
}

@Composable
private fun LoginButton(
    text: String,
    ready: Boolean,
    loading: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 25.dp)
            .height(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (ready) AccentOrange else BtnDisabledBg)
            .clickable(enabled = !loading) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = if (ready) Color.White else HintGray,
                strokeWidth = 2.dp,
            )
        } else {
            Text(
                text,
                color = if (ready) Color.White else HintGray,
                fontSize = 17.sp,
            )
        }
    }
}

@Composable
private fun SmsCodeScreen(
    phone: String,
    code: String,
    onCodeChange: (String) -> Unit,
    countdown: Int,
    loading: Boolean,
    errorMsg: String?,
    onBack: () -> Unit,
    onResend: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { delay(150); focusRequester.requestFocus() }
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.White)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).clickable(enabled = !loading) { onBack() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = I18n.tri("返回", "Back", "กลับ"),
                    tint = Color(0xFF1D1D1F),
                    modifier = Modifier.size(24.dp),
                )
            }
            Text(
                I18n.tri("输入验证码", "Enter code", "กรอกรหัส"),
                color = Color(0xFF1D1D1F),
                fontSize = 28.sp,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
        Spacer(Modifier.height(34.dp))
        Text(
            I18n.tri("验证码已发送至", "Code sent to", "ส่งรหัสไปที่"),
            color = Color(0xFFA0A4AB),
            fontSize = 14.sp,
            modifier = Modifier.padding(start = 25.dp),
        )
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 25.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("+86", color = Color(0xFF1D1D1F), fontSize = 14.sp)
            Spacer(Modifier.width(10.dp))
            Text(phone, color = Color(0xFF1D1D1F), fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            Text(
                if (countdown > 0) I18n.tri("${countdown}s 后重发", "Resend in ${countdown}s", "ส่งอีกครั้งใน ${countdown}s")
                else I18n.tri("重新发送", "Resend", "ส่งอีกครั้ง"),
                color = if (countdown > 0) Color(0xFF1D1D1F) else AccentOrange,
                fontSize = 13.sp,
                modifier = Modifier.clickable(enabled = countdown == 0 && !loading) { onResend() },
            )
        }
        Spacer(Modifier.height(50.dp))
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 25.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                repeat(4) { i ->
                    val ch = code.getOrNull(i)?.toString().orEmpty()
                    Column(
                        Modifier.weight(1f).padding(horizontal = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            ch,
                            color = Color(0xFF1D1D1F),
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.height(38.dp),
                        )
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(if (ch.isNotEmpty()) AccentOrange else Color(0xFFD5D8DD))
                        )
                    }
                }
            }
            BasicTextField(
                value = code,
                onValueChange = onCodeChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .focusRequester(focusRequester),
                singleLine = true,
                textStyle = TextStyle(color = Color.Transparent, fontSize = 1.sp),
                cursorBrush = SolidColor(Color.Transparent),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        }
        if (loading) {
            Spacer(Modifier.height(30.dp))
            CircularProgressIndicator(
                Modifier.align(Alignment.CenterHorizontally).size(26.dp),
                color = AccentOrange,
                strokeWidth = 2.5.dp,
            )
        }
        errorMsg?.let {
            Spacer(Modifier.height(16.dp))
            Text(
                it,
                color = Color(0xFFE53935),
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 25.dp),
            )
        }
    }
}

@Composable
private fun AgreementDialog(
    onDismiss: () -> Unit,
    onAgree: () -> Unit,
    onOpenPolicy: (Int) -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier.fillMaxSize(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                    .background(Color.White)
                    .navigationBarsPadding()
                    .padding(top = 22.dp, bottom = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.fillMaxWidth()) {
                    Text(
                        I18n.tri("请阅读并同意以下条款", "Please read and agree", "โปรดอ่านและยอมรับข้อกำหนด"),
                        color = Color(0xFF1D1D1F),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                    )
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(end = 14.dp)
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFD9D9D9))
                            .clickable { onDismiss() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("×", color = Color.White, fontSize = 17.sp)
                    }
                }
                Spacer(Modifier.height(30.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        I18n.tri("《用户协议》", "User Agreement", "ข้อตกลงผู้ใช้"),
                        color = AccentOrange,
                        fontSize = 17.sp,
                        modifier = Modifier.clickable { onOpenPolicy(0) },
                    )
                    Text(
                        I18n.tri("《隐私政策指引》", "Privacy Policy", "นโยบายความเป็นส่วนตัว"),
                        color = AccentOrange,
                        fontSize = 17.sp,
                        modifier = Modifier.clickable { onOpenPolicy(1) },
                    )
                }
                Spacer(Modifier.height(30.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 25.dp)
                        .height(44.dp)
                        .clip(RoundedCornerShape(50))
                        .background(AccentOrange)
                        .clickable { onAgree() },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        I18n.tri("同意并继续", "Agree and continue", "ยอมรับและดำเนินการต่อ"),
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}
