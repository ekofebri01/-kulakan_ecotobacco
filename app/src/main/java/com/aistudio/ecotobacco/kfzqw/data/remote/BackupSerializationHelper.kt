package com.aistudio.ecotobacco.kfzqw.data.remote

import android.content.Context
import androidx.core.content.edit
import com.aistudio.ecotobacco.kfzqw.data.local.TobaccoDao
import com.aistudio.ecotobacco.kfzqw.data.local.entities.CategoryEntity
import com.aistudio.ecotobacco.kfzqw.data.local.entities.ProcurementItemEntity
import com.aistudio.ecotobacco.kfzqw.data.local.entities.ProcurementPlanEntity
import com.aistudio.ecotobacco.kfzqw.data.local.entities.ProcurementPlanWithItems
import com.aistudio.ecotobacco.kfzqw.data.local.entities.ProductEntity
import com.aistudio.ecotobacco.kfzqw.data.local.entities.TransactionEntity
import com.aistudio.ecotobacco.kfzqw.utils.AppLogger
import com.aistudio.ecotobacco.kfzqw.widget.WidgetDisplayConfig
import com.aistudio.ecotobacco.kfzqw.widget.WidgetDisplayConfigStore
import com.aistudio.ecotobacco.kfzqw.widget.WidgetKulakanPeriod
import com.squareup.moshi.JsonReader
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

data class MergedTransactionsResult(
    val inserted: List<TransactionEntity>,
    val totalList: List<TransactionEntity>
)

data class MergedProductsResult(
    val inserted: List<ProductEntity>,
    val updated: List<ProductEntity>,
    val totalList: List<ProductEntity>
)

object BackupSerializationHelper {

    private val writeLock = Any()

    private val moshi: Moshi by lazy {
        Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
    }

    private val bundleAdapter by lazy {
        moshi.adapter(SyncDataBundle::class.java)
    }

    fun normalizeReportFilter(value: String?): String {
        return when (value?.trim()?.lowercase(Locale.ROOT)) {
            "harian" -> "Harian"
            "mingguan" -> "Mingguan"
            "bulanan", "bulan ini" -> "Bulanan"
            "tahunan" -> "Tahunan"
            "semua", "semua waktu", "all time", "alltime" -> "All Time"
            else -> "All Time"
        }
    }

    fun getTransactionKey(
        date: Long,
        productName: String,
        quantity: Double,
        unitPrice: Double,
        supplier: String = ""
    ): String {
        return "${date}_${productName.trim().lowercase(Locale.ROOT)}_${String.format(Locale.US, "%.2f", quantity)}_${String.format(Locale.US, "%.2f", unitPrice)}_${supplier.trim().lowercase(Locale.ROOT)}"
    }

    fun WidgetDisplayConfig.toSyncModel(): WidgetDisplayConfigSyncModel {
        return WidgetDisplayConfigSyncModel(
            headerTitle = headerTitle,
            kulakanPeriod = kulakanPeriod.key,
            showKulakanCard = showKulakanCard,
            showKulakanStats = showKulakanStats,
            showPlansCard = showPlansCard,
            showStockCard = showStockCard,
            showInputButton = showInputButton,
            showPlanButton = showPlanButton,
            showTimestampAndBadge = showTimestampAndBadge,
            showRefreshButton = showRefreshButton
        )
    }

    fun WidgetDisplayConfigSyncModel.toWidgetConfig(): WidgetDisplayConfig {
        return WidgetDisplayConfig(
            headerTitle = headerTitle.trim().take(WidgetDisplayConfig.MAX_HEADER_LENGTH)
                .ifBlank { WidgetDisplayConfig.DEFAULT_HEADER_TITLE },
            kulakanPeriod = WidgetKulakanPeriod.fromKey(kulakanPeriod),
            showKulakanCard = showKulakanCard,
            showKulakanStats = showKulakanStats,
            showPlansCard = showPlansCard,
            showStockCard = showStockCard,
            showInputButton = showInputButton,
            showPlanButton = showPlanButton,
            showTimestampAndBadge = showTimestampAndBadge,
            showRefreshButton = showRefreshButton
        )
    }

