@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package dev.xj16.pocketscan.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Backup
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import kotlinx.coroutines.launch
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.ImportExport
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.xj16.pocketscan.data.CurrencyTotal
import dev.xj16.pocketscan.data.HomeSort
import dev.xj16.pocketscan.data.ReceiptEntity
import dev.xj16.pocketscan.ml.SpendCategory
import dev.xj16.pocketscan.ocr.ReceiptParser
import dev.xj16.pocketscan.ui.HomeUiState
import dev.xj16.pocketscan.ui.HomeViewModel
import java.time.LocalDate
import dev.xj16.pocketscan.ui.i18n.tr
import dev.xj16.pocketscan.ui.i18n.categoryName

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onScanClick: () -> Unit,
    onImportClick: () -> Unit,
    onReceiptClick: (Long) -> Unit,
    onImportTableClick: () -> Unit = {},
    onExportTableClick: () -> Unit = {},
    onExportPdfClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onDashboardClick: () -> Unit = {},
    onImportFolderClick: () -> Unit = {},
    onBackupExportClick: () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val drawerState = androidx.compose.material3.rememberDrawerState(androidx.compose.material3.DrawerValue.Closed)
    val drawerScope = androidx.compose.runtime.rememberCoroutineScope()
    fun closeThen(action: () -> Unit) {
        drawerScope.launch { drawerState.close() }
        action()
    }
    androidx.activity.compose.BackHandler(enabled = drawerState.isOpen) { drawerScope.launch { drawerState.close() } }

    androidx.compose.material3.ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            AppDrawer(
                hasReceipts = state.count > 0,
                onDashboard = { closeThen(onDashboardClick) },
                onImportPhotos = { closeThen(onImportClick) },
                onImportTable = { closeThen(onImportTableClick) },
                onImportFolder = { closeThen(onImportFolderClick) },
                onExportTable = { closeThen(onExportTableClick) },
                onExportPdf = { closeThen(onExportPdfClick) },
                onBackup = { closeThen(onBackupExportClick) },
                onSettings = { closeThen(onSettingsClick) },
            )
        },
    ) {

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("PocketScan") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                navigationIcon = {
                    IconButton(onClick = { drawerScope.launch { drawerState.open() } }) {
                        Icon(
                            Icons.Filled.Menu,
                            contentDescription = tr("Menü", "Menu"),
                            tint = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onScanClick,
                icon = { Icon(Icons.Filled.CameraAlt, contentDescription = null) },
                text = { Text(tr("Scannen", "Scan")) },
            )
        },
    ) { padding ->
        val empty = state.receipts.isEmpty() && !state.isFiltering
        val variantIds = remember(state.receipts) { dev.xj16.pocketscan.data.DuplicateCheck.variantIds(state.receipts) }
        if (empty && !state.loading) {
            EmptyState(Modifier.padding(padding))
        } else {
            LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "summary") {
                    SummaryHeader(state)
                }
                item(key = "search") {
                    SearchAndFilters(
                        query = state.query,
                        categories = state.categories,
                        activeCategories = state.categoryFilters,
                        sort = state.sort,
                        onQueryChange = viewModel::onQueryChange,
                        onCategory = viewModel::onCategorySelected,
                        onSort = viewModel::onSortSelected,
                    )
                }
                if (state.receipts.isEmpty()) {
                    item(key = "no-results") { NoResults() }
                } else {
                    items(state.receipts, key = { it.id }) { receipt ->
                        ReceiptRow(
                            receipt = receipt,
                            maybeDuplicate = receipt.id in variantIds,
                            onClick = { onReceiptClick(receipt.id) },
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
            }
        }
    }

    }
}

