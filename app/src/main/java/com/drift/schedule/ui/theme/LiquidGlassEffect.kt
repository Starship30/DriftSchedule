package com.drift.schedule.ui.theme

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object LiquidGlassSupport {
    val isAgslSupported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
}

/**
 * Crystal-clear Apple iOS 26 Liquid Glass AGSL RuntimeShader (API 33+):
 * - Preserves backdrop brightness cleanly (never darkens transparent pixels!)
 * - Real curved-lens SDF edge refraction + subtle RGB dispersion
 * - Crisp pure-white directional Fresnel specular rim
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

        float eps = 2.0;
        float dx = sdRoundedBox(p + float2(eps, 0.0), halfSize, r) - sdRoundedBox(p - float2(eps, 0.0), halfSize, r);
        float dy = sdRoundedBox(p + float2(0.0, eps), halfSize, r) - sdRoundedBox(p - float2(0.0, eps), halfSize, r);
        float2 normal = normalize(float2(dx, dy) + float2(0.0001));

        float bevelWidth = clamp(min(size.x, size.y) * 0.30, 14.0, 30.0);
        float bevel = clamp(1.0 - (-dist / bevelWidth), 0.0, 1.0);
        float curve = pow(bevel, 2.0);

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

        // Preserve exact backdrop alpha so transparent regions never turn muddy gray
        half alpha = sG.a;
        half3 refracted = half3(sR.r, sG.g, sB.b);

        float topLeftLight = clamp(dot(normal, normalize(float2(-0.70, -0.72))), 0.0, 1.0);
        float bottomRightBounce = clamp(dot(normal, normalize(float2(0.68, 0.73))), 0.0, 1.0);
        float rimBand = smoothstep(2.8, 0.0, abs(dist + 1.0));
        float rimGlow = rimBand * (0.22 + 0.78 * pow(topLeftLight, 2.0) + 0.30 * pow(bottomRightBounce, 2.0));

        half specStrength = half(isDark > 0.5 ? 0.32 : 0.75);
        half3 finalRgb = clamp(refracted + half3(rimGlow) * specStrength, half3(0.0), half3(1.0));

        return half4(finalRgb, alpha);
    }
"""

/**
 * Crystal-clear iOS 26 card surface (used for course cards & preview cards):
 * - Liquid Glass ON: ultra-clean translucent bright glass in Light Mode (White 0.80f + 0.6dp
 *   white specular border + soft ambient shadow), translucent obsidian in Dark Mode (Black 0.25f
 *   over #1C1C1E tint + 0.6dp subtle white rim). Zero gray fog, zero color gradients.
 * - Liquid Glass OFF: crisp native iOS solid rounded card (#FFFFFF / #1C1C1E).
 */
@Composable
fun Modifier.iosCardSurface(
    liquidGlassEnabled: Boolean,
    highlighted: Boolean = false,
    cornerRadius: Dp = 20.dp
): Modifier {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(cornerRadius)

    if (liquidGlassEnabled) {
        val fillColor = if (palette.isDark) {
            if (highlighted) Color(0xFF222225).copy(alpha = 0.76f) else Color(0xFF18181A).copy(alpha = 0.68f)
        } else {
            if (highlighted) Color.White.copy(alpha = 0.88f) else Color.White.copy(alpha = 0.74f)
        }
        val borderColor = if (palette.isDark) {
            Color.White.copy(alpha = 0.16f)
        } else {
            Color.White.copy(alpha = 0.92f)
        }
        return this
            .shadow(
                elevation = if (palette.isDark) 4.dp else 8.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = if (palette.isDark) 0.30f else 0.07f),
                spotColor = Color.Black.copy(alpha = if (palette.isDark) 0.35f else 0.09f)
            )
            .clip(shape)
            .background(fillColor)
            .border(BorderStroke(0.6.dp, borderColor), shape)
    }

    return this
        .clip(shape)
        .background(palette.solidCard)
        .border(BorderStroke(0.5.dp, palette.solidCardBorder), shape)
}

