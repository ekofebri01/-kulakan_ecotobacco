package com.aistudio.ecotobacco.kfzqw.scanner

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.aistudio.ecotobacco.kfzqw.scanner.engine.OcrEngine
import com.aistudio.ecotobacco.kfzqw.scanner.engine.ReceiptImagePreprocessor
import com.aistudio.ecotobacco.kfzqw.scanner.model.OcrResult
import com.aistudio.ecotobacco.kfzqw.scanner.model.ScannedReceiptResult
import com.aistudio.ecotobacco.kfzqw.scanner.parser.ReceiptParser
import com.aistudio.ecotobacco.kfzqw.utils.AppLogger
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Satu-satunya Manajer Pemindaian Nota Belanja (Single Source of Truth).
 * Menyatukan pra-pemrosesan gambar, OCR ML Kit (dengan dual-pass fallback),
 * parsing nota Indonesia single-pass, serta ekstraksi nama toko & tanggal.
 */
object ReceiptScannerManager {

    private val REGEX_DATE = listOf(
        """\b(20\d{2})\s*[-/._–—]\s*(\d{1,2})\s*[-/._–—]\s*(\d{1,2})\b""".toRegex(),
        """\b(\d{1,2})\s*[-/._–—]\s*(\d{1,2})\s*[-/._–—]\s*(\d{2,4})\b""".toRegex(),
        """\b(\d{1,2})\s+(Jan|Feb|Mar|Apr|Mei|May|Jun|Jul|Agu|Aug|Sep|Okt|Oct|Nov|Des|Dec)[a-z]*\.?\s*,?\s*(\d{2,4})\b""".toRegex(RegexOption.IGNORE_CASE),
        """(20[2-3]\d)(0[1-9]|1[0-2])(0[1-9]|[12]\d|3[01])""".toRegex()
    )

    suspend fun scanReceipt(context: Context, imageUri: Uri): ScannedReceiptResult = withContext(Dispatchers.IO) {
        var decodedBitmap: Bitmap? = null
        try {
            decodedBitmap = ReceiptImagePreprocessor.decodeBitmapFromUri(context, imageUri)
            if (decodedBitmap == null) {
                val ocrResult = OcrEngine.recognize(InputImage.fromFilePath(context, imageUri))
                if (ocrResult.lines.isEmpty() && ocrResult.fullText.isBlank()) {
                    return@withContext emptyResult("OCR tidak mendeteksi teks pada nota.")
                }
                return@withContext buildScannedResult(ocrResult)
            }
            scanBitmapInternal(decodedBitmap)
        } catch (e: Exception) {
            AppLogger.e("ReceiptScannerManager", "Gagal scan nota", e)
            emptyResult("Gagal membaca nota: ${e.message ?: "kesalahan tidak diketahui"}")
        } finally {
            if (decodedBitmap != null && !decodedBitmap.isRecycled) {
                decodedBitmap.recycle()
            }
        }
    }

    suspend fun scanReceipt(bitmap: Bitmap): ScannedReceiptResult = withContext(Dispatchers.IO) {
        try {
            scanBitmapInternal(bitmap)
        } catch (e: Exception) {
            AppLogger.e("ReceiptScannerManager", "Gagal scan bitmap nota", e)
            emptyResult("Gagal membaca nota: ${e.message ?: "kesalahan tidak diketahui"}")
        }
    }

    private suspend fun scanBitmapInternal(sourceBitmap: Bitmap): ScannedReceiptResult {
        var enhancedBitmap: Bitmap? = null
        return try {
            enhancedBitmap = ReceiptImagePreprocessor.enhanceForReceiptOcr(sourceBitmap)
            val enhancedOcr = OcrEngine.recognize(InputImage.fromBitmap(enhancedBitmap, 0))
            val enhancedResult = if (enhancedOcr.lines.isNotEmpty() || enhancedOcr.fullText.isNotBlank()) {
                buildScannedResult(enhancedOcr)
            } else {
                null
            }

            if (enhancedResult != null && enhancedResult.items.isNotEmpty() && enhancedResult.overallConfidence >= 75) {
                enhancedResult
            } else {
                val rawOcr = OcrEngine.recognize(InputImage.fromBitmap(sourceBitmap, 0))
                val rawResult = if (rawOcr.lines.isNotEmpty() || rawOcr.fullText.isNotBlank()) {
                    buildScannedResult(rawOcr)
                } else {
                    null
                }
                selectBetterResult(enhancedResult, rawResult)
                    ?: emptyResult("OCR tidak mendeteksi teks pada nota.")
            }
        } finally {
            if (enhancedBitmap != null && enhancedBitmap !== sourceBitmap && !enhancedBitmap.isRecycled) {
                enhancedBitmap.recycle()
            }
        }
    }

    private fun selectBetterResult(primary: ScannedReceiptResult?, secondary: ScannedReceiptResult?): ScannedReceiptResult? {
        if (primary == null) return secondary
        if (secondary == null) return primary
        val primaryValidCount = primary.items.count { !it.needsReview }
        val secondaryValidCount = secondary.items.count { !it.needsReview }
        return when {
            secondary.items.size > primary.items.size -> secondary
            secondary.items.size == primary.items.size && secondaryValidCount > primaryValidCount -> secondary
            secondary.items.size == primary.items.size && secondary.overallConfidence > primary.overallConfidence + 5 -> secondary
            else -> primary
        }
    }

