package com.aistudio.ecotobacco.kfzqw.scanner

import com.aistudio.ecotobacco.kfzqw.scanner.engine.ReceiptImagePreprocessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptOrientationTest {

    @Test
    fun preferredRotationOrder_prioritizesSidewaysForLandscapeImages() {
        assertEquals(listOf(0, 90, 270, 180), ReceiptImagePreprocessor.getPreferredRotationOrder(4000, 3000))
        assertEquals(listOf(0, 180, 90, 270), ReceiptImagePreprocessor.getPreferredRotationOrder(3000, 4000))
    }

    @Test
    fun shouldProbeOtherOrientations_skipsOnlyForStrongCleanScans() {
        assertFalse(
            ReceiptScannerManager.shouldProbeOtherOrientations(
                itemCount = 7,
                validItemCount = 7,
                isMathValid = true,
                overallConfidence = 92
            )
        )
        assertTrue(
            ReceiptScannerManager.shouldProbeOtherOrientations(
                itemCount = 0,
                validItemCount = 0,
                isMathValid = false,
                overallConfidence = 0
            )
        )
        assertTrue(
            ReceiptScannerManager.shouldProbeOtherOrientations(
                itemCount = 3,
                validItemCount = 1,
                isMathValid = false,
                overallConfidence = 78
            )
        )
    }

    @Test
    fun isStrongReceiptEval_requiresValidMathAndZeroReviewItems() {
        assertTrue(
            ReceiptScannerManager.isStrongReceiptEval(
                itemCount = 7,
                validItemCount = 7,
                isMathValid = true,
                overallConfidence = 88
            )
        )
        assertFalse(
            ReceiptScannerManager.isStrongReceiptEval(
                itemCount = 7,
                validItemCount = 6,
                isMathValid = true,
                overallConfidence = 92
            )
        )
    }
}
