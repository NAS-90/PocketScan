package dev.xj16.pocketscan.util

import android.content.Context
import dev.xj16.pocketscan.data.PdfIndex
import dev.xj16.pocketscan.data.ReceiptEntity
import dev.xj16.pocketscan.data.ReceiptRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Speichert die Korrektur eines Belegs: die Zeile im Journal (und damit in
 * jeder späteren Excel/CSV-Tabelle) wird überschrieben, das alte PDF unter
 * Dokumente/Belege wird unter dem neuen, richtigen Namen und Ordner abgelegt
 * und das alte entfernt.
 */
object ReceiptEditor {

    data class Outcome(
        /** Ein PDF unter dem neuen Namen/Ordner wurde angelegt. */
        val pdfWritten: Boolean,
        /** Das alte PDF wurde gelöscht. false = konnte nicht gelöscht werden (bleibt liegen, wird aber nicht wieder eingelesen). */
        val oldPdfRemoved: Boolean,
        /** Es gab überhaupt ein altes PDF. */
        val hadOldPdf: Boolean,
    )

    suspend fun apply(
        context: Context,
        repo: ReceiptRepository,
        old: ReceiptEntity,
        new: ReceiptEntity,
    ): Outcome = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val oldName = PdfIndex.expectedName(old)
        val newName = PdfIndex.expectedName(new)
        val oldDir = StoredPdfs.relativeDirFor(old)
        val newDir = StoredPdfs.relativeDirFor(new)

        var written = false
        var removed = false
        var hadOld = false

        if (oldName != newName || oldDir != newDir) {
            val oldUri = StoredPdfs.findUri(app, oldDir.removePrefix("Documents/Belege/"), oldName)
            hadOld = oldUri != null
            // Bevorzugt das vorhandene PDF (inkl. Bewirtungsbeleg-Seite) umbenennen/verschieben,
            // sonst aus dem gespeicherten Scan neu erzeugen.
            val bytes = oldUri?.let { StoredPdfs.read(app, it) } ?: StoredPdfs.renderFromScan(old.imagePath)
            if (bytes != null) {
                written = StoredPdfs.write(app, newDir, newName, bytes) != null
                if (written && oldUri != null) removed = StoredPdfs.delete(app, oldUri)
            }
            // Altes PDF nicht entfernbar oder nicht auffindbar: nie wieder als neuen Beleg einlesen.
            if (oldName != newName && !removed) StoredPdfs.addIgnored(app, oldName)
        }
        repo.update(new)
        Outcome(written, removed, hadOld)
    }
}
