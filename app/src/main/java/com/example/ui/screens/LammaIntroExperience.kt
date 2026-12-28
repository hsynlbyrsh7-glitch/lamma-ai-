package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.LammaCyanPulse
import com.example.ui.theme.LammaDeepObsidian
import com.example.ui.theme.LammaElectricViolet
import com.example.ui.theme.LammaMagentaGlow
import com.example.ui.theme.LammaNeonPurple
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaVoidBlack
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Total duration of the cinematic intro experience (strictly within 3–5 seconds). */
const val LAMMA_INTRO_DURATION_MS: Int = 4_200

private data class IntroParticle(
    val baseAngleRad: Float,
    val baseRadiusFrac: Float,
    val speedRadPerCycle: Float,
    val driftAmplitude: Float,
    val sizeDp: Float,
    val phase: Float,
    val colorIndex: Int,
)

/**
 * Pure GPU-accelerated cinematic intro screen for LAMMA AI.
 * Features:
 * - Deep void-black atmosphere with pulsing neon-purple nebula glow
 * - Live Canvas orbital light particles, energy shockwave, and counter-rotating neon arcs
 * - Official purple brain emblem (`R.drawable.lamma_brain_emblem`) centered with spring reveal
 * - Cinematic wide-tracked `LAMMA AI` title reveal + shimmer accent line
 * - Tagline `"ذكاء يتجاوز الحدود"`
 * - Accessible 48.dp+ «تخطي المقدمة» button
 *
 * Strictly non-blocking visual overlay: never delays or modifies Google Sign-In, Firebase,
 * Audio/TTS, Cloudflare Worker, TikTok/YouTube, or LAMMA Marketplace.
 */
