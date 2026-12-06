package com.drift.schedule.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Full-screen iOS-style circular avatar cropper supporting pinch-to-zoom and drag-to-pan.
 */
@Composable
fun AvatarCropDialog(
    uri: Uri,
    onDismiss: () -> Unit,
    onConfirm: (Bitmap) -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    var sourceBitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var loadFailed by remember(uri) { mutableStateOf(false) }

    LaunchedEffect(uri) {
        loadFailed = false
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val src = ImageDecoder.createSource(context.contentResolver, uri)
                    ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        val maxDim = maxOf(info.size.width, info.size.height)
                        if (maxDim > 1600) {
                            val ratio = 1600f / maxDim
                            decoder.setTargetSize(
                                (info.size.width * ratio).roundToInt().coerceAtLeast(1),
                                (info.size.height * ratio).roundToInt().coerceAtLeast(1)
                            )
                        }
                    }
                } else {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream)
                    }
                }
            }.getOrNull()
        }
        if (loaded != null) {
            sourceBitmap = loaded
        } else {
            loadFailed = true
        }
    }

    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var zoom by remember(uri) { mutableFloatStateOf(1f) }
    var offset by remember(uri) { mutableStateOf(Offset.Zero) }

    val cropDiameterPx = remember(containerSize) {
        if (containerSize.width > 0 && containerSize.height > 0) {
            minOf(containerSize.width, containerSize.height) * 0.82f
        } else {
            0f
        }
    }

    val bmp = sourceBitmap
    val baseScale = remember(bmp, cropDiameterPx) {
        if (bmp != null && cropDiameterPx > 0f) {
            cropDiameterPx / minOf(bmp.width, bmp.height).toFloat()
        } else {
            1f
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .onSizeChanged { containerSize = it }
                .pointerInput(bmp, cropDiameterPx, baseScale) {
                    if (bmp == null || cropDiameterPx <= 0f) return@pointerInput
                    detectTransformGestures { _, pan, gestureZoom, _ ->
                        val newZoom = (zoom * gestureZoom).coerceIn(1f, 4f)
                        val effectiveScale = baseScale * newZoom
                        val maxX = ((bmp.width * effectiveScale - cropDiameterPx) / 2f).coerceAtLeast(0f)
                        val maxY = ((bmp.height * effectiveScale - cropDiameterPx) / 2f).coerceAtLeast(0f)
                        zoom = newZoom
                        offset = Offset(
                            x = (offset.x + pan.x).coerceIn(-maxX, maxX),
                            y = (offset.y + pan.y).coerceIn(-maxY, maxY)
                        )
                    }
                }
        ) {
            if (bmp != null && cropDiameterPx > 0f) {
                val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
                Image(
                    bitmap = imageBitmap,
                    contentDescription = "裁剪头像",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(
                            width = with(density) { (bmp.width * baseScale).toDp() },
                            height = with(density) { (bmp.height * baseScale).toDp() }
                        )
                        .align(Alignment.Center)
                        .graphicsLayer(
                            scaleX = zoom,
                            scaleY = zoom,
                            translationX = offset.x,
                            translationY = offset.y
                        )
                )

                // Dark translucent scrim with crisp circular cutout
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val radius = cropDiameterPx / 2f
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val fullRect = Path().apply {
                        addRect(Rect(0f, 0f, size.width, size.height))
                    }
                    val circle = Path().apply {
                        addOval(
                            Rect(
                                left = center.x - radius,
                                top = center.y - radius,
                                right = center.x + radius,
                                bottom = center.y + radius
                            )
                        )
                    }
                    val scrimPath = Path.combine(PathOperation.Difference, fullRect, circle)
                    drawPath(path = scrimPath, color = Color.Black.copy(alpha = 0.64f))
                    drawCircle(
                        color = Color.White.copy(alpha = 0.78f),
                        radius = radius,
                        center = center,
                        style = Stroke(width = 1.dp.toPx())
                    )
                }
            } else if (loadFailed) {
                Text(
                    text = "无法读取所选图片，请返回重试",
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 15.sp,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                CircularProgressIndicator(
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            // Top iOS Hint
            Text(
                text = "移动和缩放",
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 20.dp)
            )

            // Bottom iOS Action Bar
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 22.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "取消",
                    color = Color.White,
                    fontSize = 17.sp,
                    modifier = Modifier
                        .clickable { onDismiss() }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )

                Text(
                    text = "选取",
                    color = if (bmp != null) Color(0xFF0A84FF) else Color.Gray,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clickable(enabled = bmp != null && cropDiameterPx > 0f) {
                            val currentBmp = bmp ?: return@clickable
                            val effectiveScale = baseScale * zoom
                            val cropSideBmp = cropDiameterPx / effectiveScale
                            val centerX = currentBmp.width / 2f - offset.x / effectiveScale
                            val centerY = currentBmp.height / 2f - offset.y / effectiveScale
                            val srcLeft = (centerX - cropSideBmp / 2f)
                                .roundToInt()
                                .coerceIn(0, (currentBmp.width - 1).coerceAtLeast(0))
                            val srcTop = (centerY - cropSideBmp / 2f)
                                .roundToInt()
                                .coerceIn(0, (currentBmp.height - 1).coerceAtLeast(0))
                            val srcSize = cropSideBmp
                                .roundToInt()
                                .coerceAtMost(minOf(currentBmp.width - srcLeft, currentBmp.height - srcTop))
                                .coerceAtLeast(1)
                            val cropped = Bitmap.createBitmap(currentBmp, srcLeft, srcTop, srcSize, srcSize)
                            val scaled = Bitmap.createScaledBitmap(cropped, 320, 320, true)
                            if (cropped !== currentBmp && cropped !== scaled) cropped.recycle()
                            onConfirm(scaled)
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }
        }
    }
}
