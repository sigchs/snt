package ru.snt.meter.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.snt.meter.Exporter
import ru.snt.meter.ImageSource
import ru.snt.meter.Reading
import ru.snt.meter.Repo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MainScreen(onStartCamera: () -> Unit, onPickFromGallery: (ImageSource) -> Unit) {
    val context = LocalContext.current
    var plot by remember { mutableStateOf(Repo.plots.first()) }
    var editingIndex by remember { mutableStateOf<Int?>(null) }

    val tariff = Repo.tariffs[plot] ?: 1

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { onPickFromGallery(ImageSource.FromUri(it)) }
    }

    Column(
        Modifier.fillMaxSize().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("СНТ · Показания счётчиков", fontSize = 26.sp)

        Spacer(Modifier.height(16.dp))

        PlotPicker(plot) { plot = it }

        Spacer(Modifier.height(12.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = { Repo.tariffs[plot] = 1; Repo.save(context) },
                modifier = Modifier.weight(1f).height(58.dp),
                border = BorderStroke(
                    2.dp,
                    if (tariff == 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                )
            ) { Text("Однотарифный", fontSize = 17.sp) }

            OutlinedButton(
                onClick = { Repo.tariffs[plot] = 2; Repo.save(context) },
                modifier = Modifier.weight(1f).height(58.dp),
                border = BorderStroke(
                    2.dp,
                    if (tariff == 2) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                )
            ) { Text("Двухтарифный", fontSize = 17.sp) }
        }

        Spacer(Modifier.height(16.dp))

        Button(
            onClick = onStartCamera,
            modifier = Modifier.fillMaxWidth().height(72.dp)
        ) { Text("Снять показания", fontSize = 24.sp) }

        Spacer(Modifier.height(10.dp))

        OutlinedButton(
            onClick = {
                galleryLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            modifier = Modifier.fillMaxWidth().height(58.dp)
        ) { Text("Выбрать фото из галереи", fontSize = 20.sp) }

        Spacer(Modifier.height(10.dp))

        OutlinedButton(
            onClick = {
                val uri = Exporter.export(context, Repo.readings)
                Toast.makeText(
                    context,
                    if (uri != null) "Файл сохранён в «Загрузки»" else "Ошибка экспорта",
                    Toast.LENGTH_LONG
                ).show()
            },
            modifier = Modifier.fillMaxWidth().height(58.dp)
        ) { Text("Экспорт в таблицу", fontSize = 20.sp) }

        Spacer(Modifier.height(12.dp))

        Repo.latestFor(plot)?.let { last ->
            val fmt = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
            Text(
                "Последнее по участку №${last.plot}: ${valueLine(last)}\n(${fmt.format(Date(last.timestamp))})",
                fontSize = 16.sp
            )
        }

        Spacer(Modifier.height(12.dp))
        HorizontalDivider()

        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            items(Repo.readings.size) { i ->
                val idx = Repo.readings.size - 1 - i
                val r = Repo.readings[idx]
                ListItem(
                    headlineContent = { Text("№${r.plot}", fontSize = 20.sp) },
                    supportingContent = {
                        Text(
                            "${valueLine(r)} · " +
                                SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()).format(Date(r.timestamp)),
                            fontSize = 15.sp
                        )
                    },
                    trailingContent = {
                        TextButton(onClick = { editingIndex = idx }) { Text("Правка") }
                    }
                )
            }
        }
    }

    editingIndex?.let { idx -> EditDialog(idx) { editingIndex = null } }
}

private fun valueLine(r: Reading): String =
    if (r.tariff == 2) "Т1 ${r.t1 ?: "—"} · Т2 ${r.t2 ?: "—"} · Сумма ${r.total ?: "—"}"
    else "Показание ${r.t1 ?: "—"}"

@Composable
private fun EditDialog(index: Int, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val r = Repo.readings[index]
    var t1 by remember { mutableStateOf(r.t1?.toString() ?: "") }
    var t2 by remember { mutableStateOf(r.t2?.toString() ?: "") }
    var total by remember { mutableStateOf(r.total?.toString() ?: "") }

    val t1v = t1.toLongOrNull()
    val t2v = t2.toLongOrNull()
    val sum = if (t1v != null && t2v != null) t1v + t2v else null
    val totalV = total.toLongOrNull()
    val mismatch = r.tariff == 2 && totalV != null && sum != null && totalV != sum

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Участок №${r.plot}", fontSize = 22.sp) },
        text = {
            Column {
                if (r.tariff == 2) {
                    NumField("Т1", t1) { v -> t1 = v }
                    Spacer(Modifier.height(8.dp))
                    NumField("Т2", t2) { v -> t2 = v }
                    Spacer(Modifier.height(8.dp))
                }
                NumField(if (r.tariff == 2) "Сумма" else "Показание", total) { v -> total = v }
                if (r.tariff == 2 && sum != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (mismatch) "Не сходится: Т1+Т2 = $sum, а указано ${totalV ?: "—"}"
                        else "Проверка: Т1+Т2 = $sum",
                        color = if (mismatch) Color(0xFFB3261E) else Color(0xFF1B6E3F),
                        fontSize = 15.sp
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                Repo.update(context, index, t1v, t2v, totalV)
                onDismiss()
            }) { Text("Сохранить") }
        },
        dismissButton = {
            TextButton(onClick = { Repo.delete(context, index); onDismiss() }) { Text("Удалить") }
        }
    )
}

@Composable
fun NumField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> if (v.all { it.isDigit() }) onChange(v) },
        label = { Text(label, fontSize = 18.sp) },
        textStyle = androidx.compose.material3.LocalTextStyle.current.copy(fontSize = 24.sp),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}
