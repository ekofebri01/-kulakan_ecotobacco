package com.aistudio.ecotobacco.kfzqw.scanner.parser

import com.aistudio.ecotobacco.kfzqw.scanner.model.OcrLine
import com.aistudio.ecotobacco.kfzqw.scanner.model.OcrResult
import com.aistudio.ecotobacco.kfzqw.scanner.model.ParsedReceipt
import com.aistudio.ecotobacco.kfzqw.scanner.model.ReceiptItem
import com.aistudio.ecotobacco.kfzqw.scanner.model.ScannedItem
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.math.tan

/**
 * Parser Khusus Struk/Nota Belanja Indonesia.
 * Mendukung:
 * 1. Format Kasir 2-Baris: Baris nama item, diikuti baris "qty [satuan] x harga_satuan Rp subtotal"
 *    (toleran salah baca OCR seperti O/o -> 0, l/I -> 1, Rp -> Ro/Rb).
 * 2. Format 1-Baris: "Nama Produk [Qty] [Satuan] [x] [Harga Satuan] [Total]" maupun "[Qty] [Satuan] [Nama Produk] [Total]".
 * 3. Kompensasi otomatis kemiringan nota (deskew berbasis sudut OCR & kalibrasi kolom harga) serta
 *    perbaikan token harga kanan yang tertarik ke baris atas/bawah saat struk melengkung/miring.
 * 4. Catatan item tulisan tangan tambahan di bawah footer tercetak (mis. "1 kg Camlok Surya 133.000")
 *    beserta pembacaan grand total tulisan tangan yang diperbarui.
 */
object ReceiptParser {

    private const val LOW_CONF = 0.85f

    // Satuan produk & tembakau yang umum di Indonesia
    private val KNOWN_UNITS = listOf(
        "kg", "kilo", "kilogram", "gram", "gr", "g", "ons",
        "slop", "pack", "pak", "bungkus", "bks", "bal", "dus", "karton", "ktn", "box",
        "ikat", "lempeng", "tingwe", "linting", "batang", "roll", "rol",
        "liter", "ltr", "l", "pcs", "pc", "biji", "buah", "unit"
    )

    private val UNIT_OCR_ALIASES = mapOf(
        "kq" to "kg",
        "k9" to "kg",
        "ky" to "kg",
        "ks" to "kg",
        "lq" to "kg",
        "kg." to "kg",
        "0ns" to "ons",
        "pc5" to "pcs",
        "pk" to "pak",
        "bl" to "bal",
        "slp" to "slop",
        "bks." to "bks",
        "gr." to "gr"
    )

    // Angka yang sering menjadi bagian dari nama merek produk (terutama rokok di Indonesia)
    private val KNOWN_BRAND_NUMBERS = setOf(
        "8", "12", "16", "20", "24", "50", "76", "100", "234", "555", "777"
    )

    // Pola baris harga kasir 2-baris:
    // "1 x 133.000   Rp 133.000", "0.5 X 175,000 Rp 87.500", ".5 X 175,000 Pp 87.500 ✓"
    private val TWO_LINE_QTY_ROW = Regex(
        """^((?:[0-9OoIl]+(?:[.,][0-9OoIl]+)?)|(?:[.,][0-9OoIl]+))\s*(?:([a-zA-Z]+)\s*)?[xX×*]\s*(?:(?:R[pobd]|[PK]p|8p|R)\.?\s*)?([0-9OoIlSB.,]+)\s+(?:(?:R[pobd]|[PK]p|8p|R)\.?\s*)?([0-9OoIlSB.,]+)(?:\s+(?:[^\p{Alnum}\s]{1,3}|[vVmMnNrRlI]))?\s*$""",
        RegexOption.IGNORE_CASE
    )

    // Baris kiri yang terpisah saat struk agak miring: "1 X 133,000" atau ".5 X 175,000"
    private val SPLIT_LEFT_QTY_PRICE_ROW = Regex(
        """^((?:[0-9OoIl]+(?:[.,][0-9OoIl]+)?)|(?:[.,][0-9OoIl]+))\s*(?:([a-zA-Z]+)\s*)?[xX×*]\s*(?:(?:R[pobd]|[PK]p|8p|R)\.?\s*)?([0-9OoIlSB.,]+)\s*$""",
        RegexOption.IGNORE_CASE
    )

    // Baris kanan terpisah saat struk agak miring: "Rp 133.000" (+ opsional coretan centang/garis bawah pulpen)
    private val SPLIT_RIGHT_PRICE_ROW = Regex(
        """^[\-_–—=~\s]*(?:(?:R[pobd]|[PK]p|8p|R)\.?\s*)?([0-9OoIlSB.,]+)(?:[\-_–—=~\s]*(?:[^\p{Alnum}\s]{1,3}|[vVmMnNrRlI]))?\s*$""",
        RegexOption.IGNORE_CASE
    )

    // Pola baris footer nota kasir (toleran salah baca OCR thermal: Bayar->Bavar/Bajar/8ayar, Total->Tota1/T0tal, Kembali->Kemba1i)
    private val FOOTER_REGEX = Regex(
        """^(sub\s*t[o0]t[a4][l1i]|gr[a4]nd\s*t[o0]t[a4][l1i]|t[o0]t[a4][l1i]|[b8][a4][yvjg]a[rp1i]|[b8][a4]y[a4]|tun[a4][i1l]|c[a4]sh|kemb[a4][l1i]{1,2}[a4]?n?)\b""",
        RegexOption.IGNORE_CASE
    )

    // Pola metode bayar dalam tanda kurung / kata kunci pembayaran pada baris footer
    private val PAYMENT_FOOTER_HINT_REGEX = Regex(
        """\((?:cash|tunai|debit|kredit|credit|qris|transfer|edc|gopay|ovo|dana|shopeepay|bca|bri|bni|mandiri)\)|\b(?:bayar|bavar|bajar|baya|tunai|cash|kembali|kembalian|change)\b""",
        RegexOption.IGNORE_CASE
    )

    // Regex pola pemisah dekoratif (garis putus-putus atau strip pada nota, termasuk titik/koma acak)
    private val SEPARATOR_REGEX = Regex("""^[\-–—−=_*.#~,:·•\s]{3,}$""")

    // Regex kata kunci summary / transaksi non-item (toleran salah baca OCR)
    private val SUMMARY_ROW_REGEX = Regex(
        "^(T[O0]T[A4][L1I]|GR[A4]ND\\s+T[O0]T[A4][L1I]|SUBT[O0]T[A4][L1I]|SUB\\s+T[O0]T[A4][L1I]|JUMLAH\\s+TOTAL|JUMLAH|TUN[A4][I1L]|C[A4]SH|[B8][A4][YVJG]A[RP1I]|[B8][A4]Y[A4]|KEMB[A4][L1I]{1,2}[A4]?N?|CHANGE|DISKON|DISCOUNT|POTONGAN|TAX|PAJAK|PPN|PB1|PEMBULATAN|DEBIT|KREDIT|CREDIT|TRANSFER|QRIS|VOUCHER)(\\s*[:=\\-.(]|\\s+\\d|\\s*R[pobd]|\\s*$)",
        RegexOption.IGNORE_CASE
    )

    // Regex header kolom tabel
    private val TABLE_HEADER_ITEM_WORDS = setOf("NAMA", "ITEM", "ITEMS", "BARANG", "PRODUK", "DESKRIPSI", "URAIAN")
    private val TABLE_HEADER_METRIC_WORDS = setOf("HARGA", "PRICE", "JUMLAH", "QTY", "KUANTITAS", "TOTAL", "SUBTOTAL")

    // Kata penanda informasi toko / footer receipt
    private val FOOTER_METADATA_PATTERNS = listOf(
        "TERIMA KASIH", "TERIMAKASIH", "THANK YOU", "SELAMAT DATANG", "SELAMAT BELANJA",
        "NO.NOTA", "NO. NOTA", "NO.FAKTUR", "NO FAKTUR", "NO.STRUK", "INVOICE",
        "NPWP", "TELP:", "TELP.", "TLP:", "WA:", "WHATSAPP", "KASIR:", "KASIR :", "CASHIER", "OPERATOR",
        "POWERED BY", "LINK KRITIK", "KRITIK DAN SARAN", "WWW.", "HTTP://", "HTTPS://", ".CO.ID", ".COM/"
    )

