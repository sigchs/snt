package ru.snt.meter

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object Exporter {

    private val HEADERS = listOf("№", "Участок", "Дата", "Время", "Тариф", "Т1", "Т2", "Сумма", "Фото")

    fun buildXlsx(readings: List<Reading>): ByteArray {
        val sdfD = SimpleDateFormat("dd.MM.yyyy", Locale.US)
        val sdfT = SimpleDateFormat("HH:mm", Locale.US)
        val rows = mutableListOf<List<String>>()
        rows.add(HEADERS)
        readings.forEachIndexed { i, r ->
            rows.add(
                listOf(
                    (i + 1).toString(),
                    r.plot.toString(),
                    sdfD.format(Date(r.time)),
                    sdfT.format(Date(r.time)),
                    r.tariff.toString(),
                    r.t1,
                    r.t2,
                    r.sum,
                    r.photos.joinToString("; ")
                )
            )
        }
        val widths = IntArray(HEADERS.size)
        for (row in rows) for (j in row.indices) {
            widths[j] = maxOf(widths[j], row[j].length + 3)
        }

        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zip ->
            fun put(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            put("[Content_Types].xml", CONTENT_TYPES)
            put("_rels/.rels", ROOT_RELS)
            put("xl/workbook.xml", WORKBOOK)
            put("xl/_rels/workbook.xml.rels", WORKBOOK_RELS)
            put("xl/styles.xml", STYLES)
            put("xl/worksheets/sheet1.xml", sheetXml(rows, widths))
        }
        return bos.toByteArray()
    }

    private fun colLetter(index: Int): String {
        val sb = StringBuilder()
        var n = index
        while (n >= 0) {
            sb.insert(0, ('A' + n % 26))
            n = n / 26 - 1
        }
        return sb.toString()
    }

    private fun esc(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun sheetXml(rows: List<List<String>>, widths: IntArray): String {
        val sb = StringBuilder()
        sb.append(
            "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n" +
            "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><cols>"
        )
        for (j in widths.indices) {
            sb.append("<col min=\"").append(j + 1)
                .append("\" max=\"").append(j + 1)
                .append("\" width=\"").append(widths[j])
                .append("\" customWidth=\"1\"/>")
        }
        sb.append("</cols><sheetData>")
        for (i in rows.indices) {
            sb.append("<row r=\"").append(i + 1).append("\">")
            for (j in rows[i].indices) {
                val ref = colLetter(j) + (i + 1)
                sb.append("<c r=\"").append(ref).append("\"")
                if (i == 0) sb.append(" s=\"1\"")
                sb.append(" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                sb.append(esc(rows[i][j]))
                sb.append("</t></is></c>")
            }
            sb.append("</row>")
        }
        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    private val CONTENT_TYPES = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
<Default Extension="xml" ContentType="application/xml"/>
<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
<Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>"""

    private val ROOT_RELS = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

    private val WORKBOOK = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
<sheets><sheet name="Показания" sheetId="1" r:id="rId1"/></sheets>
</workbook>"""

    private val WORKBOOK_RELS = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

    private val STYLES = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
<fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts>
<fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills>
<borders count="1"><border/></borders>
<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
<cellXfs count="2"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/></cellXfs>
</styleSheet>"""

    /** Сохраняет файл в «Загрузки», возвращает путь или описание ошибки. */
    fun save(context: Context, bytes: ByteArray): String {
        val name = "SNTMeter_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".xlsx"
        if (Build.VERSION.SDK_INT < 29) {
            return legacySave(context, name, bytes)
        }
        val resolver = context.contentResolver
        return try {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return legacySave(context, name, bytes)
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: return legacySave(context, name, bytes)
            val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
            "Загрузки/" + name
        } catch (e: Exception) {
            legacySave(context, name, bytes)
        }
    }

    private fun legacySave(context: Context, name: String, bytes: ByteArray): String {
        return try {
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (!dir.exists()) dir.mkdirs()
            val f = File(dir, name)
            FileOutputStream(f).use { it.write(bytes) }
            "Загрузки/" + name
        } catch (e: Exception) {
            "ошибка сохранения: " + e.message
        }
    }
}
