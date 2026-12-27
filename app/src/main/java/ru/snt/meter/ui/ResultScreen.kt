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
import androidx.compose.ui.Alignment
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
import ru.snt.meter.Repo

@Composable
fun ResultScreen(cropped: Bitmap, onSaved: () -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var ocr by remember { mutableStateOf<OcrEngine.OcrResult?>(null) }
    LaunchedEffect(cropped) { ocr = withContext(Dispatchers.IO) { OcrEngine.recognize(cropped) } }

    var plot by remember { mutableStateOf(Repo.plots.first()) }
    var t1 by remember { mutableStateOf("") }
    var t2 by remember { mutableStateOf("") }
    var total by remember { mutableStateOf("") }

    val twoTariff = (Repo.tariffs[plot] ?: 1) == 2

    // Автоподстановка суммы
    if (twoTariff && t1.isNotEmpty() && t2.isNotEmpty() && total.isEmpty()) {
        total = ((t1.toLongOrNull() ?: 0) + (t2.toLongOrNull() ?: 0)).toString()
    }

    val sum = (t1.toLongOrNull() ?: 0L) + (t2.toLongOrNull() ?: 0L)
    val mismatch = twoTariff && total.toLongOrNull() != null && total.toLongOrNull() != sum
    val filled = if (twoTariff) t1.isNotEmpty() && t2.isNotEmpty() && total.isNotEmpty()
                 else total.isNotEmpty()

    Column(Modifier.fillMaxSize().padding(14.dp).verticalScroll(rememberScrollState())) {
        Text("Проверьте показания", fontSize = 26.sp)
        Spacer(Modifier.height(10.dp))

        // Выбор участка прямо на экране результата (можно поменять перед сохранением)
        PlotPicker(plot) { plot = it }

        Spacer(Modifier.height(10.dp))

        // Фото + рамки того, что реально распознано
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
                    res.boxes.forEach { b ->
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
        if (ocr == null) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
                CircularProgressIndicator(Modifier.height(20.dp), strokeWidth = 2.dp)
                Text("  Распознавание…", fontSize = 14.sp)
            }
        } else {
            Text("Зелёные рамки — что распознала камера", fontSize = 13.sp, Color.Gray)
        }

        Spacer(Modifier.height(10.dp))

        // Подсказки-кандидаты: тап — значение попадает в первое пустое поле
        ocr?.candidates?.takeIf { it.isNotEmpty() }?.let { candidates ->
            Text("Распознанные значения (нажмите, чтобы подставить):", fontSize = 16.sp)
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 120.dp),
                modifier = Modifier.heightIn(max = 150.dp)
            ) {
                items(candidates) { c ->
                    OutlinedButton(
                        onClick = {
                            when {
                                twoTariff && t1.isEmpty() -> t1 = c
                                twoTariff && t2.isEmpty() -> t2 = c
                                else -> total = c
                            }
                        },
                        modifier = Modifier.padding(4.dp).height(48.dp)
                    ) { Text(c, fontSize = 18.sp) }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        if (twoTariff) {
            NumField("Т1", t1) { t1 = it }
            Spacer(Modifier.height(8.dp))
            NumField("Т2", t2) { t2 = it }
            Spacer(Modifier.height(8.dp))
            NumField("Сумма (Т1+Т2)", total) { total = it }
        } else {
            NumField("Показание", total) { total = it }
        }

        if (mismatch) {
            Spacer(Modifier.height(8.dp))
            Text(
                "Проверьте: Т1+Т2 = $sum, а в поле «Сумма» — $total",
                color = Color(0xFFB3261E), fontSize = 17.sp
            )
        } else if (twoTariff && filled) {
            Text("Сумма сходится: $sum", color = Color(0xFF1B6E3F), fontSize = 17.sp)
        }

        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).height(64.dp)) {
                Text("Назад", fontSize = 20.sp)
            }
            Button(
                onClick = {
                    scope.launch {
                        Repo.addReading(
                            context, plot,
                            if (twoTariff) 2 else 1,
                            if (twoTariff) t1.toLongOrNull() else total.toLongOrNull(),
                            if (twoTariff) t2.toLongOrNull() else null,
                            total.toLongOrNull(),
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
