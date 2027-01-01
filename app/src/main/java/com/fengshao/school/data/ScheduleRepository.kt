package com.fengshao.school.data

import android.content.Context
import com.fengshao.school.data.fjpit.FjpitApi
import com.fengshao.school.data.fjpit.FjpitAuthException
import com.fengshao.school.data.fjpit.FjpitSemester
import com.fengshao.school.data.fjpit.FjpitSemesterConfig
import com.fengshao.school.data.fjpit.FjpitSession
import com.fengshao.school.data.fjpit.FjpitUser
import com.fengshao.school.data.local.CourseChangeStore
import com.fengshao.school.data.local.Crypto
import com.fengshao.school.data.local.ScheduleCache
import com.fengshao.school.data.local.SettingsStore
import com.fengshao.school.data.model.CachedSchedule
import com.fengshao.school.data.model.ChangeType
import com.fengshao.school.data.model.CourseBlock
import com.fengshao.school.data.model.CourseChange
import com.fengshao.school.data.model.PeriodTime
import com.fengshao.school.data.model.StudentInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.LocalDate

/**
 * 课表仓库：直连本校「智慧教务」（jw-api.fjpit.com）。
 *
 * 实现要点：
 * - 全部使用 OkHttp + JSON 解析，无需内嵌脚本引擎；
 * - 服务端只提供「单周课表」，一次同步要按周循环拉取再聚合周次；
 * - 学期起止日与总周数由 /semesterConfig 下发，不再本地推算。
 */
