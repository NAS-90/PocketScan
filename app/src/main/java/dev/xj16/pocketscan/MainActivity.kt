package dev.xj16.pocketscan

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dev.xj16.pocketscan.ui.HomeViewModel
import dev.xj16.pocketscan.ui.ReceiptDetailViewModel
import dev.xj16.pocketscan.ui.ScanViewModel
import dev.xj16.pocketscan.ui.SettingsViewModel
import dev.xj16.pocketscan.ui.screen.AreasScreen
import dev.xj16.pocketscan.ui.screen.HomeScreen
import dev.xj16.pocketscan.ui.screen.ReceiptDetailScreen
import dev.xj16.pocketscan.ui.screen.ReviewScreen
import dev.xj16.pocketscan.ui.screen.ScannerScreen
import dev.xj16.pocketscan.ui.screen.SettingsScreen
import dev.xj16.pocketscan.ui.theme.PocketScanTheme
import dev.xj16.pocketscan.util.ImageStore
import dev.xj16.pocketscan.util.PdfImporter
import dev.xj16.pocketscan.ui.DashboardViewModel
import dev.xj16.pocketscan.ui.screen.DashboardScreen
import dev.xj16.pocketscan.ui.screen.EditReceiptScreen
import dev.xj16.pocketscan.util.PdfLibrary
import dev.xj16.pocketscan.util.StoredPdfs
import dev.xj16.pocketscan.ui.screen.ExportScreen
import dev.xj16.pocketscan.util.ExportBundle
import dev.xj16.pocketscan.util.ExportRequest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.runtime.CompositionLocalProvider
import dev.xj16.pocketscan.data.BewirtungsSettings
import dev.xj16.pocketscan.ui.i18n.AppLanguage
import dev.xj16.pocketscan.ui.i18n.LocalAppLanguage
import dev.xj16.pocketscan.ui.i18n.pick

