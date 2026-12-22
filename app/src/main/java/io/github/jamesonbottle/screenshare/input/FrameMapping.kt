package io.github.jamesonbottle.screenshare.input

import kotlin.math.roundToInt

// The system draws the screen into the video frame centred, shape kept, with black bars around it.
// This takes control coordinates, which are over the frame, back to the screen.
class FrameMapping(frameWidth: Int, frameHeight: Int, screenWidth: Int, screenHeight: Int) {
    private val scale = minOf(frameWidth.toDouble() / screenWidth, frameHeight.toDouble() / screenHeight)

    // The share of the frame the picture covers, per axis.
    private val coverX = screenWidth * scale / frameWidth
    private val coverY = screenHeight * scale / frameHeight

    // false = the point is on a black bar.
    fun onScreen(spot: Spot): Boolean =
        inside(spot.x, coverX) && inside(spot.y, coverY)

    // A point on a bar goes to the nearest screen edge.
    fun toScreen(spot: Spot): Spot = Spot(map(spot.x, coverX), map(spot.y, coverY))

    // Scroll distance: the PC measures it against the frame, the swipe is on the screen.
    fun dy(dy: Int): Int = (dy * coverY).roundToInt()

    private fun inside(value: Int, cover: Double): Boolean =
        value / MAX in (1 - cover) / 2 - TOLERANCE..(1 + cover) / 2 + TOLERANCE

    private fun map(value: Int, cover: Double): Int =
        (((value / MAX - (1 - cover) / 2) / cover).coerceIn(0.0, 1.0) * MAX).roundToInt()

    private companion object {
        const val MAX = 65535.0
        const val TOLERANCE = 1.0 / MAX
    }
}
