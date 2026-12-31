package dev.xj16.pocketscan.util

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Minimaler .xlsx-Schreiber/-Leser ohne zusätzliche Bibliothek. Geschrieben
 * wird eine Tabelle "Ausgaben" mit Kopfzeile, Datumsformat "Donnerstag, 1. April 2021"
 * und Zahlenformat für den Betrag. Gelesen werden eigene wie auch in Excel
 * erneut gespeicherte Dateien (Shared Strings und Inline-Strings).
 */
object XlsxIo {

    private const val NS = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"

    fun write(rows: List<LedgerRow>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            fun put(name: String, text: String) {
                zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray(Charsets.UTF_8)); zip.closeEntry()
            }
            put("[Content_Types].xml", CONTENT_TYPES)
            put("_rels/.rels", ROOT_RELS)
            put("xl/workbook.xml", WORKBOOK)
            put("xl/_rels/workbook.xml.rels", WORKBOOK_RELS)
            put("xl/styles.xml", STYLES)
            put("xl/worksheets/sheet1.xml", sheet(rows))
        }
        return out.toByteArray()
    }

    private fun sheet(rows: List<LedgerRow>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><worksheet xmlns="$NS">""")
        sb.append("""<sheetViews><sheetView workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>""")
        val widths = listOf(30, 7, 8, 6, 6, 12, 12, 34, 10, 26, 22, 10, 18, 14, 9, 44)
        sb.append("<cols>")
        widths.forEachIndexed { i, w -> sb.append("""<col min="${i + 1}" max="${i + 1}" width="$w" customWidth="1"/>""") }
        sb.append("</cols><sheetData>")
        // Kopfzeile (fett)
        sb.append("""<row r="1">""")
        LedgerTable.HEADERS.forEachIndexed { i, h -> sb.append(strCell(col(i) + "1", h, 3)) }
        sb.append("</row>")
        rows.forEachIndexed { idx, r ->
            val n = idx + 2
            sb.append("""<row r="$n">""")
            sb.append(numCell("A$n", (r.date.toEpochDay() + 25569).toString(), 1))
            sb.append(numCell("B$n", r.date.year.toString()))
            sb.append(numCell("C$n", r.date.monthValue.toString()))
            sb.append(numCell("D$n", r.date.dayOfMonth.toString()))
            sb.append(numCell("E$n", LedgerTable.kw(r.date).toString()))
            sb.append(strCell("F$n", LedgerTable.weekday(r.date)))
            sb.append(numCell("G$n", "${r.amountMinor / 100}.${(r.amountMinor % 100).toString().padStart(2, '0')}", 2))
            sb.append(strCell("H$n", r.info))
            sb.append(strCell("I$n", r.art))
            sb.append(strCell("J$n", r.category))
            sb.append(strCell("K$n", r.payment))
            sb.append(strCell("L$n", r.plus))
            sb.append(strCell("M$n", r.firma))
            sb.append(strCell("N$n", r.area))
            sb.append(strCell("O$n", r.currency))
            sb.append(strCell("P$n", r.file))
            sb.append("</row>")
        }
        sb.append("</sheetData>")
        sb.append("""<autoFilter ref="A1:P${rows.size + 1}"/></worksheet>""")
        return sb.toString()
    }

    private fun col(i: Int) = ('A' + i).toString()

    private fun numCell(ref: String, v: String, style: Int = 0) =
        """<c r="$ref"${if (style > 0) """ s="$style"""" else ""}><v>$v</v></c>"""

    private fun strCell(ref: String, v: String, style: Int = 0) =
        if (v.isEmpty()) "" else
            """<c r="$ref" t="inlineStr"${if (style > 0) """ s="$style"""" else ""}><is><t xml:space="preserve">${xml(v)}</t></is></c>"""

    private fun xml(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    private fun unxml(s: String) = s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
        .replace("&apos;", "'").replace("&amp;", "&")

    /** Liest das erste Blatt als Zeilen von Zellen (Text; Zahlen als Rohwert, z. B. Datum als Seriennummer). */
    fun read(bytes: ByteArray): List<List<String>> {
        val files = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zin ->
            var e = zin.nextEntry
            while (e != null) {
                if (e.name.endsWith(".xml")) files[e.name] = String(zin.readBytes(), Charsets.UTF_8)
                e = zin.nextEntry
            }
        }
        val shared = files["xl/sharedStrings.xml"]?.let { x ->
            Regex("<si>(.*?)</si>", RegexOption.DOT_MATCHES_ALL).findAll(x).map { m ->
                Regex("<t[^>]*>(.*?)</t>", RegexOption.DOT_MATCHES_ALL).findAll(m.groupValues[1])
                    .joinToString("") { unxml(it.groupValues[1]) }
            }.toList()
        } ?: emptyList()
        val sheetXml = files["xl/worksheets/sheet1.xml"]
            ?: files.entries.firstOrNull { it.key.startsWith("xl/worksheets/") }?.value
            ?: return emptyList()
        val rows = mutableListOf<List<String>>()
        for (rm in Regex("<row\\b[^>]*>(.*?)</row>", RegexOption.DOT_MATCHES_ALL).findAll(sheetXml)) {
            val cells = mutableMapOf<Int, String>()
            for (cm in Regex("<c\\b([^>]*?)(?:/>|>(.*?)</c>)", RegexOption.DOT_MATCHES_ALL).findAll(rm.groupValues[1])) {
                val attrs = cm.groupValues[1]
                val body = cm.groupValues[2]
                val ref = Regex("""r="([A-Z]+)\d+"""").find(attrs)?.groupValues?.get(1) ?: continue
                val type = Regex("""t="(\w+)"""").find(attrs)?.groupValues?.get(1)
                val v = Regex("<v>(.*?)</v>", RegexOption.DOT_MATCHES_ALL).find(body)?.groupValues?.get(1)
                val value = when (type) {
                    "s" -> shared.getOrNull(v?.trim()?.toIntOrNull() ?: -1).orEmpty()
                    "inlineStr" -> Regex("<t[^>]*>(.*?)</t>", RegexOption.DOT_MATCHES_ALL).findAll(body)
                        .joinToString("") { unxml(it.groupValues[1]) }
                    else -> unxml(v.orEmpty())
                }
                cells[colIndex(ref)] = value
            }
            if (cells.isNotEmpty()) rows.add((0..cells.keys.max()).map { cells[it].orEmpty() })
        }
        return rows
    }

    private fun colIndex(letters: String): Int =
        letters.fold(0) { acc, c -> acc * 26 + (c - 'A' + 1) } - 1

    private const val CONTENT_TYPES = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/><Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/></Types>"""
    private const val ROOT_RELS = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>"""
    private const val WORKBOOK = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><workbook xmlns="$NS" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Ausgaben" sheetId="1" r:id="rId1"/></sheets></workbook>"""
    private const val WORKBOOK_RELS = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/></Relationships>"""
    private const val STYLES = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><styleSheet xmlns="$NS"><numFmts count="2"><numFmt numFmtId="164" formatCode="dddd\,\ d\.\ mmmm\ yyyy"/><numFmt numFmtId="165" formatCode="#,##0.00"/></numFmts><fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts><fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills><borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs><cellXfs count="4"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/><xf numFmtId="165" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/><xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/></cellXfs><cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>"""
}
