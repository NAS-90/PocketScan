package dev.xj16.pocketscan

import dev.xj16.pocketscan.data.DashPeriod
import dev.xj16.pocketscan.data.DashSort
import dev.xj16.pocketscan.data.DashboardLogic
import dev.xj16.pocketscan.data.HomeSort
import dev.xj16.pocketscan.data.PdfIndex
import dev.xj16.pocketscan.data.ReceiptEntity
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** Pure-JVM tests für Filter, Sortierung und Summen des Dashboards. */
class DashboardLogicTest {

    private val today = LocalDate.parse("2026-12-19")

    private fun r(id: Long, date: String, amt: Long, area: String, cat: String, plus: String = "Ausgabe") =
        ReceiptEntity(
            id = id, merchant = "m$id", purchaseEpochDay = LocalDate.parse(date).toEpochDay(),
            totalMinor = amt, currency = "EUR", category = cat, imagePath = null, rawText = "",
            area = area, plus = plus,
        )

    private val all = listOf(
        r(1, "2026-12-01", 1000, "Dienstlich", "Bewirtung"),
        r(2, "2026-11-30", 5000, "Privat", "Lebensmittel"),
        r(3, "2025-05-05", 700, "Privat", "Lebensmittel"),
        r(4, "2026-12-10", 20000, "Dienstlich", "Honorar"),
    )

    @Test
    fun `filters by area and period`() {
        assertEquals(4, DashboardLogic.filter(all, null, DashPeriod.ALL).size)
        assertEquals(2, DashboardLogic.filter(all, "Privat", DashPeriod.ALL).size)
        assertEquals(3, DashboardLogic.filter(all, null, DashPeriod(2026)).size)
        assertEquals(listOf(1L, 4L), DashboardLogic.filter(all, null, DashPeriod(2026, 12)).map { it.id }.sorted())
    }

    @Test
    fun `sorts by date and amount in both directions`() {
        assertEquals(4L, DashboardLogic.sort(all, DashSort.DATE, false).first().id)
        assertEquals(3L, DashboardLogic.sort(all, DashSort.DATE, true).first().id)
        assertEquals(1L, DashboardLogic.sort(all, DashSort.AMOUNT, true).first().id)
        assertEquals(4L, DashboardLogic.sort(all, DashSort.AMOUNT, false).first().id)
    }

    @Test
    fun `totals and filters sum expenses only per currency`() {
        val t = DashboardLogic.totals(all).single()
        assertEquals(26700L, t.expenseMinor)
        assertEquals(1, DashboardLogic.filter(all, null, DashPeriod.ALL, setOf("Bewirtung")).size)
    }

    @Test
    fun `monthly bars for all years are contiguous and not capped`() {
        val (cur, bars) = DashboardLogic.monthly(all)
        assertEquals("EUR", cur)
        assertEquals(20, bars.size) // 2025-05 .. 2026-12
        assertEquals(12, bars.last().month)
        assertEquals(21000L, bars.last().totalMinor)
    }

    @Test
    fun `monthly bars for one year show January to December`() {
        val bars = DashboardLogic.monthly(DashboardLogic.filter(all, null, DashPeriod(2025)), DashPeriod(2025)).second
        assertEquals(12, bars.size)
        assertEquals(1, bars.first().month)
        assertEquals(700L, bars[4].totalMinor)
    }

    @Test
    fun `home sort defaults to newest first`() {
        assertEquals(listOf(4L, 1L, 2L, 3L), DashboardLogic.sortHome(all, HomeSort.DATE_DESC).map { it.id })
        assertEquals(3L, DashboardLogic.sortHome(all, HomeSort.AMOUNT_ASC).first().id)
    }

    @Test
    fun `year lines sum per month and average by elapsed months`() {
        val (cur, lines) = DashboardLogic.yearLines(all, emptySet(), today)
        assertEquals("EUR", cur)
        assertEquals(listOf(2025, 2026), lines.map { it.year })
        val y26 = lines.last()
        assertEquals(21000L, y26.monthly[11])
        assertEquals(12, y26.peakMonth)
        assertEquals(26000L / 12, y26.avgMinor)
    }

    @Test
    fun `pdf file names are parsed and matched`() {
        val e = PdfIndex.parse("20260925_Gasthaus-Adler_87,40EUR.pdf", "Documents/Belege/Dienstlich/2026/Bewirtung/")!!
        assertEquals(8740L, e.totalMinor)
        assertEquals("Dienstlich", e.area)
        assertEquals("Bewirtung", e.category)
        assertEquals(null, PdfIndex.parse("foo.pdf", "Documents/Belege/"))
    }

    @Test
    fun `monthly parts are per category`() {
        val parts = DashboardLogic.monthly(all).second.last().parts.map { it.first }
        assertEquals(listOf("Bewirtung", "Honorar"), parts)
    }
}
