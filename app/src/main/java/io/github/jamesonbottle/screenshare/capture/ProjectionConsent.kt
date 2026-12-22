package io.github.jamesonbottle.screenshare.capture

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

// Returns ask(host, port, encrypted): requests notifications (for the Stop button)
// and audio recording (for sound; refusing either is fine), then the
// system capture consent for the whole screen. A single shared app would not match the Hello size or the
// input coordinates. A fresh consent is needed every session.
@Composable
fun rememberProjectionConsent(
    onGranted: (host: String, port: Int, encrypted: Boolean, resultCode: Int, data: Intent) -> Unit,
): (String, Int, Boolean) -> Unit {
    val context = LocalContext.current
    // Saveable: the activity may be recreated while a system dialog is up.
    var host by rememberSaveable { mutableStateOf("") }
    var port by rememberSaveable { mutableStateOf(0) }
    var encrypted by rememberSaveable { mutableStateOf(true) }

    val projection = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            onGranted(host, port, encrypted, result.resultCode, data)
        }
    }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val manager = context.getSystemService(MediaProjectionManager::class.java)
        projection.launch(manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay()))
    }
    return { toHost, toPort, toEncrypted ->
        host = toHost
        port = toPort
        encrypted = toEncrypted
        permissions.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.RECORD_AUDIO))
    }
}
