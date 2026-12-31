package dev.xj16.pocketscan.ocr

import java.time.LocalDate
import kotlin.math.roundToLong

/**
 * Structured fields extracted from raw receipt OCR text.
 *
 * [totalMinor] is in minor currency units (cents). Any field may be null/blank
 * when the heuristics can't find it — the UI lets the user correct it before
 * saving, so the parser aims for high-precision guesses over reckless ones.
 */
data class ParsedReceipt(
    val merchant: String?,
    val date: LocalDate?,
    val totalMinor: Long?,
    val currency: String?,
    /** Tip/gratuity in minor units, if a line on the receipt states one explicitly. */
    val tipMinor: Long? = null,
    /** City of the merchant: the word that follows a German 5-digit postal code. */
    val city: String? = null,
)

/**
 * Heuristic, offline receipt parser. No ML, no network — just robust regexes
 * and line-ranking that work across the messy real-world layouts OCR produces.
 *
 * Keyword matching is *fuzzy* (see [Lexicon]): OCR output like "Nwst",
 * "Rechnungsbet rag" or "Summe" with a stray character still counts. It
 * understands both `1,234.56` (US/UK) and `1.234,56` (EU/TR) conventions and
 * is tuned for German receipts (Summe, Gesamt, MwSt, Trinkgeld, PLZ + Ort).
 */
object ReceiptParser {

    // --- keyword lists -------------------------------------------------------

    /** Lines with one of these are strong "grand total" signals. */
    private val STRONG_TOTAL = Lexicon(
        listOf(
            "grand total", "total due", "amount due", "balance due", "total",
            "toplam", "genel toplam", "tutar",
            "summe", "gesamt", "gesamtbetrag", "gesamtsumme", "rechnungsbetrag",
            "rechnungssumme", "zahlungsbetrag", "zahlbetrag", "endbetrag",
            "zu zahlen", "bruttobetrag", "brutto", "gesamtpreis",
            // it / fr / es / pt
            "totale", "importo totale", "totale complessivo", "totale da pagare", "da pagare", "importo dovuto",
            "montant total", "total ttc", "a payer", "net a payer", "total a payer", "montant du", "total general",
            "total a pagar", "importe total", "a pagar", "total factura", "valor total", "montante total",
            // nl / da / sv / no / fi
            "totaal", "totaalbedrag", "te betalen", "eindtotaal", "i alt", "at betale", "beløb i alt",
            "summa", "att betala", "totalt", "totalsumma", "å betale", "totalbeløp",
            "yhteensä", "maksettava", "loppusumma", "kokonaissumma",
            // lb / pl / lv / lt / hu / ro
            "zesummen", "razem", "suma", "do zapłaty", "łącznie", "kopsumma", "apmaksai", "kopā",
            "viso", "iš viso", "bendra suma", "mokėtina suma", "összesen", "fizetendő", "végösszeg",
            "total de plata", "de plata", "total plata",
        ),
    )

    /** Weaker hints, only used when no strong total line exists. */
    private val WEAK_TOTAL = Lexicon(listOf("betrag", "bezahlt", "zahlung"))

    /** Lines we must NOT treat as the grand total (partial sums, change, tips, ...). */
    private val NEGATIVE = Lexicon(
        listOf(
            "subtotal", "sub total", "sous-total", "ara toplam", "zwischensumme",
            "zwischensum", "netto", "nettobetrag",
            "change", "cash", "rueckgeld", "wechselgeld", "gegeben", "bar",
            "tip", "trinkgeld", "gratuity", "discount", "rabatt", "indirim",
            "subtotale", "resto!", "contanti", "sconto", "mancia",
            "sous total", "rendu", "especes", "monnaie", "remise", "reduction", "pourboire",
            "cambio", "efectivo", "descuento", "propina", "troco", "dinheiro", "desconto", "gorjeta",
            "subtotaal", "wisselgeld", "contant", "korting", "fooi",
            "byttepenge", "kontant", "rabat", "drikkepenge", "delsumma", "vaxel", "rabatt", "dricks",
            "delsum", "veksel", "valisumma", "vaihtoraha", "kateinen", "alennus", "tippi",
            "reszta", "gotowka", "napiwek", "atlaide", "atlikums", "dzeramnauda",
            "grazinta", "grynais", "nuolaida", "arbatpinigiai", "visszajaro", "keszpenz", "kedvezmeny", "borravalo",
            "numerar", "reducere", "bacsis",
        ),
    )