@Composable
private fun AppDrawer(
    hasReceipts: Boolean,
    onDashboard: () -> Unit,
    onImportPhotos: () -> Unit,
    onImportTable: () -> Unit,
    onImportFolder: () -> Unit,
    onExportTable: () -> Unit,
    onExportPdf: () -> Unit,
    onBackup: () -> Unit,
    onSettings: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val info = remember { dev.xj16.pocketscan.util.AppInfo.version(context) }
    androidx.compose.material3.ModalDrawerSheet(modifier = Modifier.width(304.dp)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            // Kopf im Farbton der App
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primary)
                    .padding(start = 24.dp, end = 24.dp, top = 40.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    "PocketScan",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
                Text(
                    tr("Belege offline erfassen", "Capture receipts offline"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                )
            }
            Spacer(Modifier.height(8.dp))

            if (hasReceipts) {
                DrawerSection(tr("Auswertung", "Analysis"))
                DrawerItem(Icons.Filled.BarChart, "Dashboard", onDashboard)
            }

            DrawerSection(tr("Belege hinzufügen", "Add receipts"))
            DrawerItem(Icons.Filled.PhotoLibrary, tr("Fotos oder PDFs importieren", "Import photos or PDFs"), onImportPhotos)
            DrawerItem(Icons.Filled.FileUpload, tr("Tabelle oder Sicherung einlesen", "Import table or backup"), onImportTable)
            DrawerItem(Icons.Filled.Folder, tr("Belege-Ordner einlesen", "Read receipts folder"), onImportFolder)

            if (hasReceipts) {
                DrawerSection(tr("Exportieren", "Export"))
                DrawerItem(Icons.Filled.FileDownload, tr("Excel / CSV", "Excel / CSV"), onExportTable)
                DrawerItem(Icons.Filled.Folder, tr("Belege als PDF-ZIP", "Receipts as PDF ZIP"), onExportPdf)
                DrawerItem(Icons.Filled.Backup, tr("Komplettsicherung (ZIP)", "Full backup (ZIP)"), onBackup)
            }

            androidx.compose.material3.HorizontalDivider(Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            DrawerItem(Icons.Filled.Settings, tr("Einstellungen", "Settings"), onSettings)

            Spacer(Modifier.height(16.dp))
            Text(
                "${info.name} · ${dev.xj16.pocketscan.util.AppInfo.RELEASE_DATE}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 12.dp),
            )
        }
    }
}

@Composable
private fun DrawerSection(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
        modifier = Modifier.padding(start = 28.dp, end = 24.dp, top = 14.dp, bottom = 4.dp),
    )
}

@Composable
private fun DrawerItem(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    androidx.compose.material3.NavigationDrawerItem(
        icon = { Icon(icon, contentDescription = null) },
        label = { Text(label) },
        selected = false,
        onClick = onClick,
        modifier = Modifier.padding(horizontal = 12.dp),
    )
}

@Composable
private fun SummaryHeader(state: HomeUiState) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(
                text = tr("Erfasste Summe", "Tracked total"),
                style = MaterialTheme.typography.labelMedium,
            )
            Spacer(Modifier.height(6.dp))
            CurrencyTotalsRow(state.currencyTotals)
            Spacer(Modifier.height(6.dp))
            Text(
                text = tr(
                    "${state.count} ${if (state.count == 1) "Beleg" else "Belege"} im Journal",
                    "${state.count} receipt${if (state.count == 1) "" else "s"} in your ledger",
                ),
                style = MaterialTheme.typography.bodyMedium,
            )

            if (state.categorySlices.isNotEmpty() && state.chartCurrency != null) {
                Spacer(Modifier.height(18.dp))
                Text(
                    text = tr("Ausgaben nach Kategorie", "Spending by category"),
                    style = MaterialTheme.typography.labelMedium,
                )
                Spacer(Modifier.height(10.dp))
                SpendingDonut(
                    slices = state.categorySlices,
                    currency = state.chartCurrency,
                )
            }
        }
    }
}

/**
 * Honest per-currency totals: `$142.10 · ₺980.00`. Falls back to a single zero
 * when the ledger is empty. Replaces the old bug where every currency was
 * summed into one meaningless USD number.
 */
@Composable
private fun CurrencyTotalsRow(totals: List<CurrencyTotal>) {
    if (totals.isEmpty()) {
        Text(
            text = ReceiptParser.formatMoney(0, "USD"),
            style = MaterialTheme.typography.headlineMedium,
        )
        return
    }
    val label = totals.joinToString("   ·   ") { t ->
        ReceiptParser.formatMoney(t.totalMinor, t.currency)
    }
    Text(
        text = label,
        style = MaterialTheme.typography.headlineMedium,
    )
}