    fun buildSyncDataBundle(
        transactions: List<TransactionEntity>,
        products: List<ProductEntity>,
        procurementPlans: List<ProcurementPlanWithItems>,
        categories: List<CategoryEntity>,
        appSettings: AppSettingsSyncModel,
        deletedTransactions: List<String>,
        deletedProducts: List<String>,
        lastUpdated: Long = System.currentTimeMillis()
    ): SyncDataBundle {
        return SyncDataBundle(
            transactions = transactions.filter { !it.isDeleted }.map {
                TransactionSyncModel(
                    id = it.id,
                    date = it.date,
                    productName = it.productName,
                    quantity = it.quantity,
                    unitPrice = it.unitPrice,
                    total = it.total,
                    supplier = it.supplier,
                    unit = it.unit,
                    isDeleted = false,
                    invoiceNumber = it.invoiceNumber,
                    totalAmount = it.totalAmount,
                    paymentMethod = it.paymentMethod,
                    cashierName = it.cashierName,
                    itemsJson = it.itemsJson,
                    timestamp = it.timestamp
                )
            },
            products = products.map {
                ProductSyncModel(
                    id = it.id,
                    name = it.name,
                    price = it.price,
                    unit = it.unit,
                    sellingPrice = it.sellingPrice,
                    sellingUnit = it.sellingUnit,
                    contentQuantity = it.contentQuantity,
                    category = it.category,
                    subCategory = it.subCategory,
                    stock = it.stock,
                    barcode = it.barcode,
                    updatedAt = it.updatedAt
                )
            },
            procurementPlans = procurementPlans.map { planWithItems ->
                ProcurementPlanSyncModel(
                    id = planWithItems.plan.id,
                    date = planWithItems.plan.date,
                    supplierName = planWithItems.plan.supplierName,
                    title = planWithItems.plan.title,
                    status = planWithItems.plan.status,
                    notes = planWithItems.plan.notes,
                    createdAt = planWithItems.plan.createdAt,
                    items = planWithItems.items.map { item ->
                        ProcurementItemSyncModel(
                            id = item.id,
                            planId = item.planId,
                            productName = item.productName,
                            targetQuantity = item.targetQuantity,
                            estimatedUnitPrice = item.estimatedUnitPrice,
                            quantity = item.quantity,
                            estimatedPrice = item.estimatedPrice,
                            unit = item.unit,
                            isBought = item.isBought
                        )
                    }
                )
            },
            appSettings = appSettings,
            categories = categories.map { it.name.trim() }.filter { it.isNotBlank() }.distinct(),
            lastUpdated = lastUpdated,
            deletedTransactions = deletedTransactions,
            deletedProducts = deletedProducts
        )
    }

    fun toJson(bundle: SyncDataBundle): String = bundleAdapter.toJson(bundle)

    fun fromJsonLenient(rawData: String): SyncDataBundle? {
        val cleaned = rawData.trim().removePrefix("\uFEFF").trim()
        if (cleaned.isEmpty()) return null
        val jsonData = extractBalancedJson(cleaned)
        val buffer = Buffer().writeUtf8(jsonData)
        val reader = JsonReader.of(buffer).apply { isLenient = true }
        return bundleAdapter.fromJson(reader)
    }

    fun extractBalancedJson(input: String): String {
        val trimmed = input.trim()
        val startObj = trimmed.indexOf('{')
        val startArr = trimmed.indexOf('[')
        if (startObj == -1 && startArr == -1) return trimmed

        val isArray = startArr != -1 && (startObj == -1 || startArr < startObj)
        val startChar = if (isArray) '[' else '{'
        val endChar = if (isArray) ']' else '}'
        val start = if (isArray) startArr else startObj

        var depth = 0
        var inString = false
        var escape = false
        for (i in start until trimmed.length) {
            val c = trimmed[i]
            if (escape) {
                escape = false
                continue
            }
            if (c == '\\') {
                escape = true
                continue
            }
            if (c == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                if (c == startChar) {
                    depth++
                } else if (c == endChar) {
                    depth--
                    if (depth == 0) {
                        return trimmed.substring(start, i + 1)
                    }
                }
            }
        }
        return trimmed
    }

    fun parseFlexibleDouble(value: Any?, default: Double = 0.0): Double {
        if (value == null || value == JSONObject.NULL) return default
        if (value is Number) return value.toDouble()
        val str = value.toString().trim()
        if (str.isEmpty() || str.equals("null", ignoreCase = true)) return default
        val cleaned = str.replace("Rp", "", ignoreCase = true)
            .replace("IDR", "", ignoreCase = true)
            .replace(" ", "")
            .replace("'", "")
        return try {
            if (cleaned.contains(",") && cleaned.contains(".")) {
                if (cleaned.lastIndexOf(",") > cleaned.lastIndexOf(".")) {
                    cleaned.replace(".", "").replace(",", ".").toDouble()
                } else {
                    cleaned.replace(",", "").toDouble()
                }
            } else if (cleaned.contains(",")) {
                val parts = cleaned.split(",")
                if (parts.size == 2 && parts[1].length <= 2) {
                    cleaned.replace(",", ".").toDouble()
                } else {
                    cleaned.replace(",", "").toDouble()
                }
            } else if (cleaned.count { it == '.' } > 1) {
                cleaned.replace(".", "").toDouble()
            } else {
                cleaned.toDouble()
            }
        } catch (_: Exception) {
            default
        }
    }