    /** Tax lines ("MwSt 19% 13,95") are no total — unless it says "inkl. MwSt". */
    private val NEGATIVE_TAX = Lexicon(
        listOf(
            "mwst~", "mehrwertsteuer", "steuer", "ust", "tax", "vat", "tva", "kdv",
            "iva", "imposta", "impuesto", "btw", "belasting", "moms", "mva", "alv",
            "pvn", "ptu", "podatek", "afa",
        ),
    )
    private val INCLUSIVE = Lexicon(listOf(
        "inkl", "inklusive", "incl", "einschliesslich", "inclusive",
        "inclus", "compris", "ttc", "incluido", "incluso", "inclusief", "inkluderet",
        "sisältää", "zawiera", "inclusiv", "tartalmaz", "iskaitant",
    ))

    /** Lines containing one of these words are a tip/gratuity amount. */
    private val TIP = Lexicon(
        listOf(
            "trinkgeld", "tip", "tipp!", "gratuity", "pourboire", "service charge",
            "servicegeld", "serviceentgelt",
            "mancia", "propina", "gorjeta", "fooi", "drikkepenge", "dricks", "tips",
            "tippi", "napiwek", "dzeramnauda", "arbatpinigiai", "borravalo", "bacsis",
        ),
    )

    /** Lines that label a date (as opposed to e.g. a due date). */
    private val DATE_LABEL = Lexicon(
        listOf(
            "datum", "date", "tarih", "rechnungsdatum", "belegdatum", "leistungsdatum",
            "data", "fecha", "dato", "päivämäärä", "datums", "kelt",
        ),
    )
    private val DUE_LABEL = Lexicon(
        listOf(
            "faellig", "faelligkeit", "zahlbar", "zahlungsziel", "gueltig", "ablauf",
            "scadenza", "echeance", "vencimiento", "vencimento", "vervaldatum",
            "forfaldsdato", "forfallsdato", "forfallodatum", "eräpäivä", "termin platnosci",
            "apmaksas termins", "terminas", "fizetesi hatarido", "scadenta",
        ),
    )

    /** Lines that are labels/contact info rather than a merchant name. */
    private val NON_MERCHANT = Lexicon(
        listOf(
            "rechnung", "rechnungsnummer", "beleg", "belegnummer", "kassenbon",
            "kassenzettel", "quittung", "bewirtungsbeleg", "tisch!", "kasse!",
            "bediener", "bediente", "bedient", "kassierer", "kellner",
            "datum", "uhrzeit", "telefon", "tel", "fax", "www", "http", "email",
            "steuernummer", "ustid", "mwst~", "summe", "gesamt", "total", "receipt",
            "invoice", "danke", "willkommen", "vielen dank", "gast!", "gaeste!",
            "scontrino", "ricevuta", "fattura", "grazie", "arrivederci", "cassa", "cassiere", "tavolo",
            "ticket", "facture", "recu", "merci", "caisse", "caissier", "bienvenue", "addition",
            "factura", "recibo", "gracias", "mesa", "camarero", "bienvenido",
            "fatura", "obrigado", "caixa", "talao",
            "kassabon", "factuur", "bedankt", "kassa", "tafel",
            "kvittering", "faktura", "takk", "kasse", "kvitto", "tack",
            "kuitti", "lasku", "kiitos", "tarjoilija", "quittung", "dankeschoen",
            "paragon", "dziekujemy", "kasjer", "ceks", "paldies", "kase", "kvitas", "saskaita",
            "nyugta", "szamla", "koszonjuk", "penztar", "asztal", "felszolgalo",
            "chitanta", "multumim", "bon fiscal",
        ),
    )

