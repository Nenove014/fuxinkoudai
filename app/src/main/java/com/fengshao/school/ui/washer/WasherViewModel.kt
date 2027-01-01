package com.fengshao.school.ui.washer
import com.fengshao.school.i18n.I18n
import com.fengshao.school.R

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fengshao.school.data.local.WasherAccount
import com.fengshao.school.data.washer.WasherApi
import com.fengshao.school.data.washer.WasherState
import com.fengshao.school.data.washer.WasherAuthException
import com.fengshao.school.data.washer.WasherDevice
import com.fengshao.school.data.washer.WasherMode
import com.fengshao.school.data.local.WasherStore
import com.fengshao.school.data.washer.WasherUser
import com.fengshao.school.data.log.AppLog as Log
import com.fengshao.school.notify.WasherTimerNotifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

@androidx.compose.runtime.Immutable
data class WasherUiState(
    val loggedIn: Boolean = false,
    val phone: String = "",
    val smsCode: String = "",
    val busy: Boolean = false,
    /** 正在单独拉取图形验证码（与 busy 分开，避免点一个按钮两个都转圈） */
    val loadingCaptcha: Boolean = false,
    /** 正在发送短信验证码 */
    val sendingSms: Boolean = false,
    val devices: List<WasherDevice> = emptyList(),
    val selectedImei: String = "",
    val modes: List<WasherMode> = emptyList(),
    val selectedModel: String = "",
    val user: WasherUser? = null,
    val orderNo: String = "",
    /** 支付已确认但自动启动尚未确认：界面上给「立即启动」作为重试入口 */
    val pendingStart: Boolean = false,
    /** 未支付订单已失败的支付尝试次数（0..3）；达到 3 次后不再允许继续支付 */
    val payFailAttempts: Int = 0,
    val message: String? = null,
    val error: Boolean = false,
    val loaded: Boolean = false,
    /** 图形验证码 base64（不带 data: 前缀），服务端强制要求，为空时说明还没取到 */
    val captchaImage: String = "",
    /** 图形验证码对应的 token（形如 {bcrypt}$2a$10$...），必须与图像成对提交 */
    val captchaToken: String = "",
    /** 用户手填的图形验证码 */
    val captchaCode: String = "",
    /** 人机校验弹窗是否显示（点「发送验证码」才弹，平时不占界面） */
    val captchaDialog: Boolean = false,
    // ---- 钱包充值 ----
    /** 钱包余额（元），null=未查询 */
    val balanceYuan: Double? = null,
    /** 充值面板是否展开 */
    val rechargePanel: Boolean = false,
    /** 选中/输入的充值金额（元） */
    val rechargeAmount: String = "10",
    /** 正在发起充值 */
    val recharging: Boolean = false,
    // ---- 洗衣机运行倒计时 ----
    /** 当前正在运行/倒计时的机器名，空=没有 */
    val runningDevice: String = "",
    /** 剩余秒数；>0 时顶部显示倒计时卡片 */
    val remainingSeconds: Int = 0,
    /** 本次洗涤总时长（秒），用于进度条 */
    val totalSeconds: Int = 0,
    /** 已唤起支付，正在轮询确认支付结果 */
    val payChecking: Boolean = false,
    // ---- 添加设备（输入机身编码，与原 App 一致）----
    val addDeviceDialog: Boolean = false,
    val addDeviceCode: String = "",
    // ---- 移除设备（仅从本机列表移除）----
    val removeDeviceDialog: Boolean = false,
    // ---- 洗衣历史清单 ----
    /** 历史弹窗是否打开 */
    val historyDialog: Boolean = false,
    /** 历史记录（服务端 /washer/order/list 原样字段，UI 侧按需取） */
    val historyItems: List<JSONObject> = emptyList(),
    /** 正在加载历史 */
    val historyLoading: Boolean = false,
    /** 历史加载失败原因（空=正常） */
    val historyError: String = "",
    /** 已保存的洗衣机账号（多账号切换） */
    val accounts: List<WasherAccount> = emptyList(),
    /** 正在添加其他洗衣机账号（保留原账号，仅显示登录表单） */
    val addingAccount: Boolean = false,
) {
    val device: WasherDevice? get() = devices.firstOrNull { it.imei == selectedImei }
    val mode: WasherMode? get() = modes.firstOrNull { it.modelCode == selectedModel }
    val validPhone: Boolean get() = com.fengshao.school.data.local.InputSanitizers.isValidPhone(phone)
    val captchaReady: Boolean get() = captchaImage.isNotBlank() && captchaCode.isNotBlank()
}

/**
 * 洗衣机业务。
 *
 * 洗衣业务要点：
 * - 洗衣是「选模式 → 下单 → 支付 → 设备启动」的完整付费链路，不是按一次就出水；
 *
 * - 设备位置按楼栋/房间描述，不依赖 GPS。
 */
/** 未支付订单最多允许继续支付的次数（取消/切回后还能再试） */
private const val MAX_PAY_RETRY = 3

class WasherViewModel(application: Application) : AndroidViewModel(application) {
    private val api = WasherApi()
    private val store = WasherStore(application)
    private var token = store.token()

    /** 当前洗涤倒计时任务 / 正在倒计时的机器 */
    private var washTimerJob: Job? = null
    /** 倒计时代际号：取消/重启都会自增，旧协程尾部据此判断自己是否已过期 */
    private var washTimerGen = 0
    private var payPollJob: Job? = null
    /** 支付确认后的启动确认协程（切号/登出时必须取消，避免旧协程拿新 token 调旧单） */
    private var startJob: Job? = null
    /** 下单/支付发起的同步互斥门：杜绝快速双击在「校验通过→runAction 置 busy」窗口内重复下单 */
    private val payGate = java.util.concurrent.atomic.AtomicBoolean(false)
    private var smsTimerJob: Job? = null
    /** 贯穿单笔支付全链路的 flowId，导出日志时可按它筛选 */
    @Volatile
    private var payFlowId: String = ""

    private fun cancelPayPoll() {
        payPollJob?.cancel()
        payPollJob = null
        startJob?.cancel()
        startJob = null
    }
    private var activeWashImei: String = ""
    private var activeWashDeviceName: String = ""

    private val _state = MutableStateFlow(
        WasherUiState(
            loggedIn = token.isNotBlank(),
            phone = store.phone(),
            selectedImei = store.selectedImei(),
            accounts = store.accounts(),
        )
    )
    val state = _state.asStateFlow()

    /** 验证码倒计时独立流：每秒只刷新按钮文案，不更新整份 UiState、不触发整页重组 */
    private val _smsSeconds = MutableStateFlow(0)
    val smsSeconds = _smsSeconds.asStateFlow()

    /** 只清本模块的凭据，不碰教务 token 与电费 token */
    fun logout() {
        if (_state.value.busy) return
        runAction {
            withContext(Dispatchers.IO) {
                store.expire()
                store.clearPendingOrder()
                // 登出时一并清掉进行中的洗涤任务，避免桌面洗衣机小组件残留旧账号订单/倒计时
                store.clearActiveWash()
            }
            token = ""
            cancelPayPoll()
            washTimerGen += 1
            washTimerJob?.cancel()
            washTimerJob = null
            smsTimerJob?.cancel()
            smsTimerJob = null
            _smsSeconds.value = 0
            activeWashImei = ""
            activeWashDeviceName = ""
            WasherTimerNotifier.clear(getApplication())
            _state.update {
                it.copy(
                    loggedIn = false, addingAccount = false, smsCode = "", devices = emptyList(), modes = emptyList(),
                    user = null, orderNo = "", pendingStart = false, payChecking = false,
                    runningDevice = "", remainingSeconds = 0, totalSeconds = 0,
                    accounts = store.accounts(), message = I18n.t(R.string.i18n_1251),
                )
            }
            runCatching { com.fengshao.school.widget.WidgetUpdater.requestUpdateAll(getApplication()) }
        }
    }

    // ==================== 多账号 ====================

    fun switchAccount(phone: String) {
        val s = _state.value
        // 支付查单进行中不允许切号：旧单可能拿新 token 去查
        if (s.busy || s.payChecking) return
        cancelPayPoll()
        if (!store.switchAccount(phone)) return
        reloadFromStore(I18n.t(R.string.i18n_1252))
    }

    fun removeAccount(phone: String) {
        val s = _state.value
        if (s.busy || s.payChecking) return
        cancelPayPoll()
        if (!store.removeAccount(phone)) return
        reloadFromStore(I18n.t(R.string.i18n_1253))
    }

    /** 「添加其他洗衣机账号」：保留当前账号，仅切到登录表单 */
    fun beginAddAccount() {
        val s = _state.value
        if (s.busy) return
        cancelPayPoll()
        _state.update {
            it.copy(
                loggedIn = false, addingAccount = true, phone = "", smsCode = "", captchaCode = "",
                payChecking = false, message = null, error = false, captchaDialog = false,
            )
        }
    }

    /** 取消添加，回到原洗衣机账号 */
    fun cancelAddAccount() {
        val s = _state.value
        if (s.busy) return
        if (store.token().isNotBlank()) reloadFromStore(I18n.t(R.string.i18n_1254))
        else _state.update { it.copy(addingAccount = false) }
    }

    private fun reloadFromStore(message: String) {
        token = store.token()
        val logged = token.isNotBlank()
        // 切号/登出后原倒计时与支付轮询都不再可信，常驻通知一并撤掉
        cancelPayPoll()
        washTimerGen += 1
        washTimerJob?.cancel()
        washTimerJob = null
        smsTimerJob?.cancel()
        smsTimerJob = null
        _smsSeconds.value = 0
        activeWashImei = ""
        activeWashDeviceName = ""
        runCatching { store.clearPendingOrder() }
        runCatching { store.clearActiveWash() }
        runCatching { store.clearUnpaidOrder() }
        com.fengshao.school.notify.WasherTimerNotifier.clear(getApplication())
        _state.update {
            it.copy(
                loggedIn = logged, addingAccount = false, phone = store.phone(), selectedImei = store.selectedImei(),
                smsCode = "", devices = emptyList(), modes = emptyList(), selectedModel = "",
                user = null, orderNo = "", pendingStart = false, payChecking = false, payFailAttempts = 0, balanceYuan = null,
                historyDialog = false, historyItems = emptyList(), historyError = "",
                runningDevice = "", remainingSeconds = 0, totalSeconds = 0,
                accounts = store.accounts(), message = message, error = false,
            )
        }
        if (logged) refresh()
    }

