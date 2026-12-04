package com.drift.schedule.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Pure iOS neutral background renderer for RemoteViews / Glance widgets.
 * Zero color gradients, zero blue/purple tints, zero white-fog overlays:
 * - Liquid Glass ON: uniform neutral translucent fill (pure black low-alpha in Dark /
 *   pure white high-alpha in Light) + crisp 0.6dp neutral hairline border so the
 *   home screen wallpaper shines through naturally.
 * - Liquid Glass OFF: crisp native iOS solid rounded card (#1C1C1E / #FFFFFF).
 */
object LiquidGlassRenderer {

    fun resolveCornerRadiusDp(context: Context): Dp {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val px = context.resources.getDimension(android.R.dimen.system_app_widget_background_radius)
                val density = context.resources.displayMetrics.density
                if (px > 0f && density > 0f) {
                    return (px / density).coerceIn(16f, 28f).dp
                }
            }
        }
        return 20.dp
    }

    fun renderGlassBackground(
        context: Context,
        widthDp: Float,
        heightDp: Float,
        cornerRadiusDp: Float,
        isDark: Boolean,
        liquidGlassEnabled: Boolean = true
    ): Bitmap {
        val density = context.resources.displayMetrics.density.coerceIn(1f, 3.5f)
        val scale = density.coerceAtMost(2.5f)
        val w = (widthDp.coerceAtLeast(110f) * scale).toInt().coerceIn(220, 1080)
        val h = (heightDp.coerceAtLeast(100f) * scale).toInt().coerceIn(200, 1080)
        val radiusPx = cornerRadiusDp * scale
        val strokePx = (if (liquidGlassEnabled) 0.65f else 0.5f) * scale

        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val inset = strokePx * 0.5f
        val rect = RectF(inset, inset, w - inset, h - inset)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = when {
                liquidGlassEnabled && isDark -> Color.argb(122, 0, 0, 0)         // ~48% pure black
                liquidGlassEnabled && !isDark -> Color.argb(196, 255, 255, 255)  // ~77% pure white
                !liquidGlassEnabled && isDark -> Color.argb(242, 28, 28, 30)     // iOS #1C1C1E
                else -> Color.argb(248, 255, 255, 255)                           // iOS #FFFFFF
            }
        }

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokePx
            color = when {
                liquidGlassEnabled && isDark -> Color.argb(38, 255, 255, 255)    // ~15% pure white hairline
                liquidGlassEnabled && !isDark -> Color.argb(24, 0, 0, 0)         // ~9% pure black hairline
                !liquidGlassEnabled && isDark -> Color.argb(28, 255, 255, 255)   // ~11% hairline
                else -> Color.argb(18, 0, 0, 0)                                  // ~7% hairline
            }
        }

        canvas.drawRoundRect(rect, radiusPx, radiusPx, fillPaint)
        canvas.drawRoundRect(rect, radiusPx, radiusPx, borderPaint)

        return bitmap
    }
}