    private val POST_FOOTER_NON_ITEM_WORDS = listOf(
        "POIN", "POINT", "SALDO", "MEMBER", "HEMAT", "REKENING", "NO REK", "BCA", "BRI", "BNI", "MANDIRI",
        "INSTAGRAM", "FACEBOOK", "TIKTOK", "TWITTER", "SHOPEE", "TOKOPEDIA", "BUKALAPAK", "LAZADA",
        "CATATAN", "KETERANGAN", "ALAMAT", "JL.", "JLN.", "GARANSI", "RETUR", "COMPLAIN", "KOMPLAIN",
        "SARAN", "KRITIK", "FOLLOW", "KUNJUNGI", "SILAKAN", "HARAP", "PERIKSA", "BARANG YANG SUDAH"
    )

    private val DOMAIN_REGEX = Regex("""\b[a-z0-9-]+\.(?:com|co\.id|id|net|org|io|xyz)\b""", RegexOption.IGNORE_CASE)
    private val RECEIPT_NUMBER_ROW_REGEX = Regex("""^NO[.:#\s-]*[A-Z0-9]+[-/][A-Z0-9-]+$""", RegexOption.IGNORE_CASE)
    private val DATE_LINE_REGEX = Regex("""\b(\d{4}[-/]\d{1,2}[-/]\d{1,2}|\d{1,2}[-/]\d{1,2}[-/]\d{2,4})\b""")
    private val TIME_LINE_REGEX = Regex("""\b\d{1,2}:\d{2}(:\d{2})?\b""")
    private val LONG_CODE_ONLY_REGEX = Regex("""^\d{8,}$""")
    private val LEADING_INDEX_REGEX = Regex("""^\d{1,2}[.)]$""")

    // ---------- 1. Susun ulang baris dari koordinat (dengan deskew otomatis) ----------

    fun groupIntoRows(lines: List<OcrLine>): List<List<OcrLine>> = groupLinesIntoRows(lines)

    private fun lineCenterY(line: OcrLine): Double = (line.top + line.bottom) / 2.0
    private fun lineCenterX(line: OcrLine): Double = (line.left + line.right) / 2.0
    private fun lineHeight(line: OcrLine): Int = maxOf(1, line.bottom - line.top)

    private fun estimateSkewSlope(lines: List<OcrLine>): Double {
        if (lines.size < 2) return 0.0

        // Sumber 1: Sudut kemiringan eksplisit dari ML Kit cornerPoints
        val angleSlopes = lines.mapNotNull { line ->
            val w = line.right - line.left
            if (w >= 40 && abs(line.angle) in 0.6f..25f) {
                tan(Math.toRadians(line.angle.toDouble()))
            } else {
                null
            }
        }
        if (angleSlopes.size >= 2) {
            val sorted = angleSlopes.sorted()
            return sorted[sorted.size / 2].coerceIn(-0.45, 0.45)
        }

        // Sumber 2: Kalibrasi matematis pasangan kiri "qty x harga" <-> kanan "Rp subtotal"
        val avgH = lines.map { lineHeight(it) }.average().coerceAtLeast(14.0)
        val leftCandidates = lines.mapNotNull { line ->
            val txt = normalizeRowText(line.text)
            val m = SPLIT_LEFT_QTY_PRICE_ROW.find(txt) ?: return@mapNotNull null
            val qty = toOcrQuantity(m.groupValues[1]) ?: return@mapNotNull null
            val unitPrice = toAmount(m.groupValues[3]) ?: return@mapNotNull null
            if (qty <= 0.0) return@mapNotNull null
            Triple(line, (qty * unitPrice).roundToLong(), txt)
        }
        val rightCandidates = lines.mapNotNull { line ->
            val txt = normalizeRowText(line.text)
            val m = SPLIT_RIGHT_PRICE_ROW.find(txt) ?: return@mapNotNull null
            val amt = toAmount(m.groupValues[1]) ?: return@mapNotNull null
            line to amt
        }

        val pairSlopes = mutableListOf<Double>()
        for ((leftLine, expectedSub, _) in leftCandidates) {
            val leftY = lineCenterY(leftLine)
            val leftX = lineCenterX(leftLine)
            val match = rightCandidates
                .filter { (rightLine, amt) ->
                    rightLine.left >= leftLine.right - 10 &&
                        (lineCenterX(rightLine) - leftX) >= 40.0 &&
                        abs(lineCenterY(rightLine) - leftY) <= maxOf(34.0, avgH * 2.4) &&
                        abs(expectedSub - amt) <= maxOf(100L, (expectedSub * 0.03).toLong())
                }
                .minByOrNull { (rightLine, _) -> abs(lineCenterY(rightLine) - leftY) }

            if (match != null) {
                val (rightLine, _) = match
                val dx = lineCenterX(rightLine) - leftX
                val dy = lineCenterY(rightLine) - leftY
                val slope = dy / dx
                if (abs(slope) <= 0.45) {
                    pairSlopes.add(slope)
                }
            }
        }

        if (pairSlopes.size >= 2) {
            val sorted = pairSlopes.sorted()
            val medianSlope = sorted[sorted.size / 2]
            return if (abs(medianSlope) >= 0.012) medianSlope else 0.0
        }
        return 0.0
    }

    fun groupLinesIntoRows(lines: List<OcrLine>): List<List<OcrLine>> {
        if (lines.isEmpty()) return emptyList()

        val slope = estimateSkewSlope(lines)
        fun deskewedY(line: OcrLine): Double = lineCenterY(line) - slope * lineCenterX(line)

        val sorted = lines.sortedBy { deskewedY(it) }
        val rows = mutableListOf<MutableList<OcrLine>>()

        for (line in sorted) {
            val lineY = deskewedY(line)

            var bestRow: MutableList<OcrLine>? = null
            var minDiff = Double.MAX_VALUE

            for (row in rows) {
                val rowAvgHeight = row.map { lineHeight(it) }.average()
                val rowY = row.map { deskewedY(it) }.average()
                val diff = abs(rowY - lineY)

                // Toleransi adaptif: 65% dari tinggi baris
                val dynamicTolerance = maxOf(10.0, rowAvgHeight * 0.65)

                if (diff <= dynamicTolerance && diff < minDiff) {
                    minDiff = diff
                    bestRow = row
                }
            }

            if (bestRow != null) {
                bestRow.add(line)
            } else {
                rows.add(mutableListOf(line))
            }
        }

        val orderedRows = rows
            .sortedBy { row -> row.map { deskewedY(it) }.average() }
            .map { row -> row.sortedBy { it.left }.toMutableList() }
            .toMutableList()

        // Post-pass 1: Kembalikan token harga kanan yang sempat tertarik ke baris nama/garis pemisah di atasnya
        repairStolenRightPrices(orderedRows)

        // Post-pass 2: Gabungkan baris "qty x harga" di kiri dengan "Rp subtotal" terpisah di kanan
        var idx = 0
        while (idx < orderedRows.size) {
            val current = orderedRows[idx]
            val currentText = normalizeRowText(rowText(current))
            val leftMatch = SPLIT_LEFT_QTY_PRICE_ROW.find(currentText)
            if (leftMatch != null) {
                val currentY = current.map { deskewedY(it) }.average()
                val currentAvgH = current.map { lineHeight(it) }.average()
                val currentMaxRight = current.maxOf { it.right }
                val qty = toOcrQuantity(leftMatch.groupValues[1])
                val unitPrice = toAmount(leftMatch.groupValues[3])
                val expectedSub = if (qty != null && unitPrice != null) (qty * unitPrice).roundToLong() else null

                val candidates = listOf(idx + 1, idx - 1).filter { adj ->
                    if (adj !in orderedRows.indices) return@filter false
                    val adjRow = orderedRows[adj]
                    val adjText = normalizeRowText(rowText(adjRow))
                    if (!SPLIT_RIGHT_PRICE_ROW.matches(adjText)) return@filter false
                    val adjMinLeft = adjRow.minOf { it.left }
                    val adjY = adjRow.map { deskewedY(it) }.average()
                    adjMinLeft >= currentMaxRight - 10 && abs(adjY - currentY) <= maxOf(22.0, currentAvgH * 1.65)
                }

                val candidateIdx = if (candidates.size > 1 && expectedSub != null) {
                    candidates.firstOrNull { adj ->
                        val amt = toAmount(rowText(orderedRows[adj]))
                        amt != null && abs(expectedSub - amt) <= maxOf(100L, (expectedSub * 0.03).toLong())
                    } ?: candidates.first()
                } else {
                    candidates.firstOrNull()
                }

                if (candidateIdx != null) {
                    current.addAll(orderedRows[candidateIdx])
                    current.sortBy { it.left }
                    orderedRows.removeAt(candidateIdx)
                    if (candidateIdx < idx) idx--
                }
            }
            idx++
        }

        return orderedRows
    }

