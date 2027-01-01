package com.fengshao.school.data.pay

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.fengshao.school.data.log.AppLog as Log
import com.alipay.sdk.app.PayTask
import java.net.URLEncoder

/** 支付宝支付唤起器：优先快捷支付串，失败回退宿主收银台。payV2 是阻塞调用，必须子线程执行。 */
object AlipayLauncher {

    private const val TAG = "AlipayLauncher"

    /** 支付宝结果码 */
    const val RESULT_SUCCESS = "9000"      // 支付成功
    const val RESULT_PROCESSING = "8000"   // 处理中
    const val RESULT_FAILED = "4000"       // 失败
    const val RESULT_CANCELLED = "6001"    // 用户取消
    const val RESULT_NETWORK_ERR = "6002"   // 网络异常

    /** 本机是否装了支付宝 */
    fun hasAlipay(context: Context): Boolean = runCatching {
        context.packageManager.getPackageInfo("com.eg.android.AlipayGphone", 0)
        true
    }.getOrDefault(false)

    /** payV2 的完整回执：status 结果码 + result/memo 原始字段（失败原因常在 memo/result 里） */
    data class PayOutcome(
        val status: String?,
        val result: String = "",
        val memo: String = "",
    )

    /**
     * 调起支付宝支付，返回完整回执。
     *
     * @param activity 支付宝 SDK 的 PayTask 构造函数要求 Activity（内部要起 H5PayActivity），
     *                 因此调用方必须传当前 Activity，不能传 Application context。
     * @param alipayParam prepayOrder paymsg 里的 alipayparam 原文（未做任何转义处理）
     */
    fun payDetailed(activity: Activity, alipayParam: String): PayOutcome {
        return try {
            // payV2 阻塞直到用户在支付宝内完成/取消，调用方必须在 IO 线程
            val result = PayTask(activity).payV2(alipayParam, true)
            Log.i(TAG, "payV2 result=$result")
            PayOutcome(
                status = result?.get("resultStatus"),
                result = result?.get("result").orEmpty(),
                memo = result?.get("memo").orEmpty(),
            )
        } catch (e: Throwable) {
            Log.e(TAG, "payV2 fail: ${e.message}", e)
            PayOutcome(status = null, memo = e.message.orEmpty())
        }
    }

    /**
     * 调起支付宝支付（兼容旧调用方）。
     *
     * @return 支付宝 resultStatus 码（9000/8000/4000/6001/6002），异常返回 null
     */
    fun pay(activity: Activity, alipayParam: String): String? = payDetailed(activity, alipayParam).status

    /** 把支付宝 resultStatus 翻译成给用户看的文案 */
    fun describe(status: String?): String = when (status) {
        RESULT_SUCCESS -> com.fengshao.school.i18n.I18n.tri("支付成功", "Paid", "ชำระเงินสำเร็จ")
        RESULT_PROCESSING -> com.fengshao.school.i18n.I18n.tri("支付处理中，请稍后刷新查看到账", "Processing — refresh later to check", "กำลังดำเนินการ โปรดรีเฟรชภายหลัง")
        RESULT_CANCELLED -> com.fengshao.school.i18n.I18n.tri("已取消支付", "Payment cancelled", "ยกเลิกการชำระเงิน")
        RESULT_NETWORK_ERR -> com.fengshao.school.i18n.I18n.tri("网络连接异常，支付未完成", "Network error — payment not completed", "เครือข่ายผิดพลาด ชำระเงินไม่สำเร็จ")
        RESULT_FAILED -> com.fengshao.school.i18n.I18n.tri("支付失败", "Payment failed", "ชำระเงินไม่สำเร็จ")
        null -> com.fengshao.school.i18n.I18n.tri("支付宝调起失败，请确认已安装支付宝", "Could not open Alipay — is it installed?", "เปิด Alipay ไม่ได้ โปรดตรวจสอบการติดตั้ง")
        else -> com.fengshao.school.i18n.I18n.tri("支付未完成（$status）", "Payment not completed ($status)", "ชำระเงินไม่สำเร็จ ($status)")
    }

    /**
     * 结合回执原文翻译文案。
     *
     *
     * 收银台直接弹出该报错并返回 4000，属于学校商户侧配置问题，客户端无法修复，
     * 这里把原因说清楚并引导改用微信 / 官方收银台。
     */
    fun describe(outcome: PayOutcome): String {
        if (outcome.status == RESULT_SUCCESS || outcome.status == RESULT_PROCESSING ||
            outcome.status == RESULT_CANCELLED || outcome.status == RESULT_NETWORK_ERR
        ) return describe(outcome.status)
        val raw = outcome.result + " " + outcome.memo
        if (raw.contains("异常") && (raw.contains("商户") || raw.contains("商家"))) {
            return "支付宝通道暂不可用，请改用微信支付或官方收银台"
        }
        if (outcome.status == RESULT_FAILED && outcome.memo.isNotBlank() && !outcome.memo.contains("null")) {
            return "支付失败：${outcome.memo.take(60)}，请改用微信支付或官方收银台"
        }
        return describe(outcome.status)
    }

