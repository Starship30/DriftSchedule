package com.drift.schedule.automation

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.drift.schedule.MainActivity
import com.drift.schedule.R
import com.drift.schedule.data.AppPreferences
import com.drift.schedule.data.CourseEvent
import com.drift.schedule.data.CourseNoteRepository
import com.drift.schedule.data.ScheduleRepository
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

class ClassAutomationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        ClassAutomationManager.evaluateAndSchedule(context.applicationContext)
    }
}

/**
 * Coordinates two AlarmManager-driven class automations strictly from local offline schedule:
 * 1. Auto-Mute (DND): saves pre-class interruption filter / ringer mode at class start, switches
 *    to priority DND / silent, and restores original state automatically at class end.
 * 2. Ongoing Class Progress Notification: from 15 minutes before class start until class end,
 *    shows a low-disturbance ongoing lockscreen/status-bar progress notification, updating every
 *    minute and auto-canceling at class end.
 */
object ClassAutomationManager {

    private const val CHANNEL_ID = "drift_class_live_status"
    private const val NOTIFICATION_ID = 20261
    private const val REQ_AUTOMATION_ALARM = 40101
    private const val ACTION_AUTOMATION_TICK = "com.drift.schedule.action.CLASS_AUTOMATION_TICK"

    fun hasDndAccess(context: Context): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return nm.isNotificationPolicyAccessGranted
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun evaluateAndSchedule(context: Context) {
        val appContext = context.applicationContext
        val prefs = AppPreferences(appContext)
        val autoMute = prefs.autoMuteEnabled
        val ongoingStatus = prefs.ongoingStatusNotificationEnabled
        val dynamicIsland = prefs.dynamicIslandOverlayEnabled
        val needsLiveWindow = ongoingStatus || dynamicIsland

        if (!autoMute && prefs.isMutedByApp) {
            restoreOriginalAudioState(appContext, prefs)
        }
        if (!ongoingStatus) {
            cancelOngoingNotification(appContext)
        }
        if (!dynamicIsland) {
            DynamicIslandOverlayManager.dismiss(appContext)
        }
        if (!autoMute && !needsLiveWindow) {
            cancelNextAlarm(appContext)
            return
        }

        val schedule = runCatching { ScheduleRepository(appContext).loadSchedule().schedule }.getOrNull()
        if (schedule == null) {
            cancelOngoingNotification(appContext)
            DynamicIslandOverlayManager.dismiss(appContext)
            cancelNextAlarm(appContext)
            return
        }

        val now = LocalDateTime.now()
        val today = now.toLocalDate()
        val events = (schedule.eventsOn(today) + schedule.eventsOn(today.plusDays(1)))
            .sortedBy { it.start }

        val activeClass = events.firstOrNull { !now.isBefore(it.start) && now.isBefore(it.end) }
        val preClass = events.firstOrNull {
            val preStart = it.start.minusMinutes(15)
            !now.isBefore(preStart) && now.isBefore(it.start)
        }

        // 1. Handle Auto-Mute (DND)
        if (autoMute) {
            if (activeClass != null) {
                applyClassMute(appContext, prefs)
            } else if (prefs.isMutedByApp) {
                restoreOriginalAudioState(appContext, prefs)
            }
        }

        // 2. Handle Ongoing Class Progress Notification
        if (ongoingStatus) {
            when {
                activeClass != null -> postOngoingNotification(appContext, activeClass, now, isOngoing = true)
                preClass != null -> postOngoingNotification(appContext, preClass, now, isOngoing = false)
                else -> cancelOngoingNotification(appContext)
            }
        }

        // 3. Handle Dynamic Island Top Floating Capsule Overlay
        if (dynamicIsland) {
            val targetEvent = activeClass ?: preClass
            if (targetEvent != null) {
                val noteText = runCatching {
                    CourseNoteRepository(appContext).loadAll().resolveFor(targetEvent)?.text
                }.getOrNull()
                DynamicIslandOverlayManager.showOrUpdate(
                    context = appContext,
                    event = targetEvent,
                    now = now,
                    isOngoing = activeClass != null,
                    noteText = noteText
                )
            } else {
                DynamicIslandOverlayManager.dismiss(appContext)
            }
        }

        // 4. Schedule next precise AlarmManager wake-up
        val nextWake = computeNextWakeTime(now, events, autoMute, needsLiveWindow, activeClass, preClass)
        if (nextWake != null) {
            scheduleExactOrIdleAlarm(appContext, nextWake)
        } else {
            cancelNextAlarm(appContext)
        }
    }

    fun restoreIfMuted(context: Context) {
        val appContext = context.applicationContext
        val prefs = AppPreferences(appContext)
        if (prefs.isMutedByApp) {
            restoreOriginalAudioState(appContext, prefs)
        }
    }

