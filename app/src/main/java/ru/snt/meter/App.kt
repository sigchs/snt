package ru.snt.meter

import android.app.Activity
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import ru.snt.meter.ui.CameraScreen
import ru.snt.meter.ui.CaptureScreen
import ru.snt.meter.ui.CropScreen
import ru.snt.meter.ui.MainScreen
import ru.snt.meter.ui.ResultScreen

sealed interface Screen {
    data object Main : Screen
    data object Capture : Screen
    data object Camera : Screen
    data object Crop : Screen
    data object Result : Screen
}

val nav = mutableStateListOf<Screen>(Screen.Main)

object Session {
    var lastPlot by mutableStateOf(-1)
    var plot by mutableStateOf(0)
    var tariff by mutableStateOf(1)
    var steps by mutableStateOf(listOf("Т1"))
    var stepIndex by mutableStateOf(0)
    val values = LinkedHashMap<String, String>()
    val photos = LinkedHashMap<String, Bitmap>()
    val fromCamera = LinkedHashMap<String, Boolean>()
    var cropBitmap by mutableStateOf<Bitmap?>(null)
    var croppedBitmap by mutableStateOf<Bitmap?>(null)
    var cropField by mutableStateOf("")
    var result by mutableStateOf<OcrResult?>(null)
    var pendingFieldChoice by mutableStateOf<String?>(null)
    var savedMessage by mutableStateOf<String?>(null)
    var exportMessage by mutableStateOf<String?>(null)

    val currentField: String
        get() = steps.getOrNull(stepIndex) ?: "Т1"

    fun start(newPlot: Int, newTariff: Int) {
        plot = newPlot
        tariff = newTariff
        steps = if (newTariff == 2) listOf("Т1", "Т2", "Сумма") else listOf("Т1")
        stepIndex = 0
        values.clear()
        photos.clear()
        fromCamera.clear()
        cropBitmap = null
        croppedBitmap = null
        result = null
        pendingFieldChoice = null
    }
}

@Composable
fun App() {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        Repo.load(context)
        Repo.cleanup(context) // удаляем записи старше трёх месяцев
    }

    LaunchedEffect(Session.savedMessage) {
        Session.savedMessage?.let {
            android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_LONG).show()
            Session.savedMessage = null
        }
    }
    LaunchedEffect(Session.exportMessage) {
        Session.exportMessage?.let {
            android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_LONG).show()
            Session.exportMessage = null
        }
    }

    var showStart by remember { mutableStateOf(true) }
    var showExit by remember { mutableStateOf(false) }

    BackHandler(enabled = nav.size == 1) { showExit = true }
    BackHandler(enabled = nav.size > 1) { nav.removeAt(nav.size - 1) }

    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            when (nav.last()) {
                Screen.Main -> MainScreen()
                Screen.Capture -> CaptureScreen()
                Screen.Camera -> CameraScreen()
                Screen.Crop -> CropScreen()
                Screen.Result -> ResultScreen()
            }
        }
    }

    if (showStart) {
        AlertDialog(
            onDismissRequest = { showStart = false },
            title = { Text("СНТ Счётчик") },
            text = { Text("Что делаем?") },
            confirmButton = {
                TextButton(onClick = { showStart = false }) { Text("Новый месяц снятия показаний") }
            },
            dismissButton = {
                TextButton(onClick = { showStart = false }) { Text("Коррекция снятых ранее") }
            }
        )
    }

    if (showExit) {
        AlertDialog(
            onDismissRequest = { showExit = false },
            title = { Text("Выйти из приложения?") },
            confirmButton = {
                TextButton(onClick = { (context as? Activity)?.finish() }) { Text("Выйти") }
            },
            dismissButton = {
                TextButton(onClick = { showExit = false }) { Text("Остаться") }
            }
        )
    }
}
