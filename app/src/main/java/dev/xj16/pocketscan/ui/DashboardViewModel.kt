package dev.xj16.pocketscan.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.xj16.pocketscan.data.DashPeriod
import dev.xj16.pocketscan.data.DashSort
import dev.xj16.pocketscan.data.DashTotals
import dev.xj16.pocketscan.data.DashboardLogic
import dev.xj16.pocketscan.data.MonthBar
import dev.xj16.pocketscan.data.ReceiptEntity
import dev.xj16.pocketscan.data.ReceiptRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

data class DashboardUiState(
    /** null = Gesamt (alle Bereiche). */
    val area: String? = null,
    val period: DashPeriod = DashPeriod.ALL,
    /** Auswählbare Jahre (Jahre mit Belegen + aktuelles Jahr). */
    val years: List<Int> = emptyList(),
    val selectedCategories: Set<String> = emptySet(),
    /** Kategorien, die im gewählten Bereich vorkommen (für das Auswahlmenü). */
    val categories: List<String> = emptyList(),
    val sortKey: DashSort = DashSort.DATE,
    val ascending: Boolean = false,
    val rows: List<ReceiptEntity> = emptyList(),
    val totals: List<DashTotals> = emptyList(),
    val slices: List<CategorySlice> = emptyList(),
    val sliceCurrency: String? = null,
    val bars: List<MonthBar> = emptyList(),
    val barCurrency: String? = null,
)

/** Dashboard über alle Bereiche (nur Ausgaben): Filter, Diagramme und sortierbare Tabelle. */
class DashboardViewModel(repo: ReceiptRepository) : ViewModel() {

    private data class Params(
        val area: String?, val period: DashPeriod, val categories: Set<String>,
        val sortKey: DashSort, val ascending: Boolean,
    )

    private val area = MutableStateFlow<String?>(null)
    private val period = MutableStateFlow(DashPeriod.ALL)
    private val category = MutableStateFlow<Set<String>>(emptySet())
    private val sortKey = MutableStateFlow(DashSort.DATE)
    private val ascending = MutableStateFlow(false)

    private val params = combine(area, period, category, sortKey, ascending) { a, p, c, k, asc ->
        Params(a, p, c, k, asc)
    }

    val state: StateFlow<DashboardUiState> =
        combine(repo.receipts, params) { all, p ->
            val today = LocalDate.now()
            val categories = DashboardLogic.filter(all, p.area, DashPeriod.ALL)
                .map { it.category }.distinct().sortedBy { it.lowercase() }
            val cat = p.categories.filter { it in categories }.toSet()
            val filtered = DashboardLogic.filter(all, p.area, p.period, cat)
            val (sliceCur, slices) = DashboardLogic.expenseSlices(filtered)
            val (barCur, bars) = DashboardLogic.monthly(filtered, p.period)
            DashboardUiState(
                area = p.area,
                period = p.period,
                years = DashboardLogic.years(all, today),
                selectedCategories = cat,
                categories = categories,
                sortKey = p.sortKey,
                ascending = p.ascending,
                rows = DashboardLogic.sort(filtered, p.sortKey, p.ascending),
                totals = DashboardLogic.totals(filtered),
                slices = slices.map { CategorySlice(it.category, it.totalMinor, it.count, it.fraction) },
                sliceCurrency = sliceCur,
                bars = bars,
                barCurrency = barCur,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardUiState())

    fun selectArea(name: String?) { area.value = name }

    fun selectPeriod(p: DashPeriod) { period.value = p }

    /** Kategorie an-/abwählen; null = alle Kategorien. */
    fun toggleCategory(c: String?) {
        category.value = when {
            c == null -> emptySet()
            c in category.value -> category.value - c
            else -> category.value + c
        }
    }

    /** Gleiche Spalte erneut antippen = Richtung umkehren; neue Spalte = absteigend. */
    fun onSort(key: DashSort) {
        if (sortKey.value == key) {
            ascending.value = !ascending.value
        } else {
            sortKey.value = key
            ascending.value = false
        }
    }

    class Factory(private val repo: ReceiptRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = DashboardViewModel(repo) as T
    }
}
