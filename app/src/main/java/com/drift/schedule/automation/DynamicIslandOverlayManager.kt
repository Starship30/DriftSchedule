package com.drift.schedule.automation

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.drift.schedule.data.CourseEvent
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/**
 * Minimalist Dynamic Island-style top floating capsule overlay (`SYSTEM_ALERT_WINDOW`).
 * - Displayed from 15 minutes before class start until class end.
 * - Collapsed: sleek black capsule near the status bar showing course short name + countdown.
 * - Expanded (on tap): shows full course name, classroom, time range, and course note; tap again to collapse.
 * - Auto-dismissed when class ends or toggle is disabled.
 */
object DynamicIslandOverlayManager {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var rootView: LinearLayout? = null
    private var isExpanded: Boolean = false

    private var lastEvent: CourseEvent? = null
    private var lastIsOngoing: Boolean = false
    private var lastCountdownText: String = ""
    private var lastNoteText: String? = null

    fun canDrawOverlays(context: Context): Boolean {
        return Settings.canDrawOverlays(context)
    }

    fun showOrUpdate(
        context: Context,
        event: CourseEvent,
        now: LocalDateTime,
        isOngoing: Boolean,
        noteText: String?
    ) {
        val appContext = context.applicationContext
        if (!canDrawOverlays(appContext)) {
            dismiss(appContext)
            return
        }
        val countdown = if (isOngoing) {
            val remaining = maxOf(1L, ChronoUnit.MINUTES.between(now, event.end) + 1L)
            "剩 ${remaining}分"
        } else {
            val minsToStart = maxOf(1L, ChronoUnit.MINUTES.between(now, event.start) + 1L)
            "${minsToStart}分后"
        }

        mainHandler.post {
            lastEvent = event
            lastIsOngoing = isOngoing
            lastCountdownText = countdown
            lastNoteText = noteText?.takeIf { it.isNotBlank() }
            renderOnMain(appContext)
        }
    }

    fun dismiss(context: Context) {
        val appContext = context.applicationContext
        mainHandler.post {
            val view = rootView
            if (view != null) {
                runCatching {
                    val wm = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
                    wm.removeViewImmediate(view)
                }
            }
            rootView = null
            isExpanded = false
            lastEvent = null
        }
    }

    private fun renderOnMain(context: Context) {
        val event = lastEvent ?: return
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val density = context.resources.displayMetrics.density

        fun dp(value: Float): Int = (value * density).toInt()

        val container = rootView ?: LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setOnClickListener {
                isExpanded = !isExpanded
                renderOnMain(context)
            }
        }

        container.removeAllViews()

        val bgDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(Color.parseColor("#F5000000"))
            cornerRadius = if (isExpanded) dp(24f).toFloat() else dp(99f).toFloat()
            setStroke(maxOf(1, dp(0.6f)), Color.parseColor("#33FFFFFF"))
        }
        container.background = bgDrawable
        container.elevation = dp(8f).toFloat()

        val dotColor = if (lastIsOngoing) Color.parseColor("#30D158") else Color.parseColor("#0A84FF")

        if (!isExpanded) {
            container.setPadding(dp(12f), dp(6f), dp(12f), dp(6f))
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val dot = View(context).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(dotColor)
                }
                layoutParams = LinearLayout.LayoutParams(dp(7f), dp(7f)).apply {
                    marginEnd = dp(7f)
                }
            }

            val shortTitle = if (event.title.length > 7) event.title.take(7) + "…" else event.title
            val titleView = TextView(context).apply {
                text = shortTitle
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }

            val sepView = TextView(context).apply {
                text = " · "
                setTextColor(Color.parseColor("#8E8E93"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            }

            val timerView = TextView(context).apply {
                text = lastCountdownText
                setTextColor(if (lastIsOngoing) Color.parseColor("#30D158") else Color.parseColor("#64D2FF"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
            }

            row.addView(dot)
            row.addView(titleView)
            row.addView(sepView)
            row.addView(timerView)
            container.addView(row)
        } else {
            container.setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
            val maxCardWidth = (context.resources.displayMetrics.widthPixels * 0.86f).toInt().coerceAtMost(dp(340f))

            val headerRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(maxCardWidth - dp(32f), LinearLayout.LayoutParams.WRAP_CONTENT)
            }

            val dot = View(context).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(dotColor)
                }
                layoutParams = LinearLayout.LayoutParams(dp(8f), dp(8f)).apply {
                    marginEnd = dp(8f)
                }
            }

            val titleView = TextView(context).apply {
                text = event.title
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            val badgeView = TextView(context).apply {
                text = if (lastIsOngoing) "上课中 · $lastCountdownText" else "即将上课 · $lastCountdownText"
                setTextColor(if (lastIsOngoing) Color.parseColor("#30D158") else Color.parseColor("#64D2FF"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
            }

            headerRow.addView(dot)
            headerRow.addView(titleView)
            headerRow.addView(badgeView)
            container.addView(headerRow)

            val roomText = event.room.ifBlank { "教室待定" }
            val detailView = TextView(context).apply {
                text = "$roomText · ${event.timeRangeLabel()} · ${event.sectionLabel()}"
                setTextColor(Color.parseColor("#AEAEB2"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(maxCardWidth - dp(32f), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(5f)
                }
            }
            container.addView(detailView)

            val note = lastNoteText
            if (!note.isNullOrBlank()) {
                val noteView = TextView(context).apply {
                    text = "备注：$note"
                    setTextColor(Color.parseColor("#E5E5EA"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                    layoutParams = LinearLayout.LayoutParams(maxCardWidth - dp(32f), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = dp(5f)
                    }
                }
                container.addView(noteView)
            }

            val hintView = TextView(context).apply {
                text = "轻点收起胶囊"
                setTextColor(Color.parseColor("#636366"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                gravity = Gravity.END
                layoutParams = LinearLayout.LayoutParams(maxCardWidth - dp(32f), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(6f)
                }
            }
            container.addView(hintView)
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(8f)
        }

        if (rootView == null) {
            runCatching {
                wm.addView(container, params)
                rootView = container
            }
        } else {
            runCatching {
                wm.updateViewLayout(container, params)
            }
        }
    }
}