@Composable
fun LammaIntroExperience(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var hasExited by remember { mutableStateOf(false) }
    val timeline = remember { Animatable(0f) }

    val finishOnce: () -> Unit = {
        if (!hasExited) {
            hasExited = true
            onFinished()
        }
    }

    LaunchedEffect(Unit) {
        timeline.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = LAMMA_INTRO_DURATION_MS,
                easing = LinearEasing,
            ),
        )
        finishOnce()
    }

    val particles = remember {
        val rng = Random(2026_0519)
        List(46) { idx ->
            IntroParticle(
                baseAngleRad = rng.nextFloat() * (2f * PI.toFloat()),
                baseRadiusFrac = 0.16f + rng.nextFloat() * 0.42f,
                speedRadPerCycle = (if (idx % 2 == 0) 1f else -1f) * (0.28f + rng.nextFloat() * 0.85f),
                driftAmplitude = 0.025f + rng.nextFloat() * 0.06f,
                sizeDp = 1.6f + rng.nextFloat() * 3.8f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
                colorIndex = idx % 4,
            )
        }
    }

    // Continuous smooth orbital glow pulse layered on top of the 4.2s timeline
    val infinite = rememberInfiniteTransition(label = "lamma_intro_pulse")
    val ambientPulse by infinite.animateFloat(
        initialValue = 0.78f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "ambient_pulse",
    )

    val t = timeline.value // 0f -> 1f over 4200ms

    // Keyframe progress curves
    val emblemReveal = segmentProgress(t, start = 0.05f, end = 0.36f, ease = ::easeOutBack)
    val emblemAlpha = segmentProgress(t, start = 0.03f, end = 0.26f, ease = ::easeOutCubic)
    val shockwave = segmentProgress(t, start = 0.06f, end = 0.48f, ease = ::easeOutCubic)
    val titleReveal = segmentProgress(t, start = 0.28f, end = 0.56f, ease = ::easeOutCubic)
    val dividerReveal = segmentProgress(t, start = 0.44f, end = 0.66f, ease = ::easeOutCubic)
    val taglineReveal = segmentProgress(t, start = 0.48f, end = 0.72f, ease = ::easeOutCubic)
    val shimmerPhase = segmentProgress(t, start = 0.52f, end = 0.90f, ease = ::easeInOutQuad)

    val paletteColors = remember {
        listOf(
            LammaNeonPurple,
            LammaMagentaGlow,
            LammaSoftLavender,
            LammaCyanPulse,
        )
    }

    val skipLabel = stringResource(R.string.intro_skip)
    val brandTitle = stringResource(R.string.intro_brand_title)
    val taglineText = stringResource(R.string.intro_tagline)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    0.0f to LammaDeepObsidian.copy(alpha = 0.98f),
                    0.55f to LammaVoidBlack,
                    1.0f to Color.Black,
                )
            )
            .testTag("lamma_intro_root"),
    ) {
        // 1. Live GPU Canvas: animated neon nebula halo, shockwave ring, orbital arcs & 46 light particles
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width * 0.5f, size.height * 0.44f)
            val minDim = minOf(size.width, size.height)
            val maxDim = maxOf(size.width, size.height)

            // Breathing central neon purple volumetric aura
            val auraRadius = minDim * (0.48f + 0.14f * ambientPulse) * (0.4f + 0.6f * emblemAlpha)
            drawCircle(
                brush = Brush.radialGradient(
                    0.0f to LammaMagentaGlow.copy(alpha = 0.26f * emblemAlpha * ambientPulse),
                    0.35f to LammaElectricViolet.copy(alpha = 0.16f * emblemAlpha),
                    0.70f to LammaNeonPurple.copy(alpha = 0.05f * emblemAlpha),
                    1.0f to Color.Transparent,
                    center = center,
                    radius = auraRadius.coerceAtLeast(1f),
                ),
                radius = auraRadius.coerceAtLeast(1f),
                center = center,
            )

            // Expanding ignition shockwave ring
            if (shockwave in 0.01f..0.99f) {
                val waveRadius = minDim * (0.14f + 0.62f * shockwave)
                val waveAlpha = (1f - shockwave) * 0.65f
                drawCircle(
                    color = LammaMagentaGlow.copy(alpha = waveAlpha),
                    radius = waveRadius,
                    center = center,
                    style = Stroke(width = (3.5.dp.toPx() * (1f - 0.65f * shockwave)).coerceAtLeast(1f)),
                )
                drawCircle(
                    color = LammaCyanPulse.copy(alpha = waveAlpha * 0.45f),
                    radius = waveRadius * 0.86f,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
            }

            // Counter-rotating orbital neon arcs around the brain emblem
            val innerArcRadius = minDim * 0.245f * (0.75f + 0.25f * emblemAlpha)
            val outerArcRadius = minDim * 0.315f * (0.78f + 0.22f * emblemAlpha)

            rotate(degrees = t * 210f, pivot = center) {
                val topLeft = Offset(center.x - innerArcRadius, center.y - innerArcRadius)
                val arcSize = Size(innerArcRadius * 2f, innerArcRadius * 2f)
                drawArc(
                    color = LammaMagentaGlow.copy(alpha = 0.68f * emblemAlpha),
                    startAngle = 0f,
                    sweepAngle = 115f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round),
                )
                drawArc(
                    color = LammaCyanPulse.copy(alpha = 0.48f * emblemAlpha),
                    startAngle = 185f,
                    sweepAngle = 90f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round),
                )
            }

            rotate(degrees = -t * 155f, pivot = center) {
                val topLeft = Offset(center.x - outerArcRadius, center.y - outerArcRadius)
                val arcSize = Size(outerArcRadius * 2f, outerArcRadius * 2f)
                drawArc(
                    color = LammaElectricViolet.copy(alpha = 0.44f * emblemAlpha),
                    startAngle = 35f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round),
                )
                drawArc(
                    color = LammaSoftLavender.copy(alpha = 0.35f * emblemAlpha),
                    startAngle = 225f,
                    sweepAngle = 70f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round),
                )
            }

            // Soft diagonal cinematic light sweep passing behind the logo
            val sweepX = size.width * (-0.3f + 1.6f * shimmerPhase)
            if (shimmerPhase in 0.02f..0.98f) {
                drawLine(
                    brush = Brush.linearGradient(
                        listOf(
                            Color.Transparent,
                            LammaSoftLavender.copy(alpha = 0.08f * sin(shimmerPhase * PI.toFloat())),
                            Color.Transparent,
                        ),
                        start = Offset(sweepX - 80f, 0f),
                        end = Offset(sweepX + 80f, maxDim),
                    ),
                    start = Offset(sweepX - 180f, 0f),
                    end = Offset(sweepX + 180f, size.height),
                    strokeWidth = minDim * 0.22f,
                )
            }

            // Real orbiting glowing particles around the purple brain logo
            val fadeInParticles = segmentProgress(t, start = 0.0f, end = 0.20f, ease = ::easeOutCubic)
            particles.forEach { p ->
                val angle = p.baseAngleRad + (t * 2f * PI.toFloat() * p.speedRadPerCycle)
                // Early inward pull for cinematic convergence, then gentle breathing orbit
                val converge = 1.28f - (0.28f * segmentProgress(t, 0f, 0.35f, ::easeOutCubic))
                val radiusWave = sin((t * 4f * PI.toFloat()) + p.phase) * p.driftAmplitude
                val radius = minDim * (p.baseRadiusFrac * converge + radiusWave)
                val px = center.x + cos(angle) * radius
                val py = center.y + sin(angle) * radius * 0.96f

                val twinkle = 0.45f + 0.55f * ((sin((t * 6f * PI.toFloat()) + p.phase) + 1f) * 0.5f)
                val dotAlpha = (fadeInParticles * twinkle * 0.92f).coerceIn(0f, 1f)
                val dotColor = paletteColors[p.colorIndex]
                val coreRadius = p.sizeDp.dp.toPx()

                // Soft outer neon halo per particle
                drawCircle(
                    color = dotColor.copy(alpha = dotAlpha * 0.28f),
                    radius = coreRadius * 3.1f,
                    center = Offset(px, py),
                )
                // Bright glowing core
                drawCircle(
                    color = Color.White.copy(alpha = dotAlpha * 0.85f),
                    radius = coreRadius * 0.72f,
                    center = Offset(px, py),
                )
                drawCircle(
                    color = dotColor.copy(alpha = dotAlpha),
                    radius = coreRadius,
                    center = Offset(px, py),
                )
            }
        }

        // 2. Centered Purple Brain Logo + Cinematic Title + Tagline
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Spacer(modifier = Modifier.height(16.dp))

            // Central Glowing Purple Brain Emblem
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(168.dp)
                    .graphicsLayer {
                        scaleX = (0.58f + 0.42f * emblemReveal) * (0.985f + 0.03f * ambientPulse)
                        scaleY = (0.58f + 0.42f * emblemReveal) * (0.985f + 0.03f * ambientPulse)
                        alpha = emblemAlpha
                    },
            ) {
                // Soft blurred neon back-glow circle
                Box(
                    modifier = Modifier
                        .size(164.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    LammaMagentaGlow.copy(alpha = 0.55f * ambientPulse),
                                    LammaElectricViolet.copy(alpha = 0.30f),
                                    Color.Transparent,
                                )
                            )
                        )
                )
                // Emblem frame with rotating neon sweep border
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(142.dp)
                        .clip(CircleShape)
                        .background(LammaVoidBlack)
                        .border(
                            width = 2.dp,
                            brush = Brush.sweepGradient(
                                listOf(
                                    LammaMagentaGlow,
                                    LammaCyanPulse.copy(alpha = 0.8f),
                                    LammaElectricViolet,
                                    LammaNeonPurple,
                                    LammaMagentaGlow,
                                )
                            ),
                            shape = CircleShape,
                        ),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.lamma_brain_emblem),
                        contentDescription = stringResource(id = R.string.cd_lamma_brain),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(6.dp)
                            .clip(CircleShape)
                            .alpha(0.96f),
                    )
                    // Subtle radial vignette so the emblem melts cleanly into the neon orb
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.radialGradient(
                                    0.0f to Color.Transparent,
                                    0.64f to Color.Transparent,
                                    1.0f to LammaVoidBlack.copy(alpha = 0.82f),
                                )
                            )
                    )
                }
            }

            Spacer(modifier = Modifier.height(34.dp))

            // Cinematic LAMMA AI Wordmark with animated letter-spacing contraction
            val animatedSpacing = (13.5f - (8.5f * titleReveal)).sp
            Text(
                text = brandTitle,
                textAlign = TextAlign.Center,
                style = TextStyle(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White,
                            LammaSoftLavender,
                            LammaMagentaGlow,
                            Color.White,
                        )
                    ),
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = animatedSpacing,
                ),
                modifier = Modifier
                    .graphicsLayer {
                        alpha = titleReveal
                        translationY = (1f - titleReveal) * 28.dp.toPx()
                        scaleX = 0.94f + 0.06f * titleReveal
                        scaleY = 0.94f + 0.06f * titleReveal
                    }
                    .testTag("lamma_intro_title"),
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Expanding neon purple divider bar
            Box(
                modifier = Modifier
                    .width((180.dp * dividerReveal).coerceAtLeast(1.dp))
                    .height(2.5.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .alpha(dividerReveal)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color.Transparent,
                                LammaCyanPulse.copy(alpha = 0.85f),
                                LammaMagentaGlow,
                                LammaNeonPurple,
                                Color.Transparent,
                            )
                        )
                    )
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Exact requested Arabic tagline: "ذكاء يتجاوز الحدود"
            Text(
                text = taglineText,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleMedium.copy(
                    color = LammaSoftLavender,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.6.sp,
                ),
                modifier = Modifier
                    .graphicsLayer {
                        alpha = taglineReveal
                        translationY = (1f - taglineReveal) * 20.dp.toPx()
                    }
                    .testTag("lamma_intro_tagline"),
            )
        }

        // 3. Accessible Skip Button («تخطي المقدمة») with >= 48.dp touch target
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Surface(
                onClick = finishOnce,
                shape = RoundedCornerShape(999.dp),
                color = LammaDeepObsidian.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, LammaNeonPurple.copy(alpha = 0.55f)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .height(48.dp)
                    .semantics { contentDescription = skipLabel }
                    .testTag("intro_skip_button"),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 18.dp),
                ) {
                    androidx.compose.foundation.layout.Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = skipLabel,
                            color = LammaSoftLavender,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = LammaMagentaGlow,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            // Sleek live neon timeline progress bar along bottom safe edge
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(0.56f)
                    .padding(bottom = 14.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(LammaDeepObsidian.copy(alpha = 0.85f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(t.coerceIn(0f, 1f))
                        .height(3.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(LammaElectricViolet, LammaMagentaGlow, LammaCyanPulse)
                            )
                        )
                )
            }
        }
    }
}

internal fun segmentProgress(
    timeline: Float,
    start: Float,
    end: Float,
    ease: (Float) -> Float,
): Float {
    if (end <= start) return 1f
    val raw = ((timeline - start) / (end - start)).coerceIn(0f, 1f)
    return ease(raw)
}

internal fun easeOutCubic(x: Float): Float {
    val inv = 1f - x.coerceIn(0f, 1f)
    return 1f - (inv * inv * inv)
}

internal fun easeInOutQuad(x: Float): Float {
    val v = x.coerceIn(0f, 1f)
    return if (v < 0.5f) 2f * v * v else 1f - ((-2f * v + 2f) * (-2f * v + 2f)) / 2f
}

internal fun easeOutBack(x: Float): Float {
    val v = x.coerceIn(0f, 1f)
    val c1 = 1.70158f
    val c3 = c1 + 1f
    val p = v - 1f
    return 1f + c3 * p * p * p + c1 * p * p
}
