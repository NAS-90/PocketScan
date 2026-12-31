package dev.xj16.pocketscan.util

import android.content.Context
import android.net.Uri
import dev.xj16.pocketscan.data.AreaDefaults
import dev.xj16.pocketscan.data.AreaOps
import dev.xj16.pocketscan.data.AreaStore
import dev.xj16.pocketscan.data.PdfIndex
import dev.xj16.pocketscan.data.ReceiptEntity
import dev.xj16.pocketscan.data.ReceiptRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Übernimmt bereits abgelegte Beleg-PDFs (Dokumente/Belege) in die App:
 *  - PDFs ohne passenden Beleg werden als neuer Beleg angelegt (Datum, Händler,
 *    Betrag, Währung aus dem Dateinamen; Bereich und Kategorie aus dem Ordner),
 *  - Belege ohne Scan-Bild (z. B. aus dem Tabellen-Import) bekommen das Bild
 *    der PDF-Seite 1 nachgereicht.
 * Seite 1 wird als Bild in der App gesichert, damit Beleg und ZIP-Export auch
 * funktionieren, wenn die PDF-Datei selbst später nicht mehr lesbar ist.
 */
object PdfLibrary {

    data class Result(val added: Int, val relinked: Int, val unreadable: Int)

    suspend fun import(
        context: Context,
        repo: ReceiptRepository,
        areas: AreaStore,
        found: List<StoredPdfs.Found>,
        /** false = nur vorhandenen Einträgen ihr PDF zuordnen, keine neuen Belege anlegen. */
        createMissing: Boolean = true,
    ): Result = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val existing = repo.receipts.first().map { if (StoredPdfs.hasScan(it)) it else it.copy(imagePath = null) }
        val match = PdfIndex.match(
            existing,
            found.map { Triple(it.name, it.relativePath, it.id) },
            StoredPdfs.ignoredNames(app),
        )
        var added = 0
        var relinked = 0
        var unreadable = 0

        for ((entry, id) in if (createMissing) match.missing else emptyList()) {
            val path = renderAndStore(app, id)
            if (path == null) unreadable++
            val areaName = entry.area ?: areas.defaultArea().name
            val category = entry.category ?: "Sonstiges"
            areas.update { AreaOps.addArea(it, areaName) }
            areas.update { AreaOps.addCategory(it, areaName, category) }
            val payment = areas.find(areaName)?.let { AreaDefaults.defaultPayment(it) }.orEmpty()
            repo.add(
                ReceiptEntity(
                    merchant = entry.merchant,
                    purchaseEpochDay = entry.date.toEpochDay(),
                    totalMinor = entry.totalMinor,
                    currency = entry.currency,
                    category = category,
                    imagePath = path,
                    rawText = "",
                    area = areaName,
                    payment = payment,
                ),
            )
            added++
        }
        for ((receipt, id) in match.relink) {
            val path = renderAndStore(app, id)
            if (path == null) { unreadable++; continue }
            repo.update(receipt.copy(imagePath = path))
            relinked++
        }
        Result(added, relinked, unreadable)
    }

    private fun renderAndStore(context: Context, uriText: String): String? {
        val bmp = runCatching { PdfImporter.renderFirstPage(context, Uri.parse(uriText)) }.getOrNull() ?: return null
        return try {
            ImageStore.save(context, bmp)
        } catch (_: Throwable) {
            null
        } finally {
            bmp.recycle()
        }
    }
}
