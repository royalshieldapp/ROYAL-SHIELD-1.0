package com.royalshield.app.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.res.stringResource

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.royalshield.app.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

enum class RoyalSecurityOrbState {
    LOCKED,
    SETUP,
    ACTIVE,
    LISTENING,
}

val ROYAL_SECURITY_ORB_FRAMES = intArrayOf(
    R.drawable.royal_security_orb_1,
    R.drawable.royal_security_orb_2,
    R.drawable.royal_security_orb_3,
    R.drawable.royal_security_orb_4,
    R.drawable.royal_security_orb_5,
    R.drawable.royal_security_orb_6,
    R.drawable.royal_security_orb_7,
    R.drawable.royal_security_orb_8,
    R.drawable.royal_security_orb_9,
    R.drawable.royal_security_orb_10,
)

data class OrbFrameBlend(
    val frameIndex: Int,
    val nextFrameIndex: Int,
    val blendFraction: Float,
)

fun resolveOrbFrameBlend(
    phase: Float,
    frameCount: Int = ROYAL_SECURITY_ORB_FRAMES.size,
): OrbFrameBlend {
    require(frameCount > 0) { "frameCount must be positive" }
    val normalized = phase.coerceIn(0f, 0.999_999f)
    val framePosition = normalized * frameCount
    val frameIndex = floor(framePosition).toInt().coerceIn(0, frameCount - 1)
    return OrbFrameBlend(
        frameIndex = frameIndex,
        nextFrameIndex = (frameIndex + 1) % frameCount,
        blendFraction = (framePosition - floor(framePosition)).coerceIn(0f, 1f),
    )
}

data class OrbPlasmaMotion(
    val frameIndex: Int,
    val scale: Float,
    val offsetYDp: Float,
    val haloAlpha: Float,
    val innerRingRotation: Float,
    val outerRingRotation: Float,
    val cycleDurationMs: Int,
)

fun resolveOrbPlasmaMotion(
    state: RoyalSecurityOrbState,
    phase: Float,
    reducedMotion: Boolean,
): OrbPlasmaMotion {
    val cycleDurationMs = when (state) {
        RoyalSecurityOrbState.LOCKED -> 4_800
        RoyalSecurityOrbState.SETUP -> 3_200
        RoyalSecurityOrbState.ACTIVE -> 3_600
        RoyalSecurityOrbState.LISTENING -> 1_700
    }
    if (reducedMotion) {
        return OrbPlasmaMotion(
            frameIndex = 0,
            scale = 1f,
            offsetYDp = 0f,
            haloAlpha = if (state == RoyalSecurityOrbState.LOCKED) 0.12f else 0.18f,
            innerRingRotation = 0f,
            outerRingRotation = 0f,
            cycleDurationMs = cycleDurationMs,
        )
    }

    val normalized = phase.coerceIn(0f, 0.999_999f)
    val organicPhase = (
        normalized + 0.025f * sin(4f * PI.toFloat() * normalized)
    ).coerceIn(0f, 0.999_999f)
    val energy = ((sin(2f * PI.toFloat() * normalized) + 1f) / 2f)
    val scale = when (state) {
        RoyalSecurityOrbState.LOCKED -> (0.985f + (0.034f * energy)).coerceAtMost(1.019f)
        RoyalSecurityOrbState.SETUP,
        RoyalSecurityOrbState.ACTIVE -> (0.97f + (0.089f * energy)).coerceAtMost(1.059f)
        RoyalSecurityOrbState.LISTENING -> (0.96f + (0.139f * energy)).coerceAtMost(1.099f)
    }
    val haloBase = when (state) {
        RoyalSecurityOrbState.LOCKED -> 0.12f
        RoyalSecurityOrbState.SETUP -> 0.22f
        RoyalSecurityOrbState.ACTIVE -> 0.18f
        RoyalSecurityOrbState.LISTENING -> 0.34f
    }

    return OrbPlasmaMotion(
        frameIndex = floor(organicPhase * ROYAL_SECURITY_ORB_FRAMES.size).toInt()
            .coerceIn(0, ROYAL_SECURITY_ORB_FRAMES.lastIndex),
        scale = scale,
        offsetYDp =
            (-2.6f * sin(2f * PI.toFloat() * normalized)) -
                (0.8f * sin((4f * PI.toFloat() * normalized) + 0.65f)),
        haloAlpha = haloBase + (energy * if (state == RoyalSecurityOrbState.LISTENING) 0.18f else 0.10f),
        innerRingRotation = normalized * 360f,
        outerRingRotation = normalized * -280f,
        cycleDurationMs = cycleDurationMs,
    )
}

