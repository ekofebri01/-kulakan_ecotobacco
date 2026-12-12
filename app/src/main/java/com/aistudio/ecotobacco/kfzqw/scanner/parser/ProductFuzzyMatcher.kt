package com.aistudio.ecotobacco.kfzqw.scanner.parser

import com.aistudio.ecotobacco.kfzqw.data.local.entities.ProductEntity
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

data class ProductMatchResult(
    val product: ProductEntity,
    val score: Double,
    val isAutoMatch: Boolean
)

/**
 * Pencocokan nama barang hasil OCR dengan daftar produk di database lokal (offline).
 * Tahan terhadap salah baca karakter OCR (1/I/l, 0/O, 5/S, 8/B) namun tetap menjaga
 * angka varian merek (misal "12" vs "16") dan pembeda varian rasa agar tidak salah cocok.
 */
object ProductFuzzyMatcher {

    private val NUMBER_TOKEN_REGEX = Regex("""\b\d+\b""")

    fun findBestMatch(scannedName: String, products: List<ProductEntity>): ProductMatchResult? {
        val clean = scannedName.trim().lowercase(Locale.ROOT)
        if (clean.isBlank() || products.isEmpty()) return null

        // 1. Exact match ignore case
        products.firstOrNull { it.name.trim().lowercase(Locale.ROOT) == clean }?.let {
            return ProductMatchResult(product = it, score = 1.0, isAutoMatch = true)
        }

        // 2. Alphanumeric exact match
        val alphaClean = clean.filter { it.isLetterOrDigit() }
        if (alphaClean.isNotEmpty()) {
            products.firstOrNull {
                it.name.filter { c -> c.isLetterOrDigit() }.lowercase(Locale.ROOT) == alphaClean
            }?.let {
                return ProductMatchResult(product = it, score = 0.98, isAutoMatch = true)
            }
        }

        // 3. OCR-normalized alphanumeric match (0<->o, 1<->i/l, 5<->s, 8<->b)
        val ocrAlphaClean = normalizeOcrAlpha(alphaClean)
        if (ocrAlphaClean.isNotEmpty()) {
            products.firstOrNull {
                val targetOcr = normalizeOcrAlpha(it.name.filter { c -> c.isLetterOrDigit() }.lowercase(Locale.ROOT))
                targetOcr == ocrAlphaClean
            }?.let {
                return ProductMatchResult(product = it, score = 0.95, isAutoMatch = true)
            }
        }

        // 4. Token-aware fuzzy match + Levenshtein
        var best: ProductMatchResult? = null
        for (product in products) {
            if (product.name.isBlank()) continue
            val score = computeSimilarityScore(clean, product.name.trim().lowercase(Locale.ROOT))
            if (score >= 0.62 && (best == null || score > best.score)) {
                best = ProductMatchResult(
                    product = product,
                    score = score,
                    isAutoMatch = score >= 0.80
                )
            }
        }
        return best
    }

    fun findSuggestions(
        query: String,
        products: List<ProductEntity>,
        limit: Int = 5
    ): List<ProductEntity> {
        val clean = query.trim().lowercase(Locale.ROOT)
        if (clean.length < 2 || products.isEmpty()) return emptyList()

        return products
            .mapNotNull { product ->
                val pLower = product.name.trim().lowercase(Locale.ROOT)
                if (pLower.isBlank()) return@mapNotNull null
                val score = when {
                    pLower == clean -> 1.0
                    pLower.contains(clean) -> 0.92
                    clean.contains(pLower) -> 0.86
                    else -> computeSimilarityScore(clean, pLower)
                }
                if (score >= 0.48) product to score else null
            }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
    }

