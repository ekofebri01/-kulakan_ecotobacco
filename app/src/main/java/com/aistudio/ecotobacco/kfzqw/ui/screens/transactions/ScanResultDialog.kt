package com.aistudio.ecotobacco.kfzqw.ui.screens.transactions

import android.app.DatePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.ecotobacco.kfzqw.data.local.entities.ProductEntity
import com.aistudio.ecotobacco.kfzqw.scanner.model.ScannedItem
import com.aistudio.ecotobacco.kfzqw.scanner.model.ScannedReceiptResult
import com.aistudio.ecotobacco.kfzqw.scanner.parser.ProductFuzzyMatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private fun findMatchingProduct(name: String, products: List<ProductEntity>): ProductEntity? {
    return ProductFuzzyMatcher.findBestMatch(name, products)?.product
}

private fun formatEditableNumber(value: Double, allowEmptyZero: Boolean = false): String {
    if (allowEmptyZero && value <= 0.0) return ""
    return if (value % 1.0 == 0.0) {
        value.toLong().toString()
    } else {
        value.toString().replace(".", ",")
    }
}

private data class ScannedItemState(
    val id: Int,
    val item: ScannedItem,
    val isSelected: Boolean,
    val isVerified: Boolean = false
) {
    val needsAttention: Boolean
        get() = (item.needsReview || item.isHandwritten) && !isVerified
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ScanResultDialog(
    scannedResult: ScannedReceiptResult,
    productMasterList: List<ProductEntity> = emptyList(),
    availableUnits: List<String> = emptyList(),
    showDebugOption: Boolean = false,
    onShowDebug: () -> Unit = {},
    onConfirm: (List<ScannedItem>, String, Long) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var editableShopName by remember { mutableStateOf(scannedResult.shopName ?: "") }
    var selectedDate by remember { mutableLongStateOf(scannedResult.date ?: System.currentTimeMillis()) }
    val isDateDetected = scannedResult.date != null

    var itemStates by remember(scannedResult, productMasterList) {
        mutableStateOf(scannedResult.items.mapIndexed { index, item ->
            val fuzzyMatch = ProductFuzzyMatcher.findBestMatch(item.name, productMasterList)
            val matchedProduct = fuzzyMatch?.product
            val resolvedName = if (fuzzyMatch != null && fuzzyMatch.isAutoMatch) {
                matchedProduct!!.name
            } else {
                item.name
            }
            val resolvedUnit = matchedProduct?.unit?.takeIf { it.isNotBlank() && !it.equals("unit", ignoreCase = true) }
                ?: if (item.unit.isNotBlank() && !item.unit.equals("unit", ignoreCase = true)) item.unit else "pcs"

            val priceDeviationWarning = if (matchedProduct != null && matchedProduct.price > 0.0 && item.price > 0.0) {
                val diffRatio = abs(item.price - matchedProduct.price) / matchedProduct.price
                if (diffRatio > 0.35) {
                    "Harga berbeda jauh dari DB (Rp %,.0f)".format(matchedProduct.price)
                } else null
            } else null

            val hwFallbackReason = if (item.isHandwritten && item.reviewReason.isNullOrBlank()) {
                "Catatan tulisan tangan — mohon cek ulang"
            } else null

            val combinedReason = listOfNotNull(item.reviewReason, hwFallbackReason, priceDeviationWarning)
                .distinct()
                .joinToString("; ")
                .ifBlank { null }

            ScannedItemState(
                id = index,
                item = item.copy(
                    name = resolvedName,
                    unit = resolvedUnit,
                    needsReview = item.needsReview || item.isHandwritten || priceDeviationWarning != null,
                    reviewReason = combinedReason
                ),
                isSelected = true,
                isVerified = false
            )
        })
    }
    var nextId by remember { mutableIntStateOf(scannedResult.items.size) }
    var editingId by remember { mutableIntStateOf(-1) }
    var showOnlyNeedsReview by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val updateItemState: (Int, (ScannedItemState) -> ScannedItemState) -> Unit = { targetId, transform ->
        itemStates = itemStates.map { if (it.id == targetId) transform(it) else it }
    }

    val reviewCount = itemStates.count { it.needsAttention }
    val handwrittenCount = itemStates.count { it.item.isHandwritten }
    val hasBanner = reviewCount > 0 || handwrittenCount > 0
    val effectiveShowOnlyReview = showOnlyNeedsReview && reviewCount > 0
    val displayedItems = if (effectiveShowOnlyReview) {
        itemStates.filter { it.needsAttention }
    } else {
        itemStates
    }
    val headerItemsCount = 2 + if (hasBanner) 1 else 0

    // Scroll edited card into view whenever editing starts or switches items
    LaunchedEffect(editingId) {
        if (editingId != -1) {
            val idx = displayedItems.indexOfFirst { it.id == editingId }
            if (idx >= 0) {
                listState.animateScrollToItem(headerItemsCount + idx)
            }
        }
    }

    BackHandler {
        if (editingId != -1) {
            focusManager.clearFocus()
            keyboardController?.hide()
            editingId = -1
        } else {
            onDismiss()
        }
    }

    val emeraldGreen = Color(0xFF10B981)

    // In-window full-screen modal backdrop so Activity WindowInsets.ime always resizes cleanly
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { /* absorb background taps */ }
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Compact Header (stays pinned at top, ~58dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ReceiptLong,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                "Hasil Ekstraksi Nota",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${itemStates.size} Barang terdeteksi",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (scannedResult.overallConfidence > 0) {
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            color = emeraldGreen.copy(alpha = 0.15f),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, emeraldGreen.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.AutoAwesome, null, tint = emeraldGreen, modifier = Modifier.size(12.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    "${scannedResult.overallConfidence}% Akurat",
                                    color = emeraldGreen,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                // Scrollable body containing Shop Info, Review Banner, and Items so edit fields
                // never get crushed to 0 height when the soft keyboard opens.
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp)
                ) {
                    // 1. Editable Shop Info & Receipt Date Card
                    item(key = "shop_info_card") {
                        val supplierBringIntoView = remember { BringIntoViewRequester() }
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .bringIntoViewRequester(supplierBringIntoView)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.Store,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(24.dp).padding(start = 4.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        OutlinedTextField(
                                            value = editableShopName,
                                            onValueChange = { editableShopName = it },
                                            label = { Text("Nama Supplier / Toko") },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .onFocusEvent { state ->
                                                    if (state.isFocused) {
                                                        scope.launch {
                                                            delay(180)
                                                            supplierBringIntoView.bringIntoView()
                                                        }
                                                    }
                                                },
                                            textStyle = MaterialTheme.typography.titleSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            ),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                                unfocusedBorderColor = Color.Transparent,
                                                focusedContainerColor = Color.Transparent,
                                                unfocusedContainerColor = Color.Transparent,
                                            ),
                                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                            keyboardActions = KeyboardActions(
                                                onDone = {
                                                    focusManager.clearFocus()
                                                    keyboardController?.hide()
                                                }
                                            ),
                                            singleLine = true
                                        )
                                        if (!scannedResult.shopAddress.isNullOrBlank()) {
                                            Text(
                                                text = scannedResult.shopAddress,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 16.dp)
                                            )
                                        }
                                    }
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                                val formattedDate = remember(selectedDate) {
                                    SimpleDateFormat("EEEE, dd MMM yyyy", Locale.forLanguageTag("id-ID")).format(Date(selectedDate))
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            focusManager.clearFocus()
                                            keyboardController?.hide()
                                            val cal = Calendar.getInstance().apply { timeInMillis = selectedDate }
                                            DatePickerDialog(
                                                context,
                                                { _, year, month, day ->
                                                    cal.set(year, month, day, 12, 0, 0)
                                                    selectedDate = cal.timeInMillis
                                                },
                                                cal.get(Calendar.YEAR),
                                                cal.get(Calendar.MONTH),
                                                cal.get(Calendar.DAY_OF_MONTH)
                                            ).show()
                                        }
                                        .padding(horizontal = 6.dp, vertical = 6.dp)
                                        .testTag("scan_result_date_row"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            Icons.Default.CalendarToday,
                                            contentDescription = "Tanggal Nota",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                text = "Tanggal Nota",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = formattedDate,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (isDateDetected) emeraldGreen.copy(alpha = 0.14f) else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                                        ) {
                                            Text(
                                                text = if (isDateDetected) "Terdeteksi" else "Hari Ini",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isDateDetected) emeraldGreen else MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                        Icon(
                                            Icons.Default.Edit,
                                            contentDescription = "Ubah Tanggal",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 2. Review & Handwriting Alert Banner
                    if (hasBanner) {
                        item(key = "review_banner") {
                            Surface(
                                color = if (reviewCount > 0) {
                                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (reviewCount > 0) {
                                        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)
                                    } else {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("scan_review_banner")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (reviewCount > 0) Icons.Default.Warning else Icons.Default.CheckCircle,
                                            contentDescription = if (reviewCount > 0) "Item perlu dicek" else "Sudah diverifikasi",
                                            tint = if (reviewCount > 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = if (reviewCount > 0) {
                                                val hwSuffix = if (handwrittenCount > 0) " ($handwrittenCount tulisan tangan)" else ""
                                                "$reviewCount item kurang jelas perlu dicek$hwSuffix"
                                            } else {
                                                "Semua $handwrittenCount item tulisan tangan sudah dicek"
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (reviewCount > 0) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }

                                    if (reviewCount > 0) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            FilterChip(
                                                selected = !effectiveShowOnlyReview,
                                                onClick = { showOnlyNeedsReview = false },
                                                label = { Text("Semua (${itemStates.size})", fontSize = 11.sp) },
                                                modifier = Modifier.testTag("scan_filter_all_chip"),
                                                shape = RoundedCornerShape(10.dp)
                                            )
                                            FilterChip(
                                                selected = effectiveShowOnlyReview,
                                                onClick = { showOnlyNeedsReview = true },
                                                label = { Text("Perlu Dicek ($reviewCount)", fontSize = 11.sp) },
                                                modifier = Modifier.testTag("scan_filter_review_chip"),
                                                shape = RoundedCornerShape(10.dp),
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = MaterialTheme.colorScheme.tertiary,
                                                    selectedLabelColor = MaterialTheme.colorScheme.onTertiary
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 3. Sub-header & Add Item CTA
                    item(key = "items_header") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Daftar Barang Nota:",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            OutlinedButton(
                                onClick = {
                                    showOnlyNeedsReview = false
                                    val id = nextId
                                    val newItem = ScannedItemState(
                                        id = id,
                                        item = ScannedItem(name = "", quantity = 1.0, unit = "pcs", unitPrice = 0.0, totalPrice = 0.0),
                                        isSelected = true,
                                        isVerified = true
                                    )
                                    itemStates = itemStates + newItem
                                    editingId = id
                                    nextId++

                                    scope.launch {
                                        delay(80)
                                        listState.animateScrollToItem(headerItemsCount + itemStates.lastIndex)
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .height(40.dp)
                                    .testTag("scan_add_item_button")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Tambah Item", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // 4. Scanned Item Cards
                    itemsIndexed(displayedItems, key = { _, state -> state.id }) { itemIdx, state ->
                        val item = state.item
                        val isSelected = state.isSelected
                        val isEditing = editingId == state.id
                        val needsAttention = state.needsAttention

                        val dismissState = rememberSwipeToDismissBoxState(
                            confirmValueChange = {
                                if (!isEditing && it == SwipeToDismissBoxValue.EndToStart) {
                                    itemStates = itemStates.filterNot { s -> s.id == state.id }
                                    true
                                } else false
                            }
                        )

                        SwipeToDismissBox(
                            state = dismissState,
                            enableDismissFromStartToEnd = false,
                            enableDismissFromEndToStart = !isEditing,
                            backgroundContent = {
                                val color = when (dismissState.dismissDirection) {
                                    SwipeToDismissBoxValue.EndToStart -> MaterialTheme.colorScheme.errorContainer
                                    else -> Color.Transparent
                                }
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .background(color, RoundedCornerShape(16.dp))
                                        .padding(horizontal = 20.dp),
                                    contentAlignment = Alignment.CenterEnd
                                ) {
                                    if (dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart) {
                                        Icon(Icons.Default.Delete, contentDescription = "Hapus", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            },
                            content = {
                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = when {
                                            isSelected && needsAttention -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.28f)
                                            isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.12f)
                                            else -> MaterialTheme.colorScheme.surface
                                        }
                                    ),
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(
                                        width = if (isSelected && needsAttention) 1.5.dp else 1.dp,
                                        color = when {
                                            isSelected && needsAttention -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.85f)
                                            isSelected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                            else -> MaterialTheme.colorScheme.outlineVariant
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("scan_item_card_${state.id}")
                                ) {
                                    if (isEditing) {
                                        val nameBringIntoView = remember(state.id) { BringIntoViewRequester() }
                                        val qtyRowBringIntoView = remember(state.id) { BringIntoViewRequester() }
                                        val finishBtnBringIntoView = remember(state.id) { BringIntoViewRequester() }

                                        var searchQuery by remember(state.id) { mutableStateOf(item.name) }
                                        var isNameFieldFocused by remember(state.id) { mutableStateOf(false) }

                                        var qtyText by remember(state.id) {
                                            mutableStateOf(formatEditableNumber(item.quantity, allowEmptyZero = false))
                                        }
                                        var priceText by remember(state.id) {
                                            mutableStateOf(formatEditableNumber(item.price, allowEmptyZero = true))
                                        }

                                        // Sync text fields if product suggestion updates item externally
                                        LaunchedEffect(item.name) {
                                            if (item.name != searchQuery) searchQuery = item.name
                                        }
                                        LaunchedEffect(item.price) {
                                            val parsed = priceText.replace(",", ".").toDoubleOrNull() ?: 0.0
                                            if (abs(parsed - item.price) > 0.001) {
                                                priceText = formatEditableNumber(item.price, allowEmptyZero = true)
                                            }
                                        }

                                        val suggestions = remember(searchQuery, productMasterList) {
                                            ProductFuzzyMatcher.findSuggestions(searchQuery, productMasterList, limit = 5)
                                        }

                                        fun bringSectionIntoView(requester: BringIntoViewRequester) {
                                            scope.launch {
                                                delay(180)
                                                listState.animateScrollToItem(headerItemsCount + itemIdx)
                                                requester.bringIntoView()
                                            }
                                        }

                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                OutlinedTextField(
                                                    value = searchQuery,
                                                    onValueChange = { newName ->
                                                        searchQuery = newName
                                                        updateItemState(state.id) { s ->
                                                            s.copy(item = s.item.copy(name = newName))
                                                        }
                                                    },
                                                    label = { Text("Nama Barang") },
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .bringIntoViewRequester(nameBringIntoView)
                                                        .onFocusEvent { focusState ->
                                                            isNameFieldFocused = focusState.isFocused
                                                            if (focusState.isFocused) {
                                                                bringSectionIntoView(nameBringIntoView)
                                                            }
                                                        },
                                                    shape = RoundedCornerShape(12.dp),
                                                    singleLine = true,
                                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                                    trailingIcon = { Icon(Icons.Default.Search, contentDescription = null) }
                                                )

                                                AnimatedVisibility(visible = isNameFieldFocused && suggestions.isNotEmpty()) {
                                                    Surface(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .heightIn(max = 128.dp),
                                                        shape = RoundedCornerShape(12.dp),
                                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.95f),
                                                        tonalElevation = 4.dp
                                                    ) {
                                                        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                                                            suggestions.forEach { product ->
                                                                ListItem(
                                                                    modifier = Modifier.clickable {
                                                                        searchQuery = product.name
                                                                        isNameFieldFocused = false
                                                                        priceText = formatEditableNumber(product.price, allowEmptyZero = true)
                                                                        updateItemState(state.id) { s ->
                                                                            s.copy(
                                                                                item = s.item.copy(
                                                                                    name = product.name,
                                                                                    unitPrice = product.price,
                                                                                    totalPrice = product.price * s.item.quantity,
                                                                                    unit = product.unit.ifBlank { "pcs" }
                                                                                )
                                                                            )
                                                                        }
                                                                    },
                                                                    headlineContent = { Text(product.name, fontWeight = FontWeight.Bold) },
                                                                    supportingContent = {
                                                                        Text(
                                                                            "Satuan Database: ${product.unit}",
                                                                            style = MaterialTheme.typography.bodySmall,
                                                                            color = MaterialTheme.colorScheme.primary
                                                                        )
                                                                    },
                                                                    trailingContent = {
                                                                        Text(
                                                                            "Rp %,.0f".format(product.price),
                                                                            color = MaterialTheme.colorScheme.primary,
                                                                            fontWeight = FontWeight.Bold
                                                                        )
                                                                    },
                                                                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }

                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .bringIntoViewRequester(qtyRowBringIntoView),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                OutlinedTextField(
                                                    value = qtyText,
                                                    onValueChange = { newQty ->
                                                        qtyText = newQty
                                                        val sanitizedQty = newQty.replace(",", ".")
                                                        val doubleVal = sanitizedQty.toDoubleOrNull() ?: 0.0
                                                        updateItemState(state.id) { s ->
                                                            s.copy(
                                                                item = s.item.copy(
                                                                    quantity = doubleVal,
                                                                    totalPrice = s.item.price * doubleVal
                                                                )
                                                            )
                                                        }
                                                    },
                                                    label = { Text("Qty") },
                                                    modifier = Modifier
                                                        .weight(0.9f)
                                                        .onFocusEvent { focusState ->
                                                            if (focusState.isFocused) {
                                                                bringSectionIntoView(qtyRowBringIntoView)
                                                            }
                                                        },
                                                    singleLine = true,
                                                    keyboardOptions = KeyboardOptions(
                                                        keyboardType = KeyboardType.Decimal,
                                                        imeAction = ImeAction.Next
                                                    ),
                                                    shape = RoundedCornerShape(12.dp)
                                                )

                                                OutlinedTextField(
                                                    value = item.unit,
                                                    onValueChange = { newUnit ->
                                                        updateItemState(state.id) { s ->
                                                            s.copy(item = s.item.copy(unit = newUnit))
                                                        }
                                                    },
                                                    label = { Text("Satuan") },
                                                    modifier = Modifier
                                                        .weight(1.0f)
                                                        .onFocusEvent { focusState ->
                                                            if (focusState.isFocused) {
                                                                bringSectionIntoView(qtyRowBringIntoView)
                                                            }
                                                        },
                                                    singleLine = true,
                                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                                    shape = RoundedCornerShape(12.dp)
                                                )

                                                OutlinedTextField(
                                                    value = priceText,
                                                    onValueChange = { newPrice ->
                                                        priceText = newPrice
                                                        val sanitizedPrice = newPrice.replace(",", ".")
                                                        val newUnitPrice = sanitizedPrice.toDoubleOrNull() ?: 0.0
                                                        updateItemState(state.id) { s ->
                                                            s.copy(
                                                                item = s.item.copy(
                                                                    unitPrice = newUnitPrice,
                                                                    totalPrice = newUnitPrice * s.item.quantity
                                                                )
                                                            )
                                                        }
                                                    },
                                                    label = { Text("Harga") },
                                                    modifier = Modifier
                                                        .weight(1.3f)
                                                        .onFocusEvent { focusState ->
                                                            if (focusState.isFocused) {
                                                                bringSectionIntoView(finishBtnBringIntoView)
                                                            }
                                                        },
                                                    singleLine = true,
                                                    keyboardOptions = KeyboardOptions(
                                                        keyboardType = KeyboardType.Number,
                                                        imeAction = ImeAction.Done
                                                    ),
                                                    keyboardActions = KeyboardActions(
                                                        onDone = {
                                                            focusManager.clearFocus()
                                                            keyboardController?.hide()
                                                        }
                                                    ),
                                                    shape = RoundedCornerShape(12.dp)
                                                )
                                            }

                                            // Quick Unit Selection Chips
                                            val quickUnits = remember(availableUnits) {
                                                (listOf("kg", "ons", "pcs", "pack", "slop", "bal", "bks") + availableUnits).distinct()
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                quickUnits.forEach { u ->
                                                    FilterChip(
                                                        selected = item.unit.equals(u, ignoreCase = true),
                                                        onClick = {
                                                            updateItemState(state.id) { s ->
                                                                s.copy(item = s.item.copy(unit = u))
                                                            }
                                                        },
                                                        label = { Text(u, fontSize = 11.sp) },
                                                        shape = RoundedCornerShape(8.dp)
                                                    )
                                                }
                                            }

                                            val matchedInDb = remember(item.name, productMasterList) {
                                                findMatchingProduct(item.name, productMasterList)
                                            }
                                            if (matchedInDb != null) {
                                                Text(
                                                    text = "Satuan produk di database: ${matchedInDb.unit} (disinkronkan otomatis)",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontSize = 11.sp
                                                )
                                            }

                                            Button(
                                                onClick = {
                                                    focusManager.clearFocus()
                                                    keyboardController?.hide()
                                                    updateItemState(state.id) { s ->
                                                        s.copy(
                                                            isVerified = true,
                                                            item = s.item.copy(needsReview = false)
                                                        )
                                                    }
                                                    editingId = -1
                                                },
                                                modifier = Modifier
                                                    .align(Alignment.End)
                                                    .bringIntoViewRequester(finishBtnBringIntoView),
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Selesai")
                                            }
                                        }
                                    } else {
                                        val matchedDb = remember(item.name, productMasterList) {
                                            findMatchingProduct(item.name, productMasterList)
                                        }
                                        val quickSuggestions = remember(item.name, productMasterList, needsAttention) {
                                            if (!needsAttention || productMasterList.isEmpty()) {
                                                emptyList()
                                            } else {
                                                ProductFuzzyMatcher.findSuggestions(item.name, productMasterList, limit = 2)
                                                    .filter { !it.name.equals(item.name, ignoreCase = true) }
                                            }
                                        }

                                        Column {
                                            ListItem(
                                                modifier = Modifier.clickable {
                                                    updateItemState(state.id) { s -> s.copy(isSelected = !s.isSelected) }
                                                },
                                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                                leadingContent = {
                                                    Checkbox(
                                                        checked = isSelected,
                                                        onCheckedChange = { checked ->
                                                            updateItemState(state.id) { s -> s.copy(isSelected = checked) }
                                                        },
                                                        colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary)
                                                    )
                                                },
                                                headlineContent = {
                                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                        Text(
                                                            item.name.ifBlank { "(Barang Tanpa Nama)" },
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (item.name.isNotBlank()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
                                                        )
                                                        Row(
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            if (matchedDb != null) {
                                                                Surface(
                                                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                                                    shape = RoundedCornerShape(6.dp)
                                                                ) {
                                                                    Text(
                                                                        text = "DB: ${matchedDb.unit}",
                                                                        fontSize = 10.sp,
                                                                        fontWeight = FontWeight.ExtraBold,
                                                                        color = MaterialTheme.colorScheme.primary,
                                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                                    )
                                                                }
                                                            }
                                                            if (item.isHandwritten) {
                                                                Surface(
                                                                    color = if (state.isVerified) {
                                                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                                                    } else {
                                                                        MaterialTheme.colorScheme.tertiaryContainer
                                                                    },
                                                                    shape = RoundedCornerShape(6.dp)
                                                                ) {
                                                                    Text(
                                                                        text = if (state.isVerified) "Tulisan Tangan • Dicek" else "Tulisan Tangan",
                                                                        fontSize = 10.sp,
                                                                        fontWeight = FontWeight.Bold,
                                                                        color = if (state.isVerified) {
                                                                            MaterialTheme.colorScheme.onPrimaryContainer
                                                                        } else {
                                                                            MaterialTheme.colorScheme.onTertiaryContainer
                                                                        },
                                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                                    )
                                                                }
                                                            } else if (needsAttention) {
                                                                Surface(
                                                                    color = MaterialTheme.colorScheme.errorContainer,
                                                                    shape = RoundedCornerShape(6.dp)
                                                                ) {
                                                                    Text(
                                                                        text = "Perlu Dicek",
                                                                        fontSize = 10.sp,
                                                                        fontWeight = FontWeight.Bold,
                                                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                },
                                                supportingContent = {
                                                    val qtyDisplay = formatEditableNumber(item.quantity, allowEmptyZero = false)
                                                    Column(
                                                        modifier = Modifier.padding(top = 4.dp),
                                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Text(
                                                            "$qtyDisplay ${item.unit} × Rp %,.0f".format(item.price),
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                        if (needsAttention) {
                                                            Text(
                                                                text = item.reviewReason ?: "Mohon cek kesesuaian nama, qty & harga",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.tertiary,
                                                                fontSize = 11.sp
                                                            )
                                                        }
                                                    }
                                                },
                                                trailingContent = {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Text(
                                                            "Rp %,.0f".format(item.quantity * item.price),
                                                            color = MaterialTheme.colorScheme.primary,
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 14.sp
                                                        )
                                                        IconButton(
                                                            onClick = { editingId = state.id },
                                                            modifier = Modifier.testTag("edit_scan_item_${state.id}")
                                                        ) {
                                                            Icon(
                                                                Icons.Default.Edit,
                                                                contentDescription = "Edit Item",
                                                                modifier = Modifier.size(18.dp),
                                                                tint = MaterialTheme.colorScheme.primary
                                                            )
                                                        }
                                                    }
                                                }
                                            )

                                            // Aksi cepat verifikasi & saran produk untuk item tulisan tangan / perlu dicek
                                            AnimatedVisibility(visible = needsAttention) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(start = 52.dp, end = 12.dp, bottom = 10.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    if (quickSuggestions.isNotEmpty()) {
                                                        Row(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .horizontalScroll(rememberScrollState()),
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                        ) {
                                                            quickSuggestions.forEach { suggestion ->
                                                                FilterChip(
                                                                    selected = false,
                                                                    onClick = {
                                                                        updateItemState(state.id) { s ->
                                                                            val resolvedUnit = suggestion.unit.takeIf { it.isNotBlank() } ?: s.item.unit
                                                                            s.copy(
                                                                                isVerified = true,
                                                                                item = s.item.copy(
                                                                                    name = suggestion.name,
                                                                                    unit = resolvedUnit,
                                                                                    needsReview = false,
                                                                                    reviewReason = null
                                                                                )
                                                                            )
                                                                        }
                                                                    },
                                                                    label = { Text("Ganti: ${suggestion.name}", fontSize = 11.sp) },
                                                                    shape = RoundedCornerShape(8.dp)
                                                                )
                                                            }
                                                        }
                                                    }

                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.End
                                                    ) {
                                                        TextButton(
                                                            onClick = {
                                                                updateItemState(state.id) { s ->
                                                                    s.copy(
                                                                        isVerified = true,
                                                                        item = s.item.copy(needsReview = false)
                                                                    )
                                                                }
                                                            },
                                                            modifier = Modifier
                                                                .height(40.dp)
                                                                .testTag("confirm_review_item_${state.id}")
                                                        ) {
                                                            Icon(
                                                                Icons.Default.CheckCircle,
                                                                contentDescription = null,
                                                                modifier = Modifier.size(16.dp),
                                                                tint = MaterialTheme.colorScheme.primary
                                                            )
                                                            Spacer(Modifier.width(4.dp))
                                                            Text(
                                                                "Sudah Benar",
                                                                fontSize = 12.sp,
                                                                fontWeight = FontWeight.Bold
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        )
                    }

                    if (showDebugOption) {
                        item(key = "debug_log_button") {
                            OutlinedButton(
                                onClick = onShowDebug,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Lihat Log Debug Scan")
                            }
                        }
                    }
                }

                // Compact Fixed Footer (stays cleanly above keyboard & navigation bar)
                val totalSelected = itemStates.filter { it.isSelected }.sumOf { it.item.quantity * it.item.price }

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        HorizontalDivider(
                            modifier = Modifier.padding(bottom = 8.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Total (${itemStates.count { it.isSelected }} Terpilih)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "Rp %,.0f".format(totalSelected),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Black,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(Modifier.width(8.dp))

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = {
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                        onDismiss()
                                    },
                                    modifier = Modifier.testTag("scan_cancel_button")
                                ) {
                                    Text("Batal", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(Modifier.width(4.dp))
                                Button(
                                    onClick = {
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                        val selected = itemStates.filter { it.isSelected }.map { it.item }
                                        onConfirm(selected, editableShopName, selectedDate)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = emeraldGreen),
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("scan_save_button")
                                ) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "Simpan Transaksi",
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1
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
