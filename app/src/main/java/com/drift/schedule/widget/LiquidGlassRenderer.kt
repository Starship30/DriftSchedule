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
        isDark: Boolean,
        liquidGlassEnabled: Boolean = true
    ): Bitmap {
        val density = context.resources.displayMetrics.density.coerceIn(1f, 3.5f)
        // Cap pixel dimensions so the RemoteViews Bitmap stays lightweight & fast
        val scale = density.coerceAtMost(2.5f)
        val w = (widthDp.coerceAtLeast(180f) * scale).toInt().coerceIn(320, 1080)
        val h = (heightDp.coerceAtLeast(100f) * scale).toInt().coerceIn(180, 640)
        val radiusPx = cornerRadiusDp * scale
        val strokePx = (if (liquidGlassEnabled) 1.15f else 0.75f) * scale

        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val inset = strokePx * 0.5f
        val rect = RectF(inset, inset, w - inset, h - inset)

        if (!liquidGlassEnabled) {
            // Simple clean translucent matte card when Liquid Glass is switched OFF
            val matteFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = if (isDark) Color.argb(212, 20, 30, 48) else Color.argb(226, 245, 249, 255)
            }
            val matteBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokePx
                color = if (isDark) Color.argb(46, 255, 255, 255) else Color.argb(95, 190, 208, 235)
            }
            canvas.drawRoundRect(rect, radiusPx, radiusPx, matteFill)
            canvas.drawRoundRect(rect, radiusPx, radiusPx, matteBorder)
            return bitmap
        }

        val clipPath = Path().apply {
            addRoundRect(rect, radiusPx, radiusPx, Path.Direction.CW)
        }

        // 1. Enhanced Liquid Glass multi-stop translucent diagonal gradient
        val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = if (isDark) {
                LinearGradient(
                    0f, 0f, w.toFloat(), h.toFloat(),
                    intArrayOf(
                        Color.argb(202, 32, 50, 82),
                        Color.argb(180, 18, 30, 52),
                        Color.argb(198, 12, 21, 38)
                    ),
                    floatArrayOf(0f, 0.50f, 1f),
                    Shader.TileMode.CLAMP
                )
            } else {
                LinearGradient(
                    0f, 0f, w.toFloat(), h.toFloat(),
                    intArrayOf(
                        Color.argb(218, 250, 253, 255),
                        Color.argb(194, 235, 244, 255),
                        Color.argb(212, 224, 236, 252)
                    ),
                    floatArrayOf(0f, 0.52f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
        }
        canvas.drawRoundRect(rect, radiusPx, radiusPx, basePaint)

        // 2. Curved upper specular reflection + ambient refractive orbs (clipped to glass shape)
        canvas.save()
        canvas.clipPath(clipPath)

        val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                0f, 0f, 0f, h * 0.54f,
                if (isDark) Color.argb(62, 255, 255, 255) else Color.argb(145, 255, 255, 255),
                Color.argb(0, 255, 255, 255),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h * 0.56f, sheenPaint)

        // Top-left cool sapphire glow + bottom-right subtle lavender dispersion glow
        val glowLeft = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = RadialGradient(
                w * 0.14f,
                h * 0.10f,
                w * 0.55f,
                if (isDark) Color.argb(56, 118, 178, 255) else Color.argb(58, 126, 182, 255),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), glowLeft)

        val glowRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = RadialGradient(
                w * 0.88f,
                h * 0.86f,
                w * 0.45f,
                if (isDark) Color.argb(38, 156, 134, 255) else Color.argb(36, 165, 178, 255),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), glowRight)

        // Inner top specular rim hairline for curved glass depth
        val innerRect = RectF(inset + strokePx, inset + strokePx, w - inset - strokePx, h - inset - strokePx)
        val innerRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.85f * scale
            shader = LinearGradient(
                0f, 0f, 0f, h * 0.45f,
                if (isDark) Color.argb(72, 255, 255, 255) else Color.argb(180, 255, 255, 255),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(innerRect, (radiusPx - strokePx).coerceAtLeast(1f), (radiusPx - strokePx).coerceAtLeast(1f), innerRimPaint)
        canvas.restore()

        // 3. Crisp 1dp luminous refractive outer border (brighter top-left rim, subtle prism bounce bottom-right)
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokePx
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                if (isDark) {
                    intArrayOf(
                        Color.argb(158, 255, 255, 255),
                        Color.argb(58, 168, 206, 255),
                        Color.argb(92, 210, 224, 255)
                    )
                } else {
                    intArrayOf(
                        Color.argb(248, 255, 255, 255),
                        Color.argb(128, 194, 216, 248),
                        Color.argb(195, 255, 255, 255)
                    )
                },
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(rect, radiusPx, radiusPx, borderPaint)

        return bitmap
    }
}
