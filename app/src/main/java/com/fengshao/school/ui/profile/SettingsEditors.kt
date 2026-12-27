package com.fengshao.school.ui.profile
import com.fengshao.school.i18n.I18n
import com.fengshao.school.ui.glass.*
import com.fengshao.school.i18n.Text

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.fengshao.school.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.saveable.rememberSaveable
import com.fengshao.school.data.local.AppSettings
import com.fengshao.school.ui.MainViewModel
import java.time.LocalDate
import com.fengshao.school.data.model.PeriodTime
import com.fengshao.school.ui.theme.*

private val TIME_REGEX = Regex("""^([01]?\d|2[0-3]):([0-5]\d)$""")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileEditors(editor: String?, settings: AppSettings, start: LocalDate, model: MainViewModel, dismiss: () -> Unit) {
    if (editor == "date") {
        val picker = rememberDatePickerState(initialSelectedDateMillis = start.toEpochDay() * 86_400_000L)
        DatePickerDialog(onDismissRequest = dismiss, confirmButton = {
            LiquidTextButton(onClick = { picker.selectedDateMillis?.let { model.setTermStartEpochDay(it / 86_400_000L) }; dismiss() }) { Text(I18n.t(R.string.i18n_0442)) }
        }, dismissButton = { LiquidTextButton(onClick = dismiss) { Text(I18n.t(R.string.i18n_0204)) } }) {
            DatePicker(picker, title = { Text(I18n.t(R.string.i18n_0414), modifier = Modifier.padding(16.dp), color = InkDark) })
        }
    }
    if (editor == "school") {
        var value by rememberSaveable { mutableStateOf(settings.schoolName.ifBlank { I18n.t(R.string.school_default) }) }
        AlertDialog(onDismissRequest = dismiss, title = { Text(I18n.t(R.string.school_edit_title)) }, text = {
            OutlinedTextField(value, { value = it.take(30) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }, confirmButton = {
            LiquidTextButton(onClick = { model.setSchoolName(value.trim()); dismiss() }) { Text(I18n.t(R.string.i18n_0446)) }
        }, dismissButton = { LiquidTextButton(onClick = dismiss) { Text(I18n.t(R.string.i18n_0204)) } }, containerColor = CardWhite)
    }
    if (editor == "graduation" || editor == "birthday") {
        val isGrad = editor == "graduation"
        val current = if (isGrad) settings.graduationEpochDay else settings.birthdayEpochDay
        val initial = if (current > 0L) current else LocalDate.now().toEpochDay()
        val picker = rememberDatePickerState(initialSelectedDateMillis = initial * 86_400_000L)
        DatePickerDialog(onDismissRequest = dismiss, confirmButton = {
            LiquidTextButton(onClick = {
                picker.selectedDateMillis?.let { millis ->
                    val day = millis / 86_400_000L
                    if (isGrad) model.setGraduationDay(day) else model.setBirthdayDay(day)
                }
                dismiss()
            }) { Text(I18n.t(R.string.i18n_0446)) }
        }, dismissButton = { LiquidTextButton(onClick = dismiss) { Text(I18n.t(R.string.i18n_0204)) } }) {
            DatePicker(picker, title = {
                Text(
                    I18n.t(if (isGrad) R.string.personal_grad_date else R.string.personal_birthday),
                    modifier = Modifier.padding(16.dp), color = InkDark,
                )
            })
        }
    }
    if (editor == "periods") PeriodEditorDialog(settings.periodTimes(), dismiss) { model.setPeriodTimes(it); dismiss() }
    if (editor == "weeks") {
        var value by rememberSaveable { mutableStateOf(settings.termWeeks.toString()) }
        var error by remember { mutableStateOf(false) }
        AlertDialog(onDismissRequest = dismiss, title = { Text(I18n.t(R.string.i18n_0443)) }, text = {
            OutlinedTextField(value, { value = it.filter { c -> c.isDigit() }.take(2); error = false }, singleLine = true, label = { Text(I18n.t(R.string.i18n_0444)) }, isError = error,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), supportingText = { if (error) Text(I18n.t(R.string.i18n_0445)) })
        }, confirmButton = { LiquidTextButton(onClick = { val weeks = value.toIntOrNull(); if (weeks != null && weeks in 4..30) { model.setTermWeeks(weeks); dismiss() } else error = true }) { Text(I18n.t(R.string.i18n_0446)) } },
            dismissButton = { LiquidTextButton(onClick = dismiss) { Text(I18n.t(R.string.i18n_0204)) } }, containerColor = CardWhite)
    }
    if (editor == "theme") {
        AlertDialog(onDismissRequest = dismiss, title = { Text(I18n.t(R.string.i18n_0425)) }, text = {
            Column {
                ThemeMode.entries.forEach { mode ->
                    Row(Modifier.fillMaxWidth().clickable { model.setThemeMode(mode); dismiss() }
                        .padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = ThemeMode.of(settings.themeMode) == mode,
                            onClick = { model.setThemeMode(mode); dismiss() })
                        Text(mode.label, fontSize = 15.sp, color = InkDark)
                    }
                }
            }
        }, confirmButton = { LiquidTextButton(onClick = dismiss) { Text(I18n.t(R.string.i18n_0257)) } }, containerColor = CardWhite)
    }
    if (editor == "url") {
        var url by rememberSaveable { mutableStateOf(settings.baseUrl) }
        var urlError by rememberSaveable { mutableStateOf("") }
        AlertDialog(onDismissRequest = dismiss, title = { Text(I18n.t(R.string.i18n_0420)) }, text = {
            Column {
                OutlinedTextField(
                    url, { url = it; urlError = "" }, singleLine = true, isError = urlError.isNotBlank(),
                    placeholder = { Text("https://jwxt.xxx.edu.cn") },
                )
                if (urlError.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(urlError, fontSize = 12.sp, color = androidx.compose.ui.graphics.Color(0xFFD64545))
                }
            }
        }, confirmButton = {
            LiquidTextButton(onClick = {
                val u = url.trim().removeSuffix("/")
                val host = u.substringAfter("://", "").substringBefore("/")
                if ((!u.startsWith("https://") && !u.startsWith("http://")) || host.isBlank() || !host.contains('.')) {
                    urlError = I18n.tri(
                        "请输入以 https:// 开头的完整教务地址（如 https://jwxt.xxx.edu.cn）",
                        "Enter a full academic URL starting with https:// (e.g. https://jwxt.xxx.edu.cn)",
                        "กรุณากรอกที่อยู่ระบบการศึกษาแบบเต็มที่ขึ้นต้นด้วย https:// (เช่น https://jwxt.xxx.edu.cn)",
                    )
                } else {
                    model.setBaseUrl(u); dismiss()
                }
            }) { Text(I18n.t(R.string.i18n_0446)) }
        },
            dismissButton = { LiquidTextButton(onClick = dismiss) { Text(I18n.t(R.string.i18n_0204)) } }, containerColor = CardWhite)
    }
    if (editor == "language") {
        val context = androidx.compose.ui.platform.LocalContext.current
        // 当前生效语言：空串 = 跟随系统
        val currentTag = com.fengshao.school.i18n.AppLocale.currentTag(context)
        val translating by com.fengshao.school.i18n.DynamicTranslator.translating.collectAsState()
        AlertDialog(onDismissRequest = dismiss, title = { Text(stringResource(R.string.lang_title)) }, text = {
            Column {
                listOf(null to stringResource(R.string.lang_follow_system),
                    "zh" to "简体中文",
                    "en" to "English",
                    "th" to "ไทย").forEach { (tag, label) ->
                    Row(Modifier.fillMaxWidth().clickable {
                        com.fengshao.school.i18n.AppLocale.set(context, tag)
                        dismiss()
                    }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = (tag ?: "") == currentTag,
                            onClick = null)
                        // 语言名各用本语言原名显示，不参与动态翻译（避免「简体中文」被译成泰文）
                        Text(label, fontSize = 15.sp, color = InkDark, translate = false)
                        if ((tag ?: "") == currentTag && translating) {
                            Spacer(Modifier.width(8.dp))
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = BrandGreen)
                        }
                    }
                }
            }
        }, confirmButton = { LiquidTextButton(onClick = dismiss) { Text(I18n.t(R.string.i18n_0257)) } }, containerColor = CardWhite)
    }
}

