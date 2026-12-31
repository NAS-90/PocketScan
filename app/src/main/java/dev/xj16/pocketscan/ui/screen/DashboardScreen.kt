@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package dev.xj16.pocketscan.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChipDefaults
import dev.xj16.pocketscan.data.MonthBar
import dev.xj16.pocketscan.ui.AreaColors
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import java.util.Locale
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.xj16.pocketscan.data.DashSort
import dev.xj16.pocketscan.data.DashTotals
import dev.xj16.pocketscan.data.DashboardLogic
import dev.xj16.pocketscan.data.AreaDefaults
import dev.xj16.pocketscan.data.ReceiptEntity
import dev.xj16.pocketscan.ocr.ReceiptParser
import dev.xj16.pocketscan.ui.DashboardUiState
import dev.xj16.pocketscan.ui.DashboardViewModel
import dev.xj16.pocketscan.ui.i18n.categoryName
import dev.xj16.pocketscan.ui.i18n.tr
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yy")

/**
 * Dashboard: Filter für Bereich (Gesamt / Dienstlich / Privat / eigene) und
 * Zeitraum, darunter Summen, Kreisdiagramm und eine nach Datum oder Summe
 * sortierbare Tabelle.
 */
@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    /** Alle Belege (für den Jahresvergleich über alle Jahre). */
    allReceipts: List<ReceiptEntity>,
    areaNames: List<String>,
    onReceiptClick: (Long) -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var mode by rememberSaveable { mutableStateOf(0) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Dashboard", "Dashboard")) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Zurück", "Back"))
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "filters") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(tr("Verteilung", "Distribution"), tr("Monate", "Months"), tr("Jahresvergleich", "Years"))
                            .forEachIndexed { i, label ->
                                FilterChip(
                                    selected = mode == i,
                                    onClick = { mode = i },
                                    label = { Text(label, maxLines = 1) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = state.area == null,
                            onClick = { viewModel.selectArea(null) },
                            label = { Text(tr("Gesamt", "All")) },
                        )
                        areaNames.forEach { name ->
                            FilterChip(
                                selected = state.area == name,
                                onClick = { viewModel.selectArea(name) },
                                label = { Text(name) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AreaColors.of(name).copy(alpha = 0.30f),
                                ),
                            )
                        }
                    }
                    if (mode != 2) {
                        PeriodSelector(
                            period = state.period,
                            years = state.years,
                            onChange = { viewModel.selectPeriod(it) },
                        )
                    }
                    CategoryFilterDropdown(
                        categories = state.categories,
                        selected = state.selectedCategories,
                        onToggle = { viewModel.toggleCategory(it) },
                        onClear = { viewModel.toggleCategory(null) },
                    )
                }
            }

            if (mode == 2) {
                item(key = "years") {
                    val sel = state.selectedCategories
                    YearCompareBody(
                        allReceipts.filter {
                            (state.area == null || it.area == state.area) && (sel.isEmpty() || it.category in sel)
                        },
                    )
                }
            } else if (state.rows.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text = tr("Keine Belege für diese Auswahl.", "No receipts for this selection."),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                items(state.totals, key = { "tot-" + it.currency }) { TotalsCard(it) }

                item(key = "chart") {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            if (mode == 0) {
                                Text(
                                    tr("Ausgaben nach Kategorie", "Expenses by category"),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                                Spacer(Modifier.height(8.dp))
                                val cur = state.sliceCurrency
                                if (cur == null || state.slices.isEmpty()) {
                                    Text(tr("Keine Ausgaben im Zeitraum.", "No expenses in this period."), style = MaterialTheme.typography.bodySmall)
                                } else {
                                    SpendingDonut(slices = state.slices, currency = cur)
                                }
                            } else {
                                Text(
                                    tr("Ausgaben pro Monat", "Expenses per month") +
                                        (state.barCurrency?.let { " ($it)" } ?: "") +
                                        " · " + (state.period.year?.toString() ?: tr("Alle Jahre", "All years")),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                                Spacer(Modifier.height(8.dp))
                                if (state.bars.isEmpty()) {
                                    Text(tr("Keine Ausgaben im Zeitraum.", "No expenses in this period."), style = MaterialTheme.typography.bodySmall)
                                } else {
                                    MonthlyBars(state.bars, showYear = state.period.year == null)
                                }
                            }
                        }
                    }
                }

                item(key = "header") { TableHeader(state, viewModel::onSort) }

                items(state.rows, key = { it.id }) { r -> TableRow(r, onClick = { onReceiptClick(r.id) }) }
            }
        }
    }
}

