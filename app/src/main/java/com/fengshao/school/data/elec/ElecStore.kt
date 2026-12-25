package com.fengshao.school.data.elec

import android.content.Context
import com.fengshao.school.data.local.Crypto
import org.json.JSONArray
import org.json.JSONObject

/** 电费已保存账号（多账号切换列表展示用） */
data class ElecAccount(
    val phone: String,
    val loggedIn: Boolean,
    val roomDesc: String,
)

/** 进行中的支付订单：杀 App 后仍可用同一组钥匙查单确认到账（带账号归属，防止串号） */
data class ElecPendingOrder(
    val orderNo: String,
    val journo: String,
    val merchantno: String,
    val amount: String,
    val accountId: String = "",
)

/**
 * 电费（完美校园云缴费）登录态本地存储。
 *
 * 与洗衣机/教务存储完全隔离，token 加密保存。
 * roomVerify 是「校区-楼栋-楼层-房间」组合码，保存后下次直接查电量。
 *
 * 多账号：*当前激活账号*仍放在原有的 `phone`/`token`/`room_verify`/`room_desc`/`idserial`
 * 键里（旧调用方零改动）；此外在 `accounts_json` 里保存每个账号的完整快照
 * （token 保持加密原文，room/idserial 一并保存）。切换 = 先落盘当前账号，再装载目标账号。
 */
class ElecStore(context: Context) {
    private val prefs = context.getSharedPreferences("elec_account", Context.MODE_PRIVATE)

    fun token(): String =
        prefs.getString("token", null)?.let { runCatching { Crypto.decrypt(it) }.getOrNull() }.orEmpty()

    fun saveLogin(token: String, phone: String) {
        val oldPhone = phone()
        val oldMap = readAccounts()
        val activeSnap = if (oldPhone.isNotBlank()) snapshotActive(oldPhone) else null
        // 先落盘旧账号当前状态（切号时保留它的房间/学号）
        if (activeSnap != null && oldPhone != phone) {
            upsert(oldMap, activeSnap)
        }
        val encToken = Crypto.encrypt(token)
        // 目标账号若以前保存过，保留它的房间/学号（重新登录旧号无需重选房间）
        val existing = if (oldPhone == phone) activeSnap else findEntry(oldMap, phone)
        val room = existing?.optString("roomVerify").orEmpty()
        val desc = existing?.optString("roomDesc").orEmpty()
        val idserial = existing?.optString("idserial").orEmpty()
        val editor = prefs.edit()
            .putString("token", encToken)
            .putString("phone", phone)
        // 换了账号登录：旧账号的待支付订单作废
        if (oldPhone != phone) editor.remove(KEY_PENDING_ORDER)
        if (room.isBlank()) editor.remove("room_verify") else editor.putString("room_verify", room)
        if (desc.isBlank()) editor.remove("room_desc") else editor.putString("room_desc", desc)
        if (idserial.isBlank()) editor.remove("idserial") else editor.putString("idserial", idserial)
        editor.commit()
        // 写入目标账号最新快照
        val entry = JSONObject()
            .put("phone", phone)
            .put("tokenEnc", encToken)
            .put("roomVerify", room)
            .put("roomDesc", desc)
            .put("idserial", idserial)
        upsert(oldMap, entry)
        writeAccounts(oldMap)
    }

    fun phone(): String = prefs.getString("phone", "").orEmpty()
    fun expire() {
        // 登出/过期：清 token 的同时清掉待支付订单，避免旧账号订单带到下一个账号
        prefs.edit().remove("token").remove(KEY_PENDING_ORDER).commit()
        // 当前账号退出：更新快照（token 清空，保留房间/学号）
        val cur = phone()
        if (cur.isNotBlank()) {
            val map = readAccounts()
            upsert(map, snapshotActive(cur))
            writeAccounts(map)
        }
    }

    /**
     * 设备指纹。完美校园服务端按 deviceId 判定「新设备」并触发短信二次验证；
     * 只要首次养熟后固定复用同一个值，之后即可纯密码免验证码登录。
     * 因此这里生成一次后永久持久化，绝不每次随机。
     */
    fun deviceId(): String {
        val cur = prefs.getString("device_id", null)
        if (!cur.isNullOrBlank()) return cur
        val fresh = "fjpit-" + java.util.UUID.randomUUID().toString().replace("-", "").take(16)
        prefs.edit().putString("device_id", fresh).apply()
        return fresh
    }

