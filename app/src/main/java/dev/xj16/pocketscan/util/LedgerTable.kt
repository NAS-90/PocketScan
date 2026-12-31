package dev.xj16.pocketscan.util

import dev.xj16.pocketscan.data.AreaConfig
import dev.xj16.pocketscan.data.AreaDefaults
import dev.xj16.pocketscan.data.DashboardLogic
import dev.xj16.pocketscan.data.ReceiptEntity
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.IsoFields
import java.util.Locale

/** Eine Tabellenzeile des Exports (Spalten A–M wie in deiner Excel-Vorlage, N–P für den Wiederimport). */
data class LedgerRow(
    val date: LocalDate,
    val amountMinor: Long,
    val info: String,
    val art: String,
    val category: String,
    val payment: String,
    val plus: String,
    val firma: String,
    val area: String,
    val currency: String,
    val file: String,
)

/**
 * Reine Umwandlung Belege ⇄ Tabelle (ohne Android).
 *
 * Spalten: A Datum · B Jahr · C Monat · D Tag · E KW · F Wochentag · G Betrag ·
 * H Information · I Art (immer Variabel) · J Kategorie · K Bezahlung ·
 * L Ausgabe/Einnahme (immer Ausgabe) · M Firma/Name · N Bereich · O Währung · P Beleg-Datei.
 */
object LedgerTable {

    val HEADERS = listOf(
        "Datum", "Jahr", "Monat", "Tag", "KW", "Wochentag", "Betrag", "Information",
        "Art", "Kategorie", "Bezahlung", "Plus", "Firma/Name", "Bereich", "Währung", "Beleg-Datei",
    )

    fun rows(receipts: List<ReceiptEntity>, areas: List<AreaConfig>): List<LedgerRow> =
        receipts.map { r ->
            val day = LocalDate.ofEpochDay(DashboardLogic.effectiveDay(r))
            val cfg = areas.firstOrNull { it.name == r.area }
            LedgerRow(
                date = day,
                amountMinor = r.totalMinor,
                info = r.merchant,
                art = AreaDefaults.VARIABEL,
                category = r.category,
                payment = AreaDefaults.canonicalPayment(r.payment),
                plus = AreaDefaults.AUSGABE,
                firma = cfg?.firma?.trim().orEmpty().ifBlank { r.area },
                area = r.area,
                currency = r.currency,
                file = ReceiptFileNamer.buildFileName(day, r.merchant, r.totalMinor, r.currency),
            )
        }.sortedWith(compareBy({ it.date }, { it.info }))

