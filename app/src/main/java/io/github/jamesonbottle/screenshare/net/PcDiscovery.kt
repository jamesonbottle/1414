package io.github.jamesonbottle.screenshare.net

import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.net.Inet4Address
import java.util.concurrent.Executor

data class FoundPc(val name: String, val host: String, val port: Int, val encrypted: Boolean)

class PcDiscovery(private val nsd: NsdManager, private val executor: Executor) {
    // The PCs currently on the network. Discovery runs while the flow is collected.
    // `executor` must run one task at a time (the main executor), as it guards the maps.
    fun pcs(): Flow<List<FoundPc>> = callbackFlow {
        val found = mutableMapOf<String, FoundPc>()
        val callbacks = mutableMapOf<String, NsdManager.ServiceInfoCallback>()
        var closed = false

        fun publish() {
            trySend(found.values.sortedBy { it.name })
        }

        fun forget(name: String) {
            callbacks.remove(name)?.let { runCatching { nsd.unregisterServiceInfoCallback(it) } }
            if (found.remove(name) != null) publish()
        }

        // Resolves one service and follows changes to its address, port and TXT record.
        fun watch(service: NsdServiceInfo) {
            val name = service.serviceName
            if (closed || name in callbacks) return
            val callback = object : NsdManager.ServiceInfoCallback {
                override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {
                    Log.w(TAG, "Resolving $name failed: $errorCode")
                    callbacks.remove(name)
                }

                override fun onServiceUpdated(info: NsdServiceInfo) {
                    val addresses = info.hostAddresses
                    val address = addresses.firstOrNull { it is Inet4Address } ?: addresses.firstOrNull()
                    val host = address?.hostAddress ?: return
                    if (closed || info.port !in 1..65535) return
                    found[name] = FoundPc(name, host, info.port, isEncrypted(info.attributes["tls"]))
                    publish()
                }

                override fun onServiceLost() {
                    if (found.remove(name) != null) publish()
                }

                override fun onServiceInfoCallbackUnregistered() = Unit
            }
            callbacks[name] = callback
            nsd.registerServiceInfoCallback(service, executor, callback)
        }

        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) = Unit
            override fun onDiscoveryStopped(serviceType: String) = Unit
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                Log.w(TAG, "Discovery did not start: $errorCode")
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                Log.w(TAG, "Discovery did not stop: $errorCode")
            }

            override fun onServiceFound(serviceInfo: NsdServiceInfo) = executor.execute { watch(serviceInfo) }
            override fun onServiceLost(serviceInfo: NsdServiceInfo) =
                executor.execute { if (!closed) forget(serviceInfo.serviceName) }
        }

        publish()
        nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)

        awaitClose {
            executor.execute {
                closed = true
                runCatching { nsd.stopServiceDiscovery(listener) }
                callbacks.keys.toList().forEach(::forget)
            }
        }
    }

    companion object {
        private const val TAG = "PcDiscovery"
        private const val SERVICE_TYPE = "_screenshare._tcp"

        // TXT `tls`: only an explicit 0 means plaintext; absent or junk means encrypted (docs/PROTOCOL.md).
        fun isEncrypted(tls: ByteArray?): Boolean = tls?.toString(Charsets.UTF_8)?.trim() != "0"
    }
}