    fun buildScannedResult(ocrResult: OcrResult): ScannedReceiptResult {
        val outcome = ReceiptParser.parseWithDetails(ocrResult.lines)
        val items = outcome.scannedItems
        val detailed = outcome.parsedReceipt

        val rows = ReceiptParser.groupIntoRows(ocrResult.lines)
            .map { ReceiptParser.rowText(it).trim() }
            .filter { it.isNotEmpty() }

        val shopName = extractShopName(rows)
        val shopAddress = extractShopAddress(rows, shopName)
        val detectedDate = findDateMatch(ocrResult.fullText)
        val avgConf = if (items.isEmpty()) 0 else items.map { (it.confidence * 100f).roundToInt().coerceIn(0, 100) }.average().roundToInt()

        val report = buildString {
            appendLine("--- RECEIPT PARSING REPORT ---")
            appendLine("Toko: ${shopName ?: "-"}")
            val dateStr = detectedDate?.let {
                SimpleDateFormat("dd MMM yyyy", Locale.forLanguageTag("id-ID")).format(Date(it))
            } ?: "Tidak terdeteksi"
            appendLine("Tanggal: $dateStr")
            appendLine("Item Terdeteksi: ${items.size}")
            appendLine("Rata-rata Akurasi: $avgConf%")
            if (detailed.total != null) appendLine("Total Nota: Rp ${detailed.total}")
            if (detailed.issues.isNotEmpty()) {
                appendLine("Catatan Validasi:")
                detailed.issues.forEach { appendLine(" - $it") }
            }
            appendLine()
            items.forEachIndexed { i, it ->
                val confPct = (it.confidence * 100f).roundToInt().coerceIn(0, 100)
                appendLine("${i + 1}. ${it.name} | ${it.quantity} ${it.unit} x ${it.price.toLong()} ($confPct%)")
            }
        }

        AppLogger.i("ReceiptScannerManager", "Scan selesai: ${items.size} item, conf=$avgConf%")

        return ScannedReceiptResult(
            items = items,
            date = detectedDate,
            shopName = shopName,
            shopAddress = shopAddress,
            overallConfidence = avgConf,
            parsingReport = report
        )
    }

    private fun emptyResult(message: String): ScannedReceiptResult = ScannedReceiptResult(
        items = emptyList(),
        parsingReport = "--- RECEIPT PARSING REPORT ---\n$message"
    )

    private fun extractShopName(rows: List<String>): String? {
        for (line in rows.take(6)) {
            val lower = line.lowercase()
            if (lower.startsWith("jl") || lower.startsWith("jln") || lower.contains("telp") ||
                lower.contains("no.") || lower.contains("nota") || lower.contains("tanggal") ||
                lower.contains("kasir") || lower.all { !it.isLetter() } ||
                Regex("""\b\d{4}[-/]\d{1,2}[-/]\d{1,2}\b""").containsMatchIn(line) ||
                Regex("""\b\d{1,2}:\d{2}(:\d{2})?\b""").containsMatchIn(line)
            ) {
                continue
            }
            val letterCount = line.count { it.isLetter() }
            if (letterCount >= 3 && line.length in 3..45 && !line.contains(" x ", ignoreCase = true)) {
                return line.trim()
            }
        }
        return null
    }

    private fun extractShopAddress(rows: List<String>, shopName: String?): String? {
        return rows.take(6).firstOrNull { line ->
            line != shopName && (line.contains("jl", ignoreCase = true) || line.contains("jalan", ignoreCase = true))
        }
    }

    fun findDateMatch(text: String): Long? {
        val monthMap = mapOf(
            "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4,
            "mei" to 5, "may" to 5,
            "jun" to 6, "jul" to 7,
            "agu" to 8, "aug" to 8,
            "sep" to 9,
            "okt" to 10, "oct" to 10,
            "nov" to 11,
            "des" to 12, "dec" to 12
        )
        for ((idx, regex) in REGEX_DATE.withIndex()) {
            for (match in regex.findAll(text)) {
                try {
                    val year: Int
                    val month: Int
                    val day: Int
                    when (idx) {
                        0, 3 -> {
                            year = match.groupValues[1].toInt()
                            month = match.groupValues[2].toInt()
                            day = match.groupValues[3].toInt()
                        }
                        1 -> {
                            day = match.groupValues[1].toInt()
                            month = match.groupValues[2].toInt()
                            var y = match.groupValues[3].toInt()
                            if (y < 100) y += 2000
                            year = y
                        }
                        2 -> {
                            day = match.groupValues[1].toInt()
                            val monStr = match.groupValues[2].lowercase().take(3)
                            month = monthMap[monStr] ?: continue
                            var y = match.groupValues[3].toInt()
                            if (y < 100) y += 2000
                            year = y
                        }
                        else -> continue
                    }

                    if (year !in 2000..2100 || month !in 1..12 || day !in 1..31) continue

                    val cal = Calendar.getInstance()
                    cal.isLenient = false
                    cal.set(year, month - 1, day, 12, 0, 0)
                    cal.set(Calendar.MILLISECOND, 0)
                    return cal.timeInMillis
                } catch (_: Exception) {
                }
            }
        }
        return null
    }

    fun close() {
        OcrEngine.close()
    }
}