    fun roomVerify(): String = prefs.getString("room_verify", "").orEmpty()
    fun roomDesc(): String = sanitizeRoomDesc(prefs.getString("room_desc", "").orEmpty(), roomVerify())

    fun saveRoom(verify: String, desc: String) {
        prefs.edit().putString("room_verify", verify).putString("room_desc", sanitizeRoomDesc(desc, verify)).commit()
        touchActive()
    }

    /**
     *
     * 把它当房间名存下来会让界面显示成「房间：剩余电量」。遇到这种标签就退回用 roomverify
     * 尾段的房间号（如 1-8--60-1378 → 1378）当房间名。
     */
    private fun sanitizeRoomDesc(desc: String, verify: String): String {
        val d = desc.trim()
        if (d.isNotBlank() && d != "剩余电量" && d != "电量") return d
        val tail = verify.trim().substringAfterLast('-').trim()
        return tail.ifBlank { verify.trim() }
    }

    /**
     * 学号（云缴费 idserial）。
     *
     *
     * 而云缴费网关的用户体系是支付宝 openid，福信通的完美校园 token 不在其内，
     * 因此 smallProgramUserAuth 一律返回「用户不存在」，学号无法从网关查回。
     * 这里独立持久化一份：优先自动取教务登录账号（同一个人的学号），
     * 取不到时让用户在电费页填一次，之后永久复用。
     */
    fun idserial(): String = prefs.getString("idserial", "").orEmpty()

    fun saveIdserial(v: String) {
        prefs.edit().putString("idserial", v.trim()).commit()
        touchActive()
    }

    // ==================== 多账号 ====================

    /** 已保存的电费账号列表（激活账号信息取实时值，其余取快照） */
    fun accounts(): List<ElecAccount> {
        val map = readAccounts()
        val active = phone()
        val out = mutableListOf<ElecAccount>()
        // 激活账号实时优先
        if (active.isNotBlank()) {
            out.add(ElecAccount(active, token().isNotBlank(), roomDesc()))
        }
        for (i in 0 until map.length()) {
            val o = map.optJSONObject(i) ?: continue
            val p = o.optString("phone")
            if (p.isBlank() || p == active) continue
            out.add(
                ElecAccount(
                    phone = p,
                    loggedIn = o.optString("tokenEnc").isNotBlank(),
                    roomDesc = o.optString("roomDesc"),
                )
            )
        }
        return out
    }

    /** 切换到已保存账号；目标不存在或就是当前账号返回 false */
    fun switchAccount(target: String): Boolean {
        if (target.isBlank() || target == phone()) return false
        val map = readAccounts()
        val cur = phone()
        if (cur.isNotBlank()) upsert(map, snapshotActive(cur))
        val dest = findEntry(map, target) ?: return false
        val editor = prefs.edit().putString("phone", target)
            .remove(KEY_PENDING_ORDER)
        val tokenEnc = dest.optString("tokenEnc")
        if (tokenEnc.isBlank()) editor.remove("token") else editor.putString("token", tokenEnc)
        val rv = dest.optString("roomVerify")
        if (rv.isBlank()) editor.remove("room_verify") else editor.putString("room_verify", rv)
        val rd = dest.optString("roomDesc")
        if (rd.isBlank()) editor.remove("room_desc") else editor.putString("room_desc", rd)
        val id = dest.optString("idserial")
        if (id.isBlank()) editor.remove("idserial") else editor.putString("idserial", id)
        editor.commit()
        writeAccounts(map)
        return true
    }

