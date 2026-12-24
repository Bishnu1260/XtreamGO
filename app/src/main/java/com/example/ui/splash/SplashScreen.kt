package com.example.ui.splash

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.XtreamAmber
import com.example.ui.theme.XtreamBlack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun XtreamSplashScreen(
    onSplashFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val logoScale = remember { Animatable(0.72f) }
    val logoAlpha = remember { Animatable(0f) }
    val titleAlpha = remember { Animatable(0f) }
    val titleOffsetY = remember { Animatable(24f) }
    val subtitleAlpha = remember { Animatable(0f) }
    val spotlightScale = remember { Animatable(0.45f) }

    val infiniteTransition = rememberInfiniteTransition(label = "splash_cinematic_loop")
    val ringRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbital_ring_rotation"
    )
    val shimmerProgress by infiniteTransition.animateFloat(
        initialValue = -0.5f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "metallic_shimmer"
    )

    // Loopable DGO-style ambient cinema soundtrack via Android MediaPlayer
    DisposableEffect(Unit) {
        val audioLock = Any()
        var player: MediaPlayer? = null
        var isDisposed = false
        val audioThread = Thread {
            try {
                val wavFile = ensureAmbientSplashWav(context)
                synchronized(audioLock) {
                    if (isDisposed || !wavFile.exists()) return@Thread
                }
                val mp = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    setDataSource(wavFile.absolutePath)
                    isLooping = true
                    setVolume(0.42f, 0.42f)
                    prepare()
                }
                synchronized(audioLock) {
                    if (!isDisposed) {
                        mp.start()
                        player = mp
                    } else {
                        try { mp.release() } catch (_: Throwable) {}
                    }
                }
            } catch (_: Throwable) {
                // Headless/Robolectric or muted device safe fallback
            }
        }
        audioThread.start()

        onDispose {
            val toRelease = synchronized(audioLock) {
                isDisposed = true
                player.also { player = null }
            }
            try {
                toRelease?.let { mp ->
                    if (mp.isPlaying) mp.stop()
                    mp.release()
                }
            } catch (_: Throwable) {}
        }
    }

    LaunchedEffect(Unit) {
        coroutineScope {
            launch {
                spotlightScale.animateTo(
                    targetValue = 1.15f,
                    animationSpec = tween(durationMillis = 720, easing = FastOutSlowInEasing)
                )
            }
            launch {
                logoAlpha.animateTo(1f, tween(360, easing = FastOutSlowInEasing))
            }
            launch {
                logoScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            }
            launch {
                delay(180)
                titleAlpha.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
            }
            launch {
                delay(180)
                titleOffsetY.animateTo(0f, tween(420, easing = FastOutSlowInEasing))
            }
            launch {
                delay(320)
                subtitleAlpha.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
            }
        }
        delay(680)
        onSplashFinished()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(XtreamBlack)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        // Volumetric DGO-style Amber Spotlight Glow
        Box(
            modifier = Modifier
                .size(360.dp)
                .scale(spotlightScale.value)
                .alpha(logoAlpha.value * 0.8f)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            XtreamAmber.copy(alpha = 0.22f),
                            Color(0xFFD4AF37).copy(alpha = 0.08f),
                            Color.Transparent
                        )
                    )
                )
        )

        // Dual Counter-Rotating Cinematic Orbital Rings behind Logo
        Canvas(
            modifier = Modifier
                .size(220.dp)
                .alpha(logoAlpha.value * 0.65f)
                .scale(logoScale.value)
        ) {
            val stroke = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
            rotate(ringRotation) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color.Transparent,
                            XtreamAmber.copy(alpha = 0.85f),
                            Color(0xFFFFF3B0),
                            Color.Transparent
                        )
                    ),
                    startAngle = 0f,
                    sweepAngle = 210f,
                    useCenter = false,
                    style = stroke
                )
            }
            rotate(-ringRotation * 1.35f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0xFFD4AF37).copy(alpha = 0.55f),
                            Color.Transparent
                        )
                    ),
                    startAngle = 90f,
                    sweepAngle = 150f,
                    useCenter = false,
                    style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(104.dp)
                    .scale(logoScale.value)
                    .alpha(logoAlpha.value)
                    .shadow(
                        elevation = 28.dp,
                        shape = RoundedCornerShape(26.dp),
                        ambientColor = XtreamAmber,
                        spotColor = XtreamAmber
                    )
                    .clip(RoundedCornerShape(26.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                Color(0xFF261E10),
                                Color(0xFF14120C),
                                Color(0xFF0A0A0E)
                            )
                        )
                    )
                    .border(
                        width = 1.8.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color(0xFFFFF3B0),
                                XtreamAmber,
                                Color(0xFFD4AF37),
                                Color(0xFF8B6508)
                            )
                        ),
                        shape = RoundedCornerShape(26.dp)
                    )
                    .testTag("splash_app_logo"),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_xtreamgo_logo),
                    contentDescription = "XtreamGO Logo",
                    modifier = Modifier
                        .size(76.dp)
                        .clip(RoundedCornerShape(18.dp)),
                    contentScale = ContentScale.Fit
                )

                // Diagonal Golden Light Sweep Overlay
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color(0x38FFF3B0),
                                    Color.Transparent
                                ),
                                start = Offset(shimmerProgress * 220f - 100f, 0f),
                                end = Offset(shimmerProgress * 220f + 60f, 220f)
                            )
                        )
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = "XtreamGO",
                style = TextStyle(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color(0xFFFFF3B0),
                            Color(0xFFFFDF00),
                            XtreamAmber,
                            Color(0xFFFFB800)
                        )
                    ),
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 2.4.sp
                ),
                modifier = Modifier
                    .alpha(titleAlpha.value)
                    .offset { IntOffset(0, titleOffsetY.value.roundToInt()) }
                    .testTag("splash_title_xtreamgo")
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Movies • Short Dramas • Live TV",
                color = Color(0xFFD0D0DC),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                letterSpacing = 1.4.sp,
                modifier = Modifier
                    .alpha(subtitleAlpha.value)
                    .testTag("splash_subtitle_stream_movies")
            )
        }
    }
}

