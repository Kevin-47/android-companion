package com.kevingeorge.androidcompanion

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Unit tests for [CompanionMessage] JSON serialization and legacy fallback.
 * Author: kevingeorge
 */
class CompanionMessageTest {

    @Test
    fun encodeAndDecode_roundTripsEscapedText() {
        val original = CompanionMessage(
            type = CompanionMessage.MessageType.CLIPBOARD,
            payload = "Line 1\nLine 2\t\"quoted\"\\slash",
            timestamp = 1733620000000L,
            deviceId = "Pixel 9"
        )
        val encoded = original.toJson()
        val decoded = CompanionMessage.decode(encoded)

        assertEquals(original.type, decoded.type)
        assertEquals(original.payload, decoded.payload)
        assertEquals(original.timestamp, decoded.timestamp)
        assertEquals(original.deviceId, decoded.deviceId)
    }

    @Test
    fun decode_plainText_fallsBackToClipboard() {
        val decoded = CompanionMessage.decode("hello from windows")
        assertEquals(CompanionMessage.MessageType.CLIPBOARD, decoded.type)
        assertEquals("hello from windows", decoded.payload)
    }

    @Test
    fun decode_pingMessage_parsesPingType() {
        val decoded = CompanionMessage.decode("""{"type":"ping","payload":"keepalive","timestamp":123}""")
        assertEquals(CompanionMessage.MessageType.PING, decoded.type)
        assertEquals("keepalive", decoded.payload)
        assertEquals(123L, decoded.timestamp)
    }
}
