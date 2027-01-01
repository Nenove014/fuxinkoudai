package com.fengshao.school.notify

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.fengshao.school.data.elec.CloudPayApi
import com.fengshao.school.data.local.ElecStore
import com.fengshao.school.widget.ElecWidgetStore
import java.time.Duration

/**
 * 电费低电量后台巡检：定时用本机保存的完美校园 token + 房间查一次剩余电量，
 * 低于阈值发通知（[ElecLowNotifier]），顺便刷新电费小组件缓存。
 *
 * 不依赖用户停留电费页；没登录/没选房间时直接成功退出，不发任何网络请求。
 */
class ElecLowCheckWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext
        val store = ElecStore(app)
        val token = store.token()
        val room = store.roomVerify()
        if (token.isBlank() || room.isBlank()) {
            com.fengshao.school.data.log.AppLog.event("ElecWorker", "skip", "reason" to if (token.isBlank()) "not_logged_in" else "no_room")
            return Result.success()
        }
        com.fengshao.school.data.log.AppLog.event("ElecWorker", "start")
        return try {
            val api = CloudPayApi()
            api.establishSession(token)
            val rs = api.getRoomState(
                payProId = CloudPayApi.PAY_PRO_ID,
                schoolCode = CloudPayApi.SCHOOL_CODE,
                roomVerify = room,
            )
            runCatching {
                ElecWidgetStore.save(
                    app, rs.quantity, rs.unit,
                    store.roomDesc().ifBlank { rs.description },
                )
            }
            // 后台巡检也记一条读数，让「近 7 天柱状图 / 可用天数」在用户不打开 App 时也能积累数据
            val recorded = runCatching {
                rs.quantity.toDoubleOrNull()?.let { q ->
                    com.fengshao.school.data.local.ElecUsageStore(app)
                        .record("${store.phone()}|$room", q)
                    true
                } ?: false
            }.getOrElse { e ->
                com.fengshao.school.data.log.AppLog.w("ElecWorker", "record_fail ${e.javaClass.simpleName}: ${e.message}")
                false
            }
            com.fengshao.school.data.log.AppLog.event("ElecWorker", "ok", "quantity" to rs.quantity, "unit" to rs.unit, "recorded" to recorded)
            rs.quantity.toDoubleOrNull()?.let { ElecLowNotifier.onQuantity(app, it, store.roomDesc()) }
            Result.success()
        } catch (e: Exception) {
            com.fengshao.school.data.log.AppLog.w("ElecWorker", "fail attempt=${runAttemptCount} ${e.javaClass.simpleName}: ${e.message}")
            if (runAttemptCount < 2) Result.retry() else Result.success()
        }
    }
}

/** 电费低电量后台巡检调度（WorkManager 周期任务） */
object ElecLowScheduler {
    const val WORK_NAME = "elec_low_check"
    const val PERIOD_HOURS = 3L

    fun ensure(context: Context) {
        val request = PeriodicWorkRequestBuilder<ElecLowCheckWorker>(Duration.ofHours(PERIOD_HOURS))
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }
}
