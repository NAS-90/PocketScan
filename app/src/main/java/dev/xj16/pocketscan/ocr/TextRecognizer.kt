package dev.xj16.pocketscan.ocr

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Eine optische Zeile des Belegs (Label und Betrag stehen hier in EINER Zeile). */
data class OcrRow(val text: String, val height: Float, val top: Float)

/** Ergebnis eines OCR-Laufs: Text zeilenweise + gedruckte Texthöhe je Zeile. */
data class OcrResult(val text: String, val heights: List<Float>) {
    companion object {
        val EMPTY = OcrResult("", emptyList())
    }
}

/**
 * On-device OCR wrapper around ML Kit's Latin text recognizer.
 *
 * The recognition model is *bundled* into the APK, so inference runs fully
 * offline — no Play Services download, no network round-trip.
 */
class TextRecognizer {

    private val recognizer =
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    /** Runs OCR on [bitmap] and returns the full recognized text block. */
    suspend fun recognize(bitmap: Bitmap): String =
        suspendCancellableCoroutine { cont ->
            val image = InputImage.fromBitmap(bitmap, /* rotationDegrees = */ 0)
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    cont.resume(visionText.text)
                }
                .addOnFailureListener { e ->
                    cont.resumeWithException(e)
                }
            cont.invokeOnCancellation {
                // ML Kit tasks are not directly cancelable; nothing to do per request.
            }
        }

    /**
     * OCR mit Geometrie: Die erkannten Textzeilen werden anhand ihrer Position
     * wieder zu visuellen Zeilen zusammengesetzt ("Rechnungsbetrag" links und
     * "47,80" rechts landen so in einer Zeile). Die Texthöhe hilft dem Parser,
     * den Restaurantnamen (meist groß gedruckt) zu finden.
     */
    suspend fun recognizeRows(bitmap: Bitmap): OcrResult =
        suspendCancellableCoroutine { cont ->
            val image = InputImage.fromBitmap(bitmap, /* rotationDegrees = */ 0)
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    val lines = visionText.textBlocks.flatMap { it.lines }
                    val rows = groupIntoRows(lines)
                    if (rows.isEmpty()) {
                        cont.resume(OcrResult(visionText.text, emptyList()))
                    } else {
                        cont.resume(
                            OcrResult(
                                text = rows.joinToString("\n") { it.text },
                                heights = rows.map { it.height },
                            ),
                        )
                    }
                }
                .addOnFailureListener { e ->
                    cont.resumeWithException(e)
                }
        }

    private fun groupIntoRows(lines: List<com.google.mlkit.vision.text.Text.Line>): List<OcrRow> {
        class Item(val text: String, val left: Int, val top: Int, val centerY: Float, val height: Float)

        val items = lines.mapNotNull { line ->
            val box = line.boundingBox ?: return@mapNotNull null
            val t = line.text.replace('\n', ' ').trim()
            if (t.isEmpty()) return@mapNotNull null
            Item(t, box.left, box.top, (box.top + box.bottom) / 2f, (box.bottom - box.top).toFloat())
        }.sortedBy { it.centerY }

        val rows = ArrayList<MutableList<Item>>()
        for (item in items) {
            val row = rows.firstOrNull { r ->
                val rowCenter = r.map { it.centerY }.average().toFloat()
                val rowMinHeight = r.minOf { it.height }
                kotlin.math.abs(rowCenter - item.centerY) < 0.55f * minOf(rowMinHeight, item.height)
            }
            if (row != null) row.add(item) else rows.add(mutableListOf(item))
        }

        return rows
            .sortedBy { r -> r.minOf { it.top } }
            .map { r ->
                val ordered = r.sortedBy { it.left }
                OcrRow(
                    text = ordered.joinToString("  ") { it.text },
                    height = r.maxOf { it.height },
                    top = r.minOf { it.top }.toFloat(),
                )
            }
    }

    fun close() = recognizer.close()
}
