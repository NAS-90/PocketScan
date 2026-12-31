package dev.xj16.pocketscan.ocr

import java.text.Normalizer

/**
 * Small, dependency-free helpers for matching OCR output that is *almost*
 * right ("Nwst" instead of "MwSt", "Rechnungsbet rag" instead of
 * "Rechnungsbetrag"). Pure Kotlin, so it is unit-testable on the JVM.
 */
internal object OcrText {

    private val MARKS = Regex("\\p{M}+")
    private val NON_LETTERS = Regex("[^a-z]+")

    /**
     * Lower-cases and transliterates German umlauts, so that "Königinstraße"
     * and "Koeniginstrasse" compare equal; other accents are stripped.
     */
    fun translit(s: String): String {
        val sb = StringBuilder(s.length + 4)
        for (ch in s) {
            when (ch) {
                'ä', 'Ä' -> sb.append("ae")
                'ö', 'Ö' -> sb.append("oe")
                'ü', 'Ü' -> sb.append("ue")
                'ß' -> sb.append("ss")
                else -> sb.append(ch)
            }
        }
        return Normalizer.normalize(sb.toString(), Normalizer.Form.NFD)
            .replace(MARKS, "")
            .lowercase()
    }

    /** Letters only (a-z after transliteration): spaces, digits, punctuation dropped. */
    fun letters(s: String): String {
        val t = translit(s)
        val sb = StringBuilder(t.length)
        for (ch in t) if (ch in 'a'..'z') sb.append(ch)
        return sb.toString()
    }

    /**
     * Folds the most common OCR look-alike confusions together ("rn" read as
     * "m", "vv" as "w", "cl" as "d"), so "Surnme" still equals "Summe".
     * Applied to both the text and the keywords, so it is always consistent.
     */
    fun canon(letters: String): String =
        letters.replace("rn", "m").replace("vv", "w").replace("cl", "d")

    /** Letters only, with OCR look-alikes folded: the form used for fuzzy matching. */
    fun key(s: String): String = canon(letters(s))

    /** Word tokens (a-z only) of a line, after transliteration and look-alike folding. */
    fun tokens(s: String): List<String> =
        translit(s).split(NON_LETTERS).filter { it.isNotEmpty() }.map { canon(it) }

    /** Levenshtein distance between [a] and [b], giving up once it exceeds [limit]. */
    fun editDistance(a: String, b: String, limit: Int): Int {
        if (kotlin.math.abs(a.length - b.length) > limit) return limit + 1
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            var rowMin = cur[0]
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
                if (cur[j] < rowMin) rowMin = cur[j]
            }
            if (rowMin > limit) return limit + 1
            val tmp = prev; prev = cur; cur = tmp
        }
        return prev[b.length]
    }

    /**
     * True if [needle] occurs in [hay] allowing up to [maxDist] character
     * errors (substitutions, missing or extra letters).
     */
    fun fuzzyContains(hay: String, needle: String, maxDist: Int): Boolean {
        if (needle.isEmpty()) return false
        if (hay.contains(needle)) return true
        if (maxDist <= 0) return false
        val m = needle.length
        for (len in (m - maxDist)..(m + maxDist)) {
            if (len <= 0 || len > hay.length) continue
            for (i in 0..(hay.length - len)) {
                if (editDistance(hay.substring(i, i + len), needle, maxDist) <= maxDist) return true
            }
        }
        return false
    }
}

/**
 * A list of keywords matched tolerantly against OCR lines.
 *
 * Word suffixes control how strict a word is:
 *  - `"word!"`  exact substring only (use for words that have look-alikes),
 *  - `"word~"`  tolerate one error even though the word is short,
 *  - no suffix: <=3 letters must match a whole token, 4 letters exactly,
 *    5-8 letters allow 1 error, longer words allow 2 errors.
 *
 * Spaces, case, umlauts and punctuation are ignored, so "Rechnungsbet rag"
 * still matches "rechnungsbetrag".
 */
internal class Lexicon(words: List<String>) {

    private class Fuzzy(val word: String, val dist: Int)

    private val exactTokens = LinkedHashSet<String>()
    private val fuzzy = ArrayList<Fuzzy>()

    init {
        for (raw in words) {
            val exactOnly = raw.endsWith("!")
            val forceFuzzy = raw.endsWith("~")
            val w = OcrText.key(raw)
            if (w.isEmpty()) continue
            when {
                w.length <= 3 -> exactTokens.add(w)
                exactOnly -> fuzzy.add(Fuzzy(w, 0))
                forceFuzzy -> fuzzy.add(Fuzzy(w, 1))
                w.length == 4 -> fuzzy.add(Fuzzy(w, 0))
                w.length <= 8 -> fuzzy.add(Fuzzy(w, 1))
                else -> fuzzy.add(Fuzzy(w, 2))
            }
        }
    }

    fun matches(line: String): Boolean {
        if (exactTokens.isNotEmpty() && OcrText.tokens(line).any { it in exactTokens }) return true
        if (fuzzy.isEmpty()) return false
        val key = OcrText.key(line)
        return fuzzy.any { OcrText.fuzzyContains(key, it.word, it.dist) }
    }

    /** How many different keywords of this list show up somewhere in [lines]. */
    fun distinctHits(lines: List<String>): Int {
        val keys = lines.map { OcrText.key(it) }
        val toks = lines.map { OcrText.tokens(it).toSet() }
        var n = 0
        for (w in exactTokens) if (toks.any { w in it }) n++
        for (f in fuzzy) if (keys.any { OcrText.fuzzyContains(it, f.word, f.dist) }) n++
        return n
    }
}
