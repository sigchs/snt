package ru.snt.meter

import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Минимальный писатель .xlsx без внешних библиотек. */
object XlsxWriter {

    /** rows: строки значений; widths: ширина каждого столбца (в символах). */
    fun write(target: File, rows: List<List<String>>, widths: List<Double>) {
        val nCols = maxOf(widths.size, rows.maxOfOrNull { it.size } ?: 0)
        val colsXml = StringBuilder()
        for (i in 1..nCols) {
            val w = widths.getOrNull(i - 1) ?: 10.0
            colsXml.append("""<col min="$i" max="$i" width="${fmt(w)}" customWidth="1"/>""")
        }

        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
<cols>""").append(colsXml).append("</cols><sheetData>")
        rows.forEachIndexed { rIdx, row ->
            sb.append("""<row r="""").append(rIdx + 1).append("">")
            row.forEachIndexed { cIdx, v ->
                val ref = colName(cIdx) + (rIdx + 1)
                val esc = v.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                    .replace("\u0022", "&quot;")
                sb.append("""<c r="$ref" t="inlineStr"><is><t xml:space="preserve">""")
                    .append(esc).append("</t></is></c>")
            }
            sb.append("</row>")
        }
        sb.append("</sheetData></worksheet>")

        val sheet1 = sb.toString()
        val workbook = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
<sheets><sheet name="Показания" sheetId="1" r:id="rId1"/></sheets></workbook>"""
        val workbookRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
</Relationships>"""
        val rootRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
<Default Extension="xml" ContentType="application/xml"/>
<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
<Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>"""

        target.parentFile?.mkdirs()
        ZipOutputStream(FileOutputStream(target)).use { z ->
            fun put(name: String, data: String) {
                z.putNextEntry(ZipEntry(name))
                z.write(data.toByteArray(Charsets.UTF_8))
                z.closeEntry()
            }
            put("[Content_Types].xml", contentTypes)
            put("_rels/.rels", rootRels)
            put("xl/workbook.xml", workbook)
            put("xl/_rels/workbook.xml.rels", workbookRels)
            put("xl/worksheets/sheet1.xml", sheet1)
        }
    }

    private fun colName(idx: Int): String {
        var i = idx
        val sb = StringBuilder()
        while (true) {
            sb.insert(0, ('A' + i % 26))
            i = i / 26 - 1
            if (i < 0) break
        }
        return sb.toString()
    }

    private fun fmt(w: Double) = String.format(java.util.Locale.US, "%.2f", w)
}
