package io.github.jamesonbottle.screenshare.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

// Returns a gate: runs the action once local network access is granted (API 37+), at once below that.
@Composable
fun rememberLocalNetworkGate(): ((() -> Unit) -> Unit) {
    val context = LocalContext.current
    val pending = remember { arrayOfNulls<() -> Unit>(1) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) pending[0]?.invoke()
        pending[0] = null
    }
    return { action ->
        if (Build.VERSION.SDK_INT < 37 ||
            context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED
        ) {
            action()
        } else {
            pending[0] = action
            launcher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        }
    }
}
