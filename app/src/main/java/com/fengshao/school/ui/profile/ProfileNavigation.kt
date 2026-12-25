package com.fengshao.school.ui.profile
import com.fengshao.school.i18n.I18n
import com.fengshao.school.R

internal enum class ProfilePage(private val titleRes: Int) {
    HOME(R.string.i18n_0177), ACCOUNT(R.string.i18n_0365), PERSONAL_INFO(R.string.i18n_0366), TEACHING_ACCOUNT(R.string.i18n_0367),
    SCHEDULE(R.string.i18n_0368), TERM(R.string.i18n_0369), PERIODS(R.string.i18n_0370), COURSES(R.string.i18n_0371),
    SYNC(R.string.i18n_0372), TEACHING_SYNC(R.string.i18n_0373), SERVICES(R.string.i18n_0374), WASHER(R.string.i18n_0375),
    ELEC(R.string.i18n_0376), XUEXITONG(R.string.i18n_0377), DORM(R.string.dorm_account_title), APP(R.string.notify_perms_title), THEME(R.string.theme_title), THEME_PROFILE(R.string.theme_profile_title),
    THEME_DRAWER(R.string.i18n_1530), THEME_PAGES(R.string.i18n_1534), THEME_CARDS(R.string.i18n_1541), THEME_SPLASH(R.string.i18n_1536),
    THEME_PAGE_SCHEDULE(R.string.i18n_1545), THEME_PAGE_ELEC(R.string.i18n_1546), THEME_PAGE_WASHER(R.string.i18n_1547), THEME_PAGE_PROFILE(R.string.i18n_1548),
    ABOUT(R.string.i18n_0380),
    LICENSES(R.string.i18n_0338), INSIGHTS(R.string.i18n_0194),
    DOUBAO_NO_WM(R.string.i18n_0177), DOUYIN_NO_WM(R.string.i18n_0177);

    val title: String get() = I18n.t(titleRes)
}

internal fun pushProfilePage(stack: List<String>, page: ProfilePage): List<String> =
    if (stack.lastOrNull() == page.name) stack else stack + page.name
internal fun popProfilePage(stack: List<String>): List<String> = if (stack.size > 1) stack.dropLast(1) else listOf(ProfilePage.HOME.name)
internal fun maskAccount(account: String): String = when {
    account.isBlank() -> ""
    account.length <= 4 -> "****"
    account.length <= 8 -> account.take(2) + "****" + account.takeLast(2)
    account.length == 11 -> account.take(3) + "****" + account.takeLast(4)
    else -> account.take(4) + "****" + account.takeLast(4)
}