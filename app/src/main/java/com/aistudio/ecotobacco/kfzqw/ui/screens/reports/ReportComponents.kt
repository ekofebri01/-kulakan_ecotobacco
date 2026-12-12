package com.aistudio.ecotobacco.kfzqw.ui.screens.reports

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aistudio.ecotobacco.kfzqw.data.local.entities.TransactionEntity
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class TransactionGroupSection(
    val groupKey: String,
    val title: String,
    val itemCount: Int,
    val subtotal: Double,
    val isMonthlyGroup: Boolean,
    val transactions: List<TransactionEntity>
)

fun groupTransactionsForReport(
    transactions: List<TransactionEntity>,
    filterBy: String,
    referenceTimeMillis: Long = System.currentTimeMillis()
): List<TransactionGroupSection> {
    if (transactions.isEmpty()) return emptyList()

    val isMonthlyGroup = filterBy == "Tahunan" || filterBy == "All Time"
    val locale = Locale.forLanguageTag("id-ID")
    val monthFormatter = SimpleDateFormat("MMMM yyyy", locale)
    val dayFormatter = SimpleDateFormat("EEE, dd MMM yyyy", locale)

    val todayCal = Calendar.getInstance().apply { timeInMillis = referenceTimeMillis }
    val yesterdayCal = Calendar.getInstance().apply {
        timeInMillis = referenceTimeMillis
        add(Calendar.DAY_OF_YEAR, -1)
    }

    val groupedMap = linkedMapOf<String, MutableList<TransactionEntity>>()
    val titlesByKey = hashMapOf<String, String>()
    val itemCal = Calendar.getInstance()

    for (tx in transactions) {
        itemCal.timeInMillis = tx.date
        val year = itemCal.get(Calendar.YEAR)

        val key: String
        if (isMonthlyGroup) {
            val month = itemCal.get(Calendar.MONTH)
            key = "M_${year}_${month}"
            if (!titlesByKey.containsKey(key)) {
                titlesByKey[key] = monthFormatter.format(itemCal.time)
                    .replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase(locale) else ch.toString() }
            }
        } else {
            val dayOfYear = itemCal.get(Calendar.DAY_OF_YEAR)
            key = "D_${year}_${dayOfYear}"
            if (!titlesByKey.containsKey(key)) {
                val formattedDate = dayFormatter.format(itemCal.time)
                    .replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase(locale) else ch.toString() }
                val isToday = year == todayCal.get(Calendar.YEAR) &&
                    dayOfYear == todayCal.get(Calendar.DAY_OF_YEAR)
                val isYesterday = year == yesterdayCal.get(Calendar.YEAR) &&
                    dayOfYear == yesterdayCal.get(Calendar.DAY_OF_YEAR)

                titlesByKey[key] = when {
                    isToday -> "Hari Ini • $formattedDate"
                    isYesterday -> "Kemarin • $formattedDate"
                    else -> formattedDate
                }
            }
        }

        groupedMap.getOrPut(key) { mutableListOf() }.add(tx)
    }

    return groupedMap.map { (key, items) ->
        TransactionGroupSection(
            groupKey = key,
            title = titlesByKey[key].orEmpty(),
            itemCount = items.size,
            subtotal = items.sumOf { it.total },
            isMonthlyGroup = isMonthlyGroup,
            transactions = items
        )
    }
}

@Composable
fun TransactionGroupHeader(
    section: TransactionGroupSection,
    currencyFormatter: NumberFormat,
    modifier: Modifier = Modifier
) {
    val subtotalFormatted = currencyFormatter.format(section.subtotal).replace("Rp", "Rp ")

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .testTag("transaction_group_header_${section.groupKey}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(34.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.primary)
            )

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (section.isMonthlyGroup) Icons.Default.CalendarMonth else Icons.Default.Today,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = section.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.height(3.dp))

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                ) {
                    Text(
                        text = "${section.itemCount} transaksi",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "Subtotal",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = subtotalFormatted,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TransactionItemCard(
    transaction: TransactionEntity,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    currencyFormatter: NumberFormat,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dateStr = SimpleDateFormat("dd MMM yyyy", Locale.forLanguageTag("id-ID")).format(Date(transaction.date))
    val haptic = LocalHapticFeedback.current
    
    Card(
        modifier = modifier.fillMaxWidth().combinedClickable(
                onClick = { onClick() },
                onLongClick = {
                    try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
                    onLongClick()
                }
            ),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f) else MaterialTheme.colorScheme.surface),
        border = BorderStroke(width = if (isSelected) 2.dp else 1.dp, color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isSelected) 2.dp else 0.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                if (isSelectionMode) {
                    Checkbox(checked = isSelected, onCheckedChange = { onClick() }, colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary))
                } else {
                    Box(modifier = Modifier.size(44.dp).background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                        Text(transaction.productName.take(2).uppercase(), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(transaction.productName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    if (transaction.supplier.isNotBlank()) {
                        Text(transaction.supplier, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.ExtraBold)
                    }
                    val qtyStr = if (transaction.quantity % 1.0 == 0.0) transaction.quantity.toInt().toString() else transaction.quantity.toString()
                    val priceFormatted = currencyFormatter.format(transaction.unitPrice).replace("Rp", "Rp ")
                    Text("$dateStr • $qtyStr ${transaction.unit} x $priceFormatted", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(currencyFormatter.format(transaction.total).replace("Rp", "Rp "), fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
        }
    }
}
