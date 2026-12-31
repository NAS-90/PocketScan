package dev.xj16.pocketscan.ui.screen

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.xj16.pocketscan.data.BewirtungsSettings
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import dev.xj16.pocketscan.data.AreaConfig
import dev.xj16.pocketscan.data.AreaDefaults
import dev.xj16.pocketscan.ui.ReviewForm
import dev.xj16.pocketscan.ui.ScanState
import dev.xj16.pocketscan.ui.ScanViewModel
import dev.xj16.pocketscan.ui.i18n.tr
import dev.xj16.pocketscan.ui.i18n.categoryName

/**
 * Post-scan review: shows the corrected scan image, the parsed fields as
 * editable text inputs (merchant, date, total, currency), a category picker,
 * and the raw OCR text. The user confirms and the receipt lands in the
 * SQLite ledger.
 */
@OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)
@Composable
fun ReviewScreen(
    viewModel: ScanViewModel,
    areas: List<AreaConfig>,
    queueLabel: String? = null,
    onSaved: () -> Unit,
    onDiscard: () -> Unit,
) {
    val scanState by viewModel.state.collectAsStateWithLifecycle()
    // The screen only renders while a review form is in flight. Once the user
    // saves or discards, the ViewModel flips state and navigation (driven by
    // the button callbacks) has already taken us back home.
    val form = (scanState as? ScanState.Review)?.form ?: return
    val context = LocalContext.current
    val existing by viewModel.existing.collectAsStateWithLifecycle()
    val duplicates = remember(existing, form.merchant, form.dateText, form.totalText, form.currency) {
        val minor = dev.xj16.pocketscan.util.LedgerTable.parseMinor(form.totalText)
        val day = dev.xj16.pocketscan.util.LedgerTable.parseDate(form.dateText)?.toEpochDay()
        if (minor == null) emptyList()
        else dev.xj16.pocketscan.data.DuplicateCheck.find(existing, form.merchant, day, minor, form.currency)
    }
    val tipTwins = remember(existing, form.merchant, form.dateText, form.totalText, form.currency) {
        val minor = dev.xj16.pocketscan.util.LedgerTable.parseMinor(form.totalText)
        val day = dev.xj16.pocketscan.util.LedgerTable.parseDate(form.dateText)?.toEpochDay()
        if (minor == null) emptyList()
        else dev.xj16.pocketscan.data.DuplicateCheck.tipVariants(existing, form.merchant, day, minor, form.currency)
    }
    var showBewirtungsDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Beleg prüfen", "Review receipt") + (queueLabel?.let { " – $it" } ?: "")) },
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
            ScanPreview(form)

            if (duplicates.isNotEmpty()) {
                androidx.compose.material3.Card(
                    Modifier.fillMaxWidth(),
                    colors = androidx.compose.material3.CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                    ),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            tr("Dieser Beleg ist vermutlich schon gespeichert", "This receipt is probably already saved"),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        duplicates.take(3).forEach { d ->
                            Text(
                                "${d.merchant} · " +
                                    java.time.LocalDate.ofEpochDay(dev.xj16.pocketscan.data.DashboardLogic.effectiveDay(d)) +
                                    " · " + dev.xj16.pocketscan.ocr.ReceiptParser.formatMoney(d.totalMinor, d.currency),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
            }

            if (duplicates.isEmpty() && tipTwins.isNotEmpty()) {
                androidx.compose.material3.Card(
                    Modifier.fillMaxWidth(),
                    colors = androidx.compose.material3.CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    ),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            tr("Gleicher Händler am selben Tag, anderer Betrag – Trinkgeld?", "Same merchant, same day, different amount – tip?"),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        tipTwins.take(3).forEach { d ->
                            Text(
                                "${d.merchant} · " + dev.xj16.pocketscan.ocr.ReceiptParser.formatMoney(d.totalMinor, d.currency),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                    }
                }
            }

            if (!form.edgesDetected) {
                Text(
                    text = tr("Belegkanten nicht gefunden – ganzes Bild verwendet.", "Couldn't find document edges — used the full frame."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            OutlinedTextField(
                value = form.merchant,
                onValueChange = { v -> viewModel.updateForm { it.copy(merchant = v) } },
                label = { Text(tr("Händler", "Merchant")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = form.dateText,
                onValueChange = { v -> viewModel.updateForm { it.copy(dateText = v) } },
                label = { Text(tr("Datum (JJJJ-MM-TT)", "Date (YYYY-MM-DD)")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = form.totalText,
                    onValueChange = { v -> viewModel.updateForm { it.copy(totalText = v) } },
                    label = { Text(tr("Betrag", "Total")) },
                    singleLine = true,
                    modifier = Modifier.weight(2f),
                )
                OutlinedTextField(
                    value = form.currency,
                    onValueChange = { v -> viewModel.updateForm { it.copy(currency = v) } },
                    label = { Text(tr("Währ.", "Cur.")) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
            val areaNames = areas.map { it.name }.let { if (form.area in it) it else listOf(form.area) + it }
            val current = areas.firstOrNull { it.name == form.area }
            ChoiceDropdown(
                label = tr("Bereich", "Area"),
                selected = form.area,
                options = areaNames,
                onSelected = viewModel::selectArea,
            )
            ChoiceDropdown(
                label = tr("Kategorie", "Category"),
                selected = form.category,
                options = (current?.categories ?: emptyList()).let { if (form.category in it) it else listOf(form.category) + it },
                onSelected = { v -> viewModel.updateForm { it.copy(category = v) } },
            )
            ChoiceDropdown(
                label = tr("Bezahlt mit", "Paid with"),
                selected = form.payment,
                options = current?.payments ?: emptyList(),
                onSelected = { v -> viewModel.updateForm { it.copy(payment = v) } },
            )

            if (form.category in AreaDefaults.DINING_CATEGORIES) {
                if (BewirtungsSettings.isComplete(context)) {
                    OutlinedButton(
                        onClick = { showBewirtungsDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            if (form.bewirtungsbelegEnabled) {
                                tr("Bewirtungsbeleg bearbeiten ✓", "Edit hospitality receipt ✓")
                            } else {
                                tr("+ Bewirtungsbeleg", "+ Hospitality receipt")
                            },
                        )
                    }
                } else {
                    Text(
                        text = tr("Für einen Bewirtungsbeleg zuerst unter Einstellungen Name & Unterschrift hinterlegen.", "For a hospitality receipt, first save your name & signature in Settings."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            RawTextCard(form.rawText)

            Spacer(Modifier.height(4.dp))
            Button(
                onClick = { if (viewModel.save(context)) onSaved() },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    if (duplicates.isEmpty()) tr("Im Journal speichern", "Save to ledger")
                    else tr("Trotzdem speichern", "Save anyway"),
                )
            }
            OutlinedButton(
                onClick = { viewModel.discard(); onDiscard() },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    if (duplicates.isEmpty()) tr("Verwerfen", "Discard")
                    else tr("Überspringen (schon vorhanden)", "Skip (already saved)"),
                )
            }
        }
    }

    if (showBewirtungsDialog) {
        var ort by remember { mutableStateOf(form.bewirtungsOrt) }
        var personen by remember { mutableStateOf(form.bewirtungsPersonen) }
        var anlass by remember { mutableStateOf(form.bewirtungsAnlass) }
        var trinkgeld by remember { mutableStateOf(form.tipText) }

        AlertDialog(
            onDismissRequest = { showBewirtungsDialog = false },
            title = { Text(tr("Bewirtungsbeleg", "Hospitality receipt")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = ort,
                        onValueChange = { ort = it },
                        label = { Text(tr("Ort der Bewirtung", "Place of hospitality")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = personen,
                        onValueChange = { personen = it },
                        label = { Text(tr("Bewirtete Personen (Komma-getrennt)", "Guests (comma-separated)")) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = anlass,
                        onValueChange = { anlass = it },
                        label = { Text(tr("Anlass der Bewirtung *", "Occasion of hospitality *")) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = trinkgeld,
                        onValueChange = { trinkgeld = it },
                        label = { Text(tr("Trinkgeld", "Tip")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (anlass.isBlank()) {
                        Text(
                            text = tr("Anlass ist Pflicht, sonst steuerlich nicht absetzbar.", "The occasion is mandatory, otherwise it is not tax-deductible."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateForm {
                            it.copy(
                                bewirtungsOrt = ort,
                                bewirtungsPersonen = personen,
                                bewirtungsAnlass = anlass,
                                tipText = trinkgeld,
                                bewirtungsbelegEnabled = true,
                            )
                        }
                        showBewirtungsDialog = false
                    },
                    enabled = anlass.isNotBlank(),
                ) { Text(tr("Übernehmen", "Apply")) }
            },
            dismissButton = {
                OutlinedButton(onClick = { showBewirtungsDialog = false }) { Text(tr("Abbrechen", "Cancel")) }
            },
        )
    }
}

/**
 * Auswahlfeld (Bereich, Kategorie, Bezahlart). Gebaut aus Box + DropdownMenu
 * statt ExposedDropdownMenuBox, dessen Hilfs-APIs je nach Material3-Version
 * abweichen. Mit [emptyLabel] gibt es zusätzlich einen "leer"-Eintrag.
 */
@Composable
internal fun ChoiceDropdown(
    label: String,
    selected: String,
    options: List<String>,
    onSelected: (String) -> Unit,
    emptyLabel: String? = null,
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = if (selected.isBlank()) emptyLabel.orEmpty() else categoryName(selected),
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { Text("▾", style = MaterialTheme.typography.titleMedium) },
            modifier = Modifier.fillMaxWidth(),
        )
        // A read-only OutlinedTextField has no click callback of its own, so an
        // invisible layer on top of it opens the menu on tap.
        Spacer(
            modifier = Modifier
                .matchParentSize()
                .clickable { expanded = true },
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            if (emptyLabel != null) {
                DropdownMenuItem(
                    text = { Text(emptyLabel) },
                    onClick = { onSelected(""); expanded = false },
                )
            }
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(categoryName(option)) },
                    onClick = { onSelected(option); expanded = false },
                )
            }
        }
    }
}

@Composable
private fun ScanPreview(form: ReviewForm) {
    val bitmap = remember(form.imagePath) {
        form.imagePath?.let { runCatching { BitmapFactory.decodeFile(it) }.getOrNull() }
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = tr("Gescannter Beleg", "Scanned receipt"),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 280.dp),
        )
    }
}

@Composable
private fun RawTextCard(rawText: String) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(tr("Erkannter Text", "Recognized text"), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(8.dp))
            Text(
                text = rawText.ifBlank { tr("(kein Text erkannt)", "(no text recognized)") },
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.heightIn(max = 160.dp).verticalScroll(rememberScrollState()),
            )
        }
    }
}