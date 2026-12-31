package dev.xj16.pocketscan.util

import android.content.Context
import android.net.Uri
import dev.xj16.pocketscan.data.AreaStore
import dev.xj16.pocketscan.data.ReceiptRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Stellt eine Komplettsicherung (ZIP mit Tabelle + PDFs) wieder her:
 * Tabelle importieren (ohne Doppelte), jedem Eintrag sein PDF als Scan zuordnen
 * und auf Wunsch die PDFs wieder unter Dokumente/Belege ablegen.
 */
object BackupRestore {

    data class Result(
        val rowsAdded: Int,
        val rowsDuplicate: Int,
        val receiptsFromPdf: Int,
        val relinked: Int,
        val pdfsWritten: Int,
    )

    suspend fun restore(
        context: Context,
        repo: ReceiptRepository,
        areas: AreaStore,
        zipBytes: ByteArray,
        writePdfs: Boolean,
    ): Result = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val contents = BackupZip.read(zipBytes)

        var added = 0
        var dup = 0
        contents.table?.let {
            val r = LedgerImporter.import(repo, areas, it)
            added = r.added
            dup = r.duplicates
        }

        // PDFs kurz in den Cache legen, damit sie wie Dateien aus einem Ordner behandelt werden können.
        val tmp = File(app.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        var written = 0
        var pdfAdded = 0
        var relinked = 0
        try {
            val found = contents.pdfs.mapIndexed { i, p ->
                val f = File(tmp, "$i.pdf").apply { writeBytes(p.bytes) }
                val rel = if (p.dir.isBlank()) "Documents/Belege/" else "Documents/Belege/${p.dir}/"
                StoredPdfs.Found(p.name, rel, Uri.fromFile(f).toString())
            }
            if (found.isNotEmpty()) {
                val r = PdfLibrary.import(app, repo, areas, found)
                pdfAdded = r.added
                relinked = r.relinked
            }
            if (writePdfs) {
                for (p in contents.pdfs) {
                    if (StoredPdfs.findUri(app, p.dir, p.name) != null) continue
                    val rel = if (p.dir.isBlank()) "Documents/Belege" else "Documents/Belege/${p.dir}"
                    if (StoredPdfs.write(app, rel, p.name, p.bytes) != null) written++
                }
            }
        } finally {
            tmp.deleteRecursively()
        }
        Result(added, dup, pdfAdded, relinked, written)
    }
}
