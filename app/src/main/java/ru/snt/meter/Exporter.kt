package ru.snt.meter

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Exporter {

    // Экспортируем последние показания по каждому участку.
    // Если нужен полный журнал - уберите distinctBy ниже.
    fun buildCsv(readings: List<Reading>): String {
        val fmt = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
        val sb = StringBuilder("\uFEFF") // BOM, чтобы Excel понял кириллицу
        sb.append("Участок;Дата;Тип счётчика;Т1;Т2;Сумма;Введено вручную\n")
        readings.sortedBy { Repo.plots.indexOf(it.plot) }
            .distinctBy { it.plot }
            .forEach { r ->
                val type = if (r.tariff == 2) "Двухтарифный" else "Однотарифный"
                sb.append(r.plot).append(';')
                sb.append(fmt.format(Date(r.timestamp))).append(';')
                sb.append(type).append(';')
                sb.append(r.t1?.toString() ?: "").append(';')
                sb.append(r.t2?.toString() ?: "").append(';')
                sb.append(r.total?.toString() ?: "").append(';')
                sb.append(if (r.manualEdit) "да" else "нет").append('\n')
            }
        return sb.toString()
    }

    fun fileName(): String =
        "Показания_" + SimpleDateFormat("MM-yyyy", Locale.getDefault()).format(Date()) + ".csv"

    fun export(context: Context, readings: List<Reading>): String? {
        val name = fileName()
        val data = buildCsv(readings).toByteArray(Charsets.UTF_8)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, "text/csv")
            }
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return null
            context.contentResolver.openOutputStream(uri)?.use { out -> out.write(data) }
            return "Загрузки/$name"
        } else {
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            dir.mkdirs()
            val f = File(dir, name)
            f.writeBytes(data)
            return "Загрузки/$name"
        }
    }
}
