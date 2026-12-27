package ru.snt.meter.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.snt.meter.ImageSource
import ru.snt.meter.ImageUtils

class CropRect(var l: Float, var t: Float, var r: Float, var b: Float)

@Composable
fun CropScreen(source: ImageSource, onDone: (Bitmap) -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(source) {
        bitmap = withContext(Dispatchers.IO) { ImageUtils.decodeScaled(context, source) }
    }

    val bmp = bitmap
    if (bmp == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val crop = remember { CropRect(0.10f, 0.10f, 0.90f, 0.90f) }
    val viewSize = remember { mutableStateOf(IntSize.Zero) }

    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Text("Обведите область с цифрами — распознается только она", fontSize = 18.sp)
        Spacer(Modifier.height(8.dp))

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val aspect = bmp.width.toFloat() / bmp.height
            val boxAspect = maxWidth.value / maxHeight.value
            val w = if (aspect > boxAspect) maxWidth else maxHeight * aspect
            val h = if (aspect > boxAspect) maxWidth / aspect else maxHeight

            Box(
                Modifier
                    .size(w, h)
                    .onSizeChanged { viewSize.value = it }
                    .pointerInput(Unit) {
                        var handle = -1
                        detectDragGestures(
                            onDragStart = { pos ->
                                handle = nearestHandle(pos, viewSize.value, crop)
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                if (handle >= 0 && viewSize.value.width > 0) {
                                    val sw = viewSize.value.width.toFloat()
                                    val sh = viewSize.value.height.toFloat()
                                    val dx = dragAmount.x / sw
                                    val dy = dragAmount.y / sh
                                    when (handle) {
                                        0 -> {
                                            crop.l = (crop.l + dx).coerceIn(0f, crop.r - 0.05f)
                                            crop.t = (crop.t + dy).coerceIn(0f, crop.b - 0.05f)
                                        }
                                        1 -> {
                                            crop.r = (crop.r + dx).coerceIn(crop.l + 0.05f, 1f)
                                            crop.t = (crop.t + dy).coerceIn(0f, crop.b - 0.05f)
                                        }
                                        2 -> {
                                            crop.l = (crop.l + dx).coerceIn(0f, crop.r - 0.05f)
                                            crop.b = (crop.b + dy).coerceIn(crop.t + 0.05f, 1f)
                                        }
                                        3 -> {
                                            crop.r = (crop.r + dx).coerceIn(crop.l + 0.05f, 1f)
                                            crop.b = (crop.b + dy).coerceIn(crop.t + 0.05f, 1f)
                                        }
                                    }
                                }
                            }
                        )
                    }
            ) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize()
                )
                Canvas(Modifier.fillMaxSize()) {
                    val sw = size.width
                    val sh = size.height
                    drawRect(
                        color = Color(0xCC0B57D0),
                        topLeft = Offset(crop.l * sw, crop.t * sh),
                        size = Size((crop.r - crop.l) * sw, (crop.b - crop.t) * sh),
                        style = Stroke(width = 4f)
                    )
                    handles(crop).forEach { p ->
                        val c = Offset(p.first * sw, p.second * sh)
                        drawCircle(Color.White, radius = 26f, center = c)
                        drawCircle(Color(0xFF0B57D0), radius = 26f, center = c, style = Stroke(6f))
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).height(64.dp)) {
                Text("Отмена", fontSize = 20.sp)
            }
            Button(
                onClick = {
                    scope.launch {
                        val cropped = withContext(Dispatchers.IO) {
                            ImageUtils.crop(
                                bmp,
                                (crop.l * bmp.width).toInt(),
                                (crop.t * bmp.height).toInt(),
                                (crop.r * bmp.width).toInt(),
                                (crop.b * bmp.height).toInt()
                            )
                        }
                        onDone(cropped)
                    }
                },
                modifier = Modifier.weight(2f).height(64.dp)
            ) { Text("Распознать", fontSize = 22.sp) }
        }
    }
}

private fun handles(c: CropRect): List<Pair<Float, Float>> =
    listOf(c.l to c.t, c.r to c.t, c.l to c.b, c.r to c.b)

private fun nearestHandle(pos: Offset, size: IntSize, c: CropRect): Int {
    val sw = size.width.toFloat()
    val sh = size.height.toFloat()
    val corners = handles(c).map { Offset(it.first * sw, it.second * sh) }
    var best = -1
    var bestD = Float.MAX_VALUE
    corners.forEachIndexed { i, p ->
        val d = (pos.x - p.x) * (pos.x - p.x) + (pos.y - p.y) * (pos.y - p.y)
        if (d < bestD) { bestD = d; best = i }
    }
    return if (bestD < 40000f) best else -1
}
