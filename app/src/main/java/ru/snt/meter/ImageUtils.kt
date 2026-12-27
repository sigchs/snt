package ru.snt.meter

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.File

object ImageUtils {

    /**
     * Надёжная загрузка фото по URI (галерея, камера, облачные провайдеры).
     * Схема: сначала копируем поток в локальный файл кеша (некоторые
     * провайдеры и оболочки телефонов отдают одноразовый или «медленный»
     * поток), затем декодируем из файла с запасными вариантами.
     */
    fun decodeScaled(context: Context, uri: Uri, maxSide: Int = 2048): Bitmap? {
        return try {
            val cacheFile = File(context.cacheDir, "picked_${'$'}{System.currentTimeMillis()}.img")
            val copied = try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    cacheFile.outputStream().use { input.copyTo(it) }
                } != null && cacheFile.length() > 0
            } catch (t: Throwable) {
                false
            }
            val bmp: Bitmap? = if (copied) {
                decodeFileScaled(cacheFile, maxSide)
            } else {
                decodeUriDirect(context, uri, maxSide)
            }
            cacheFile.delete()
            bmp
        } catch (t: Throwable) {
            null
        }
    }

    /** Декодирование из файла по размеру с запасными вариантами. */
    private fun decodeFileScaled(file: File, maxSide: Int): Bitmap? {
        // 1) с масштабированием по заранее прочитанным границам
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val raw = BitmapFactory.decodeFile(file.absolutePath, opts)
            if (raw != null) return finish(raw, file.absolutePath, maxSide)
        }
        // 2) декодирование целиком (может упасть по памяти — ловим)
        return try {
            val raw = BitmapFactory.decodeFile(file.absolutePath) ?: return null
            finish(raw, file.absolutePath, maxSide)
        } catch (e: OutOfMemoryError) {
            null
        }
    }

    /** Запасной путь: декодирование напрямую из контент-URI. */
    private fun decodeUriDirect(context: Context, uri: Uri, maxSide: Int): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        try {
            resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
        } catch (t: Throwable) { }
        if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            try {
                val raw = resolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
                if (raw != null) return finish(raw, null, maxSide)
            } catch (t: Throwable) { }
        }
        // последний вариант: файловый дескриптор
        return try {
            val fd = resolver.openFileDescriptor(uri, "r") ?: return null
            val bmp = BitmapFactory.decodeFileDescriptor(fd.fileDescriptor)
            fd.close()
            bmp?.let { finish(it, null, maxSide) }
        } catch (t: Throwable) {
            null
        }
    }

    /** Поворот по EXIF и финальное масштабирование до maxSide. */
    private fun finish(bitmap: Bitmap, filePath: String?, maxSide: Int): Bitmap {
        val rotated = try {
            rotate(bitmap, rotationForFile(filePath).toFloat())
        } catch (t: Throwable) {
            bitmap
        }
        return downscale(rotated, maxSide)
    }

    private fun rotationForFile(filePath: String?): Int {
        if (filePath == null) return 0
        return try {
            when (ExifInterface(filePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } catch (t: Throwable) {
            0
        }
    }

    fun rotate(bitmap: Bitmap, degrees: Float): Bitmap {
        if (degrees % 360f == 0f) return bitmap
        val m = Matrix().apply { postRotate(degrees) }
        return try {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, m, true)
        } catch (e: Exception) {
            bitmap
        }
    }

    fun downscale(bitmap: Bitmap, maxSide: Int): Bitmap {
        val max = maxOf(bitmap.width, bitmap.height)
        if (max <= maxSide) return bitmap
        val k = maxSide.toFloat() / max
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * k).toInt().coerceAtLeast(1),
            (bitmap.height * k).toInt().coerceAtLeast(1),
            true
        )
    }

    fun crop(bitmap: Bitmap, rect: android.graphics.Rect): Bitmap {
        val l = rect.left.coerceIn(0, bitmap.width - 1)
        val t = rect.top.coerceIn(0, bitmap.height - 1)
        val r = rect.right.coerceIn(l + 1, bitmap.width)
        val b = rect.bottom.coerceIn(t + 1, bitmap.height)
        return try {
            Bitmap.createBitmap(bitmap, l, t, r - l, b - t)
        } catch (e: Exception) {
            bitmap
        }
    }
}
