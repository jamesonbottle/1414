package io.github.jamesonbottle.screenshare.input

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityService.GestureResultCallback
import android.accessibilityservice.GestureDescription
import android.accessibilityservice.GestureDescription.StrokeDescription
import android.graphics.Path
import io.github.jamesonbottle.screenshare.protocol.InputMessage

// Performs what GesturePlanner asks for through InputService. Main thread only.
class TouchInjector(
    private val serviceProvider: () -> InputService? = { InputService.instance },
) : InputSink {
    private val planner = GesturePlanner()
    private var boundTo: InputService? = null
    private var stroke: StrokeDescription? = null // the segment the next one continues
    private var generation = 0 // callbacks from before a service change are ignored
    private var frameWidth = 0
    private var frameHeight = 0

    override fun setFrame(width: Int, height: Int) {
        frameWidth = width
        frameHeight = height
    }

    override fun handle(message: InputMessage) {
        val service = service() ?: return
        if (frameWidth <= 0 || frameHeight <= 0) return
        val screen = service.screen() // read each time: it turns with the phone
        val mapping = FrameMapping(frameWidth, frameHeight, screen.width(), screen.height())
        when (message) {
            is InputMessage.Pointer -> {
                val raw = Spot(message.x, message.y)
                // A press on a black bar is nothing; the planner then ignores its Move and Up.
                if (message.action == InputMessage.POINTER_DOWN && !mapping.onScreen(raw)) return
                val at = mapping.toScreen(raw)
                when (message.action) {
                    InputMessage.POINTER_DOWN -> planner.down(at)
                    InputMessage.POINTER_MOVE -> planner.move(at)
                    InputMessage.POINTER_UP -> planner.up(at)
                }
            }
            is InputMessage.Scroll -> {
                val at = Spot(message.x, message.y)
                if (mapping.onScreen(at)) planner.scroll(mapping.toScreen(at), mapping.dy(message.dy))
            }
            is InputMessage.Nav -> service.global(
                when (message.action) {
                    InputMessage.NAV_BACK -> AccessibilityService.GLOBAL_ACTION_BACK
                    InputMessage.NAV_HOME -> AccessibilityService.GLOBAL_ACTION_HOME
                    else -> AccessibilityService.GLOBAL_ACTION_RECENTS
                },
            )
        }
        pump(service)
    }

    override fun release() {
        val service = service() ?: return
        planner.release()
        pump(service)
    }

    // The system may disconnect the service or create a new one; its pending callbacks never arrive.
    private fun service(): InputService? {
        val current = serviceProvider()
        if (current !== boundTo) {
            boundTo = current
            generation++
            stroke = null
            planner.clear()
        }
        return current
    }

    private fun pump(service: InputService) {
        while (true) {
            val step = planner.next() ?: return
            if (perform(service, step)) return
            planner.failed()
        }
    }

    private fun perform(service: InputService, step: Step): Boolean {
        val description = when (step) {
            is Step.Stroke -> {
                val path = path(service, step.from, step.to)
                val segment = if (step.first) {
                    StrokeDescription(path, 0, SEGMENT_MS, true)
                } else {
                    stroke?.continueStroke(path, 0, SEGMENT_MS, !step.last) ?: return false
                }
                stroke = segment
                segment
            }
            is Step.Swipe -> StrokeDescription(path(service, step.from, step.to), 0, SWIPE_MS)
        }
        val id = generation
        return service.gesture(
            GestureDescription.Builder().addStroke(description).build(),
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) = done(id, completed = true)

                override fun onCancelled(gestureDescription: GestureDescription?) = done(id, completed = false)
            },
        )
    }

    private fun done(id: Int, completed: Boolean) {
        if (id != generation) return
        val service = service() ?: return
        if (id != generation) return // the service changed just now
        if (completed) planner.finished() else planner.failed()
        pump(service)
    }

    private fun path(service: InputService, from: Spot, to: Spot): Path {
        val screen = service.screen()
        fun x(spot: Spot) = spot.x.toFloat() / InputMessage.COORDINATE_MAX * (screen.width() - 1)
        fun y(spot: Spot) = spot.y.toFloat() / InputMessage.COORDINATE_MAX * (screen.height() - 1)
        return Path().apply {
            moveTo(x(from), y(from))
            if (to != from) lineTo(x(to), y(to))
        }
    }

    private companion object {
        const val SEGMENT_MS = 20L
        const val SWIPE_MS = 200L
    }
}
