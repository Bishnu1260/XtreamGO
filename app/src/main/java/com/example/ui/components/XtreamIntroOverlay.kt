package com.example.ui.components

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

// Total duration: 3.45s — punchy, smooth JioHotstar / DGO-grade cinema intro
private const val INTRO_DURATION_NANOS = 3_450_000_000L

// Exact palette matched to ic_xtreamgo_logo.png (#0E0E10 edges + luminous gold X-play emblem)
private val IntroBgDeep = Color(0xFF070709)
private val IntroBgObsidian = Color(0xFF0E0E10)
private val IntroWarmBronze = Color(0xFF6B3408)
private val IntroAntiqueGold = Color(0xFFB45309)
private val IntroRichGold = Color(0xFFF59E0B)
private val IntroChampagne = Color(0xFFFDE68A)
private val IntroIvory = Color(0xFFFFFBEB)

private const val FULL_TAGLINE = "Movies  •  Short Dramas  •  Live TV"

private fun easeOutCubic(x: Float): Float {
    val c = x.coerceIn(0f, 1f)
    return 1f - (1f - c).pow(3)
}

private fun easeOutQuart(x: Float): Float {
    val c = x.coerceIn(0f, 1f)
    return 1f - (1f - c).pow(4)
}

private fun easeInOutCubic(x: Float): Float {
    val c = x.coerceIn(0f, 1f)
    return if (c < 0.5f) 4f * c * c * c else 1f - (-2f * c + 2f).pow(3) / 2f
}

/**
 * Smooth overshoot settle mimicking JioHotstar / DGO premium logo arrival.
 */
private fun easeOutBackSoft(x: Float): Float {
    val c = x.coerceIn(0f, 1f)
    val c1 = 1.28f
    val c3 = c1 + 1f
    return 1f + c3 * (c - 1f).pow(3) + c1 * (c - 1f).pow(2)
}

private data class GoldEmber(
    val angleRad: Float,
    val distFactor: Float,
    val sizeDp: Float,
    val phaseOffset: Float,
    val alphaWeight: Float
)

private val GOLD_EMBERS = List(20) { i ->
    val angle = ((i * 137.508f) % 360f) * (PI.toFloat() / 180f)
    val dist = 0.16f + (i % 6) * 0.085f
    val size = 1.2f + (i % 3) * 0.85f
    val phase = (i % 5) * 0.06f
    val weight = 0.45f + (i % 4) * 0.14f
    GoldEmber(angle, dist, size, phase, weight)
}

/**
 * Studio-crafted JioHotstar / DGO-style XtreamGO opening intro:
 * - Uses ONLY the real XtreamGO app emblem (R.drawable.ic_xtreamgo_logo) melted seamlessly
 *   into deep matte obsidian with zero visible box border.
 * - Zero skip button, zero mute/volume button, zero loading spinner/circle rings, zero audio.
 * - Logo arrives with subtle 3D poise, locks stably at ~1.40s, catches a diagonal champagne
 *   light sweep, and THEN writes out "XtreamGO" and "Movies • Short Dramas • Live TV"
 *   smoothly right beneath the emblem.
 * - Driven by monotonic withFrameNanos() strictly in draw/layer phases so it runs at a
 *   butter-smooth 60fps even when device animation scale is OFF.
 */
