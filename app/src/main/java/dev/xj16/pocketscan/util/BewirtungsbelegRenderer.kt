package dev.xj16.pocketscan.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import dev.xj16.pocketscan.data.BewirtungsSettings
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Draws the Bewirtungsbeleg (German hospitality-expense form) as a compact,
 * modern, black-and-white receipt-style page — entirely with Canvas, no
 * template PDF to rasterize. Narrower than A4, and drawn once on a generously
 * sized scratch canvas, then cropped to the content's actual height, so the
 * page is exactly as long as it needs to be.
 */
object BewirtungsbelegRenderer {

    private const val PAGE_WIDTH = 460f
    private const val MAX_PAGE_HEIGHT = 1400f
    private const val MARGIN = 36f
    private const val SCALE = 3f // supersampling: schärfer beim Zoomen/Drucken, gleiches Layout
    private const val CONTENT_WIDTH = PAGE_WIDTH - 2 * MARGIN

    private val DATE_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy")

    private val INK = Color.BLACK
    private val MUTED = Color.rgb(117, 117, 117)
    private val HAIRLINE_COLOR = Color.rgb(209, 209, 209)

    fun render(
        context: Context,
        date: LocalDate?,
        totalMinor: Long,
        tipMinor: Long,
        ort: String,
        guests: String,
        anlass: String,
    ): Bitmap {
        val hostName = BewirtungsSettings.getHostName(context)
        val signatureBitmap = BewirtungsSettings.getSignaturePath(context)
            ?.let { path -> runCatching { BitmapFactory.decodeFile(path) }.getOrNull() }

        val title = textPaint(20f, bold = true, color = INK)
        val dateHeader = textPaint(11f, color = MUTED)
        val label = textPaint(9.5f, bold = true, color = MUTED)
        val value = textPaint(13f, color = INK)
        val amountLabel = textPaint(9.5f, bold = true, color = MUTED)
        val amountValue = textPaint(16f, bold = true, color = INK)
        val caption = textPaint(9f, color = MUTED)
        val hairline = Paint().apply { color = HAIRLINE_COLOR; strokeWidth = 1f }

        val dateText = (date ?: LocalDate.now()).format(DATE_FORMAT)
        val gesamtMinor = totalMinor + tipMinor
        val anlassLayout = staticLayout(anlass.ifBlank { "–" }, value, CONTENT_WIDTH)
        val guestsLayout = staticLayout(guests.ifBlank { "–" }, value, CONTENT_WIDTH)

        val scratch = Bitmap.createBitmap(
            (PAGE_WIDTH * SCALE).toInt(),
            (MAX_PAGE_HEIGHT * SCALE).toInt(),
            Bitmap.Config.ARGB_8888,
        )
        val canvas = Canvas(scratch)
        canvas.drawColor(Color.WHITE)
        canvas.scale(SCALE, SCALE)

        var cy = MARGIN
        canvas.drawText("BEWIRTUNGSBELEG", MARGIN, cy + 16f, title)
        canvas.drawText(
            dateText,
            PAGE_WIDTH - MARGIN - dateHeader.measureText(dateText),
            cy + 14f,
            dateHeader,
        )
        cy += 28f
        canvas.drawLine(MARGIN, cy, PAGE_WIDTH - MARGIN, cy, hairline)
        cy += 24f

        cy = drawGroup(canvas, cy, "ORT", ort.ifBlank { "–" }, label, value)
        cy = drawGroup(canvas, cy, "BEWIRTENDE PERSON", hostName.ifBlank { "–" }, label, value)

        canvas.drawText("ANLASS DER BEWIRTUNG", MARGIN, cy, label)
        canvas.save()
        canvas.translate(MARGIN, cy + 8f)
        anlassLayout.draw(canvas)
        canvas.restore()
        cy += 8f + anlassLayout.height + 20f

        canvas.drawText("BEWIRTETE PERSONEN", MARGIN, cy, label)
        canvas.save()
        canvas.translate(MARGIN, cy + 8f)
        guestsLayout.draw(canvas)
        canvas.restore()
        cy += 8f + guestsLayout.height + 24f

        canvas.drawLine(MARGIN, cy, PAGE_WIDTH - MARGIN, cy, hairline)
        cy += 28f

        val colWidth = CONTENT_WIDTH / 3f
        drawAmountColumn(canvas, MARGIN, cy, "RECHNUNG", ReceiptFileNamer.formatAmount(totalMinor), amountLabel, amountValue)
        drawAmountColumn(canvas, MARGIN + colWidth, cy, "TRINKGELD", ReceiptFileNamer.formatAmount(tipMinor), amountLabel, amountValue)
        drawAmountColumn(canvas, MARGIN + 2 * colWidth, cy, "GESAMT", ReceiptFileNamer.formatAmount(gesamtMinor), amountLabel, amountValue)
        cy += 44f

        canvas.drawLine(MARGIN, cy, PAGE_WIDTH - MARGIN, cy, hairline)
        cy += 28f

        canvas.drawText("ORT, DATUM", MARGIN, cy, label)
        canvas.drawText("${ort.ifBlank { "–" }}, $dateText", MARGIN, cy + 18f, value)

        val sigBoxWidth = 150f
        val sigBoxRight = PAGE_WIDTH - MARGIN
        val sigBoxLeft = sigBoxRight - sigBoxWidth
        val sigLineY = cy + 8f
        if (signatureBitmap != null) {
            val maxH = 36f
            val scale = minOf(sigBoxWidth / signatureBitmap.width, maxH / signatureBitmap.height)
            val w = signatureBitmap.width * scale
            val h = signatureBitmap.height * scale
            val dst = RectF(sigBoxRight - w, sigLineY - h - 4f, sigBoxRight, sigLineY - 4f)
            canvas.drawBitmap(signatureBitmap, null, dst, null)
        }
        canvas.drawLine(sigBoxLeft, sigLineY, sigBoxRight, sigLineY, hairline)
        canvas.drawText(
            "UNTERSCHRIFT",
            sigBoxRight - caption.measureText("UNTERSCHRIFT"),
            sigLineY + 12f,
            caption,
        )
        cy = sigLineY + 12f + MARGIN

        val finalHeight = cy.coerceIn(1f, MAX_PAGE_HEIGHT)
        return Bitmap.createBitmap(
            scratch,
            0,
            0,
            (PAGE_WIDTH * SCALE).toInt(),
            (finalHeight * SCALE).toInt(),
        )
    }

    private fun drawGroup(
        canvas: Canvas,
        y: Float,
        labelText: String,
        valueText: String,
        label: TextPaint,
        value: TextPaint,
    ): Float {
        canvas.drawText(labelText, MARGIN, y, label)
        canvas.drawText(valueText, MARGIN, y + 17f, value)
        return y + 38f
    }

    private fun drawAmountColumn(
        canvas: Canvas,
        x: Float,
        y: Float,
        labelText: String,
        amountText: String,
        label: TextPaint,
        value: TextPaint,
    ) {
        canvas.drawText(labelText, x, y, label)
        canvas.drawText(amountText, x, y + 22f, value)
    }

    private fun textPaint(size: Float, bold: Boolean = false, color: Int): TextPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }

    private fun staticLayout(text: String, paint: TextPaint, width: Float): StaticLayout =
        StaticLayout.Builder
            .obtain(text, 0, text.length, paint, width.toInt().coerceAtLeast(1))
            .setLineSpacing(2f, 1f)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .build()
}