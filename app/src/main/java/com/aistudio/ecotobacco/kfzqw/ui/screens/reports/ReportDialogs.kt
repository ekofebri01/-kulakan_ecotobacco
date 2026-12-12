package com.aistudio.ecotobacco.kfzqw.ui.screens.reports

import android.app.DatePickerDialog
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aistudio.ecotobacco.kfzqw.data.local.entities.TransactionEntity
import com.aistudio.ecotobacco.kfzqw.data.remote.SyncStatus
import com.aistudio.ecotobacco.kfzqw.ui.components.KeyboardSafeModal
import com.aistudio.ecotobacco.kfzqw.ui.components.bringIntoViewOnFocus
import com.aistudio.ecotobacco.kfzqw.viewmodel.TobaccoViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditTransactionDialog(transaction: TransactionEntity, viewModel: TobaccoViewModel, onDismiss: () -> Unit, onConfirm: (Long, String, Double, Double, String, String) -> Unit) {
    val savedUnits by viewModel.customUnits.collectAsStateWithLifecycle()
    val baseUnits = remember(savedUnits, transaction.unit) {
        (savedUnits + listOf("kg", "ons", "pcs"))
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.equals("Custom", ignoreCase = true) && !it.equals("unit", ignoreCase = true) }
            .distinctBy { it.lowercase(Locale.ROOT) }
            .sortedBy { it.lowercase(Locale.ROOT) }
    }
    val unitOptions = remember(baseUnits) { baseUnits + "Custom" }

    var dateMs by remember(transaction.id) { mutableLongStateOf(transaction.date) }
    var productName by remember(transaction.id) { mutableStateOf(transaction.productName) }
    var quantity by remember(transaction.id) { mutableStateOf(transaction.quantity.toString()) }
    var unitPrice by remember(transaction.id) { mutableStateOf(transaction.unitPrice.toString().replace(".0", "")) }
    var supplier by remember(transaction.id) { mutableStateOf(transaction.supplier) }

    val initialMatchedUnit = remember(transaction.id) {
        baseUnits.firstOrNull { it.equals(transaction.unit.trim(), ignoreCase = true) }
    }
    var selectedUnit by remember(transaction.id) { mutableStateOf(initialMatchedUnit ?: "Custom") }
    var customUnit by remember(transaction.id) {
        mutableStateOf(if (initialMatchedUnit == null) transaction.unit.trim() else "")
    }
    var unitExpanded by remember(transaction.id) { mutableStateOf(false) }

    val context = LocalContext.current
    val focusManager = LocalFocusManager.current

    KeyboardSafeModal(
        onDismiss = onDismiss,
        header = {
            Text(
                text = "Edit Transaksi",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("edit_transaction_cancel_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Batal", color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = {
                        val q = viewModel.parsePrice(quantity)
                        val p = viewModel.parsePrice(unitPrice)
                        val finalUnit = if (selectedUnit == "Custom") {
                            customUnit.trim().ifBlank { transaction.unit.trim().ifBlank { "kg" } }
                        } else {
                            selectedUnit.trim().ifBlank { "kg" }
                        }
                        viewModel.addCustomUnit(finalUnit)
                        onConfirm(dateMs, productName.trim(), q, p, supplier.trim(), finalUnit)
                    },
                    modifier = Modifier
                        .height(48.dp)
                        .weight(1.3f)
                        .testTag("edit_transaction_save_button"),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("Simpan", fontWeight = FontWeight.Bold)
                }
            }
        }
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            OutlinedTextField(
                value = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(dateMs)),
                onValueChange = {},
                readOnly = true,
                label = { Text("Tanggal") },
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        focusManager.clearFocus()
                        val cal = Calendar.getInstance().apply { timeInMillis = dateMs }
                        DatePickerDialog(context, { _, y, m, d ->
                            val newCal = Calendar.getInstance(); newCal.set(y, m, d); dateMs = newCal.timeInMillis
                        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
                    },
                enabled = false,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    disabledBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    disabledTextColor = MaterialTheme.colorScheme.onSurface
                )
            )
            OutlinedTextField(
                value = productName,
                onValueChange = { productName = it },
                label = { Text("Nama Produk") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                modifier = Modifier
                    .fillMaxWidth()
                    .bringIntoViewOnFocus(),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = MaterialTheme.colorScheme.primary)
            )
            OutlinedTextField(
                value = supplier,
                onValueChange = { supplier = it },
                label = { Text("Supplier") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                modifier = Modifier
                    .fillMaxWidth()
                    .bringIntoViewOnFocus(),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = MaterialTheme.colorScheme.primary)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExposedDropdownMenuBox(
                    expanded = unitExpanded,
                    onExpandedChange = { unitExpanded = !unitExpanded },
                    modifier = Modifier.weight(1f)
                ) {
                    OutlinedTextField(
                        value = selectedUnit,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Satuan") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor()
                            .testTag("edit_transaction_unit_dropdown"),
                        shape = RoundedCornerShape(12.dp),
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = unitExpanded) },
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = MaterialTheme.colorScheme.primary)
                    )
                    ExposedDropdownMenu(
                        expanded = unitExpanded,
                        onDismissRequest = { unitExpanded = false },
                        modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                    ) {
                        unitOptions.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (option == "Custom") "Custom (Satuan Baru)" else option,
                                        fontWeight = if (option == "Custom") FontWeight.Bold else FontWeight.Normal,
                                        color = if (option == "Custom") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                onClick = {
                                    selectedUnit = option
                                    unitExpanded = false
                                }
                            )
                        }
                    }
                }

                if (selectedUnit == "Custom") {
                    OutlinedTextField(
                        value = customUnit,
                        onValueChange = { customUnit = it },
                        label = { Text("Unit Baru") },
                        placeholder = { Text("bal, slop, pak") },
                        modifier = Modifier
                            .weight(1f)
                            .bringIntoViewOnFocus()
                            .testTag("edit_transaction_custom_unit_input"),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = MaterialTheme.colorScheme.primary)
                    )
                }
            }
            if (selectedUnit == "Custom") {
                Text(
                    text = "Satuan baru otomatis tersimpan ke daftar satuan",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = quantity,
                    onValueChange = { quantity = it },
                    label = { Text("Qty") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next
                    ),
                    keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                    modifier = Modifier
                        .weight(1f)
                        .bringIntoViewOnFocus(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = MaterialTheme.colorScheme.primary)
                )
                OutlinedTextField(
                    value = unitPrice,
                    onValueChange = { unitPrice = it },
                    label = { Text("Harga") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                    modifier = Modifier
                        .weight(2f)
                        .bringIntoViewOnFocus(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = MaterialTheme.colorScheme.primary)
                )
            }
        }
    }
}

