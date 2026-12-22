package io.github.jamesonbottle.screenshare.net

import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket

class ReachablePcsTest {
    private val live = FoundPc("PC", "10.0.0.2", 5000)
    private val stale = FoundPc("PC (1)", "10.0.0.2", 5001)

    @Test
    fun aPcThatDoesNotAnswerIsLeftOut() = runTest {
        val lists = flowOf(listOf(live, stale)).answering { it == live }.take(1).toList()

        assertEquals(listOf(listOf(live)), lists)
    }

    @Test
    fun aPcThatStopsAnsweringDisappears() = runTest {
        var up = true
        val lists = flowOf(listOf(live)).answering { up.also { up = false } }.take(2).toList()

        assertEquals(listOf(listOf(live), emptyList<FoundPc>()), lists)
    }

    @Test
    fun acceptsOnlyAListeningPort() = runBlocking {
        val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val pc = FoundPc("PC", "127.0.0.1", server.localPort)

        assertTrue(accepts(pc))
        server.close()
        assertFalse(accepts(pc))
    }
}
