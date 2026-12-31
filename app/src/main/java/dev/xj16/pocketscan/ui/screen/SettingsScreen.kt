package dev.xj16.pocketscan.ui.screen

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.xj16.pocketscan.ui.SettingsViewModel
import dev.xj16.pocketscan.ui.theme.AppTheme
import dev.xj16.pocketscan.ui.i18n.tr
import dev.xj16.pocketscan.ui.i18n.AppLanguage

/**
 * One-time "Bewirtungsbeleg" master data: the host's own name and a saved
 * signature image, both stamped onto every generated Bewirtungsbeleg so they
 * never have to be re-entered per receipt.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onPickSignature: () -> Unit,
    onOpenAreas: () -> Unit,
    onBack: () -> Unit,
    /** Anzeigename des verknüpften Belege-Ordners; null = noch keiner gewählt. */
    pdfFolderLabel: String? = null,
    onPickPdfFolder: () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(
        topBar = { TopAppBar(title = { Text(tr("Einstellungen", "Settings")) }) },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SectionTitle(tr("Allgemein", "General"))

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(tr("Sprache", "Language"), style = MaterialTheme.typography.labelLarge)
                    LanguagePicker(
                        selected = state.language,
                        onSelect = viewModel::onLanguageSelected,
                    )
                }
            }

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(tr("Design", "Theme"), style = MaterialTheme.typography.labelLarge)
                    ThemePicker(
                        selected = state.selectedTheme,
                        onSelect = viewModel::onThemeSelected,
                    )
                }
            }

            SectionTitle(tr("Belege & Daten", "Receipts & data"))

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("Bereiche & Kategorien", "Areas & categories"), style = MaterialTheme.typography.labelLarge)
                    OutlinedButton(onClick = onOpenAreas, modifier = Modifier.fillMaxWidth()) {
                        Text(tr("Bereiche verwalten", "Manage areas"))
                    }
                }
            }

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("Belege-Ordner (PDFs)", "Receipts folder (PDFs)"), style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = if (pdfFolderLabel != null) {
                            tr("Verknüpft: ", "Linked: ") + pdfFolderLabel.ifBlank { "/" }
                        } else {
                            tr("Einmal Documents/Belege wählen.", "Choose Documents/Belege once.")
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedButton(onClick = onPickPdfFolder, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            if (pdfFolderLabel == null) tr("Ordner wählen", "Choose folder")
                            else tr("Ordner ändern / jetzt abgleichen", "Change folder / sync now"),
                        )
                    }
                }
            }

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(tr("Speicherort der Belege", "Where receipts are saved"), style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = tr(
                            "Documents/Belege/<Bereich>/<Jahr>/<Kategorie>/",
                            "Documents/Belege/<area>/<year>/<category>/",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            SectionTitle(tr("Bewirtungsbeleg", "Hospitality receipt"))

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = state.hostName,
                        onValueChange = viewModel::onNameChanged,
                        label = { Text(tr("Bewirtende Person (dein Name)", "Host (your name)")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(tr("Unterschrift", "Signature"), style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = tr(
                            "Wird bei der automatischen Erstellung des Bewirtungsbelegs benötigt.",
                            "Required for the automatic creation of the hospitality receipt.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    SignaturePreview(state.signaturePath)
                    OutlinedButton(onClick = onPickSignature, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            if (state.signaturePath == null) {
                                tr("Unterschrift auswählen", "Choose signature")
                            } else {
                                tr("Unterschrift ändern", "Change signature")
                            },
                        )
                    }
                }
            }

            SectionTitle(tr("Info", "About"))

            Card(Modifier.fillMaxWidth()) {
                val context = androidx.compose.ui.platform.LocalContext.current
                val info = remember { dev.xj16.pocketscan.util.AppInfo.version(context) }
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    InfoRow(tr("Version", "Version"), "${info.name} (Build ${info.code})")
                    InfoRow(tr("Datum", "Date"), dev.xj16.pocketscan.util.AppInfo.RELEASE_DATE)
                    InfoRow(tr("Entwickler", "Developer"), dev.xj16.pocketscan.util.AppInfo.AUTHOR)
                    OutlinedButton(
                        onClick = {
                            try {
                                context.startActivity(
                                    android.content.Intent(
                                        android.content.Intent.ACTION_VIEW,
                                        android.net.Uri.parse(dev.xj16.pocketscan.util.AppInfo.RELEASES_URL),
                                    ),
                                )
                            } catch (_: Throwable) {
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(tr("Auf Update prüfen (GitHub)", "Check for updates (GitHub)")) }
                }
            }

            Button(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
                Text(tr("Fertig", "Done"))
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

/** Hebt Auswahlzeilen dezent vom Karten-Hintergrund ab; die gewählte Zeile stärker. */
@Composable
private fun Modifier.choiceBox(selected: Boolean): Modifier {
    val scheme = MaterialTheme.colorScheme
    val bg = if (selected) scheme.primaryContainer.copy(alpha = 0.75f) else scheme.surfaceVariant.copy(alpha = 0.55f)
    return this.clip(RoundedCornerShape(12.dp)).background(bg)
}

@Composable
private fun LanguagePicker(selected: AppLanguage, onSelect: (AppLanguage) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AppLanguage.entries.forEach { language ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .choiceBox(language == selected)
                    .clickable { onSelect(language) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    language.displayName,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (language == selected) FontWeight.SemiBold else FontWeight.Normal,
                    modifier = Modifier.weight(1f),
                )
                if (language == selected) {
                    Icon(Icons.Filled.Check, contentDescription = null)
                }
            }
        }
    }
}

@Composable
private fun ThemePicker(selected: AppTheme?, onSelect: (AppTheme) -> Unit) {
    var lightOpen by remember { mutableStateOf(false) }
    var darkOpen by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ThemeGroupHeader(
            title = tr("Hell", "Light"),
            active = selected?.takeIf { !it.isDark }?.displayName,
            open = lightOpen,
            onToggle = { lightOpen = !lightOpen },
        )
        if (lightOpen) {
            AppTheme.entries.filter { !it.isDark }.forEach { theme ->
                ThemeRow(theme, theme == selected, onSelect)
            }
        }
        ThemeGroupHeader(
            title = tr("Dunkel", "Dark"),
            active = selected?.takeIf { it.isDark }?.displayName,
            open = darkOpen,
            onToggle = { darkOpen = !darkOpen },
        )
        if (darkOpen) {
            AppTheme.entries.filter { it.isDark }.forEach { theme ->
                ThemeRow(theme, theme == selected, onSelect)
            }
        }
    }
}

@Composable
private fun ThemeGroupHeader(title: String, active: String?, open: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .choiceBox(active != null)
            .clickable(onClick = onToggle)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            if (active != null) {
                Text(
                    text = tr("Aktiv: ", "Active: ") + active,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Icon(
            if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
            contentDescription = null,
        )
    }
}

@Composable
private fun ThemeRow(theme: AppTheme, isSelected: Boolean, onSelect: (AppTheme) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .choiceBox(isSelected)
            .clickable { onSelect(theme) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(theme.swatch)
                .border(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                    shape = CircleShape,
                ),
        )
        Text(theme.displayName, style = MaterialTheme.typography.bodyLarge)
        if (isSelected) {
            Text("✓", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun SignaturePreview(path: String?) {
    if (path == null) {
        Text(
            text = tr("Noch keine Unterschrift hinterlegt.", "No signature saved yet."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val bitmap = remember(path) {
        runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = tr("Gespeicherte Unterschrift", "Saved signature"),
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth().heightIn(max = 120.dp),
        )
    }
}