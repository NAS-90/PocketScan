package dev.xj16.pocketscan.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import kotlin.math.abs

/** Dezente Bereichsfarben: Dienstlich = Blau, Privat = Grün, eigene Bereiche aus einer kleinen Palette. */
object AreaColors {
    private val extra = listOf(
        Color(0xFFC77D2E), Color(0xFF8A5CC2), Color(0xFFC25C7E), Color(0xFF3E8FA8),
    )

    fun of(areaName: String): Color = when (areaName) {
        "Dienstlich" -> Color(0xFF4A7BD0)
        "Privat" -> Color(0xFF3E9B7A)
        else -> extra[abs(areaName.hashCode()) % extra.size]
    }

    /** Sehr zarte Hintergrundtönung für Karten/Zeilen. */
    fun tint(areaName: String, surface: Color): Color = lerp(surface, of(areaName), 0.12f)
}
