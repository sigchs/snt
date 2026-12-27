package ru.snt.meter

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Exporter {

    // Экспортируем последние показания по каждому участку — так таблица
    // всегда актуальна. Если нужен полный журнал — уберите distinctBy ниже.
    fun buildCsv(readings: List<Reading>): String {
        val fmt = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
        val sb = StringBuilder("\uFEFF") // BOM, чтобы Excel понял кириллицу
        sb.append("Участок;Дата;Тип счётчика;Т1;Т2;Сумма;Введено вручную\n")
        readings.sortedBy { Repo.plots.indexOf(it.plot) }
            .distinctBy { it.plot }
            .forEach { r ->
                val type = if (r.tariff == 2) "Двухтарифный" else "Однотарифный"
                sb.append("${r.plot};${fmt.format(Date(r.timestamp))};$type;")
                sb.append("${r.t1 ?: ""};${r.t2 ?: ""};${r.total ?: ""};")
                sb.append(if (r.manualEdit) "да" else "нет").append('\n')
            }
        return sb.toString()
    }

    // Возвращает описание, куда сохранился файл, или null при ошибке.
    fun export(context: Context, readings: List<Reading>): String? {
        val month = SimpleDateFormat("MM-yyyy", Locale.getDefault()).format(Date())
        val fileName = "Показания_$month.csv"
        val data = buildCsv(readings).toByteArray(Charsets.UTF_8)

        return if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "text/csv")
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
            resolver.openOutputStream(uri)?.use { it.write(data) } ?: return null
            "папка «Загрузки»"
        } else {
            val dir = context.getExternalFilesDir(null) ?: return null
            val file = File(dir, fileName)
            file.writeBytes(data)
            file.absolutePath
        }
    }
}
