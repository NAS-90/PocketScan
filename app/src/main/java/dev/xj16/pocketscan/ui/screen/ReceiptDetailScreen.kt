@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.xj16.pocketscan.ui.screen

import android.content.Intent
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.xj16.pocketscan.data.ReceiptEntity
import dev.xj16.pocketscan.ocr.ReceiptParser
import dev.xj16.pocketscan.ui.ReceiptDetailViewModel
import java.time.LocalDate
import dev.xj16.pocketscan.ui.i18n.tr
import dev.xj16.pocketscan.ui.i18n.categoryName
import dev.xj16.pocketscan.ui.i18n.LocalAppLanguage
import dev.xj16.pocketscan.ui.i18n.AppLanguage
import dev.xj16.pocketscan.ui.i18n.pick

/**
 * The destination for a home-list tap. Shows the perspective-corrected scan,
 * the parsed fields, and the stored raw OCR text, with share + delete actions.
 * Fills the long-missing `onReceiptClick` gap: scans were saved and navigated
 * to, but never actually displayed.
 */
@Composable
fun ReceiptDetailScreen(
    viewModel: ReceiptDetailViewModel,
    onBack: () -> Unit,
    onEdit: () -> Unit = {},
) {
    val receipt by viewModel.receipt.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    val lang = LocalAppLanguage.current
    val shareTitle = tr("Beleg teilen", "Share receipt")

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Beleg", "Receipt")) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Zurück", "Back"))
                    }
                },
                actions = {
                    val current = receipt
                    if (current != null) {
                        IconButton(onClick = {
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText(current, lang))
                            }
                            context.startActivity(Intent.createChooser(intent, shareTitle))
                        }) {
                            Icon(Icons.Filled.Share, contentDescription = tr("Teilen", "Share"))
                        }
                        IconButton(onClick = onEdit) {
                            Icon(Icons.Filled.Edit, contentDescription = tr("Bearbeiten", "Edit"))
                        }
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = tr("Löschen", "Delete"))
                        }
                    }
                },
            )
        },
    ) { padding ->
        val current = receipt
        if (current == null) {
            // Either still loading, or the receipt was just deleted.
            Spacer(Modifier.padding(padding))
            return@Scaffold
        }

        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ScanImage(current.imagePath)

            Card(
                Modifier.fillMaxWidth(),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = current.merchant,
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(
                        text = ReceiptParser.formatMoney(current.totalMinor, current.currency),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    FieldRow(
                        tr("Datum", "Date"),
                        current.purchaseEpochDay
                            ?.let { LocalDate.ofEpochDay(it).toString() }
                            ?: tr("Nicht erkannt", "Not detected"),
                    )
                    FieldRow(tr("Bereich", "Area"), current.area)
                    FieldRow(tr("Kategorie", "Category"), categoryName(current.category))
                    FieldRow(
                        tr("Bezahlt mit", "Paid with"),
                        current.payment.ifBlank { tr("offen", "not set") },
                    )
                    FieldRow(tr("Währung", "Currency"), current.currency)
                }
            }

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(tr("Erkannter Text", "Recognized text"), style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = current.rawText.ifBlank { tr("(kein Text erkannt)", "(no text recognized)") },
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState()),
                    )
                }
            }

            OutlinedButton(
                onClick = { confirmDelete = true },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(tr("Beleg löschen", "Delete receipt")) }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(tr("Diesen Beleg löschen?", "Delete this receipt?")) },
            text = { Text(tr("Das Scan-Bild und die Daten werden dauerhaft von diesem Gerät entfernt.", "The scan image and its data will be permanently removed from this device.")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    // PDF in Dokumente/Belege bleibt liegen, soll aber nicht wieder eingelesen werden.
                    receipt?.let { dev.xj16.pocketscan.util.StoredPdfs.ignoreFor(context, it) }
                    viewModel.delete(onDone = onBack)
                }) { Text(tr("Löschen", "Delete")) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(tr("Abbrechen", "Cancel")) }
            },
        )
    }
}

@Composable
private fun FieldRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(text = value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ScanImage(imagePath: String?) {
    val bitmap = remember(imagePath) {
        imagePath?.let { runCatching { BitmapFactory.decodeFile(it) }.getOrNull() }
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = tr("Gescannter Beleg", "Scanned receipt"),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp),
        )
    }
}

private fun shareText(r: ReceiptEntity, lang: AppLanguage): String {
    val date = r.purchaseEpochDay?.let { LocalDate.ofEpochDay(it).toString() } ?: "–"
    return buildString {
        appendLine(r.merchant)
        appendLine("${lang.pick("Betrag", "Total")}: ${ReceiptParser.formatMoney(r.totalMinor, r.currency)}")
        appendLine("${lang.pick("Datum", "Date")}: $date")
        appendLine("${lang.pick("Kategorie", "Category")}: ${r.category}")
        append(lang.pick("— geteilt aus PocketScan", "— shared from PocketScan"))
    }
}
