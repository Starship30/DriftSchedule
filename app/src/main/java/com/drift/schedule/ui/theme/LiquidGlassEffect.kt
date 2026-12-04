package com.drift.schedule.ui.theme

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

object LiquidGlassSupport {
    val isAgslSupported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
}

/**
 * Pure colorless AGSL edge-refraction shader for Android 13+ (API 33+).
 * Applies subtle optical bevel refraction to the blurred backdrop without adding
 * any color tint, gradient, or synthetic glare.
 */
private const val NEUTRAL_EDGE_REFRACTION_AGSL = """
    uniform shader content;
    uniform float2 resolution;
    uniform float cornerRadius;

    float sdRoundedBox(float2 p, float2 b, float r) {
        float2 q = abs(p) - b + float2(r);
        return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
    }

    half4 main(float2 fragCoord) {
        float2 size = max(resolution, float2(1.0, 1.0));
        float2 halfSize = size * 0.5;
        float2 p = fragCoord - halfSize;
        float r = min(cornerRadius, min(halfSize.x, halfSize.y));
        float dist = sdRoundedBox(p, halfSize, r);

        float eps = 2.0;
        float dx = sdRoundedBox(p + float2(eps, 0.0), halfSize, r) - sdRoundedBox(p - float2(eps, 0.0), halfSize, r);
        float dy = sdRoundedBox(p + float2(0.0, eps), halfSize, r) - sdRoundedBox(p - float2(0.0, eps), halfSize, r);
        float2 normal = normalize(float2(dx, dy) + float2(0.0001));

        float bevel = clamp(1.0 - (-dist / 20.0), 0.0, 1.0);
        float bend = pow(bevel, 2.2) * 8.0;
        float2 sampleCoord = clamp(fragCoord - normal * bend, float2(0.0), size - float2(1.0));
        return content.eval(sampleCoord);
    }
"""

/**
 * Uniform neutral iOS surface for list cards:
 * - Liquid Glass ON (API 33+): pure neutral translucent fill + 0.6dp hairline border, zero gradients.
 * - Liquid Glass OFF or API < 33: crisp native iOS solid rounded card (#1C1C1E / #FFFFFF).
 */
@Composable
fun Modifier.iosCardSurface(
    liquidGlassEnabled: Boolean,
    highlighted: Boolean = false,
    cornerRadius: Dp = 18.dp
): Modifier {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(cornerRadius)
    val useGlass = liquidGlassEnabled && LiquidGlassSupport.isAgslSupported

    val fillColor = when {
        useGlass && highlighted -> palette.glassCardHighlight
        useGlass -> palette.glassCardFill
        else -> palette.solidCard
    }
    val borderColor = if (useGlass) palette.glassHairlineBorder else palette.solidCardBorder
    val borderWidth = if (useGlass) 0.6.dp else 0.5.dp

    return this
        .clip(shape)
        .background(fillColor)
        .border(BorderStroke(borderWidth, borderColor), shape)
}

/**
 * Floating iOS Liquid Glass bar (for top header & week strip):
 * - When enabled on API 33+, samples the real scrolling [backdropLayer] behind this bar,
 *   applies real-time GPU Gaussian blur + colorless AGSL edge refraction, and overlays
 *   a uniform neutral tint + 0.6dp hairline border (zero color gradients).
 * - When disabled or below API 33, cleanly falls back to a native iOS solid surface.
 */