class ScheduleRepository(
    private val context: Context,
    private val settings: SettingsStore,
    private val cache: ScheduleCache,
    private val changes: CourseChangeStore,
    private val api: FjpitApi = FjpitApi(),
) {
    private val fetchMutex = Mutex()

    sealed interface SyncOutcome {
        data class Success(val schedule: CachedSchedule) : SyncOutcome
        data class Failure(val message: String) : SyncOutcome
    }

    /** 上次同步拿到的学期配置（总周数 / 开学日），供界面展示 */
    @Volatile
    var lastConfig: FjpitSemesterConfig? = null
        private set

    /**
     * 同步课表。onLog：阶段性进度日志（供登录后的获取进度页展示）。
     * 自动模式（requested == null）先用 /semesters 定位当前学期，
     * 再用 /semesterConfig 拿真实开学日与总周数，最后逐周拉取。
     */
    suspend fun sync(
        requested: TermSpec? = null,
        onLog: (String) -> Unit = {},
    ): SyncOutcome = withContext(Dispatchers.IO) {
        val s = settings.first()
        if (s.account.isBlank()) return@withContext SyncOutcome.Failure("尚未绑定账号")
        // 密码可能没被记住（用户没勾选），此时只能依赖已保存的 token+device；
        // 若登录态也失效，ensureSession 会给出「请重新输入密码」的明确提示，绝不猜测。
        val password = runCatching { Crypto.decrypt(s.passwordEnc) }.getOrNull().orEmpty()

        fetchMutex.withLock {
            try {
                onLog("连接福信智慧教务…")
                val session = ensureSession(s.account, password, s.fjpitToken, s.fjpitDevice, onLog)

                onLog("读取学期列表…")
                val semesters = api.semesters(session)
                val target = requested ?: pickCurrentSemester(semesters, onLog)
                if (target == null) return@withLock SyncOutcome.Failure("教务系统未返回可用学期")

                val semesterValue = target.toSemesterValue()
                onLog("获取 $semesterValue 学期配置…")
                val config = api.semesterConfig(session, semesterValue)
                lastConfig = config
                onLog("本学期共 ${config.totalWeeks} 周，开学日 ${config.startDate}")
                // 注：真实总周数（totalWeeks）在下面结合 endDate 修正后再用于拉取与落盘

                onLog("读取节次作息…")
                val sections = api.sectionConfig(session, "平潭校区", "冬令制")

                // 开学日：教务 startDate 常是「报到日」（如周三），教学周实际从**当周周一**起算。
                // 故一律对齐到 startDate 所在周的周一，再写入。
                val rawStart = parseDateToEpochDay(config.startDate)
                val alignedStart = rawStart?.let { LocalDate.ofEpochDay(it)
                    .with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY)) }
                // 教务 totalWeeks 有时只给到 16，但实际课表/智慧教务能显示到 20 周：
                // 用 endDate 反推真实周数，取两者较大值（上限 30），避免 17 周以后划不到/拉不到。
                val rawEnd = parseDateToEpochDay(config.endDate)
                val endDerivedWeeks = if (alignedStart != null && rawEnd != null) {
                    val days = rawEnd - alignedStart.toEpochDay()
                    if (days >= 0) (days / 7).toInt() + 1 else 0
                } else 0
                // 周数完全来自教务接口（semesterConfig 已修正为读 semestersConfig 嵌套字段），
                // endDate 反推只作兜底，不写死任何周数——保证任何账号登录后看到的范围一致。
                val totalWeeks = maxOf(config.totalWeeks, endDerivedWeeks).coerceIn(1, 30)
                if (totalWeeks != config.totalWeeks) {
                    onLog("教务 totalWeeks=${config.totalWeeks}，按 endDate 修正为 $totalWeeks 周")
                }
                val currentWeek = alignedStart?.let {
                    TermCalculator.weekOf(it, LocalDate.now()).coerceIn(1, totalWeeks)
                } ?: 1
                val oldCached = cache.load(target)?.takeIf { it.courses.isNotEmpty() }

                val aggregated = LinkedHashMap<String, CourseBlock>()
                var totalRows = 0
                // 增量刷新：已过去的周次直接复用上次缓存（展开回单周），只向教务拉当前周及以后；
                // 没有缓存时（首次/换学期）仍拉全学期。
                val fetchFrom = if (oldCached != null) currentWeek else 1
                var reused = 0
                if (oldCached != null && fetchFrom > 1) {
                    for (b in oldCached.courses) {
                        for (w in b.weeks) {
                            if (w < fetchFrom) {
                                mergeBlock(aggregated, b.copy(weeks = listOf(w)))
                                reused++
                            }
                        }
                    }
                    onLog("复用缓存中的过去 ${fetchFrom - 1} 周（$reused 条），刷新第 $fetchFrom–$totalWeeks 周…")
                } else {
                    onLog("并发拉取课表（共 $totalWeeks 周）…")
                }

                val weeksToFetch = fetchFrom..totalWeeks
                if (!weeksToFetch.isEmpty()) {
                    // 有界并发（最多 3 路）：串行 16 周太慢，全并发对服务器压力过大。
                    coroutineScope {
                        val sem = Semaphore(3)
                        val deferred = weeksToFetch.map { week ->
                            async(Dispatchers.IO) {
                                // 单周超时/失败不拖垮整次同步：教务对 17 周以后偶尔响应很慢
                                val rows = sem.withPermit {
                                    runCatching {
                                        kotlinx.coroutines.withTimeoutOrNull(12_000L) {
                                            api.schedule(session, semesterValue, week)
                                        }
                                    }.getOrNull()
                                }
                                week to rows
                            }
                        }
                        val failedWeeks = mutableListOf<Int>()
                        for (d in deferred) {
                            val (week, rows) = d.await()
                            if (rows == null) {
                                failedWeeks.add(week)
                                onLog("第 $week 周获取超时/失败，已跳过")
                                continue
                            }
                            totalRows += rows.size
                            for (row in rows) {
                                val block = parseRow(row, week) ?: continue
                                // ⚠ 分组键必须含教室（aggKey）：同一格子不同周的教室可能不同，
                                // 用 stableKey 会把它们并成一格、只留首周的教室，导致显示的教室是错的。
                                //      第7-8节 w11 在 208、第9-10节 w10 在 208，其余周在 209。
                                // 所以同一格要按教室拆成多条，每条带自己的周次。
                                mergeBlock(aggregated, block)
                            }
                        }
                        if (failedWeeks.isNotEmpty()) {
                            com.fengshao.school.data.log.AppLog.event(
                                "Sync", "week_failed",
                                "weeks" to failedWeeks.joinToString(","),
                                "totalWeeks" to totalWeeks,
                            )
                        }
                    }
                }
                onLog("共 $totalRows 条排课记录，合并为 ${aggregated.size} 个课程格")

                if (aggregated.isEmpty()) {
                    return@withLock SyncOutcome.Failure("该学期暂无课表数据，已保留上次成功获取的课程")
                }

                if (alignedStart != null) {
                    val alignedEpoch = alignedStart.toEpochDay()
                    val existing = s.termStartFor(target).toEpochDay()
                    // 两个条件任一成立就（重新）写入：① 还没写过；② 现有值与教务推算差 >= 3 天（纠正历史错值）
                    if (!s.hasTermStartFor(target) || kotlin.math.abs(existing - alignedEpoch) >= 3) {
                        settings.setTermStartEpochDay(alignedEpoch, target)
                        onLog("已按教务校历校准开学日 ${alignedStart}（周一对齐，原始 startDate=${config.startDate}）")
                    }
                    if (s.termWeeks != totalWeeks) settings.setTermWeeks(totalWeeks)
                }
                if (sections.isNotEmpty()) {
                    val periods = sections.map { sec ->
                        val (sh, sm) = splitTime(sec.start)
                        val (eh, em) = splitTime(sec.end)
                        PeriodTime(sec.section, sh, sm, eh, em)
                    }
                    settings.setPeriodTimes(periods)
                    onLog("已按教务作息写入 ${periods.size} 节时间表")
                }
                // 服务端每次响应都可能刷新 yxt_device，落盘最新值
                if (api.lastDeviceCookie.isNotBlank()) settings.setFjpitDevice(api.lastDeviceCookie)

                val user = runCatching { api.userInfo(session) }.getOrDefault(FjpitUser())

                val schedule = CachedSchedule(
                    xnm = target.xnm,
                    term = target.term,
                    fetchedAt = System.currentTimeMillis(),
                    student = StudentInfo(
                        name = user.realname.ifBlank { s.account },
                        studentId = user.username.ifBlank { s.account },
                        className = user.className,
                        department = user.department,
                    ),
                    courses = aggregated.values.sortedWith(compareBy({ it.dayOfWeek }, { it.startPeriod })),
                )

                onLog("检测课程异动并写入缓存…")
                val now = System.currentTimeMillis()
                val detected = if (oldCached != null &&
                    oldCached.xnm == schedule.xnm && oldCached.term == schedule.term &&
                    oldCached.courses.isNotEmpty()
                ) diffSchedule(oldCached, schedule, now) else emptyList()
                val isLatest = cache.save(schedule)
                if (isLatest) {
                    changes.save(detected)
                    settings.setLastSync(target.xnm, target.term, now)
                }
                onLog("完成：共 ${schedule.courses.size} 个课程格")
                SyncOutcome.Success(schedule)
            } catch (e: FjpitAuthException) {
                settings.clearFjpitSession()
                SyncOutcome.Failure("登录已过期，请重新登录")
            } catch (e: Exception) {
                SyncOutcome.Failure(e.message ?: e.javaClass.simpleName)
            }
        }
    }

    /** 用已存的 token 复用会话；token 缺失或失效时用学号密码重新登录 */
    private suspend fun ensureSession(
        account: String,
        password: String,
        savedToken: String,
        savedDevice: String,
        onLog: (String) -> Unit,
    ): FjpitSession {
        if (savedToken.isNotBlank() && savedDevice.isNotBlank()) {
            val probe = FjpitSession(savedToken, savedDevice)
            if (runCatching { api.userInfo(probe) }.isSuccess) {
                onLog("复用已有登录态")
                return probe
            }
            onLog("登录态已失效，重新登录…")
        }
        // 没有任何已保存的密码：既不能复用登录态，也不该乱试，把决定权交回用户
        if (password.isBlank()) {
            throw IllegalStateException("登录状态已过期，请重新输入学号密码登录")
        }
        // 教务端若开了图形验证码，纯接口登录不可行：连续错 5 次会锁号，绝不做猜测
        if (api.captchaRequired()) {
            val (uuid, _) = api.captcha()
            throw IllegalStateException("教务系统已开启图形验证码（uuid=$uuid），请在网页端登录后重试")
        }
        onLog("登录智慧教务…")
        val session = api.login(account, password)
        settings.saveFjpitSession(session.token, session.device)
        onLog("登录成功")
        return session
    }

    /** 从 /semesters 列表挑「最接近当前时间」的学期 */
    private fun pickCurrentSemester(
        list: List<FjpitSemester>,
        onLog: (String) -> Unit,
    ): TermSpec? {
        if (list.isEmpty()) return null
        val calendarTerm = TermCalculator.autoTerm()
        val cached = cache.load()?.takeIf { it.courses.isNotEmpty() }
        val calendarRank = calendarTerm.rank
        val sorted = list.sortedByDescending { it.xnm * 3 + it.term }
        val match = sorted.firstOrNull { it.xnm * 3 + it.term == calendarRank }
            ?: sorted.firstOrNull { it.xnm * 3 + it.term <= calendarRank }
            ?: sorted.lastOrNull()
        val picked = match?.let { TermSpec(it.xnm, it.term) }
        if (picked != null) onLog("目标学期 ${picked.label}")
        // 缓存学期比日历学期更新时沿用它，避免学期切换期课表变空
        if (cached != null && TermSpec(cached.xnm, cached.term).rank > (picked?.rank ?: 0)) {
            val cachedTerm = TermSpec(cached.xnm, cached.term)
            onLog("沿用已缓存的较新学期 ${cachedTerm.label}")
            return cachedTerm
        }
        return picked
    }

    private fun TermSpec.toSemesterValue(): String = "$xnm-${xnm + 1}-$term"

    /** 合并同一课程格子（aggKey 含教室）的多周记录 */
    private fun mergeBlock(aggregated: LinkedHashMap<String, CourseBlock>, block: CourseBlock) {
        val key = block.aggKey
        val prev = aggregated[key]
        aggregated[key] = if (prev == null) block else prev.copy(
            weeks = (prev.weeks + block.weeks).distinct().sorted(),
        )
    }

    /** 把 /api/schedule 的一行映射成课表格子 */
    private fun parseRow(row: JSONObject, week: Int): CourseBlock? {
        val name = row.optString("course").trim().ifBlank { return null }
        val day = row.optInt("DayIndex", 0)
        if (day !in 1..7) return null
        val show = row.optString("sectionsShow")
        val start = row.optString("startNode").toIntOrNull()
            ?: show.substringBefore('-').toIntOrNull() ?: return null
        val end = row.optString("endNode").toIntOrNull()
            ?: show.substringAfter('-', "").toIntOrNull() ?: start
        val realWeek = row.optInt("week", week).takeIf { it > 0 } ?: week
        return CourseBlock(
            name = name,
            place = row.optString("spaceName"),
            teacher = row.optString("teacherName"),
            campus = row.optString("xqmc"),
            dayOfWeek = day,
            startPeriod = start,
            endPeriod = end,
            weeks = listOf(realWeek),
            weeksText = "",
            className = row.optString("className"),
        )
    }

    /** "2026-09-09" / "2026-9-9" → epochDay */
    private fun parseDateToEpochDay(text: String): Long? {
        val parts = text.split("-").mapNotNull { it.trim().toIntOrNull() }
        if (parts.size != 3 || parts.any { it <= 0 }) return null
        return runCatching { LocalDate.of(parts[0], parts[1], parts[2]).toEpochDay() }.getOrNull()
    }

    /** "08:30:00" → (8, 30) */
    private fun splitTime(text: String): Pair<Int, Int> {
        val parts = text.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: 8
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        return h to m
    }

    /** 课程异动对比：按课名匹配，检测 新增 / 取消 / 调整（上课时间或教室变化） */
    private fun diffSchedule(old: CachedSchedule, new: CachedSchedule, now: Long): List<CourseChange> {
        fun key(c: CourseBlock) = Triple(c.dayOfWeek, c.startPeriod, c.endPeriod)
        val oldByName = old.courses.groupBy { it.name }
        val newByName = new.courses.groupBy { it.name }
        val out = mutableListOf<CourseChange>()
        fun dowName(d: Int): String = when (d) {
            1 -> "周一"; 2 -> "周二"; 3 -> "周三"; 4 -> "周四"; 5 -> "周五"; 6 -> "周六"; 7 -> "周日"
            else -> "周$d"
        }
        fun CourseBlock.slotDesc() = "${dowName(dayOfWeek)} $startPeriod-${endPeriod}节 · ${place.ifBlank { "待定" }}"

        for ((name, newList) in newByName) {
            val oldList = oldByName[name]
            when {
                oldList == null -> out += CourseChange(
                    type = ChangeType.ADDED, course = name,
                    detail = "新增 ${newList.minByOrNull { it.startPeriod }?.slotDesc().orEmpty()}",
                    detectedAt = now,
                )
                oldList.map { key(it) to it.place }.toSet() !=
                    newList.map { key(it) to it.place }.toSet() -> {
                    val o = oldList.minByOrNull { it.startPeriod } ?: continue
                    val n = newList.minByOrNull { it.startPeriod } ?: continue
                    out += CourseChange(
                        type = ChangeType.CHANGED, course = name,
                        detail = "${o.slotDesc()} → ${n.slotDesc()}",
                        detectedAt = now,
                    )
                }
            }
        }
        for ((name, oldList) in oldByName) {
            if (name !in newByName) {
                out += CourseChange(
                    type = ChangeType.REMOVED, course = name,
                    detail = "取消 ${oldList.minByOrNull { it.startPeriod }?.slotDesc().orEmpty()}",
                    detectedAt = now,
                )
            }
        }
        val order = mapOf(ChangeType.CHANGED to 0, ChangeType.ADDED to 1, ChangeType.REMOVED to 2)
        return out.sortedWith(compareBy({ order[it.type] ?: 3 }, { it.course }))
    }
}
