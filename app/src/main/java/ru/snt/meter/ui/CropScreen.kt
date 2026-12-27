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
import androidx.compose.ui.geometry.Rect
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
import kotlin.math.sqrt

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

    var crop by remember { mutableStateOf(Rect(0.10f, 0.10f, 0.90f, 0.90f)) }
    var dragCorner by remember { mutableStateOf<Int?>(null) }
    var viewSize by remember { mutableStateOf(IntSize.Zero) }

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
                    .onSizeChanged { viewSize = it }
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { pos ->
                                dragCorner = nearestCorner(pos, viewSize, crop)
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val corner = dragCorner
                                if (corner != null) {
                                    val wpx = viewSize.width.coerceAtLeast(1).toFloat()
                                    val hpx = viewSize.height.coerceAtLeast(1).toFloat()
                                    val x = (change.position.x / wpx).coerceIn(0f, 1f)
                                    val y = (change.position.y / hpx).coerceIn(0f, 1f)
                                    crop = when (corner) {
                                        0 -> crop.copy(
                                            left = x.coerceAtMost(crop.right - 0.05f),
                                            top = y.coerceAtMost(crop.bottom - 0.05f)
                                        )
                                        1 -> crop.copy(
                                            right = x.coerceAtLeast(crop.left + 0.05f),
                                            top = y.coerceAtMost(crop.bottom - 0.05f)
                                        )
                                        2 -> crop.copy(
                                            left = x.coerceAtMost(crop.right - 0.05f),
                                            bottom = y.coerceAtLeast(crop.top + 0.05f)
                                        )
                                        else -> crop.copy(
                                            right = x.coerceAtLeast(crop.left + 0.05f),
                                            bottom = y.coerceAtLeast(crop.top + 0.05f)
                                        )
                                    }
                                }
                            },
                            onDragEnd = { dragCorner = null }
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
                        topLeft = Offset(crop.left * sw, crop.top * sh),
                        size = Size((crop.right - crop.left) * sw, (crop.bottom - crop.top) * sh),
                        style = Stroke(width = 4f)
                    )
                    val corners = listOf(
                        crop.left to crop.top,
                        crop.right to crop.top,
                        crop.left to crop.bottom,
                        crop.right to crop.bottom
                    )
                    for (c in corners) {
                        val cx = c.first * sw
                        val cy = c.second * sh
                        drawCircle(Color.White, radius = 26f, center = Offset(cx, cy))
                        drawCircle(
                            Color(0xFF0B57D0),
                            radius = 26f,
                            center = Offset(cx, cy),
                            style = Stroke(6f)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.weight(1f).height(64.dp)
            ) { Text("Отмена", fontSize = 20.sp) }

            Button(
                onClick = {
                    scope.launch {
                        val cropped = withContext(Dispatchers.IO) {
                            ImageUtils.crop(
                                bmp,
                                (crop.left * bmp.width).toInt(),
                                (crop.top * bmp.height).toInt(),
                                (crop.right * bmp.width).toInt(),
                                (crop.bottom * bmp.height).toInt()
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

private fun nearestCorner(pos: Offset, size: IntSize, r: Rect): Int? {
    val w = size.width.coerceAtLeast(1).toFloat()
    val h = size.height.coerceAtLeast(1).toFloat()
    val corners = listOf(
        r.left * w to r.top * h,
        r.right * w to r.top * h,
        r.left * w to r.bottom * h,
        r.right * w to r.bottom * h
    )
    var best = -1
    var bestD = Float.MAX_VALUE
    corners.forEachIndexed { i, c ->
        val dx = pos.x - c.first
        val dy = pos.y - c.second
        val d = sqrt(dx * dx + dy * dy)
        if (d < bestD) {
            bestD = d
            best = i
        }
    }
    return if (best in 0..3 && bestD < 150f) best else null
}