    /** Words that make a line more likely to be the name of a business. */
    private val BUSINESS = Lexicon(
        listOf(
            "restaurant", "ristorante", "pizzeria", "trattoria", "osteria",
            "gasthaus", "gasthof", "gaststaette", "wirtshaus", "brauerei",
            "brauhaus", "biergarten", "cafe!", "kaffee", "bistro", "imbiss",
            "kebab", "sushi", "grill", "hotel", "pension", "baeckerei",
            "konditorei", "metzgerei", "apotheke", "tankstelle", "supermarkt",
            "markt!", "market", "bar", "pub", "stube!", "weinstube", "taverne",
            "restaurante", "brasserie", "boulangerie", "patisserie", "pharmacie", "farmacia",
            "supermercado", "supermarche", "cafeteria", "apotheek", "bakkerij", "slagerij",
            "pasticceria", "gelateria", "panificio", "macelleria", "bodega", "taverna",
            "restauracja", "restoranas", "etterem", "ravintola", "kahvila", "bageri", "apotek",
            "tankstation", "station service", "gasolinera", "benzinestation", "bensinstasjon", "huoltoasema",
            "stacja paliw", "degviela", "degalines",
        ),
    )

    /** Words that make a receipt very likely German (=> EUR). */
    private val GERMAN_MARKERS = Lexicon(
        listOf(
            "mwst~", "mehrwertsteuer", "steuernummer", "ustid", "rechnungsnummer",
            "bewirtung", "kassenbon", "bediente", "trinkgeld", "gesamtbetrag",
            "tisch!", "zwischensumme", "rechnungsbetrag", "vielen dank",
        ),
    )

    /** Words typical for receipts of euro countries (IT, FR, ES, PT, NL, BE, LU, FI, LV, LT). */
    private val EURO_MARKERS = Lexicon(
        listOf(
            "scontrino", "ricevuta", "fattura", "partita iva", "totale complessivo",
            "ticket de caisse", "tva", "facture", "ttc", "montant total",
            "factura", "iva", "nif", "recibo", "obrigado", "contribuinte", "fatura",
            "btw", "kassabon", "bedankt", "factuur", "totaalbedrag",
            "alv", "kuitti", "kiitos", "yhteensä", "y-tunnus",
            "pvn", "ceks", "paldies", "kvitas", "aciu",
        ),
    )
    /** Hints for the non-euro Nordic countries (used only together with "kr"). */
    private val DK_HINT = Lexicon(listOf("i alt", "kvittering", "heraf moms"))
    private val SE_HINT = Lexicon(listOf("att betala", "kvitto!", "varav moms"))
    private val NO_HINT = Lexicon(listOf("mva", "å betale"))

    /** Keywords used to judge how well a text was recognized. */
    private val QUALITY_WORDS = Lexicon(
        listOf(
            "summe", "gesamt", "total", "mwst~", "brutto", "netto", "rechnung",
            "datum", "date", "euro", "tisch!", "bedient", "steuer", "betrag",
            "danke", "trinkgeld", "preis", "artikel", "kasse!", "tax", "toplam",
            "kdv", "subtotal", "cash", "change", "vat", "tva", "zahlung",
            "totale", "totaal", "totalt", "i alt", "yhteensa", "razem", "osszesen", "suma", "summa",
            "iva", "tva", "btw", "moms", "mva", "alv", "factura", "fattura", "scontrino", "kvittering",
            "kvitto", "kuitti", "paragon", "nyugta", "fecha", "dato", "gracias", "grazie", "merci",
            "tack", "takk", "kiitos", "dziekujemy", "iš viso", "kopa", "viso",
        ),
    )

    // --- regexes -------------------------------------------------------------

    /**
     * A monetary amount: optional thousands separators + a 2-digit fraction.
     * The look-arounds keep it from matching pieces of dates ("14.03.2026")
     * or longer digit runs.
     */
    private val AMOUNT = Regex(
        """(?<![\d.,])(\d{1,3}(?:[.,]\d{3})*[.,]\d{2}|\d+[.,]\d{2})(?![\d]|[.,]\d)""",
    )

    private val SPACE_BEFORE_SEP = Regex("""(\d)\s+([.,]\d{2})(?!\d)""")
    private val SPACE_AFTER_SEP = Regex("""(\d[.,])\s+(\d{2})(?!\d)""")

    private val AMOUNT_ONLY_LINE = Regex(
        """^\W{0,3}(?:EUR|€|\$|£)?\s*\d[\d.,\s]*[.,]\d{2}\s*(?:EUR|€|\$|£|TL)?\W{0,3}$""",
        RegexOption.IGNORE_CASE,
    )

