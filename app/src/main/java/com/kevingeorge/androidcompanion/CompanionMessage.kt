package com.kevingeorge.androidcompanion

/**
 * Typed JSON message envelope shared between android-companion and windows-companion.
 * Falls back gracefully to plain-text clipboard payloads for backward compatibility.
 * Author: kevingeorge
 */
data class CompanionMessage(
    val type: MessageType,
    val payload: String,
    val timestamp: Long = System.currentTimeMillis(),
    val deviceId: String = ""
) {
    enum class MessageType(val wireName: String) {
        CLIPBOARD("clipboard"),
        PING("ping"),
        PONG("pong"),
        COMMAND("command"),
        DEVICE_INFO("device_info"),
        FILE_META("file_meta"),
        FILE_CHUNK("file_chunk"),
        FILE_COMPLETE("file_complete"),
        NOTIFICATION("notification"),
        AUTH_CHALLENGE("auth_challenge"),
        AUTH_RESPONSE("auth_response"),
        AUTH_OK("auth_ok"),
        AUTH_ERROR("auth_error"),
        UNKNOWN("unknown");

        companion object {
            fun fromWireName(value: String?): MessageType =
                entries.firstOrNull { it.wireName.equals(value, ignoreCase = true) } ?: UNKNOWN
        }
    }

    /** Serializes this message to a compact JSON string. */
    fun toJson(): String = JsonCodec.buildFlatObject(
        "type" to type.wireName,
        "payload" to payload,
        "timestamp" to timestamp,
        "deviceId" to deviceId
    )

    companion object {
        /**
         * Decodes a WebSocket text frame into a [CompanionMessage].
         * If [raw] is not a typed JSON envelope, treats it as a legacy plain-text clipboard sync.
         */
        fun decode(raw: String): CompanionMessage {
            val fields = JsonCodec.parseFlatObject(raw) ?: return CompanionMessage(
                type = MessageType.CLIPBOARD,
                payload = raw
            )
            val wireType = fields["type"] ?: return CompanionMessage(
                type = MessageType.CLIPBOARD,
                payload = raw
            )
            return CompanionMessage(
                type = MessageType.fromWireName(wireType),
                payload = fields["payload"].orEmpty(),
                timestamp = fields["timestamp"]?.toLongOrNull() ?: System.currentTimeMillis(),
                deviceId = fields["deviceId"].orEmpty()
            )
        }
    }
}
