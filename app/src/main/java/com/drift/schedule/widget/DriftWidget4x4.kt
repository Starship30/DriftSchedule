package com.drift.schedule.widget

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.drift.schedule.MainActivity
import com.drift.schedule.R
import com.drift.schedule.data.AppPreferences
import com.drift.schedule.data.CourseEvent
import com.drift.schedule.data.ParsedSchedule
import com.drift.schedule.data.ScheduleRepository
import com.drift.schedule.data.weekdayChinese
import java.time.LocalDateTime

/**
 * 4x4 Full Overview Widget: displays ALL of today's courses in a scrollable Glance LazyColumn,
 * plus a compact tomorrow first-class preview strip at the bottom.
 */
class DriftWidget4x4 : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(
            DpSize(250.dp, 250.dp),
            DpSize(310.dp, 310.dp),
            DpSize(360.dp, 360.dp)
        )
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val cached = ScheduleRepository(context).loadSchedule()
        val liquidGlassEnabled = AppPreferences(context).liquidGlassEnabled
        val now = LocalDateTime.now()

        provideContent {
            DriftWidget4x4Content(
                schedule = cached.schedule,
                now = now,
                liquidGlassEnabled = liquidGlassEnabled
            )
        }
    }
}

class DriftWidget4x4Receiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DriftWidget4x4()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetRefreshScheduler.scheduleDailyFallback(context)
        WidgetRefreshScheduler.scheduleDailyEarlyMorningSync(context)
        WidgetRefreshScheduler.scheduleNextTransition(context)
    }
}

@Composable
private fun DriftWidget4x4Content(
    schedule: ParsedSchedule,
    now: LocalDateTime,
    liquidGlassEnabled: Boolean
) {
    val context = LocalContext.current
    val size = LocalSize.current
    val isDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
    val cornerRadius = LiquidGlassRenderer.resolveCornerRadiusDp(context)

    val bgBitmap = LiquidGlassRenderer.renderGlassBackground(
        context = context,
        widthDp = size.width.value,
        heightDp = size.height.value,
        cornerRadiusDp = cornerRadius.value,
        isDark = isDark,
        liquidGlassEnabled = liquidGlassEnabled
    )

    val today = now.toLocalDate()
    val todayCourses = schedule.eventsOn(today)
    val tomorrowFirst: CourseEvent? = schedule.eventsOn(today.plusDays(1)).firstOrNull()
    val weekNum = schedule.weekNumberAt(today)
    val remainingCount = todayCourses.count { it.end.isAfter(now) }
    val statusText = when {
        todayCourses.isEmpty() -> "今日无课"
        remainingCount == 0 -> "今日已结课"
        else -> "剩余 $remainingCount / ${todayCourses.size} 节"
    }

    val focusCourse = todayCourses.firstOrNull { !it.start.isAfter(now) && it.end.isAfter(now) }
        ?: todayCourses.firstOrNull { it.end.isAfter(now) }

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .cornerRadius(cornerRadius)
            .clickable(actionStartActivity<MainActivity>())
    ) {
        Image(
            provider = ImageProvider(bgBitmap),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = GlanceModifier.fillMaxSize()
        )

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            // Header
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val weekSuffix = if (weekNum > 0) " · 第${weekNum}周" else " · 未开学"
                Text(
                    text = "${today.monthValue}月${today.dayOfMonth}日 周${weekdayChinese(today.dayOfWeek)}$weekSuffix",
                    style = TextStyle(
                        color = IosWidgetColors.primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight()
                )
                Spacer(modifier = GlanceModifier.width(6.dp))
                Text(
                    text = statusText,
                    style = TextStyle(
                        color = IosWidgetColors.secondary,
                        fontSize = 10.sp
                    ),
                    maxLines = 1
                )
                Spacer(modifier = GlanceModifier.width(6.dp))
                Box(
                    modifier = GlanceModifier
                        .size(22.dp)
                        .cornerRadius(11.dp)
                        .background(IosWidgetColors.refreshChipBg)
                        .clickable(actionRunCallback<RefreshWidgetAction>()),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_refresh),
                        contentDescription = "刷新小组件",
                        colorFilter = ColorFilter.tint(IosWidgetColors.secondary),
                        modifier = GlanceModifier.size(13.dp)
                    )
                }
            }

            Spacer(modifier = GlanceModifier.height(8.dp))

            // Scrollable full-day course list
            if (todayCourses.isEmpty()) {
                Column(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .defaultWeight(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "今日无课，好好休息",
                        style = TextStyle(
                            color = IosWidgetColors.primary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    Text(
                        text = "留一点时间，给自己。",
                        style = TextStyle(
                            color = IosWidgetColors.secondary,
                            fontSize = 11.sp
                        ),
                        maxLines = 1
                    )
                }
            } else {
                LazyColumn(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .defaultWeight()
                ) {
                    items(todayCourses) { course ->
                        val isFocus = course == focusCourse
                        val isFinished = !course.end.isAfter(now)
                        Column(
                            modifier = GlanceModifier
                                .fillMaxWidth()
                                .padding(bottom = 4.dp)
                        ) {
                            WidgetCourseRow(
                                course = course,
                                isFocus = isFocus,
                                isTomorrow = false,
                                now = now,
                                compact = false,
                                isFinished = isFinished
                            )
                        }
                    }
                }
            }

            Spacer(modifier = GlanceModifier.height(6.dp))

            // Compact Tomorrow First-Class Preview Footer
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .cornerRadius(9.dp)
                    .background(IosWidgetColors.focusRowBg)
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "明日首节",
                    style = TextStyle(
                        color = IosWidgetColors.accent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                Spacer(modifier = GlanceModifier.width(7.dp))
                val previewText = if (tomorrowFirst == null) {
                    "无课，好好休息"
                } else {
                    val roomPart = if (tomorrowFirst.room.isNotBlank()) " · ${tomorrowFirst.room}" else ""
                    "${tomorrowFirst.timeRangeLabel().substringBefore("-")} ${tomorrowFirst.title}$roomPart"
                }
                Text(
                    text = previewText,
                    style = TextStyle(
                        color = IosWidgetColors.secondary,
                        fontSize = 10.sp
                    ),
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight()
                )
            }
        }
    }
}
