@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.xj16.pocketscan.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.CardDefaults
import androidx.compose.ui.text.font.FontWeight
import dev.xj16.pocketscan.data.AreaConfig
import dev.xj16.pocketscan.data.AreaDefaults
import dev.xj16.pocketscan.ui.AreaColors
import dev.xj16.pocketscan.data.AreaOps
import dev.xj16.pocketscan.data.AreaStore
import dev.xj16.pocketscan.ui.i18n.tr

private enum class Kind { AREA, CATEGORY, PAYMENT, RESET }

private data class Pending(val kind: Kind, val area: String = "", val item: String = "")

/**
 * Verwaltung der Bereiche, aufgeräumt als Ziehharmonika: Standardmäßig sieht
 * man nur die Bereichsköpfe. Ein Bereich klappt auf (Firma, Kategorien,
 * Bezahlarten), und Kategorien/Bezahlarten sind jeweils noch einmal
 * einklappbare Listen mit Löschen-Symbol pro Zeile.
 */
@Composable
fun AreasScreen(store: AreaStore, onBack: () -> Unit) {
    val areas by store.areas.collectAsStateWithLifecycle()
    var newArea by remember { mutableStateOf("") }
    var openArea by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<Pending?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Bereiche & Kategorien", "Areas & categories")) },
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            areas.forEach { area ->
                AreaCard(
                    area = area,
                    expanded = openArea == area.name,
                    canRemoveArea = areas.size > 1,
                    onToggle = { openArea = if (openArea == area.name) null else area.name },
                    onFirma = { v -> store.update { AreaOps.setFirma(it, area.name, v) } },
                    onAddCategory = { v -> store.update { AreaOps.addCategory(it, area.name, v) } },
                    onAddPayment = { v -> store.update { AreaOps.addPayment(it, area.name, v) } },
                    onRemove = { pending = it },
                )
            }

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(tr("Neuen Bereich anlegen", "Add a new area"), style = MaterialTheme.typography.labelLarge)
                    AddRow(
                        value = newArea,
                        label = tr("Name des Bereichs", "Area name"),
                        onChange = { newArea = it },
                        onAdd = {
                            val name = newArea
                            store.update { AreaOps.addArea(it, name) }
                            newArea = ""
                        },
                    )
                }
            }

            OutlinedButton(
                onClick = { pending = Pending(Kind.RESET) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(tr("Auf Standard zurücksetzen", "Reset to defaults")) }

            Button(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
                Text(tr("Fertig", "Done"))
            }
        }
    }

    pending?.let { p ->
        val text = when (p.kind) {
            Kind.AREA -> tr(
                "Bereich „${p.area}“ entfernen? Bereits gespeicherte Belege bleiben erhalten.",
                "Remove area \"${p.area}\"? Receipts already saved are kept.",
            )
            Kind.CATEGORY -> tr("Kategorie „${p.item}“ entfernen?", "Remove category \"${p.item}\"?")
            Kind.PAYMENT -> tr("Bezahlart „${p.item}“ entfernen?", "Remove payment method \"${p.item}\"?")
            Kind.RESET -> tr(
                "Alle Bereiche, Kategorien und Bezahlarten auf Standard zurücksetzen? Gespeicherte Belege bleiben erhalten.",
                "Reset all areas, categories and payment methods to defaults? Saved receipts are kept.",
            )
        }
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(tr("Bestätigen", "Confirm")) },
            text = { Text(text) },
            confirmButton = {
                TextButton(onClick = {
                    when (p.kind) {
                        Kind.AREA -> store.update { AreaOps.removeArea(it, p.area) }
                        Kind.CATEGORY -> store.update { AreaOps.removeCategory(it, p.area, p.item) }
                        Kind.PAYMENT -> store.update { AreaOps.removePayment(it, p.area, p.item) }
                        Kind.RESET -> store.resetDefaults()
                    }
                    pending = null
                }) { Text(tr("Entfernen", "Remove")) }
            },
            dismissButton = {
                TextButton(onClick = { pending = null }) { Text(tr("Abbrechen", "Cancel")) }
            },
        )
    }
}

@Composable
private fun AreaCard(
    area: AreaConfig,
    expanded: Boolean,
    canRemoveArea: Boolean,
    onToggle: () -> Unit,
    onFirma: (String) -> Unit,
    onAddCategory: (String) -> Unit,
    onAddPayment: (String) -> Unit,
    onRemove: (Pending) -> Unit,
) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = AreaColors.tint(area.name, MaterialTheme.colorScheme.surface),
        ),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        area.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = AreaColors.of(area.name),
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = tr(
                            "${area.categories.size} Kategorien · ${area.payments.size} Bezahlarten",
                            "${area.categories.size} categories · ${area.payments.size} payment methods",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                )
            }

            if (expanded) {
                OutlinedTextField(
                    value = area.firma,
                    onValueChange = onFirma,
                    label = {
                        Text(
                            when {
                                AreaDefaults.isBusiness(area.name) -> tr("Firma (für den Export)", "Company (for export)")
                                area.name == AreaDefaults.PRIVAT -> tr("Name (für den Export)", "Name (for export)")
                                else -> tr("Firma / Name (für den Export)", "Company / name (for export)")
                            },
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                )
                ItemSection(
                    title = tr("Kategorien", "Categories"),
                    items = area.categories,
                    addLabel = tr("Neue Kategorie", "New category"),
                    onAdd = onAddCategory,
                    onRemove = { onRemove(Pending(Kind.CATEGORY, area.name, it)) },
                )
                ItemSection(
                    title = tr("Bezahlarten", "Payment methods"),
                    items = area.payments,
                    addLabel = tr("Neue Bezahlart", "New payment method"),
                    onAdd = onAddPayment,
                    onRemove = { onRemove(Pending(Kind.PAYMENT, area.name, it)) },
                )
                if (canRemoveArea) {
                    TextButton(onClick = { onRemove(Pending(Kind.AREA, area = area.name)) }) {
                        Text(tr("Bereich entfernen", "Remove area"), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

/** Einklappbare Liste: Kopfzeile mit Anzahl, aufgeklappt Eingabefeld und eine Zeile pro Eintrag. */
@Composable
private fun ItemSection(
    title: String,
    items: List<String>,
    addLabel: String,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    var open by remember(title) { mutableStateOf(false) }
    var input by remember(title) { mutableStateOf("") }

    Row(
        Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "$title (${items.size})",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.weight(1f),
        )
        Icon(
            if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
            contentDescription = null,
        )
    }
    if (open) {
        AddRow(
            value = input,
            label = addLabel,
            onChange = { input = it },
            onAdd = { onAdd(input); input = "" },
        )
        items.forEach { item ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(item, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(start = 8.dp))
                IconButton(onClick = { onRemove(item) }) {
                    Icon(Icons.Filled.Delete, contentDescription = tr("Entfernen", "Remove"))
                }
            }
        }
    }
}

@Composable
private fun AddRow(value: String, label: String, onChange: (String) -> Unit, onAdd: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            label = { Text(label) },
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onAdd, enabled = value.isNotBlank()) {
            Icon(Icons.Filled.Add, contentDescription = tr("Hinzufügen", "Add"))
        }
    }
}
