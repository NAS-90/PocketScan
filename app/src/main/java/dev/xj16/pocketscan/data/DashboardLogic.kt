package dev.xj16.pocketscan.data

import java.time.LocalDate

/** Zeitraum: Jahr und/oder Monat (1–12); null = alle. */
data class DashPeriod(val year: Int? = null, val month: Int? = null) {
    companion object { val ALL = DashPeriod() }
}
enum class DashSort { DATE, AMOUNT }

/** Sortierung der Hauptliste (Standard: neueste Belege oben). */
enum class HomeSort { DATE_DESC, DATE_ASC, AMOUNT_DESC, AMOUNT_ASC, MERCHANT }

/** Ein Jahr im Jahresvergleich: 12 Monatssummen, Jahressumme, Ø pro Monat, Spitzenmonat (1–12, 0 = keiner). */
data class YearLine(
    val year: Int,
    val monthly: List<Long>,
    val totalMinor: Long,
    val avgMinor: Long,
    val peakMonth: Int,
    val peakMinor: Long,
)

/** Ausgaben-Summe je Währung (nie über Währungen hinweg addiert). */
data class DashTotals(val currency: String, val expenseMinor: Long, val count: Int)

data class DashSlice(val category: String, val totalMinor: Long, val count: Int, val fraction: Float)

/** Ein Monat der Zeitachse; [parts] = Ausgaben je Bereich (für die gestapelte Darstellung). */
data class MonthBar(val year: Int, val month: Int, val totalMinor: Long, val parts: List<Pair<String, Long>>)

// parts = Ausgaben je Kategorie dieses Monats (gestapelte Darstellung).

/** Reine Filter-/Sortier-/Summenlogik des Dashboards – ohne Android, JVM-testbar. Die App erfasst nur Ausgaben. */
object DashboardLogic {

    /** Belegdatum, sonst Erfassungsdatum. */
    fun effectiveDay(r: ReceiptEntity): Long =
        r.purchaseEpochDay ?: (r.createdAt / 86_400_000L)

    /** [area] == null bedeutet "Gesamt"; [categories] leer = alle Kategorien. */
    fun filter(
        all: List<ReceiptEntity>,
        area: String?,
        period: DashPeriod,
        categories: Set<String> = emptySet(),
    ): List<ReceiptEntity> = filterMulti(all, setOfNotNull(area), period, categories)

    /** Wie [filter], aber mit mehreren Bereichen ([areas] leer = alle) – z. B. für den ZIP-Export. */
    fun filterMulti(
        all: List<ReceiptEntity>,
        areas: Set<String>,
        period: DashPeriod,
        categories: Set<String> = emptySet(),
    ): List<ReceiptEntity> =
        all.filter { r ->
            (areas.isEmpty() || r.area in areas) &&
                (categories.isEmpty() || r.category in categories) &&
                inPeriod(LocalDate.ofEpochDay(effectiveDay(r)), period)
        }

    fun inPeriod(d: LocalDate, period: DashPeriod): Boolean =
        (period.year == null || d.year == period.year) &&
            (period.month == null || d.monthValue == period.month)

    /** Jahre mit Belegen plus das aktuelle Jahr, aufsteigend (für die Jahresauswahl). */
    fun years(all: List<ReceiptEntity>, today: LocalDate): List<Int> =
        (all.map { LocalDate.ofEpochDay(effectiveDay(it)).year } + today.year).distinct().sorted()

    fun sort(rows: List<ReceiptEntity>, key: DashSort, ascending: Boolean): List<ReceiptEntity> {
        val cmp: Comparator<ReceiptEntity> = when (key) {
            DashSort.DATE -> compareBy<ReceiptEntity> { effectiveDay(it) }.thenBy { it.id }
            DashSort.AMOUNT -> compareBy<ReceiptEntity> { it.totalMinor }.thenBy { it.id }
        }
        return rows.sortedWith(if (ascending) cmp else cmp.reversed())
    }

    fun totals(rows: List<ReceiptEntity>): List<DashTotals> =
        rows.groupBy { it.currency }
            .map { (cur, g) -> DashTotals(cur, g.sumOf { it.totalMinor }, g.size) }
            .sortedByDescending { it.expenseMinor }

    /** Dominante Währung = die mit der größten Ausgabensumme. */
    fun dominantCurrency(rows: List<ReceiptEntity>): String? =
        rows.groupBy { it.currency }.maxByOrNull { (_, g) -> g.sumOf { it.totalMinor } }?.key