fun resolveOrbFluidRadius(
    state: RoyalSecurityOrbState,
    angleRadians: Float,
    phase: Float,
): Float {
    val normalized = phase - floor(phase)
    val cycle = 2f * PI.toFloat() * normalized
    val deformation =
        (0.52f * sin((3f * angleRadians) + cycle)) +
            (0.30f * sin((5f * angleRadians) - (2f * cycle) + 0.8f)) +
            (0.18f * sin((8f * angleRadians) + (3f * cycle) + 1.4f))
    val amplitude = when (state) {
        RoyalSecurityOrbState.LOCKED -> 0.034f
        RoyalSecurityOrbState.SETUP -> 0.052f
        RoyalSecurityOrbState.ACTIVE -> 0.064f
        RoyalSecurityOrbState.LISTENING -> 0.096f
    }
    return (0.76f + (amplitude * deformation)).coerceIn(0.63f, 0.89f)
}

private fun DrawScope.fluidOrbPath(
    state: RoyalSecurityOrbState,
    phase: Float,
    radiusMultiplier: Float,
): Path {
    val radius = size.minDimension * 0.5f
    val points = List(96) { index ->
        val angle = (2f * PI.toFloat() * index) / 96f
        val fluidRadius = radius * resolveOrbFluidRadius(state, angle, phase) * radiusMultiplier
        androidx.compose.ui.geometry.Offset(
            x = center.x + (cos(angle) * fluidRadius),
            y = center.y + (sin(angle) * fluidRadius),
        )
    }
    fun midpoint(a: androidx.compose.ui.geometry.Offset, b: androidx.compose.ui.geometry.Offset) =
        androidx.compose.ui.geometry.Offset((a.x + b.x) / 2f, (a.y + b.y) / 2f)

    return Path().apply {
        val first = midpoint(points.last(), points.first())
        moveTo(first.x, first.y)
        points.forEachIndexed { index, point ->
            val next = points[(index + 1) % points.size]
            val mid = midpoint(point, next)
            quadraticTo(point.x, point.y, mid.x, mid.y)
        }
        close()
    }
}

