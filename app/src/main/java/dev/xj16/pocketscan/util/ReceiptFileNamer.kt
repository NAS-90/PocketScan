package dev.xj16.pocketscan.util

import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Builds the human-readable PDF file name for a saved receipt, e.g.
 * `20260925_Gasthaus-Adler_87,40EUR.pdf`.
 *
 * Built from the confirmed (user-reviewed) fields, not the raw OCR guess,
 * and every part is sanitized so the result is always a valid Android file
 * name.
 */
object ReceiptFileNamer {

    private val DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd")

    fun buildFileName(date: LocalDate?, merchant: String, totalMinor: Long, currency: String): String {
        val datePart = (date ?: LocalDate.now()).format(DATE_FORMAT)
        val merchantPart = sanitizeMerchant(merchant)
        val amountPart = formatAmount(totalMinor)
        val currencyPart = currency.trim().uppercase().ifBlank { "EUR" }
        return "${datePart}_${merchantPart}_$amountPart$currencyPart.pdf"
    }

    /**
     * Turns a free-text merchant name into a filesystem-safe token: German
     * umlauts/ß are transliterated, everything that isn't a letter or digit
     * becomes a hyphen, and repeated/edge hyphens are trimmed.
     */
    internal fun sanitizeMerchant(merchant: String): String {
        val transliterated = merchant
            .replace("ä", "ae").replace("Ä", "Ae")
            .replace("ö", "oe").replace("Ö", "Oe")
            .replace("ü", "ue").replace("Ü", "Ue")
            .replace("ß", "ss")

        val hyphenated = transliterated
            .trim()
            .replace(Regex("[^A-Za-z0-9]+"), "-")
            .trim('-')

        return hyphenated.ifBlank { "Unbekannt" }
    }

    /** 8740 -> "87,40" (deutsches Komma, wie in deinem Beispiel). */
    internal fun formatAmount(totalMinor: Long): String {
        val major = totalMinor / 100
        val cents = (totalMinor % 100).toString().padStart(2, '0')
        return "$major,$cents"
    }
}