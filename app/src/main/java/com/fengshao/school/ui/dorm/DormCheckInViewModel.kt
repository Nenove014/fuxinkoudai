package com.fengshao.school.ui.dorm

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fengshao.school.i18n.I18n
import com.fengshao.school.data.dorm.DormApi
import com.fengshao.school.data.dorm.DormBeacon
import com.fengshao.school.data.dorm.DormBeaconRecord
import com.fengshao.school.data.dorm.DormBleScanner
import com.fengshao.school.data.dorm.DormCheckInStore
import com.fengshao.school.data.dorm.DormRule
import com.fengshao.school.data.dorm.DormStudent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalTime
import java.time.format.DateTimeFormatter

data class DormCheckInState(
    val loading: Boolean = false,
    val submitting: Boolean = false,
    val error: String? = null,
    val loggedIn: Boolean = false,
    val studentNo: String = "",
    val studentName: String = "",
    val bedInfo: String = "",
    val photoUrl: String = "",
    val ruleTime: String = "--:--:--",
    val currentIntime: Int = 0,
    val attendanceStatus: String = "2",
    val attendanceTime: String = "",
    val needFaceAuth: Boolean = false,
    val currentStatus: Int = 3,
    val signStatus: Int = 2,
    val showSignResult: Boolean = false,
    val signTime: String = "",
    val faceStatus: Int = 0,
    val nowTime: String = "--:--:--",
    val beacons: List<DormBeacon> = emptyList(),
    val inRange: Boolean = false,
) {
    val signStatusArr: List<String>
        get() = listOf(
            I18n.tri("已签到", "Checked in", "ลงชื่อแล้ว"),
            I18n.tri("晚归", "Late return", "กลับดึก"),
            I18n.tri("未归", "Not returned", "ยังไม่กลับ"),
            I18n.tri("未签到", "Not checked in", "ยังไม่ลงชื่อ"),
            I18n.tri("待核验", "Pending verification", "รอตรวจสอบ"),
            I18n.tri("核验失败", "Verification failed", "ตรวจสอบไม่ผ่าน"),
        )
    val faceStatusArr: List<String>
        get() = listOf(
            I18n.tri("签到成功", "Check-in successful", "ลงชื่อสำเร็จ"),
            I18n.tri("人脸核验待验证", "Face verification pending", "รอตรวจสอบใบหน้า"),
            I18n.tri("人脸核验失败", "Face verification failed", "ตรวจสอบใบหน้าไม่ผ่าน"),
        )
    val statusArr: List<String>
        get() = listOf(
            I18n.tri("正在查找宿舍…", "Locating dorm…", "กำลังค้นหาหอพัก…"),
            I18n.tri("请打开手机蓝牙", "Turn on phone Bluetooth", "กรุณาเปิด Bluetooth ของโทรศัพท์"),
            I18n.tri("不在考勤范围，请按时归寝", "Outside check-in range, please return on time", "อยู่นอกพื้นที่ลงชื่อ กรุณากลับหอตรงเวลา"),
            I18n.tri("不在考勤时间内", "Outside check-in hours", "ไม่อยู่ในเวลาลงชื่อ"),
            I18n.tri("已进入考勤范围", "Entered check-in range", "อยู่ในพื้นที่ลงชื่อแล้ว"),
            I18n.tri("请打开手机定位服务", "Turn on phone location", "กรุณาเปิดบริการตำแหน่งที่ตั้ง"),
        )
    val disabled: Boolean get() = currentStatus != 4 || submitting
    val signText: String
        get() = if (currentStatus == 0 || currentStatus == 4) I18n.tri("考勤签到", "Check in", "ลงชื่อ")
        else I18n.tri("无法签到", "Can't check in", "ไม่สามารถลงชื่อได้")
    val resultTitle: String
        get() = if (needFaceAuth) faceStatusArr.getOrElse(faceStatus) { I18n.tri("签到成功", "Check-in successful", "ลงชื่อสำเร็จ") }
        else I18n.tri("签到成功", "Check-in successful", "ลงชื่อสำเร็จ")
    val signTimeLabel: String
        get() = when {
            signTime.isNotBlank() && signStatus == 0 ->
                I18n.tri("${signTime}已签到", "Checked in at $signTime", "ลงชื่อแล้วเมื่อ $signTime")
            signTime.isNotBlank() -> signTime + signStatusArr.getOrElse(signStatus) { "" }
            else -> signStatusArr.getOrElse(signStatus) { I18n.tri("未归", "Not returned", "ยังไม่กลับ") }
        }
}

