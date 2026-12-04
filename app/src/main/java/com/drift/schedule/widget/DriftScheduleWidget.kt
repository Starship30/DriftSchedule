package com.drift.schedule.widget

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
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
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider as DayNightColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.unit.ColorProvider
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
import com.drift.schedule.data.CachedSchedule
import com.drift.schedule.data.CourseEvent
import com.drift.schedule.data.ScheduleRepository
import com.drift.schedule.data.WidgetDayView
import com.drift.schedule.data.computeWidgetView
import com.drift.schedule.data.weekdayChinese
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

class DriftScheduleWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(
            DpSize(250.dp, 110.dp),
            DpSize(310.dp, 145.dp),
            DpSize(360.dp, 180.dp)
        )
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // Strictly offline read from local JSON cache (or built-in default sample)
        val cached = ScheduleRepository(context).loadSchedule()
        val liquidGlassEnabled = AppPreferences(context).liquidGlassEnabled
        val now = LocalDateTime.now()
        val view = computeWidgetView(cached.schedule, now)

        provideContent {
            DriftWidgetContent(
                cached = cached,
                view = view,
                now = now,
                liquidGlassEnabled = liquidGlassEnabled
            )
        }
    }
}

class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        WidgetRefreshScheduler.refreshNowAndScheduleNext(context)
    }
}

