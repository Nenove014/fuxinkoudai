package com.fengshao.school.ui.jw

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fengshao.school.data.fjpit.FjpitApi
import com.fengshao.school.data.fjpit.FjpitApiException
import com.fengshao.school.data.fjpit.FjpitAuthException
import com.fengshao.school.data.fjpit.FjpitSession
import com.fengshao.school.data.local.Crypto
import com.fengshao.school.data.local.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

// ==================== 模型 ====================

data class JwSemester(val label: String, val value: String, val start: String = "", val end: String = "")

data class JwRepairItem(
    val id: Long,
    val type: String,
    val status: Int,
    val statusText: String,
    val address: String,
    val desc: String,
    val reportTime: String,
    val worker: String,
    val acceptTime: String,
    val finishTime: String,
    val rating: String,
    val phone: String,
    val applicant: String,
    val campusCode: String = "",
    val campusName: String = "",
    val buildingCode: String = "",
    val buildingName: String = "",
    val siteCode: String = "",
    val siteName: String = "",
    val rated: Boolean = false,
)

/** 场地（房间）搜索结果，用于申请报修时定位校区/楼栋/房间编码 */
data class JwSite(
    val siteCode: String,
    val siteName: String,
    val campusCode: String,
    val campusName: String,
    val buildingCode: String,
    val buildingName: String,
)

data class JwAppendNote(val user: String, val time: String, val note: String)

data class JwRepairDetail(
    val id: Long,
    val type: String,
    val status: Int,
    val statusText: String,
    val campus: String,
    val address: String,
    val desc: String,
    val reportTime: String,
    val expectedTime: String,
    val applicant: String,
    val phone: String,
    val acceptTime: String,
    val worker: String,
    val workerPhone: String,
    val workNote: String,
    val finishTime: String,
    val material: String,
    val materials: List<String>,
    val rating: Int,
    val comment: String,
    val notes: List<JwAppendNote>,
    val isOwner: Boolean,
)

data class JwRepairStat(
    val total: Int = 0,
    val pending: Int = 0,
    val repairing: Int = 0,
    val completed: Int = 0,
    val avgHours: Double = 0.0,
    val typeStats: List<Pair<String, Int>> = emptyList(),
)

@androidx.compose.runtime.Immutable
data class JwRepairState(
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val error: String? = null,
    val items: List<JwRepairItem> = emptyList(),
    val total: Int = 0,
    val stat: JwRepairStat? = null,
)

data class JwDailyScoreItem(
    val course: String,
    val score: String,
    val scoreType: String,
    val itemName: String,
    val gpa: String,
    val credit: String,
    val teacher: String,
    val examTime: String,
    val className: String,
    val courseNature: String,
    val pass: Boolean,
    val submitTime: String,
)

@androidx.compose.runtime.Immutable
data class JwDailyScoreState(
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val error: String? = null,
    val items: List<JwDailyScoreItem> = emptyList(),
    val total: Int = 0,
    val rws: Int = 0,
    val cjs: Int = 0,
    val pjf: String = "",
    val bjgs: Int = 0,
)

data class JwTotalScoreItem(
    val course: String,
    val score: String,
    val gpa: String,
    val credit: String,
    val nature: String,
    val scoreKind: String,
    val teacher: String,
    val pass: Boolean,
    val submitTime: String,
    val className: String,
)

@androidx.compose.runtime.Immutable
data class JwTotalScoreState(
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val error: String? = null,
    val items: List<JwTotalScoreItem> = emptyList(),
    val total: Int = 0,
    val pjf: String = "",
    val pjjd: String = "",
    val xf: String = "",
    val yxs: String = "",
    val lhs: Int = 0,
    val zds: Int = 0,
    val bjgs: Int = 0,
    val rws: Int = 0,
    val statFromApi: Boolean = false,
)

data class JwAttendanceItem(
    val id: Long,
    val course: String,
    val statusName: String,
    val status: Int,
    val statusColor: String,
    val date: String,
    val period: String,
    val week: Int,
    val teacher: String,
    val checkTime: String,
    val remark: String,
)

@androidx.compose.runtime.Immutable
data class JwAttendanceState(
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val error: String? = null,
    val items: List<JwAttendanceItem> = emptyList(),
    val total: Int = 0,
    val kqlx: List<String> = emptyList(),
    val kqsqts: String = "",
)

data class JwMoralEduItem(
    val id: Long,
    val studentName: String,
    val studentCode: String,
    val year: String,
    val term: Int,
    val score: String,
    val compensateScore: String,
    val selfScore: String,
    val mutualScore: String,
    val activityScore: String,
    val detailScore: String,
    val rank: Int,
    val gradeScore: String,
    val gradeRank: Int,
    val comprehensiveScore: String,
    val comprehensiveRank: Int,
    val requiredScore: String,
    val requiredRank: Int,
    val scholarshipLevel: String,
    val recordTime: String,
    val operatorName: String,
)

