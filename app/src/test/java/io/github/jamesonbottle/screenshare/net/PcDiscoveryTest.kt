package io.github.jamesonbottle.screenshare.net

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PcDiscoveryTest {
    @Test
    fun onlyAnExplicitZeroMeansPlaintext() {
        assertFalse(PcDiscovery.isEncrypted("0".toByteArray()))
        assertFalse(PcDiscovery.isEncrypted(" 0 ".toByteArray()))
        assertTrue(PcDiscovery.isEncrypted("1".toByteArray()))
        assertTrue(PcDiscovery.isEncrypted(null))
        assertTrue(PcDiscovery.isEncrypted(ByteArray(0)))
        assertTrue(PcDiscovery.isEncrypted("no".toByteArray()))
        assertTrue(PcDiscovery.isEncrypted("00".toByteArray()))
    }
}
