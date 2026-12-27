package ru.snt.meter

import android.content.Context
import android.os.Environment
import java.io.File

/** Экспорт показаний в Excel (.xlsx) с выравниванием ширины столбцов. */
object Exporter {

    data class ExportedFile(val file: File, val displayPath: String)

    fun export(c: Context, month: String?): ExportedFile? {
        val months = if (month != null) listOf(month) else Repo.storedMonths(c).sortedDescending()
        if (months.isEmpty()) return null

        val rows = mutableListOf<List<String>>()
        val header = listOf("№", "Участок", "Тариф", "Т1", "Т2", "Сумма", "Фото")
        rows.add(header)
        var n = 0
        months.forEach { m ->
            Repo.readingsForMonth(c, m).forEach { r ->
                n++
                val sum = r.sum ?: sumOf(r.t1, r.t2, r.tariff)
                val photoTxt = r.photos.joinToString(" ")
                rows.add(listOf(
                    n.toString(),
                    "Участок № ${r.plot}",
                    r.tariff.toString(),
                    r.t1 ?: "",
                    r.t2 ?: "",
                    sum,
                    photoTxt
                ))
            }
        }
        if (rows.size == 1) return null

        // ширина столбца = максимальная длина значения в нём + запас
        val widths = (0 until rows[0].size).map { col ->
            val maxLen = rows.maxOfOrNull { row ->
                row.getOrNull(col)?.length ?: 0
            } ?: 0
            (maxLen + 3).coerceAtLeast(8.0).toDouble()
        }

        val monthForName = month ?: Months.current()
        val base = Months.exportName(monthForName) + ".xlsx"

        return saveToDownloads(c, base, rows, widths)
    }

    private fun sumOf(t1: String?, t2: String?, tariff: Int): String {
        val a = digits(t1) ?: "0"
        if (tariff != 2 || t2 == null) return a
        val b = digits(t2) ?: "0"
        return try {
            (a.toLong() + b.toLong()).toString()
        } catch (e: Exception) {
            a
        }
    }

    private fun digits(s: String?): String? {
        if (s == null) return null
        val d = s.filter { it.isDigit() }
        return if (d.isEmpty()) null else d
    }

    private fun saveToDownloads(c: Context, base: String, rows: List<List<String>>, widths: List<Double>): ExportedFile? {
        val cacheFile = File(c.cacheDir, base)
        XlsxWriter.write(cacheFile, rows, widths)
        return try {
            val cr = c.contentResolver
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                val values = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.Downloads.DISPLAY_NAME, base)
                    put(android.provider.MediaStore.Downloads.MIME_TYPE,
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                    put(android.provider.MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                val uri = cr.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return localOnly(cacheFile, base)
                cr.openOutputStream(uri)?.use { out -> cacheFile.inputStream().use { it.copyTo(out) } }
                    ?: return localOnly(cacheFile, base)
                ExportedFile(cacheFile, "Загрузки/$base")
            } else {
                @Suppress("DEPRECATION")
                val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                dir.mkdirs()
                val f = File(dir, base)
                cacheFile.copyTo(f, overwrite = true)
                ExportedFile(cacheFile, "Загрузки/$base")
            }
        } catch (e: Exception) {
            localOnly(cacheFile, base)
        }
    }

    private fun localOnly(f: File, base: String): ExportedFile =
        ExportedFile(f, "приложение/$base")
}
