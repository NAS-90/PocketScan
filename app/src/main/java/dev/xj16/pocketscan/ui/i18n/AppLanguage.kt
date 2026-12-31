package dev.xj16.pocketscan.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

/** Sprachen der App-Oberfläche. */
enum class AppLanguage(val code: String, val displayName: String) {
    DE("de", "Deutsch"),
    EN("en", "English");

    companion object {
        fun fromCode(code: String?): AppLanguage? = entries.firstOrNull { it.code == code }

        /** Handysprache Deutsch → Deutsch, sonst Englisch. */
        fun systemDefault(): AppLanguage =
            if (Locale.getDefault().language == "de") DE else EN
    }
}

/** Aktuelle Oberflächensprache; wird in MainActivity gesetzt. */
val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.systemDefault() }

/** Liefert [de] oder [en], je nach gewählter Sprache. */
@Composable
fun tr(de: String, en: String): String =
    if (LocalAppLanguage.current == AppLanguage.DE) de else en

/** Wie [tr], aber außerhalb von Composables (z. B. Toasts). */
fun AppLanguage.pick(de: String, en: String): String =
    if (this == AppLanguage.DE) de else en

/**
 * Anzeigename einer Kategorie. Gespeichert wird immer das englische Label
 * (Ordnernamen und Datenbank bleiben stabil), nur die Anzeige wird übersetzt.
 */
@Composable
fun categoryName(label: String): String {
    if (LocalAppLanguage.current != AppLanguage.DE) return label
    return when (label) {
        "Groceries" -> "Lebensmittel"
        "Dining" -> "Gastronomie"
        "Transport" -> "Transport"
        "Hotel" -> "Hotel"
        "Outlay" -> "Auslagen"
        "Shopping" -> "Einkäufe"
        "Utilities" -> "Nebenkosten"
        "Health" -> "Gesundheit"
        "Other" -> "Sonstiges"
        else -> label
    }
}
