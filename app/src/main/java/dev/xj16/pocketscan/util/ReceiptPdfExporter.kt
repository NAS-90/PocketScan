package dev.xj16.pocketscan.util

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import dev.xj16.pocketscan.data.ReceiptEntity
import java.io.ByteArrayOutputStream
import java.time.LocalDate

/**
 * Renders a saved [ReceiptEntity]'s scan into a PDF and stores it in the
 * shared Documents collection, under `Documents/Belege/<Jahr>/<Kategorie>/`.
 * Optionally adds a filled-in Bewirtungsbeleg as a second page (Beleg = Seite
 * 1, Bewirtungsbeleg = Seite 2).
 *
 * Uses [MediaStore] — the supported way to write into shared storage on
 * Android 10+ (API 29+) without any storage permission.
 */
object ReceiptPdfExporter {

    private const val MIME_PDF = "application/pdf"

    /** Plain, one-page export: just the scanned receipt. */
    fun export(context: Context, receipt: ReceiptEntity): Uri? {
        val imagePath = receipt.imagePath ?: return null
        val bitmap = BitmapFactory.decodeFile(imagePath) ?: return null
        return save(context, receipt, renderPdf(listOf(bitmap)))
    }

    /**
     * Two-page export: Seite 1 = gescannter Beleg, Seite 2 = ausgefüllter
     * Bewirtungsbeleg (Name, Unterschrift, plus die übergebenen Angaben).
     */
    fun exportWithBewirtungsbeleg(
        context: Context,
        receipt: ReceiptEntity,
        ort: String,
        guests: String,
        anlass: String,
        tipMinor: Long,
    ): Uri? {
        val imagePath = receipt.imagePath ?: return null
        val receiptBitmap = BitmapFactory.decodeFile(imagePath) ?: return null
        val purchaseDate = receipt.purchaseEpochDay?.let { LocalDate.ofEpochDay(it) }
        val templateBitmap = BewirtungsbelegRenderer.render(
            context = context,
            date = purchaseDate,
            totalMinor = receipt.totalMinor,
            tipMinor = tipMinor,
            ort = ort,
            guests = guests,
            anlass = anlass,
        ) ?: return null
        return save(context, receipt, renderPdf(listOf(receiptBitmap, templateBitmap)))
    }

    private fun save(context: Context, receipt: ReceiptEntity, pdfBytes: ByteArray): Uri? {
        val purchaseDate = receipt.purchaseEpochDay?.let { LocalDate.ofEpochDay(it) }
        val fileName = ReceiptFileNamer.buildFileName(
            date = purchaseDate,
            merchant = receipt.merchant,
            totalMinor = receipt.totalMinor,
            currency = receipt.currency,
        )
        val year = (purchaseDate ?: LocalDate.now()).year
        val relativeDir = "${Environment.DIRECTORY_DOCUMENTS}/Belege/${folderName(receipt.area)}/$year/${folderName(receipt.category)}"

        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, MIME_PDF)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativeDir)
        }

        val collection = MediaStore.Files.getContentUri("external")
        val uri = resolver.insert(collection, values) ?: return null
        resolver.openOutputStream(uri)?.use { out -> out.write(pdfBytes) } ?: return null
        return uri
    }

    /** Ordnernamen dürfen keine Pfad-/Sonderzeichen enthalten. */
    fun folderName(raw: String): String =
        raw.replace(Regex("[\\\\/:*?\"<>|]"), "-").trim().ifEmpty { "Sonstiges" }

    fun renderPdf(bitmaps: List<Bitmap>): ByteArray {
        val document = PdfDocument()
        bitmaps.forEachIndexed { index, bitmap ->
            val pageInfo = PdfDocument.PageInfo.Builder(bitmap.width, bitmap.height, index + 1).create()
            val page = document.startPage(pageInfo)
            page.canvas.drawBitmap(bitmap, 0f, 0f, null)
            document.finishPage(page)
        }
        val out = ByteArrayOutputStream()
        document.writeTo(out)
        document.close()
        return out.toByteArray()
    }
}