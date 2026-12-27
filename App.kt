package ru.snt.meter

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List as ListIcon
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import ru.snt.meter.ui.*

sealed class Screen {
    data class Home(val tab: Int) : Screen()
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

    var backStack by remember { mutableStateOf(listOf<Screen>(Screen.Home(0))) }

    fun push(s: Screen) { backStack = backStack + s }
    fun pop() { if (backStack.size > 1) backStack = backStack.dropLast(1) }
    fun goHome() { backStack = listOf(Screen.Home(0)) }
    fun setTab(tab: Int) {
        backStack = if (backStack.size > 1) backStack.dropLast(1) + Screen.Home(tab)
        else listOf(Screen.Home(tab))
    }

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
            goHome()
            push(Screen.Saved)
        } else {
            goHome()
            push(Screen.Capture(i + 1))
        }
    }

    // системная кнопка "Назад"
    var exitAsk by remember { mutableStateOf(false) }
    BackHandler(enabled = true) {
        val home = current as? Screen.Home
        when {
            home != null && backStack.size == 1 && home.tab > 0 -> setTab(0)
            home != null && backStack.size == 1 -> exitAsk = true
            else -> pop()
        }
    }
    if (exitAsk) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { exitAsk = false },
            title = { Text("Выйти?") },
            text = { Text("Закрыть приложение?") },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { exitAsk = false
                    (context as? android.app.Activity)?.finish() }) { Text("Выйти") }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { exitAsk = false }) { Text("Остаться") } }
        )
    }

    when (val scr = current) {
        is Screen.Home -> {
            Scaffold(
                bottomBar = {
                    NavigationBar {
                        NavigationBarItem(
                            selected = scr.tab == 0,
                            onClick = { if (scr.tab != 0) setTab(0) },
                            icon = { Icon(Icons.Filled.Home, contentDescription = "Главная") },
                            label = { Text("Главная") }
                        )
                        NavigationBarItem(
                            selected = scr.tab == 1,
                            onClick = { if (scr.tab != 1) setTab(1) },
                            icon = { Icon(Icons.AutoMirrored.Filled.ListIcon, contentDescription = "Журнал") },
                            label = { Text("Журнал") }
                        )
                    }
                }
            ) { pad ->
                if (scr.tab == 0) {
                    MainScreen(
                        onStart = { plot, manual ->
                            Session.plot = plot
                            Session.tariff = Repo.tariffOf(context, plot) ?: 1
                            Session.manual = manual
                            Session.initSteps()
                            if (manual) push(Screen.ManualEntry) else push(Screen.Capture(0))
                        },
                        onOpenJournal = { setTab(1) },
                        modifier = Modifier.padding(pad)
                    )
                } else {
                    JournalScreen(modifier = Modifier.padding(pad))
                }
            }
        }

        is Screen.ManualEntry -> ManualEntryScreen(
            onNext = { push(Screen.Capture(0)) },
            onCancel = { Session.reset(); goHome() }
        )

        is Screen.Capture -> CaptureScreen(
            step = scr.step,
            onPhoto = { st, file, fromGallery -> photoTaken(st, file, fromGallery) },
            onStartCamera = { st -> push(Screen.Camera(st)) },
            onSave = { saveReading(context); goHome(); push(Screen.Saved) },
            onCancel = { Session.reset(); goHome() }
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

        is Screen.Saved -> ResultScreen(
            onNext = { Session.autoPick = true; goHome() },
            onDone = { goHome() }
        )
    }
}
