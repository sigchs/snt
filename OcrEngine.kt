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

    /**
     * Разбирает строку на допустимые числа.
     * Дробная часть (после запятой/точки) отбрасывается: "15988,45" -> "15988".
     */
    private fun validNumbers(line: String): List<String> {
        val out = LinkedHashSet<String>()
        // сначала вычленяем пары "целая,дробная" — оставляем только целую часть
        val fraction = Regex("(\\d{1,6})[,.;:](\\d{1,3})(?!\\d)")
        fraction.findAll(line).forEach { m ->
            val ip = m.groupValues[1]
            if (isValidReading(ip)) out.add(ip)
        }
        val work = line.replace(Regex("\\d{1,6}[,.;:]\\d{1,3}(?!\\d)"), " ")
        // токены, разделённые пробелами и прочими не-цифрами
        work.split(Regex("[^0-9A-Za-z\u0400-\u04FF$&?]+")).forEach { tok ->
            val d = digitsOf(tok)
            if (isValidReading(d)) out.add(d)
        }
        // вся строка подряд — только если это допустимое число
        val joined = digitsOf(work)
        if (isValidReading(joined)) out.add(joined)
        return out.toList()
    }

    /** Убирает шумовые короткие кандидаты, если есть осмысленное длинное число. */
    private fun cleanup(candidates: LinkedHashSet<String>): List<String> {
        if (candidates.any { it.length >= 4 }) {
            candidates.removeAll { it.length <= 2 }
        }
        return candidates.toList()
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

    /**
     * Механические счётчики: дробные разряды (после запятой) выделены красным.
     * Если красная зона есть справа — отрезаем её: в кадре остаются только целые разряды.
     */
    private fun redTrim(src: Bitmap): Bitmap? {
        val w = src.width
        val h = src.height
        if (w < 30 || h < 20) return null
        return try {
            val px = IntArray(w * h)
            src.getPixels(px, 0, w, 0, 0, w, h)
            val colCounts = IntArray(w)
            var redCount = 0
            for (y in 0 until h) {
                val rowOff = y * w
                for (x in 0 until w) {
                    val p = px[rowOff + x]
                    val r = Color.red(p)
                    if (r > 120 && r - Color.green(p) > 50 && r - Color.blue(p) > 50) {
                        redCount++
                        colCounts[x]++
                    }
                }
            }
            // красного слишком мало — это не дробная часть
            if (redCount.toDouble() / (w * h) < 0.003) return null
            val colThr = max(1, h / 40)
            var firstRed = -1
            for (x in 0 until w) {
                if (colCounts[x] >= colThr) { firstRed = x; break }
            }
            if (firstRed <= 0) return null
            // красное в левой части кадра — это логотип/надпись, а не дробная часть
            if (firstRed < w * 0.3) return null
            val cut = (firstRed - w * 0.02).roundToInt().coerceAtLeast(w / 4)
            if (cut >= w - 4) return null
            Bitmap.createBitmap(src, 0, 0, cut, h)
        } catch (e: Exception) {
            null
        }
    }

    /** Проходы распознавания: оригинал, ч/б растянутый, инверсия, бинаризация. */
    private fun passes(src: Bitmap): List<Bitmap> {
        val out = mutableListOf(src)
        val scaled = scaleUp(src)
        out.add(toGrayscale(scaled, invert = false))
        out.add(toGrayscale(scaled, invert = true))
        out.add(toBinary(scaled))
        // красная дробная часть механического счётчика — отдельный набор проходов без неё
        redTrim(src)?.let { trimmed ->
            if (trimmed.width < src.width) {
                val ts = scaleUp(trimmed)
                out.add(toGrayscale(ts, invert = false))
                out.add(toGrayscale(ts, invert = true))
                out.add(toBinary(ts))
            }
        }
        return out
    }

    private fun scaleUp(src: Bitmap): Bitmap {
        // высота строки ~320px даёт ML Kit уверенный захват мелких цифр
        val target = 320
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
            pixels[i] = Color.rgb(v, v, v)
        }
        out.setPixels(pixels, 0, src.width, 0, 0, src.width, src.height)
        return out
    }

    /** Гистограмма яркости — для порога Отсу. */
    private fun histogramOf(src: Bitmap): IntArray {
        val hist = IntArray(256)
        val px = IntArray(src.width * src.height)
        src.getPixels(px, 0, src.width, 0, 0, src.width, src.height)
        for (p in px) {
            val v = (Color.red(p) + Color.green(p) + Color.blue(p)) / 3
            hist[v]++
        }
        return hist
    }

    private fun otsuThreshold(hist: IntArray): Int {
        val total = hist.sum()
        var sum = 0.0
        for (i in 0..255) sum += i * hist[i]
        var sumB = 0.0
        var wB = 0
        var best = 0.0
        var thr = 127
        for (t in 0..255) {
            wB += hist[t]
            if (wB == 0) continue
            val wF = total - wB
            if (wF == 0) break
            sumB += t.toDouble() * hist[t]
            val mB = sumB / wB
            val mF = (sum - sumB) / wF
            val between = wB.toDouble() * wF.toDouble() * (mB - mF) * (mB - mF)
            if (between > best) { best = between; thr = t }
        }
        return thr
    }

    /** Бинаризация с порогом Отсу; тёмный фон инвертируется (цифры становятся тёмными). */
    private fun toBinary(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(src.width * src.height)
        src.getPixels(pixels, 0, src.width, 0, 0, src.width, src.height)
        val hist = histogramOf(src)
        val thr = otsuThreshold(hist)
        val total = pixels.size
        var mean = 0L
        for (p in pixels) mean += (Color.red(p) + Color.green(p) + Color.blue(p)) / 3
        val dark = mean / max(1, total) < 110
        for (i in pixels.indices) {
            val p = pixels[i]
            val v = (Color.red(p) + Color.green(p) + Color.blue(p)) / 3
            var b = if (v > thr) 255 else 0
            if (dark) b = 255 - b
            pixels[i] = Color.rgb(b, b, b)
        }
        out.setPixels(pixels, 0, src.width, 0, 0, src.width, src.height)
        return out
    }

    /** Распознавание по всем проходам; приоритет — результат без красной дробной части. */
    suspend fun recognize(src: Bitmap): OcrOutput = withContext(Dispatchers.IO) {
        val primary = LinkedHashSet<String>()
        val secondary = LinkedHashSet<String>()
        passes(src).forEachIndexed { idx, bmp ->
            val raw = recognizeBitmap(bmp)
            val target = if (idx < 4) primary else secondary
            raw.forEach { line -> validNumbers(line).forEach { target.add(it) } }
            validNumbers(raw.joinToString(" ")).forEach { target.add(it) }
        }
        val candidates = LinkedHashSet<String>()
        cleanup(primary).forEach { candidates.add(it) }
        cleanup(secondary).forEach { candidates.add(it) }
        val best = candidates.maxByOrNull { c ->
            // приоритет: длина 4..6, затем близость к "круглому" счёту
            if (c.length in 4..6) 100 - c.length else c.length
        }
        OcrOutput(best, candidates.toList())
    }

    private class DigitLine(val rect: android.graphics.Rect, val digits: Int) {
        val weight: Int get() = min(digits, 6)
    }

    /**
     * Автопоиск зоны показаний: строки с цифрами группируются в кластеры по вертикали,
     * выбирается самый "цифровой" кластер. Если он занял почти весь кадр —
     * берётся одна самая цифровая строка (защита от выбора всего фото).
     */
    suspend fun detectZone(src: Bitmap): android.graphics.Rect? = withContext(Dispatchers.IO) {
        val fromOriginal = detectZoneOn(src)
        fromOriginal ?: detectZoneOn(invertedForZone(src))
    }

    private suspend fun detectZoneOn(src: Bitmap): android.graphics.Rect? = withContext(Dispatchers.IO) {
        try {
            val image = InputImage.fromBitmap(src, 0)
            val res = recognizer.process(image).await()
            val lines = mutableListOf<DigitLine>()
            res.textBlocks.forEach { block ->
                block.lines.forEach { line ->
                    val d = digitsOf(line.text)
                    val bb = line.boundingBox ?: return@forEach
                    // шум: слишком мелкий текст не участвует в поиске зоны
                    if (d.length >= 3 && bb.height() >= src.height * 0.015) {
                        lines.add(DigitLine(bb, d.length))
                    }
                }
            }
            if (lines.isEmpty()) return@withContext null
            // кластеры: строки, близкие по вертикали (панель счётчика)
            lines.sortBy { it.rect.top }
            val clusters = mutableListOf<MutableList<DigitLine>>()
            lines.forEach { ln ->
                val cur = clusters.lastOrNull()
                val avgH = cur?.map { it.rect.height() }?.average() ?: 0.0
                if (cur != null &&
                    ln.rect.top - cur.last().rect.bottom < 1.2 * max(avgH, ln.rect.height.toDouble())
                ) {
                    cur.add(ln)
                } else {
                    clusters.add(mutableListOf(ln))
                }
            }
            val bestCluster = clusters.maxByOrNull { cl -> cl.sumOf { it.weight } }
                ?: return@withContext null
            var l = bestCluster.minOf { it.rect.left }
            var t = bestCluster.minOf { it.rect.top }
            var r = bestCluster.maxOf { it.rect.right }
            var b = bestCluster.maxOf { it.rect.bottom }
            // защита от "всё фото в рамку": если кластер занял почти весь кадр — одна строка
            if ((r - l) > src.width * 0.85 || (b - t) > src.height * 0.85) {
                val single = bestCluster.maxByOrNull { it.weight } ?: return@withContext null
                l = single.rect.left
                t = single.rect.top
                r = single.rect.right
                b = single.rect.bottom
            }
            val dw = ((r - l) * 0.15).roundToInt()
            val dh = ((b - t) * 0.45).roundToInt().coerceAtLeast(src.height / 40)
            android.graphics.Rect(
                max(0, l - dw),
                max(0, t - dh),
                min(src.width, r + dw),
                min(src.height, b + dh)
            )
        } catch (e: Exception) {
            null
        }
    }

    /** Инвертированная копия: для механических счётчиков с белыми цифрами на тёмном фоне. */
    private fun invertedForZone(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(src.width * src.height)
        src.getPixels(pixels, 0, src.width, 0, 0, src.width, src.height)
        for (i in pixels.indices) {
            val p = pixels[i]
            pixels[i] = Color.rgb(
                255 - Color.red(p),
                255 - Color.green(p),
                255 - Color.blue(p)
            )
        }
        out.setPixels(pixels, 0, src.width, 0, 0, src.width, src.height)
        return out
    }
}