@Composable
private fun SearchAndFilters(
    query: String,
    categories: List<String>,
    activeCategories: Set<String>,
    sort: HomeSort,
    onQueryChange: (String) -> Unit,
    onCategory: (String?) -> Unit,
    onSort: (HomeSort) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Filled.Clear, contentDescription = tr("Suche löschen", "Clear search"))
                    }
                }
            },
            placeholder = { Text(tr("Händler oder Belegtext suchen", "Search merchant or receipt text")) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CategoryFilterDropdown(
                categories = categories,
                selected = activeCategories,
                onToggle = { onCategory(it) },
                onClear = { onCategory(null) },
                modifier = Modifier.weight(1f),
            )
            SortDropdown(sort = sort, onSort = onSort, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun sortLabel(sort: HomeSort, short: Boolean): String = when (sort) {
    HomeSort.DATE_DESC -> if (short) tr("Neueste", "Newest") else tr("Datum · neueste zuerst", "Date · newest first")
    HomeSort.DATE_ASC -> if (short) tr("Älteste", "Oldest") else tr("Datum · älteste zuerst", "Date · oldest first")
    HomeSort.AMOUNT_DESC -> if (short) tr("Betrag ↓", "Amount ↓") else tr("Betrag · höchster zuerst", "Amount · highest first")
    HomeSort.AMOUNT_ASC -> if (short) tr("Betrag ↑", "Amount ↑") else tr("Betrag · niedrigster zuerst", "Amount · lowest first")
    HomeSort.MERCHANT -> if (short) tr("Händler A–Z", "Merchant A–Z") else tr("Händler A–Z", "Merchant A–Z")
}

/** Sortierung der Belegliste; Standard: Datum, neueste Belege oben. */
@Composable
private fun SortDropdown(sort: HomeSort, onSort: (HomeSort) -> Unit, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.SwapVert, contentDescription = null)
            Spacer(Modifier.width(4.dp))
            Text(sortLabel(sort, short = true) + "  ▾", maxLines = 1)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            HomeSort.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(sortLabel(option, short = false)) },
                    leadingIcon = { if (option == sort) Icon(Icons.Filled.Check, contentDescription = null) },
                    onClick = { expanded = false; onSort(option) },
                )
            }
        }
    }
}

@Composable
private fun ReceiptRow(receipt: ReceiptEntity, onClick: () -> Unit, modifier: Modifier = Modifier, maybeDuplicate: Boolean = false) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            Modifier.padding(16.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = receipt.merchant,
                    style = MaterialTheme.typography.titleMedium,
                )
                val dateLabel = receipt.purchaseEpochDay
                    ?.let { LocalDate.ofEpochDay(it).toString() }
                    ?: tr("Kein Datum", "No date")
                Text(
                    text = "$dateLabel · ${receipt.area} · ${categoryName(receipt.category)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            Spacer(Modifier.width(8.dp))
            val hasPdf = remember(receipt.imagePath) { dev.xj16.pocketscan.util.StoredPdfs.hasScan(receipt) }
            if (maybeDuplicate) {
                Icon(
                    Icons.Filled.ContentCopy,
                    contentDescription = tr("Mögliches Duplikat", "Possible duplicate"),
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.tertiary,
                )
                Spacer(Modifier.width(8.dp))
            }
            Icon(
                Icons.Filled.PictureAsPdf,
                contentDescription = if (hasPdf) tr("PDF zugeordnet", "PDF linked") else tr("Kein PDF zugeordnet", "No PDF linked"),
                modifier = Modifier.size(20.dp),
                tint = if (hasPdf) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = (if (receipt.plus == "Einnahme") "+ " else "") +
                    ReceiptParser.formatMoney(receipt.totalMinor, receipt.currency),
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@Composable
private fun NoResults() {
    Box(
        Modifier.fillMaxWidth().padding(vertical = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = tr("Keine Belege zur Suche gefunden.", "No receipts match your search."),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EmptyState(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Filled.CameraAlt,
                contentDescription = null,
                modifier = Modifier.height(64.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = tr("Noch keine Belege.\nTippe auf Scannen, um den ersten zu erfassen.", "No receipts yet.\nTap Scan to capture your first one."),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}
