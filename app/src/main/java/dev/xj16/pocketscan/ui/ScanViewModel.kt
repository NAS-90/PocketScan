package dev.xj16.pocketscan.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.xj16.pocketscan.data.AreaDefaults
import dev.xj16.pocketscan.data.AreaStore
import dev.xj16.pocketscan.data.ReceiptEntity
import dev.xj16.pocketscan.data.ReceiptRepository
import dev.xj16.pocketscan.ocr.ReceiptParser
import dev.xj16.pocketscan.util.ImageStore
import dev.xj16.pocketscan.util.ReceiptPdfExporter
import dev.xj16.pocketscan.vision.ScanPipeline
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Editable form state shown on the review screen after a scan. */
data class ReviewForm(
    val merchant: String = "",
    val dateText: String = "",
    val totalText: String = "",
    val currency: String = "EUR",
    val category: String = "Sonstiges",
    /** Bereich (Privat/Dienstlich/Sonstiges/eigener). */
    val area: String = "Privat",
    /** Ergebnis des Klassifikators (z. B. "Dining"), Grundlage der Kategorie-Vorschläge. */
    val spendLabel: String = "Other",
    val payment: String = "",
    val plus: String = "Ausgabe",
    val art: String = "Variabel",
    val rawText: String = "",
    val imagePath: String? = null,
    val edgesDetected: Boolean = true,
    val tipText: String = "0.00",
    val bewirtungsbelegEnabled: Boolean = false,
    val bewirtungsOrt: String = "",
    val bewirtungsPersonen: String = "",
    val bewirtungsAnlass: String = "",
)

sealed interface ScanState {
    data object Idle : ScanState
    data object Processing : ScanState
    data class Review(val form: ReviewForm) : ScanState
    data object Saved : ScanState
    data class Error(val message: String) : ScanState
}

/**
 * Drives the capture → review → save flow. It runs the offline [ScanPipeline]
 * on a captured/imported bitmap, exposes an editable form, and commits the
 * confirmed receipt to the ledger.
 */
class ScanViewModel(
    private val repo: ReceiptRepository,
    private val areas: AreaStore,
    private val pipeline: ScanPipeline = ScanPipeline(),
) : ViewModel() {

    /** Alle gespeicherten Belege – für den Duplikat-Hinweis im Prüfbildschirm. */
    val existing: StateFlow<List<ReceiptEntity>> = repo.receipts.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    private val _state = MutableStateFlow<ScanState>(ScanState.Idle)
    val state: StateFlow<ScanState> = _state.asStateFlow()

    /** Runs the full offline pipeline on a freshly captured/imported photo. */
    fun onPhotoCaptured(context: Context, photo: Bitmap) {
        _state.value = ScanState.Processing
        viewModelScope.launch {
            try {
                val out = pipeline.process(context.applicationContext, photo)
                val p = out.parsed
                val area = areas.defaultArea()
                _state.value = ScanState.Review(
                    ReviewForm(
                        merchant = p.merchant.orEmpty(),
                        dateText = (p.date ?: LocalDate.now()).toString(),
                        totalText = p.totalMinor?.let { minorToEditable(it) }.orEmpty(),
                        currency = p.currency ?: "EUR",
                        bewirtungsOrt = p.city.orEmpty(),
                        category = AreaDefaults.suggest(area, out.category.label),
                        area = area.name,
                        spendLabel = out.category.label,
                        tipText = p.tipMinor?.let { minorToEditable(it) } ?: "0.00",
                        rawText = out.rawText,
                        imagePath = out.croppedImagePath,
                        edgesDetected = out.edgesDetected,
                    ),
                )
            } catch (t: Throwable) {
                _state.value = ScanState.Error(t.message ?: "Scan failed")
            }
        }
    }

    fun updateForm(transform: (ReviewForm) -> ReviewForm) {
        val current = _state.value
        if (current is ScanState.Review) {
            _state.value = ScanState.Review(transform(current.form))
        }
    }

    /** Bereichswechsel: Kategorie neu vorschlagen, Bezahlart nur behalten, wenn sie im neuen Bereich existiert. */
    fun selectArea(name: String) {
        val cfg = areas.find(name) ?: return
        updateForm {
            it.copy(
                area = cfg.name,
                category = AreaDefaults.suggest(cfg, it.spendLabel),
                payment = if (it.payment in cfg.payments) it.payment else "",
            )
        }
    }

    /**
     * Validates and persists the reviewed receipt, then exports it as a PDF
     * into the shared Documents/Belege/<Jahr>/<Kategorie>/ folder. Returns
     * false if the form isn't valid yet.
     */
    fun save(context: Context): Boolean {
        val current = _state.value as? ScanState.Review ?: return false
        val form = current.form
        val totalMinor = parseEditableToMinor(form.totalText) ?: return false
        val epochDay = runCatching { LocalDate.parse(form.dateText).toEpochDay() }.getOrNull()
        val tipMinor = parseEditableToMinor(form.tipText) ?: 0L

        val entity = ReceiptEntity(
            merchant = form.merchant.ifBlank { "Unknown merchant" },
            purchaseEpochDay = epochDay,
            totalMinor = totalMinor,
            currency = form.currency.ifBlank { "EUR" }.uppercase(),
            category = form.category.ifBlank { "Sonstiges" },
            area = form.area.ifBlank { AreaDefaults.PRIVAT },
            payment = form.payment,
            plus = form.plus,
            art = form.art,
            imagePath = form.imagePath,
            rawText = form.rawText,
        )

        val appContext = context.applicationContext
        areas.lastArea = entity.area
        viewModelScope.launch {
            repo.add(entity)
            runCatching {
                if (form.bewirtungsbelegEnabled && form.bewirtungsAnlass.isNotBlank()) {
                    ReceiptPdfExporter.exportWithBewirtungsbeleg(
                        context = appContext,
                        receipt = entity,
                        ort = form.bewirtungsOrt,
                        guests = form.bewirtungsPersonen,
                        anlass = form.bewirtungsAnlass,
                        tipMinor = tipMinor,
                    )
                } else {
                    ReceiptPdfExporter.export(appContext, entity)
                }
            }
            _state.value = ScanState.Saved
        }
        return true
    }

    /** Discards the in-progress scan and its cached image. */
    fun discard() {
        (_state.value as? ScanState.Review)?.form?.imagePath?.let { ImageStore.delete(it) }
        _state.value = ScanState.Idle
    }

    fun reset() {
        _state.value = ScanState.Idle
    }

    override fun onCleared() {
        pipeline.close()
    }

    private fun minorToEditable(minor: Long): String {
        val major = minor / 100
        val cents = (minor % 100).toString().padStart(2, '0')
        return "$major.$cents"
    }

    private fun parseEditableToMinor(text: String): Long? {
        val cleaned = text.trim().replace(',', '.')
        val value = cleaned.toDoubleOrNull() ?: return null
        if (value < 0) return null
        return ReceiptParser.majorToMinor(value)
    }

    class Factory(
        private val repo: ReceiptRepository,
        private val areas: AreaStore,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            ScanViewModel(repo, areas) as T
    }
}
