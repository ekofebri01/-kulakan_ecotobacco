package com.aistudio.ecotobacco.kfzqw.scanner.parser

import com.aistudio.ecotobacco.kfzqw.data.local.entities.ProductEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductFuzzyMatcherTest {

    private val products = listOf(
        ProductEntity(id = 1, name = "Camlok American Blend Red", price = 133_000.0, unit = "slop"),
        ProductEntity(id = 2, name = "Mix 3 LA", price = 65_000.0, unit = "slop"),
        ProductEntity(id = 3, name = "Mix 3 Surya", price = 65_000.0, unit = "slop"),
        ProductEntity(id = 4, name = "Papir Surya", price = 82_500.0, unit = "pack"),
        ProductEntity(id = 5, name = "Surya 16", price = 310_000.0, unit = "slop"),
        ProductEntity(id = 6, name = "Camlok Surya", price = 133_000.0, unit = "kg")
    )

    @Test
    fun findBestMatch_fixesOcrTyposAutomatically() {
        val match = ProductFuzzyMatcher.findBestMatch("CAMLOK AMERlCAN BLEND RED", products)
        assertNotNull(match)
        assertEquals("Camlok American Blend Red", match!!.product.name)
        assertEquals("slop", match.product.unit)
        assertTrue(match.isAutoMatch)
    }

    @Test
    fun findBestMatch_doesNotConfuseBrandNumbersOrDifferentVariants() {
        val wrongVariantNumber = ProductFuzzyMatcher.findBestMatch("Surya 12", products)
        assertNull(wrongVariantNumber)

        val mixLa = ProductFuzzyMatcher.findBestMatch("MIX 3 LA", products)
        assertNotNull(mixLa)
        assertEquals("Mix 3 LA", mixLa!!.product.name)
        assertFalse(mixLa.product.name == "Mix 3 Surya")
    }

    @Test
    fun findSuggestions_returnsRelevantMatchesEvenWithTypos() {
        val suggestions = ProductFuzzyMatcher.findSuggestions("Papr Sury", products, limit = 3)
        assertTrue(suggestions.isNotEmpty())
        assertEquals("Papir Surya", suggestions.first().name)
    }

    @Test
    fun findSuggestions_handlesHandwritingGlyphConfusions() {
        val suggestions = ProductFuzzyMatcher.findSuggestions("Camblc Surva", products, limit = 3)
        assertTrue(suggestions.isNotEmpty())
        assertEquals("Camlok Surya", suggestions.first().name)
    }
}
