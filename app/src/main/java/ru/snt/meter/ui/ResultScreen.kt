package ru.snt.meter.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.snt.meter.PhotoSaver
import ru.snt.meter.Reading
import ru.snt.meter.Repo
import ru.snt.meter.Screen
import ru.snt.meter.Session
import ru.snt.meter.nav
import kotlin.math.abs

@Composable
fun ResultScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val res = Session.result
    val cropped = Session.croppedBitmap
    val field = Session.cropField

    if (res == null) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Text("Нет данных распознавания")
            TextButton(onClick = { nav.removeAt(nav.size - 1) }) { Text("Назад") }
        }
        return
    }

    var value by remember(res) { mutableStateOf(res.candidates.firstOrNull()?.digits ?: "") }
    var saving by remember { mutableStateOf(false) }

    val t1 = Session.values["Т1"]?.replace(',', '.')?.toDoubleOrNull()
    val t2 = Session.values["Т2"]?.replace(',', '.')?.toDoubleOrNull()
    val sumVal = value.replace(',', '.').toDoubleOrNull()
    val sumMismatch = field == "Сумма" && Session.tariff == 2 &&
        t1 != null && t2 != null && sumVal != null &&
        abs(t1 + t2 - sumVal) > 0.0001

    val isLast = Session.stepIndex >= Session.steps.size - 1

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text("Проверьте распознавание", style = MaterialTheme.typography.headlineSmall)
        Text("Поле: $field", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))

        cropped?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
        }

        if (res.candidates.isNotEmpty()) {
            Text(
                "Распознанные варианты (нажмите, чтобы подставить):",
                style = MaterialTheme.typography.bodySmall
            )
            res.candidates.take(6).forEach { c ->
                AssistChip(
                    onClick = { value = c.digits },
                    label = { Text(c.raw.ifBlank { c.digits }) }
                )
            }
        } else {
            Text(
                "Цифры не распознаны — введите показание вручную",
                color = MaterialTheme.colorScheme.error
            )
        }

        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = value,
            onValueChange = { value = it },
            label = { Text("Показание") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth()
        )

        if (sumMismatch) {
            Spacer(Modifier.height(8.dp))
            Text(
                "Внимание: Сумма ($value) не равна Т1 + Т2 (${fmt(t1!! + t2!!)}). Проверьте значения.",
                color = MaterialTheme.colorScheme.error
            )
        }

        Spacer(Modifier.height(16.dp))
        Button(
            enabled = !saving && value.isNotBlank(),
            onClick = {
                saving = true
                if (!isLast) {
                    Session.values[field] = value
                    Session.stepIndex++
                    saving = false
                    nav.clear()
                    nav.add(Screen.Main)
                    nav.add(Screen.Capture)
                } else {
                    scope.launch {
                        val photos = mutableListOf<String>()
                        for ((f, bmp) in Session.photos) {
                            if (Session.fromCamera[f] == true) {
                                val saved = withContext(Dispatchers.IO) {
                                    PhotoSaver.saveToAlbum(context, bmp)
                                }
                                photos.add(if (saved != null) "$f: $saved" else "$f: фото не сохранено")
                            } else {
                                photos.add("$f: из галереи")
                            }
                        }
                        val reading = Reading(
                            id = Repo.nextId(),
                            plot = Session.plot,
                            time = System.currentTimeMillis(),
                            tariff = Session.tariff,
                            t1 = Session.values["Т1"] ?: "",
                            t2 = Session.values["Т2"] ?: "",
                            sum = if (Session.tariff == 2) (Session.values["Сумма"] ?: "")
                            else (Session.values["Т1"] ?: ""),
                            photos = photos
                        )
                        Repo.add(context, reading)
                        Session.savedMessage = "Показания сохранены"
                        saving = false
                        nav.clear()
                        nav.add(Screen.Main)
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (isLast) "Сохранить" else "Подтвердить и далее")
        }

        Spacer(Modifier.height(8.dp))
        TextButton(onClick = { nav.removeAt(nav.size - 1) }) { Text("Назад") }
    }
}

private fun fmt(v: Double): String {
    val r = (v * 1000).toLong() / 1000.0
    return if (r % 1.0 == 0.0) r.toLong().toString() else r.toString()
}
