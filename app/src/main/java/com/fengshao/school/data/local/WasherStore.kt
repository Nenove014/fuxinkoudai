package com.fengshao.school.data.local

import com.fengshao.school.data.washer.WasherDevice

import android.content.Context
import com.fengshao.school.data.local.Crypto
import org.json.JSONArray
import org.json.JSONObject

/** 洗衣机已保存账号（多账号切换列表展示用） */
data class WasherAccount(
    val phone: String,
    val loggedIn: Boolean,
)

/**
 * 洗衣机登录态本地存储。
 *
 * 单独一组 SharedPreferences，与教务凭据完全隔离，
 * 避免任何一边登出时误清另一边。token 一律加密保存。
 *
 * 多账号：当前激活账号仍写在原有 `token`/`phone`/`devices`/`selected_imei` 键里；
 * `accounts_json` 存每个账号的快照，切换账号时整体换入换出。
 */
class WasherStore(context: Context) {
    private val prefs = context.getSharedPreferences("washer_account", Context.MODE_PRIVATE)

    fun token(): String =
        prefs.getString("token", null)?.let { runCatching { Crypto.decrypt(it) }.getOrNull() }.orEmpty()

    fun saveLogin(token: String, phone: String) {
        val oldPhone = phone()
        val map = readAccounts()
        val activeSnap = if (oldPhone.isNotBlank()) snapshotActive(oldPhone) else null
        if (activeSnap != null && oldPhone != phone) upsert(map, activeSnap)
        val enc = Crypto.encrypt(token)
        val existing = if (oldPhone == phone) activeSnap else findEntry(map, phone)
        val devices = existing?.optString("devices").orEmpty()
        val imei = existing?.optString("selectedImei").orEmpty()
        val devName = existing?.optString("selectedDeviceName").orEmpty()
        val editor = prefs.edit().putString("token", enc).putString("phone", phone)
        if (devices.isBlank()) editor.remove("devices") else editor.putString("devices", devices)
        if (imei.isBlank()) editor.remove("selected_imei") else editor.putString("selected_imei", imei)
        if (devName.isBlank()) editor.remove("selected_device_name") else editor.putString("selected_device_name", devName)
        // 换了账号登录：旧账号的待支付/待启动订单作废
        if (oldPhone != phone) {
            editor.remove("pending_order_no").remove("pending_order_imei")
                .remove("unpaid_order_no").remove("unpaid_order_imei")
                .remove("unpaid_order_attempts").remove("unpaid_order_acct").remove("unpaid_order_mode")
        }
        check(editor.commit()) { "洗衣机登录信息保存失败，请重试" }
        upsert(map, JSONObject().put("phone", phone).put("tokenEnc", enc)
            .put("devices", devices).put("selectedImei", imei).put("selectedDeviceName", devName))
        writeAccounts(map)
    }

    fun phone(): String = prefs.getString("phone", "").orEmpty()

    fun expire() {
        // token 过期/登出：清 token 与所有订单缓存，避免旧账号订单被下一个账号复用
        prefs.edit().remove("token")
            .remove("pending_order_no").remove("pending_order_imei")
            .remove("unpaid_order_no").remove("unpaid_order_imei")
            .remove("unpaid_order_attempts").remove("unpaid_order_acct").remove("unpaid_order_mode")
            .apply()
        val cur = phone()
        if (cur.isNotBlank()) {
            val map = readAccounts()
            upsert(map, snapshotActive(cur))
            writeAccounts(map)
        }
    }

    fun selectedImei(): String = prefs.getString("selected_imei", "").orEmpty()

    fun saveSelectedImei(imei: String) {
        prefs.edit().putString("selected_imei", imei).apply()
        touchActive()
    }

    /** 当前选中设备的机身编号/名称（桌面洗衣机小组件离线展示用） */
    fun selectedDeviceName(): String = prefs.getString("selected_device_name", "").orEmpty()

    fun saveSelectedDeviceName(name: String) {
        prefs.edit().putString("selected_device_name", name).apply()
        touchActive()
    }

    /** 上次查询到的设备快照（JSON），冷启动时先显示缓存，避免白屏 */
    fun cachedDevices(): String = prefs.getString("devices", "").orEmpty()

    fun saveDevices(json: String) {
        prefs.edit().putString("devices", json).apply()
        touchActive()
    }

