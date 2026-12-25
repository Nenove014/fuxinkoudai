package com.fengshao.school.data.pay

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import com.fengshao.school.data.log.AppLog as Log
import org.json.JSONObject
import java.security.MessageDigest

/** 微信支付唤起器：把支付参数封装为微信支付请求并交给微信客户端处理。 */
object WxPayLauncher {

    private const val TAG = "WxPayLauncher"

    private const val SDK_INT = 638058496

    private const val CHECKSUM_SALT = "mMcShCsTr"

    private const val HOST_PKG = "com.newcapec.mobile.ncp"

    /** 洗衣机充值场景使用的应用包名 */
    const val HOST_PKG_WASHER = "com.zhishan.washer"

    private const val WX_PKG = "com.tencent.mm"
    private const val WX_ENTRY_FALLBACK = "com.tencent.mm.plugin.base.stub.WXEntryActivity"

    data class WxPayParams(
        val appId: String,
        val partnerId: String,
        val prepayId: String,
        val nonceStr: String,
        val timeStamp: String,
        val packageValue: String,
        val sign: String,
    ) {
        companion object {
            /** 从 prepayOrder 的 paymsg JSON 构造 */
            fun from(paymsg: JSONObject): WxPayParams = WxPayParams(
                appId = paymsg.optString("appid"),
                partnerId = paymsg.optString("mchid").ifBlank { paymsg.optString("partnerid") },
                prepayId = paymsg.optString("prepayid"),
                nonceStr = paymsg.optString("noncestr"),
                timeStamp = paymsg.optString("timestamp"),
                packageValue = paymsg.optString("package", "Sign=WXPay"),
                sign = paymsg.optString("sign"),
            )
        }
    }

    /** 本机是否安装了宿主应用 */
    fun hasHostApp(context: Context): Boolean = runCatching {
        context.packageManager.getPackageInfo(HOST_PKG, 0)
        true
    }.getOrDefault(false)

    /** 本机是否装了微信 */
    fun hasWechat(context: Context): Boolean = runCatching {
        context.packageManager.getPackageInfo(WX_PKG, 0)
        true
    }.getOrDefault(false)

