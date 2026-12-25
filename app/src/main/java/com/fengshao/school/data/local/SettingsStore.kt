package com.fengshao.school.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.fengshao.school.data.model.BusyBlock
import com.fengshao.school.data.TermSpec
import com.fengshao.school.data.TermCalculator
import com.fengshao.school.data.model.CourseMeta
import com.fengshao.school.data.model.PeriodTime
import com.fengshao.school.data.model.defaultPeriodTimes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.time.LocalDate

/** 福建信息职业技术学院 智慧教务接口基址 */
const val DEFAULT_BASE_URL = "https://jw-api.fjpit.com"

/** 已保存的教务账号快照（多账号切换用） */
data class SavedAccount(
    val account: String,
    val passwordEnc: String = "",
    val fjpitToken: String = "",
    val fjpitDevice: String = "",
    val termStartEpochDay: Long = 0L,
    val termStartXnm: Int = 0,
    val termStartTerm: Int = 0,
    val lastXnm: Int = 0,
    val lastTerm: Int = 0,
    val lastSyncAt: Long = 0L,
) {
    /** 是否具备恢复登录的能力（有 token 或有密码） */
    val hasCredential: Boolean get() = fjpitToken.isNotBlank() || passwordEnc.isNotBlank()
}

data class AppSettings(
    val account: String = "",
    val passwordEnc: String = "",
    /** 已保存的教务账号列表（激活账号排在首位且为实时值） */
    val savedAccounts: List<SavedAccount> = emptyList(),
    val baseUrl: String = DEFAULT_BASE_URL,
    /** 智慧教务登录态：ba-token（登录返回的 token） */
    val fjpitToken: String = "",
    /** 智慧教务登录态：yxt_device（服务端 Set-Cookie 下发的设备指纹） */
    val fjpitDevice: String = "",
    val rememberPassword: Boolean = true,
    val autoSync: Boolean = true,
    val predictiveBack: Boolean = false,
    /** 外观：system / light / dark */
    val themeMode: String = "system",
    val welcomeInitialized: Boolean = false,
    val welcomeCompleted: Boolean = false,
    val welcomeStep: Int = 0,
    /** 0 表示自动推算学期起始日 */
    val termStartEpochDay: Long = 0L,
    val termStartXnm: Int = 0,
    val termStartTerm: Int = 0,
    val lastXnm: Int = 0,
    val lastTerm: Int = 0,
    val lastSyncAt: Long = 0L,
    val periodTimesJson: String = "",
    /** 学期总周数（默认 16 周） */
    val termWeeks: Int = 20,
    /** 课表是否显示周六周日（默认开） */
    val showWeekend: Boolean = true,
    /** 本地隐藏的课程（stableKey 集合，仅影响显示，不影响同步数据） */
    val hiddenCourses: Set<String> = emptySet(),
    /** 桌面 Widget 课程显示简称（课名→简称） */
    val nameOverrides: Map<String, String> = emptyMap(),
    /** 每门课的本地标签：类型 / 学分 / 硬核标记（统计页画像用） */
    val courseMeta: Map<String, CourseMeta> = emptyMap(),
    /** 总学费（元），用于学费回本统计 */
    val tuitionFee: Int = 6000,
    /** 用户手动添加的课程（本地，与教务课表合并显示） */
    val customCourses: List<com.fengshao.school.data.model.CustomCourse> = emptyList(),
    /** 统计页「空闲时间块分析」：用户手动添加的每周重复事务占用 */
    val busyBlocks: List<BusyBlock> = emptyList(),
    /** 用户点了「不再提示这个版本」的版本号，同一个版本不再弹更新 */
    val skippedUpdateVersion: String = "",
    /** 上次检查更新的时间（毫秒），用于自动检查的频控 */
    val lastUpdateCheckAt: Long = 0L,
    /** 课表顶部自定义名称（空 = 默认问候语） */
    val profileName: String = "",
    /** 课表顶部名称下方自定义文案（空 = 显示天气） */
    val profileMotto: String = "",
    /** 「我的」页个性签名（与课程首页的自定义文案互不冲突） */
    val profileSignature: String = "",
    /** 头像版本戳（0 = 未设置；图片存 filesDir/profile_avatar.jpg） */
    val profileAvatarVersion: Long = 0L,
    /** 头像圆角百分比（0=直角，50=正圆；默认 50 与 QQ 圆形头像一致） */
    val profileAvatarCorner: Int = 50,
    /** 头像旋转速度（度/秒，0 = 不旋转；0..60） */
    val profileAvatarSpinSpeed: Int = 0,
    /** 头像旋转方向：true = 顺时针，false = 逆时针 */
    val profileAvatarSpinClockwise: Boolean = true,
    /** 「我的」页头像背景（封面图）版本戳（0 = 未设置；图片存 filesDir/profile_cover.jpg） */
    val profileCoverVersion: Long = 0L,
    /** 性别：male / female / secret（设置页头像下方显示性别图标） */
    val profileGender: String = "secret",
    /** 抽拉卡片背景图版本戳（0 = 未设置；图片存 filesDir/drawer_bg.jpg） */
    val drawerBackgroundVersion: Long = 0L,
    /** 抽拉卡片背景契合度：fill/fit/stretch/tile/center/crop */
    val drawerBackgroundFit: String = "crop",
    /** 课程 / 电费 / 洗衣机 / 我的 四个底栏页背景图版本戳（0 = 未设置） */
    val pageBgScheduleVersion: Long = 0L,
    val pageBgElecVersion: Long = 0L,
    val pageBgWasherVersion: Long = 0L,
    val pageBgProfileVersion: Long = 0L,
    val pageBgScheduleFit: String = "crop",
    val pageBgElecFit: String = "crop",
    val pageBgWasherFit: String = "crop",
    val pageBgProfileFit: String = "crop",
    /** 开屏启动图版本戳（0 = 未设置，不显示启动图） */
    val splashVersion: Long = 0L,
    val splashFit: String = "crop",
    /** 各自定义背景图透明度（0..1，越高越明显） */
    val drawerBackgroundAlpha: Float = 0.85f,
    /** 课程页背景图透明度（与其他页面一致：控制图片本身，0..1） */
    val pageBgScheduleAlpha: Float = 0.85f,
    val pageBgElecAlpha: Float = 0.85f,
    val pageBgWasherAlpha: Float = 0.85f,
    val pageBgProfileAlpha: Float = 0.85f,
    val splashAlpha: Float = 0.9f,
    /** 课程卡片版式：a 清新马卡龙 / c 玻璃描边 / d 撞色顶栏 / e 手账便签（默认 e） */
    val courseCardStyle: String = "e",
    /** 学校名（空 = 显示默认校名） */
    val schoolName: String = "",
    /** 毕业日期（epochDay；0 = 未设置） */
    val graduationEpochDay: Long = 0L,
    /** 生日（epochDay，仅月日有效；0 = 未设置） */
    val birthdayEpochDay: Long = 0L,
    /** 顶部名称下方文案模式：weather / custom / graduation / birthday */
    val profileMottoMode: String = "weather",
) {
    fun hasTermStartFor(term: TermSpec): Boolean {
        if (termStartEpochDay <= 0) return false
        val ownerXnm = termStartXnm.takeIf { it > 0 } ?: lastXnm
        val ownerTerm = termStartTerm.takeIf { it > 0 } ?: lastTerm
        return ownerXnm == term.xnm && ownerTerm == term.term
    }

    fun termStartFor(term: TermSpec): LocalDate =
        if (hasTermStartFor(term)) runCatching { LocalDate.ofEpochDay(termStartEpochDay) }
            .getOrElse { TermCalculator.defaultTermStart(term.xnm, term.term) }
        else TermCalculator.defaultTermStart(term.xnm, term.term)

    fun periodTimes(): List<PeriodTime> =
        if (periodTimesJson.isBlank()) defaultPeriodTimes()
        else runCatching {
            json.decodeFromString(ListSerializer(PeriodTime.serializer()), periodTimesJson)
        }.getOrDefault(defaultPeriodTimes())
}