class DormCheckInViewModel(application: Application) : AndroidViewModel(application) {

    private val store = DormCheckInStore(application)
    private val _state = MutableStateFlow(DormCheckInState())
    val state = _state.asStateFlow()
    private var bleScanner: DormBleScanner? = null
    private var lastRecords: List<DormBeaconRecord> = emptyList()
    private var pageActive = false
    private var loadedOnce = false
    private var loadedToken: String = ""
    private var pollJob: Job? = null
    private val refreshInFlight = java.util.concurrent.atomic.AtomicBoolean(false)

    private fun hasBlePermission(): Boolean {
        val ctx = getApplication<Application>()
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.BLUETOOTH_SCAN) == android.content.pm.PackageManager.PERMISSION_GRANTED &&
                androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.BLUETOOTH_CONNECT) == android.content.pm.PackageManager.PERMISSION_GRANTED &&
                androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
        } else {
            androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
        }
    }

    /** 页面首次进入才加载；重复切回不反复请求网络。 */
    fun ensureLoaded() {
        val token = store.token()
        if (loadedOnce && token == loadedToken) return
        loadedOnce = true
        loadedToken = token
        refresh()
    }

    /** 归寝页进入/离开：离开或 App 不可见时停止 BLE 扫描，避免后台常驻耗电。 */
    fun onPageActive(active: Boolean) {
        pageActive = active
        if (active) {
            // 在「我的 → 数字福信」登录/退出后回来，state 里的登录态可能已过期，需要对账
            val hasToken = store.token().isNotBlank()
            if (_state.value.loggedIn != hasToken) {
                loadedToken = store.token()
                loadedOnce = true
                refresh()
            } else if (hasToken) {
                // 回到前台/重新进入页面：静默刷新一次规则与考勤时间，避免时间窗口变化后仍显示旧状态
                refresh(silent = true)
            }
            startPolling()
            if (hasBlePermission() && !_state.value.showSignResult && _state.value.currentIntime == 1) {
                startBleScan()
            }
        } else {
            stopBleScan()
            pollJob?.cancel()
            pollJob = null
        }
    }

    /**
     * 页面可见时的轻量轮询：
     * 1) 考勤时间未到：到点后自动刷新规则，不用重启/手动刷新；
     * 2) 已提交、等待人脸核验：持续刷新直到核验完成显示「签到成功」。
     */
    private fun startPolling() {
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            while (isActive) {
                val s = _state.value
                var delayMs = 5000L
                if (pageActive && s.loggedIn && !s.loading && !s.submitting) {
                    val pendingFace = s.showSignResult && (s.attendanceStatus == "4" || s.faceStatus == 1)
                    val outsideHours = !s.showSignResult && s.currentIntime != 1
                    when {
                        pendingFace -> {
                            delayMs = 2500L
                            refresh(silent = true)
                        }
                        outsideHours -> {
                            val startAt = parseRuleStart(s.ruleTime)
                            if (startAt == null) {
                                delayMs = 15_000L
                            } else {
                                val diff = java.time.Duration.between(LocalTime.now(), startAt).seconds
                                when {
                                    diff > 600 -> delayMs = 60_000L      // 距开考 >10 分钟：60 秒查一次规则
                                    diff > 150 -> delayMs = 10_000L      // 10 分钟~2.5 分钟：10 秒
                                    diff > 0 -> delayMs = 3_000L         // 2.5 分钟内：3 秒，到点后立刻刷新
                                    diff > -60 -> {                      // 开考后 1 分钟内：每 3 秒静默刷新
                                        refresh(silent = true)
                                        delayMs = 3_000L
                                    }
                                    diff > -600 -> {                     // 开考后 10 分钟内：每 10 秒
                                        refresh(silent = true)
                                        delayMs = 10_000L
                                    }
                                    diff > -1800 -> {                    // 开考后 30 分钟内：每 30 秒
                                        refresh(silent = true)
                                        delayMs = 30_000L
                                    }
                                    else -> delayMs = 60_000L
                                }
                            }
                        }
                        s.currentIntime == 1 && !s.showSignResult &&
                            hasBlePermission() && bleScanner?.isRunning() != true -> startBleScan()
                    }
                }
                delay(delayMs.coerceAtLeast(1000L))
            }
        }
    }

    /** 解析规则里的当日开考时间（ruleTime 形如 "22:00:00-23:00:00" 或 "22:00-23:00"） */
    private fun parseRuleStart(ruleTime: String): LocalTime? = runCatching {
        val head = ruleTime.substringBefore("-").trim()
        if (head.isBlank()) null else LocalTime.parse(head)
    }.getOrNull()

    fun refresh(silent: Boolean = false) {
        val token = store.token()
        if (token.isBlank()) {
            stopBleScan()
            _state.update {
                it.copy(
                    loading = false, loggedIn = false,
                    error = I18n.tri("未连接数字福信", "Not connected to Digital FJPIT", "ยังไม่ได้เชื่อมต่อ Digital FJPIT"),
                    studentNo = "", studentName = "", bedInfo = "", ruleTime = "--:--:--",
                    showSignResult = false, signTime = "", inRange = false,
                )
            }
            return
        }
        if (!refreshInFlight.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                if (!silent) {
                com.fengshao.school.data.log.AppLog.event("Dorm", "refresh_start", "silent" to silent)
                _state.update { it.copy(loading = true, error = null) }
            }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val api = DormApi(token)
                    val student = api.fetchStudent()
                    val rule = api.fetchRule(student.studentNo)
                    val beacons = runCatching { api.fetchBeacons(student.studentNo) }.getOrDefault(emptyList())
                    Triple(student, rule, beacons)
                }
            }
            result.fold(
                onSuccess = { (student, rule, beacons) ->
                    if (!silent) com.fengshao.school.data.log.AppLog.event("Dorm", "refresh_ok", "beacons" to beacons.size, "ruleTime" to rule.ruleTime, "inTime" to rule.currentIntime)
                    val prevInTime = _state.value.currentIntime
                    _state.update { it.applyData(student, rule, beacons) }
                    if (silent && rule.currentIntime != prevInTime) {
                        com.fengshao.school.data.log.AppLog.event(
                            "Dorm", "inTime_changed",
                            "from" to prevInTime, "to" to rule.currentIntime, "ruleTime" to rule.ruleTime,
                        )
                    }
                    if (pageActive && hasBlePermission() && !_state.value.showSignResult &&
                        _state.value.currentIntime == 1 && bleScanner?.isRunning() != true
                    ) {
                        startBleScan()
                    }
                },
                onFailure = { e ->
                    com.fengshao.school.data.log.AppLog.w("Dorm", "refresh_fail silent=$silent ${e.javaClass.simpleName}: ${e.message}")
                    if (silent) {
                        _state.update { it.copy(loading = false) }
                    } else _state.update {
                        it.copy(
                            loading = false, loggedIn = true,
                            error = e.message?.takeIf { m -> m.isNotBlank() }
                                ?: I18n.tri("加载失败，请稍后重试", "Load failed, please try again later", "โหลดไม่สำเร็จ กรุณาลองใหม่ภายหลัง"),
                        )
                    }
                },
            )
            } finally {
                refreshInFlight.set(false)
            }
        }
    }

    /** 开启 iBeacon 扫描；进入考勤范围后允许点击考勤签到。 */
    fun startBleScan() {
        val s = _state.value
        if (!pageActive || !hasBlePermission()) return
        if (s.showSignResult || s.beacons.isEmpty() || s.studentNo.isBlank()) return
        if (bleScanner?.isRunning() == true) return
        val scanner = bleScanner ?: DormBleScanner(getApplication()).also { bleScanner = it }
        com.fengshao.school.data.log.AppLog.event("Dorm", "ble_scan_start", "beacons" to s.beacons.size)
        scanner.startWithCallback(s.beacons) { snap ->
            lastRecords = snap.records
            _state.update { cur ->
                if (cur.showSignResult) return@update cur
                cur.copy(
                    currentStatus = when {
                        !snap.locationOn -> 5
                        !snap.bluetoothOn -> 1
                        snap.inRange -> 4
                        snap.accuracy != null -> 2
                        else -> 0
                    },
                    inRange = snap.inRange,
                )
            }
        }
    }

    fun stopBleScan() {
        bleScanner?.stop()
    }

    /** 数字福信登录页拿到 id_token 后保存并刷新。 */
    fun loginWithToken(token: String) {
        com.fengshao.school.data.log.AppLog.event("Dorm", "login_token_saved")
        store.saveToken(token)
        refresh()
    }

    fun logout() {
        com.fengshao.school.data.log.AppLog.event("Dorm", "logout")
        pollJob?.cancel()
        stopBleScan()
        store.clear()
        loadedOnce = false
        _state.value = DormCheckInState()
    }

    /** 上传人脸照片 + 提交蓝牙考勤记录。 */
    fun submitFace(base64DataUrl: String, onDone: (Boolean, String?) -> Unit) {
        if (_state.value.submitting) {
            onDone(false, null)
            return
        }
        val token = store.token()
        val s = _state.value
        if (token.isBlank() || s.studentNo.isBlank()) {
            onDone(false, I18n.tri("未连接数字福信", "Not connected to Digital FJPIT", "ยังไม่ได้เชื่อมต่อ Digital FJPIT"))
            return
        }
        if (s.showSignResult) {
            onDone(false, I18n.tri("已签到成功，无需重复签到", "Already checked in, no need to repeat", "ลงชื่อสำเร็จแล้ว ไม่จำเป็นต้องลงชื่อซ้ำ"))
            return
        }
        viewModelScope.launch {
            com.fengshao.school.data.log.AppLog.event("Dorm", "submit_face_start", "records" to lastRecords.size)
            _state.update { it.copy(submitting = true, error = null) }
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val api = DormApi(token)
                    val photo = api.uploadFacePhoto(base64DataUrl)
                    api.uploadAttendance(
                        studentNo = s.studentNo,
                        termList = lastRecords,
                        facePhoto = photo,
                        faceRecognition = true,
                    )
                }
            }
            _state.update { it.copy(submitting = false) }
            res.fold(
                onSuccess = {
                    com.fengshao.school.data.log.AppLog.event("Dorm", "submit_face_ok")
                    stopBleScan()
                    onDone(true, null)
                    refresh()
                },
                onFailure = { e ->
                    com.fengshao.school.data.log.AppLog.w("Dorm", "submit_face_fail ${e.javaClass.simpleName}: ${e.message}")
                    val msg = e.message?.takeIf { it.isNotBlank() }
                        ?: I18n.tri("上传失败，请重试", "Upload failed, please try again", "อัปโหลดไม่สำเร็จ กรุณาลองใหม่")
                    _state.update { it.copy(error = msg) }
                    onDone(false, msg)
                },
            )
        }
    }

    fun dismissResult() {
        _state.update {
            if (it.attendanceStatus == "0" || it.attendanceStatus == "1" || it.attendanceStatus == "4" || it.attendanceStatus == "5") {
                it.copy(showSignResult = true)
            } else {
                it.copy(showSignResult = false)
            }
        }
    }

    override fun onCleared() {
        pollJob?.cancel()
        stopBleScan()
        super.onCleared()
    }

    private fun DormCheckInState.applyData(
        student: DormStudent,
        rule: DormRule,
        beacons: List<DormBeacon>,
    ): DormCheckInState {
        val status = rule.attendanceStatus.ifBlank { "2" }
        val signStatus = status.toIntOrNull() ?: 3
        val needFace = rule.isOpenFaceCheck
        val signed = status in listOf("0", "1", "4")
        val failed = status == "5"
        val showResult = signed || failed
        val faceStatus = when (status) {
            "4" -> 1
            "5" -> 2
            else -> 0
        }
        // 静默轮询规则时保留正在扫描/已进入范围的界面状态，避免 BLE 判定被重置回“正在查找宿舍”
        val keepScanState = !showResult && rule.currentIntime == 1 && currentStatus in listOf(0, 1, 2, 4)
        val currentStatus = when {
            showResult -> 0
            rule.currentIntime == 0 -> 3
            keepScanState -> currentStatus
            else -> 0
        }
        return copy(
            loading = false,
            error = null,
            loggedIn = true,
            studentNo = student.studentNo,
            studentName = student.studentName,
            bedInfo = student.bedInfo,
            photoUrl = student.photoUrl,
            ruleTime = rule.ruleTime.ifBlank { "--:--:--" },
            currentIntime = rule.currentIntime,
            attendanceStatus = status,
            attendanceTime = rule.attendanceTime,
            needFaceAuth = needFace,
            currentStatus = currentStatus,
            signStatus = if (signStatus == 0 && !signed) 3 else signStatus,
            showSignResult = showResult,
            signTime = if (showResult) rule.attendanceTime else "",
            faceStatus = faceStatus,
            beacons = beacons,
            inRange = if (keepScanState) inRange else false,
        )
    }
}
