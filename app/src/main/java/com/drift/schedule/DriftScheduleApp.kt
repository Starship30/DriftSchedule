package com.drift.schedule

import android.app.Application
import com.drift.schedule.automation.ClassAutomationManager
import com.drift.schedule.widget.WidgetRefreshScheduler

class DriftScheduleApp : Application() {
    override fun onCreate() {
        super.onCreate()
        WidgetRefreshScheduler.scheduleDailyFallback(this)
        WidgetRefreshScheduler.scheduleDailyEarlyMorningSync(this)
        WidgetRefreshScheduler.scheduleNextTransition(this)
        ClassAutomationManager.evaluateAndSchedule(this)
    }
}
