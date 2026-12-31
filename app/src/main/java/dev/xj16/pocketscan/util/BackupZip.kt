package dev.xj16.pocketscan.util

import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

/**
 * Lesen einer Komplettsicherung: ein ZIP mit der Tabelle (PocketScan_Ausgaben.xlsx)
 * und den PDFs unter Belege/<Bereich>/<Jahr>/<Kategorie>/. Reine JVM-Logik.
 */
object BackupZip {

    const val TABLE_NAME = "PocketScan_Ausgaben.xlsx"

    class PdfFile(val name: String, /** Ordner unter Dokumente/Belege, z. B. "Privat/2025/Lebensmittel" (kann leer sein). */ val dir: String, val bytes: ByteArray)

    class Contents(val table: List<List<String>>?, val pdfs: List<PdfFile>)

    private fun isZip(b: ByteArray) = b.size > 3 && b[0] == 'P'.code.toByte() && b[1] == 'K'.code.toByte()

    /** Namen aller Einträge (leer, wenn das gar kein ZIP ist). */
    private fun entryNames(bytes: ByteArray): List<String> {
        if (!isZip(bytes)) return emptyList()
        val out = ArrayList<String>()
        runCatching {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zin ->
                var e = zin.nextEntry
                while (e != null) { out.add(e.name); e = zin.nextEntry }
            }
        }
        return out
    }

    /** true = ZIP mit Tabelle/PDFs (und kein einzelnes .xlsx, das selbst ein ZIP ist). */
    fun isBackup(bytes: ByteArray): Boolean {
        val names = entryNames(bytes).map { it.lowercase() }
        if (names.isEmpty() || "xl/workbook.xml" in names) return false
        return names.any { it.endsWith(".xlsx") || it.endsWith(".csv") || it.endsWith(".pdf") }
    }

    fun read(bytes: ByteArray): Contents {
        var table: List<List<String>>? = null
        var csv: List<List<String>>? = null
        val pdfs = ArrayList<PdfFile>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zin ->
            var e = zin.nextEntry
            while (e != null) {
                val name = e.name
                val lower = name.lowercase()
                if (!e.isDirectory) {
                    when {
                        lower.endsWith(".xlsx") -> if (table == null) table = XlsxIo.read(zin.readBytes())
                        lower.endsWith(".csv") -> if (csv == null) csv = LedgerTable.parseCsv(String(zin.readBytes(), Charsets.UTF_8))
                        lower.endsWith(".pdf") -> {
                            val clean = name.replace('\\', '/').trim('/')
                            val parts = clean.split('/')
                            val fileName = parts.last()
                            val dirParts = parts.dropLast(1).let { d ->
                                val idx = d.indexOfLast { it.equals("Belege", ignoreCase = true) }
                                if (idx >= 0) d.drop(idx + 1) else d
                            }
                            pdfs.add(PdfFile(fileName, dirParts.joinToString("/"), zin.readBytes()))
                        }
                    }
                }
                e = zin.nextEntry
            }
        }
        return Contents(table ?: csv, pdfs)
    }
}
