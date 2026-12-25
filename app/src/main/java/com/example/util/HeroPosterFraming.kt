package com.example.util

import android.graphics.Bitmap
import android.graphics.PointF
import coil.size.Size
import coil.transform.Transformation
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Normalized focal point in [0f, 1f] coordinates.
 * Defaults to upper-body centered framing (50% X, 18% Y) for tall 1:1.4 hero posters.
 */
data class PosterFocalPoint(
    val focalX: Float = 0.50f,
    val focalY: Float = 0.18f,
    val hasFace: Boolean = false
)

object HeroPosterFraming {

    /**
     * Automatically detects the primary character's face using Android's FaceDetector API,
     * falling back to an upper-body / skin-tone saliency scan when no face is returned,
     * defaulting cleanly to upper-focused framing (0.50f, 0.18f).
     */
    fun detectFocalPoint(bitmap: Bitmap): PosterFocalPoint {
        if (bitmap.width < 16 || bitmap.height < 16) return PosterFocalPoint()

        val maxDim = 256
        val scale = maxDim.toFloat() / max(bitmap.width, bitmap.height).toFloat()
        var targetW = max(16, (bitmap.width * scale).toInt())
        if (targetW % 2 != 0) targetW = max(16, targetW - 1)
        val targetH = max(16, (bitmap.height * scale).toInt())

        val scaled = try {
            Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        } catch (_: Throwable) {
            return PosterFocalPoint()
        }

        // 1. Primary: Android FaceDetector API (requires RGB_565 + even width)
        val rgb565 = try {
            if (scaled.config == Bitmap.Config.RGB_565) scaled
            else scaled.copy(Bitmap.Config.RGB_565, false)
        } catch (_: Throwable) {
            null
        }

        if (rgb565 != null) {
            try {
                val detector = android.media.FaceDetector(targetW, targetH, 3)
                val faces = arrayOfNulls<android.media.FaceDetector.Face>(3)
                val foundCount = detector.findFaces(rgb565, faces)
                var bestFace: android.media.FaceDetector.Face? = null
                var bestConfidence = 0f
                for (i in 0 until foundCount) {
                    val f = faces[i] ?: continue
                    if (f.confidence() > bestConfidence) {
                        bestConfidence = f.confidence()
                        bestFace = f
                    }
                }
                if (bestFace != null && bestConfidence >= 0.30f) {
                    val mid = PointF()
                    bestFace.getMidPoint(mid)
                    val fx = (mid.x / targetW.toFloat()).coerceIn(0.24f, 0.76f)
                    // Bias slightly above face midpoint so head & upper torso remain framed cleanly
                    val fy = ((mid.y / targetH.toFloat()) * 0.78f).coerceIn(0.08f, 0.32f)
                    if (rgb565 !== scaled) rgb565.recycle()
                    if (scaled !== bitmap) scaled.recycle()
                    return PosterFocalPoint(focalX = fx, focalY = fy, hasFace = true)
                }
            } catch (_: Throwable) {
                // Fall through to skin-tone / upper-body saliency scan
            } finally {
                if (rgb565 !== scaled && !rgb565.isRecycled) rgb565.recycle()
            }
        }

        // 2. Fallback: Upper-body & skin-tone saliency scan over upper 62% of frame
        val pixels = IntArray(targetW * targetH)
        return try {
            scaled.getPixels(pixels, 0, targetW, 0, 0, targetW, targetH)
            val scanMaxY = (targetH * 0.62f).toInt().coerceIn(8, targetH)
            var sumX = 0.0
            var sumY = 0.0
            var totalWeight = 0.0

            for (y in 0 until scanMaxY) {
                val verticalWeight = 1.15 - (y.toDouble() / scanMaxY.toDouble()) * 0.45
                val rowOffset = y * targetW
                for (x in 0 until targetW) {
                    val c = pixels[rowOffset + x]
                    val r = (c shr 16) and 0xFF
                    val g = (c shr 8) and 0xFF
                    val b = c and 0xFF
                    val maxRgb = max(r, max(g, b))
                    val minRgb = min(r, min(g, b))
                    val isSkinTone = r > 95 && g > 40 && b > 20 &&
                        (maxRgb - minRgb) > 15 &&
                        abs(r - g) > 15 &&
                        r > g && r > b
                    if (isSkinTone) {
                        val w = verticalWeight
                        sumX += x * w
                        sumY += y * w
                        totalWeight += w
                    }
                }
            }

            if (totalWeight >= (targetW * scanMaxY * 0.015)) {
                val fx = ((sumX / totalWeight) / targetW.toFloat()).toFloat().coerceIn(0.28f, 0.72f)
                val fy = (((sumY / totalWeight) / targetH.toFloat()) * 0.82).toFloat().coerceIn(0.10f, 0.30f)
                PosterFocalPoint(focalX = fx, focalY = fy, hasFace = false)
            } else {
                PosterFocalPoint(focalX = 0.50f, focalY = 0.18f, hasFace = false)
            }
        } catch (_: Throwable) {
            PosterFocalPoint(focalX = 0.50f, focalY = 0.18f, hasFace = false)
        } finally {
            if (scaled !== bitmap && !scaled.isRecycled) scaled.recycle()
        }
    }

