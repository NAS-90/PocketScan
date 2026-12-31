package dev.xj16.pocketscan.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Wählbare Designs, gruppiert in HELL und DUNKEL. Jedes Design hat genau ein
 * Farbschema und gilt unabhängig vom System-Dunkelmodus. Die Namen der
 * bisherigen Designs bleiben unverändert, damit gespeicherte Auswahlen gültig
 * bleiben.
 */
enum class AppTheme(val displayName: String, val swatch: Color, val isDark: Boolean) {
    // --- Hell ---
    LUMEN("Hell & Klar", Color(0xFF2F6FED), false),
    SKY("Himmel", Color(0xFF0277BD), false),
    MINT("Minze", Color(0xFF2E7D6B), false),
    SAND("Sand", Color(0xFF8A6A3D), false),
    LAVENDER("Lavendel", Color(0xFF7048C6), false),

    // --- Dunkel ---
    MIDNIGHT("Midnight", Color(0xFF1C2333), true),
    OCEAN("Ocean", Color(0xFF005383), true),
    MEADOW("Meadow", Color(0xFF1C6B5E), true),
    GRAPHITE("Graphit", Color(0xFF37474F), true),
    INDIGO("Indigo", Color(0xFF5B4FE8), true);

    fun scheme(): ColorScheme = when (this) {
        LUMEN -> lightColorScheme(
            primary = Color(0xFF2F6FED),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFE3ECFF),
            secondary = Color(0xFF00B8A9),
            background = Color(0xFFFFFFFF),
            surface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFFF4F6FA),
        )
        SKY -> lightColorScheme(
            primary = Color(0xFF0277BD),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFD9EEFA),
            secondary = Color(0xFF26A69A),
            background = Color(0xFFF4FAFD),
            surface = Color.White,
            surfaceVariant = Color(0xFFE6F2F8),
        )
        MINT -> lightColorScheme(
            primary = Color(0xFF2E7D6B),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFD5F0E8),
            secondary = Color(0xFFF29E6D),
            background = Color(0xFFF2FAF7),
            surface = Color.White,
            surfaceVariant = Color(0xFFE3F2EC),
        )
        SAND -> lightColorScheme(
            primary = Color(0xFF8A6A3D),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFF3E9D6),
            secondary = Color(0xFFB4553A),
            background = Color(0xFFFBF7F0),
            surface = Color.White,
            surfaceVariant = Color(0xFFF1EADC),
        )
        LAVENDER -> lightColorScheme(
            primary = Color(0xFF7048C6),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFEBE3FA),
            secondary = Color(0xFFEC6FA0),
            background = Color(0xFFFAF7FF),
            surface = Color.White,
            surfaceVariant = Color(0xFFEFE9FA),
        )
        MIDNIGHT -> darkColorScheme(
            primary = Color(0xFF8C97B5),
            onPrimary = Color(0xFF0C0F17),
            primaryContainer = Color(0xFF1C2333),
            secondary = Color(0xFFB0BBCC),
            background = Color(0xFF0C0F17),
            surface = Color(0xFF161B27),
        )
        OCEAN -> darkColorScheme(
            primary = Color(0xFF62C097),
            onPrimary = Color(0xFF042B20),
            primaryContainer = Color(0xFF00A2D9),
            secondary = Color(0xFF00A2D9),
            background = Color(0xFF081C29),
            surface = Color(0xFF0D2636),
        )
        MEADOW -> darkColorScheme(
            primary = Color(0xFF6FCDB8),
            onPrimary = Color(0xFF0A2A22),
            primaryContainer = Color(0xFF1C6B5E),
            secondary = Color(0xFFE8846F),
            background = Color(0xFF0F201C),
            surface = Color(0xFF16302A),
        )
        GRAPHITE -> darkColorScheme(
            primary = Color(0xFFB0BEC5),
            onPrimary = Color(0xFF1C2529),
            primaryContainer = Color(0xFF37474F),
            secondary = Color(0xFFBDBDBD),
            background = Color(0xFF121212),
            surface = Color(0xFF1E1E1E),
        )
        INDIGO -> darkColorScheme(
            primary = Color(0xFFBDB4FF),
            onPrimary = Color(0xFF1C1033),
            primaryContainer = Color(0xFF5B4FE8),
            secondary = Color(0xFF64E0CD),
            background = Color(0xFF121018),
            surface = Color(0xFF1C1930),
        )
    }
}