    fun enter() { if (token.isNotBlank()) refresh() }

    fun phone(value: String) {
        _state.update { it.copy(phone = value.filter(Char::isDigit).take(11), smsCode = "", message = null) }
    }

    fun sms(value: String) {
        _state.update { it.copy(smsCode = value.filter(Char::isDigit).take(8)) }
    }

    fun message(text: String) {
        Log.w("WasherUi", "message: $text")
        _state.update { it.copy(message = text, error = true) }
    }

    private fun runAction(action: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, message = null, error = false) }
        viewModelScope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("WasherAction", "action failed: ${e.javaClass.simpleName}: ${e.message}", e)
                if (e is WasherAuthException) {
                    store.expire()
                    token = ""
                    _state.update {
                        it.copy(loggedIn = false, smsCode = "", devices = emptyList(), modes = emptyList(), user = null,
                            accounts = store.accounts())
                    }
                }
                _state.update { it.copy(message = e.message ?: I18n.t(R.string.i18n_0287), error = true) }
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    /** 点「发送验证码」：只校验手机号并弹出人机校验窗，真正发送在 confirmCaptcha()。 */
    fun sendSms() {
        val s = _state.value
        if (_smsSeconds.value > 0 || s.sendingSms) return
        if (!s.validPhone) return message(I18n.t(R.string.i18n_1255))
        _state.update { it.copy(captchaDialog = true, captchaCode = "", message = null, error = false) }
        // 开窗顺手取图，用户填的时候图已经好了
        if (s.captchaImage.isBlank()) refreshCaptcha()
    }

    /** 关闭人机校验窗 */
    fun dismissCaptcha() {
        _state.update { it.copy(captchaDialog = false) }
    }

    /** 人机校验窗里点「确认发送」：带上图形码与配对 token 发短信 */
    fun confirmCaptcha() {
        val s = _state.value
        if (s.sendingSms) return
        if (s.captchaCode.isBlank()) return message(I18n.t(R.string.i18n_1256))
        if (s.captchaImage.isBlank()) {
            refreshCaptcha()
            return
        }
        _state.update { it.copy(sendingSms = true, captchaDialog = false, message = null, error = false) }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { api.sendSms(s.phone, s.captchaCode, s.captchaToken) }
                // 图形码一次性用完即弃
                _state.update {
                    it.copy(sendingSms = false, captchaCode = "", captchaImage = "")
                }
                // 倒计时独立流 + 独立协程：每秒只更新按钮秒数，不整页重组；保留引用便于登出时取消
                _smsSeconds.value = 60
                smsTimerJob?.cancel()
                smsTimerJob = viewModelScope.launch {
                    while (_smsSeconds.value > 0) {
                        delay(1000)
                        _smsSeconds.update { (it - 1).coerceAtLeast(0) }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("WasherUi", "sendSms/captcha failed: ${e.javaClass.simpleName}: ${e.message}")
                // 图形码错或过期：重新开窗并换一张图
                _state.update {
                    it.copy(
                        sendingSms = false, captchaDialog = true, captchaCode = "",
                        message = e.message ?: I18n.t(R.string.i18n_1257), error = true,
                    )
                }
                withContext(Dispatchers.IO) { runCatching { loadCaptcha() } }
            } finally {
                _state.update { it.copy(sendingSms = false) }
            }
        }
    }

    /** 取一张图形验证码，返回 base64 图片与配对 token */
    fun refreshCaptcha(keepCode: Boolean = false) {
        if (_state.value.loadingCaptcha) return
        _state.update { it.copy(loadingCaptcha = true, message = null, error = false) }
        viewModelScope.launch {
            try {
                val (image, token) = withContext(Dispatchers.IO) { api.captcha() }
                _state.update {
                    it.copy(
                        captchaImage = image, captchaToken = token,
                        captchaCode = if (keepCode) it.captchaCode else "",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(message = e.message ?: I18n.t(R.string.i18n_1258), error = true) }
            } finally {
                _state.update { it.copy(loadingCaptcha = false) }
            }
        }
    }

    fun captchaInput(value: String) {
        _state.update { it.copy(captchaCode = value.filter(Char::isLetterOrDigit).take(8)) }
    }

    private suspend fun loadCaptcha() {
        val (image, captchaToken) = withContext(Dispatchers.IO) { api.captcha() }
        _state.update { it.copy(captchaImage = image, captchaToken = captchaToken, captchaCode = "") }
    }

    fun login() {
        val s = _state.value
        if (!s.validPhone || s.smsCode.isBlank()) return message(I18n.t(R.string.i18n_1259))
        runAction {
            val newToken = withContext(Dispatchers.IO) { api.login(s.phone, s.smsCode) }
            withContext(Dispatchers.IO) { store.saveLogin(newToken, s.phone) }
            token = newToken
            _state.update { it.copy(loggedIn = true, addingAccount = false, smsCode = "",
                accounts = store.accounts(), message = null) }
            refreshAll()
        }
    }

    /** 刷新用户信息 + 设备列表 */
    fun refresh() { if (token.isNotBlank()) runAction { refreshAll() } }

    /** 服务器设备列表合并本机状态：手动添加的保留、本机移除的隐藏（都按 imei 记录） */
    private fun mergeDevices(remoteRaw: List<WasherDevice>): List<WasherDevice> {
        val removed = runCatching { store.removedImeis() }.getOrDefault(emptySet())
        val added = runCatching { store.addedDevices() }.getOrDefault(emptyList())
        return (remoteRaw + added.filter { a -> remoteRaw.none { it.imei == a.imei } })
            .filter { it.imei.isNotBlank() && it.imei !in removed }
    }

    private suspend fun refreshAll() {
        val currentToken = token
        if (currentToken.isBlank()) return
        val user = withContext(Dispatchers.IO) { runCatching { api.userInfo(currentToken) }.getOrNull() }
        val remoteRaw = withContext(Dispatchers.IO) { api.devices(currentToken) }
        val remote = mergeDevices(remoteRaw)
        // 上次「已支付但启动未确认」的订单：重开 App 后恢复到该设备并亮出「立即启动」兜底
        val pending = runCatching { store.pendingOrder() }.getOrNull()
        val pendingUsable = pending != null && pending.second.isNotBlank() && remote.any { it.imei == pending.second }
        val selected = if (pendingUsable) pending!!.second else _state.value.selectedImei
            .takeIf { imei -> remote.any { it.imei == imei } }
            ?: remote.firstOrNull()?.imei.orEmpty()
        // 钱包余额取 /auth/user/info 的 balance + giftBalance。
        // ⚠ /auth/balance/list 是分页账单（total 是记录条数，不是钱），不能拿来当余额。
        val bal = user?.total
        // 未支付订单（设备「待支付」态）：恢复订单号与已失败次数；设备不再待支付时清掉旧记录
        val unpaid = runCatching { store.unpaidOrder() }.getOrNull()
        val selDev = remote.firstOrNull { it.imei == selected }
        val selWaitPay = selDev?.state == WasherState.WAIT_PAY
        val unpaidMatches = selWaitPay && unpaid != null && unpaid.second == selected
        if (!selWaitPay && unpaid != null && unpaid.second == selected) {
            runCatching { store.clearUnpaidOrder() }
        }
        val unpaidNo = if (unpaidMatches) unpaid!!.first else ""
        val unpaidTries = if (unpaidMatches) runCatching { store.unpaidAttempts(unpaid!!.first) }.getOrDefault(0) else 0

        _state.update {
            it.copy(
                devices = remote, selectedImei = selected, user = user, loaded = true,
                balanceYuan = bal ?: it.balanceYuan,
                orderNo = when {
                    pendingUsable && it.orderNo.isBlank() -> pending!!.first
                    unpaidNo.isNotBlank() -> unpaidNo
                    else -> it.orderNo
                },
                pendingStart = it.pendingStart || pendingUsable,
                payFailAttempts = unpaidTries,
            )
        }
        if (selected.isNotBlank()) loadModes(selected)
        runCatching {
            store.saveSelectedDeviceName(selDev?.deviceName.orEmpty().ifBlank { selDev?.location.orEmpty() })
        }
        restoreCountdownIfRunning(selected)
    }

    /**
     * 重新进入页面时，若该设备正在运行，用 workingDetail.endTime 恢复倒计时
     * （否则切走再回来就看不到剩余时间）。
     */
    private suspend fun restoreCountdownIfRunning(imei: String) {
        if (imei.isBlank()) return
        val s = _state.value
        val dev = s.devices.firstOrNull { it.imei == imei } ?: return
        val working = dev.state == WasherState.WORKING || dev.state == WasherState.CLEANING
        val hadTimer = s.remainingSeconds > 0 || activeWashImei.isNotBlank()
        val active = runCatching { store.activeWash() }.getOrNull()
        if (!working) {
            // 盘上有待启动订单但机器空闲：先查一次单，已完结/取消就自动清盘复位，
            // 避免「几小时后重开 App」时卡在待启动、切不了设备下不了新单
            val pending = runCatching { store.pendingOrder() }.getOrNull()
            if (pending != null && pending.second == imei) settleStartFailure(pending.first, imei)
            // 从后台回来/刷新时发现机器已经停了：立刻结束倒计时并补发完成通知，
            // 不再等本地旧倒计时慢慢走到 0（之前会多走 20~30 秒）。
            if (hadTimer) {
                washTimerGen += 1
                washTimerJob?.cancel()
                washTimerJob = null
                val name = s.runningDevice.ifBlank { dev.deviceName.ifBlank { dev.location } }
                completeWash(name, notify = true, imei = imei)
            } else if (active != null && active.imei == imei) {
                // 本机发起过洗涤，重启后设备已经空闲：补一次完成通知并清掉活动记录
                completeWash(active.deviceName.ifBlank { dev.deviceName.ifBlank { dev.location } }, notify = true, imei = imei)
            }
            return
        }
        // 设备仍在工作：说明启动已完成，落盘的待启动订单可以清了，内存里的「待启动」状态也要复位
        runCatching { store.clearPendingOrder() }
        _state.update { if (it.pendingStart) it.copy(pendingStart = false) else it }

        val now = System.currentTimeMillis()
        // 1) 本机记录过洗涤任务：以落盘的绝对结束时间为准，重启后不会再被滞后的 workingDetail 拉回 1 分钟
        if (active != null && active.imei == imei) {
            val remain = ((active.endAtMs - now) / 1000L).coerceAtLeast(0L).toInt()
            val totalMin = ((active.totalSeconds + 59) / 60).coerceAtLeast(1)
            Log.event(
                "WasherTimer", "restore_active",
                "imei" to imei, "device" to active.deviceName, "remain" to remain,
                "total" to active.totalSeconds, "localMode" to active.localMode,
            )
            if (remain > 0 && activeWashImei == imei && s.remainingSeconds in (remain - 3)..(remain + 3)) return
            startWashCountdown(
                active.deviceName.ifBlank { dev.deviceName.ifBlank { dev.location } },
                totalMin, imei, initialSeconds = remain, localMode = active.localMode,
                modeName = active.modeName,
            )
            return
        }

        // 2) 刚判定洗完不久，服务端设备状态可能还滞后为 CLEANING/WORKING，这期间不再恢复假倒计时
        val lastDone = runCatching { store.lastDoneAt(imei) }.getOrDefault(0L)
        if (lastDone > 0L && now - lastDone < 10 * 60_000L) {
            Log.event(
                "WasherTimer", "restore_skip_recent_done",
                "imei" to imei, "agoSec" to ((now - lastDone) / 1000L),
            )
            return
        }

        // 3) 没有本机记录（例如在悠生活原 App 启动）：再用 workingDetail 兜底
        val d = withContext(Dispatchers.IO) { runCatching { api.workingDetail(token, imei) }.getOrNull() }
        val realState = d?.let { deviceWorkStateOf(it) } ?: -1
        val endRemain = d?.let { extractRemainingSeconds(it) } ?: 0
        val surplus = d?.let { extractSurplusSeconds(it) } ?: 0
        val remain = if (endRemain > 0) endRemain else surplus
        val name = dev.deviceName.ifBlank { dev.location }
        val localMode = dev.state == WasherState.CLEANING
        val modeName = d?.optString("modelName").orEmpty()
            .ifBlank { d?.optString("modeName").orEmpty() }
            .ifBlank { if (localMode) "桶自洁" else "" }
        val serverMinute = d?.optInt("workMinute", 0)?.takeIf { it > 0 } ?: ((remain + 59) / 60).coerceAtLeast(1)
        Log.event(
            "WasherTimer", "restore_server",
            "imei" to imei, "state" to dev.state, "workState" to realState,
            "endTime" to d?.optString("endTime"), "workPercent" to d?.optInt("workPercent", -1),
            "workMinute" to d?.optInt("workMinute", -1), "surplusTime" to d?.optJSONObject("device")?.optInt("surplusTime", -1),
            "remain" to remain, "localMode" to localMode,
        )
        if (localMode) {
            // 桶自洁服务端 remaining 经常给 1 分钟余量，按 3 分钟本地倒计时 + 状态探测处理
            if (remain <= 60) {
                if (s.remainingSeconds > 0 && activeWashImei == imei) return
                startWashCountdown(name, 3, imei, initialSeconds = null, localMode = true, modeName = modeName)
            } else {
                startWashCountdown(name, (remain + 59) / 60, imei, initialSeconds = remain, localMode = true, modeName = modeName)
            }
            return
        }
        if (remain <= 0) {
            // 工作中但服务端暂无剩余：已有计时就保持；没有就用 60 秒继续探测
            if (s.remainingSeconds > 0) return
            startWashCountdown(name, serverMinute, imei, initialSeconds = 60, modeName = modeName)
            return
        }
        // 同一台机器且本地剩余与服务端一致（±3 秒）就不重启，避免每进一次页面闪一下
        if (activeWashImei == imei && s.remainingSeconds in (remain - 3)..(remain + 3)) return
        startWashCountdown(name, serverMinute, imei, initialSeconds = remain, modeName = modeName)
    }

    /** 倒计时结束：清状态、撤常驻通知，并按需发「洗完」提醒 */
    private fun completeWash(deviceName: String, notify: Boolean, imei: String = "") {
        val doneImei = imei.ifBlank { activeWashImei }
        activeWashImei = ""
        activeWashDeviceName = ""
        runCatching { store.clearActiveWash() }
        runCatching { com.fengshao.school.widget.WidgetUpdater.requestUpdateAll(getApplication()) }
        if (doneImei.isNotBlank()) runCatching { store.saveLastDone(doneImei, System.currentTimeMillis()) }
        Log.event(
            "WasherTimer", "finish",
            "imei" to doneImei, "device" to deviceName, "notify" to notify,
        )
        _state.update {
            it.copy(
                remainingSeconds = 0,
                message = if (notify) I18n.t(R.string.i18n_1260) else it.message,
            )
        }
        com.fengshao.school.notify.WasherTimerNotifier.clear(getApplication())
        if (notify) {
            runCatching {
                com.fengshao.school.notify.WasherDoneNotifier.notifyDone(getApplication(), deviceName)
            }
        }
    }

    /** 选中设备并拉取它的价目表 */
    fun select(imei: String) {
        val s = _state.value
        if (s.busy || s.payChecking || s.pendingStart) return
        if (s.devices.none { it.imei == imei }) return
        val dev = s.devices.firstOrNull { it.imei == imei }
        with(store) {
            saveSelectedImei(imei)
            saveSelectedDeviceName(dev?.deviceName.orEmpty().ifBlank { dev?.location.orEmpty() })
            clearPendingOrder()
        }
        _state.update {
                it.copy(
                    selectedImei = imei, modes = emptyList(), selectedModel = "",
                    orderNo = "", pendingStart = false, message = null,
                )
            }
        runAction { loadModes(imei) }
    }

    private suspend fun loadModes(imei: String) {
        val currentToken = token
        if (currentToken.isBlank()) return
        val (device, modes) = withContext(Dispatchers.IO) { api.deviceInfo(currentToken, imei) }
        val fresh = _state.value.devices.map { if (it.imei == imei) device else it }
        val default = modes.firstOrNull { it.modelName.contains("快速") || it.modelCode.endsWith("_fast") }?.modelCode
            ?: modes.firstOrNull { it.modelType == 2 }?.modelCode
            ?: modes.firstOrNull()?.modelCode.orEmpty()
        _state.update {
            it.copy(
                devices = fresh.ifEmpty { listOf(device) },
                modes = modes,
                selectedModel = it.selectedModel.takeIf { code -> modes.any { m -> m.modelCode == code } } ?: default,
            )
        }
        runCatching {
            store.saveSelectedDeviceName(device.deviceName.orEmpty().ifBlank { device.location.orEmpty() })
        }
    }

    fun pickModel(modelCode: String) {
        val s = _state.value
        // 支付确认中/待启动时锁住模式与设备，避免中途切换导致自动启动落到错误的机器上
        if (s.busy || s.payChecking || s.pendingStart) return
        if (s.modes.none { it.modelCode == modelCode }) return
        _state.update { it.copy(selectedModel = modelCode, message = null) }
    }

    /**
     * 下单 + 余额支付。
     *
     * 两步分开做是刻意的：先 create 拿到 orderNo（此时只预占设备、不扣钱），
     * create 成功后才调 pay。任一步失败都会把已拿到的 orderNo 留给用户，便于到原 App 续付。
     */
    /**
     * 下单 + 支付。
     *
     * @param channel -1=钱包余额（原 App 默认）  0=微信直付  1=支付宝直付
     *
     * 用户要的是「立即支付直接选微信/支付宝」，不用先充值到钱包。
     *
     *   "0"=微信  "1"=支付宝  "16"=全民付  "3"=钱包余额/零钱
     * 微信/支付宝支付时服务端返回 data.payData（微信 JSON / 支付宝 orderString），
     * 直接唤起即可，钱付给学校商户，不进悠生活钱包。
     */
    /** 最近一次传入的 Activity（弱引用，防泄漏）；支付轮询回调拉回前台时用 */
    private var lastActivityRef: java.lang.ref.WeakReference<android.app.Activity>? = null
    private fun rememberActivity(a: android.app.Activity?) { if (a != null) lastActivityRef = java.lang.ref.WeakReference(a) }
    private fun peekActivity(): android.app.Activity? = lastActivityRef?.get()?.takeIf { !it.isFinishing && !it.isDestroyed }

    fun orderAndPay(channel: Int = -1, activity: android.app.Activity? = null) {
        val s = _state.value
        val device = s.device ?: return message(I18n.t(R.string.i18n_1238))
        val mode = s.mode ?: return message(I18n.t(R.string.i18n_1239))
        // 防止重复下单/重复扣款：正在处理、正在查单或已支付待启动时都不允许再发起一笔
        if (s.busy) return
        if (s.pendingStart) return message(I18n.t(R.string.i18n_1262))
        if (s.payChecking) return message(I18n.t(R.string.i18n_1263))
        // 同步互斥门：校验与 runAction 之间不再留窗口
        if (!payGate.compareAndSet(false, true)) return
        try {
        // 未支付订单重试：设备「待支付」时优先复用本机保留的同一订单继续支付（最多 3 次）；
        // 本机没有可复用的订单（换了模式/换了设备/订单丢失）时按官方行为直接再下一笔，
        // 用户支付哪一笔就用哪一笔启动，不再拦着换模式重新下单。
        val waitPay = device.state == WasherState.WAIT_PAY
        val storedUnpaid = runCatching { store.unpaidOrder() }.getOrNull()
        val retryOrder = if (waitPay && storedUnpaid != null && storedUnpaid.second == device.imei &&
            store.unpaidMode(storedUnpaid.first) == mode.modelCode) storedUnpaid.first else ""
        if (waitPay && retryOrder.isNotBlank()) {
            val tried = runCatching { store.unpaidAttempts(retryOrder) }.getOrDefault(0)
            if (tried >= MAX_PAY_RETRY) return message(I18n.tri(
                "支付未成功已尝试 3 次，订单超时后设备会自动释放，请稍后刷新再试",
                "Payment failed after 3 tries; the order will expire soon. Refresh later.",
                "ชำระเงินไม่สำเร็จ 3 ครั้ง ออเดอร์จะหมดอายุเร็ว ๆ นี้ โปรดรีเฟรชภายหลัง",
            ))
        } else if (!waitPay && !device.available) {
            return message("设备当前${device.stateName}，无法下单")
        }
        if (mode.price <= 0.0) {
            startFreeWash(activity)
            return
        }
        if (channel < 0 && (s.user?.total ?: 0.0) < mode.price) {
            return message(I18n.t(R.string.i18n_1264).format(s.user?.total ?: 0.0))
        }
        if (channel >= 0 && activity == null) return message(I18n.t(R.string.i18n_1265))
        rememberActivity(activity)
        val deviceName = device.deviceName.ifBlank { device.location }
        val minutes = mode.workMinute.takeIf { it > 0 } ?: 30
        // 设备对象里的 isBluetooth 只作最后兜底，下单接口按固定非蓝牙流程处理
        val bleCapable = device.isBluetooth
        val imei = device.imei
        val flowId = "washer-" + System.currentTimeMillis()
        payFlowId = flowId
        Log.event(
            "WasherPay",
            "order_and_pay_start",
            "flowId" to flowId,
            "channel" to channel,
            "device" to deviceName,
            "imei" to imei,
            "mode" to mode.modelCode,
            "price" to mode.price,
        )
        runAction {
            val currentToken = token
            val orderNo = if (retryOrder.isNotBlank()) retryOrder else withContext(Dispatchers.IO) {
                // 付费后由服务端下发启动，下单接口固定按非蓝牙流程处理。
                api.createOrder(currentToken, imei, mode.modelCode, isBluetooth = false)
            }
            if (orderNo.isBlank()) throw java.io.IOException(I18n.t(R.string.i18n_1266))
            _state.update { it.copy(orderNo = orderNo) }
            Log.event(
                "WasherPay", "order_created",
                "flowId" to flowId, "channel" to channel, "orderNo" to orderNo,
                "retry" to retryOrder.isNotBlank(),
            )
            // 外部收银台（微信/支付宝）下单后先记为未支付订单，用户取消/切走回来后还能继续支付同一笔
            if (channel >= 0) runCatching { store.saveUnpaidOrder(orderNo, imei, mode.modelCode) }

            if (channel < 0) {
                // 查单若暂时还是 0（刚扣款尚未同步），不直接判失败，转入轮询继续确认，
                // 避免钱已扣却提示“未成功”。
                withContext(Dispatchers.IO) { api.payOrder(currentToken, orderNo, payWay = "3") }
                val payState = queryPayState(orderNo)
                if (payState == 1) {
                    afterPaymentConfirmed(orderNo, imei, deviceName, minutes, bleCapable)
                } else {
                    _state.update { it.copy(payChecking = true, pendingStart = false, message = I18n.t(R.string.i18n_1267)) }
                    pollPayResult(orderNo, channel, imei, deviceName, minutes, bleCapable)
                }
            } else {
                // 微信/支付宝：拿 payData 唤起收银台
                val payDataObj = withContext(Dispatchers.IO) {
                    api.payOrder(currentToken, orderNo, payWay = channel.toString())
                }
                val rawPayData = payDataObj?.opt("payData")
                val payData = when (rawPayData) {
                    is String -> rawPayData
                    is JSONObject -> rawPayData.toString()
                    else -> ""
                }
                if (channel == 0) {
                    val dj = runCatching { JSONObject(payData) }.getOrNull()
                    Log.event(
                        "WasherPay",
                        "wechat_prepay_ok",
                        "flowId" to flowId,
                        "orderNo" to orderNo,
                        "appid" to dj?.optString("appid"),
                        "partnerid" to dj?.optString("partnerid").orEmpty().ifBlank { dj?.optString("mchid").orEmpty() },
                        "prepayidPrefix" to dj?.optString("prepayid").orEmpty().take(12),
                        "package" to dj?.optString("package"),
                        "signLen" to dj?.optString("sign").orEmpty().length,
                        "timeStamp" to dj?.optString("timestamp"),
                    )
                } else {
                    Log.event("WasherPay", "pay_order_resp", "flowId" to flowId, "orderNo" to orderNo, "channel" to channel, "payDataLen" to payData.length)
                }
                if (payData.isBlank()) throw java.io.IOException(I18n.t(R.string.i18n_1268))
                var launched = false
                var launchError: String? = null
                if (channel == 0) {
                    val hasWasherHost = runCatching {
                        getApplication<Application>().packageManager.getPackageInfo(
                            com.fengshao.school.data.pay.WxPayLauncher.HOST_PKG_WASHER, 0,
                        )
                        true
                    }.getOrDefault(false)
                    Log.event(
                        "WasherPay",
                        "wechat_host_check",
                        "flowId" to flowId,
                        "orderNo" to orderNo,
                        "hasWasherHost" to hasWasherHost,
                        "actualPkg" to getApplication<Application>().packageName,
                    )
                    if (!hasWasherHost) {
                        // 微信支付依赖已安装的完美校园客户端，未安装时提前提示
                        launchError = I18n.t(R.string.i18n_1269)
                    } else {
                        // 微信：只发 intent，很快，主线程即可
                        launched = withContext(Dispatchers.Main) {
                            val json = runCatching { JSONObject(payData) }.getOrElse { throw java.io.IOException(I18n.t(R.string.i18n_1268)) }
                            val p = com.fengshao.school.data.pay.WxPayLauncher.WxPayParams(
                                appId = json.optString("appid"),
                                partnerId = json.optString("partnerid").ifBlank { json.optString("mchid") },
                                prepayId = json.optString("prepayid"),
                                nonceStr = json.optString("nonceStr").ifBlank { json.optString("noncestr") },
                                timeStamp = json.optString("timestamp"),
                                packageValue = json.optString("package", "Sign=WXPay"),
                                sign = json.optString("sign"),
                            )
                            com.fengshao.school.data.pay.WxPayLauncher.launch(
                                activity!!, p, com.fengshao.school.data.pay.WxPayLauncher.HOST_PKG_WASHER,
                                flowId = flowId,
                            )
                        }
                        Log.event(
                            "WasherPay",
                            "wechat_launch_result",
                            "flowId" to flowId,
                            "orderNo" to orderNo,
                            "launched" to launched,
                            "launchError" to launchError,
                        )
                        if (!launched) launchError = I18n.t(R.string.i18n_1270)
                    }
                } else {
                    if (!com.fengshao.school.data.pay.AlipayLauncher.hasAlipay(getApplication())) {
                        launchError = I18n.t(R.string.i18n_1271)
                    } else {
                        // 支付宝：payV2 是阻塞调用，必须在 IO 线程；放主线程会卡死/闪退
                        val outcome = withContext(Dispatchers.IO) {
                            runCatching {
                                com.fengshao.school.data.pay.AlipayLauncher.payDetailed(activity!!, payData)
                            }.getOrNull()
                        }
                        val status = outcome?.status
                        if (status == com.fengshao.school.data.pay.AlipayLauncher.RESULT_SUCCESS ||
                            status == com.fengshao.school.data.pay.AlipayLauncher.RESULT_PROCESSING
                        ) {
                            launched = true
                        } else {
                            launchError = outcome?.let { com.fengshao.school.data.pay.AlipayLauncher.describe(it) }
                                ?: I18n.t(R.string.i18n_0054)
                        }
                    }
                }
                if (launched) {
                    _state.update {
                        it.copy(
                            pendingStart = false,
                            payChecking = true,
                            message = "已唤起${if (channel == 0) "微信" else "支付宝"}，正在确认支付结果…",
                        )
                    }
                    pollPayResult(orderNo, channel, imei, deviceName, minutes, bleCapable)
                } else {
                    // 未支付成功（取消/切走/调起失败）：计入失败次数，3 次以内允许再点一次继续支付同一订单
                    val attempts = runCatching { store.bumpUnpaidAttempts(orderNo) }.getOrDefault(0)
                    val remain = (MAX_PAY_RETRY - attempts).coerceAtLeast(0)
                    val base = launchError ?: I18n.t(R.string.i18n_1272)
                    val msg = if (remain > 0) base else I18n.tri(
                        "支付未成功（已尝试 3 次），设备未支付暂不可用；订单超时后会自动释放，请稍后刷新再试",
                        "Payment failed after 3 tries. The order will expire and release the device — refresh later.",
                        "ชำระเงินไม่สำเร็จ 3 ครั้ง อุปกรณ์จะว่างเมื่อคำสั่งซื้อหมดอายุ กรุณารีเฟรชภายหลัง",
                    )
                    _state.update {
                        it.copy(
                            pendingStart = false, payChecking = false,
                            message = msg, error = true, payFailAttempts = attempts,
                        )
                    }
                    Log.event("WasherPay", "pay_failed_attempt", "flowId" to flowId, "orderNo" to orderNo, "attempts" to attempts)
                    toastBottom(if (remain > 0) base else msg)
                }
            }
            // 刷新余额与设备状态
            val user = withContext(Dispatchers.IO) { runCatching { api.userInfo(currentToken) }.getOrNull() }
            val remote = withContext(Dispatchers.IO) { runCatching { api.devices(currentToken) }.getOrNull() }
            _state.update { it.copy(user = user ?: it.user, devices = remote?.let { r -> mergeDevices(r) } ?: it.devices) }
        }
        } finally { payGate.set(false) }
    }

    // ---------------- 洗衣历史清单 ----------------

    /**
     * 打开历史清单并拉取（`POST /washer/order/list`）。
     * 拉取失败不阻塞界面：弹窗照常打开，错误写在 historyError 里可重试。
     */
    fun openHistory() {
        _state.update { it.copy(historyDialog = true) }
        loadHistory()
    }

    fun closeHistory() = _state.update { it.copy(historyDialog = false, historyError = "") }

    fun loadHistory() {
        if (_state.value.historyLoading) return
        if (!_state.value.loggedIn) {
            _state.update { it.copy(historyError = I18n.t(R.string.i18n_1274)) }
            return
        }
        _state.update { it.copy(historyLoading = true, historyError = "") }
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching { api.orderList(token, pageNum = 1, pageSize = 20) }
            }
            _state.update {
                it.copy(
                    historyLoading = false,
                    historyItems = r.getOrDefault(emptyList()),
                    historyError = r.exceptionOrNull()?.let { e -> e.message ?: I18n.t(R.string.i18n_1275) } ?: "",
                )
            }
        }
    }

    // ---------------- 添加/移除设备 ----------------

    fun openAddDevice() = _state.update { it.copy(addDeviceDialog = true, addDeviceCode = "") }

    fun closeAddDevice() = _state.update { it.copy(addDeviceDialog = false) }

    fun openRemoveDevice() = _state.update { it.copy(removeDeviceDialog = true, message = null) }

    fun closeRemoveDevice() = _state.update { it.copy(removeDeviceDialog = false) }

    /** 从本机列表移除一台设备：记入隐藏集合，刷新/重启后不再出现；若移除的是当前选中设备则切到第一台 */
    fun removeDevice(imei: String) {
        val s = _state.value
        if (s.busy || s.payChecking || s.pendingStart) return
        val dev = s.devices.firstOrNull { it.imei == imei } ?: return
        if (dev.state == WasherState.WORKING || dev.state == WasherState.CLEANING) {
            toastBottom("设备正在运行，暂不能移除")
            return
        }
        store.addRemovedImei(imei)
        store.removeAddedDevice(imei)
        // 待支付设备移除时同步清掉本机保留的未支付订单，避免留下孤儿记录
        if (dev.state == WasherState.WAIT_PAY) {
            runCatching { store.clearUnpaidOrder() }
        }
        // 该设备落盘的未支付/待启动订单一并清掉，避免留孤儿订单（重加设备前无法恢复也无法释放）
        runCatching { store.unpaidOrder() }.getOrNull()?.let { (no, dev) ->
            if (dev == imei) runCatching { store.clearUnpaidOrder() }
        }
        runCatching { store.pendingOrder() }.getOrNull()?.let { (no, dev) ->
            if (dev == imei) runCatching { store.clearPendingOrder() }
        }
        val remaining = s.devices.filter { it.imei != imei }
        val changed = s.selectedImei == imei
        val newSelected = if (changed) remaining.firstOrNull()?.imei.orEmpty() else s.selectedImei
        store.saveSelectedImei(newSelected)
        runCatching {
            val sel = remaining.firstOrNull { it.imei == newSelected }
            store.saveSelectedDeviceName(sel?.deviceName.orEmpty().ifBlank { sel?.location.orEmpty() })
        }
        _state.update {
            it.copy(
                devices = remaining,
                selectedImei = newSelected,
                modes = if (changed) emptyList() else it.modes,
                selectedModel = if (changed) "" else it.selectedModel,
                orderNo = if (changed) "" else it.orderNo,
                removeDeviceDialog = if (remaining.isEmpty()) false else it.removeDeviceDialog,
                message = "已移除设备 ${dev.deviceName.ifBlank { dev.imei }}",
                error = false,
            )
        }
        toastBottom("已移除设备 ${dev.deviceName.ifBlank { dev.imei }}")
        if (changed && newSelected.isNotBlank()) {
            runAction { loadModes(newSelected) }
        }
    }


    fun setAddDeviceCode(v: String) = _state.update {
        // 设备编码固定 6 位纯数字，超出直接截断
        it.copy(addDeviceCode = v.filter { c -> c.isDigit() }.take(6))
    }

    /**
     * 用机身编码查询并添加设备（原 App 的「输入编码」方式，不是靠近识别）。
     *
     * 失败时**顶部 Toast 明确提示**（如"没找到该设备"），不再静默失败——
     * 之前抛给 runAction 只写底部 message，用户容易以为"刷新一下就没了"。
     */
    fun submitAddDevice() {
        val code = _state.value.addDeviceCode.trim()
        if (code.length != 6) {
            toastBottom(I18n.t(R.string.i18n_1276))
            return
        }
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, message = null, error = false) }
        viewModelScope.launch {
            try {
                val currentToken = token
                val dev = withContext(Dispatchers.IO) { api.inputCode(currentToken, code) }
                    ?: throw java.io.IOException("没找到编码为 $code 的洗衣机，请核对机盖上的编码")
                // 再次添加视为恢复：取消此前的本地移除标记，并持久化手动添加的设备
                store.removeRemovedImei(dev.imei)
                store.saveAddedDevice(dev)
                store.saveSelectedImei(dev.imei)
                store.saveSelectedDeviceName(dev.deviceName.ifBlank { dev.location })
                val merged = _state.value.devices.filter { it.imei != dev.imei } + dev
                _state.update {
                    it.copy(
                        devices = merged, selectedImei = dev.imei,
                        modes = emptyList(), selectedModel = "",
                        addDeviceDialog = false, addDeviceCode = "",
                        message = "已添加设备 ${dev.deviceName.ifBlank { code }}（${dev.stateName}）",
                    )
                }
                loadModes(dev.imei)
                toastBottom("已添加设备 ${dev.deviceName.ifBlank { code }}")
            } catch (e: Exception) {
                val msg = e.message ?: I18n.t(R.string.i18n_1277)
                _state.update { it.copy(message = msg, error = true) }
                toastBottom(msg)
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    /** 轮询支付结果（外部唤起拿不到 SDK 回调，只能查单）：成功即提示并等服务端自动启动；60 秒仍 0 则保留订单号可手动再查。 */
    private fun pollPayResult(
        orderNo: String,
        channel: Int,
        imei: String,
        deviceName: String,
        minutes: Int,
        bleCapable: Boolean,
    ) {
        cancelPayPoll()
        val fid = payFlowId.ifBlank { orderNo }
        Log.event("WasherPay", "poll_start", "flowId" to fid, "orderNo" to orderNo, "channel" to channel)
        payPollJob = viewModelScope.launch {
            val startToken = token
            var waited = 0
            while (waited < 60) {
                delay(2000)
                waited += 2
                if (token.isBlank() || token != startToken) return@launch // 切号后立即停止，避免旧订单串号查单
                if (queryPayState(orderNo) == 1) {
                    Log.event("WasherPay", "poll_paid", "flowId" to fid, "orderNo" to orderNo, "waitedSec" to waited)
                    onPaySuccess(orderNo, imei, deviceName, minutes, bleCapable)
                    return@launch
                }
            }
            Log.event("WasherPay", "poll_timeout", "flowId" to fid, "orderNo" to orderNo, "channel" to channel)
            val attempts = runCatching { store.bumpUnpaidAttempts(orderNo) }.getOrDefault(0)
            val remain = (MAX_PAY_RETRY - attempts).coerceAtLeast(0)
            val msg = if (remain > 0) I18n.t(R.string.i18n_1278) else I18n.tri(
                "支付未成功（已尝试 3 次），设备未支付暂不可用；订单超时后会自动释放，请稍后刷新再试",
                "Payment not completed after 3 attempts. The device stays unavailable for now; the order will expire and release it — refresh later.",
                "ชำระเงินไม่สำเร็จ 3 ครั้ง อุปกรณ์จะว่างเมื่อคำสั่งซื้อหมดอายุ กรุณารีเฟรชภายหลัง",
            )
            _state.update {
                it.copy(
                    payChecking = false,
                    pendingStart = false,
                    message = msg,
                    error = true,
                    payFailAttempts = attempts,
                )
            }
            toastBottom(if (remain > 0) I18n.t(R.string.i18n_1279) else msg)
        }
    }

    /** 用户手动点「我已完成支付」：立刻密集查 6 次 */
    fun recheckPay() {
        val s = _state.value
        val orderNo = s.orderNo
        if (orderNo.isBlank()) return
        if (s.payChecking) return
        // 优先用落盘订单绑定的 imei，防止支付期间切换设备后把启动指令发错设备
        val storedOrder = runCatching { store.unpaidOrder() }.getOrNull()
            ?: runCatching { store.pendingOrder() }.getOrNull()
        val imei = storedOrder?.takeIf { it.first == orderNo && it.second.isNotBlank() }?.second
            ?: s.selectedImei.ifBlank { s.device?.imei ?: "" }
        val dev = s.devices.firstOrNull { it.imei == imei }
        val deviceName = dev?.deviceName.orEmpty().ifBlank { dev?.location.orEmpty() }
            .ifBlank { s.device?.deviceName.orEmpty().ifBlank { s.device?.location.orEmpty() } }
        val minutes = s.mode?.workMinute?.takeIf { it > 0 } ?: 30
        val bleCapable = s.device?.isBluetooth == true
        _state.update { it.copy(payChecking = true, message = I18n.t(R.string.i18n_1280)) }
        cancelPayPoll()
        val fid = payFlowId.ifBlank { orderNo }
        Log.event("WasherPay", "recheck_start", "flowId" to fid, "orderNo" to orderNo)
        payPollJob = viewModelScope.launch {
            val startToken = token
            repeat(6) {
                delay(1500)
                if (token.isBlank() || token != startToken) return@launch
                if (queryPayState(orderNo) == 1) {
                    Log.event("WasherPay", "recheck_paid", "flowId" to fid, "orderNo" to orderNo)
                    onPaySuccess(orderNo, imei, deviceName, minutes, bleCapable)
                    return@launch
                }
            }
            Log.event("WasherPay", "recheck_unpaid", "flowId" to fid, "orderNo" to orderNo)
            _state.update {
                it.copy(payChecking = false, message = I18n.t(R.string.i18n_1281), error = true)
            }
            toastBottom(I18n.t(R.string.i18n_1282))
        }
    }

    private suspend fun queryPayState(orderNo: String): Int {
        val d = withContext(Dispatchers.IO) { runCatching { api.orderState(token, orderNo) }.getOrNull() }
        return d?.optInt("payState", -1) ?: -1
    }

    private fun onPaySuccess(
        orderNo: String,
        imei: String,
        deviceName: String,
        minutes: Int,
        bleCapable: Boolean,
    ) {
        runCatching { store.clearUnpaidOrder() }
        _state.update { it.copy(payChecking = false, pendingStart = true, payFailAttempts = 0, message = I18n.t(R.string.i18n_1283)) }
        // 支付已确认：先把订单落盘，杀 App 后重开还能点「立即启动」补发 /operate/start
        runCatching { store.savePendingOrder(orderNo, imei) }
        toastBottom(I18n.t(R.string.i18n_0049))
        // 所以"付完自动回来"只能靠自己：查到已支付 → 主动把 App 拉回前台。
        // 用户此时人还在微信收银台里，不拉回来就看不到倒计时页。
        peekActivity()?.let {
            runCatching {
                com.fengshao.school.data.pay.BringToForeground.bring(
                    it, com.fengshao.school.MainActivity::class.java,
                )
            }
        }
        afterPaymentConfirmed(orderNo, imei, deviceName, minutes, bleCapable)
    }

        /** 支付确认后进入启动流程：先等订单/设备进入运行态，未进入才调启动接口兜底，最后 BLE 兜底。 */
    private fun afterPaymentConfirmed(
        orderNo: String,
        imei: String,
        deviceName: String,
        minutes: Int,
        bleCapable: Boolean,
    ) {
        // 固定使用确认支付时的 token：切号/登出后旧协程立即取消，且所有请求仍带旧 token，不会错绑到新账号
        val flowToken = token
        startJob = viewModelScope.launch {
            try {
                confirmAndStart(orderNo, imei, deviceName, minutes, bleCapable, authToken = flowToken)
                val remote = withContext(Dispatchers.IO) {
                    runCatching { api.devices(flowToken) }.getOrNull()
                }
                if (token != flowToken) return@launch
                _state.update { it.copy(devices = remote?.let { r -> mergeDevices(r) } ?: it.devices) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (token != flowToken) return@launch
                settleStartFailure(orderNo, imei, authToken = flowToken)
                _state.update {
                    val stillPending = it.pendingStart
                    it.copy(
                        pendingStart = stillPending,
                        payChecking = false,
                        message = if (stillPending) {
                            "支付成功，但启动未确认：${e.message}；请点「立即启动」重试"
                        } else {
                            I18n.tri(
                                "这张订单已完结（机器可能已洗过），可直接重新下单",
                                "This order has ended; you can place a new one",
                                "ออเดอร์นี้สิ้นสุดแล้ว สามารถสั่งใหม่ได้",
                            )
                        },
                        error = true,
                    )
                }
            }
        }
    }

    /**
     * 启动失败的出口：查一次订单状态，若订单已完结/取消/关闭（如机器早已洗过、用户几小时后才重开 App）
     * 就清掉落盘的待启动订单并复位 pendingStart；仍处于已支付待启动则保留，让用户可继续点「立即启动」重试。
     */
    private suspend fun settleStartFailure(orderNo: String, imei: String, authToken: String = token) {
        if (orderNo.isBlank()) return
        val d = withContext(Dispatchers.IO) { runCatching { api.orderState(authToken, orderNo) }.getOrNull() } ?: return
        if (orderLooksRunning(d)) return
        val name = d.optString("orderStateName")
        val st = d.optInt("state", -1)
        val payState = d.optInt("payState", -1)
        val nameFinished = listOf("完成", "结束", "取消", "关闭", "失效", "退款").any { name.contains(it) }
        // 已支付但既非工作中(1)也非待启动(0)的未知终态，同样视为已完结
        val stateFinished = payState == 1 && st != 0 && st != 1
        if (nameFinished || stateFinished) {
            runCatching { store.clearPendingOrder() }
            _state.update { it.copy(pendingStart = false, payChecking = false) }
        }
    }

    /** 订单已支付或运行中：state=1 / orderStateName=工作中；设备 working 态同样算已启动 */
    private fun orderLooksRunning(d: JSONObject?): Boolean {
        if (d == null) return false
        val st = d.optInt("state", -1)
        val name = d.optString("orderStateName")
        return st == 1 || name.contains("工作") || name.contains("运行") || name.contains("使用中")
    }

    private suspend fun waitUntilRunning(
        orderNo: String,
        imei: String,
        attempts: Int,
        gapMs: Long = 1500,
        authToken: String = token,
    ): Boolean {
        repeat(attempts) { i ->
            if (i > 0) delay(gapMs)
            if (orderNo.isNotBlank()) {
                val ord = withContext(Dispatchers.IO) { runCatching { api.orderState(authToken, orderNo) }.getOrNull() }
                if (orderLooksRunning(ord)) return true
            }
            val dev = withContext(Dispatchers.IO) {
                runCatching { api.devices(authToken).firstOrNull { it.imei == imei } }.getOrNull()
            }
            if (dev != null && (dev.state == WasherState.WORKING || dev.state == WasherState.CLEANING)) return true
        }
        return false
    }

    /** 启动并确认真正进入运行态后才清 pendingStart、开倒计时 */
    private suspend fun confirmAndStart(
        orderNo: String,
        imei: String,
        deviceName: String,
        minutes: Int,
        bleCapable: Boolean,
        authToken: String = token,
    ) {
        // 先等服务端自动下发（最多约 6 秒），避免抢在自动启动指令前调 /operate/start
        var running = waitUntilRunning(orderNo, imei, attempts = 5, authToken = authToken)
        if (!running) {
            Log.i("WasherFlow", "order not running yet, fallback /operate/start imei=$imei")
            runCatching { withContext(Dispatchers.IO) { api.startDevice(authToken, imei) } }
            running = waitUntilRunning(orderNo, imei, attempts = 6, authToken = authToken)
        }
        if (!running && bleCapable) {
            Log.i("WasherFlow", "still not running, fallback BLE imei=$imei")
            if (startByBle(imei, orderNo, deviceName, authToken)) {
                running = waitUntilRunning(orderNo, imei, attempts = 6, authToken = authToken)
            }
        }
        if (!running) throw java.io.IOException(I18n.t(R.string.i18n_1287))
        runCatching { store.clearPendingOrder() }
        _state.update { it.copy(pendingStart = false, message = I18n.t(R.string.i18n_1288)) }
        // 能用服务端 endTime 校准就用真实剩余时间开局
        val remaining = withContext(Dispatchers.IO) {
            runCatching { api.workingDetail(authToken, imei) }.getOrNull()?.let { extractRemainingSeconds(it) }
        }
        startWashCountdown(
            deviceName, minutes, imei, initialSeconds = remaining,
            modeName = _state.value.mode?.modelName.orEmpty(),
        )
    }

    /** 底部 Toast（轻提示，不打断操作） */
    private fun toastBottom(msg: String) {
        Log.i("WasherUi", "toast: $msg")
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            runCatching {
                android.widget.Toast.makeText(getApplication(), msg, android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    /**
     * 免费桶自洁：调独立操作接口 `/washer/operate/clean`，**不下单、不支付**。
     * （用 /order/create + /order/pay 必然失败：0 元订单任何渠道都付不了）
     */
    fun startFreeWash(activity: android.app.Activity? = null) {
        val s = _state.value
        val device = s.device ?: return message(I18n.t(R.string.i18n_1238))
        val mode = s.mode ?: return message(I18n.t(R.string.i18n_1239))
        if (!device.available) return message("设备当前${device.stateName}，无法启动")
        val deviceName = device.deviceName.ifBlank { device.location }
        // 桶自洁固定约 3 分钟；服务端 workMinute 对自洁模式有时给 1，直接拿来开局会变成 1 分钟
        val minutes = maxOf(mode.workMinute.takeIf { it > 0 } ?: 3, 3)
        runAction {
            val currentToken = token
            val resp = withContext(Dispatchers.IO) { api.cleanWasher(currentToken, device.imei, 0) }
            Log.event(
                "WasherFlow", "clean_started",
                "imei" to device.imei, "device" to deviceName, "mode" to mode.modelCode,
                "modeName" to mode.modelName, "workMinute" to mode.workMinute, "minutes" to minutes,
            )
            Log.i("WasherFlow", "cleanWasher -> $resp")
            _state.update { it.copy(pendingStart = false, message = "已启动${mode.modelName}，设备开始运行") }
            startWashCountdown(deviceName, minutes, device.imei, localMode = true, modeName = mode.modelName)
            toastBottom(I18n.t(R.string.i18n_1289))
            val remote = withContext(Dispatchers.IO) { runCatching { api.devices(currentToken) }.getOrNull() }
            _state.update { it.copy(devices = remote?.let { r -> mergeDevices(r) } ?: it.devices) }
        }
    }

    /**
     * 蓝牙启动：连接设备后按服务端下发的指令启动。
     * 返回 true 表示已写入启动帧。
     */
    private suspend fun startByBle(imei: String, orderNo: String, deviceName: String, authToken: String = token): Boolean {
        val ble = com.fengshao.school.data.washer.WasherBle(getApplication())
        try {
            if (!ble.connect(deviceName)) { Log.w("WasherBleFlow", "连接失败 $deviceName"); return false }
            ble.awaitNotify()
            // 设备帧回调：按 code 走服务端握手
            var step1Command: String? = null
            val done = CompletableDeferred<Boolean>()
            ble.onFrame = { code, frameHex ->
                viewModelScope.launch(Dispatchers.IO) {
                    try {
                        when (code) {
                            1 -> {
                                val cmd = api.bleStep1(authToken, ble.getAppRandomNumber(), frameHex, imei)
                                Log.i("WasherBleFlow", "step1 cmd=$cmd")
                                if (!cmd.isNullOrBlank()) {
                                    step1Command = cmd
                                    ble.write(com.fengshao.school.data.washer.WasherBle.hexToBytes(cmd))
                                }
                            }
                            2 -> {
                                val cmd = api.bleStep2(authToken, step1Command.orEmpty(), imei)
                                Log.i("WasherBleFlow", "step2 cmd=$cmd")
                                if (!cmd.isNullOrBlank()) {
                                    ble.write(com.fengshao.school.data.washer.WasherBle.hexToBytes(cmd))
                                    // 握手完成 → 取启动指令并写入
                                    val start = api.bleStartCommand(authToken, orderNo)
                                    Log.i("WasherBleFlow", "startCommand=$start")
                                    if (!start.isNullOrBlank()) {
                                        ble.write(com.fengshao.school.data.washer.WasherBle.hexToBytes(start))
                                        if (!done.isCompleted) done.complete(true)
                                    } else if (!done.isCompleted) done.complete(false)
                                } else if (!done.isCompleted) done.complete(false)
                            }
                        }
                    } catch (e: Exception) {
                        Log.e("WasherBleFlow", "握手异常", e)
                        if (!done.isCompleted) done.complete(false)
                    }
                }
            }
            ble.sendConnectFrame()
            val ok = withTimeoutOrNull(20000) { done.await() } ?: false
            return ok
        } catch (e: Exception) {
            Log.e("WasherBleFlow", "BLE 启动异常", e)
            return false
        } finally {
            runCatching { ble.close() }
        }
    }

        /** 立即启动设备：用户手动触发 /washer/operate/start（body 只有 imei）。 */
    fun startNow() {
        val s = _state.value
        if (s.busy || s.payChecking) return // 支付确认窗口内不允许再触发启动
        val imei = s.selectedImei.ifBlank { s.device?.imei ?: "" }
        if (imei.isBlank()) return message(I18n.t(R.string.i18n_1238))
        val deviceName = s.device?.deviceName.orEmpty().ifBlank { s.device?.location.orEmpty() }
        val minutes = s.mode?.workMinute?.takeIf { it > 0 } ?: 30
        val bleCapable = s.device?.isBluetooth == true
        val orderNo = s.orderNo
        runAction {
            try {
                confirmAndStart(orderNo, imei, deviceName, minutes, bleCapable)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                settleStartFailure(orderNo, imei)
                if (_state.value.pendingStart) throw e
                // 订单已完结：已清盘复位，直接提示重新下单，不把错误抛给通用 catch 覆盖文案
                _state.update {
                    it.copy(
                        message = I18n.tri(
                            "这张订单已完结（机器可能已洗过），可直接重新下单",
                            "This order has ended; you can place a new one",
                            "ออเดอร์นี้สิ้นสุดแล้ว สามารถสั่งใหม่ได้",
                        ),
                        error = true,
                    )
                }
                return@runAction
            }
            val remote = withContext(Dispatchers.IO) { runCatching { api.devices(token) }.getOrNull() }
            _state.update { it.copy(devices = remote?.let { r -> mergeDevices(r) } ?: it.devices) }
        }
    }

    // ---------------- 钱包充值（微信 / 支付宝） ----------------

    fun toggleRecharge() {
        _state.update { it.copy(rechargePanel = !it.rechargePanel) }
        if (!_state.value.rechargePanel) return
        if (token.isBlank()) return
        runAction {
            val u = withContext(Dispatchers.IO) { runCatching { api.userInfo(token) }.getOrNull() }
            if (u != null) _state.update { it.copy(balanceYuan = u.total, user = u) }
        }
    }

    fun setRechargeAmount(v: String) {
        val out = com.fengshao.school.data.local.InputSanitizers.sanitizeAmount(v, 6)
        _state.update { it.copy(rechargeAmount = out) }
    }

        /** 发起钱包充值。@param channel 0=微信 1=支付宝 */
    fun recharge(channel: Int, activity: android.app.Activity?) {
        val s = _state.value
        if (s.recharging) return
        if (!com.fengshao.school.data.local.InputSanitizers.isValidAmount(s.rechargeAmount)) {
            return message(I18n.t(R.string.i18n_0268))
        }
        val amount = s.rechargeAmount.toDoubleOrNull()
        if (amount == null || amount <= 0) return message(I18n.t(R.string.i18n_0268))
        if (amount > 2000.0) return message(I18n.tri("充值金额不能超过 2000 元", "Amount cannot exceed 2000", "จำนวนเงินต้องไม่เกิน 2000"))
        if (activity == null) return message(I18n.t(R.string.i18n_1265))
        rememberActivity(activity)
        val flowId = "recharge-" + System.currentTimeMillis()
        Log.event("WasherPay", "recharge_start", "flowId" to flowId, "channel" to channel, "amount" to amount)
        _state.update { it.copy(recharging = true, message = null) }
        viewModelScope.launch {
            try {
                val currentToken = token
                val created = withContext(Dispatchers.IO) { api.createChargeOrder(currentToken, amount) }
                val orderNo = created?.optString("orderNumber").orEmpty()
                if (orderNo.isBlank()) throw java.io.IOException(I18n.t(R.string.i18n_1292))
                Log.event("WasherPay", "recharge_order_created", "flowId" to flowId, "channel" to channel, "orderNo" to orderNo)

                // ── 钱包（余额）支付：payWay=3，服务端直接扣钱包，无收银台 ──
                // 弹窗里根本不显示余额项（余额 >= 价格才出现），所以先查一次余额再发。
                if (channel == 3) {
                    val before = s.balanceYuan
                    val resp = withContext(Dispatchers.IO) {
                        api.payChargeOrder(currentToken, orderNo, payWay = 3)
                    }
                    val codeOk = resp?.optInt("code", -1) == 1
                    if (!codeOk) {
                        val msg = resp?.optString("message").orEmpty()
                        throw java.io.IOException(msg.ifBlank { I18n.t(R.string.i18n_1293) })
                    }
                    // 扣款成功 → 立即刷新余额并展示，无需轮询
                    val u = withContext(Dispatchers.IO) {
                        runCatching { api.userInfo(currentToken) }.getOrNull()
                    }
                    _state.update {
                        it.copy(
                            recharging = false,
                            user = u ?: it.user,
                            balanceYuan = u?.total ?: before,
                            message = I18n.t(R.string.i18n_1294).format(amount),
                        )
                    }
                    return@launch
                }

                val payDataObj = withContext(Dispatchers.IO) {
                    api.payChargeOrder(currentToken, orderNo, payWay = channel)
                }
                val payData = payDataObj?.optString("payData").orEmpty()
                if (payData.isBlank()) throw java.io.IOException(I18n.t(R.string.i18n_1295))
                if (channel == 0) {
                    val dj = runCatching { org.json.JSONObject(payData) }.getOrNull()
                    Log.event(
                        "WasherPay",
                        "recharge_wechat_prepay_ok",
                        "flowId" to flowId,
                        "orderNo" to orderNo,
                        "appid" to dj?.optString("appid"),
                        "partnerid" to dj?.optString("partnerid").orEmpty().ifBlank { dj?.optString("mchid").orEmpty() },
                        "prepayidPrefix" to dj?.optString("prepayid").orEmpty().take(12),
                        "package" to dj?.optString("package"),
                        "signLen" to dj?.optString("sign").orEmpty().length,
                    )
                } else {
                    Log.event("WasherPay", "recharge_pay_data", "flowId" to flowId, "orderNo" to orderNo, "channel" to channel, "payDataLen" to payData.length)
                }
                var aliStatus: String? = null
                val ok = withContext(Dispatchers.Main) {
                    if (channel == 0) {
                        // 微信：payData 是 {"appid":"wxaca8ed...","prepayid":...}
                        val json = runCatching { org.json.JSONObject(payData) }.getOrElse { throw java.io.IOException(I18n.t(R.string.i18n_1295)) }
                        val p = com.fengshao.school.data.pay.WxPayLauncher.WxPayParams(
                            appId = json.optString("appid"),
                            partnerId = json.optString("partnerid").ifBlank { json.optString("mchid") },
                            prepayId = json.optString("prepayid"),
                            nonceStr = json.optString("nonceStr").ifBlank { json.optString("noncestr") },
                            timeStamp = json.optString("timestamp"),
                            packageValue = json.optString("package", "Sign=WXPay"),
                            sign = json.optString("sign"),
                        )
                        com.fengshao.school.data.pay.WxPayLauncher.launch(
                            activity, p, com.fengshao.school.data.pay.WxPayLauncher.HOST_PKG_WASHER,
                            flowId = flowId,
                        )
                    } else {
                        // 支付宝：payV2 在本应用自己的界面弹收银台，返回 resultStatus。
                        // 9000=成功 —— SDK 有同步回调，不用像微信那样靠轮询猜。
                        val st = com.fengshao.school.data.pay.AlipayLauncher.pay(activity, payData)
                        aliStatus = st
                        st == com.fengshao.school.data.pay.AlipayLauncher.RESULT_SUCCESS ||
                            st == com.fengshao.school.data.pay.AlipayLauncher.RESULT_PROCESSING
                    }
                }
                Log.event("WasherPay", "recharge_launch_result", "flowId" to flowId, "orderNo" to orderNo, "channel" to channel, "ok" to ok, "aliStatus" to aliStatus)
                _state.update {
                    it.copy(
                        recharging = false,
                        message = if (ok) "已唤起${if (channel == 0) "微信" else "支付宝"}，支付成功后将自动返回"
                        else I18n.t(R.string.i18n_1296),
                    )
                }
                // 支付宝 SDK 同步报成功时：用户就在本 App 弹出的收银台里付完，直接刷新展示，
                // 无需轮询（微信没有同步回调，才需要下面的轮询兜底）。
                if (channel == 1 && aliStatus == com.fengshao.school.data.pay.AlipayLauncher.RESULT_SUCCESS) {
                    val u = withContext(Dispatchers.IO) {
                        runCatching { api.userInfo(token) }.getOrNull()
                    }
                    val v = u?.total
                    _state.update {
                        it.copy(
                            user = u ?: it.user,
                            balanceYuan = v ?: it.balanceYuan,
                            message = if (v == null) I18n.t(R.string.i18n_1297) else I18n.t(R.string.i18n_1298).format(v),
                        )
                    }
                    return@launch
                }
                // 微信：充值没有独立订单号可查，用「余额变化」作为支付完成信号：
                // 轮询最多 60s，余额变动 → 拉回前台 + 刷新；超时则提示手动刷新。
                val before = s.balanceYuan ?: 0.0
                val startToken = token // 切号后立即停止，避免用旧账号的余额差误判「到账」
                var detected = false
                var waited = 0
                while (waited < 60) {
                    delay(3000)
                    waited += 3
                    if (token.isBlank() || token != startToken) break
                    val u = withContext(Dispatchers.IO) {
                        runCatching { api.userInfo(token) }.getOrNull()
                    } ?: continue
                    val v = u.total
                    if ((v - before).let { it > 0.001 || it < -0.001 }) {
                        _state.update { it.copy(balanceYuan = v, user = u, message = I18n.t(R.string.i18n_1298).format(v)) }
                        detected = true
                        break
                    }
                }
                if (detected) {
                    peekActivity()?.let {
                        runCatching {
                            com.fengshao.school.data.pay.BringToForeground.bring(
                                it, com.fengshao.school.MainActivity::class.java,
                            )
                        }
                    }
                } else {
                    _state.update { it.copy(message = I18n.t(R.string.i18n_1299), error = true) }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(recharging = false, message = "充值失败：${e.message}", error = true) }
            }
        }
    }

    // ---------------- 洗涤倒计时 ----------------

    /**
     * 启动设备后调用：按模式时长（分钟）开倒计时，到点发通知。
     */
    fun startWashCountdown(
        deviceName: String,
        minutes: Int,
        imei: String = "",
        initialSeconds: Int? = null,
        localMode: Boolean = false,
        modeName: String = "",
    ) {
        val startFrom = (initialSeconds ?: ((minutes.coerceAtLeast(1)) * 60)).coerceAtLeast(0)
        // total 不能小于 initialSeconds，否则进度条会算成负值/提前满格
        val total = maxOf((minutes.coerceAtLeast(1)) * 60, startFrom)
        activeWashImei = imei
        activeWashDeviceName = deviceName
        _state.update { it.copy(runningDevice = deviceName, totalSeconds = total, remainingSeconds = startFrom) }
        // 用绝对结束时刻推算剩余：App 被系统冻结/切后台再回来时，
        // 不会从旧秒数继续慢慢走，而是立即对上真实剩余时间。
        var endAtMs = System.currentTimeMillis() + startFrom * 1000L
        // 到点后允许服务端状态滞后的最长探测窗口：自洁 60 秒，付费模式 3 分钟
        val hardDeadlineMs = endAtMs + (if (localMode) 60_000L else 180_000L)
        val app = getApplication<Application>()
        fun persistActive() {
            if (imei.isBlank()) return
            runCatching {
                store.saveActiveWash(WasherStore.ActiveWash(imei, deviceName, endAtMs, total, localMode, modeName))
            }
        }
        persistActive()
        runCatching { store.saveSelectedDeviceName(deviceName) }
        runCatching { com.fengshao.school.widget.WidgetUpdater.requestUpdateAll(app) }
        Log.event(
            "WasherTimer", "start",
            "imei" to imei, "device" to deviceName, "minutes" to minutes,
            "initialSeconds" to initialSeconds, "startFrom" to startFrom, "total" to total,
            "localMode" to localMode,
        )
        // 常驻倒计时通知：系统秒表按 endAtMs 自动倒数
        WasherTimerNotifier.show(app, deviceName, endAtMs, total)
        washTimerGen += 1
        val myGen = washTimerGen
        washTimerJob?.cancel()
        washTimerJob = viewModelScope.launch {
            var ticks = 0
            var everRunning = false
            var zeroChecks = 0
            var extensions = 0
            var uncertainStop = false
            while (isActive) {
                val left = ((endAtMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L).toInt()
                _state.update { it.copy(remainingSeconds = left) }
                if (left > 0) {
                    delay(1000)
                    ticks += 1
                    if (ticks % 10 == 0) {
                        WasherTimerNotifier.show(app, deviceName, endAtMs, total)
                    }
                    // 每 60 秒向服务端 workingDetail 校准一次（endTime 是服务端权威值，
                    // 仅在订单进行中轮询，避免高频请求干扰第三方服务）
                    if (imei.isNotBlank() && ticks % 60 == 0) {
                        val real = withContext(Dispatchers.IO) {
                            runCatching { api.workingDetail(token, imei) }.getOrNull()
                        }
                        val realState = real?.let { deviceWorkStateOf(it) } ?: -1
                        val realRemain = real?.let { extractRemainingSeconds(it) }
                        val surplusSec = real?.let { extractSurplusSeconds(it) } ?: 0
                        Log.event(
                            "WasherTimer", "calibrate",
                            "imei" to imei, "left" to left, "state" to realState,
                            "endTime" to real?.optString("endTime"),
                            "workPercent" to real?.optInt("workPercent", -1),
                            "workMinute" to real?.optInt("workMinute", -1),
                            "surplusSec" to surplusSec, "realRemain" to realRemain,
                            "localMode" to localMode,
                        )
                        if (real != null) {
                            if (realState == WasherState.WORKING || realState == WasherState.CLEANING) {
                                everRunning = true
                            }
                            if (everRunning && (realState == WasherState.AVAILABLE || realState == WasherState.WAIT_START)) {
                                Log.event("WasherTimer", "server_stopped", "imei" to imei, "state" to realState)
                                break
                            }
                            // 自洁模式不采信服务端跳动的剩余时间，等本地 3 分钟走完后按状态收尾
                            if (!localMode && realRemain != null && realRemain > 0) {
                                val curLeft = ((endAtMs - System.currentTimeMillis()) / 1000L)
                                    .coerceAtLeast(0L).toInt()
                                // 偏差超过阈值才纠正（服务端更长立即延长；更短且差距>15s才缩短）
                                if ((realRemain - curLeft > 60 || curLeft - realRemain > 15) &&
                                    realRemain <= total + 300
                                ) {
                                    val oldLeft = curLeft
                                    endAtMs = System.currentTimeMillis() + realRemain * 1000L
                                    _state.update { it.copy(remainingSeconds = realRemain) }
                                    WasherTimerNotifier.show(app, deviceName, endAtMs, total)
                                    persistActive()
                                    Log.event(
                                        "WasherTimer", "calibrate_adjust",
                                        "imei" to imei, "fromLeft" to oldLeft, "toRemain" to realRemain,
                                    )
                                }
                            }
                        }
                    }
                    continue
                }
                // 到点先撤掉常驻倒计时通知：系统秒表过了 0 会继续往负数走，确认仍在运行后再重新挂
                WasherTimerNotifier.clear(app)
                // 到点不代表洗完：以服务端设备状态为准；仍在工作就按设备剩余继续等，但有硬截止
                if (imei.isBlank()) break
                val real = withContext(Dispatchers.IO) {
                    runCatching { api.workingDetail(token, imei) }.getOrNull()
                }
                if (real == null) {
                    zeroChecks += 1
                    Log.event("WasherTimer", "zero_detail_null", "imei" to imei, "zeroChecks" to zeroChecks)
                    if (zeroChecks >= 3) break
                    delay(5000)
                    continue
                }
                val realState = deviceWorkStateOf(real)
                val realRemain = extractRemainingSeconds(real)
                val surplusSec = extractSurplusSeconds(real)
                val now = System.currentTimeMillis()
                Log.event(
                    "WasherTimer", "zero_check",
                    "imei" to imei, "state" to realState,
                    "endTime" to real.optString("endTime"),
                    "workPercent" to real.optInt("workPercent", -1),
                    "workMinute" to real.optInt("workMinute", -1),
                    "surplusSec" to surplusSec, "realRemain" to realRemain,
                    "localMode" to localMode, "extensions" to extensions,
                    "hardLeftSec" to ((hardDeadlineMs - now) / 1000L).coerceAtLeast(0L),
                )
                if (realState == WasherState.WORKING || realState == WasherState.CLEANING) {
                    everRunning = true
                    if (now >= hardDeadlineMs) {
                        uncertainStop = true
                        Log.event("WasherTimer", "zero_hard_deadline", "imei" to imei, "state" to realState)
                        break
                    }
                    val budget = ((hardDeadlineMs - now) / 1000L).toInt().coerceAtLeast(1)
                    val next = if (localMode) {
                        // 桶自洁：服务端剩余分钟经常固定为 1，按 30 秒步进探测，最多到硬截止
                        minOf(30, budget)
                    } else {
                        val candidate = when {
                            realRemain != null && realRemain > 0 -> realRemain
                            surplusSec > 0 -> surplusSec
                            else -> 0
                        }
                        if (candidate > 0 && extensions < 5) minOf(candidate, budget) else 0
                    }
                    if (next > 0) {
                        extensions += 1
                        zeroChecks = 0
                        endAtMs = now + next * 1000L
                        _state.update { it.copy(remainingSeconds = next) }
                        WasherTimerNotifier.show(app, deviceName, endAtMs, total)
                        persistActive()
                        Log.event(
                            "WasherTimer", "zero_extend",
                            "imei" to imei, "next" to next, "extensions" to extensions,
                            "localMode" to localMode, "state" to realState,
                        )
                        ticks = 0
                        continue
                    }
                    uncertainStop = true
                    Log.event("WasherTimer", "zero_stop_stale", "imei" to imei, "state" to realState)
                    break
                }
                Log.event("WasherTimer", "zero_server_stopped", "imei" to imei, "state" to realState)
                break
            }
            // 已被新倒计时/登出/刷新取代的旧协程：静默退出，不误清状态、不误发完成通知
            if (myGen != washTimerGen) return@launch
            washTimerJob = null
            if (uncertainStop) {
                // 服务端仍报设备运行中，但倒计时与探测窗口已到：不发「洗好了」误报，交给用户刷新确认
                Log.event("WasherTimer", "stop_unconfirmed", "imei" to imei, "device" to deviceName)
                activeWashImei = ""
                activeWashDeviceName = ""
                runCatching { store.clearActiveWash() }
                WasherTimerNotifier.clear(app)
                _state.update {
                    it.copy(
                        remainingSeconds = 0,
                        message = I18n.tri(
                            "倒计时结束，设备仍在运行，请刷新确认",
                            "Countdown ended while the machine is still running; refresh to confirm",
                            "นับถอยหลังจบแล้วแต่เครื่องยังทำงานอยู่ กรุณารีเฟรชเพื่อตรวจสอบ",
                        ),
                    )
                }
            } else {
                completeWash(deviceName, notify = true, imei = imei)
            }
        }
    }

    /** workingDetail 里设备真实状态：优先 device.workState，其次顶层 state */
    private fun deviceWorkStateOf(d: org.json.JSONObject): Int =
        d.optJSONObject("device")?.optInt("workState", -1)?.takeIf { it >= 0 }
            ?: d.optInt("state", -1)

    /**
     * 从 workingDetail 解析剩余秒数：以订单 endTime（开始时间 + 模式时长）为准。
     *
     * device.surplusTime 是设备侧的整数分钟剩余，和模式时长/墙钟不完全一致
     * （单脱水 workMinute=5 时它却给 7，直接拿来开局会显示 7 分钟）；
     * 所以只把它当作 endTime 到点后“机器还在转”时的延长兜底。
     */
    private fun extractRemainingSeconds(d: org.json.JSONObject): Int? {
        val end = d.optString("endTime")
        if (end.isNotBlank()) {
            runCatching {
                val fmt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.CHINA)
                val endMs = fmt.parse(end)?.time ?: return@runCatching
                val sec = ((endMs - System.currentTimeMillis()) / 1000).toInt()
                return sec.coerceAtLeast(0)
            }
        }
        val pct = d.optInt("workPercent", -1)
        val totalMin = d.optInt("workMinute", -1)
        if (pct in 0..100 && totalMin > 0) {
            return (totalMin * 60 * (100 - pct) / 100).coerceAtLeast(0)
        }
        return null
    }

    /** device.surplusTime（分钟）→ 秒；没有或为 0 返回 0 */
    private fun extractSurplusSeconds(d: org.json.JSONObject): Int {
        val min = d.optJSONObject("device")?.optInt("surplusTime", -1) ?: -1
        return if (min > 0) min * 60 else 0
    }

}
