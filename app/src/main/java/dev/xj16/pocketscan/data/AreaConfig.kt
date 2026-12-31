package dev.xj16.pocketscan.data

/**
 * Ein Bereich (z. B. Privat, Dienstlich, Sonstiges) mit eigener, frei
 * editierbarer Kategorie- und Bezahlart-Liste. [firma] ist der Firmenname, der
 * später im Export in der Spalte "Firma" steht (nur für geschäftliche Bereiche
 * sinnvoll, sonst leer).
 */
data class AreaConfig(
    val name: String,
    val categories: List<String>,
    val payments: List<String>,
    val firma: String = "",
)

/** Reine Listen-Operationen (ohne Android) – testbar auf der JVM. */
object AreaOps {

    /** Entfernt Zeichen, die das Speicherformat oder Dateipfade stören würden. */
    fun clean(raw: String): String =
        raw.replace(Regex("[\\t\\r\\n|/\\\\:*?\"<>]"), " ").trim().replace(Regex(" {2,}"), " ")

    fun addArea(list: List<AreaConfig>, rawName: String): List<AreaConfig> {
        val name = clean(rawName)
        if (name.isEmpty() || list.any { it.name.equals(name, ignoreCase = true) }) return list
        return list + AreaConfig(
            name = name,
            categories = listOf(AreaDefaults.OTHER),
            payments = AreaDefaults.PAYMENTS,
        )
    }

    /** Der letzte Bereich kann nicht entfernt werden. */
    fun removeArea(list: List<AreaConfig>, name: String): List<AreaConfig> =
        if (list.size <= 1) list else list.filterNot { it.name == name }

    fun setFirma(list: List<AreaConfig>, name: String, rawFirma: String): List<AreaConfig> =
        list.map { if (it.name == name) it.copy(firma = rawFirma.replace(Regex("[\\t\\r\\n|]"), " ")) else it }

    fun addCategory(list: List<AreaConfig>, area: String, raw: String): List<AreaConfig> =
        edit(list, area) { c ->
            val v = clean(raw)
            if (v.isEmpty() || c.categories.any { it.equals(v, true) }) c else c.copy(categories = c.categories + v)
        }

    fun removeCategory(list: List<AreaConfig>, area: String, cat: String): List<AreaConfig> =
        edit(list, area) { c -> c.copy(categories = c.categories.filterNot { it == cat }) }

    fun addPayment(list: List<AreaConfig>, area: String, raw: String): List<AreaConfig> =
        edit(list, area) { c ->
            val v = clean(raw)
            if (v.isEmpty() || c.payments.any { it.equals(v, true) }) c else c.copy(payments = c.payments + v)
        }

    fun removePayment(list: List<AreaConfig>, area: String, pay: String): List<AreaConfig> =
        edit(list, area) { c -> c.copy(payments = c.payments.filterNot { it == pay }) }

    private fun edit(list: List<AreaConfig>, area: String, f: (AreaConfig) -> AreaConfig) =
        list.map { if (it.name == area) f(it) else it }
}

/** Speicherformat: ein Bereich pro Zeile, Felder per Tab, Listen per '|'. */
object AreaCodec {
    fun encode(list: List<AreaConfig>): String = list.joinToString("\n") { a ->
        listOf(a.name, a.firma, a.categories.joinToString("|"), a.payments.joinToString("|"))
            .joinToString("\t")
    }

    fun decode(text: String): List<AreaConfig> =
        text.lines().mapNotNull { line ->
            val p = line.split("\t")
            if (p.size < 4 || p[0].isBlank()) null
            else AreaConfig(
                name = p[0],
                firma = p[1],
                categories = p[2].split("|").filter { it.isNotBlank() },
                payments = p[3].split("|").filter { it.isNotBlank() },
            )
        }
}

object AreaDefaults {
    const val PRIVAT = "Privat"
    const val DIENSTLICH = "Dienstlich"
    const val OTHER = "Sonstiges"

    const val AUSGABE = "Ausgabe"
    const val EINNAHME = "Einnahme"
    const val VARIABEL = "Variabel"
    const val FIX = "Fix"

    val PAYMENTS = listOf(
        "Kreditkarte Privat", "Kreditkarte Business", "Girokarte",
        "Lastschrift", "Überweisung", "Bar", "PayPal",
    )

    private val PAYMENTS_BUSINESS = listOf(
        "Kreditkarte Business", "Kreditkarte Privat", "Girokarte",
        "Lastschrift", "Überweisung", "Bar", "PayPal",
    )

    /** Dienstlich ist der geschäftliche Bereich (Beschriftung "Firma" statt "Name"). */
    fun isBusiness(areaName: String): Boolean = areaName == DIENSTLICH

    /** Vereinheitlicht die Schreibweise älterer Bezahlarten ("Kreditkarte privat" → "Kreditkarte Privat"). */
    fun canonicalPayment(p: String): String =
        if (p.equals("Kreditkarte privat", ignoreCase = true)) "Kreditkarte Privat" else p

