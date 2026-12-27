package ru.snt.meter.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.snt.meter.OcrEngine
import ru.snt.meter.OcrResult
import ru.snt.meter.Repo

@Composable
fun ResultScreen(cropped: Bitmap, onSaved: () -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var ocr by remember { mutableStateOf<OcrResult?>(null) }
    LaunchedEffect(cropped) {
        ocr = withContext(Dispatchers.IO) { OcrEngine.recognize(cropped) }
    }

    var plot by remember { mutableStateOf(Repo.plots.first()) }
    val twoTariff = (Repo.tariffs[plot] ?: 1) == 2

    var t1 by remember { mutableStateOf("") }
    var t2 by remember { mutableStateOf("") }
    var total by remember { mutableStateOf("") }
    var touchedTotal by remember { mutableStateOf(false) }

    LaunchedEffect(plot) {
        t1 = ""
        t2 = ""
        total = ""
        touchedTotal = false
    }

    val t1v = t1.toLongOrNull()
    val t2v = t2.toLongOrNull()
    val sum = if (t1v != null && t2v != null) t1v + t2v else null
    val totalV = total.toLongOrNull()

    LaunchedEffect(sum, touchedTotal, twoTariff) {
        if (twoTariff && sum != null && !touchedTotal) {
            total = sum.toString()
        }
    }

    val mismatch = twoTariff && totalV != null && sum != null && totalV != sum
    val filled = if (twoTariff) (t1v != null && t2v != null && totalV != null) else (totalV != null)

    fun applyCandidate(c: String) {
        if (!twoTariff) {
            total = c
            touchedTotal = true
        } else {
            when {
                t1.isEmpty() -> t1 = c
                t2.isEmpty() -> t2 = c
                else -> {
                    total = c
                    touchedTotal = true
                }
            }
        }
    }

    if (ocr == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    Column(Modifier.fillMaxSize().padding(14.dp).verticalScroll(rememberScrollState())) {
        Text("Проверьте показания", fontSize = 26.sp)
        Spacer(Modifier.height(10.dp))

        PlotPicker(plot) { plot = it }

        Spacer(Modifier.height(10.dp))

        Box(Modifier.fillMaxWidth().aspectRatio(cropped.width.toFloat() / cropped.height)) {
            Image(
                bitmap = cropped.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
            ocr?.let { res ->
                Canvas(Modifier.fillMaxSize()) {
                    val sx = size.width / cropped.width
                    val sy = size.height / cropped.height
                    for (b in res.boxes) {
                        drawRect(
                            Color(0xFF1B6E3F),
                            topLeft = Offset(b.rect.left * sx, b.rect.top * sy),
                            size = Size(b.rect.width() * sx, b.rect.height() * sy),
                            style = Stroke(3f)
                        )
                    }
                }
            }
        }
        Text("Зелёные рамки — что распознала камера", fontSize = 13.sp, color = Color.Gray)

        Spacer(Modifier.height(10.dp))

        val ocrRes = ocr
        if (ocrRes != null && ocrRes.candidates.isNotEmpty()) {
            Text("Распознанные значения (нажмите, чтобы подставить):", fontSize = 16.sp)
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 120.dp),
                modifier = Modifier.heightIn(max = 150.dp)
            ) {
                items(ocrRes.candidates) { c ->
                    OutlinedButton(
                        onClick = { applyCandidate(c) },
                        modifier = Modifier.padding(4.dp).height(48.dp)
                    ) { Text(c, fontSize = 18.sp) }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        if (twoTariff) {
            NumField("Т1", t1) { v -> t1 = v }
            Spacer(Modifier.height(8.dp))
            NumField("Т2", t2) { v -> t2 = v }
            Spacer(Modifier.height(8.dp))
            NumField("Сумма (Т1+Т2)", total) { v -> total = v; touchedTotal = true }
        } else {
            NumField("Показание", total) { v -> total = v; touchedTotal = true }
        }

        if (mismatch) {
            Spacer(Modifier.height(8.dp))
            Text(
                "Проверьте: Т1+Т2 = $sum, а в поле «Сумма» — ${totalV ?: "—"}",
                color = Color(0xFFB3261E),
                fontSize = 17.sp
            )
        } else if (twoTariff && sum != null) {
            Text("Сумма сходится: $sum", color = Color(0xFF1B6E3F), fontSize = 17.sp)
        }

        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.weight(1f).height(64.dp)
            ) { Text("Назад", fontSize = 20.sp) }

            Button(
                onClick = {
                    scope.launch {
                        Repo.addReading(
                            context,
                            plot,
                            if (twoTariff) 2 else 1,
                            if (twoTariff) t1v else totalV,
                            if (twoTariff) t2v else null,
                            totalV,
                            edited = true
                        )
                        onSaved()
                    }
                },
                enabled = filled,
                modifier = Modifier.weight(2f).height(64.dp)
            ) { Text("Сохранить", fontSize = 22.sp) }
        }
        Spacer(Modifier.height(24.dp))
    }
}
