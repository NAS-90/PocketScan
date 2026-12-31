package dev.xj16.pocketscan.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri

/**
 * Liest bereits gescannte Belege im PDF-Format ein: Die erste Seite wird mit
 * dem in Android eingebauten [PdfRenderer] offline als Bild gerendert und läuft
 * dann durch dieselbe Erkennung wie ein Foto.
 */
object PdfImporter {

    private const val TARGET_WIDTH = 1800f
    private const val MAX_SIDE = 4000f

    fun isPdf(context: Context, uri: Uri): Boolean {
        val type = context.contentResolver.getType(uri)
        return type == "application/pdf" || uri.toString().lowercase().contains(".pdf")
    }

    /** Erste Seite als weißes Bitmap, oder null wenn das PDF nicht lesbar/leer ist. */
    fun renderFirstPage(context: Context, uri: Uri): Bitmap? {
        return try {
            val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return null
            try {
                val renderer = PdfRenderer(pfd)
                try {
                    if (renderer.pageCount == 0) return null
                    val page = renderer.openPage(0)
                    try {
                        val scale = minOf(TARGET_WIDTH / page.width, MAX_SIDE / page.height)
                        val w = (page.width * scale).toInt().coerceAtLeast(1)
                        val h = (page.height * scale).toInt().coerceAtLeast(1)
                        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmap
                    } finally {
                        page.close()
                    }
                } finally {
                    renderer.close()
                }
            } finally {
                pfd.close()
            }
        } catch (t: Throwable) {
            null
        }
    }
}
