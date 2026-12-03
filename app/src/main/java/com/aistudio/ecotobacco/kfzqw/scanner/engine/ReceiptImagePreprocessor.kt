package com.aistudio.ecotobacco.kfzqw.scanner.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Pra-pemrosesan gambar nota secara lokal (offline) sebelum masuk ke ML Kit OCR:
 * 1. Dekode resolusi optimal + koreksi rotasi EXIF agar teks kecil (koma/titik) tetap tajam.
 * 2. Penekanan tinta pulpen berwarna (mis. centang merah/biru di samping nominal)
 *    agar tidak terbaca sebagai karakter pengganggu oleh OCR.
 * 3. Normalisasi kontras berbasis persentil histogram agar tinta thermal yang pudar
 *    tampak tegas tanpa merusak titik/koma pada angka rupiah.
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
     * Meningkatkan kejelasan teks nota thermal/kertas dan memudarkan coretan pulpen berwarna.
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
        val histogram = IntArray(256)

        for (i in 0 until pixelCount) {
            val c = pixels[i]
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF

            val maxC = max(r, max(g, b))
            val minC = min(r, min(g, b))
            val chroma = maxC - minC

            // Jika piksel memiliki saturasi warna cukup tinggi (tinta merah/biru/hijau centang),
            // angkat nilai luminansinya ke kanal paling terang agar menyatu dengan kertas putih.
            val rawGray = if (chroma > 34 && maxC > 90) {
                min(255, (maxC * 1.12f).toInt())
            } else {
                (r * 299 + g * 587 + b * 114) / 1000
            }

            val clamped = rawGray.coerceIn(0, 255)
            luma[i] = clamped
            if ((i and 3) == 0) {
                histogram[clamped]++
            }
        }

        // Hitung batas hitam (persentil 2%) dan putih kertas (persentil 88%) secara adaptif
        val sampleTotal = (pixelCount + 3) / 4
        val lowTarget = (sampleTotal * 0.02f).toInt().coerceAtLeast(1)
        val highTarget = (sampleTotal * 0.88f).toInt().coerceAtLeast(lowTarget + 1)

        var blackPoint = 25
        var whitePoint = 215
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

        // Pastikan rentang dinamis aman agar gambar polos/terlalu gelap tidak rusak
        blackPoint = blackPoint.coerceIn(0, 120)
        whitePoint = whitePoint.coerceIn(max(blackPoint + 45, 130), 255)
        val span = (whitePoint - blackPoint).toFloat().coerceAtLeast(45f)

        // Lookup table untuk peregangan kontras + kurva S ringan agar huruf tajam & koma/titik utuh
        val lut = IntArray(256)
        for (v in 0..255) {
            val normalized = ((v - blackPoint) / span).coerceIn(0f, 1f)
            // Kurva S ringan: teks gelap jadi lebih pekat, latar kertas jadi bersih
            val curved = if (normalized < 0.55f) {
                (normalized / 0.55f).pow(1.25f) * 0.45f
            } else {
                0.45f + ((normalized - 0.55f) / 0.45f).pow(0.75f) * 0.55f
            }
            val out = (curved * 255f).toInt().coerceIn(0, 255)
            lut[v] = (0xFF shl 24) or (out shl 16) or (out shl 8) or out
        }

        for (i in 0 until pixelCount) {
            pixels[i] = lut[luma[i]]
        }

        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }
    }
}