    private fun repairStolenRightPrices(orderedRows: MutableList<MutableList<OcrLine>>) {
        var idx = 0
        while (idx < orderedRows.size) {
            val row = orderedRows[idx]
            if (row.size >= 2) {
                val tailLine = row.last()
                val tailText = normalizeRowText(tailLine.text)
                val rightMatch = SPLIT_RIGHT_PRICE_ROW.find(tailText)
                val tailAmount = rightMatch?.let { toAmount(it.groupValues[1]) }
                val fullText = normalizeRowText(rowText(row))
                val prefixText = normalizeRowText(row.dropLast(1).joinToString(" ") { it.text.trim() })

                if (rightMatch != null && tailAmount != null &&
                    !TWO_LINE_QTY_ROW.matches(fullText) &&
                    !SPLIT_LEFT_QTY_PRICE_ROW.matches(fullText)
                ) {
                    // Kasus A: Garis pemisah "-------- Rp 1.091.000" menarik harga milik baris Footer ("Total") tepat di bawahnya
                    if (SEPARATOR_REGEX.matches(prefixText) && idx + 1 < orderedRows.size) {
                        val nextRow = orderedRows[idx + 1]
                        val nextText = normalizeRowText(rowText(nextRow))
                        if (FOOTER_REGEX.containsMatchIn(nextText) && lastAmount(nextText) == null) {
                            row.removeAt(row.lastIndex)
                            nextRow.add(tailLine)
                            nextRow.sortBy { it.left }
                            idx++
                            continue
                        }
                    }

                    // Kasus B: Baris nama item ("BUFFALO KUNING Rp 87.000") menarik subtotal dari "2 X 43,500" di baris tetangga
                    val prefixIsTextHeader = !FOOTER_REGEX.containsMatchIn(prefixText) &&
                        !SUMMARY_ROW_REGEX.containsMatchIn(prefixText.uppercase()) &&
                        !SPLIT_LEFT_QTY_PRICE_ROW.matches(prefixText)
                    if (prefixIsTextHeader) {
                        val targetIdx = listOf(idx + 1, idx - 1).firstOrNull { adj ->
                            if (adj !in orderedRows.indices) return@firstOrNull false
                            val adjRow = orderedRows[adj]
                            val adjText = normalizeRowText(rowText(adjRow))
                            val leftMatch = SPLIT_LEFT_QTY_PRICE_ROW.find(adjText) ?: return@firstOrNull false
                            val qty = toOcrQuantity(leftMatch.groupValues[1]) ?: return@firstOrNull false
                            val unitPrice = toAmount(leftMatch.groupValues[3]) ?: return@firstOrNull false
                            val expectedSub = (qty * unitPrice).roundToLong()
                            val adjMaxRight = adjRow.maxOf { it.right }
                            tailLine.left >= adjMaxRight - 10 &&
                                abs(expectedSub - tailAmount) <= maxOf(100L, (expectedSub * 0.03).toLong())
                        }
                        if (targetIdx != null) {
                            row.removeAt(row.lastIndex)
                            orderedRows[targetIdx].add(tailLine)
                            orderedRows[targetIdx].sortBy { it.left }
                        }
                    }
                }
            }
            idx++
        }
    }

    fun rowText(row: List<OcrLine>): String =
        normalizeRowText(row.joinToString(" ") { it.text.trim() }.replace(Regex("\\s+"), " ").trim())

