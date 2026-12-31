package dev.xj16.pocketscan

import dev.xj16.pocketscan.data.AreaDefaults
import dev.xj16.pocketscan.data.ReceiptEntity
import dev.xj16.pocketscan.util.LedgerTable
import dev.xj16.pocketscan.util.XlsxIo
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** Export-Spalten A–M, CSV- und XLSX-Rundlauf (Export → Import). */
class LedgerTableTest {

    private val areas = AreaDefaults.defaults().map {
        if (it.name == "Dienstlich") it.copy(firma = "Auctoritas") else it.copy(firma = "Nicolas")
    }

    private val receipts = listOf(
        ReceiptEntity(
            id = 1, merchant = "Sparkasse; \"Filiale\"", purchaseEpochDay = LocalDate.parse("2021-04-01").toEpochDay(),
            totalMinor = 1250, currency = "EUR", category = "Bankgebühr", imagePath = null, rawText = "",
            area = "Dienstlich", payment = "Kreditkarte privat",
        ),
        ReceiptEntity(
            id = 2, merchant = "Rewe", purchaseEpochDay = LocalDate.parse("2026-12-19").toEpochDay(),
            totalMinor = 8740, currency = "EUR", category = "Lebensmittel", imagePath = null, rawText = "",
            area = "Privat", payment = "Kreditkarte Privat",
        ),
    )

    @Test
    fun `columns follow the spreadsheet template`() {
        val r = LedgerTable.rows(receipts, areas).first()
        assertEquals("Donnerstag, 1. April 2021", LedgerTable.longDate(r.date))
        assertEquals(13, LedgerTable.kw(r.date))
        assertEquals("Variabel", r.art)
        assertEquals("Ausgabe", r.plus)
        assertEquals("Auctoritas", r.firma)
        assertEquals("Kreditkarte Privat", r.payment)
        assertEquals("12,50", LedgerTable.moneyDe(r.amountMinor))
    }

    @Test
    fun `csv and xlsx round trip`() {
        val rows = LedgerTable.rows(receipts, areas)
        val csv = LedgerTable.parse(LedgerTable.parseCsv(LedgerTable.toCsv(rows)), areas)
        assertEquals(rows, csv.rows)
        val xlsx = LedgerTable.parse(XlsxIo.read(XlsxIo.write(rows)), areas)
        assertEquals(rows, xlsx.rows)
    }

    @Test
    fun `parses german amounts and dates`() {
        assertEquals(123456L, LedgerTable.parseMinor("1.234,56"))
        assertEquals(1230L, LedgerTable.parseMinor("-12.3"))
        assertEquals(LocalDate.parse("2026-12-19"), LedgerTable.parseDate("19.12.2026"))
    }
}
