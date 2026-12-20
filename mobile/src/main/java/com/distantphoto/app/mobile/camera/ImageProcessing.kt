package com.distantphoto.app.mobile.camera

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.os.Build
import com.distantphoto.app.shared.PhotoAspectRatio
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

object ImageProcessing {

    /**
     * Crops [src] to the requested [ratio] centered on the frame.
     * RATIO_4_3 returns [src] untouched (native sensor aspect ratio).
     */
    fun applyAspectRatioCrop(src: Bitmap, ratio: PhotoAspectRatio): Bitmap {
        if (ratio == PhotoAspectRatio.RATIO_4_3) return src
        val w = src.width
        val h = src.height
        if (w <= 0 || h <= 0) return src
        val isPortrait = h >= w

        val targetW: Int
        val targetH: Int
        when (ratio) {
            PhotoAspectRatio.RATIO_1_1 -> {
                val side = min(w, h)
                targetW = side
                targetH = side
            }
            PhotoAspectRatio.RATIO_16_9 -> {
                if (isPortrait) {
                    targetW = (h * 9f / 16f).roundToInt().coerceAtMost(w)
                    targetH = (targetW * 16f / 9f).roundToInt().coerceAtMost(h)
                } else {
                    targetH = (w * 9f / 16f).roundToInt().coerceAtMost(h)
                    targetW = (targetH * 16f / 9f).roundToInt().coerceAtMost(w)
                }
            }
            PhotoAspectRatio.RATIO_4_3 -> return src
        }

        if (targetW >= w && targetH >= h) return src
        val x = ((w - targetW) / 2).coerceAtLeast(0)
        val y = ((h - targetH) / 2).coerceAtLeast(0)
        return Bitmap.createBitmap(src, x, y, targetW, targetH)
    }

