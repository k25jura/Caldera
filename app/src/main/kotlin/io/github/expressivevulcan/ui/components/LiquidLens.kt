package io.github.expressivevulcan.ui.components

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

// A rounded rectangle distance field follows the control as it stretches. Only the outer
// band refracts. The middle stays flat so scrolling under a large sheet is inexpensive.
private const val Lens = """
uniform shader backdrop;
uniform float2 extent;
uniform float radius;
uniform float band;

half4 main(float2 p) {
    float2 center = extent * 0.5;
    float2 v = p - center;
    float2 corner = abs(v) - (center - radius);
    float2 outside = max(corner, float2(0.0));
    float edge = radius - length(outside) - min(max(corner.x, corner.y), 0.0);
    float k = 1.0 - smoothstep(0.0, band, edge);
    float2 normal = sign(v) * outside / max(length(outside), 0.001);
    float2 samplePoint = p - normal * (band * 0.38 * k * k);
    half4 c = backdrop.eval(samplePoint);
    float shine = max(0.0, dot(normal, float2(-0.49, -0.87)));
    float light = k * k * (0.012 + 0.055 * shine * shine);
    return half4(mix(c.rgb, half3(c.a), half(light)), c.a);
}
"""

@Composable
internal fun Modifier.liquidLens(pill: Boolean): Modifier =
    if (Build.VERSION.SDK_INT >= 33) lens33(pill) else this

@RequiresApi(33)
@Composable
private fun Modifier.lens33(pill: Boolean): Modifier {
    val shader = remember { RuntimeShader(Lens) }
    return graphicsLayer {
        val half = size.minDimension / 2f
        if (half > 0f) {
            shader.setFloatUniform("extent", size.width, size.height)
            shader.setFloatUniform("radius", if (pill) half else minOf(half, 24.dp.toPx()))
            shader.setFloatUniform("band", minOf(half * .64f, 14.dp.toPx()))
            renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "backdrop").asComposeRenderEffect()
        }
    }
}
