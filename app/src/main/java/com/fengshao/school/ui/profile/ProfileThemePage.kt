package com.fengshao.school.ui.profile

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import com.fengshao.school.ui.glass.LiquidButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import com.fengshao.school.ui.glass.LiquidTextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fengshao.school.R
import com.fengshao.school.data.SpecialDates
import com.fengshao.school.data.local.AppSettings
import com.fengshao.school.i18n.I18n
import com.fengshao.school.i18n.Text
import com.fengshao.school.ui.MainViewModel
import com.fengshao.school.ui.theme.BrandGreen
import com.fengshao.school.ui.theme.InkDark
import com.fengshao.school.ui.theme.InkGray
import com.fengshao.school.ui.theme.InkMid
import com.fengshao.school.ui.theme.IsDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.math.roundToInt

internal const val PROFILE_AVATAR_FILE = "profile_avatar.jpg"

/** 把相册选中的图片居中裁成正方形、缩到 320px 存 JPEG；默认存首页头像，也可指定独立文件名。 */
internal fun saveProfileAvatar(
    context: android.content.Context,
    uri: Uri,
    fileName: String = PROFILE_AVATAR_FILE,
): Boolean = runCatching {
    // 读入上限 20MB：防止选到超大图/异常流把内存撑爆
    val maxBytes = 20 * 1024 * 1024
    val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > maxBytes) return false
            out.write(buf, 0, n)
        }
        out.toByteArray()
    } ?: return false
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false
    var sample = 1
    while (bounds.outWidth / sample > 720 || bounds.outHeight / sample > 720) sample *= 2
    val decoded = BitmapFactory.decodeByteArray(
        bytes, 0, bytes.size,
        BitmapFactory.Options().apply { inSampleSize = sample },
    ) ?: return false
    val side = minOf(decoded.width, decoded.height).coerceAtLeast(1)
    val square = Bitmap.createBitmap(decoded, (decoded.width - side) / 2, (decoded.height - side) / 2, side, side)
    val scaled = Bitmap.createScaledBitmap(square, 320, 320, true)
    val out = java.io.ByteArrayOutputStream()
    scaled.compress(Bitmap.CompressFormat.JPEG, 90, out)
    java.io.File(context.filesDir, fileName).writeBytes(out.toByteArray())
    true
}.getOrDefault(false)

internal fun removeProfileAvatar(context: android.content.Context) {
    runCatching { java.io.File(context.filesDir, PROFILE_AVATAR_FILE).delete() }
}