@Composable
fun ProceduralSecurityOrbCanvas(
    state: RoyalSecurityOrbState,
    phase: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val radius = size.minDimension * 0.5f
        val energy = (sin(2f * PI.toFloat() * phase) + 1f) / 2f
        val outerPath = fluidOrbPath(state, phase, radiusMultiplier = 1f)
        val innerPath = fluidOrbPath(state, phase + 0.19f, radiusMultiplier = 0.76f)
        val stateEnergy = when (state) {
            RoyalSecurityOrbState.LOCKED -> 0.84f
            RoyalSecurityOrbState.SETUP -> 0.90f
            RoyalSecurityOrbState.ACTIVE -> 0.95f
            RoyalSecurityOrbState.LISTENING -> 1f
        }

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.22f * stateEnergy),
                    Color(0xFFFFD54F).copy(alpha = (0.34f + energy * 0.12f) * stateEnergy),
                    Color(0xFFFF8F00).copy(alpha = 0.18f * stateEnergy),
                    Color.Transparent,
                ),
                center = center,
                radius = radius * 0.93f,
            ),
            radius = radius * 0.93f,
        )
        drawPath(
            path = outerPath,
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFFFF7D6).copy(alpha = 0.42f * stateEnergy),
                    Color(0xFFFFD54F).copy(alpha = 0.32f * stateEnergy),
                    Color(0xFFB86500).copy(alpha = 0.30f * stateEnergy),
                    Color(0xFF130B00).copy(alpha = 0.68f * stateEnergy),
                ),
                center = center,
                radius = radius * 0.82f,
            ),
        )
        drawPath(
            path = outerPath,
            color = Color(0xFFFFB300).copy(alpha = (0.22f + energy * 0.16f) * stateEnergy),
            style = Stroke(width = 5.5.dp.toPx(), cap = StrokeCap.Round),
        )
        drawPath(
            path = outerPath,
            color = Color(0xFFFFE082).copy(alpha = (0.72f + energy * 0.20f) * stateEnergy),
            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round),
        )
        drawPath(
            path = innerPath,
            color = Color.White.copy(alpha = (0.12f + energy * 0.11f) * stateEnergy),
            style = Stroke(width = 0.8.dp.toPx(), cap = StrokeCap.Round),
        )

        val goldenAngle = 2.3999632f
        repeat(88) { index ->
            val distribution = sqrt((index + 0.5f) / 88f)
            val angle = (index * goldenAngle) + (phase * 2f * PI.toFloat() * (if (index % 2 == 0) 1f else -0.7f))
            val wobble = 1f + (0.06f * sin((phase * 2f * PI.toFloat()) + (index * 0.83f)))
            val particleRadius = radius * 0.61f * distribution * wobble
            val particleCenter = androidx.compose.ui.geometry.Offset(
                x = center.x + cos(angle) * particleRadius,
                y = center.y + sin(angle) * particleRadius,
            )
            val shimmer = (sin((phase * 4f * PI.toFloat()) + index) + 1f) / 2f
            drawCircle(
                color = if (index % 7 == 0) Color.White else Color(0xFFFFD54F),
                radius = (0.65f + (index % 4) * 0.28f).dp.toPx(),
                center = particleCenter,
                alpha = (0.30f + shimmer * 0.62f) * stateEnergy,
            )
        }

        repeat(14) { index ->
            val angle = (index * goldenAngle) - (phase * 2f * PI.toFloat())
            val innerRadius = radius * (0.20f + (index % 3) * 0.055f)
            val outerRadius = radius * (0.47f + (index % 4) * 0.045f)
            drawLine(
                color = Color(0xFFFFD54F).copy(alpha = (0.10f + energy * 0.12f) * stateEnergy),
                start = androidx.compose.ui.geometry.Offset(
                    center.x + cos(angle + 0.18f) * innerRadius,
                    center.y + sin(angle + 0.18f) * innerRadius,
                ),
                end = androidx.compose.ui.geometry.Offset(
                    center.x + cos(angle) * outerRadius,
                    center.y + sin(angle) * outerRadius,
                ),
                strokeWidth = 0.75.dp.toPx(),
            )
        }
    }
}

data class RoyalSecurityOrbIdleMotion(
    val scale: Float,
    val offsetYDp: Float,
)

data class RegistrationOrbMotionProfile(
    val minFloatOffsetYDp: Float,
    val maxFloatOffsetYDp: Float,
    val minBreathScale: Float,
    val maxBreathScale: Float,
    val minHaloAlpha: Float,
    val maxHaloAlpha: Float,
    val floatAndBreathDurationMs: Long,
    val haloDurationMs: Long,
    val sweepDurationMs: Long,
    val ringDurationMs: Long,
    val pressScale: Float,
    val pressDurationMs: Long,
    val releaseDurationMs: Long,
)

fun registrationOrbMotionProfile() = RegistrationOrbMotionProfile(
    minFloatOffsetYDp = -3f,
    maxFloatOffsetYDp = 3f,
    minBreathScale = 0.985f,
    maxBreathScale = 1.015f,
    minHaloAlpha = 0.14f,
    maxHaloAlpha = 0.24f,
    floatAndBreathDurationMs = 3_200L,
    haloDurationMs = 2_800L,
    sweepDurationMs = 12_000L,
    ringDurationMs = 18_000L,
    pressScale = 0.97f,
    pressDurationMs = 90L,
    releaseDurationMs = 220L,
)

data class RegistrationOrbResolvedMotion(
    val offsetYDp: Float,
    val scale: Float,
    val haloAlpha: Float,
    val continuousMotionEnabled: Boolean,
)

fun resolveRegistrationOrbMotion(
    reducedMotion: Boolean,
    profile: RegistrationOrbMotionProfile = registrationOrbMotionProfile(),
) = RegistrationOrbResolvedMotion(
    offsetYDp = 0f,
    scale = 1f,
    haloAlpha = profile.minHaloAlpha,
    continuousMotionEnabled = !reducedMotion,
)

