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
 * True Apple iOS 26 Liquid Glass AGSL RuntimeShader (API 33+):
 * - Rounded-rectangle SDF bevel normal field
 * - Real curved-lens edge refraction (visibly bends scrolling cards/text across the rim)
 * - Subtle RGB chromatic dispersion along the curved bevel
 * - Directional pure-white Fresnel specular catch-light (top-left primary + bottom-right bounce)
 * - Zero color gradients and zero muddy gray/white fog veil
 */
private const val LIQUID_GLASS_LENS_AGSL = """
    uniform shader content;
    uniform float2 resolution;
    uniform float cornerRadius;
    uniform float isDark;
    uniform float refractPx;
    uniform float dispersionPx;
    uniform float lensZoom;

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

        // Surface normal via SDF gradient
        float eps = 2.0;
        float dx = sdRoundedBox(p + float2(eps, 0.0), halfSize, r) - sdRoundedBox(p - float2(eps, 0.0), halfSize, r);
        float dy = sdRoundedBox(p + float2(0.0, eps), halfSize, r) - sdRoundedBox(p - float2(0.0, eps), halfSize, r);
        float2 normal = normalize(float2(dx, dy) + float2(0.0001));

        // Curved bevel zone near the perimeter
        float bevelWidth = clamp(min(size.x, size.y) * 0.34, 16.0, 34.0);
        float bevel = clamp(1.0 - (-dist / bevelWidth), 0.0, 1.0);
        float curve = pow(bevel, 2.0);

        // Subtle center lens magnification + strong curved-edge refraction
        float2 zoomedCoord = halfSize + p / max(lensZoom, 1.0);
        float2 baseCoord = zoomedCoord - normal * (curve * refractPx);
        float2 dispVec = normal * (pow(bevel, 2.4) * dispersionPx);

        float2 maxCoord = size - float2(1.0);
        float2 cR = clamp(baseCoord - dispVec, float2(0.0), maxCoord);
        float2 cG = clamp(baseCoord, float2(0.0), maxCoord);
        float2 cB = clamp(baseCoord + dispVec, float2(0.0), maxCoord);

        half4 sR = content.eval(cR);
        half4 sG = content.eval(cG);
        half4 sB = content.eval(cB);
        half3 refracted = half3(sR.r, sG.g, sB.b);

        // Directional neutral Fresnel specular rim (top-left primary + bottom-right bounce)
        float topLeftLight = clamp(dot(normal, normalize(float2(-0.70, -0.72))), 0.0, 1.0);
        float bottomRightBounce = clamp(dot(normal, normalize(float2(0.68, 0.73))), 0.0, 1.0);
        float rimBand = smoothstep(3.2, 0.0, abs(dist + 1.0));
        float rimGlow = rimBand * (0.20 + 0.80 * pow(topLeftLight, 2.0) + 0.32 * pow(bottomRightBounce, 2.0));

        // Subtle inner bevel luminance lift (crystal-clear glass thickness, no fog)
        float bevelLift = pow(bevel, 3.2) * (isDark > 0.5 ? 0.06 : 0.09);

        half specStrength = half(isDark > 0.5 ? 0.42 : 0.65);
        half3 finalRgb = clamp(refracted + half3(bevelLift) + half3(rimGlow) * specStrength, half3(0.0), half3(1.0));

        return half4(finalRgb, max(sG.a, half(0.98)));
    }
"""

/**
 * Top-lip refraction AGSL RuntimeShader for the docked full-width iOS Tab Bar:
 * bends and subtly disperses scrolling content as it passes under the top lip of the Tab Bar.
 */
