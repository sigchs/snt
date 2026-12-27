package ru.snt.meter.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.snt.meter.Exporter
import ru.snt.meter.Repo
import ru.snt.meter.Reading
import ru.snt.meter.Screen
import ru.snt.meter.Session
import ru.snt.meter.monthKey
import ru.snt.meter.nav
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun MainScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showPlotPicker by remember { mutableStateOf(false) }
    var showTariff by remember { mutableStateOf(false) }
    var showExport by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Reading?>(null) }
    var monthOffset by remember { mutableStateOf(0) } // 0 — текущий месяц, -1 и -2 — предыдущие

    val sdf = remember { SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()) }

    val monthTitle = remember(monthOffset) {
        val c = Calendar.getInstance()
        c.add(Calendar.MONTH, monthOffset)
        SimpleDateFormat("MMMM yyyy", Locale("ru")).format(c.time)
            .replaceFirstChar { it.uppercase() }
    }

    // Считаем без remember: чтение Repo.readings подписывает экран на изменения списка
    val monthReadings = run {
        val c = Calendar.getInstance()
        c.add(Calendar.MONTH, monthOffset)
        val key = c.get(Calendar.YEAR) * 12L + c.get(Calendar.MONTH)
        Repo.readings.filter { monthKey(it.time) == key }
    }

    fun doExport(list: List<Reading>) {
        scope.launch {
            val path = withContext(Dispatchers.IO) {
                val bytes = Exporter.buildXlsx(list)
                Exporter.save(context, bytes)
            }
            Session.exportMessage = "Экспорт: $path"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Шапка: название приложения + месяц (заголовок экрана) + переключение месяцев
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (monthOffset > -2) monthOffset-- }) {
                Icon(Icons.Filled.KeyboardArrowLeft, contentDescription = "Предыдущий месяц")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("СНТ Счётчик", style = MaterialTheme.typography.titleSmall)
                Text(monthTitle, style = MaterialTheme.typography.headlineSmall)
            }
            IconButton(onClick = { if (monthOffset < 0) monthOffset++ }) {
                Icon(Icons.Filled.KeyboardArrowRight, contentDescription = "Следующий месяц")
            }
        }
        if (monthOffset < 0) {
            Text(
                "Коррекция ранее снятых показаний",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(Modifier.height(12.dp))

        Button(
            onClick = { showPlotPicker = true },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Снять показания") }

        Spacer(Modifier.height(8.dp))

        OutlinedButton(
            onClick = { showExport = true },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Экспорт в Excel") }

        Spacer(Modifier.height(16.dp))
        Text("Показания за месяц", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))

        if (monthReadings.isEmpty()) {
            Text("Записей нет", style = MaterialTheme.typography.bodySmall)
        }

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(monthReadings) { r ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clickable { editing = r }
                ) {
                    Column(modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 12.dp)) {
                        Text(
                            "Участок № ${r.plot}",
                            style = MaterialTheme.typography.titleSmall
                        )
                        val details = if (r.tariff == 2) {
                            "Т1: ${r.t1} · Т2: ${r.t2} · Сумма: ${r.sum}"
                        } else {
                            "Показание: ${r.sum.ifEmpty { r.t1 }}"
                        }
                        Text(details, style = MaterialTheme.typography.bodySmall)
                        Text(
                            "${sdf.format(Date(r.time))}" + if (r.photos.isNotEmpty()) " · фото: ${r.photos.size}" else "",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }

    if (showPlotPicker) {
        PlotPickerDialog(
            onDismiss = { showPlotPicker = false },
            onPick = { n ->
                showPlotPicker = false
                Session.lastPlot = n
                showTariff = true
            }
        )
    }

    if (showTariff) {
        val plot = Session.lastPlot
        TariffDialog(
            initial = Repo.tariffFor(plot),
            onDismiss = { showTariff = false },
            onPick = { tariff ->
                showTariff = false
                Repo.setTariff(plot, tariff)
                Repo.saveTariffs(context)
                Session.start(plot, tariff)
                nav.add(Screen.Capture)
            }
        )
    }

    if (showExport) {
        AlertDialog(
            onDismissRequest = { showExport = false },
            title = { Text("Экспорт в Excel") },
            text = { Text("Выгрузить показания за выбранный месяц или все хранимые?") },
            confirmButton = {
                TextButton(onClick = {
                    showExport = false
                    doExport(monthReadings)
                }) { Text(monthTitle) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showExport = false
                    doExport(Repo.readings)
                }) { Text("Все хранимые") }
            }
        )
    }

    editing?.let { r ->
        EditReadingDialog(
            reading = r,
            onDismiss = { editing = null },
            onSave = { updated ->
                Repo.update(context, updated)
                editing = null
                Session.savedMessage = "Запись обновлена"
            },
            onDelete = {
                Repo.delete(context, r.id)
                editing = null
                Session.savedMessage = "Запись удалена"
            }
        )
    }
}

@Composable
private fun EditReadingDialog(
    reading: Reading,
    onDismiss: () -> Unit,
    onSave: (Reading) -> Unit,
    onDelete: () -> Unit
) {
    var t1 by remember { mutableStateOf(reading.t1) }
    var t2 by remember { mutableStateOf(reading.t2) }
    var sum by remember { mutableStateOf(reading.sum) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Участок № ${reading.plot}") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (reading.tariff == 2) {
                    OutlinedTextField(
                        value = t1,
                        onValueChange = { t1 = it },
                        label = { Text("Т1") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = t2,
                        onValueChange = { t2 = it },
                        label = { Text("Т2") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = sum,
                        onValueChange = { sum = it },
                        label = { Text("Сумма") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedTextField(
                        value = sum.ifEmpty { t1 },
                        onValueChange = {
                            sum = it
                            t1 = it
                        },
                        label = { Text("Показание") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(reading.copy(t1 = t1, t2 = t2, sum = sum))
            }) { Text("Сохранить") }
        },
        dismissButton = {
            androidx.compose.foundation.layout.Row {
                TextButton(onClick = onDelete) {
                    Text("Удалить", color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onDismiss) { Text("Отмена") }
            }
        }
    )
}
