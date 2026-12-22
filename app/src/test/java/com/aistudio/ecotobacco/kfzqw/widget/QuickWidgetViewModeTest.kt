package com.aistudio.ecotobacco.kfzqw.widget

import com.aistudio.ecotobacco.kfzqw.data.local.entities.ProductEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class QuickWidgetViewModeTest {

    @Test
    fun fromKey_parsesValidModesCaseInsensitively() {
        assertEquals(QuickWidgetViewMode.KULAKAN, QuickWidgetViewMode.fromKey("kulakan"))
        assertEquals(QuickWidgetViewMode.PLANS, QuickWidgetViewMode.fromKey("PLANS"))
        assertEquals(QuickWidgetViewMode.STOCK, QuickWidgetViewMode.fromKey("Stock"))
    }

    @Test
    fun fromKey_defaultsToKulakanForNullOrUnknown() {
        assertEquals(QuickWidgetViewMode.KULAKAN, QuickWidgetViewMode.fromKey(null))
        assertEquals(QuickWidgetViewMode.KULAKAN, QuickWidgetViewMode.fromKey(""))
        assertEquals(QuickWidgetViewMode.KULAKAN, QuickWidgetViewMode.fromKey("unknown"))
    }

    @Test
    fun mapWidgetPeriodToReportFilter_matchesReportScreenKeys() {
        assertEquals("Harian", mapWidgetPeriodToReportFilter(WidgetKulakanPeriod.TODAY))
        assertEquals("Mingguan", mapWidgetPeriodToReportFilter(WidgetKulakanPeriod.WEEK))
        assertEquals("Bulanan", mapWidgetPeriodToReportFilter(WidgetKulakanPeriod.MONTH))
        assertEquals("All Time", mapWidgetPeriodToReportFilter(WidgetKulakanPeriod.ALL_TIME))
    }

    @Test
    fun filterProductsForPopup_filtersByCategoryAndQuery() {
        val sample = listOf(
            ProductEntity(id = 1, name = "Tembakau Gayo", category = "Tembakau", subCategory = "Super"),
            ProductEntity(id = 2, name = "Cengkeh Manado", category = "Cengkeh", subCategory = "Umum"),
            ProductEntity(id = 3, name = "Tembakau Temanggung", category = "Tembakau", subCategory = "Klasik")
        )

        assertEquals(3, filterProductsForPopup(sample, "", "Semua").size)
        assertEquals(2, filterProductsForPopup(sample, "", "Tembakau").size)
        assertEquals(listOf(sample[0]), filterProductsForPopup(sample, "gayo", "Semua"))
        assertEquals(listOf(sample[2]), filterProductsForPopup(sample, "klasik", "Tembakau"))
        assertEquals(0, filterProductsForPopup(sample, "gayo", "Cengkeh").size)
    }
}