fun royalSecurityOrbIdleMotion(phase: Float): RoyalSecurityOrbIdleMotion {
    val pulse = sin(PI * phase.coerceIn(0f, 1f)).toFloat()
    return RoyalSecurityOrbIdleMotion(
        scale = 1f + (0.02f * pulse),
        offsetYDp = -3f * pulse,
    )
}

private const val LIQUID_GOLD_ORB_AGSL = """
uniform float2 uResolution;
uniform float uTime;
uniform float uEnergy;

float hash21(float2 p) {
    p = fract(p * float2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float vnoise(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + float2(1.0, 0.0));
    float c = hash21(i + float2(0.0, 1.0));
    float d = hash21(i + float2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float fbm(float2 p) {
    float v = 0.0;
    float amp = 0.52;
    for (int i = 0; i < 4; i++) {
        v += amp * vnoise(p);
        p = p * 2.04 + float2(1.7, -1.2);
        amp *= 0.5;
    }
    return v;
}

half4 main(float2 fragCoord) {
    float minRes = min(uResolution.x, uResolution.y);
    float2 uv = (fragCoord - 0.5 * uResolution) / max(minRes, 1.0) * 2.18;
    float r = length(uv);
    float ang = atan(uv.y, uv.x);

    float t = uTime * (0.55 + 0.55 * uEnergy);

    // React Bits style fluid silk distortion around a hollow obsidian core
    float n1 = fbm(float2(cos(ang) * 1.6 + t * 0.42, sin(ang) * 1.6 - t * 0.36));
    float n2 = fbm(uv * 2.15 + float2(-t * 0.52, t * 0.40) + n1 * 1.25);
    float innerRadius = 0.68 + (n1 - 0.5) * (0.07 + 0.05 * uEnergy) + (n2 - 0.5) * 0.035;
    float edgeDist = r - innerRadius;

    // Rotating luminous gold aurora arcs (primary + counter-rotating secondary)
    float arc1 = pow(0.5 + 0.5 * cos(ang - t * 1.05 + n1 * 2.2), 2.4);
    float arc2 = pow(0.5 + 0.5 * cos(ang + t * 0.78 + 2.4 + n2 * 1.8), 3.0);
    float arc3 = pow(0.5 + 0.5 * cos(ang * 2.0 - t * 0.65), 4.0);

    // Crisp luminous ring + soft outer bloom + deep hollow center
    float coreMask = smoothstep(0.06, -0.02, edgeDist);
    float innerVoid = smoothstep(-0.01, -0.24, edgeDist);
    float brightRim = exp(-abs(edgeDist) * (15.0 - 2.5 * uEnergy));
    float midRibbon = exp(-abs(edgeDist - 0.045 * sin(ang * 2.0 + t * 1.1)) * 7.2);
    float outerBloom = exp(-max(edgeDist, 0.0) * 4.4) * smoothstep(1.06, 0.70, r);

    // Luxury React Bits Gold palette
    float3 deepObsidian = float3(0.02, 0.015, 0.008);
    float3 antiqueGold  = float3(0.62, 0.36, 0.04);
    float3 royalGold    = float3(1.00, 0.79, 0.18);
    float3 champagne    = float3(1.00, 0.92, 0.62);
    float3 whiteHot     = float3(1.00, 0.99, 0.92);

    // Deep glossy dark interior with only delicate inner caustic reflection
    float caustic = pow(clamp(n2, 0.0, 1.0), 3.2) * (1.0 - innerVoid) * coreMask;
    float3 col = deepObsidian * coreMask * 0.78;
    col += mix(antiqueGold, royalGold, n1) * caustic * 0.95;

    // Sweeping molten gold aurora ribbons
    float3 rimColor = mix(antiqueGold, royalGold, clamp(0.35 + arc1 * 0.65, 0.0, 1.0));
    rimColor = mix(rimColor, champagne, clamp(arc2 * 0.75 + arc3 * 0.35, 0.0, 1.0));
    col += rimColor * midRibbon * (0.58 + 0.95 * arc1 + 0.55 * arc2) * (0.85 + 0.40 * uEnergy);
    col += mix(royalGold, whiteHot, arc1 * 0.8 + arc2 * 0.2) * brightRim * (0.80 + 0.75 * arc1 + 0.35 * uEnergy);
    col += mix(antiqueGold, royalGold, 0.55) * outerBloom * (0.32 + 0.28 * uEnergy + 0.25 * arc1);

    float alpha = clamp(coreMask * 0.72 + midRibbon * 0.92 + brightRim + outerBloom * 0.52, 0.0, 1.0);
    // Feather cleanly to zero at canvas edges so there is never a hard box
    alpha *= smoothstep(1.06, 0.91, r);

    return half4(col * alpha, alpha);
}
"""

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun LiquidGoldOrbShader(
    state: RoyalSecurityOrbState,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    val shader = remember { RuntimeShader(LIQUID_GOLD_ORB_AGSL) }
    val brush = remember(shader) { ShaderBrush(shader) }
    val targetEnergy = when (state) {
        RoyalSecurityOrbState.LOCKED -> 0.18f
        RoyalSecurityOrbState.SETUP -> 0.52f
        RoyalSecurityOrbState.ACTIVE -> 0.68f
        RoyalSecurityOrbState.LISTENING -> 1.0f
    }
    val energy by animateFloatAsState(
        targetValue = targetEnergy,
        animationSpec = tween(420, easing = FastOutSlowInEasing),
        label = "liquid-gold-orb-energy",
    )
    val timeSeconds by produceState(initialValue = 0f, reducedMotion) {
        if (reducedMotion) {
            value = 0f
            return@produceState
        }
        val startNanos = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                value = (now - startNanos) / 1_000_000_000f
            }
        }
    }

    Canvas(modifier = modifier) {
        shader.setFloatUniform("uResolution", size.width, size.height)
        shader.setFloatUniform("uTime", timeSeconds)
        shader.setFloatUniform("uEnergy", energy)
        drawRect(brush = brush)
    }
}