@Composable
fun TransactionOptionsDialog(transaction: TransactionEntity, onDismiss: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(transaction.productName, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(28.dp),
        text = {
            Column {
                ListItem(headlineContent = { Text("Edit Transaksi") }, leadingContent = { Icon(Icons.Default.Edit, null, tint = MaterialTheme.colorScheme.primary) }, modifier = Modifier.clickable { onEdit() })
                ListItem(headlineContent = { Text("Hapus Transaksi", color = MaterialTheme.colorScheme.error) }, leadingContent = { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) }, modifier = Modifier.clickable { onDelete() })
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup", color = MaterialTheme.colorScheme.onSurfaceVariant) } }
    )
}

@Composable
fun SyncDialog(viewModel: TobaccoViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()

    LaunchedEffect(syncStatus) {
        when (syncStatus) {
            SyncStatus.SYNCED -> {
                Toast.makeText(context, "Sinkronisasi berhasil!", Toast.LENGTH_SHORT).show()
                onDismiss()
            }
            SyncStatus.ERROR -> {
                Toast.makeText(context, "Sinkronisasi gagal. Periksa koneksi.", Toast.LENGTH_SHORT).show()
            }
            else -> {}
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { 
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CloudSync, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Sinkronisasi Cloud", fontWeight = FontWeight.Bold)
            }
        },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(28.dp),
        text = { 
            Column {
                Text(
                    text = when(syncStatus) {
                        SyncStatus.SYNCING -> "Sedang menyinkronkan data..."
                        SyncStatus.ERROR -> "Terjadi kesalahan saat sinkronisasi."
                        else -> "Cadangkan data Anda ke Google Drive agar aman dan bisa diakses di perangkat lain."
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (syncStatus == SyncStatus.SYNCING) {
                    Spacer(Modifier.height(16.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { viewModel.syncData() }, 
                enabled = syncStatus != SyncStatus.SYNCING,
                shape = RoundedCornerShape(12.dp), 
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) { 
                Text(if (syncStatus == SyncStatus.SYNCING) "Memproses..." else "Sinkron Sekarang", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { 
            TextButton(onClick = onDismiss, enabled = syncStatus != SyncStatus.SYNCING) {
                Text("Tutup", color = MaterialTheme.colorScheme.onSurfaceVariant) 
            } 
        }
    )
}
