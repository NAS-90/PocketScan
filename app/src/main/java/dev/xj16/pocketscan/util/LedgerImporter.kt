package dev.xj16.pocketscan.util

import dev.xj16.pocketscan.data.AreaOps
import dev.xj16.pocketscan.data.AreaStore
import dev.xj16.pocketscan.data.DashboardLogic
import dev.xj16.pocketscan.data.ReceiptEntity
import dev.xj16.pocketscan.data.ReceiptRepository
import kotlinx.coroutines.flow.first
import java.time.LocalDate

/**
 * Übernimmt Tabellenzeilen ins Journal. Zeilen, die es schon gibt (gleiches
 * Datum, Betrag, Information, Bereich), werden übersprungen; unbekannte
 * Bereiche, Kategorien und Bezahlarten werden in die Verwaltung übernommen.
 */
object LedgerImporter {

    data class Result(val added: Int, val duplicates: Int, val unreadable: Int)

    suspend fun import(repo: ReceiptRepository, areaStore: AreaStore, cells: List<List<String>>): Result {
        val parsed = LedgerTable.parse(cells, areaStore.areas.value)
        val known = repo.receipts.first().map {
            LedgerTable.key(LocalDate.ofEpochDay(DashboardLogic.effectiveDay(it)), it.totalMinor, it.merchant, it.area)
        }.toMutableSet()
        var added = 0
        var dup = 0
        parsed.rows.forEach { r ->
            val key = LedgerTable.key(r.date, r.amountMinor, r.info, r.area)
            if (!known.add(key)) { dup++; return@forEach }
            areaStore.update { AreaOps.addArea(it, r.area) }
            areaStore.update { AreaOps.addCategory(it, r.area, r.category) }
            if (r.payment.isNotBlank()) areaStore.update { AreaOps.addPayment(it, r.area, r.payment) }
            repo.add(
                ReceiptEntity(
                    merchant = r.info.ifBlank { "Import" },
                    purchaseEpochDay = r.date.toEpochDay(),
                    totalMinor = r.amountMinor,
                    currency = r.currency,
                    category = r.category,
                    imagePath = null,
                    rawText = "",
                    area = r.area,
                    payment = r.payment,
                ),
            )
            added++
        }
        return Result(added, dup, parsed.skipped)
    }

    /** Tabelle aus Bytes lesen: .xlsx (ZIP) oder CSV. */
    fun cellsFrom(bytes: ByteArray): List<List<String>> {
        val isZip = bytes.size > 1 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
        return if (isZip) XlsxIo.read(bytes) else LedgerTable.parseCsv(String(bytes, Charsets.UTF_8))
    }
}