private val json = Json { ignoreUnknownKeys = true }

private val HIDDEN_SERIALIZER = ListSerializer(String.serializer())
private val strMapSerializer = MapSerializer(String.serializer(), String.serializer())
private val metaMapSerializer = MapSerializer(String.serializer(), CourseMeta.serializer())

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "timetable_settings")

class SettingsStore(private val context: Context) {

    private object Keys {
        val account = stringPreferencesKey("account")
        val passwordEnc = stringPreferencesKey("password_enc")
        val baseUrl = stringPreferencesKey("base_url")
        val fjpitToken = stringPreferencesKey("fjpit_token")
        val fjpitDevice = stringPreferencesKey("fjpit_device")
        val rememberPassword = booleanPreferencesKey("remember_password")
        val autoSync = booleanPreferencesKey("auto_sync")
        val predictiveBack = booleanPreferencesKey("predictive_back")
    val themeMode = stringPreferencesKey("theme_mode")
        val welcomeInitialized = booleanPreferencesKey("welcome_initialized")
        val welcomeCompleted = booleanPreferencesKey("welcome_completed")
        val welcomeStep = intPreferencesKey("welcome_step")
        val termStart = longPreferencesKey("term_start_epoch_day")
        val termStartXnm = intPreferencesKey("term_start_xnm")
        val termStartTerm = intPreferencesKey("term_start_term")
        val lastXnm = intPreferencesKey("last_xnm")
        val lastTerm = intPreferencesKey("last_term")
        val lastSyncAt = longPreferencesKey("last_sync_at")
        val periodTimes = stringPreferencesKey("period_times_json")
        val termWeeks = intPreferencesKey("term_weeks")
        val showWeekend = booleanPreferencesKey("show_weekend")
        val hiddenCourses = stringPreferencesKey("hidden_courses_json")
        val nameOverrides = stringPreferencesKey("name_overrides_json")
        val courseMeta = stringPreferencesKey("course_meta_json")
        val tuitionFee = intPreferencesKey("tuition_fee")
        val customCourses = stringPreferencesKey("custom_courses_json")
        val busyBlocks = stringPreferencesKey("busy_blocks_json")
        val skippedUpdateVersion = stringPreferencesKey("skipped_update_version")
        val lastUpdateCheckAt = longPreferencesKey("last_update_check_at")
        val savedAccounts = stringPreferencesKey("saved_accounts_json")
        val profileName = stringPreferencesKey("profile_name")
        val profileMotto = stringPreferencesKey("profile_motto")
        val profileSignature = stringPreferencesKey("profile_signature")
        val profileAvatarVersion = longPreferencesKey("profile_avatar_version")
        val profileAvatarCorner = intPreferencesKey("profile_avatar_corner")
        val profileAvatarSpinSpeed = intPreferencesKey("profile_avatar_spin_speed")
        val profileAvatarSpinClockwise = booleanPreferencesKey("profile_avatar_spin_clockwise")
        val profileCoverVersion = longPreferencesKey("profile_cover_version")
        val profileGender = stringPreferencesKey("profile_gender")
        val drawerBackgroundVersion = longPreferencesKey("drawer_background_version")
        val drawerBackgroundFit = stringPreferencesKey("drawer_background_fit")
        val pageBgScheduleFit = stringPreferencesKey("page_bg_schedule_fit")
        val pageBgElecFit = stringPreferencesKey("page_bg_elec_fit")
        val pageBgWasherFit = stringPreferencesKey("page_bg_washer_fit")
        val pageBgProfileFit = stringPreferencesKey("page_bg_profile_fit")
        val splashFit = stringPreferencesKey("splash_fit")
        val drawerBackgroundAlpha = floatPreferencesKey("drawer_background_alpha")
        val pageBgScheduleAlpha = floatPreferencesKey("page_bg_schedule_alpha")
        val pageBgElecAlpha = floatPreferencesKey("page_bg_elec_alpha")
        val pageBgWasherAlpha = floatPreferencesKey("page_bg_washer_alpha")
        val pageBgProfileAlpha = floatPreferencesKey("page_bg_profile_alpha")
        val splashAlpha = floatPreferencesKey("splash_alpha")
        val pageBgScheduleVersion = longPreferencesKey("page_bg_schedule_version")
        val pageBgElecVersion = longPreferencesKey("page_bg_elec_version")
        val pageBgWasherVersion = longPreferencesKey("page_bg_washer_version")
        val pageBgProfileVersion = longPreferencesKey("page_bg_profile_version")
        val splashVersion = longPreferencesKey("splash_version")
        val courseCardStyle = stringPreferencesKey("course_card_style")
        val schoolName = stringPreferencesKey("school_name")
        val graduationDay = longPreferencesKey("graduation_epoch_day")
        val birthdayDay = longPreferencesKey("birthday_epoch_day")
        val profileMottoMode = stringPreferencesKey("profile_motto_mode")
    }

