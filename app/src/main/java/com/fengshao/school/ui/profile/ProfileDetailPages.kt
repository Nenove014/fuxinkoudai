package com.fengshao.school.ui.profile
import com.fengshao.school.i18n.I18n
import com.fengshao.school.ui.glass.*
import com.fengshao.school.i18n.Text

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fengshao.school.BuildConfig
import com.fengshao.school.R
import com.fengshao.school.data.log.LogExporter
import com.fengshao.school.ui.MainUiState
import com.fengshao.school.ui.MainViewModel
import com.fengshao.school.ui.washer.*
import com.fengshao.school.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun LoadingHint(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = BrandGreen)
        Text(text, color = InkGray, fontSize = 12.sp)
    }
}

@Composable
internal fun SyncSummary(state: MainUiState, onSync: () -> Unit, onRelogin: () -> Unit = {}) {
    val busy = state.syncing || state.backgroundSyncing
    val error = state.syncMessage ?: state.backgroundSyncError
    val status = when {
        busy -> I18n.t(R.string.i18n_0312)
        error != null -> I18n.t(R.string.i18n_0313)
        state.settings.lastSyncAt > 0 -> I18n.t(R.string.i18n_0314)
        else -> I18n.t(R.string.i18n_0315)
    }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(BrandGreenSoft).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(Icons.Outlined.Sync, null, tint = BrandGreen, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f)) {
            Text("当前状态：$status", color = InkDark, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            val at = state.settings.lastSyncAt
            val time = if (at > 0) Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern(I18n.t(R.string.i18n_0121), Locale.CHINA)) else I18n.t(R.string.i18n_0316)
            Text("上次同步：$time", color = InkGray, fontSize = 11.sp, modifier = Modifier.padding(top = 3.dp))
        }
        LiquidTextButton(onClick = onSync, enabled = !busy) {
            if (busy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = BrandGreen)
            else Text(I18n.t(R.string.i18n_0317), fontSize = 12.sp)
        }
    }
    // 凭据类失败（密码错 / 登录过期 / 锁定）用同一份密码再点一次「立即同步」必然还是失败，
