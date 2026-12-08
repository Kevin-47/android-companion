package com.kevingeorge.androidcompanion

import java.net.URI
import java.net.URLDecoder

/**
 * Parsed connection endpoint for the Windows Companion server.
 * Supports optional TLS (`wss://`), pairing token, and SHA-256 certificate pin.
 * Author: kevingeorge
 */
data class ConnectionConfig(
    val host: String,
    val port: Int = DEFAULT_PORT,
    val path: String = "",
    val useTls: Boolean = false,
    val pairingToken: String = "",
    val certPinSha256: String = ""
) {
    /** Builds the WebSocket URL for OkHttp. */
    fun toWebSocketUrl(): String {
        val scheme = if (useTls) "wss" else "ws"
        val normalizedPath = when {
            path.isBlank() || path == "/" -> ""
            path.startsWith("/") -> path
            else -> "/$path"
        }
        val formattedHost = if (host.contains(":") && !host.startsWith("[")) "[$host]" else host
        return "$scheme://$formattedHost:$port$normalizedPath"
    }

    /** Returns a compact host:port string for display and persistence. */
    fun displayAddress(): String {
        val formattedHost = if (host.contains(":") && !host.startsWith("[")) "[$host]" else host
        return "$formattedHost:$port"
    }

    companion object {
        const val DEFAULT_PORT = 8081

        private val JSON_HOST_REGEX = Regex("""["'](?:ip|host|address)["']\s*:\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        private val JSON_PORT_REGEX = Regex("""["']port["']\s*:\s*(\d+)""", RegexOption.IGNORE_CASE)
        private val JSON_PATH_REGEX = Regex("""["']path["']\s*:\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE)
        private val JSON_TLS_REGEX = Regex("""["']tls["']\s*:\s*(true|false)""", RegexOption.IGNORE_CASE)
        private val JSON_TOKEN_REGEX = Regex("""["']token["']\s*:\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE)
        private val JSON_PIN_REGEX = Regex("""["']pin["']\s*:\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE)

        /**
         * Parses a QR code payload or manual server address into a [ConnectionConfig].
         * Supports:
         * - Full URLs: `ws://192.168.1.5:8081`, `wss://host:8443/ws?token=abc&pin=sha256/...`
         * - Host with port: `192.168.1.5:8081`, `[::1]:8081`
         * - Bare host/IP: `192.168.1.5` (defaults to [DEFAULT_PORT])
         * - JSON QR payloads: `{"ip":"192.168.1.5","port":8081,"token":"...","tls":true,"pin":"sha256/..."}`
         */
        fun parse(rawInput: String?): ConnectionConfig? {
            val trimmed = rawInput?.trim().orEmpty()
            if (trimmed.isEmpty()) return null

            if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
                val host = JSON_HOST_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                if (host.isEmpty()) return null
                val port = JSON_PORT_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.toIntOrNull()
                    ?: DEFAULT_PORT
                if (port !in 1..65535) return null
                val path = JSON_PATH_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                val useTls = JSON_TLS_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
                    ?.equals("true", ignoreCase = true) ?: false
                val token = JSON_TOKEN_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                val pin = JSON_PIN_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                return ConnectionConfig(
                    host = host,
                    port = port,
                    path = path,
                    useTls = useTls,
                    pairingToken = token,
                    certPinSha256 = pin
                )
            }

            val hasScheme = trimmed.contains("://")
            val useTls = trimmed.startsWith("wss://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            val candidateUri = if (hasScheme) trimmed else "ws://$trimmed"

            return try {
                val uri = URI(candidateUri)
                val host = uri.host?.trim().orEmpty()
                if (host.isEmpty()) return null
                val port = if (uri.port != -1) uri.port else DEFAULT_PORT
                if (port !in 1..65535) return null
                val path = uri.rawPath?.takeIf { it != "/" }.orEmpty()
                val queryParams = parseQueryParams(uri.rawQuery)
                ConnectionConfig(
                    host = host.removeSurrounding("[", "]"),
                    port = port,
                    path = path,
                    useTls = useTls,
                    pairingToken = queryParams["token"].orEmpty(),
                    certPinSha256 = queryParams["pin"].orEmpty()
                )
            } catch (_: Exception) {
                null
            }
        }

        private fun parseQueryParams(rawQuery: String?): Map<String, String> {
            if (rawQuery.isNullOrBlank()) return emptyMap()
            return rawQuery.split("&")
                .mapNotNull { pair ->
                    val idx = pair.indexOf('=')
                    if (idx <= 0) null
                    else {
                        val key = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                        val value = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                        key to value
                    }
                }
                .toMap()
        }
    }
}
