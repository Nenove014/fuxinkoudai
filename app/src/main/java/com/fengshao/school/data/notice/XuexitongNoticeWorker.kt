package com.fengshao.school.data.notice

import com.fengshao.school.data.xuexitong.*

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.fengshao.school.TimetableApp
import java.time.Duration
import java.util.concurrent.TimeUnit

/** 后台低频抓取学习通通知；首次建立基线，之后只推新增未读。 */
class XuexitongNoticeWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? TimetableApp ?: return Result.failure()
        val repository = app.container.xuexitong
        if (!repository.hasSession() || !repository.notifyEnabled()) {
            com.fengshao.school.data.log.AppLog.event("XuexitongWorker", "skip", "reason" to if (!repository.hasSession()) "no_session" else "notify_off")
            return Result.success()
        }
        com.fengshao.school.data.log.AppLog.event("XuexitongWorker", "start")
        return when (val result = repository.refresh()) {
            is XuexitongRefresh.Success -> {
                com.fengshao.school.data.log.AppLog.event("XuexitongWorker", "ok", "newUnread" to result.newUnread.size, "baseline" to result.firstBaseline)
                if (!result.firstBaseline && result.newUnread.isNotEmpty()) {
                    XuexitongNotifier.notifyNew(app, result.newUnread)
                }
                val unread = repository.unreadCount()
                val done = repository.doneTaskKeys()
                val dismissed = repository.dismissedTaskKeys()
                val topTitle = NoticeExtract.buildTasks(result.notices).firstOrNull {
                    it.key !in done && it.key !in dismissed
                }?.title.orEmpty()
                XuexitongNotifier.syncBadge(app, unread, topTitle)
                Result.success()
            }
            is XuexitongRefresh.NeedLogin -> {
                com.fengshao.school.data.log.AppLog.w("XuexitongWorker", "need_login")
                // 自动重登也失败时暂停轮询，避免每 30 分钟重复尝试。
                XuexitongNoticeScheduler.cancel(app)
                Result.success()
            }
            is XuexitongRefresh.Failure -> {
                com.fengshao.school.data.log.AppLog.w("XuexitongWorker", "fail attempt=$runAttemptCount ${result.message.take(80)}")
                if (runAttemptCount < 3) Result.retry() else Result.success()
            }
            XuexitongRefresh.NotConfigured -> Result.success()
        }
    }
}

object XuexitongNoticeScheduler {

    const val WORK_NAME = "xuexitong_notice_poll"
    const val PERIOD_MINUTES = 45L

    fun ensure(context: Context) {
        val request = PeriodicWorkRequestBuilder<XuexitongNoticeWorker>(
            Duration.ofMinutes(PERIOD_MINUTES),
        )
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
            .setInitialDelay(Duration.ofMinutes((0L..10L).random()))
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
