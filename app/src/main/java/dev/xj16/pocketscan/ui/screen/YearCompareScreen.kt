@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package dev.xj16.pocketscan.ui.screen

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.xj16.pocketscan.data.DashboardLogic
import dev.xj16.pocketscan.data.ReceiptEntity
import dev.xj16.pocketscan.data.YearLine
import dev.xj16.pocketscan.ui.AreaColors
import dev.xj16.pocketscan.ui.i18n.tr
import java.time.LocalDate
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

private val MONTHS_SHORT_DE = listOf("Jan", "Feb", "Mär", "Apr", "Mai", "Jun", "Jul", "Aug", "Sep", "Okt", "Nov", "Dez")
private val MONTHS_SHORT_EN = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

@Composable
private fun monthShort(m: Int): String = tr(MONTHS_SHORT_DE[m - 1], MONTHS_SHORT_EN[m - 1])

private fun fmt0(minor: Long): String = String.format(Locale.GERMAN, "%,.0f", minor / 100.0)

private fun axisLabel(major: Double): String =
    if (major >= 1000) String.format(Locale.GERMAN, "%.1fk", major / 1000.0).replace(",0k", "k") else major.roundToInt().toString()

/** Rundet auf einen "schönen" Achsenwert (1, 2, 2,5, 5 · 10^n). */
private fun niceCeil(v: Double): Double {
    if (v <= 0.0) return 1.0
    val base = 10.0.pow(floor(log10(v)))
    val f = v / base
    val n = when {
        f <= 1.0 -> 1.0
        f <= 2.0 -> 2.0
        f <= 2.5 -> 2.5
        f <= 5.0 -> 5.0
        else -> 10.0
    }
    return n * base
}