/**
 * Generates a smooth, warm, loopable cinematic ambient chord soundtrack WAV
 * in cacheDir (zero click at loop seam) for the DGO-style splash intro.
 */
private fun ensureAmbientSplashWav(context: Context): File {
    val file = File(context.cacheDir, "xtream_dgo_ambient.wav")
    if (file.exists() && file.length() > 44L) return file

    val sampleRate = 22050
    val durationSec = 2.5 // exact whole-cycle multiples at D2/A2/E3/F#3 warm cinema chord
    val totalSamples = (sampleRate * durationSec).toInt()
    val channels = 1
    val bitsPerSample = 16
    val dataSize = totalSamples * channels * (bitsPerSample / 8)

    val out = ByteArrayOutputStream(44 + dataSize)
    fun writeLeInt(v: Int) {
        out.write(v and 0xFF)
        out.write((v shr 8) and 0xFF)
        out.write((v shr 16) and 0xFF)
        out.write((v shr 24) and 0xFF)
    }
    fun writeLeShort(v: Int) {
        out.write(v and 0xFF)
        out.write((v shr 8) and 0xFF)
    }

    // RIFF header
    out.write("RIFF".toByteArray(Charsets.US_ASCII))
    writeLeInt(36 + dataSize)
    out.write("WAVE".toByteArray(Charsets.US_ASCII))
    out.write("fmt ".toByteArray(Charsets.US_ASCII))
    writeLeInt(16)
    writeLeShort(1) // PCM
    writeLeShort(channels)
    writeLeInt(sampleRate)
    writeLeInt(sampleRate * channels * bitsPerSample / 8)
    writeLeShort(channels * bitsPerSample / 8)
    writeLeShort(bitsPerSample)
    out.write("data".toByteArray(Charsets.US_ASCII))
    writeLeInt(dataSize)

    // Warm Dadd9 cinematic pad: frequencies chosen with integer cycles across 2.5s for seamless looping
    val fBass = 73.6   // ~D2 (184 cycles in 2.5s)
    val fFifth = 110.0 // A2 (275 cycles)
    val fOctave = 147.2 // D3 (368 cycles)
    val fNinth = 164.8  // E3 (412 cycles)
    val fThird = 184.8  // F#3 (462 cycles)
    val fShimmer = 294.4 // D4 (736 cycles)

    for (i in 0 until totalSamples) {
        val t = i.toDouble() / sampleRate
        val norm = i.toDouble() / totalSamples
        // Gentle breathing swell centered smoothly so edges stay phase-continuous
        val swell = 0.72 + 0.28 * sin(2.0 * PI * norm)
        val raw = (
            0.34 * sin(2.0 * PI * fBass * t) +
                0.24 * sin(2.0 * PI * fFifth * t) +
                0.18 * sin(2.0 * PI * fOctave * t) +
                0.12 * sin(2.0 * PI * fNinth * t) +
                0.08 * sin(2.0 * PI * fThird * t) +
                0.04 * sin(2.0 * PI * fShimmer * t)
            ) * swell
        val pcm = (raw * 11000.0).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
        writeLeShort(pcm)
    }

    FileOutputStream(file).use { fos ->
        fos.write(out.toByteArray())
    }
    return file
}
