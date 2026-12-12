package com.aistudio.ecotobacco.kfzqw.scanner.engine

import com.aistudio.ecotobacco.kfzqw.scanner.model.OcrLine
import com.aistudio.ecotobacco.kfzqw.scanner.model.OcrResult
import com.aistudio.ecotobacco.kfzqw.scanner.parser.ReceiptParser
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.atan2

/**
 * Engine Tunggal Pemrosesan Gambar ke Teks menggunakan Google ML Kit Text Recognition.
 */
object OcrEngine {

    val recognizer: TextRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun recognize(image: InputImage): OcrResult = suspendCancellableCoroutine { continuation ->
        recognizer.process(image)
            .addOnSuccessListener { visionText ->
                if (continuation.isActive) {
                    continuation.resume(toOcrResult(visionText))
                }
            }
            .addOnFailureListener { e ->
                if (continuation.isActive) {
                    continuation.resumeWithException(e)
                }
            }
    }

    fun toOcrResult(visionText: Text): OcrResult {
        val candidateAngles = mutableListOf<Float>()
        val lines = visionText.textBlocks.flatMap { block ->
            block.lines.mapNotNull { line ->
                val cleanText = line.text.trim()
                if (cleanText.isEmpty()) {
                    null
                } else {
                    val box = line.boundingBox
                    val lineAngle = computeLineAngleDegrees(line.cornerPoints)
                    val width = (box?.right ?: 0) - (box?.left ?: 0)
                    if (lineAngle != null && cleanText.length >= 4 && width >= 40 && kotlin.math.abs(lineAngle) <= 25f) {
                        candidateAngles.add(lineAngle)
                    }
                    OcrLine(
                        text = cleanText,
                        left = box?.left ?: 0,
                        top = box?.top ?: 0,
                        right = box?.right ?: 0,
                        bottom = box?.bottom ?: 0,
                        confidence = line.elements
                            .mapNotNull { it.confidence }
                            .takeIf { it.isNotEmpty() }
                            ?.average()
                            ?.toFloat(),
                        angle = lineAngle ?: 0f
                    )
                }
            }
        }

        val dominantAngle = if (candidateAngles.size >= 2) {
            val sorted = candidateAngles.sorted()
            sorted[sorted.size / 2]
        } else {
            candidateAngles.firstOrNull() ?: 0f
        }

        val sortedFullText = ReceiptParser
            .groupIntoRows(lines)
            .joinToString("\n") { ReceiptParser.rowText(it) }
            .ifBlank { visionText.text }

        return OcrResult(
            fullText = sortedFullText,
            lines = lines,
            dominantSkewAngle = dominantAngle
        )
    }

    private fun computeLineAngleDegrees(corners: Array<android.graphics.Point>?): Float? {
        if (corners == null || corners.size < 2) return null
        val p0 = corners[0]
        val p1 = corners[1]
        val dx = p1.x - p0.x
        val dy = p1.y - p0.y
        if (dx <= 10) return null
        return Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
    }

    fun close() {
        try {
            recognizer.close()
        } catch (_: Exception) {
            // Ignore close error
        }
    }
}
