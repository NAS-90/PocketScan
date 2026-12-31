@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package dev.xj16.pocketscan.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.xj16.pocketscan.data.DashPeriod
import dev.xj16.pocketscan.data.DashboardLogic
import dev.xj16.pocketscan.data.ReceiptEntity
import dev.xj16.pocketscan.ui.AreaColors
import dev.xj16.pocketscan.ui.i18n.tr
import dev.xj16.pocketscan.util.ExportRequest
import java.time.LocalDate

/**
 * Export: erst auswählen (Bereich, Kategorien, Jahr/Monat), dann festlegen,
 * was exportiert wird (Excel, CSV, Beleg-PDFs als ZIP) und ob die Dateien in
 * Downloads gespeichert oder geteilt werden.
 *
 * [pdfPreset] = true: der Bildschirm startet mit "PDFs (ZIP)" statt "Excel".
 */
@Composable
fun ExportScreen(
    receipts: List<ReceiptEntity>,
    areaNames: List<String>,
    busy: Boolean,
    pdfPreset: Boolean,
    backupPreset: Boolean = false,
    onExport: (ExportRequest) -> Unit,
    onBack: () -> Unit,
) {
    var areas by remember { mutableStateOf(areaNames.toSet()) }
    var cats by remember { mutableStateOf(emptySet<String>()) }
    var period by remember { mutableStateOf(DashPeriod.ALL) }
    var xlsx by remember { mutableStateOf(!pdfPreset && !backupPreset) }
    var csv by remember { mutableStateOf(false) }
    var pdf by remember { mutableStateOf(pdfPreset) }
    var backup by remember { mutableStateOf(backupPreset) }

    val categories = receipts.filter { it.area in areas }.map { it.category }.distinct().sortedBy { it.lowercase() }
    val activeCats = cats.filter { it in categories }.toSet()
    val years = DashboardLogic.years(receipts, LocalDate.now())
    val selected = if (areas.isEmpty()) emptyList()
    else DashboardLogic.filterMulti(receipts, areas, period, activeCats)
    val withScan = selected.count { it.imagePath != null }
    val canExport = selected.isNotEmpty() && (xlsx || csv || pdf || backup) && !busy

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Exportieren & Teilen", "Export & share")) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Zurück", "Back"))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(tr("1. Auswahl", "1. Selection"), style = MaterialTheme.typography.titleMedium)

            Text(tr("Bereich", "Area"), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                areaNames.forEach { name ->
                    FilterChip(
                        selected = name in areas,
                        onClick = { areas = if (name in areas) areas - name else areas + name },
                        label = { Text(name) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AreaColors.of(name).copy(alpha = 0.30f),
                        ),
                    )
                }
            }

            Text(tr("Kategorien", "Categories"), style = MaterialTheme.typography.labelLarge)
            CategoryFilterDropdown(
                categories = categories,
                selected = activeCats,
                onToggle = { c -> cats = if (c in cats) cats - c else cats + c },
                onClear = { cats = emptySet() },
            )

            Text(tr("Zeitraum", "Period"), style = MaterialTheme.typography.labelLarge)
            PeriodSelector(period = period, years = years, onChange = { period = it })

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        tr("${selected.size} Belege ausgewählt", "${selected.size} receipts selected"),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        tr(
                            "$withScan davon mit Scan-Bild (für die PDFs).",
                            "$withScan with a scan image (for the PDFs).",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Text(tr("2. Was exportieren?", "2. What to export?"), style = MaterialTheme.typography.titleMedium)
            ContentRow(xlsx, { xlsx = it }, tr("Tabelle als Excel (.xlsx)", "Table as Excel (.xlsx)"))
            ContentRow(csv, { csv = it }, tr("Tabelle als CSV", "Table as CSV"))
            ContentRow(
                pdf, { pdf = it },
                tr("Belege als PDF-ZIP (Bereich/Jahr/Kategorie)", "Receipts as PDF ZIP (area/year/category)"),
            )

            ContentRow(
                backup, { backup = it },
                tr("Komplettsicherung (1 ZIP mit Excel + allen PDFs)", "Full backup (1 ZIP with Excel + all PDFs)"),
            )
            if (backup) {
                Text(
                    tr(
                        "Zum Wiederherstellen im Menü „Tabelle oder Sicherung einlesen“ wählen – Einträge und PDFs sind danach wieder verknüpft.",
                        "To restore, choose “Import table or backup” in the menu – entries and PDFs are linked again.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text(tr("3. Speichern oder teilen", "3. Save or share"), style = MaterialTheme.typography.titleMedium)
            Text(
                tr(
                    "Speichern legt die Dateien in Downloads/PocketScan ab. Teilen öffnet das Teilen-Menü (E-Mail, WhatsApp, Drive …).",
                    "Save puts the files in Downloads/PocketScan. Share opens the share sheet (email, WhatsApp, Drive …).",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onExport(ExportRequest(selected, xlsx, csv, pdf, save = true, backup = backup)) },
                    enabled = canExport,
                    modifier = Modifier.weight(1f),
                ) { Text(if (busy) tr("Bitte warten …", "Please wait …") else tr("Speichern", "Save")) }
                Button(
                    onClick = { onExport(ExportRequest(selected, xlsx, csv, pdf, save = false, backup = backup)) },
                    enabled = canExport,
                    modifier = Modifier.weight(1f),
                ) { Text(if (busy) tr("Bitte warten …", "Please wait …") else tr("Teilen", "Share")) }
            }
        }
    }
}

@Composable
private fun ContentRow(checked: Boolean, onChange: (Boolean) -> Unit, label: String) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}
