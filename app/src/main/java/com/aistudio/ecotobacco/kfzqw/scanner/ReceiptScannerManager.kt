package com.aistudio.ecotobacco.kfzqw.scanner

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.aistudio.ecotobacco.kfzqw.scanner.engine.OcrEngine
import com.aistudio.ecotobacco.kfzqw.scanner.engine.ReceiptImagePreprocessor
import com.aistudio.ecotobacco.kfzqw.scanner.model.OcrResult
import com.aistudio.ecotobacco.kfzqw.scanner.model.ParsedReceipt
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
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Satu-satunya Manajer Pemindaian Nota Belanja (Single Source of Truth).
 * Menyatukan pra-pemrosesan gambar (normalisasi bayangan lokal, penguatan tinta biru, deskew),
 * OCR ML Kit (multi-pass adaptif dengan pelurusan otomatis), parsing nota Indonesia,
 * serta ekstraksi nama toko & tanggal.
 */
object ReceiptScannerManager {

    private val REGEX_DATE = listOf(
        """\b(20\d{2})\s*[-/._–—]\s*(\d{1,2})\s*[-/._–—]\s*(\d{1,2})\b""".toRegex(),
        """\b(\d{1,2})\s*[-/._–—]\s*(\d{1,2})\s*[-/._–—]\s*(\d{2,4})\b""".toRegex(),
        """\b(\d{1,2})\s+(Jan|Feb|Mar|Apr|Mei|May|Jun|Jul|Agu|Aug|Sep|Okt|Oct|Nov|Des|Dec)[a-z]*\.?\s*,?\s*(\d{2,4})\b""".toRegex(RegexOption.IGNORE_CASE),
        """(20[2-3]\d)(0[1-9]|1[0-2])(0[1-9]|[12]\d|3[01])""".toRegex()
    )

    private data class EvaluatedScan(
        val ocrResult: OcrResult,
        val result: ScannedReceiptResult,
        val parsedReceipt: ParsedReceipt
    ) {
        val isMathValid: Boolean get() = parsedReceipt.isValid
        val validItemCount: Int get() = result.items.count { !it.needsReview }
    }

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

    internal fun shouldProbeOtherOrientations(
        itemCount: Int,
        validItemCount: Int,
        isMathValid: Boolean,
        overallConfidence: Int
    ): Boolean {
        if (itemCount == 0) return true
        if (isMathValid && validItemCount == itemCount && overallConfidence >= 84) return false
        return !isMathValid || validItemCount < 2 || overallConfidence < 75
    }

    internal fun isStrongReceiptEval(
        itemCount: Int,
        validItemCount: Int,
        isMathValid: Boolean,
        overallConfidence: Int
    ): Boolean {
        return itemCount > 0 && isMathValid && validItemCount == itemCount && overallConfidence >= 84
    }