@Composable
fun FloatingGlassBar(
    backdropLayer: GraphicsLayer,
    backdropRootOffset: Offset,
    liquidGlassEnabled: Boolean,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(cornerRadius)
    val useRealGlass = liquidGlassEnabled && LiquidGlassSupport.isAgslSupported

    var barRootOffset by remember { mutableStateOf(Offset.Zero) }
    var barSize by remember { mutableStateOf(IntSize.Zero) }

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                barRootOffset = coords.positionInRoot()
                barSize = coords.size
            }
            .clip(shape)
    ) {
        if (useRealGlass && barSize.width > 0 && barSize.height > 0) {
            RealBackdropBlurLayer(
                backdropLayer = backdropLayer,
                relativeOffset = barRootOffset - backdropRootOffset,
                size = barSize,
                cornerRadius = cornerRadius,
                modifier = Modifier.matchParentSize()
            )
            // Uniform neutral translucent veil + crisp 0.6dp hairline border (no gradients)
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(palette.glassFloatingFill)
                    .border(BorderStroke(0.6.dp, palette.glassHairlineBorder), shape)
            )
        } else {
            // Native iOS clean solid fallback
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(palette.solidCard)
                    .border(BorderStroke(0.5.dp, palette.solidCardBorder), shape)
            )
        }

        content()
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun RealBackdropBlurLayer(
    backdropLayer: GraphicsLayer,
    relativeOffset: Offset,
    size: IntSize,
    cornerRadius: Dp,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val radiusPx = with(density) { cornerRadius.toPx() }
    val blurRadiusPx = with(density) { 20.dp.toPx() }

    val shader = remember { RuntimeShader(NEUTRAL_EDGE_REFRACTION_AGSL) }
    val renderEffect = remember(size, radiusPx, blurRadiusPx) {
        shader.setFloatUniform("resolution", size.width.toFloat(), size.height.toFloat())
        shader.setFloatUniform("cornerRadius", radiusPx)
        val blur = RenderEffect.createBlurEffect(
            blurRadiusPx,
            blurRadiusPx,
            Shader.TileMode.CLAMP
        )
        val refract = RenderEffect.createRuntimeShaderEffect(shader, "content")
        RenderEffect.createChainEffect(refract, blur).asComposeRenderEffect()
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                this.renderEffect = renderEffect
                clip = true
            }
            .drawBehind {
                translate(left = -relativeOffset.x, top = -relativeOffset.y) {
                    drawLayer(backdropLayer)
                }
            }
    )
}

/**
 * Standard iOS full-width docked Tab Bar surface (reference: iOS Shortcuts app):
 * - 0.5dp top hairline divider (Black 0.12f light / White 0.14f dark)
 * - Translucent neutral surface (White 0.78f light / #161618 0.78f dark)
 * - Real-time GPU backdrop blur on API 33+ when Liquid Glass is enabled
 */
@Composable
fun IosDockedTabBarContainer(
    backdropLayer: GraphicsLayer,
    backdropRootOffset: Offset,
    liquidGlassEnabled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val palette = LocalGlassPalette.current
    val useBlur = liquidGlassEnabled && LiquidGlassSupport.isAgslSupported

    var barRootOffset by remember { mutableStateOf(Offset.Zero) }
    var barSize by remember { mutableStateOf(IntSize.Zero) }

    val barFill = if (palette.isDark) {
        Color(0xFF161618).copy(alpha = if (useBlur) 0.78f else 0.94f)
    } else {
        Color.White.copy(alpha = if (useBlur) 0.78f else 0.94f)
    }
    val topDividerColor = if (palette.isDark) {
        Color.White.copy(alpha = 0.14f)
    } else {
        Color.Black.copy(alpha = 0.12f)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                barRootOffset = coords.positionInRoot()
                barSize = coords.size
            }
            .clipToBounds()
    ) {
        if (useBlur && barSize.width > 0 && barSize.height > 0) {
            DockedBlurBackdrop(
                backdropLayer = backdropLayer,
                relativeOffset = barRootOffset - backdropRootOffset,
                modifier = Modifier.matchParentSize()
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(barFill)
                .navigationBarsPadding()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(topDividerColor)
            )
            content()
        }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun DockedBlurBackdrop(
    backdropLayer: GraphicsLayer,
    relativeOffset: Offset,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val blurRadiusPx = with(density) { 22.dp.toPx() }
    val blurEffect = remember(blurRadiusPx) {
        RenderEffect.createBlurEffect(
            blurRadiusPx,
            blurRadiusPx,
            Shader.TileMode.CLAMP
        ).asComposeRenderEffect()
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                this.renderEffect = blurEffect
                clip = true
            }
            .drawBehind {
                translate(left = -relativeOffset.x, top = -relativeOffset.y) {
                    drawLayer(backdropLayer)
                }
            }
    )
}
