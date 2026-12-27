package ru.snt.meter

import android.graphics.Bitmap
import android.graphics.RectF
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.russian.RussianTextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class RecognizedBox(val rect: RectF, val text: String)
data class OcrResult(val boxes: List<RecognizedBox>, val candidates: List<String>)

object OcrEngine {
    private val client by lazy {
        TextRecognition.getClient(RussianTextRecognizerOptions.Builder().build())
    }

    suspend fun recognize(bitmap: Bitmap): OcrResult = withContext(Dispatchers.IO) {
        val input = InputImage.fromBitmap(bitmap, 0)
        val vision = Tasks.await(client.process(input))

        val boxes = vision.textBlocks.mapNotNull { b ->
            val r = b.boundingBox ?: return@mapNotNull null
            RecognizedBox(RectF(r.left.toFloat(), r.top.toFloat(), r.right.toFloat(), r.bottom.toFloat()), b.text)
        }

        val seen = LinkedHashSet<String>()
        for (b in boxes) {
            b.text.split(Regex("[^0-9]")).forEach { part -> if (part.length >= 3) seen.add(part) }
        }

        // Если модель ошиблась в символах — пробуем «спасти» цифры заменой похожих букв.
        for (b in boxes) {
            val cleaned = clean(b.text)
            cleaned.split(Regex("[^0-9]")).forEach { part -> if (part.length >= 3) seen.add(part) }
        }

        OcrResult(boxes, seen.toList())
    }

    // Типичные подмены OCR: О/о/D → 0, l/I/| → 1, З → 3, S → 5, б → 6, Т → 7, В/B → 8 и т.д.
    private val subst = mapOf(
        'О' to '0', 'о' to '0', 'O' to '0', 'o' to '0', 'D' to '0', 'Q' to '0', 'U' to '0',
        'l' to '1', 'I' to '1', '|' to '1', 'i' to '1', '!' to '1', '[' to '1', ']' to '1',
        'Z' to '2', 'z' to '2',
        'З' to '3', 'з' to '3', 'Э' to '3',
        'А' to '4', 'A' to '4', 'Ч' to '4', 'ч' to '4',
        'S' to '5', 's' to '5',
        'б' to '6', 'G' to '6', 'b' to '6',
        'Т' to '7', 'T' to '7',
        'B' to '8', 'В' to '8',
        'g' to '9', 'q' to '9'
    )

    private fun clean(s: String): String = buildString {
        for (c in s) append(subst[c] ?: c)
    }
}