    /** 发起微信支付请求，返回是否已成功发出。flowId 用于把同一笔支付的日志串起来。 */
    fun launch(context: Context, p: WxPayParams, hostPkg: String = HOST_PKG, flowId: String = ""): Boolean {
        if (!hasWechat(context)) {
            Log.event(TAG, "wxpay_launch_fail", "flowId" to flowId.ifBlank { null }, "reason" to "wechat_not_installed")
            return false
        }

        val transaction = "pay" + System.currentTimeMillis()
        val content = "weixin://sendreq?appid=" + p.appId
        val actualPkg = context.packageName
        val entry = resolvePayEntry(context)
        val token = queryToken(context, p.appId, flowId)
        Log.event(
            TAG,
            "wxpay_launch_start",
            "flowId" to flowId.ifBlank { null },
            "appId" to p.appId,
            "mchId" to p.partnerId,
            "prepayIdPrefix" to p.prepayId.take(12),
            "actualPkg" to actualPkg,
            "claimedAppPackage" to hostPkg,
            "wechat" to pkgVersion(context, WX_PKG),
            "hostApp" to pkgVersion(context, hostPkg),
            "hostSig" to sigMd5(context, hostPkg),
            "hostUid" to pkgUid(context, hostPkg),
            "wechatSig" to sigMd5(context, WX_PKG),
            "wechatUid" to pkgUid(context, WX_PKG),
            "wechatUser" to (pkgUid(context, WX_PKG) / 100000),
            "sdkInt" to SDK_INT,
            "entry" to entry,
            "token" to if (token.isNullOrBlank()) "EMPTY" else "ok(len=${token.length})",
        )

        // ---- PayReq.toBundle() 等价 ----
        val bundle = Bundle().apply {
            // BaseReq.toBundle
            putInt("_wxapi_command_type", 5)               // COMMAND_PAY_BY_WX
            putString("_wxapi_basereq_transaction", transaction)
            putString("_wxapi_basereq_openid", "")
            // PayReq.toBundle
            putString("_wxapi_payreq_appid", p.appId)
            putString("_wxapi_payreq_partnerid", p.partnerId)
            putString("_wxapi_payreq_prepayid", p.prepayId)
            putString("_wxapi_payreq_noncestr", p.nonceStr)
            putString("_wxapi_payreq_timestamp", p.timeStamp)
            putString("_wxapi_payreq_packagevalue", p.packageValue)
            putString("_wxapi_payreq_sign", p.sign)
            putString("_wxapi_payreq_extdata", "")
            putString("_wxapi_payreq_sign_type", "")
        }

        val checksum = checksum(content, SDK_INT, hostPkg)
        val intent = Intent().apply {
            setClassName(WX_PKG, entry)
            putExtras(bundle)
            putExtra("_mmessage_sdkVersion", SDK_INT)
            putExtra("_mmessage_appPackage", hostPkg)
            putExtra("_mmessage_content", content)
            putExtra("_mmessage_checksum", checksum)
            putExtra("_message_token", token ?: "")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }

        return try {
            if (Build.VERSION.SDK_INT < 29) {
                context.startActivity(intent)
            } else {
                PendingIntent.getActivity(
                    context, 3, intent,
                    PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                    .send(context, 4, null, null, null)
            }
            Log.event(
                TAG,
                "wxpay_launch_ok",
                "flowId" to flowId.ifBlank { null },
                "via" to if (Build.VERSION.SDK_INT < 29) "startActivity" else "PendingIntent",
                "prepayIdPrefix" to p.prepayId.take(12),
            )
            true
        } catch (e: Exception) {
            Log.e(
                TAG,
                "wxpay_launch_fail flowId=${flowId.ifBlank { "-" }} actualPkg=$actualPkg claimedAppPackage=$hostPkg appId=${p.appId} " +
                    "${e.javaClass.simpleName}: ${e.message}",
                e,
            )
            false
        }
    }

    private fun checksum(content: String, sdkInt: Int, pkg: String): ByteArray {
        val raw = (content + sdkInt + pkg + CHECKSUM_SALT).substring(1, 9)
        val md5 = MessageDigest.getInstance("MD5").digest(raw.toByteArray())
        return md5.joinToString("") { "%02x".format(it) }.toByteArray()
    }

    /** 微信支付入口 Activity：优先微信 metaData，失败回退 stub */
    private fun resolvePayEntry(context: Context): String {
        return try {
            context.packageManager.getApplicationInfo(WX_PKG, PackageManager.GET_META_DATA)
                .metaData?.getString("com.tencent.mm.BuildInfo.OPEN_SDK_PAY_ENTRY_CLASSNAME")
                ?: WX_ENTRY_FALLBACK
        } catch (e: Exception) {
            Log.w(TAG, "resolvePayEntry fallback: ${e.javaClass.simpleName}: ${e.message}")
            WX_ENTRY_FALLBACK
        }
    }

    /** 查询开放 SDK token，失败返回 null。 */
    private fun queryToken(context: Context, appId: String, flowId: String): String? = try {
        val result = context.contentResolver.query(
            Uri.parse("content://com.tencent.mm.sdk.comm.provider/genTokenForOpenSdk"),
            null, null, arrayOf(appId, SDK_INT.toString()), null
        )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        if (result.isNullOrBlank()) {
            Log.w(TAG, "queryToken empty flowId=${flowId.ifBlank { "-" }} appId=$appId（可能调用包未在微信开放平台登记或被拒绝）")
            null
        } else {
            result
        }
    } catch (e: Exception) {
        Log.w(TAG, "queryToken fail flowId=${flowId.ifBlank { "-" }} appId=$appId ${e.javaClass.simpleName}: ${e.message}")
        null
    }

    /** 包签名证书 MD5 */
    private fun sigMd5(context: Context, pkg: String): String = runCatching {
        val pm = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES)
        }
        val certs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners ?: info.signingInfo?.signingCertificateHistory
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        }
        val bytes = certs?.firstOrNull()?.toByteArray() ?: return@runCatching "?"
        MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it) }
    }.getOrDefault("未安装")

    /** 包的 uid（/100000 得到所属系统用户号，非 0 即多开/分身空间） */
    private fun pkgUid(context: Context, pkg: String): Int = runCatching {
        context.packageManager.getPackageUid(pkg, 0)
    }.getOrDefault(-1)

    private fun pkgVersion(context: Context, pkg: String): String = runCatching {
        val info = context.packageManager.getPackageInfo(pkg, 0)
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
        "${info.versionName ?: "?"}($code)"
    }.getOrDefault("未安装")
}
