package ru.snt.meter

import android.graphics.Bitmap
import android.graphics.Color
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object OcrEngine {

    data class OcrOutput(val best: String?, val candidates: List<String>)

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private val charMap = mapOf(
        'O' to "0", 'o' to "0", 'О' to "0", 'о' to "0", 'D' to "0", 'Q' to "0",
        'I' to "1", 'l' to "1", 'i' to "1", 'L' to "1", 'Ь' to "1", 'Г' to "1",
        'Z' to "2", 'z' to "2",
        'З' to "3", 'з' to "3", 'E' to "3",
        'Ч' to "4", 'ч' to "4", 'A' to "4", 'У' to "4",
        'S' to "5", 's' to "5", '$' to "5",
        'G' to "6", 'б' to "6", 'b' to "6",
        'T' to "7", '?' to "7",
        'B' to "8", '&' to "8", 'В' to "8",
        'g' to "9", 'q' to "9", 'Р' to "9"
    )

    /** Нормализует строку: буквы-двойники -> цифры, остальное отбрасывается. */
    private fun digitsOf(s: String): String {
        val sb = StringBuilder()
        s.uppercase().forEach { ch ->
            when {
                ch.isDigit() -> sb.append(ch)
                charMap.containsKey(ch) -> sb.append(charMap[ch])
            }
        }
        return sb.toString()
    }

    /** Показание может быть только целым числом от 1 до 999999. */
    const val MAX_READING = 999999L

    private fun isValidReading(s: String): Boolean {
        if (s.isEmpty() || s.length > 6 || s.any { !it.isDigit() }) return false
        val v = s.toLongOrNull() ?: return false
        return v in 1..MAX_READING
    }

    /** Разбирает строку на допустимые числа: слова-токены целиком и общая склейка. */
    private fun validNumbers(line: String): List<String> {
        val out = LinkedHashSet<String>()
        // токены, разделённые пробелами, точками, запятыми, дефисами и т.п.
        line.split(Regex("[^0-9A-Za-z\u0400-\u04FF$&?]+")).forEach { tok ->
            val d = digitsOf(tok)
            if (isValidReading(d)) out.add(d)
        }
        // вся строка подряд — только если она сама валидное число
        val joined = digitsOf(line)
        if (isValidReading(joined)) out.add(joined)
        return out.toList()
    }

    private suspend fun recognizeBitmap(bmp: Bitmap): List<String> {
        val image = InputImage.fromBitmap(bmp, 0)
        return withContext(Dispatchers.IO) {
            try {
                val res = recognizer.process(image).await()
                res.textBlocks.flatMap { it.lines }.map { it.text }
            } catch (e: Exception) {
                emptyList()
            }
        }
    }

    /** Подготовка вариантов: оригинал, увеличенный контрастный ч/б, инверсия. */
    private fun passes(src: Bitmap): List<Bitmap> {
        val out = mutableListOf(src)
        val scaled = scaleUp(src)
        out.add(toGrayscale(scaled, invert = false))
        out.add(toGrayscale(scaled, invert = true))
        return out
    }

    private fun scaleUp(src: Bitmap): Bitmap {
        // высота строки ~40px комфортна для ML Kit; растягиваем мелкие кропы
        val target = 240
        if (src.height >= target) return src
        val k = target.toFloat() / src.height
        return Bitmap.createScaledBitmap(
            src,
            (src.width * k).roundToInt().coerceAtLeast(src.width),
            target, true
        )
    }

    private fun toGrayscale(src: Bitmap, invert: Boolean): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(src.width * src.height)
        src.getPixels(pixels, 0, src.width, 0, 0, src.width, src.height)
        // мин-макс контраст по яркости
        var mn = 255
        var mx = 0
        for (p in pixels) {
            val v = (Color.red(p) + Color.green(p) + Color.blue(p)) / 3
            if (v < mn) mn = v
            if (v > mx) mx = v
        }
        val range = max(1, mx - mn)
        for (i in pixels.indices) {
            val p = pixels[i]
            var v = (Color.red(p) + Color.green(p) + Color.blue(p)) / 3
            v = ((v - mn) * 255 / range)
            if (invert) v = 255 - v
            val argb = Color.rgb(v, v, v)
            pixels[i] = argb
        }
        out.setPixels(pixels, 0, src.width, 0, 0, src.width, src.height)
        return out
    }

    /** Распознавание с тремя проходами и объединением кандидатов. */
    suspend fun recognize(src: Bitmap): OcrOutput = withContext(Dispatchers.IO) {
        val raw = mutableListOf<String>()
        passes(src).forEach { bmp ->
            raw.addAll(recognizeBitmap(bmp))
        }
        val candidates = LinkedHashSet<String>()
        raw.forEach { line ->
            validNumbers(line).forEach { candidates.add(it) }
        }
        // вариант "все цифры подряд" — только если это допустимое число
        validNumbers(raw.joinToString(" ")).forEach { candidates.add(it) }
        val best = candidates.maxByOrNull { c ->
            // приоритет: длина 4..6, затем близость к "круглому" счёту
            if (c.length in 4..6) 100 - c.length else c.length
        }
        OcrOutput(best, candidates.toList())
    }

    /** Автопоиск зоны показаний: строки с цифрами объединяются в прямоугольник. */
    suspend fun detectZone(src: Bitmap): android.graphics.Rect? = withContext(Dispatchers.IO) {
        try {
            val image = InputImage.fromBitmap(src, 0)
            val res = recognizer.process(image).await()
            var l = Int.MAX_VALUE; var t = Int.MAX_VALUE; var r = Int.MIN_VALUE; var b = Int.MIN_VALUE
            var found = false
            res.textBlocks.forEach { block ->
                block.lines.forEach { line ->
                    if (digitsOf(line.text).length >= 3) {
                        val bb = line.boundingBox ?: return@forEach
                        found = true
                        l = min(l, bb.left); t = min(t, bb.top)
                        r = max(r, bb.right); b = max(b, bb.bottom)
                    }
                }
            }
            if (!found) return@withContext null
            // запас по краям 20% ширины/высоты зоны
            val dw = ((r - l) * 0.2).roundToInt()
            val dh = ((b - t) * 0.5).roundToInt()
            val left = max(0, l - dw)
            val top = max(0, t - dh)
            val right = min(src.width, r + dw)
            val bottom = min(src.height, b + dh)
            android.graphics.Rect(left, top, right, bottom)
        } catch (e: Exception) {
            null
        }
    }
}
