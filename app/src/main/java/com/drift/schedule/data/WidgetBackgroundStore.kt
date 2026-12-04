package com.drift.schedule.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

/**
 * Persists a downscaled, compressed custom background image for all desktop widgets
 * inside App private storage (`filesDir/widget_custom_bg.jpg`).
 */
object WidgetBackgroundStore {

    private const val FILE_NAME = "widget_custom_bg.jpg"
    private const val MAX_EDGE_PX = 1080

    fun backgroundFile(context: Context): File = File(context.applicationContext.filesDir, FILE_NAME)

    fun hasCustomBackground(context: Context): Boolean = backgroundFile(context).exists()

    fun loadCustomBackground(context: Context): Bitmap? {
        val file = backgroundFile(context)
        if (!file.exists()) return null
        return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    fun saveFromUri(context: Context, uri: Uri): Result<Unit> = runCatching {
        val resolver = context.applicationContext.contentResolver
        // 1. Read bounds first to compute safe sample size
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            ?: throw IllegalStateException("无法读取所选图片")

        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        require(rawW > 0 && rawH > 0) { "无效的图片文件" }

        var sampleSize = 1
        while (maxOf(rawW / sampleSize, rawH / sampleSize) > MAX_EDGE_PX * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        } ?: throw IllegalStateException("图片解码失败")

        val maxDim = maxOf(decoded.width, decoded.height)
        val finalBitmap = if (maxDim > MAX_EDGE_PX) {
            val scale = MAX_EDGE_PX.toFloat() / maxDim.toFloat()
            val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
            val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also {
                if (it !== decoded) decoded.recycle()
            }
        } else {
            decoded
        }

        val targetFile = backgroundFile(context)
        val tmpFile = File(context.applicationContext.filesDir, "$FILE_NAME.tmp")
        FileOutputStream(tmpFile).use { out ->
            finalBitmap.compress(Bitmap.CompressFormat.JPEG, 86, out)
        }
        finalBitmap.recycle()

        if (!tmpFile.renameTo(targetFile)) {
            tmpFile.copyTo(targetFile, overwrite = true)
            tmpFile.delete()
        }
    }

    fun clearCustomBackground(context: Context) {
        backgroundFile(context).delete()
    }
}