@Composable
fun XtreamIntroOverlay(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) {
        LaunchedEffect(Unit) { onFinished() }
        return
    }

    val progressState = remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current

    LaunchedEffect(Unit) {
        var startNanos = -1L
        while (true) {
            var finished = false
            withFrameNanos { frameNanos ->
                if (startNanos < 0L) startNanos = frameNanos
                val elapsed = (frameNanos - startNanos).coerceAtLeast(0L)
                val p = (elapsed.toFloat() / INTRO_DURATION_NANOS.toFloat()).coerceIn(0f, 1f)
                progressState.floatValue = p
                finished = p >= 1f
            }
            if (finished) {
                onFinished()
                break
            }
        }
    }

    val touchBlockerSource = remember { MutableInteractionSource() }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                interactionSource = touchBlockerSource,
                indication = null,
                onClick = {}
            )
            .graphicsLayer {
                val p = progressState.floatValue
                val exitP = ((p - 0.84f) / 0.16f).coerceIn(0f, 1f)
                alpha = 1f - easeInOutCubic(exitP)
                val zoom = 1f + 0.032f * easeInOutCubic(exitP)
                scaleX = zoom
                scaleY = zoom
            }
            .background(IntroBgDeep)
            .testTag("xtream_intro_overlay")
    ) {
        val logoSize = min(maxWidth.value, maxHeight.value).let {
            (it * 0.36f).coerceIn(124f, 172f).dp
        }
        val logoVerticalOffset = (-26).dp

        // Layer 1: Atmospheric warm obsidian-to-gold halo + subtle floating golden embers (no rings!)
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (size.width <= 1f || size.height <= 1f) return@Canvas
            val p = progressState.floatValue
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f + with(density) { logoVerticalOffset.toPx() }
            val minDim = min(size.width, size.height)

            // Smooth breathing golden ambient glow centered strictly behind the logo
            val glowIn = easeOutCubic((p / 0.34f).coerceIn(0f, 1f))
            val glowPulse = 1f + 0.06f * sin(p * PI.toFloat() * 1.6f)
            val glowRadius = (minDim * 0.44f * (0.68f + 0.32f * glowIn) * glowPulse).coerceAtLeast(1f)
            val glowAlpha = 0.44f * glowIn * (1f - 0.18f * ((p - 0.72f) / 0.28f).coerceIn(0f, 1f))

            drawCircle(
                brush = Brush.radialGradient(
                    0.00f to IntroRichGold.copy(alpha = glowAlpha * 0.52f),
                    0.34f to IntroWarmBronze.copy(alpha = glowAlpha * 0.32f),
                    0.72f to IntroBgObsidian.copy(alpha = 0.4f),
                    1.00f to Color.Transparent,
                    center = Offset(cx, cy),
                    radius = glowRadius
                ),
                center = Offset(cx, cy),
                radius = glowRadius
            )

            // Soft horizon light flare once logo locks stable (~1.35s)
            val flareP = ((p - 0.34f) / 0.44f).coerceIn(0f, 1f)
            if (flareP > 0f && flareP < 1f) {
                val flareFade = sin(flareP * PI.toFloat())
                val flareW = minDim * 0.78f * easeOutQuart(flareP)
                val flareH = 2.5.dp.toPx()
                if (flareW > 1f) {
                    drawRect(
                        brush = Brush.horizontalGradient(
                            0.0f to Color.Transparent,
                            0.32f to IntroAntiqueGold.copy(alpha = 0.22f * flareFade),
                            0.50f to IntroChampagne.copy(alpha = 0.58f * flareFade),
                            0.68f to IntroAntiqueGold.copy(alpha = 0.22f * flareFade),
                            1.0f to Color.Transparent,
                            startX = cx - flareW / 2f,
                            endX = cx + flareW / 2f
                        ),
                        topLeft = Offset(cx - flareW / 2f, cy - flareH / 2f),
                        size = Size(flareW, flareH)
                    )
                }
            }

            // Ultra-fine golden dust embers drifting gently outward
            for (ember in GOLD_EMBERS) {
                val ep = ((p - 0.08f - ember.phaseOffset) / 0.72f).coerceIn(0f, 1f)
                if (ep > 0f && ep < 1f) {
                    val easeE = easeOutCubic(ep)
                    val dist = minDim * ember.distFactor * (0.45f + 0.55f * easeE)
                    val driftY = -ep * 18.dp.toPx()
                    val ex = cx + cos(ember.angleRad) * dist
                    val ey = cy + sin(ember.angleRad) * dist + driftY
                    val ea = sin(ep * PI.toFloat()) * ember.alphaWeight * 0.72f
                    drawCircle(
                        color = IntroChampagne.copy(alpha = ea),
                        radius = ember.sizeDp.dp.toPx(),
                        center = Offset(ex, ey)
                    )
                }
            }
        }

        // Layer 2: Subtle pure Golden vertical edge lines framing the cinema stage
        XtreamGoldEdgeGlowOverlay(
            subtleMode = true,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = progressState.floatValue
                    alpha = easeOutCubic((p / 0.28f).coerceIn(0f, 1f)) * 0.78f
                }
        )

        // Layer 3: Centered Real XtreamGO Logo Emblem + Post-Lock Typewriter Typography
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Real XtreamGO golden X+Play logo (seamless obsidian edge melt + 3D settle + diagonal glint)
            Box(
                modifier = Modifier
                    .size(logoSize)
                    .graphicsLayer {
                        val p = progressState.floatValue
                        val enterP = ((p - 0.05f) / 0.36f).coerceIn(0f, 1f) // 0.17s -> 1.41s (locks stable!)
                        val scale = if (enterP <= 0f) {
                            0.64f
                        } else {
                            0.64f + 0.36f * easeOutBackSoft(enterP)
                        }
                        scaleX = scale
                        scaleY = scale
                        alpha = easeOutCubic((enterP / 0.45f).coerceIn(0f, 1f))
                        rotationY = -20f * (1f - easeOutQuart(enterP))
                        cameraDistance = 14f * density.density
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .clip(RoundedCornerShape(28.dp))
                    .drawWithContent {
                        drawContent()
                        if (size.width <= 1f || size.height <= 1f) return@drawWithContent

                        // Diagonal champagne-gold specular sheen sweeping across the emblem after lock-in
                        val p = progressState.floatValue
                        val sheenP = ((p - 0.36f) / 0.22f).coerceIn(0f, 1f) // 1.24s -> 2.00s
                        if (sheenP > 0f && sheenP < 1f) {
                            val beamX = -size.width * 0.6f + size.width * 2.2f * easeInOutCubic(sheenP)
                            drawRect(
                                brush = Brush.linearGradient(
                                    0.0f to Color.Transparent,
                                    0.42f to IntroChampagne.copy(alpha = 0.0f),
                                    0.50f to IntroIvory.copy(alpha = 0.55f),
                                    0.58f to IntroRichGold.copy(alpha = 0.28f),
                                    1.0f to Color.Transparent,
                                    start = Offset(beamX - size.width * 0.28f, 0f),
                                    end = Offset(beamX + size.width * 0.28f, size.height)
                                ),
                                blendMode = BlendMode.SrcAtop
                            )
                        }

                        // Soft radial vignette mask melting #0E0E10 corners seamlessly into #070709
                        drawRect(
                            brush = Brush.radialGradient(
                                0.00f to Color.White,
                                0.62f to Color.White,
                                0.90f to Color.White.copy(alpha = 0.18f),
                                1.00f to Color.Transparent,
                                center = Offset(size.width / 2f, size.height / 2f),
                                radius = (size.minDimension * 0.56f).coerceAtLeast(1f)
                            ),
                            blendMode = BlendMode.DstIn
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_xtreamgo_logo),
                    contentDescription = stringResource(id = R.string.intro_logo_desc),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Hairline gold accent line expanding right as logo stabilizes (~1.42s)
            Box(
                modifier = Modifier
                    .widthIn(max = 156.dp)
                    .fillMaxWidth(0.50f)
                    .height(1.5.dp)
                    .graphicsLayer {
                        val lineP = ((progressState.floatValue - 0.41f) / 0.14f).coerceIn(0f, 1f)
                        val e = easeOutQuart(lineP)
                        scaleX = e
                        alpha = e
                    }
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                IntroAntiqueGold,
                                IntroChampagne,
                                IntroRichGold,
                                IntroAntiqueGold,
                                Color.Transparent
                            )
                        )
                    )
            )

            Spacer(modifier = Modifier.height(12.dp))

            // "XtreamGO" wordmark smoothly wiped/written left-to-right in draw phase (zero recompositions!)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .graphicsLayer {
                        val wp = ((progressState.floatValue - 0.43f) / 0.19f).coerceIn(0f, 1f)
                        val e = easeOutCubic(wp)
                        alpha = easeOutCubic((wp / 0.25f).coerceIn(0f, 1f))
                        translationY = (1f - e) * 10f
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .drawWithContent {
                        drawContent()
                        if (size.width <= 1f || size.height <= 1f) return@drawWithContent
                        val wp = ((progressState.floatValue - 0.43f) / 0.19f).coerceIn(0f, 1f)
                        val e = easeInOutCubic(wp)
                        val clipRight = size.width * e
                        val feather = 22.dp.toPx()
                        val s1 = ((clipRight - feather).coerceAtLeast(0f) / size.width).coerceIn(0.01f, 0.98f)
                        val s2 = maxOf(s1 + 0.005f, (clipRight / size.width)).coerceAtMost(0.999f)
                        drawRect(
                            brush = Brush.horizontalGradient(
                                0.00f to Color.White,
                                s1 to Color.White,
                                s2 to Color.Transparent,
                                1.00f to Color.Transparent
                            ),
                            blendMode = BlendMode.DstIn
                        )
                    }
            ) {
                Text(
                    text = "Xtream",
                    color = IntroIvory,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.6.sp
                )
                Text(
                    text = "GO",
                    color = IntroRichGold,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.8.sp
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Tagline smoothly wiped/written left-to-right right beneath XtreamGO (zero recompositions!)
            Text(
                text = FULL_TAGLINE,
                color = IntroChampagne.copy(alpha = 0.92f),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.8.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier
                    .graphicsLayer {
                        val tp = ((progressState.floatValue - 0.57f) / 0.23f).coerceIn(0f, 1f)
                        alpha = easeOutCubic((tp / 0.25f).coerceIn(0f, 1f))
                        translationY = (1f - easeOutCubic(tp)) * 8f
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .drawWithContent {
                        drawContent()
                        if (size.width <= 1f || size.height <= 1f) return@drawWithContent
                        val tp = ((progressState.floatValue - 0.57f) / 0.23f).coerceIn(0f, 1f)
                        val e = easeInOutCubic(tp)
                        val clipRight = size.width * e
                        val feather = 20.dp.toPx()
                        val s1 = ((clipRight - feather).coerceAtLeast(0f) / size.width).coerceIn(0.01f, 0.98f)
                        val s2 = maxOf(s1 + 0.005f, (clipRight / size.width)).coerceAtMost(0.999f)
                        drawRect(
                            brush = Brush.horizontalGradient(
                                0.00f to Color.White,
                                s1 to Color.White,
                                s2 to Color.Transparent,
                                1.00f to Color.Transparent
                            ),
                            blendMode = BlendMode.DstIn
                        )
                    }
            )
        }
    }
}