    /**
     * 用支付宝小程序支付单拉起支付宝：打开完美校园缴费 H5 的 confirmPay 页，
     * 用户点「确认支付」后由支付宝 H5 容器里的 `AlipayJSBridge.call("tradePay",{tradeNO})` 弹收银台。
     *
     * ⚠ item 里必须带 `roomItem.value`：H5 支付成功回调要读它拼 `payaccnum`，
     * 缺了会抛异常停在 confirmPay 页（不跳支付成功页，容易被重复点「确认支付」）。
     * 同时带 `from_source=index`，支付成功后标题为「支付成功」。
     *
     * @return true=已发出打开支付宝的 intent
     */
    fun launchMiniPay(
        context: Context,
        token: String,
        orderNo: String,
        thirdPayOrderNo: String,
        amountYuan: String,
        roomVerify: String,
        roomName: String,
        payProName: String,
        payProId: String = "2778",
        schoolCode: String = "2180",
    ): Boolean {
        val amt = runCatching {
            java.math.BigDecimal(amountYuan).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString()
        }.getOrDefault(amountYuan)
        val now = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.CHINA).format(java.util.Date())
        val discountItem = org.json.JSONObject()
            .put("originalAmount", amt)
            .put("discountsAmount", "0.00")
            .put("actualAmount", amt)
            .put("orderno", orderNo)
        val item = org.json.JSONObject()
            .put("way", "aliMini")
            .put("thirdPayOrderno", thirdPayOrderNo)
            .put("orderno", orderNo)
            .put("flag", 2)
            .put("customerId", schoolCode)
            .put("customSchoolCode", "530")
            .put("payproname", payProName)
            .put("roomNumber", roomVerify)
            .put("roomname", roomName)
            .put("roomItem", org.json.JSONObject().put("value", roomVerify).put("name", roomName))
            .put("id", payProId.toIntOrNull() ?: payProId)
            .put("paywayid", "0107")
            .put("payname", "支付宝")
            .put("createtime", now)
            .put("orderDes", payProName)
            .put("description", payProName)
            .put("from_source", "index")
            .put("discountsInfo", org.json.JSONObject()
                .put("discountsInfoFlag", false)
                .put("projectDiscountsInfo", org.json.JSONArray().put(discountItem)))
        fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
        val h5 = "https://cloudpaygateway.59wanmei.com:8087/pay/index.html" +
            "?token=${enc(token)}&_timestamp=${System.currentTimeMillis()}&customerId=$schoolCode" +
            "#/confirmPay?item=${enc(item.toString())}"
        val scheme = "alipays://platformapi/startapp?appId=20000067&url=${enc(h5)}"
        return try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, android.net.Uri.parse(scheme))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            Log.i(TAG, "launchMiniPay ok orderNo=$orderNo")
            true
        } catch (e: Exception) {
            Log.e(TAG, "launchMiniPay fail: ${e.message}", e)
            false
        }
    }

    /**
     * 拉起宿主收银台。
     * @param cashDeskData createPayOrder 返回的 cashDeskData 原文（含 orderInfo + type）
     * @return true=已发出 intent
     */
    fun launchHostCashier(context: Context, cashDeskData: String): Boolean {
        val encoded = URLEncoder.encode(cashDeskData, "UTF-8")
        val uri = "wanxiao://17wanxiao.com?page=payway" +
            "&iosLaunchType=iosLaunchTypeModal&data=$encoded"
        return try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, android.net.Uri.parse(uri))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            Log.i(TAG, "launchHostCashier ok")
            true
        } catch (e: Exception) {
            Log.e(TAG, "launchHostCashier fail: ${e.message}")
            // 退一步：直接拉完美校园支付主入口（Manifest 里注册过这个 action）
            try {
                context.startActivity(
                    Intent("net.newcapec.wanxiao.pay.action.main")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                true
            } catch (e2: Exception) {
                Log.e(TAG, "fallback PayMainActivity fail: ${e2.message}")
                false
            }
        }
    }

    /** 本机是否安装了宿主应用 */
    fun hasHostApp(context: Context): Boolean = runCatching {
        context.packageManager.getPackageInfo("com.newcapec.mobile.ncp", 0)
        true
    }.getOrDefault(false)
}
