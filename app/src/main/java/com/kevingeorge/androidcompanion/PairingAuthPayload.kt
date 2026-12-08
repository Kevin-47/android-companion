package com.kevingeorge.androidcompanion

import java.security.MessageDigest

/**
 * Authenticated pairing payloads exchanged over WebSocket during handshake.
 * Author: kevingeorge
 */
data class AuthChallengePayload(
    val nonce: String,
    val requiresPin: Boolean = true
) {
    fun toJson(): String = JsonCodec.buildFlatObject(
        "nonce" to nonce,
        "requiresPin" to requiresPin
    )

    companion object {
        fun decode(raw: String): AuthChallengePayload? {
            val fields = JsonCodec.parseFlatObject(raw) ?: return null
            val nonce = fields["nonce"]?.takeIf { it.isNotBlank() } ?: return null
            val requiresPin = fields["requiresPin"]?.toBooleanStrictOrNull() ?: true
            return AuthChallengePayload(nonce = nonce, requiresPin = requiresPin)
        }
    }
}

data class AuthResponsePayload(
    val token: String,
    val pin: String,
    val deviceId: String,
    val digest: String
) {
    fun toJson(): String = JsonCodec.buildFlatObject(
        "token" to token,
        "pin" to pin,
        "deviceId" to deviceId,
        "digest" to digest
    )

    companion object {
        fun create(
            nonce: String,
            token: String,
            pin: String,
            deviceId: String
        ): AuthResponsePayload {
            val secret = token.ifBlank { pin }
            return AuthResponsePayload(
                token = token,
                pin = pin,
                deviceId = deviceId,
                digest = computeChallengeDigest(nonce, secret)
            )
        }

        fun decode(raw: String): AuthResponsePayload? {
            val fields = JsonCodec.parseFlatObject(raw) ?: return null
            return AuthResponsePayload(
                token = fields["token"].orEmpty(),
                pin = fields["pin"].orEmpty(),
                deviceId = fields["deviceId"].orEmpty(),
                digest = fields["digest"].orEmpty()
            )
        }

        fun computeChallengeDigest(nonce: String, secret: String): String {
            val md = MessageDigest.getInstance("SHA-256")
            val bytes = md.digest("$nonce:$secret".toByteArray(Charsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }
        }
    }
}