    private fun applyClassMute(context: Context, prefs: AppPreferences) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.isNotificationPolicyAccessGranted) return
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

        if (!prefs.isMutedByApp) {
            prefs.prevInterruptionFilter = nm.currentInterruptionFilter
            prefs.prevRingerMode = audio.ringerMode
            prefs.isMutedByApp = true
        }
        runCatching {
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        }
        runCatching {
            audio.ringerMode = AudioManager.RINGER_MODE_SILENT
        }
    }

    private fun restoreOriginalAudioState(context: Context, prefs: AppPreferences) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (nm.isNotificationPolicyAccessGranted) {
            val prevFilter = prefs.prevInterruptionFilter
            if (prevFilter > 0) {
                runCatching { nm.setInterruptionFilter(prevFilter) }
            } else {
                runCatching { nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL) }
            }
            val prevRinger = prefs.prevRingerMode
            if (prevRinger in AudioManager.RINGER_MODE_SILENT..AudioManager.RINGER_MODE_NORMAL) {
                runCatching { audio.ringerMode = prevRinger }
            }
        }
        prefs.isMutedByApp = false
        prefs.prevInterruptionFilter = -1
        prefs.prevRingerMode = -1
    }

    private fun ensureChannel(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "课中实时状态条",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "上课前 15 分钟至下课期间展示课程进度与剩余时间"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun postOngoingNotification(
        context: Context,
        event: CourseEvent,
        now: LocalDateTime,
        isOngoing: Boolean
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannel(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val roomLabel = event.room.ifBlank { "教室待定" }
        val totalMinutes = maxOf(1, ChronoUnit.MINUTES.between(event.start, event.end).toInt())

        val title: String
        val contentText: String
        val progress: Int
        val maxProgress: Int

        if (isOngoing) {
            val elapsed = ChronoUnit.MINUTES.between(event.start, now).toInt().coerceIn(0, totalMinutes)
            val remaining = maxOf(1L, ChronoUnit.MINUTES.between(now, event.end) + 1L)
            title = "${event.title} · $roomLabel"
            contentText = "上课中 · 距下课 $remaining 分钟（${event.timeRangeLabel()}）"
            progress = elapsed
            maxProgress = totalMinutes
        } else {
            val minsToStart = maxOf(1L, ChronoUnit.MINUTES.between(now, event.start) + 1L)
            title = "即将上课 · ${event.title}"
            contentText = "$roomLabel · 距上课 $minsToStart 分钟（${event.timeRangeLabel()}）"
            progress = (15 - minsToStart.toInt()).coerceIn(0, 15)
            maxProgress = 15
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_schedule)
            .setContentTitle(title)
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setProgress(maxProgress, progress, false)
            .setContentIntent(contentPendingIntent)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, notification)
    }

    fun cancelOngoingNotification(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(NOTIFICATION_ID)
    }

    private fun computeNextWakeTime(
        now: LocalDateTime,
        events: List<CourseEvent>,
        autoMute: Boolean,
        ongoingStatus: Boolean,
        activeClass: CourseEvent?,
        preClass: CourseEvent?
    ): LocalDateTime? {
        val candidates = mutableListOf<LocalDateTime>()

        // During active or pre-class window, refresh every minute for live progress bar
        if (ongoingStatus && (activeClass != null || preClass != null)) {
            candidates.add(now.plusMinutes(1).withSecond(2).withNano(0))
        }

        for (event in events) {
            if (ongoingStatus) {
                val preStart = event.start.minusMinutes(15)
                if (preStart.isAfter(now)) candidates.add(preStart)
            }
            if (autoMute || ongoingStatus) {
                if (event.start.isAfter(now)) candidates.add(event.start)
                if (event.end.isAfter(now)) candidates.add(event.end)
            }
        }

        // Fallback next morning wake at 00:05 to schedule tomorrow's classes
        candidates.add(now.toLocalDate().plusDays(1).atTime(0, 5))

        return candidates.minOrNull()
    }

    private fun scheduleExactOrIdleAlarm(context: Context, triggerTime: LocalDateTime) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerMillis = triggerTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val pendingIntent = buildAlarmPendingIntent(context)

        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        runCatching {
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
            }
        }.onFailure {
            runCatching {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
            }
        }
    }

    private fun cancelNextAlarm(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(buildAlarmPendingIntent(context))
    }

    private fun buildAlarmPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, ClassAutomationReceiver::class.java).apply {
            action = ACTION_AUTOMATION_TICK
        }
        return PendingIntent.getBroadcast(
            context,
            REQ_AUTOMATION_ALARM,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
