package dev.xj16.pocketscan.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import dev.xj16.pocketscan.data.AreaConfig
import dev.xj16.pocketscan.data.ReceiptEntity
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Was exportiert werden soll: Tabelle als Excel und/oder CSV, Beleg-PDFs als ZIP. */
data class ExportRequest(
    val receipts: List<ReceiptEntity>,
    val xlsx: Boolean,
    val csv: Boolean,
    val pdfZip: Boolean,
    /** true = in Downloads/PocketScan speichern, false = Teilen-Menü öffnen. */
    val save: Boolean,
    /** Komplettsicherung: ein ZIP mit Excel-Tabelle und allen PDFs (zum Wiederherstellen auf einem anderen Handy). */
    val backup: Boolean = false,
)

/**
 * Erzeugt die gewählten Export-Dateien (Excel, CSV, PDF-ZIP) im App-Cache und
 * speichert sie wahlweise in Downloads/PocketScan oder gibt sie an das
 * Teilen-Menü weiter.
 */
object ExportBundle {

    private const val XLSX_MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

    data class Item(val file: File, val mime: String)
    data class Result(val items: List<Item>, val pdfIncluded: Int, val pdfSkipped: Int)

    fun build(context: Context, req: ExportRequest, areas: List<AreaConfig>): Result {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val stamp = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"))
        val items = mutableListOf<Item>()
        var included = 0
        var skipped = 0

        if (req.xlsx || req.csv) {
            val rows = LedgerTable.rows(req.receipts, areas)
            if (req.xlsx) {
                val f = File(dir, "PocketScan_Ausgaben_$stamp.xlsx")
                f.writeBytes(XlsxIo.write(rows))
                items += Item(f, XLSX_MIME)
            }
            if (req.csv) {
                val f = File(dir, "PocketScan_Ausgaben_$stamp.csv")
                f.writeText(LedgerTable.toCsv(rows), Charsets.UTF_8)
                items += Item(f, "text/csv")
            }
        }
        if (req.backup) {
            val table = XlsxIo.write(LedgerTable.rows(req.receipts, areas))
            val z = ReceiptZipExporter.build(
                context, req.receipts,
                pathPrefix = "Belege/",
                extra = listOf(BackupZip.TABLE_NAME to table),
                baseName = "PocketScan_Sicherung",
            )
            if (!req.pdfZip) { included = z.included; skipped = z.skipped }
            z.file?.let { items += Item(it, "application/zip") }
        }
        if (req.pdfZip) {
            val z = ReceiptZipExporter.build(context, req.receipts)
            included = z.included
            skipped = z.skipped
            z.file?.let { items += Item(it, "application/zip") }
        }
        return Result(items, included, skipped)
    }

    fun shareIntent(context: Context, items: List<Item>): Intent {
        val uris = ArrayList<Uri>(items.map {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it.file)
        })
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = items.first().mime
                putExtra(Intent.EXTRA_STREAM, uris.first())
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "*/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            }
        }
        return intent.apply {
            putExtra(Intent.EXTRA_SUBJECT, "PocketScan Export")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    /** Kopiert die Dateien nach Downloads/PocketScan (ab Android 10, ohne Berechtigung). */
    fun saveToDownloads(context: Context, items: List<Item>) {
        check(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) { "Speichern braucht Android 10 oder neuer – bitte „Teilen“ nutzen." }
        val resolver = context.contentResolver
        val collection = MediaStore.Files.getContentUri("external")
        for (item in items) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, item.file.name)
                put(MediaStore.MediaColumns.MIME_TYPE, item.mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/PocketScan")
            }
            val uri = resolver.insert(collection, values) ?: error("Datei konnte nicht angelegt werden")
            resolver.openOutputStream(uri)?.use { out -> item.file.inputStream().use { it.copyTo(out) } }
                ?: error("Datei konnte nicht geschrieben werden")
        }
    }
}
