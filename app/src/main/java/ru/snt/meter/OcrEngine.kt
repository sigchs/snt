package ru.snt.meter

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await

data class OcrCandidate(val raw: String, val digits: String)

class OcrResult(val fullText: String, val candidates: List<OcrCandidate>)

object OcrEngine {
    private val client by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun recognize(bitmap: Bitmap): OcrResult {
        val text = client.process(InputImage.fromBitmap(bitmap, 0)).await()
        val list = mutableListOf<OcrCandidate>()
        for (block in text.textBlocks) {
            for (line in block.lines) {
                val d = normalize(line.text)
                if (d.isNotEmpty()) list.add(OcrCandidate(line.text, d))
            }
        }
        if (list.isEmpty()) {
            val d = normalize(text.text)
            if (d.isNotEmpty()) list.add(OcrCandidate(text.text, d))
        }
        return OcrResult(text.text, list.distinctBy { it.digits })
    }

    fun normalize(raw: String): String {
        val map = mapOf(
            'О' to '0', 'о' to '0', 'O' to '0', 'o' to '0',
            'З' to '3', 'з' to '3', 'Б' to '6', 'б' to '6',
            'Т' to '7', 'l' to '1', 'I' to '1'
        )
        val sb = StringBuilder()
        for (c in raw) {
            when {
                c.isDigit() -> sb.append(c)
                c == '.' || c == ',' || c == '-' -> sb.append('.')
                else -> {
                    val r = map[c]
                    if (r != null) sb.append(r)
                }
            }
        }
        return sb.toString().trim('.', ' ')
    }
}
