package com.fengshao.school.data.local

import android.content.Context
import com.fengshao.school.data.local.Crypto
import org.json.JSONObject

/** 桌面「我的德育分」小组件本地快照：JwCampusViewModel 每次拉到德育分后加密写入 */
object JwWidgetCache {

    data class MoralSnapshot(
        val score: String = "",
        val rank: Int = 0,
        val semester: String = "",
        val studentName: String = "",
        val updatedAt: Long = 0L,
    ) {
        val hasData: Boolean get() = score.isNotBlank() || rank > 0

        /** "2026-2027-1" → "2026-2027 第1学期" */
        val semesterLabel: String
            get() {
                val parts = semester.split('-')
                return if (parts.size >= 3) "${parts[0]}-${parts[1]} 第${parts[2]}学期" else semester
            }
    }

    private const val PREFS = "jw_widget_cache"
    private const val K_ENC = "moral_enc"
    private const val K_SCORE = "moral_score"
    private const val K_RANK = "moral_rank"
    private const val K_SEM = "moral_semester"
    private const val K_NAME = "moral_name"
    private const val K_AT = "moral_at"

    /** 登出/清账号时清空快照，避免桌面小组件残留上一账号的德育分 */
    fun clear(context: Context) {
        runCatching {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
        }
    }

    fun saveMoral(context: Context, score: String, rank: Int, semester: String, studentName: String) {
        runCatching {
            val json = JSONObject()
                .put("score", score)
                .put("rank", rank)
                .put("semester", semester)
                .put("name", studentName)
                .put("at", System.currentTimeMillis())
                .toString()
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(K_ENC, Crypto.encrypt(json))
                .remove(K_SCORE).remove(K_RANK).remove(K_SEM).remove(K_NAME).remove(K_AT)
                .apply()
        }
    }

    fun readMoral(context: Context): MoralSnapshot = runCatching {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val enc = p.getString(K_ENC, "").orEmpty()
        if (enc.isNotBlank()) {
            val o = JSONObject(Crypto.decrypt(enc))
            return@runCatching MoralSnapshot(
                score = o.optString("score"),
                rank = o.optInt("rank", 0),
                semester = o.optString("semester"),
                studentName = o.optString("name"),
                updatedAt = o.optLong("at", 0L),
            )
        }
        // 兼容旧版明文快照：读取后立即迁移为密文并清掉明文键
        val legacy = MoralSnapshot(
            score = p.getString(K_SCORE, "").orEmpty(),
            rank = p.getInt(K_RANK, 0),
            semester = p.getString(K_SEM, "").orEmpty(),
            studentName = p.getString(K_NAME, "").orEmpty(),
            updatedAt = p.getLong(K_AT, 0L),
        )
        if (legacy.hasData || legacy.semester.isNotBlank() || legacy.updatedAt > 0L) {
            runCatching {
                val json = JSONObject()
                    .put("score", legacy.score)
                    .put("rank", legacy.rank)
                    .put("semester", legacy.semester)
                    .put("name", legacy.studentName)
                    .put("at", legacy.updatedAt)
                    .toString()
                p.edit()
                    .putString(K_ENC, Crypto.encrypt(json))
                    .remove(K_SCORE).remove(K_RANK).remove(K_SEM).remove(K_NAME).remove(K_AT)
                    .apply()
            }
        }
        legacy
    }.getOrDefault(MoralSnapshot())
}