    private val ISO_DATE = Regex("""(?<!\d)(\d{4})[-/.](\d{1,2})[-/.](\d{1,2})(?!\d)""")
    private val DMY_OR_MDY = Regex(
        """(?<![\d.,/-])(\d{1,2})\s?[-/.]\s?(\d{1,2})\s?[-/.]\s?(\d{4}|\d{2})(?!\d)""",
    )
    private val NAMED_MONTH_DATE = Regex(
        """\b(\d{1,2})\.?\s*(\p{L}{3,12})\.?,?\s*(\d{4}|\d{2})\b""",
    )
    private val LOOKALIKE_DATE = Regex(
        """(?<![A-Za-z])[\dOoIl|]{1,4}\s?[./-]\s?[\dOoIl|]{1,2}\s?[./-]\s?[\dOoIl|]{2,4}(?![A-Za-z])""",
    )
    private val TIME = Regex("""\b\d{1,2}:\d{2}\b""")
    private val PLZ_ONLY = Regex("""(?<!\d)\d{5}(?!\d)""")

    private val DOLLAR = Regex("""\$""")
    private val EUR_WORD = Regex("""\bEUR(?:O)?\b""", RegexOption.IGNORE_CASE)
    private val PLN = Regex("""\bPLN\b|\d\s*(?:zł|zl)(?![\p{L}])|(?<![\p{L}])zł\s*\d""", RegexOption.IGNORE_CASE)
    private val HUF = Regex("""\bHUF\b|\d\s*Ft(?![\p{L}])|(?<![\p{L}])Ft\s*\d""")
    private val RON = Regex("""\bRON\b|\d\s*lei(?![\p{L}])""", RegexOption.IGNORE_CASE)
    private val CHF = Regex("""\bCHF\b""")
    private val CZK = Regex("""\bCZK\b|\d\s*Kč""")
    private val KR = Regex("""\d\s*kr\b\.?|\bkr\.?\s*\d""", RegexOption.IGNORE_CASE)
    private val TL_AMOUNT = Regex("""\d\s*TL\b|\bTL\s*\d""", RegexOption.IGNORE_CASE)
    private val PLZ_CITY_HINT = Regex("""(?<!\d)\d{5}\s+[A-ZÄÖÜ][a-zäöüß]{2,}""")

    private val ADDRESS_STREET = Regex(
        """(?i)\b[\wäöüß-]*(?:str\.?|strasse|straße|platz|weg|allee|gasse|ring|damm|ufer|chaussee)\s*\d+""",
    )
    private val ADDRESS_NUMBER_FIRST = Regex("""^\d+\s+\p{L}""")
    private val CONTACT = Regex("""(?i)(@|www\.|https?://|\.(?:de|com|net|eu)\b)""")
    private val LEGAL_FORM = Regex(
        """(?i)\b(?:gmbh|ug|kg|ohg|ag|gbr|e\.\s?k\.?|inh\.|inhaber|ltd|inc|llc)(?![\p{L}])""",
    )

    // --- entry points --------------------------------------------------------

    /**
     * Parses recognized receipt text. [rowHeights] (optional, one value per
     * non-empty line) are the printed text heights from the OCR engine: the
     * merchant name is usually the biggest text near the top.
     */
    fun parse(raw: String, rowHeights: List<Float>? = null): ParsedReceipt {
        val lines = splitLines(raw)
        val heights = rowHeights?.takeIf { it.size == lines.size }
        val tip = guessTipMinor(lines)
        return ParsedReceipt(
            merchant = guessMerchant(lines, heights),
            date = guessDate(lines),
            totalMinor = guessTotalMinor(lines, tip),
            currency = guessCurrency(raw),
            tipMinor = tip,
            city = guessCity(lines),
        )
    }

    internal fun splitLines(raw: String): List<String> =
        raw.split('\n').map { it.trim() }.filter { it.isNotEmpty() }

    /**
     * How well a recognized text looks like a receipt (recognized keywords,
     * amounts, a date). Used to pick the best of several OCR attempts and to
     * detect an upside-down or sideways photo.
     */
    internal fun qualityScore(raw: String): Int {
        val lines = splitLines(raw)
        if (lines.isEmpty()) return 0
        var score = QUALITY_WORDS.distinctHits(lines) * 2
        score += minOf(lines.sumOf { amountsOnLine(it).size }, 6)
        if (guessDate(lines) != null) score += 3
        if (strongTotalCandidates(lines).isNotEmpty()) score += 4
        return score
    }

    // --- merchant ------------------------------------------------------------

