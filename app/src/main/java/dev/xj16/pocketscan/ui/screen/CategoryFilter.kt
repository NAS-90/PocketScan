package dev.xj16.pocketscan.ui.screen

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.xj16.pocketscan.ui.i18n.categoryName
import dev.xj16.pocketscan.ui.i18n.tr

/**
 * Kategorie-Filter mit Mehrfachauswahl: Kategorien werden per Häkchen an- und
 * abgewählt, "Alle Kategorien" hebt die Auswahl auf. Das Menü bleibt beim
 * Antippen offen und scrollt – auch bei 30+ Kategorien übersichtlich.
 */
@Composable
fun CategoryFilterDropdown(
    categories: List<String>,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val label = when (selected.size) {
        0 -> tr("Alle", "All")
        1 -> categoryName(selected.first())
        else -> tr("${selected.size} ausgewählt", "${selected.size} selected")
    }
    Box(modifier) {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text(tr("Kategorie: ", "Category: ") + label + "  ▾")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(tr("Alle Kategorien", "All categories")) },
                leadingIcon = { if (selected.isEmpty()) Icon(Icons.Filled.Check, contentDescription = null) },
                onClick = { onClear() },
            )
            categories.forEach { c ->
                DropdownMenuItem(
                    text = { Text(categoryName(c)) },
                    leadingIcon = { if (c in selected) Icon(Icons.Filled.Check, contentDescription = null) },
                    onClick = { onToggle(c) },
                )
            }
        }
    }
}
