package com.fengshao.school.ui.xuexitong
import com.fengshao.school.i18n.I18n
import com.fengshao.school.R

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import com.fengshao.school.ui.glass.LiquidButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import com.fengshao.school.ui.glass.LiquidIconButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fengshao.school.data.xuexitong.NoticeFormat
import com.fengshao.school.ui.profile.AccountEntryRow
import com.fengshao.school.ui.profile.SavedAccountsSection
import com.fengshao.school.ui.profile.SettingsHint
import com.fengshao.school.ui.profile.SettingsItem
import com.fengshao.school.ui.profile.SettingsSection
import com.fengshao.school.ui.profile.SettingsSwitchItem
import com.fengshao.school.ui.profile.SettingsValue
import com.fengshao.school.ui.profile.maskAccount
import com.fengshao.school.ui.theme.BrandGreen
import com.fengshao.school.ui.welcome.WelcomeFieldFocusTracker
import com.fengshao.school.ui.theme.InkDark
import com.fengshao.school.ui.theme.InkGray
import com.fengshao.school.ui.service.LifeCard

@Composable
internal fun XuexitongLogin(
    state: XuexitongUiState,
    model: XuexitongViewModel,
    showHeading: Boolean = true,
    submitLabel: String = I18n.t(R.string.i18n_0999),
) {
    var showPassword by rememberSaveable { mutableStateOf(false) }
    LifeCard {
        if (showHeading) {
            Text(
                if (state.addingAccount) I18n.t(R.string.i18n_1450) else I18n.t(R.string.i18n_1400),
                fontSize = 21.sp, fontWeight = FontWeight.Bold, color = InkDark,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                if (state.addingAccount) I18n.t(R.string.i18n_1451)
                else I18n.t(R.string.i18n_1336),
                color = InkGray, fontSize = 12.sp,
            )
            Spacer(Modifier.height(20.dp))
        }
        OutlinedTextField(
            value = state.loginAccount,
            onValueChange = model::account,
            label = { Text(I18n.t(R.string.i18n_1452)) },
            singleLine = true,
            enabled = !state.busy,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth().then(WelcomeFieldFocusTracker()),
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = state.loginPassword,
            onValueChange = model::password,
            label = { Text(I18n.t(R.string.i18n_0188)) },
            singleLine = true,
            enabled = !state.busy,
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                LiquidIconButton(onClick = { showPassword = !showPassword }) {
                    Icon(
                        if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        if (showPassword) I18n.t(R.string.i18n_1453) else I18n.t(R.string.i18n_1454),
                        tint = InkGray,
                    )
                }
            },
            modifier = Modifier.fillMaxWidth().then(WelcomeFieldFocusTracker()),
        )
        Spacer(Modifier.height(18.dp))
        LiquidButton(
            onClick = model::login,
            enabled = !state.busy && state.loginAccount.isNotBlank() && state.loginPassword.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = BrandGreen, contentColor = Color.White),
        ) {
            if (state.busy) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
            } else {
                Text(submitLabel, fontWeight = FontWeight.SemiBold)
            }
        }
        if (state.addingAccount) {
            com.fengshao.school.ui.glass.LiquidTextButton(
                onClick = model::cancelAddAccount,
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(I18n.t(R.string.i18n_0253), fontSize = 12.sp, color = InkGray) }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            I18n.t(R.string.i18n_1455),
            color = InkGray,
            fontSize = 11.sp,
            lineHeight = 17.sp,
        )
    }
}

@Composable
internal fun XuexitongNotificationPermissionEffect(model: XuexitongViewModel) {
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) model.setNotifyEnabled(true) else model.notifyPermissionDenied()
    }
    LaunchedEffect(state.loggedIn, state.sessionExpired, state.notifyEnabled) {
        if (!state.loggedIn || state.sessionExpired || !state.notifyEnabled) return@LaunchedEffect
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return@LaunchedEffect
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@Composable
internal fun XuexitongAccountPage(state: XuexitongUiState, model: XuexitongViewModel) {
    var askLogout by remember { mutableStateOf(false) }
    if (state.loggedIn && !state.sessionExpired && !state.addingAccount) {
        SettingsSection {
            SettingsValue(I18n.t(R.string.i18n_0191), maskAccount(state.phone))
            SettingsValue(I18n.t(R.string.i18n_0329), I18n.t(R.string.i18n_0208))
            SettingsValue(I18n.t(R.string.i18n_1456), NoticeFormat.fetchAge(state.lastFetchAt))
            SettingsItem(
                I18n.t(R.string.i18n_1004),
                Icons.Outlined.Refresh,
                value = if (state.busy) I18n.t(R.string.i18n_1457) else null,
                enabled = !state.busy,
            ) { model.refresh() }
        }
        SettingsSection(I18n.t(R.string.i18n_0152)) {
            SettingsSwitchItem(
                title = I18n.t(R.string.i18n_1458),
                icon = Icons.Outlined.Notifications,
                subtitle = "每 ${com.fengshao.school.data.xuexitong.XuexitongNoticeScheduler.PERIOD_MINUTES} 分钟检查新通知",
                checked = state.notifyEnabled,
                onChange = model::setNotifyEnabled,
            )
        }
        SettingsHint(I18n.t(R.string.i18n_1459))
        SettingsSection(danger = true) {
            SettingsItem(
                I18n.t(R.string.i18n_1460),
                Icons.AutoMirrored.Outlined.Logout,
                enabled = !state.busy,
                danger = true,
            ) { askLogout = true }
        }
    } else {
        if (state.sessionExpired) {
            SettingsHint(I18n.t(R.string.i18n_1461), error = true)
        }
        XuexitongLogin(
            state = state,
            model = model,
            submitLabel = if (state.sessionExpired) I18n.t(R.string.i18n_0998) else I18n.t(R.string.i18n_0999),
        )
        if (state.loggedIn) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                Text(
                    I18n.t(R.string.i18n_1460),
                    color = NoticeMeta,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clickable(enabled = !state.busy) { askLogout = true }
                        .padding(8.dp),
                )
            }
        }
    }
    if (askLogout) {
        com.fengshao.school.ui.glass.LogoutConfirmDialog(
            enabled = !state.busy,
            onConfirm = {
                askLogout = false
                model.logout()
            },
            onDismiss = { askLogout = false },
        )
    }
    SavedAccountsSection(
        entries = state.accounts.map { a ->
            AccountEntryRow(
                id = a.phone,
                title = maskAccount(a.phone),
                subtitle = when {
                    a.phone == state.phone && state.loggedIn && !state.sessionExpired -> I18n.t(R.string.i18n_0208)
                    a.expired -> I18n.t(R.string.i18n_1410)
                    a.loggedIn -> I18n.t(R.string.i18n_0208)
                    else -> I18n.t(R.string.i18n_0324)
                },
                active = a.phone == state.phone,
                loggedIn = a.loggedIn && !a.expired,
            )
        },
        busy = state.busy,
        title = I18n.t(R.string.i18n_1462),
        onSwitch = model::switchAccount,
        onRemove = model::removeAccount,
    )
    if (!state.addingAccount) {
        SettingsSection {
            SettingsItem(
                I18n.t(R.string.i18n_1463), Icons.Outlined.Add,
                subtitle = I18n.t(R.string.i18n_1464),
                enabled = !state.busy,
                onClick = model::beginAddAccount,
            )
        }
    }
    state.message?.let { SettingsHint(it, state.error) }
}