    /**
     * The merchant name is almost always in the first few lines. Every line
     * gets a score: earlier is better, bigger print is better, business words
     * ("Restaurant", "Gasthaus", "GmbH") are better, and addresses, phone
     * numbers, receipt labels and amounts are skipped.
     */
    internal fun guessMerchant(lines: List<String>, heights: List<Float>? = null): String? {
        val limit = minOf(lines.size, 12)
        if (limit == 0) return null
        val hMax = heights?.take(limit)?.maxOrNull()?.takeIf { it > 0f }

        var best: String? = null
        var bestScore = Double.NEGATIVE_INFINITY
        for (i in 0 until limit) {
            val line = lines[i]
            val cleaned = cleanMerchant(line)
            val letters = cleaned.count { it.isLetter() }
            val digits = cleaned.count { it.isDigit() }
            if (letters < 3) continue
            if (digits > letters) continue
            if (AMOUNT.containsMatchIn(line)) continue
            if (digits >= 7) continue
            if (NON_MERCHANT.matches(line)) continue
            if (ADDRESS_STREET.containsMatchIn(line)) continue
            if (ADDRESS_NUMBER_FIRST.containsMatchIn(line)) continue
            if (CONTACT.containsMatchIn(line)) continue
            if (PLZ_ONLY.containsMatchIn(line)) continue

            var score = 10.0 - i * 0.8
            if (BUSINESS.matches(line)) score += 4.0
            if (LEGAL_FORM.containsMatchIn(line)) score += 2.0
            if (heights != null && hMax != null && i < heights.size) score += 6.0 * (heights[i] / hMax)
            if (cleaned.split(' ').size > 6) score -= 2.0
            if (score > bestScore) {
                bestScore = score
                best = cleaned
            }
        }
        return best ?: lines.firstOrNull()
    }

    private fun cleanMerchant(line: String): String =
        line.trim().trim('*', '-', '=', '_', '#', ' ').replace(Regex("""\s{2,}"""), " ")

    // --- date ----------------------------------------------------------------

    internal fun guessDate(lines: List<String>): LocalDate? {
        val today = LocalDate.now()
        var best: LocalDate? = null
        var bestScore = Double.NEGATIVE_INFINITY
        for ((idx, rawLine) in lines.withIndex()) {
            val line = fixDateDigits(rawLine)
            val found = findDates(line)
            if (found.isEmpty()) continue
            var bonus = 0.0
            if (DATE_LABEL.matches(line)) bonus += 5.0
            if (TIME.containsMatchIn(line)) bonus += 2.0
            if (DUE_LABEL.matches(line)) bonus -= 6.0
            for (d in found) {
                if (d.year < 2000 || d.year > today.year + 1) continue
                var score = bonus - idx * 0.01
                if (d.isAfter(today.plusDays(1))) score -= 2.0
                if (score > bestScore) {
                    bestScore = score
                    best = d
                }
            }
        }
        return best
    }

    /** "14.O3.2O26" -> "14.03.2026" (letters that look like digits, inside a date-shaped token). */
    private fun fixDateDigits(line: String): String =
        LOOKALIKE_DATE.replace(line) { m ->
            val t = m.value
            if (t.length > 14 || t.count { it.isDigit() } < 4) t
            else t.map { c ->
                when (c) {
                    'O', 'o' -> '0'
                    'I', 'l', '|' -> '1'
                    else -> c
                }
            }.joinToString("")
        }

    private fun findDates(line: String): List<LocalDate> {
        val out = ArrayList<LocalDate>(2)
        for (m in ISO_DATE.findAll(line)) {
            val (y, mo, d) = m.destructured
            buildDate(y.toInt(), mo.toInt(), d.toInt())?.let { out.add(it) }
        }
        for (m in DMY_OR_MDY.findAll(line)) {
            val (a, b, yRaw) = m.destructured
            val year = normalizeYear(yRaw.toInt())
            val x = a.toInt()
            val y = b.toInt()
            // Prefer DMY (a=day, b=month); fall back to MDY when a day can't be a month.
            val date = if (y <= 12) {
                buildDate(year, y, x) ?: buildDate(year, x, y)
            } else {
                buildDate(year, x, y) ?: buildDate(year, y, x)
            }
            date?.let { out.add(it) }
        }
        for (m in NAMED_MONTH_DATE.findAll(line)) {
            val (d, mon, yRaw) = m.destructured
            val month = monthOf(mon) ?: continue
            buildDate(normalizeYear(yRaw.toInt()), month, d.toInt())?.let { out.add(it) }
        }
        return out
    }

