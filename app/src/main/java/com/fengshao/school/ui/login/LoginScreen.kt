package com.fengshao.school.ui.login
import com.fengshao.school.i18n.I18n
import com.fengshao.school.R

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import com.fengshao.school.ui.glass.LiquidButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.fengshao.school.i18n.Text
import com.fengshao.school.ui.glass.LiquidTextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fengshao.school.ui.MainViewModel
import com.fengshao.school.ui.welcome.WelcomeFieldFocusTracker
import com.fengshao.school.ui.theme.BrandGreen
import com.fengshao.school.ui.theme.BrandGreenSoft
import com.fengshao.school.ui.glass.liquidGlassPanel
import com.fengshao.school.ui.theme.CardWhite
import com.fengshao.school.ui.theme.InkDark
import com.fengshao.school.ui.theme.InkGray
import com.fengshao.school.ui.theme.InkMid

@Composable
fun LoginScreen(viewModel: MainViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Box(
        Modifier
            .fillMaxSize()
            .background(com.fengshao.school.ui.theme.SageBg)
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 26.dp)
        ) {
            Spacer(Modifier.height(64.dp))

            // 品牌区
            Box(
                Modifier.size(64.dp).clip(CircleShape).background(BrandGreenSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Outlined.CalendarMonth,
                    contentDescription = null,
                    tint = BrandGreen,
                    modifier = Modifier.size(30.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(I18n.t(R.string.i18n_0297), fontSize = 28.sp, fontWeight = FontWeight.Bold, color = InkDark)
            Text(
                if (state.addingTeachingAccount) I18n.t(R.string.i18n_0298)
                else I18n.t(R.string.i18n_0299),
                fontSize = 13.sp, color = InkMid,
            )
            Spacer(Modifier.height(26.dp))

            TeachingLoginForm(viewModel)

            if (state.addingTeachingAccount) {
                LiquidTextButton(
                    onClick = { viewModel.cancelAddTeachingAccount() },
                    enabled = !state.loginBusy,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) { Text(I18n.t(R.string.i18n_0253), fontSize = 13.sp, color = InkMid) }
            }

            Spacer(Modifier.height(18.dp))
            Text(
                I18n.tri(
                    "账号密码仅保存在本机（系统级加密存储），\n课表数据直连学校教务系统获取",
                    "Account and password are stored only on this device (system-level encryption).\nTimetable data comes directly from the school's academic system.",
                    "บัญชีและรหัสผ่านถูกเก็บไว้ในเครื่องนี้เท่านั้น (เข้ารหัสระดับระบบ)\nข้อมูลตารางเรียนดึงจากระบบการศึกษาของโรงเรียนโดยตรง",
                ),
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = InkGray,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            LiquidTextButton(onClick = { viewModel.reopenWelcome() }, enabled = !state.loginBusy,
                modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(I18n.t(R.string.i18n_0301), fontSize = 12.sp, color = InkMid)
            }
        }
    }
}

@Composable
internal fun TeachingLoginForm(viewModel: MainViewModel, submitLabel: String = I18n.t(R.string.i18n_0143)) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    var account by rememberSaveable { mutableStateOf(state.settings.account) }
    var password by remember { mutableStateOf("") }
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var remember by rememberSaveable { mutableStateOf(true) }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .liquidGlassPanel(shape = RoundedCornerShape(24.dp))
            .padding(20.dp)
    ) {
        FieldLabel(I18n.t(R.string.i18n_0229))
        OutlinedTextField(
            value = account,
            onValueChange = { account = it.filter { c -> c.isDigit() }.take(20) },
            placeholder = { Text(I18n.t(R.string.i18n_0302), color = InkGray) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.fillMaxWidth().then(WelcomeFieldFocusTracker()),
            colors = focusColors(),
        )

        Spacer(Modifier.height(14.dp))
        FieldLabel(I18n.t(R.string.i18n_0188))
        OutlinedTextField(
            value = password,
            onValueChange = { password = it.take(64) },
            placeholder = { Text(I18n.t(R.string.i18n_0303), color = InkGray) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                Icon(
                    if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    contentDescription = I18n.t(R.string.i18n_0304),
                    tint = InkGray,
                    modifier = Modifier
                        .size(20.dp)
                        .clickable { showPassword = !showPassword },
                )
            },
            modifier = Modifier.fillMaxWidth().then(WelcomeFieldFocusTracker()),
            colors = focusColors(),
        )
        Text(
            I18n.tri(
                "5-18位数字，字母，特殊字符组成",
                "5–18 characters: digits, letters, or special characters",
                "5-18 ตัว: ตัวเลข ตัวอักษร หรืออักขระพิเศษ",
            ),
            fontSize = 10.5.sp,
            lineHeight = 14.sp,
            color = InkGray,
            modifier = Modifier.padding(top = 4.dp, start = 2.dp),
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { remember = !remember }
                .padding(top = 4.dp),
        ) {
            Checkbox(
                checked = remember,
                onCheckedChange = { remember = it },
                colors = CheckboxDefaults.colors(checkedColor = BrandGreen),
            )
            Text(I18n.t(R.string.i18n_0305), fontSize = 13.sp, color = InkMid)
        }

        Text(
            I18n.t(R.string.i18n_0306),
            fontSize = 11.sp,
            color = InkGray,
            modifier = Modifier.padding(top = 6.dp),
        )
        Text(
            I18n.t(R.string.i18n_0307),
            fontSize = 11.sp,
            color = Color(0xFFB4541F),
            modifier = Modifier.padding(top = 4.dp),
        )

        Spacer(Modifier.height(14.dp))

        LiquidButton(
            onClick = {
                viewModel.login(account.trim(), password, state.settings.baseUrl, remember)
            },
            enabled = !state.loginBusy,
            shape = RoundedCornerShape(24.dp),
            colors = ButtonDefaults.buttonColors(containerColor = BrandGreen, contentColor = Color.White),
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
            if (state.loginBusy) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(20.dp),
                )
            } else {
                Text(submitLabel, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        state.loginError?.let { message ->
            Spacer(Modifier.height(10.dp))
            Text(
                message,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = InkMid,
        modifier = Modifier.padding(bottom = 6.dp),
    )
}

@Composable
private fun focusColors() = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
    focusedBorderColor = BrandGreen,
    cursorColor = BrandGreen,
    unfocusedContainerColor = CardWhite,
    focusedContainerColor = CardWhite,
)