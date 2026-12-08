package com.kevingeorge.androidcompanion

/**
 * Saved Windows Companion PC profile persisted in Jetpack DataStore.
 * Supports multi-PC switching, optional pairing token, and TOFU TLS certificate pinning.
 * Author: kevingeorge
 */
data class SavedPcProfile(
    val id: String,
    val name: String,
    val host: String,
    val port: Int = ConnectionConfig.DEFAULT_PORT,
    val path: String = "",
    val useTls: Boolean = false,
    val pairingToken: String = "",
    val certPinSha256: String = "",
    val lastConnectedAt: Long = System.currentTimeMillis()
) {
    fun displayAddress(): String = toConnectionConfig().displayAddress()

    fun toConnectionConfig(): ConnectionConfig = ConnectionConfig(
        host = host,
        port = port,
        path = path,
        useTls = useTls,
        pairingToken = pairingToken,
        certPinSha256 = certPinSha256
    )

    fun toJson(): String = JsonCodec.buildFlatObject(
        "id" to id,
        "name" to name,
        "host" to host,
        "port" to port,
        "path" to path,
        "useTls" to useTls,
        "pairingToken" to pairingToken,
        "certPinSha256" to certPinSha256,
        "lastConnectedAt" to lastConnectedAt
    )

    companion object {
        fun fromConnectionConfig(
            config: ConnectionConfig,
            name: String = config.displayAddress()
        ): SavedPcProfile = SavedPcProfile(
            id = "${config.host}:${config.port}:${if (config.useTls) "wss" else "ws"}",
            name = name.ifBlank { config.displayAddress() },
            host = config.host,
            port = config.port,
            path = config.path,
            useTls = config.useTls,
            pairingToken = config.pairingToken,
            certPinSha256 = config.certPinSha256
        )

        fun decode(raw: String): SavedPcProfile? {
            val fields = JsonCodec.parseFlatObject(raw) ?: return null
            val host = fields["host"]?.takeIf { it.isNotBlank() } ?: return null
            val port = fields["port"]?.toIntOrNull()?.takeIf { it in 1..65535 }
                ?: ConnectionConfig.DEFAULT_PORT
            val id = fields["id"]?.takeIf { it.isNotBlank() } ?: "$host:$port"
            return SavedPcProfile(
                id = id,
                name = fields["name"]?.ifBlank { "$host:$port" } ?: "$host:$port",
                host = host,
                port = port,
                path = fields["path"].orEmpty(),
                useTls = fields["useTls"]?.toBooleanStrictOrNull() ?: false,
                pairingToken = fields["pairingToken"].orEmpty(),
                certPinSha256 = fields["certPinSha256"].orEmpty(),
                lastConnectedAt = fields["lastConnectedAt"]?.toLongOrNull() ?: 0L
            )
        }

        fun encodeList(profiles: List<SavedPcProfile>): String =
            profiles.joinToString(prefix = "[", postfix = "]", separator = ",") { it.toJson() }

        fun decodeList(raw: String?): List<SavedPcProfile> {
            val trimmed = raw?.trim().orEmpty()
            if (!trimmed.startsWith("[") || !trimmed.endsWith("]")) return emptyList()
            val inner = trimmed.substring(1, trimmed.length - 1).trim()
            if (inner.isEmpty()) return emptyList()

            val objects = mutableListOf<String>()
            var depth = 0
            var inQuotes = false
            var escaped = false
            var start = -1

            for (i in inner.indices) {
                val ch = inner[i]
                if (escaped) {
                    escaped = false
                    continue
                }
                if (ch == '\\' && inQuotes) {
                    escaped = true
                    continue
                }
                if (ch == '"') {
                    inQuotes = !inQuotes
                    continue
                }
                if (!inQuotes) {
                    if (ch == '{') {
                        if (depth == 0) start = i
                        depth++
                    } else if (ch == '}') {
                        depth--
                        if (depth == 0 && start >= 0) {
                            objects.add(inner.substring(start, i + 1))
                            start = -1
                        }
                    }
                }
            }
            return objects.mapNotNull { decode(it) }
        }
    }
}
