package com.aistudio.ecotobacco.kfzqw.widget

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.ecotobacco.kfzqw.data.local.TobaccoDao
import com.aistudio.ecotobacco.kfzqw.data.local.entities.ProcurementItemEntity
import com.aistudio.ecotobacco.kfzqw.data.local.entities.ProcurementPlanWithItems
import com.aistudio.ecotobacco.kfzqw.data.remote.BackupSerializationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val PlansAccent = Color(0xFF38BDF8)
private val CheckedEmerald = Color(0xFF10B981)
private val PopupCardSurface = Color(0xFF1E293B)
private val PopupBorderSubtle = Color(0xFF334155)
private val PopupTextPrimary = Color(0xFFF8FAFC)
private val PopupTextSecondary = Color(0xFF94A3B8)

private fun estimateItemTotal(item: ProcurementItemEntity): Double {
    return if (item.targetQuantity > 0.0 && item.estimatedUnitPrice > 0.0) {
        item.targetQuantity * item.estimatedUnitPrice
    } else if (item.estimatedPrice > 0.0) {
        item.estimatedPrice
    } else {
        item.quantity * item.estimatedUnitPrice
    }
}

@Composable
internal fun QuickWidgetPlansContent(
    plans: List<ProcurementPlanWithItems>,
    selectedPlanId: Long?,
    onSelectPlan: (Long?) -> Unit,
    dao: TobaccoDao,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var planToDelete by remember { mutableStateOf<ProcurementPlanWithItems?>(null) }

    val selectedPlan = remember(selectedPlanId, plans) {
        plans.firstOrNull { it.plan.id == selectedPlanId }
    }

    AnimatedContent(
        targetState = selectedPlan,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "quick_plans_transition",
        modifier = modifier.fillMaxWidth()
    ) { detailPlan ->
        if (detailPlan == null) {
            QuickPlansListView(
                plans = plans,
                onOpenPlan = { onSelectPlan(it.plan.id) },
                onRequestDelete = { planToDelete = it }
            )
        } else {
            QuickPlanChecklistView(
                planWithItems = detailPlan,
                onToggleItem = { item ->
                    coroutineScope.launch {
                        withContext(Dispatchers.IO) {
                            dao.updateProcurementItem(item.copy(isBought = !item.isBought))
                            TobaccoAppWidgetProvider.notifyDataChanged(context.applicationContext)
                            BackupSerializationHelper.exportLocalAutoBackupFromDao(
                                context.applicationContext,
                                dao
                            )
                        }
                    }
                }
            )
        }
    }

    val targetDelete = planToDelete
    if (targetDelete != null) {
        val label = targetDelete.plan.supplierName.ifBlank {
            targetDelete.plan.title.ifBlank { "Rencana Kulakan" }
        }
        AlertDialog(
            onDismissRequest = { planToDelete = null },
            containerColor = PopupCardSurface,
            title = {
                Text("Hapus Rencana?", fontWeight = FontWeight.Bold, color = PopupTextPrimary)
            },
            text = {
                Text(
                    text = "Rencana \"$label\" beserta ${targetDelete.items.size} item di dalamnya akan dihapus.",
                    color = Color(0xFFCBD5E1)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        planToDelete = null
                        if (selectedPlanId == targetDelete.plan.id) {
                            onSelectPlan(null)
                        }
                        coroutineScope.launch {
                            withContext(Dispatchers.IO) {
                                dao.deleteItemsByPlanId(targetDelete.plan.id)
                                dao.deleteProcurementPlan(targetDelete.plan)
                                TobaccoAppWidgetProvider.notifyDataChanged(context.applicationContext)
                                BackupSerializationHelper.exportLocalAutoBackupFromDao(
                                    context.applicationContext,
                                    dao
                                )
                            }
                            Toast.makeText(context, "Rencana dihapus", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("quick_plans_confirm_delete")
                ) {
                    Text("Ya, Hapus", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { planToDelete = null }) {
                    Text("Batal", color = PopupTextSecondary)
                }
            }
        )
    }
}

@Composable
private fun QuickPlansListView(
    plans: List<ProcurementPlanWithItems>,
    onOpenPlan: (ProcurementPlanWithItems) -> Unit,
    onRequestDelete: (ProcurementPlanWithItems) -> Unit
) {
    val totalPending = remember(plans) {
        plans.sumOf { plan -> plan.items.count { !it.isBought } }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        // Summary strip
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            shape = RoundedCornerShape(14.dp),
            color = PlansAccent.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, PlansAccent.copy(alpha = 0.35f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "DAFTAR RENCANA AKTIF",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF7DD3FC),
                        letterSpacing = 0.8.sp
                    )
                    Text(
                        text = "${plans.size} Rencana",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = PopupTextPrimary
                    )
                }
                Surface(
                    color = if (totalPending > 0) Color(0xFFF59E0B).copy(alpha = 0.2f) else CheckedEmerald.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = if (totalPending > 0) "$totalPending Belum Beli" else "Semua Terbeli",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (totalPending > 0) Color(0xFFFCD34D) else Color(0xFF6EE7B7),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        if (plans.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 36.dp, horizontal = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.Inventory,
                        contentDescription = null,
                        tint = PlansAccent.copy(alpha = 0.45f),
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Belum ada rencana kulakan",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = PopupTextPrimary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Tekan + Buat Rencana di bawah untuk mulai.",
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
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(
                    items = plans,
                    key = { "plan_${it.plan.id}" }
                ) { planWithItems ->
                    val boughtCount = planWithItems.items.count { it.isBought }
                    val totalCount = planWithItems.items.size
                    val progress = if (totalCount > 0) boughtCount.toFloat() / totalCount.toFloat() else 0f
                    val isDone = totalCount > 0 && boughtCount == totalCount
                    val estimatedTotal = planWithItems.items.sumOf { estimateItemTotal(it) }
                    val title = planWithItems.plan.supplierName.ifBlank {
                        planWithItems.plan.title.ifBlank { "Rencana Kulakan" }
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenPlan(planWithItems) }
                            .testTag("quick_plan_card_${planWithItems.plan.id}"),
                        shape = RoundedCornerShape(14.dp),
                        color = PopupCardSurface,
                        border = BorderStroke(
                            1.dp,
                            if (isDone) CheckedEmerald.copy(alpha = 0.55f) else PopupBorderSubtle
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = if (isDone) CheckedEmerald.copy(alpha = 0.18f) else PlansAccent.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Storefront,
                                        contentDescription = null,
                                        tint = if (isDone) Color(0xFF6EE7B7) else PlansAccent,
                                        modifier = Modifier
                                            .padding(7.dp)
                                            .size(18.dp)
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = title,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = PopupTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${formatPopupDate(planWithItems.plan.date)} • ${formatPopupRupiah(estimatedTotal)}",
                                        fontSize = 11.sp,
                                        color = PopupTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onRequestDelete(planWithItems) },
                                    modifier = Modifier.testTag("quick_plan_delete_${planWithItems.plan.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = "Hapus rencana",
                                        tint = PopupTextSecondary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = null,
                                    tint = PopupTextSecondary,
                                    modifier = Modifier
                                        .padding(end = 6.dp)
                                        .size(18.dp)
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                LinearProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = if (isDone) CheckedEmerald else PlansAccent,
                                    trackColor = Color(0xFF0F172A)
                                )
                                Text(
                                    text = if (isDone) "Selesai" else "$boughtCount/$totalCount",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isDone) Color(0xFF6EE7B7) else Color(0xFF7DD3FC)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickPlanChecklistView(
    planWithItems: ProcurementPlanWithItems,
    onToggleItem: (ProcurementItemEntity) -> Unit
) {
    val boughtCount = planWithItems.items.count { it.isBought }
    val totalCount = planWithItems.items.size
    val progress = if (totalCount > 0) boughtCount.toFloat() / totalCount.toFloat() else 0f
    val totalEstimated = planWithItems.items.sumOf { estimateItemTotal(it) }
    val remainingEstimated = planWithItems.items.filter { !it.isBought }.sumOf { estimateItemTotal(it) }
    val isDone = totalCount > 0 && boughtCount == totalCount

    Column(modifier = Modifier.fillMaxWidth()) {
        // Detail Progress Summary
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            shape = RoundedCornerShape(14.dp),
            color = if (isDone) CheckedEmerald.copy(alpha = 0.14f) else PlansAccent.copy(alpha = 0.14f),
            border = BorderStroke(
                1.dp,
                if (isDone) CheckedEmerald.copy(alpha = 0.4f) else PlansAccent.copy(alpha = 0.35f)
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$boughtCount dari $totalCount item dibeli",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = PopupTextPrimary
                    )
                    Text(
                        text = if (isDone) "Lunas / Selesai" else "Sisa ${formatPopupRupiah(remainingEstimated)}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isDone) Color(0xFF6EE7B7) else Color(0xFFFCD34D)
                    )
                }
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = if (isDone) CheckedEmerald else PlansAccent,
                    trackColor = Color(0xFF0F172A)
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Total estimasi: ${formatPopupRupiah(totalEstimated)}",
                    fontSize = 11.sp,
                    color = PopupTextSecondary
                )
            }
        }

        if (planWithItems.items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 28.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Belum ada item pada rencana ini.",
                    fontSize = 13.sp,
                    color = PopupTextSecondary
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = planWithItems.items.sortedBy { it.isBought },
                    key = { "plan_item_${it.id}" }
                ) { item ->
                    val cardBg by animateColorAsState(
                        targetValue = if (item.isBought) CheckedEmerald.copy(alpha = 0.14f) else PopupCardSurface,
                        label = "plan_item_bg"
                    )
                    val cardBorder by animateColorAsState(
                        targetValue = if (item.isBought) CheckedEmerald.copy(alpha = 0.7f) else PopupBorderSubtle,
                        label = "plan_item_border"
                    )
                    val boxFill by animateColorAsState(
                        targetValue = if (item.isBought) CheckedEmerald else Color(0xFF0F172A),
                        label = "plan_checkbox_fill"
                    )
                    val boxStroke by animateColorAsState(
                        targetValue = if (item.isBought) CheckedEmerald else Color(0xFF94A3B8),
                        label = "plan_checkbox_stroke"
                    )

                    val qtyDisplay = if (item.targetQuantity > 0.0) {
                        formatPopupDecimal(item.targetQuantity)
                    } else {
                        item.quantity.toString()
                    }
                    val itemEst = estimateItemTotal(item)

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleItem(item) }
                            .testTag("quick_plan_item_${item.id}"),
                        shape = RoundedCornerShape(12.dp),
                        color = cardBg,
                        border = BorderStroke(if (item.isBought) 1.25.dp else 1.dp, cardBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // High-contrast 28dp visual checkbox inside 48dp touch zone
                            Box(
                                modifier = Modifier.size(40.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(boxFill)
                                        .border(2.dp, boxStroke, RoundedCornerShape(8.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    androidx.compose.animation.AnimatedVisibility(
                                        visible = item.isBought,
                                        enter = fadeIn() + scaleIn(),
                                        exit = fadeOut() + scaleOut()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = "Sudah dibeli",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.productName.ifBlank { "Item" },
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (item.isBought) Color(0xFFD1FAE5) else PopupTextPrimary,
                                    textDecoration = if (item.isBought) TextDecoration.LineThrough else TextDecoration.None,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "$qtyDisplay ${item.unit} • ${formatPopupRupiah(itemEst)}",
                                    fontSize = 11.sp,
                                    color = if (item.isBought) Color(0xFF6EE7B7) else PopupTextSecondary
                                )
                            }
                            if (item.isBought) {
                                Surface(
                                    color = CheckedEmerald.copy(alpha = 0.24f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = "Dibeli",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF6EE7B7),
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
