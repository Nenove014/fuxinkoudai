package com.fengshao.school.data.local

import android.content.Context
import com.fengshao.school.data.model.CachedSchedule
import com.fengshao.school.data.TermSpec
import com.fengshao.school.data.TermCalculator
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * 课表本地缓存（应用私有目录 JSON 文件），保证离线可看、秒开。
 *
 * 多账号：按当前激活教务账号分命名空间（`schedule_active_account` 标记文件），
 * 每个账号各有 `schedule_cache_<account>.json` 与 `schedule_terms_<account>/`，
 * 切换教务账号不会把课表缓存串到另一个账号上；没有标记文件时沿用旧版单文件名（向后兼容）。
 */
class ScheduleCache(directory: File) {
    constructor(context: Context) : this(context.filesDir)

    private val root = directory
    private val json = Json { ignoreUnknownKeys = true }

    private fun activeKey(): String = runCatching {
        val marker = File(root, MARKER)
        if (!marker.exists()) "" else safeKey(marker.readText().trim())
    }.getOrDefault("")

    private fun file(): File {
        val key = activeKey()
        val legacy = File(root, "schedule_cache.json")
        if (key.isBlank()) return legacy
        val target = File(root, "schedule_cache_$key.json")
        if (legacy.exists() && !target.exists()) {
            runCatching { Files.move(legacy.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING) }
        }
        return target
    }

    private fun terms(): File {
        val key = activeKey()
        val legacy = File(root, "schedule_terms")
        if (key.isBlank()) return legacy
        val target = File(root, "schedule_terms_$key")
        if (legacy.exists() && !target.exists()) {
            runCatching { Files.move(legacy.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING) }
        }
        return target
    }

    @Synchronized fun save(schedule: CachedSchedule): Boolean {
        val encoded = json.encodeToString(CachedSchedule.serializer(), schedule)
        // Preserve the pre-v1.5 single-file cache before replacing it with a new semester.
        val legacy = read(file())
        if (legacy != null) {
            val previousFile = File(terms(), "${legacy.xnm}_${legacy.term}.json")
            if (!previousFile.exists()) writeAtomically(previousFile,
                json.encodeToString(CachedSchedule.serializer(), legacy))
        }
        val latest = load()
        val newerOrSame = TermCalculator.shouldReplaceLatest(
            latest?.let { TermSpec(it.xnm, it.term) }, TermSpec(schedule.xnm, schedule.term))
        writeAtomically(File(terms(), "${schedule.xnm}_${schedule.term}.json"), encoded)
        if (newerOrSame) writeAtomically(file(), encoded)
        return newerOrSame
    }

    @Synchronized fun load(): CachedSchedule? =
        (listOfNotNull(read(file())) + terms().listFiles().orEmpty().mapNotNull(::read))
            .maxWithOrNull(compareBy<CachedSchedule>({ TermSpec(it.xnm, it.term).rank }, { it.fetchedAt }))

    @Synchronized fun load(term: TermSpec): CachedSchedule? =
        read(File(terms(), "${term.xnm}_${term.term}.json"))
            ?: load()?.takeIf { it.xnm == term.xnm && it.term == term.term }

    private fun read(target: File): CachedSchedule? = runCatching {
        if (!target.exists()) null else json.decodeFromString(CachedSchedule.serializer(), target.readText())
    }.getOrNull()

    private fun writeAtomically(target: File, text: String) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(text)
        try {
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    fun clear() {
        runCatching { file().delete() }
        runCatching { terms().deleteRecursively() }
    }

    companion object {
        private const val MARKER = "schedule_active_account"

        fun safeKey(account: String): String =
            account.trim().replace(Regex("[^A-Za-z0-9_.-]"), "_")

        /**
         * 把缓存命名空间固定到指定账号；账号为空则回到旧版未命名空间。
         * 调用方在切换激活账号前先对旧账号调用一次 pin，旧版根目录缓存会被迁到旧账号名下。
         */
        fun pin(directory: File, account: String) {
            runCatching {
                val key = safeKey(account)
                if (key.isNotBlank()) {
                    val legacyFile = File(directory, "schedule_cache.json")
                    val nsFile = File(directory, "schedule_cache_$key.json")
                    if (legacyFile.exists() && !nsFile.exists()) {
                        Files.move(legacyFile.toPath(), nsFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
                    }
                    val legacyTerms = File(directory, "schedule_terms")
                    val nsTerms = File(directory, "schedule_terms_$key")
                    if (legacyTerms.exists() && !nsTerms.exists()) {
                        Files.move(legacyTerms.toPath(), nsTerms.toPath(), StandardCopyOption.REPLACE_EXISTING)
                    }
                }
                val marker = File(directory, MARKER)
                if (key.isBlank()) marker.delete()
                else {
                    marker.parentFile?.mkdirs()
                    marker.writeText(key)
                }
            }
        }
    }
}