    /** Month-name prefixes (transliterated, lower case) in the supported languages; longest prefix wins. */
    private val MONTH_PREFIXES: List<Pair<String, Int>> = listOf(
        // de / en
        "jan" to 1, "feb" to 2, "mae" to 3, "mar" to 3, "mrz" to 3, "apr" to 4, "mai" to 5, "may" to 5,
        "jun" to 6, "jul" to 7, "aug" to 8, "sep" to 9, "okt" to 10, "oct" to 10, "nov" to 11, "dez" to 12, "dec" to 12,
        // it / fr / es / pt / nl
        "gen" to 1, "mag" to 5, "giu" to 6, "lug" to 7, "ago" to 8, "set" to 9, "ott" to 10, "dic" to 12,
        "janv" to 1, "fev" to 2, "mars" to 3, "avr" to 4, "juin" to 6, "juil" to 7, "aout" to 8, "sept" to 9,
        "ene" to 1, "abr" to 4, "out" to 10, "mrt" to 3, "mei" to 5,
        // da / no / sv
        "maj" to 5, "des" to 12,
        // fi
        "tam" to 1, "hel" to 2, "maa" to 3, "huh" to 4, "tou" to 5, "kes" to 6, "hei" to 7,
        "elo" to 8, "syy" to 9, "lok" to 10, "marras" to 11, "jou" to 12,
        // pl
        "sty" to 1, "lut" to 2, "kwi" to 4, "cze" to 6, "lip" to 7, "sie" to 8, "wrz" to 9, "paz" to 10, "lis" to 11, "gru" to 12,
        // lv / lt
        "marts" to 3, "maij" to 5, "sau" to 1, "vas" to 2, "kov" to 3, "bal" to 4, "geg" to 5, "bir" to 6,
        "lie" to 7, "rugp" to 8, "rugs" to 9, "spa" to 10, "lap" to 11, "gruo" to 12,
        // hu / ro
        "marc" to 3, "szep" to 9, "ian" to 1, "iun" to 6, "iul" to 7, "noi" to 11,
    ).sortedByDescending { it.first.length }

    private fun monthOf(word: String): Int? {
        val w = OcrText.translit(word)
        return MONTH_PREFIXES.firstOrNull { w.startsWith(it.first) }?.second
    }

    private fun normalizeYear(y: Int): Int = if (y < 100) 2000 + y else y

    private fun buildDate(year: Int, month: Int, day: Int): LocalDate? =
        runCatching { LocalDate.of(year, month, day) }.getOrNull()

    // --- total ---------------------------------------------------------------

    internal fun guessTotalMinor(lines: List<String>): Long? = guessTotalMinor(lines, null)

    /**
     * Picks the grand total: strong keyword lines first (Summe, Gesamt, Total,
     * Rechnungsbetrag, Zahlungsbetrag, ...), then weaker hints (Betrag), then
     * the largest amount on the receipt. If a tip is printed and the receipt
     * shows both "Summe 87,40" and "Gesamt 92,40", the bill *before* the tip
     * wins (the Bewirtungsbeleg adds the tip on top again).
     */
    internal fun guessTotalMinor(lines: List<String>, tipMinor: Long?): Long? {
        val strong = strongTotalCandidates(lines)
        if (strong.isNotEmpty()) {
            val top = strong.max()
            if (tipMinor != null && tipMinor > 0 && (top - tipMinor) in strong) return top - tipMinor
            return top
        }
        val weak = keywordCandidates(lines, WEAK_TOTAL)
        if (weak.isNotEmpty()) return weak.max()
        return lines.flatMap { amountsOnLine(it) }.maxOrNull()
    }

    private fun strongTotalCandidates(lines: List<String>): List<Long> =
        keywordCandidates(lines, STRONG_TOTAL)

    private fun keywordCandidates(lines: List<String>, positive: Lexicon): List<Long> {
        val out = ArrayList<Long>()
        for ((i, line) in lines.withIndex()) {
            if (!positive.matches(line)) continue
            if (NEGATIVE.matches(line)) continue
            val taxLine = NEGATIVE_TAX.matches(line)
            if (taxLine && !INCLUSIVE.matches(line)) continue
            // "Gesamt inkl. MwSt 87,40 davon MwSt 13,95": the first amount is the total.
            val amount = if (taxLine) amountsOnLine(line).firstOrNull() else amountForLabelLine(lines, i)
            amount?.let { out.add(it) }
        }
        return out
    }

