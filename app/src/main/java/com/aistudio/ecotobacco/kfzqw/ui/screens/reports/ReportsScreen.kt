package com.aistudio.ecotobacco.kfzqw.ui.screens.reports

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aistudio.ecotobacco.kfzqw.data.local.entities.TransactionEntity
import com.aistudio.ecotobacco.kfzqw.data.remote.SyncStatus
import com.aistudio.ecotobacco.kfzqw.ui.components.KeyboardSafeModal
import com.aistudio.ecotobacco.kfzqw.ui.components.bringIntoViewOnFocus
import com.aistudio.ecotobacco.kfzqw.viewmodel.TobaccoViewModel
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ReportsScreen(
    viewModel: TobaccoViewModel,
    onNavigateToTransaction: () -> Unit,
    onNavigateToSettings: () -> Unit,
    initialFilterBy: String = "All Time"
) {
    val context = LocalContext.current
    val transactions by viewModel.transactions.collectAsStateWithLifecycle()
    val customUnits by viewModel.customUnits.collectAsStateWithLifecycle()
    val defaultReportFilter by viewModel.defaultReportFilter.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    var showSyncDialog by remember { mutableStateOf(false) }
    var showDefaultFilterDialog by remember { mutableStateOf(false) }

    var filterBy by remember { mutableStateOf(TobaccoViewModel.normalizeReportFilter(initialFilterBy)) }
    LaunchedEffect(initialFilterBy) {
        filterBy = TobaccoViewModel.normalizeReportFilter(initialFilterBy)
    }
    val filters = TobaccoViewModel.REPORT_FILTER_OPTIONS
    var transactionToEdit by remember { mutableStateOf<TransactionEntity?>(null) }
    var transactionOptionsTarget by remember { mutableStateOf<TransactionEntity?>(null) }
    var baseDate by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var selectedSupplier by remember { mutableStateOf("Semua Supplier") }
    
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var isSelectionMode by remember { mutableStateOf(false) }
    var showBulkSupplierDialog by remember { mutableStateOf(false) }
    var bulkSupplier by remember { mutableStateOf("") }
    var bulkUnit by remember { mutableStateOf("") }
    var transactionToDelete by remember { mutableStateOf<TransactionEntity?>(null) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }

    val filteredTransactions = remember(transactions, filterBy, baseDate, selectedSupplier) {
        val calendar = Calendar.getInstance().apply { timeInMillis = baseDate }
        val start: Long
        val end: Long
        when (filterBy) {
            "Harian" -> {
                calendar.set(Calendar.HOUR_OF_DAY, 0); calendar.set(Calendar.MINUTE, 0); calendar.set(Calendar.SECOND, 0); calendar.set(Calendar.MILLISECOND, 0)
                start = calendar.timeInMillis
                calendar.add(Calendar.DAY_OF_YEAR, 1); end = calendar.timeInMillis
            }
            "Mingguan" -> {
                calendar.set(Calendar.DAY_OF_WEEK, calendar.firstDayOfWeek)
                calendar.set(Calendar.HOUR_OF_DAY, 0); calendar.set(Calendar.MINUTE, 0); calendar.set(Calendar.SECOND, 0); calendar.set(Calendar.MILLISECOND, 0)
                start = calendar.timeInMillis
                calendar.add(Calendar.WEEK_OF_YEAR, 1); end = calendar.timeInMillis
            }
            "Bulanan" -> {
                calendar.set(Calendar.DAY_OF_MONTH, 1)
                calendar.set(Calendar.HOUR_OF_DAY, 0); calendar.set(Calendar.MINUTE, 0); calendar.set(Calendar.SECOND, 0); calendar.set(Calendar.MILLISECOND, 0)
                start = calendar.timeInMillis
                calendar.add(Calendar.MONTH, 1); end = calendar.timeInMillis
            }
            "Tahunan" -> {
                calendar.set(Calendar.DAY_OF_YEAR, 1)
                calendar.set(Calendar.HOUR_OF_DAY, 0); calendar.set(Calendar.MINUTE, 0); calendar.set(Calendar.SECOND, 0); calendar.set(Calendar.MILLISECOND, 0)
                start = calendar.timeInMillis
                calendar.add(Calendar.YEAR, 1); end = calendar.timeInMillis
            }
            else -> { start = 0L; end = Long.MAX_VALUE }
        }
        transactions
            .filter {
                it.date in start until end &&
                    (selectedSupplier == "Semua Supplier" || it.supplier == selectedSupplier)
            }
            .sortedWith(
                compareByDescending<TransactionEntity> { it.date }
                    .thenByDescending { it.timestamp }
                    .thenByDescending { it.id }
            )
    }

    val supplierList = remember(transactions) {
        listOf("Semua Supplier") + transactions.map { it.supplier }.filter { it.isNotBlank() }.distinct().sorted()
    }

    val periodDisplay = remember(filterBy, baseDate) {
        val cal = Calendar.getInstance().apply { timeInMillis = baseDate }
        val today = Calendar.getInstance()

        // Gunakan Locale.getDefault() atau Locale.ROOT untuk format yang aman
        val locale = Locale.getDefault()

        when (filterBy) {
            "Harian" -> {
                val isSameDay = cal.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
                        cal.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR)
                if (isSameDay) "Hari Ini"
                else SimpleDateFormat("dd MMM yyyy", locale).format(cal.time)
            }
            "Mingguan" -> {
                val weekStart = cal.clone() as Calendar
                weekStart.set(Calendar.DAY_OF_WEEK, weekStart.firstDayOfWeek)
                val weekEnd = weekStart.clone() as Calendar
                weekEnd.add(Calendar.DAY_OF_YEAR, 6)
                
                val df = SimpleDateFormat("dd MMM", locale)
                "${df.format(weekStart.time)} - ${df.format(weekEnd.time)}"
            }
            "Bulanan" -> SimpleDateFormat("MMMM yyyy", locale).format(cal.time)
            "Tahunan" -> cal.get(Calendar.YEAR).toString()
            else -> "All Time"
        }
    }

    val groupedSections = remember(filteredTransactions, filterBy) {
        groupTransactionsForReport(
            transactions = filteredTransactions,
            filterBy = filterBy
        )
    }

    val totalSpent = remember(filteredTransactions) { filteredTransactions.sumOf { it.total } }
    val currencyFormatter = remember {
        NumberFormat.getCurrencyInstance(Locale.forLanguageTag("id-ID")).apply {
            maximumFractionDigits = 0
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    if (isSelectionMode) Text("${selectedIds.size} dipilih", fontWeight = FontWeight.Bold)
                    else Text("Rekap Kulakan", fontWeight = FontWeight.ExtraBold)
                },
                navigationIcon = {
                    if (isSelectionMode) {
                        IconButton(onClick = { isSelectionMode = false; selectedIds = emptySet() }) {
                            Icon(Icons.Default.Close, contentDescription = "Batal")
                        }
                    } else {
                        IconButton(onClick = onNavigateToTransaction) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                        }
                    }
                },
                actions = {
                    if (isSelectionMode) {
                        IconButton(onClick = {
                            val selected = transactions.filter { selectedIds.contains(it.id) }
                            bulkSupplier = selected.map { it.supplier }.distinct().singleOrNull() ?: ""
                            bulkUnit = selected.map { it.unit }.distinct().singleOrNull() ?: ""
                            showBulkSupplierDialog = true
                        }) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit transaksi", tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = {
                            showBulkDeleteConfirm = true
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = "Hapus", tint = MaterialTheme.colorScheme.error)
                        }
                    } else {
                        IconButton(onClick = { viewModel.exportTransactionsToCsv(context, filteredTransactions) }) {
                            Icon(Icons.Default.FileDownload, contentDescription = "Export CSV", tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = { showSyncDialog = true }) {
                            Icon(
                                imageVector = when (syncStatus) {
                                    SyncStatus.SYNCED -> Icons.Default.CloudDone
                                    SyncStatus.SYNCING -> Icons.Default.CloudUpload
                                    else -> Icons.Default.CloudQueue
                                },
                                contentDescription = "Sinkronisasi",
                                tint = if (syncStatus == SyncStatus.SYNCED) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(onClick = onNavigateToSettings) {
                            Icon(Icons.Default.Settings, contentDescription = "Pengaturan")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        },
        floatingActionButton = {
            if (!isSelectionMode) {
                FloatingActionButton(
                    modifier = Modifier.navigationBarsPadding(),
                    onClick = onNavigateToTransaction,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = CircleShape
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Tambah Kulakan")
                }
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding).fillMaxSize().imePadding()) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                        Column {
                            Text("TOTAL PENGELUARAN", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(currencyFormatter.format(totalSpent).replace("Rp", "Rp "), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
                        }
                        
                        // Supplier Filter Dropdown
                        var supplierExpanded by remember { mutableStateOf(false) }
                        Box {
                            TextButton(onClick = { supplierExpanded = true }, contentPadding = PaddingValues(0.dp)) {
                                Icon(Icons.Default.FilterAlt, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(4.dp))
                                Text(if (selectedSupplier == "Semua Supplier") "Filter Supplier" else selectedSupplier, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            }
                            DropdownMenu(expanded = supplierExpanded, onDismissRequest = { supplierExpanded = false }, modifier = Modifier.background(MaterialTheme.colorScheme.surface)) {
                                supplierList.forEach { s ->
                                    DropdownMenuItem(text = { Text(s) }, onClick = { selectedSupplier = s; supplierExpanded = false })
                                }
                            }
                        }
                    }
                    
                    Spacer(Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (filterBy != "All Time") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                IconButton(
                                    onClick = {
                                        val cal = Calendar.getInstance().apply { timeInMillis = baseDate }
                                        when (filterBy) {
                                            "Harian" -> cal.add(Calendar.DAY_OF_YEAR, -1)
                                            "Mingguan" -> cal.add(Calendar.WEEK_OF_YEAR, -1)
                                            "Bulanan" -> cal.add(Calendar.MONTH, -1)
                                            "Tahunan" -> cal.add(Calendar.YEAR, -1)
                                        }
                                        baseDate = cal.timeInMillis
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Default.ChevronLeft, "Sebelumnya", tint = MaterialTheme.colorScheme.primary)
                                }

                                Text(
                                    text = periodDisplay,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )

                                IconButton(
                                    onClick = {
                                        val cal = Calendar.getInstance().apply { timeInMillis = baseDate }
                                        when (filterBy) {
                                            "Harian" -> cal.add(Calendar.DAY_OF_YEAR, 1)
                                            "Mingguan" -> cal.add(Calendar.WEEK_OF_YEAR, 1)
                                            "Bulanan" -> cal.add(Calendar.MONTH, 1)
                                            "Tahunan" -> cal.add(Calendar.YEAR, 1)
                                        }
                                        baseDate = cal.timeInMillis
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Default.ChevronRight, "Selanjutnya", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        } else {
                            Text(
                                text = "Semua Waktu",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        var filterExpanded by remember { mutableStateOf(false) }
                        Box {
                            OutlinedCard(
                                onClick = { filterExpanded = true },
                                modifier = Modifier.testTag("report_filter_dropdown"),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(filterBy, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                    Icon(Icons.Default.ArrowDropDown, null, modifier = Modifier.size(20.dp))
                                }
                            }
                            DropdownMenu(
                                expanded = filterExpanded,
                                onDismissRequest = { filterExpanded = false },
                                modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                            ) {
                                filters.forEach { f ->
                                    val isDefaultItem = f == defaultReportFilter
                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = f,
                                                    fontWeight = if (f == filterBy) FontWeight.Bold else FontWeight.Normal
                                                )
                                                if (isDefaultItem) {
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                                    ) {
                                                        Text(
                                                            text = "Default",
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        },
                                        onClick = {
                                            filterBy = f
                                            filterExpanded = false
                                            baseDate = System.currentTimeMillis()
                                        }
                                    )
                                }
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Atur Tampilan Default...",
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.Bookmark,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    onClick = {
                                        filterExpanded = false
                                        showDefaultFilterDialog = true
                                    }
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = { showDefaultFilterDialog = true },
                            modifier = Modifier.testTag("default_report_filter_button"),
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Bookmark,
                                    contentDescription = "Tampilan Default",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Default: $defaultReportFilter",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (filterBy != defaultReportFilter) {
                            TextButton(
                                onClick = {
                                    viewModel.setDefaultReportFilter(filterBy)
                                    Toast.makeText(context, "Tampilan default diubah ke $filterBy", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.testTag("set_default_report_filter_button"),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Jadikan Default",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Tampilan Default",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            if (groupedSections.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .testTag("reports_empty_state"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = "Belum ada transaksi kulakan",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (selectedSupplier == "Semua Supplier") {
                                "Tidak ada catatan kulakan untuk periode $periodDisplay."
                            } else {
                                "Tidak ada catatan kulakan dari $selectedSupplier pada periode $periodDisplay."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("reports_transaction_list"),
                    contentPadding = PaddingValues(top = 0.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    groupedSections.forEach { section ->
                        stickyHeader(key = "header_${section.groupKey}") {
                            TransactionGroupHeader(
                                section = section,
                                currencyFormatter = currencyFormatter
                            )
                        }

                        items(
                            items = section.transactions,
                            key = { it.id }
                        ) { t ->
                            val isSelected = selectedIds.contains(t.id)
                            TransactionItemCard(
                                transaction = t,
                                isSelected = isSelected,
                                isSelectionMode = isSelectionMode,
                                currencyFormatter = currencyFormatter,
                                onClick = {
                                    if (isSelectionMode) {
                                        selectedIds = if (isSelected) selectedIds - t.id else selectedIds + t.id
                                        if (selectedIds.isEmpty()) isSelectionMode = false
                                    } else {
                                        transactionOptionsTarget = t
                                    }
                                },
                                onLongClick = {
                                    if (!isSelectionMode) {
                                        isSelectionMode = true
                                        selectedIds = setOf(t.id)
                                    }
                                },
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (transactionToEdit != null) {
        EditTransactionDialog(
            transaction = transactionToEdit!!,
            viewModel = viewModel,
            onDismiss = { transactionToEdit = null },
            onConfirm = { date, name, qty, price, supplier, unit ->
                viewModel.updateTransaction(transactionToEdit!!.id, date, name, qty, price, supplier, unit)
                transactionToEdit = null
            }
        )
    }

    if (transactionOptionsTarget != null) {
        TransactionOptionsDialog(
            transaction = transactionOptionsTarget!!,
            onDismiss = { transactionOptionsTarget = null },
            onEdit = { transactionToEdit = transactionOptionsTarget; transactionOptionsTarget = null },
            onDelete = {
                transactionToDelete = transactionOptionsTarget
                transactionOptionsTarget = null
            }
        )
    }

    // Confirmation Dialog for Single Transaction Delete
    transactionToDelete?.let { tx ->
        AlertDialog(
            onDismissRequest = { transactionToDelete = null },
            icon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Konfirmasi Hapus Transaksi", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Apakah Anda yakin ingin menghapus transaksi \"${tx.productName}\" " +
                    "(${tx.quantity} ${tx.unit} - ${currencyFormatter.format(tx.total).replace("Rp", "Rp ")})? Data transaksi ini akan dihapus dari laporan."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteTransaction(tx.id)
                        transactionToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Hapus", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { transactionToDelete = null }) {
                    Text("Batal")
                }
            }
        )
    }

    // Confirmation Dialog for Bulk Transaction Delete
    if (showBulkDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showBulkDeleteConfirm = false },
            icon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Konfirmasi Hapus Massal", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Apakah Anda yakin ingin menghapus ${selectedIds.size} transaksi terpilih sekaligus? " +
                    "Tindakan ini tidak dapat dibatalkan."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteTransactions(selectedIds.toList())
                        isSelectionMode = false
                        selectedIds = emptySet()
                        showBulkDeleteConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Hapus Semua (${selectedIds.size})", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showBulkDeleteConfirm = false }) {
                    Text("Batal")
                }
            }
        )
    }

    if (showSyncDialog) {
        SyncDialog(viewModel = viewModel, onDismiss = { showSyncDialog = false })
    }

    if (showBulkSupplierDialog) {
        val focusManager = LocalFocusManager.current
        KeyboardSafeModal(
            onDismiss = { showBulkSupplierDialog = false },
            header = {
                Column {
                    Text(
                        text = "Edit Transaksi Massal",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${selectedIds.size} transaksi dipilih",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            footer = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { showBulkSupplierDialog = false },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Batal", color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = {
                            val cleanBulkUnit = bulkUnit.trim()
                            if (cleanBulkUnit.isNotBlank()) {
                                viewModel.addCustomUnit(cleanBulkUnit)
                            }
                            transactions
                                .filter { selectedIds.contains(it.id) }
                                .forEach { transaction ->
                                    viewModel.updateTransaction(
                                        transaction.id,
                                        transaction.date,
                                        transaction.productName,
                                        transaction.quantity,
                                        transaction.unitPrice,
                                        bulkSupplier.trim(),
                                        cleanBulkUnit.ifBlank { transaction.unit }
                                    )
                                }
                            showBulkSupplierDialog = false
                            isSelectionMode = false
                            selectedIds = emptySet()
                        },
                        modifier = Modifier
                            .weight(1.3f)
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Text("Simpan", fontWeight = FontWeight.Bold)
                    }
                }
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val savedSuppliers = transactions
                    .map { it.supplier.trim() }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .sorted()
                val supplierMatches = savedSuppliers.filter {
                    bulkSupplier.isNotBlank() && it.contains(bulkSupplier.trim(), ignoreCase = true)
                }.take(5)

                OutlinedTextField(
                    value = bulkSupplier,
                    onValueChange = { bulkSupplier = it },
                    label = { Text("Supplier") },
                    placeholder = { Text("Ketik atau pilih supplier tersimpan") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewOnFocus(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary
                    )
                )
                if (supplierMatches.isNotEmpty()) {
                    Text(
                        "Supplier tersimpan:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    supplierMatches.forEach { supplier ->
                        TextButton(
                            onClick = { bulkSupplier = supplier },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                supplier,
                                modifier = Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                val savedUnits = (transactions.map { it.unit } + customUnits)
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .sorted()
                val unitMatches = savedUnits.filter {
                    bulkUnit.isNotBlank() && it.contains(bulkUnit.trim(), ignoreCase = true)
                }.take(5)

                OutlinedTextField(
                    value = bulkUnit,
                    onValueChange = { bulkUnit = it },
                    label = { Text("Satuan") },
                    placeholder = { Text("Ketik atau pilih satuan tersimpan") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewOnFocus(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary
                    )
                )
                if (unitMatches.isNotEmpty()) {
                    Text(
                        "Satuan tersimpan:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    unitMatches.forEach { unit ->
                        TextButton(
                            onClick = { bulkUnit = unit },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                unit,
                                modifier = Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDefaultFilterDialog) {
        AlertDialog(
            onDismissRequest = { showDefaultFilterDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.Bookmark,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = {
                Text("Tampilan Default Rekap Kulakan", fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Pilih periode yang langsung ditampilkan saat membuka Rekap Kulakan:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                    filters.forEach { option ->
                        val isSelected = option == defaultReportFilter
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    viewModel.setDefaultReportFilter(option)
                                    filterBy = option
                                    baseDate = System.currentTimeMillis()
                                    showDefaultFilterDialog = false
                                    Toast.makeText(context, "Tampilan default: $option", Toast.LENGTH_SHORT).show()
                                }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = {
                                    viewModel.setDefaultReportFilter(option)
                                    filterBy = option
                                    baseDate = System.currentTimeMillis()
                                    showDefaultFilterDialog = false
                                    Toast.makeText(context, "Tampilan default: $option", Toast.LENGTH_SHORT).show()
                                }
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = option,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDefaultFilterDialog = false }) {
                    Text("Tutup")
                }
            },
            shape = RoundedCornerShape(24.dp)
        )
    }
    }
}
