package com.aistudio.ecotobacco.kfzqw.ui.screens.settings

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.ecotobacco.kfzqw.ui.components.bringIntoViewOnFocus
import com.aistudio.ecotobacco.kfzqw.viewmodel.TobaccoViewModel
import com.aistudio.ecotobacco.kfzqw.widget.TobaccoAppWidgetProvider
import com.aistudio.ecotobacco.kfzqw.widget.WidgetDisplayConfig
import com.aistudio.ecotobacco.kfzqw.widget.WidgetKulakanPeriod
import com.aistudio.ecotobacco.kfzqw.widget.WidgetMetricsCalculator
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun WidgetEditorSection(viewModel: TobaccoViewModel) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val config by viewModel.widgetDisplayConfig.collectAsState()
    val transactions by viewModel.transactions.collectAsState()
    val plans by viewModel.procurementPlans.collectAsState()
    val products by viewModel.products.collectAsState()

    val filteredTx = remember(transactions, config.kulakanPeriod) {
        WidgetMetricsCalculator.filterTransactionsByPeriod(transactions, config.kulakanPeriod)
    }
    val previewAmount = remember(filteredTx) { filteredTx.sumOf { it.total } }
    val previewCount = filteredTx.size
    val previewQty = remember(filteredTx) { filteredTx.sumOf { it.quantity } }
    val activePlansCount = plans.size
    val pendingPlanItems = remember(plans) {
        plans.sumOf { plan -> plan.items.count { !it.isBought } }
    }
    val totalProducts = products.size

    val isDefaultConfig = config == WidgetDisplayConfig()

    PremiumSettingSection(title = "Kustomisasi Widget Layar Utama") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // 1. Live Interactive Preview Card
            WidgetLivePreviewCard(
                config = config,
                totalKulakanAmount = previewAmount,
                totalKulakanCount = previewCount,
                totalKulakanQty = previewQty,
                activePlansCount = activePlansCount,
                pendingItemsCount = pendingPlanItems,
                totalProductsCount = totalProducts
            )

            // 2. Editor Controls Card
            PremiumCardGroup {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Quick Preset Strip
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Preset Tata Letak Cepat",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            WidgetLayoutPresetChip(
                                label = "Lengkap",
                                isSelected = config.showKulakanCard && config.showKulakanStats &&
                                    config.showPlansCard && config.showStockCard &&
                                    config.showInputButton && config.showPlanButton,
                                modifier = Modifier.weight(1f),
                                testTag = "widget_preset_full",
                                onClick = {
                                    viewModel.updateWidgetDisplayConfig {
                                        it.copy(
                                            showKulakanCard = true,
                                            showKulakanStats = true,
                                            showPlansCard = true,
                                            showStockCard = true,
                                            showInputButton = true,
                                            showPlanButton = true,
                                            showTimestampAndBadge = true,
                                            showRefreshButton = true
                                        )
                                    }
                                }
                            )
                            WidgetLayoutPresetChip(
                                label = "Ringkas",
                                isSelected = config.showKulakanCard && !config.showPlansCard &&
                                    !config.showStockCard && config.showInputButton && !config.showPlanButton,
                                modifier = Modifier.weight(1f),
                                testTag = "widget_preset_minimal",
                                onClick = {
                                    viewModel.updateWidgetDisplayConfig {
                                        it.copy(
                                            showKulakanCard = true,
                                            showKulakanStats = true,
                                            showPlansCard = false,
                                            showStockCard = false,
                                            showInputButton = true,
                                            showPlanButton = false,
                                            showTimestampAndBadge = true,
                                            showRefreshButton = true
                                        )
                                    }
                                }
                            )
                            WidgetLayoutPresetChip(
                                label = "Tombol Cepat",
                                isSelected = !config.showKulakanCard && !config.showPlansCard &&
                                    !config.showStockCard && config.showInputButton && config.showPlanButton,
                                modifier = Modifier.weight(1f),
                                testTag = "widget_preset_actions_only",
                                onClick = {
                                    viewModel.updateWidgetDisplayConfig {
                                        it.copy(
                                            showKulakanCard = false,
                                            showPlansCard = false,
                                            showStockCard = false,
                                            showInputButton = true,
                                            showPlanButton = true,
                                            showTimestampAndBadge = false,
                                            showRefreshButton = false
                                        )
                                    }
                                }
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                    // Editable Widget Title
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Judul / Nama Toko di Widget",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedTextField(
                            value = config.headerTitle,
                            onValueChange = { newText ->
                                val clipped = newText.take(WidgetDisplayConfig.MAX_HEADER_LENGTH)
                                viewModel.updateWidgetDisplayConfig { it.copy(headerTitle = clipped) }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                }
                            ),
                            placeholder = { Text(WidgetDisplayConfig.DEFAULT_HEADER_TITLE) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Storefront,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            trailingIcon = {
                                if (config.headerTitle != WidgetDisplayConfig.DEFAULT_HEADER_TITLE) {
                                    IconButton(
                                        onClick = {
                                            viewModel.updateWidgetDisplayConfig {
                                                it.copy(headerTitle = WidgetDisplayConfig.DEFAULT_HEADER_TITLE)
                                            }
                                        },
                                        modifier = Modifier.testTag("widget_reset_title_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.RestartAlt,
                                            contentDescription = "Kembalikan judul default"
                                        )
                                    }
                                }
                            },
                            supportingText = {
                                Text(
                                    text = "Maks. ${WidgetDisplayConfig.MAX_HEADER_LENGTH} karakter (${config.headerTitle.length}/${WidgetDisplayConfig.MAX_HEADER_LENGTH})",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .bringIntoViewOnFocus()
                                .testTag("widget_title_input")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                    // Period Selector for Kulakan Card
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Periode Nominal Kulakan di Widget",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Pilih rentang waktu yang dihitung pada kartu utama widget",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            WidgetKulakanPeriod.entries.forEach { period ->
                                val isSelected = config.kulakanPeriod == period
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            viewModel.updateWidgetDisplayConfig {
                                                it.copy(kulakanPeriod = period)
                                            }
                                        }
                                        .testTag("widget_period_${period.key}"),
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                    },
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        }
                                    )
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = period.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                    // Component Visibility Toggles
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Elemen yang Tampil",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )

                        WidgetElementSwitchRow(
                            title = "Kartu Total Kulakan",
                            subtitle = "Nominal Rp belanja sesuai periode pilihan",
                            icon = Icons.Default.ShoppingCart,
                            checked = config.showKulakanCard,
                            testTag = "widget_toggle_kulakan_card",
                            onCheckedChange = { checked ->
                                viewModel.updateWidgetDisplayConfig { it.copy(showKulakanCard = checked) }
                            }
                        )

                        AnimatedVisibility(
                            visible = config.showKulakanCard,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            WidgetElementSwitchRow(
                                title = "Detail Transaksi & Berat (kg)",
                                subtitle = "Sub-baris jumlah transaksi & total kg",
                                icon = Icons.Default.Tune,
                                checked = config.showKulakanStats,
                                isSubItem = true,
                                testTag = "widget_toggle_kulakan_stats",
                                onCheckedChange = { checked ->
                                    viewModel.updateWidgetDisplayConfig { it.copy(showKulakanStats = checked) }
                                }
                            )
                        }

                        WidgetElementSwitchRow(
                            title = "Kartu Rencana Belanja",
                            subtitle = "Jumlah rencana aktif & item belum terbeli",
                            icon = Icons.Default.Assignment,
                            checked = config.showPlansCard,
                            testTag = "widget_toggle_plans_card",
                            onCheckedChange = { checked ->
                                viewModel.updateWidgetDisplayConfig { it.copy(showPlansCard = checked) }
                            }
                        )

                        WidgetElementSwitchRow(
                            title = "Kartu Katalog Stok",
                            subtitle = "Total produk terdaftar (widget ukuran sedang & besar)",
                            icon = Icons.Default.Inventory2,
                            checked = config.showStockCard,
                            testTag = "widget_toggle_stock_card",
                            onCheckedChange = { checked ->
                                viewModel.updateWidgetDisplayConfig { it.copy(showStockCard = checked) }
                            }
                        )

                        WidgetElementSwitchRow(
                            title = "Tombol + Input Kulakan",
                            subtitle = "Jalan pintas catat belanja langsung dari home screen",
                            icon = Icons.Default.Add,
                            checked = config.showInputButton,
                            testTag = "widget_toggle_input_btn",
                            onCheckedChange = { checked ->
                                viewModel.updateWidgetDisplayConfig { it.copy(showInputButton = checked) }
                            }
                        )

                        WidgetElementSwitchRow(
                            title = "Tombol + Bikin Rencana",
                            subtitle = "Jalan pintas tambah rencana belanja baru",
                            icon = Icons.Default.PlaylistAdd,
                            checked = config.showPlanButton,
                            testTag = "widget_toggle_plan_btn",
                            onCheckedChange = { checked ->
                                viewModel.updateWidgetDisplayConfig { it.copy(showPlanButton = checked) }
                            }
                        )

                        WidgetElementSwitchRow(
                            title = "Badge Periode & Jam Update",
                            subtitle = "Info tanggal/periode & jam pembaruan WIB",
                            icon = Icons.Default.Schedule,
                            checked = config.showTimestampAndBadge,
                            testTag = "widget_toggle_timestamp",
                            onCheckedChange = { checked ->
                                viewModel.updateWidgetDisplayConfig { it.copy(showTimestampAndBadge = checked) }
                            }
                        )

                        WidgetElementSwitchRow(
                            title = "Tombol Segarkan (Refresh)",
                            subtitle = "Ikon muat ulang data di pojok kanan atas widget",
                            icon = Icons.Default.Refresh,
                            checked = config.showRefreshButton,
                            testTag = "widget_toggle_refresh",
                            onCheckedChange = { checked ->
                                viewModel.updateWidgetDisplayConfig { it.copy(showRefreshButton = checked) }
                            }
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                    // Action Buttons: Pin & Reset
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (!isDefaultConfig) {
                            OutlinedButton(
                                onClick = {
                                    viewModel.resetWidgetDisplayConfig()
                                    Toast.makeText(
                                        context,
                                        "Tampilan widget dikembalikan ke default",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("widget_reset_all_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.RestartAlt,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Reset", fontWeight = FontWeight.SemiBold)
                            }
                        }

                        Button(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    val appWidgetManager = context.getSystemService(AppWidgetManager::class.java)
                                    val myProvider = ComponentName(context, TobaccoAppWidgetProvider::class.java)
                                    if (appWidgetManager != null && appWidgetManager.isRequestPinAppWidgetSupported) {
                                        appWidgetManager.requestPinAppWidget(myProvider, null, null)
                                    } else {
                                        Toast.makeText(
                                            context,
                                            "Tekan lama area kosong layar utama HP Anda > pilih Widget",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                } else {
                                    Toast.makeText(
                                        context,
                                        "Tekan lama area kosong layar utama HP Anda > pilih Widget",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("widget_pin_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Widgets,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Pasang Widget ke Layar Utama",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetLayoutPresetChip(
    label: String,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        },
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun WidgetElementSwitchRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    checked: Boolean,
    testTag: String,
    isSubItem: Boolean = false,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(
                start = if (isSubItem) 18.dp else 4.dp,
                end = 4.dp,
                top = 8.dp,
                bottom = 8.dp
            )
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (checked) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
            },
            modifier = Modifier.size(if (isSubItem) 34.dp else 38.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (checked) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(if (isSubItem) 18.dp else 20.dp)
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun WidgetLivePreviewCard(
    config: WidgetDisplayConfig,
    totalKulakanAmount: Double,
    totalKulakanCount: Int,
    totalKulakanQty: Double,
    activePlansCount: Int,
    pendingItemsCount: Int,
    totalProductsCount: Int
) {
    val formattedRp = remember(totalKulakanAmount) {
        "Rp " + NumberFormat.getNumberInstance(Locale("id", "ID")).format(totalKulakanAmount.toLong())
    }
    val formattedQty = remember(totalKulakanQty) {
        if (totalKulakanQty % 1.0 == 0.0) {
            totalKulakanQty.toLong().toString()
        } else {
            String.format(Locale.getDefault(), "%.1f", totalKulakanQty)
        }
    }
    val badgeText = remember(config.kulakanPeriod) {
        WidgetMetricsCalculator.formatPeriodBadge(config.kulakanPeriod, isFullWidth = true)
    }
    val currentTimeText = remember {
        SimpleDateFormat("HH:mm 'WIB'", Locale.getDefault()).format(Date())
    }

    // Preview canvas simulating a colorful dark home screen wallpaper behind frosted glass
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF0A2422),
                        Color(0xFF0B1C32),
                        Color(0xFF17213B)
                    )
                )
            )
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x4D10B981), Color.Transparent),
                    center = Offset(size.width * 0.18f, size.height * 0.35f),
                    radius = size.width * 0.52f
                ),
                center = Offset(size.width * 0.18f, size.height * 0.35f),
                radius = size.width * 0.52f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x400EA5E9), Color.Transparent),
                    center = Offset(size.width * 0.84f, size.height * 0.72f),
                    radius = size.width * 0.48f
                ),
                center = Offset(size.width * 0.84f, size.height * 0.72f),
                radius = size.width * 0.48f
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "PRATINJAU LANGSUNG WIDGET",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFFCBD5E1),
                    letterSpacing = 0.8.sp
                )
                Surface(
                    shape = CircleShape,
                    color = Color(0xFF10B981).copy(alpha = 0.22f)
                ) {
                    Text(
                        text = "${config.activeSectionCount()} aktif • Tiket Kaca",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF6EE7B7),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            // Actual Widget Frame Mirroring the Torn Receipt Glass Ticket
            val ticketGlassFill = Color(0xA80D1C2B)
            val ticketRimColor = Color(0x66A9CBE8)
            val ticketTopRimColor = Color(0x80CBE6FF)

            Column(modifier = Modifier.fillMaxWidth()) {
                // Serrated Top Receipt Edge
                TicketPreviewZigzagEdge(
                    isTop = true,
                    fillColor = ticketGlassFill,
                    strokeColor = ticketTopRimColor
                )

                // Ticket Header Band
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ticketGlassFill)
                ) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        drawLine(
                            color = ticketRimColor,
                            start = Offset(0.5.dp.toPx(), 0f),
                            end = Offset(0.5.dp.toPx(), size.height),
                            strokeWidth = 1.dp.toPx()
                        )
                        drawLine(
                            color = ticketRimColor,
                            start = Offset(size.width - 0.5.dp.toPx(), 0f),
                            end = Offset(size.width - 0.5.dp.toPx(), size.height),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Inventory2,
                            contentDescription = null,
                            tint = Color(0xFFF59E0B),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = config.resolvedFullTitle(),
                            color = Color(0xFFF59E0B),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (config.showTimestampAndBadge) {
                            Spacer(Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0x400F2738),
                                border = BorderStroke(0.8.dp, Color(0x5989B8DC))
                            ) {
                                Text(
                                    text = badgeText,
                                    color = Color(0xFFE2E8F0),
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        if (config.showTimestampAndBadge) {
                            Text(
                                text = currentTimeText,
                                color = Color(0xFFCBD5E1),
                                fontSize = 9.5.sp,
                                maxLines = 1
                            )
                        }
                        if (config.showRefreshButton) {
                            Spacer(Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = Color(0x47223F5C),
                                border = BorderStroke(1.dp, Color(0x66A9CBE8)),
                                modifier = Modifier.size(22.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Signature Perforated Tear Line with Semicircular Side Notches
                TicketPreviewNotchTearRow(
                    fillColor = ticketGlassFill,
                    strokeColor = ticketRimColor,
                    dashColor = Color(0x80BFE0F8)
                )

                // Ticket Content Body Band
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ticketGlassFill)
                ) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        drawLine(
                            color = ticketRimColor,
                            start = Offset(0.5.dp.toPx(), 0f),
                            end = Offset(0.5.dp.toPx(), size.height),
                            strokeWidth = 1.dp.toPx()
                        )
                        drawLine(
                            color = ticketRimColor,
                            start = Offset(size.width - 0.5.dp.toPx(), 0f),
                            end = Offset(size.width - 0.5.dp.toPx(), size.height),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {

                    // Metric Grid
                    AnimatedVisibility(
                        visible = config.hasAnyMetricCard(),
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (config.showKulakanCard) {
                                Surface(
                                    modifier = Modifier
                                        .weight(1.15f)
                                        .fillMaxHeight(),
                                    shape = RoundedCornerShape(11.dp),
                                    color = Color(0x5C10473A),
                                    border = BorderStroke(1.dp, Color(0x6634D399))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ShoppingCart,
                                                contentDescription = null,
                                                tint = Color(0xFF34D399),
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Text(
                                                text = config.kulakanPeriod.widgetLabel,
                                                color = Color(0xFF34D399),
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = formattedRp,
                                            color = Color.White,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (config.showKulakanStats) {
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = "$totalKulakanCount Transaksi • $formattedQty kg",
                                                color = Color(0xFFCBD5E1),
                                                fontSize = 10.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }

                            if (config.hasSecondaryCards()) {
                                Column(
                                    modifier = Modifier
                                        .weight(1.0f)
                                        .fillMaxHeight(),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (config.showPlansCard) {
                                        Surface(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            color = Color(0x3D1C3248),
                                            border = BorderStroke(1.dp, Color(0x47B8D4EE))
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                verticalArrangement = Arrangement.Center
                                            ) {
                                                Text(
                                                    text = "RENCANA",
                                                    color = Color(0xFF38BDF8),
                                                    fontSize = 8.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "$activePlansCount Rencana",
                                                    color = Color.White,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1
                                                )
                                                Text(
                                                    text = if (pendingItemsCount > 0) "$pendingItemsCount Item Belum Beli" else "Semua Terbeli",
                                                    color = Color(0xFFCBD5E1),
                                                    fontSize = 8.5.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }

                                    if (config.showStockCard) {
                                        Surface(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            color = Color(0x3D1C3248),
                                            border = BorderStroke(1.dp, Color(0x47B8D4EE))
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                verticalArrangement = Arrangement.Center
                                            ) {
                                                Text(
                                                    text = "KATALOG STOK",
                                                    color = Color(0xFFFBBF24),
                                                    fontSize = 8.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "$totalProductsCount Produk",
                                                    color = Color.White,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Action Buttons Row
                    AnimatedVisibility(
                        visible = config.hasAnyActionButton(),
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (config.showInputButton) {
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(32.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xCC10B981),
                                    border = BorderStroke(1.dp, Color(0x99A7F3D0))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Add,
                                            contentDescription = null,
                                            tint = Color(0xFF064E3B),
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = "+ Input Kulakan",
                                            color = Color(0xFF064E3B),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            if (config.showPlanButton) {
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(32.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xCC0284C7),
                                    border = BorderStroke(1.dp, Color(0x99BAE6FD))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PlaylistAdd,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = "+ Bikin Rencana",
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (!config.hasAnyMetricCard() && !config.hasAnyActionButton()) {
                        Text(
                            text = "Semua blok isi disembunyikan — aktifkan minimal satu kartu atau tombol di bawah.",
                            color = Color(0xFF94A3B8),
                            fontSize = 10.sp,
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                    }
                    }
                }

                // Serrated Bottom Receipt Edge
                TicketPreviewZigzagEdge(
                    isTop = false,
                    fillColor = ticketGlassFill,
                    strokeColor = ticketRimColor
                )
            }
        }
    }
}

@Composable
private fun TicketPreviewZigzagEdge(
    isTop: Boolean,
    fillColor: Color,
    strokeColor: Color
) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(10.dp)
    ) {
        val teethCount = 16
        val toothWidth = size.width / teethCount
        val h = size.height
        val strokePx = 1.dp.toPx()
        val halfStroke = strokePx / 2f
        val peakY = if (isTop) halfStroke + 0.5.dp.toPx() else h - halfStroke - 0.5.dp.toPx()
        val valleyY = if (isTop) h * 0.72f else h * 0.28f
        val baseY = if (isTop) h else 0f

        val fillPath = Path().apply {
            moveTo(0f, baseY)
            lineTo(0f, valleyY)
            for (i in 0 until teethCount) {
                val midX = i * toothWidth + toothWidth / 2f
                val nextX = (i + 1) * toothWidth
                lineTo(midX, peakY)
                lineTo(nextX, valleyY)
            }
            lineTo(size.width, baseY)
            close()
        }

        val edgePath = Path().apply {
            moveTo(halfStroke, baseY)
            lineTo(halfStroke, valleyY)
            for (i in 0 until teethCount) {
                val midX = i * toothWidth + toothWidth / 2f
                val nextX = if (i == teethCount - 1) size.width - halfStroke else (i + 1) * toothWidth
                lineTo(midX, peakY)
                lineTo(nextX, valleyY)
            }
            lineTo(size.width - halfStroke, baseY)
        }

        drawPath(path = fillPath, color = fillColor)
        drawPath(
            path = edgePath,
            color = strokeColor,
            style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
private fun TicketPreviewNotchTearRow(
    fillColor: Color,
    strokeColor: Color,
    dashColor: Color
) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(16.dp)
    ) {
        val h = size.height
        val w = size.width
        val strokePx = 1.dp.toPx()
        val halfStroke = strokePx / 2f
        val notchRadius = 6.5.dp.toPx()
        val centerY = h / 2f

        val fillPath = Path().apply {
            moveTo(halfStroke, 0f)
            lineTo(w - halfStroke, 0f)
            lineTo(w - halfStroke, centerY - notchRadius)
            arcTo(
                rect = androidx.compose.ui.geometry.Rect(
                    left = w - halfStroke - notchRadius,
                    top = centerY - notchRadius,
                    right = w - halfStroke + notchRadius,
                    bottom = centerY + notchRadius
                ),
                startAngleDegrees = -90f,
                sweepAngleDegrees = -180f,
                forceMoveTo = false
            )
            lineTo(w - halfStroke, h)
            lineTo(halfStroke, h)
            lineTo(halfStroke, centerY + notchRadius)
            arcTo(
                rect = androidx.compose.ui.geometry.Rect(
                    left = halfStroke - notchRadius,
                    top = centerY - notchRadius,
                    right = halfStroke + notchRadius,
                    bottom = centerY + notchRadius
                ),
                startAngleDegrees = 90f,
                sweepAngleDegrees = -180f,
                forceMoveTo = false
            )
            close()
        }

        drawPath(path = fillPath, color = fillColor)

        // Left notch stroke
        val leftRim = Path().apply {
            moveTo(halfStroke, 0f)
            lineTo(halfStroke, centerY - notchRadius)
            arcTo(
                rect = androidx.compose.ui.geometry.Rect(
                    left = halfStroke - notchRadius,
                    top = centerY - notchRadius,
                    right = halfStroke + notchRadius,
                    bottom = centerY + notchRadius
                ),
                startAngleDegrees = -90f,
                sweepAngleDegrees = 180f,
                forceMoveTo = false
            )
            lineTo(halfStroke, h)
        }
        drawPath(leftRim, color = strokeColor, style = Stroke(width = strokePx))

        // Right notch stroke
        val rightRim = Path().apply {
            moveTo(w - halfStroke, 0f)
            lineTo(w - halfStroke, centerY - notchRadius)
            arcTo(
                rect = androidx.compose.ui.geometry.Rect(
                    left = w - halfStroke - notchRadius,
                    top = centerY - notchRadius,
                    right = w - halfStroke + notchRadius,
                    bottom = centerY + notchRadius
                ),
                startAngleDegrees = -90f,
                sweepAngleDegrees = -180f,
                forceMoveTo = false
            )
            lineTo(w - halfStroke, h)
        }
        drawPath(rightRim, color = strokeColor, style = Stroke(width = strokePx))

        // Perforated dashed tear line connecting the two notches
        drawLine(
            color = dashColor,
            start = Offset(notchRadius + 6.dp.toPx(), centerY),
            end = Offset(w - notchRadius - 6.dp.toPx(), centerY),
            strokeWidth = 1.3.dp.toPx(),
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()), 0f)
        )
    }
}