@Composable
private fun TotalsCard(t: DashTotals) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                tr("Ausgaben", "Expenses") + " · ${t.count} " + tr("Belege", "receipts"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                ReceiptParser.formatMoney(t.expenseMinor, t.currency),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

internal val CATEGORY_PALETTE = listOf(
    Color(0xFF4A7BD0), Color(0xFF3E9B7A), Color(0xFFC77D2E), Color(0xFF8A5CC2), Color(0xFFC25C7E),
    Color(0xFF3E8FA8), Color(0xFFB5A33A), Color(0xFF7C8B96), Color(0xFFD2674B), Color(0xFF5BAA4E),
)

private val MONTHS_DE = listOf("Jan", "Feb", "Mär", "Apr", "Mai", "Jun", "Jul", "Aug", "Sep", "Okt", "Nov", "Dez")

private fun compact(minor: Long): String {
    val major = minor / 100.0
    return if (major >= 1000) String.format(Locale.GERMAN, "%.1fk", major / 1000.0) else major.toLong().toString()
}

/**
 * Balken je Monat, innerhalb des Balkens nach Kategorien farblich gestapelt;
 * über dem Balken steht die Monatssumme. Eine Legende ordnet Farben den
 * Kategorien zu (nach Gesamtsumme sortiert).
 *
 * Ist ein Jahr gewählt, steht das Jahr im Titel und unter den Balken nur der
 * Monat. Bei "Alle Jahre" ([showYear]) steht zusätzlich das Jahr darunter und
 * die Ansicht lässt sich bei vielen Monaten seitlich scrollen.
 */
@Composable
private fun MonthlyBars(bars: List<MonthBar>, showYear: Boolean) {
    val maxV = bars.maxOf { it.totalMinor }.coerceAtLeast(1L)
    val ranking = bars.flatMap { it.parts }
        .groupBy({ it.first }, { it.second })
        .map { (c, v) -> c to v.sum() }
        .sortedByDescending { it.second }
        .map { it.first }
    fun color(c: String) = CATEGORY_PALETTE[ranking.indexOf(c).coerceAtLeast(0) % CATEGORY_PALETTE.size]
    val chartH = 150.dp
    val scrolls = bars.size > 12
    val scrollState = rememberScrollState()
    if (scrolls) {
        // Neueste Monate zuerst sichtbar (ganz rechts).
        LaunchedEffect(bars.size, scrollState.maxValue) { scrollState.scrollTo(scrollState.maxValue) }
    }

    Row(
        (if (scrolls) Modifier.horizontalScroll(scrollState) else Modifier.fillMaxWidth())
            .height(chartH + 64.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        bars.forEach { b ->
            Column(
                if (scrolls) Modifier.width(44.dp) else Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
            ) {
                Text(
                    if (b.totalMinor > 0) compact(b.totalMinor) else "",
                    fontSize = 9.sp, maxLines = 1, fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(2.dp))
                Column(
                    Modifier
                        .fillMaxWidth(0.7f)
                        .height(chartH * (b.totalMinor.toFloat() / maxV))
                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)),
                ) {
                    // oberstes Segment = größte Kategorie
                    b.parts.sortedBy { ranking.indexOf(it.first) }.forEach { (cat, v) ->
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .weight(v.coerceAtLeast(1L).toFloat())
                                .background(color(cat)),
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(MONTHS_DE[b.month - 1], fontSize = 10.sp, maxLines = 1, textAlign = TextAlign.Center)
                if (showYear) {
                    Text(
                        b.year.toString(),
                        fontSize = 9.sp,
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ranking.forEach { c ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(RoundedCornerShape(2.dp)).background(color(c)))
                Spacer(Modifier.width(4.dp))
                Text(categoryName(c), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun TableHeader(state: DashboardUiState, onSort: (DashSort) -> Unit) {
    fun arrow(k: DashSort) = if (state.sortKey == k) (if (state.ascending) " ▲" else " ▼") else ""
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Text(
            text = tr("Datum", "Date") + arrow(DashSort.DATE),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(88.dp).clickable { onSort(DashSort.DATE) }.padding(vertical = 8.dp),
        )
        Text(
            text = tr("Händler · Kategorie", "Merchant · category"),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = tr("Summe", "Total") + arrow(DashSort.AMOUNT),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.End,
            modifier = Modifier.clickable { onSort(DashSort.AMOUNT) }.padding(vertical = 8.dp),
        )
    }
}

@Composable
private fun TableRow(r: ReceiptEntity, onClick: () -> Unit) {
    val date = LocalDate.ofEpochDay(DashboardLogic.effectiveDay(r)).format(DATE_FMT)
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = AreaColors.tint(r.area, MaterialTheme.colorScheme.surface)),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Text(date, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(80.dp))
            Column(Modifier.weight(1f)) {
                Text(r.merchant, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                Row {
                    Text(
                        r.area,
                        style = MaterialTheme.typography.bodySmall,
                        color = AreaColors.of(r.area),
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        " · ${categoryName(r.category)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                    )
                }
            }
            Text(
                text = ReceiptParser.formatMoney(r.totalMinor, r.currency),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.End,
            )
        }
    }
}
