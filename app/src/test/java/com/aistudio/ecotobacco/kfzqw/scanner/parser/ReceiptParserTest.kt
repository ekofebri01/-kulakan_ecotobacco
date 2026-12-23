package com.aistudio.ecotobacco.kfzqw.scanner.parser

import com.aistudio.ecotobacco.kfzqw.scanner.model.OcrLine
import com.aistudio.ecotobacco.kfzqw.scanner.model.OcrResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptParserTest {

    private fun line(
        text: String,
        left: Int,
        top: Int,
        right: Int = left + 100,
        bottom: Int = top + 24,
        confidence: Float? = 0.95f,
        angle: Float = 0f,
        isHandwritten: Boolean = false
    ) = OcrLine(
        text = text,
        left = left,
        top = top,
        right = right,
        bottom = bottom,
        confidence = confidence,
        angle = angle,
        isHandwritten = isHandwritten
    )

    @Test
    fun testTwoLineCashierReceiptWithOutOfOrderBlocksAndOcrTypos() {
        // Simulasi blok OCR acak urutan seperti output mentah OCR mobile
        val rawLines = listOf(
            // Header
            line("TOKO TEMBAKAU MAJU JAYA", left = 40, top = 10),
            line("Kasir: Budi", left = 40, top = 40),
            // Item 1 (2 baris, kolom terpecah)
            line("GUDANG GARAM SURYA 16", left = 20, top = 90),
            line("Rp 133.000", left = 320, top = 122),
            line("1 x 133.000", left = 30, top = 120),
            // Item 2 (2 baris dengan salah baca OCR: l -> 1, O -> 0, Ro -> Rp)
            line("TEMBAKAU GAYAM SUPER", left = 20, top = 160),
            line("l x 1l3.OOO", left = 30, top = 190),
            line("Ro 113.000", left = 320, top = 191),
            // Footer
            line("Total", left = 20, top = 250),
            line("Rp 246.000", left = 320, top = 252),
            line("Bayar", left = 20, top = 285),
            line("300.000", left = 320, top = 286),
            line("Kembali", left = 20, top = 320),
            line("54.000", left = 320, top = 321)
        ).shuffled()

        val parsed = ReceiptParser.parseDetailed(rawLines)

        assertTrue("Expected valid receipt, issues=${parsed.issues}", parsed.isValid)
        assertEquals(2, parsed.items.size)

        assertEquals("GUDANG GARAM SURYA 16", parsed.items[0].name)
        assertEquals(1, parsed.items[0].qty)
        assertEquals(133_000L, parsed.items[0].unitPrice)
        assertEquals(133_000L, parsed.items[0].subtotal)
        assertFalse(parsed.items[0].lowConfidence)

        assertEquals("TEMBAKAU GAYAM SUPER", parsed.items[1].name)
        assertEquals(1, parsed.items[1].qty)
        assertEquals(113_000L, parsed.items[1].unitPrice)
        assertEquals(113_000L, parsed.items[1].subtotal)

        assertEquals(246_000L, parsed.total)
        assertEquals(300_000L, parsed.paid)
        assertEquals(54_000L, parsed.change)

        // Pastikan API kompatibel List<ScannedItem> juga mengembalikan 2 item
        val scanned = ReceiptParser.parse(OcrResult(fullText = "", lines = rawLines))
        assertEquals(2, scanned.size)
        assertEquals("GUDANG GARAM SURYA 16", scanned[0].name)
        assertEquals(133_000.0, scanned[0].totalPrice, 0.01)
        assertEquals("TEMBAKAU GAYAM SUPER", scanned[1].name)
        assertEquals(113_000.0, scanned[1].totalPrice, 0.01)
    }

    @Test
    fun testTwoLineReceiptDetectsMathMismatchAndLowConfidence() {
        val lines = listOf(
            line("DJARUM SUPER 12", left = 20, top = 50, confidence = 0.72f), // < 0.85f
            line("2 x 25.000 Rp 60.000", left = 20, top = 85, confidence = 0.92f), // 2 * 25k != 60k
            line("Total 55.000", left = 20, top = 130) // sum != total
        )

        val parsed = ReceiptParser.parseDetailed(lines)

        assertFalse(parsed.isValid)
        assertEquals(1, parsed.items.size)
        assertTrue(parsed.items[0].lowConfidence)
        assertTrue(parsed.issues.any { it.contains("!= 60000") })
        assertTrue(parsed.issues.any { it.contains("!= total 55000") })

        val scanned = ReceiptParser.parse(OcrResult(fullText = "", lines = lines))
        assertEquals(1, scanned.size)
        assertTrue(scanned[0].needsReview)
        assertNotNull(scanned[0].reviewReason)
    }

    @Test
    fun testOneLineTobaccoAndIndonesianUnits() {
        val lines = listOf(
            line("Sampoerna Mild 16  2 slop x 150.000  300.000", left = 20, top = 40),
            line("Tembakau Gayam  1/2 kg  75.000", left = 20, top = 80),
            line("Cengkeh Rajang  250 gr  25rb", left = 20, top = 120),
            line("Subtotal 400.000", left = 20, top = 170),
            line("Total 400.000", left = 20, top = 205),
            line("Tunai 400.000", left = 20, top = 240)
        )

        val parsed = ReceiptParser.parseDetailed(lines)
        assertTrue("Issues: ${parsed.issues}", parsed.isValid)
        assertEquals(3, parsed.items.size)
        assertEquals(400_000L, parsed.total)
        assertEquals(400_000L, parsed.paid)

        val scanned = ReceiptParser.parse(OcrResult(fullText = "", lines = lines))
        assertEquals(3, scanned.size)

        assertEquals("Sampoerna Mild 16", scanned[0].name)
        assertEquals(2.0, scanned[0].quantity, 0.01)
        assertEquals("slop", scanned[0].unit)
        assertEquals(150_000.0, scanned[0].unitPrice, 0.01)
        assertEquals(300_000.0, scanned[0].totalPrice, 0.01)

        assertEquals("Tembakau Gayam", scanned[1].name)
        assertEquals(0.5, scanned[1].quantity, 0.01)
        assertEquals("kg", scanned[1].unit)
        assertEquals(75_000.0, scanned[1].totalPrice, 0.01)

        assertEquals("Cengkeh Rajang", scanned[2].name)
        assertEquals(250.0, scanned[2].quantity, 0.01)
        assertEquals("gr", scanned[2].unit)
        assertEquals(25_000.0, scanned[2].totalPrice, 0.01)
    }

    @Test
    fun testToAmountAndCurrencyFormats() {
        assertEquals(1_545_000L, ReceiptParser.toAmount("Rp 1.545.000"))
        assertEquals(133_000L, ReceiptParser.toAmount("133.000,00"))
        assertEquals(113_000L, ReceiptParser.toAmount("1l3.OOO"))
        assertNull(ReceiptParser.toAmount("TANPA ANGKA"))

        assertEquals(15_000.0, ReceiptParser.parseIndonesianCurrency("15.000")!!, 0.01)
        assertEquals(15_000.0, ReceiptParser.parseIndonesianCurrency("15,000")!!, 0.01)
        assertEquals(15_000.5, ReceiptParser.parseIndonesianCurrency("15.000,50")!!, 0.01)
        assertEquals(15_000.0, ReceiptParser.parseIndonesianCurrency("15k")!!, 0.01)
        assertEquals(15_000.0, ReceiptParser.parseIndonesianCurrency("Rp15.000,-")!!, 0.01)
    }

    @Test
    fun testRealKasirPintarReceiptWithCheckmarksAndMixedSeparators() {
        val lines = listOf(
            line("MADUMA TEMBAKAU", left = 160, top = 20),
            line("jl pakel 19 laweyan", left = 150, top = 48),
            line("277039620261203102837", left = 140, top = 74),
            line("2026-12-03", left = 40, top = 110),
            line("maduma grosirsolo", left = 220, top = 110),
            line("10:28:37", left = 40, top = 136),
            line("KOH ARI", left = 290, top = 136),
            line("No.0-1233", left = 40, top = 162),
            line("------------------------------------", left = 40, top = 185),
            // Item 1: comma unit price, dot subtotal, red checkmark read as 'v'
            line("CAMLOK AMERICAN BLEND RED", left = 40, top = 210),
            line("1 X 133,000", left = 40, top = 238),
            line("Rp 133.000 v", left = 290, top = 240),
            // Item 2: tilted slightly so Rp 266.000 sits 26px lower than 2 X 133,000
            line("CAMLOK Surya", left = 40, top = 270),
            line("2 X 133,000", left = 40, top = 298),
            line("Rp 266.000", left = 295, top = 324),
            // Item 3: brand containing digit "3" + trailing checkmark '/'
            line("MIX 3 LA", left = 40, top = 355),
            line("1 X 65,000", left = 40, top = 383),
            line("Rp 65.000 /", left = 295, top = 384),
            // Item 4: qty 20 + decimal thousands
            line("BARACK FLAVOUR MIX", left = 40, top = 415),
            line("20 X 12,500", left = 40, top = 443),
            line("Rp 250.000 M", left = 295, top = 444),
            // Footer
            line("Total", left = 40, top = 490),
            line("Rp 714.000", left = 290, top = 492),
            line("Bayar (Cash)", left = 40, top = 520),
            line("Rp 714.000", left = 290, top = 522),
            line("Kembali", left = 40, top = 550),
            line("Rp 0", left = 330, top = 552),
            line("Powered by Kasir Pintar", left = 120, top = 600)
        )

        val parsed = ReceiptParser.parseDetailed(lines)
        assertTrue("Expected valid receipt, issues=${parsed.issues}", parsed.isValid)
        assertEquals(4, parsed.items.size)
        assertEquals("CAMLOK AMERICAN BLEND RED", parsed.items[0].name)
        assertEquals(133_000L, parsed.items[0].subtotal)
        assertEquals("CAMLOK Surya", parsed.items[1].name)
        assertEquals(2, parsed.items[1].qty)
        assertEquals(266_000L, parsed.items[1].subtotal)
        assertEquals("MIX 3 LA", parsed.items[2].name)
        assertEquals(65_000L, parsed.items[2].subtotal)
        assertEquals("BARACK FLAVOUR MIX", parsed.items[3].name)
        assertEquals(20, parsed.items[3].qty)
        assertEquals(12_500L, parsed.items[3].unitPrice)
        assertEquals(250_000L, parsed.items[3].subtotal)
        assertEquals(714_000L, parsed.total)
        assertEquals(714_000L, parsed.paid)
        assertEquals(0L, parsed.change)
    }

    @Test
    fun testTiltedMixedPrintedAndHandwrittenKasirPintarReceipt() {
        // Simulasi persis nota miring MADUMA TEMBAKAU + tambahan pulpen biru di bawah footer
        val lines = listOf(
            line("MADUMA TEMBAKAU", left = 150, top = 20, right = 340, angle = -2.4f),
            line("jl pakel 19 laweyan", left = 135, top = 50, right = 345, angle = -2.3f),
            line("277039620261212083409", left = 120, top = 76, right = 360),
            line("2026-12-12", left = 45, top = 115, right = 145),
            line("maduma grosirsolo", left = 225, top = 110, right = 420),
            line("08:34:09", left = 45, top = 142, right = 125),
            line("KOH ARI", left = 315, top = 136, right = 405),
            line("No.0-1273", left = 45, top = 168, right = 140),
            line("------------------------------------", left = 45, top = 192, right = 420),
            // Item 1: Rp 87.000 agak naik mendekati BUFFALO KUNING karena struk miring
            line("BUFFALO KUNING", left = 45, top = 218, right = 190, angle = -2.4f),
            line("Rp 87.000", left = 315, top = 223, right = 415, angle = -2.4f),
            line("2 X 43,500", left = 45, top = 246, right = 155, angle = -2.4f),
            // Item 2
            line("CAMLOK mild", left = 45, top = 276, right = 165, angle = -2.4f),
            line("1 X 133,000", left = 45, top = 304, right = 165),
            line("Rp 133.000", left = 310, top = 294, right = 415),
            // Item 3
            line("CAMLOK Surya", left = 45, top = 334, right = 175),
            line("1 X 133,000", left = 45, top = 362, right = 165),
            line("Rp 133.000", left = 310, top = 352, right = 415),
            // Item 4
            line("CAMLOK samsu", left = 45, top = 392, right = 175),
            line("1 X 133,000", left = 45, top = 420, right = 165),
            line("Rp 133.000", left = 310, top = 410, right = 415),
            // Item 5
            line("CENGKEH MANADO ORI", left = 45, top = 450, right = 220),
            line("1 X 230,000", left = 45, top = 478, right = 165),
            line("Rp 230.000", left = 310, top = 468, right = 415),
            // Item 6: mengandung digit merek "8"
            line("FILTER REG ORI 8 (GiR)", left = 45, top = 508, right = 240),
            line("1 X 145,000", left = 45, top = 536, right = 165),
            line("Rp 145.000", left = 310, top = 526, right = 415),
            // Item 7
            line("GR FLAVOUR BLACK COFFE", left = 45, top = 566, right = 245),
            line("1 X 135,000", left = 45, top = 594, right = 165),
            line("Rp 135.000", left = 310, top = 584, right = 415),
            // Item 8
            line("VIOLIN", left = 45, top = 624, right = 120),
            line("1 X 95,000", left = 45, top = 652, right = 155),
            line("Rp 95.000", left = 320, top = 642, right = 415),
            // Separator & Footer (Rp 1.091.000 tertarik mendekati separator di atas Total)
            line("------------------------------------", left = 45, top = 682, right = 300),
            line("Rp 1.091.000", left = 310, top = 686, right = 425),
            line("Total", left = 45, top = 708, right = 110),
            line("Bayar (Cash)", left = 45, top = 738, right = 165),
            line("Rp 1.091.000", left = 310, top = 728, right = 425),
            line("Kembali", left = 45, top = 768, right = 125),
            line("Rp 0", left = 375, top = 758, right = 425),
            line("Link Kritik dan Saran:", left = 95, top = 805, right = 310),
            line("olshopin.com/f/2598479", left = 95, top = 832, right = 320),
            line("Powered by Kasir Pintar", left = 95, top = 858, right = 320),
            line("www.kasirpintar.co.id", left = 95, top = 884, right = 320),
            // Catatan tulisan tangan pulpen biru di bawah footer tercetak
            line("1 kg Camlok Surya", left = 50, top = 928, right = 250, confidence = 0.89f, isHandwritten = true),
            line("133.000", left = 315, top = 926, right = 415, confidence = 0.89f, isHandwritten = true),
            // Grand total tulisan tangan di bawah garis penjumlahan ("--- 1.224.000")
            line("--- 1.224.000", left = 300, top = 965, right = 425, confidence = 0.88f, isHandwritten = true)
        )

        val outcome = ReceiptParser.parseWithDetails(lines)
        val parsed = outcome.parsedReceipt
        val scanned = outcome.scannedItems

        assertTrue("Expected valid receipt, issues=${parsed.issues}", parsed.isValid)
        assertEquals(9, scanned.size)

        assertEquals("BUFFALO KUNING", scanned[0].name)
        assertEquals(2.0, scanned[0].quantity, 0.01)
        assertEquals(87_000.0, scanned[0].totalPrice, 0.01)
        assertFalse(scanned[0].isHandwritten)

        assertEquals("FILTER REG ORI 8 (GiR)", scanned[5].name)
        assertEquals(145_000.0, scanned[5].totalPrice, 0.01)

        assertEquals("GR FLAVOUR BLACK COFFE", scanned[6].name)
        assertEquals(135_000.0, scanned[6].totalPrice, 0.01)

        val handwrittenItem = scanned[8]
        assertEquals("Camlok Surya", handwrittenItem.name)
        assertEquals(1.0, handwrittenItem.quantity, 0.01)
        assertEquals("kg", handwrittenItem.unit)
        assertEquals(133_000.0, handwrittenItem.totalPrice, 0.01)
        assertTrue(handwrittenItem.isHandwritten)
        assertTrue(handwrittenItem.needsReview)

        assertEquals(1_224_000L, parsed.total)
        assertEquals(1_091_000L, parsed.paid)
        assertEquals(0L, parsed.change)
        assertFalse(scanned.any { it.name.contains("olshopin", ignoreCase = true) || it.name.contains("kasirpintar", ignoreCase = true) })
    }

    @Test
    fun testHandwrittenOcrUnitVariantsAndSplitLinesAreFlaggedForReview() {
        val lines = listOf(
            line("TOKO TEMBAKAU", left = 40, top = 20),
            line("VIOLIN", left = 40, top = 70),
            line("1 X 95,000", left = 40, top = 98),
            line("Rp 95.000", left = 300, top = 98),
            line("Total", left = 40, top = 140),
            line("Rp 95.000", left = 300, top = 140),
            line("Bayar", left = 40, top = 170),
            line("Rp 95.000", left = 300, top = 170),
            line("Kembali", left = 40, top = 200),
            line("Rp 0", left = 320, top = 200),
            // Varian OCR tulisan tangan ("l kg", "i kg", "1kq", "1 ky") + baris terpisah ke bawah
            line("l kg Camlok Surya", left = 40, top = 250, right = 230, isHandwritten = true),
            line("133.000", left = 300, top = 282, right = 400, isHandwritten = true),
            line("i kg Camlok Mild 133.000", left = 40, top = 320, right = 400, isHandwritten = true),
            line("1kq Surya 16 310.000", left = 40, top = 355, right = 400, isHandwritten = true),
            line("1 ky Gayam Super 75.000", left = 40, top = 390, right = 400, isHandwritten = true),
            line("Total = 746.000", left = 240, top = 435, right = 405, isHandwritten = true)
        )

        val outcome = ReceiptParser.parseWithDetails(lines)
        val scanned = outcome.scannedItems

        assertTrue("Expected valid receipt, issues=${outcome.parsedReceipt.issues}", outcome.parsedReceipt.isValid)
        assertEquals(5, scanned.size)
        assertEquals(746_000L, outcome.parsedReceipt.total)

        val hwItems = scanned.drop(1)
        assertEquals(listOf("kg", "kg", "kg", "kg"), hwItems.map { it.unit })
        assertTrue(hwItems.all { it.quantity == 1.0 })
        assertTrue(hwItems.all { it.isHandwritten })
        assertTrue(hwItems.all { it.needsReview })
    }

    @Test
    fun testPostFooterNonItemLinesAreSafelyIgnored() {
        val lines = listOf(
            line("VIOLIN 1 X 95.000 Rp 95.000", left = 40, top = 60),
            line("Total Rp 95.000", left = 40, top = 100),
            line("Bayar Rp 100.000", left = 40, top = 130),
            line("Kembali Rp 5.000", left = 40, top = 160),
            line("Telp: 081234567890", left = 40, top = 210),
            line("Point Anda: 1.500", left = 40, top = 240),
            line("Hemat Rp 5.000", left = 40, top = 270),
            line("olshopin.com/f/2598479", left = 40, top = 300),
            line("Transfer BCA 1234567890", left = 40, top = 330)
        )

        val outcome = ReceiptParser.parseWithDetails(lines)
        assertTrue(outcome.parsedReceipt.isValid)
        assertEquals(1, outcome.scannedItems.size)
        assertEquals("VIOLIN", outcome.scannedItems[0].name)
    }

    @Test
    fun testMadumaKasirPintarDecimalReceiptWithOcrNoise() {
        val lines = listOf(
            line("MADUMA TEMBAKAU", left = 150, top = 20, right = 340),
            line("jl pakel 19 laweyan", left = 135, top = 50, right = 345),
            line("277039620261223101611", left = 120, top = 76, right = 360),
            line("2026-12-23", left = 40, top = 112, right = 140),
            line("maduma grosirsolo", left = 220, top = 112, right = 420),
            line("10:16:11", left = 40, top = 138, right = 120),
            line("KOH ARI", left = 310, top = 138, right = 410),
            line("No.0-1342", left = 40, top = 164, right = 140),
            line("------------------------------------", left = 40, top = 190, right = 420),
            line("CAMLOK AMERICAN BLEND RED", left = 40, top = 216, right = 330),
            line("1 X 133,000", left = 40, top = 244, right = 160),
            line("Pp 133.000", left = 310, top = 245, right = 420),
            line("CAMLOK JARUM", left = 40, top = 274, right = 210),
            line("1 X 133,000", left = 40, top = 302, right = 160),
            line("Rp 133.000", left = 310, top = 302, right = 420),
            line("FILTER MILD ORI (GIR)", left = 40, top = 332, right = 270),
            line("1 X 150,000", left = 40, top = 360, right = 160),
            line("R 150.000", left = 310, top = 360, right = 420),
            line("FILTER REG ORI 8 (GIR)", left = 40, top = 390, right = 280),
            line("1 X 145,000", left = 40, top = 418, right = 160),
            line("8p 145.000", left = 310, top = 418, right = 420),
            line("MOLE SIMADU PRIMA", left = 40, top = 448, right = 240),
            line("1 X 55,000", left = 40, top = 476, right = 155),
            line("Kp 55.000", left = 310, top = 476, right = 420),
            line("ROYO BIRU", left = 40, top = 506, right = 170),
            line("1 X 65,000", left = 40, top = 534, right = 155),
            line("Rp 65.000", left = 310, top = 534, right = 420),
            line("TBK ORI DARMAWANGI", left = 40, top = 564, right = 260),
            // Faded leading zero on decimal quantity
            line(".5 X 175,000", left = 40, top = 592, right = 170),
            line("Rp 87.500", left = 310, top = 592, right = 420),
            line("------------------------------------", left = 40, top = 622, right = 420),
            line("Total", left = 40, top = 650, right = 110),
            line("Rp 768.500", left = 300, top = 650, right = 420),
            line("Bayar (Cash)", left = 40, top = 678, right = 165),
            line("Rp 768.500", left = 300, top = 678, right = 420),
            line("Kembali", left = 40, top = 706, right = 120),
            line("Rp 0", left = 360, top = 706, right = 420),
            line("Link Kritik dan Saran:", left = 95, top = 750, right = 310),
            line("olshopin.com/f/2598479", left = 95, top = 776, right = 320),
            line("Powered by Kasir Pintar", left = 95, top = 802, right = 320),
            line("www.kasirpintar.co.id", left = 95, top = 828, right = 320)
        )

        val outcome = ReceiptParser.parseWithDetails(lines)
        assertTrue("Expected valid receipt, issues=${outcome.parsedReceipt.issues}", outcome.parsedReceipt.isValid)
        assertEquals(7, outcome.scannedItems.size)
        assertEquals(768_500L, outcome.parsedReceipt.total)
        assertEquals(768_500L, outcome.parsedReceipt.paid)
        assertEquals(0L, outcome.parsedReceipt.change)

        val lastItem = outcome.scannedItems.last()
        assertEquals("TBK ORI DARMAWANGI", lastItem.name)
        assertEquals(0.5, lastItem.quantity, 0.001)
        assertEquals(175_000.0, lastItem.unitPrice, 0.01)
        assertEquals(87_500.0, lastItem.totalPrice, 0.01)
        assertFalse(lastItem.needsReview)
    }

    @Test
    fun testDecimalMismatchFormatsQtyAccuratelyAndFlagsForReview() {
        val lines = listOf(
            line("TBK ORI DARMAWANGI", left = 40, top = 50),
            line("0.5 X 175,000 Rp 95.000", left = 40, top = 80),
            line("Total Rp 95.000", left = 40, top = 120)
        )

        val outcome = ReceiptParser.parseWithDetails(lines)
        assertFalse(outcome.parsedReceipt.isValid)
        assertTrue(outcome.scannedItems[0].needsReview)
        assertTrue(
            "Expected decimal 0.5 in issue, got ${outcome.parsedReceipt.issues}",
            outcome.parsedReceipt.issues.any { it.contains("0.5 x 175000 != 95000") }
        )
    }

    @Test
    fun testShadowedBavarCashAndFooterTyposAreNeverCountedAsItems() {
        val lines = listOf(
            line("MADUMA TEMBAKAU", left = 150, top = 20, right = 340),
            line("CAMLOK AMERICAN BLEND RED", left = 40, top = 120, right = 330),
            line("1 X 133,000", left = 40, top = 148, right = 160),
            line("Rp 133.000", left = 310, top = 148, right = 420),
            line("CAMLOK JARUM", left = 40, top = 178, right = 210),
            line("1 X 133,000", left = 40, top = 206, right = 160),
            line("Rp 133.000", left = 310, top = 206, right = 420),
            line("FILTER MILD ORI (GIR)", left = 40, top = 236, right = 270),
            line("1 X 150,000", left = 40, top = 264, right = 160),
            line("Rp 150.000", left = 310, top = 264, right = 420),
            line("FILTER REG ORI 8 (GIR)", left = 40, top = 294, right = 280),
            line("1 X 145,000", left = 40, top = 322, right = 160),
            line("Rp 145.000", left = 310, top = 322, right = 420),
            line("MOLE SIMADU PRIMA", left = 40, top = 352, right = 240),
            line("1 X 55,000", left = 40, top = 380, right = 155),
            line("Rp 55.000", left = 310, top = 380, right = 420),
            line("ROYO BIRU", left = 40, top = 410, right = 170),
            line("1 X 65,000", left = 40, top = 438, right = 155),
            line("Rp 65.000", left = 310, top = 438, right = 420),
            line("TBK ORI DARMAWANGI", left = 40, top = 468, right = 260),
            line("0.5 X 175,000", left = 40, top = 496, right = 170),
            line("Rp 87.500", left = 310, top = 496, right = 420),
            // Footer with shadowed OCR glitches including exact screenshot bug "Bavar (Cash)"
            line("Tota1", left = 40, top = 540, right = 110, confidence = 0.72f),
            line("Rp 768.500", left = 300, top = 540, right = 420, confidence = 0.72f),
            line("Bavar (Cash)", left = 40, top = 570, right = 170, confidence = 0.79f, isHandwritten = true),
            line("Rp 768.500", left = 300, top = 570, right = 420, confidence = 0.79f, isHandwritten = true),
            line("Kemba1i", left = 40, top = 600, right = 120, confidence = 0.70f),
            line("Rp 0", left = 360, top = 600, right = 420, confidence = 0.70f)
        )

        val outcome = ReceiptParser.parseWithDetails(lines)
        assertTrue("Expected valid receipt, issues=${outcome.parsedReceipt.issues}", outcome.parsedReceipt.isValid)
        assertEquals(7, outcome.scannedItems.size)
        assertFalse(outcome.scannedItems.any { it.name.contains("bavar", ignoreCase = true) || it.name.contains("cash", ignoreCase = true) })
        assertEquals(768_500L, outcome.parsedReceipt.total)
        assertEquals(768_500L, outcome.parsedReceipt.paid)
        assertEquals(0L, outcome.parsedReceipt.change)
    }

    @Test
    fun testSeverelyGarbledDuplicateTotalLineAfterFooterIsRejected() {
        val lines = listOf(
            line("ROYO BIRU", left = 40, top = 100),
            line("1 X 65,000 Rp 65.000", left = 40, top = 128),
            line("Total Rp 65.000", left = 40, top = 170),
            // Garbled "Bayar" without "(Cash)" matching exact printed total
            line("8vyr Rp 65.000", left = 40, top = 200, confidence = 0.75f, isHandwritten = true),
            // Garbled "(Cash)" even with prefix destroyed
            line("8av4r (Cash) Rp 65.000", left = 40, top = 230, confidence = 0.75f, isHandwritten = true)
        )

        val outcome = ReceiptParser.parseWithDetails(lines)
        assertTrue("Expected valid receipt, issues=${outcome.parsedReceipt.issues}", outcome.parsedReceipt.isValid)
        assertEquals(1, outcome.scannedItems.size)
        assertEquals("ROYO BIRU", outcome.scannedItems[0].name)
        assertEquals(65_000L, outcome.parsedReceipt.total)
        assertEquals(65_000L, outcome.parsedReceipt.paid)
    }
}
