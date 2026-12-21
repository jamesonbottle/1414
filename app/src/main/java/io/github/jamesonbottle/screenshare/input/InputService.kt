package io.github.jamesonbottle.screenshare.input

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Rect
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent

// Only the system creates this; the user turns it on in Settings > Accessibility. It reads no screen content.
class InputService : AccessibilityService() {
    override fun onServiceConnected() {
        instance = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (instance === this) instance = null
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    // Display size in pixels; the same one the encoder size was derived from.
    fun screen(): Rect = getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds

    fun gesture(description: GestureDescription, callback: GestureResultCallback?): Boolean =
        dispatchGesture(description, callback, null)

    fun global(action: Int): Boolean = performGlobalAction(action)

    companion object {
        @Volatile
        var instance: InputService? = null
            private set
    }
}