@Composable
internal fun PeriodEditorDialog(
    initial: List<PeriodTime>,
    onDismiss: () -> Unit,
    onSave: (List<PeriodTime>) -> Unit,
) {
    val periods = remember { initial.sortedBy { it.period } }
    val starts = remember { periods.map { it.startText() }.toMutableStateList() }
    val ends = remember { periods.map { it.endText() }.toMutableStateList() }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(I18n.t(R.string.i18n_0447), fontWeight = FontWeight.SemiBold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                periods.forEachIndexed { i, p ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("第${p.period}节", fontSize = 13.sp, color = InkMid, modifier = Modifier.width(52.dp))
                        OutlinedTextField(
                            value = starts[i],
                            onValueChange = { starts[i] = it },
                            singleLine = true,
                            modifier = Modifier.width(86.dp),
                            textStyle = MaterialTheme.typography.bodySmall,
                        )
                        Text("  –  ", fontSize = 13.sp, color = InkGray)
                        OutlinedTextField(
                            value = ends[i],
                            onValueChange = { ends[i] = it },
                            singleLine = true,
                            modifier = Modifier.width(86.dp),
                            textStyle = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                error?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            LiquidTextButton(onClick = {
                val parsed = mutableListOf<PeriodTime>()
                for ((i, p) in periods.withIndex()) {
                    val sm = TIME_REGEX.matchEntire(starts[i].trim())
                    val em = TIME_REGEX.matchEntire(ends[i].trim())
                    if (sm == null || em == null) {
                        error = I18n.t(R.string.i18n_0448)
                        return@LiquidTextButton
                    }
                    val startMin = sm.groupValues[1].toInt() * 60 + sm.groupValues[2].toInt()
                    val endMin = em.groupValues[1].toInt() * 60 + em.groupValues[2].toInt()
                    if (endMin <= startMin) {
                        error = com.fengshao.school.i18n.I18n.tri(
                            "第${p.period}节结束时间需晚于开始时间",
                            "Period ${p.period}: end time must be after start time",
                            "คาบที่ ${p.period}: เวลาสิ้นสุดต้องหลังเวลาเริ่ม",
                        )
                        return@LiquidTextButton
                    }
                    parsed += PeriodTime(
                        period = p.period,
                        startHour = sm.groupValues[1].toInt(),
                        startMinute = sm.groupValues[2].toInt(),
                        endHour = em.groupValues[1].toInt(),
                        endMinute = em.groupValues[2].toInt(),
                    )
                }
                onSave(parsed)
            }) { Text(I18n.t(R.string.i18n_0446), color = BrandGreen) }
        },
        dismissButton = { LiquidTextButton(onClick = onDismiss) { Text(I18n.t(R.string.i18n_0204)) } },
        containerColor = CardWhite,
        shape = RoundedCornerShape(20.dp),
    )
}
