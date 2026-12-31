package dev.xj16.pocketscan.util

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import dev.xj16.pocketscan.data.PdfIndex
import dev.xj16.pocketscan.data.ReceiptEntity

/**
 * Zugriff auf die PDF-Belege in Dokumente/Belege (Suchen, Lesen, Schreiben,
 * Löschen) und die Liste der Dateinamen, die nicht (wieder) eingelesen werden
 * sollen. Alles offline über MediaStore bzw. den Ordner-Auswahldialog.
 */
object StoredPdfs {

    /** Eine gefundene PDF-Datei; [id] ist ihre Uri als Text. */
    data class Found(val name: String, val relativePath: String, val id: String)

    private const val PREFS = "pocketscan_pdf_index"
    private const val KEY_IGNORED = "ignored"
    private const val KEY_AUTO_SCAN = "auto_scan_v2"

    // --- Auflisten ---------------------------------------------------------------

    /** Alle PDFs unter Documents/Belege, die die App über MediaStore sehen darf (Android 10+). */
    fun listMediaStore(context: Context): List<Found> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return emptyList()
        val out = ArrayList<Found>()
        try {
            val collection = MediaStore.Files.getContentUri("external")
            val projection = arrayOf(
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.RELATIVE_PATH,
            )
            val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?"
            context.contentResolver.query(collection, projection, selection, arrayOf("Documents/Belege/%", "%.pdf"), null)?.use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(1) ?: continue
                    out.add(Found(name, c.getString(2).orEmpty(), ContentUris.withAppendedId(collection, c.getLong(0)).toString()))
                }
            }
        } catch (_: Throwable) {
        }
        return out
    }

    /** Alle PDFs in einem vom Nutzer gewählten Ordner (inkl. Unterordner), über den Ordner-Auswahldialog. */
    fun listTree(context: Context, treeUri: Uri): List<Found> {
        val out = ArrayList<Found>()
        try {
            val resolver = context.contentResolver
            val rootId = DocumentsContract.getTreeDocumentId(treeUri)
            var rootName = ""
            resolver.query(
                DocumentsContract.buildDocumentUriUsingTree(treeUri, rootId),
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null,
            )?.use { if (it.moveToFirst()) rootName = it.getString(0).orEmpty() }

            fun walk(docId: String, path: String, depth: Int) {
                if (depth > 8) return
                val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
                val entries = ArrayList<Triple<String, String, String>>()
                resolver.query(
                    children,
                    arrayOf(
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                        DocumentsContract.Document.COLUMN_MIME_TYPE,
                    ),
                    null, null, null,
                )?.use { c ->
                    while (c.moveToNext()) {
                        entries.add(Triple(c.getString(0).orEmpty(), c.getString(1).orEmpty(), c.getString(2).orEmpty()))
                    }
                }
                for ((id, name, mime) in entries) {
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        walk(id, "$path/$name", depth + 1)
                    } else if (name.endsWith(".pdf", ignoreCase = true)) {
                        out.add(Found(name, path, DocumentsContract.buildDocumentUriUsingTree(treeUri, id).toString()))
                    }
                }
            }
            walk(rootId, rootName, 0)
        } catch (_: Throwable) {
        }
        return out
    }

    // --- Lesen / Schreiben / Löschen ---------------------------------------------

    /** Sucht ein früher gespeichertes PDF (erst im passenden Ordner, dann überall unter Belege). */
    fun findUri(context: Context, subDir: String, fileName: String): Uri? = try {
        val resolver = context.contentResolver
        val collection = MediaStore.Files.getContentUri("external")
        val queries = listOf(
            "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.RELATIVE_PATH}=?" to
                arrayOf(fileName, "Documents/Belege/$subDir/"),
            "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?" to
                arrayOf(fileName, "Documents/Belege/%"),
        )
        var found: Uri? = null
        for ((selection, args) in queries) {
            resolver.query(collection, arrayOf(MediaStore.MediaColumns._ID), selection, args, null)?.use { c ->
                if (c.moveToFirst()) found = ContentUris.withAppendedId(collection, c.getLong(0))
            }
            if (found != null) break
        }
        found
    } catch (_: Throwable) {
        null
    }

    fun read(context: Context, uri: Uri): ByteArray? = try {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }?.takeIf { it.isNotEmpty() }
    } catch (_: Throwable) {
        null
    }

    fun findBytes(context: Context, subDir: String, fileName: String): ByteArray? =
        findUri(context, subDir, fileName)?.let { read(context, it) }

    /** Legt ein PDF unter [relativeDir] (z. B. "Documents/Belege/Privat/2026/Lebensmittel") an. */
    fun write(context: Context, relativeDir: String, fileName: String, bytes: ByteArray): Uri? = try {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativeDir)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Files.getContentUri("external"), values)
        if (uri != null) {
            val ok = resolver.openOutputStream(uri)?.use { it.write(bytes); true } ?: false
            if (ok) uri else null
        } else {
            null
        }
    } catch (_: Throwable) {
        null
    }

    /** Löscht eine Datei; false, wenn das nicht erlaubt war (z. B. nicht von dieser App angelegt). */
    fun delete(context: Context, uri: Uri): Boolean = try {
        context.contentResolver.delete(uri, null, null) > 0
    } catch (_: Throwable) {
        false
    }

    /** true, wenn zum Beleg wirklich eine Scan-/PDF-Bilddatei auf dem Gerät liegt (nicht nur ein Pfad in der Datenbank). */
    fun hasScan(r: ReceiptEntity): Boolean {
        val path = r.imagePath ?: return false
        val f = java.io.File(path)
        return f.isFile && f.length() > 0L
    }

    /** Erzeugt ein PDF aus dem gespeicherten Scan-Bild; null ohne Bild. */
    fun renderFromScan(imagePath: String?): ByteArray? {
        val path = imagePath ?: return null
        val bmp = runCatching { BitmapFactory.decodeFile(path) }.getOrNull() ?: return null
        return try {
            ReceiptPdfExporter.renderPdf(listOf(bmp))
        } finally {
            bmp.recycle()
        }
    }

    /** Ordner (relativ zu Dokumente) für einen Beleg: Documents/Belege/<Bereich>/<Jahr>/<Kategorie>. */
    fun relativeDirFor(r: ReceiptEntity): String {
        val day = r.purchaseEpochDay ?: (r.createdAt / 86_400_000L)
        val year = java.time.LocalDate.ofEpochDay(day).year
        return "Documents/Belege/${ReceiptPdfExporter.folderName(r.area)}/$year/${ReceiptPdfExporter.folderName(r.category)}"
    }

    // --- Verknüpfter Belege-Ordner (einmal gewählt, danach automatisch) ---------------

    private const val KEY_TREE = "tree_uri"

    /** Merkt sich den gewählten Ordner dauerhaft (Android-Berechtigung bleibt bis zur Deinstallation). */
    fun saveTree(context: Context, uri: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Throwable) {
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_TREE, uri.toString()).apply()
    }

    /** Der gespeicherte Ordner, falls die App ihn noch lesen darf. */
    fun linkedTree(context: Context): Uri? {
        val text = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_TREE, null) ?: return null
        val uri = Uri.parse(text)
        val ok = context.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }
        return if (ok) uri else null
    }

    /** Anzeigename des Ordners (letzter Teil der Kennung), z. B. "Documents/Belege". */
    fun treeLabel(uri: Uri): String = try {
        DocumentsContract.getTreeDocumentId(uri).substringAfter(':', "")
    } catch (_: Throwable) {
        uri.lastPathSegment.orEmpty()
    }

    // --- Merkliste: nicht (wieder) einlesen ---------------------------------------

    fun ignoredNames(context: Context): Set<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(KEY_IGNORED, emptySet()).orEmpty().toSet()

    fun addIgnored(context: Context, fileName: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val next = prefs.getStringSet(KEY_IGNORED, emptySet()).orEmpty().toMutableSet()
        next.add(PdfIndex.baseName(fileName).lowercase())
        prefs.edit().putStringSet(KEY_IGNORED, next).apply()
    }

    /** Der PDF-Name dieses Belegs soll beim Einlesen nicht wieder auftauchen (Beleg gelöscht/ersetzt). */
    fun ignoreFor(context: Context, r: ReceiptEntity) = addIgnored(context, PdfIndex.expectedName(r))

    fun autoScanDone(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_AUTO_SCAN, false)

    fun markAutoScanDone(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_AUTO_SCAN, true).apply()
    }
}
