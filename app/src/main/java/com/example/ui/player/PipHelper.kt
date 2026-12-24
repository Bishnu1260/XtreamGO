package com.example.ui.player

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.util.Consumer
import com.example.R

object PipHelper {
    const val ACTION_PIP_MEDIA_CONTROL = "com.example.xtreamgo.ACTION_PIP_MEDIA_CONTROL"
    const val EXTRA_CONTROL_TYPE = "pip_control_type"
    const val CONTROL_PLAY = 1
    const val CONTROL_PAUSE = 2

    private const val MIN_PIP_RATIO = 0.42f
    private const val MAX_PIP_RATIO = 2.38f

    tailrec fun Context.findComponentActivity(): ComponentActivity? = when (this) {
        is ComponentActivity -> this
        is ContextWrapper -> baseContext.findComponentActivity()
        else -> null
    }

    /**
     * Clamps aspect ratio strictly within Android's allowed Picture-in-Picture range [1:2.39 .. 2.39:1]
     * so extreme video dimensions never throw IllegalArgumentException.
     */
    fun clampPipAspectRatio(
        width: Int,
        height: Int,
        isPortraitDefault: Boolean = false
    ): Rational {
        if (width <= 0 || height <= 0) {
            return if (isPortraitDefault) Rational(9, 16) else Rational(16, 9)
        }
        val raw = width.toFloat() / height.toFloat()
        return when {
            raw < MIN_PIP_RATIO -> Rational(420, 1000)
            raw > MAX_PIP_RATIO -> Rational(2380, 1000)
            else -> Rational(width.coerceAtMost(10_000), height.coerceAtMost(10_000))
        }
    }

    fun canEnterPip(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        return try {
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        } catch (_: Throwable) {
            false
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    fun buildPictureInPictureParams(
        context: Context,
        isPlaying: Boolean,
        shouldAutoEnter: Boolean,
        videoWidth: Int,
        videoHeight: Int,
        isPortraitDefault: Boolean = false,
        sourceRectHint: Rect? = null
    ): PictureInPictureParams {
        val ratio = clampPipAspectRatio(
            width = videoWidth,
            height = videoHeight,
            isPortraitDefault = isPortraitDefault
        )
        val controlType = if (isPlaying) CONTROL_PAUSE else CONTROL_PLAY
        val intent = Intent(ACTION_PIP_MEDIA_CONTROL).apply {
            setPackage(context.packageName)
            putExtra(EXTRA_CONTROL_TYPE, controlType)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            controlType,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val iconRes = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val title = if (isPlaying) "Pause" else "Play"
        val action = RemoteAction(
            Icon.createWithResource(context, iconRes),
            title,
            title,
            pendingIntent
        )

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(ratio)
            .setActions(listOf(action))

        if (sourceRectHint != null && !sourceRectHint.isEmpty) {
            builder.setSourceRectHint(sourceRectHint)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(shouldAutoEnter)
        }
        return builder.build()
    }

    fun tryUpdatePipParams(
        activity: Activity?,
        isPlaying: Boolean,
        shouldAutoEnter: Boolean,
        videoWidth: Int,
        videoHeight: Int,
        isPortraitDefault: Boolean = false,
        sourceRectHint: Rect? = null
    ) {
        if (activity == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !canEnterPip(activity)) return
        try {
            val params = buildPictureInPictureParams(
                context = activity,
                isPlaying = isPlaying,
                shouldAutoEnter = shouldAutoEnter,
                videoWidth = videoWidth,
                videoHeight = videoHeight,
                isPortraitDefault = isPortraitDefault,
                sourceRectHint = sourceRectHint
            )
            activity.setPictureInPictureParams(params)
        } catch (_: Throwable) {}
    }

    fun tryEnterPip(
        activity: Activity?,
        isPlaying: Boolean,
        videoWidth: Int,
        videoHeight: Int,
        isPortraitDefault: Boolean = false,
        sourceRectHint: Rect? = null
    ): Boolean {
        if (activity == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !canEnterPip(activity)) {
            return false
        }
        return try {
            val params = buildPictureInPictureParams(
                context = activity,
                isPlaying = isPlaying,
                shouldAutoEnter = true,
                videoWidth = videoWidth,
                videoHeight = videoHeight,
                isPortraitDefault = isPortraitDefault,
                sourceRectHint = sourceRectHint
            )
            activity.enterPictureInPictureMode(params)
        } catch (_: Throwable) {
            false
        }
    }
}

@Composable
fun rememberIsInPipMode(): Boolean {
    val context = LocalContext.current
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
    val activity = remember(context) {
        with(PipHelper) { context.findComponentActivity() }
    } ?: return false
    var pipMode by remember(activity) {
        mutableStateOf(
            try {
                activity.isInPictureInPictureMode
            } catch (_: Throwable) {
                false
            }
        )
    }
    DisposableEffect(activity) {
        val observer = Consumer<PictureInPictureModeChangedInfo> { info ->
            pipMode = info.isInPictureInPictureMode
        }
        try {
            activity.addOnPictureInPictureModeChangedListener(observer)
        } catch (_: Throwable) {}
        onDispose {
            try {
                activity.removeOnPictureInPictureModeChangedListener(observer)
            } catch (_: Throwable) {}
        }
    }
    return pipMode
}
