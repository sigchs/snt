package ru.snt.meter

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PhotoSaver {

    /** Сохраняет фото в альбом "Месяц Год" (например, "Декабрь 2026") в галерее. */
    fun saveToAlbum(context: Context, bitmap: Bitmap): String? {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val album = SimpleDateFormat("MMMM yyyy", Locale("ru")).format(Date())
            .replaceFirstChar { it.uppercase() }
        val fileName = "SNTMeter_" + stamp + ".jpg"
        val resolver = context.contentResolver
        return try {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= 29) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/" + album)
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return legacySave(context, bitmap, album, fileName)
            val ok = resolver.openOutputStream(uri)?.use {
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it)
            } ?: false
            if (!ok) return legacySave(context, bitmap, album, fileName)
            if (Build.VERSION.SDK_INT >= 29) {
                val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
            }
            album + "/" + fileName
        } catch (e: Exception) {
            legacySave(context, bitmap, album, fileName)
        }
    }

    private fun legacySave(context: Context, bitmap: Bitmap, album: String, fileName: String): String? {
        return try {
            val dir = File(
                android.os.Environment.getExternalStoragePublicDirectory(
                    android.os.Environment.DIRECTORY_PICTURES
                ),
                album
            )
            if (!dir.exists()) dir.mkdirs()
            val f = File(dir, fileName)
            FileOutputStream(f).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            album + "/" + fileName
        } catch (e: Exception) {
            null
        }
    }
}
