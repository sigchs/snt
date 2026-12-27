package ru.snt.meter

import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import ru.snt.meter.ui.CameraScreen
import ru.snt.meter.ui.CropScreen
import ru.snt.meter.ui.MainScreen
import ru.snt.meter.ui.ResultScreen

sealed class Screen {
    data object Main : Screen()
    data object Camera : Screen()
    data class Crop(val source: ImageSource) : Screen()
    data class Result(val cropped: Bitmap) : Screen()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Repo.load(this)
        setContent { SntMeterApp() }
    }
}

@Composable
fun SntMeterApp() {
    var screen by remember { mutableStateOf<Screen>(Screen.Main) }

    MaterialTheme {
        Surface(Modifier.fillMaxSize()) {
            when (val s = screen) {
                is Screen.Main -> MainScreen(
                    onStartCamera = { screen = Screen.Camera },
                    onPickFromGallery = { source -> screen = Screen.Crop(source) }
                )
                is Screen.Camera -> CameraScreen(
                    onFileCaptured = { file -> screen = Screen.Crop(ImageSource.FromFile(file)) },
                    onGalleryPicked = { uri -> screen = Screen.Crop(ImageSource.FromUri(uri)) },
                    onCancel = { screen = Screen.Main }
                )
                is Screen.Crop -> CropScreen(
                    source = s.source,
                    onDone = { cropped -> screen = Screen.Result(cropped) },
                    onCancel = { screen = Screen.Camera }
                )
                is Screen.Result -> ResultScreen(
                    cropped = s.cropped,
                    onSaved = { screen = Screen.Main },
                    onCancel = { screen = Screen.Camera }
                )
            }
        }
    }
}
