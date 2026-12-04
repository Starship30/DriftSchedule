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
import androidx.glance.unit.ColorProvider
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

internal object IosWidgetColors {
    val primary = DayNightColorProvider(day = Color(0xFF000000), night = Color(0xFFFFFFFF))
    val secondary = DayNightColorProvider(day = Color(0xFF6C6C70), night = Color(0xFF98989F))
    val tertiary = DayNightColorProvider(day = Color(0xFF8E8E93), night = Color(0xFF636366))
    val accent = DayNightColorProvider(day = Color(0xFF0A84FF), night = Color(0xFF0A84FF))
    val focusRowBg = DayNightColorProvider(day = Color(0x0D000000), night = Color(0x17FFFFFF))
    val mutedBar = DayNightColorProvider(day = Color(0x33000000), night = Color(0x38FFFFFF))
    val refreshChipBg = DayNightColorProvider(day = Color(0x0D000000), night = Color(0x18FFFFFF))
}

/**
 * 4x2 Standard Widget: shows today's remaining courses (up to 3, "+N 节" if more)
 * or automatically switches to tomorrow's preview when today is done/free.
 */
class DriftScheduleWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(
            DpSize(250.dp, 110.dp),
            DpSize(310.dp, 145.dp),
            DpSize(360.dp, 180.dp)
        )
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val cached = ScheduleRepository(context).loadSchedule()
        val liquidGlassEnabled = AppPreferences(context).liquidGlassEnabled
        val now = LocalDateTime.now()
        val view = computeWidgetView(cached.schedule, now)

        provideContent {
            DriftWidget4x2Content(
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
private fun DriftWidget4x2Content(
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

    val compact = size.height < 135.dp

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
                .padding(
                    horizontal = 14.dp,
                    vertical = if (compact) 9.dp else 11.dp
                )
        ) {
            // Header Row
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
                        color = IosWidgetColors.primary,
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

            Spacer(modifier = GlanceModifier.height(if (compact) 5.dp else 7.dp))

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
                            color = IosWidgetColors.primary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    Spacer(modifier = GlanceModifier.height(3.dp))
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
                            compact = compact
                        )
                        if (index < minOf(courses.size, 3) - 1) {
                            Spacer(modifier = GlanceModifier.height(if (compact) 2.dp else 3.dp))
                        }
                    }
                }
            }

            val extraCount = (courses.size - 3).coerceAtLeast(0)
            if (extraCount > 0 || cached.isDemo) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (extraCount > 0) {
                        Text(
                            text = "+$extraCount 节",
                            style = TextStyle(
                                color = IosWidgetColors.secondary,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            maxLines = 1
                        )
                    }
                    Spacer(modifier = GlanceModifier.defaultWeight())
                    if (cached.isDemo) {
                        Text(
                            text = "示例数据",
                            style = TextStyle(
                                color = IosWidgetColors.tertiary,
                                fontSize = 8.sp
                            ),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun WidgetCourseRow(
    course: CourseEvent,
    isFocus: Boolean,
    isTomorrow: Boolean,
    now: LocalDateTime,
    compact: Boolean,
    isFinished: Boolean = false
) {
    val rowModifier = if (isFocus) {
        GlanceModifier
            .fillMaxWidth()
            .cornerRadius(9.dp)
            .background(IosWidgetColors.focusRowBg)
            .padding(horizontal = 6.dp, vertical = if (compact) 3.dp else 4.dp)
    } else {
        GlanceModifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = if (compact) 2.dp else 3.dp)
    }

    val barColor: ColorProvider = when {
        isFocus -> IosWidgetColors.accent
        isFinished -> IosWidgetColors.mutedBar
        else -> IosWidgetColors.secondary
    }

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = GlanceModifier
                .width(3.dp)
                .height(if (compact) 22.dp else 25.dp)
                .cornerRadius(2.dp)
                .background(barColor)
        ) {}

        Spacer(modifier = GlanceModifier.width(7.dp))

        Column(modifier = GlanceModifier.width(68.dp)) {
            Text(
                text = course.timeRangeLabel(),
                style = TextStyle(
                    color = if (isFocus) IosWidgetColors.accent else if (isFinished) IosWidgetColors.tertiary else IosWidgetColors.secondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            Text(
                text = course.sectionLabel(),
                style = TextStyle(
                    color = IosWidgetColors.tertiary,
                    fontSize = 9.sp
                ),
                maxLines = 1
            )
        }

        Spacer(modifier = GlanceModifier.width(6.dp))

        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                text = course.title,
                style = TextStyle(
                    color = if (isFinished) IosWidgetColors.secondary else IosWidgetColors.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            Text(
                text = course.room.ifBlank { "教室待定" },
                style = TextStyle(
                    color = IosWidgetColors.secondary,
                    fontSize = 9.sp
                ),
                maxLines = 1
            )
        }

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
                    color = IosWidgetColors.accent,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
        } else if (isFinished) {
            Spacer(modifier = GlanceModifier.width(6.dp))
            Text(
                text = "已结束",
                style = TextStyle(
                    color = IosWidgetColors.tertiary,
                    fontSize = 8.sp
                ),
                maxLines = 1
            )
        }
    }
}
