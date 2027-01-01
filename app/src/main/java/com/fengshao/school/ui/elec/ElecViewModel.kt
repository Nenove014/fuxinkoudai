package com.fengshao.school.ui.elec
import com.fengshao.school.i18n.I18n
import com.fengshao.school.R

import android.app.Activity
import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fengshao.school.data.elec.CloudPayApi
import com.fengshao.school.data.local.ElecAccount
import com.fengshao.school.data.elec.ElecException
import com.fengshao.school.data.local.ElecStore
import com.fengshao.school.data.local.ElecUsageStats
import com.fengshao.school.data.local.ElecUsageStore
import com.fengshao.school.data.local.InputSanitizers
import com.fengshao.school.data.elec.WanxiaoApi
import com.fengshao.school.data.elec.WanxiaoAuthException
import com.fengshao.school.data.elec.WanxiaoSmsRequired
import com.fengshao.school.data.local.SettingsStore
import com.fengshao.school.data.pay.AlipayLauncher
import com.fengshao.school.data.pay.WxPayLauncher
import com.fengshao.school.data.log.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** 电费房间（getRoom.do 返回项） */
data class ElecRoom(
    val id: String,
    val name: String,
)

@androidx.compose.runtime.Immutable
data class ElecUiState(
    val loggedIn: Boolean = false,
    /** 登录会话凭证（可能带平台后缀），用于云缴费入口 */
    val token: String = "",
    val phone: String = "",
    val password: String = "",
    val smsCode: String = "",
    /** 登录方式：false=验证码（默认，忘记密码也能用） true=密码 */
    val usePassword: Boolean = false,
    val needSms: Boolean = false,
    val busy: Boolean = false,
    val smsSent: Boolean = false,
    /** 已绑定的房间码（校区-楼栋-楼层-房间） */
    val roomVerify: String = "",
    val roomDesc: String = "",
    /** 房间选择器状态 */
    val picking: Boolean = false,
    val areaList: List<ElecRoom> = emptyList(),
    val buildList: List<ElecRoom> = emptyList(),
    val levelList: List<ElecRoom> = emptyList(),
    val roomList: List<ElecRoom> = emptyList(),
    val pickedArea: ElecRoom? = null,
    val pickedBuild: ElecRoom? = null,
    val pickedLevel: ElecRoom? = null,
    /** 选择器里当前选中并已在下方展示电量的房间 */
    val pickedRoom: ElecRoom? = null,
    /** 查询结果 */
    val quantity: String = "",
    val unit: String = "",
    val canBuy: Boolean = false,

    // ---------- 充值 ----------
    /** 学号（云缴费 idserial，下单必填）。优先自动取教务登录账号 */
    val idserial: String = "",
    /** 充值面板是否展开 */
    val recharging: Boolean = false,
    /** 自定义金额输入框内容（元） */
    val amountInput: String = "",
    /** 当前选中的预设金额；null 表示用自定义输入 */
    val pickedAmount: Int? = null,
    /** 支付进行中（建单/下单/唤起） */
    val paying: Boolean = false,
    /** 支付结果文案（成功/取消/失败） */
    val payResult: String? = null,
    /** 最近一次订单号，用于「我已支付，刷新电量」 */
    val lastOrderNo: String = "",
    /** 网关单号 / 本地流水号 / 商户号：queryOrder 的三把钥匙（缺网关单号时按 journo 查） */
    val lastPayOrderNo: String = "",
    val lastJourno: String = "",
    val lastMerchantno: String = "",
    /** 下单瞬间的充值金额快照：避免用户事后改输入框导致历史记录金额错位 */
    val lastPayAmount: String = "",
    /** 正在查单 */
    val checkingOrder: Boolean = false,
    /** 微信支付通道是否可用 */
    val wxHostReady: Boolean = false,
    /** 宿主收银台通道是否可用 */
    val hostCashierReady: Boolean = false,

    val message: String? = null,
    val error: Boolean = false,
    // ---- 电费充值历史（本地 AES 加密留痕）----
    val historyDialog: Boolean = false,
    val historyItems: org.json.JSONArray = org.json.JSONArray(),
    val historyLoading: Boolean = false,
    val historyError: String = "",
    /** 已保存的电费账号（多账号切换） */
    val accounts: List<ElecAccount> = emptyList(),
    /** 正在添加其他电费账号（保留原账号，仅显示登录表单） */
    val addingAccount: Boolean = false,
    /** 最近一次成功获取电量的时间（「数据截至」用） */
    val updatedAt: Long = 0L,
    /** 用电统计：预计可用天数 / 本月已用 / 近 7 天柱状图 */
    val usage: ElecUsageStats = ElecUsageStats(),
) {
    val validPhone: Boolean get() = InputSanitizers.isValidPhone(phone)
    val hasRoom: Boolean get() = roomVerify.isNotBlank()

    /** 实际要充的金额（元）：选中预设优先，否则用自定义输入 */
    val amountYuan: String
        get() = pickedAmount?.toString() ?: amountInput.trim()

    /** 金额是否合法（0 < 金额 ≤ 2000 元，最多两位小数） */
    val validAmount: Boolean
        get() = InputSanitizers.isValidAmount(amountYuan) &&
            amountYuan.toDoubleOrNull()?.let { it > 0 && it <= 2000.0 } == true
}

/**
 * 电费业务（完美校园云缴费）。
 *
 * 主路径（普通权限即可，无需特殊环境）：
 *
 * 2. 使用登录凭证建立云缴费会话
 * 3. getRoomState 查剩余电量
 *
 * 房间绑定：从房间树逐级选（校区→楼栋→楼层→房间），
 * 选中后保存 roomVerify，下次进页面直接显示电量。
 */
