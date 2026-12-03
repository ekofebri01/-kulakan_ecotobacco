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
        val lines = visionText.textBlocks.flatMap { block ->
            block.lines.mapNotNull { line ->
                val cleanText = line.text.trim()
                if (cleanText.isEmpty()) {
                    null
                } else {
                    val box = line.boundingBox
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
                            ?.toFloat()
                    )
                }
            }
        }

        val sortedFullText = ReceiptParser
            .groupIntoRows(lines)
            .joinToString("\n") { ReceiptParser.rowText(it) }
            .ifBlank { visionText.text }

        return OcrResult(
            fullText = sortedFullText,
            lines = lines
        )
    }

    fun close() {
        try {
            recognizer.close()
        } catch (_: Exception) {
            // Ignore close error
        }
    }
}