    val flow: Flow<AppSettings> = context.dataStore.data.map { p ->
        val active = p[Keys.account].orEmpty()
        val saved = decodeSaved(p[Keys.savedAccounts]).toMutableList()
        // 激活账号始终以实时键为准（兼容升级前的旧数据 / 首次写入）
        if (active.isNotBlank()) {
            saved.removeAll { it.account == active }
            saved.add(0, snapshotFrom(p, active))
        }
        AppSettings(
            account = active,
            passwordEnc = p[Keys.passwordEnc].orEmpty(),
            savedAccounts = saved,
            baseUrl = p[Keys.baseUrl]?.takeIf { it.isNotBlank() } ?: DEFAULT_BASE_URL,
            fjpitToken = decToken(p[Keys.fjpitToken].orEmpty()),
            fjpitDevice = p[Keys.fjpitDevice].orEmpty(),
            rememberPassword = p[Keys.rememberPassword] ?: true,
            autoSync = p[Keys.autoSync] ?: true,
            predictiveBack = p[Keys.predictiveBack] ?: false,
            themeMode = p[Keys.themeMode] ?: "system",
            welcomeInitialized = p[Keys.welcomeInitialized] ?: false,
            welcomeCompleted = p[Keys.welcomeCompleted] ?: false,
            welcomeStep = (p[Keys.welcomeStep] ?: 0).coerceIn(0, WelcomeProgress.LAST_STEP),
            termStartEpochDay = p[Keys.termStart] ?: 0L,
            termStartXnm = p[Keys.termStartXnm] ?: 0,
            termStartTerm = p[Keys.termStartTerm] ?: 0,
            lastXnm = p[Keys.lastXnm] ?: 0,
            lastTerm = p[Keys.lastTerm] ?: 0,
            lastSyncAt = p[Keys.lastSyncAt] ?: 0L,
            periodTimesJson = p[Keys.periodTimes].orEmpty(),
            termWeeks = (p[Keys.termWeeks] ?: 20).coerceIn(4, 30),
            showWeekend = p[Keys.showWeekend] ?: true,
            hiddenCourses = p[Keys.hiddenCourses]
                ?.let { raw -> runCatching { json.decodeFromString(HIDDEN_SERIALIZER, raw) }.getOrNull() }
                ?.toSet()
                ?: emptySet(),
            courseMeta = p[Keys.courseMeta]
                ?.let { raw ->
                    runCatching {
                        Json.decodeFromString(metaMapSerializer, raw)
                    }.getOrNull()
                }
                ?: emptyMap(),
            tuitionFee = p[Keys.tuitionFee] ?: 6000,
            customCourses = p[Keys.customCourses]
                ?.let { raw ->
                    runCatching {
                        Json.decodeFromString(ListSerializer(com.fengshao.school.data.model.CustomCourse.serializer()), raw)
                    }.getOrNull()
                }
                ?: emptyList(),
            nameOverrides = p[Keys.nameOverrides]
                ?.let { raw ->
                    runCatching {
                        Json.decodeFromString(strMapSerializer, raw)
                    }.getOrNull()
                }
                ?: emptyMap(),
            busyBlocks = p[Keys.busyBlocks]
                ?.let { raw ->
                    runCatching {
                        json.decodeFromString(ListSerializer(BusyBlock.serializer()), raw)
                    }.getOrNull()
                }
                ?: emptyList(),
            skippedUpdateVersion = p[Keys.skippedUpdateVersion].orEmpty(),
            lastUpdateCheckAt = p[Keys.lastUpdateCheckAt] ?: 0L,
            profileName = p[Keys.profileName].orEmpty(),
            profileMotto = p[Keys.profileMotto].orEmpty(),
            profileSignature = p[Keys.profileSignature].orEmpty(),
            profileAvatarVersion = p[Keys.profileAvatarVersion] ?: 0L,
            profileAvatarCorner = (p[Keys.profileAvatarCorner] ?: 50).coerceIn(0, 50),
            profileAvatarSpinSpeed = (p[Keys.profileAvatarSpinSpeed] ?: 0).coerceIn(0, 60),
            profileAvatarSpinClockwise = p[Keys.profileAvatarSpinClockwise] ?: true,
            profileCoverVersion = p[Keys.profileCoverVersion] ?: 0L,
            profileGender = p[Keys.profileGender]?.takeIf { it in setOf("male", "female", "secret") } ?: "secret",
            drawerBackgroundVersion = p[Keys.drawerBackgroundVersion] ?: 0L,
            drawerBackgroundFit = p[Keys.drawerBackgroundFit]?.takeIf { it in FIT_MODES } ?: "crop",
            pageBgScheduleVersion = p[Keys.pageBgScheduleVersion] ?: 0L,
            pageBgElecVersion = p[Keys.pageBgElecVersion] ?: 0L,
            pageBgWasherVersion = p[Keys.pageBgWasherVersion] ?: 0L,
            pageBgProfileVersion = p[Keys.pageBgProfileVersion] ?: 0L,
            pageBgScheduleFit = p[Keys.pageBgScheduleFit]?.takeIf { it in FIT_MODES } ?: "crop",
            pageBgElecFit = p[Keys.pageBgElecFit]?.takeIf { it in FIT_MODES } ?: "crop",
            pageBgWasherFit = p[Keys.pageBgWasherFit]?.takeIf { it in FIT_MODES } ?: "crop",
            pageBgProfileFit = p[Keys.pageBgProfileFit]?.takeIf { it in FIT_MODES } ?: "crop",
            splashVersion = p[Keys.splashVersion] ?: 0L,
            splashFit = p[Keys.splashFit]?.takeIf { it in FIT_MODES } ?: "crop",
            drawerBackgroundAlpha = (p[Keys.drawerBackgroundAlpha] ?: 0.85f).coerceIn(0f, 1f),
            pageBgScheduleAlpha = (p[Keys.pageBgScheduleAlpha] ?: 0.85f).coerceIn(0f, 1f),
            pageBgElecAlpha = (p[Keys.pageBgElecAlpha] ?: 0.85f).coerceIn(0f, 1f),
            pageBgWasherAlpha = (p[Keys.pageBgWasherAlpha] ?: 0.85f).coerceIn(0f, 1f),
            pageBgProfileAlpha = (p[Keys.pageBgProfileAlpha] ?: 0.85f).coerceIn(0f, 1f),
            splashAlpha = (p[Keys.splashAlpha] ?: 0.9f).coerceIn(0f, 1f),
            courseCardStyle = (p[Keys.courseCardStyle] ?: "e").takeIf { it in setOf("a", "c", "d", "e") } ?: "e",
            schoolName = p[Keys.schoolName].orEmpty(),
            graduationEpochDay = p[Keys.graduationDay] ?: 0L,
            birthdayEpochDay = p[Keys.birthdayDay] ?: 0L,
            profileMottoMode = p[Keys.profileMottoMode]
                ?: if (p[Keys.profileMotto].isNullOrBlank()) "weather" else "custom",
        )
    }

