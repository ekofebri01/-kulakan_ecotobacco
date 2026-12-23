package com.aistudio.ecotobacco.kfzqw.scanner.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Pra-pemrosesan gambar nota secara lokal (offline) sebelum masuk ke ML Kit OCR:
 * 1. Dekode resolusi optimal + koreksi rotasi EXIF & pelurusan kemiringan (deskew).
 * 2. Penekanan coretan merah/oranye (centang pulpen merah) sambil mempertahankan &
 *    menegaskan tulisan tangan pulpen biru/hitam agar catatan tambahan terbaca jelas.
 * 3. Normalisasi pencahayaan lokal berbasis grid adaptif (menghilangkan bayangan tidak merata)
 *    + peregangan kontras S-curve agar tinta thermal pudar tetap tajam.
 */
object ReceiptImagePreprocessor {

    private const val MAX_DIMENSION_PX = 2200
    private const val MIN_TARGET_LONG_SIDE_PX = 1400

    fun decodeBitmapFromUri(context: Context, uri: Uri): Bitmap? {
        val resolver = context.contentResolver

        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val rawW = boundsOpts.outWidth
        val rawH = boundsOpts.outHeight
        if (rawW <= 0 || rawH <= 0) return null

        var sampleSize = 1
        val maxSide = max(rawW, rawH)
        while ((maxSide / sampleSize) > MAX_DIMENSION_PX * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        val rotationDegrees = readExifRotationDegrees(context, uri)
        val rotated = if (rotationDegrees != 0f) {
            val matrix = Matrix().apply { postRotate(rotationDegrees) }
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
                if (it !== decoded) decoded.recycle()
            }
        } else {
            decoded
        }

        val currentMax = max(rotated.width, rotated.height)
        return when {
            currentMax > MAX_DIMENSION_PX -> {
                val scale = MAX_DIMENSION_PX.toFloat() / currentMax.toFloat()
                val targetW = (rotated.width * scale).toInt().coerceAtLeast(1)
                val targetH = (rotated.height * scale).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(rotated, targetW, targetH, true).also {
                    if (it !== rotated) rotated.recycle()
                }
            }
            currentMax in 200 until MIN_TARGET_LONG_SIDE_PX -> {
                val scale = MIN_TARGET_LONG_SIDE_PX.toFloat() / currentMax.toFloat()
                val targetW = (rotated.width * scale).toInt().coerceAtLeast(1)
                val targetH = (rotated.height * scale).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(rotated, targetW, targetH, true).also {
                    if (it !== rotated) rotated.recycle()
                }
            }
            else -> rotated
        }
    }

    fun rotateBitmap(source: Bitmap, degrees: Float): Bitmap {
        if (abs(degrees) < 0.25f) return source
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    /**
     * Urutan cerdas percobaan orientasi gambar ketika tidak ada/hilang metadata EXIF:
     * Foto nota umumnya potret; bila gambar melebar (landscape), utamakan 90° dan 270° sebelum 180°.
     */
    fun getPreferredRotationOrder(width: Int, height: Int): List<Int> {
        return if (width > height) {
            listOf(0, 90, 270, 180)
        } else {
            listOf(0, 180, 90, 270)
        }
    }

    private fun readExifRotationDegrees(context: Context, uri: Uri): Float {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        } catch (_: Exception) {
            0f
        }
    }

