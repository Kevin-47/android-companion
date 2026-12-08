package com.kevingeorge.androidcompanion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Unit tests for [ConnectionConfig] and [ClipboardState].
 * Author: kevingeorge
 */
class ConnectionConfigTest {

    @Test
    fun parse_fullHttpUrlWithPort_preservesHostAndPort() {
        val config = ConnectionConfig.parse("http://192.168.1.42:9001/")
        assertNotNull(config)
        assertEquals("192.168.1.42", config?.host)
        assertEquals(9001, config?.port)
        assertEquals("ws://192.168.1.42:9001", config?.toWebSocketUrl())
    }

    @Test
    fun parse_wssUrlWithPath_usesWssAndPath() {
        val config = ConnectionConfig.parse("wss://desktop.local:8443/ws")
        assertNotNull(config)
        assertEquals("wss://desktop.local:8443/ws", config?.toWebSocketUrl())
    }

    @Test
    fun parse_bareIp_defaultsTo8081() {
        val config = ConnectionConfig.parse("192.168.0.10")
        assertNotNull(config)
        assertEquals("192.168.0.10:8081", config?.displayAddress())
        assertEquals("ws://192.168.0.10:8081", config?.toWebSocketUrl())
    }

    @Test
    fun parse_jsonPayload_extractsHostAndPort() {
        val config = ConnectionConfig.parse("""{"ip":"10.0.0.5","port":7777,"path":"/sync"}""")
        assertNotNull(config)
        assertEquals("10.0.0.5", config?.host)
        assertEquals(7777, config?.port)
        assertEquals("ws://10.0.0.5:7777/sync", config?.toWebSocketUrl())
    }

    @Test
    fun parse_invalidOrBlank_returnsNull() {
        assertNull(ConnectionConfig.parse(""))
        assertNull(ConnectionConfig.parse("   "))
        assertNull(ConnectionConfig.parse(null))
        assertNull(ConnectionConfig.parse("http://"))
    }

    @Test
    fun clipboardState_errorMessageClearsOnConnected() {
        ClipboardState.updateStatus(ConnectionStatus.ERROR, "Timeout")
        assertEquals("Timeout", ClipboardState.lastError.value)

        ClipboardState.updateStatus(ConnectionStatus.CONNECTED)
        assertEquals(ConnectionStatus.CONNECTED, ClipboardState.connectionStatus.value)
        assertNull(ClipboardState.lastError.value)
    }
}
