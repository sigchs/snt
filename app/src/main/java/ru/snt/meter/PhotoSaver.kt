package ru.snt.meter

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import java.io.File

/** Сохраняет фото в альбом галереи "Месяц Год" (Pictures/<Месяц Год>). */
object PhotoSaver {

    fun saveToAlbum(c: Context, source: File, month: String = Months.current()): String? {
        return try {
            val album = Months.albumName(month)
            val name = "SNT_${System.currentTimeMillis()}.jpg"
            val cr = c.contentResolver
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/$album")
                }
                val uri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
                cr.openOutputStream(uri)?.use { out -> source.inputStream().use { it.copyTo(out) } }
                    ?: return null
                name
            } else {
                // Android 7–9: нужен WRITE_EXTERNAL_STORAGE, запрашивается на экране съёмки
                @Suppress("DEPRECATION")
                val dir = File(android.os.Environment.getExternalStoragePublicDirectory(
                    android.os.Environment.DIRECTORY_PICTURES), album)
                if (!dir.exists()) dir.mkdirs()
                val f = File(dir, name)
                source.copyTo(f, overwrite = true)
                @Suppress("DEPRECATION")
                android.media.MediaScannerConnection.scanFile(c, arrayOf(f.absolutePath), arrayOf("image/jpeg"), null)
                name
            }
        } catch (e: Exception) {
            null
        }
    }
}
