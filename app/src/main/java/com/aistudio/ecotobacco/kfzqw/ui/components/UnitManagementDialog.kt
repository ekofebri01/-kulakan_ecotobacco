package com.aistudio.ecotobacco.kfzqw.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp

@Composable
fun UnitManagementDialog(
    units: List<String>,
    onAdd: (String) -> Unit,
    onUpdate: (String, String) -> Unit = { _, _ -> },
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var newUnitName by remember { mutableStateOf("") }
    var editingUnit by remember { mutableStateOf<String?>(null) }
    var editedName by remember { mutableStateOf("") }
    var unitToDelete by remember { mutableStateOf<String?>(null) }

    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(editingUnit) {
        val target = editingUnit ?: return@LaunchedEffect
        val idx = units.indexOf(target)
        if (idx >= 0) {
            listState.animateScrollToItem(idx)
        }
    }

    KeyboardSafeModal(
        onDismiss = onDismiss,
        maxWidth = 480.dp,
        header = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(
                    "Kelola Satuan",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        },
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        onDismiss()
                    },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Tutup", fontWeight = FontWeight.Bold)
                }
            }
        }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newUnitName,
                    onValueChange = { newUnitName = it },
                    label = { Text("Tambah Baru") },
                    modifier = Modifier
                        .weight(1f)
                        .bringIntoViewOnFocus(),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (newUnitName.isNotBlank()) {
                                onAdd(newUnitName.trim())
                                newUnitName = ""
                            }
                            focusManager.clearFocus()
                            keyboardController?.hide()
                        }
                    )
                )
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        if (newUnitName.isNotBlank()) {
                            onAdd(newUnitName.trim())
                            newUnitName = ""
                            focusManager.clearFocus()
                            keyboardController?.hide()
                        }
                    },
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Tambah")
                }
            }

            HorizontalDivider(modifier = Modifier.padding(bottom = 6.dp))

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .weight(1f, fill = false)
            ) {
                itemsIndexed(units, key = { idx, u -> "${u}_$idx" }) { _, unit ->
                    ListItem(
                        headlineContent = {
                            if (editingUnit == unit) {
                                TextField(
                                    value = editedName,
                                    onValueChange = { editedName = it },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .bringIntoViewOnFocus(),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(
                                        onDone = {
                                            if (editedName.isNotBlank()) {
                                                onUpdate(unit, editedName.trim())
                                                editingUnit = null
                                            }
                                            focusManager.clearFocus()
                                            keyboardController?.hide()
                                        }
                                    )
                                )
                            } else {
                                Text(unit, fontWeight = FontWeight.Medium)
                            }
                        },
                        trailingContent = {
                            Row {
                                if (editingUnit == unit) {
                                    TextButton(onClick = {
                                        if (editedName.isNotBlank()) {
                                            onUpdate(unit, editedName.trim())
                                            editingUnit = null
                                        }
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                    }) {
                                        Text("Simpan")
                                    }
                                    TextButton(onClick = {
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                        editingUnit = null
                                    }) {
                                        Text("Batal")
                                    }
                                } else {
                                    IconButton(onClick = {
                                        editingUnit = unit
                                        editedName = unit
                                    }) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit", tint = MaterialTheme.colorScheme.primary)
                                    }
                                    IconButton(onClick = { unitToDelete = unit }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Hapus", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    unitToDelete?.let { u ->
        AlertDialog(
            onDismissRequest = { unitToDelete = null },
            icon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Hapus Satuan?", fontWeight = FontWeight.Bold) },
            text = { Text("Apakah Anda yakin ingin menghapus satuan \"$u\"?") },
            confirmButton = {
                Button(
                    onClick = {
                        onDelete(u)
                        unitToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Hapus", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { unitToDelete = null }) {
                    Text("Batal")
                }
            }
        )
    }
}
