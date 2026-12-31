package dev.xj16.pocketscan.data

import dev.xj16.pocketscan.util.ReceiptFileNamer
import java.time.LocalDate

/** Ein aus Dateiname und Ordner gelesener Beleg-PDF-Eintrag (reine Logik, ohne Android). */
data class PdfEntry(
    val date: LocalDate,
    val merchant: String,
    val totalMinor: Long,
    val currency: String,
    /** Bereich aus dem Ordner; null bei der alten Ordnerstruktur ohne Bereich. */
    val area: String?,
    val category: String?,
    val fileName: String,
)

/**
 * Liest Dateien wie `20260925_Gasthaus-Adler_87,40EUR.pdf` in
 * `Documents/Belege/<Bereich>/<Jahr>/<Kategorie>/` zurück in Beleg-Daten.
 * Damit lassen sich bereits abgelegte PDFs in die App übernehmen.
 */
object PdfIndex {

    private val NAME = Regex("""^(\d{8})_(.+)_(\d+),(\d{2})([A-Za-z]{3})(?: \(\d+\))?\.pdf$""", RegexOption.IGNORE_CASE)
    private val YEAR = Regex("""^\d{4}$""")

    /** Entfernt das " (1)"-Suffix, das Android bei doppelten Namen anhängt. */
    fun baseName(fileName: String): String =
        fileName.replace(Regex(""" \(\d+\)(?=\.pdf$)""", RegexOption.IGNORE_CASE), "")

    /** Dateiname, unter dem die App den PDF-Beleg ablegt bzw. abgelegt hätte. */
    fun expectedName(r: ReceiptEntity): String {
        val date = r.purchaseEpochDay?.let { LocalDate.ofEpochDay(it) }
            ?: LocalDate.ofEpochDay(r.createdAt / 86_400_000L)
        return ReceiptFileNamer.buildFileName(date, r.merchant, r.totalMinor, r.currency)
    }

    /**
     * [relativePath] z. B. `Documents/Belege/Dienstlich/2026/Bewirtung/`. Alles
     * nach dem (letzten) Ordner "Belege" zählt: `<Bereich>/<Jahr>/<Kategorie>`
     * oder (alte Struktur) `<Jahr>/<Kategorie>`.
     */
    fun parse(fileName: String, relativePath: String): PdfEntry? {
        val m = NAME.matchEntire(fileName.trim()) ?: return null
        val raw = m.groupValues[1]
        val date = runCatching {
            LocalDate.of(raw.substring(0, 4).toInt(), raw.substring(4, 6).toInt(), raw.substring(6, 8).toInt())
        }.getOrNull() ?: return null
        val total = m.groupValues[3].toLongOrNull()?.let { it * 100 + m.groupValues[4].toLong() } ?: return null

        val segs = relativePath.split('/', '\\').filter { it.isNotBlank() }
        val at = segs.indexOfLast { it.equals("Belege", ignoreCase = true) }
        val rest = if (at >= 0) segs.drop(at + 1) else segs
        val area: String?
        val category: String?
        if (rest.isNotEmpty() && YEAR.matches(rest[0])) {
            area = null
            category = rest.getOrNull(1)
        } else {
            area = rest.getOrNull(0)
            category = rest.getOrNull(2)
        }
        return PdfEntry(
            date = date,
            merchant = m.groupValues[2].replace('-', ' ').trim().ifBlank { "Import" },
            totalMinor = total,
            currency = m.groupValues[5].uppercase(),
            area = area?.takeIf { it.isNotBlank() },
            category = category?.takeIf { it.isNotBlank() },
            fileName = baseName(fileName),
        )
    }

    /** Ergebnis des Abgleichs gefundener PDFs mit dem Bestand. */
    data class Match(
        /** PDFs ohne passenden Beleg – werden neu angelegt. */
        val missing: List<Pair<PdfEntry, String>>,
        /** Belege ohne Scan-Bild, zu denen ein PDF existiert – bekommen das Bild nachgereicht. */
        val relink: List<Pair<ReceiptEntity, String>>,
    )

    /**
     * Gleicht gefundene PDFs ([found]: Dateiname zu beliebiger Kennung, z. B. Uri)
     * mit den vorhandenen Belegen ab. [ignored] = kleingeschriebene Dateinamen,
     * die nicht (wieder) übernommen werden sollen (gelöscht oder ersetzt).
     */
    fun match(
        existing: List<ReceiptEntity>,
        found: List<Triple<String, String, String>>, // Dateiname, relativer Pfad, Kennung
        ignored: Set<String>,
    ): Match {
        val byName = existing.groupBy { expectedName(it).lowercase() }
        val seen = HashSet<String>()
        val linked = HashSet<Long>()
        val missing = ArrayList<Pair<PdfEntry, String>>()
        val relink = ArrayList<Pair<ReceiptEntity, String>>()
        for ((name, path, id) in found) {
            val key = baseName(name).lowercase()
            if (key in ignored || !seen.add(key)) continue
            val have = byName[key]
            if (have != null) {
                have.firstOrNull { it.imagePath == null && it.id !in linked }?.let { linked.add(it.id); relink.add(it to id) }
                continue
            }
            val entry = parse(name, path) ?: continue
            // Händlername weicht ab (z. B. nachträglich geändert): gleicher Tag, Betrag und Währung
            // und genau ein offener Beleg -> trotzdem zuordnen.
            val day = entry.date.toEpochDay()
            val candidates = existing.filter {
                it.imagePath == null && it.id !in linked &&
                    DashboardLogic.effectiveDay(it) == day && it.totalMinor == entry.totalMinor &&
                    it.currency.equals(entry.currency, ignoreCase = true)
            }
            if (candidates.size == 1) {
                linked.add(candidates[0].id)
                relink.add(candidates[0] to id)
                continue
            }
            missing.add(entry to id)
        }
        return Match(missing, relink)
    }
}