private const val DOCKED_BAR_REFRACT_AGSL = """
    uniform shader content;
    uniform float2 resolution;
    uniform float isDark;

    half4 main(float2 fragCoord) {
        float2 size = max(resolution, float2(1.0, 1.0));
        float lipDepth = 22.0;
        float lip = clamp(1.0 - (fragCoord.y / lipDepth), 0.0, 1.0);
        float curve = pow(lip, 2.1);

        float bendY = curve * 14.0;
        float dispY = pow(lip, 2.5) * 2.4;

        float2 maxCoord = size - float2(1.0);
        float2 cR = clamp(float2(fragCoord.x, fragCoord.y + bendY + dispY), float2(0.0), maxCoord);
        float2 cG = clamp(float2(fragCoord.x, fragCoord.y + bendY), float2(0.0), maxCoord);
        float2 cB = clamp(float2(fragCoord.x, fragCoord.y + bendY - dispY), float2(0.0), maxCoord);

        half4 sR = content.eval(cR);
        half4 sG = content.eval(cG);
        half4 sB = content.eval(cB);
        half3 rgb = half3(sR.r, sG.g, sB.b);

        // Crisp top-edge directional glass lip specular
        float topLine = smoothstep(2.4, 0.0, fragCoord.y);
        half spec = half(topLine * (isDark > 0.5 ? 0.24 : 0.45));

        return half4(clamp(rgb + half3(spec), half3(0.0), half3(1.0)), max(sG.a, half(0.98)));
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
 * Floating iOS 26 Liquid Glass bar (for top header & week strip):
 * - When enabled on API 33+, samples the real scrolling [backdropLayer] behind this bar,
 *   applies GPU blur + curved SDF lens refraction + subtle RGB dispersion + directional specular rim,
 *   with crystal-clear transparency (no muddy fog or colored gradient).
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

    // Ultra-light crystal-clear neutral tint so refracted backdrop remains crisp and vivid
    val crystalVeil = if (palette.isDark) {
        Color.Black.copy(alpha = 0.22f)
    } else {
        Color.White.copy(alpha = 0.42f)
    }

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                barRootOffset = coords.positionInRoot()
                barSize = coords.size
            }
            .clip(shape)
    ) {
        if (useRealGlass && barSize.width > 0 && barSize.height > 0) {
            RealLensBlurBackdrop(
                backdropLayer = backdropLayer,
                relativeOffset = barRootOffset - backdropRootOffset,
                size = barSize,
                cornerRadius = cornerRadius,
                isDark = palette.isDark,
                blurDp = 14.dp,
                refractPx = 18f,
                dispersionPx = 3.0f,
                lensZoom = 1.0f,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(crystalVeil)
                    .border(BorderStroke(0.6.dp, palette.glassHairlineBorder), shape)
            )
        } else {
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

/**
 * Crystal-clear Liquid Glass sliding lens capsule (used for Mon-Sun weekday selection):
 * - Samples the underlying [backdropLayer] (the 7-day text strip) with subtle optical
 *   magnification (1.06x) + curved SDF edge refraction + directional Fresnel rim.
 * - Falls back cleanly on API < 33 or when Liquid Glass is OFF.
 */
@Composable
fun SlidingGlassLensCapsule(
    backdropLayer: GraphicsLayer,
    relativeOffset: Offset,
    liquidGlassEnabled: Boolean,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp
) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(cornerRadius)
    val useRealGlass = liquidGlassEnabled && LiquidGlassSupport.isAgslSupported
    var capsuleSize by remember { mutableStateOf(IntSize.Zero) }

    Box(
        modifier = modifier
            .onGloballyPositioned { coords -> capsuleSize = coords.size }
            .clip(shape)
    ) {
        if (useRealGlass && capsuleSize.width > 0 && capsuleSize.height > 0) {
            RealLensBlurBackdrop(
                backdropLayer = backdropLayer,
                relativeOffset = relativeOffset,
                size = capsuleSize,
                cornerRadius = cornerRadius,
                isDark = palette.isDark,
                blurDp = 0.dp,
                refractPx = 10f,
                dispersionPx = 1.8f,
                lensZoom = 1.06f,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(if (palette.isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.24f))
                    .border(BorderStroke(0.7.dp, palette.glassHairlineBorder), shape)
            )
        } else {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(if (palette.isDark) Color(0x22FFFFFF) else Color(0xCCFFFFFF))
                    .border(BorderStroke(0.6.dp, palette.glassHairlineBorder), shape)
            )
        }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun RealLensBlurBackdrop(
    backdropLayer: GraphicsLayer,
    relativeOffset: Offset,
    size: IntSize,
    cornerRadius: Dp,
    isDark: Boolean,
    blurDp: Dp,
    refractPx: Float,
    dispersionPx: Float,
    lensZoom: Float,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val radiusPx = with(density) { cornerRadius.toPx() }
    val blurRadiusPx = with(density) { blurDp.toPx() }

    val shader = remember { RuntimeShader(LIQUID_GLASS_LENS_AGSL) }
    val renderEffect = remember(size, radiusPx, blurRadiusPx, isDark, refractPx, dispersionPx, lensZoom) {
        shader.setFloatUniform("resolution", size.width.toFloat(), size.height.toFloat())
        shader.setFloatUniform("cornerRadius", radiusPx)
        shader.setFloatUniform("isDark", if (isDark) 1f else 0f)
        shader.setFloatUniform("refractPx", refractPx)
        shader.setFloatUniform("dispersionPx", dispersionPx)
        shader.setFloatUniform("lensZoom", lensZoom)
        val refract = RenderEffect.createRuntimeShaderEffect(shader, "content")
        val chained = if (blurRadiusPx > 0.5f) {
            val blur = RenderEffect.createBlurEffect(
                blurRadiusPx,
                blurRadiusPx,
                Shader.TileMode.CLAMP
            )
            RenderEffect.createChainEffect(refract, blur)
        } else {
            refract
        }
        chained.asComposeRenderEffect()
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
 * Standard iOS full-width docked Tab Bar surface with true top-lip optical refraction:
 * - 0.5dp top hairline divider (Black 0.12f light / White 0.14f dark)
 * - Crystal-clear translucent neutral surface (no muddy fog)
 * - Real-time GPU blur + top-edge lens refraction on API 33+ when Liquid Glass is enabled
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
        Color(0xFF161618).copy(alpha = if (useBlur) 0.56f else 0.94f)
    } else {
        Color.White.copy(alpha = if (useBlur) 0.58f else 0.94f)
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
            DockedRefractBlurBackdrop(
                backdropLayer = backdropLayer,
                relativeOffset = barRootOffset - backdropRootOffset,
                size = barSize,
                isDark = palette.isDark,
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
private fun DockedRefractBlurBackdrop(
    backdropLayer: GraphicsLayer,
    relativeOffset: Offset,
    size: IntSize,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val blurRadiusPx = with(density) { 16.dp.toPx() }
    val shader = remember { RuntimeShader(DOCKED_BAR_REFRACT_AGSL) }
    val renderEffect = remember(size, blurRadiusPx, isDark) {
        shader.setFloatUniform("resolution", size.width.toFloat(), size.height.toFloat())
        shader.setFloatUniform("isDark", if (isDark) 1f else 0f)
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
