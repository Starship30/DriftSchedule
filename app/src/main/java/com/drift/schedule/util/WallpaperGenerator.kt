package com.drift.schedule.util

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.drift.schedule.data.ParsedSchedule
import com.drift.schedule.ui.theme.CourseColorTheme
import com.drift.schedule.ui.theme.CoursePalette
import java.io.File
import java.io.FileOutputStream
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * Generates a crisp 1080x1920 (9:16) Apple-minimalist Liquid Glass weekly schedule wallpaper
 * with a clean lockscreen clock safe zone at the top, and saves it losslessly to
 * `Pictures/DriftSchedule/` via MediaStore.
 */
object WallpaperGenerator {

    private const val WIDTH = 1080
    private const val HEIGHT = 1920

    fun generateAndSave(
        context: Context,
        schedule: ParsedSchedule,
        referenceDate: LocalDate,
        colorTheme: CourseColorTheme,
        isDark: Boolean
    ): Result<String> = runCatching {
        val bitmap = renderWallpaperBitmap(schedule, referenceDate, colorTheme, isDark)
        try {
            val weekNum = schedule.weekNumberAt(referenceDate).coerceAtLeast(1)
            val fileName = "DriftSchedule_W${weekNum}_${System.currentTimeMillis()}.png"
            savePngToGallery(context.applicationContext, bitmap, fileName)
        } finally {
            bitmap.recycle()
        }
    }

    private fun renderWallpaperBitmap(
        schedule: ParsedSchedule,
        referenceDate: LocalDate,
        colorTheme: CourseColorTheme,
        isDark: Boolean
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // 1. Pure iOS neutral background (zero gaudy gradients)
        val bgColor = if (isDark) Color.rgb(0, 0, 0) else Color.rgb(242, 242, 247)
        canvas.drawColor(bgColor)

        val primaryText = if (isDark) Color.WHITE else Color.BLACK
        val secondaryText = if (isDark) Color.rgb(152, 152, 159) else Color.rgb(108, 108, 112)
        val hairlineColor = if (isDark) Color.argb(34, 255, 255, 255) else Color.argb(24, 0, 0, 0)

        val monday = referenceDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weekNum = schedule.weekNumberAt(referenceDate)

        // 2. Top Lockscreen Clock Safe Zone (0..430px left clean) + Minimalist Title
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryText
            textSize = 40f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondaryText
            textSize = 26f
            textAlign = Paint.Align.RIGHT
        }
        val headerTitle = if (weekNum > 0) "第 $weekNum 周课表" else "课表预览"
        canvas.drawText(headerTitle, 56f, 488f, titlePaint)
        canvas.drawText("DriftSchedule", WIDTH - 56f, 486f, tagPaint)

        // 3. Main Liquid Glass Weekly Grid Card (x: 44..1036, y: 520..1740)
        val cardRect = RectF(44f, 520f, WIDTH - 44f, 1740f)
        val cardRadius = 34f

