@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.xj16.pocketscan.ui.screen

import android.widget.Toast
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
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.xj16.pocketscan.data.AreaConfig
import dev.xj16.pocketscan.data.ReceiptEntity
import dev.xj16.pocketscan.data.ReceiptRepository
import dev.xj16.pocketscan.ui.i18n.tr
import dev.xj16.pocketscan.util.LedgerTable
import dev.xj16.pocketscan.util.ReceiptEditor
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale

/**
 * Nachträgliches Bearbeiten eines gespeicherten Belegs: Händler, Datum, Bereich,
 * Kategorie, Bezahlart, Währung und Betrag. Beim Speichern wird die Zeile im
 * Journal überschrieben (Excel/CSV entstehen immer aus dem Journal) und das PDF
 * unter Dokumente/Belege unter dem neuen Namen/Ordner abgelegt; das alte
 * (falsche) PDF wird entfernt.
 */
@Composable
fun EditReceiptScreen(
    repo: ReceiptRepository,
    receiptId: Long,
    areas: List<AreaConfig>,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var original by remember { mutableStateOf<ReceiptEntity?>(null) }
    var loaded by remember { mutableStateOf(false) }

    var merchant by remember { mutableStateOf("") }
    var dateText by remember { mutableStateOf("") }
    var totalText by remember { mutableStateOf("") }
    var currency by remember { mutableStateOf("") }
    var area by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("") }
    var payment by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(receiptId) {
        val r = repo.get(receiptId)
        original = r
        if (r != null) {
            merchant = r.merchant
            dateText = r.purchaseEpochDay?.let { LocalDate.ofEpochDay(it).toString() } ?: ""
            totalText = String.format(Locale.GERMAN, "%.2f", r.totalMinor / 100.0)
            currency = r.currency
            area = r.area
            category = r.category
            payment = r.payment
        }
        loaded = true
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Beleg bearbeiten", "Edit receipt")) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Zurück", "Back"))
                    }
                },
            )
        },
    ) { padding ->
        val orig = original
        if (orig == null) {
            if (loaded) {
                Text(
                    tr("Beleg nicht gefunden.", "Receipt not found."),
                    modifier = Modifier.padding(padding).padding(16.dp),
                )
            }
            return@Scaffold
        }
        val eMerchant = tr("Bitte einen Händler eingeben.", "Please enter a merchant.")
        val eAmount = tr("Betrag nicht lesbar.", "Amount not readable.")
        val eDate = tr("Datum nicht lesbar (JJJJ-MM-TT).", "Date not readable (YYYY-MM-DD).")
        val eCur = tr("Bitte eine Währung angeben.", "Please enter a currency.")
        val mReplaced = tr("Gespeichert, PDF ersetzt.", "Saved, PDF replaced.")
        val mCreated = tr("Gespeichert, PDF neu angelegt.", "Saved, PDF created.")
        val mSaved = tr("Gespeichert.", "Saved.")
        val mKept = tr(
            "Gespeichert. Das alte PDF konnte nicht gelöscht werden – bitte im Dateimanager entfernen.",
            "Saved. The old PDF could not be deleted – please remove it in your file manager.",
        )

        val areaNames = areas.map { it.name }.let { if (area in it) it else listOf(area) + it }
        val current = areas.firstOrNull { it.name == area }
        val categories = (current?.categories ?: emptyList()).let { if (category in it) it else listOf(category) + it }
        val payments = (current?.payments ?: emptyList()).let { if (payment.isBlank() || payment in it) it else listOf(payment) + it }

        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = merchant,
                onValueChange = { merchant = it },
                label = { Text(tr("Händler", "Merchant")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = dateText,
                onValueChange = { dateText = it },
                label = { Text(tr("Datum (JJJJ-MM-TT)", "Date (YYYY-MM-DD)")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = totalText,
                    onValueChange = { totalText = it },
                    label = { Text(tr("Betrag", "Total")) },
                    singleLine = true,
                    modifier = Modifier.weight(2f),
                )
                OutlinedTextField(
                    value = currency,
                    onValueChange = { currency = it.uppercase().take(3) },
                    label = { Text(tr("Währ.", "Cur.")) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
            ChoiceDropdown(
                label = tr("Bereich", "Area"),
                selected = area,
                options = areaNames,
                onSelected = { v ->
                    if (v != area) {
                        area = v
                        val cfg = areas.firstOrNull { it.name == v }
                        // Kategorie/Bezahlart gehören zum Bereich: bei Wechsel sinnvoll vorbelegen.
                        if (cfg != null) {
                            if (category !in cfg.categories) category = cfg.categories.firstOrNull() ?: category
                            if (payment !in cfg.payments) payment = cfg.payments.firstOrNull() ?: ""
                        }
                    }
                },
            )
            ChoiceDropdown(
                label = tr("Kategorie", "Category"),
                selected = category,
                options = categories,
                onSelected = { category = it },
            )
            ChoiceDropdown(
                label = tr("Bezahlt mit", "Paid with"),
                selected = payment,
                options = payments,
                onSelected = { payment = it },
            )

            error?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            Text(
                tr(
                    "Beim Speichern wird die Zeile im Journal (und damit in der Excel-Liste) korrigiert. Das PDF wird unter dem neuen Namen/Ordner abgelegt und das alte entfernt.",
                    "Saving corrects the ledger row (and so the Excel list). The PDF is stored under the new name/folder and the old one is removed.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Button(
                enabled = !saving,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val minor = LedgerTable.parseMinor(totalText)
                    val day: Long? = if (dateText.isBlank()) null else LedgerTable.parseDate(dateText)?.toEpochDay()
                    when {
                        merchant.isBlank() -> error = eMerchant
                        minor == null -> error = eAmount
                        dateText.isNotBlank() && day == null ->
                            error = eDate
                        currency.isBlank() -> error = eCur
                        else -> {
                            error = null
                            saving = true
                            val updated = orig.copy(
                                merchant = merchant.trim(),
                                purchaseEpochDay = day,
                                totalMinor = minor,
                                currency = currency.trim(),
                                area = area,
                                category = category,
                                payment = payment,
                            )
                            scope.launch {
                                val out = ReceiptEditor.apply(context, repo, orig, updated)
                                val msg = when {
                                    out.hadOldPdf && out.pdfWritten && out.oldPdfRemoved ->
                                        mReplaced
                                    out.hadOldPdf && out.pdfWritten ->
                                        mKept
                                    out.pdfWritten -> mCreated
                                    else -> mSaved
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                onBack()
                            }
                        }
                    }
                },
            ) { Text(tr("Speichern", "Save")) }
            OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
                Text(tr("Abbrechen", "Cancel"))
            }
        }
    }
}