    /** Ausgaben je Kategorie in der dominanten Währung (für das Tortendiagramm). */
    fun expenseSlices(rows: List<ReceiptEntity>): Pair<String?, List<DashSlice>> {
        val cur = dominantCurrency(rows) ?: return null to emptyList()
        val by = rows.filter { it.currency == cur }.groupBy { it.category }
            .map { (c, g) -> Triple(c, g.sumOf { it.totalMinor }, g.size) }
            .sortedByDescending { it.second }
        val grand = by.sumOf { it.second }.coerceAtLeast(1L)
        return cur to by.map { DashSlice(it.first, it.second, it.third, (it.second.toDouble() / grand).toFloat()) }
    }

    /**
     * Ausgaben je Monat (dominante Währung).
     *  - Ist nur ein Jahr gewählt (ohne Monat): immer alle 12 Monate Jan–Dez dieses Jahres.
     *  - Sonst lückenlos vom ersten bis zum letzten Monat mit Belegen, ohne Obergrenze
     *    (die Ansicht scrollt dann).
     */
    fun monthly(rows: List<ReceiptEntity>, period: DashPeriod = DashPeriod.ALL): Pair<String?, List<MonthBar>> {
        val cur = dominantCurrency(rows) ?: return null to emptyList()
        val items = rows.filter { it.currency == cur }
        val byMonth = items.groupBy {
            val d = LocalDate.ofEpochDay(effectiveDay(it)); d.year * 12 + (d.monthValue - 1)
        }
        val fullYear = period.year != null && period.month == null
        val start = if (fullYear) period.year!! * 12 else byMonth.keys.min()
        val last = if (fullYear) period.year!! * 12 + 11 else byMonth.keys.max()
        val bars = (start..last).map { key ->
            val g = byMonth[key].orEmpty()
            MonthBar(
                year = key / 12,
                month = key % 12 + 1,
                totalMinor = g.sumOf { it.totalMinor },
                parts = g.groupBy { it.category }.map { (c, x) -> c to x.sumOf { it.totalMinor } }.sortedBy { it.first },
            )
        }
        return cur to bars
    }

    /** Sortierung der Hauptliste. Bei Gleichstand steht der später erfasste Beleg oben. */
    fun sortHome(rows: List<ReceiptEntity>, sort: HomeSort): List<ReceiptEntity> {
        val cmp: Comparator<ReceiptEntity> = when (sort) {
            HomeSort.DATE_DESC -> compareByDescending<ReceiptEntity> { effectiveDay(it) }.thenByDescending { it.id }
            HomeSort.DATE_ASC -> compareBy<ReceiptEntity> { effectiveDay(it) }.thenBy { it.id }
            HomeSort.AMOUNT_DESC -> compareByDescending<ReceiptEntity> { it.totalMinor }.thenByDescending { it.id }
            HomeSort.AMOUNT_ASC -> compareBy<ReceiptEntity> { it.totalMinor }.thenBy { it.id }
            HomeSort.MERCHANT -> compareBy<ReceiptEntity> { it.merchant.lowercase() }.thenByDescending { effectiveDay(it) }
        }
        return rows.sortedWith(cmp)
    }

    /**
     * Jahresvergleich: je Jahr 12 Monatssummen (dominante Währung aller [rows]).
     * [years] leer = alle Jahre mit Belegen. [today] bestimmt, durch wie viele
     * Monate der Durchschnitt des laufenden Jahres geteilt wird.
     */
    fun yearLines(rows: List<ReceiptEntity>, years: Set<Int>, today: LocalDate): Pair<String?, List<YearLine>> {
        val cur = dominantCurrency(rows) ?: return null to emptyList()
        val items = rows.filter { it.currency == cur }
        val byYear = items.groupBy { LocalDate.ofEpochDay(effectiveDay(it)).year }
        val lines = byYear.keys.sorted().filter { years.isEmpty() || it in years }.map { y ->
            val monthly = LongArray(12)
            byYear[y].orEmpty().forEach { r ->
                monthly[LocalDate.ofEpochDay(effectiveDay(r)).monthValue - 1] += r.totalMinor
            }
            val total = monthly.sum()
            var peak = 0
            for (m in 1..12) if (monthly[m - 1] > (if (peak == 0) 0L else monthly[peak - 1])) peak = m
            val months = if (y == today.year) today.monthValue else 12
            YearLine(
                year = y,
                monthly = monthly.toList(),
                totalMinor = total,
                avgMinor = total / months.coerceAtLeast(1),
                peakMonth = peak,
                peakMinor = if (peak == 0) 0L else monthly[peak - 1],
            )
        }
        return cur to lines
    }
}