    suspend fun first(): AppSettings = flow.first()

    // ---------------- 敏感字段加密（教务 token 落盘统一走 Crypto） ----------------

    private fun encToken(raw: String): String =
        if (raw.isBlank()) "" else runCatching { Crypto.encrypt(raw) }.getOrDefault("")

    private fun decToken(raw: String): String =
        if (raw.isBlank()) "" else runCatching { Crypto.decrypt(raw) }.getOrNull().orEmpty()

    // ---------------- 多账号（教务）内部辅助 ----------------

    private fun decodeSaved(raw: String?): List<SavedAccount> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val acc = o.optString("account").trim()
                if (acc.isBlank()) return@mapNotNull null
                SavedAccount(
                    account = acc,
                    passwordEnc = o.optString("passwordEnc"),
                    fjpitToken = decToken(o.optString("fjpitToken")),
                    fjpitDevice = o.optString("fjpitDevice"),
                    termStartEpochDay = o.optLong("termStartEpochDay", 0L),
                    termStartXnm = o.optInt("termStartXnm", 0),
                    termStartTerm = o.optInt("termStartTerm", 0),
                    lastXnm = o.optInt("lastXnm", 0),
                    lastTerm = o.optInt("lastTerm", 0),
                    lastSyncAt = o.optLong("lastSyncAt", 0L),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeSaved(list: List<SavedAccount>): String {
        val arr = org.json.JSONArray()
        for (a in list) {
            arr.put(
                org.json.JSONObject()
                    .put("account", a.account)
                    .put("passwordEnc", a.passwordEnc)
                    .put("fjpitToken", encToken(a.fjpitToken))
                    .put("fjpitDevice", a.fjpitDevice)
                    .put("termStartEpochDay", a.termStartEpochDay)
                    .put("termStartXnm", a.termStartXnm)
                    .put("termStartTerm", a.termStartTerm)
                    .put("lastXnm", a.lastXnm)
                    .put("lastTerm", a.lastTerm)
                    .put("lastSyncAt", a.lastSyncAt)
            )
        }
        return arr.toString()
    }

    private fun snapshotFrom(p: Preferences, account: String) = SavedAccount(
        account = account,
        passwordEnc = p[Keys.passwordEnc].orEmpty(),
        fjpitToken = decToken(p[Keys.fjpitToken].orEmpty()),
        fjpitDevice = p[Keys.fjpitDevice].orEmpty(),
        termStartEpochDay = p[Keys.termStart] ?: 0L,
        termStartXnm = p[Keys.termStartXnm] ?: 0,
        termStartTerm = p[Keys.termStartTerm] ?: 0,
        lastXnm = p[Keys.lastXnm] ?: 0,
        lastTerm = p[Keys.lastTerm] ?: 0,
        lastSyncAt = p[Keys.lastSyncAt] ?: 0L,
    )

    /** 把当前激活账号的实时状态写回已保存账号列表（置顶） */
    private fun upsertActiveSaved(p: androidx.datastore.preferences.core.MutablePreferences) {
        val acc = p[Keys.account].orEmpty()
        if (acc.isBlank()) return
        val list = decodeSaved(p[Keys.savedAccounts]).filterNot { it.account == acc }.toMutableList()
        list.add(0, snapshotFrom(p, acc))
        p[Keys.savedAccounts] = encodeSaved(list)
    }

    private fun loadSavedInto(p: androidx.datastore.preferences.core.MutablePreferences, a: SavedAccount) {
        p[Keys.account] = a.account
        if (a.passwordEnc.isBlank()) p.remove(Keys.passwordEnc) else p[Keys.passwordEnc] = a.passwordEnc
        if (a.fjpitToken.isBlank()) p.remove(Keys.fjpitToken) else p[Keys.fjpitToken] = encToken(a.fjpitToken)
        if (a.fjpitDevice.isBlank()) p.remove(Keys.fjpitDevice) else p[Keys.fjpitDevice] = a.fjpitDevice
        p[Keys.termStart] = a.termStartEpochDay
        p[Keys.termStartXnm] = a.termStartXnm
        p[Keys.termStartTerm] = a.termStartTerm
        p[Keys.lastXnm] = a.lastXnm
        p[Keys.lastTerm] = a.lastTerm
        p[Keys.lastSyncAt] = a.lastSyncAt
    }

    suspend fun initializeWelcome(hasExistingProfile: Boolean) = context.dataStore.edit { p ->
        if (p[Keys.welcomeInitialized] != true) {
            val progress = WelcomeProgress.resolve(false, false, 0, hasExistingProfile)
            p[Keys.welcomeInitialized] = true
            p[Keys.welcomeCompleted] = progress.completed
            p[Keys.welcomeStep] = progress.step
        }
    }

    suspend fun setWelcomeStep(step: Int) = context.dataStore.edit {
        it[Keys.welcomeStep] = step.coerceIn(0, WelcomeProgress.LAST_STEP)
    }

    suspend fun completeWelcome() = context.dataStore.edit {
        it[Keys.welcomeInitialized] = true
        it[Keys.welcomeCompleted] = true
        it[Keys.welcomeStep] = WelcomeProgress.LAST_STEP
    }

    suspend fun restartWelcome() = context.dataStore.edit {
        it[Keys.welcomeInitialized] = true
        it[Keys.welcomeCompleted] = false
        it[Keys.welcomeStep] = 0
    }

    suspend fun saveCredentials(account: String, password: String?, baseUrl: String, remember: Boolean) {
        val oldAccount = first().account
        if (oldAccount.isNotBlank() && oldAccount != account) {
            // 换号前把旧账号的课表缓存固定到旧账号命名空间，避免串号
            ScheduleCache.pin(context.filesDir, oldAccount)
        }
        context.dataStore.edit { p ->
            val prev = p[Keys.account].orEmpty()
            if (prev != account) {
                if (prev.isNotBlank()) upsertActiveSaved(p) // 保留旧账号快照（含登录态）
                val existing = decodeSaved(p[Keys.savedAccounts]).firstOrNull { it.account == account }
                // 新登录：丢掉旧 token / 进度，保留目标账号的学期起点等配置
                p.remove(Keys.fjpitToken)
                p.remove(Keys.fjpitDevice)
                p.remove(Keys.lastXnm)
                p.remove(Keys.lastTerm)
                p.remove(Keys.lastSyncAt)
                if (existing != null && existing.termStartEpochDay > 0) {
                    p[Keys.termStart] = existing.termStartEpochDay
                    p[Keys.termStartXnm] = existing.termStartXnm
                    p[Keys.termStartTerm] = existing.termStartTerm
                } else {
                    p.remove(Keys.termStart)
                    p.remove(Keys.termStartXnm)
                    p.remove(Keys.termStartTerm)
                }
            } else {
                // 同账号重新登录：旧登录态作废，避免用旧 token 探活
                p.remove(Keys.fjpitToken)
                p.remove(Keys.fjpitDevice)
            }
            p[Keys.account] = account
            val allowPersist = !com.fengshao.school.data.guard.StartupCheck.isRuntimeFlagged()
            if (password != null && remember && allowPersist) {
                p[Keys.passwordEnc] = runCatching { Crypto.encrypt(password) }.getOrDefault("")
            } else {
                p.remove(Keys.passwordEnc)
            }
            p[Keys.baseUrl] = baseUrl
            p[Keys.rememberPassword] = remember
            upsertActiveSaved(p)
        }
        if (account.isNotBlank()) ScheduleCache.pin(context.filesDir, account)
    }

    suspend fun setBaseUrl(value: String) = context.dataStore.edit { it[Keys.baseUrl] = value }

    /** 保存智慧教务登录态（token + 设备指纹） */
    suspend fun saveFjpitSession(token: String, device: String) = context.dataStore.edit {
        it[Keys.fjpitToken] = encToken(token)
        it[Keys.fjpitDevice] = device
        upsertActiveSaved(it)
    }

    /** 只刷新设备指纹（服务端每次响应都可能换新的 yxt_device） */
    suspend fun setFjpitDevice(device: String) = context.dataStore.edit {
        if (device.isNotBlank()) {
            it[Keys.fjpitDevice] = device
            upsertActiveSaved(it)
        }
    }

    suspend fun clearFjpitSession() = context.dataStore.edit {
        it.remove(Keys.fjpitToken)
        it.remove(Keys.fjpitDevice)
        upsertActiveSaved(it)
    }

    // ---------------- 多账号切换 / 移除 ----------------

    /** 切换到已保存的教务账号；目标不存在或是当前账号返回 false */
    suspend fun switchAccount(target: String): Boolean {
        val cur = first().account
        if (target.isBlank() || target == cur) return false
        val raw = context.dataStore.data.map { it[Keys.savedAccounts] }.first()
        // 先确认目标存在（target != cur，所以只看历史列表）
        if (decodeSaved(raw).none { it.account == target }) return false
        if (cur.isNotBlank()) ScheduleCache.pin(context.filesDir, cur)
        var ok = false
        context.dataStore.edit { p ->
            if (p[Keys.account].orEmpty().isNotBlank()) upsertActiveSaved(p)
            val dest = decodeSaved(p[Keys.savedAccounts]).firstOrNull { it.account == target } ?: return@edit
            loadSavedInto(p, dest)
            upsertActiveSaved(p)
            ok = true
        }
        if (ok) ScheduleCache.pin(context.filesDir, target)
        return ok
    }

    /** 移除一个已保存的教务账号；若移除的是当前账号则自动切到剩余第一个账号 */
    suspend fun removeSavedAccount(target: String) {
        val cur = first().account
        if (cur.isNotBlank()) ScheduleCache.pin(context.filesDir, cur)
        context.dataStore.edit { p ->
            val list = decodeSaved(p[Keys.savedAccounts]).filterNot { it.account == target }.toMutableList()
            p[Keys.savedAccounts] = encodeSaved(list)
            if (p[Keys.account] == target) {
                p.remove(Keys.account)
                p.remove(Keys.passwordEnc)
                p.remove(Keys.fjpitToken)
                p.remove(Keys.fjpitDevice)
                p.remove(Keys.termStart)
                p.remove(Keys.termStartXnm)
                p.remove(Keys.termStartTerm)
                p.remove(Keys.lastXnm)
                p.remove(Keys.lastTerm)
                p.remove(Keys.lastSyncAt)
                val first = list.firstOrNull()
                if (first != null) {
                    loadSavedInto(p, first)
                    upsertActiveSaved(p)
                }
            }
        }
        val activeNow = first().account
        ScheduleCache.pin(context.filesDir, activeNow)
    }
    suspend fun setAutoSync(value: Boolean) = context.dataStore.edit { it[Keys.autoSync] = value }
    suspend fun setPredictiveBack(value: Boolean) = context.dataStore.edit { it[Keys.predictiveBack] = value }
    suspend fun setThemeMode(value: String) = context.dataStore.edit { it[Keys.themeMode] = value }
    suspend fun setTermStartEpochDay(value: Long, term: TermSpec) = context.dataStore.edit {
        it[Keys.termStart] = value
        it[Keys.termStartXnm] = term.xnm
        it[Keys.termStartTerm] = term.term
        upsertActiveSaved(it)
    }

    suspend fun setLastSync(xnm: Int, term: Int, at: Long) = context.dataStore.edit {
        val previousRank = (it[Keys.lastXnm] ?: 0) * 3 + (it[Keys.lastTerm] ?: 0)
        val incomingRank = xnm * 3 + term
        if (incomingRank > previousRank || (incomingRank == previousRank && at >= (it[Keys.lastSyncAt] ?: 0L))) {
            if ((it[Keys.termStart] ?: 0L) > 0 && it[Keys.termStartXnm] == null && previousRank > 0) {
                it[Keys.termStartXnm] = it[Keys.lastXnm] ?: 0
                it[Keys.termStartTerm] = it[Keys.lastTerm] ?: 0
            }
            it[Keys.lastXnm] = xnm
            it[Keys.lastTerm] = term
            it[Keys.lastSyncAt] = at
            upsertActiveSaved(it)
        }
    }

    suspend fun setPeriodTimes(list: List<PeriodTime>) = context.dataStore.edit {
        it[Keys.periodTimes] = json.encodeToString(ListSerializer(PeriodTime.serializer()), list)
    }

    suspend fun setTermWeeks(weeks: Int) = context.dataStore.edit {
        it[Keys.termWeeks] = weeks.coerceIn(4, 30)
    }

    suspend fun setShowWeekend(value: Boolean) = context.dataStore.edit {
        it[Keys.showWeekend] = value
    }

    /** 课表顶部自定义资料：名称、文案、头像版本戳/圆角/旋转（可选）、文案模式（可选） */
    suspend fun setProfileHeader(
        name: String,
        motto: String,
        avatarVersion: Long? = null,
        mottoMode: String? = null,
        avatarCorner: Int? = null,
        avatarSpinSpeed: Int? = null,
        avatarSpinClockwise: Boolean? = null,
    ) = context.dataStore.edit { p ->
        if (name.isBlank()) p.remove(Keys.profileName) else p[Keys.profileName] = name.trim()
        if (motto.isBlank()) p.remove(Keys.profileMotto) else p[Keys.profileMotto] = motto.trim()
        if (avatarVersion != null) p[Keys.profileAvatarVersion] = avatarVersion
        if (mottoMode != null) p[Keys.profileMottoMode] = mottoMode
        if (avatarCorner != null) p[Keys.profileAvatarCorner] = avatarCorner.coerceIn(0, 50)
        if (avatarSpinSpeed != null) p[Keys.profileAvatarSpinSpeed] = avatarSpinSpeed.coerceIn(0, 60)
        if (avatarSpinClockwise != null) p[Keys.profileAvatarSpinClockwise] = avatarSpinClockwise
    }

    suspend fun setProfileSignature(signature: String) = context.dataStore.edit { p ->
        if (signature.isBlank()) p.remove(Keys.profileSignature) else p[Keys.profileSignature] = signature.trim()
    }

    suspend fun setProfileCover(version: Long) = context.dataStore.edit { p ->
        if (version <= 0L) p.remove(Keys.profileCoverVersion) else p[Keys.profileCoverVersion] = version
    }

    suspend fun setProfileGender(gender: String) = context.dataStore.edit { p ->
        p[Keys.profileGender] = gender.takeIf { it in setOf("male", "female", "secret") } ?: "secret"
    }

    suspend fun setDrawerBackground(version: Long) = context.dataStore.edit { p ->
        if (version <= 0L) p.remove(Keys.drawerBackgroundVersion) else p[Keys.drawerBackgroundVersion] = version
    }

    /** 底栏页背景图：0=课程 1=电费 2=洗衣机 3=我的 */
    suspend fun setPageBackground(page: Int, version: Long) = context.dataStore.edit { p ->
        val key = when (page) {
            1 -> Keys.pageBgElecVersion
            2 -> Keys.pageBgWasherVersion
            3 -> Keys.pageBgProfileVersion
            else -> Keys.pageBgScheduleVersion
        }
        if (version <= 0L) p.remove(key) else p[key] = version
    }

    suspend fun setSplashImage(version: Long) = context.dataStore.edit { p ->
        if (version <= 0L) p.remove(Keys.splashVersion) else p[Keys.splashVersion] = version
    }

    suspend fun setCourseCardStyle(style: String) = context.dataStore.edit { p ->
        p[Keys.courseCardStyle] = style.takeIf { it in setOf("a", "c", "d", "e") } ?: "e"
    }

    /** 自定义图片契合度：drawer / schedule / elec / washer / profile / splash */
    suspend fun setImageFit(which: String, fit: String) = context.dataStore.edit { p ->
        val key = when (which) {
            "drawer" -> Keys.drawerBackgroundFit
            "schedule" -> Keys.pageBgScheduleFit
            "elec" -> Keys.pageBgElecFit
            "washer" -> Keys.pageBgWasherFit
            "profile" -> Keys.pageBgProfileFit
            "splash" -> Keys.splashFit
            else -> return@edit
        }
        p[key] = fit.takeIf { it in FIT_MODES } ?: "crop"
    }

    /** 自定义背景图透明度（0..1，越高越明显） */
    suspend fun setImageAlpha(which: String, alpha: Float) = context.dataStore.edit { p ->
        val key = when (which) {
            "drawer" -> Keys.drawerBackgroundAlpha
            "schedule" -> Keys.pageBgScheduleAlpha
            "elec" -> Keys.pageBgElecAlpha
            "washer" -> Keys.pageBgWasherAlpha
            "profile" -> Keys.pageBgProfileAlpha
            "splash" -> Keys.splashAlpha
            else -> return@edit
        }
        p[key] = alpha.coerceIn(0f, 1f)
    }

    suspend fun setSchoolName(name: String) = context.dataStore.edit { p ->
        if (name.isBlank()) p.remove(Keys.schoolName) else p[Keys.schoolName] = name.trim()
    }

    suspend fun setGraduationDay(epochDay: Long) = context.dataStore.edit { p ->
        if (epochDay <= 0L) p.remove(Keys.graduationDay) else p[Keys.graduationDay] = epochDay
    }

    suspend fun setBirthdayDay(epochDay: Long) = context.dataStore.edit { p ->
        if (epochDay <= 0L) p.remove(Keys.birthdayDay) else p[Keys.birthdayDay] = epochDay
    }

    suspend fun setHiddenCourses(hidden: Set<String>) = context.dataStore.edit {
        if (hidden.isEmpty()) it.remove(Keys.hiddenCourses)
        else it[Keys.hiddenCourses] = json.encodeToString(HIDDEN_SERIALIZER, hidden.toList())
    }

    /** 设置课程标签（类型/学分/硬核） */
    suspend fun setCourseMeta(fullName: String, meta: CourseMeta) = context.dataStore.edit { p ->
        val cur = runCatching {
            Json.decodeFromString(metaMapSerializer, p[Keys.courseMeta] ?: "{}")
        }.getOrNull() ?: emptyMap()
        p[Keys.courseMeta] = json.encodeToString(metaMapSerializer, cur + (fullName to meta))
    }

    /** 添加/删除用户手动课程 */
    suspend fun addCustomCourse(c: com.fengshao.school.data.model.CustomCourse) = context.dataStore.edit { p ->
        val cur = runCatching {
            Json.decodeFromString(ListSerializer(com.fengshao.school.data.model.CustomCourse.serializer()), p[Keys.customCourses] ?: "[]")
        }.getOrNull() ?: emptyList()
        p[Keys.customCourses] = json.encodeToString(
            ListSerializer(com.fengshao.school.data.model.CustomCourse.serializer()),
            cur + c,
        )
    }

    suspend fun removeCustomCourse(c: com.fengshao.school.data.model.CustomCourse) = context.dataStore.edit { p ->
        val cur = runCatching {
            Json.decodeFromString(ListSerializer(com.fengshao.school.data.model.CustomCourse.serializer()), p[Keys.customCourses] ?: "[]")
        }.getOrNull() ?: emptyList()
        val next = cur.filterNot { it == c }
        if (next.isEmpty()) p.remove(Keys.customCourses)
        else p[Keys.customCourses] = json.encodeToString(
            ListSerializer(com.fengshao.school.data.model.CustomCourse.serializer()),
            next,
        )
    }

    /** 设置总学费（元） */
    suspend fun setTuitionFee(fee: Int) = context.dataStore.edit {
        it[Keys.tuitionFee] = fee.coerceIn(0, 1_000_000)
    }

    /** 设置事务占用列表（空闲时间块分析用；空列表则清除 key） */
    suspend fun setBusyBlocks(list: List<BusyBlock>) = context.dataStore.edit {
        if (list.isEmpty()) it.remove(Keys.busyBlocks)
        else it[Keys.busyBlocks] = json.encodeToString(ListSerializer(BusyBlock.serializer()), list)
    }

    /** 设置某门课在桌面 Widget 上的显示简称（short 为空则恢复全称） */
    suspend fun setNameOverride(fullName: String, short: String) = context.dataStore.edit { p ->
        val cur = runCatching {
            Json.decodeFromString(strMapSerializer, p[Keys.nameOverrides] ?: "{}")
        }.getOrNull() ?: emptyMap()
        val next = if (short.isBlank()) cur - fullName else cur + (fullName to short)
        if (next.isEmpty()) p.remove(Keys.nameOverrides)
        else p[Keys.nameOverrides] = json.encodeToString(strMapSerializer, next)
    }

    /** 记住「这个版本不再提示」，下次同版本不再弹窗 */
    suspend fun skipUpdateVersion(version: String) = context.dataStore.edit {
        it[Keys.skippedUpdateVersion] = version
    }

    /** 记录一次检查更新的时间（自动检查的频控用） */
    suspend fun setLastUpdateCheckAt(at: Long) = context.dataStore.edit {
        it[Keys.lastUpdateCheckAt] = at
    }

    suspend fun logout() {
        val cur = first().account
        if (cur.isNotBlank()) ScheduleCache.pin(context.filesDir, cur)
        context.dataStore.edit { p ->
            val acc = p[Keys.account].orEmpty()
            if (acc.isNotBlank()) {
                val list = decodeSaved(p[Keys.savedAccounts]).filterNot { it.account == acc }
                p[Keys.savedAccounts] = encodeSaved(list)
            }
            p.remove(Keys.account)
            p.remove(Keys.passwordEnc)
            p.remove(Keys.fjpitToken)
            p.remove(Keys.fjpitDevice)
            p.remove(Keys.lastXnm)
            p.remove(Keys.lastTerm)
            p.remove(Keys.lastSyncAt)
        }
        ScheduleCache.pin(context.filesDir, "")
    }
}

/** 自定义图片契合度取值范围：填充/适应/拉伸/平铺/居中/跨区 */
private val FIT_MODES = setOf("fill", "fit", "stretch", "tile", "center", "crop")