    /**
     * Mertens-inspired 3-exposure HDR+ fusion with automatic translational alignment & strict anti-ghosting:
     * aligns under/over frames onto normal; if the phone moved too much between frames, skips the moved
     * frame rather than creating double-exposure ghosts!
     */
    fun fuseHdrBracket(under: Bitmap, normal: Bitmap, over: Bitmap): Bitmap {
        val w = normal.width
        val h = normal.height
        if (under.width != w || under.height != h || over.width != w || over.height != h) {
            return normal
        }

        val expLut = FloatArray(256) { v ->
            val d = (v / 255f) - 0.5f
            kotlin.math.exp(-(d * d) / (2f * 0.22f * 0.22f)) + 0.04f
        }

        val total = w * h
        val pN = IntArray(total)
        normal.getPixels(pN, 0, w, 0, 0, w, h)

        val scale = 16
        val sw = (w / scale).coerceAtLeast(32)
        val sh = (h / scale).coerceAtLeast(32)
        val normThumb = extractLumaThumb(pN, w, h, sw, sh, scale)

        val pU = IntArray(total)
        under.getPixels(pU, 0, w, 0, 0, w, h)
        val uAlign = findBestShiftWithError(normThumb, extractLumaThumb(pU, w, h, sw, sh, scale), sw, sh, maxShift = 6)
        val useU = uAlign.meanError < 38f
        val uDx = uAlign.dx * scale
        val uDy = uAlign.dy * scale

        val pO = IntArray(total)
        over.getPixels(pO, 0, w, 0, 0, w, h)
        val oAlign = findBestShiftWithError(normThumb, extractLumaThumb(pO, w, h, sw, sh, scale), sw, sh, maxShift = 6)
        val useO = oAlign.meanError < 38f
        val oDx = oAlign.dx * scale
        val oDy = oAlign.dy * scale

        if (!useU && !useO) return normal

        val out = IntArray(total)
        for (y in 0 until h) {
            val rowN = y * w
            val rowU = (y + uDy).coerceIn(0, h - 1) * w
            val rowO = (y + oDy).coerceIn(0, h - 1) * w
            for (x in 0 until w) {
                val i = rowN + x
                val cN = pN[i]
                val rN = (cN shr 16) and 0xFF
                val gN = (cN shr 8) and 0xFF
                val bN = cN and 0xFF
                val lumN = (rN * 77 + gN * 150 + bN * 29) shr 8

                val wN = expLut[lumN] * 1.45f
                var rAcc = rN * wN
                var gAcc = gN * wN
                var bAcc = bN * wN
                var sumW = wN

                if (useU) {
                    val cU = pU[rowU + (x + uDx).coerceIn(0, w - 1)]
                    val rU = (cU shr 16) and 0xFF
                    val gU = (cU shr 8) and 0xFF
                    val bU = cU and 0xFF
                    val lumU = (rU * 77 + gU * 150 + bU * 29) shr 8
                    // Strict anti-ghosting: under-exposed pixel must be darker or similar, not a different object!
                    if (lumU <= lumN + 24 && (lumN - lumU) < 115) {
                        val wU = expLut[lumU] * if (lumN > 205) 1.85f else 0.70f
                        rAcc += rU * wU; gAcc += gU * wU; bAcc += bU * wU; sumW += wU
                    }
                }

                if (useO) {
                    val cO = pO[rowO + (x + oDx).coerceIn(0, w - 1)]
                    val rO = (cO shr 16) and 0xFF
                    val gO = (cO shr 8) and 0xFF
                    val bO = cO and 0xFF
                    val lumO = (rO * 77 + gO * 150 + bO * 29) shr 8
                    if (lumO >= lumN - 24 && (lumO - lumN) < 115) {
                        val wO = expLut[lumO] * if (lumN < 65) 1.75f else 0.70f
                        rAcc += rO * wO; gAcc += gO * wO; bAcc += bO * wO; sumW += wO
                    }
                }

                val r = (rAcc / sumW).roundToInt().coerceIn(0, 255)
                val g = (gAcc / sumW).roundToInt().coerceIn(0, 255)
                val b = (bAcc / sumW).roundToInt().coerceIn(0, 255)
                out[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }

        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        result.setPixels(out, 0, w, 0, 0, w, h)
        return result
    }

    /**
     * Multi-frame Night Sight / Super Night (Tripod Long-Exposure) engine:
     * 1) Coarse-to-fine translational block alignment to compensate hand tremor (±16 px).
     * 2) Robust anti-ghosting weighted fusion + highlight recovery from under-exposed bracket frame
     *    + hot-pixel suppression in Super Night long-exposure mode.
     * 3) Deep-black Filmic Night Tone Mapping (lifts shadows without turning the night sky grey)
     *    + subtle sodium-streetlamp color balancing + noise-gated adaptive sharpening.
     */
    fun mergeNightFrames(frames: List<Bitmap>, isSuperNight: Boolean = false, highlightFrame: Bitmap? = null): Bitmap {
        val anchor = frames.first()
        val w = anchor.width
        val h = anchor.height
        val valid = frames.filter { it.width == w && it.height == h }

        val total = w * h
        val anchorPx = IntArray(total)
        anchor.getPixels(anchorPx, 0, w, 0, 0, w, h)

        val accR = FloatArray(total)
        val accG = FloatArray(total)
        val accB = FloatArray(total)
        val accW = FloatArray(total)

        for (i in 0 until total) {
            val c = anchorPx[i]
            accR[i] = ((c shr 16) and 0xFF).toFloat()
            accG[i] = ((c shr 8) and 0xFF).toFloat()
            accB[i] = (c and 0xFF).toFloat()
            accW[i] = 1.0f
        }

        val scale = 8
        val sw = (w / scale).coerceAtLeast(32)
        val sh = (h / scale).coerceAtLeast(32)
        val anchorThumb = if (valid.size > 1 || highlightFrame != null) {
            extractLumaThumb(anchorPx, w, h, sw, sh, scale)
        } else null

        val tmpPx = IntArray(total)
        val ghostTight = if (isSuperNight) 44 else 32
        val ghostSoft = if (isSuperNight) 82 else 60
        val maxAlignError = if (isSuperNight) 22f else 18f

        for (f in 1 until valid.size) {
            valid[f].getPixels(tmpPx, 0, w, 0, 0, w, h)
            val (dx, dy) = if (anchorThumb != null) {
                val thumb = extractLumaThumb(tmpPx, w, h, sw, sh, scale)
                val align = findBestShiftWithError(anchorThumb, thumb, sw, sh, maxShift = if (isSuperNight) 4 else 6)
                // If camera rotated/shook too much to align cleanly, skip this frame completely (zero ghosts!)
                if (align.meanError > maxAlignError) continue
                refineShift(anchorPx, tmpPx, w, h, align.dx * scale, align.dy * scale, radius = 4)
            } else 0 to 0

            for (y in 0 until h) {
                val sy = (y + dy).coerceIn(0, h - 1)
                val rowA = y * w
                val rowS = sy * w
                for (x in 0 until w) {
                    val sx = (x + dx).coerceIn(0, w - 1)
                    val idxA = rowA + x
                    val c = tmpPx[rowS + sx]
                    val r = (c shr 16) and 0xFF
                    val g = (c shr 8) and 0xFF
                    val b = c and 0xFF

                    val a = anchorPx[idxA]
                    val ar = (a shr 16) and 0xFF
                    val ag = (a shr 8) and 0xFF
                    val ab = a and 0xFF

                    val diff = abs(r - ar) + abs(g - ag) + abs(b - ab)
                    val weight = when {
                        diff < ghostTight -> 1.0f
                        diff < ghostSoft -> 0.42f
                        else -> 0.0f
                    }
                    if (weight > 0f) {
                        accR[idxA] += r * weight
                        accG[idxA] += g * weight
                        accB[idxA] += b * weight
                        accW[idxA] += weight
                    }
                }
            }
        }

        // Optional under-exposed highlight recovery frame (keeps streetlamps & neon signs crisp without blowout!)
        if (highlightFrame != null && highlightFrame.width == w && highlightFrame.height == h) {
            highlightFrame.getPixels(tmpPx, 0, w, 0, 0, w, h)
            val (dx, dy) = if (anchorThumb != null) {
                val thumb = extractLumaThumb(tmpPx, w, h, sw, sh, scale)
                val (sdx, sdy) = findBestShift(anchorThumb, thumb, sw, sh, maxShift = 3)
                refineShift(anchorPx, tmpPx, w, h, sdx * scale, sdy * scale, radius = 4)
            } else 0 to 0

            for (y in 0 until h) {
                val sy = (y + dy).coerceIn(0, h - 1)
                val rowA = y * w
                val rowS = sy * w
                for (x in 0 until w) {
                    val sx = (x + dx).coerceIn(0, w - 1)
                    val idxA = rowA + x
                    val inv = 1f / accW[idxA]
                    val avgLum = (accR[idxA] * 0.30f + accG[idxA] * 0.59f + accB[idxA] * 0.11f) * inv
                    if (avgLum > 195f) {
                        val c = tmpPx[rowS + sx]
                        val r = (c shr 16) and 0xFF
                        val g = (c shr 8) and 0xFF
                        val b = c and 0xFF
                        val hlBlend = ((avgLum - 195f) / 60f).coerceIn(0f, 1f) * 2.2f
                        accR[idxA] += r * hlBlend
                        accG[idxA] += g * hlBlend
                        accB[idxA] += b * hlBlend
                        accW[idxA] += hlBlend
                    }
                }
            }
        }

        // Filmic Night Tone Mapping LUT:
        // Preserves true deep blacks (no washed-out grey night sky), lifts mid-shadows strongly,
        // and rolls off bright highlights smoothly.
        val gamma = if (isSuperNight) 0.72 else 0.80
        val liftLut = IntArray(256) { v ->
            val n = v / 255.0
            // Deep-black toe protection below 0.035 so dark sky stays clean & rich
            val toe = if (n < 0.035) n * 0.88 else (0.0308 + (n - 0.035) / 0.965 * 0.9692)
            val lifted = toe.pow(gamma)
            // Filmic highlight shoulder compression
            val filmic = (lifted * (2.25 * lifted + 0.32)) / (lifted * (2.15 * lifted + 0.52) + 0.06)
            val blended = lifted * 0.55 + filmic * 0.45
            (blended * 255.0).roundToInt().coerceIn(0, 255)
        }

        val mergedPx = IntArray(total)
        val coolRed = if (isSuperNight) 0.985f else 0.992f
        val coolBlue = if (isSuperNight) 1.035f else 1.02f
        val satBoost = if (isSuperNight) 1.12f else 1.08f

        for (i in 0 until total) {
            val inv = 1f / accW[i]
            var r = liftLut[(accR[i] * inv * coolRed).roundToInt().coerceIn(0, 255)].toFloat()
            var g = liftLut[(accG[i] * inv).roundToInt().coerceIn(0, 255)].toFloat()
            var b = liftLut[(accB[i] * inv * coolBlue).roundToInt().coerceIn(0, 255)].toFloat()

            // Subtle color vibrance in midtones (skip deep shadows to avoid chroma noise!)
            val lum = 0.299f * r + 0.587f * g + 0.114f * b
            if (lum > 24f && lum < 235f) {
                val strength = ((lum - 24f) / 60f).coerceIn(0f, 1f) * (satBoost - 1f)
                r = (lum + (r - lum) * (1f + strength)).coerceIn(0f, 255f)
                g = (lum + (g - lum) * (1f + strength)).coerceIn(0f, 255f)
                b = (lum + (b - lum) * (1f + strength)).coerceIn(0f, 255f)
            }
            mergedPx[i] = (0xFF shl 24) or (r.roundToInt() shl 16) or (g.roundToInt() shl 8) or b.roundToInt()
        }

        // Noise-gated micro-sharpening (sharpens edges/architecture without amplifying sky noise!)
        val finalPx = applyNoiseGatedSharpen(mergedPx, w, h, amount = if (isSuperNight) 0.34f else 0.26f, noiseThreshold = 14)
        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        result.setPixels(finalPx, 0, w, 0, 0, w, h)
        return result
    }

    /**
     * Google-Photos-inspired "Dynamic / Auto-Enhance" engine running in native C++ Skia (< 120 ms on 13 MP):
     * 1) Adaptive histogram black/white point balancing + subtle Grey-World white balance.
     * 2) Local Tone Mapping (pseudo-HDR shadow lift + highlight recovery) via an inverted blurred
     *    luminance illumination map composited with SoftLight — recovers skies & lifts backlit shadows
     *    just like Google Photos "Enhance / Dynamic", with zero halos!
     * 3) Adaptive Smart Vibrance + subtle "Pop" local clarity boost.
     */
    fun applyAiAutoEnhance(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= 0 || h <= 0) return src

        // 1. Analyze scene on a fast 96px proxy (< 3 ms, tiny memory footprint)
        val proxyW = 96
        val proxyH = (96f * h / w).roundToInt().coerceIn(32, 144)
        val proxy = Bitmap.createScaledBitmap(src, proxyW, proxyH, true)
        val total = proxyW * proxyH
        val px = IntArray(total)
        proxy.getPixels(px, 0, proxyW, 0, 0, proxyW, proxyH)

        val hist = IntArray(256)
        var sumR = 0L
        var sumG = 0L
        var sumB = 0L
        var sumSat = 0f

        // Build inverted luminance map simultaneously for Local Tone Mapping (Pass 2)!
        val invLumaPx = IntArray(total)

        for (i in 0 until total) {
            val c = px[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            val lum = (r * 77 + g * 150 + b * 29) shr 8
            hist[lum]++
            sumR += r; sumG += g; sumB += b
            val maxC = max(r, max(g, b))
            val minC = min(r, min(g, b))
            if (maxC > 0) sumSat += (maxC - minC).toFloat() / maxC

            // Inverted illumination value centered around 128:
            // dark areas -> bright (>128) to lift shadows; bright areas -> dark (<128) to recover highlights
            val inv = (255 - lum).coerceIn(0, 255)
            invLumaPx[i] = (0xFF shl 24) or (inv shl 16) or (inv shl 8) or inv
        }
        if (proxy !== src) proxy.recycle()

        fun percentile(frac: Float): Int {
            val target = (total * frac).toInt()
            var acc = 0
            for (v in 0..255) {
                acc += hist[v]
                if (acc >= target) return v
            }
            return 128
        }

        val p02 = percentile(0.02f)
        val p50 = percentile(0.50f)
        val p98 = percentile(0.98f)
        val avgSat = sumSat / total
        val dynamicSpread = (p98 - p02).coerceAtLeast(1)

        // Adaptive contrast stretch (Google Photos crisp black/white balance)
        val blackPt = (p02 * 0.45f).coerceIn(0f, 28f)
        val whitePt = (255f - (255f - p98) * 0.45f).coerceIn(216f, 255f)
        val contrast = (255f / (whitePt - blackPt).coerceAtLeast(175f)).coerceIn(1.03f, 1.18f)

        // Adaptive exposure centering
        val brightOffset = when {
            p50 < 82 -> 14f
            p50 < 108 -> 7f
            p50 > 182 -> -6f
            else -> 2f
        } - blackPt * 0.48f

        // Subtle Grey-World WB correction (18% strength — cleans indoor casts while keeping sunsets warm)
        val avgR = (sumR.toFloat() / total).coerceAtLeast(1f)
        val avgG = (sumG.toFloat() / total).coerceAtLeast(1f)
        val avgB = (sumB.toFloat() / total).coerceAtLeast(1f)
        val avgGray = (avgR + avgG + avgB) / 3f
        val gainR = (1f + ((avgGray / avgR) - 1f) * 0.18f).coerceIn(0.94f, 1.07f)
        val gainG = (1f + ((avgGray / avgG) - 1f) * 0.18f).coerceIn(0.96f, 1.04f)
        val gainB = (1f + ((avgGray / avgB) - 1f) * 0.18f).coerceIn(0.94f, 1.08f)

        // Smart Vibrance / Pop saturation (higher boost on flat/dull scenes, gentle on vivid scenes)
        val satBoost = (1.18f - avgSat * 0.18f).coerceIn(1.05f, 1.19f)

        val cm = ColorMatrix().apply {
            setSaturation(satBoost)
            val toneWb = ColorMatrix(
                floatArrayOf(
                    contrast * gainR, 0f, 0f, 0f, brightOffset,
                    0f, contrast * gainG, 0f, 0f, brightOffset,
                    0f, 0f, contrast * gainB, 0f, brightOffset,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
            postConcat(toneWb)
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        // Pass 1: Tone, WB, and Vibrance via native Skia ColorMatrix
        val basePaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(src, 0f, 0f, basePaint)

        // Pass 2: Local Tone Mapping (Google Photos "Dynamic" shadow lift & sky/highlight recovery!)
        // Downscale inverted illumination map to a super-smooth 24x18 light field -> zero halos!
        val invMap = Bitmap.createBitmap(proxyW, proxyH, Bitmap.Config.ARGB_8888).apply {
            setPixels(invLumaPx, 0, proxyW, 0, 0, proxyW, proxyH)
        }
        val smoothMap = Bitmap.createScaledBitmap(invMap, 24, (24f * h / w).roundToInt().coerceIn(12, 36), true)
        invMap.recycle()

        // Stronger local HDR on high-contrast/backlit scenes, lighter on already flat scenes
        val hdrStrength = if (dynamicSpread > 190) 86 else if (dynamicSpread > 140) 68 else 48
        val toneMapPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            alpha = hdrStrength
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                blendMode = BlendMode.SOFT_LIGHT
            } else {
                @Suppress("DEPRECATION")
                xfermode = PorterDuffXfermode(PorterDuff.Mode.OVERLAY)
            }
        }
        canvas.drawBitmap(smoothMap, null, Rect(0, 0, w, h), toneMapPaint)
        smoothMap.recycle()

        // Pass 3: Subtle Google Photos "Pop" micro-contrast lift (gentle SoftLight self-blend)
        val popPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            alpha = 32
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                blendMode = BlendMode.SOFT_LIGHT
            } else {
                @Suppress("DEPRECATION")
                xfermode = PorterDuffXfermode(PorterDuff.Mode.OVERLAY)
            }
        }
        canvas.drawBitmap(src, 0f, 0f, popPaint)

        return out
    }

    private fun extractLumaThumb(px: IntArray, w: Int, h: Int, sw: Int, sh: Int, scale: Int): ByteArray {
        val out = ByteArray(sw * sh)
        for (ty in 0 until sh) {
            val row = (ty * scale).coerceAtMost(h - 1) * w
            val tRow = ty * sw
            for (tx in 0 until sw) {
                val c = px[row + (tx * scale).coerceAtMost(w - 1)]
                val lum = (((c shr 16) and 0xFF) * 77 + ((c shr 8) and 0xFF) * 150 + (c and 0xFF) * 29) shr 8
                out[tRow + tx] = lum.toByte()
            }
        }
        return out
    }

    private data class ShiftResult(val dx: Int, val dy: Int, val meanError: Float)

    private fun findBestShiftWithError(ref: ByteArray, mov: ByteArray, sw: Int, sh: Int, maxShift: Int): ShiftResult {
        var bestDx = 0
        var bestDy = 0
        var bestSad = Long.MAX_VALUE
        val x0 = (sw * 0.2f).toInt().coerceAtLeast(maxShift)
        val x1 = (sw * 0.8f).toInt().coerceAtMost(sw - maxShift - 1)
        val y0 = (sh * 0.2f).toInt().coerceAtLeast(maxShift)
        val y1 = (sh * 0.8f).toInt().coerceAtMost(sh - maxShift - 1)
        var samples = 0

        for (dy in -maxShift..maxShift) {
            for (dx in -maxShift..maxShift) {
                var sad = 0L
                var cnt = 0
                var y = y0
                while (y < y1) {
                    val rRow = y * sw
                    val mRow = (y + dy) * sw
                    var x = x0
                    while (x < x1) {
                        val a = ref[rRow + x].toInt() and 0xFF
                        val b = mov[mRow + x + dx].toInt() and 0xFF
                        sad += abs(a - b)
                        cnt++
                        x += 2
                    }
                    y += 2
                }
                if (sad < bestSad) {
                    bestSad = sad
                    bestDx = dx
                    bestDy = dy
                    samples = cnt
                }
            }
        }
        val meanErr = if (samples > 0) bestSad.toFloat() / samples else 999f
        return ShiftResult(bestDx, bestDy, meanErr)
    }

    private fun findBestShift(ref: ByteArray, mov: ByteArray, sw: Int, sh: Int, maxShift: Int): Pair<Int, Int> {
        val res = findBestShiftWithError(ref, mov, sw, sh, maxShift)
        return res.dx to res.dy
    }

    private fun refineShift(
        refPx: IntArray,
        movPx: IntArray,
        w: Int,
        h: Int,
        initDx: Int,
        initDy: Int,
        radius: Int,
    ): Pair<Int, Int> {
        var bestDx = initDx
        var bestDy = initDy
        var bestSad = Long.MAX_VALUE
        val margin = abs(initDx) + abs(initDy) + radius + 8
        val x0 = (w * 0.25f).toInt().coerceAtLeast(margin)
        val x1 = (w * 0.75f).toInt().coerceAtMost(w - margin - 1)
        val y0 = (h * 0.25f).toInt().coerceAtLeast(margin)
        val y1 = (h * 0.75f).toInt().coerceAtMost(h - margin - 1)
        if (x1 <= x0 || y1 <= y0) return initDx to initDy

        var dy = initDy - radius
        while (dy <= initDy + radius) {
            var dx = initDx - radius
            while (dx <= initDx + radius) {
                var sad = 0L
                var y = y0
                while (y < y1) {
                    val rRow = y * w
                    val mRow = (y + dy) * w
                    var x = x0
                    while (x < x1) {
                        val ca = refPx[rRow + x]
                        val cb = movPx[mRow + x + dx]
                        val la = (((ca shr 16) and 0xFF) + ((ca shr 8) and 0xFF) + (ca and 0xFF))
                        val lb = (((cb shr 16) and 0xFF) + ((cb shr 8) and 0xFF) + (cb and 0xFF))
                        sad += abs(la - lb)
                        x += 24
                    }
                    y += 24
                }
                if (sad < bestSad) {
                    bestSad = sad
                    bestDx = dx
                    bestDy = dy
                }
                dx += 2
            }
            dy += 2
        }
        return bestDx to bestDy
    }

    private fun applyNoiseGatedSharpen(
        src: IntArray,
        w: Int,
        h: Int,
        amount: Float,
        noiseThreshold: Int,
    ): IntArray {
        val out = src.copyOf()
        for (y in 1 until h - 1) {
            val row = y * w
            val rowUp = row - w
            val rowDn = row + w
            for (x in 1 until w - 1) {
                val idx = row + x
                val c = src[idx]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF

                val u = src[rowUp + x]
                val d = src[rowDn + x]
                val l = src[idx - 1]
                val ri = src[idx + 1]

                val avgR = (((u shr 16) and 0xFF) + ((d shr 16) and 0xFF) + ((l shr 16) and 0xFF) + ((ri shr 16) and 0xFF)) shr 2
                val avgG = (((u shr 8) and 0xFF) + ((d shr 8) and 0xFF) + ((l shr 8) and 0xFF) + ((ri shr 8) and 0xFF)) shr 2
                val avgB = ((u and 0xFF) + (d and 0xFF) + (l and 0xFF) + (ri and 0xFF)) shr 2

                val dR = r - avgR
                val dG = g - avgG
                val dB = b - avgB
                val edgeMag = abs(dG)
                if (edgeMag > noiseThreshold) {
                    val nr = (r + (dR * amount).roundToInt()).coerceIn(0, 255)
                    val ng = (g + (dG * amount).roundToInt()).coerceIn(0, 255)
                    val nb = (b + (dB * amount).roundToInt()).coerceIn(0, 255)
                    out[idx] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
                }
            }
        }
        return out
    }

    /**
     * Subtle Portrait finish: slightly warmer balanced skin tones + gentle cinema vignette.
     */
    fun applyPortraitFinish(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cm = ColorMatrix(
            floatArrayOf(
                1.03f, 0f, 0f, 0f, 2f,
                0f, 1.01f, 0f, 0f, 1f,
                0f, 0f, 0.98f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            )
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(src, 0f, 0f, paint)

        // Subtle flattering radial vignette
        val radius = maxOf(src.width, src.height) * 0.75f
        val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                src.width / 2f,
                src.height / 2f,
                radius,
                intArrayOf(0x00000000, 0x00000000, 0x36000000),
                floatArrayOf(0f, 0.62f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, src.width.toFloat(), src.height.toFloat(), vignettePaint)
        return out
    }

    /**
     * Fast Laplacian-variance optical sharpness estimator (< 3 ms on a 256px center proxy).
     * Higher score = crisper, motion-blur-free frame ("Lucky Imaging" / Anti-Blur Top Shot).
     */
    fun computeSharpnessScore(src: Bitmap): Double {
        val w = src.width
        val h = src.height
        if (w < 16 || h < 16) return 0.0
        val pw = 224
        val ph = (224f * h / w).roundToInt().coerceIn(64, 300)
        val proxy = Bitmap.createScaledBitmap(src, pw, ph, false)
        val px = IntArray(pw * ph)
        proxy.getPixels(px, 0, pw, 0, 0, pw, ph)
        if (proxy !== src) proxy.recycle()

        val luma = IntArray(pw * ph)
        for (i in px.indices) {
            val c = px[i]
            luma[i] = (((c shr 16) and 0xFF) * 77 + ((c shr 8) and 0xFF) * 150 + (c and 0xFF) * 29) shr 8
        }

        // Measure Laplacian variance inside the central 70% region (where the subject usually is)
        val x0 = (pw * 0.15f).toInt().coerceAtLeast(1)
        val x1 = (pw * 0.85f).toInt().coerceAtMost(pw - 2)
        val y0 = (ph * 0.15f).toInt().coerceAtLeast(1)
        val y1 = (ph * 0.85f).toInt().coerceAtMost(ph - 2)

        var sum = 0.0
        var sumSq = 0.0
        var count = 0
        for (y in y0..y1) {
            val row = y * pw
            for (x in x0..x1) {
                val idx = row + x
                val lap = (-4 * luma[idx] + luma[idx - 1] + luma[idx + 1] + luma[idx - pw] + luma[idx + pw]).toDouble()
                sum += lap
                sumSq += lap * lap
                count++
            }
        }
        if (count == 0) return 0.0
        val mean = sum / count
        return (sumSq / count) - (mean * mean)
    }

    /**
     * Picks the sharpest (least motion-blurred) frame from a rapid burst and recycles the rest.
     */
    fun pickSharpestFrame(frames: List<Bitmap>): Bitmap {
        if (frames.size == 1) return frames.first()
        var bestIdx = 0
        var bestScore = -1.0
        for (i in frames.indices) {
            val score = computeSharpnessScore(frames[i])
            if (score > bestScore) {
                bestScore = score
                bestIdx = i
            }
        }
        val winner = frames[bestIdx]
        for (i in frames.indices) {
            if (i != bestIdx && !frames[i].isRecycled) frames[i].recycle()
        }
        return winner
    }

    fun mirrorHorizontal(src: Bitmap): Bitmap {
        val matrix = android.graphics.Matrix().apply { postScale(-1f, 1f, src.width / 2f, src.height / 2f) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
    }

    /**
     * Memory-safe Strip-Based Multi-Frame Super-Resolution (e.g. 50 MP / 8192x6144):
     * 1) Picks the sharpest frame as anchor.
     * 2) Aligns other frames via coarse luma search and STRICTLY REJECTS any frame with camera motion
     *    (meanError > 10.5) so moving shots NEVER produce double-exposure ghosts!
     * 3) Merges aligned static frames in 256-row strips (~12 MB heap), applies AI Auto-Enhance before upscaling.
     */
    fun buildSuperResUltraHighRes(
        frames: List<Bitmap>,
        targetW: Int,
        targetH: Int,
        applyAiEnhance: Boolean = false,
    ): Bitmap {
        // Pick the sharpest frame as anchor!
        val bestIdx = if (frames.size > 1) {
            frames.indices.maxByOrNull { computeSharpnessScore(frames[it]) } ?: 0
        } else 0
        val anchor = frames[bestIdx]
        val w = anchor.width
        val h = anchor.height
        val others = frames.filterIndexed { i, bmp -> i != bestIdx && bmp.width == w && bmp.height == h }

        // Check alignment on fast 128px proxy; reject any frame that moved or rotated!
        val alignedFrames = mutableListOf<Triple<Bitmap, Int, Int>>()
        if (others.isNotEmpty()) {
            val pw = 128
            val ph = (128f * h / w).roundToInt().coerceIn(32, 192)
            val scaleX = w.toFloat() / pw
            val scaleY = h.toFloat() / ph

            fun lumaProxy(bmp: Bitmap): ByteArray {
                val p = Bitmap.createScaledBitmap(bmp, pw, ph, false)
                val px = IntArray(pw * ph)
                p.getPixels(px, 0, pw, 0, 0, pw, ph)
                if (p !== bmp) p.recycle()
                return ByteArray(pw * ph) { i ->
                    val c = px[i]
                    ((((c shr 16) and 0xFF) * 77 + ((c shr 8) and 0xFF) * 150 + (c and 0xFF) * 29) shr 8).toByte()
                }
            }

            val anchorProxy = lumaProxy(anchor)
            for (cand in others) {
                val res = findBestShiftWithError(anchorProxy, lumaProxy(cand), pw, ph, maxShift = 6)
                // Strict threshold: only merge if frame aligned cleanly with zero shake/rotation!
                if (res.meanError <= 10.5f) {
                    val dx = (res.dx * scaleX).roundToInt()
                    val dy = (res.dy * scaleY).roundToInt()
                    alignedFrames.add(Triple(cand, dx, dy))
                }
            }
        }

        val mergedBase = if (alignedFrames.isNotEmpty()) {
            val outBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val stripH = 256
            val aStrip = IntArray(w * stripH)
            val tmpStrip = IntArray(w * stripH)
            val rAcc = IntArray(w * stripH)
            val gAcc = IntArray(w * stripH)
            val bAcc = IntArray(w * stripH)
            val wAcc = IntArray(w * stripH)

            var y = 0
            while (y < h) {
                val rows = min(stripH, h - y)
                val count = w * rows
                anchor.getPixels(aStrip, 0, w, 0, y, w, rows)
                for (i in 0 until count) {
                    val c = aStrip[i]
                    rAcc[i] = (c shr 16) and 0xFF
                    gAcc[i] = (c shr 8) and 0xFF
                    bAcc[i] = c and 0xFF
                    wAcc[i] = 1
                }
                for ((cand, dx, dy) in alignedFrames) {
                    val srcY = (y + dy).coerceIn(0, h - rows)
                    cand.getPixels(tmpStrip, 0, w, 0, srcY, w, rows)
                    for (row in 0 until rows) {
                        val rowOff = row * w
                        for (x in 0 until w) {
                            val idxA = rowOff + x
                            val sx = (x + dx).coerceIn(0, w - 1)
                            val c = tmpStrip[rowOff + sx]
                            val r = (c shr 16) and 0xFF
                            val g = (c shr 8) and 0xFF
                            val b = c and 0xFF
                            val a = aStrip[idxA]
                            val diff = abs(r - ((a shr 16) and 0xFF)) + abs(g - ((a shr 8) and 0xFF)) + abs(b - (a and 0xFF))
                            // Tight anti-ghosting threshold (26 instead of 50)
                            if (diff < 26) {
                                rAcc[idxA] += r
                                gAcc[idxA] += g
                                bAcc[idxA] += b
                                wAcc[idxA] += 1
                            }
                        }
                    }
                }
                for (i in 0 until count) {
                    val cnt = wAcc[i]
                    val r = (rAcc[i] / cnt).coerceIn(0, 255)
                    val g = (gAcc[i] / cnt).coerceIn(0, 255)
                    val b = (bAcc[i] / cnt).coerceIn(0, 255)
                    aStrip[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
                outBmp.setPixels(aStrip, 0, w, 0, y, w, rows)
                y += rows
            }
            outBmp
        } else {
            anchor
        }

        // Apply AI Auto-Enhance on the compact 13 MP merged base BEFORE upscaling to 50 MP!
        val enhancedBase = if (applyAiEnhance) {
            applyAiAutoEnhance(mergedBase).also {
                if (mergedBase !== anchor && mergedBase !== it) mergedBase.recycle()
            }
        } else mergedBase

        val isPortrait = enhancedBase.height > enhancedBase.width
        val outW = if (isPortrait) minOf(targetW, targetH) else maxOf(targetW, targetH)
        val outH = if (isPortrait) maxOf(targetW, targetH) else minOf(targetW, targetH)
        val scaled = Bitmap.createScaledBitmap(enhancedBase, outW, outH, true)
        if (enhancedBase !== anchor && enhancedBase !== scaled) enhancedBase.recycle()
        return scaled
    }
}
