package dev.xj16.pocketscan.data

import java.text.Normalizer

/**
 * Erkennt, ob ein Beleg schon im Journal steht: gleicher Betrag in gleicher
 * Währung am selben Tag. Ohne Datum zählt ein gleicher Betrag mit ähnlichem
 * Händlernamen. Reine Logik, ohne Android.
 */
object DuplicateCheck {

    fun find(
        existing: List<ReceiptEntity>,
        merchant: String,
        epochDay: Long?,
        totalMinor: Long,
        currency: String,
        ignoreId: Long = 0L,
    ): List<ReceiptEntity> {
        if (totalMinor <= 0L) return emptyList()
        return existing.filter { r ->
            if (r.id == ignoreId && ignoreId != 0L) return@filter false
            if (r.totalMinor != totalMinor || !r.currency.equals(currency, ignoreCase = true)) return@filter false
            if (epochDay != null) {
                DashboardLogic.effectiveDay(r) == epochDay
            } else {
                similar(r.merchant, merchant)
            }
        }
    }

    /** Händlernamen gelten als ähnlich, wenn einer im anderen steckt (nur Buchstaben und Ziffern verglichen). */
    fun similar(a: String, b: String): Boolean {
        val x = norm(a)
        val y = norm(b)
        if (x.length < 3 || y.length < 3) return false
        return x.contains(y) || y.contains(x)
    }

    private fun norm(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
            .filter { it.isLetterOrDigit() && it.code < 128 }
}