/**
 * 「我的 → 主题」：自定义课表首页顶部的大图（头像）、名称与名称下方文案。
 * 三项都留空即保持默认的随时间 emoji、问候语与天气。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileThemePage(settings: AppSettings, model: MainViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember(settings.profileName) { mutableStateOf(settings.profileName) }
    var motto by remember(settings.profileMotto) { mutableStateOf(settings.profileMotto) }
    // 「我的」页个性签名：与课程首页的名称下方自定义文案互不冲突
    var signature by remember(settings.profileSignature) { mutableStateOf(settings.profileSignature) }
    var mode by remember(settings.profileMottoMode) { mutableStateOf(settings.profileMottoMode) }
    // 当前打开日期选择器的倒计时类型：null / "graduation" / "birthday"
    var datePickerFor by remember { mutableStateOf<String?>(null) }
    var avatar by remember { mutableStateOf<Bitmap?>(null) }
    // 头像圆角百分比：0=直角，50=正圆；拖动时上方的预览区实时变化
    var corner by remember(settings.profileAvatarCorner) {
        mutableStateOf(settings.profileAvatarCorner.coerceIn(0, 50))
    }
    // 头像旋转：速度（度/秒，0=关闭）与方向（true=顺时针）
    var spinSpeed by remember(settings.profileAvatarSpinSpeed) {
        mutableStateOf(settings.profileAvatarSpinSpeed.coerceIn(0, 60))
    }
    var spinClockwise by remember(settings.profileAvatarSpinClockwise) {
        mutableStateOf(settings.profileAvatarSpinClockwise)
    }
    var gender by remember(settings.profileGender) {
        mutableStateOf(settings.profileGender)
    }
    // 本专业学费（元/学年）：空 = 按教务专业名自动匹配；课程洞察按 学年 ÷ 2 换算每学期
    var yearlyFee by remember(settings.tuitionFee) {
        mutableStateOf(if (settings.tuitionFee > 0) settings.tuitionFee.toString() else "")
    }
    val previewSpin = rememberAvatarSpinAngleState(spinSpeed, spinClockwise, enabled = avatar != null)

    LaunchedEffect(settings.profileAvatarVersion) {
        avatar = withContext(Dispatchers.IO) {
            if (settings.profileAvatarVersion <= 0L) null
            else runCatching {
                BitmapFactory.decodeFile(java.io.File(context.filesDir, PROFILE_AVATAR_FILE).absolutePath)
            }.getOrNull()
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) { saveProfileAvatar(context, uri) }
                if (ok) model.setProfileHeader(name, motto, System.currentTimeMillis(), mode, corner, spinSpeed, spinClockwise)
            }
        }
    }

    val dirty = name.trim() != settings.profileName || motto.trim() != settings.profileMotto ||
        signature.trim() != settings.profileSignature ||
        mode != settings.profileMottoMode || corner != settings.profileAvatarCorner ||
        spinSpeed != settings.profileAvatarSpinSpeed || spinClockwise != settings.profileAvatarSpinClockwise ||
        gender != settings.profileGender ||
        yearlyFee.trim() != (if (settings.tuitionFee > 0) settings.tuitionFee.toString() else "")
    val previewCaption = when (mode) {
        "custom" -> motto.trim().ifBlank { I18n.t(R.string.theme_preview_caption) }
        "graduation" -> SpecialDates.graduationCaption(settings.graduationEpochDay)
        "birthday" -> SpecialDates.birthdayCaption(settings.birthdayEpochDay)
        else -> I18n.t(R.string.theme_preview_caption)
    }

    SettingsSection(I18n.t(R.string.theme_preview)) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(46.dp).clip(RoundedCornerShape(percent = corner))
                    .background(if (IsDark) Color(0xFF2C2C32) else Color(0xFFEFF0F3)),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = avatar
                if (bmp != null) {
                    Image(bmp.asImageBitmap(), null, contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().graphicsLayer { rotationZ = previewSpin.value })
                } else {
                    Text("🌤️", fontSize = 26.sp)
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    name.trim().ifBlank { I18n.t(R.string.theme_preview_name) },
                    fontSize = 20.sp, fontWeight = FontWeight.Bold, color = InkDark,
                    maxLines = 1,
                )
                Text(
                    previewCaption,
                    fontSize = 12.sp, color = InkGray, maxLines = 1,
                )
            }
        }
    }

    SettingsSection(I18n.t(R.string.theme_avatar)) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LiquidTextButton(onClick = {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Text(I18n.t(R.string.theme_pick_avatar), color = BrandGreen) }
                if (settings.profileAvatarVersion > 0L) {
                    LiquidTextButton(onClick = {
                        scope.launch {
                            withContext(Dispatchers.IO) { removeProfileAvatar(context) }
                            model.setProfileHeader(name, motto, 0L, mode, corner)
                        }
                    }) { Text(I18n.t(R.string.theme_remove_avatar), color = DangerFg) }
                }
            }
            // 头像圆角：拖动时上方预览实时跟随，满意再点底部保存
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        I18n.t(R.string.i18n_1528),
                        fontSize = 13.sp,
                        color = InkMid,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        if (corner >= 50) I18n.t(R.string.i18n_1529) else "${corner * 2}%",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = BrandGreen,
                    )
                }
                Slider(
                    value = corner.toFloat(),
                    onValueChange = { corner = it.roundToInt().coerceIn(0, 50) },
                    valueRange = 0f..50f,
                    colors = SliderDefaults.colors(
                        thumbColor = BrandGreen,
                        activeTrackColor = BrandGreen,
                    ),
                )
            }
            // 头像旋转：匀速旋转，速度与方向都由用户设置；预览实时跟随
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        I18n.tri("头像旋转", "Avatar rotation", "การหมุนรูปโปรไฟล์"),
                        fontSize = 13.sp,
                        color = InkMid,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        if (spinSpeed <= 0) I18n.tri("关闭", "Off", "ปิด")
                        else "${spinSpeed}°/s",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = BrandGreen,
                    )
                }
                Slider(
                    value = spinSpeed.toFloat(),
                    onValueChange = { spinSpeed = it.roundToInt().coerceIn(0, 60) },
                    valueRange = 0f..60f,
                    colors = SliderDefaults.colors(
                        thumbColor = BrandGreen,
                        activeTrackColor = BrandGreen,
                    ),
                )
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    listOf(
                        true to I18n.tri("顺时针", "Clockwise", "ตามเข็มนาฬิกา"),
                        false to I18n.tri("逆时针", "Counter-clockwise", "ทวนเข็มนาฬิกา"),
                    ).forEach { (cw, label) ->
                        Row(
                            Modifier
                                .weight(1f)
                                .clickable(enabled = spinSpeed > 0) { spinClockwise = cw }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = spinClockwise == cw,
                                onClick = null,
                                enabled = spinSpeed > 0,
                            )
                            Text(
                                label,
                                fontSize = 13.sp,
                                color = if (spinSpeed > 0) InkDark else InkGray,
                            )
                        }
                    }
                }
            }
        }
    }

    SettingsSection {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(16) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(I18n.t(R.string.theme_name)) },
                placeholder = { Text(I18n.t(R.string.theme_name_hint), fontSize = 12.sp) },
            )
        }
    }

    // 「我的」页个性签名：独立字段，只显示在设置页头像下方
    SettingsSection(I18n.tri("个性签名", "Signature", "คำโปรย")) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            OutlinedTextField(
                value = signature,
                onValueChange = { signature = it.take(40) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(I18n.tri("个性签名", "Signature", "คำโปรย")) },
                placeholder = { Text(I18n.tri("写一句想展示在「我的」页的话", "Something shown on your profile page", "ข้อความที่แสดงในหน้าของฉัน"), fontSize = 12.sp) },
            )
        }
    }

    // 本专业学费（元/学年）：课程洞察按 学年 ÷ 2 换算每学期学费；留空则按教务专业名自动匹配
    SettingsSection(I18n.tri("本专业学费", "Major tuition", "ค่าเล่าเรียนสาขา")) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            OutlinedTextField(
                value = yearlyFee,
                onValueChange = { input -> yearlyFee = input.filter { it.isDigit() }.take(6) },
                singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                ),
                modifier = Modifier.fillMaxWidth(),
                label = { Text(I18n.tri("本专业学费（元/学年）", "Major tuition (yuan / year)", "ค่าเล่าเรียน (หยวน/ปี)")) },
                placeholder = {
                    Text(
                        I18n.tri("留空自动识别，如 6000 / 7200", "Leave empty to auto-detect, e.g. 6000 / 7200", "เว้นว่างเพื่อตรวจอัตโนมัติ เช่น 6000 / 7200"),
                        fontSize = 12.sp,
                    )
                },
                supportingText = {
                    Text(
                        I18n.tri("课程洞察按 学年 ÷ 2 计算每学期学费（如 6000 → 3000/学期）", "Insights use year ÷ 2 per semester (6000 → 3000/semester)", "คำนวณต่อเทอม = ปี ÷ 2 (6000 → 3000/เทอม)"),
                        fontSize = 11.sp,
                    )
                },
            )
        }
    }

    // 名称下方文案：可选默认天气 / 自定义文案 / 毕业倒计时 / 生日倒计时（仅课程首页）
    SettingsSection(I18n.t(R.string.theme_caption)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
            listOf(
                "weather" to I18n.t(R.string.theme_motto_weather),
                "custom" to I18n.t(R.string.theme_motto_custom),
                "graduation" to I18n.t(R.string.theme_motto_graduation),
                "birthday" to I18n.t(R.string.theme_motto_birthday),
            ).forEach { (key, label) ->
                Row(
                    Modifier.fillMaxWidth().clickable { mode = key }.padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = mode == key, onClick = { mode = key })
                    Text(label, fontSize = 15.sp, color = InkDark)
                }
            }
        }
    }
    if (mode == "custom") {
        SettingsSection {
            Column(Modifier.fillMaxWidth().padding(14.dp)) {
                OutlinedTextField(
                    value = motto,
                    onValueChange = { motto = it.take(30) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(I18n.t(R.string.theme_caption)) },
                    placeholder = { Text(I18n.t(R.string.theme_caption_hint), fontSize = 12.sp) },
                )
            }
        }
    }
    if (mode == "graduation" || mode == "birthday") {
        val isGrad = mode == "graduation"
        val set = if (isGrad) settings.graduationEpochDay > 0L else settings.birthdayEpochDay > 0L
        SettingsSection {
            Row(
                Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (isGrad) SpecialDates.graduationCaption(settings.graduationEpochDay)
                        else SpecialDates.birthdayCaption(settings.birthdayEpochDay),
                        fontSize = 13.sp, color = InkDark,
                    )
                    if (!set) {
                        Text(
                            I18n.tri(
                                "可直接在这里选择日期",
                                "Pick the date right here",
                                "เลือกวันที่ได้ที่นี่",
                            ),
                            fontSize = 11.sp, color = InkGray, modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
                LiquidTextButton(onClick = { datePickerFor = mode }) {
                    Text(
                        if (set) I18n.tri("修改", "Change", "แก้ไข") else I18n.tri("设置", "Set", "ตั้งค่า"),
                        color = BrandGreen, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        val pickerFor = datePickerFor
        if (pickerFor == "graduation" || pickerFor == "birthday") {
            val pickGrad = pickerFor == "graduation"
            val current = if (pickGrad) settings.graduationEpochDay else settings.birthdayEpochDay
            val initial = if (current > 0L) current else LocalDate.now().toEpochDay()
            val picker = rememberDatePickerState(initialSelectedDateMillis = initial * 86_400_000L)
            DatePickerDialog(
                onDismissRequest = { datePickerFor = null },
                confirmButton = {
                    LiquidTextButton(onClick = {
                        picker.selectedDateMillis?.let { millis ->
                            val day = millis / 86_400_000L
                            if (pickGrad) model.setGraduationDay(day) else model.setBirthdayDay(day)
                        }
                        datePickerFor = null
                    }) { Text(I18n.t(R.string.i18n_0446)) }
                },
                dismissButton = {
                    LiquidTextButton(onClick = { datePickerFor = null }) { Text(I18n.t(R.string.i18n_0204)) }
                },
            ) {
                DatePicker(picker, title = {
                    Text(
                        I18n.t(if (pickGrad) R.string.personal_grad_date else R.string.personal_birthday),
                        modifier = Modifier.padding(16.dp), color = InkDark,
                    )
                })
            }
        }
    }

    // 性别：设置页头像下方只显示性别图标（♂ / ♀），不显示文字
    SettingsSection(I18n.tri("性别", "Gender", "เพศ")) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
            listOf(
                "male" to I18n.tri("男", "Male", "ชาย"),
                "female" to I18n.tri("女", "Female", "หญิง"),
                "secret" to I18n.tri("保密", "Secret", "ไม่ระบุ"),
            ).forEach { (key, label) ->
                Row(
                    Modifier.fillMaxWidth().clickable { gender = key }.padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = gender == key, onClick = { gender = key })
                    Text(label, fontSize = 15.sp, color = InkDark)
                }
            }
        }
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        LiquidTextButton(
            onClick = {
                name = ""
                motto = ""
                signature = ""
                mode = "weather"
                corner = 50
                spinSpeed = 0
                spinClockwise = true
                gender = "male"
                yearlyFee = ""
                scope.launch {
                    model.setProfileHeader(
                        "", "", mottoMode = "weather", avatarCorner = 50,
                        avatarSpinSpeed = 0, avatarSpinClockwise = true,
                    )
                    model.setProfileSignature("")
                    model.setProfileGender("male")
                    model.setTuitionFee(0)
                }
            },
            modifier = Modifier.weight(1f),
        ) { Text(I18n.t(R.string.theme_reset), color = InkMid) }
        LiquidButton(
            onClick = {
                model.setProfileHeader(
                    name, motto, mottoMode = mode, avatarCorner = corner,
                    avatarSpinSpeed = spinSpeed, avatarSpinClockwise = spinClockwise,
                )
                model.setProfileSignature(signature)
                model.setProfileGender(gender)
                model.setTuitionFee(yearlyFee.trim().toIntOrNull()?.takeIf { it > 0 } ?: 0)
            },
            enabled = dirty,
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = BrandGreen),
        ) { Text(I18n.t(R.string.i18n_0446)) }
    }
    SettingsHint(I18n.t(R.string.theme_hint))
}

/**
 * 头像匀速旋转角度：速度单位为度/秒，0 或未启用时返回恒定 0。
 * 用逐帧时间戳累加角度（与屏幕刷新率同步，最高可跑到 165Hz），
 * 返回 State 供 graphicsLayer 读取，动画每帧只失效绘制层，不触发页面重组。
 */
@Composable
internal fun rememberAvatarSpinAngleState(
    speedDegPerSec: Int,
    clockwise: Boolean,
    enabled: Boolean = true,
): State<Float> {
    val speed = speedDegPerSec.coerceIn(0, 360)
    // 角度保存在 remember 中，改速度/方向时接着当前角度转，不再归零跳动
    val angle = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(speed, clockwise, enabled) {
        if (!enabled || speed <= 0) return@LaunchedEffect
        val dir = if (clockwise) 1f else -1f
        val degPerNanos = dir * speed / 1_000_000_000f
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { frame ->
                var next = angle.floatValue + degPerNanos * (frame - last)
                if (next >= 360f || next <= -360f) next %= 360f
                angle.floatValue = next
                last = frame
            }
        }
    }
    return angle
}
