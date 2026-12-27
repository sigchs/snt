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
        var rotation = 0

        when (source) {
            is ImageSource.FromFile -> {
                BitmapFactory.decodeFile(source.file.absolutePath, bounds)
                rotation = runCatching {
                    ExifInterface(source.file.absolutePath).rotationDegrees
                }.getOrDefault(0)
            }
            is ImageSource.FromUri -> {
                context.contentResolver.openInputStream(source.uri)?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
                rotation = context.contentResolver.openInputStream(source.uri)?.let { stream ->
                    runCatching { ExifInterface(stream).rotationDegrees }.getOrDefault(0)
                } ?: 0
            }
        }

        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxDim || bounds.outHeight / (sample * 2) >= maxDim) {
            sample *= 2
        }

        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val raw: Bitmap? = when (source) {
            is ImageSource.FromFile ->
                BitmapFactory.decodeFile(source.file.absolutePath, opts)
            is ImageSource.FromUri ->
                context.contentResolver.openInputStream(source.uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
        }
        if (raw == null) return null

        if (rotation != 0) {
            val m = Matrix().apply { postRotate(rotation.toFloat()) }
            return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
        }
        return raw
    }

    fun crop(src: Bitmap, left: Int, top: Int, right: Int, bottom: Int): Bitmap {
        val l = left.coerceIn(0, src.width - 1)
        val t = top.coerceIn(0, src.height - 1)
        val r = right.coerceIn(l + 1, src.width)
        val b = bottom.coerceIn(t + 1, src.height)
        return Bitmap.createBitmap(src, l, t, r - l, b - t)
    }
}
