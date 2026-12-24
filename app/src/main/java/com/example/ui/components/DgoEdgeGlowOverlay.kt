package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.XtreamAmber
import com.example.ui.theme.XtreamGoldBright
import com.example.ui.theme.XtreamGoldChampagne
import com.example.ui.theme.XtreamGoldDark
import com.example.ui.theme.XtreamGoldLight

/**
 * Luminous golden vertical edge lines with multi-layer soft inward aura and animated
 * traveling golden shimmer along both left and right edges without intercepting touch input.
 */
@Composable
fun XtreamGoldEdgeGlowOverlay(
    subtleMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "xtream_gold_edge_glow")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "gold_edge_pulse"
    )
    val shimmerPhase by infiniteTransition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "gold_edge_shimmer"
    )

    val intensity = if (subtleMode) 0.52f else 1.0f

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .testTag("xtream_gold_edge_glow")
    ) {
        val coreFilamentPx = 2.4.dp.toPx()
        val lineWidthPx = 5.8.dp.toPx()
        val innerBloomWidthPx = 16.dp.toPx()
        val auraWidthPx = (36f + 10f * pulse).dp.toPx()
        val height = size.height
        val width = size.width
        if (width <= 0f || height <= 0f) return@Canvas

        fun buildAnimatedGoldVerticalBrush(centerFraction: Float): Brush {
            val s0 = (centerFraction - 0.28f).coerceIn(0.01f, 0.95f)
            val s1 = (centerFraction - 0.12f).coerceIn(s0 + 0.01f, 0.965f)
            val s2 = centerFraction.coerceIn(s1 + 0.01f, 0.98f)
            val s3 = (centerFraction + 0.12f).coerceIn(s2 + 0.01f, 0.99f)
            val s4 = (centerFraction + 0.28f).coerceIn(s3 + 0.005f, 0.995f)
            return Brush.verticalGradient(
                0.00f to XtreamGoldDark.copy(alpha = 0.80f * pulse * intensity),
                s0 to XtreamAmber.copy(alpha = 0.94f * pulse * intensity),
                s1 to XtreamGoldLight.copy(alpha = 0.98f * intensity),
                s2 to Color(0xFFFFFCE0).copy(alpha = 1.00f * intensity),
                s3 to XtreamGoldBright.copy(alpha = 0.98f * intensity),
                s4 to XtreamAmber.copy(alpha = 0.94f * pulse * intensity),
                1.00f to XtreamGoldDark.copy(alpha = 0.80f * pulse * intensity),
                startY = 0f,
                endY = height
            )
        }

        val leftCoreBrush = buildAnimatedGoldVerticalBrush(shimmerPhase)
        val rightCoreBrush = buildAnimatedGoldVerticalBrush(1.0f - shimmerPhase)

        // Left: wide pulsing outer aura -> intense inner golden bloom -> thick golden bar -> bright champagne filament
        drawRect(
            brush = Brush.horizontalGradient(
                0.00f to XtreamAmber.copy(alpha = 0.46f * pulse * intensity),
                0.28f to XtreamGoldDark.copy(alpha = 0.26f * pulse * intensity),
                0.62f to XtreamGoldLight.copy(alpha = 0.11f * pulse * intensity),
                1.00f to Color.Transparent,
                startX = 0f,
                endX = auraWidthPx
            ),
            topLeft = Offset.Zero,
            size = Size(auraWidthPx, height)
        )
        drawRect(
            brush = Brush.horizontalGradient(
                0.00f to XtreamGoldBright.copy(alpha = 0.62f * pulse * intensity),
                0.45f to XtreamAmber.copy(alpha = 0.30f * pulse * intensity),
                1.00f to Color.Transparent,
                startX = 0f,
                endX = innerBloomWidthPx
            ),
            topLeft = Offset.Zero,
            size = Size(innerBloomWidthPx, height)
        )
        drawRect(
            brush = leftCoreBrush,
            topLeft = Offset.Zero,
            size = Size(lineWidthPx, height)
        )
        drawRect(
            brush = Brush.verticalGradient(
                0.0f to XtreamGoldChampagne.copy(alpha = 0.85f * pulse * intensity),
                0.5f to Color(0xFFFFFCE0).copy(alpha = 0.96f * intensity),
                1.0f to XtreamGoldChampagne.copy(alpha = 0.85f * pulse * intensity),
                startY = 0f,
                endY = height
            ),
            topLeft = Offset.Zero,
            size = Size(coreFilamentPx, height)
        )

        // Right: mirrored thick glowing golden vertical line
        val rightAuraStart = (width - auraWidthPx).coerceAtLeast(0f)
        drawRect(
            brush = Brush.horizontalGradient(
                0.00f to Color.Transparent,
                0.38f to XtreamGoldLight.copy(alpha = 0.11f * pulse * intensity),
                0.72f to XtreamGoldDark.copy(alpha = 0.26f * pulse * intensity),
                1.00f to XtreamAmber.copy(alpha = 0.46f * pulse * intensity),
                startX = rightAuraStart,
                endX = width
            ),
            topLeft = Offset(rightAuraStart, 0f),
            size = Size(width - rightAuraStart, height)
        )
        val rightInnerStart = (width - innerBloomWidthPx).coerceAtLeast(0f)
        drawRect(
            brush = Brush.horizontalGradient(
                0.00f to Color.Transparent,
                0.55f to XtreamAmber.copy(alpha = 0.30f * pulse * intensity),
                1.00f to XtreamGoldBright.copy(alpha = 0.62f * pulse * intensity),
                startX = rightInnerStart,
                endX = width
            ),
            topLeft = Offset(rightInnerStart, 0f),
            size = Size(width - rightInnerStart, height)
        )
        val rightLineStart = (width - lineWidthPx).coerceAtLeast(0f)
        drawRect(
            brush = rightCoreBrush,
            topLeft = Offset(rightLineStart, 0f),
            size = Size(lineWidthPx, height)
        )
        val rightFilamentStart = (width - coreFilamentPx).coerceAtLeast(0f)
        drawRect(
            brush = Brush.verticalGradient(
                0.0f to XtreamGoldChampagne.copy(alpha = 0.85f * pulse * intensity),
                0.5f to Color(0xFFFFFCE0).copy(alpha = 0.96f * intensity),
                1.0f to XtreamGoldChampagne.copy(alpha = 0.85f * pulse * intensity),
                startY = 0f,
                endY = height
            ),
            topLeft = Offset(rightFilamentStart, 0f),
            size = Size(coreFilamentPx, height)
        )
    }
}
