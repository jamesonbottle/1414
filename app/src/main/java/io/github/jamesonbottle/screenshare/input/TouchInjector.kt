package io.github.jamesonbottle.screenshare.input

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityService.GestureResultCallback
import android.accessibilityservice.GestureDescription
import android.accessibilityservice.GestureDescription.StrokeDescription
import android.graphics.Path
import io.github.jamesonbottle.screenshare.protocol.InputMessage

// Pointer Down, Move, Up → one stroke continued segment by segment (dispatchGesture takes one gesture
// at a time, so the next segment is sent from onCompleted). Main thread only.
class TouchInjector(
    private val serviceProvider: () -> InputService? = { InputService.instance },
) : InputSink {
    private class Pt(val x: Float, val y: Float) {
        fun sameAs(other: Pt) = x == other.x && y == other.y
    }

    private var stroke: StrokeDescription? = null // non-null = a finger is down
    private var position = Pt(0f, 0f) // where the last dispatched segment ended
    private var target = position // where the finger should go next (latest Move wins)
    private var ending = false // Up received or release called
    private var finalSent = false
    private var inFlight = false
    private var generation = 0 // callbacks of an abandoned gesture compare against this

    override fun handle(message: InputMessage) {
        val service = serviceProvider() ?: return
        when (message) {
            is InputMessage.Pointer -> {
                val point = scale(service, message.x, message.y)
                when (message.action) {
                    InputMessage.POINTER_DOWN -> down(service, point)
                    InputMessage.POINTER_MOVE -> move(service, point)
                    InputMessage.POINTER_UP -> up(service, point)
                }
            }
            is InputMessage.Scroll -> scroll(service, message)
            is InputMessage.Nav -> service.global(
                when (message.action) {
                    InputMessage.NAV_BACK -> AccessibilityService.GLOBAL_ACTION_BACK
                    InputMessage.NAV_HOME -> AccessibilityService.GLOBAL_ACTION_HOME
                    else -> AccessibilityService.GLOBAL_ACTION_RECENTS
                },
            )
        }
    }

    override fun release() {
        if (stroke == null || ending) return
        val service = serviceProvider()
        if (service == null) {
            reset()
            return
        }
        ending = true
        if (!inFlight) next(service)
    }

    private fun down(service: InputService, point: Pt) {
        if (stroke != null) reset() // a Down while one is open: the old stroke is dropped
        position = point
        target = point
        ending = false
        finalSent = false
        val first = StrokeDescription(pathTo(point, point), 0, SEGMENT_MS, true)
        stroke = first
        dispatch(service, first)
    }

    private fun move(service: InputService, point: Pt) {
        if (stroke == null || ending) return
        target = point
        if (!inFlight) next(service)
    }

    private fun up(service: InputService, point: Pt) {
        if (stroke == null || ending) return
        target = point
        ending = true
        if (!inFlight) next(service)
    }

    // The next segment goes from where the last one ended to the latest target.
    private fun next(service: InputService) {
        val current = stroke ?: return
        val last = ending
        val segment = current.continueStroke(pathTo(position, target), 0, SEGMENT_MS, !last)
        stroke = segment
        position = target
        finalSent = last
        dispatch(service, segment)
    }

    private fun dispatch(service: InputService, segment: StrokeDescription) {
        val id = ++generation
        inFlight = true
        val accepted = service.gesture(
            GestureDescription.Builder().addStroke(segment).build(),
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    if (id == generation) completed()
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    if (id == generation) reset() // drop the stroke, wait for the next Down
                }
            },
        )
        if (!accepted) reset()
    }

    private fun completed() {
        inFlight = false
        if (finalSent) {
            reset()
            return
        }
        if (ending || !target.sameAs(position)) {
            val service = serviceProvider()
            if (service == null) reset() else next(service)
        }
    }

    private fun reset() {
        generation++
        stroke = null
        ending = false
        finalSent = false
        inFlight = false
    }

    // One swipe; ignored while a finger is down, because a new gesture would cancel the stroke.
    private fun scroll(service: InputService, message: InputMessage.Scroll) {
        if (stroke != null) return
        val start = scale(service, message.x, message.y)
        val height = service.screen().height().toFloat()
        val endY = (start.y + message.dy.toFloat() / InputMessage.COORDINATE_MAX * height).coerceIn(0f, height - 1f)
        val end = Pt(start.x, endY)
        if (end.sameAs(start)) return
        val swipe = StrokeDescription(pathTo(start, end), 0, SWIPE_MS)
        service.gesture(GestureDescription.Builder().addStroke(swipe).build(), null)
    }

    private fun scale(service: InputService, x: Int, y: Int): Pt {
        val screen = service.screen()
        return Pt(
            x.toFloat() / InputMessage.COORDINATE_MAX * (screen.width() - 1),
            y.toFloat() / InputMessage.COORDINATE_MAX * (screen.height() - 1),
        )
    }

    private fun pathTo(from: Pt, to: Pt) = Path().apply {
        moveTo(from.x, from.y)
        if (!to.sameAs(from)) lineTo(to.x, to.y)
    }

    private companion object {
        const val SEGMENT_MS = 20L
        const val SWIPE_MS = 200L
    }
}
