package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.XtreamAmber
import com.example.ui.theme.XtreamGoldBright
import com.example.ui.theme.XtreamGoldChampagne
import com.example.ui.theme.XtreamGoldDark
import com.example.ui.theme.XtreamGoldLight

private val EdgeHighlightColor = Color(0xFFFFFCE0)

/**
 * Pure luminous golden vertical edge lines rendered using cached gradients and GPU-only
 * `graphicsLayer` animations (ZERO per-frame Brush/Color allocations, ZERO Compose recompositions,
 * silky 60–120 FPS smoothness across every screen).
 */
@Composable
fun XtreamGoldEdgeGlowOverlay(
    subtleMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "xtream_gold_edge_glow")
    // Keep as State<Float> so only GPU render-node properties invalidate each frame.
    val pulseState = infiniteTransition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "gold_edge_pulse"
    )
    val shimmerState = infiniteTransition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "gold_edge_shimmer"
    )

    val intensity = if (subtleMode) 0.52f else 1.0f

    val leftAuraBrush = remember(intensity) {
        Brush.horizontalGradient(
            0.00f to XtreamAmber.copy(alpha = 0.42f * intensity),
            0.28f to XtreamGoldDark.copy(alpha = 0.22f * intensity),
            0.62f to XtreamGoldLight.copy(alpha = 0.09f * intensity),
            1.00f to Color.Transparent
        )
    }
    val rightAuraBrush = remember(intensity) {
        Brush.horizontalGradient(
            0.00f to Color.Transparent,
            0.38f to XtreamGoldLight.copy(alpha = 0.09f * intensity),
            0.72f to XtreamGoldDark.copy(alpha = 0.22f * intensity),
            1.00f to XtreamAmber.copy(alpha = 0.42f * intensity)
        )
    }
    val leftBloomBrush = remember(intensity) {
        Brush.horizontalGradient(
            0.00f to XtreamGoldBright.copy(alpha = 0.56f * intensity),
            0.45f to XtreamAmber.copy(alpha = 0.26f * intensity),
            1.00f to Color.Transparent
        )
    }
    val rightBloomBrush = remember(intensity) {
        Brush.horizontalGradient(
            0.00f to Color.Transparent,
            0.55f to XtreamAmber.copy(alpha = 0.26f * intensity),
            1.00f to XtreamGoldBright.copy(alpha = 0.56f * intensity)
        )
    }
    val coreBaseBrush = remember(intensity) {
        Brush.verticalGradient(
            0.0f to XtreamGoldDark.copy(alpha = 0.85f * intensity),
            0.5f to XtreamGoldLight.copy(alpha = 0.96f * intensity),
            1.0f to XtreamGoldDark.copy(alpha = 0.85f * intensity)
        )
    }
    val filamentBrush = remember(intensity) {
        Brush.verticalGradient(
            0.0f to XtreamGoldChampagne.copy(alpha = 0.85f * intensity),
            0.5f to EdgeHighlightColor.copy(alpha = 0.98f * intensity),
            1.0f to XtreamGoldChampagne.copy(alpha = 0.85f * intensity)
        )
    }
    val shimmerSweepBrush = remember(intensity) {
        Brush.verticalGradient(
            0.00f to Color.Transparent,
            0.30f to XtreamAmber.copy(alpha = 0.55f * intensity),
            0.50f to EdgeHighlightColor.copy(alpha = 1.0f * intensity),
            0.70f to XtreamGoldBright.copy(alpha = 0.55f * intensity),
            1.00f to Color.Transparent
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("xtream_gold_edge_glow")
    ) {
        // Left edge strip — GPU-only layers
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .width(44.dp)
                .clipToBounds()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(44.dp)
                    .graphicsLayer { alpha = pulseState.value }
                    .background(leftAuraBrush)
            )
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(15.dp)
                    .graphicsLayer { alpha = pulseState.value }
                    .background(leftBloomBrush)
            )
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(5.4.dp)
                    .graphicsLayer { alpha = 0.78f + 0.22f * pulseState.value }
                    .background(coreBaseBrush)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(5.4.dp)
                    .height(220.dp)
                    .graphicsLayer {
                        val h = size.height
                        translationY = (shimmerState.value - 0.5f) * (h * 4.2f)
                    }
                    .background(shimmerSweepBrush)
            )
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(2.4.dp)
                    .graphicsLayer { alpha = 0.80f + 0.20f * pulseState.value }
                    .background(filamentBrush)
            )
        }

        // Right edge strip — mirrored, GPU-only layers
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(44.dp)
                .clipToBounds()
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(44.dp)
                    .graphicsLayer { alpha = pulseState.value }
                    .background(rightAuraBrush)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(15.dp)
                    .graphicsLayer { alpha = pulseState.value }
                    .background(rightBloomBrush)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(5.4.dp)
                    .graphicsLayer { alpha = 0.78f + 0.22f * pulseState.value }
                    .background(coreBaseBrush)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(5.4.dp)
                    .height(220.dp)
                    .graphicsLayer {
                        val h = size.height
                        translationY = (0.5f - shimmerState.value) * (h * 4.2f)
                    }
                    .background(shimmerSweepBrush)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(2.4.dp)
                    .graphicsLayer { alpha = 0.80f + 0.20f * pulseState.value }
                    .background(filamentBrush)
            )
        }
    }
}