    internal fun computeSimilarityScore(a: String, b: String): Double {
        if (a.isBlank() || b.isBlank()) return 0.0

        val numsA = NUMBER_TOKEN_REGEX.findAll(a).map { it.value }.toSet()
        val numsB = NUMBER_TOKEN_REGEX.findAll(b).map { it.value }.toSet()
        // Jangan pernah mencocokkan produk jika keduanya punya angka varian berbeda (mis. "Surya 12" vs "Surya 16")
        if (numsA.isNotEmpty() && numsB.isNotEmpty() && numsA != numsB) {
            return 0.0
        }

        val normA = normalizeOcrAlpha(a.filter { it.isLetterOrDigit() })
        val normB = normalizeOcrAlpha(b.filter { it.isLetterOrDigit() })
        if (normA.isEmpty() || normB.isEmpty()) return 0.0

        val hwA = normalizeHandwritingGlyphs(normA)
        val hwB = normalizeHandwritingGlyphs(normB)
        val charSim = max(
            levenshteinSimilarity(normA, normB),
            levenshteinSimilarity(hwA, hwB) * 0.92
        )

        val tokensA = tokenizeNormalized(a)
        val tokensB = tokenizeNormalized(b)
        val tokenSim = if (tokensA.isNotEmpty() && tokensB.isNotEmpty()) {
            fun tokenPairSim(t1: String, t2: String): Double = max(
                levenshteinSimilarity(t1, t2),
                levenshteinSimilarity(normalizeHandwritingGlyphs(t1), normalizeHandwritingGlyphs(t2)) * 0.92
            )
            val forward = tokensA.map { tA -> tokensB.maxOf { tB -> tokenPairSim(tA, tB) } }.average()
            val backward = tokensB.map { tB -> tokensA.maxOf { tA -> tokenPairSim(tA, tB) } }.average()
            // Penalti jika salah satu token pendek pembeda (mis. "la" vs "surya", "red" vs "hitam") tidak cocok sama sekali
            val minTokenMatch = min(
                tokensA.minOf { tA -> tokensB.maxOf { tB -> tokenPairSim(tA, tB) } },
                tokensB.minOf { tB -> tokensA.maxOf { tA -> tokenPairSim(tA, tB) } }
            )
            val avg = (forward + backward) / 2.0
            if (tokensA.size == tokensB.size && minTokenMatch < 0.45) {
                avg * 0.65
            } else {
                avg
            }
        } else {
            charSim
        }

        return (tokenSim * 0.6) + (charSim * 0.4)
    }

    private fun tokenizeNormalized(text: String): List<String> {
        return text.split(Regex("""[^a-zA-Z0-9]+"""))
            .map { normalizeOcrAlpha(it.lowercase(Locale.ROOT)) }
            .filter { it.isNotBlank() }
    }

    private fun normalizeOcrAlpha(text: String): String {
        return text
            .replace('0', 'o')
            .replace('1', 'i')
            .replace('l', 'i')
            .replace('5', 's')
            .replace('8', 'b')
    }

    private fun normalizeHandwritingGlyphs(text: String): String {
        return text
            .replace("rn", "m")
            .replace("cl", "d")
            .replace("vv", "w")
            .replace("bl", "k")
            .replace('c', 'k')
            .replace('v', 'u')
            .replace('y', 'u')
    }

    private fun levenshteinSimilarity(s1: String, s2: String): Double {
        if (s1 == s2) return 1.0
        val maxLen = max(s1.length, s2.length)
        if (maxLen == 0) return 1.0
        val dist = levenshteinDistance(s1, s2)
        return (1.0 - dist.toDouble() / maxLen.toDouble()).coerceIn(0.0, 1.0)
    }

    private fun levenshteinDistance(s1: String, s2: String): Int {
        val m = s1.length
        val n = s2.length
        var prev = IntArray(n + 1) { it }
        var curr = IntArray(n + 1)
        for (i in 1..m) {
            curr[0] = i
            for (j in 1..n) {
                val cost = if (s1[i - 1] == s2[j - 1]) 0 else 1
                curr[j] = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[n]
    }
}