    fun parseFlexibleInt(value: Any?, default: Int = 0): Int {
        if (value == null || value == JSONObject.NULL) return default
        if (value is Number) return value.toInt()
        return value.toString().trim().toIntOrNull() ?: parseFlexibleDouble(value, default.toDouble()).toInt()
    }

    fun parseFlexibleLong(value: Any?, default: Long = System.currentTimeMillis()): Long {
        if (value == null || value == JSONObject.NULL) return default
        if (value is Number) {
            val num = value.toLong()
            return if (num < 10000000000L && num > 0) num * 1000L else num
        }
        val str = value.toString().trim()
        if (str.isEmpty() || str.equals("null", ignoreCase = true)) return default
        val asLong = str.toLongOrNull()
        if (asLong != null) {
            return if (asLong < 10000000000L && asLong > 0) asLong * 1000L else asLong
        }
        val formats = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd",
            "dd-MM-yyyy HH:mm:ss",
            "dd-MM-yyyy",
            "dd/MM/yyyy HH:mm:ss",
            "dd/MM/yyyy",
            "yyyy/MM/dd"
        )
        for (fmt in formats) {
            try {
                val sdf = SimpleDateFormat(fmt, Locale.US)
                val d = sdf.parse(str)
                if (d != null) return d.time
            } catch (_: Exception) {
            }
        }
        return default
    }

    fun parseFlexibleBundle(jsonData: String): SyncDataBundle {
        val trimmed = jsonData.trim().removePrefix("\uFEFF").trim()
        val txList = mutableListOf<TransactionSyncModel>()
        val prodList = mutableListOf<ProductSyncModel>()
        val planList = mutableListOf<ProcurementPlanSyncModel>()
        var appSettings: AppSettingsSyncModel? = null
        val categoriesList = mutableListOf<String>()
        val deletedTxKeys = mutableListOf<String>()
        val deletedProdNames = mutableListOf<String>()
        var lastUpdated = System.currentTimeMillis()

        fun parseTransactionObj(obj: JSONObject, index: Int): TransactionSyncModel? {
            val pName = obj.optString("productName").ifEmpty {
                obj.optString("product_name").ifEmpty {
                    obj.optString("nama").ifEmpty {
                        obj.optString("nama_produk").ifEmpty {
                            obj.optString("nama_barang").ifEmpty {
                                obj.optString("barang").ifEmpty {
                                    obj.optString("name")
                                }
                            }
                        }
                    }
                }
            }
            if (pName.isBlank()) return null
            val qty = parseFlexibleDouble(
                obj.opt("quantity") ?: obj.opt("qty") ?: obj.opt("jumlah") ?: obj.opt("banyak"),
                1.0
            )
            val price = parseFlexibleDouble(
                obj.opt("unitPrice") ?: obj.opt("unit_price") ?: obj.opt("price") ?: obj.opt("harga")
                    ?: obj.opt("harga_beli") ?: obj.opt("harga_satuan"),
                0.0
            )
            val totalRaw = parseFlexibleDouble(
                obj.opt("total") ?: obj.opt("total_price") ?: obj.opt("subtotal") ?: obj.opt("jumlah_harga"),
                qty * price
            )
            val total = if (totalRaw > 0) totalRaw else qty * price
            val supplier = obj.optString("supplier").ifEmpty {
                obj.optString("pemasok").ifEmpty {
                    obj.optString("supplierName").ifEmpty {
                        obj.optString("supplier_name").ifEmpty {
                            obj.optString("penjual")
                        }
                    }
                }
            }
            val unit = obj.optString("unit").ifEmpty {
                obj.optString("satuan").ifEmpty { "kg" }
            }
            val date = parseFlexibleLong(
                obj.opt("date") ?: obj.opt("tanggal") ?: obj.opt("waktu") ?: obj.opt("timestamp") ?: obj.opt("createdAt")
            )
            val timestamp = parseFlexibleLong(obj.opt("timestamp"), date)
            val isDeleted = obj.optBoolean("isDeleted", false) ||
                obj.optBoolean("is_deleted", false) ||
                obj.optBoolean("deleted", false)

            return TransactionSyncModel(
                id = obj.optLong("id", (index + 1).toLong()),
                date = date,
                productName = pName.trim(),
                quantity = qty,
                unitPrice = price,
                total = total,
                supplier = supplier.trim(),
                unit = unit.trim(),
                isDeleted = isDeleted,
                invoiceNumber = obj.optString("invoiceNumber", obj.optString("invoice_number", "")),
                totalAmount = parseFlexibleDouble(obj.opt("totalAmount") ?: obj.opt("total_amount"), 0.0),
                paymentMethod = obj.optString("paymentMethod", obj.optString("payment_method", "Tunai"))
                    .ifBlank { "Tunai" },
                cashierName = obj.optString("cashierName", obj.optString("cashier_name", "Kasir"))
                    .ifBlank { "Kasir" },
                itemsJson = obj.optString("itemsJson", obj.optString("items_json", "")),
                timestamp = timestamp
            )
        }

        fun parseProductObj(obj: JSONObject, index: Int): ProductSyncModel? {
            val name = obj.optString("name").ifEmpty {
                obj.optString("productName").ifEmpty {
                    obj.optString("nama").ifEmpty {
                        obj.optString("nama_produk").ifEmpty {
                            obj.optString("nama_barang").ifEmpty {
                                obj.optString("barang")
                            }
                        }
                    }
                }
            }
            if (name.isBlank()) return null
            val price = parseFlexibleDouble(
                obj.opt("price") ?: obj.opt("unitPrice") ?: obj.opt("harga") ?: obj.opt("harga_beli"),
                0.0
            )
            val unit = obj.optString("unit").ifEmpty { obj.optString("satuan").ifEmpty { "kg" } }
            val sellingPrice = parseFlexibleDouble(
                obj.opt("sellingPrice") ?: obj.opt("selling_price") ?: obj.opt("harga_jual") ?: obj.opt("jual"),
                0.0
            )
            val sellingUnit = obj.optString("sellingUnit").ifEmpty {
                obj.optString("selling_unit").ifEmpty {
                    obj.optString("satuan_jual").ifEmpty { "pcs" }
                }
            }
            val contentQty = parseFlexibleDouble(
                obj.opt("contentQuantity") ?: obj.opt("content_quantity") ?: obj.opt("isi") ?: obj.opt("konversi"),
                1.0
            )
            val category = obj.optString("category").ifEmpty { obj.optString("kategori").ifEmpty { "" } }
            val subCategory = obj.optString("subCategory").ifEmpty {
                obj.optString("sub_category").ifEmpty {
                    obj.optString("subkategori").ifEmpty { "Umum" }
                }
            }
            val stock = parseFlexibleInt(obj.opt("stock") ?: obj.opt("stok"), 0)
            val barcode = obj.optString("barcode", "")
            val updatedAt = parseFlexibleLong(obj.opt("updatedAt") ?: obj.opt("updated_at"), System.currentTimeMillis())

            return ProductSyncModel(
                id = obj.optLong("id", (index + 1).toLong()),
                name = name.trim(),
                price = price,
                unit = unit.trim(),
                sellingPrice = sellingPrice,
                sellingUnit = sellingUnit.trim(),
                contentQuantity = contentQty,
                category = category.trim(),
                subCategory = subCategory.trim().ifBlank { "Umum" },
                stock = stock,
                barcode = barcode.trim(),
                updatedAt = updatedAt
            )
        }

        fun parsePlanObj(planObj: JSONObject, index: Int): ProcurementPlanSyncModel {
            val sName = planObj.optString("supplierName").ifEmpty {
                planObj.optString("supplier_name").ifEmpty {
                    planObj.optString("supplier").ifEmpty {
                        planObj.optString("pemasok")
                    }
                }
            }
            val date = parseFlexibleLong(
                planObj.opt("date") ?: planObj.opt("tanggal") ?: planObj.opt("waktu") ?: planObj.opt("timestamp")
            )
            val createdAt = parseFlexibleLong(planObj.opt("createdAt") ?: planObj.opt("created_at"), date)
            val itemsArr = planObj.optJSONArray("items")
                ?: planObj.optJSONArray("daftar_barang")
                ?: planObj.optJSONArray("barang")
                ?: planObj.optJSONArray("products")
            val itemsList = mutableListOf<ProcurementItemSyncModel>()
            if (itemsArr != null) {
                for (j in 0 until itemsArr.length()) {
                    val itemObj = itemsArr.optJSONObject(j) ?: continue
                    val itemName = itemObj.optString("productName").ifEmpty {
                        itemObj.optString("nama").ifEmpty {
                            itemObj.optString("barang").ifEmpty {
                                itemObj.optString("name")
                            }
                        }
                    }
                    if (itemName.isNotBlank()) {
                        itemsList.add(
                            ProcurementItemSyncModel(
                                id = itemObj.optLong("id", (j + 1).toLong()),
                                planId = itemObj.optLong("planId", planObj.optLong("id", (index + 1).toLong())),
                                productName = itemName.trim(),
                                targetQuantity = parseFlexibleDouble(
                                    itemObj.opt("targetQuantity") ?: itemObj.opt("quantity") ?: itemObj.opt("jumlah"),
                                    1.0
                                ),
                                estimatedUnitPrice = parseFlexibleDouble(
                                    itemObj.opt("estimatedUnitPrice") ?: itemObj.opt("unitPrice")
                                        ?: itemObj.opt("price") ?: itemObj.opt("harga"),
                                    0.0
                                ),
                                quantity = parseFlexibleInt(itemObj.opt("quantity"), 0),
                                estimatedPrice = parseFlexibleDouble(itemObj.opt("estimatedPrice"), 0.0),
                                unit = itemObj.optString("unit").ifEmpty { itemObj.optString("satuan").ifEmpty { "kg" } },
                                isBought = itemObj.optBoolean("isBought", false) || itemObj.optBoolean("dibeli", false)
                            )
                        )
                    }
                }
            }
            return ProcurementPlanSyncModel(
                id = planObj.optLong("id", (index + 1).toLong()),
                date = date,
                supplierName = sName.trim(),
                title = planObj.optString("title", ""),
                status = planObj.optString("status", "Pending").ifBlank { "Pending" },
                notes = planObj.optString("notes", ""),
                createdAt = createdAt,
                items = itemsList
            )
        }

        if (trimmed.startsWith("[")) {
            val arr = JSONArray(trimmed)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val tx = parseTransactionObj(obj, i)
                if (tx != null) {
                    txList.add(tx)
                } else {
                    val prod = parseProductObj(obj, i)
                    if (prod != null) prodList.add(prod)
                }
            }
        } else {
            val root = JSONObject(trimmed)
            if (root.has("lastUpdated")) {
                lastUpdated = parseFlexibleLong(root.opt("lastUpdated"), lastUpdated)
            }

            val txArr = root.optJSONArray("transactions")
                ?: root.optJSONArray("transaksi")
                ?: root.optJSONArray("kulakan")
                ?: root.optJSONArray("data")
                ?: root.optJSONArray("items")
                ?: root.optJSONArray("records")
            if (txArr != null) {
                for (i in 0 until txArr.length()) {
                    val obj = txArr.optJSONObject(i) ?: continue
                    val tx = parseTransactionObj(obj, i)
                    if (tx != null) txList.add(tx)
                }
            }

            val prodArr = root.optJSONArray("products")
                ?: root.optJSONArray("produk")
                ?: root.optJSONArray("barang")
                ?: root.optJSONArray("master_produk")
                ?: root.optJSONArray("master_barang")
            if (prodArr != null) {
                for (i in 0 until prodArr.length()) {
                    val obj = prodArr.optJSONObject(i) ?: continue
                    val prod = parseProductObj(obj, i)
                    if (prod != null) prodList.add(prod)
                }
            }

            val planArr = root.optJSONArray("procurementPlans")
                ?: root.optJSONArray("rencana")
                ?: root.optJSONArray("rencanaKulakan")
                ?: root.optJSONArray("plans")
                ?: root.optJSONArray("procurements")
            if (planArr != null) {
                for (i in 0 until planArr.length()) {
                    val planObj = planArr.optJSONObject(i) ?: continue
                    planList.add(parsePlanObj(planObj, i))
                }
            }

            val catArr = root.optJSONArray("categories") ?: root.optJSONArray("kategori")
            if (catArr != null) {
                for (k in 0 until catArr.length()) {
                    val catName = catArr.optString(k).trim()
                    if (catName.isNotEmpty() && !categoriesList.contains(catName)) {
                        categoriesList.add(catName)
                    }
                }
            }

            val settingsObj = root.optJSONObject("appSettings")
                ?: root.optJSONObject("settings")
                ?: root.optJSONObject("pengaturan")
            if (settingsObj != null) {
                val unitsList = mutableListOf<String>()
                val unitsArr = settingsObj.optJSONArray("customUnits") ?: settingsObj.optJSONArray("satuan")
                if (unitsArr != null) {
                    for (k in 0 until unitsArr.length()) {
                        val u = unitsArr.optString(k).trim()
                        if (u.isNotEmpty()) unitsList.add(u)
                    }
                }
                val subCatList = mutableListOf<String>()
                val subCatArr = settingsObj.optJSONArray("customSubCategories")
                    ?: settingsObj.optJSONArray("sub_categories")
                    ?: settingsObj.optJSONArray("subkategori")
                if (subCatArr != null) {
                    for (k in 0 until subCatArr.length()) {
                        val s = subCatArr.optString(k).trim()
                        if (s.isNotEmpty()) subCatList.add(s)
                    }
                }
                val widgetObj = settingsObj.optJSONObject("widgetDisplayConfig")
                    ?: settingsObj.optJSONObject("widget_display_config")
                val widgetConfig = widgetObj?.let { w ->
                    WidgetDisplayConfigSyncModel(
                        headerTitle = w.optString("headerTitle", WidgetDisplayConfig.DEFAULT_HEADER_TITLE)
                            .ifBlank { WidgetDisplayConfig.DEFAULT_HEADER_TITLE },
                        kulakanPeriod = w.optString("kulakanPeriod", WidgetKulakanPeriod.MONTH.key)
                            .ifBlank { WidgetKulakanPeriod.MONTH.key },
                        showKulakanCard = w.optBoolean("showKulakanCard", true),
                        showKulakanStats = w.optBoolean("showKulakanStats", true),
                        showPlansCard = w.optBoolean("showPlansCard", true),
                        showStockCard = w.optBoolean("showStockCard", true),
                        showInputButton = w.optBoolean("showInputButton", true),
                        showPlanButton = w.optBoolean("showPlanButton", true),
                        showTimestampAndBadge = w.optBoolean("showTimestampAndBadge", true),
                        showRefreshButton = w.optBoolean("showRefreshButton", true)
                    )
                }
                val githubRepo = settingsObj.optString("githubRepo", "")
                    .trim()
                    .takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
                val autoCheckUpdate = if (settingsObj.has("autoCheckUpdateEnabled") && !settingsObj.isNull("autoCheckUpdateEnabled")) {
                    settingsObj.optBoolean("autoCheckUpdateEnabled", true)
                } else {
                    null
                }

                appSettings = AppSettingsSyncModel(
                    themeMode = settingsObj.optString("themeMode", "SYSTEM"),
                    customColor = settingsObj.optInt("customColor", 0xFF10B981.toInt()),
                    customUnits = if (unitsList.isNotEmpty()) unitsList else listOf("kg", "ons", "pcs"),
                    customSubCategories = if (subCatList.isNotEmpty()) subCatList else listOf("Tembakau", "Alat", "Papir", "Kemasan", "Umum"),
                    fontSizeScale = parseFlexibleDouble(settingsObj.opt("fontSizeScale"), 1.0).toFloat(),
                    paddingScale = parseFlexibleDouble(settingsObj.opt("paddingScale"), 1.0).toFloat(),
                    buttonHeight = settingsObj.optInt("buttonHeight", 56),
                    cornerRadius = settingsObj.optInt("cornerRadius", 16),
                    customTextColor = settingsObj.optInt("customTextColor", 0),
                    customBackgroundColor = settingsObj.optInt("customBackgroundColor", 0),
                    showMatrixBackground = settingsObj.optBoolean("showMatrixBackground", false),
                    defaultReportFilter = normalizeReportFilter(
                        settingsObj.optString("defaultReportFilter", "All Time")
                    ),
                    widgetDisplayConfig = widgetConfig,
                    githubRepo = githubRepo,
                    autoCheckUpdateEnabled = autoCheckUpdate
                )
            }

            val delArr = root.optJSONArray("deletedTransactions")
                ?: root.optJSONArray("deleted")
                ?: root.optJSONArray("hapus")
            if (delArr != null) {
                for (k in 0 until delArr.length()) {
                    val key = delArr.optString(k)
                    if (key.isNotBlank()) deletedTxKeys.add(key)
                }
            }

            val delProdArr = root.optJSONArray("deletedProducts")
                ?: root.optJSONArray("deleted_products")
                ?: root.optJSONArray("produk_terhapus")
            if (delProdArr != null) {
                for (k in 0 until delProdArr.length()) {
                    val name = delProdArr.optString(k).trim().lowercase(Locale.ROOT)
                    if (name.isNotBlank()) deletedProdNames.add(name)
                }
            }
        }

        return SyncDataBundle(
            transactions = txList,
            products = prodList,
            lastUpdated = lastUpdated,
            deletedTransactions = deletedTxKeys,
            deletedProducts = deletedProdNames,
            procurementPlans = planList,
            appSettings = appSettings,
            categories = categoriesList.takeIf { it.isNotEmpty() }
        )
    }

    fun mergeTransactions(
        local: List<TransactionEntity>,
        remote: List<TransactionSyncModel>
    ): MergedTransactionsResult {
        val localKeys = local.associateBy {
            getTransactionKey(it.date, it.productName, it.quantity, it.unitPrice, it.supplier)
        }
        val newInsertions = remote.filter {
            !localKeys.containsKey(
                getTransactionKey(
                    it.date,
                    it.productName,
                    it.quantity,
                    it.unitPrice,
                    it.supplier ?: ""
                )
            )
        }.map {
            TransactionEntity(
                date = it.date,
                productName = it.productName,
                quantity = it.quantity,
                unitPrice = it.unitPrice,
                total = it.total,
                supplier = it.supplier ?: "",
                unit = it.unit ?: "kg",
                isDeleted = it.isDeleted == true,
                invoiceNumber = it.invoiceNumber,
                totalAmount = it.totalAmount,
                paymentMethod = it.paymentMethod.ifBlank { "Tunai" },
                cashierName = it.cashierName.ifBlank { "Kasir" },
                itemsJson = it.itemsJson,
                timestamp = it.timestamp
            )
        }
        return MergedTransactionsResult(newInsertions, local + newInsertions)
    }

    fun mergeProducts(
        local: List<ProductEntity>,
        remote: List<ProductSyncModel>,
        enrichExistingProducts: Boolean = true
    ): MergedProductsResult {
        val localByName = local.associateBy { it.name.trim().lowercase(Locale.ROOT) }
        val newInsertions = mutableListOf<ProductEntity>()
        val updates = mutableListOf<ProductEntity>()

        for (r in remote) {
            val key = r.name.trim().lowercase(Locale.ROOT)
            if (key.isEmpty()) continue
            val existing = localByName[key]
            if (existing == null) {
                newInsertions.add(
                    ProductEntity(
                        name = r.name,
                        price = r.price,
                        unit = r.unit ?: "kg",
                        sellingPrice = r.sellingPrice ?: 0.0,
                        sellingUnit = r.sellingUnit ?: "pcs",
                        contentQuantity = r.contentQuantity ?: 1.0,
                        category = r.category ?: "",
                        subCategory = r.subCategory ?: "Umum",
                        stock = r.stock,
                        barcode = r.barcode,
                        updatedAt = r.updatedAt
                    )
                )
            } else if (enrichExistingProducts) {
                val remoteCategory = (r.category ?: "").trim()
                val remoteSubCategory = (r.subCategory ?: "Umum").trim().ifBlank { "Umum" }
                val remoteSellingPrice = r.sellingPrice ?: 0.0
                val remoteSellingUnit = (r.sellingUnit ?: "pcs").trim().ifBlank { "pcs" }
                val remoteContentQty = r.contentQuantity ?: 1.0
                val remoteBarcode = r.barcode.trim()

                val isRemoteNewer = r.updatedAt > existing.updatedAt
                val missingLocalMetadata =
                    (existing.sellingPrice <= 0.0 && remoteSellingPrice > 0.0) ||
                        (existing.category.isBlank() && remoteCategory.isNotBlank()) ||
                        (existing.barcode.isBlank() && remoteBarcode.isNotBlank()) ||
                        (existing.stock == 0 && r.stock > 0)

                if (isRemoteNewer || missingLocalMetadata) {
                    val candidate = if (isRemoteNewer) {
                        existing.copy(
                            price = if (r.price > 0) r.price else existing.price,
                            unit = (r.unit ?: existing.unit).ifBlank { existing.unit },
                            sellingPrice = remoteSellingPrice,
                            sellingUnit = remoteSellingUnit,
                            contentQuantity = if (remoteContentQty > 0) remoteContentQty else existing.contentQuantity,
                            category = remoteCategory,
                            subCategory = remoteSubCategory,
                            stock = r.stock,
                            barcode = remoteBarcode,
                            updatedAt = r.updatedAt
                        )
                    } else {
                        existing.copy(
                            sellingPrice = if (existing.sellingPrice <= 0.0 && remoteSellingPrice > 0.0) remoteSellingPrice else existing.sellingPrice,
                            sellingUnit = if (existing.sellingPrice <= 0.0 && remoteSellingPrice > 0.0) remoteSellingUnit else existing.sellingUnit,
                            contentQuantity = if (existing.contentQuantity == 1.0 && remoteContentQty != 1.0) remoteContentQty else existing.contentQuantity,
                            category = existing.category.ifBlank { remoteCategory },
                            subCategory = if (existing.subCategory.isBlank() || existing.subCategory == "Umum") remoteSubCategory else existing.subCategory,
                            stock = if (existing.stock == 0 && r.stock > 0) r.stock else existing.stock,
                            barcode = existing.barcode.ifBlank { remoteBarcode }
                        )
                    }
                    if (candidate != existing) {
                        updates.add(candidate)
                    }
                }
            }
        }

        val updatedMap = updates.associateBy { it.id }
        val totalList = local.map { updatedMap[it.id] ?: it } + newInsertions
        return MergedProductsResult(newInsertions, updates, totalList)
    }

    fun readCurrentAppSettingsFromPrefs(context: Context): AppSettingsSyncModel {
        val appPrefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        val updatePrefs = context.getSharedPreferences("app_update_prefs", Context.MODE_PRIVATE)
        val widgetConfig = WidgetDisplayConfigStore.load(context)

        val defaultUnits = setOf("kg", "ons", "pcs")
        val defaultSubCats = setOf("Tembakau", "Alat", "Papir", "Kemasan", "Umum")

        return AppSettingsSyncModel(
            themeMode = appPrefs.getString("theme_mode", "DARK") ?: "DARK",
            customColor = appPrefs.getInt("custom_color", 0xFF34D399.toInt()),
            customUnits = (appPrefs.getStringSet("custom_units", defaultUnits) ?: defaultUnits).toList().sorted(),
            customSubCategories = (appPrefs.getStringSet("custom_sub_categories", defaultSubCats) ?: defaultSubCats).toList().sorted(),
            fontSizeScale = appPrefs.getFloat("ui_font_size_scale", 1.0f),
            paddingScale = appPrefs.getFloat("ui_padding_scale", 1.0f),
            buttonHeight = appPrefs.getInt("ui_button_height", 56),
            cornerRadius = appPrefs.getInt("ui_corner_radius", 16),
            customTextColor = appPrefs.getInt("ui_custom_text_color", 0),
            customBackgroundColor = appPrefs.getInt("ui_custom_bg_color", 0),
            showMatrixBackground = appPrefs.getBoolean("ui_show_matrix_bg", false),
            defaultReportFilter = normalizeReportFilter(appPrefs.getString("default_report_filter", "All Time")),
            widgetDisplayConfig = widgetConfig.toSyncModel(),
            githubRepo = updatePrefs.getString(GitHubUpdateManager.PREF_GITHUB_REPO, GitHubUpdateManager.DEFAULT_REPO),
            autoCheckUpdateEnabled = updatePrefs.getBoolean(GitHubUpdateManager.PREF_AUTO_CHECK_ENABLED, true)
        )
    }

    fun writeJsonToAllBackupLocations(context: Context, jsonData: String) {
        val fileName = "eco_tobacco_sync_data.json"
        synchronized(writeLock) {
            try {
                val internalBackupDir = File(context.filesDir, "backups")
                if (!internalBackupDir.exists()) internalBackupDir.mkdirs()
                File(internalBackupDir, fileName).writeText(jsonData)
            } catch (e: Exception) {
                AppLogger.e("Backup", "Internal backup write failed", e)
            }

            try {
                val appFilesDir = context.getExternalFilesDir("backups")
                if (appFilesDir != null) {
                    if (!appFilesDir.exists()) appFilesDir.mkdirs()
                    File(appFilesDir, fileName).writeText(jsonData)
                }
            } catch (e: Exception) {
                AppLogger.w("Backup", "External files write notice: ${e.message}")
            }

            context.getSharedPreferences("tobacco_sync_prefs", Context.MODE_PRIVATE)
                .edit { putLong("last_auto_backup_time", System.currentTimeMillis()) }
        }
    }

    suspend fun exportLocalAutoBackupFromDao(context: Context, dao: TobaccoDao) {
        val syncPrefs = context.getSharedPreferences("tobacco_sync_prefs", Context.MODE_PRIVATE)
        val deletedTxKeys = syncPrefs.getString("deleted_tx_keys_str", "")
            ?.split("\n")
            ?.filter { it.isNotEmpty() }
            ?: emptyList()
        val deletedProductNames = syncPrefs.getString("deleted_product_names_str", "")
            ?.split("\n")
            ?.map { it.trim().lowercase(Locale.ROOT) }
            ?.filter { it.isNotEmpty() }
            ?: emptyList()

        val bundle = buildSyncDataBundle(
            transactions = dao.getAllTransactionsDirect(),
            products = dao.getAllProductsDirect(),
            procurementPlans = dao.getAllProcurementPlansDirect(),
            categories = dao.getAllCategoriesDirect(),
            appSettings = readCurrentAppSettingsFromPrefs(context),
            deletedTransactions = deletedTxKeys,
            deletedProducts = deletedProductNames
        )
        writeJsonToAllBackupLocations(context, toJson(bundle))
    }
}
