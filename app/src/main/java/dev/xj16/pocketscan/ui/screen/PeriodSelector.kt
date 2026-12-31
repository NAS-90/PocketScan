package dev.xj16.pocketscan.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.unit.dp
import dev.xj16.pocketscan.data.DashPeriod
import dev.xj16.pocketscan.ui.i18n.tr

/** Monatsliste "01 Januar" … "12 Dezember". */
@Composable
internal fun monthLabel(month: Int): String {
    val de = listOf("Januar", "Februar", "März", "April", "Mai", "Juni", "Juli", "August", "September", "Oktober", "November", "Dezember")
    val en = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
    return "%02d ".format(month) + tr(de[month - 1], en[month - 1])
}

/**
 * Zeitraum-Auswahl mit zwei Dropdowns: Jahr (Alle Jahre, 2025, 2026 …) und
 * Monat (Alle Monate, 01 Januar …). Wird im Dashboard und im Export verwendet.
 */
@Composable
fun PeriodSelector(
    period: DashPeriod,
    years: List<Int>,
    onChange: (DashPeriod) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        var yearOpen by remember { mutableStateOf(false) }
        var monthOpen by remember { mutableStateOf(false) }

        Box(Modifier.weight(1f)) {
            OutlinedButton(onClick = { yearOpen = true }, modifier = Modifier.fillMaxWidth()) {
                Text(tr("Jahr: ", "Year: ") + (period.year?.toString() ?: tr("Alle", "All")) + "  ▾")
            }
            DropdownMenu(
                expanded = yearOpen,
                onDismissRequest = { yearOpen = false },
                modifier = Modifier.heightIn(max = 360.dp),
            ) {
                DropdownMenuItem(
                    text = { Text(tr("Alle Jahre", "All years")) },
                    leadingIcon = { if (period.year == null) Icon(Icons.Filled.Check, contentDescription = null) },
                    onClick = { yearOpen = false; onChange(period.copy(year = null)) },
                )
                years.forEach { y ->
                    DropdownMenuItem(
                        text = { Text(y.toString()) },
                        leadingIcon = { if (period.year == y) Icon(Icons.Filled.Check, contentDescription = null) },
                        onClick = { yearOpen = false; onChange(period.copy(year = y)) },
                    )
                }
            }
        }

        Box(Modifier.weight(1f)) {
            OutlinedButton(onClick = { monthOpen = true }, modifier = Modifier.fillMaxWidth()) {
                Text(tr("Monat: ", "Month: ") + (period.month?.let { "%02d".format(it) } ?: tr("Alle", "All")) + "  ▾")
            }
            DropdownMenu(
                expanded = monthOpen,
                onDismissRequest = { monthOpen = false },
                modifier = Modifier.heightIn(max = 360.dp),
            ) {
                DropdownMenuItem(
                    text = { Text(tr("Alle Monate", "All months")) },
                    leadingIcon = { if (period.month == null) Icon(Icons.Filled.Check, contentDescription = null) },
                    onClick = { monthOpen = false; onChange(period.copy(month = null)) },
                )
                (1..12).forEach { m ->
                    DropdownMenuItem(
                        text = { Text(monthLabel(m)) },
                        leadingIcon = { if (period.month == m) Icon(Icons.Filled.Check, contentDescription = null) },
                        onClick = { monthOpen = false; onChange(period.copy(month = m)) },
                    )
                }
            }
        }
    }
}