// 还可能把账号推向 5 次锁定，所以这里给的是「重新输入密码」。
if (!busy && state.authFailed) {
        Spacer(Modifier.height(10.dp))
        LiquidButton(
            onClick = onRelogin,
            modifier = Modifier.fillMaxWidth().height(46.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = DangerFg, contentColor = Color.White),
        ) { Text(I18n.t(R.string.i18n_0318), fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
    }
    error?.takeUnless { busy || state.authFailed }?.let { SettingsHint(it, error = true) }
}

@Composable
internal fun WasherAccountPage(state: WasherUiState, model: WasherViewModel, confirm: (String) -> Unit, onAdd: () -> Unit = {}) {
    if (state.loggedIn) {
        ServiceAccountDetails(
            maskAccount(state.phone), state.busy, I18n.t(R.string.i18n_0170),
            { confirm("washer-login") }, { confirm("washer") },
        )
        SettingsSection {
            SettingsValue(I18n.t(R.string.i18n_0319), state.user?.userName?.takeIf { it.isNotBlank() } ?: I18n.t(R.string.i18n_0320))
            SettingsValue(I18n.t(R.string.i18n_0321), I18n.t(R.string.i18n_0322).format(state.user?.total ?: 0.0))
            SettingsValue("已绑定设备", "${state.devices.size} 台")
        }
        SettingsHint(I18n.t(R.string.i18n_0323))
    } else WasherLogin(state, model)
    SavedAccountsSection(
        entries = state.accounts.map { a ->
            AccountEntryRow(
                id = a.phone,
                title = maskAccount(a.phone),
                subtitle = if (a.loggedIn) I18n.t(R.string.i18n_0208) else I18n.t(R.string.i18n_0324),
                active = a.phone == state.phone,
                loggedIn = a.loggedIn,
            )
        },
        busy = state.busy,
        title = I18n.t(R.string.i18n_0325),
        onSwitch = model::switchAccount,
        onRemove = model::removeAccount,
    )
    SettingsSection {
        SettingsItem(
            I18n.t(R.string.i18n_0326), Icons.Outlined.Add,
            subtitle = I18n.t(R.string.i18n_0327),
            enabled = !state.busy,
            onClick = onAdd,
        )
    }
    if (state.busy) LoadingHint(I18n.t(R.string.i18n_0328))
    state.message?.let { SettingsHint(it, state.error) }
}

/** 电费账号页（多账号切换 + 房间/电量概览） */
@Composable
internal fun ElecAccountPage(
    state: com.fengshao.school.ui.elec.ElecUiState,
    model: com.fengshao.school.ui.elec.ElecViewModel,
    onAdd: () -> Unit,
) {
    if (state.loggedIn) {
        SettingsSection {
            SettingsValue(I18n.t(R.string.i18n_0191), maskAccount(state.phone))
            SettingsValue(I18n.t(R.string.i18n_0329), I18n.t(R.string.i18n_0208))
            SettingsValue(I18n.t(R.string.i18n_0226), state.roomDesc.ifBlank { I18n.t(R.string.i18n_0330) })
            SettingsValue(I18n.t(R.string.i18n_0029), "${state.quantity.ifBlank { "--" }} ${state.unit.ifBlank { I18n.t(R.string.i18n_0019) }}")
        }
    } else {
        SettingsHint(I18n.t(R.string.i18n_0331))
    }
    SavedAccountsSection(
        entries = state.accounts.map { a ->
            AccountEntryRow(
                id = a.phone,
                title = maskAccount(a.phone),
                subtitle = a.roomDesc.ifBlank { if (a.loggedIn) I18n.t(R.string.i18n_0208) else I18n.t(R.string.i18n_0324) },
                active = a.phone == state.phone,
                loggedIn = a.loggedIn,
            )
        },
        busy = state.busy || state.paying,
        title = I18n.t(R.string.i18n_0332),
        onSwitch = model::switchAccount,
        onRemove = model::removeAccount,
    )
    SettingsSection {
        SettingsItem(
            I18n.t(R.string.i18n_0333), Icons.Outlined.Add,
            subtitle = I18n.t(R.string.i18n_0334),
            enabled = !state.busy && !state.paying,
            onClick = onAdd,
        )
    }
    var askLogout by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    if (state.loggedIn) {
        SettingsSection(danger = true) {
            SettingsItem(
                I18n.t(R.string.i18n_0335), Icons.AutoMirrored.Outlined.Logout,
                enabled = !state.busy && !state.paying, danger = true,
            ) { askLogout = true }
        }
    }
    if (askLogout) {
        com.fengshao.school.ui.glass.LogoutConfirmDialog(
            enabled = !state.busy && !state.paying,
            onConfirm = {
                askLogout = false
                model.logout()
            },
            onDismiss = { askLogout = false },
        )
    }
    state.message?.let { SettingsHint(it, state.error) }
}

@Composable
private fun ServiceAccountDetails(account: String, busy: Boolean, name: String, relogin: () -> Unit, logout: () -> Unit) {
    SettingsSection {
        SettingsValue(I18n.t(R.string.i18n_0191), account); SettingsValue(I18n.t(R.string.i18n_0329), I18n.t(R.string.i18n_0208))
        SettingsItem(I18n.t(R.string.i18n_0336), Icons.AutoMirrored.Outlined.Login, enabled = !busy, onClick = relogin)
    }
    SettingsSection(danger = true) {
        SettingsItem("退出${name}账户", Icons.AutoMirrored.Outlined.Logout, enabled = !busy, danger = true, onClick = logout)
    }
}

@Composable
internal fun AboutPage(
    openLicenses: () -> Unit,
    state: MainUiState,
    onCheckUpdate: () -> Unit,
    onOpenUpdate: (com.fengshao.school.data.update.UpdateInfo) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Image(painterResource(R.drawable.ic_launcher_playstore), I18n.t(R.string.i18n_0337), Modifier.size(72.dp).clip(RoundedCornerShape(18.dp)))
        Text(I18n.t(R.string.i18n_0297), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = InkDark)
        // 版本号连点 8 下：开发者模式开关（开关状态保存在 FullMode，界面自动重组）
        val fullModeCtx = LocalContext.current
        var versionTaps by remember { mutableStateOf(0) }
        var lastVersionTapAt by remember { mutableStateOf(0L) }
        Text(
            I18n.tri("版本 ${BuildConfig.VERSION_NAME}", "Version ${BuildConfig.VERSION_NAME}", "เวอร์ชัน ${BuildConfig.VERSION_NAME}"),
            color = InkGray,
            fontSize = 13.sp,
            modifier = Modifier.clickable {
                val now = System.currentTimeMillis()
                versionTaps = if (now - lastVersionTapAt > 1500L) 1 else versionTaps + 1
                lastVersionTapAt = now
                if (versionTaps >= 8) {
                    versionTaps = 0
                    val next = !com.fengshao.school.data.guard.FullMode.enabled
                    com.fengshao.school.data.guard.FullMode.setFullMode(next)
                    com.fengshao.school.data.log.AppLog.event("DevMode", "toggle", "enabled" to next)
                    android.widget.Toast.makeText(
                        fullModeCtx,
                        I18n.tri(
                            if (next) "已开启开发者模式" else "已关闭开发者模式",
                            if (next) "Developer mode enabled" else "Developer mode disabled",
                            if (next) "เปิดโหมดนักพัฒนาแล้ว" else "ปิดโหมดนักพัฒนาแล้ว",
                        ),
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
            },
        )
    }
    // 关于页显示在线更新入口（由 UpdateChecker.UPDATE_ENABLED 总开关控制）
    if (com.fengshao.school.data.update.UpdateChecker.UPDATE_ENABLED) {
        com.fengshao.school.ui.update.UpdateRow(
            checking = state.updateChecking,
            latest = state.updateAvailable,
            hint = state.updateHint,
            hintError = state.updateHintError,
            onCheck = {
                val found = state.updateAvailable
                if (found != null) onOpenUpdate(found) else onCheckUpdate()
            },
        )
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var exporting by remember { mutableStateOf(false) }
    var exportResult by remember { mutableStateOf<LogExporter.Result?>(null) }
    fun doExport() {
        if (exporting) return
        scope.launch {
            exporting = true
            val r = withContext(Dispatchers.IO) {
                runCatching { LogExporter.exportToday(context) }.getOrElse { e ->
                    LogExporter.Result(ok = false, error = e.message ?: "导出失败")
                }
            }
            exporting = false
            exportResult = r
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            doExport()
        } else {
            exportResult = LogExporter.Result(
                ok = false,
                error = I18n.tri(
                    "未授予存储权限，无法把日志保存到「下载」文件夹",
                    "Storage permission denied; cannot save logs to Downloads",
                    "ไม่ได้อนุญาตสิทธิ์พื้นที่จัดเก็บ ไม่สามารถบันทึกบันทึกไปยังโฟลเดอร์ดาวน์โหลดได้",
                ),
            )
        }
    }
    SettingsSection {
        SettingsItem(
            title = I18n.tri("导出日志", "Export logs", "ส่งออกบันทึก"),
            icon = Icons.Outlined.BugReport,
            subtitle = I18n.tri(
                "把今天的使用日志导出到「下载」文件夹，便于反馈问题",
                "Export today's app logs to Downloads for troubleshooting",
                "ส่งออกบันทึกการใช้งานวันนี้ไปยังโฟลเดอร์ดาวน์โหลด เพื่อช่วยตรวจสอบปัญหา",
            ),
            showLoading = exporting,
            divider = true,
        ) {
            val needPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
                PackageManager.PERMISSION_GRANTED
            if (needPermission) {
                permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            } else {
                doExport()
            }
        }
        SettingsItem(I18n.t(R.string.i18n_0338), Icons.Outlined.Description, onClick = openLicenses)
    }
    SettingsHint(I18n.t(R.string.i18n_0339))
    exportResult?.let { r ->
        AlertDialog(
            onDismissRequest = { exportResult = null },
            title = {
                Text(
                    if (r.ok) I18n.tri("日志已导出", "Logs exported", "ส่งออกบันทึกแล้ว")
                    else I18n.tri("导出失败", "Export failed", "ส่งออกล้มเหลว"),
                )
            },
            text = {
                Text(
                    if (r.ok) {
                        I18n.tri(
                            "今天的使用日志已导出到：\n${r.path}\n\n可在「文件管理 → 下载 / Download」中找到该文件。",
                            "Today's logs were exported to:\n${r.path}\n\nFind it in File Manager → Downloads.",
                            "ส่งออกบันทึกของวันนี้ไปที่:\n${r.path}\n\nดูได้ใน ตัวจัดการไฟล์ → ดาวน์โหลด",
                        )
                    } else {
                        r.error.ifBlank { I18n.tri("导出失败，请稍后重试", "Export failed, please try again", "ส่งออกล้มเหลว โปรดลองอีกครั้ง") }
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = { exportResult = null }) {
                    Text(I18n.tri("知道了", "OK", "รับทราบ"))
                }
            },
        )
    }
}

@Composable
internal fun LicensesPage(model: ProfileInfoViewModel) {
    val state by model.licenses.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { model.loadLicenses() }
    if (state.loading) LoadingHint(I18n.t(R.string.i18n_0340))
    state.error?.let {
        SettingsHint(it, error = true)
        LiquidTextButton(onClick = model::loadLicenses) { Text(I18n.t(R.string.i18n_0296)) }
    }
    if (state.text.isNotBlank()) Text(state.text, fontSize = 12.sp, lineHeight = 19.sp, color = InkMid)
    if (!state.loading && state.error == null && state.text.isBlank()) SettingsHint(I18n.t(R.string.i18n_0341))
}

@Composable
internal fun CourseManagement(state: MainUiState, model: MainViewModel) {
    val courses = state.schedule?.courses.orEmpty().sortedWith(compareBy({ it.dayOfWeek }, { it.startPeriod }))
    val custom = state.settings.customCourses
    val hidden = state.settings.hiddenCourses
    var pendingDelete by remember { mutableStateOf<com.fengshao.school.data.model.CustomCourse?>(null) }
    var dayFilter by remember { mutableStateOf<Int?>(null) }
    var periodFilter by remember { mutableStateOf<Int?>(null) }
    var onlyPending by remember { mutableStateOf(false) }

    fun pendingCourse(day: Int, start: Int, end: Int, place: String): Boolean =
        day !in 1..7 || start <= 0 || end <= 0 || place.isBlank()

    fun matches(day: Int, start: Int, end: Int, place: String): Boolean {
        val pending = pendingCourse(day, start, end, place)
        // 平时把待定课程隐藏；打开「仅看待定课程」时反过来只看待定项
        if (onlyPending) {
            if (!pending) return false
        } else if (pending) {
            return false
        }
        if (dayFilter != null && day != dayFilter) return false
        val p = periodFilter
        if (p != null && p !in start..end) return false
        return true
    }

    val visibleCourses = courses.filter { matches(it.dayOfWeek, it.startPeriod, it.endPeriod, it.place) }
    val visibleCustom = custom.filter { matches(it.dayOfWeek, it.startPeriod, it.endPeriod, it.place) }
    val dayNames = listOf(I18n.t(R.string.i18n_0342), I18n.t(R.string.i18n_0343), I18n.t(R.string.i18n_0344), I18n.t(R.string.i18n_0345), I18n.t(R.string.i18n_0346), I18n.t(R.string.i18n_0347), I18n.t(R.string.i18n_0348))

    SettingsHint(I18n.t(R.string.i18n_0349))
    if (hidden.isNotEmpty()) LiquidTextButton(onClick = model::restoreAllCourses) { Text(I18n.t(R.string.i18n_0350)) }

    // 筛选：课程多时按星期 / 节次快速定位；时间或地点待定的课程默认折叠
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(I18n.t(R.string.i18n_0351), color = InkGray, fontSize = 11.sp)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FilterChip(selected = dayFilter == null, onClick = { dayFilter = null }, label = { Text(I18n.t(R.string.i18n_0352)) })
            (1..7).forEach { d ->
                FilterChip(
                    selected = dayFilter == d,
                    onClick = { dayFilter = if (dayFilter == d) null else d },
                    label = { Text("周${dayNames[d - 1]}") },
                )
            }
        }
        Text(I18n.t(R.string.i18n_0353), color = InkGray, fontSize = 11.sp)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FilterChip(selected = periodFilter == null, onClick = { periodFilter = null }, label = { Text(I18n.t(R.string.i18n_0352)) })
            (1..12).forEach { p ->
                FilterChip(
                    selected = periodFilter == p,
                    onClick = { periodFilter = if (periodFilter == p) null else p },
                    label = { Text("第${p}节") },
                )
            }
        }
        FilterChip(
            selected = onlyPending,
            onClick = { onlyPending = !onlyPending },
            label = { Text(I18n.t(R.string.i18n_0354)) },
        )
        Text("当前显示 教务 ${visibleCourses.size}/${courses.size} 项 · 手动 ${visibleCustom.size}/${custom.size} 项", color = InkGray, fontSize = 11.sp)
    }
    if (courses.isEmpty() && custom.isEmpty()) SettingsHint(if (state.syncing || state.backgroundSyncing) I18n.t(R.string.i18n_0355) else I18n.t(R.string.i18n_0356))
    else if (visibleCourses.isEmpty() && visibleCustom.isEmpty()) {
        SettingsHint(
            when {
                onlyPending -> I18n.t(R.string.i18n_0357)
                courses.any { pendingCourse(it.dayOfWeek, it.startPeriod, it.endPeriod, it.place) } ||
                    custom.any { pendingCourse(it.dayOfWeek, it.startPeriod, it.endPeriod, it.place) } ->
                    I18n.t(R.string.i18n_0358)
                else -> I18n.t(R.string.i18n_0359)
            }
        )
    }
    if (visibleCourses.isNotEmpty()) SettingsSection("教务课程 · ${visibleCourses.size} 项") {
        visibleCourses.forEach { course ->
            val isHidden = course.stableKey in hidden
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(course.name, color = if (isHidden) InkGray else InkDark, fontSize = 14.sp,
                        textDecoration = if (isHidden) TextDecoration.LineThrough else null)
                    val day = dayNames.getOrElse(course.dayOfWeek - 1) { "?" }
                    Text("周$day 第${course.startPeriod}-${course.endPeriod}节 · ${course.place.ifBlank { "待定" }} · ${course.teacher.takeIf { it.isNotBlank() }?.let { I18n.personName(it) } ?: "—"} · ${course.weeksText}",
                        color = InkGray, fontSize = 11.sp, lineHeight = 16.sp)
                }
                LiquidTextButton(onClick = { model.toggleCourseHidden(course.stableKey) }) { Text(if (isHidden) I18n.t(R.string.i18n_0360) else I18n.t(R.string.i18n_0361)) }
            }
        }
    }
    if (visibleCustom.isNotEmpty()) SettingsSection("手动添加 · ${visibleCustom.size} 项") {
        visibleCustom.forEach { course ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(course.name, color = InkDark, fontSize = 14.sp)
                    val day = dayNames.getOrElse(course.dayOfWeek - 1) { "?" }
                    Text("周$day · 第${course.startPeriod}-${course.endPeriod}节 · ${course.place.ifBlank { "待定" }} · ${course.startWeek}-${course.endWeek}周", color = InkGray, fontSize = 11.sp, lineHeight = 16.sp)
                }
                LiquidTextButton(onClick = { pendingDelete = course }) { Text(I18n.t(R.string.i18n_0362), color = DangerFg) }
            }
        }
    }
    pendingDelete?.let { course ->
        AlertDialog(onDismissRequest = { pendingDelete = null }, title = { Text(I18n.t(R.string.i18n_0363)) },
            text = { Text(course.name) }, confirmButton = { LiquidTextButton(onClick = { model.removeCustomCourse(course); pendingDelete = null }) { Text(I18n.t(R.string.i18n_0362), color = DangerFg) } },
            dismissButton = { LiquidTextButton(onClick = { pendingDelete = null }) { Text(I18n.t(R.string.i18n_0204)) } }, containerColor = CardWhite)
    }
}