    /** The amount on a label line; if the label stands alone, the amount-only line below it. */
    private fun amountForLabelLine(lines: List<String>, i: Int): Long? {
        amountsOnLine(joinThousands(lines[i])).lastOrNull()?.let { return it }
        val next = lines.getOrNull(i + 1) ?: return null
        if (!AMOUNT_ONLY_LINE.matches(next.trim())) return null
        return amountsOnLine(next).lastOrNull()
    }

    private val THOUSANDS_SPACE = Regex("""(?<![\d.,])(\d{1,3})[ \u00A0](\d{3}[.,]\d{2})(?!\d)""")

    /** "Total 1 234,56" (space as thousands separator: FR, SE, FI, PL, HU, ...) -> "Total 1234,56". */
    private fun joinThousands(line: String): String = THOUSANDS_SPACE.replace(line, "$1$2")

    /**
     * A tip is only found if a line explicitly names it (Trinkgeld/Tip/…) —
     * unlike the total, there's no safe "largest amount" fallback, since cash
     * tips usually never appear on the printed receipt at all. Returns null
     * (not 0) when no such line exists.
     */
    internal fun guessTipMinor(lines: List<String>): Long? {
        for ((i, line) in lines.withIndex()) {
            if (!TIP.matches(line)) continue
            amountForLabelLine(lines, i)?.let { return it }
        }
        return null
    }

    /** Whole-number forint amounts ("1 200 Ft", "12.500 Ft"): Hungarian receipts print no decimals. */
    private val HUF_AMOUNT = Regex("""(?<![\d.,])(\d{1,3}(?:[ \u00A0.]\d{3})+|\d{1,7})\s*Ft(?![\p{L}])""")

    private fun amountsOnLine(line: String): List<Long> {
        val fixed = SPACE_AFTER_SEP.replace(SPACE_BEFORE_SEP.replace(line, "$1$2"), "$1$2")
        val out = AMOUNT.findAll(fixed).mapNotNull { toMinor(it.value) }.toMutableList()
        if (out.isEmpty()) {
            HUF_AMOUNT.findAll(line).forEach { m ->
                m.groupValues[1].filter { it.isDigit() }.toLongOrNull()?.let { out.add(it * 100) }
            }
        }
        return out
    }

    /**
     * Parses a monetary token into integer cents, handling both `1,234.56`
     * and `1.234,56` conventions by treating the *last* separator as the
     * decimal point.
     */
    internal fun toMinor(token: String): Long? {
        val t = token.trim()
        val lastSep = t.lastIndexOfAny(charArrayOf('.', ','))
        if (lastSep == -1) {
            val whole = t.toLongOrNull() ?: return null
            return whole * 100
        }
        val intPart = t.substring(0, lastSep).replace(Regex("[.,]"), "")
        val fracPart = t.substring(lastSep + 1)
        if (fracPart.length != 2) {
            // Not a 2-dp decimal (e.g. a thousands-only "1.234"): treat as whole.
            val whole = t.replace(Regex("[.,]"), "").toLongOrNull() ?: return null
            return whole * 100
        }
        val intVal = intPart.ifEmpty { "0" }.toLongOrNull() ?: return null
        val fracVal = fracPart.toLongOrNull() ?: return null
        return intVal * 100 + fracVal
    }

    // --- currency ------------------------------------------------------------