data class JwMoralEduRecord(
    val id: Long,
    val title: String,
    val score: String,
    val time: String,
    val type: String,
    val remark: String,
)

@androidx.compose.runtime.Immutable
data class JwMoralEduState(
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val error: String? = null,
    val items: List<JwMoralEduItem> = emptyList(),
    val total: Int = 0,
    val records: List<JwMoralEduRecord> = emptyList(),
    val recordTotal: Int = 0,
)

// ==================== 工具 ====================

private fun JSONObject.str(key: String): String {
    if (isNull(key)) return ""
    return opt(key)?.toString().orEmpty()
}

private fun JSONObject.dbl(key: String): Double = str(key).toDoubleOrNull() ?: 0.0

private fun JSONObject.int(key: String): Int = str(key).toDoubleOrNull()?.toInt() ?: 0

private fun formatNum(v: Double, digits: Int = 2): String {
    if (v == 0.0) return "0"
    val p = Math.pow(10.0, digits.toDouble())
    val r = (v * p).roundToInt() / p
    return if (r == r.toLong().toDouble()) r.toLong().toString() else r.toString()
}

// ==================== ViewModel ====================

/**
 * 抽拉卡片里的智慧教务扩展页（报修 / 日常成绩 / 总评成绩 / 我的考勤）。
 *
 * 复用课表同一份教务登录态（SettingsStore 的 fjpitToken + fjpitDevice）；
 * 遇到 303 时用已保存的密码自动重登一次，仍失败才提示。
 */
class JwCampusViewModel(app: Application) : AndroidViewModel(app) {
    private val settings = SettingsStore(app)
    private val api = FjpitApi()

    private val _repair = MutableStateFlow(JwRepairState())
    val repair = _repair.asStateFlow()

    private val _daily = MutableStateFlow(JwDailyScoreState())
    val daily = _daily.asStateFlow()

    private val _total = MutableStateFlow(JwTotalScoreState())
    val total = _total.asStateFlow()

    private val _attendance = MutableStateFlow(JwAttendanceState())
    val attendance = _attendance.asStateFlow()

    private val _moralEdu = MutableStateFlow(JwMoralEduState())
    val moralEdu = _moralEdu.asStateFlow()

    private val _semesters = MutableStateFlow<List<JwSemester>>(emptyList())
    val semesters = _semesters.asStateFlow()

    private val _selectedSemester = MutableStateFlow("")
    val selectedSemester = _selectedSemester.asStateFlow()

    // 报修交互状态
    private val _repairDetail = MutableStateFlow<JwRepairDetail?>(null)
    val repairDetail = _repairDetail.asStateFlow()

    private val _repairDetailLoading = MutableStateFlow(false)
    val repairDetailLoading = _repairDetailLoading.asStateFlow()

    private val _repairActionBusy = MutableStateFlow(false)
    val repairActionBusy = _repairActionBusy.asStateFlow()

    private val _repairTypes = MutableStateFlow<List<Pair<String, String>>>(emptyList())
    val repairTypes = _repairTypes.asStateFlow()

    /** 报修房间层级选择：校区（固定已知 4 个）→ 楼栋 → 房间 */
    val campuses: List<Pair<String, String>> = listOf(
        "1006" to "平潭校区",
        "1001" to "龙腰校区",
        "1002" to "杜园校区",
        "1007" to "软件园校区",
    )

    private val _buildings = MutableStateFlow<List<Pair<String, String>>>(emptyList())
    val buildings = _buildings.asStateFlow()

    private val _rooms = MutableStateFlow<List<JwSite>>(emptyList())
    val rooms = _rooms.asStateFlow()

    private val _pickerLoading = MutableStateFlow(false)
    val pickerLoading = _pickerLoading.asStateFlow()

    private val _uploading = MutableStateFlow(false)
    val uploading = _uploading.asStateFlow()

    private var semestersLoaded = false
    private var defaultSemester = ""

    // ---------- 会话 ----------

    private suspend fun <T> withSession(block: suspend (FjpitSession) -> T): T {
        val s = settings.first()
        val session = FjpitSession(s.fjpitToken, s.fjpitDevice)
        try {
            return block(session)
        } catch (e: FjpitAuthException) {
            val pwd = runCatching { Crypto.decrypt(s.passwordEnc) }.getOrNull().orEmpty()
            if (pwd.isBlank()) throw FjpitApiException("教务登录已过期，请在课表页刷新或重新登录")
            if (runCatching { api.captchaRequired() }.getOrDefault(false)) {
                throw FjpitApiException("教务已开启图形验证码，请在课表页重新登录后再试")
            }
            val fresh = api.login(s.account, pwd)
            settings.saveFjpitSession(fresh.token, fresh.device)
            return block(fresh)
        } finally {
            if (api.lastDeviceCookie.isNotBlank()) {
                runCatching { settings.setFjpitDevice(api.lastDeviceCookie) }
            }
        }
    }

