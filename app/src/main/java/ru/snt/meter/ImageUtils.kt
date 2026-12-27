package ru.snt.meter

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.File

sealed class ImageSource {
    data class FromFile(val file: File) : ImageSource()
    data class FromUri(val uri: Uri) : ImageSource()
}

object ImageUtils {

    fun decodeScaled(context: Context, source: ImageSource, maxDim: Int = 2200): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        when (source) {
            is ImageSource.FromFile -> BitmapFactory.decodeFile(source.file.absolutePath, bounds)
            is ImageSource.FromUri ->
                context.contentResolver.openInputStream(source.uri)?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
        }

        val exif: ExifInterface? = when (source) {
            is ImageSource.FromFile ->
                runCatching { ExifInterface(source.file.absolutePath) }.getOrNull()
            is ImageSource.FromUri ->
                context.contentResolver.openInputStream(source.uri)?.let {
                    runCatching { ExifInterface(it) }.getOrNull()
                }
        }
        val rotation = exif?.rotationDegrees ?: 0

        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxDim || bounds.outHeight / (sample * 2) >= maxDim) sample *= 2

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val raw: Bitmap? = when (source) {
            is ImageSource.FromFile -> BitmapFactory.decodeFile(source.file.absolutePath, decodeOpts)
            is ImageSource.FromUri ->
                context.contentResolver.openInputStream(source.uri)?.use {
                    BitmapFactory.decodeStream(it, null, decodeOpts)
                }
        } ?: return null

        return if (rotation != 0) {
            val m = Matrix().apply { postRotate(rotation.toFloat()) }
            Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
        } else raw
    }

    fun crop(src: Bitmap, left: Int, top: Int, right: Int, bottom: Int): Bitmap {
        val l = left.coerceIn(0, src.width - 1)
        val t = top.coerceIn(0, src.height - 1)
        val r = right.coerceIn(l + 1, src.width)
        val b = bottom.coerceIn(t + 1, src.height)
        return Bitmap.createBitmap(src, l, t, r - l, b - t)
    }
}
