package com.drift.schedule.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.drift.schedule.data.AppPreferences
import com.drift.schedule.data.WidgetBackgroundStore

/**
 * Pure iOS neutral background renderer for RemoteViews / Glance widgets:
 * - If user selected a custom widget background (`filesDir/widget_custom_bg.jpg`),
 *   draws it center-cropped inside the rounded clip, overlays the configurable scrim
 *   (`widgetBgDimAlpha`) so text stays crisp on any photo, and adds a 0.65dp neutral rim.
 * - Otherwise renders crystal-clear neutral translucent glass (when ON) or clean iOS solid card (when OFF).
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

        val customPhoto = WidgetBackgroundStore.loadCustomBackground(context)
        if (customPhoto != null) {
            val clipPath = Path().apply {
                addRoundRect(rect, radiusPx, radiusPx, Path.Direction.CW)
            }
            canvas.save()
            canvas.clipPath(clipPath)

            // Center-crop photo into widget bounds with gentle translucency so it blends into the launcher
            val dimAlpha = AppPreferences(context).widgetBgDimAlpha
            val srcRect = computeCenterCropRect(customPhoto.width, customPhoto.height, w, h)
            val dstRect = RectF(0f, 0f, w.toFloat(), h.toFloat())
            val photoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = ((1f - dimAlpha * 0.42f) * 255f).toInt().coerceIn(135, 228)
            }
            canvas.drawBitmap(customPhoto, srcRect, dstRect, photoPaint)
            customPhoto.recycle()

            // Soft frosted neutral scrim between photo and text for crisp high-contrast legibility
            val effectiveScrim = (0.36f + dimAlpha * 0.56f).coerceIn(0.32f, 0.86f)
            val scrimAlphaInt = (effectiveScrim * 255f).toInt().coerceIn(82, 224)
            val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = if (isDark) {
                    Color.argb(scrimAlphaInt, 18, 18, 20)
                } else {
                    Color.argb(scrimAlphaInt, 248, 248, 250)
                }
            }
            canvas.drawRect(dstRect, scrimPaint)
            canvas.restore()

            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokePx
                color = if (isDark) Color.argb(42, 255, 255, 255) else Color.argb(85, 255, 255, 255)
            }
            canvas.drawRoundRect(rect, radiusPx, radiusPx, borderPaint)
            return bitmap
        }

        // Default crystal-clear neutral glass or solid iOS card
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = when {
                liquidGlassEnabled && isDark -> Color.argb(118, 0, 0, 0)         // ~46% pure black
                liquidGlassEnabled && !isDark -> Color.argb(204, 255, 255, 255)  // ~80% pure white
                !liquidGlassEnabled && isDark -> Color.argb(242, 28, 28, 30)     // iOS #1C1C1E
                else -> Color.argb(248, 255, 255, 255)                           // iOS #FFFFFF
            }
        }

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokePx
            color = when {
                liquidGlassEnabled && isDark -> Color.argb(42, 255, 255, 255)
                liquidGlassEnabled && !isDark -> Color.argb(200, 255, 255, 255)
                !liquidGlassEnabled && isDark -> Color.argb(28, 255, 255, 255)
                else -> Color.argb(18, 0, 0, 0)
            }
        }

        canvas.drawRoundRect(rect, radiusPx, radiusPx, fillPaint)
        canvas.drawRoundRect(rect, radiusPx, radiusPx, borderPaint)

        return bitmap
    }

    private fun computeCenterCropRect(srcW: Int, srcH: Int, dstW: Int, dstH: Int): Rect {
        val srcAspect = srcW.toFloat() / srcH.toFloat()
        val dstAspect = dstW.toFloat() / dstH.toFloat()
        return if (srcAspect > dstAspect) {
            val cropW = (srcH * dstAspect).toInt().coerceIn(1, srcW)
            val left = (srcW - cropW) / 2
            Rect(left, 0, left + cropW, srcH)
        } else {
            val cropH = (srcW / dstAspect).toInt().coerceIn(1, srcH)
            val top = (srcH - cropH) / 2
            Rect(0, top, srcW, top + cropH)
        }
    }
}
