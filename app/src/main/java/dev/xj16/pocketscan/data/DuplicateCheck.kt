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

    /**
     * Gleicher Händler, gleicher Tag, gleiche Währung, aber anderer Betrag (höchstens 30 % Unterschied):
     * der typische Fall "einmal mit, einmal ohne Trinkgeld erfasst".
     */
    fun tipVariants(
        existing: List<ReceiptEntity>,
        merchant: String,
        epochDay: Long?,
        totalMinor: Long,
        currency: String,
        ignoreId: Long = 0L,
    ): List<ReceiptEntity> {
        if (epochDay == null || totalMinor <= 0L) return emptyList()
        return existing.filter { r ->
            !(ignoreId != 0L && r.id == ignoreId) &&
                r.totalMinor != totalMinor &&
                r.currency.equals(currency, ignoreCase = true) &&
                DashboardLogic.effectiveDay(r) == epochDay &&
                similar(r.merchant, merchant) &&
                closeAmounts(r.totalMinor, totalMinor)
        }
    }

    /** IDs aller Belege, zu denen es eine solche Trinkgeld-Variante in [all] gibt. */
    fun variantIds(all: List<ReceiptEntity>): Set<Long> {
        val out = HashSet<Long>()
        for (group in all.groupBy { DashboardLogic.effectiveDay(it) }.values) {
            if (group.size < 2) continue
            for (i in group.indices) for (j in i + 1 until group.size) {
                val a = group[i]
                val b = group[j]
                if (a.totalMinor != b.totalMinor && a.currency.equals(b.currency, ignoreCase = true) &&
                    similar(a.merchant, b.merchant) && closeAmounts(a.totalMinor, b.totalMinor)
                ) {
                    out.add(a.id); out.add(b.id)
                }
            }
        }
        return out
    }

    private fun closeAmounts(a: Long, b: Long): Boolean {
        val lo = minOf(a, b)
        val hi = maxOf(a, b)
        return lo > 0L && hi * 10 <= lo * 13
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
