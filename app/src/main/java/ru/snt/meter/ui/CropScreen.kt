package ru.snt.meter.ui

import android.graphics.Rect
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.snt.meter.ImageUtils
import ru.snt.meter.OcrEngine
import ru.snt.meter.Screen
import ru.snt.meter.Session
import ru.snt.meter.nav

@Composable
fun CropScreen() {
    val bitmap = Session.cropBitmap
    if (bitmap == null) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Нет фото для обработки")
            TextButton(onClick = { nav.removeAt(nav.size - 1) }) { Text("Назад") }
        }
        return
    }

    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var container by remember { mutableStateOf(IntSize.Zero) }
    var selStart by remember(bitmap) { mutableStateOf<Offset?>(null) }
    var selEnd by remember(bitmap) { mutableStateOf<Offset?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { container = it }
    ) {
        val scale = if (bitmap.width == 0 || bitmap.height == 0 || container.width == 0) 1f
        else minOf(
            container.width.toFloat() / bitmap.width,
            container.height.toFloat() / bitmap.height
        )
        val w = bitmap.width * scale
        val h = bitmap.height * scale
        val offX = (container.width - w) / 2f
        val offY = (container.height - h) / 2f
        val density = LocalDensity.current
        val imgWidthDp = with(density) { w.toDp() }
        val imgHeightDp = with(density) { h.toDp() }

        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            modifier = Modifier
                .align(Alignment.Center)
                .size(imgWidthDp, imgHeightDp)
        )

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(bitmap) {
                    detectDragGestures(
                        onDragStart = { selStart = it; selEnd = it },
                        onDrag = { change, _ -> selEnd = change.position },
                        onDragEnd = { },
                        onDragCancel = { }
                    )
                }
        ) {
            val s = selStart
            val e = selEnd
            if (s != null && e != null) {
                val left = minOf(s.x, e.x)
                val top = minOf(s.y, e.y)
                val right = maxOf(s.x, e.x)
                val bottom = maxOf(s.y, e.y)
                drawOval(
                    Color.Red,
                    topLeft = Offset(left, top),
                    size = Size(right - left, bottom - top),
                    style = Stroke(width = 5f)
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Text(
                "Обведите цифры пальцем — овал вокруг показаний",
                color = Color.White,
                style = MaterialTheme.typography.bodySmall
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = { selStart = null; selEnd = null },
                    modifier = Modifier.weight(1f)
                ) { Text("Сброс") }
                Button(
                    enabled = !busy,
                    onClick = {
                        val s = selStart
                        val e = selEnd
                        busy = true
                        val cropped = if (s != null && e != null) {
                            val left = ((minOf(s.x, e.x) - offX) / scale)
                                .toInt().coerceIn(0, bitmap.width - 1)
                            val top = ((minOf(s.y, e.y) - offY) / scale)
                                .toInt().coerceIn(0, bitmap.height - 1)
                            val right = ((maxOf(s.x, e.x) - offX) / scale)
                                .toInt().coerceIn(left + 1, bitmap.width)
                            val bottom = ((maxOf(s.y, e.y) - offY) / scale)
                                .toInt().coerceIn(top + 1, bitmap.height)
                            ImageUtils.crop(bitmap, Rect(left, top, right, bottom))
                        } else {
                            bitmap
                        }
                        scope.launch {
                            val res = withContext(Dispatchers.Default) {
                                OcrEngine.recognize(cropped)
                            }
                            Session.croppedBitmap = cropped
                            Session.result = res
                            busy = false
                            nav.add(Screen.Result)
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text(if (busy) "Распознавание…" else "Распознать") }
            }
        }
    }
}
