package ru.snt.meter.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.snt.meter.Repo

@Composable
fun PlotPicker(plot: String, onChange: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth().height(60.dp)
        ) {
            Text("Участок № $plot   ▼", fontSize = 22.sp)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(Repo.plots.size) { i ->
                    DropdownMenuItem(
                        text = { Text("Участок № ${Repo.plots[i]}", fontSize = 20.sp) },
                        onClick = {
                            onChange(Repo.plots[i])
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}
