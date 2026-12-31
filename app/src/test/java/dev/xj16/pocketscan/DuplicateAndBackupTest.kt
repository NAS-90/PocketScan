package dev.xj16.pocketscan

import dev.xj16.pocketscan.data.DuplicateCheck
import dev.xj16.pocketscan.data.ReceiptEntity
import dev.xj16.pocketscan.util.BackupZip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DuplicateAndBackupTest {

    private fun r(id: Long, date: String?, amt: Long, merchant: String = "Rewe", cur: String = "EUR") =
        ReceiptEntity(
            id = id, merchant = merchant, purchaseEpochDay = date?.let { LocalDate.parse(it).toEpochDay() },
            totalMinor = amt, currency = cur, imagePath = null, rawText = "",
            createdAt = LocalDate.parse("2026-12-20").toEpochDay() * 86_400_000L,
        )

    private val all = listOf(r(1, "2026-03-14", 1050), r(2, "2026-03-15", 1050, "Aldi"), r(3, null, 999, "Edeka Süd"))

    @Test
    fun `same day and amount is a duplicate`() {
        val d = DuplicateCheck.find(all, "Rewe Markt", LocalDate.parse("2026-03-14").toEpochDay(), 1050, "EUR")
        assertEquals(listOf(1L), d.map { it.id })
    }

    @Test
    fun `other day, amount or currency is no duplicate`() {
        val day = LocalDate.parse("2026-03-14").toEpochDay()
        assertTrue(DuplicateCheck.find(all, "Rewe", day, 1051, "EUR").isEmpty())
        assertTrue(DuplicateCheck.find(all, "Rewe", day, 1050, "USD").isEmpty())
        assertTrue(DuplicateCheck.find(all, "Rewe", day + 5, 1050, "EUR").isEmpty())
    }

    @Test
    fun `without a date amount and similar merchant count`() {
        assertEquals(1, DuplicateCheck.find(all, "edeka", null, 999, "EUR").size)
        assertTrue(DuplicateCheck.find(all, "Lidl", null, 999, "EUR").isEmpty())
    }

    @Test
    fun `tip variants are found for same merchant and day with close amounts`() {
        val list = listOf(
            r(1, "2026-12-10", 6050, "Ristorante e Pizzeria"),
            r(2, "2026-12-10", 6500, "Ristorante e Pizzeria"),
            r(3, "2026-12-10", 12000, "Ristorante e Pizzeria"),
            r(4, "2026-12-11", 6500, "Ristorante e Pizzeria"),
            r(5, "2026-12-10", 6400, "Aldi"),
        )
        val day = LocalDate.parse("2026-12-10").toEpochDay()
        assertEquals(listOf(1L), DuplicateCheck.tipVariants(list, "Ristorante e Pizzeria", day, 6500, "EUR", ignoreId = 2).map { it.id })
        assertEquals(setOf(1L, 2L), DuplicateCheck.variantIds(list))
        assertTrue(DuplicateCheck.tipVariants(list, "Ristorante e Pizzeria", null, 6500, "EUR").isEmpty())
    }

    @Test
    fun `backup zip is read with table and pdfs`() {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { z ->
            z.putNextEntry(ZipEntry("PocketScan_Ausgaben.csv")); z.write("a;b\n1;2".toByteArray()); z.closeEntry()
            z.putNextEntry(ZipEntry("Belege/Privat/2025/Lebensmittel/20250105_Rewe_5,00EUR.pdf")); z.write(byteArrayOf(1, 2, 3)); z.closeEntry()
        }
        val bytes = bos.toByteArray()
        assertTrue(BackupZip.isBackup(bytes))
        val c = BackupZip.read(bytes)
        assertEquals(1, c.pdfs.size)
        assertEquals("Privat/2025/Lebensmittel", c.pdfs[0].dir)
        assertEquals("20250105_Rewe_5,00EUR.pdf", c.pdfs[0].name)
        assertEquals(listOf(listOf("a", "b"), listOf("1", "2")), c.table)
    }

    @Test
    fun `plain xlsx and non zips are not backups`() {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { z -> z.putNextEntry(ZipEntry("xl/workbook.xml")); z.write(1); z.closeEntry() }
        assertFalse(BackupZip.isBackup(bos.toByteArray()))
        assertFalse(BackupZip.isBackup("a;b\n1;2".toByteArray()))
    }
}
