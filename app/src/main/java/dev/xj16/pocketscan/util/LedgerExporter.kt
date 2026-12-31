package dev.xj16.pocketscan.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import dev.xj16.pocketscan.data.AreaConfig
import dev.xj16.pocketscan.data.ReceiptEntity
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Schreibt die Ausgabentabelle (Spalten A–M wie in der Excel-Vorlage, dazu
 * Bereich/Währung/Beleg-Datei für den Wiederimport) als .xlsx oder .csv in
 * den App-Cache und liefert einen Teilen-Intent über den [FileProvider].
 */
object LedgerExporter {

    private const val XLSX_MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

    fun exportIntent(
        context: Context,
        receipts: List<ReceiptEntity>,
        areas: List<AreaConfig>,
        xlsx: Boolean,
    ): Intent {
        val rows = LedgerTable.rows(receipts, areas)
        val stamp = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"))
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "PocketScan_Ausgaben_$stamp." + if (xlsx) "xlsx" else "csv")
        if (xlsx) file.writeBytes(XlsxIo.write(rows)) else file.writeText(LedgerTable.toCsv(rows), Charsets.UTF_8)

        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = if (xlsx) XLSX_MIME else "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "PocketScan Ausgaben")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