    private suspend fun scanBitmapInternal(sourceBitmap: Bitmap): ScannedReceiptResult {
        var enhancedBitmap: Bitmap? = null
        var orientedSourceBitmap: Bitmap? = null
        var deskewedSource: Bitmap? = null
        var deskewedEnhanced: Bitmap? = null
        var shadowEnhancedBitmap: Bitmap? = null
        val hwRegionsToRecycle = mutableListOf<ReceiptImagePreprocessor.HandwritingCropRegion>()

        return try {
            // Pass 1: Citra yang telah dinormalisasi bayangannya & ditingkatkan kontrasnya (0°)
            enhancedBitmap = ReceiptImagePreprocessor.enhanceForReceiptOcr(sourceBitmap)
            val enhancedOcr = OcrEngine.recognize(InputImage.fromBitmap(enhancedBitmap, 0))
            var winningOrientationDeg = 0
            var bestEval = evaluateIfNonEmpty(enhancedOcr, winningOrientationDeg)

            // Pass 2 (Auto-Orientasi 90°/270°/180° tanpa bergantung EXIF):
            // Dijalankan hanya bila hasil 0° masih kosong/lemah/tidak lolos validasi matematis.
            val shouldProbeRotations = bestEval == null || shouldProbeOtherOrientations(
                itemCount = bestEval.result.items.size,
                validItemCount = bestEval.validItemCount,
                isMathValid = bestEval.isMathValid,
                overallConfidence = bestEval.result.overallConfidence
            )

            if (shouldProbeRotations) {
                val rotationOrder = ReceiptImagePreprocessor
                    .getPreferredRotationOrder(sourceBitmap.width, sourceBitmap.height)
                    .drop(1)

                for (angle in rotationOrder) {
                    val rotOcr = OcrEngine.recognize(InputImage.fromBitmap(enhancedBitmap, angle))
                    val rotEval = evaluateIfNonEmpty(rotOcr, angle)
                    val chosen = selectBetterEvaluation(bestEval, rotEval)
                    if (chosen === rotEval && rotEval != null) {
                        bestEval = rotEval
                        winningOrientationDeg = angle
                    }
                    if (rotEval != null && isStrongReceiptEval(
                            itemCount = rotEval.result.items.size,
                            validItemCount = rotEval.validItemCount,
                            isMathValid = rotEval.isMathValid,
                            overallConfidence = rotEval.result.overallConfidence
                        )
                    ) {
                        break
                    }
                }
            }

            // Samakan arah bitmap kerja ke orientasi menang agar deskew, shadow fallback, raw, dan ROI tepat tegak
            val uprightSourceBitmap = if (winningOrientationDeg != 0) {
                val rotatedSrc = ReceiptImagePreprocessor.rotateBitmap(sourceBitmap, winningOrientationDeg.toFloat())
                if (rotatedSrc !== sourceBitmap) {
                    orientedSourceBitmap = rotatedSrc
                }
                orientedSourceBitmap ?: sourceBitmap
            } else {
                sourceBitmap
            }

            // Pass 3 (Deskew otomatis): bila kemiringan dominan >= 1.2°, luruskan bitmap lalu OCR ulang
            val skewAngle = bestEval?.ocrResult?.dominantSkewAngle ?: enhancedOcr.dominantSkewAngle
            val activeSourceBitmap = if (abs(skewAngle) in 1.2f..20f) {
                val rotated = ReceiptImagePreprocessor.rotateBitmap(uprightSourceBitmap, -skewAngle)
                if (rotated !== uprightSourceBitmap) {
                    deskewedSource = rotated
                }
                val straightenedInput = deskewedSource ?: uprightSourceBitmap
                val straightEnh = ReceiptImagePreprocessor.enhanceForReceiptOcr(straightenedInput)
                if (straightEnh !== straightenedInput) {
                    deskewedEnhanced = straightEnh
                }
                val deskewedOcr = OcrEngine.recognize(InputImage.fromBitmap(deskewedEnhanced ?: straightenedInput, 0))
                val deskewedEval = evaluateIfNonEmpty(deskewedOcr, winningOrientationDeg)
                bestEval = selectBetterEvaluation(bestEval, deskewedEval)
                straightenedInput
            } else {
                uprightSourceBitmap
            }

            // Pass 4 (Shadowed & Faded Thermal Fallback): aktif bila masih ada item ragu atau total belum cocok
            val needsShadowFallback = bestEval == null ||
                bestEval.result.items.isEmpty() ||
                !bestEval.isMathValid ||
                bestEval.result.overallConfidence < 84 ||
                bestEval.result.items.any { it.needsReview }

            if (needsShadowFallback) {
                val shadowBmp = ReceiptImagePreprocessor.enhanceForShadowedThermalOcr(activeSourceBitmap)
                if (shadowBmp !== activeSourceBitmap) {
                    shadowEnhancedBitmap = shadowBmp
                }
                val shadowOcr = OcrEngine.recognize(InputImage.fromBitmap(shadowBmp, 0))
                val shadowEval = evaluateIfNonEmpty(shadowOcr, winningOrientationDeg)
                bestEval = selectBetterEvaluation(bestEval, shadowEval)
            }

            // Pass 5 (Raw fallback): jalankan pada citra asli (sudah tegak) bila hasil masih belum sempurna
            val shouldRunRawPass = bestEval == null ||
                bestEval.result.items.isEmpty() ||
                !bestEval.isMathValid ||
                bestEval.result.overallConfidence < 82 ||
                bestEval.result.items.any { it.needsReview }

            if (shouldRunRawPass) {
                val rawOcr = OcrEngine.recognize(InputImage.fromBitmap(activeSourceBitmap, 0))
                val rawEval = evaluateIfNonEmpty(rawOcr, winningOrientationDeg)
                bestEval = selectBetterEvaluation(bestEval, rawEval)
            }

            // Pass 6 (Offline Handwriting ROI): potong & perjelas zona tulisan tangan (tinta biru / bawah footer)
            val footerBottomY = bestEval?.ocrResult?.lines
                ?.filter { ReceiptParser.isPrintedFooterOrMetadata(it.text) }
                ?.maxOfOrNull { it.bottom }

            val hwRegions = ReceiptImagePreprocessor.extractHandwritingRegions(activeSourceBitmap, footerBottomY)
            hwRegionsToRecycle.addAll(hwRegions)

            if (hwRegions.isNotEmpty()) {
                val mappedHwLines = mutableListOf<com.aistudio.ecotobacco.kfzqw.scanner.model.OcrLine>()
                for (region in hwRegions) {
                    val cropOcr = OcrEngine.recognize(InputImage.fromBitmap(region.bitmap, 0))
                    val invScale = 1f / region.scaleFactor.coerceAtLeast(1f)
                    for (line in cropOcr.lines) {
                        val mappedLeft = region.offsetX + ((line.left - region.whitePaddingPx) * invScale).toInt()
                        val mappedTop = region.offsetY + ((line.top - region.whitePaddingPx) * invScale).toInt()
                        val mappedRight = region.offsetX + ((line.right - region.whitePaddingPx) * invScale).toInt()
                        val mappedBottom = region.offsetY + ((line.bottom - region.whitePaddingPx) * invScale).toInt()
                        mappedHwLines.add(
                            line.copy(
                                left = mappedLeft.coerceAtLeast(0),
                                top = mappedTop.coerceAtLeast(0),
                                right = mappedRight.coerceAtLeast(mappedLeft + 1),
                                bottom = mappedBottom.coerceAtLeast(mappedTop + 1),
                                isHandwritten = true
                            )
                        )
                    }
                }

                if (mappedHwLines.isNotEmpty()) {
                    val baseLines = bestEval?.ocrResult?.lines.orEmpty()
                    val mergedLines = mergeHandwritingLines(baseLines, mappedHwLines)
                    val mergedText = ReceiptParser.groupIntoRows(mergedLines)
                        .joinToString("\n") { ReceiptParser.rowText(it) }
                        .ifBlank { bestEval?.ocrResult?.fullText.orEmpty() }
                    val mergedOcr = OcrResult(
                        fullText = mergedText,
                        lines = mergedLines,
                        dominantSkewAngle = bestEval?.ocrResult?.dominantSkewAngle ?: 0f
                    )
                    val mergedEval = evaluateIfNonEmpty(mergedOcr, winningOrientationDeg)
                    bestEval = selectBetterEvaluation(bestEval, mergedEval)
                }
            }

            bestEval?.result ?: emptyResult("OCR tidak mendeteksi teks pada nota.")
        } finally {
            hwRegionsToRecycle.forEach { reg ->
                if (!reg.bitmap.isRecycled) {
                    reg.bitmap.recycle()
                }
            }
            listOf(
                enhancedBitmap,
                orientedSourceBitmap,
                deskewedEnhanced,
                deskewedSource,
                shadowEnhancedBitmap
            ).forEach { bmp ->
                if (bmp != null && bmp !== sourceBitmap && !bmp.isRecycled) {
                    bmp.recycle()
                }
            }
        }
    }

