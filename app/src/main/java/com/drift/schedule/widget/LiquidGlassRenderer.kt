package com.drift.schedule.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Renders a translucent Liquid Glass background Bitmap for RemoteViews / Glance widgets:
 * - Multi-stop translucent diagonal gradient (adapts to Light/Dark mode)
 * - Soft upper specular reflection sheen
 * - Crisp 1dp luminous refractive border
 * - System-compliant rounded corners (Android 12+ system radius, 20dp fallback on older Android)
 */
object LiquidGlassRenderer {

    fun resolveCornerRadiusDp(context: Context): Dp {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val px = context.resources.getDimension(android.R.dimen.system_app_widget_background_radius)
                val density = context.resources.displayMetrics.density
                if (px > 0f && density > 0f) {
                    return (px / density).coerceIn(14f, 28f).dp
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
        isDark: Boolean
    ): Bitmap {
        val density = context.resources.displayMetrics.density.coerceIn(1f, 3.5f)
        // Cap pixel dimensions so the RemoteViews Bitmap stays lightweight & fast
        val scale = density.coerceAtMost(2.5f)
        val w = (widthDp.coerceAtLeast(180f) * scale).toInt().coerceIn(320, 1080)
        val h = (heightDp.coerceAtLeast(100f) * scale).toInt().coerceIn(180, 640)
        val radiusPx = cornerRadiusDp * scale
        val strokePx = 1.0f * scale

        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val inset = strokePx * 0.5f
        val rect = RectF(inset, inset, w - inset, h - inset)
        val clipPath = Path().apply {
            addRoundRect(rect, radiusPx, radiusPx, Path.Direction.CW)
        }

        // 1. Translucent glass base gradient
        val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = if (isDark) {
                LinearGradient(
                    0f, 0f, w.toFloat(), h.toFloat(),
                    intArrayOf(
                        Color.argb(198, 28, 43, 68),
                        Color.argb(182, 18, 29, 49),
                        Color.argb(196, 13, 22, 38)
                    ),
                    floatArrayOf(0f, 0.52f, 1f),
                    Shader.TileMode.CLAMP
                )
            } else {
                LinearGradient(
                    0f, 0f, w.toFloat(), h.toFloat(),
                    intArrayOf(
                        Color.argb(214, 248, 251, 255),
                        Color.argb(196, 236, 244, 254),
                        Color.argb(208, 226, 237, 251)
                    ),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
        }
        canvas.drawRoundRect(rect, radiusPx, radiusPx, basePaint)

        // 2. Soft upper specular reflection sheen (clipped to glass shape)
        canvas.save()
        canvas.clipPath(clipPath)

        val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                0f, 0f, 0f, h * 0.52f,
                if (isDark) Color.argb(46, 255, 255, 255) else Color.argb(115, 255, 255, 255),
                Color.argb(0, 255, 255, 255),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h * 0.55f, sheenPaint)

        // Subtle ambient corner glow for Liquid Glass depth
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = RadialGradient(
                w * 0.14f,
                h * 0.10f,
                w * 0.55f,
                if (isDark) Color.argb(42, 118, 174, 255) else Color.argb(48, 130, 180, 255),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), glowPaint)
        canvas.restore()

        // 3. Crisp 1dp luminous border (brighter top-left rim, softer bottom-right rim)
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokePx
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                if (isDark) {
                    intArrayOf(
                        Color.argb(128, 255, 255, 255),
                        Color.argb(42, 168, 200, 255),
                        Color.argb(72, 255, 255, 255)
                    )
                } else {
                    intArrayOf(
                        Color.argb(235, 255, 255, 255),
                        Color.argb(110, 194, 214, 245),
                        Color.argb(175, 255, 255, 255)
                    )
                },
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(rect, radiusPx, radiusPx, borderPaint)

        return bitmap
    }
}
