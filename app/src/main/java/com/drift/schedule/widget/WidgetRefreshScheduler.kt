package com.drift.schedule.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.drift.schedule.data.ScheduleRepository
import com.drift.schedule.data.nextTransitionTime
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/**
 * Offline daily fallback worker: re-renders the widget from local JSON cache
 * and ensures the next class-transition redraw is scheduled.
 */
class DailyScheduleRefreshWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return runCatching {
            DriftScheduleWidget().updateAll(applicationContext)
            WidgetRefreshScheduler.scheduleNextTransition(applicationContext)
            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }
}

/**
 * Offline transition worker: fires near the next class start, class end, or midnight
 * to keep "进行中 / XX分钟后 / 明日预告" fresh without any network calls.
 */
class TransitionRefreshWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return runCatching {
            DriftScheduleWidget().updateAll(applicationContext)
            WidgetRefreshScheduler.scheduleNextTransition(applicationContext)
            Result.success()
        }.getOrElse {
            Result.success()
        }
    }
}

object WidgetRefreshScheduler {

    private const val DAILY_WORK_NAME = "drift_schedule_daily_fallback"
    private const val TRANSITION_WORK_NAME = "drift_schedule_next_transition"

    fun scheduleDailyFallback(context: Context) {
        val request = PeriodicWorkRequestBuilder<DailyScheduleRefreshWorker>(
            24, TimeUnit.HOURS
        ).build()
        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            DAILY_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun scheduleNextTransition(context: Context) {
        val appContext = context.applicationContext
        val schedule = runCatching { ScheduleRepository(appContext).loadSchedule().schedule }.getOrNull()
        val now = LocalDateTime.now()
        val next = nextTransitionTime(schedule, now)
        val delayMs = Duration.between(now, next).toMillis().coerceIn(15_000L, 6 * 60 * 60 * 1000L)

        val request = OneTimeWorkRequestBuilder<TransitionRefreshWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .build()

        WorkManager.getInstance(appContext).enqueueUniqueWork(
            TRANSITION_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    suspend fun refreshNowAndScheduleNext(context: Context) {
        val appContext = context.applicationContext
        DriftScheduleWidget().updateAll(appContext)
        scheduleDailyFallback(appContext)
        scheduleNextTransition(appContext)
    }

    fun cancelAll(context: Context) {
        val wm = WorkManager.getInstance(context.applicationContext)
        wm.cancelUniqueWork(DAILY_WORK_NAME)
        wm.cancelUniqueWork(TRANSITION_WORK_NAME)
    }
}
