package io.github.jamesonbottle.screenshare.input

// A point over the video frame, 0..65535 on both axes.
data class Spot(val x: Int, val y: Int)

sealed class Step {
    // One segment of a held finger. first = the finger goes down; last = it lifts at the end.
    data class Stroke(val from: Spot, val to: Spot, val first: Boolean, val last: Boolean) : Step()

    data class Swipe(val from: Spot, val to: Spot) : Step()
}

// Decides which gesture to perform next. Android runs one gesture at a time and a new one cancels it,
// so next() hands out nothing until the previous step finished or failed. Not thread-safe.
class GesturePlanner {
    private class Touch(val start: Spot) {
        var reached: Spot? = null // end of the last segment; null = not down yet
        var target = start // latest wins
        var lifting = false
    }

    private val touches = ArrayDeque<Touch>() // in arrival order, so a quick double tap stays two taps
    private var running: Step? = null
    private var scrollAt = Spot(0, 0)
    private var scrollDy = 0 // collected while a gesture runs

    fun down(at: Spot) {
        touches.lastOrNull()?.lifting = true
        touches.addLast(Touch(at))
        scrollDy = 0
    }

    fun move(to: Spot) = update(to, lift = false)

    fun up(at: Spot) = update(at, lift = true)

    // Ignored while a finger is down.
    fun scroll(at: Spot, dy: Int) {
        if (touches.isNotEmpty()) return
        scrollAt = at
        scrollDy = (scrollDy + dy).coerceIn(-MAX, MAX)
    }

    // Lifts an open touch and forgets everything that has not started.
    fun release() {
        scrollDy = 0
        touches.removeAll { it.reached == null }
        while (touches.size > 1) touches.removeLast()
        touches.firstOrNull()?.lifting = true
    }

    fun next(): Step? {
        if (running != null) return null
        val touch = touches.firstOrNull()
        val step = if (touch != null) stroke(touch) else swipe()
        running = step
        return step
    }

    fun finished() {
        val step = running as? Step.Stroke
        running = null
        if (step?.last == true) touches.removeFirstOrNull()
    }

    // Cancelled or refused: the finger is gone; later moves of that touch are ignored.
    fun failed() {
        if (running is Step.Stroke) touches.removeFirstOrNull()
        running = null
    }

    fun clear() {
        touches.clear()
        running = null
        scrollDy = 0
    }

    private fun update(to: Spot, lift: Boolean) {
        val touch = touches.lastOrNull()?.takeIf { !it.lifting } ?: return
        touch.target = to
        touch.lifting = lift
    }

    private fun stroke(touch: Touch): Step? {
        val from = touch.reached
        if (from == null) {
            touch.reached = touch.start
            return Step.Stroke(touch.start, touch.start, first = true, last = false)
        }
        if (from == touch.target && !touch.lifting) return null // holding still
        touch.reached = touch.target
        return Step.Stroke(from, touch.target, first = false, last = touch.lifting)
    }

    private fun swipe(): Step? {
        val end = Spot(scrollAt.x, (scrollAt.y + scrollDy).coerceIn(0, MAX))
        scrollDy = 0
        return if (end == scrollAt) null else Step.Swipe(scrollAt, end)
    }

    private companion object {
        const val MAX = 65535
    }
}
