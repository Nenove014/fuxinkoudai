package com.fengshao.school.ui.welcome
import com.fengshao.school.i18n.I18n
import com.fengshao.school.R

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.BatteryAlert
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import com.fengshao.school.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import android.content.pm.PackageManager
import androidx.compose.ui.unit.sp
import com.fengshao.school.ui.theme.CardWhite
import com.fengshao.school.ui.theme.InkDark
import com.fengshao.school.ui.theme.InkGray
import com.fengshao.school.ui.theme.InkMid
import com.fengshao.school.ui.theme.ServiceWash

/**
 * 权限说明页（欢迎流程内 & 我的→应用设置 共用）。
 *
 * 设计：每一行本身就是一个按钮 —— 点哪一项就只申请那一项权限，右侧箭头提示可点。
 * 不再有「一键开启」把全部权限一次性要下来（用户要求按需逐项授权）。
 * 相机与蓝牙权限用于归寝打卡（蓝牙信标范围判定 + 人脸采集上传）。
 */
private data class PermissionItem(
    val icon: ImageVector,
    val title: String,
    val benefit: String,
    val permissions: List<String>,
)

private fun permissionItems(): List<PermissionItem> = buildList {
    add(
        PermissionItem(
            Icons.Outlined.Notifications,
            I18n.t(R.string.i18n_1300),
            I18n.t(R.string.i18n_1301),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList(),
        )
    )
    add(
        PermissionItem(
            Icons.Outlined.LocationOn,
            I18n.t(R.string.i18n_1302),
            I18n.t(R.string.i18n_1303),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
            else listOf(Manifest.permission.ACCESS_FINE_LOCATION),
        )
    )
    add(
        PermissionItem(
            Icons.Outlined.PhotoCamera,
            I18n.tri("相机", "Camera", "กล้อง"),
            I18n.tri(
                "归寝打卡人脸采集与上传（仅拍照时使用）",
                "Used for dorm check-in face capture and upload (only while taking the photo)",
                "ใช้สำหรับเก็บภาพใบหน้าและอัปโหลดเพื่อเช็คอินหอพัก (ใช้เฉพาะตอนถ่ายภาพ)",
            ),
            listOf(Manifest.permission.CAMERA),
        )
    )
    add(
        PermissionItem(
            Icons.Outlined.BatteryAlert,
            I18n.t(R.string.i18n_1304),
            I18n.t(R.string.i18n_1305),
            emptyList(),
        )
    )
}

@Composable
internal fun WelcomePermissions() {
    PermissionExplainer()
}

/**
 * 每行都可点击、只申请该项权限。
 *
 * 两个关键点（踩过的坑）：
 * 1. **只能有一个 launcher**：原先在 forEach 里为每项各建一个
 *    rememberLauncherForActivityResult，它们共用同一个 ActivityResultRegistry key，
 *    互相覆盖导致「点了不弹系统授权」。这里统一用一个 launcher + pending 状态。
 * 2. **已授权的项显示绿色勾且不可点**；用户去系统设置关掉权限后回到页面，
 *    用 LifecycleResumeEffect 重新检查，勾会变回箭头。
 */
@Composable
internal fun PermissionExplainer() {
    val items = remember { permissionItems() }
    val context = LocalContext.current
    var grantedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }

    fun checkAll() {
        grantedKeys = items.filter { item ->
            if (item.permissions.isEmpty()) {
                batteryOptimizationIgnored(context)
            } else {
                item.permissions.all {
                    ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
                }
            }
        }.map { it.title }.toSet()
    }

    // 首次进入 + 从系统设置返回时都重新核对
    LifecycleResumeEffect(Unit) {
        checkAll()
        onPauseOrDispose { }
    }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { checkAll() }

    Column(Modifier.fillMaxWidth()) {
        items.forEach { item ->
            val granted = item.title in grantedKeys
            val requestable = item.permissions.isNotEmpty()
            Surface(
                onClick = {
                    when {
                        granted -> Unit
                        requestable -> launcher.launch(item.permissions.toTypedArray())
                        else -> openBatteryOptimizationSettings(context)
                    }
                },
                shape = RoundedCornerShape(18.dp),
                color = CardWhite,
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            ) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(item.icon, null, tint = ServiceWash.action, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = InkDark)
                        Spacer(Modifier.height(4.dp))
                        Text(item.benefit, fontSize = 12.sp, color = InkMid, lineHeight = 18.sp)
                    }
                    when {
                        granted -> Icon(
                            Icons.Outlined.CheckCircle,
                            I18n.t(R.string.i18n_1306),
                            tint = com.fengshao.school.ui.theme.BrandGreen,
                            modifier = Modifier.size(22.dp),
                        )
                        else -> Icon(
                            Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            I18n.t(R.string.i18n_1307),
                            tint = InkGray,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        // 兜底：若系统已「永久拒绝」该权限，点箭头不会再弹窗，这里给一条直达通道
        Surface(
            onClick = {
                runCatching {
                    val intent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                }
            },
            shape = RoundedCornerShape(12.dp),
            color = CardWhite,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(I18n.t(R.string.i18n_1308), fontSize = 12.sp, color = ServiceWash.action, modifier = Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = InkGray, modifier = Modifier.size(18.dp))
            }
        }
    }
}

private fun batteryOptimizationIgnored(context: Context): Boolean {
    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
    return runCatching { pm.isIgnoringBatteryOptimizations(context.packageName) }.getOrDefault(false)
}

/** 「后台运行」：优先弹系统「忽略电池优化」授权对话框，其次电池优化列表，最后应用详情 */
private fun openBatteryOptimizationSettings(context: Context) {
    if (!batteryOptimizationIgnored(context)) {
        val direct = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:" + context.packageName),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(direct) }.isSuccess) return
    }
    val list = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (runCatching { context.startActivity(list) }.isSuccess) return
    runCatching {
        context.startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + context.packageName),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