class ElecViewModel(application: Application) : AndroidViewModel(application) {
    private var autoPollJob: kotlinx.coroutines.Job? = null
    private val wanxiaoApi = WanxiaoApi()
    private val cloudApi = CloudPayApi()
    private val store = ElecStore(application)
    private val usageStore = ElecUsageStore(application)
    private val settings = SettingsStore(application)

    private val _state = MutableStateFlow(
        ElecUiState(
            loggedIn = store.token().isNotBlank(),
            token = store.token(),
            phone = store.phone(),
            roomVerify = store.roomVerify(),
            roomDesc = store.roomDesc(),
            idserial = store.idserial(),
            wxHostReady = WxPayLauncher.hasHostApp(application) &&
                WxPayLauncher.hasWechat(application),
            hostCashierReady = AlipayLauncher.hasHostApp(application),
            accounts = store.accounts(),
            updatedAt = usageStore.latest(usageScope())?.at ?: 0L,
            usage = usageStore.stats(usageScope()),
        )
    )
    val state = _state.asStateFlow()

    /** 验证码倒计时独立流：每秒只刷新按钮文案，不更新整份 UiState、不触发整页重组 */
    private val _smsSeconds = MutableStateFlow(0)
    val smsSeconds = _smsSeconds.asStateFlow()
    private var smsTimerJob: kotlinx.coroutines.Job? = null

    init {
        // 恢复未完成的支付订单：杀进程后「我已支付，查询到账」仍能凭落盘的三把钥匙查单
        store.pendingOrder()?.let { p ->
            _state.update {
                it.copy(
                    lastPayOrderNo = p.orderNo,
                    lastJourno = p.journo,
                    lastMerchantno = p.merchantno,
                    lastPayAmount = p.amount,
                )
            }
        }
        // 已登录且绑定过房间：进页面自动查一次电量，让用户点开「电费」就直接看到
        // 当前房间的剩余电量，而不是先显示 "--" 再手动点刷新。
        // （roomVerify 由 ElecStore 持久化，所以只有首次使用需要选房间。）
        if (_state.value.loggedIn && _state.value.hasRoom) {
            com.fengshao.school.notify.ElecLowScheduler.ensure(application)
            refresh()
        }
        // 学号自动带出：优先复用教务登录账号作为默认值（用户仍可修改）。
        if (_state.value.idserial.isBlank()) {
            viewModelScope.launch {
                val account = runCatching { settings.first().account }.getOrDefault("")
                if (account.isNotBlank()) {
                    store.saveIdserial(account)
                    _state.update { it.copy(idserial = account) }
                }
            }
        }
    }

    fun phone(v: String) { _state.update { it.copy(phone = v.filter { c -> c.isDigit() }.take(15), message = null) } }
    fun password(v: String) { _state.update { it.copy(password = v.take(64), message = null) } }
    fun smsCode(v: String) { _state.update { it.copy(smsCode = v.filter { c -> c.isDigit() }.take(6), message = null) } }
    fun switchMode() { _state.update { it.copy(usePassword = !it.usePassword, needSms = false, message = null) } }

    /** 验证码登录（默认路径） */
    fun loginWithSms() {
        if (_state.value.busy) return
        AppLog.event("Elec", "login_start", "mode" to "sms")
        runAction {
            withContext(Dispatchers.IO) {
                val deviceId = store.deviceId()
                val r = wanxiaoApi.loginWithSms(_state.value.phone, _state.value.smsCode, deviceId)
                store.saveLogin(r.token, _state.value.phone)
                cloudApi.establishSession(r.token)
            }
            _state.update {
                it.copy(loggedIn = true, addingAccount = false, needSms = false, smsCode = "", password = "",
                    accounts = store.accounts(), message = I18n.t(R.string.i18n_0015))
            }
            AppLog.event("Elec", "login_ok", "mode" to "sms")
            if (_state.value.hasRoom) {
                com.fengshao.school.notify.ElecLowScheduler.ensure(getApplication())
                refresh()
            }
        }
    }