/**
 * Floating crystal-clear iOS 26 Liquid Glass container (used for top header AND bottom capsule Tab Bar):
 * - Light mode: crystal-clear White 0.20f veil over real blurred & refracted backdrop (ZERO gray fog!)
 * - Dark mode: Black 0.25f veil over real blurred & refracted backdrop
 * - 0.6dp crisp highlight rim + soft ambient drop shadow
 */
@Composable
fun FloatingGlassBar(
    backdropLayer: GraphicsLayer,
    backdropRootOffset: Offset,
    liquidGlassEnabled: Boolean,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    shape: Shape = RoundedCornerShape(cornerRadius),
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalGlassPalette.current
    val useRealGlass = liquidGlassEnabled && LiquidGlassSupport.isAgslSupported

    var barRootOffset by remember { mutableStateOf(Offset.Zero) }
    var barSize by remember { mutableStateOf(IntSize.Zero) }

    val glassVeil = if (palette.isDark) {
        Color.Black.copy(alpha = 0.25f)
    } else {
        Color.White.copy(alpha = 0.20f)
    }
    val rimColor = if (palette.isDark) {
        Color.White.copy(alpha = 0.18f)
    } else {
        Color.White.copy(alpha = 0.85f)
    }

    Box(
        modifier = modifier
            .shadow(
                elevation = if (palette.isDark) 10.dp else 14.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = if (palette.isDark) 0.45f else 0.09f),
                spotColor = Color.Black.copy(alpha = if (palette.isDark) 0.50f else 0.12f)
            )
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
                blurDp = 12.dp,
                refractPx = 15f,
                dispersionPx = 2.4f,
                lensZoom = 1.0f,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(glassVeil)
                    .border(BorderStroke(0.6.dp, rimColor), shape)
            )
        } else {
            val fallbackFill = if (palette.isDark) {
                Color(0xFF1C1C1E).copy(alpha = 0.94f)
            } else {
                Color.White.copy(alpha = 0.95f)
            }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(fallbackFill)
                    .border(BorderStroke(0.5.dp, palette.solidCardBorder), shape)
            )
        }

        content()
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
 * Native Apple iOS Switch:
 * - 51dp x 31dp capsule track (#34C759 green when ON; #E9E9EA light / #39393D dark when OFF)
 * - 27dp pure white circular thumb with soft shadow and spring translation
 */
@Composable
fun IosSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalGlassPalette.current
    val trackColor by animateColorAsState(
        targetValue = when {
            checked -> Color(0xFF34C759)
            palette.isDark -> Color(0xFF39393D)
            else -> Color(0xFFE9E9EA)
        },
        animationSpec = tween(200),
        label = "iosSwitchTrack"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 2.dp,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "iosSwitchThumb"
    )

    Box(
        modifier = modifier
            .width(51.dp)
            .height(31.dp)
            .clip(CircleShape)
            .background(trackColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onCheckedChange(!checked) },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(27.dp)
                .shadow(elevation = 3.dp, shape = CircleShape)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

/**
 * Native iOS Pill TextField:
 * - Full capsule shape (CircleShape for single-line, 22dp rounded for multi-line)
 * - Soft neutral fill (#EFEFF4 light / #2C2C2E dark), zero harsh outline border
 */
@Composable
fun IosPillTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 6,
    visualTransformation: VisualTransformation = VisualTransformation.None
) {
    val palette = LocalGlassPalette.current
    val fillColor = if (palette.isDark) Color(0xFF2C2C2E) else Color(0xFFEFEFF4)
    val shape = if (singleLine) CircleShape else RoundedCornerShape(22.dp)

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        visualTransformation = visualTransformation,
        textStyle = TextStyle(
            color = palette.textPrimary,
            fontSize = 15.sp
        ),
        cursorBrush = SolidColor(palette.accent),
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(fillColor)
            .padding(
                horizontal = 18.dp,
                vertical = if (singleLine) 13.dp else 14.dp
            ),
        decorationBox = { innerTextField ->
            Box(contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        color = palette.textTertiary,
                        fontSize = 15.sp,
                        maxLines = if (singleLine) 1 else 2
                    )
                }
                innerTextField()
            }
        }
    )
}