@Composable
fun RoyalSecurityOrb(
    state: RoyalSecurityOrbState,
    modifier: Modifier = Modifier,
    reducedMotion: Boolean = false,
    onClick: () -> Unit = {},
) {
    val interactionSource = remember { MutableInteractionSource() }
    val plasmaTransition = rememberInfiniteTransition(label = "security-orb-plasma")
    val cycleDuration = resolveOrbPlasmaMotion(state, 0f, reducedMotion).cycleDurationMs
    val plasmaPhase by plasmaTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(cycleDuration, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "security-orb-plasma-phase",
    )
    val plasma = resolveOrbPlasmaMotion(state, plasmaPhase, reducedMotion)
    val targetScale = when (state) {
        RoyalSecurityOrbState.LOCKED -> 0.78f
        RoyalSecurityOrbState.SETUP -> 1f
        RoyalSecurityOrbState.ACTIVE -> 1f
        RoyalSecurityOrbState.LISTENING -> 1f
    }
    val scale = animateFloatAsState(
        targetValue = targetScale,
        animationSpec = tween(450, easing = FastOutSlowInEasing),
        label = "security-orb-scale",
    )
    val description = when (state) {
        RoyalSecurityOrbState.LOCKED -> "Agente de seguridad bloqueado"
        RoyalSecurityOrbState.SETUP -> stringResource(R.string.agent_orb_setup)
        RoyalSecurityOrbState.ACTIVE -> stringResource(R.string.agent_orb_active)
        RoyalSecurityOrbState.LISTENING -> stringResource(R.string.agent_orb_listening)
    }

    Box(
        modifier = modifier
            .alpha(if (state == RoyalSecurityOrbState.LOCKED) 0.72f else 1f)
            .semantics { contentDescription = description }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        val orbCoreModifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = plasma.offsetYDp * density
                scaleX = scale.value * plasma.scale
                scaleY = scale.value * plasma.scale
            }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            LiquidGoldOrbShader(
                state = state,
                reducedMotion = reducedMotion,
                modifier = orbCoreModifier,
            )
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(
                            Color(0xFFFFD54F).copy(alpha = plasma.haloAlpha),
                            Color(0xFFFF8F00).copy(alpha = plasma.haloAlpha * 0.42f),
                            Color.Transparent,
                        ),
                    ),
                    radius = size.minDimension * 0.49f,
                )
            }
            ProceduralSecurityOrbCanvas(
                state = state,
                phase = if (reducedMotion) 0f else plasmaPhase,
                modifier = orbCoreModifier.fillMaxSize(0.86f),
            )
        }
    }
}
