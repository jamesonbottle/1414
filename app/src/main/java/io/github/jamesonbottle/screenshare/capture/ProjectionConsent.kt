package io.github.jamesonbottle.screenshare.capture

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

// Returns ask(host, port): requests notifications (for the Stop button; refusal is fine), then the
// system capture consent. A fresh consent is needed every session.
@Composable
fun rememberProjectionConsent(
    onGranted: (host: String, port: Int, resultCode: Int, data: Intent) -> Unit,
): (String, Int) -> Unit {
    val context = LocalContext.current
    var host by rememberSaveable { mutableStateOf("") }
    var port by rememberSaveable { mutableStateOf(0) }

    val projection = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) onGranted(host, port, result.resultCode, data)
    }
    fun askProjection() {
        val manager = context.getSystemService(MediaProjectionManager::class.java)
        projection.launch(manager.createScreenCaptureIntent())
    }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        askProjection()
    }
    return { toHost, toPort ->
        host = toHost
        port = toPort
        notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