    /** 移除账号；若移除的是当前账号则自动切到下一个剩余账号，没有则清空当前态 */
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
                // 直接装载下一个账号
                val p = next.optString("phone")
                prefs.edit().putString("phone", p)
                    .apply {
                        val t = next.optString("tokenEnc")
                        if (t.isBlank()) remove("token") else putString("token", t)
                        val rv = next.optString("roomVerify")
                        if (rv.isBlank()) remove("room_verify") else putString("room_verify", rv)
                        val rd = next.optString("roomDesc")
                        if (rd.isBlank()) remove("room_desc") else putString("room_desc", rd)
                        val id = next.optString("idserial")
                        if (id.isBlank()) remove("idserial") else putString("idserial", id)
                    }.commit()
                writeAccounts(out)
                return true
            }
        }
        writeAccounts(out)
        return true
    }

    private fun clearActive() {
        prefs.edit().remove("phone").remove("token").remove("room_verify").remove("room_desc").remove("idserial")
            .remove(KEY_PENDING_ORDER).commit()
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
        .put("roomVerify", roomVerify())
        .put("roomDesc", roomDesc())
        .put("idserial", idserial())

    private fun readAccounts(): JSONArray = runCatching {
        JSONArray(prefs.getString(KEY_ACCOUNTS, "[]").orEmpty())
    }.getOrDefault(JSONArray())

    private fun writeAccounts(arr: JSONArray) {
        prefs.edit().putString(KEY_ACCOUNTS, arr.toString()).commit()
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

    /**
     * 电费充值历史（本地留痕）。
     *
     * ⚠️ 云缴费**没有**「查历史列表」的现成接口（只有 queryOrder 单笔查），
     * 所以历史只能本地记。**全部用 AES-GCM 加密后存**（复用 [Crypto]，
     * 密钥在 Android Keystore 里，明文不落盘）。
     *
     * 存的是 JSON 数组字符串：`[{no,amt,t,j,l,s,r},...]`（紧凑键名省空间）：
     *   no=订单号 amt=金额(元) t=充值时间 j=journo l=商户号 s=状态 r=是否退款
     */
    fun savePayRecord(rec: String) {
        val cur = prefs.getString(KEY_ELEC_RECORDS, null)
        val list = cur?.let { runCatching { Crypto.decrypt(it) }.getOrNull() } ?: "[]"
        val arr = runCatching { JSONArray(list) }.getOrDefault(JSONArray())
        // 最新的放最前；同单号先删旧的再插，避免重复行
        val dedup = JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (!rec.startsWith("{\"no\":\"${o.optString("no")}\"")) dedup.put(o)
        }
        dedup.put(JSONObject(rec))
        // 只留最近 50 条，防无限膨胀
        val capped = JSONArray()
        val start = (dedup.length() - 50).coerceAtLeast(0)
        for (i in start until dedup.length()) capped.put(dedup.optJSONObject(i))
        prefs.edit().putString(KEY_ELEC_RECORDS, Crypto.encrypt(capped.toString())).apply()
    }

    /** 读充值历史（已解密）；解不开或没记录返回空数组 */
    fun payRecords(): JSONArray {
        val cur = prefs.getString(KEY_ELEC_RECORDS, null) ?: return JSONArray()
        val plain = runCatching { Crypto.decrypt(cur) }.getOrNull() ?: return JSONArray()
        return runCatching { JSONArray(plain) }.getOrDefault(JSONArray())
    }

    // ==================== 进行中支付订单 ====================

    fun savePendingOrder(orderNo: String, journo: String, merchantno: String, amount: String) {
        if (orderNo.isBlank() && journo.isBlank()) return
        val o = JSONObject()
            .put("no", orderNo)
            .put("journo", journo)
            .put("merchantno", merchantno)
            .put("amt", amount)
            .put("acct", phone())
        prefs.edit().putString(KEY_PENDING_ORDER, Crypto.encrypt(o.toString())).apply()
    }

    /** 读取待支付订单：加密存储 + 校验归属当前账号，不匹配/解不开直接清掉 */
    fun pendingOrder(): ElecPendingOrder? {
        val raw = prefs.getString(KEY_PENDING_ORDER, null) ?: return null
        val plain = runCatching { Crypto.decrypt(raw) }.getOrNull()
        if (plain == null) {
            // 旧版本明文落盘或数据损坏：直接丢弃，不跨账号恢复
            prefs.edit().remove(KEY_PENDING_ORDER).apply()
            return null
        }
        val o = runCatching { JSONObject(plain) }.getOrNull() ?: return null
        val acct = o.optString("acct")
        if (acct != phone()) {
            prefs.edit().remove(KEY_PENDING_ORDER).apply()
            return null
        }
        val no = o.optString("no")
        val j = o.optString("journo")
        if (no.isBlank() && j.isBlank()) return null
        return ElecPendingOrder(no, j, o.optString("merchantno"), o.optString("amt"), acct)
    }

    fun clearPendingOrder() {
        prefs.edit().remove(KEY_PENDING_ORDER).apply()
    }

    private companion object {
        const val KEY_ELEC_RECORDS = "elec_pay_records_aes"
        const val KEY_ACCOUNTS = "accounts_json"
        const val KEY_PENDING_ORDER = "pay_pending_order"
    }
}