    // ==================== 设备增删（本机列表） ====================

    /** 本机已移除的设备 imei（刷新/重启后仍保持隐藏） */
    fun removedImeis(): Set<String> =
        prefs.getStringSet("removed_imeis", emptySet())?.toSet().orEmpty()

    fun addRemovedImei(imei: String) {
        if (imei.isBlank()) return
        val set = removedImeis().toMutableSet()
        if (set.add(imei)) prefs.edit().putStringSet("removed_imeis", set).apply()
    }

    fun removeRemovedImei(imei: String) {
        if (imei.isBlank()) return
        val set = removedImeis().toMutableSet()
        if (set.remove(imei)) prefs.edit().putStringSet("removed_imeis", set).apply()
    }

    /** 通过「添加设备」手动加入的设备：服务端周边列表不含它们时也要保留 */
    fun addedDevices(): List<WasherDevice> {
        val raw = prefs.getString("added_devices", "").orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                WasherDevice(
                    imei = o.optString("imei"),
                    deviceName = o.optString("deviceName"),
                    location = o.optString("location"),
                    state = o.optInt("state", -1),
                    stateName = o.optString("stateName"),
                    deviceType = o.optInt("deviceType", 1),
                    model = o.optString("model"),
                    building = o.optString("building"),
                    floor = o.optInt("floor"),
                    roomNum = o.optString("roomNum"),
                    areaCode = o.optString("areaCode"),
                    office = o.optString("office"),
                    branchOffice = o.optString("branchOffice"),
                    isBluetooth = o.optBoolean("isBluetooth", false),
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveAddedDevice(device: WasherDevice) {
        writeAddedDevices(addedDevices().filter { it.imei != device.imei } + device)
    }

    fun removeAddedDevice(imei: String) {
        writeAddedDevices(addedDevices().filter { it.imei != imei })
    }

    private fun writeAddedDevices(list: List<WasherDevice>) {
        if (list.isEmpty()) {
            prefs.edit().remove("added_devices").apply()
            return
        }
        val arr = JSONArray()
        list.forEach { d ->
            arr.put(JSONObject()
                .put("imei", d.imei)
                .put("deviceName", d.deviceName)
                .put("location", d.location)
                .put("state", d.state)
                .put("stateName", d.stateName)
                .put("deviceType", d.deviceType)
                .put("model", d.model)
                .put("building", d.building)
                .put("floor", d.floor)
                .put("roomNum", d.roomNum)
                .put("areaCode", d.areaCode)
                .put("office", d.office)
                .put("branchOffice", d.branchOffice)
                .put("isBluetooth", d.isBluetooth))
        }
        prefs.edit().putString("added_devices", arr.toString()).apply()
    }

    // ==================== 已支付待启动订单 ====================

    /** 支付成功但启动未确认时落盘（orderNo + 设备 imei），杀 App 重开后还能点「立即启动」兜底 */
    fun savePendingOrder(orderNo: String, imei: String) {
        if (orderNo.isBlank()) return
        prefs.edit()
            .putString("pending_order_no", orderNo)
            .putString("pending_order_imei", imei)
            .apply()
    }

    fun pendingOrder(): Pair<String, String>? {
        val no = prefs.getString("pending_order_no", "").orEmpty()
        if (no.isBlank()) return null
        return no to prefs.getString("pending_order_imei", "").orEmpty()
    }

    fun clearPendingOrder() {
        prefs.edit().remove("pending_order_no").remove("pending_order_imei").apply()
    }

    // ==================== 未支付订单（支付失败可重试，最多 3 次） ====================

    /** 下单后未完成支付的订单：设备会进入「待支付」态，重试时复用同一订单，不重新下单 */
    fun saveUnpaidOrder(orderNo: String, imei: String, modeCode: String = "") {
        if (orderNo.isBlank()) return
        val old = prefs.getString("unpaid_order_no", "").orEmpty()
        val ed = prefs.edit()
            .putString("unpaid_order_no", orderNo)
            .putString("unpaid_order_imei", imei)
            .putString("unpaid_order_acct", phone())
            .putString("unpaid_order_mode", modeCode)
        if (old != orderNo) ed.putInt("unpaid_order_attempts", 0)
        ed.apply()
    }

    /** 未支付订单带账号归属校验：不是当前账号写下的单一律丢弃，防止旧账号订单串到新账号 */
    fun unpaidOrder(): Pair<String, String>? {
        val no = prefs.getString("unpaid_order_no", "").orEmpty()
        if (no.isBlank()) return null
        val acct = prefs.getString("unpaid_order_acct", "").orEmpty()
        if (acct != phone()) {
            clearUnpaidOrder()
            return null
        }
        return no to prefs.getString("unpaid_order_imei", "").orEmpty()
    }

    fun unpaidMode(orderNo: String): String {
        if (orderNo.isBlank() || prefs.getString("unpaid_order_no", "") != orderNo) return ""
        return prefs.getString("unpaid_order_mode", "").orEmpty()
    }

    fun unpaidAttempts(orderNo: String): Int {
        if (orderNo.isBlank() || prefs.getString("unpaid_order_no", "") != orderNo) return 0
        return prefs.getInt("unpaid_order_attempts", 0)
    }

    /** 记一次支付失败尝试，返回累计次数（最多 3 次后不再允许重试） */
    fun bumpUnpaidAttempts(orderNo: String): Int {
        if (orderNo.isBlank()) return 0
        val next = unpaidAttempts(orderNo) + 1
        prefs.edit().putInt("unpaid_order_attempts", next).apply()
        return next
    }

    fun clearUnpaidOrder() {
        prefs.edit()
            .remove("unpaid_order_no")
            .remove("unpaid_order_imei")
            .remove("unpaid_order_attempts")
            .remove("unpaid_order_acct").remove("unpaid_order_mode")
            .apply()
    }

    // ==================== 进行中的洗涤任务（跨进程恢复用） ====================

    /** 本机发起、正在倒计时的洗涤：重启 App 后按绝对结束时间恢复，不再依赖可能滞后的 workingDetail */
    data class ActiveWash(
        val imei: String,
        val deviceName: String,
        val endAtMs: Long,
        val totalSeconds: Int,
        val localMode: Boolean,
        /** 本次洗涤模式名（标准洗 / 单脱水 / 桶自洁…），桌面洗衣机小组件展示订单类型用 */
        val modeName: String = "",
    )

    fun saveActiveWash(w: ActiveWash) {
        prefs.edit()
            .putString("active_wash_imei", w.imei)
            .putString("active_wash_name", w.deviceName)
            .putLong("active_wash_end_at", w.endAtMs)
            .putInt("active_wash_total", w.totalSeconds)
            .putBoolean("active_wash_local", w.localMode)
            .putString("active_wash_mode", w.modeName)
            .apply()
    }

    fun activeWash(): ActiveWash? {
        val imei = prefs.getString("active_wash_imei", "").orEmpty()
        val endAt = prefs.getLong("active_wash_end_at", 0L)
        if (imei.isBlank() || endAt <= 0L) return null
        return ActiveWash(
            imei = imei,
            deviceName = prefs.getString("active_wash_name", "").orEmpty(),
            endAtMs = endAt,
            totalSeconds = prefs.getInt("active_wash_total", 0),
            localMode = prefs.getBoolean("active_wash_local", false),
            modeName = prefs.getString("active_wash_mode", "").orEmpty(),
        )
    }

    fun clearActiveWash() {
        prefs.edit()
            .remove("active_wash_imei")
            .remove("active_wash_name")
            .remove("active_wash_end_at")
            .remove("active_wash_total")
            .remove("active_wash_local")
            .remove("active_wash_mode")
            .apply()
    }

    /** 最近一次刚判定洗完的时间，避免服务端设备状态滞后时一进页面又恢复出 1 分钟假倒计时 */
    fun saveLastDone(imei: String, at: Long) {
        if (imei.isBlank()) return
        prefs.edit().putString("last_done_imei", imei).putLong("last_done_at", at).apply()
    }

    fun lastDoneAt(imei: String): Long {
        if (imei.isBlank()) return 0L
        if (prefs.getString("last_done_imei", "") != imei) return 0L
        return prefs.getLong("last_done_at", 0L)
    }

    // ==================== 多账号 ====================

    fun accounts(): List<WasherAccount> {
        val map = readAccounts()
        val active = phone()
        val out = mutableListOf<WasherAccount>()
        if (active.isNotBlank()) out.add(WasherAccount(active, token().isNotBlank()))
        for (i in 0 until map.length()) {
            val o = map.optJSONObject(i) ?: continue
            val p = o.optString("phone")
            if (p.isBlank() || p == active) continue
            out.add(WasherAccount(p, o.optString("tokenEnc").isNotBlank()))
        }
        return out
    }

    fun switchAccount(target: String): Boolean {
        if (target.isBlank() || target == phone()) return false
        val map = readAccounts()
        val cur = phone()
        if (cur.isNotBlank()) upsert(map, snapshotActive(cur))
        val dest = findEntry(map, target) ?: return false
        val editor = prefs.edit().putString("phone", target)
            .remove("pending_order_no").remove("pending_order_imei")
            .remove("unpaid_order_no").remove("unpaid_order_imei")
            .remove("unpaid_order_attempts").remove("unpaid_order_acct").remove("unpaid_order_mode")
        val t = dest.optString("tokenEnc")
        if (t.isBlank()) editor.remove("token") else editor.putString("token", t)
        val d = dest.optString("devices")
        if (d.isBlank()) editor.remove("devices") else editor.putString("devices", d)
        val imei = dest.optString("selectedImei")
        if (imei.isBlank()) editor.remove("selected_imei") else editor.putString("selected_imei", imei)
        val devName = dest.optString("selectedDeviceName")
        if (devName.isBlank()) editor.remove("selected_device_name") else editor.putString("selected_device_name", devName)
        editor.apply()
        writeAccounts(map)
        return true
    }

    fun removeAccount(target: String): Boolean {
        val map = readAccounts()
        var removed = false
        val out = JSONArray()
        for (i in 0 until map.length()) {
            val o = map.optJSONObject(i) ?: continue
            if (o.optString("phone") == target) { removed = true; continue }
            out.put(o)
        }
        if (!removed && phone() != target) return false
        if (phone() == target) {
            clearActive()
            val next = out.optJSONObject(0)
            if (next != null) {
                val p = next.optString("phone")
                val e = prefs.edit().putString("phone", p)
                val t = next.optString("tokenEnc")
                if (t.isBlank()) e.remove("token") else e.putString("token", t)
                val d = next.optString("devices")
                if (d.isBlank()) e.remove("devices") else e.putString("devices", d)
                val imei = next.optString("selectedImei")
                if (imei.isBlank()) e.remove("selected_imei") else e.putString("selected_imei", imei)
                val devName = next.optString("selectedDeviceName")
                if (devName.isBlank()) e.remove("selected_device_name") else e.putString("selected_device_name", devName)
                e.apply()
                writeAccounts(out)
                return true
            }
        }
        writeAccounts(out)
        return true
    }

    private fun clearActive() {
        prefs.edit().remove("phone").remove("token").remove("devices").remove("selected_imei")
            .remove("selected_device_name")
            .remove("pending_order_no").remove("pending_order_imei")
            .remove("unpaid_order_no").remove("unpaid_order_imei")
            .remove("unpaid_order_attempts").remove("unpaid_order_acct").remove("unpaid_order_mode")
            .apply()
    }

    private fun touchActive() {
        val cur = phone()
        if (cur.isBlank()) return
        val map = readAccounts()
        upsert(map, snapshotActive(cur))
        writeAccounts(map)
    }

    private fun snapshotActive(phone: String): JSONObject = JSONObject()
        .put("phone", phone)
        .put("tokenEnc", prefs.getString("token", null).orEmpty())
        .put("devices", cachedDevices())
        .put("selectedImei", selectedImei())
        .put("selectedDeviceName", selectedDeviceName())

    private fun readAccounts(): JSONArray = runCatching {
        JSONArray(prefs.getString(KEY_ACCOUNTS, "[]").orEmpty())
    }.getOrDefault(JSONArray())

    private fun writeAccounts(arr: JSONArray) {
        prefs.edit().putString(KEY_ACCOUNTS, arr.toString()).apply()
    }

    private fun findEntry(arr: JSONArray, phone: String): JSONObject? {
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optString("phone") == phone) return o
        }
        return null
    }

    private fun upsert(arr: JSONArray, entry: JSONObject) {
        val p = entry.optString("phone")
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optString("phone") == p) {
                arr.put(i, entry)
                return
            }
        }
        arr.put(entry)
    }

    private companion object {
        const val KEY_ACCOUNTS = "accounts_json"
    }
}
