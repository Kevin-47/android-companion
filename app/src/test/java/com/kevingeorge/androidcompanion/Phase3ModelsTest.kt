package com.kevingeorge.androidcompanion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for Phase 3 models: [RemoteCommand], [FileMetaPayload], [FileChunkPayload],
 * [NotificationPayload], [ClipboardHistoryBuffer], and [NotificationMirrorFilter].
 * Author: kevingeorge
 */
class Phase3ModelsTest {

    @Test
    fun remoteCommand_roundTripsThroughCompanionMessage() {
        val cmd = RemoteCommand(RemoteCommand.CommandAction.OPEN_URL, "https://github.com/Kevin-47")
        val envelope = CompanionMessage(
            type = CompanionMessage.MessageType.COMMAND,
            payload = cmd.toJson(),
            timestamp = 1733620001000L,
            deviceId = "Pixel"
        )
        val decodedEnvelope = CompanionMessage.decode(envelope.toJson())
        assertEquals(CompanionMessage.MessageType.COMMAND, decodedEnvelope.type)

        val decodedCmd = RemoteCommand.decode(decodedEnvelope.payload)
        assertNotNull(decodedCmd)
        assertEquals(RemoteCommand.CommandAction.OPEN_URL, decodedCmd?.action)
        assertEquals("https://github.com/Kevin-47", decodedCmd?.value)
    }

    @Test
    fun filePayloads_roundTripJson() {
        val meta = FileMetaPayload("t1", "photo.png", "image/png", 102400L, 3)
        val decodedMeta = FileMetaPayload.decode(meta.toJson())
        assertEquals(meta, decodedMeta)

        val chunk = FileChunkPayload("t1", 1, "SGVsbG8=")
        val decodedChunk = FileChunkPayload.decode(chunk.toJson())
        assertEquals(chunk, decodedChunk)

        val complete = FileCompletePayload("t1", "photo.png")
        val decodedComplete = FileCompletePayload.decode(complete.toJson())
        assertEquals(complete, decodedComplete)
    }

    @Test
    fun notificationPayload_roundTripsJson() {
        val notif = NotificationPayload(
            packageName = "com.example.chat",
            appName = "Chat",
            title = "Alex",
            text = "See you at 5!",
            timestamp = 1733620002000L
        )
        val decoded = NotificationPayload.decode(notif.toJson())
        assertEquals(notif, decoded)
    }

    @Test
    fun clipboardHistoryBuffer_deduplicatesAndCapsAtMax() {
        var history = emptyList<ClipboardHistoryItem>()
        for (i in 1..30) {
            history = ClipboardHistoryBuffer.add(
                history,
                ClipboardHistoryItem("id-$i", "clip-$i", ClipboardHistoryItem.SyncDirection.FROM_PC)
            )
        }
        assertEquals(ClipboardHistoryBuffer.MAX_ITEMS, history.size)
        assertEquals("clip-30", history.first().text)

        // Adding duplicate moves it to top without increasing size
        history = ClipboardHistoryBuffer.add(
            history,
            ClipboardHistoryItem("id-dup", "clip-20", ClipboardHistoryItem.SyncDirection.FROM_PC)
        )
        assertEquals(ClipboardHistoryBuffer.MAX_ITEMS, history.size)
        assertEquals("clip-20", history.first().text)
    }

    @Test
    fun clipboardHistoryItem_extractsUrl() {
        val withUrl = ClipboardHistoryItem(
            id = "1",
            text = "Check this out https://example.com/docs?id=42 right now",
            direction = ClipboardHistoryItem.SyncDirection.FROM_PC
        )
        assertTrue(withUrl.isUrl)
        assertEquals("https://example.com/docs?id=42", withUrl.extractFirstUrl())

        val withoutUrl = ClipboardHistoryItem(
            id = "2",
            text = "just plain text",
            direction = ClipboardHistoryItem.SyncDirection.TO_PC
        )
        assertFalse(withoutUrl.isUrl)
        assertNull(withoutUrl.extractFirstUrl())
    }

    @Test
    fun notificationMirrorFilter_enforcesRulesAndAllowlist() {
        val own = "com.kevingeorge.androidcompanion"
        assertFalse(NotificationMirrorFilter.shouldForward(own, own, false, false, true, emptySet()))
        assertFalse(NotificationMirrorFilter.shouldForward("com.chat", own, true, false, true, emptySet()))
        assertFalse(NotificationMirrorFilter.shouldForward("com.chat", own, false, true, true, emptySet()))
        assertFalse(NotificationMirrorFilter.shouldForward("com.chat", own, false, false, false, emptySet()))
        assertTrue(NotificationMirrorFilter.shouldForward("com.chat", own, false, false, true, emptySet()))
        assertFalse(
            NotificationMirrorFilter.shouldForward(
                "com.chat", own, false, false, true, setOf("com.other")
            )
        )
        assertTrue(
            NotificationMirrorFilter.shouldForward(
                "com.chat", own, false, false, true, setOf("com.chat")
            )
        )
    }
}
