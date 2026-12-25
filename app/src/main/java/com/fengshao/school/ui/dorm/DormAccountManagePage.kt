package com.fengshao.school.ui.dorm

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fengshao.school.data.dorm.DormCheckInStore
import com.fengshao.school.i18n.I18n
import com.fengshao.school.ui.glass.LiquidIconButton
import com.fengshao.school.ui.profile.SettingsHint
import com.fengshao.school.ui.profile.SettingsItem
import com.fengshao.school.ui.profile.SettingsSection
import com.fengshao.school.ui.profile.SettingsValue
import com.fengshao.school.ui.theme.InkDark
import com.fengshao.school.ui.theme.appBackground

/** 我的 → 校园服务 → 数字福信账号管理页。 */
@Composable
fun DormAccountManagePage(onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember { DormCheckInStore(context) }
    var token by remember { mutableStateOf(store.token()) }
    var showLogin by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }

    if (showLogin) {
        DormLoginPage(
            onCancel = { showLogin = false },
            onToken = { newToken ->
                store.saveToken(newToken)
                token = newToken
                showLogin = false
                Toast.makeText(
                    context,
                    I18n.tri("数字福信登录成功", "Signed in to Digital FJPIT", "เข้าสู่ระบบ Digital FJPIT สำเร็จ"),
                    Toast.LENGTH_SHORT,
                ).show()
            },
        )
        return
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(appBackground())
            .statusBarsPadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LiquidIconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = I18n.tri("返回", "Back", "กลับ"),
                    tint = InkDark,
                    modifier = Modifier.padding(4.dp),
                )
            }
            Text(
                I18n.tri("数字福信", "Digital FJPIT", "Digital FJPIT"),
                color = InkDark,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 6.dp),
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 8.dp, bottom = 60.dp),
        ) {
            if (token.isNotBlank()) {
                SettingsSection {
                    SettingsValue(
                        I18n.tri("登录状态", "Status", "สถานะ"),
                        I18n.tri("已登录", "Signed in", "เข้าสู่ระบบแล้ว"),
                    )
                    SettingsValue(
                        I18n.tri("登录方式", "Sign-in method", "วิธีเข้าสู่ระบบ"),
                        I18n.tri("数字福信统一身份认证", "Digital FJPIT account", "บัญชี Digital FJPIT"),
                    )
                }
                SettingsSection {
                    SettingsItem(
                        I18n.tri("重新登录", "Sign in again", "เข้าสู่ระบบอีกครั้ง"),
                        Icons.AutoMirrored.Outlined.Login,
                    ) { showLogin = true }
                }
                SettingsSection(danger = true) {
                    SettingsItem(
                        I18n.tri("退出数字福信账号", "Sign out", "ออกจากบัญชี"),
                        Icons.AutoMirrored.Outlined.Logout,
                        danger = true,
                    ) { showLogoutConfirm = true }
                }
                SettingsHint(
                    I18n.tri(
                        "数字福信账号用于归寝打卡；退出后需要重新登录才能签到。",
                        "Digital FJPIT is used for dorm check-in. You need to sign in again after signing out.",
                        "บัญชี Digital FJPIT ใช้สำหรับเช็คอินหอพัก หลังออกจากระบบต้องเข้าสู่ระบบอีกครั้ง",
                    )
                )
            } else {
                SettingsHint(
                    I18n.tri(
                        "尚未登录数字福信，登录后可使用归寝打卡（晚归寝签到）。",
                        "Not signed in to Digital FJPIT. Sign in to use dorm check-in.",
                        "ยังไม่ได้เข้าสู่ระบบ Digital FJPIT เข้าสู่ระบบเพื่อใช้เช็คอินหอพัก",
                    )
                )
                SettingsSection {
                    SettingsItem(
                        I18n.tri("登录数字福信", "Sign in to Digital FJPIT", "เข้าสู่ระบบ Digital FJPIT"),
                        Icons.AutoMirrored.Outlined.Login,
                        subtitle = I18n.tri("支持手机验证码登录", "Phone SMS code sign-in", "เข้าสู่ระบบด้วยรหัส SMS"),
                    ) { showLogin = true }
                }
            }
        }
    }

    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            title = {
                Text(
                    I18n.tri("退出数字福信账号", "Sign out", "ออกจากบัญชี"),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    I18n.tri(
                        "退出后需要重新登录才能使用归寝打卡，确定退出吗？",
                        "You will need to sign in again to use dorm check-in. Sign out?",
                        "หลังออกจากระบบจะต้องเข้าสู่ระบบอีกครั้งเพื่อใช้เช็คอินหอพัก ยืนยันหรือไม่?",
                    ),
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showLogoutConfirm = false
                    store.clear()
                    token = ""
                }) {
                    Text(I18n.tri("退出", "Sign out", "ออก"), color = Color(0xFFE53935))
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirm = false }) {
                    Text(I18n.tri("取消", "Cancel", "ยกเลิก"))
                }
            },
        )
    }
}
