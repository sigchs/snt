package ru.snt.meter

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import ru.snt.meter.ui.*

sealed class Screen {
    object Main : Screen()
    object ManualEntry : Screen()
    data class Capture(val step: Int) : Screen()
    data class Camera(val step: Int) : Screen()
    data class Crop(val step: Int) : Screen()
    data class Confirm(val step: Int) : Screen()
    object Saved : Screen()
}

@Composable
fun App() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var backStack by remember { mutableStateOf(listOf<Screen>(Screen.Main as Screen)) }
    var startAsk by remember { mutableStateOf(true) }

    fun push(s: Screen) { backStack = backStack + s }
    fun pop() { if (backStack.size > 1) backStack = backStack.dropLast(1) }
    fun goMain() { backStack = listOf(Screen.Main) }

    val current = backStack.last()

    // автоочистка записей старше трёх месяцев при запуске
    LaunchedEffect(Unit) { Repo.cleanup(context) }

    fun saveReading(ctx: Context) {
        val steps = Session.results
        val t1 = steps.getOrNull(0)?.value
        val t2 = if (Session.tariff == 2) steps.getOrNull(1)?.value else null
        val sum = if (Session.tariff == 2) steps.getOrNull(2)?.value else t1
        val photos = steps.mapNotNull { it.photoFile }
        photos.forEach { f -> PhotoSaver.saveToAlbum(ctx, f) }
        val rec = Repo.add(ctx, Session.plot, Session.tariff, t1, t2, sum, photos)
        Session.lastSaved = rec
        Session.reset()
    }

    fun photoTaken(step: Int, file: java.io.File, fromGallery: Boolean) {
        if (Session.manual) {
            val i = step.coerceIn(0, Session.results.size - 1)
            val s = Session.results[i]
            Session.results[i] = s.copy(photoFile = file, fromGallery = fromGallery)
        } else {
            Session.pendingSourceFile = file
            push(Screen.Crop(step))
        }
    }

    fun finishStep(step: Int, value: String) {
        val i = step.coerceIn(0, Session.results.size - 1)
        val s = Session.results[i]
        Session.results[i] = s.copy(value = value, photoFile = Session.pendingSourceFile ?: s.photoFile)
        Session.pendingSourceFile = null
        Session.pendingCropBitmap = null
        Session.pendingCandidates = emptyList()
        Session.pendingBest = null
        if (i == Session.results.size - 1) {
            saveReading(context)
            goMain()
            push(Screen.Saved)
        } else {
            goMain()
            push(Screen.Capture(i + 1))
        }
    }

    // системная кнопка "Назад"
    BackHandler(enabled = true) {
        when {
            current is Screen.Main && backStack.size == 1 -> { /* подтверждение выхода ниже */ }
            else -> pop()
        }
    }
    // отдельный обработчик выхода с главного экрана
    var exitAsk by remember { mutableStateOf(false) }
    if (current is Screen.Main && backStack.size == 1) {
        BackHandler(enabled = true) { exitAsk = true }
    }
    if (exitAsk) {
        AlertDialog(
            onDismissRequest = { exitAsk = false },
            title = { Text("Выйти?") },
            text = { Text("Закрыть приложение?") },
            confirmButton = {
                TextButton(onClick = { exitAsk = false;
                    (context as? android.app.Activity)?.finish() }) { Text("Выйти") }
            },
            dismissButton = { TextButton(onClick = { exitAsk = false }) { Text("Остаться") } }
        )
    }

    if (startAsk) {
        AlertDialog(
            onDismissRequest = { startAsk = false },
            title = { Text("Начало работы") },
            text = { Text("Новый месяц снятия показаний или коррекция снятых ранее?") },
            confirmButton = {
                TextButton(onClick = { startAsk = false; goMain() }) { Text("Новый месяц") }
            },
            dismissButton = {
                TextButton(onClick = { startAsk = false; goMain() }) { Text("Коррекция снятых ранее") }
            }
        )
    }

    when (val scr = current) {
        is Screen.Main -> MainScreen(onStart = { plot, manual ->
            Session.plot = plot
            Session.tariff = Repo.tariffOf(context, plot) ?: 1
            Session.manual = manual
            Session.initSteps()
            if (manual) push(Screen.ManualEntry) else push(Screen.Capture(0))
        })

        is Screen.ManualEntry -> ManualEntryScreen(
            onNext = { push(Screen.Capture(0)) },
            onCancel = { Session.reset(); goMain() }
        )

        is Screen.Capture -> CaptureScreen(
            step = scr.step,
            onPhoto = { st, file, fromGallery -> photoTaken(st, file, fromGallery) },
            onStartCamera = { st -> push(Screen.Camera(st)) },
            onSave = { saveReading(context); goMain(); push(Screen.Saved) },
            onCancel = { Session.reset(); goMain() }
        )

        is Screen.Camera -> CameraScreen(
            onCaptured = { file -> photoTaken(scr.step, file, fromGallery = false) },
            onCancel = { pop() }
        )

        is Screen.Crop -> {
            val bmp = remember(scr.step) { Session.pendingSourceFile?.let { ImageUtils.decodeDownscaled(it) } }
            if (bmp == null) {
                LaunchedEffect(Unit) {
                    Toast.makeText(context, "Не удалось открыть фото", Toast.LENGTH_SHORT).show()
                    pop()
                }
            } else {
                CropScreen(
                    bitmap = bmp,
                    onDone = { cropped ->
                        scope.launch {
                            val res = kotlinx.coroutines.withContext(Dispatchers.IO) {
                                OcrEngine.recognize(cropped)
                            }
                            Session.pendingCropBitmap = cropped
                            Session.pendingCandidates = res.candidates
                            Session.pendingBest = res.best
                            push(Screen.Confirm(scr.step))
                        }
                    },
                    onCancel = { pop() }
                )
            }
        }

        is Screen.Confirm -> ConfirmScreen(
            step = scr.step,
            onDone = { value -> finishStep(scr.step, value) },
            onCancel = { pop() }
        )

        is Screen.Saved -> ResultScreen(onContinue = { goMain() })
    }
}