    private fun mergeHandwritingLines(
        baseLines: List<com.aistudio.ecotobacco.kfzqw.scanner.model.OcrLine>,
        hwLines: List<com.aistudio.ecotobacco.kfzqw.scanner.model.OcrLine>
    ): List<com.aistudio.ecotobacco.kfzqw.scanner.model.OcrLine> {
        if (baseLines.isEmpty()) return hwLines

        // Jangan timpa baris cetak footer/metadata yang sudah jelas terbaca di pass penuh
        val filteredHw = hwLines.filterNot { hw ->
            ReceiptParser.isPrintedFooterOrMetadata(hw.text) && baseLines.any { base ->
                ReceiptParser.isPrintedFooterOrMetadata(base.text) && overlapsSignificantly(base, hw)
            }
        }

        val keptBase = baseLines.filterNot { base ->
            !ReceiptParser.isPrintedFooterOrMetadata(base.text) &&
                filteredHw.any { hw -> overlapsSignificantly(base, hw) }
        }

        return keptBase + filteredHw
    }

    private fun overlapsSignificantly(
        a: com.aistudio.ecotobacco.kfzqw.scanner.model.OcrLine,
        b: com.aistudio.ecotobacco.kfzqw.scanner.model.OcrLine
    ): Boolean {
        val interLeft = maxOf(a.left, b.left)
        val interTop = maxOf(a.top, b.top)
        val interRight = minOf(a.right, b.right)
        val interBottom = minOf(a.bottom, b.bottom)
        if (interRight <= interLeft || interBottom <= interTop) return false

        val minH = minOf(maxOf(1, a.bottom - a.top), maxOf(1, b.bottom - b.top)).toFloat()
        val minW = minOf(maxOf(1, a.right - a.left), maxOf(1, b.right - b.left)).toFloat()
        val vRatio = (interBottom - interTop) / minH
        val hRatio = (interRight - interLeft) / minW
        return vRatio >= 0.40f && hRatio >= 0.30f
    }

