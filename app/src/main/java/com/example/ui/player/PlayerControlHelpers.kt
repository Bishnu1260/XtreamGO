package com.example.ui.player

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.provider.Settings
import androidx.media3.common.C
import kotlin.math.abs
import kotlin.math.roundToInt

enum class PlayerGestureSide {
    BRIGHTNESS,
    VOLUME
}

data class PlayerGestureHudState(
    val side: PlayerGestureSide,
    val level: Float,
    val timestampMs: Long
)

object PlayerGestureHelper {
    const val VERTICAL_DOMINANCE_MULTIPLIER = 1.25f

    fun isVerticalSwipeDominant(
        totalDx: Float,
        totalDy: Float,
        touchSlop: Float
    ): Boolean {
        val absDy = abs(totalDy)
        val absDx = abs(totalDx)
        return absDy > touchSlop && absDy > absDx * VERTICAL_DOMINANCE_MULTIPLIER
    }

    fun isHorizontalSwipeDominant(
        totalDx: Float,
        totalDy: Float,
        touchSlop: Float
    ): Boolean {
        val absDx = abs(totalDx)
        val absDy = abs(totalDy)
        return absDx > touchSlop * 1.4f && absDx > absDy * VERTICAL_DOMINANCE_MULTIPLIER
    }

    fun classifySide(startX: Float, containerWidthPx: Float): PlayerGestureSide {
        val midX = if (containerWidthPx > 0f) containerWidthPx / 2f else 0f
        return if (startX < midX) PlayerGestureSide.BRIGHTNESS else PlayerGestureSide.VOLUME
    }

    /**
     * Smoothly adjusts normalized brightness/volume in [0f, 1f] based on vertical drag delta.
     * Dragging UP (negative deltaY) increases level; dragging DOWN (positive deltaY) decreases level.
     */
    fun adjustNormalizedLevel(
        currentLevel: Float,
        deltaY: Float,
        containerHeightPx: Float
    ): Float {
        val dragSpanPx = (containerHeightPx * 0.65f).coerceAtLeast(160f)
        val deltaFraction = -(deltaY / dragSpanPx)
        return (currentLevel + deltaFraction).coerceIn(0f, 1f)
    }

    fun toPercent(level: Float): Int = (level.coerceIn(0f, 1f) * 100f).roundToInt()

    private fun resolveSystemMaxBrightness(sysInt: Int): Float {
        val frameworkMax = try {
            val res = android.content.res.Resources.getSystem()
            val id = res.getIdentifier("config_screenBrightnessSettingMaximum", "integer", "android")
            if (id != 0) res.getInteger(id) else 255
        } catch (_: Throwable) {
            255
        }
        return when {
            frameworkMax > 255 -> frameworkMax.toFloat()
            sysInt > 2047 -> 4095f
            sysInt > 1023 -> 2047f
            sysInt > 255 -> 1023f
            else -> 255f
        }
    }

    fun readCurrentBrightness(activity: Activity?, context: Context, fallback: Float = 1.0f): Float {
        return try {
            val windowValue = activity?.window?.attributes?.screenBrightness ?: -1f
            if (windowValue in 0f..1f) {
                windowValue.coerceIn(0f, 1f)
            } else {
                val sysInt = Settings.System.getInt(
                    context.contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS,
                    128
                )
                val maxBrightness = resolveSystemMaxBrightness(sysInt).coerceAtLeast(255f)
                (sysInt / maxBrightness).coerceIn(0.05f, 1f)
            }
        } catch (_: Throwable) {
            fallback.coerceIn(0.05f, 1f)
        }
    }

    fun applyWindowBrightness(activity: Activity?, level: Float) {
        val window = activity?.window ?: return
        try {
            val params = window.attributes
            // Keep screen readable at minimum (0.01f) while reporting 0% in HUD
            params.screenBrightness = level.coerceIn(0.01f, 1.0f)
            window.attributes = params
        } catch (_: Throwable) {}
    }

    fun readCurrentVolumeNormalized(audioManager: AudioManager?, fallback: Float = 0.5f): Float {
        if (audioManager == null) return fallback.coerceIn(0f, 1f)
        return try {
            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(0, maxVol)
            val stepNormalized = (curVol.toFloat() / maxVol.toFloat()).coerceIn(0f, 1f)
            // Preserve continuous slider position between hardware volume steps so swipes never snap/stick
            val stepTolerance = 1f / maxVol.toFloat()
            if (abs(stepNormalized - fallback.coerceIn(0f, 1f)) <= stepTolerance) {
                fallback.coerceIn(0f, 1f)
            } else {
                stepNormalized
            }
        } catch (_: Throwable) {
            fallback.coerceIn(0f, 1f)
        }
    }

    fun applyMediaVolume(audioManager: AudioManager?, level: Float) {
        if (audioManager == null) return
        try {
            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val targetVol = (level.coerceIn(0f, 1f) * maxVol).roundToInt().coerceIn(0, maxVol)
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
        } catch (_: Throwable) {}
    }
}

data class LiveLagStatus(
    val isBehindLive: Boolean = false,
    val isStalled: Boolean = false,
    val behindMs: Long = 0L,
    val statusMessage: String? = null,
    val shouldAutoSyncToLive: Boolean = false
)

object LiveStreamSyncEvaluator {
    const val BEHIND_LIVE_THRESHOLD_MS = 4_000L
    const val SEVERE_BEHIND_LIVE_MS = 5_000L
    const val BUFFER_STALL_WARNING_MS = 2_000L
    const val BUFFER_STALL_AUTO_SYNC_MS = 2_500L

    fun evaluate(
        isLiveMedia: Boolean,
        isLiveWindow: Boolean,
        liveOffsetMs: Long,
        behindDefaultMs: Long,
        isUserPaused: Boolean,
        pausedDurationMs: Long,
        isBuffering: Boolean,
        bufferingDurationMs: Long,
        hasPlaybackError: Boolean = false
    ): LiveLagStatus {
        if (!isLiveMedia || hasPlaybackError) {
            return LiveLagStatus()
        }

        val measuredOffsetMs = when {
            isLiveWindow && liveOffsetMs != C.TIME_UNSET && liveOffsetMs >= 0L -> liveOffsetMs
            isLiveWindow && behindDefaultMs > 0L -> behindDefaultMs
            else -> 0L
        }

        val effectiveBehindMs = maxOf(
            measuredOffsetMs,
            if (isUserPaused) pausedDurationMs else 0L
        )

        val stalledByBuffer = isBuffering && bufferingDurationMs >= BUFFER_STALL_WARNING_MS
        val behindByOffset = measuredOffsetMs >= BEHIND_LIVE_THRESHOLD_MS
        val behindByPause = isUserPaused && pausedDurationMs >= 1_500L
        val isBehind = behindByOffset || behindByPause || stalledByBuffer

        val shouldAutoSync = (isBuffering && bufferingDurationMs >= BUFFER_STALL_AUTO_SYNC_MS) ||
            (!isUserPaused && measuredOffsetMs >= SEVERE_BEHIND_LIVE_MS)

        val statusLabel = "Live"

        return LiveLagStatus(
            isBehindLive = isBehind,
            isStalled = stalledByBuffer,
            behindMs = effectiveBehindMs,
            statusMessage = statusLabel,
            shouldAutoSyncToLive = shouldAutoSync
        )
    }
}
