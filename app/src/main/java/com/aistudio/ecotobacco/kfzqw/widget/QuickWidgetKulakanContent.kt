package com.aistudio.ecotobacco.kfzqw.widget

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.ecotobacco.kfzqw.data.local.TobaccoDao
import com.aistudio.ecotobacco.kfzqw.data.local.entities.TransactionEntity
import com.aistudio.ecotobacco.kfzqw.data.remote.BackupSerializationHelper
import com.aistudio.ecotobacco.kfzqw.ui.screens.reports.groupTransactionsForReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val KulakanAccent = Color(0xFF10B981)
private val PopupCardSurface = Color(0xFF1E293B)
private val PopupBorderSubtle = Color(0xFF334155)
private val PopupTextPrimary = Color(0xFFF8FAFC)
private val PopupTextSecondary = Color(0xFF94A3B8)

internal fun mapWidgetPeriodToReportFilter(period: WidgetKulakanPeriod): String {
    return when (period) {
        WidgetKulakanPeriod.TODAY -> "Harian"
        WidgetKulakanPeriod.WEEK -> "Mingguan"
        WidgetKulakanPeriod.MONTH -> "Bulanan"
        WidgetKulakanPeriod.ALL_TIME -> "All Time"
    }
}

@Composable
internal fun QuickWidgetKulakanContent(
    transactions: List<TransactionEntity>,
    activePeriod: WidgetKulakanPeriod,
    onPeriodChange: (WidgetKulakanPeriod) -> Unit,
    dao: TobaccoDao,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var selectedTx by remember { mutableStateOf<TransactionEntity?>(null) }
    var txToDelete by remember { mutableStateOf<TransactionEntity?>(null) }

    val filteredTransactions = remember(transactions, activePeriod) {
        WidgetMetricsCalculator.filterTransactionsByPeriod(transactions, activePeriod)
    }
    val totalAmount = remember(filteredTransactions) {
        filteredTransactions.sumOf { it.total }
    }
    val totalQty = remember(filteredTransactions) {
        filteredTransactions.sumOf { it.quantity }
    }
    val groupedSections = remember(filteredTransactions, activePeriod) {
        groupTransactionsForReport(
            transactions = filteredTransactions,
            filterBy = mapWidgetPeriodToReportFilter(activePeriod)
        )
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Period Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WidgetKulakanPeriod.entries.forEach { period ->
                val isSelected = period == activePeriod
                Surface(
                    onClick = { onPeriodChange(period) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) KulakanAccent.copy(alpha = 0.22f) else PopupCardSurface,
                    border = BorderStroke(
                        width = if (isSelected) 1.25.dp else 1.dp,
                        color = if (isSelected) KulakanAccent else PopupBorderSubtle
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("quick_kulakan_period_${period.key}")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (period == WidgetKulakanPeriod.WEEK) "7 Hari" else period.label,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) Color(0xFF6EE7B7) else PopupTextSecondary
                        )
                    }
                }
            }
        }

        // Compact Summary Card
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            shape = RoundedCornerShape(14.dp),
            color = KulakanAccent.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, KulakanAccent.copy(alpha = 0.35f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activePeriod.widgetLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF6EE7B7),
                        letterSpacing = 0.8.sp
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = formatPopupRupiah(totalAmount),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = PopupTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Surface(
                        color = Color(0xFF0F172A).copy(alpha = 0.65f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "${filteredTransactions.size} Trx",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = PopupTextPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${formatPopupDecimal(totalQty)} kg/unit",
                        fontSize = 11.sp,
                        color = PopupTextSecondary
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        if (groupedSections.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 36.dp, horizontal = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                        contentDescription = null,
                        tint = KulakanAccent.copy(alpha = 0.45f),
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Belum ada transaksi kulakan",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = PopupTextPrimary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Coba pilih periode lain atau catat kulakan baru.",
                        fontSize = 12.sp,
                        color = PopupTextSecondary
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                groupedSections.forEach { section ->
                    item(key = "header_${section.groupKey}") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp, bottom = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (section.isMonthlyGroup) Icons.Default.CalendarMonth else Icons.Default.Today,
                                    contentDescription = null,
                                    tint = Color(0xFF6EE7B7),
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = section.title,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF6EE7B7),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "${section.itemCount} • ${formatPopupRupiah(section.subtotal)}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = PopupTextSecondary
                            )
                        }
                    }

                    items(
                        items = section.transactions,
                        key = { "tx_${it.id}" }
                    ) { tx ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedTx = tx }
                                .testTag("quick_kulakan_tx_${tx.id}"),
                            shape = RoundedCornerShape(12.dp),
                            color = PopupCardSurface,
                            border = BorderStroke(1.dp, PopupBorderSubtle)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tx.productName.ifBlank { "Produk Kulakan" },
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = PopupTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "${formatPopupDecimal(tx.quantity)} ${tx.unit} × ${formatPopupRupiah(tx.unitPrice)}",
                                            fontSize = 11.sp,
                                            color = PopupTextSecondary
                                        )
                                        if (tx.supplier.isNotBlank()) {
                                            Text(
                                                text = "• ${tx.supplier}",
                                                fontSize = 11.sp,
                                                color = Color(0xFF93C5FD),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = formatPopupRupiah(tx.total),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF34D399)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Transaction Detail Dialog
    val detailTx = selectedTx
    if (detailTx != null) {
        AlertDialog(
            onDismissRequest = { selectedTx = null },
            containerColor = PopupCardSurface,
            title = {
                Text(
                    text = detailTx.productName.ifBlank { "Detail Kulakan" },
                    fontWeight = FontWeight.Bold,
                    color = PopupTextPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PopupDetailRow("Tanggal", formatPopupDateTime(detailTx.date))
                    PopupDetailRow("Jumlah", "${formatPopupDecimal(detailTx.quantity)} ${detailTx.unit}")
                    PopupDetailRow("Harga Satuan", formatPopupRupiah(detailTx.unitPrice))
                    PopupDetailRow("Total", formatPopupRupiah(detailTx.total), highlight = true)
                    if (detailTx.supplier.isNotBlank()) {
                        PopupDetailRow("Supplier", detailTx.supplier)
                    }
                    if (detailTx.paymentMethod.isNotBlank()) {
                        PopupDetailRow("Pembayaran", detailTx.paymentMethod)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        selectedTx = null
                        txToDelete = detailTx
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("quick_kulakan_delete_btn")
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Hapus", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { selectedTx = null }) {
                    Text("Tutup", color = PopupTextSecondary)
                }
            }
        )
    }

    // Delete Confirmation Dialog
    val deleteTarget = txToDelete
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { txToDelete = null },
            containerColor = PopupCardSurface,
            title = {
                Text("Hapus Transaksi?", fontWeight = FontWeight.Bold, color = PopupTextPrimary)
            },
            text = {
                Text(
                    text = "Transaksi \"${deleteTarget.productName}\" (${formatPopupRupiah(deleteTarget.total)}) akan dihapus dari catatan lokal.",
                    color = Color(0xFFCBD5E1)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        txToDelete = null
                        coroutineScope.launch {
                            withContext(Dispatchers.IO) {
                                dao.deleteTransactionById(deleteTarget.id)
                                TobaccoAppWidgetProvider.notifyDataChanged(context.applicationContext)
                                BackupSerializationHelper.exportLocalAutoBackupFromDao(
                                    context.applicationContext,
                                    dao
                                )
                            }
                            Toast.makeText(context, "Transaksi dihapus", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("quick_kulakan_confirm_delete")
                ) {
                    Text("Ya, Hapus", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { txToDelete = null }) {
                    Text("Batal", color = PopupTextSecondary)
                }
            }
        )
    }
}

@Composable
private fun PopupDetailRow(
    label: String,
    value: String,
    highlight: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = PopupTextSecondary
        )
        Text(
            text = value,
            fontSize = if (highlight) 14.sp else 13.sp,
            fontWeight = if (highlight) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = if (highlight) Color(0xFF34D399) else PopupTextPrimary
        )
    }
    if (highlight) {
        HorizontalDivider(color = PopupBorderSubtle, thickness = 0.5.dp)
    }
}

internal fun formatPopupRupiah(amount: Double): String {
    return "Rp " + NumberFormat.getNumberInstance(Locale.forLanguageTag("id-ID")).format(amount.toLong())
}

internal fun formatPopupDecimal(value: Double): String {
    return if (value % 1.0 == 0.0) {
        value.toLong().toString()
    } else {
        String.format(Locale.getDefault(), "%.1f", value)
    }
}

internal fun formatPopupDate(millis: Long): String {
    return SimpleDateFormat("dd MMM yyyy", Locale.forLanguageTag("id-ID")).format(Date(millis))
}

internal fun formatPopupDateTime(millis: Long): String {
    return SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.forLanguageTag("id-ID")).format(Date(millis))
}
