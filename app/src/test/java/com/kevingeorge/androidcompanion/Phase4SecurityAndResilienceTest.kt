package com.kevingeorge.androidcompanion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * Unit tests for Phase 4 security, resilience, and multi-PC profile serialization.
 * Author: kevingeorge
 */
class Phase4SecurityAndResilienceTest {

    @Test
    fun reconnectPolicy_growsExponentiallyAndResets() {
        val policy = ReconnectPolicy(
            baseDelayMs = 1_000L,
            maxDelayMs = 8_000L,
            jitterFactor = 0.0,
            random = Random(42)
        )
        assertEquals(1_000L, policy.nextDelayMs())
        assertEquals(2_000L, policy.nextDelayMs())
        assertEquals(4_000L, policy.nextDelayMs())
        assertEquals(8_000L, policy.nextDelayMs())
        assertEquals(8_000L, policy.nextDelayMs())

        policy.reset()
        assertEquals(0, policy.currentAttempt())
        assertEquals(1_000L, policy.nextDelayMs())
    }

    @Test
    fun connectionConfig_parsesTlsTokenAndPinFromJsonAndUrl() {
        val jsonCfg = ConnectionConfig.parse(
            """{"ip":"192.168.1.42","port":8443,"tls":true,"token":"tok-123","pin":"sha256/abc="}"""
        )
        assertNotNull(jsonCfg)
        assertTrue(jsonCfg!!.useTls)
        assertEquals("tok-123", jsonCfg.pairingToken)
        assertEquals("sha256/abc=", jsonCfg.certPinSha256)
        assertEquals("wss://192.168.1.42:8443", jsonCfg.toWebSocketUrl())

        val urlCfg = ConnectionConfig.parse("wss://pc.local:8443/ws?token=xyz&pin=sha256%2Fpin%3D")
        assertNotNull(urlCfg)
        assertTrue(urlCfg!!.useTls)
        assertEquals("xyz", urlCfg.pairingToken)
        assertEquals("sha256/pin=", urlCfg.certPinSha256)
    }

    @Test
    fun authChallengeAndResponse_roundTripWithDigest() {
        val challenge = AuthChallengePayload(nonce = "nonce-999", requiresPin = true)
        val decodedChallenge = AuthChallengePayload.decode(challenge.toJson())
        assertEquals(challenge, decodedChallenge)

        val response = AuthResponsePayload.create(
            nonce = challenge.nonce,
            token = "",
            pin = "123456",
            deviceId = "Pixel"
        )
        val decodedResponse = AuthResponsePayload.decode(response.toJson())
        assertEquals(response, decodedResponse)
        assertEquals(64, response.digest.length)
    }

    @Test
    fun savedPcProfileList_roundTripsJson() {
        val profiles = listOf(
            SavedPcProfile(
                id = "192.168.1.10:8081:wss",
                name = "Workstation",
                host = "192.168.1.10",
                port = 8081,
                useTls = true,
                pairingToken = "secret",
                certPinSha256 = "sha256/xyz=",
                lastConnectedAt = 1733620000000L
            ),
            SavedPcProfile(
                id = "192.168.1.20:8081:ws",
                name = "Laptop",
                host = "192.168.1.20",
                port = 8081,
                useTls = false,
                lastConnectedAt = 1733610000000L
            )
        )
        val encoded = SavedPcProfile.encodeList(profiles)
        val decoded = SavedPcProfile.decodeList(encoded)
        assertEquals(profiles, decoded)
    }
}
