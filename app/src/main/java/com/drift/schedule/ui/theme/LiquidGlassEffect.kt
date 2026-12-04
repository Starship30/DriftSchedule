package com.drift.schedule.ui.theme

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object LiquidGlassSupport {
    val isAgslSupported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
}

/**
 * Android 13+ (API 33+) AGSL RuntimeShader implementing real Liquid Glass optics:
 * - Rounded-rectangle SDF bevel normal field
 * - Curved-edge refraction over the ambient light field
 * - Subtle RGB chromatic dispersion along the glass rim
 * - Fresnel top-left specular arc + soft frosted body
 */
private const val LIQUID_GLASS_AGSL = """
    uniform float2 resolution;
    uniform float cornerRadius;
    uniform float isDark;
    uniform float highlighted;

    float sdRoundedBox(float2 p, float2 b, float r) {
        float2 q = abs(p) - b + float2(r);
        return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
    }

    float3 sampleAmbientLight(float2 uv, float dark) {
        float2 orbA = float2(0.16, 0.14);
        float2 orbB = float2(0.86, 0.82);
        float dA = length(uv - orbA);
        float dB = length(uv - orbB);
        float glowA = exp(-dA * dA * 3.4);
        float glowB = exp(-dB * dB * 3.0);

        if (dark > 0.5) {
            float3 base = mix(float3(0.08, 0.13, 0.22), float3(0.14, 0.22, 0.36), 1.0 - uv.y);
            base += glowA * float3(0.24, 0.48, 0.92) * 0.55;
            base += glowB * float3(0.42, 0.36, 0.88) * 0.42;
            return base;
        } else {
            float3 base = mix(float3(0.95, 0.97, 1.00), float3(0.86, 0.92, 0.99), uv.y);
            base += glowA * float3(0.45, 0.72, 1.00) * 0.28;
            base += glowB * float3(0.68, 0.76, 1.00) * 0.22;
            return base;
        }
    }

    half4 main(float2 fragCoord) {
        float2 size = max(resolution, float2(1.0, 1.0));
        float2 halfSize = size * 0.5;
        float2 p = fragCoord - halfSize;
        float r = min(cornerRadius, min(halfSize.x, halfSize.y));

        float dist = sdRoundedBox(p, halfSize, r);
        float edgeMask = smoothstep(1.5, -1.0, dist);
        if (edgeMask <= 0.001) {
            return half4(0.0);
        }

        // Approximate surface normal near the curved glass bevel
        float eps = 2.0;
        float dx = sdRoundedBox(p + float2(eps, 0.0), halfSize, r) - sdRoundedBox(p - float2(eps, 0.0), halfSize, r);
        float dy = sdRoundedBox(p + float2(0.0, eps), halfSize, r) - sdRoundedBox(p - float2(0.0, eps), halfSize, r);
        float2 normal = normalize(float2(dx, dy) + float2(0.0001));

        // Bevel band: strongest refraction within ~18px of the glass perimeter
        float bevelWidth = clamp(min(size.x, size.y) * 0.22, 12.0, 26.0);
        float edgeDepth = clamp(1.0 - (-dist / bevelWidth), 0.0, 1.0);
        float bevelCurve = pow(edgeDepth, 2.2);

        float2 uv = fragCoord / size;

        // Chromatic dispersion: slightly different refraction offsets for R / G / B
        float refractStrength = (0.042 + highlighted * 0.016) * bevelCurve;
        float dispersion = 0.012 * bevelCurve;

        float3 refracted;
        refracted.r = sampleAmbientLight(uv - normal * (refractStrength + dispersion), isDark).r;
        refracted.g = sampleAmbientLight(uv - normal * refractStrength, isDark).g;
        refracted.b = sampleAmbientLight(uv - normal * (refractStrength - dispersion), isDark).b;

        // Top-half curved glass specular reflection
        float topSheen = smoothstep(0.62, 0.0, uv.y) * (isDark > 0.5 ? 0.20 : 0.42);
        float diagSweep = exp(-pow((uv.x * 0.65 + uv.y * 0.95 - 0.32) * 3.8, 2.0)) * (isDark > 0.5 ? 0.14 : 0.26);

        // Fresnel rim highlight (brighter top-left grazing light, softer bottom-right)
        float lightDot = clamp(dot(normal, normalize(float2(-0.72, -0.70))), 0.0, 1.0);
        float backBounce = clamp(dot(normal, normalize(float2(0.65, 0.75))), 0.0, 1.0);
        float rimLine = smoothstep(3.2, 0.0, abs(dist + 1.0));
        float specularRim = rimLine * (0.28 + 0.72 * pow(lightDot, 1.8) + 0.24 * backBounce);

        // Subtle prism tint on the outer rim
        float3 prismTint = float3(
            0.94 + 0.06 * lightDot,
            0.97 + 0.03 * backBounce,
            1.00
        );

        float3 color = refracted;
        color += float3(topSheen + diagSweep);
        if (highlighted > 0.5) {
            color = mix(color, isDark > 0.5 ? float3(0.46, 0.68, 1.00) : float3(1.00, 1.00, 1.00), isDark > 0.5 ? 0.16 : 0.24);
        }
        color += prismTint * specularRim * (isDark > 0.5 ? 0.52 : 0.72);

        float baseAlpha = isDark > 0.5
            ? (highlighted > 0.5 ? 0.64 : 0.52)
            : (highlighted > 0.5 ? 0.86 : 0.76);
        float alpha = clamp(baseAlpha + rimLine * 0.22, 0.0, 0.96) * edgeMask;

        return half4(half3(clamp(color, 0.0, 1.0)) * half(alpha), half(alpha));
    }
"""

@Composable
fun Modifier.liquidGlassSurface(
    enabled: Boolean,
    highlighted: Boolean = false,
    cornerRadius: Dp = 20.dp
): Modifier {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(cornerRadius)

    if (enabled && LiquidGlassSupport.isAgslSupported) {
        return this.then(agslGlassModifier(cornerRadius, palette.isDark, highlighted))
    }

    // Smooth fallback: clean frosted translucent surface (for Android < 13 or toggle OFF)
    val fillBrush = Brush.linearGradient(
        colors = if (highlighted) {
            listOf(palette.glassHighlightTop, palette.glassHighlightBottom)
        } else {
            listOf(palette.glassSurfaceTop, palette.glassSurfaceBottom)
        }
    )
    val borderBrush = Brush.linearGradient(
        colors = listOf(palette.glassBorderStart, palette.glassBorderEnd)
    )
    return this
        .clip(shape)
        .background(fillBrush)
        .border(BorderStroke(1.dp, borderBrush), shape)
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun agslGlassModifier(
    cornerRadius: Dp,
    isDark: Boolean,
    highlighted: Boolean
): Modifier {
    val shape = RoundedCornerShape(cornerRadius)
    val shader = remember { RuntimeShader(LIQUID_GLASS_AGSL) }
    return Modifier
        .clip(shape)
        .drawWithCache {
            val radiusPx = cornerRadius.toPx()
            shader.setFloatUniform("resolution", size.width, size.height)
            shader.setFloatUniform("cornerRadius", radiusPx)
            shader.setFloatUniform("isDark", if (isDark) 1f else 0f)
            shader.setFloatUniform("highlighted", if (highlighted) 1f else 0f)
            val brush = ShaderBrush(shader)
            onDrawBehind {
                drawRect(brush = brush)
            }
        }
}