    /**
     * Meningkatkan kejelasan teks nota thermal, catatan tulisan tangan pulpen biru/hitam,
     * meredam coretan merah, dan meratakan bayangan tidak merata pada kertas.
     */
    fun enhanceForReceiptOcr(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        if (width <= 0 || height <= 0) return source

        val working = if (source.config == Bitmap.Config.ARGB_8888) {
            source
        } else {
            source.copy(Bitmap.Config.ARGB_8888, false) ?: return source
        }

        val pixelCount = width * height
        val pixels = IntArray(pixelCount)
        working.getPixels(pixels, 0, width, 0, 0, width, height)
        if (working !== source) {
            working.recycle()
        }

        val luma = IntArray(pixelCount)

        for (i in 0 until pixelCount) {
            val c = pixels[i]
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF

            val baseLuma = (r * 299 + g * 587 + b * 114) / 1000
            val maxGB = max(g, b)

            // 1. Redam tinta centang merah/oranye terang saja agar tidak memudarkan tulisan pulpen biru
            val isRedMark = (r - maxGB) >= 32 && r >= 115
            // 2. Tegaskan tinta pulpen biru gelap agar tulisan tangan di kertas abu/berbayang terbaca pekat
            val isBlueInk = (b - r) >= 16 && r < 145

            val rawGray = when {
                isRedMark -> min(255, (r * 1.15f).toInt())
                isBlueInk -> min(baseLuma, (r * 0.55f + g * 0.45f).toInt())
                else -> baseLuma
            }

            luma[i] = rawGray.coerceIn(0, 255)
        }

        // Estimasi latar kertas lokal berbasis grid 12x16 untuk menghilangkan bayangan kamera
        val gridCols = 12
        val gridRows = 16
        val cellWhite = FloatArray(gridCols * gridRows)
        val bins = IntArray(32)

        for (gy in 0 until gridRows) {
            val yStart = (gy * height) / gridRows
            val yEnd = max(yStart + 1, ((gy + 1) * height) / gridRows)
            for (gx in 0 until gridCols) {
                val xStart = (gx * width) / gridCols
                val xEnd = max(xStart + 1, ((gx + 1) * width) / gridCols)
                bins.fill(0)
                var count = 0
                var y = yStart
                while (y < yEnd) {
                    val rowOffset = y * width
                    var x = xStart
                    while (x < xEnd) {
                        val v = luma[rowOffset + x]
                        bins[(v ushr 3).coerceIn(0, 31)]++
                        count++
                        x += 2
                    }
                    y += 2
                }
                val target = (count * 0.80f).toInt().coerceAtLeast(1)
                var acc = 0
                var est = 200f
                for (bIdx in 0..31) {
                    acc += bins[bIdx]
                    if (acc >= target) {
                        est = (bIdx * 8 + 4).toFloat()
                        break
                    }
                }
                cellWhite[gy * gridCols + gx] = est.coerceIn(95f, 255f)
            }
        }

        // Haluskan grid latar lokal (3x3) agar transisi pencahayaan mulus
        val smoothWhite = FloatArray(gridCols * gridRows)
        for (gy in 0 until gridRows) {
            for (gx in 0 until gridCols) {
                var sum = 0f
                var n = 0
                for (dy in -1..1) {
                    val ny = (gy + dy).coerceIn(0, gridRows - 1)
                    for (dx in -1..1) {
                        val nx = (gx + dx).coerceIn(0, gridCols - 1)
                        sum += cellWhite[ny * gridCols + nx]
                        n++
                    }
                }
                smoothWhite[gy * gridCols + gx] = (sum / n).coerceIn(95f, 255f)
            }
        }

        // Normalisasi tiap piksel terhadap latar lokal + histogram untuk S-curve akhir
        val normLuma = IntArray(pixelCount)
        val histogram = IntArray(256)
        val invWidth = (gridCols - 1).toFloat() / max(1, width - 1).toFloat()
        val invHeight = (gridRows - 1).toFloat() / max(1, height - 1).toFloat()

        for (y in 0 until height) {
            val fy = (y * invHeight).coerceIn(0f, (gridRows - 1).toFloat())
            val gy0 = fy.toInt().coerceIn(0, gridRows - 1)
            val gy1 = (gy0 + 1).coerceIn(0, gridRows - 1)
            val ty = fy - gy0
            val rowOffset = y * width

            for (x in 0 until width) {
                val fx = (x * invWidth).coerceIn(0f, (gridCols - 1).toFloat())
                val gx0 = fx.toInt().coerceIn(0, gridCols - 1)
                val gx1 = (gx0 + 1).coerceIn(0, gridCols - 1)
                val tx = fx - gx0

                val w00 = smoothWhite[gy0 * gridCols + gx0]
                val w10 = smoothWhite[gy0 * gridCols + gx1]
                val w01 = smoothWhite[gy1 * gridCols + gx0]
                val w11 = smoothWhite[gy1 * gridCols + gx1]
                val topW = w00 + (w10 - w00) * tx
                val botW = w01 + (w11 - w01) * tx
                val localWhite = (topW + (botW - topW) * ty).coerceAtLeast(95f)

                val idx = rowOffset + x
                val shadedNormalized = ((luma[idx] / localWhite) * 235f).toInt().coerceIn(0, 255)
                normLuma[idx] = shadedNormalized
                if ((idx and 3) == 0) {
                    histogram[shadedNormalized]++
                }
            }
        }

        val sampleTotal = (pixelCount + 3) / 4
        val lowTarget = (sampleTotal * 0.015f).toInt().coerceAtLeast(1)
        val highTarget = (sampleTotal * 0.86f).toInt().coerceAtLeast(lowTarget + 1)

        var blackPoint = 35
        var whitePoint = 220
        var cumulative = 0
        var foundLow = false
        for (v in 0..255) {
            cumulative += histogram[v]
            if (!foundLow && cumulative >= lowTarget) {
                blackPoint = v
                foundLow = true
            }
            if (cumulative >= highTarget) {
                whitePoint = v
                break
            }
        }

        blackPoint = blackPoint.coerceIn(0, 125)
        whitePoint = whitePoint.coerceIn(max(blackPoint + 45, 140), 255)
        val span = (whitePoint - blackPoint).toFloat().coerceAtLeast(45f)

        val lut = IntArray(256)
        for (v in 0..255) {
            val normalized = ((v - blackPoint) / span).coerceIn(0f, 1f)
            val curved = if (normalized < 0.55f) {
                (normalized / 0.55f).pow(1.25f) * 0.45f
            } else {
                0.45f + ((normalized - 0.55f) / 0.45f).pow(0.75f) * 0.55f
            }
            val out = (curved * 255f).toInt().coerceIn(0, 255)
            lut[v] = (0xFF shl 24) or (out shl 16) or (out shl 8) or out
        }

        for (i in 0 until pixelCount) {
            pixels[i] = lut[normLuma[i]]
        }

        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }
    }

    /**
     * Profil peningkatan cadangan khusus nota thermal berbayang berat atau bertinta tipis/pudar:
     * menggunakan grid pencahayaan lokal lebih rapat (16x24), normalisasi kontras lokal lebih ketat,
     * serta penajaman tepi ringan (unsharp mask 3x3) agar titik desimal & angka kecil tetap tajam.
     */
    fun enhanceForShadowedThermalOcr(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        if (width < 4 || height < 4) return source

        val working = if (source.config == Bitmap.Config.ARGB_8888) {
            source
        } else {
            source.copy(Bitmap.Config.ARGB_8888, false) ?: return source
        }

        val pixelCount = width * height
        val pixels = IntArray(pixelCount)
        working.getPixels(pixels, 0, width, 0, 0, width, height)
        if (working !== source) {
            working.recycle()
        }

        val luma = IntArray(pixelCount)
        for (i in 0 until pixelCount) {
            val c = pixels[i]
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            val baseLuma = (r * 299 + g * 587 + b * 114) / 1000
            val maxGB = max(g, b)
            val isRedMark = (r - maxGB) >= 30 && r >= 110
            val isBlueInk = (b - r) >= 16 && r < 150
            luma[i] = when {
                isRedMark -> min(255, (r * 1.18f).toInt())
                isBlueInk -> min(baseLuma, (r * 0.48f + g * 0.42f).toInt())
                else -> baseLuma
            }.coerceIn(0, 255)
        }

        // Grid lebih rapat untuk mengikuti batas bayangan tajam di atas kertas
        val gridCols = 16
        val gridRows = 24
        val cellWhite = FloatArray(gridCols * gridRows)
        val bins = IntArray(32)

        for (gy in 0 until gridRows) {
            val yStart = (gy * height) / gridRows
            val yEnd = max(yStart + 1, ((gy + 1) * height) / gridRows)
            for (gx in 0 until gridCols) {
                val xStart = (gx * width) / gridCols
                val xEnd = max(xStart + 1, ((gx + 1) * width) / gridCols)
                bins.fill(0)
                var count = 0
                var y = yStart
                while (y < yEnd) {
                    val rowOff = y * width
                    var x = xStart
                    while (x < xEnd) {
                        bins[(luma[rowOff + x] ushr 3).coerceIn(0, 31)]++
                        count++
                        x += 2
                    }
                    y += 2
                }
                val target = (count * 0.72f).toInt().coerceAtLeast(1)
                var acc = 0
                var est = 190f
                for (bIdx in 0..31) {
                    acc += bins[bIdx]
                    if (acc >= target) {
                        est = (bIdx * 8 + 4).toFloat()
                        break
                    }
                }
                cellWhite[gy * gridCols + gx] = est.coerceIn(70f, 255f)
            }
        }

        val smoothWhite = FloatArray(gridCols * gridRows)
        for (gy in 0 until gridRows) {
            for (gx in 0 until gridCols) {
                var sum = 0f
                var n = 0
                for (dy in -1..1) {
                    val ny = (gy + dy).coerceIn(0, gridRows - 1)
                    for (dx in -1..1) {
                        val nx = (gx + dx).coerceIn(0, gridCols - 1)
                        sum += cellWhite[ny * gridCols + nx]
                        n++
                    }
                }
                smoothWhite[gy * gridCols + gx] = (sum / n).coerceIn(70f, 255f)
            }
        }

        val norm = IntArray(pixelCount)
        val invW = (gridCols - 1).toFloat() / max(1, width - 1).toFloat()
        val invH = (gridRows - 1).toFloat() / max(1, height - 1).toFloat()

        for (y in 0 until height) {
            val fy = (y * invH).coerceIn(0f, (gridRows - 1).toFloat())
            val gy0 = fy.toInt().coerceIn(0, gridRows - 1)
            val gy1 = (gy0 + 1).coerceIn(0, gridRows - 1)
            val ty = fy - gy0
            val rowOff = y * width

            for (x in 0 until width) {
                val fx = (x * invW).coerceIn(0f, (gridCols - 1).toFloat())
                val gx0 = fx.toInt().coerceIn(0, gridCols - 1)
                val gx1 = (gx0 + 1).coerceIn(0, gridCols - 1)
                val tx = fx - gx0

                val w00 = smoothWhite[gy0 * gridCols + gx0]
                val w10 = smoothWhite[gy0 * gridCols + gx1]
                val w01 = smoothWhite[gy1 * gridCols + gx0]
                val w11 = smoothWhite[gy1 * gridCols + gx1]
                val localWhite = ((w00 + (w10 - w00) * tx) + ((w01 + (w11 - w01) * tx) - (w00 + (w10 - w00) * tx)) * ty)
                    .coerceAtLeast(70f)

                val idx = rowOff + x
                val ratio = (luma[idx] / localWhite).coerceIn(0f, 1.15f)
                // Binarisasi adaptif lembut: mempertahankan detail desimal sambil menekan bayangan abu-abu
                val v = when {
                    ratio >= 0.84f -> 255
                    ratio <= 0.50f -> 0
                    else -> (((ratio - 0.50f) / 0.34f).pow(1.15f) * 255f).toInt()
                }.coerceIn(0, 255)
                norm[idx] = v
            }
        }

        // Penajaman tepi ringan (unsharp mask) khusus karakter tipis pada tinta thermal
        for (y in 1 until height - 1) {
            val rowOff = y * width
            for (x in 1 until width - 1) {
                val idx = rowOff + x
                val center = norm[idx]
                val blur = (
                    norm[idx - 1] + norm[idx + 1] +
                        norm[idx - width] + norm[idx + width] +
                        center * 2
                    ) / 6
                val sharpened = (center + ((center - blur) * 0.7f).toInt()).coerceIn(0, 255)
                pixels[idx] = (0xFF shl 24) or (sharpened shl 16) or (sharpened shl 8) or sharpened
            }
        }
        // Salin border 1px tanpa akses di luar batas
        for (x in 0 until width) {
            val top = norm[x]
            val bot = norm[(height - 1) * width + x]
            pixels[x] = (0xFF shl 24) or (top shl 16) or (top shl 8) or top
            pixels[(height - 1) * width + x] = (0xFF shl 24) or (bot shl 16) or (bot shl 8) or bot
        }
        for (y in 1 until height - 1) {
            val left = norm[y * width]
            val right = norm[y * width + (width - 1)]
            pixels[y * width] = (0xFF shl 24) or (left shl 16) or (left shl 8) or left
            pixels[y * width + (width - 1)] = (0xFF shl 24) or (right shl 16) or (right shl 8) or right
        }

        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }
    }

    data class HandwritingCropRegion(
        val bitmap: Bitmap,
        val offsetX: Int,
        val offsetY: Int,
        val scaleFactor: Float,
        val whitePaddingPx: Int
    )

    /**
     * Mendeteksi area catatan tulisan tangan (tinta pulpen biru/ungu di area mana pun,
     * atau goresan tulisan di bawah footer nota cetak), menghapus garis bawah pulpen horizontal,
     * menebalkan goresan tipis secara halus, lalu melakukan upscale 2x dengan margin putih
     * agar ML Kit OCR offline dapat membaca tulisan tangan jauh lebih akurat.
     */
    fun extractHandwritingRegions(
        source: Bitmap,
        footerBottomY: Int?
    ): List<HandwritingCropRegion> {
        val width = source.width
        val height = source.height
        if (width < 120 || height < 120) return emptyList()

        val working = if (source.config == Bitmap.Config.ARGB_8888) {
            source
        } else {
            source.copy(Bitmap.Config.ARGB_8888, false) ?: return emptyList()
        }

        val pixels = IntArray(width * height)
        working.getPixels(pixels, 0, width, 0, 0, width, height)
        if (working !== source) {
            working.recycle()
        }

        // Bangun luma + penanda tinta biru/gelap per strip vertikal (48 zona)
        val numStrips = 48
        val blueCounts = IntArray(numStrips)
        val darkPostFooterCounts = IntArray(numStrips)
        val stripMinX = IntArray(numStrips) { width }
        val stripMaxX = IntArray(numStrips) { 0 }

        val marginLeft = (width * 0.03f).toInt()
        val marginRight = (width * 0.97f).toInt()
        val footerScanStartY = footerBottomY
            ?.let { (it - (height * 0.015f).toInt()).coerceIn(0, height - 1) }

        var y = 0
        while (y < height) {
            val stripIdx = ((y * numStrips) / height).coerceIn(0, numStrips - 1)
            val rowOffset = y * width
            var x = marginLeft
            while (x < marginRight) {
                val c = pixels[rowOffset + x]
                val r = (c ushr 16) and 0xFF
                val g = (c ushr 8) and 0xFF
                val b = c and 0xFF
                val luma = (r * 299 + g * 587 + b * 114) / 1000

                // Tinta pulpen biru / ungu (walau di atas kertas berbayang abu-abu)
                val isBluePen = (b - r) >= 15 && b >= 58 && r < 165
                if (isBluePen) {
                    blueCounts[stripIdx]++
                    if (x < stripMinX[stripIdx]) stripMinX[stripIdx] = x
                    if (x > stripMaxX[stripIdx]) stripMaxX[stripIdx] = x
                }

                // Jika berada di bawah footer tercetak, tinta pulpen hitam/gelap juga ikut dicatat
                if (footerScanStartY != null && y >= footerScanStartY && luma < 115 && (r - max(g, b)) < 30) {
                    darkPostFooterCounts[stripIdx]++
                    if (x < stripMinX[stripIdx]) stripMinX[stripIdx] = x
                    if (x > stripMaxX[stripIdx]) stripMaxX[stripIdx] = x
                }
                x += 2
            }
            y += 2
        }

        // Gabungkan strip berdekatan yang mengandung indikasi tulisan tangan
        val activeStrips = BooleanArray(numStrips) { s ->
            blueCounts[s] >= 10 || (footerScanStartY != null && darkPostFooterCounts[s] >= 22)
        }

        val bands = mutableListOf<IntArray>() // [topY, bottomY, minX, maxX]
        var s = 0
        while (s < numStrips) {
            if (!activeStrips[s]) {
                s++
                continue
            }
            var endS = s
            var gap = 0
            var minX = stripMinX[s]
            var maxX = stripMaxX[s]
            var scan = s + 1
            while (scan < numStrips) {
                if (activeStrips[scan]) {
                    endS = scan
                    gap = 0
                    if (stripMinX[scan] < minX) minX = stripMinX[scan]
                    if (stripMaxX[scan] > maxX) maxX = stripMaxX[scan]
                } else {
                    gap++
                    if (gap > 2) break
                }
                scan++
            }

            val bandTop = ((s * height) / numStrips - 22).coerceIn(0, height - 1)
            val bandBottom = (((endS + 1) * height) / numStrips + 24).coerceIn(bandTop + 1, height)
            val bandLeft = (minX - 36).coerceIn(0, width - 1)
            val bandRight = (maxX + 36).coerceIn(bandLeft + 1, width)

            if ((bandBottom - bandTop) >= 32 && (bandRight - bandLeft) >= 80) {
                bands.add(intArrayOf(bandTop, bandBottom, bandLeft, bandRight))
            }
            s = endS + 1
        }

        // Pastikan area di bawah footer selalu diperiksa bila ada catatan pulpen tipis
        if (footerScanStartY != null && footerScanStartY < height - 48) {
            val postCovered = bands.any { it[0] <= footerScanStartY + 20 && it[1] >= height - 60 }
            if (!postCovered) {
                val totalBelowInk = (0 until numStrips).sumOf { idx ->
                    val stripY = (idx * height) / numStrips
                    if (stripY >= footerScanStartY) blueCounts[idx] + darkPostFooterCounts[idx] else 0
                }
                if (totalBelowInk >= 14) {
                    bands.add(intArrayOf(footerScanStartY, height, marginLeft, marginRight))
                }
            }
        }

        if (bands.isEmpty()) return emptyList()

        // Maksimal 2 crop tulisan tangan terbesar agar kecepatan OCR offline tetap responsif
        val selectedBands = bands
            .sortedByDescending { (it[1] - it[0]) * (it[3] - it[2]) }
            .take(2)
            .sortedBy { it[0] }

        return selectedBands.mapNotNull { rect ->
            createHandwritingEnhancedCrop(
                pixels = pixels,
                fullWidth = width,
                cropLeft = rect[2],
                cropTop = rect[0],
                cropRight = rect[3],
                cropBottom = rect[1]
            )
        }
    }

    private fun createHandwritingEnhancedCrop(
        pixels: IntArray,
        fullWidth: Int,
        cropLeft: Int,
        cropTop: Int,
        cropRight: Int,
        cropBottom: Int
    ): HandwritingCropRegion? {
        val cropW = cropRight - cropLeft
        val cropH = cropBottom - cropTop
        if (cropW < 40 || cropH < 24) return null

        val count = cropW * cropH
        val luma = IntArray(count)
        for (cy in 0 until cropH) {
            val srcOffset = (cropTop + cy) * fullWidth + cropLeft
            val dstOffset = cy * cropW
            for (cx in 0 until cropW) {
                val c = pixels[srcOffset + cx]
                val r = (c ushr 16) and 0xFF
                val g = (c ushr 8) and 0xFF
                val b = c and 0xFF
                val base = (r * 299 + g * 587 + b * 114) / 1000
                val isRedMark = (r - max(g, b)) >= 32 && r >= 115
                val isBlueInk = (b - r) >= 14 && b >= 55 && r < 170
                luma[dstOffset + cx] = when {
                    isRedMark -> min(255, (r * 1.15f).toInt())
                    // Tinta biru ditekan sangat gelap agar menonjol terhadap kertas
                    isBlueInk -> min(base, (r * 0.42f + g * 0.40f).toInt())
                    else -> base
                }.coerceIn(0, 255)
            }
        }

        // Estimasi latar lokal grid 8x4 pada crop tulisan tangan
        val gridCols = 8
        val gridRows = 4
        val cellWhite = FloatArray(gridCols * gridRows)
        val bins = IntArray(32)

        for (gy in 0 until gridRows) {
            val yStart = (gy * cropH) / gridRows
            val yEnd = max(yStart + 1, ((gy + 1) * cropH) / gridRows)
            for (gx in 0 until gridCols) {
                val xStart = (gx * cropW) / gridCols
                val xEnd = max(xStart + 1, ((gx + 1) * cropW) / gridCols)
                bins.fill(0)
                var samples = 0
                for (yy in yStart until yEnd) {
                    val rowOff = yy * cropW
                    for (xx in xStart until xEnd) {
                        bins[(luma[rowOff + xx] ushr 3).coerceIn(0, 31)]++
                        samples++
                    }
                }
                val target = (samples * 0.78f).toInt().coerceAtLeast(1)
                var acc = 0
                var est = 195f
                for (bIdx in 0..31) {
                    acc += bins[bIdx]
                    if (acc >= target) {
                        est = (bIdx * 8 + 4).toFloat()
                        break
                    }
                }
                cellWhite[gy * gridCols + gx] = est.coerceIn(85f, 255f)
            }
        }

        val norm = IntArray(count)
        val invW = (gridCols - 1).toFloat() / max(1, cropW - 1).toFloat()
        val invH = (gridRows - 1).toFloat() / max(1, cropH - 1).toFloat()

        for (cy in 0 until cropH) {
            val fy = (cy * invH).coerceIn(0f, (gridRows - 1).toFloat())
            val gy0 = fy.toInt().coerceIn(0, gridRows - 1)
            val gy1 = (gy0 + 1).coerceIn(0, gridRows - 1)
            val ty = fy - gy0
            val rowOff = cy * cropW

            for (cx in 0 until cropW) {
                val fx = (cx * invW).coerceIn(0f, (gridCols - 1).toFloat())
                val gx0 = fx.toInt().coerceIn(0, gridCols - 1)
                val gx1 = (gx0 + 1).coerceIn(0, gridCols - 1)
                val tx = fx - gx0

                val w00 = cellWhite[gy0 * gridCols + gx0]
                val w10 = cellWhite[gy0 * gridCols + gx1]
                val w01 = cellWhite[gy1 * gridCols + gx0]
                val w11 = cellWhite[gy1 * gridCols + gx1]
                val localWhite = ((w00 + (w10 - w00) * tx) + ((w01 + (w11 - w01) * tx) - (w00 + (w10 - w00) * tx)) * ty)
                    .coerceAtLeast(85f)

                val normalized = ((luma[rowOff + cx] / localWhite) * 240f).toInt().coerceIn(0, 255)
                // Binarisasi lembut: latar > 188 diputihkan bersih, tinta < 130 dipekatkan
                norm[rowOff + cx] = when {
                    normalized >= 188 -> 255
                    normalized <= 115 -> 0
                    else -> ((normalized - 115) * 255) / 73
                }
            }
        }

        // Hapus garis bawah / garis pemisah pulpen horizontal panjang (mis. "────────" di atas 1.224.000)
        // hanya bila area tepat di atas & di bawah garis tersebut dominan putih (bukan bagian huruf/angka).
        val minUnderlineLen = max(44, (cropW * 0.12f).toInt())
        for (cy in 4 until cropH - 4) {
            val rowOff = cy * cropW
            var runStart = -1
            for (cx in 0..cropW) {
                val isInk = cx < cropW && norm[rowOff + cx] < 135
                if (isInk && runStart == -1) {
                    runStart = cx
                } else if (!isInk && runStart != -1) {
                    val runLen = cx - runStart
                    if (runLen >= minUnderlineLen) {
                        var aboveInk = 0
                        var belowInk = 0
                        for (ux in runStart until cx) {
                            if (norm[(cy - 4) * cropW + ux] < 135 || norm[(cy - 3) * cropW + ux] < 135) aboveInk++
                            if (norm[(cy + 3) * cropW + ux] < 135 || norm[(cy + 4) * cropW + ux] < 135) belowInk++
                        }
                        if (aboveInk < runLen * 0.25f && belowInk < runLen * 0.25f) {
                            for (ux in runStart until cx) {
                                for (dy in -1..1) {
                                    norm[(cy + dy) * cropW + ux] = 255
                                }
                            }
                        }
                    }
                    runStart = -1
                }
            }
        }

        // Penebalan halus goresan pulpen tipis (1px dilasi ringan ke tetangga 4-arah)
        val thickened = norm.copyOf()
        for (cy in 1 until cropH - 1) {
            val rowOff = cy * cropW
            for (cx in 1 until cropW - 1) {
                val idx = rowOff + cx
                if (norm[idx] > 140) {
                    val minNeighbor = min(
                        min(norm[idx - 1], norm[idx + 1]),
                        min(norm[idx - cropW], norm[idx + cropW])
                    )
                    if (minNeighbor < 45) {
                        thickened[idx] = min(norm[idx], 72)
                    }
                }
            }
        }

        val argb = IntArray(count) { i ->
            val v = thickened[i].coerceIn(0, 255)
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        val cropBmp = Bitmap.createBitmap(cropW, cropH, Bitmap.Config.ARGB_8888).apply {
            setPixels(argb, 0, cropW, 0, 0, cropW, cropH)
        }

        // Upscale ~2x (dibatasi maksimal 2200px) + padding putih 24px di sekeliling crop
        val maxCropSide = max(cropW, cropH)
        val scale = min(2.0f, MAX_DIMENSION_PX.toFloat() / max(1, maxCropSide).toFloat()).coerceAtLeast(1.0f)
        val scaledW = (cropW * scale).toInt().coerceAtLeast(1)
        val scaledH = (cropH * scale).toInt().coerceAtLeast(1)
        val scaledBmp = if (scale > 1.05f) {
            Bitmap.createScaledBitmap(cropBmp, scaledW, scaledH, true).also {
                if (it !== cropBmp) cropBmp.recycle()
            }
        } else {
            cropBmp
        }

        val pad = 24
        val paddedBmp = Bitmap.createBitmap(scaledW + pad * 2, scaledH + pad * 2, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(paddedBmp)
        canvas.drawColor(android.graphics.Color.WHITE)
        canvas.drawBitmap(scaledBmp, pad.toFloat(), pad.toFloat(), null)
        scaledBmp.recycle()

        return HandwritingCropRegion(
            bitmap = paddedBmp,
            offsetX = cropLeft,
            offsetY = cropTop,
            scaleFactor = scale,
            whitePaddingPx = pad
        )
    }
}
