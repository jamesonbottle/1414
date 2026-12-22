package io.github.jamesonbottle.screenshare.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket

private const val RECHECK_MS = 3_000L
private const val PROBE_TIMEOUT_MS = 2_000

// Only the PCs that answer right now, checked again every few seconds. A DNS-SD record can outlive its
// PC app in the phone's system cache, which reinstalling this app does not clear.
@OptIn(ExperimentalCoroutinesApi::class)
fun Flow<List<FoundPc>>.answering(probe: suspend (FoundPc) -> Boolean = ::accepts): Flow<List<FoundPc>> =
    transformLatest { found ->
        do {
            val answers = coroutineScope { found.map { async { probe(it) } }.awaitAll() }
            emit(found.filterIndexed { index, _ -> answers[index] })
            delay(RECHECK_MS)
        } while (found.isNotEmpty())
    }.distinctUntilChanged()

// A TCP connection, closed without sending anything; the PC ignores it (docs/PROTOCOL.md "Discovery").
suspend fun accepts(pc: FoundPc): Boolean = withContext(Dispatchers.IO) {
    try {
        Socket().use { it.connect(InetSocketAddress(pc.host, pc.port), PROBE_TIMEOUT_MS) }
        true
    } catch (e: IOException) {
        false
    }
}
