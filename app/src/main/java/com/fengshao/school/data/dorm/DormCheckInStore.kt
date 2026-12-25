package com.fengshao.school.data.dorm

import android.content.Context
import androidx.core.content.edit
import com.fengshao.school.data.local.Crypto

/** 数字福信学工/归寝打卡登录态（凭证使用 Android Keystore 加密后保存）。 */
class DormCheckInStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("dorm_account", Context.MODE_PRIVATE)

    fun token(): String {
        val raw = prefs.getString(KEY_TOKEN, "").orEmpty()
        if (raw.isBlank()) return ""
        val decrypted = runCatching { Crypto.decrypt(raw) }.getOrNull()
        if (decrypted != null) return decrypted
        // 兼容旧版明文 token：读取后立即迁移为加密保存
        runCatching { Crypto.encrypt(raw) }.getOrNull()?.let { encrypted ->
            prefs.edit { putString(KEY_TOKEN, encrypted) }
        }
        return raw
    }

    fun saveToken(token: String) {
        val value = token.trim()
        if (value.isBlank()) {
            clear()
            return
        }
        val stored = runCatching { Crypto.encrypt(value) }.getOrElse {
            com.fengshao.school.data.log.AppLog.w("DormStore", "encrypt failed, skip save")
            return
        }
        prefs.edit { putString(KEY_TOKEN, stored) }
    }

    fun clear() {
        prefs.edit { clear() }
    }

    companion object {
        private const val KEY_TOKEN = "id_token"
    }
}
