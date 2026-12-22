package com.aistudio.ecotobacco.kfzqw.widget

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.ecotobacco.kfzqw.data.local.entities.ProductEntity

private val StockAccent = Color(0xFFF59E0B)
private val PopupCardSurface = Color(0xFF1E293B)
private val PopupBorderSubtle = Color(0xFF334155)
private val PopupTextPrimary = Color(0xFFF8FAFC)
private val PopupTextSecondary = Color(0xFF94A3B8)

internal fun filterProductsForPopup(
    products: List<ProductEntity>,
    query: String,
    selectedCategory: String
): List<ProductEntity> {
    val trimmedQuery = query.trim()
    return products.filter { product ->
        val matchesCategory = selectedCategory == "Semua" ||
            product.category.equals(selectedCategory, ignoreCase = true)
        val matchesQuery = trimmedQuery.isEmpty() ||
            product.name.contains(trimmedQuery, ignoreCase = true) ||
            product.category.contains(trimmedQuery, ignoreCase = true) ||
            product.subCategory.contains(trimmedQuery, ignoreCase = true)
        matchesCategory && matchesQuery
    }
}

@Composable
internal fun QuickWidgetStockContent(
    products: List<ProductEntity>,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Semua") }

    val categories = remember(products) {
        val distinct = products
            .map { it.category.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .sorted()
        listOf("Semua") + distinct
    }

    val filteredProducts = remember(products, searchQuery, selectedCategory) {
        filterProductsForPopup(products, searchQuery, selectedCategory)
    }

    val lowStockCount = remember(products) {
        products.count { it.stock in 0..5 }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Search Input
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = {
                Text("Cari nama atau kategori produk...", fontSize = 13.sp, color = PopupTextSecondary)
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Cari produk",
                    tint = StockAccent,
                    modifier = Modifier.size(20.dp)
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { searchQuery = "" },
                        modifier = Modifier.testTag("quick_stock_clear_search")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Clear,
                            contentDescription = "Bersihkan pencarian",
                            tint = PopupTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = PopupTextPrimary,
                unfocusedTextColor = PopupTextPrimary,
                focusedContainerColor = PopupCardSurface,
                unfocusedContainerColor = PopupCardSurface,
                focusedBorderColor = StockAccent,
                unfocusedBorderColor = PopupBorderSubtle,
                cursorColor = StockAccent
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .testTag("quick_stock_search_input")
        )

        // Category Chips
        if (categories.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                categories.forEach { category ->
                    val isSelected = category == selectedCategory
                    Surface(
                        onClick = { selectedCategory = category },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) StockAccent.copy(alpha = 0.22f) else PopupCardSurface,
                        border = BorderStroke(
                            width = if (isSelected) 1.25.dp else 1.dp,
                            color = if (isSelected) StockAccent else PopupBorderSubtle
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("quick_stock_cat_${category.lowercase().replace(" ", "_")}")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = category,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) Color(0xFFFCD34D) else PopupTextSecondary
                            )
                        }
                    }
                }
            }
        }

        // Summary Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Menampilkan ${filteredProducts.size} dari ${products.size} produk",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = PopupTextSecondary
            )
            if (lowStockCount > 0) {
                Surface(
                    color = StockAccent.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = Color(0xFFFCD34D),
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "$lowStockCount stok rendah",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFCD34D)
                        )
                    }
                }
            }
        }

        if (filteredProducts.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 36.dp, horizontal = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.Inventory2,
                        contentDescription = null,
                        tint = StockAccent.copy(alpha = 0.45f),
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = if (products.isEmpty()) "Katalog produk masih kosong" else "Produk tidak ditemukan",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = PopupTextPrimary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (products.isEmpty()) "Tambahkan produk lewat aplikasi utama." else "Coba gunakan kata kunci pencarian lain.",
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
                items(
                    items = filteredProducts,
                    key = { "product_${it.id}" }
                ) { product ->
                    val isLowStock = product.stock in 0..5
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_stock_item_${product.id}"),
                        shape = RoundedCornerShape(12.dp),
                        color = PopupCardSurface,
                        border = BorderStroke(
                            1.dp,
                            if (isLowStock) StockAccent.copy(alpha = 0.45f) else PopupBorderSubtle
                        )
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
                                    text = product.name.ifBlank { "Produk" },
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
                                        text = if (product.subCategory.isNotBlank() && !product.subCategory.equals("Umum", ignoreCase = true)) {
                                            "${product.category} • ${product.subCategory}"
                                        } else {
                                            product.category
                                        },
                                        fontSize = 11.sp,
                                        color = PopupTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.height(3.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Beli: ${formatPopupRupiah(product.price)}/${product.unit}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF6EE7B7)
                                    )
                                    if (product.sellingPrice > 0.0) {
                                        Text(
                                            text = "Jual: ${formatPopupRupiah(product.sellingPrice)}",
                                            fontSize = 11.sp,
                                            color = Color(0xFF7DD3FC)
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                color = if (isLowStock) {
                                    StockAccent.copy(alpha = 0.2f)
                                } else {
                                    Color(0xFF0F172A)
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (isLowStock) StockAccent.copy(alpha = 0.55f) else PopupBorderSubtle
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "${product.stock}",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isLowStock) Color(0xFFFCD34D) else PopupTextPrimary
                                    )
                                    Text(
                                        text = "stok",
                                        fontSize = 9.sp,
                                        color = PopupTextSecondary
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
