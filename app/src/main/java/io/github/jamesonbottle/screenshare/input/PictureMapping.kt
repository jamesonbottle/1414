package io.github.jamesonbottle.screenshare.input

import io.github.jamesonbottle.screenshare.protocol.InputMessage
import kotlin.math.roundToInt

// The PC points at the video frame; the screen is a picture centred inside it, scaled to fit, with bars
// around when the shapes differ. Turns frame coordinates (0..65535) into screen coordinates (same scale).
class PictureMapping(frameWidth: Int, frameHeight: Int, screenWidth: Int, screenHeight: Int) {
    // One direction of the frame; `share` is the part of it the picture covers.
    private class Axis(private val share: Double) {
        private val bar = (1 - share) / 2

        fun onPicture(value: Int) = position(value) in 0.0..1.0

        // Clamped to the picture's edge.
        fun toScreen(value: Int) = (position(value).coerceIn(0.0, 1.0) * FULL).roundToInt()

        fun stretch(distance: Int) = (distance / share).roundToInt()

        private fun position(value: Int) = (value / FULL - bar) / share
    }

    private val x: Axis
    private val y: Axis

    init {
        val scale = minOf(frameWidth.toDouble() / screenWidth, frameHeight.toDouble() / screenHeight)
        x = Axis(screenWidth * scale / frameWidth)
        y = Axis(screenHeight * scale / frameHeight)
    }

    // null = a touch or scroll that starts on a bar. A move or lift there goes to the screen edge.
    fun toScreen(message: InputMessage): InputMessage? = when (message) {
        is InputMessage.Pointer ->
            if (message.action == InputMessage.POINTER_DOWN && !onPicture(message.x, message.y)) {
                null
            } else {
                InputMessage.Pointer(message.action, x.toScreen(message.x), y.toScreen(message.y))
            }
        is InputMessage.Scroll ->
            if (!onPicture(message.x, message.y)) {
                null
            } else {
                val dy = y.stretch(message.dy).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                InputMessage.Scroll(x.toScreen(message.x), y.toScreen(message.y), dy)
            }
        is InputMessage.Nav -> message
    }

    private fun onPicture(atX: Int, atY: Int) = x.onPicture(atX) && y.onPicture(atY)

    private companion object {
        const val FULL = 65535.0
    }
}
