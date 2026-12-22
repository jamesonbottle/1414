package io.github.jamesonbottle.screenshare.input

import io.github.jamesonbottle.screenshare.protocol.InputMessage
import kotlin.math.roundToInt

// The PC points at the video frame; the screen sits centred inside it, scaled to fit, with bars around
// when the shapes differ. Turns frame coordinates (0..65535) into screen coordinates on the same scale.
class FrameMapping(frameWidth: Int, frameHeight: Int, screenWidth: Int, screenHeight: Int) {
    private val scale = minOf(frameWidth.toDouble() / screenWidth, frameHeight.toDouble() / screenHeight)

    // Share of the frame the screen covers, per axis.
    private val shareX = screenWidth * scale / frameWidth
    private val shareY = screenHeight * scale / frameHeight

    // null = a touch or scroll that starts on a bar. A move or lift there is clamped to the screen edge.
    fun toScreen(message: InputMessage): InputMessage? = when (message) {
        is InputMessage.Pointer ->
            if (message.action == DOWN && !inside(message.x, message.y)) {
                null
            } else {
                InputMessage.Pointer(message.action, map(message.x, shareX), map(message.y, shareY))
            }
        is InputMessage.Scroll ->
            if (!inside(message.x, message.y)) {
                null
            } else {
                InputMessage.Scroll(
                    map(message.x, shareX),
                    map(message.y, shareY),
                    (message.dy / shareY).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()),
                )
            }
        is InputMessage.Nav -> message
    }

    private fun inside(x: Int, y: Int) = position(x, shareX) in 0.0..1.0 && position(y, shareY) in 0.0..1.0

    // 0..1 across the screen; outside that on a bar.
    private fun position(value: Int, share: Double) = (value / FULL - (1 - share) / 2) / share

    private fun map(value: Int, share: Double) = (position(value, share).coerceIn(0.0, 1.0) * FULL).roundToInt()

    private companion object {
        const val DOWN = 0
        const val FULL = 65535.0
    }
}
