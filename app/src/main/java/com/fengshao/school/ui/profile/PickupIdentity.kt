package com.fengshao.school.ui.profile
import com.fengshao.school.i18n.I18n
import com.fengshao.school.R

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * 取件身份码直达：跳淘宝 / 拼多多 App 里**用户自己的**身份码页面，
 * 亮出的码在任何支持该平台的驿站都能扫——不绑定具体校区或站点。
 *
 * 深链入口参考 MIT 协议项目 PickTool（详见 THIRD_PARTY_NOTICES.md；原项目
 * Destination.java）。这些是第三方 App 的内部页面入口，不是稳定开放 API，
 * 对方版本更新后可能失效，所以按「深链 → 直接拉起 App → 网页版」三级兜底。
 */
enum class PickupTarget(
    private val titleRes: Int,
    private val subtitleRes: Int,
    val packageName: String,
    val deepLinks: List<String>,
    val webFallback: String,
) {
    TAOBAO(
        titleRes = R.string.i18n_0308,
        subtitleRes = R.string.i18n_0309,
        packageName = "com.taobao.taobao",
        deepLinks = listOf(
            "taobao://m.taobao.com/tbopen/index.html?h5Url=https%3A%2F%2Fpages-fast.m.taobao.com%2Fwow%2Fz%2Funiapp%2F1011717%2Flast-mile-fe%2Fend-collect-platform%2Fidentity-code%3Fx-ssr%3Dtrue",
            "tbopen://m.taobao.com/tbopen/index.html?h5Url=https%3A%2F%2Fpages-fast.m.taobao.com%2Fwow%2Fz%2Funiapp%2F1011717%2Flast-mile-fe%2Fend-collect-platform%2Fidentity-code%3Fx-ssr%3Dtrue",
        ),
        webFallback = "https://pages-fast.m.taobao.com/wow/z/uniapp/1011717/last-mile-fe/end-collect-platform/identity-code?x-ssr=true",
    ),
    PINDUODUO(
        titleRes = R.string.i18n_0310,
        subtitleRes = R.string.i18n_0311,
        packageName = "com.xunmeng.pinduoduo",
        deepLinks = listOf(
            "pinduoduo://com.xunmeng.pinduoduo/mdkd/package?tab=ID_CODE&entry_source=11&refer_page_name=login&refer_page_sn=10169",
            "pinduoduo://com.xunmeng.pinduoduo/mdkd/package?tab=ID_CODE&entry_source=11",
            "pinduoduo://com.xunmeng.pinduoduo/mdkd/package",
        ),
        webFallback = "https://m.pinduoduo.net/mdkd/package?entry_source=18&extra_params=from_wx_jump%3D1&p_channel=0",
    );

    val title: String get() = I18n.t(titleRes)
    val subtitle: String get() = I18n.t(subtitleRes)
}

/** 依次尝试深链、拉起 App、浏览器网页版；全部失败返回 false（由调用方提示）。 */
fun Context.openPickupTarget(target: PickupTarget): Boolean {
    for (link in target.deepLinks) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link)).apply {
            setPackage(target.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { startActivity(intent) }.isSuccess) {
            com.fengshao.school.data.log.AppLog.event("Pickup", "open", "target" to target.name, "via" to "deeplink")
            return true
        }
    }
    // 深链失效（对方版本更新）：先直接拉起 App 让用户自己找到页面
    packageManager.getLaunchIntentForPackage(target.packageName)?.let {
        if (runCatching { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) {
            com.fengshao.school.data.log.AppLog.event("Pickup", "open", "target" to target.name, "via" to "app")
            return true
        }
    }
    // 没装 App：退到网页版身份码页（浏览器里登录后同样能亮码）
    val web = Intent(Intent.ACTION_VIEW, Uri.parse(target.webFallback))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val ok = runCatching { startActivity(web) }.isSuccess
    com.fengshao.school.data.log.AppLog.event("Pickup", "open", "target" to target.name, "via" to if (ok) "web" else "failed")
    return ok
}
