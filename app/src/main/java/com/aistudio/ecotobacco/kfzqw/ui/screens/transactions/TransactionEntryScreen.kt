package com.aistudio.ecotobacco.kfzqw.ui.screens.transactions

import android.app.DatePickerDialog
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aistudio.ecotobacco.kfzqw.scanner.ReceiptScannerManager
import com.aistudio.ecotobacco.kfzqw.scanner.model.ScannedReceiptResult
import com.aistudio.ecotobacco.kfzqw.ui.components.UnitManagementDialog
import com.aistudio.ecotobacco.kfzqw.ui.components.bringIntoViewOnFocus
import com.aistudio.ecotobacco.kfzqw.ui.theme.scaled
import com.aistudio.ecotobacco.kfzqw.viewmodel.TobaccoViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class ManualCartItem(
    val id: String = java.util.UUID.randomUUID().toString(),
    val productName: String,
    val quantity: Double,
    val unitPrice: Double,
    val unit: String
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun TransactionEntryScreen(
    viewModel: TobaccoViewModel,
    scannedResult: ScannedReceiptResult? = null,
    onNavigateToScanner: () -> Unit,
    onNavigateBack: () -> Unit
) {
    val products by viewModel.products.collectAsStateWithLifecycle()
    val transactions by viewModel.transactions.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val calendar = Calendar.getInstance()

    var selectedDate by remember { mutableLongStateOf(calendar.timeInMillis) }
    var selectedProduct by remember { mutableStateOf("") }
    var quantity by remember { mutableStateOf("") }
    var unitPrice by remember { mutableStateOf("") }
    var manualItemsList by remember { mutableStateOf(listOf<ManualCartItem>()) }
    var supplier by remember { mutableStateOf("") }
    var supplierExpanded by remember { mutableStateOf(false) }
    var productExpanded by remember { mutableStateOf(false) }

    val savedSuppliers = remember(transactions) {
        transactions
            .map { it.supplier.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.ROOT) }
            .sortedBy { it.lowercase(Locale.ROOT) }
    }

    val unitOptions by viewModel.customUnits.collectAsStateWithLifecycle()
    var selectedUnit by remember { mutableStateOf("kg") }
    var customUnit by remember { mutableStateOf("") }
    var showUnitManagement by remember { mutableStateOf(false) }
    var showCartModal by remember { mutableStateOf(false) }

    var scannedItemsPreview by remember { mutableStateOf<ScannedReceiptResult?>(null) }
    var latestScannerReport by remember { mutableStateOf<String?>(null) }
    var showScannerDebug by remember { mutableStateOf(false) }
    var isCameraDebugEnabled by rememberSaveable { mutableStateOf(false) }

    val matchedProduct = remember(selectedProduct, products) {
        products.find { it.name.trim().equals(selectedProduct.trim(), ignoreCase = true) }
    }

    val parsedQty = quantity.replace(",", ".").toDoubleOrNull() ?: 0.0
    val parsedPrice = unitPrice.replace(",", ".").toDoubleOrNull() ?: 0.0
    val currentInputTotal = if (selectedProduct.isNotBlank() && parsedQty > 0) parsedQty * parsedPrice else 0.0
    val cartItemsTotal = manualItemsList.sumOf { it.quantity * it.unitPrice }
    val totalTransaction = cartItemsTotal + currentInputTotal
    val activeUnit = if (selectedUnit == "Custom") {
        customUnit.ifBlank { "unit" }
    } else selectedUnit

    val currencyFormatter = remember {
        NumberFormat.getCurrencyInstance(Locale.forLanguageTag("id-ID")).apply {
            maximumFractionDigits = 0
        }
    }

    LaunchedEffect(scannedResult) {
        if (scannedResult != null) {
            scannedItemsPreview = scannedResult
            latestScannerReport = scannedResult.parsingReport
            scannedResult.date?.let { selectedDate = it }
            scannedResult.shopName?.let { supplier = it }
        }
    }

    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val actionRowBringIntoViewRequester = remember { BringIntoViewRequester() }
    var isGalleryScanning by remember { mutableStateOf(false) }

    val canAddCurrentItem = selectedProduct.isNotBlank() &&
        quantity.isNotBlank() &&
        unitPrice.isNotBlank() &&
        parsedQty > 0 &&
        parsedPrice >= 0

    val addCurrentItemToCart: () -> Unit = {
        if (canAddCurrentItem) {
            val newItem = ManualCartItem(
                productName = selectedProduct.trim(),
                quantity = parsedQty,
                unitPrice = parsedPrice,
                unit = activeUnit
            )
            manualItemsList = manualItemsList + newItem
            selectedProduct = ""
            quantity = ""
            unitPrice = ""
            Toast.makeText(context, "Item ditambahkan ke daftar kulakan", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Lengkapi nama produk, jumlah, dan harga terlebih dahulu", Toast.LENGTH_SHORT).show()
        }
    }

    val csvPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let { viewModel.importTransactionsFromCsv(context, it) }
    }

    val galleryScanLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            isGalleryScanning = true
            coroutineScope.launch {
                val result = ReceiptScannerManager.scanReceipt(context, uri)
                isGalleryScanning = false
                scannedItemsPreview = result
                latestScannerReport = result.parsingReport
                result.date?.let { selectedDate = it }
                result.shopName?.let { supplier = it }
            }
        }
    }

    val bgColor = MaterialTheme.colorScheme.background
    val primaryColor = MaterialTheme.colorScheme.primary
    val onPrimaryColor = MaterialTheme.colorScheme.onPrimary
    val surfaceColor = MaterialTheme.colorScheme.surface
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val borderColor = MaterialTheme.colorScheme.outlineVariant
    val isDarkSurface = bgColor.luminance() < 0.45f
    val inputFieldBg = if (isDarkSurface) Color(0xFF101513) else surfaceVariant.copy(alpha = 0.45f)

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = bgColor,
            topBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        onClick = onNavigateBack,
                        shape = CircleShape,
                        color = surfaceColor,
                        border = BorderStroke(1.dp, borderColor),
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("transaction_back_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Kembali",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Input Kulakan",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onBackground,
                            fontSize = 17.sp.scaled,
                            maxLines = 1
                        )
                        Text(
                            text = "Catat Pembelian & Stok",
                            style = MaterialTheme.typography.labelSmall,
                            color = primaryColor,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp.scaled,
                            maxLines = 1
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val debugHighlight = isCameraDebugEnabled || latestScannerReport != null
                        Surface(
                            onClick = { showScannerDebug = true },
                            shape = CircleShape,
                            color = if (debugHighlight) primaryColor.copy(alpha = 0.14f) else surfaceColor,
                            border = BorderStroke(
                                1.dp,
                                if (debugHighlight) primaryColor.copy(alpha = 0.35f) else borderColor
                            ),
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("transaction_ocr_debug_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = "Debug Kamera & Log OCR",
                                    tint = if (debugHighlight) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }

                        Surface(
                            onClick = { csvPickerLauncher.launch("text/*") },
                            shape = CircleShape,
                            color = primaryColor.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.28f)),
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("transaction_import_csv_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.FileUpload,
                                    contentDescription = "Import CSV",
                                    tint = primaryColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            },
            bottomBar = {
                val isFormValid = manualItemsList.isNotEmpty() || canAddCurrentItem

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = if (isDarkSurface) Color(0xFF121815) else surfaceColor,
                    shadowElevation = 14.dp,
                    shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                    border = BorderStroke(1.dp, borderColor.copy(alpha = 0.85f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(
                                WindowInsets.navigationBars
                                    .union(WindowInsets.ime)
                                    .only(WindowInsetsSides.Bottom)
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = manualItemsList.isNotEmpty()) {
                                    showCartModal = true
                                }
                                .padding(vertical = 2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = "Total Kulakan",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 11.sp.scaled,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (manualItemsList.isNotEmpty()) {
                                    Surface(
                                        shape = CircleShape,
                                        color = primaryColor.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = "${manualItemsList.size} item",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = primaryColor,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = currencyFormatter.format(totalTransaction).replace("Rp", "Rp "),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (totalTransaction > 0) primaryColor else MaterialTheme.colorScheme.onSurface,
                                fontSize = 18.5.sp.scaled,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (parsedQty > 0) {
                                Text(
                                    text = "$quantity $activeUnit × ${currencyFormatter.format(parsedPrice).replace("Rp", "Rp ")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 10.5.sp.scaled,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        FilledTonalButton(
                            onClick = addCurrentItemToCart,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("sticky_add_to_cart_button"),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 11.dp),
                            border = BorderStroke(
                                1.dp,
                                if (canAddCurrentItem) primaryColor.copy(alpha = 0.45f)
                                else borderColor.copy(alpha = 0.7f)
                            ),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = if (canAddCurrentItem) primaryColor.copy(alpha = 0.18f)
                                else if (isDarkSurface) Color(0xFF19221E) else surfaceVariant.copy(alpha = 0.55f),
                                contentColor = if (canAddCurrentItem) primaryColor
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Tambah ke Daftar",
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Daftar",
                                fontSize = 13.sp.scaled,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1
                            )
                        }

                        Button(
                            onClick = {
                                val itemsToSave = mutableListOf<ManualCartItem>()
                                manualItemsList.forEach { itemsToSave.add(it) }
                                if (selectedProduct.isNotBlank() && parsedQty > 0 && parsedPrice >= 0) {
                                    itemsToSave.add(
                                        ManualCartItem(
                                            productName = selectedProduct.trim(),
                                            quantity = parsedQty,
                                            unitPrice = parsedPrice,
                                            unit = activeUnit
                                        )
                                    )
                                }

                                if (itemsToSave.isNotEmpty()) {
                                    itemsToSave.forEach { item ->
                                        viewModel.addTransaction(
                                            date = selectedDate,
                                            productName = item.productName,
                                            quantity = item.quantity,
                                            unitPrice = item.unitPrice,
                                            supplier = supplier.trim(),
                                            unit = item.unit
                                        )
                                    }
                                    Toast.makeText(context, "${itemsToSave.size} Item Kulakan Berhasil Disimpan!", Toast.LENGTH_SHORT).show()
                                    onNavigateBack()
                                } else {
                                    Toast.makeText(context, "Lengkapi produk, jumlah, dan harga atau tambahkan ke daftar", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("save_transaction_button"),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            enabled = isFormValid,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = primaryColor,
                                contentColor = onPrimaryColor,
                                disabledContainerColor = if (isDarkSurface) Color(0xFF1A2821) else borderColor.copy(alpha = 0.5f),
                                disabledContentColor = if (isDarkSurface) Color(0xFF7B8E84) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "Simpan",
                                fontSize = 13.5.sp.scaled,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        ) { innerPadding: PaddingValues ->
            val scrollState = rememberScrollState()

            Box(modifier = Modifier.fillMaxSize()) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                primaryColor.copy(alpha = if (isDarkSurface) 0.12f else 0.06f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.2f, size.height * 0.04f),
                            radius = size.width * 0.85f
                        ),
                        center = Offset(size.width * 0.2f, size.height * 0.04f),
                        radius = size.width * 0.85f
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            top = innerPadding.calculateTopPadding(),
                            bottom = innerPadding.calculateBottomPadding()
                        )
                        .verticalScroll(scrollState)
                        .padding(
                            start = 14.dp,
                            end = 14.dp,
                            top = 2.dp,
                            bottom = 12.dp
                        )
                        .animateContentSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // --- 1. COMPACT SCAN NOTA OCR BAR ---
                    val heroGradientStart = lerp(Color(0xFF18563C), primaryColor, 0.12f)
                    val heroGradientEnd = lerp(Color(0xFF0E3424), primaryColor, 0.05f)

                    Surface(
                        onClick = onNavigateToScanner,
                        shape = RoundedCornerShape(18.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.30f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hero_scan_nota_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.linearGradient(listOf(heroGradientStart, heroGradientEnd))
                                )
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White.copy(alpha = 0.14f),
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.QrCodeScanner,
                                        contentDescription = "Scan Nota",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Scan Nota",
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White,
                                        fontSize = 14.sp.scaled,
                                        maxLines = 1
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = Color.White.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                                    ) {
                                        Text(
                                            text = "OCR",
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "Kamera atau galeri struk otomatis",
                                    color = Color.White.copy(alpha = 0.8f),
                                    fontSize = 11.sp.scaled,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Button(
                                onClick = onNavigateToScanner,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = primaryColor,
                                    contentColor = onPrimaryColor
                                ),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .height(44.dp)
                                    .testTag("scan_camera_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PhotoCamera,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "Pindai",
                                    fontSize = 13.sp.scaled,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }

                            Surface(
                                onClick = {
                                    galleryScanLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("scan_gallery_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Image,
                                        contentDescription = "Scan Nota dari Galeri",
                                        tint = Color.White,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                    }

                    // --- 2. COMPACT TANGGAL & SUPPLIER CARD ---
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = surfaceColor,
                        border = BorderStroke(1.dp, borderColor)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Compact Date Selector
                                Surface(
                                    onClick = {
                                        val cal = Calendar.getInstance().apply { timeInMillis = selectedDate }
                                        DatePickerDialog(
                                            context,
                                            { _, year, month, day ->
                                                calendar.set(year, month, day)
                                                selectedDate = calendar.timeInMillis
                                            },
                                            cal.get(Calendar.YEAR),
                                            cal.get(Calendar.MONTH),
                                            cal.get(Calendar.DAY_OF_MONTH)
                                        ).show()
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    color = inputFieldBg,
                                    border = BorderStroke(1.dp, borderColor),
                                    modifier = Modifier
                                        .weight(0.84f)
                                        .height(54.dp)
                                        .testTag("transaction_date_picker")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CalendarToday,
                                            contentDescription = "Tanggal Pembelian",
                                            tint = primaryColor,
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Spacer(Modifier.width(7.dp))
                                        Column {
                                            Text(
                                                text = "Tanggal",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontSize = 10.sp.scaled
                                            )
                                            Text(
                                                text = SimpleDateFormat("dd MMM yy", Locale.forLanguageTag("id-ID")).format(Date(selectedDate)),
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontSize = 12.5.sp.scaled,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                // Compact Supplier Dropdown Input
                                ExposedDropdownMenuBox(
                                    expanded = supplierExpanded,
                                    onExpandedChange = {
                                        supplierExpanded = savedSuppliers.isNotEmpty()
                                    },
                                    modifier = Modifier.weight(1.36f)
                                ) {
                                    OutlinedTextField(
                                        value = supplier,
                                        onValueChange = {
                                            supplier = it
                                            supplierExpanded = it.isNotBlank() && savedSuppliers.any { saved ->
                                                saved.contains(it.trim(), ignoreCase = true)
                                            }
                                        },
                                        placeholder = {
                                            Text(
                                                "Supplier / Pengepul",
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontSize = 13.sp.scaled,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.Storefront,
                                                contentDescription = null,
                                                tint = primaryColor,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        trailingIcon = {
                                            if (supplier.isNotBlank()) {
                                                IconButton(onClick = { supplier = "" }) {
                                                    Icon(
                                                        Icons.Default.Clear,
                                                        contentDescription = "Hapus",
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(17.dp)
                                                    )
                                                }
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Default.KeyboardArrowDown,
                                                    contentDescription = "Pilih Supplier",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .menuAnchor()
                                            .bringIntoViewOnFocus()
                                            .testTag("supplier_input"),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = primaryColor,
                                            unfocusedBorderColor = borderColor,
                                            focusedContainerColor = inputFieldBg,
                                            unfocusedContainerColor = inputFieldBg,
                                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                                        )
                                    )

                                    val supplierMatches = remember(supplier, savedSuppliers) {
                                        if (supplier.isBlank()) savedSuppliers
                                        else savedSuppliers.filter { it.contains(supplier.trim(), ignoreCase = true) }
                                    }
                                    ExposedDropdownMenu(
                                        expanded = supplierExpanded && supplierMatches.isNotEmpty(),
                                        onDismissRequest = { supplierExpanded = false },
                                        modifier = Modifier
                                            .background(surfaceColor)
                                            .exposedDropdownSize()
                                    ) {
                                        supplierMatches.take(6).forEach { savedSupplier ->
                                            DropdownMenuItem(
                                                text = { Text(savedSupplier, fontWeight = FontWeight.Medium) },
                                                leadingIcon = {
                                                    Icon(
                                                        Icons.Default.Storefront,
                                                        null,
                                                        tint = primaryColor,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                },
                                                onClick = {
                                                    supplier = savedSupplier
                                                    supplierExpanded = false
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            // Single-line Quick Supplier Chips
                            if (savedSuppliers.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    savedSuppliers.take(8).forEach { chipSupplier ->
                                        val isSelected = supplier.equals(chipSupplier, ignoreCase = true)
                                        Surface(
                                            onClick = {
                                                supplier = if (isSelected) "" else chipSupplier
                                            },
                                            shape = CircleShape,
                                            color = if (isSelected) primaryColor.copy(alpha = 0.16f) else inputFieldBg,
                                            border = BorderStroke(
                                                1.dp,
                                                if (isSelected) primaryColor else borderColor
                                            )
                                        ) {
                                            Text(
                                                text = chipSupplier,
                                                fontSize = 11.sp.scaled,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isSelected) primaryColor else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // --- 3. COMPACT TAMBAH ITEM KULAKAN CARD ---
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = surfaceColor,
                        border = BorderStroke(
                            1.dp,
                            if (currentInputTotal > 0) primaryColor.copy(alpha = 0.4f) else borderColor
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Header Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Tambah Item Kulakan",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 14.5.sp.scaled
                                    )
                                    Surface(
                                        color = primaryColor.copy(alpha = 0.14f),
                                        shape = CircleShape,
                                        border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.25f))
                                    ) {
                                        Text(
                                            text = "0,5",
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = primaryColor
                                        )
                                    }
                                }

                                if (currentInputTotal > 0) {
                                    Text(
                                        text = "Item: ${currencyFormatter.format(currentInputTotal).replace("Rp", "Rp ")}",
                                        fontSize = 12.sp.scaled,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = primaryColor
                                    )
                                } else {
                                    Text(
                                        text = "Dukungan pecahan",
                                        fontSize = 11.sp.scaled,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            // Product Autocomplete Input
                            ExposedDropdownMenuBox(
                                expanded = productExpanded,
                                onExpandedChange = { productExpanded = !productExpanded }
                            ) {
                                OutlinedTextField(
                                    value = selectedProduct,
                                    onValueChange = {
                                        selectedProduct = it
                                        productExpanded = true
                                    },
                                    placeholder = {
                                        Text(
                                            "Nama Produk Tembakau / Barang",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 13.5.sp.scaled,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Inventory2,
                                            contentDescription = null,
                                            tint = primaryColor,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    },
                                    trailingIcon = {
                                        if (selectedProduct.isNotBlank()) {
                                            IconButton(onClick = { selectedProduct = "" }) {
                                                Icon(
                                                    Icons.Default.Clear,
                                                    contentDescription = "Hapus",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        } else {
                                            Icon(
                                                imageVector = Icons.Default.KeyboardArrowDown,
                                                contentDescription = "Pilih Produk",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .menuAnchor()
                                        .bringIntoViewOnFocus()
                                        .testTag("product_name_input"),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = primaryColor,
                                        unfocusedBorderColor = borderColor,
                                        focusedContainerColor = inputFieldBg,
                                        unfocusedContainerColor = inputFieldBg,
                                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                                    )
                                )

                                val matchingProducts = products.filter {
                                    it.name.contains(selectedProduct, ignoreCase = true)
                                }

                                ExposedDropdownMenu(
                                    expanded = productExpanded && matchingProducts.isNotEmpty(),
                                    onDismissRequest = { productExpanded = false },
                                    modifier = Modifier
                                        .background(surfaceColor)
                                        .exposedDropdownSize()
                                ) {
                                    matchingProducts.forEach { product ->
                                        DropdownMenuItem(
                                            text = {
                                                Column {
                                                    Text(product.name, fontWeight = FontWeight.SemiBold)
                                                    Text(
                                                        "Modal: ${currencyFormatter.format(product.price).replace("Rp", "Rp ")} / ${product.unit}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Default.Inventory2,
                                                    contentDescription = null,
                                                    tint = primaryColor,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            },
                                            onClick = {
                                                selectedProduct = product.name
                                                unitPrice = if (product.price > 0) {
                                                    if (product.price % 1.0 == 0.0) product.price.toLong().toString() else product.price.toString()
                                                } else ""

                                                if (product.unit in unitOptions.filter { it != "Custom" }) {
                                                    selectedUnit = product.unit
                                                    customUnit = ""
                                                } else {
                                                    selectedUnit = "Custom"
                                                    customUnit = product.unit
                                                }

                                                productExpanded = false
                                            }
                                        )
                                    }
                                }
                            }

                            // Quick Product Chips
                            if (products.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    products.take(8).forEach { p ->
                                        val isSelected = selectedProduct.equals(p.name, ignoreCase = true)
                                        Surface(
                                            onClick = {
                                                if (isSelected) {
                                                    selectedProduct = ""
                                                } else {
                                                    selectedProduct = p.name
                                                    if (p.price > 0) {
                                                        unitPrice = if (p.price % 1.0 == 0.0) p.price.toLong().toString() else p.price.toString()
                                                    }
                                                    if (p.unit in unitOptions.filter { it != "Custom" }) {
                                                        selectedUnit = p.unit
                                                        customUnit = ""
                                                    } else {
                                                        selectedUnit = "Custom"
                                                        customUnit = p.unit
                                                    }
                                                }
                                            },
                                            shape = CircleShape,
                                            color = if (isSelected) primaryColor.copy(alpha = 0.16f) else inputFieldBg,
                                            border = BorderStroke(
                                                1.dp,
                                                if (isSelected) primaryColor else borderColor
                                            )
                                        ) {
                                            Text(
                                                text = p.name,
                                                fontSize = 11.sp.scaled,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isSelected) primaryColor else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // Compact Inline Satuan Row + Kelola
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Satuan:",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp.scaled
                                )
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    unitOptions.forEach { opt ->
                                        val isSelected = selectedUnit == opt
                                        Surface(
                                            onClick = { selectedUnit = opt },
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (isSelected) primaryColor else inputFieldBg,
                                            border = if (isSelected) null else BorderStroke(1.dp, borderColor),
                                            modifier = Modifier.heightIn(min = 32.dp)
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                                            ) {
                                                Text(
                                                    text = opt,
                                                    fontSize = 12.sp.scaled,
                                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                    color = if (isSelected) onPrimaryColor else MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }
                                    val isCustomSelected = selectedUnit == "Custom"
                                    Surface(
                                        onClick = { selectedUnit = "Custom" },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isCustomSelected) primaryColor else inputFieldBg,
                                        border = if (isCustomSelected) null else BorderStroke(1.dp, borderColor),
                                        modifier = Modifier.heightIn(min = 32.dp)
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        ) {
                                            Text(
                                                text = "Lainnya",
                                                fontSize = 12.sp.scaled,
                                                fontWeight = if (isCustomSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                color = if (isCustomSelected) onPrimaryColor else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                                Surface(
                                    onClick = { showUnitManagement = true },
                                    shape = RoundedCornerShape(10.dp),
                                    color = primaryColor.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.25f)),
                                    modifier = Modifier.heightIn(min = 32.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Settings,
                                            contentDescription = "Kelola Satuan",
                                            tint = primaryColor,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = "Kelola",
                                            fontSize = 11.sp.scaled,
                                            fontWeight = FontWeight.Bold,
                                            color = primaryColor
                                        )
                                    }
                                }
                            }

                            if (selectedUnit == "Custom") {
                                OutlinedTextField(
                                    value = customUnit,
                                    onValueChange = { customUnit = it },
                                    placeholder = { Text("Satuan Kustom (contoh: ikat, ball)", fontSize = 13.sp) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .bringIntoViewOnFocus(),
                                    shape = RoundedCornerShape(12.dp),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = primaryColor,
                                        unfocusedBorderColor = borderColor,
                                        focusedContainerColor = inputFieldBg,
                                        unfocusedContainerColor = inputFieldBg
                                    )
                                )
                            }

                            // Side-by-side Quantity & Price
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = quantity,
                                    onValueChange = { quantity = it },
                                    placeholder = {
                                        Text(
                                            "Jumlah ($activeUnit)",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 13.sp.scaled,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .bringIntoViewOnFocus()
                                        .testTag("quantity_input"),
                                    shape = RoundedCornerShape(14.dp),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Decimal,
                                        imeAction = ImeAction.Next
                                    ),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = primaryColor,
                                        unfocusedBorderColor = borderColor,
                                        focusedContainerColor = inputFieldBg,
                                        unfocusedContainerColor = inputFieldBg,
                                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                                    )
                                )

                                OutlinedTextField(
                                    value = unitPrice,
                                    onValueChange = { unitPrice = it },
                                    placeholder = {
                                        Text(
                                            "Harga / $activeUnit",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 13.sp.scaled,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    prefix = if (unitPrice.isNotEmpty()) {
                                        { Text("Rp ", fontWeight = FontWeight.Bold, color = primaryColor) }
                                    } else null,
                                    modifier = Modifier
                                        .weight(1f)
                                        .bringIntoViewOnFocus()
                                        .testTag("unit_price_input"),
                                    shape = RoundedCornerShape(14.dp),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Number,
                                        imeAction = ImeAction.Done
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onDone = {
                                            focusManager.clearFocus()
                                            coroutineScope.launch {
                                                delay(120L)
                                                actionRowBringIntoViewRequester.bringIntoView()
                                            }
                                        }
                                    ),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = primaryColor,
                                        unfocusedBorderColor = borderColor,
                                        focusedContainerColor = inputFieldBg,
                                        unfocusedContainerColor = inputFieldBg,
                                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                                    )
                                )
                            }

                            // Quick Qty Preset Chips & Steppers
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Qty:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.5.sp.scaled
                                )
                                listOf(0.5, 1.0, 2.0, 5.0, 10.0, 25.0).forEach { presetVal ->
                                    val label = if (presetVal == 0.5) "0,5" else "+${presetVal.toLong()}"
                                    val isHalf = presetVal == 0.5
                                    Surface(
                                        onClick = {
                                            val current = quantity.replace(",", ".").toDoubleOrNull() ?: 0.0
                                            val next = if (isHalf && current == 0.0) 0.5 else current + presetVal
                                            quantity = if (next % 1.0 == 0.0) next.toLong().toString() else String.format(Locale.US, "%.1f", next)
                                        },
                                        shape = RoundedCornerShape(9.dp),
                                        color = primaryColor.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.24f)),
                                        modifier = Modifier.heightIn(min = 31.dp)
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = label,
                                                fontSize = 11.5.sp.scaled,
                                                fontWeight = FontWeight.Bold,
                                                color = primaryColor
                                            )
                                        }
                                    }
                                }

                                Surface(
                                    onClick = {
                                        val current = quantity.replace(",", ".").toDoubleOrNull() ?: 0.0
                                        val next = (current - 0.5).coerceAtLeast(0.0)
                                        quantity = if (next % 1.0 == 0.0) next.toLong().toString() else String.format(Locale.US, "%.1f", next)
                                    },
                                    shape = RoundedCornerShape(9.dp),
                                    color = inputFieldBg,
                                    border = BorderStroke(1.dp, borderColor),
                                    modifier = Modifier.size(31.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Default.Remove,
                                            contentDescription = "Kurangi 0,5",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                                Surface(
                                    onClick = {
                                        val current = quantity.replace(",", ".").toDoubleOrNull() ?: 0.0
                                        val next = current + 0.5
                                        quantity = if (next % 1.0 == 0.0) next.toLong().toString() else String.format(Locale.US, "%.1f", next)
                                    },
                                    shape = RoundedCornerShape(9.dp),
                                    color = inputFieldBg,
                                    border = BorderStroke(1.dp, borderColor),
                                    modifier = Modifier.size(31.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Default.Add,
                                            contentDescription = "Tambah 0,5",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }

                                Surface(
                                    onClick = { quantity = "" },
                                    shape = RoundedCornerShape(9.dp),
                                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.08f),
                                    modifier = Modifier.heightIn(min = 31.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            "Reset",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.error,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }

                            // Compact Smart Insight & Master Price Strip
                            val hasMasterPriceApply = matchedProduct != null &&
                                matchedProduct.price > 0 &&
                                unitPrice != matchedProduct.price.toLong().toString()
                            val hasSellingInsight = matchedProduct != null && matchedProduct.sellingPrice > 0

                            if (hasMasterPriceApply || hasSellingInsight) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp),
                                    color = primaryColor.copy(alpha = 0.09f),
                                    border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.22f))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        if (hasSellingInsight && matchedProduct != null) {
                                            val potentialRevenue = parsedQty * matchedProduct.sellingPrice
                                            val potentialProfit = potentialRevenue - currentInputTotal
                                            val profitMarginPct = if (currentInputTotal > 0) ((potentialProfit / currentInputTotal) * 100) else 0.0
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.TrendingUp,
                                                    contentDescription = null,
                                                    tint = primaryColor,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(Modifier.width(5.dp))
                                                Text(
                                                    text = "Jual ${currencyFormatter.format(matchedProduct.sellingPrice).replace("Rp", "Rp ")} • Margin +${String.format(Locale.US, "%.0f", profitMarginPct)}%",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        } else if (matchedProduct != null) {
                                            Text(
                                                text = "Master: ${currencyFormatter.format(matchedProduct.price).replace("Rp", "Rp ")}",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }

                                        if (hasMasterPriceApply && matchedProduct != null) {
                                            Surface(
                                                onClick = {
                                                    unitPrice = if (matchedProduct.price % 1.0 == 0.0) {
                                                        matchedProduct.price.toLong().toString()
                                                    } else matchedProduct.price.toString()
                                                },
                                                shape = RoundedCornerShape(8.dp),
                                                color = primaryColor.copy(alpha = 0.16f)
                                            ) {
                                                Text(
                                                    text = "Pakai Master",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = primaryColor,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Add to List + View Cart Row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .bringIntoViewRequester(actionRowBringIntoViewRequester),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = addCurrentItemToCart,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("add_to_cart_button"),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = primaryColor,
                                        contentColor = onPrimaryColor
                                    )
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Tambah ke Daftar",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 13.5.sp.scaled,
                                        maxLines = 1
                                    )
                                }

                                if (manualItemsList.isNotEmpty()) {
                                    FilledTonalButton(
                                        onClick = { showCartModal = true },
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("open_cart_modal_button"),
                                        shape = RoundedCornerShape(14.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp),
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = primaryColor.copy(alpha = 0.16f),
                                            contentColor = primaryColor
                                        )
                                    ) {
                                        Icon(
                                            Icons.Default.ShoppingCart,
                                            contentDescription = "Lihat Daftar",
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = "Daftar (${manualItemsList.size})",
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 12.5.sp.scaled,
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

        // Modal & Dialog Overlays inside root Box
        if (isGalleryScanning) {
            AlertDialog(
                onDismissRequest = {},
                containerColor = surfaceColor,
                title = { Text("Membaca Nota Galeri...", fontWeight = FontWeight.Bold) },
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(32.dp), color = primaryColor)
                        Text("Mendeteksi daftar barang, tanggal, dan harga...", style = MaterialTheme.typography.bodyMedium)
                    }
                },
                confirmButton = {}
            )
        }

        if (scannedItemsPreview != null) {
            ScanResultDialog(
                scannedResult = scannedItemsPreview!!,
                productMasterList = products,
                availableUnits = unitOptions,
                showDebugOption = isCameraDebugEnabled,
                onShowDebug = { showScannerDebug = true },
                onConfirm = { itemsToSave, supplierName, confirmedDate ->
                    if (itemsToSave.isNotEmpty()) {
                        supplier = supplierName
                        selectedDate = confirmedDate
                        viewModel.addScannedTransactions(itemsToSave, supplierName, confirmedDate)
                        scannedItemsPreview = null
                        onNavigateBack()
                    } else {
                        Toast.makeText(context, "Pilih minimal 1 item!", Toast.LENGTH_SHORT).show()
                    }
                },
                onDismiss = {
                    scannedItemsPreview = null
                }
            )
        }

        if (showUnitManagement) {
            UnitManagementDialog(
                units = unitOptions,
                onAdd = { viewModel.addCustomUnit(it) },
                onUpdate = { old, new -> viewModel.updateCustomUnit(old, new) },
                onDelete = { viewModel.deleteCustomUnit(it) },
                onDismiss = { showUnitManagement = false }
            )
        }

        if (showCartModal) {
            ManualCartModal(
                items = manualItemsList,
                currencyFormatter = currencyFormatter,
                primaryColor = primaryColor,
                surfaceColor = surfaceColor,
                inputFieldBg = inputFieldBg,
                borderColor = borderColor,
                onRemoveItem = { id ->
                    manualItemsList = manualItemsList.filter { it.id != id }
                },
                onClearAll = {
                    manualItemsList = emptyList()
                    showCartModal = false
                },
                onDismiss = { showCartModal = false }
            )
        }

        if (showScannerDebug) {
            ScannerDebugModal(
                isCameraDebugEnabled = isCameraDebugEnabled,
                latestScannerReport = latestScannerReport,
                primaryColor = primaryColor,
                surfaceColor = surfaceColor,
                inputFieldBg = inputFieldBg,
                borderColor = borderColor,
                onToggleDebug = { isCameraDebugEnabled = it },
                onDismiss = { showScannerDebug = false }
            )
        }
    }
}