    /**
     * Automatically detects embedded theatrical title/credit text bands near the bottom (~24%)
     * and top (~9%) of a poster bitmap and crops cleanly away from the text strip without cutting
     * into the character's head/face.
     */
    fun stripEmbeddedPosterText(
        source: Bitmap,
        focalPoint: PosterFocalPoint,
        isTextlessPoster: Boolean
    ): Bitmap {
        if (isTextlessPoster || source.width < 64 || source.height < 120) return source
        val w = source.width
        val h = source.height

        return try {
            val stepX = max(1, w / 96)
            val rowScores = FloatArray(h)
            val rowPixels = IntArray(w)
            for (y in 0 until h) {
                source.getPixels(rowPixels, 0, w, 0, y, w, 1)
                var transitions = 0
                var prevLum = -1
                var sampled = 0
                var x = 0
                while (x < w) {
                    val c = rowPixels[x]
                    val lum = (((c shr 16) and 0xFF) * 30 + ((c shr 8) and 0xFF) * 59 + (c and 0xFF) * 11) / 100
                    if (prevLum >= 0 && abs(lum - prevLum) > 42) {
                        transitions++
                    }
                    prevLum = lum
                    sampled++
                    x += stepX
                }
                rowScores[y] = if (sampled > 0) transitions.toFloat() / sampled.toFloat() else 0f
            }

            // Detect high-frequency horizontal typography band in bottom 24% (title logos & billing block)
            val bottomStart = (h * 0.74f).toInt()
            var cropBottom = h
            for (y in bottomStart until h - 4) {
                if (rowScores[y] > 0.24f) {
                    cropBottom = y.coerceAtLeast((h * 0.76f).toInt())
                    break
                }
            }
            // Even if edge density is subtle, trim standard bottom billing/title footer by up to 16%
            // when character focus is safely in upper half
            if (cropBottom == h && focalPoint.focalY <= 0.34f) {
                cropBottom = (h * 0.84f).toInt()
            }

            // Trim thin top studio tagline strip (max 6%) only when safely above character face
            val safeTopGuard = ((focalPoint.focalY * h) - (h * 0.14f)).toInt().coerceAtLeast(0)
            var cropTop = 0
            val maxTopTrim = min((h * 0.06f).toInt(), safeTopGuard)
            for (y in 2 until maxTopTrim) {
                if (rowScores[y] > 0.28f) {
                    cropTop = y + 2
                }
            }

            val finalHeight = cropBottom - cropTop
            if (finalHeight >= (h * 0.70f).toInt() && (cropTop > 0 || cropBottom < h)) {
                Bitmap.createBitmap(source, 0, cropTop, w, finalHeight)
            } else {
                source
            }
        } catch (_: Throwable) {
            source
        }
    }
}

/**
 * Coil Transformation that runs face/upper-body detection and strips embedded
 * typography bands on non-textless posters, reporting the computed focal point back to Compose.
 */
class CleanHeroPosterTransformation(
    private val posterKey: String,
    private val isTextlessPoster: Boolean,
    private val onFocalPointDetected: (PosterFocalPoint) -> Unit
) : Transformation {

    override val cacheKey: String = "full_hero_focal_${posterKey}_textless_$isTextlessPoster"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val cached = focalPointCache[posterKey]
        if (cached != null) {
            onFocalPointDetected(cached)
            return input
        }
        val focal = HeroPosterFraming.detectFocalPoint(input)
        if (focalPointCache.size >= 48) {
            focalPointCache.clear()
        }
        focalPointCache[posterKey] = focal
        onFocalPointDetected(focal)
        return input
    }

    companion object {
        private val focalPointCache = java.util.concurrent.ConcurrentHashMap<String, PosterFocalPoint>()
    }
}