    fun weekday(d: LocalDate): String = d.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.GERMAN)

    fun longDate(d: LocalDate): String =
        "${weekday(d)}, ${d.dayOfMonth}. ${d.month.getDisplayName(TextStyle.FULL, Locale.GERMAN)} ${d.year}"

    fun kw(d: LocalDate): Int = d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)

    fun moneyDe(minor: Long): String =
        "${minor / 100},${(minor % 100).toString().padStart(2, '0')}"

    /** CSV (Semikolon, Dezimalkomma, UTF-8-BOM) – öffnet direkt in deutschem Excel. */
    fun toCsv(rows: List<LedgerRow>): String {
        val sb = StringBuilder("\uFEFF")
        sb.append(HEADERS.joinToString(";") { esc(it) }).append("\r\n")
        for (r in rows) {
            val cells = listOf(
                r.date.toString(), r.date.year.toString(), r.date.monthValue.toString(),
                r.date.dayOfMonth.toString(), kw(r.date).toString(), weekday(r.date),
                moneyDe(r.amountMinor), r.info, r.art, r.category, r.payment, r.plus,
                r.firma, r.area, r.currency, r.file,
            )
            sb.append(cells.joinToString(";") { esc(it) }).append("\r\n")
        }
        return sb.toString()
    }

    private fun esc(f: String): String =
        if (f.any { it == ';' || it == '"' || it == '\n' || it == '\r' }) "\"" + f.replace("\"", "\"\"") + "\"" else f

    /** Zerlegt CSV-Text (Trennzeichen ; oder ,) in Zellen. */
    fun parseCsv(textIn: String): List<List<String>> {
        val text = textIn.removePrefix("\uFEFF")
        val firstLine = text.lineSequence().firstOrNull().orEmpty()
        val sep = if (firstLine.count { it == ';' } >= firstLine.count { it == ',' }) ';' else ','
        val out = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        fun endCell() { row.add(cell.toString()); cell.setLength(0) }
        fun endRow() { endCell(); if (row.any { it.isNotBlank() }) out.add(row); row = mutableListOf() }
        while (i < text.length) {
            val c = text[i]
            when {
                quoted && c == '"' && i + 1 < text.length && text[i + 1] == '"' -> { cell.append('"'); i++ }
                c == '"' -> quoted = !quoted
                !quoted && c == sep -> endCell()
                !quoted && c == '\r' -> {}
                !quoted && c == '\n' -> endRow()
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) endRow()
        return out
    }

    /** Ergebnis des Einlesens: gültige Zeilen und Anzahl übersprungener Zeilen. */
    data class Parsed(val rows: List<LedgerRow>, val skipped: Int)

    /** Liest Zellen (aus CSV oder XLSX) zurück in [LedgerRow]s. Erkennt die Kopfzeile ("Datum"). */
    fun parse(cells: List<List<String>>, areas: List<AreaConfig>): Parsed {
        val headerIdx = cells.indexOfFirst { it.firstOrNull()?.trim().equals("Datum", ignoreCase = true) }
        val body = if (headerIdx >= 0) cells.drop(headerIdx + 1) else cells
        val out = mutableListOf<LedgerRow>()
        var skipped = 0
        for (c in body) {
            fun at(i: Int) = c.getOrNull(i)?.trim().orEmpty()
            val date = parseDate(at(0))
            val minor = parseMinor(at(6))
            if (date == null || minor == null) { if (c.any { it.isNotBlank() }) skipped++; continue }
            val firma = at(12)
            val areaCol = at(13)
            val area = when {
                areaCol.isNotEmpty() -> areaCol
                else -> areas.firstOrNull { it.firma.isNotBlank() && it.firma.equals(firma, true) }?.name
                    ?: areas.firstOrNull { it.name.equals(firma, true) }?.name
                    ?: areas.firstOrNull()?.name ?: AreaDefaults.DIENSTLICH
            }
            out.add(
                LedgerRow(
                    date = date, amountMinor = minor, info = at(7),
                    art = AreaDefaults.VARIABEL, category = at(9).ifBlank { AreaDefaults.OTHER },
                    payment = AreaDefaults.canonicalPayment(at(10)), plus = AreaDefaults.AUSGABE,
                    firma = firma, area = area, currency = at(14).ifBlank { "EUR" }.uppercase(),
                    file = at(15),
                ),
            )
        }
        return Parsed(out, skipped)
    }

    fun parseDate(s: String): LocalDate? {
        val t = s.trim()
        if (t.isEmpty()) return null
        Regex("^\\d{4}-\\d{2}-\\d{2}").find(t)?.let { return runCatching { LocalDate.parse(it.value) }.getOrNull() }
        Regex("^(\\d{1,2})\\.(\\d{1,2})\\.(\\d{4})$").find(t)?.let {
            val (d, m, y) = it.destructured
            return runCatching { LocalDate.of(y.toInt(), m.toInt(), d.toInt()) }.getOrNull()
        }
        // Excel-Seriennummer (Tage seit 1899-12-30)
        t.replace(',', '.').toDoubleOrNull()?.let { serial ->
            if (serial in 20000.0..80000.0) return LocalDate.ofEpochDay(serial.toLong() - 25569)
        }
        return null
    }

    /** "12,30", "1.234,56", "12.30" oder "12.3" → Cent; negative Werte werden positiv gelesen. */
    fun parseMinor(s: String): Long? {
        var t = s.trim().replace("€", "").replace("EUR", "").replace(" ", "").replace("\u00A0", "")
        if (t.isEmpty()) return null
        t = if (t.contains(',')) t.replace(".", "").replace(',', '.') else t
        val v = t.toBigDecimalOrNull() ?: return null
        return v.abs().setScale(2, RoundingMode.HALF_UP).movePointRight(2).toLong()
    }

    /** Dublettenschlüssel: gleiche Zeile nicht doppelt importieren. */
    fun key(date: LocalDate, minor: Long, info: String, area: String): String =
        "${date.toEpochDay()}|$minor|${info.trim().lowercase()}|${area.lowercase()}"
}
