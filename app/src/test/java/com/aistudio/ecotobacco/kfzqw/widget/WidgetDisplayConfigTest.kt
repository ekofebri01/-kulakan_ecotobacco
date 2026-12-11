package com.aistudio.ecotobacco.kfzqw.widget

import com.aistudio.ecotobacco.kfzqw.data.local.entities.TransactionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class WidgetDisplayConfigTest {

    private fun tx(id: Long, dateMillis: Long, total: Double, isDeleted: Boolean = false): TransactionEntity {
        return TransactionEntity(
            id = id,
            date = dateMillis,
            productName = "Tembakau $id",
            quantity = 1.0,
            unit = "kg",
            unitPrice = total,
            total = total,
            supplier = "Supplier",
            isDeleted = isDeleted
        )
    }

    @Test
    fun `resolvedCompactTitle keeps ECO for default or blank titles and uses custom title otherwise`() {
        assertEquals("ECO", WidgetDisplayConfig().resolvedCompactTitle())
        assertEquals("ECO", WidgetDisplayConfig(headerTitle = "  ").resolvedCompactTitle())
        assertEquals("ECO", WidgetDisplayConfig(headerTitle = "eco tobacco").resolvedCompactTitle())
        assertEquals("TOKO JAYA", WidgetDisplayConfig(headerTitle = " TOKO JAYA ").resolvedCompactTitle())
        assertEquals("TOKO JAYA", WidgetDisplayConfig(headerTitle = " TOKO JAYA ").resolvedFullTitle())
    }

    @Test
    fun `visibility helpers collapse secondary and metric containers accurately`() {
        val noSecondary = WidgetDisplayConfig(showPlansCard = false, showStockCard = false)
        assertFalse(noSecondary.hasSecondaryCards())
        assertTrue(noSecondary.hasAnyMetricCard())

        val actionsOnly = WidgetDisplayConfig(
            showKulakanCard = false,
            showPlansCard = false,
            showStockCard = false,
            showInputButton = true,
            showPlanButton = false
        )
        assertFalse(actionsOnly.hasAnyMetricCard())
        assertTrue(actionsOnly.hasAnyActionButton())
        assertEquals(1, actionsOnly.activeSectionCount())

        val nothing = actionsOnly.copy(showInputButton = false)
        assertFalse(nothing.hasAnyActionButton())
        assertEquals(0, nothing.activeSectionCount())
    }

    @Test
    fun `filterTransactionsByPeriod excludes deleted items and respects period boundaries`() {
        val nowCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 10, 15, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nowMillis = nowCal.timeInMillis

        val todayMorning = (nowCal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 8)
        }.timeInMillis

        val threeDaysAgo = (nowCal.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, -3)
        }.timeInMillis

        val earlierThisMonth = (nowCal.clone() as Calendar).apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 9)
        }.timeInMillis

        val previousMonth = (nowCal.clone() as Calendar).apply {
            add(Calendar.MONTH, -1)
        }.timeInMillis

        val list = listOf(
            tx(1L, todayMorning, 100_000.0),
            tx(2L, todayMorning, 999_000.0, isDeleted = true),
            tx(3L, threeDaysAgo, 200_000.0),
            tx(4L, earlierThisMonth, 300_000.0),
            tx(5L, previousMonth, 400_000.0)
        )

        val todayFiltered = WidgetMetricsCalculator.filterTransactionsByPeriod(list, WidgetKulakanPeriod.TODAY, nowMillis)
        assertEquals(listOf(1L), todayFiltered.map { it.id })

        val weekFiltered = WidgetMetricsCalculator.filterTransactionsByPeriod(list, WidgetKulakanPeriod.WEEK, nowMillis)
        assertEquals(listOf(1L, 3L), weekFiltered.map { it.id })

        val monthFiltered = WidgetMetricsCalculator.filterTransactionsByPeriod(list, WidgetKulakanPeriod.MONTH, nowMillis)
        assertEquals(listOf(1L, 3L, 4L), monthFiltered.map { it.id })

        val allFiltered = WidgetMetricsCalculator.filterTransactionsByPeriod(list, WidgetKulakanPeriod.ALL_TIME, nowMillis)
        assertEquals(listOf(1L, 3L, 4L, 5L), allFiltered.map { it.id })
    }
}
