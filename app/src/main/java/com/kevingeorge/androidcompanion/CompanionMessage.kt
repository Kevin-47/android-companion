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
        UNKNOWN("unknown");

        companion object {
            fun fromWireName(value: String?): MessageType =
                entries.firstOrNull { it.wireName.equals(value, ignoreCase = true) } ?: UNKNOWN
        }
    }

    /** Serializes this message to a compact JSON string. */
    fun toJson(): String = buildString {
        append('{')
        append("\"type\":\"").append(escapeJson(type.wireName)).append("\",")
        append("\"payload\":\"").append(escapeJson(payload)).append("\",")
        append("\"timestamp\":").append(timestamp).append(',')
        append("\"deviceId\":\"").append(escapeJson(deviceId)).append("\"")
        append('}')
    }

    companion object {
        /**
         * Decodes a WebSocket text frame into a [CompanionMessage].
         * If [raw] is not a typed JSON envelope, treats it as a legacy plain-text clipboard sync.
         */
        fun decode(raw: String): CompanionMessage {
            val trimmed = raw.trim()
            if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) {
                return CompanionMessage(type = MessageType.CLIPBOARD, payload = raw)
            }

            val fields = parseFlatJsonObject(trimmed) ?: return CompanionMessage(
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

        private fun escapeJson(value: String): String = buildString(value.length) {
            for (ch in value) {
                when (ch) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    '\b' -> append("\\b")
                    '\u000C' -> append("\\f")
                    else -> {
                        if (ch.code < 0x20) {
                            append("\\u%04x".format(ch.code))
                        } else {
                            append(ch)
                        }
                    }
                }
            }
        }

        /**
         * Lightweight JSON object parser for flat string/number fields so unit tests
         * run on pure JVM without Android's stubbed org.json.
         */
        private fun parseFlatJsonObject(json: String): Map<String, String>? {
            val result = mutableMapOf<String, String>()
            var i = 1 // skip '{'
            val n = json.length - 1 // stop before '}'

            fun skipWhitespace() {
                while (i < n && json[i].isWhitespace()) i++
            }

            fun readQuotedString(): String? {
                if (i >= n || json[i] != '"') return null
                i++ // skip opening '"'
                val sb = StringBuilder()
                while (i < n) {
                    val ch = json[i++]
                    when (ch) {
                        '"' -> return sb.toString()
                        '\\' -> {
                            if (i >= n) return null
                            when (val esc = json[i++]) {
                                '"', '\\', '/' -> sb.append(esc)
                                'n' -> sb.append('\n')
                                'r' -> sb.append('\r')
                                't' -> appendTabOrChar(sb, '\t')
                                'b' -> sb.append('\b')
                                'f' -> sb.append('\u000C')
                                'u' -> {
                                    if (i + 4 > n) return null
                                    val hex = json.substring(i, i + 4)
                                    val code = hex.toIntOrNull(16) ?: return null
                                    sb.append(code.toChar())
                                    i += 4
                                }
                                else -> sb.append(esc)
                            }
                        }
                        else -> sb.append(ch)
                    }
                }
                return null
            }

            while (i < n) {
                skipWhitespace()
                if (i >= n) break
                if (json[i] == ',') {
                    i++
                    continue
                }
                val key = readQuotedString() ?: return null
                skipWhitespace()
                if (i >= n || json[i] != ':') return null
                i++ // skip ':'
                skipWhitespace()
                if (i >= n) return null

                val value = if (json[i] == '"') {
                    readQuotedString() ?: return null
                } else {
                    val start = i
                    while (i < n && json[i] != ',' && !json[i].isWhitespace()) i++
                    json.substring(start, i)
                }
                result[key] = value
            }
            return result
        }

        private fun appendTabOrChar(sb: StringBuilder, ch: Char) {
            sb.append(ch)
        }
    }
}
