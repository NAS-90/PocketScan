package dev.xj16.pocketscan.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import dev.xj16.pocketscan.data.DashboardLogic
import dev.xj16.pocketscan.data.ReceiptEntity
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Packt die PDFs der gewählten Belege in eine ZIP-Datei
 * (Ordner: Bereich/Jahr/Kategorie/Datei.pdf – wie auf dem Handy).
 *
 * Bevorzugt wird das bereits gespeicherte PDF aus Dokumente/Belege (inkl.
 * Bewirtungsbeleg auf Seite 2); fehlt es, wird es aus dem gespeicherten
 * Scan-Bild neu erzeugt. Belege ohne beides (z. B. reiner Tabellen-Import)
 * werden übersprungen und gezählt.
 */
object ReceiptZipExporter {

    data class Result(val file: File?, val included: Int, val skipped: Int)

    /**
     * [pathPrefix] kommt vor jeden PDF-Pfad (z. B. "Belege/"), [extra] sind zusätzliche Dateien im ZIP
     * (z. B. die Excel-Tabelle der Komplettsicherung) und [baseName] der Anfang des ZIP-Dateinamens.
     */
    fun build(
        context: Context,
        receipts: List<ReceiptEntity>,
        pathPrefix: String = "",
        extra: List<Pair<String, ByteArray>> = emptyList(),
        baseName: String = "PocketScan_Belege",
    ): Result {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val stamp = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"))
        val file = File(dir, "${baseName}_$stamp.zip")
        var included = 0
        var skipped = 0
        val used = HashSet<String>()

        ZipOutputStream(file.outputStream().buffered()).use { zip ->
            for ((entryName, data) in extra) {
                zip.putNextEntry(ZipEntry(entryName))
                zip.write(data)
                zip.closeEntry()
            }
            for (r in receipts) {
                val day = LocalDate.ofEpochDay(DashboardLogic.effectiveDay(r))
                val name = ReceiptFileNamer.buildFileName(day, r.merchant, r.totalMinor, r.currency)
                val area = ReceiptPdfExporter.folderName(r.area)
                val cat = ReceiptPdfExporter.folderName(r.category)
                val bytes = StoredPdfs.findBytes(context, "$area/${day.year}/$cat", name) ?: StoredPdfs.renderFromScan(r.imagePath)
                if (bytes == null) { skipped++; continue }

                var path = "$pathPrefix$area/${day.year}/$cat/$name"
                var n = 2
                while (!used.add(path.lowercase())) {
                    path = "$pathPrefix$area/${day.year}/$cat/" + name.removeSuffix(".pdf") + "_$n.pdf"
                    n++
                }
                zip.putNextEntry(ZipEntry(path))
                zip.write(bytes)
                zip.closeEntry()
                included++
            }
        }
        if (included == 0 && extra.isEmpty()) { file.delete(); return Result(null, 0, skipped) }
        return Result(file, included, skipped)
    }

    fun shareIntent(context: Context, file: File): Intent {
        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "PocketScan Belege")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