    private fun normalizeRowText(text: String): String {
        return text
            // Gabungkan pemisah ribuan yang terputus spasi oleh OCR: "133 .000" atau "133. 000"
            .replace(Regex("""\b(\d{1,3})\s+([.,]\d{3})\b"""), "$1$2")
            .replace(Regex("""\b(\d{1,3}[.,])\s+(\d{3})\b"""), "$1$2")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    // ---------- 2. Normalisasi angka ----------

    private fun normalizeConfusableDigits(raw: String): String {
        if (!raw.any { it.isDigit() }) return raw
        return raw
            .replace('O', '0').replace('o', '0')
            .replace('l', '1').replace('I', '1')
            .replace('S', '5').replace('s', '5')
            .replace('B', '8')
    }

    private fun normalizeUnitOcrQtyNumber(raw: String): Double? {
        val cleaned = raw
            .trim()
            .replace('O', '0').replace('o', '0')
            .replace('l', '1').replace('I', '1').replace('i', '1').replace('!', '1').replace('|', '1')
            .replace(',', '.')
        return cleaned.toDoubleOrNull()
    }

    /**
     * "Rp 1.545.000" / "133.000" / "1l3.OOO" -> Long. Null kalau tidak ada digit sama sekali (kecuali requireDigit = false).
     */
    fun toAmount(raw: String, requireDigit: Boolean = true): Long? {
        if (requireDigit && raw.none { it.isDigit() }) return null
        val cleaned = normalizeConfusableDigits(
            raw.trim()
                .replace(Regex("^(?i)(?:r[pobd]|[pk]p|8p)\\.?\\s*"), "")
                .replace(Regex("^(?i)r(?=\\s|\\d)\\.?\\s*"), "")
                .replace(Regex("[.,]00$"), "")
        ).replace(Regex("[^0-9]"), "")
        return cleaned.toLongOrNull()
    }

    private fun toOcrQuantity(raw: String): Double? {
        val replaced = raw
            .trim()
            .replace('O', '0').replace('o', '0')
            .replace('l', '1').replace('I', '1')
            .replace(',', '.')
        val cleaned = if (replaced.startsWith(".")) "0$replaced" else replaced
        return cleaned.toDoubleOrNull()
    }

    private fun formatQtyForMessage(qty: Double): String {
        return if (qty % 1.0 == 0.0) {
            qty.toLong().toString()
        } else {
            qty.toBigDecimal().stripTrailingZeros().toPlainString()
        }
    }

    private fun lastAmount(text: String): Long? =
        text.split(Regex("\\s+"))
            .lastOrNull { tok -> tok.any { it.isDigit() } }
            ?.let { toAmount(it) }

    // ---------- 3. Parse Lengkap + Validasi Matematis ----------

    /**
     * API utama yang dipakai ReceiptScannerManager & test (mengembalikan List<ScannedItem>).
     */
    fun parse(result: OcrResult): List<ScannedItem> {
        return parseInternal(result.lines).scannedItems
    }

    /**
     * API terstruktur seperti ParsedReceipt (memuat total, bayar, kembali, dan issues validasi).
     */
    fun parseDetailed(lines: List<OcrLine>): ParsedReceipt {
        return parseInternal(lines).parsedReceipt
    }

    /**
     * Single-pass API yang mengembalikan daftar ScannedItem sekaligus ParsedReceipt dalam satu kali proses.
     */
    fun parseWithDetails(lines: List<OcrLine>): ReceiptParseOutcome {
        return parseInternal(lines)
    }

    data class ReceiptParseOutcome(
        val scannedItems: List<ScannedItem>,
        val parsedReceipt: ParsedReceipt
    )

    private fun parseInternal(lines: List<OcrLine>): ReceiptParseOutcome {
        val rows = groupLinesIntoRows(lines)
        val scannedItems = mutableListOf<ScannedItem>()
        val receiptItems = mutableListOf<ReceiptItem>()
        val postFooterItems = mutableListOf<ScannedItem>()
        val postFooterStandaloneAmounts = mutableListOf<Long>()
        val issues = mutableListOf<String>()

        var subtotalFromFooter: Long? = null
        var printedFooterTotal: Long? = null
        var revisedFooterTotal: Long? = null
        var paid: Long? = null
        var change: Long? = null

        var prevNameText: String? = null
        var prevNameConf: Float? = null
        var prevNameHandwritten = false
        var inFooter = false

        var rowIndex = 0
        while (rowIndex < rows.size) {
            val row = rows[rowIndex]
            val text = rowText(row)
            if (text.isBlank() || SEPARATOR_REGEX.matches(text)) {
                rowIndex++
                continue
            }

            val rowConfMin = row.mapNotNull { it.confidence }.minOrNull()
            val rowConfAvg = row.mapNotNull { it.confidence }.takeIf { it.isNotEmpty() }?.average()?.toFloat() ?: 0.85f
            val rowHasHandwriting = row.any { it.isHandwritten }

            // Cek footer transaksi terlebih dahulu (Total / Subtotal / Bayar / Bavar / Kembali)
            val footerMatch = FOOTER_REGEX.find(text)
            val footerKind = matchFooterKind(footerMatch?.groupValues?.get(1))
            if (footerMatch != null && footerKind != null) {
                inFooter = true
                prevNameText = null
                prevNameConf = null
                prevNameHandwritten = false
                val amount = lastAmount(text.substring(footerMatch.value.length))
                when (footerKind) {
                    "subtotal" -> if (subtotalFromFooter == null) subtotalFromFooter = amount
                    "total" -> {
                        if (printedFooterTotal == null && paid == null && postFooterItems.isEmpty()) {
                            printedFooterTotal = amount
                        } else if (amount != null) {
                            revisedFooterTotal = amount
                        }
                    }
                    "bayar" -> paid = amount ?: paid
                    "kembali" -> change = amount ?: change
                }
                rowIndex++
                continue
            }

            // Tangani baris pembayaran bertanda kurung meski kata depannya rusak parah (mis. "8av4r (Cash) Rp 768.500")
            if (PAYMENT_FOOTER_HINT_REGEX.containsMatchIn(text)) {
                inFooter = true
                prevNameText = null
                prevNameConf = null
                prevNameHandwritten = false
                val amt = lastAmount(text)
                if (amt != null && (text.contains("cash", ignoreCase = true) || text.contains("tunai", ignoreCase = true) || text.contains("qris", ignoreCase = true) || text.contains("transfer", ignoreCase = true) || text.contains("debit", ignoreCase = true))) {
                    paid = amt
                }
                rowIndex++
                continue
            }

            // Abaikan baris metadata, ringkasan, atau header kolom tabel
            if (shouldIgnoreNonFooterMetadata(text) || (inFooter && isPostFooterNonItemText(text))) {
                prevNameText = null
                prevNameConf = null
                prevNameHandwritten = false
                rowIndex++
                continue
            }

            if (inFooter) {
                if (SUMMARY_ROW_REGEX.containsMatchIn(text.uppercase())) {
                    prevNameText = null
                    prevNameConf = null
                    prevNameHandwritten = false
                    rowIndex++
                    continue
                }

                // Cek angka standalone di bawah footer (mis. grand total tulisan tangan "1.224.000" atau "--- 1.224.000")
                val standalonePrice = SPLIT_RIGHT_PRICE_ROW.find(text)?.let { toAmount(it.groupValues[1]) }
                if (standalonePrice != null && standalonePrice >= 1000L && text.none { it.isLetter() && it !in setOf('R', 'r', 'p', 'P', 'o', 'O', 'b', 'B', 'd', 'D', 'v', 'V', 'm', 'M', 'n', 'N') }) {
                    postFooterStandaloneAmounts += standalonePrice
                    rowIndex++
                    continue
                }

                // Coba baca catatan tambahan 2-baris setelah footer
                val twoLineMatchPost = TWO_LINE_QTY_ROW.find(text)
                if (twoLineMatchPost != null && !prevNameText.isNullOrBlank()) {
                    val item = parseTwoLineItem(
                        name = prevNameText!!,
                        prevNameConf = prevNameConf,
                        rowConfMin = rowConfMin,
                        rowConfAvg = rowConfAvg,
                        match = twoLineMatchPost,
                        rawText = text,
                        issues = issues,
                        isHandwritten = true
                    )
                    if (item != null && isValidPostFooterItem(item.first, "$prevNameText $text")) {
                        val flagged = markHandwrittenForReview(item.first)
                        scannedItems += flagged
                        receiptItems += item.second.copy(lowConfidence = true)
                        postFooterItems += flagged
                    }
                    prevNameText = null
                    prevNameConf = null
                    prevNameHandwritten = false
                    rowIndex++
                    continue
                }

                // Coba gabungkan jika item tulisan tangan terpisah antara nama ("1 kg Camlok Surya") dan nominal kanan ("133.000")
                var candidateRow = row
                var candidateText = text
                var consumedNext = false
                val directItem = parseRowToScannedItem(row, text)
                if (directItem == null && text.any { it.isLetter() } && rowIndex + 1 < rows.size) {
                    val nextRow = rows[rowIndex + 1]
                    val nextText = rowText(nextRow)
                    val nextStandalone = SPLIT_RIGHT_PRICE_ROW.find(nextText)?.let { toAmount(it.groupValues[1]) }
                    if (nextStandalone != null && nextStandalone >= 1000L) {
                        val combinedText = "$text $nextText"
                        val combinedRow = (row + nextRow).sortedBy { it.left }
                        val combinedItem = parseRowToScannedItem(combinedRow, combinedText)
                        if (combinedItem != null && isValidPostFooterItem(combinedItem, combinedText)) {
                            candidateRow = combinedRow
                            candidateText = combinedText
                            consumedNext = true
                        }
                    }
                }

                val resolvedPostItem = directItem ?: if (consumedNext) parseRowToScannedItem(candidateRow, candidateText) else null
                val currentPreFooterSum = scannedItems.sumOf { it.totalPrice.roundToLong() } - postFooterItems.sumOf { it.totalPrice.roundToLong() }
                val isDuplicateOfFooterTotal = resolvedPostItem != null &&
                    printedFooterTotal != null &&
                    abs(currentPreFooterSum - printedFooterTotal!!) <= 100L &&
                    abs(resolvedPostItem.totalPrice.roundToLong() - printedFooterTotal!!) <= 100L &&
                    resolvedPostItem.unit.equals("unit", ignoreCase = true) &&
                    !candidateText.contains(" x ", ignoreCase = true) &&
                    !candidateText.contains("×") &&
                    !candidateText.contains("*")

                if (resolvedPostItem != null && !isDuplicateOfFooterTotal && isValidPostFooterItem(resolvedPostItem, candidateText)) {
                    val flaggedItem = markHandwrittenForReview(resolvedPostItem)
                    scannedItems += flaggedItem
                    receiptItems += ReceiptItem(
                        name = flaggedItem.name,
                        qty = flaggedItem.quantity.toInt().coerceAtLeast(1),
                        unitPrice = flaggedItem.unitPrice.roundToLong(),
                        subtotal = flaggedItem.totalPrice.roundToLong(),
                        lowConfidence = true
                    )
                    postFooterItems += flaggedItem
                    prevNameText = null
                    prevNameConf = null
                    prevNameHandwritten = false
                    if (consumedNext) rowIndex++
                } else if (isDuplicateOfFooterTotal) {
                    // Kemungkinan baris pembayaran/total yang salah terbaca OCR (mis. "Bavar (Cash) Rp 768.500")
                    if (paid == null) paid = printedFooterTotal
                    prevNameText = null
                    prevNameConf = null
                    prevNameHandwritten = false
                    if (consumedNext) rowIndex++
                } else if (!shouldIgnoreRow(text) && !isPostFooterNonItemText(text) && text.count { it.isLetter() } >= 2) {
                    prevNameText = text
                    prevNameConf = rowConfMin ?: rowConfAvg
                    prevNameHandwritten = rowHasHandwriting || true
                } else {
                    prevNameText = null
                    prevNameConf = null
                    prevNameHandwritten = false
                }

                rowIndex++
                continue
            }

            // 1) Coba cocokkan pola kasir 2-baris: baris ini "1 x 133.000 Rp 133.000" untuk nama di baris sebelumnya
            val twoLineMatch = TWO_LINE_QTY_ROW.find(text)
            if (twoLineMatch != null) {
                val parsedPair = parseTwoLineItem(
                    name = prevNameText,
                    prevNameConf = prevNameConf,
                    rowConfMin = rowConfMin,
                    rowConfAvg = rowConfAvg,
                    match = twoLineMatch,
                    rawText = text,
                    issues = issues,
                    isHandwritten = rowHasHandwriting || prevNameHandwritten
                )
                if (parsedPair != null) {
                    scannedItems += parsedPair.first
                    receiptItems += parsedPair.second
                }
                prevNameText = null
                prevNameConf = null
                prevNameHandwritten = false
                rowIndex++
                continue
            }

            // Fallback: baris qty x harga tanpa subtotal kanan (mis. tepi kanan terpotong)
            val leftSplitMatch = SPLIT_LEFT_QTY_PRICE_ROW.find(text)
            if (leftSplitMatch != null && !prevNameText.isNullOrBlank()) {
                val qty = toOcrQuantity(leftSplitMatch.groupValues[1])
                val matchedUnit = matchKnownUnit(leftSplitMatch.groupValues[2].takeIf { it.isNotBlank() })
                val unitPrice = toAmount(leftSplitMatch.groupValues[3])
                if (qty != null && qty > 0.0 && unitPrice != null && unitPrice > 0L) {
                    val sub = (qty * unitPrice).roundToLong()
                    val effectiveConf = listOfNotNull(rowConfAvg, prevNameConf).minOrNull() ?: rowConfAvg
                    val isHw = rowHasHandwriting || prevNameHandwritten
                    scannedItems += ScannedItem(
                        name = prevNameText!!,
                        quantity = qty,
                        unit = matchedUnit ?: "unit",
                        unitPrice = unitPrice.toDouble(),
                        totalPrice = sub.toDouble(),
                        needsReview = true,
                        reviewReason = "Subtotal kanan tidak terbaca, dihitung dari qty × harga satuan",
                        confidence = effectiveConf,
                        isHandwritten = isHw
                    )
                    receiptItems += ReceiptItem(
                        name = prevNameText!!,
                        qty = qty.toInt().coerceAtLeast(1),
                        unitPrice = unitPrice,
                        subtotal = sub,
                        lowConfidence = true
                    )
                }
                prevNameText = null
                prevNameConf = null
                prevNameHandwritten = false
                rowIndex++
                continue
            }

            // 2) Jika baris berikutnya cocok dengan pola harga 2-baris ("1 x 133.000 Rp 133.000"),
            //    perlakukan baris ini sebagai nama item (bukan item 1-baris, walau nama berakhiran angka seperti "SURYA 16").
            val nextRowText = rows.getOrNull(rowIndex + 1)?.let { rowText(it) }
            val nextIsTwoLineQty = nextRowText != null && (
                TWO_LINE_QTY_ROW.containsMatchIn(nextRowText) ||
                    SPLIT_LEFT_QTY_PRICE_ROW.matches(nextRowText)
                )

            val oneLineItem = if (!nextIsTwoLineQty) parseRowToScannedItem(row, text) else null
            if (oneLineItem != null) {
                val resolvedOneLine = if (rowHasHandwriting && !oneLineItem.isHandwritten) {
                    markHandwrittenForReview(oneLineItem)
                } else {
                    oneLineItem
                }
                scannedItems += resolvedOneLine
                receiptItems += ReceiptItem(
                    name = resolvedOneLine.name,
                    qty = resolvedOneLine.quantity.toInt().coerceAtLeast(1),
                    unitPrice = resolvedOneLine.unitPrice.roundToLong(),
                    subtotal = resolvedOneLine.totalPrice.roundToLong(),
                    lowConfidence = (rowConfMin ?: 1f) < LOW_CONF || resolvedOneLine.needsReview
                )
                prevNameText = null
                prevNameConf = null
                prevNameHandwritten = false
            } else {
                // Simpan kandidat nama item untuk format nota 2-baris
                if (!shouldIgnoreRow(text)) {
                    prevNameText = text
                    prevNameConf = rowConfMin ?: rowConfAvg
                    prevNameHandwritten = rowHasHandwriting
                } else {
                    prevNameText = null
                    prevNameConf = null
                    prevNameHandwritten = false
                }
            }

            rowIndex++
        }

        val printedTotal = printedFooterTotal ?: subtotalFromFooter
        val allSum = scannedItems.sumOf { it.totalPrice.roundToLong() }
        val postFooterSum = postFooterItems.sumOf { it.totalPrice.roundToLong() }
        val printedSum = allSum - postFooterSum

        // Gunakan grand total tulisan tangan di bawah footer bila cocok dengan total akhir semua item
        val revisedPostTotal = if (postFooterItems.isNotEmpty()) {
            val allPostCandidates = buildList {
                addAll(postFooterStandaloneAmounts)
                if (revisedFooterTotal != null) add(revisedFooterTotal)
            }
            allPostCandidates.firstOrNull { amt -> abs(amt - allSum) <= 100L }
                ?: if (printedTotal != null && abs(printedSum - printedTotal) <= 100L) allSum else null
        } else {
            revisedFooterTotal
        }
        val effectiveTotal = revisedPostTotal ?: printedTotal

        // Validasi matematis tingkat nota
        if (effectiveTotal == null) {
            issues += "Total tidak terbaca"
        } else if (abs(allSum - effectiveTotal) > 100L) {
            issues += "Jumlah item $allSum != total $effectiveTotal"
        }

        val paymentTargetTotal = if (postFooterItems.isNotEmpty()) printedTotal else effectiveTotal
        if (paid != null && change != null && paymentTargetTotal != null && abs((paid - change) - paymentTargetTotal) > 100L) {
            issues += "Bayar $paid - kembali $change != total $paymentTargetTotal"
        }

        val parsedReceipt = ParsedReceipt(
            items = receiptItems,
            total = effectiveTotal,
            paid = paid,
            change = change,
            issues = issues
        )

        return ReceiptParseOutcome(
            scannedItems = scannedItems,
            parsedReceipt = parsedReceipt
        )
    }

    private fun parseTwoLineItem(
        name: String?,
        prevNameConf: Float?,
        rowConfMin: Float?,
        rowConfAvg: Float,
        match: MatchResult,
        rawText: String,
        issues: MutableList<String>,
        isHandwritten: Boolean = false
    ): Pair<ScannedItem, ReceiptItem>? {
        val rawQty = match.groupValues[1]
        val rawUnit = match.groupValues[2].takeIf { it.isNotBlank() }
        val rawUnitPrice = match.groupValues[3]
        val rawSubtotal = match.groupValues[4]

        val qty = toOcrQuantity(rawQty)
        val matchedUnit = matchKnownUnit(rawUnit)
        val unitPrice = toAmount(rawUnitPrice)
        val sub = toAmount(rawSubtotal)

        if (qty == null || qty <= 0.0 || unitPrice == null || sub == null) {
            issues += "Angka tidak terbaca: \"$rawText\""
            return null
        }
        if (name.isNullOrBlank()) {
            issues += "Baris harga tanpa nama item: \"$rawText\""
            return null
        }
        if (rawUnit != null && matchedUnit == null) {
            issues += "Satuan tidak dikenal pada baris harga: \"$rawText\""
            return null
        }

        val low = (rowConfMin ?: 1f) < LOW_CONF || (prevNameConf ?: 1f) < LOW_CONF
        val expectedSub = (qty * unitPrice).roundToLong()
        val mathMismatch = abs(expectedSub - sub) > maxOf(100L, (expectedSub * 0.03).toLong())
        val effectiveConf = listOfNotNull(rowConfAvg, prevNameConf).minOrNull() ?: rowConfAvg

        val reasons = mutableListOf<String>()
        if (isHandwritten) reasons += "Catatan tulisan tangan"
        if (low) reasons += "Confidence OCR rendah (${(effectiveConf * 100).toInt()}%)"
        if (mathMismatch) {
            val formattedQty = formatQtyForMessage(qty)
            reasons += "$name: $formattedQty x $unitPrice != $sub"
            issues += "$name: $formattedQty x $unitPrice != $sub"
        }

        val scanned = ScannedItem(
            name = name,
            quantity = qty,
            unit = matchedUnit ?: "unit",
            unitPrice = unitPrice.toDouble(),
            totalPrice = sub.toDouble(),
            needsReview = low || mathMismatch || isHandwritten,
            reviewReason = reasons.takeIf { it.isNotEmpty() }?.joinToString("; "),
            confidence = effectiveConf,
            isHandwritten = isHandwritten
        )
        val receiptItem = ReceiptItem(
            name = name,
            qty = qty.toInt().coerceAtLeast(1),
            unitPrice = unitPrice,
            subtotal = sub,
            lowConfidence = low || mathMismatch || isHandwritten
        )
        return scanned to receiptItem
    }

    private fun markHandwrittenForReview(item: ScannedItem): ScannedItem {
        val hwNote = "Catatan tulisan tangan — mohon cek ulang"
        val combinedReason = listOfNotNull(hwNote, item.reviewReason)
            .distinct()
            .joinToString("; ")
        return item.copy(
            isHandwritten = true,
            needsReview = true,
            reviewReason = combinedReason
        )
    }

    private fun matchFooterKind(rawKeyword: String?): String? {
        if (rawKeyword.isNullOrBlank()) return null
        val norm = rawKeyword.lowercase().replace(Regex("\\s+"), "")
        return when {
            norm.startsWith("sub") -> "subtotal"
            norm.startsWith("gr") || norm.startsWith("t0t") || norm.startsWith("tot") -> "total"
            norm.startsWith("b") || norm.startsWith("8") || norm.startsWith("tun") || norm.startsWith("c") -> "bayar"
            norm.startsWith("kemb") || norm.startsWith("ch") -> "kembali"
            else -> null
        }
    }

    fun isPrintedFooterOrMetadata(rowText: String): Boolean {
        val trimmed = rowText.trim()
        if (trimmed.isEmpty()) return false
        return FOOTER_REGEX.containsMatchIn(trimmed) ||
            PAYMENT_FOOTER_HINT_REGEX.containsMatchIn(trimmed) ||
            SUMMARY_ROW_REGEX.containsMatchIn(trimmed.uppercase()) ||
            shouldIgnoreNonFooterMetadata(trimmed)
    }

    private fun isValidPostFooterItem(item: ScannedItem, rawText: String): Boolean {
        if (item.totalPrice < 1000.0) return false
        if (item.name.count { it.isLetter() } < 2) return false
        if (FOOTER_REGEX.containsMatchIn(item.name.trim()) ||
            PAYMENT_FOOTER_HINT_REGEX.containsMatchIn(rawText) ||
            SUMMARY_ROW_REGEX.containsMatchIn(item.name.trim().uppercase()) ||
            isPostFooterNonItemText(item.name) ||
            shouldIgnoreNonFooterMetadata(item.name)
        ) return false

        val hasExplicitQtyWithUnit = !item.unit.equals("unit", ignoreCase = true)
        val hasMultiplier = rawText.contains(" x ", ignoreCase = true) ||
            rawText.contains("×") || rawText.contains("*") || rawText.contains("@")
        val hasClearPriceFormatting = rawText.contains("rp", ignoreCase = true) ||
            Regex("""\d{1,3}[.,]\d{3}""").containsMatchIn(rawText) ||
            Regex("""\d+(?:k|rb|ribu)\b""", RegexOption.IGNORE_CASE).containsMatchIn(rawText)

        return hasExplicitQtyWithUnit || hasMultiplier || hasClearPriceFormatting
    }

    private fun isPostFooterNonItemText(text: String): Boolean {
        val upper = text.uppercase()
        if (DOMAIN_REGEX.containsMatchIn(text)) return true
        if (PAYMENT_FOOTER_HINT_REGEX.containsMatchIn(text)) return true
        return POST_FOOTER_NON_ITEM_WORDS.any { upper.contains(it) }
    }

    private fun shouldIgnoreNonFooterMetadata(rowText: String): Boolean {
        val trimmed = rowText.trim()
        if (trimmed.length < 2) return true
        val upper = trimmed.uppercase()

        if (FOOTER_METADATA_PATTERNS.any { upper.contains(it) }) {
            return true
        }
        if (DOMAIN_REGEX.containsMatchIn(trimmed) ||
            RECEIPT_NUMBER_ROW_REGEX.matches(trimmed) ||
            LONG_CODE_ONLY_REGEX.matches(trimmed.replace(" ", "")) ||
            DATE_LINE_REGEX.containsMatchIn(trimmed) ||
            TIME_LINE_REGEX.containsMatchIn(trimmed)
        ) {
            return true
        }

        val words = upper.split(Regex("[\\s|:;]+")).filter { it.isNotBlank() }
        val hasItemWord = words.any { it in TABLE_HEADER_ITEM_WORDS }
        val hasMetricWord = words.any { it in TABLE_HEADER_METRIC_WORDS }
        return hasItemWord && hasMetricWord
    }

    /**
     * 1. Filter baris dengan aman: membedakan antara informasi transaksi/footer
     * dengan baris produk asli.
     */
    fun shouldIgnoreRow(rowText: String): Boolean {
        val trimmed = rowText.trim()
        if (trimmed.length < 3) return true
        if (SEPARATOR_REGEX.matches(trimmed)) return true
        if (trimmed.none { it.isLetterOrDigit() }) return true

        val upper = trimmed.uppercase()
        if (SUMMARY_ROW_REGEX.containsMatchIn(upper)) return true
        return shouldIgnoreNonFooterMetadata(trimmed)
    }

    /**
     * Mendeteksi pola perkalian harga nota dalam satu baris:
     * - [Qty] [x] [HargaSatuan] [TotalHarga] (misal: "2 x 15.000 30.000")
     * - [Qty] [x] Rp [HargaSatuan] Rp [TotalHarga]
     * - [Qty]x [HargaSatuan] [TotalHarga]
     * - [Qty] [Satuan] [x] [HargaSatuan] [TotalHarga]
     */
    private fun detectMultiplierPrices(
        tokens: List<String>
    ): Triple<Int, Double, Double>? {
        for (i in 1 until tokens.size - 1) {
            val tokenI = tokens[i].lowercase().trim()
            if (tokenI.endsWith("x") || tokenI.endsWith("×") || tokenI.endsWith("*") || tokenI.endsWith("@")) {
                val numPart = toOcrQuantity(tokenI.dropLast(1))
                if (numPart != null && numPart > 0) {
                    val p1 = extractPriceAt(tokens, i + 1)
                    if (p1 != null) {
                        val p2 = extractPriceAt(tokens, p1.second + 1)
                        if (p2 != null) {
                            val unitPrice = p1.first
                            val totalPrice = p2.first
                            val expectedTotal = numPart * unitPrice
                            if (abs(expectedTotal - totalPrice) <= maxOf(100.0, expectedTotal * 0.03)) {
                                return Triple(i, unitPrice, totalPrice)
                            }
                        }
                    }
                }
            }

            val qty = toOcrQuantity(tokens[i]) ?: continue
            if (qty <= 0) continue

            var multIdx = i + 1
            var multiplier = tokens.getOrNull(multIdx)?.lowercase()?.trim()

            if (multiplier != null && matchKnownUnit(multiplier) != null) {
                multIdx++
                multiplier = tokens.getOrNull(multIdx)?.lowercase()?.trim()
            }

            if (multiplier !in listOf("x", "×", "*", "@")) continue

            val p1 = extractPriceAt(tokens, multIdx + 1) ?: continue
            val p2 = extractPriceAt(tokens, p1.second + 1) ?: continue

            val unitPrice = p1.first
            val totalPrice = p2.first
            val expectedTotal = qty * unitPrice

            if (abs(expectedTotal - totalPrice) <= maxOf(100.0, expectedTotal * 0.03)) {
                return Triple(i, unitPrice, totalPrice)
            }
        }

        return null
    }

    private fun extractPriceAt(tokens: List<String>, startIndex: Int): Pair<Double, Int>? {
        val t = tokens.getOrNull(startIndex) ?: return null
        val upper = t.uppercase().removeSuffix(".").trim()
        if (upper == "RP" || upper == "RO" || upper == "RB" || upper == "RD") {
            val next = tokens.getOrNull(startIndex + 1) ?: return null
            val price = parseIndonesianCurrency(next) ?: return null
            return Pair(price, startIndex + 1)
        }
        val price = parseIndonesianCurrency(t) ?: return null
        return Pair(price, startIndex)
    }

    /**
     * 3. Pemrosesan 1 baris nota menjadi ScannedItem dengan memanfaatkan posisi kolom spasial.
     */
    fun parseRowToScannedItem(
        rowLines: List<OcrLine>,
        fullRowText: String
    ): ScannedItem? {
        var tokens = fullRowText.split(Regex("\\s+")).filter { it.isNotBlank() }
        // Buang nomor urut di awal baris tabel, mis. "1. Surya 16 ..." atau "2) Tembakau ..."
        if (tokens.size >= 3 && LEADING_INDEX_REGEX.matches(tokens[0])) {
            tokens = tokens.drop(1)
        }
        // Buang tanda centang / simbol tunggal sisa coretan pulpen di paling kanan baris
        while (tokens.size >= 3 && isTrailingNoiseToken(tokens.last())) {
            tokens = tokens.dropLast(1)
        }
        if (tokens.isEmpty()) return null

        val confidenceList = rowLines.mapNotNull { it.confidence }
        val avgConfidence = if (confidenceList.isNotEmpty()) confidenceList.average().toFloat() else 0.85f

        val multiplierPrice = detectMultiplierPrices(tokens)
        if (multiplierPrice != null) {
            val (qtyIndex, unitPrice, totalPrice) = multiplierPrice

            val rawQty = tokens[qtyIndex]
            val cleanRawQty = if (rawQty.endsWith("x", ignoreCase = true) || rawQty.endsWith("×") || rawQty.endsWith("*") || rawQty.endsWith("@")) {
                rawQty.dropLast(1)
            } else {
                rawQty
            }
            val quantity = toOcrQuantity(cleanRawQty) ?: 1.0

            val nextToken = tokens.getOrNull(qtyIndex + 1)?.lowercase()?.trim()
            val detectedUnit = matchKnownUnit(nextToken) ?: "unit"

            val name = tokens
                .take(qtyIndex)
                .joinToString(" ")
                .replace(Regex("(?i)\\bRp\\b"), "")
                .replace(Regex("[:=]"), "")
                .trim()

            if (name.isBlank()) return null

            val lowConf = avgConfidence < LOW_CONF
            return ScannedItem(
                name = name,
                quantity = quantity,
                unit = detectedUnit,
                unitPrice = unitPrice,
                totalPrice = totalPrice,
                needsReview = lowConf,
                reviewReason = if (lowConf) "Kejelasan teks OCR rendah (${(avgConfidence * 100).toInt()}%)" else null,
                confidence = avgConfidence
            )
        }

        data class TokenInfo(
            val index: Int,
            val raw: String,
            val price: Double? = null,
            val isQty: Boolean = false,
            val qtyVal: Double = 1.0,
            val unit: String? = null,
            val isMultiplier: Boolean = false
        )

        val analyzedTokens = mutableListOf<TokenInfo>()
        var skipNext = false

        for (i in tokens.indices) {
            if (skipNext) {
                skipNext = false
                continue
            }

            val token = tokens[i]
            val nextToken = tokens.getOrNull(i + 1)
            val lowerToken = token.lowercase()

            if (lowerToken == "x" || lowerToken == "@" || lowerToken == "*" || lowerToken == "×") {
                analyzedTokens.add(TokenInfo(index = i, raw = token, isMultiplier = true))
                continue
            }

            val qtyResult = parseQuantityAndUnit(token, nextToken)
            if (qtyResult != null) {
                analyzedTokens.add(
                    TokenInfo(
                        index = i,
                        raw = token,
                        isQty = true,
                        qtyVal = qtyResult.quantity,
                        unit = qtyResult.unit
                    )
                )
                if (qtyResult.consumedNextToken) {
                    skipNext = true
                }
                continue
            }

            val hasExplicitCurrencyOrSeparator = token.contains("rp", ignoreCase = true) ||
                token.contains("ro", ignoreCase = true) ||
                token.contains("rb", ignoreCase = true) ||
                token.endsWith("k", ignoreCase = true) ||
                token.contains('.') ||
                token.contains(',')
            val isLikelyBrandNumber = !hasExplicitCurrencyOrSeparator && token.trim() in KNOWN_BRAND_NUMBERS

            val price = if (!isLikelyBrandNumber) parseIndonesianCurrency(token) else null
            if (price != null && (hasExplicitCurrencyOrSeparator || price >= 100.0)) {
                analyzedTokens.add(TokenInfo(index = i, raw = token, price = price))
                continue
            }

            analyzedTokens.add(TokenInfo(index = i, raw = token))
        }

        val priceTokens = analyzedTokens.filter { it.price != null }
        if (priceTokens.isEmpty()) {
            return null
        }

        val qtyToken = analyzedTokens.find { it.isQty }
        val detectedQty = qtyToken?.qtyVal ?: 1.0
        val detectedUnit = qtyToken?.unit

        val rightmostPriceToken = priceTokens.last()
        val detectedTotalPrice = rightmostPriceToken.price ?: 0.0

        val detectedUnitPrice = if (priceTokens.size >= 2) {
            priceTokens[priceTokens.size - 2].price ?: 0.0
        } else {
            if (detectedQty > 1.0 && detectedTotalPrice > 0.0) {
                detectedTotalPrice / detectedQty
            } else {
                detectedTotalPrice
            }
        }

        val nameParts = mutableListOf<String>()
        val priceIndices = priceTokens.map { it.index }.toSet()
        val qtyIndex = qtyToken?.index

        for (i in tokens.indices) {
            if (i in priceIndices) continue
            if (qtyIndex != null && i == qtyIndex) continue
            if (qtyIndex != null && qtyToken.unit != null && i == qtyIndex + 1 && matchKnownUnit(tokens[i]) == qtyToken.unit) continue

            val token = tokens[i]
            val upper = token.uppercase().trim()
            if (upper == "X" || upper == "@" || upper == "=" || upper == "*" || upper == ":" || upper == "RP" || upper == "RP." || upper == "RO" || upper == "RB") {
                continue
            }

            nameParts.add(token)
        }

        val productName = nameParts.joinToString(" ").trim()
        if (productName.length < 2 || detectedTotalPrice <= 0.0) {
            return null
        }

        val finalUnit = detectedUnit ?: "unit"

        var needsReview = false
        val reviewReasons = mutableListOf<String>()

        if (avgConfidence < LOW_CONF) {
            needsReview = true
            reviewReasons.add("Teks buram/kejelasan OCR rendah (${(avgConfidence * 100).toInt()}%)")
        }

        if (nameParts.size == 1 && productName.length <= 2) {
            needsReview = true
            reviewReasons.add("Nama produk terlalu singkat")
        }

        if (detectedQty > 1.0 && detectedUnitPrice > 0.0 && detectedTotalPrice > 0.0) {
            val expectedTotal = detectedQty * detectedUnitPrice
            val difference = abs(expectedTotal - detectedTotalPrice)
            if (difference > (detectedTotalPrice * 0.08) && difference > 100.0) {
                needsReview = true
                reviewReasons.add("Total (Rp ${detectedTotalPrice.toInt()}) berbeda dari Qty x Harga Satuan (Rp ${expectedTotal.toInt()})")
            }
        }

        if (detectedTotalPrice < 100.0) {
            needsReview = true
            reviewReasons.add("Nominal harga sangat kecil (Rp ${detectedTotalPrice.toInt()})")
        }

        val isHandwrittenRow = rowLines.any { it.isHandwritten }
        if (isHandwrittenRow) {
            needsReview = true
            reviewReasons.add(0, "Catatan tulisan tangan — mohon cek ulang")
        }

        return ScannedItem(
            name = productName,
            quantity = detectedQty,
            unit = finalUnit,
            unitPrice = detectedUnitPrice,
            totalPrice = detectedTotalPrice,
            needsReview = needsReview,
            reviewReason = if (needsReview) reviewReasons.joinToString("; ") else null,
            confidence = avgConfidence,
            isHandwritten = isHandwrittenRow
        )
    }

    /**
     * 4. Membaca format rupiah Indonesia secara aman (termasuk koreksi salah baca OCR O/o/l/I dan Ro/Rb).
     */
    fun parseIndonesianCurrency(token: String): Double? {
        var clean = token.trim()

        // Hapus prefix Rp / Rp. / Ro / Rb / Rd (toleransi OCR)
        clean = clean.replace(Regex("^(?i)r[pobd]\\.?"), "").trim()

        // Hapus suffix strip atau koma strip: ",-" atau "-"
        if (clean.endsWith(",-") || clean.endsWith(".-")) {
            clean = clean.dropLast(2).trim()
        } else if (clean.endsWith("-") && clean.length > 2) {
            clean = clean.dropLast(1).trim()
        }

        clean = clean.removePrefix("(").removeSuffix(")").trim()
        if (clean.isBlank()) return null

        // Tangani format ribuan "k" (misal: 15k, 15.5k)
        if (clean.endsWith("k", ignoreCase = true)) {
            val numStr = clean.dropLast(1).replace(",", ".").trim()
            val num = numStr.toDoubleOrNull()
            return if (num != null && num > 0) num * 1000.0 else null
        }

        // Tangani format ribuan "rb" atau "ribu" (misal: 15rb, 15ribu)
        val lowerClean = clean.lowercase()
        if (lowerClean.endsWith("rb") || lowerClean.endsWith("ribu")) {
            val numPart = clean.takeWhile { it.isDigit() || it == '.' || it == ',' }.replace(",", ".").trim()
            val num = numPart.toDoubleOrNull()
            return if (num != null && num > 0) num * 1000.0 else null
        }

        // Harus mengandung minimal 1 digit asli agar kata biasa tidak terbaca sebagai nominal
        if (!clean.any { it.isDigit() }) return null

        // Normalisasi karakter OCR yang sering tertukar jika menempel pada angka (O/o -> 0, l/I -> 1, S -> 5, B -> 8)
        clean = normalizeConfusableDigits(clean)

        // Pastikan tidak ada huruf lain tersisa
        val nonNumericChars = clean.filter { !it.isDigit() && it != '.' && it != ',' }
        if (nonNumericChars.isNotEmpty()) return null

        val hasDot = clean.contains('.')
        val hasComma = clean.contains(',')

        return try {
            if (hasDot && hasComma) {
                val lastDot = clean.lastIndexOf('.')
                val lastComma = clean.lastIndexOf(',')
                if (lastDot < lastComma) {
                    clean.replace(".", "").replace(',', '.').toDoubleOrNull()
                } else {
                    clean.replace(",", "").toDoubleOrNull()
                }
            } else if (hasDot) {
                val dotCount = clean.count { it == '.' }
                if (dotCount > 1) {
                    clean.replace(".", "").toDoubleOrNull()
                } else {
                    val parts = clean.split('.')
                    if (parts.size == 2 && parts[1].length == 3) {
                        clean.replace(".", "").toDoubleOrNull()
                    } else if (parts.size == 2 && parts[1].length in 1..2 && parts[0].length <= 2) {
                        clean.toDoubleOrNull()
                    } else {
                        clean.replace(".", "").toDoubleOrNull()
                    }
                }
            } else if (hasComma) {
                val parts = clean.split(',')
                if (parts.size == 2 && parts[1].length == 3) {
                    clean.replace(",", "").toDoubleOrNull()
                } else {
                    clean.replace(',', '.').toDoubleOrNull()
                }
            } else {
                clean.toDoubleOrNull()
            }
        } catch (e: Exception) {
            null
        }
    }

    /**
     * 5. Mendeteksi Kuantitas dan Satuan secara akurat (termasuk salah baca tulisan tangan seperti "l kg", "i kg", "1kq").
     */
    data class QuantityResult(
        val quantity: Double,
        val unit: String?,
        val consumedNextToken: Boolean
    )

    fun parseQuantityAndUnit(token: String, nextToken: String?): QuantityResult? {
        val lower = token.lowercase().trim()

        if ((lower.endsWith("x") || lower.endsWith("@") || lower.endsWith("×")) && lower.length > 1) {
            val num = toOcrQuantity(lower.dropLast(1))
            if (num != null && num > 0 && num < 1000) {
                return QuantityResult(quantity = num, unit = null, consumedNextToken = false)
            }
        }

        val fractionMap = mapOf("1/2" to 0.5, "1/4" to 0.25, "3/4" to 0.75, "1/8" to 0.125)
        for ((fracStr, fracVal) in fractionMap) {
            if (lower == fracStr) {
                val matchedUnit = matchKnownUnit(nextToken)
                return QuantityResult(quantity = fracVal, unit = matchedUnit, consumedNextToken = matchedUnit != null)
            }
            if (lower.startsWith(fracStr) && lower.length > fracStr.length) {
                val suffixUnit = lower.removePrefix(fracStr).trim()
                val matchedUnit = matchKnownUnit(suffixUnit)
                if (matchedUnit != null) {
                    return QuantityResult(quantity = fracVal, unit = matchedUnit, consumedNextToken = false)
                }
            }
        }

        val allSuffixUnits = (KNOWN_UNITS + UNIT_OCR_ALIASES.keys).sortedByDescending { it.length }
        for (rawUnitSuffix in allSuffixUnits) {
            if (lower.endsWith(rawUnitSuffix) && lower.length > rawUnitSuffix.length) {
                val prefix = lower.removeSuffix(rawUnitSuffix).trim()
                val resolvedUnit = UNIT_OCR_ALIASES[rawUnitSuffix] ?: rawUnitSuffix

                if (resolvedUnit == "g" || resolvedUnit == "gr") {
                    val isPureNumber = prefix.all { it.isDigit() || it == '.' || it == ',' }
                    if (!isPureNumber) continue
                }

                val num = if (resolvedUnit in setOf("kg", "gr", "ons", "slop", "pack", "pak", "bal", "bks", "pcs")) {
                    normalizeUnitOcrQtyNumber(prefix)
                } else {
                    prefix.replace(",", ".").toDoubleOrNull()
                }
                if (num != null && num > 0 && num < 10000) {
                    return QuantityResult(quantity = num, unit = resolvedUnit, consumedNextToken = false)
                }
            }
        }

        val nextUnit = matchKnownUnit(nextToken)
        if (nextUnit != null) {
            val unitNum = normalizeUnitOcrQtyNumber(lower)
            if (unitNum != null && unitNum > 0 && unitNum < 1000) {
                return QuantityResult(quantity = unitNum, unit = nextUnit, consumedNextToken = true)
            }
        }

        val standaloneNum = lower.replace(",", ".").toDoubleOrNull()
        if (standaloneNum != null && standaloneNum > 0 && standaloneNum < 1000) {
            if (token in KNOWN_BRAND_NUMBERS) {
                if (nextToken?.equals("x", ignoreCase = true) == true) {
                    return QuantityResult(quantity = standaloneNum, unit = null, consumedNextToken = false)
                }
                return null
            }
        }

        return null
    }

    private fun matchKnownUnit(word: String?): String? {
        if (word == null) return null
        val clean = word.lowercase().trim().removeSuffix(",").removeSuffix(".")
        return UNIT_OCR_ALIASES[clean] ?: KNOWN_UNITS.find { it == clean }
    }

    private fun isTrailingNoiseToken(token: String): Boolean {
        val t = token.trim()
        if (t.isEmpty()) return false
        if (t.all { !it.isLetterOrDigit() } && t.length <= 3) return true
        return t in setOf("v", "V", "m", "M", "n", "N", "r", "R")
    }
}