    /** 发送短信验证码 */
    fun sendSms() {
        if (_state.value.busy || !_state.value.validPhone || _smsSeconds.value > 0) return
        _state.update { it.copy(busy = true, message = null, error = false) }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val deviceId = store.deviceId()
                    wanxiaoApi.sendSms(_state.value.phone, deviceId)
                }
                _state.update { it.copy(smsSent = true, needSms = true, message = I18n.t(R.string.i18n_0259)) }
                // 倒计时独立流 + 独立协程：每秒只更新按钮秒数，不整页重组，也不占着 busy
                _smsSeconds.value = 60
                smsTimerJob?.cancel()
                smsTimerJob = viewModelScope.launch {
                    while (_smsSeconds.value > 0) {
                        kotlinx.coroutines.delay(1000)
                        _smsSeconds.update { (it - 1).coerceAtLeast(0) }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(message = e.message ?: I18n.t(R.string.i18n_0260), error = true) }
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    /** 账号密码登录（备用路径，需要短信二次验证时引导切验证码登录） */
    fun login() {
        if (_state.value.busy) return
        runAction {
            withContext(Dispatchers.IO) {
                val deviceId = store.deviceId()
                val r = wanxiaoApi.login(_state.value.phone, _state.value.password, deviceId)
                store.saveLogin(r.token, _state.value.phone)
                cloudApi.establishSession(r.token)
            }
            _state.update {
                it.copy(loggedIn = true, addingAccount = false, password = "", smsCode = "",
                    accounts = store.accounts(), message = I18n.t(R.string.i18n_0015))
            }
            if (_state.value.hasRoom) {
                com.fengshao.school.notify.ElecLowScheduler.ensure(getApplication())
                refresh()
            }
        }
    }

    /** 查剩余电量 */
    fun refresh() {
        if (_state.value.busy) return
        runAction {
            withContext(Dispatchers.IO) {
                if (!cloudApi.hasSession()) {
                    val token = store.token()
                    if (token.isBlank()) throw ElecException(I18n.t(R.string.i18n_0261))
                    cloudApi.establishSession(token)
                }
                val s = cloudApi.getRoomState(
                    payProId = CloudPayApi.PAY_PRO_ID,
                    schoolCode = CloudPayApi.SCHOOL_CODE,
                    roomVerify = _state.value.roomVerify,
                )
                _state.update {
                    it.copy(
                        quantity = s.quantity,
                        unit = s.unit,
                        canBuy = s.canBuy,
                        roomDesc = keepRoomDesc(it.roomDesc, s.description, it.roomVerify),
                        message = null,
                    )
                }
                recordUsage(s.quantity)
                // 同步到电费小组件缓存：正常刷新/打开电费页也要写，否则桌面小组件一直停在 "--"
                runCatching {
                    com.fengshao.school.widget.ElecWidgetStore.save(
                        getApplication(),
                        s.quantity,
                        if (s.unit == "度") "" else s.unit,
                        _state.value.roomDesc,
                    )
                }
            }
        }
    }

    private fun usageScope(): String = "${store.phone()}|${store.roomVerify()}"

    /** 记一条读数并刷新统计（数据截至 / 可用天数 / 本月已用 / 近7天柱状图） */
    private fun recordUsage(quantityText: String, at: Long = System.currentTimeMillis()) {
        val q = quantityText.toDoubleOrNull() ?: return
        if (q <= 0.0) return
        val scope = usageScope()
        usageStore.record(scope, q, at)
        val stats = usageStore.stats(scope, at)
        AppLog.event(
            "ElecUsage", "stats_updated",
            "readings" to usageStore.readings(scope).size,
            "avg7" to stats.avg7,
            "avg30" to stats.avg30,
            "daysLeft" to stats.daysLeft,
            "chartDays" to stats.days.count { it.used != null },
        )
        _state.update { it.copy(updatedAt = at, usage = stats) }
    }

    /** 打开房间选择器，加载校区列表 */
    fun openPicker() {
        if (_state.value.busy) return
        runAction {
            withContext(Dispatchers.IO) {
                ensureSession()
                val arr = cloudApi.getRoom(
                    payProId = CloudPayApi.PAY_PRO_ID,
                    schoolCode = CloudPayApi.SCHOOL_CODE,
                    optype = 2, areaId = "1", buildId = "0", unitId = "0", levelId = "0",
                )
                val list = parseRooms(arr)
                _state.update {
                    it.copy(picking = true, areaList = emptyList(), buildList = list,
                        levelList = emptyList(), roomList = emptyList(),
                        pickedArea = null, pickedBuild = null, pickedLevel = null, pickedRoom = null)
                }
            }
        }
    }

    /** 选楼栋 → 加载楼层 */
    fun pickBuild(room: ElecRoom) {
        if (_state.value.busy) return
        runAction {
            withContext(Dispatchers.IO) {
                ensureSession()
                val arr = cloudApi.getRoom(
                    payProId = CloudPayApi.PAY_PRO_ID,
                    schoolCode = CloudPayApi.SCHOOL_CODE,
                    optype = 3, areaId = "1", buildId = room.id, unitId = "0", levelId = "0",
                )
                _state.update {
                    it.copy(pickedBuild = room, levelList = parseRooms(arr), roomList = emptyList(), pickedLevel = null, pickedRoom = null)
                }
            }
        }
    }

    /** 选楼层 → 加载房间 */
    fun pickLevel(room: ElecRoom) {
        if (_state.value.busy) return
        runAction {
            withContext(Dispatchers.IO) {
                ensureSession()
                val arr = cloudApi.getRoom(
                    payProId = CloudPayApi.PAY_PRO_ID,
                    schoolCode = CloudPayApi.SCHOOL_CODE,
                    optype = 4, areaId = "1", buildId = _state.value.pickedBuild?.id ?: "0",
                    unitId = "0", levelId = room.id,
                )
                _state.update {
                    it.copy(pickedLevel = room, roomList = parseRooms(arr), pickedRoom = null)
                }
            }
        }
    }

    /** 选定房间 → 保存并立即查询 */
    fun pickRoom(room: ElecRoom) {
        if (_state.value.busy) return
        runAction {
            // 房间号由服务端拼好返回，直接使用，不再自行拼接。
            val verify = room.id.trim()
            AppLog.event("Elec", "pick_room")
            withContext(Dispatchers.IO) {
                ensureSession()
                val s = cloudApi.getRoomState(
                    payProId = CloudPayApi.PAY_PRO_ID,
                    schoolCode = CloudPayApi.SCHOOL_CODE,
                    roomVerify = verify,
                )
                val label = keepRoomDesc(room.name, s.description, verify)
                store.saveRoom(verify, label)
                com.fengshao.school.notify.ElecLowScheduler.ensure(getApplication())
                _state.update {
                    it.copy(
                        // 选完房间自动回到电费主界面（剩余电量 / 统计 / 充值），不再停留在选择器里
                        picking = false,
                        recharging = false,
                        pickedRoom = room,
                        roomVerify = verify,
                        roomDesc = label,
                        quantity = s.quantity,
                        unit = s.unit,
                        canBuy = s.canBuy,
                        accounts = store.accounts(),
                        message = null,
                    )
                }
                recordUsage(s.quantity)
                runCatching {
                    com.fengshao.school.widget.ElecWidgetStore.save(
                        getApplication(),
                        s.quantity,
                        if (s.unit == "度") "" else s.unit,
                        label,
                    )
                }
            }
        }
    }

    fun closePicker() { _state.update { it.copy(picking = false) } }
    fun logout() {
        if (_state.value.busy || _state.value.paying) return
        AppLog.event("Elec", "logout")
        runAction {
            autoPollJob?.cancel()
            autoPollJob = null
            withContext(Dispatchers.IO) { store.expire() }
            com.fengshao.school.notify.ElecLowScheduler.cancel(getApplication())
            _state.update {
                it.copy(loggedIn = false, quantity = "", roomVerify = "", roomDesc = "",
                    recharging = false, payResult = null, addingAccount = false,
                    lastPayOrderNo = "", lastJourno = "", lastMerchantno = "", lastPayAmount = "",
                    accounts = store.accounts(), message = I18n.t(R.string.i18n_0262))
            }
        }
    }

    // ==================== 多账号 ====================

    /** 切换已保存的电费账号：从 Store 装载目标账号并刷新界面状态 */
    fun switchAccount(phone: String) {
        val s = _state.value
        if (s.busy || s.paying) return
        if (!store.switchAccount(phone)) return
        reloadFromStore(I18n.t(R.string.i18n_0263))
    }

    /** 移除已保存的电费账号（移除当前账号会自动切到剩余第一个账号） */
    fun removeAccount(phone: String) {
        val s = _state.value
        if (s.busy || s.paying) return
        if (!store.removeAccount(phone)) return
        reloadFromStore(I18n.t(R.string.i18n_0264))
    }

    /** 「添加其他电费账号」：保留当前账号，仅切到登录表单 */
    fun beginAddAccount() {
        val s = _state.value
        if (s.busy || s.paying) return
        _state.update {
            it.copy(
                loggedIn = false, addingAccount = true, phone = "", password = "", smsCode = "",
                needSms = false, message = null, error = false,
                picking = false, recharging = false, payResult = null,
            )
        }
    }

    /** 取消添加，回到原电费账号 */
    fun cancelAddAccount() {
        val s = _state.value
        if (s.busy) return
        if (store.token().isNotBlank()) reloadFromStore(I18n.t(R.string.i18n_0265))
        else _state.update { it.copy(addingAccount = false) }
    }

    private fun reloadFromStore(message: String) {
        val token = store.token()
        val logged = token.isNotBlank()
        val scope = usageScope()
        val usageStats = usageStore.stats(scope)
        // 切号/移除/重载：清掉上一账号的待支付订单，避免旧单串到新账号
        runCatching { store.clearPendingOrder() }
        _state.update {
            it.copy(
                loggedIn = logged, token = token, phone = store.phone(),
                roomVerify = store.roomVerify(), roomDesc = store.roomDesc(), idserial = store.idserial(),
                quantity = "", unit = "", canBuy = false,
                picking = false, recharging = false, payResult = null, addingAccount = false,
                lastPayOrderNo = "", lastJourno = "", lastMerchantno = "", lastPayAmount = "",
                areaList = emptyList(), buildList = emptyList(), levelList = emptyList(), roomList = emptyList(),
                pickedArea = null, pickedBuild = null, pickedLevel = null, pickedRoom = null,
                updatedAt = usageStats.latestAt, usage = usageStats,
                accounts = store.accounts(), message = message, error = false,
            )
        }
        if (logged && store.roomVerify().isNotBlank()) {
            com.fengshao.school.notify.ElecLowScheduler.ensure(getApplication())
            refresh()
        } else if (!logged) {
            com.fengshao.school.notify.ElecLowScheduler.cancel(getApplication())
        }
    }

    fun consumeMessage() { _state.update { it.copy(message = null) } }

    // ==================== 充值 ====================

    /**
     * 充值渠道：支付宝 SDK / 微信 SDK / 完美校园客户端收银台。
     */
    enum class PayChannel { ALIPAY, WECHAT, HOST }

    fun openRecharge() {
        val s = _state.value
        if (!s.hasRoom || s.quantity.isBlank()) {
            _state.update { it.copy(message = I18n.t(R.string.i18n_0266), error = true) }
            return
        }
        // 用户可能刚装/卸了完美校园、微信、支付宝：每次打开充值面板重新探测一次可用性
        val app = getApplication<Application>()
        val wx = WxPayLauncher.hasHostApp(app) && WxPayLauncher.hasWechat(app)
        val host = AlipayLauncher.hasHostApp(app)
        _state.update {
            it.copy(
                picking = false,
                wxHostReady = wx, hostCashierReady = host,
                recharging = true, payResult = null, message = null, error = false,
            )
        }
    }

    fun closeRecharge() { _state.update { it.copy(recharging = false, payResult = null) } }

    /** 学号：只收数字，最多 20 位 */
    fun idserial(v: String) {
        val s = v.filter { it.isDigit() }.take(20)
        store.saveIdserial(s)
        _state.update { it.copy(idserial = s, accounts = store.accounts(), message = null, error = false) }
    }

    /** 自定义金额：只允许数字与一个小数点，最多两位小数。同时展开输入框 */
    fun amountInput(v: String) {
        val digits = v.filter { it.isDigit() || it == '.' }
        val normalized = if (digits.count { it == '.' } > 1) {
            digits.substringBefore('.') + "." + digits.substringAfter('.').replace(".", "")
        } else digits
        val capped = normalized.substringBefore('.').take(6) +
            (if (normalized.contains('.')) "." + normalized.substringAfter('.').take(2) else "")
        _state.update { it.copy(amountInput = capped, pickedAmount = null,
            message = null, error = false) }
    }

    /** 选预设金额（5/10/20/50/80/100）：输入框同步显示该金额 */
    fun pickAmount(yuan: Int) {
        _state.update { it.copy(pickedAmount = yuan, amountInput = yuan.toString(),
            message = null, error = false) }
    }

    /** 发起充值：创建订单后按所选渠道调起支付，并轮询确认到账。 */
    /** 最近一次传入的 Activity（弱引用）；支付轮询回调拉回前台时用 */
    private var lastActivityRef: java.lang.ref.WeakReference<Activity>? = null
    private fun rememberActivity(a: Activity?) { if (a != null) lastActivityRef = java.lang.ref.WeakReference(a) }
    private fun peekActivity(): Activity? = lastActivityRef?.get()?.takeIf { !it.isFinishing && !it.isDestroyed }

    fun pay(channel: PayChannel, activity: Activity? = null) {
        val s = _state.value
        if (s.paying) return
        rememberActivity(activity)
        if (s.idserial.isBlank()) {
            _state.update { it.copy(message = I18n.t(R.string.i18n_0267), error = true) }
            return
        }
        if (!s.validAmount) {
            _state.update { it.copy(message = I18n.t(R.string.i18n_0268), error = true) }
            return
        }
        if (channel == PayChannel.ALIPAY) {
            if (activity == null) {
                _state.update { it.copy(message = I18n.t(R.string.i18n_0269), error = true) }
                return
            }
            if (!AlipayLauncher.hasAlipay(activity)) {
                _state.update { it.copy(message = I18n.t(R.string.i18n_0270), error = true) }
                return
            }
        }
        if (channel == PayChannel.WECHAT && !s.wxHostReady) {
            _state.update { it.copy(message = I18n.t(R.string.i18n_0271), error = true) }
            return
        }
        if (channel == PayChannel.HOST && !s.hostCashierReady) {
            _state.update { it.copy(message = I18n.t(R.string.i18n_0272), error = true) }
            return
        }

        viewModelScope.launch {
            _state.update { it.copy(paying = true, payResult = null, message = null, error = false) }
            val app = getApplication<Application>()
            val flowId = "elec-" + System.currentTimeMillis()
            AppLog.event("ElecPay", "pay_start", "flowId" to flowId, "channel" to channel, "amount" to _state.value.amountYuan)
            try {
                withContext(Dispatchers.IO) {
                    ensureSession()
                    val payAmount = _state.value.amountYuan
                    if (channel == PayChannel.ALIPAY) {
                        // 支付宝小程序支付（0107）：旧 0104 APP 支付已被支付宝以「商家收款账户异常」拒绝。
                        // 下单拿 thirdPayOrderNo → 打开支付宝 H5 confirmPay 页 → 用户点确认支付 → tradePay 收银台。
                        val s0 = _state.value
                        val roomName = s0.roomDesc.ifBlank { s0.roomVerify }
                        val tokenMd5 = runCatching {
                            java.security.MessageDigest.getInstance("MD5")
                                .digest(cloudApi.token.toByteArray())
                                .joinToString("") { "%02x".format(it) }.take(8)
                        }.getOrDefault("")
                        AppLog.event(
                            "ElecPay", "alipay_mini_create_start",
                            "flowId" to flowId, "tokenPrefix" to cloudApi.token.take(8),
                            "tokenLen" to cloudApi.token.length, "hasSession" to cloudApi.hasSession(),
                            "tokenSuffix" to cloudApi.token.substringAfterLast("_", ""),
                            "tokenMd5" to tokenMd5,
                            "room" to s0.roomVerify, "amount" to payAmount,
                        )
                        val mini = cloudApi.smallProgramCreateOrder(
                            idserial = s0.idserial,
                            roomVerify = s0.roomVerify,
                            roomName = roomName,
                            amountYuan = payAmount,
                        )
                        _state.update {
                            it.copy(
                                lastOrderNo = mini.orderNo,
                                lastPayOrderNo = mini.orderNo,
                                lastJourno = "",
                                lastMerchantno = "",
                                lastPayAmount = payAmount,
                            )
                        }
                        // 杀 App 后仍可按 orderNo 查单（wap queryOrder 对小程序单号同样有效）
                        store.savePendingOrder(mini.orderNo, "", "", payAmount)
                        AppLog.event(
                            "ElecPay", "alipay_mini_order_ok",
                            "flowId" to flowId, "orderNo" to mini.orderNo,
                            "thirdPayOrderno" to mini.thirdPayOrderNo.take(12), "amount" to payAmount,
                        )
                        val payProName = when {
                            roomName.contains("杜园") -> "杜园用电支出"
                            roomName.contains("龙腰") -> "龙腰用电支出"
                            else -> "平潭用电支出"
                        }
                        val ok = AlipayLauncher.launchMiniPay(
                            context = activity!!,
                            token = cloudApi.token,
                            orderNo = mini.orderNo,
                            thirdPayOrderNo = mini.thirdPayOrderNo,
                            amountYuan = payAmount,
                            roomVerify = s0.roomVerify,
                            roomName = roomName,
                            payProName = payProName,
                            payProId = CloudPayApi.PAY_PRO_ID,
                            schoolCode = CloudPayApi.SCHOOL_CODE,
                        )
                        AppLog.event(
                            "ElecPay", "alipay_mini_launch",
                            "flowId" to flowId, "orderNo" to mini.orderNo, "ok" to ok,
                        )
                        if (!ok) throw ElecException(I18n.t(R.string.i18n_0270))
                        _state.update {
                            it.copy(payResult = I18n.tri(
                                "请在支付宝页面点「确认支付」完成付款，支付后返回会自动查询到账",
                                "Tap “Confirm payment” in Alipay; returning here checks the result automatically",
                                "โปรดแตะ «ยืนยันการชำระเงิน» ใน Alipay ระบบจะตรวจสอบผลอัตโนมัติเมื่อกลับมา",
                            ))
                        }
                        autoPollElecPay(maxSeconds = 180)
                        return@withContext
                    }
                    val order = cloudApi.createPayOrder(
                        idserial = _state.value.idserial,
                        roomVerify = _state.value.roomVerify,
                        roomName = _state.value.roomDesc.ifBlank { _state.value.roomVerify },
                        amountYuan = payAmount,
                    )
                    val journo = order.orderInfo.optString("journo")
                    val merchantno = order.orderInfo.optString("merchantno")
                    _state.update {
                        it.copy(
                            lastOrderNo = order.orderNo,
                            lastJourno = journo,
                            lastMerchantno = merchantno,
                            lastPayAmount = payAmount,
                        )
                    }
                    // 订单三把钥匙 + 金额落盘：杀 App 后仍可确认到账
                    store.savePendingOrder(order.orderNo, journo, merchantno, payAmount)

                    AppLog.event("ElecPay", "prepay_start", "flowId" to flowId, "channel" to channel, "amount" to payAmount, "orderNo" to order.orderNo)
                    when (channel) {
                        PayChannel.WECHAT -> {
                            val paymsg = cloudApi.prepayOrder(order.orderInfo, CloudPayApi.PAYWAY_WECHAT)
                            rememberPayOrderNo(paymsg.optString("__orderno", ""))
                            AppLog.event(
                                "ElecPay",
                                "wechat_prepay_ok",
                                "flowId" to flowId,
                                "orderNo" to order.orderNo,
                                "appid" to paymsg.optString("appid"),
                                "mchid" to paymsg.optString("mchid").ifBlank { paymsg.optString("partnerid") },
                                "prepayidPrefix" to paymsg.optString("prepayid").take(12),
                                "package" to paymsg.optString("package"),
                                "signLen" to paymsg.optString("sign").length,
                            )
                            val ok = WxPayLauncher.launch(app, WxPayLauncher.WxPayParams.from(paymsg), flowId = flowId)
                            AppLog.event("ElecPay", "wechat_launch_result", "flowId" to flowId, "orderNo" to order.orderNo, "ok" to ok)
                            _state.update {
                                it.copy(payResult = if (ok)
                                    I18n.t(R.string.i18n_0274)
                                else I18n.t(R.string.i18n_0275))
                            }
                            if (ok) autoPollElecPay()
                        }

                        PayChannel.HOST -> {
                            val ok = AlipayLauncher.launchHostCashier(app, order.cashDeskData)
                            AppLog.event("ElecPay", "host_cashier_launch_result", "flowId" to flowId, "orderNo" to order.orderNo, "ok" to ok)
                            _state.update {
                                it.copy(payResult = if (ok)
                                    I18n.t(R.string.i18n_0276)
                                else I18n.t(R.string.i18n_0277))
                            }
                            if (ok) autoPollElecPay()
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ElecException) {
                AppLog.w("ElecPay", "flowId=$flowId channel=$channel orderNo=${_state.value.lastOrderNo} ElecException: ${e.message}")
                val m = e.message ?: I18n.t(R.string.i18n_0025)
                // 学号校验失败时给出明确修改指引
                val hint = if (m.contains("用户不存在")) "$m —— 请检查上方「学号」是否与本人学号完全一致" else m
                _state.update { it.copy(message = hint, error = true) }
            } catch (e: WanxiaoAuthException) {
                // 支付通道认证失败不等于登录态失效：电量查询等其它接口仍可用，
                // 这里只提示本次支付失败，不清理 token、不把用户踢回登录页。
                AppLog.w("ElecPay", "flowId=$flowId WanxiaoAuthException: ${e.message}")
                AppLog.w("ElecPay", "flowId=$flowId lastTrade=${cloudApi.lastTradeDebug}")
                _state.update {
                    it.copy(message = e.message ?: I18n.t(R.string.i18n_0025), error = true)
                }
            } catch (e: Exception) {
                AppLog.e("ElecPay", "flowId=$flowId pay failed: ${e.javaClass.simpleName}: ${e.message}", e)
                _state.update { it.copy(message = e.message ?: I18n.t(R.string.i18n_0278), error = true) }
            } finally {
                _state.update { it.copy(paying = false) }
            }
        }
    }

    /**
     * 微信/完美校园收银台支付后的自动轮询（最多 90s）。
     *
     *
     * 所以"付完自动回来"只能靠自己：轮询 queryOrder 拿到 paid → 拉回前台 + 刷电量。
     * 超时则提示手动点「我已支付，查询到账」（confirmPaid 仍保留作兜底）。
     */
    private fun autoPollElecPay(maxSeconds: Int = 90) {
        if (_state.value.checkingOrder) return // 手动查单进行中，不重复开轮询
        autoPollJob?.cancel()
        autoPollJob = viewModelScope.launch {
            var waited = 0
            val startToken = _state.value.token
            while (waited < maxSeconds) {
                kotlinx.coroutines.delay(3000)
                waited += 3
                if (_state.value.token.isBlank() || _state.value.token != startToken) return@launch
                val st = withContext(Dispatchers.IO) {
                    runCatching {
                        val s0 = _state.value
                        cloudApi.orderState(s0.lastPayOrderNo, s0.lastJourno, s0.lastMerchantno)
                    }.getOrNull()
                } ?: continue
                if (st.paid) {
                    withContext(Dispatchers.IO) { runCatching { refreshQuiet() } }
                    // 本地加密留痕（AES-GCM）：云缴费无历史接口，只能自己记
                    recordPay(_state.value.lastPayOrderNo, _state.value.lastPayAmount, paid = true)
                    _state.update { it.copy(payResult = null, message = I18n.t(R.string.i18n_0279)) }
                    peekActivity()?.let {
                        runCatching {
                            com.fengshao.school.data.pay.BringToForeground.bring(
                                it, com.fengshao.school.MainActivity::class.java,
                            )
                        }
                    }
                    return@launch
                }
                if (st.closed) {
                    _state.update { it.copy(payResult = "订单显示未支付（${st.tradestate}），可重新发起充值") }
                    return@launch
                }
            }
            _state.update {
                it.copy(payResult = I18n.t(R.string.i18n_0280))
            }
        }
    }

    /**
     * 用户从外部（微信/完美校园）付完返回：先查单拿服务端依据，再刷电量。
     *
     * queryOrder 按订单号即可查询（见 CloudPayApi.queryOrder 注释），所以这一步
     * 不依赖微信回调，也不依赖完美校园在场。查不到单时退化成「只刷电量」，不报错拦住用户。
     */
    // ---------------- 电费充值历史（本地 AES 加密） ----------------

    /**
     * 打开充值历史（数据源：本地 [ElecStore.payRecords]，AES-GCM 加密存储）。
     *
     * 云缴费没有"查历史列表"接口，所以历史只能本地留痕；
     * 每次支付成功/查单确认后由 [recordPay] 写入。
     */
    fun openHistory() {
        _state.update { it.copy(historyDialog = true, historyError = "") }
        loadHistory()
    }

    fun closeHistory() = _state.update { it.copy(historyDialog = false) }

    fun loadHistory() {
        _state.update { it.copy(historyLoading = true, historyError = "") }
        val raw = runCatching { store.payRecords() }.getOrDefault(org.json.JSONArray())
        // 最新记录排最上面：新记录带 ts 时间戳，老记录没有 ts 则按存储顺序倒排（旧版是追加存）
        val sorted = org.json.JSONArray()
        val indexed = (0 until raw.length()).mapNotNull { i -> raw.optJSONObject(i)?.let { i to it } }
        indexed.sortedWith(
            compareByDescending<Pair<Int, org.json.JSONObject>> { it.second.optLong("ts", 0L) }
                .thenByDescending { it.first }
        ).forEach { sorted.put(it.second) }
        _state.update { it.copy(historyLoading = false, historyItems = sorted) }
    }

    /**
     * 记一笔充值（本地加密留痕）。
     *
     * @param orderNo 网关单号（可能为空，用 journo 兜底做去重键）
     * @param amount  金额（元）
     * @param paid    是否已确认支付成功
     */
    private fun recordPay(orderNo: String, amount: String, paid: Boolean, refunded: Boolean = false) {
        val s0 = _state.value
        val key = orderNo.ifBlank { s0.lastJourno.ifBlank { s0.lastOrderNo } }
        if (key.isBlank() && amount.isBlank()) return
        val rawRoom = s0.roomDesc.ifBlank { s0.roomVerify }
        val roomLabel = if (rawRoom == "剩余电量" || rawRoom == "电量") s0.roomVerify else rawRoom
        val o = org.json.JSONObject()
            .put("no", key)
            .put("amt", amount)
            .put("t", java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.CHINA).format(java.util.Date()))
            .put("ts", System.currentTimeMillis())
            .put("j", s0.lastJourno)
            .put("l", roomLabel)
            .put("s", if (refunded) I18n.t(R.string.i18n_0281) else if (paid) I18n.t(R.string.i18n_0258) else I18n.t(R.string.i18n_0282))
            .put("r", if (refunded) 1 else 0)
        runCatching { store.savePayRecord(o.toString()) }
        if (paid || refunded) runCatching { store.clearPendingOrder() }
    }

    fun confirmPaid() {
        if (_state.value.busy || _state.value.paying || _state.value.checkingOrder) return
        autoPollJob?.cancel() // 与自动轮询互斥：手动查单优先，避免双通道重复提示/重复入账
        _state.update { it.copy(checkingOrder = true, payResult = I18n.t(R.string.i18n_0283), message = null, error = false) }
        viewModelScope.launch {
            try {
                val st = withContext(Dispatchers.IO) {
                    val s0 = _state.value
                    var r = cloudApi.orderState(s0.lastPayOrderNo, s0.lastJourno, s0.lastMerchantno)
                    if (!r.known) {
                        kotlinx.coroutines.delay(2000)
                        r = cloudApi.orderState(s0.lastPayOrderNo, s0.lastJourno, s0.lastMerchantno)
                    }
                    r
                }
                _state.update { it.copy(checkingOrder = false) }
                when {
                    st.paid -> runAction {
                        withContext(Dispatchers.IO) { refreshQuiet() }
                        recordPay(_state.value.lastPayOrderNo, _state.value.lastPayAmount, paid = true)
                        _state.update { it.copy(payResult = null, message = I18n.t(R.string.i18n_0279)) }
                    }
                    st.closed -> _state.update {
                        it.copy(payResult = "订单显示未支付（${st.tradestate}），可重新发起充值")
                    }
                    !st.known -> runAction {
                        withContext(Dispatchers.IO) { refreshQuiet() }
                        _state.update { it.copy(payResult = null, message = I18n.t(R.string.i18n_0284)) }
                    }
                    else -> _state.update {
                        it.copy(payResult = "支付处理中（${st.tradestate}），稍后再点一次刷新")
                    }
                }
            } catch (e: Exception) {
                _state.update { it.copy(checkingOrder = false, payResult = null, message = e.message ?: I18n.t(R.string.i18n_0285), error = true) }
            }
        }
    }

    /** prepayOrder 回来的网关单号可能为空（历史响应缺 orderno），只在拿到值时覆盖 */
    private fun rememberPayOrderNo(orderno: String) {
        if (orderno.isNotBlank()) _state.update { it.copy(lastPayOrderNo = orderno) }
    }

    fun consumePayResult() { _state.update { it.copy(payResult = null) } }

    // ---------- 内部 ----------

    /** 静默刷新电量（不置 busy，供支付回来后自动刷新用） */
    private fun refreshQuiet() {
        if (!cloudApi.hasSession()) {
            val t = store.token()
            if (t.isBlank()) return
            cloudApi.establishSession(t)
        }
        val verify = _state.value.roomVerify
        if (verify.isBlank()) return
        runCatching {
            cloudApi.getRoomState(
                payProId = CloudPayApi.PAY_PRO_ID,
                schoolCode = CloudPayApi.SCHOOL_CODE,
                roomVerify = verify,
            )
        }.getOrNull()?.let { rs ->
            _state.update { prev ->
                prev.copy(
                    quantity = rs.quantity,
                    // 接口固定的中文单位「度」不落进状态，显示时按当前语言取词
                    unit = if (rs.unit == "度") "" else rs.unit,
                    canBuy = rs.canBuy,
                    roomDesc = keepRoomDesc(prev.roomDesc, rs.description, prev.roomVerify),
                )
            }
            // 低电量提醒：低于 5 度发通知（跨阈值只提醒一次，充电回升后自动重置）
            runCatching {
                rs.quantity.toDoubleOrNull()?.let { q ->
                    com.fengshao.school.notify.ElecLowNotifier.onQuantity(
                        getApplication(), q, _state.value.roomDesc,
                    )
                }
            }
            // 同步到电费小组件缓存
            runCatching {
                com.fengshao.school.widget.ElecWidgetStore.save(
                    getApplication(), rs.quantity, rs.unit,
                    _state.value.roomDesc,
                )
            }
            recordUsage(rs.quantity)
        }
    }


    /**
     *
     * 房间名优先沿用已有值/选中房间名；遇到这种标签就退回用 roomverify 尾段房间号当名称。
     */
    private fun keepRoomDesc(prev: String, desc: String, verify: String): String {
        val p = prev.trim()
        if (p.isNotBlank() && p != "剩余电量" && p != "电量") return p
        val d = desc.trim()
        if (d.isNotBlank() && d != "剩余电量" && d != "电量") return d
        val tail = verify.trim().substringAfterLast('-').trim()
        return tail.ifBlank { verify.trim() }
    }

    private suspend fun ensureSession() {
        if (!cloudApi.hasSession()) {
            val token = store.token()
            if (token.isBlank()) throw ElecException(I18n.t(R.string.i18n_0261))
            cloudApi.establishSession(token)
        }
    }

    private fun parseRooms(arr: org.json.JSONArray): List<ElecRoom> {
        val out = mutableListOf<ElecRoom>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", "")
            val name = o.optString("name", "")
            if (id.isNotBlank() && name.isNotBlank()) out.add(ElecRoom(id, name))
        }
        return out
    }

    private var autoSendSmsAfterAction = false

    private fun runAction(action: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, message = null, error = false) }
        viewModelScope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: WanxiaoSmsRequired) {
                // 密码登录需要二次验证时 → 展开验证码分支并自动下发短信，
                // 用户回到界面即可看到已发送 + 倒计时，无需再手点“发送验证码”。
                _state.update { it.copy(needSms = true, message = e.message ?: I18n.t(R.string.i18n_0286), error = false) }
                // 不在 busy 期间轮询忙等：打标记，等 finally 释放 busy 后立即发码
                autoSendSmsAfterAction = true
            } catch (e: WanxiaoAuthException) {
                AppLog.w("Elec", "auth_fail: ${e.message}")
                store.expire()
                _state.update {
                    it.copy(loggedIn = false, quantity = "", message = e.message, error = true,
                        lastPayOrderNo = "", lastJourno = "", lastMerchantno = "", lastPayAmount = "")
                }
            } catch (e: ElecException) {
                AppLog.w("Elec", "action_fail: ${e.message}")
                _state.update { it.copy(message = e.message ?: I18n.t(R.string.i18n_0017), error = true) }
            } catch (e: Exception) {
                AppLog.e("Elec", "action_error ${e.javaClass.simpleName}: ${e.message}", e)
                _state.update { it.copy(message = e.message ?: I18n.t(R.string.i18n_0287), error = true) }
            } finally {
                _state.update { it.copy(busy = false) }
                if (autoSendSmsAfterAction) {
                    autoSendSmsAfterAction = false
                    sendSms()
                }
            }
        }
    }
}