    /**
     * Voreingestellte Bezahlart eines Bereichs: Kreditkarte (Dienstlich →
     * Business, sonst Privat), sonst die erste Kreditkarte, sonst die erste Art.
     */
    fun defaultPayment(area: AreaConfig): String {
        val wanted = if (isBusiness(area.name)) "Kreditkarte Business" else "Kreditkarte Privat"
        return area.payments.firstOrNull { it.equals(wanted, ignoreCase = true) }
            ?: area.payments.firstOrNull { it.startsWith("Kreditkarte", ignoreCase = true) }
            ?: area.payments.firstOrNull()
            ?: ""
    }

    /** Kategorien, bei denen der Bewirtungsbeleg angeboten wird. */
    val DINING_CATEGORIES = setOf("Bewirtung", "Gastronomie")

    private val PRIVAT_CATEGORIES = listOf(
        "Lebensmittel", "Gastronomie", "Vergnügen", "Anschaffung", "Haushalt",
        "Gesundheit", "Fitness & Sport", "Geschenk", "Urlaub", "Transport",
        "Miete", "Energie", "Internet & Telefon", "Rundfunkbeitrag",
        "Krankenversicherung", "Lebensversicherung", "Haftpflicht & Rechtsschutz",
        "Reiseversicherung", "Versicherung", "Bank & Gebühren", "Steuerberater",
        "Sonstiges",
    )

    private val DIENSTLICH_CATEGORIES = listOf(
        "Bewirtung", "Reisekosten Hotel", "Reisekosten Transport",
        "Reisekosten Sonstiges", "Spesen", "Büro & Material", "Software & Abos",
        "Telefon & Internet", "Fortbildung", "Marketing", "Anschaffung",
        "Steuerberater", "Rechts- & Beratungskosten", "Versicherung",
        "Bankgebühr", "Administration", "Sonstiges",
    )

    fun defaults(): List<AreaConfig> = listOf(
        AreaConfig(
            DIENSTLICH, DIENSTLICH_CATEGORIES,
            PAYMENTS_BUSINESS,
        ),
        AreaConfig(PRIVAT, PRIVAT_CATEGORIES, PAYMENTS),
    )

    /**
     * Einmalige Bereinigung älterer Konfigurationen: der frühere Standard-
     * Bereich "Sonstiges" entfällt, "Dienstlich" steht ganz oben.
     */
    fun normalize(list: List<AreaConfig>): List<AreaConfig> {
        val kept = (if (list.size > 1) list.filterNot { it.name == "Sonstiges" } else list)
            .map { a -> a.copy(payments = a.payments.map(::canonicalPayment).distinct()) }
        return kept.filter { it.name == DIENSTLICH } + kept.filter { it.name != DIENSTLICH }
    }

    /** Kandidaten pro Klassifikator-Label, in Reihenfolge der Präferenz. */
    private val CANDIDATES = mapOf(
        "Groceries" to listOf("Lebensmittel"),
        "Dining" to listOf("Bewirtung", "Gastronomie", "Vergnügen"),
        "Transport" to listOf("Reisekosten Transport", "Transport"),
        "Hotel" to listOf("Reisekosten Hotel", "Urlaub", "Hotel"),
        "Outlay" to listOf("Spesen", "Reisekosten Sonstiges", "Auslagen"),
        "Shopping" to listOf("Anschaffung", "Büro & Material", "Einkäufe"),
        "Utilities" to listOf("Energie", "Telefon & Internet", "Internet & Telefon", "Nebenkosten"),
        "Health" to listOf("Gesundheit"),
        "Other" to listOf("Sonstiges"),
    )

    /**
     * Schlägt für das Klassifikator-Ergebnis [spendLabel] (z. B. "Dining")
     * die passende Kategorie des Bereichs [area] vor. Fällt auf "Sonstiges"
     * bzw. die erste Kategorie zurück, wenn nichts passt.
     */
    fun suggest(area: AreaConfig, spendLabel: String): String {
        val cats = area.categories
        CANDIDATES[spendLabel]?.forEach { c ->
            cats.firstOrNull { it.equals(c, ignoreCase = true) }?.let { return it }
        }
        return cats.firstOrNull { it.equals(OTHER, true) } ?: cats.firstOrNull() ?: OTHER
    }

    /** Übersetzt alte englische Kategorie-Labels (DB-Migration/Altdaten). */
    fun legacyToGerman(label: String): String = when (label) {
        "Groceries" -> "Lebensmittel"
        "Dining" -> "Gastronomie"
        "Transport" -> "Transport"
        "Hotel" -> "Urlaub"
        "Outlay" -> "Spesen"
        "Shopping" -> "Anschaffung"
        "Utilities" -> "Energie"
        "Health" -> "Gesundheit"
        "Other" -> "Sonstiges"
        else -> label
    }
}