    private fun evaluateIfNonEmpty(ocrResult: OcrResult, orientationDegrees: Int = 0): EvaluatedScan? {
        if (ocrResult.lines.isEmpty() && ocrResult.fullText.isBlank()) return null
        return buildEvaluatedScan(ocrResult, orientationDegrees)
    }

    private fun selectBetterEvaluation(primary: EvaluatedScan?, secondary: EvaluatedScan?): EvaluatedScan? {
        if (primary == null) return secondary
        if (secondary == null) return primary

        val pItems = primary.result.items.size
        val sItems = secondary.result.items.size
        val pValidMath = primary.isMathValid
        val sValidMath = secondary.isMathValid
        val pHwItems = primary.result.items.count { it.isHandwritten }
        val sHwItems = secondary.result.items.count { it.isHandwritten }

        return when {
            // Prioritaskan hasil yang lolos validasi total matematis & tidak kehilangan item
            sValidMath && !pValidMath && sItems >= pItems -> secondary
            pValidMath && !sValidMath && pItems >= sItems -> primary
            // Pilih yang mendeteksi lebih banyak item valid (bebas flag review)
            secondary.validItemCount > primary.validItemCount -> secondary
            primary.validItemCount > secondary.validItemCount -> primary
            // Jika jumlah item valid sama, pilih total item lebih banyak (mis. tambahan tulisan tangan terdeteksi)
            sItems > pItems -> secondary
            pItems > sItems -> primary
            // Jika jumlah item sama, prioritaskan yang mengenali item tulisan tangan secara eksplisit
            sHwItems > pHwItems && sValidMath >= pValidMath -> secondary
            // Terakhir, pilih yang valid matematis atau confidence lebih tinggi
            sValidMath && !pValidMath -> secondary
            pValidMath && !sValidMath -> primary
            secondary.result.overallConfidence > primary.result.overallConfidence + 4 -> secondary
            else -> primary
        }
    }

    fun buildScannedResult(ocrResult: OcrResult): ScannedReceiptResult =
        buildEvaluatedScan(ocrResult, 0).result

    private fun buildEvaluatedScan(ocrResult: OcrResult, orientationDegrees: Int = 0): EvaluatedScan {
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
        val hwCount = items.count { it.isHandwritten }
        val reviewCount = items.count { it.needsReview }

        val report = buildString {
            appendLine("--- RECEIPT PARSING REPORT ---")
            appendLine("Toko: ${shopName ?: "-"}")
            val dateStr = detectedDate?.let {
                SimpleDateFormat("dd MMM yyyy", Locale.forLanguageTag("id-ID")).format(Date(it))
            } ?: "Tidak terdeteksi"
            appendLine("Tanggal: $dateStr")
            if (orientationDegrees != 0) {
                appendLine("Orientasi Otomatis: Diputar $orientationDegrees°")
            }
            appendLine("Item Terdeteksi: ${items.size}" + if (hwCount > 0) " ($hwCount tulisan tangan)" else "")
            if (reviewCount > 0) {
                appendLine("Perlu Cek Manual: $reviewCount item")
            }
            appendLine("Rata-rata Akurasi: $avgConf%")
            if (detailed.total != null) appendLine("Total Nota: Rp ${detailed.total}")
            if (detailed.issues.isNotEmpty()) {
                appendLine("Catatan Validasi:")
                detailed.issues.forEach { appendLine(" - $it") }
            }
            appendLine()
            items.forEachIndexed { i, it ->
                val confPct = (it.confidence * 100f).roundToInt().coerceIn(0, 100)
                val hwTag = if (it.isHandwritten) " [TULISAN TANGAN]" else ""
                val reviewTag = if (it.needsReview) " [CEK ULANG]" else ""
                appendLine("${i + 1}. ${it.name} | ${it.quantity} ${it.unit} x ${it.price.toLong()} ($confPct%)$hwTag$reviewTag")
            }
        }

        AppLogger.i("ReceiptScannerManager", "Scan selesai: ${items.size} item (hw=$hwCount, review=$reviewCount, rot=$orientationDegrees), conf=$avgConf%, validMath=${detailed.isValid}")

        val scannedResult = ScannedReceiptResult(
            items = items,
            date = detectedDate,
            shopName = shopName,
            shopAddress = shopAddress,
            overallConfidence = avgConf,
            parsingReport = report
        )
        return EvaluatedScan(ocrResult = ocrResult, result = scannedResult, parsedReceipt = detailed)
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
