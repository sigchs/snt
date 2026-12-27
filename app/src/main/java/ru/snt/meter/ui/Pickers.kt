package ru.snt.meter.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ru.snt.meter.Repo
import ru.snt.meter.Session

@Composable
fun PlotPickerDialog(onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    var query by remember { mutableStateOf("") }
    val list = remember(query) {
        val q = query.trim()
        (0 until Repo.PLOT_COUNT).filter { it.toString().contains(q) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Выбор участка") },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Поиск по номеру") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.height(320.dp)) {
                    items(list.size) { i ->
                        val n = list[i]
                        Text(
                            text = "Участок № $n",
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(n) }
                                .padding(vertical = 12.dp, horizontal = 4.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

@Composable
fun TariffDialog(initial: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    var choice by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Тарифность счётчика") },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = choice == 1, onClick = { choice = 1 })
                    Text("1 тариф (одно показание)")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = choice == 2, onClick = { choice = 2 })
                    Text("2 тарифа (Т1, Т2, Сумма)")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onPick(choice) }) { Text("Далее") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

@Composable
fun GalleryFieldDialog(onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var choice by remember { mutableStateOf(Session.pendingFieldChoice ?: "Т1") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Что на этом фото?") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                listOf("Т1", "Т2", "Сумма").forEach { f ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = choice == f, onClick = { choice = f })
                        Text(f)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onPick(choice) }) { Text("Далее") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}
