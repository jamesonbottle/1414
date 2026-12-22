package io.github.jamesonbottle.screenshare.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GesturePlannerTest {
    private val planner = GesturePlanner()
    private val a = Spot(100, 100)
    private val b = Spot(200, 200)

    private fun down(at: Spot) = Step.Stroke(at, at, first = true, last = false)

    private fun run(): List<Step> = generateSequence { planner.next()?.also { planner.finished() } }.toList()

    @Test
    fun oneStepAtATime() {
        planner.down(a)
        assertEquals(down(a), planner.next())
        planner.up(b)
        assertNull(planner.next())
        planner.finished()
        assertEquals(Step.Stroke(a, b, first = false, last = true), planner.next())
    }

    @Test
    fun aQuickDoubleTapStaysTwoTaps() {
        repeat(2) {
            planner.down(a)
            planner.up(a)
        }
        val tap = listOf(down(a), Step.Stroke(a, a, first = false, last = true))
        assertEquals(tap + tap, run())
    }

    @Test
    fun scrollsDuringASwipeAddUp() {
        planner.scroll(a, 10)
        assertEquals(Step.Swipe(a, Spot(100, 110)), planner.next())
        planner.scroll(a, 20)
        planner.scroll(a, 30)
        assertNull(planner.next())
        planner.finished()
        assertEquals(listOf(Step.Swipe(a, Spot(100, 150))), run())
    }

    @Test
    fun releaseLiftsAHeldFinger() {
        planner.down(a)
        assertEquals(listOf(down(a)), run())
        planner.release()
        assertEquals(listOf(Step.Stroke(a, a, first = false, last = true)), run())
    }

    @Test
    fun releaseDropsWhatHasNotStarted() {
        planner.down(a)
        planner.release()
        assertEquals(emptyList<Step>(), run())
    }

    @Test
    fun aCancelledStrokeIgnoresTheRestOfItsTouch() {
        planner.down(a)
        planner.next()
        planner.failed()
        planner.move(b)
        planner.up(b)
        assertNull(planner.next())
    }
}
