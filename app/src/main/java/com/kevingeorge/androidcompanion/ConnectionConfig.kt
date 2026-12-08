package com.kevingeorge.androidcompanion

import java.net.URI

/**
 * Parsed connection endpoint for the Windows Companion server.
 * Author: kevingeorge
 */
data class ConnectionConfig(
    val host: String,
    val port: Int = DEFAULT_PORT,
    val path: String = "",
    val useTls: Boolean = false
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

        /**
         * Parses a QR code payload or manual server address into a [ConnectionConfig].
         * Supports:
         * - Full URLs: `ws://192.168.1.5:8081`, `wss://host:8443/ws`, `http://192.168.1.5:8081/`
         * - Host with port: `192.168.1.5:8081`, `[::1]:8081`
         * - Bare host/IP: `192.168.1.5` (defaults to [DEFAULT_PORT])
         * - Simple JSON payloads: `{"ip":"192.168.1.5","port":8081}`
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
                return ConnectionConfig(host = host, port = port, path = path)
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
                ConnectionConfig(
                    host = host.removeSurrounding("[", "]"),
                    port = port,
                    path = path,
                    useTls = useTls
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}
