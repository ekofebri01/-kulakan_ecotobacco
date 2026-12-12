package com.aistudio.ecotobacco.kfzqw.data.remote

import com.aistudio.ecotobacco.kfzqw.data.local.entities.CategoryEntity
import com.aistudio.ecotobacco.kfzqw.data.local.entities.ProcurementItemEntity
import com.aistudio.ecotobacco.kfzqw.data.local.entities.ProcurementPlanEntity
import com.aistudio.ecotobacco.kfzqw.data.local.entities.ProcurementPlanWithItems
import com.aistudio.ecotobacco.kfzqw.data.local.entities.ProductEntity
import com.aistudio.ecotobacco.kfzqw.data.local.entities.TransactionEntity
import com.aistudio.ecotobacco.kfzqw.data.remote.BackupSerializationHelper.toSyncModel
import com.aistudio.ecotobacco.kfzqw.data.remote.BackupSerializationHelper.toWidgetConfig
import com.aistudio.ecotobacco.kfzqw.widget.WidgetDisplayConfig
import com.aistudio.ecotobacco.kfzqw.widget.WidgetKulakanPeriod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupSerializationHelperTest {

    @Test
    fun buildToJsonAndFromJson_preservesAllEntityFieldsAndSettings() {
        val tx = TransactionEntity(
            id = 12L,
            date = 1765000000000L,
            productName = "Surya Pro Mild",
            quantity = 4.5,
            unitPrice = 32000.0,
            total = 144000.0,
            supplier = "PT Gudang Jaya",
            unit = "slop",
            isDeleted = false,
            invoiceNumber = "INV-2026-091",
            totalAmount = 144000.0,
            paymentMethod = "Transfer",
            cashierName = "Eko",
            itemsJson = "[{\"name\":\"Surya\"}]",
            timestamp = 1765000123456L
        )
        val deletedTx = TransactionEntity(
            id = 13L,
            date = 1765000000000L,
            productName = "Terhapus",
            quantity = 1.0,
            unitPrice = 1000.0,
            total = 1000.0,
            isDeleted = true
        )
        val product = ProductEntity(
            id = 7L,
            name = "Surya Pro Mild",
            price = 32000.0,
            unit = "slop",
            sellingPrice = 36000.0,
            sellingUnit = "bks",
            contentQuantity = 10.0,
            category = "Rokok",
            subCategory = "Mild",
            stock = 25,
            barcode = "8998989123456",
            updatedAt = 1765000999000L
        )
        val plan = ProcurementPlanWithItems(
            plan = ProcurementPlanEntity(
                id = 3L,
                date = 1765000000000L,
                supplierName = "Supplier Utama",
                title = "Belanja Mingguan",
                status = "Diproses",
                notes = "Prioritas pagi",
                createdAt = 1764990000000L
            ),
            items = listOf(
                ProcurementItemEntity(
                    id = 31L,
                    planId = 3L,
                    productName = "Surya Pro Mild",
                    targetQuantity = 5.0,
                    estimatedUnitPrice = 32000.0,
                    quantity = 5,
                    estimatedPrice = 160000.0,
                    unit = "slop",
                    isBought = true
                )
            )
        )
        val widgetConfig = WidgetDisplayConfig(
            headerTitle = "TOKO ECO",
            kulakanPeriod = WidgetKulakanPeriod.WEEK,
            showKulakanCard = true,
            showKulakanStats = false,
            showPlansCard = true,
            showStockCard = false,
            showInputButton = true,
            showPlanButton = false,
            showTimestampAndBadge = true,
            showRefreshButton = false
        )
        val settings = AppSettingsSyncModel(
            themeMode = "LIGHT",
            customColor = 0xFF00AA55.toInt(),
            customUnits = listOf("bks", "kg", "slop"),
            customSubCategories = listOf("Mild", "Tembakau"),
            fontSizeScale = 1.15f,
            paddingScale = 1.1f,
            buttonHeight = 60,
            cornerRadius = 20,
            customTextColor = 0xFF112233.toInt(),
            customBackgroundColor = 0xFFF5F5F5.toInt(),
            showMatrixBackground = true,
            defaultReportFilter = "Bulanan",
            widgetDisplayConfig = widgetConfig.toSyncModel(),
            githubRepo = "ekofebri01/-kulakan_ecotobacco",
            autoCheckUpdateEnabled = false
        )

        val bundle = BackupSerializationHelper.buildSyncDataBundle(
            transactions = listOf(tx, deletedTx),
            products = listOf(product),
            procurementPlans = listOf(plan),
            categories = listOf(CategoryEntity(1L, "Rokok"), CategoryEntity(2L, "Tembakau")),
            appSettings = settings,
            deletedTransactions = listOf("del_key_1"),
            deletedProducts = listOf("produk lama"),
            lastUpdated = 1765001000000L
        )

        val json = BackupSerializationHelper.toJson(bundle)
        val restored = BackupSerializationHelper.fromJsonLenient(json)
        assertNotNull(restored)
        restored!!

        assertEquals(1, restored.transactions.size)
        val rTx = restored.transactions.first()
        assertEquals("INV-2026-091", rTx.invoiceNumber)
        assertEquals(144000.0, rTx.totalAmount, 0.001)
        assertEquals("Transfer", rTx.paymentMethod)
        assertEquals("Eko", rTx.cashierName)
        assertEquals("[{\"name\":\"Surya\"}]", rTx.itemsJson)
        assertEquals(1765000123456L, rTx.timestamp)

        assertEquals(1, restored.products.size)
        val rProd = restored.products.first()
        assertEquals(25, rProd.stock)
        assertEquals("8998989123456", rProd.barcode)
        assertEquals(1765000999000L, rProd.updatedAt)
        assertEquals("Rokok", rProd.category)
        assertEquals("Mild", rProd.subCategory)

        assertEquals(1, restored.procurementPlans?.size)
        val rPlan = restored.procurementPlans!!.first()
        assertEquals("Belanja Mingguan", rPlan.title)
        assertEquals("Diproses", rPlan.status)
        assertEquals("Prioritas pagi", rPlan.notes)
        assertEquals(1764990000000L, rPlan.createdAt)
        assertEquals(3L, rPlan.items.first().planId)
        assertEquals(5, rPlan.items.first().quantity)
        assertEquals(160000.0, rPlan.items.first().estimatedPrice, 0.001)
        assertTrue(rPlan.items.first().isBought)

        assertEquals(listOf("Rokok", "Tembakau"), restored.categories)
        assertEquals(listOf("del_key_1"), restored.deletedTransactions)
        assertEquals(listOf("produk lama"), restored.deletedProducts)

        val rSettings = restored.appSettings!!
        assertEquals("Bulanan", rSettings.defaultReportFilter)
        assertEquals("ekofebri01/-kulakan_ecotobacco", rSettings.githubRepo)
        assertEquals(false, rSettings.autoCheckUpdateEnabled)
        val rWidget = rSettings.widgetDisplayConfig!!.toWidgetConfig()
        assertEquals(widgetConfig, rWidget)
    }

    @Test
    fun fromJsonLenient_readsLegacyBundleMissingNewFields() {
        val legacyJson = """
            {
              "transactions": [
                {
                  "id": 1,
                  "date": 1700000000000,
                  "productName": "Gayo",
                  "quantity": 2.0,
                  "unitPrice": 50000.0,
                  "total": 100000.0,
                  "supplier": "Aceh",
                  "unit": "kg"
                }
              ],
              "products": [
                {
                  "id": 2,
                  "name": "Gayo",
                  "price": 50000.0,
                  "unit": "kg"
                }
              ],
              "lastUpdated": 1700000000000,
              "appSettings": {
                "themeMode": "DARK",
                "customColor": -13382499
              }
            }
        """.trimIndent()

        val parsed = BackupSerializationHelper.fromJsonLenient(legacyJson)
        assertNotNull(parsed)
        assertEquals(1, parsed!!.transactions.size)
        assertEquals(1, parsed.products.size)
        assertEquals("All Time", parsed.appSettings?.defaultReportFilter)
        assertFalse(parsed.appSettings?.showMatrixBackground ?: true)
    }

    @Test
    fun mergeProducts_insertsNewWithAllFieldsAndEnrichesExisting() {
        val local = listOf(
            ProductEntity(
                id = 10L,
                name = "Virginia",
                price = 60000.0,
                unit = "kg",
                sellingPrice = 0.0,
                category = "",
                stock = 0,
                barcode = "",
                updatedAt = 1000L
            )
        )
        val remote = listOf(
            ProductSyncModel(
                id = 1L,
                name = "Virginia",
                price = 65000.0,
                unit = "kg",
                sellingPrice = 75000.0,
                sellingUnit = "kg",
                contentQuantity = 1.0,
                category = "Tembakau",
                subCategory = "Flue Cured",
                stock = 14,
                barcode = "1234567890",
                updatedAt = 2000L
            ),
            ProductSyncModel(
                id = 2L,
                name = "Papir Manis",
                price = 5000.0,
                unit = "pak",
                stock = 40,
                barcode = "999888777",
                updatedAt = 1500L
            )
        )

        val merged = BackupSerializationHelper.mergeProducts(local, remote)
        assertEquals(1, merged.inserted.size)
        assertEquals(40, merged.inserted.first().stock)
        assertEquals("999888777", merged.inserted.first().barcode)

        assertEquals(1, merged.updated.size)
        val updated = merged.updated.first()
        assertEquals(10L, updated.id)
        assertEquals(65000.0, updated.price, 0.001)
        assertEquals(75000.0, updated.sellingPrice, 0.001)
        assertEquals("Tembakau", updated.category)
        assertEquals("Flue Cured", updated.subCategory)
        assertEquals(14, updated.stock)
        assertEquals("1234567890", updated.barcode)
    }
}
