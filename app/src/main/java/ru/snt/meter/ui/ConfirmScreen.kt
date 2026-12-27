package ru.snt.meter.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ru.snt.meter.Session

@Composable
fun ConfirmScreen(step: Int, onDone: (String) -> Unit, onCancel: () -> Unit) {
    val two = Session.tariff == 2
    val label = Session.labels.getOrNull(step) ?: "Показание"

    var value by remember { mutableStateOf(Session.pendingBest ?: "") }

    // допустимы только числа от 1 до 999999
    val validReading = value.isNotEmpty() &&
            (value.toLongOrNull() ?: 0L) in ru.snt.meter.OcrEngine.MAX_READING.let { 1L..it }

    // для "Сумма": ожидание = Т1 + Т2
    val expected: String? = if (two && label == "Сумма") {
        val a = Session.results.getOrNull(0)?.value?.filter { it.isDigit() } ?: ""
        val b = Session.results.getOrNull(1)?.value?.filter { it.isDigit() } ?: ""
        if (a.isEmpty()) null else try {
            (a.toLong() + b.ifEmpty { "0" }.toLong()).toString()
        } catch (e: Exception) { null }
    } else null

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Участок № ${Session.plot}", style = MaterialTheme.typography.headlineSmall)
        Text("Подтверждение: $label", style = MaterialTheme.typography.titleMedium)

        Session.pendingCropBitmap?.let { bmp ->
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxWidth().height(160.dp)
            )
        }

        if (Session.pendingCandidates.isNotEmpty()) {
            Text("Варианты распознавания (нажмите, чтобы подставить):",
                style = MaterialTheme.typography.bodySmall)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Session.pendingCandidates.take(3).forEach { c ->
                    AssistChip(onClick = { value = c }, label = { Text(c) })
                }
            }
            if (Session.pendingCandidates.size > 3) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Session.pendingCandidates.drop(3).take(3).forEach { c ->
                        AssistChip(onClick = { value = c }, label = { Text(c) })
                    }
                }
            }
        } else {
            Text("Распознать не удалось — введите цифры вручную.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error)
        }

        OutlinedTextField(
            value = value,
            onValueChange = { value = it.filter { c -> c.isDigit() }.take(6) },
            label = { Text(label) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            supportingText = { Text("Число от 1 до 999999") },
            isError = value.isNotEmpty() && !validReading,
            modifier = Modifier.fillMaxWidth()
        )

        if (expected != null && value.isNotEmpty() && value != expected) {
            Text("Не сходится: Т1 + Т2 = $expected",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall)
        }

        Spacer(Modifier.weight(1f))

        Button(
            onClick = { if (validReading) onDone(value) },
            enabled = validReading,
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (step == Session.results.size - 1) "Сохранить" else "Далее") }

        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text("Назад") }
    }
}