/**
 * Single-activity host. Wires the three destinations (home → scanner → review)
 * and a gallery-import path, all sharing a single [ScanViewModel] so a scan in
 * progress survives navigation between the scanner and the review screen.
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as PocketScanApp

        setContent {
            val settingsVm: SettingsViewModel = viewModel(
                factory = SettingsViewModel.Factory(app),
            )
            val settingsState by settingsVm.state.collectAsStateWithLifecycle()

            CompositionLocalProvider(LocalAppLanguage provides settingsState.language) {
            PocketScanTheme(appTheme = settingsState.selectedTheme) {
                val navController = rememberNavController()
                val context = LocalContext.current

                val homeVm: HomeViewModel = viewModel(
                    factory = HomeViewModel.Factory(app.repository),
                )
                val scanVm: ScanViewModel = viewModel(
                    factory = ScanViewModel.Factory(app.repository, app.areaStore),
                )

                // Stapel-Import: mehrere Fotos/PDFs wählen; sie werden nacheinander durch die
                // Offline-Erkennung geschickt und einzeln im Prüfbildschirm bestätigt.
                val importQueue = androidx.compose.runtime.remember { ArrayDeque<android.net.Uri>() }
                val queueTotal = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(0) }
                val queuePos = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(0) }
                val queueFailed = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(0) }

                fun clearQueue() { importQueue.clear(); queueTotal.value = 0; queuePos.value = 0; queueFailed.value = 0 }

                /** Lädt die nächste lesbare Datei der Warteschlange in die Erkennung; false = Schlange leer. */
                fun loadNext(): Boolean {
                    while (importQueue.isNotEmpty()) {
                        val uri = importQueue.removeFirst()
                        queuePos.value = queuePos.value + 1
                        val bmp = runCatching {
                            if (PdfImporter.isPdf(context, uri)) PdfImporter.renderFirstPage(context, uri)
                            else ImageStore.loadFromUri(context, uri)
                        }.getOrNull()
                        if (bmp != null) {
                            scanVm.onPhotoCaptured(context, bmp)
                            return true
                        }
                        queueFailed.value = queueFailed.value + 1
                    }
                    if (queueFailed.value > 0) {
                        Toast.makeText(
                            context,
                            if (settingsState.language == AppLanguage.DE) "${queueFailed.value} Datei(en) konnten nicht gelesen werden."
                            else "${queueFailed.value} file(s) could not be read.",
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                    clearQueue()
                    return false
                }

                val importLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenMultipleDocuments(),
                ) { uris ->
                    if (uris.isNotEmpty()) {
                        clearQueue()
                        scanVm.reset()
                        importQueue.addAll(uris)
                        queueTotal.value = uris.size
                        if (loadNext()) navController.navigate(Route.REVIEW)
                    }
                }

                // Eigene Export-Tabelle (xlsx/CSV) wieder einlesen, z. B. nach einem APK-Update.
                val tableImportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument(),
                ) { uri -> if (uri != null) importTable(context, app, uri) }

                // Belege-Ordner (z. B. Dokumente/Belege) einlesen: fehlende PDFs werden als Belege
                // angelegt, vorhandene Belege ohne Scan bekommen ihr PDF als Bild zurück.
                val folderLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocumentTree(),
                ) { uri -> if (uri != null) importPdfFolder(context, app, uri) }

                // Einmalig nach dem Start der neuen Version: PDFs unter Dokumente/Belege automatisch einlesen.
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    autoScanPdfs(context, app)
                    autoRelink(context, app)
                }

                // Picks an image from the gallery and stores it as the
                // Bewirtungsbeleg signature stamp.
                val signaturePickerLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.GetContent(),
                ) { uri ->
                    if (uri != null) {
                        val bmp = ImageStore.loadFromUri(context, uri)
                        if (bmp != null) {
                            settingsVm.onSignaturePicked(bmp)
                        }
                    }
                }

                // Komplettsicherung: PDFs auch wieder in Dokumente/Belege ablegen?
                pendingBackup.value?.let { zip ->
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { pendingBackup.value = null },
                        title = { androidx.compose.material3.Text(settingsState.language.pick("Sicherung wiederherstellen", "Restore backup")) },
                        text = {
                            androidx.compose.material3.Text(
                                settingsState.language.pick(
                                    "Einträge und Belegbilder werden übernommen (bereits vorhandene Einträge werden übersprungen). Sollen die PDFs auch wieder in Dokumente/Belege abgelegt werden? Wähle „Nein“, wenn sie dort noch liegen – sonst entstehen Kopien.",
                                    "Entries and receipt images are restored (existing entries are skipped). Also put the PDFs back into Documents/Belege? Choose “No” if they are still there – otherwise copies are created.",
                                ),
                            )
                        },
                        confirmButton = {
                            androidx.compose.material3.TextButton(onClick = {
                                pendingBackup.value = null
                                restoreBackup(context, app, zip, writePdfs = true)
                            }) { androidx.compose.material3.Text(settingsState.language.pick("Ja, PDFs ablegen", "Yes, store PDFs")) }
                        },
                        dismissButton = {
                            androidx.compose.material3.TextButton(onClick = {
                                pendingBackup.value = null
                                restoreBackup(context, app, zip, writePdfs = false)
                            }) { androidx.compose.material3.Text(settingsState.language.pick("Nein", "No")) }
                        },
                    )
                }

                // Nach dem Tabellen-Import: Einträge ohne PDF-Verknüpfung -> Ordner wählen anbieten.
                if (relinkOffer.value > 0) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { relinkOffer.value = 0 },
                        title = { androidx.compose.material3.Text(settingsState.language.pick("PDFs verknüpfen", "Link PDFs")) },
                        text = {
                            androidx.compose.material3.Text(
                                settingsState.language.pick(
                                    "${relinkOffer.value} Einträge haben noch keine Verknüpfung zu ihrem PDF. Wähle jetzt den Ordner mit den PDFs (z. B. Dokumente/Belege), dann werden sie automatisch zugeordnet.",
                                    "${relinkOffer.value} entries are not linked to their PDF yet. Pick the folder with the PDFs (e.g. Documents/Belege) and they will be matched automatically.",
                                ),
                            )
                        },
                        confirmButton = {
                            androidx.compose.material3.TextButton(onClick = {
                                relinkOffer.value = 0
                                folderLauncher.launch(null)
                            }) { androidx.compose.material3.Text(settingsState.language.pick("Ordner wählen", "Choose folder")) }
                        },
                        dismissButton = {
                            androidx.compose.material3.TextButton(onClick = { relinkOffer.value = 0 }) {
                                androidx.compose.material3.Text(settingsState.language.pick("Später", "Later"))
                            }
                        },
                    )
                }

                NavHost(navController = navController, startDestination = Route.HOME) {
                    composable(Route.HOME) {
                        HomeScreen(
                            viewModel = homeVm,
                            onScanClick = {
                                clearQueue()
                                scanVm.reset()
                                navController.navigate(Route.SCANNER)
                            },
                            onImportClick = {
                                scanVm.reset()
                                importLauncher.launch(arrayOf("image/*", "application/pdf"))
                            },
                            onReceiptClick = { id ->
                                navController.navigate("${Route.DETAIL}/$id")
                            },
                            onExportTableClick = { navController.navigate("${Route.EXPORT}/table") },
                            onExportPdfClick = { navController.navigate("${Route.EXPORT}/pdf") },
                            onImportTableClick = {
                                tableImportLauncher.launch(
                                    arrayOf(
                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                        "text/csv", "text/comma-separated-values", "application/csv",
                                        "text/plain", "application/zip", "application/x-zip-compressed", "application/octet-stream",
                                    ),
                                )
                            },
                            onSettingsClick = { navController.navigate(Route.SETTINGS) },
                            onDashboardClick = { navController.navigate(Route.DASHBOARD) },
                            onImportFolderClick = { folderLauncher.launch(null) },
                            onBackupExportClick = { navController.navigate("${Route.EXPORT}/backup") },
                        )
                    }
                    composable(
                        route = "${Route.DETAIL}/{receiptId}",
                        arguments = listOf(navArgument("receiptId") { type = NavType.LongType }),
                    ) { backStackEntry ->
                        val receiptId = backStackEntry.arguments?.getLong("receiptId") ?: -1L
                        val detailVm: ReceiptDetailViewModel = viewModel(
                            factory = ReceiptDetailViewModel.Factory(app.repository, receiptId),
                        )
                        ReceiptDetailScreen(
                            viewModel = detailVm,
                            onBack = { navController.popBackStack() },
                            onEdit = { navController.navigate("${Route.EDIT}/$receiptId") },
                        )
                    }
                    composable(
                        route = "${Route.EDIT}/{receiptId}",
                        arguments = listOf(navArgument("receiptId") { type = NavType.LongType }),
                    ) { backStackEntry ->
                        val receiptId = backStackEntry.arguments?.getLong("receiptId") ?: -1L
                        val areaList by app.areaStore.areas.collectAsStateWithLifecycle()
                        EditReceiptScreen(
                            repo = app.repository,
                            receiptId = receiptId,
                            areas = areaList,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(Route.SCANNER) {
                        ScannerScreen(
                            viewModel = scanVm,
                            onReviewReady = {
                                navController.navigate(Route.REVIEW) {
                                    popUpTo(Route.SCANNER) { inclusive = true }
                                }
                            },
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(Route.REVIEW) {
                        val areaList by app.areaStore.areas.collectAsStateWithLifecycle()
                        // Zurück mitten im Stapel: Rest der Warteschlange verwerfen.
                        androidx.activity.compose.BackHandler(enabled = queueTotal.value > 1) {
                            clearQueue()
                            scanVm.discard()
                            navController.popBackStack(Route.HOME, inclusive = false)
                        }
                        ReviewScreen(
                            viewModel = scanVm,
                            areas = areaList,
                            queueLabel = if (queueTotal.value > 1) {
                                if (settingsState.language == AppLanguage.DE) "Beleg ${queuePos.value} von ${queueTotal.value}"
                                else "Receipt ${queuePos.value} of ${queueTotal.value}"
                            } else null,
                            onSaved = {
                                scanVm.reset()
                                if (!loadNext()) navController.popBackStack(Route.HOME, inclusive = false)
                            },
                            onDiscard = {
                                if (!loadNext()) navController.popBackStack(Route.HOME, inclusive = false)
                            },
                        )
                    }
                    composable(Route.SETTINGS) {
                        SettingsScreen(
                            viewModel = settingsVm,
                            onPickSignature = { signaturePickerLauncher.launch("image/*") },
                            onOpenAreas = { navController.navigate(Route.AREAS) },
                            onBack = { navController.popBackStack() },
                            pdfFolderLabel = folderVersion.value.let { StoredPdfs.linkedTree(context)?.let { u -> StoredPdfs.treeLabel(u) } },
                            onPickPdfFolder = { folderLauncher.launch(null) },
                        )
                    }
                    composable(Route.DASHBOARD) {
                        val dashVm: DashboardViewModel = viewModel(
                            factory = DashboardViewModel.Factory(app.repository),
                        )
                        val areaList by app.areaStore.areas.collectAsStateWithLifecycle()
                        val allReceipts by app.repository.receipts.collectAsStateWithLifecycle(initialValue = emptyList())
                        DashboardScreen(
                            viewModel = dashVm,
                            allReceipts = allReceipts,
                            areaNames = areaList.map { it.name },
                            onReceiptClick = { id -> navController.navigate("${Route.DETAIL}/$id") },
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(
                        route = "${Route.EXPORT}/{mode}",
                        arguments = listOf(navArgument("mode") { type = NavType.StringType }),
                    ) { backStackEntry ->
                        val allReceipts by app.repository.receipts.collectAsStateWithLifecycle(initialValue = emptyList())
                        val areaList by app.areaStore.areas.collectAsStateWithLifecycle()
                        ExportScreen(
                            receipts = allReceipts,
                            areaNames = areaList.map { it.name },
                            busy = exportBusy.value,
                            pdfPreset = backStackEntry.arguments?.getString("mode") == "pdf",
                            backupPreset = backStackEntry.arguments?.getString("mode") == "backup",
                            onExport = { req -> runExport(context, app, req) },
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(Route.AREAS) {
                        AreasScreen(
                            store = app.areaStore,
                            onBack = { navController.popBackStack() },
                        )
                    }
                }
            }
            }
        }
    }

    private val exportBusy = androidx.compose.runtime.mutableStateOf(false)

    /**
     * Erzeugt die gewählten Dateien (Excel, CSV, PDF-ZIP) im Hintergrund und
     * speichert sie in Downloads/PocketScan oder öffnet das Teilen-Menü.
     */
    private fun runExport(context: android.content.Context, app: PocketScanApp, req: ExportRequest) {
        if (exportBusy.value) return
        exportBusy.value = true
        lifecycleScope.launch {
            val lang = AppLanguage.fromCode(BewirtungsSettings.getLanguageCode(context))
                ?: AppLanguage.systemDefault()
            val message = runCatching {
                val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val r = ExportBundle.build(context, req, app.areaStore.areas.value)
                    if (req.save && r.items.isNotEmpty()) ExportBundle.saveToDownloads(context, r.items)
                    r
                }
                if (result.items.isEmpty()) {
                    lang.pick(
                        "Nichts erzeugt – die gewählten Belege haben weder Scan noch gespeichertes PDF.",
                        "Nothing created – the selected receipts have neither a scan nor a stored PDF.",
                    )
                } else {
                    if (!req.save) {
                        context.startActivity(
                            Intent.createChooser(ExportBundle.shareIntent(context, result.items), lang.pick("Export teilen", "Share export")),
                        )
                    }
                    val pdfInfo = if (req.pdfZip) {
                        lang.pick(
                            " ${result.pdfIncluded} PDFs in der ZIP" + if (result.pdfSkipped > 0) ", ${result.pdfSkipped} ohne PDF übersprungen." else ".",
                            " ${result.pdfIncluded} PDFs in the ZIP" + if (result.pdfSkipped > 0) ", ${result.pdfSkipped} skipped (no PDF)." else ".",
                        )
                    } else ""
                    if (req.save) {
                        lang.pick("${result.items.size} Datei(en) in Downloads/PocketScan gespeichert.", "${result.items.size} file(s) saved to Downloads/PocketScan.") + pdfInfo
                    } else pdfInfo.trim()
                }
            }.getOrElse { lang.pick("Export fehlgeschlagen: ${it.message}", "Export failed: ${it.message}") }
            exportBusy.value = false
            if (message.isNotBlank()) Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

    private val folderVersion = androidx.compose.runtime.mutableStateOf(0)
    private val pendingBackup = androidx.compose.runtime.mutableStateOf<ByteArray?>(null)
    private val relinkOffer = androidx.compose.runtime.mutableStateOf(0)

    /**
     * Liest eine Datei aus dem Menü "Tabelle oder Sicherung einlesen": eine Komplettsicherung (ZIP)
     * startet die Wiederherstellung, eine Tabelle (xlsx/CSV) wird wie bisher importiert – bereits
     * vorhandene Einträge werden übersprungen und die PDFs, die die App sehen darf, direkt zugeordnet.
     */
    private fun importTable(context: android.content.Context, app: PocketScanApp, uri: android.net.Uri) {
        lifecycleScope.launch {
            val lang = AppLanguage.fromCode(BewirtungsSettings.getLanguageCode(context))
                ?: AppLanguage.systemDefault()
            val message = runCatching {
                val bytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                } ?: error("leer")
                if (dev.xj16.pocketscan.util.BackupZip.isBackup(bytes)) {
                    pendingBackup.value = bytes
                    ""
                } else {
                    val r = dev.xj16.pocketscan.util.LedgerImporter.import(
                        app.repository, app.areaStore, dev.xj16.pocketscan.util.LedgerImporter.cellsFrom(bytes),
                    )
                    // Zugängliche PDFs (Android erlaubt nur selbst angelegte) gleich verknüpfen.
                    val found = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { StoredPdfs.listMediaStore(context) }
                    val linked = if (found.isEmpty()) 0
                    else PdfLibrary.import(context, app.repository, app.areaStore, found).relinked
                    val viaFolder = autoRelink(context, app, announce = false)
                    relinkOffer.value = if (StoredPdfs.linkedTree(context) != null) 0 else app.repository.receipts.first().count { !StoredPdfs.hasScan(it) }
                    lang.pick(
                        "${r.added} Einträge importiert, ${r.duplicates} bereits vorhanden, ${r.unreadable} nicht lesbar" +
                            if (linked + viaFolder > 0) ", ${linked + viaFolder} mit PDF verknüpft." else ".",
                        "${r.added} entries imported, ${r.duplicates} already present, ${r.unreadable} unreadable" +
                            if (linked + viaFolder > 0) ", ${linked + viaFolder} linked to a PDF." else ".",
                    )
                }
            }.getOrElse {
                lang.pick("Import fehlgeschlagen: ${it.message}", "Import failed: ${it.message}")
            }
            if (message.isNotBlank()) Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

    private fun restoreBackup(context: android.content.Context, app: PocketScanApp, zip: ByteArray, writePdfs: Boolean) {
        lifecycleScope.launch {
            val lang = AppLanguage.fromCode(BewirtungsSettings.getLanguageCode(context))
                ?: AppLanguage.systemDefault()
            val message = runCatching {
                val r = dev.xj16.pocketscan.util.BackupRestore.restore(context, app.repository, app.areaStore, zip, writePdfs)
                lang.pick(
                    "Sicherung: ${r.rowsAdded} Einträge neu, ${r.rowsDuplicate} schon vorhanden, ${r.relinked} mit PDF verknüpft" +
                        (if (r.receiptsFromPdf > 0) ", ${r.receiptsFromPdf} aus PDFs angelegt" else "") +
                        (if (writePdfs) ", ${r.pdfsWritten} PDFs abgelegt." else "."),
                    "Backup: ${r.rowsAdded} new entries, ${r.rowsDuplicate} already present, ${r.relinked} linked to a PDF" +
                        (if (r.receiptsFromPdf > 0) ", ${r.receiptsFromPdf} created from PDFs" else "") +
                        (if (writePdfs) ", ${r.pdfsWritten} PDFs stored." else "."),
                )
            }.getOrElse { lang.pick("Wiederherstellung fehlgeschlagen: ${it.message}", "Restore failed: ${it.message}") }
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

    /**
     * Ordnet Einträgen ohne PDF-Bild automatisch ihr PDF aus dem verknüpften Belege-Ordner zu.
     * Läuft still beim Start und nach jedem Import; ohne verknüpften Ordner passiert nichts.
     * Rückgabe: Anzahl neu verknüpfter Einträge.
     */
    private suspend fun autoRelink(context: android.content.Context, app: PocketScanApp, announce: Boolean = true): Int {
        val tree = StoredPdfs.linkedTree(context) ?: return 0
        if (app.repository.receipts.first().all { StoredPdfs.hasScan(it) }) return 0
        val lang = AppLanguage.fromCode(BewirtungsSettings.getLanguageCode(context)) ?: AppLanguage.systemDefault()
        val linked = runCatching {
            val found = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { StoredPdfs.listTree(context, tree) }
            if (found.isEmpty()) 0
            else PdfLibrary.import(context, app.repository, app.areaStore, found, createMissing = false).relinked
        }.getOrDefault(0)
        if (announce && linked > 0) {
            Toast.makeText(
                context,
                lang.pick("$linked Einträge automatisch mit ihrem PDF verknüpft.", "$linked entries automatically linked to their PDF."),
                Toast.LENGTH_LONG,
            ).show()
        }
        return linked
    }

    private fun pdfImportMessage(lang: AppLanguage, r: PdfLibrary.Result): String = lang.pick(
        "${r.added} Beleg(e) aus PDFs angelegt, ${r.relinked} Scan(s) wiederhergestellt" +
            if (r.unreadable > 0) ", ${r.unreadable} PDF(s) nicht lesbar." else ".",
        "${r.added} receipt(s) created from PDFs, ${r.relinked} scan(s) restored" +
            if (r.unreadable > 0) ", ${r.unreadable} PDF(s) unreadable." else ".",
    )

    /** Liest PDFs aus einem vom Nutzer gewählten Ordner ein (Dokumente/Belege oder eine Sicherung). */
    private fun importPdfFolder(context: android.content.Context, app: PocketScanApp, tree: android.net.Uri) {
        StoredPdfs.saveTree(context, tree)
        folderVersion.value = folderVersion.value + 1
        lifecycleScope.launch {
            val lang = AppLanguage.fromCode(BewirtungsSettings.getLanguageCode(context))
                ?: AppLanguage.systemDefault()
            val message = runCatching {
                val found = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    StoredPdfs.listTree(context, tree)
                }
                if (found.isEmpty()) {
                    lang.pick("Keine passenden PDFs im Ordner gefunden.", "No matching PDFs found in the folder.")
                } else {
                    pdfImportMessage(lang, PdfLibrary.import(context, app.repository, app.areaStore, found))
                }
            }.getOrElse { lang.pick("Einlesen fehlgeschlagen: ${it.message}", "Import failed: ${it.message}") }
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

    /**
     * Beim ersten Start nach dem Update: alle PDFs unter Dokumente/Belege, die App-Zugriff erlauben,
     * werden mit dem Journal abgeglichen. Fehlende werden angelegt; die Daten der Vorversion
     * bleiben unverändert. Läuft nur einmal.
     */
    private suspend fun autoScanPdfs(context: android.content.Context, app: PocketScanApp) {
        if (StoredPdfs.autoScanDone(context)) return
        val lang = AppLanguage.fromCode(BewirtungsSettings.getLanguageCode(context))
            ?: AppLanguage.systemDefault()
        runCatching {
            val found = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                StoredPdfs.listMediaStore(context)
            }
            val r = if (found.isEmpty()) PdfLibrary.Result(0, 0, 0)
            else PdfLibrary.import(context, app.repository, app.areaStore, found)
            StoredPdfs.markAutoScanDone(context)
            if (r.added > 0 || r.relinked > 0) {
                Toast.makeText(context, pdfImportMessage(lang, r), Toast.LENGTH_LONG).show()
            }
        }
    }

    private object Route {
        const val HOME = "home"
        const val SCANNER = "scanner"
        const val REVIEW = "review"
        const val DETAIL = "detail"
        const val SETTINGS = "settings"
        const val AREAS = "areas"
        const val EXPORT = "export"
        const val DASHBOARD = "dashboard"
        const val EDIT = "edit"
    }
}
