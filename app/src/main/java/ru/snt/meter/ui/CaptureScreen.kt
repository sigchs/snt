package ru.snt.meter.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import ru.snt.meter.ImageUtils
import ru.snt.meter.Screen
import ru.snt.meter.Session
import ru.snt.meter.nav

internal fun proceedToCrop(bitmap: Bitmap, field: String, fromCamera: Boolean) {
    Session.photos[field] = bitmap
    Session.fromCamera[field] = fromCamera
    Session.cropBitmap = bitmap
    Session.croppedBitmap = null
    Session.cropField = field
    Session.result = null
    nav.add(Screen.Crop)
}

@Composable
fun CaptureScreen() {
    val context = LocalContext.current
    val field = Session.currentField
    val stepNum = Session.stepIndex + 1
    val stepsTotal = Session.steps.size

    var pendingBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val writePermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (android.os.Build.VERSION.SDK_INT < 29 &&
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            writePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }
    var showFieldDialog by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }

    val cameraPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            denied = false
            nav.add(Screen.Camera)
        } else {
            denied = true
        }
    }

    val gallery = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val bmp = ImageUtils.decodeScaled(context, uri)
            if (bmp == null) {
                Toast.makeText(context, "Не удалось открыть фото", Toast.LENGTH_SHORT).show()
            } else if (Session.tariff == 2) {
                pendingBitmap = bmp
                Session.pendingFieldChoice = Session.currentField
                showFieldDialog = true
            } else {
                proceedToCrop(bmp, "Т1", false)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text("Участок № ${Session.plot}", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text("Шаг $stepNum из $stepsTotal: $field", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(16.dp))

        Button(
            onClick = {
                val granted = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) nav.add(Screen.Camera)
                else cameraPermission.launch(Manifest.permission.CAMERA)
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Сделать фото камерой") }

        Spacer(Modifier.height(12.dp))

        OutlinedButton(
            onClick = {
                gallery.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Выбрать из галереи") }

        if (denied) {
            Spacer(Modifier.height(12.dp))
            Text("Нет разрешения на камеру. Разрешите доступ в настройках телефона.")
        }

        Spacer(Modifier.height(24.dp))
        OutlinedButton(
            onClick = {
                nav.clear()
                nav.add(Screen.Main)
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Отмена") }
    }

    if (showFieldDialog) {
        GalleryFieldDialog(
            onDismiss = {
                showFieldDialog = false
                pendingBitmap = null
            },
            onPick = { f ->
                showFieldDialog = false
                val bmp = pendingBitmap
                pendingBitmap = null
                if (bmp != null) proceedToCrop(bmp, f, false)
            }
        )
    }
}