/** Jahresvergleich als Ansicht im Dashboard; [filtered] ist bereits nach Bereich und Kategorie gefiltert. */
@Composable
fun YearCompareBody(filtered: List<ReceiptEntity>) {
    var pickedYears by remember { mutableStateOf<Set<Int>?>(null) }
    var cumulative by remember { mutableStateOf(false) }

    val today = LocalDate.now()
    val (currency, allLines) = DashboardLogic.yearLines(filtered, emptySet(), today)
    val allYears = allLines.map { it.year }
    val chosen = (pickedYears ?: allYears.takeLast(5).toSet()).filter { it in allYears }.toSet()
    val lines = allLines.filter { it.year in chosen }

    fun colorOf(year: Int) = CATEGORY_PALETTE[allYears.indexOf(year).coerceAtLeast(0) % CATEGORY_PALETTE.size]

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (allLines.isEmpty() || currency == null) {
                Text(
                    tr("Noch keine Ausgaben für diese Auswahl.", "No expenses for this selection yet."),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    textAlign = TextAlign.Center,
                )
                return@Column
            }

            Text(tr("Jahre", "Years"), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                allYears.forEach { y ->
                    FilterChip(
                        selected = y in chosen,
                        onClick = { pickedYears = if (y in chosen) chosen - y else chosen + y },
                        label = { Text(y.toString()) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colorOf(y).copy(alpha = 0.30f),
                        ),
                    )
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !cumulative,
                    onClick = { cumulative = false },
                    label = { Text(tr("Monatlich", "Monthly")) },
                )
                FilterChip(
                    selected = cumulative,
                    onClick = { cumulative = true },
                    label = { Text(tr("Kumuliert", "Cumulative")) },
                )
            }

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        (if (cumulative) tr("Kumulierte Ausgaben", "Cumulative expenses") else tr("Ausgaben pro Monat", "Expenses per month")) +
                            " ($currency)",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    if (lines.isEmpty()) {
                        Text(
                            tr("Bitte mindestens ein Jahr wählen.", "Please pick at least one year."),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    } else {
                        LineChart(lines, today, cumulative, ::colorOf)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            lines.forEach { l ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(10.dp).clip(RoundedCornerShape(2.dp)).background(colorOf(l.year)))
                                    Spacer(Modifier.width(4.dp))
                                    Text(l.year.toString(), style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }

            if (lines.isNotEmpty()) {
                YearTable(lines, allLines, today, currency, ::colorOf)
            }
    }
}

/** Werte einer Linie: bis zum letzten Monat, der schon stattgefunden hat; optional kumuliert. */
private fun seriesOf(l: YearLine, today: LocalDate, cumulative: Boolean): List<Long> {
    val last = if (l.year == today.year) today.monthValue else 12
    val values = l.monthly.take(last)
    if (!cumulative) return values
    var run = 0L
    return values.map { run += it; run }
}

@Composable
private fun LineChart(lines: List<YearLine>, today: LocalDate, cumulative: Boolean, colorOf: (Int) -> androidx.compose.ui.graphics.Color) {
    val series = lines.map { it to seriesOf(it, today, cumulative) }
    val maxMinor = series.maxOf { (_, v) -> v.maxOrNull() ?: 0L }
    val top = niceCeil(maxMinor / 100.0)
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val chartH = 200.dp

    Row(Modifier.fillMaxWidth()) {
        Column(
            Modifier.width(38.dp).height(chartH),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End,
        ) {
            for (i in 4 downTo 0) {
                Text(axisLabel(top * i / 4.0), fontSize = 9.sp, maxLines = 1)
            }
        }
        Spacer(Modifier.width(4.dp))
        Canvas(Modifier.weight(1f).height(chartH)) {
            val w = size.width
            val h = size.height
            for (i in 0..4) {
                val y = h - h * i / 4f
                drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
            }
            series.forEach { (line, values) ->
                val color = colorOf(line.year)
                fun pt(idx: Int, v: Long) = Offset(w * (idx + 0.5f) / 12f, h - h * ((v / 100.0) / top).toFloat())
                val path = Path()
                values.forEachIndexed { idx, v ->
                    val p = pt(idx, v)
                    if (idx == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                }
                drawPath(path, color, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                values.forEachIndexed { idx, v ->
                    drawCircle(color, radius = 3.dp.toPx(), center = pt(idx, v))
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth()) {
        Spacer(Modifier.width(42.dp))
        Row(Modifier.weight(1f)) {
            for (m in 1..12) {
                Text(monthShort(m), fontSize = 9.sp, maxLines = 1, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun YearTable(
    lines: List<YearLine>,
    allLines: List<YearLine>,
    today: LocalDate,
    currency: String,
    colorOf: (Int) -> androidx.compose.ui.graphics.Color,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth()) {
                HeaderCell(tr("Jahr", "Year"), 0.7f)
                HeaderCell(tr("Summe", "Total") + " ($currency)", 1.3f, TextAlign.End)
                HeaderCell("Ø " + tr("Monat", "month"), 1f, TextAlign.End)
                HeaderCell(tr("Vorjahr", "vs. prior"), 1f, TextAlign.End)
            }
            lines.sortedByDescending { it.year }.forEach { l ->
                val prev = allLines.firstOrNull { it.year == l.year - 1 }
                val ytd = if (l.year == today.year) today.monthValue else 12
                val delta: String = if (prev == null) {
                    "–"
                } else {
                    val a = l.monthly.take(ytd).sum()
                    val b = prev.monthly.take(ytd).sum()
                    if (b <= 0L) "–" else {
                        val pct = ((a - b) * 100.0 / b).roundToInt()
                        (if (pct >= 0) "▲ +" else "▼ ") + pct + " %"
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(0.7f), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(colorOf(l.year)))
                        Spacer(Modifier.width(4.dp))
                        Text(l.year.toString(), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Cell(fmt0(l.totalMinor), 1.3f, bold = true)
                    Cell(fmt0(l.avgMinor), 1f)
                    Cell(delta, 1f)
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.HeaderCell(text: String, weight: Float, align: TextAlign = TextAlign.Start) {
    Text(
        text,
        modifier = Modifier.weight(weight),
        fontSize = 10.sp,
        textAlign = align,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Cell(text: String, weight: Float, bold: Boolean = false) {
    Text(
        text,
        modifier = Modifier.weight(weight),
        fontSize = 11.sp,
        textAlign = TextAlign.End,
        fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
        maxLines = 2,
    )
}
