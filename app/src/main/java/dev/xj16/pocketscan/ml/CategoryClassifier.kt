package dev.xj16.pocketscan.ml

import android.content.Context
import android.util.Log
import dev.xj16.pocketscan.ocr.OcrText
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

/** Spending categories PocketScan can tag a receipt with. */
enum class SpendCategory(val label: String) {
    GROCERIES("Groceries"),
    DINING("Dining"),
    TRANSPORT("Transport"),
	HOTEL ("Hotel"),
	OUTLAY ("Outlay"),
    SHOPPING("Shopping"),
    UTILITIES("Utilities"),
    HEALTH("Health"),
    OTHER("Other"),
}

/**
 * On-device receipt categorizer.
 *
 * If a TensorFlow Lite model is bundled at `assets/receipt_category.tflite`,
 * this runs it: the OCR text is hashed into a fixed bag-of-words feature
 * vector and fed to the interpreter, whose softmax output picks a category.
 * The model file is intentionally NOT committed (it would be a binary blob),
 * so out of the box the classifier degrades to a transparent, deterministic
 * keyword model — the same "prefer a local model, fall back gracefully" rule
 * the whole app follows.
 *
 * Either way, inference is 100% offline and free.
 */
class CategoryClassifier private constructor(
    private val interpreter: Interpreter?,
) {

    /** Predicts a spending category from raw OCR [text]. */
    fun classify(text: String): SpendCategory {
        val interp = interpreter
        return if (interp != null) {
            runCatching { classifyWithModel(interp, text) }
                .getOrElse { keywordFallback(text) }
        } else {
            keywordFallback(text)
        }
    }

    private fun classifyWithModel(interp: Interpreter, text: String): SpendCategory {
        val input = Array(1) { featurize(text) }
        val output = Array(1) { FloatArray(SpendCategory.entries.size) }
        interp.run(input, output)
        val bestIdx = output[0].indices.maxByOrNull { output[0][it] } ?: return SpendCategory.OTHER
        return SpendCategory.entries.getOrElse(bestIdx) { SpendCategory.OTHER }
    }

    /**
     * Hashing vectorizer: maps tokens into a fixed-width float vector via a
     * stable hash. Matches the feature layout a companion training script would
     * produce, and is unit-testable independent of any model.
     */
    internal fun featurize(text: String): FloatArray {
        val vec = FloatArray(FEATURE_SIZE)
        for (token in tokenize(text)) {
            val idx = (token.hashCode() and Int.MAX_VALUE) % FEATURE_SIZE
            vec[idx] += 1f
        }
        // L2-normalize for a stable scale.
        val norm = kotlin.math.sqrt(vec.sumOf { (it * it).toDouble() }).toFloat()
        if (norm > 0f) for (i in vec.indices) vec[i] /= norm
        return vec
    }

    fun close() = interpreter?.close()

    private fun tokenize(text: String): List<String> =
        text.lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 2 }

    // --- deterministic fallback ---------------------------------------------

    /**
     * Transparent keyword model used when no TFLite model is present.
     *
     * Verbessert: Umlaute/Groß-Kleinschreibung werden vereinheitlicht, kurze
     * Wörter (<= 3 Buchstaben, z. B. "gas", "bim") zählen nur als ganzes Wort,
     * und die ersten Zeilen (Name des Restaurants/Verkäufers) wiegen dreifach.
     * Im Kopfbereich sind bei längeren Wörtern auch kleine OCR-Fehler erlaubt
     * ("Restaurnt" -> Restaurant).
     */
    internal fun keywordFallback(text: String): SpendCategory {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val all = OcrText.translit(text)
        val head = OcrText.translit(lines.take(HEAD_LINES).joinToString("\n"))
        val allTokens = all.split(NON_ALNUM).filter { it.isNotEmpty() }.toSet()
        val headTokens = head.split(NON_ALNUM).filter { it.isNotEmpty() }.toSet()
        val nameTokens = OcrText.translit(lines.take(2).joinToString("\n"))
            .split(NON_ALNUM).filter { it.isNotEmpty() }.toSet()

        val scores = mutableMapOf<SpendCategory, Int>()
        for ((category, keywords) in KEYWORDS) {
            var score = 0
            for (raw in keywords) {
                val kw = OcrText.translit(raw).trim()
                if (kw.isEmpty()) continue
                val short = kw.length <= 3
                val inHead = if (short) {
                    // "Bar" (Barzahlung) steht oft in Zeile 3-5: dort nicht als Restaurant werten.
                    if (kw == "bar") kw in nameTokens else kw in headTokens
                } else {
                    head.contains(kw) ||
                        (kw.length >= 7 && headTokens.any { it.length >= 6 && OcrText.editDistance(it, kw, 1) <= 1 })
                }
                // "Bar" steht auf fast jedem Beleg als Zahlungsart: nur im Kopf zählen.
                val inAll = if (short) kw in allTokens && kw != "bar" else all.contains(kw)
                if (inHead) score += 3
                if (inAll) score += 1
            }
            if (score > 0) scores[category] = score
        }

        // Typische Restaurant-Belegwörter (Tisch, Bedienung, Getränke ...).
        var dining = 0
        if ("tisch" in allTokens) dining++
        for (w in DINING_SIGNALS) if (all.contains(w)) dining++
        if (dining > 0) scores[SpendCategory.DINING] = (scores[SpendCategory.DINING] ?: 0) + dining

        return scores.maxByOrNull { it.value }?.key ?: SpendCategory.OTHER
    }

    companion object {
        private const val TAG = "CategoryClassifier"
        internal const val FEATURE_SIZE = 128
        private const val MODEL_ASSET = "receipt_category.tflite"

        /** Anzahl Kopfzeilen (Name des Geschäfts), die dreifach zählen. */
        private const val HEAD_LINES = 5

        private val NON_ALNUM = Regex("[^a-z0-9]+")

        private val DINING_SIGNALS = listOf(
            "trinkgeld", "bediente", "bedienung", "getraenke", "speisen", "kellner", "bewirtung",
            "service charge", "gratuity", "waiter", "pourboire", "serveur", "boissons",
        )

        /**
         * Schlüsselwörter je Kategorie in Deutsch, Englisch und Französisch.
         * Groß-/Kleinschreibung und Umlaute/Akzente sind egal (ä = ae, é = e);
         * Wörter mit höchstens 3 Buchstaben zählen nur als ganzes Wort.
         */
        private val KEYWORDS: Map<SpendCategory, List<String>> = mapOf(
            SpendCategory.GROCERIES to listOf(
                // bestehend
                "market", "grocery", "supermarket", "foods", "bakkal", "migros",
                "bim", "produce", "dairy", "bananas", "milk", "bread",
                // Deutsch
                "supermarkt", "lebensmittel", "aldi", "lidl", "rewe", "edeka", "penny", "kaufland",
                "tegut", "denns", "biomarkt", "getränkemarkt", "obst", "gemüse", "fleisch", "wurst",
                "käse", "joghurt", "brötchen", "metzgerei", "wochenmarkt", "hofladen", "norma",
                "marktkauf", "frischemarkt", "milch", "butter", "eier",
                // English
                "groceries", "walmart", "costco", "tesco", "sainsbury", "trader joe", "whole foods",
                "butcher", "fruit", "vegetables", "cheese", "yogurt", "convenience store", "delicatessen",
                // Français
                "supermarché", "épicerie", "carrefour", "leclerc", "auchan", "intermarché", "monoprix",
                "franprix", "fromage", "légumes", "viande", "boucherie", "fruits", "primeur",
            ),
            SpendCategory.DINING to listOf(
                // bestehend
                "restaurant", "cafe", "coffee", "bistro", "pizzeria", "bar",
                "diner", "kitchen", "grill", "lokanta", "burger", "gasthaus", "gaststätte", "imbiss",
                "bäckerei", "konditorei",
                // Deutsch
                "gaststube", "wirtshaus", "brauhaus", "biergarten", "weinstube", "trattoria", "ristorante",
                "osteria", "cafeteria", "eisdiele", "eiscafe", "bierhaus", "mittagstisch", "kebab",
                "döner", "sushi", "pizza", "pasta", "schnitzel", "bierstube", "pub", "lokal", "tapas",
                "bräu", "kantine", "mensa", "frühstück", "speisekarte", "bedienung", "kellner",
                "vorspeise", "hauptspeise", "nachspeise", "getränke", "gastro", "weißbier", "radler",
                // English
                "tavern", "brasserie", "bakery", "steakhouse", "food truck", "catering", "lunch", "dinner",
                "breakfast", "beverage", "waiter", "waitress", "starbucks", "mcdonald", "burger king",
                "kfc", "vapiano", "noodle", "espresso", "latte", "cappuccino", "gratuity", "dine in",
                // Français
                "boulangerie", "pâtisserie", "crêperie", "traiteur", "auberge", "taverne", "déjeuner",
                "petit-déjeuner", "addition", "boisson", "boissons", "serveur", "plat du jour", "pourboire",
                "salon de thé", "friterie",
            ),
            SpendCategory.TRANSPORT to listOf(
                // bestehend
                "fuel", "gas", "petrol", "shell", "bp", "uber", "taxi", "metro",
                "parking", "toll", "benzin", "parkhause", "toll", "tankstelle", "bahn", "deutsche bahn",
                "mvg", "önpv", "flug", "airline", "mietwagen", "zug", "sixt", "europcar", "avis", "rental",
                // Deutsch
                "aral", "esso", "jet", "omv", "agip", "diesel", "e10", "kraftstoff", "autobahn", "maut",
                "vignette", "parkhaus", "parkplatz", "parkscheibe", "parkgebühr", "bolt", "freenow",
                "flixbus", "bahnticket", "fahrkarte", "fahrschein", "bahncard", "u-bahn", "s-bahn",
                "straßenbahn", "mvv", "bvg", "hvv", "lufthansa", "eurowings", "ryanair", "easyjet",
                "flughafen", "flugticket", "autovermietung", "hertz", "sharenow", "mietauto", "waschanlage",
                // English
                "gasoline", "gas station", "service station", "airport", "flight", "boarding", "railway",
                "rental car", "car rental", "highway", "lyft", "greyhound", "amtrak", "car wash",
                // Français
                "carburant", "essence", "gazole", "station-service", "péage", "autoroute", "sncf", "ratp",
                "billet de train", "aéroport", "tgv", "ouigo", "blablacar", "navigo", "location de voiture",
                "stationnement",
            ),
            SpendCategory.HOTEL to listOf(
                // bestehend
                "hotel", "motel", "night", "nacht", "resort", "pension", "uebernachtung", "übernachtung",
                "unterkunft", "gasthof", "accommondation", "guesthouse", "booking",
                // Deutsch
                "hostel", "herberge", "ferienwohnung", "kurtaxe", "ortstaxe", "citytax", "gästehaus",
                "airbnb", "hilton", "marriott", "novotel", "ibis", "zimmerpreis", "zimmerrate",
                "logis", "beherbergung", "hotelrechnung", "frühstückspauschale",
                // English
                "accommodation", "lodging", "city tax", "room rate", "room charge", "overnight stay",
                "check-in", "check-out", "checkout", "inn suites", "bed and breakfast", "hospitality tax",
                // Français
                "hôtel", "chambre", "nuitée", "taxe de séjour", "hébergement", "gîte", "chambre d'hôte",
                "auberge de jeunesse", "réception",
            ),
            SpendCategory.OUTLAY to listOf(
                // bestehend
                "Auslage", "disbursements", "expenses", "buero", "büro", "office", "staples", "bürobedarf",
                "buerobedarf",
                // Deutsch
                "auslagen", "auslagenersatz", "spesen", "verauslagt", "büromaterial", "schreibwaren",
                "druckerei", "copyshop", "briefmarke", "portokosten", "toner", "portokasse", "kopierer",
                "kleinbetrag", "bewirtungskosten",
                // English
                "stationery", "office supplies", "postage", "reimbursement", "petty cash", "expense",
                "disbursement", "printing",
                // Français
                "papeterie", "fournitures", "fournitures de bureau", "affranchissement", "imprimerie",
                "photocopie", "débours", "remboursement", "timbre",
            ),
            SpendCategory.SHOPPING to listOf(
                // bestehend
                "store", "mall", "clothing", "electronics", "boutique", "shop",
                "apparel", "outlet",
                // Deutsch
                "kaufhaus", "galeria", "karstadt", "mediamarkt", "media markt", "saturn", "ikea", "primark",
                "bekleidung", "kleidung", "schuhe", "buchhandlung", "thalia", "elektronik", "baumarkt",
                "obi", "hornbach", "bauhaus", "möbel", "spielwaren", "rossmann", "douglas", "parfümerie",
                "apple", "amazon", "zalando", "juwelier", "decathlon", "intersport", "blumen", "geschenk",
                "onlineshop", "textil", "drogerie", "elektro",
                // English
                "department store", "shoes", "bookstore", "hardware", "furniture", "gift shop", "retail",
                "jewelry", "jewellery", "cosmetics",
                // Français
                "magasin", "vêtements", "chaussures", "librairie", "bricolage", "fnac", "cadeau",
                "quincaillerie", "centre commercial", "meubles", "parfumerie", "bijouterie",
            ),
            SpendCategory.UTILITIES to listOf(
                // bestehend
                "electric", "water", "internet", "phone", "utility", "gas bill",
                "fatura",
                // Deutsch
                "strom", "stadtwerke", "telekom", "vodafone", "o2", "telefon", "mobilfunk", "festnetz",
                "rundfunk", "beitragsservice", "nebenkosten", "heizung", "fernwärme", "energie", "versorger",
                "abwasser", "müllgebühr", "congstar", "wasserwerke", "gasrechnung", "stromrechnung",
                // English
                "electricity", "broadband", "mobile plan", "water bill", "sewage", "heating", "telephone",
                "phone bill", "energy", "internet bill",
                // Français
                "électricité", "edf", "engie", "forfait mobile", "fibre", "chauffage", "eau potable",
                "facture d'électricité", "facture de gaz",
            ),
            SpendCategory.HEALTH to listOf(
                // bestehend
                "pharmacy", "chemist", "clinic", "hospital", "eczane", "dental",
                "optician",
                // Deutsch
                "apotheke", "arzt", "praxis", "zahnarzt", "klinik", "krankenhaus", "rezept", "medikament",
                "optiker", "physio", "therapie", "sanitätshaus", "orthopädie", "heilpraktiker", "brille",
                "arznei", "augenoptik", "arztpraxis", "gesundheit",
                // English
                "drugstore", "prescription", "medical", "medicine", "doctor", "physician", "physiotherapy",
                "dentist", "health", "orthopedic",
                // Français
                "pharmacie", "médecin", "ordonnance", "hôpital", "dentiste", "kinésithérapeute",
                "clinique", "cabinet médical", "opticien", "laboratoire", "parapharmacie",
            ),
        )

        /**
         * Builds a classifier, loading the optional TFLite model from assets.
         * Never throws — a missing/broken model just yields the keyword path.
         */
        fun create(context: Context): CategoryClassifier {
            val interpreter = try {
                val model = loadModel(context)
                model?.let { Interpreter(it) }
            } catch (t: Throwable) {
                Log.i(TAG, "No TFLite model available; using keyword classifier", t)
                null
            }
            return CategoryClassifier(interpreter)
        }

        private fun loadModel(context: Context): MappedByteBuffer? {
            return try {
                val fd = context.assets.openFd(MODEL_ASSET)
                FileInputStream(fd.fileDescriptor).use { input ->
                    input.channel.map(
                        FileChannel.MapMode.READ_ONLY,
                        fd.startOffset,
                        fd.declaredLength,
                    )
                }
            } catch (_: Throwable) {
                // Asset absent — expected in the default build.
                null
            }
        }

        /** For tests: a classifier with no model (keyword path). */
        fun keywordOnly(): CategoryClassifier = CategoryClassifier(interpreter = null)
    }
}
