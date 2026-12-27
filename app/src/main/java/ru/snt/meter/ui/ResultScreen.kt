package ru.snt.meter.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ru.snt.meter.Session

@Composable
fun ResultScreen(onContinue: () -> Unit) {
    val r = Session.lastSaved
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(Modifier.height(48.dp))
        Text("Сохранено ✓", style = MaterialTheme.typography.headlineSmall)
        if (r != null) {
            Text("Участок № ${r.plot}", style = MaterialTheme.typography.titleMedium)
            val body = if (r.tariff == 2) {
                "Т1: ${r.t1 ?: "—"} · Т2: ${r.t2 ?: "—"} · Сумма: ${r.sum ?: "—"}"
            } else {
                "Показание: ${r.t1 ?: "—"}"
            }
            Text(body, style = MaterialTheme.typography.bodyLarge)
            Text("Фото: ${r.photos.size} шт. (альбом месяца)", style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.weight(1f))
        Button(onClick = onContinue, modifier = Modifier.fillMaxWidth()) { Text("На главный экран") }
    }
}