    /**
     * Explicit symbols/codes win (€ before $ before £ before ₺, then the
     * three-letter codes). Without any of them, a receipt that is
     * recognizably German ("MwSt", "Trinkgeld", PLZ + Ort, ...) is EUR. A
     * lone "TL" next to an amount means Turkish lira. Null = no evidence;
     * the UI then defaults to EUR.
     */
    internal fun guessCurrency(raw: String): String? {
        if (raw.contains('€')) return "EUR"
        if (EUR_WORD.containsMatchIn(raw)) return "EUR"
        if (DOLLAR.containsMatchIn(raw)) return "USD"
        if (raw.contains('£')) return "GBP"
        if (raw.contains('₺')) return "TRY"
        if (PLN.containsMatchIn(raw)) return "PLN"
        if (HUF.containsMatchIn(raw)) return "HUF"
        if (RON.containsMatchIn(raw)) return "RON"
        if (CHF.containsMatchIn(raw)) return "CHF"
        if (CZK.containsMatchIn(raw)) return "CZK"
        for (code in listOf("DKK", "SEK", "NOK")) {
            if (Regex("""\b$code\b""", RegexOption.IGNORE_CASE).containsMatchIn(raw)) return code
        }
        if (Regex("""\bUSD\b""", RegexOption.IGNORE_CASE).containsMatchIn(raw)) return "USD"
        if (Regex("""\bGBP\b""", RegexOption.IGNORE_CASE).containsMatchIn(raw)) return "GBP"
        if (Regex("""\bTRY\b""", RegexOption.IGNORE_CASE).containsMatchIn(raw)) return "TRY"
        val lines = splitLines(raw)
        if (lines.any { GERMAN_MARKERS.matches(it) } || PLZ_CITY_HINT.containsMatchIn(raw)) return "EUR"
        if (KR.containsMatchIn(raw)) {
            if (lines.any { NO_HINT.matches(it) }) return "NOK"
            if (lines.any { SE_HINT.matches(it) }) return "SEK"
            if (lines.any { DK_HINT.matches(it) }) return "DKK"
        }
        if (lines.any { EURO_MARKERS.matches(it) }) return "EUR"
        if (TL_AMOUNT.containsMatchIn(raw)) return "TRY"
        return null
    }

    // --- city ----------------------------------------------------------------

    private val PLZ_LINE = Regex("""(?<!\d)(\d{5})(?!\d)\s*[,;]?\s+(\p{L}.*)$""")
    private val CITY_CONNECTORS = setOf("am", "im", "bei", "ob")
    private val CITY_PREFIXES = setOf("bad", "sankt", "st.", "st", "schwäbisch", "schwaebisch")
    private val CITY_STOP = setOf(
        "tel", "tel.", "telefon", "fax", "www", "de", "deutschland", "germany", "ust", "ustid",
        "steuernummer", "datum", "rechnung",
    )

    /**
     * The city is the word after a German 5-digit postal code ("80331 München",
     * "Königinstraße 12, 86825 Bad Wörishofen"). The first such line is the
     * merchant's address, since it is printed at the top.
     */
    internal fun guessCity(lines: List<String>): String? {
        for (line in lines) {
            if (AMOUNT.containsMatchIn(line)) continue
            val m = PLZ_LINE.find(line) ?: continue
            if (m.groupValues[1] == "00000") continue
            val tokens = m.groupValues[2].split(Regex("""[\s,;|]+""")).filter { it.isNotEmpty() }
            val first = tokens.firstOrNull()?.trim('.', ',', ';', ':') ?: continue
            if (!first[0].isUpperCase() || first.count { it.isLetter() } < 2) continue
            if (first.lowercase() in CITY_STOP) continue

            val city = StringBuilder(first)
            var idx = 1
            while (idx < tokens.size) {
                val t = tokens[idx].trim(',', ';', ':')
                val next = tokens.getOrNull(idx + 1)?.trim(',', ';', ':')
                if (t.lowercase() in CITY_CONNECTORS && next != null && next.firstOrNull()?.isUpperCase() == true) {
                    city.append(' ').append(t).append(' ').append(next)
                    idx += 2
                } else if (idx == 1 && first.lowercase() in CITY_PREFIXES &&
                    t.firstOrNull()?.isUpperCase() == true && t.lowercase() !in CITY_STOP
                ) {
                    city.append(' ').append(t)
                    idx++
                } else {
                    break
                }
            }
            return city.toString()
        }
        return null
    }

    // --- formatting ----------------------------------------------------------

    /** Formats minor units + ISO code as a display string, e.g. 1299,"USD" -> "$12.99". */
    fun formatMoney(minor: Long, currency: String): String {
        val symbol = when (currency.uppercase()) {
            "USD" -> "$"
            "EUR" -> "€"
            "GBP" -> "£"
            "TRY" -> "₺"
            else -> "$currency "
        }
        val major = minor / 100
        val cents = (minor % 100).toString().padStart(2, '0')
        return "$symbol$major.$cents"
    }

    /** Rounds a floating major-unit amount to integer minor units. */
    fun majorToMinor(major: Double): Long = (major * 100).roundToLong()
}
