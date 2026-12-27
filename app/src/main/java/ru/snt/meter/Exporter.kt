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
        sb.append("Участок;Дата;Тип счетчика;Т1;Т2;Сумма;Введено вручную\n")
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

    fun export(context: Context, readings: List<Reading>): String? {
        val month = SimpleDateFormat("MM-yyyy", Locale.getDefault()).format(Date())
        val fileName = "Показания_$month.csv"
        val data = buildCsv(readings).toByteArray(Charsets.UTF_8)

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "text/csv")
            }
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return null
            context.contentResolver.openOutputStream(uri)?.use { it.write(data) }
            "Загрузки/$fileName"
        } else {
            // Android 8–9: пишем в папку приложения, её видно в любом проводнике
            val dir = context.getExternalFilesDir(null) ?: return null
            File(dir, fileName).writeBytes(data)
            "Android/data/ru.snt.meter/files/$fileName"
        }
    }
}
