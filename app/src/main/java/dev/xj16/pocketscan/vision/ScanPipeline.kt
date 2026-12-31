package dev.xj16.pocketscan.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import dev.xj16.pocketscan.ml.CategoryClassifier
import dev.xj16.pocketscan.ml.SpendCategory
import dev.xj16.pocketscan.ocr.OcrResult
import dev.xj16.pocketscan.ocr.ParsedReceipt
import dev.xj16.pocketscan.ocr.ReceiptParser
import dev.xj16.pocketscan.ocr.TextRecognizer
import dev.xj16.pocketscan.util.ImageStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Orchestrates the full offline capture-to-fields pipeline:
 *
 *   raw photo → [DocumentScanner] (edge detect + perspective warp + normalize)
 *             → OCR on two image variants (normalized gray + original colour),
 *               plus rotated retries if the result looks like gibberish
 *             → [ReceiptParser] (merchant/date/total/currency/tip/city)
 *             → [CategoryClassifier] (TFLite / keyword spending category)
 *
 * The attempt with the best receipt-quality score wins; fields the winner
 * is missing are filled from the other attempts. Nothing touches the network.
 */
class ScanPipeline(
    private val scanner: DocumentScanner = DocumentScanner(),
    private val recognizer: TextRecognizer = TextRecognizer(),
) {

    // Lazily built from the first Context we see; the TFLite model (if any)
    // lives in assets, so we need a context to open it.
    private var classifier: CategoryClassifier? = null

    data class Output(
        val croppedImagePath: String,
        val rawText: String,
        val parsed: ParsedReceipt,
        val category: SpendCategory,
        val edgesDetected: Boolean,
    )

    private class Attempt(
        val ocr: OcrResult,
        val parsed: ParsedReceipt,
        val score: Int,
        val rotation: Int,
    )

    suspend fun process(context: Context, photo: Bitmap): Output {
        val input = withContext(Dispatchers.Default) { limitSize(photo) }
        val scan = withContext(Dispatchers.Default) { scanner.scan(input) }

        // Variante A: normalisiertes Graubild. Variante B: entzerrtes Farbbild.
        val attempts = ArrayList<Attempt>()
        attempts.add(runOcr(scan.bitmap, 0))
        scan.colorBitmap?.let { color -> attempts.add(runOcr(color, 0)) }

        var best = attempts.maxByOrNull { it.score }!!
        var savedBitmap = scan.bitmap

        // Sicherheitsnetz: Liest der Zuschnitt schlecht, wurde evtl. Text abgeschnitten
        // oder ein falsches Viereck erwischt -> zusätzlich das ganze Foto lesen.
        var usedFullFrame = false
        if (scan.detected && best.score < FULLFRAME_BELOW_SCORE) {
            val full = withContext(Dispatchers.Default) { scanner.fullFrame(input) }
            if (full != null) {
                val attempt = runOcr(full, 0)
                attempts.add(attempt)
                if (attempt.score > best.score) {
                    best = attempt
                    savedBitmap = full
                    usedFullFrame = true
                }
            }
        }

        // Wirkt der Text wie Kauderwelsch? Dann liegt das Foto evtl. quer/kopfüber.
        if (best.score < ROTATE_BELOW_SCORE) {
            val savedBase = savedBitmap
            for (deg in intArrayOf(90, 270, 180)) {
                val rotated = withContext(Dispatchers.Default) { rotate(savedBase, deg) }
                val attempt = runOcr(rotated, deg)
                attempts.add(attempt)
                if (attempt.score > best.score) {
                    best = attempt
                    savedBitmap = rotated
                }
                if (best.score >= ROTATE_BELOW_SCORE) break
            }
        }

        val path = withContext(Dispatchers.IO) { ImageStore.save(context, savedBitmap) }

        // Fehlende Felder aus den anderen Versuchen ergänzen.
        val b = best.parsed
        val merged = ParsedReceipt(
            merchant = b.merchant ?: attempts.firstNotNullOfOrNull { it.parsed.merchant },
            date = b.date ?: attempts.firstNotNullOfOrNull { it.parsed.date },
            totalMinor = b.totalMinor ?: attempts.firstNotNullOfOrNull { it.parsed.totalMinor },
            currency = b.currency ?: attempts.firstNotNullOfOrNull { it.parsed.currency },
            tipMinor = b.tipMinor ?: attempts.firstNotNullOfOrNull { it.parsed.tipMinor },
            city = b.city ?: attempts.firstNotNullOfOrNull { it.parsed.city },
        )

        // Kategorisierung: Text des besten Versuchs, die anderen Texte hängen wir an.
        val categoryText = best.ocr.text
        val category = withContext(Dispatchers.Default) {
            val clf = classifier ?: CategoryClassifier.create(context.applicationContext)
                .also { classifier = it }
            clf.classify(categoryText)
        }
        return Output(
            croppedImagePath = path,
            rawText = best.ocr.text,
            parsed = merged,
            category = category,
            edgesDetected = scan.detected && !usedFullFrame,
        )
    }

    private suspend fun runOcr(bitmap: Bitmap, rotation: Int): Attempt {
        val ocr = try {
            recognizer.recognizeRows(bitmap)
        } catch (t: Throwable) {
            OcrResult.EMPTY
        }
        return withContext(Dispatchers.Default) {
            val parsed = ReceiptParser.parse(ocr.text, ocr.heights)
            Attempt(ocr, parsed, ReceiptParser.qualityScore(ocr.text), rotation)
        }
    }

    private fun rotate(src: Bitmap, degrees: Int): Bitmap {
        val m = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    /** Sehr große Kamerabilder (> MAX_INPUT_SIDE) werden verkleinert, das spart Speicher. */
    private fun limitSize(src: Bitmap): Bitmap {
        val longest = maxOf(src.width, src.height)
        if (longest <= MAX_INPUT_SIDE) return src
        val f = MAX_INPUT_SIDE.toFloat() / longest
        return Bitmap.createScaledBitmap(
            src,
            (src.width * f).toInt().coerceAtLeast(1),
            (src.height * f).toInt().coerceAtLeast(1),
            true,
        )
    }

    fun close() {
        recognizer.close()
        classifier?.close()
    }

    private companion object {
        const val MAX_INPUT_SIDE = 4000
        const val ROTATE_BELOW_SCORE = 7

        /** Unter diesem Wert wird zusätzlich das ganze (nicht zugeschnittene) Foto gelesen. */
        const val FULLFRAME_BELOW_SCORE = 11
    }
}
