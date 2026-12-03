package com.aistudio.ecotobacco.kfzqw.scanner.model

import java.io.Serializable

/**
 * Model item terstruktur dari parser nota kasir.
 */
data class ReceiptItem(
    val name: String,
    val qty: Int,
    val unitPrice: Long,
    val subtotal: Long,
    /** true kalau ada baris OCR dengan confidence rendah -> sorot di UI */
    val lowConfidence: Boolean
) : Serializable

/**
 * Hasil parsing nota lengkap termasuk ringkasan Total/Bayar/Kembali dan daftar isu validasi matematis.
 */
data class ParsedReceipt(
    val items: List<ReceiptItem>,
    val total: Long?,
    val paid: Long?,
    val change: Long?,
    val issues: List<String>
) : Serializable {
    /** true = semua cek matematis lolos. false = minta user koreksi. */
    val isValid: Boolean get() = issues.isEmpty() && items.isNotEmpty()
}

/**
 * Hasil akhir tunggal pemindaian nota yang dipakai oleh seluruh UI dan ViewModel.
 */
data class ScannedReceiptResult(
    val items: List<ScannedItem>,
    val date: Long? = null,
    val shopName: String? = null,
    val shopAddress: String? = null,
    val overallConfidence: Int = 0,
    val parsingReport: String = ""
) : Serializable