@Composable
private fun DriftWidgetContent(
    cached: CachedSchedule,
    view: WidgetDayView,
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

    val primaryColor = DayNightColorProvider(
        day = Color(0xFF17243B),
        night = Color(0xFFF4F7FF)
    )
    val secondaryColor = DayNightColorProvider(
        day = Color(0xFF5F6E85),
        night = Color(0xFFA8B6CC)
    )
    val accentColor = DayNightColorProvider(
        day = Color(0xFF2B69DF),
        night = Color(0xFF88B1FF)
    )
    val focusRowBg = DayNightColorProvider(
        day = Color(0xA6FFFFFF),
        night = Color(0x269EBEF2)
    )
    val mutedBarColor = DayNightColorProvider(
        day = Color(0x8865738A),
        night = Color(0x88A8B6CC)
    )

    val compact = size.height < 135.dp

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .cornerRadius(cornerRadius)
            .clickable(actionStartActivity<MainActivity>())
    ) {
        // Liquid Glass translucent Canvas background
        Image(
            provider = ImageProvider(bgBitmap),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = GlanceModifier.fillMaxSize()
        )

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .padding(
                    horizontal = 14.dp,
                    vertical = if (compact) 9.dp else 11.dp
                )
        ) {
            // Header Row: Date / Week + Remaining status + corner refresh button
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val datePrefix = if (view.isTomorrow) "明日预告 · " else ""
                val weekSuffix = if (view.weekNumber > 0) " · 第${view.weekNumber}周" else " · 未开学"
                val titleText = "${datePrefix}${view.displayDate.monthValue}月${view.displayDate.dayOfMonth}日 周${weekdayChinese(view.displayDate.dayOfWeek)}$weekSuffix"

                Text(
                    text = titleText,
                    style = TextStyle(
                        color = primaryColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight()
                )

                Spacer(modifier = GlanceModifier.width(6.dp))

                Text(
                    text = view.statusText,
                    style = TextStyle(
                        color = secondaryColor,
                        fontSize = 10.sp
                    ),
                    maxLines = 1
                )

                Spacer(modifier = GlanceModifier.width(6.dp))

                // Corner tap target for instant offline re-render
                Box(
                    modifier = GlanceModifier
                        .size(22.dp)
                        .cornerRadius(11.dp)
                        .background(focusRowBg)
                        .clickable(actionRunCallback<RefreshWidgetAction>()),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_refresh),
                        contentDescription = "刷新小组件",
                        colorFilter = ColorFilter.tint(secondaryColor),
                        modifier = GlanceModifier.size(13.dp)
                    )
                }
            }

            Spacer(modifier = GlanceModifier.height(if (compact) 5.dp else 7.dp))

            // Main Course List (max 3 items)
            val courses = view.courses
            if (courses.isEmpty()) {
                Column(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .defaultWeight(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "明日也无课，好好休息",
                        style = TextStyle(
                            color = primaryColor,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    Spacer(modifier = GlanceModifier.height(3.dp))
                    Text(
                        text = "留一点时间，给自己。",
                        style = TextStyle(
                            color = secondaryColor,
                            fontSize = 11.sp
                        ),
                        maxLines = 1
                    )
                }
            } else {
                val focusCourse = courses.firstOrNull { !it.start.isAfter(now) && it.end.isAfter(now) }
                    ?: courses.first()

                Column(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .defaultWeight()
                ) {
                    courses.take(3).forEachIndexed { index, course ->
                        val isFocus = course == focusCourse
                        WidgetCourseRow(
                            course = course,
                            isFocus = isFocus,
                            isTomorrow = view.isTomorrow,
                            now = now,
                            compact = compact,
                            primaryColor = primaryColor,
                            secondaryColor = secondaryColor,
                            accentColor = accentColor,
                            mutedBarColor = mutedBarColor,
                            focusRowBg = focusRowBg
                        )
                        if (index < minOf(courses.size, 3) - 1) {
                            Spacer(modifier = GlanceModifier.height(if (compact) 2.dp else 3.dp))
                        }
                    }
                }
            }

            // Footer Row: +N 节 overflow indicator & offline/demo hint
            val extraCount = (courses.size - 3).coerceAtLeast(0)
            val footerHint = if (cached.isDemo) "示例数据 · 离线" else "离线缓存"
            if (extraCount > 0 || cached.isDemo) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (extraCount > 0) {
                        Text(
                            text = "+$extraCount 节",
                            style = TextStyle(
                                color = secondaryColor,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            maxLines = 1
                        )
                    }
                    Spacer(modifier = GlanceModifier.defaultWeight())
                    Text(
                        text = footerHint,
                        style = TextStyle(
                            color = secondaryColor,
                            fontSize = 8.sp
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun WidgetCourseRow(
    course: CourseEvent,
    isFocus: Boolean,
    isTomorrow: Boolean,
    now: LocalDateTime,
    compact: Boolean,
    primaryColor: ColorProvider,
    secondaryColor: ColorProvider,
    accentColor: ColorProvider,
    mutedBarColor: ColorProvider,
    focusRowBg: ColorProvider
) {
    val rowModifier = if (isFocus) {
        GlanceModifier
            .fillMaxWidth()
            .cornerRadius(9.dp)
            .background(focusRowBg)
            .padding(horizontal = 6.dp, vertical = if (compact) 3.dp else 4.dp)
    } else {
        GlanceModifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = if (compact) 2.dp else 3.dp)
    }

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left vertical accent bar
        Box(
            modifier = GlanceModifier
                .width(3.dp)
                .height(if (compact) 22.dp else 25.dp)
                .cornerRadius(2.dp)
                .background(if (isFocus) accentColor else mutedBarColor)
        ) {}

        Spacer(modifier = GlanceModifier.width(7.dp))

        // Time + Section
        Column(modifier = GlanceModifier.width(68.dp)) {
            Text(
                text = course.timeRangeLabel(),
                style = TextStyle(
                    color = if (isFocus) accentColor else secondaryColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            Text(
                text = course.sectionLabel(),
                style = TextStyle(
                    color = secondaryColor,
                    fontSize = 9.sp
                ),
                maxLines = 1
            )
        }

        Spacer(modifier = GlanceModifier.width(6.dp))

        // Course Title + Room
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                text = course.title,
                style = TextStyle(
                    color = primaryColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            Text(
                text = course.room.ifBlank { "教室待定" },
                style = TextStyle(
                    color = secondaryColor,
                    fontSize = 9.sp
                ),
                maxLines = 1
            )
        }

        // Ongoing / Countdown badge on today's focus course
        if (isFocus && !isTomorrow) {
            Spacer(modifier = GlanceModifier.width(6.dp))
            val badgeText = if (!course.start.isAfter(now)) {
                "进行中"
            } else {
                val mins = maxOf(1L, ChronoUnit.MINUTES.between(now, course.start) + 1L)
                "${mins}分钟后"
            }
            Text(
                text = badgeText,
                style = TextStyle(
                    color = accentColor,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
        }
    }
}
