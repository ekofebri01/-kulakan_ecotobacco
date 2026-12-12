package com.aistudio.ecotobacco.kfzqw.ui.screens.reports

import com.aistudio.ecotobacco.kfzqw.data.local.entities.TransactionEntity
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportGroupingTest {

    private fun dateMillis(year: Int, monthZeroBased: Int, dayOfMonth: Int, hour: Int = 10): Long {
        return Calendar.getInstance().apply {
            set(year, monthZeroBased, dayOfMonth, hour, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun tx(id: Long, date: Long, total: Double, name: String = "Produk $id"): TransactionEntity {
        return TransactionEntity(
            id = id,
            date = date,
            productName = name,
            quantity = 1.0,
            unitPrice = total,
            total = total
        )
    }

    @Test
    fun `empty list returns empty sections`() {
        assertTrue(groupTransactionsForReport(emptyList(), "Bulanan").isEmpty())
        assertTrue(groupTransactionsForReport(emptyList(), "Tahunan").isEmpty())
    }

    @Test
    fun `monthly and weekly and daily filters group by date with today yesterday labels and subtotals`() {
        val refMillis = dateMillis(2026, Calendar.DECEMBER, 12, 15)
        val todayMorning = dateMillis(2026, Calendar.DECEMBER, 12, 9)
        val todayAfternoon = dateMillis(2026, Calendar.DECEMBER, 12, 14)
        val yesterday = dateMillis(2026, Calendar.DECEMBER, 11, 11)
        val earlier = dateMillis(2026, Calendar.DECEMBER, 5, 16)

        val sortedInput = listOf(
            tx(1L, todayAfternoon, 200_000.0),
            tx(2L, todayMorning, 150_000.0),
            tx(3L, yesterday, 300_000.0),
            tx(4L, earlier, 125_000.0)
        )

        listOf("Harian", "Mingguan", "Bulanan").forEach { filter ->
            val sections = groupTransactionsForReport(
                transactions = sortedInput,
                filterBy = filter,
                referenceTimeMillis = refMillis
            )

            assertEquals(3, sections.size)
            assertFalse(sections[0].isMonthlyGroup)
            assertTrue(sections[0].title.startsWith("Hari Ini • "))
            assertEquals(2, sections[0].itemCount)
            assertEquals(350_000.0, sections[0].subtotal, 0.001)
            assertEquals(listOf(1L, 2L), sections[0].transactions.map { it.id })

            assertTrue(sections[1].title.startsWith("Kemarin • "))
            assertEquals(1, sections[1].itemCount)
            assertEquals(300_000.0, sections[1].subtotal, 0.001)

            assertFalse(sections[2].title.startsWith("Hari Ini"))
            assertFalse(sections[2].title.startsWith("Kemarin"))
            assertEquals(1, sections[2].itemCount)
            assertEquals(125_000.0, sections[2].subtotal, 0.001)
        }
    }

    @Test
    fun `yearly and all time filters group by month with counts and subtotals`() {
        val refMillis = dateMillis(2026, Calendar.DECEMBER, 12, 15)
        val dec12 = dateMillis(2026, Calendar.DECEMBER, 12, 10)
        val dec02 = dateMillis(2026, Calendar.DECEMBER, 2, 11)
        val nov20 = dateMillis(2026, Calendar.NOVEMBER, 20, 9)
        val jan05 = dateMillis(2026, Calendar.JANUARY, 5, 8)

        val sortedInput = listOf(
            tx(10L, dec12, 500_000.0),
            tx(11L, dec02, 250_000.0),
            tx(12L, nov20, 400_000.0),
            tx(13L, jan05, 100_000.0)
        )

        listOf("Tahunan", "All Time").forEach { filter ->
            val sections = groupTransactionsForReport(
                transactions = sortedInput,
                filterBy = filter,
                referenceTimeMillis = refMillis
            )

            assertEquals(3, sections.size)
            assertTrue(sections.all { it.isMonthlyGroup })

            assertEquals(2, sections[0].itemCount)
            assertEquals(750_000.0, sections[0].subtotal, 0.001)
            assertTrue(sections[0].title.contains("2026"))

            assertEquals(1, sections[1].itemCount)
            assertEquals(400_000.0, sections[1].subtotal, 0.001)

            assertEquals(1, sections[2].itemCount)
            assertEquals(100_000.0, sections[2].subtotal, 0.001)
        }
    }
}