        val cardFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = if (isDark) Color.argb(215, 28, 28, 30) else Color.argb(232, 255, 255, 255)
        }
        val cardBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
            color = if (isDark) Color.argb(56, 255, 255, 255) else Color.argb(230, 255, 255, 255)
        }
        canvas.drawRoundRect(cardRect, cardRadius, cardRadius, cardFill)
        canvas.drawRoundRect(cardRect, cardRadius, cardRadius, cardBorder)

        // Determine max section rows (at least 10)
        val weekEventsByDay = (0..6).map { offset ->
            schedule.eventsOn(monday.plusDays(offset.toLong()))
        }
        val maxSection = maxOf(
            10,
            weekEventsByDay.flatten().maxOfOrNull { it.endSection } ?: 10
        ).coerceAtMost(14)

        val gridLeft = cardRect.left + 64f
        val gridRight = cardRect.right - 18f
        val gridTop = cardRect.top + 80f
        val gridBottom = cardRect.bottom - 22f
        val colWidth = (gridRight - gridLeft) / 7f
        val rowHeight = (gridBottom - gridTop) / maxSection.toFloat()

        // Weekday column headers
        val dayLabels = arrayOf("一", "二", "三", "四", "五", "六", "日")
        val dayHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryText
            textSize = 24f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val dateSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondaryText
            textSize = 18f
            textAlign = Paint.Align.CENTER
        }
        for (d in 0..6) {
            val cx = gridLeft + colWidth * (d + 0.5f)
            val date = monday.plusDays(d.toLong())
            canvas.drawText("周${dayLabels[d]}", cx, cardRect.top + 38f, dayHeaderPaint)
            canvas.drawText("${date.monthValue}/${date.dayOfMonth}", cx, cardRect.top + 64f, dateSubPaint)
        }

        // Horizontal & vertical hairlines + period numbers
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = hairlineColor
            strokeWidth = 1f
        }
        val periodPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondaryText
            textSize = 21f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawLine(cardRect.left + 16f, gridTop, cardRect.right - 16f, gridTop, linePaint)
        for (p in 1..maxSection) {
            val yTop = gridTop + (p - 1) * rowHeight
            val yCenter = yTop + rowHeight * 0.5f + 7f
            canvas.drawText(p.toString(), cardRect.left + 34f, yCenter, periodPaint)
            if (p < maxSection) {
                val yLine = gridTop + p * rowHeight
                canvas.drawLine(gridLeft, yLine, gridRight, yLine, linePaint)
            }
        }
        for (d in 1..6) {
            val x = gridLeft + d * colWidth
            canvas.drawLine(x, gridTop, x, gridBottom, linePaint)
        }

        // Draw course blocks with selected restrained CourseColorTheme
        val blockTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val blockRoomPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 16f
        }

        for (d in 0..6) {
            for (event in weekEventsByDay[d]) {
                val s = event.startSection.coerceIn(1, maxSection)
                val e = event.endSection.coerceIn(s, maxSection)
                val left = gridLeft + d * colWidth + 5f
                val right = gridLeft + (d + 1) * colWidth - 5f
                val top = gridTop + (s - 1) * rowHeight + 5f
                val bottom = gridTop + e * rowHeight - 5f
                val blockRect = RectF(left, top, right, bottom)

                val accentInt = CoursePalette.accentArgb(event.title, colorTheme, isDark)
                val fillAlpha = when (colorTheme) {
                    CourseColorTheme.MONOCHROME -> if (isDark) 42 else 24
                    else -> if (isDark) 58 else 36
                }
                val blockFillColor = Color.argb(
                    fillAlpha,
                    Color.red(accentInt),
                    Color.green(accentInt),
                    Color.blue(accentInt)
                )
                val blockBorderColor = Color.argb(
                    if (isDark) 115 else 90,
                    Color.red(accentInt),
                    Color.green(accentInt),
                    Color.blue(accentInt)
                )

                val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    color = blockFillColor
                }
                val borderP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 1.4f
                    color = blockBorderColor
                }
                canvas.drawRoundRect(blockRect, 16f, 16f, fillP)
                canvas.drawRoundRect(blockRect, 16f, 16f, borderP)

                // Draw wrapped title & classroom inside cell
                val innerW = (blockRect.width() - 16f).toInt().coerceAtLeast(24)
                val innerH = (blockRect.height() - 16f).coerceAtLeast(20f)
                blockTitlePaint.color = primaryText
                blockRoomPaint.color = secondaryText

                val titleLayout = StaticLayout.Builder
                    .obtain(event.title, 0, event.title.length, blockTitlePaint, innerW)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setMaxLines(3)
                    .build()

                canvas.save()
                canvas.clipRect(blockRect.left + 8f, blockRect.top + 8f, blockRect.right - 8f, blockRect.bottom - 8f)
                canvas.translate(blockRect.left + 8f, blockRect.top + 8f)
                titleLayout.draw(canvas)

                val roomText = event.room.ifBlank { "" }
                if (roomText.isNotEmpty() && titleLayout.height + 24f < innerH) {
                    canvas.translate(0f, titleLayout.height + 6f)
                    val roomLayout = StaticLayout.Builder
                        .obtain(roomText, 0, roomText.length, blockRoomPaint, innerW)
                        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                        .setMaxLines(2)
                        .build()
                    roomLayout.draw(canvas)
                }
                canvas.restore()
            }
        }

        return bitmap
    }

    private fun savePngToGallery(context: Context, bitmap: Bitmap, fileName: String): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/DriftSchedule")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("无法创建相册图片条目")
            resolver.openOutputStream(uri)?.use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    throw IllegalStateException("PNG 写入失败")
                }
            } ?: throw IllegalStateException("无法打开相册写入流")

            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return "Pictures/DriftSchedule/$fileName"
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "DriftSchedule"
            )
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, fileName)
            FileOutputStream(file).use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    throw IllegalStateException("PNG 写入失败")
                }
            }
            return file.absolutePath
        }
    }
}