    /** 学期列表：只拉一次；失败时退回 /semesters 并转成竖线格式 */
    private suspend fun ensureSemesters(session: FjpitSession): List<JwSemester> {
        if (semestersLoaded && _semesters.value.isNotEmpty()) return _semesters.value
        val list = runCatching {
            val data = api.semesterSelect(session)
            defaultSemester = data.str("default")
            val arr = data.optJSONArray("data") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val value = o.str("value").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                JwSemester(
                    label = o.str("label").ifBlank { value },
                    value = value,
                    start = o.str("kxsj"),
                    end = o.str("jssj"),
                )
            }
        }.getOrElse {
            api.semesters(session).map { s ->
                JwSemester(label = s.label, value = s.value.replace("-", "|"))
            }
        }
        if (list.isNotEmpty()) {
            _semesters.value = list
            semestersLoaded = true
            if (_selectedSemester.value.isBlank()) {
                val def = defaultSemester.takeIf { it.isNotBlank() }?.takeIf { v -> list.any { it.value == v } }
                    ?: list.first().value
                _selectedSemester.value = def
            }
        }
        return list
    }

    private suspend fun currentSemester(session: FjpitSession): String {
        ensureSemesters(session)
        return _selectedSemester.value.ifBlank { defaultSemester }.ifBlank {
            // 最后兜底：按当前学年/学期拼一个
            val y = java.time.LocalDate.now().year
            val m = java.time.LocalDate.now().monthValue
            if (m >= 8) "${y}-${y + 1}|1" else "${y - 1}-${y}|2"
        }
    }

    fun selectSemester(value: String) {
        if (value == _selectedSemester.value) return
        _selectedSemester.value = value
        // 切学期必须强制重拉（否则 loaded=true 会直接 return，页面还停在上一个学期的数据）
        if (_daily.value.loaded) loadDailyScores(force = true)
        if (_total.value.loaded) loadTotalScores(force = true)
        if (_attendance.value.loaded) loadAttendance(force = true)
        if (_moralEdu.value.loaded) loadMoralEdu(force = true)
    }

    // ---------- 报修 ----------

    fun loadRepair(force: Boolean = false) {
        if (_repair.value.loading) return
        if (_repair.value.loaded && !force) return
        _repair.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    withSession { session ->
                        val items = mutableListOf<JSONObject>()
                        var total = 0
                        var page = 1
                        while (page <= 10) {
                            val data = api.repairList(session, page = page, pageSize = 50)
                            total = data.int("total")
                            val arr = data.optJSONArray("items") ?: JSONArray()
                            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { items.add(it) }
                            if (arr.length() == 0 || items.size >= total) break
                            page++
                        }
                        val stat = runCatching { api.repairStatistics(session) }.getOrNull()
                        items to (stat to total)
                    }
                }
                val (rawItems, statPair) = result
                val (statJson, total) = statPair
                val items = rawItems.map { parseRepair(it) }
                val stat = statJson?.let { parseRepairStat(it) }
                _repair.update {
                    it.copy(
                        loading = false, loaded = true, error = null,
                        items = items, total = if (total > 0) total else items.size, stat = stat,
                    )
                }
            } catch (e: Exception) {
                _repair.update { it.copy(loading = false, error = e.message ?: "加载失败") }
            }
        }
    }

    private fun repairStatusText(status: Int): String = when (status) {
        0 -> "待处理"
        1 -> "维修中"
        2 -> "已完工"
        3 -> "转交中"
        4 -> "协调中"
        else -> "未知"
    }

    private fun parseRepair(o: JSONObject): JwRepairItem {
        val status = o.int("clzt")
        return JwRepairItem(
            id = o.str("id").toLongOrNull() ?: 0L,
            type = o.str("bxlxmc").ifBlank { o.str("bxdlx") },
            status = status,
            statusText = repairStatusText(status),
            address = o.str("repairAddress").ifBlank { o.str("bxdz") },
            desc = o.str("gzmsjsm"),
            reportTime = o.str("bxsj"),
            worker = o.str("wxrxm"),
            acceptTime = o.str("slsj"),
            finishTime = o.str("xfwcsj"),
            rating = o.str("rating_label").ifBlank { o.str("pjsm") },
            phone = o.str("bxrlxdh"),
            applicant = o.str("bxrxm"),
            campusCode = o.str("bxxq"),
            campusName = o.str("bxxqmc"),
            buildingCode = o.str("bxjzdm"),
            buildingName = o.str("buildingName"),
            siteCode = o.str("bxdzdm"),
            siteName = o.str("siteName"),
            rated = o.int("pjjb") > 0,
        )
    }

    // ---------- 报修交互：类型 / 房间搜索 / 详情 / 申请 / 追加 / 评价 / 撤销 ----------

    fun loadRepairTypes() {
        if (_repairTypes.value.isNotEmpty()) return
        viewModelScope.launch {
            val list = runCatching {
                withContext(Dispatchers.IO) {
                    withSession { session -> api.dictData(session, "DM_BXLX") }
                }
            }.getOrDefault(emptyMap())
            _repairTypes.value = list.entries.map { it.key to it.value }
        }
    }

    /** 选校区 → 拉该校区楼栋列表 */
    fun loadBuildings(campusCode: String) {
        _rooms.value = emptyList()
        _buildings.value = emptyList()
        _pickerLoading.value = true
        viewModelScope.launch {
            val list = runCatching {
                withContext(Dispatchers.IO) {
                    withSession { session -> api.repairBuildings(session, campusCode) }
                }
            }.getOrDefault(emptyList())
            _buildings.value = list
            _pickerLoading.value = false
        }
    }

    /** 选楼栋 → 拉该楼栋房间列表 */
    fun loadBuildingRooms(buildingCode: String) {
        _rooms.value = emptyList()
        _pickerLoading.value = true
        viewModelScope.launch {
            val list = runCatching {
                withContext(Dispatchers.IO) {
                    withSession { session ->
                        api.buildingSites(session, buildingCode).mapNotNull { o ->
                            val siteCode = o.str("jssysdm").ifBlank { o.str("siteCode") }
                            val siteName = o.str("jssysmc").ifBlank { o.str("siteName") }
                            if (siteCode.isBlank()) return@mapNotNull null
                            JwSite(
                                siteCode = siteCode,
                                siteName = siteName,
                                campusCode = o.str("ssxq").ifBlank { o.str("campusCode") },
                                campusName = o.str("ssxqmc").ifBlank { o.str("campusName") },
                                buildingCode = o.str("ssjzl").ifBlank { o.str("buildingCode") },
                                buildingName = o.str("ssjzlmc").ifBlank { o.str("buildingName") },
                            )
                        }
                    }
                }
            }.getOrDefault(emptyList())
            _rooms.value = list
            _pickerLoading.value = false
        }
    }

    fun clearPicker() {
        _buildings.value = emptyList()
        _rooms.value = emptyList()
        _pickerLoading.value = false
    }

    /** 上传报修照片到 /common/upload，返回 (ok, url, name, msg) */
    fun uploadRepairImage(uri: android.net.Uri, onDone: (Boolean, String, String, String) -> Unit) {
        if (_uploading.value) return
        _uploading.value = true
        viewModelScope.launch {
            try {
                val payload = withContext(Dispatchers.IO) {
                    val cr = getApplication<Application>().contentResolver
                    val mime = cr.getType(uri)?.lowercase().orEmpty()
                    var display = ""
                    runCatching {
                        cr.query(uri, null, null, null, null)?.use { c ->
                            val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                            if (idx >= 0 && c.moveToFirst()) display = c.getString(idx).orEmpty()
                        }
                    }
                    val extFromName = display.substringAfterLast('.', "").lowercase()
                    val normalizedMime = when {
                        mime == "image/png" -> "image/png"
                        mime == "image/jpeg" || mime == "image/jpg" -> "image/jpeg"
                        mime.isBlank() && extFromName == "png" -> "image/png"
                        mime.isBlank() && (extFromName == "jpg" || extFromName == "jpeg") -> "image/jpeg"
                        else -> throw IllegalStateException("仅支持 jpg、png 图片")
                    }
                    val bytes = cr.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("无法读取所选图片")
                    if (bytes.size > 15 * 1024 * 1024) throw IllegalStateException("图片过大（超过 15MB）")
                    val ext = if (normalizedMime == "image/png") "png" else "jpg"
                    val baseName = display.substringBeforeLast('.', display)
                        .ifBlank { "photo_${System.currentTimeMillis()}" }
                        .take(80)
                    val name = "$baseName.$ext"
                    Triple(name, normalizedMime, bytes)
                }
                val (url, savedName) = withContext(Dispatchers.IO) {
                    withSession { session -> api.uploadFile(session, payload.first, payload.second, payload.third) }
                }
                onDone(true, url, savedName, "上传成功")
            } catch (e: Exception) {
                onDone(false, "", "", e.message ?: "上传失败")
            } finally {
                _uploading.value = false
            }
        }
    }

    fun loadRepairDetail(id: Long) {
        _repairDetail.value = null
        _repairDetailLoading.value = true
        viewModelScope.launch {
            try {
                val detail = withContext(Dispatchers.IO) {
                    withSession { session -> api.repairDetail(session, id) }
                }
                _repairDetail.value = parseRepairDetail(detail, id)
            } catch (e: Exception) {
                _repairDetailLoading.value = false
                _repairActionBusy.value = false
                _repairDetail.value = null
                // 用 action 状态承载错误，UI 层统一 toast
                lastActionError = e.message ?: "详情加载失败"
            } finally {
                _repairDetailLoading.value = false
            }
        }
    }

    /** 最近一次失败原因（详情加载失败等，UI 读取后展示） */
    var lastActionError: String? = null

    fun clearRepairDetail() {
        _repairDetail.value = null
        _repairDetailLoading.value = false
    }

    private fun parseRepairDetail(o: JSONObject, fallbackId: Long): JwRepairDetail {
        val status = o.int("clzt")
        val materials = mutableListOf<String>()
        val arr = o.optJSONArray("materialList") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val m = arr.optJSONObject(i) ?: continue
            val name = m.str("name").ifBlank { m.str("materialName") }
            val spec = m.str("spec")
            val qty = m.str("qty")
            val unit = m.str("unit")
            val text = listOf(name, spec, if (qty.isNotBlank()) "$qty$unit" else "")
                .filter { it.isNotBlank() }.joinToString(" · ")
            if (text.isNotBlank()) materials.add(text)
        }
        val notes = mutableListOf<JwAppendNote>()
        val narr = o.optJSONArray("appendNotes") ?: JSONArray()
        for (i in 0 until narr.length()) {
            val n = narr.optJSONObject(i) ?: continue
            notes.add(JwAppendNote(n.str("userName").ifBlank { "用户" }, n.str("createTime"), n.str("note")))
        }
        return JwRepairDetail(
            id = o.str("id").toLongOrNull() ?: fallbackId,
            type = o.str("bxlxmc"),
            status = status,
            statusText = repairStatusText(status),
            campus = o.str("bxxqmc"),
            address = o.str("bxdz"),
            desc = o.str("gzmsjsm"),
            reportTime = o.str("bxsj"),
            expectedTime = o.str("yywxsj"),
            applicant = o.str("bxrxm"),
            phone = o.str("bxrlxdh"),
            acceptTime = o.str("slsj"),
            worker = o.str("wxrxm"),
            workerPhone = o.str("wxrlxdh"),
            workNote = o.str("wxsm"),
            finishTime = o.str("xfwcsj"),
            material = o.str("material"),
            materials = materials,
            rating = o.int("pjjb"),
            comment = o.str("comment"),
            notes = notes,
            isOwner = if (o.has("isOwner")) o.optBoolean("isOwner", true) else true,
        )
    }

    /** 提交报修申请（字段与智慧教务 H5 repairSubmit 完全一致） */
    fun submitRepair(
        type: String,
        typeName: String,
        site: JwSite,
        desc: String,
        phone: String,
        expectedTime: String,
        attachments: List<Pair<String, String>> = emptyList(),
        onDone: (Boolean, String) -> Unit,
    ) {
        if (_repairActionBusy.value) return
        _repairActionBusy.value = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    withSession { session ->
                        val fullAddress = listOf(site.campusName, site.buildingName, site.siteName)
                            .filter { it.isNotBlank() }.joinToString(" ")
                        api.repairSubmit(session, JSONObject().apply {
                            put("bxxq", site.campusCode)
                            put("bxxqmc", site.campusName)
                            put("bxjzdm", site.buildingCode)
                            put("bxdzdm", site.siteCode)
                            put("bxdz", fullAddress.ifBlank { site.siteName })
                            put("bxlx", type)
                            put("bxlxmc", typeName)
                            put("gzmsjsm", desc.trim())
                            if (expectedTime.isNotBlank()) put("yywxsj", expectedTime)
                            if (phone.isNotBlank()) put("bxrlxdh", phone.trim())
                            if (attachments.isNotEmpty()) {
                                put("fjlb", attachments.joinToString(",") { "${it.first}|${it.second}" })
                            }
                        })
                    }
                }
                onDone(true, "报修申请已提交")
                loadRepair(force = true)
            } catch (e: Exception) {
                onDone(false, e.message ?: "提交失败")
            } finally {
                _repairActionBusy.value = false
            }
        }
    }

    fun appendRepairNote(id: Long, note: String, onDone: (Boolean, String) -> Unit) {
        if (_repairActionBusy.value) return
        _repairActionBusy.value = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    withSession { session -> api.repairAppendNote(session, id, note.trim()) }
                }
                onDone(true, "追加成功")
                loadRepairDetail(id)
                loadRepair(force = true)
            } catch (e: Exception) {
                onDone(false, e.message ?: "追加失败")
            } finally {
                _repairActionBusy.value = false
            }
        }
    }

    fun evaluateRepair(id: Long, level: Int, comment: String, onDone: (Boolean, String) -> Unit) {
        if (_repairActionBusy.value) return
        _repairActionBusy.value = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    withSession { session -> api.repairEvaluate(session, id, level, comment.trim()) }
                }
                onDone(true, "评价成功")
                loadRepairDetail(id)
                loadRepair(force = true)
            } catch (e: Exception) {
                onDone(false, e.message ?: "评价失败")
            } finally {
                _repairActionBusy.value = false
            }
        }
    }

    fun cancelRepair(id: Long, reason: String, onDone: (Boolean, String) -> Unit) {
        if (_repairActionBusy.value) return
        _repairActionBusy.value = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    withSession { session -> api.repairCancel(session, id, reason.trim()) }
                }
                onDone(true, "撤销成功")
                loadRepairDetail(id)
                loadRepair(force = true)
            } catch (e: Exception) {
                onDone(false, e.message ?: "撤销失败")
            } finally {
                _repairActionBusy.value = false
            }
        }
    }

    private fun parseRepairStat(o: JSONObject): JwRepairStat {
        val types = mutableListOf<Pair<String, Int>>()
        val arr = o.optJSONArray("typeStats") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val t = arr.optJSONObject(i) ?: continue
            types.add(t.str("name") to t.int("count"))
        }
        return JwRepairStat(
            total = o.int("total"),
            pending = o.int("pending"),
            repairing = o.int("repairing"),
            completed = o.int("completed"),
            avgHours = o.dbl("avgHours"),
            typeStats = types,
        )
    }

    // ---------- 日常成绩 ----------

    fun loadDailyScores(force: Boolean = false) {
        if (_daily.value.loading) return
        if (_daily.value.loaded && !force) return
        _daily.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val payload = withContext(Dispatchers.IO) {
                    withSession { session ->
                        val sem = currentSemester(session)
                        val natureDict = runCatching { api.dictData(session, "DM_KCXZ") }.getOrDefault(emptyMap())
                        val items = mutableListOf<JSONObject>()
                        var total = 0
                        var stat: JSONObject? = null
                        var page = 1
                        while (page <= 10) {
                            val data = api.dailyScores(session, page = page, pageSize = 200, semesters = listOf(sem))
                            total = data.int("total")
                            val arr = data.optJSONArray("items") ?: JSONArray()
                            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { items.add(it) }
                            if (stat == null) stat = data.optJSONObject("statistics")
                            if (arr.length() == 0 || items.size >= total) break
                            page++
                        }
                        DailyPayload(items, total, stat, natureDict)
                    }
                }
                val items = payload.raw.map { parseDailyScore(it, payload.natureDict) }
                val stat = payload.stat
                _daily.update {
                    it.copy(
                        loading = false, loaded = true, error = null,
                        items = items, total = if (payload.total > 0) payload.total else items.size,
                        rws = stat?.int("rws") ?: items.size,
                        cjs = stat?.int("cjs") ?: items.size,
                        pjf = stat?.str("pjf").orEmpty(),
                        bjgs = stat?.int("bjgs") ?: 0,
                    )
                }
            } catch (e: Exception) {
                _daily.update { it.copy(loading = false, error = e.message ?: "加载失败") }
            }
        }
    }

    private data class DailyPayload(
        val raw: List<JSONObject>,
        val total: Int,
        val stat: JSONObject?,
        val natureDict: Map<String, String>,
    )

    private fun parseDailyScore(o: JSONObject, natureDict: Map<String, String>): JwDailyScoreItem {
        val kcxz = o.str("kcxz")
        return JwDailyScoreItem(
            course = o.str("kcmc"),
            score = o.str("cj").ifBlank { o.str("bfzcj") },
            scoreType = o.str("rccjlxmc").ifBlank { o.str("rccjlxdm") },
            itemName = o.str("rccjsm"),
            gpa = o.str("cjjd"),
            credit = o.str("kcxf"),
            teacher = o.str("zdjsxm"),
            examTime = o.str("rccjkssj"),
            className = o.str("ssbjmc"),
            courseNature = natureDict[kcxz] ?: kcxz,
            pass = o.str("tgbz") == "1",
            submitTime = o.str("cjtjsj"),
        )
    }

    // ---------- 总评成绩 ----------

    fun loadTotalScores(force: Boolean = false) {
        if (_total.value.loading) return
        if (_total.value.loaded && !force) return
        _total.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val payload = withContext(Dispatchers.IO) {
                    withSession { session ->
                        val sem = currentSemester(session)
                        val natureDict = runCatching { api.dictData(session, "DM_KCXZ") }.getOrDefault(emptyMap())
                        val items = mutableListOf<JSONObject>()
                        var total = 0
                        var page = 1
                        while (page <= 10) {
                            val data = api.totalScores(session, page = page, pageSize = 500, semesters = listOf(sem))
                            total = data.int("total")
                            val arr = data.optJSONArray("items") ?: JSONArray()
                            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { items.add(it) }
                            if (arr.length() == 0 || items.size >= total) break
                            page++
                        }
                        val stat = if (sem == defaultSemester || defaultSemester.isBlank()) {
                            runCatching { api.totalScoreStat(session) }.getOrNull()
                        } else null
                        TotalPayload(items, total, stat, natureDict, sem)
                    }
                }
                val items = payload.raw.map { parseTotalScore(it, payload.natureDict) }
                val stat = payload.stat
                val useApi = stat != null
                val calcAvg = if (items.isNotEmpty()) {
                    items.mapNotNull { it.score.toDoubleOrNull() }.takeIf { it.isNotEmpty() }
                        ?.average() ?: 0.0
                } else 0.0
                val calcGpa = if (items.isNotEmpty()) {
                    items.mapNotNull { it.gpa.toDoubleOrNull() }.takeIf { it.isNotEmpty() }
                        ?.average() ?: 0.0
                } else 0.0
                val calcXf = items.mapNotNull { it.credit.toDoubleOrNull() }.sum()
                val calcPass = items.count { it.pass }
                _total.update {
                    it.copy(
                        loading = false, loaded = true, error = null,
                        items = items, total = if (payload.total > 0) payload.total else items.size,
                        pjf = if (useApi) stat!!.str("pjf") else formatNum(calcAvg),
                        pjjd = if (useApi) stat!!.str("pjjd") else formatNum(calcGpa, 2),
                        xf = if (useApi) stat!!.str("xf") else formatNum(calcXf),
                        yxs = if (useApi) stat!!.str("yxs") else formatNum(calcXf),
                        lhs = if (useApi) stat!!.int("lhs") else calcPass,
                        zds = if (useApi) stat!!.int("zds") else items.size,
                        bjgs = if (useApi) stat!!.int("bjgs") else 0,
                        rws = if (useApi) stat!!.int("rws") else items.size,
                        statFromApi = useApi,
                    )
                }
            } catch (e: Exception) {
                _total.update { it.copy(loading = false, error = e.message ?: "加载失败") }
            }
        }
    }

    private data class TotalPayload(
        val raw: List<JSONObject>,
        val total: Int,
        val stat: JSONObject?,
        val natureDict: Map<String, String>,
        val sem: String,
    )

    private fun parseTotalScore(o: JSONObject, natureDict: Map<String, String>): JwTotalScoreItem {
        val kcxz = o.str("kcxz")
        return JwTotalScoreItem(
            course = o.str("kcmc"),
            score = o.str("cj").ifBlank { o.str("bfzcj") },
            gpa = o.str("cjjd"),
            credit = o.str("kcxf"),
            nature = natureDict[kcxz] ?: kcxz,
            scoreKind = o.str("cjpdlx"),
            teacher = o.str("zdjsxm"),
            pass = o.str("tgbz") == "1",
            submitTime = o.str("cjtjsj"),
            className = o.str("ssbjmc"),
        )
    }

    // ---------- 我的考勤 ----------

    fun loadAttendance(force: Boolean = false) {
        if (_attendance.value.loading) return
        if (_attendance.value.loaded && !force) return
        _attendance.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val payload = withContext(Dispatchers.IO) {
                    withSession { session ->
                        val sem = currentSemester(session)
                        val items = mutableListOf<JSONObject>()
                        var total = 0
                        var kqlx: List<String> = emptyList()
                        var kqsqts = ""
                        var page = 1
                        while (page <= 10) {
                            val data = api.attendance(session, page = page, pageSize = 100, semesters = listOf(sem))
                            total = data.int("total")
                            if (page == 1) {
                                val arrT = data.optJSONArray("kqlx") ?: JSONArray()
                                kqlx = (0 until arrT.length()).map { arrT.optString(it) }.filter { it.isNotBlank() }
                                kqsqts = data.str("kqsqts")
                            }
                            val arr = data.optJSONArray("items") ?: JSONArray()
                            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { items.add(it) }
                            if (arr.length() == 0 || items.size >= total) break
                            page++
                        }
                        AttendancePayload(items, total, kqlx, kqsqts)
                    }
                }
                val items = payload.raw.map { parseAttendance(it) }
                _attendance.update {
                    it.copy(
                        loading = false, loaded = true, error = null,
                        items = items, total = if (payload.total > 0) payload.total else items.size,
                        kqlx = payload.kqlx, kqsqts = payload.kqsqts,
                    )
                }
            } catch (e: Exception) {
                _attendance.update { it.copy(loading = false, error = e.message ?: "加载失败") }
            }
        }
    }

    private data class AttendancePayload(
        val raw: List<JSONObject>,
        val total: Int,
        val kqlx: List<String>,
        val kqsqts: String,
    )

    private fun parseAttendance(o: JSONObject): JwAttendanceItem = JwAttendanceItem(
        id = o.str("attendanceId").toLongOrNull() ?: 0L,
        course = o.str("courseName"),
        statusName = o.str("attendanceStatusName").ifBlank { "未知" },
        status = o.int("attendanceStatus"),
        statusColor = o.str("statusColor"),
        date = o.str("teachingDate"),
        period = o.str("classPeriod"),
        week = o.int("weekNumber"),
        teacher = o.str("teacherName"),
        checkTime = o.str("attendanceTime"),
        remark = o.str("remark"),
    )

    // ---------- 我的德育分 ----------

    fun loadMoralEdu(force: Boolean = false) {
        if (_moralEdu.value.loading) return
        if (_moralEdu.value.loaded && !force) return
        _moralEdu.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val payload = withContext(Dispatchers.IO) {
                    withSession { session ->
                        val sem = currentSemester(session)
                        val data = api.moralEdu(session, page = 1, pageSize = 10, semesters = listOf(sem))
                        val records = runCatching {
                            api.moralEduRecords(session, page = 1, pageSize = 50, semester = sem)
                        }.getOrNull()
                        MoralPayload(data, records, sem)
                    }
                }
                val items = mutableListOf<JwMoralEduItem>()
                val arr = payload.data.optJSONArray("items") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { items.add(parseMoralEdu(it)) }
                }
                val records = mutableListOf<JwMoralEduRecord>()
                val rarr = payload.records?.optJSONArray("items") ?: JSONArray()
                for (i in 0 until rarr.length()) {
                    rarr.optJSONObject(i)?.let { records.add(parseMoralRecord(it)) }
                }
                _moralEdu.update {
                    it.copy(
                        loading = false, loaded = true, error = null,
                        items = items,
                        total = payload.data.int("total").let { t -> if (t > 0) t else items.size },
                        records = records,
                        recordTotal = payload.records?.int("total") ?: records.size,
                    )
                }
                // 同步桌面「我的德育分」小组件快照（切换学期后按当前学期重写，空学期显示 --）
                runCatching {
                    val first = items.firstOrNull()
                    val app = getApplication<Application>()
                    com.fengshao.school.data.local.JwWidgetCache.saveMoral(
                        context = app,
                        score = first?.score.orEmpty(),
                        rank = first?.rank ?: 0,
                        semester = payload.semester,
                        studentName = first?.studentName.orEmpty(),
                    )
                    com.fengshao.school.widget.ExtraWidgets.requestRefresh(app)
                }
            } catch (e: Exception) {
                _moralEdu.update { it.copy(loading = false, error = e.message ?: "加载失败") }
            }
        }
    }

    private data class MoralPayload(val data: JSONObject, val records: JSONObject?, val semester: String)

    private fun parseMoralEdu(o: JSONObject): JwMoralEduItem = JwMoralEduItem(
        id = o.str("id").toLongOrNull() ?: 0L,
        studentName = o.str("studentName"),
        studentCode = o.str("studentCode"),
        year = o.str("studyYear"),
        term = o.int("studyTerm"),
        score = formatNum(o.dbl("moralEducationScore"), 2),
        compensateScore = o.str("moralEducationCompensateScore"),
        selfScore = o.str("selfRatingScore"),
        mutualScore = o.str("mutualScore"),
        activityScore = o.str("activityScore"),
        detailScore = o.str("detailScore"),
        rank = o.int("moralEducationRank"),
        gradeScore = o.str("gradeScore"),
        gradeRank = o.int("gradeRank"),
        comprehensiveScore = o.str("comprehensiveEvaluationScore"),
        comprehensiveRank = o.int("comprehensiveEvaluationRank"),
        requiredScore = o.str("bxcjf"),
        requiredRank = o.int("bxcjfbjpm"),
        scholarshipLevel = o.str("scholarshipLevel"),
        recordTime = o.str("zcrq").ifBlank { o.str("bdrq") },
        operatorName = o.str("czrxm"),
    )

    private fun parseMoralRecord(o: JSONObject): JwMoralEduRecord {
        fun pick(vararg keys: String): String {
            for (k in keys) {
                val v = o.str(k)
                if (v.isNotBlank() && v != "0.00" && v != "null") return v
            }
            return ""
        }
        val id = o.str("id").toLongOrNull() ?: 0L
        val title = pick("xmmc", "jfmc", "hdmc", "mc", "name", "title", "jfsm", "remark", "bz", "shiyou")
        val score = pick("jf", "score", "fz", "fj", "jfz", "moralEducationScore")
        val time = pick("djsj", "zcrq", "createTime", "create_time", "date", "time", "rq")
        val type = pick("jflxmc", "jflx", "lxmc", "typeName", "type", "lbmc")
        val remark = pick("remark", "bz", "shiyou", "description")
        return JwMoralEduRecord(
            id = id,
            title = title.ifBlank { if (id > 0) "德育明细 #$id" else "德育明细" },
            score = score,
            time = time,
            type = type,
            remark = if (remark != title) remark else "",
        )
    }

    /** 非出勤补课申请：POST /student_server/student_attendance/attendanceApply */
    fun applyAttendanceMakeup(attendanceId: Long, reason: String, onDone: (Boolean, String) -> Unit) {
        if (_repairActionBusy.value) return
        _repairActionBusy.value = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    withSession { session -> api.attendanceApply(session, attendanceId, reason.trim()) }
                }
                onDone(true, "补课申请提交成功，请等待审核")
            } catch (e: Exception) {
                onDone(false, e.message ?: "提交失败，请重试")
            } finally {
                _repairActionBusy.value = false
            }
        }
    }
}
