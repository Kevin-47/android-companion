package com.kevingeorge.androidcompanion

/**
 * Phase 3 payload models carried inside [CompanionMessage.payload] for file transfers
 * and notification mirroring.
 * Author: kevingeorge
 */
data class FileMetaPayload(
    val transferId: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val totalChunks: Int
) {
    fun toJson(): String = JsonCodec.buildFlatObject(
        "transferId" to transferId,
        "fileName" to fileName,
        "mimeType" to mimeType,
        "sizeBytes" to sizeBytes,
        "totalChunks" to totalChunks
    )

    companion object {
        fun decode(raw: String): FileMetaPayload? {
            val fields = JsonCodec.parseFlatObject(raw) ?: return null
            val transferId = fields["transferId"]?.takeIf { it.isNotBlank() } ?: return null
            val fileName = fields["fileName"]?.takeIf { it.isNotBlank() } ?: return null
            return FileMetaPayload(
                transferId = transferId,
                fileName = fileName,
                mimeType = fields["mimeType"]?.ifBlank { "application/octet-stream" }
                    ?: "application/octet-stream",
                sizeBytes = fields["sizeBytes"]?.toLongOrNull() ?: 0L,
                totalChunks = fields["totalChunks"]?.toIntOrNull() ?: 0
            )
        }
    }
}

data class FileChunkPayload(
    val transferId: String,
    val index: Int,
    val dataBase64: String
) {
    fun toJson(): String = JsonCodec.buildFlatObject(
        "transferId" to transferId,
        "index" to index,
        "data" to dataBase64
    )

    companion object {
        fun decode(raw: String): FileChunkPayload? {
            val fields = JsonCodec.parseFlatObject(raw) ?: return null
            val transferId = fields["transferId"]?.takeIf { it.isNotBlank() } ?: return null
            val index = fields["index"]?.toIntOrNull() ?: return null
            val data = fields["data"] ?: return null
            return FileChunkPayload(transferId = transferId, index = index, dataBase64 = data)
        }
    }
}

data class FileCompletePayload(
    val transferId: String,
    val fileName: String
) {
    fun toJson(): String = JsonCodec.buildFlatObject(
        "transferId" to transferId,
        "fileName" to fileName
    )

    companion object {
        fun decode(raw: String): FileCompletePayload? {
            val fields = JsonCodec.parseFlatObject(raw) ?: return null
            val transferId = fields["transferId"]?.takeIf { it.isNotBlank() } ?: return null
            return FileCompletePayload(
                transferId = transferId,
                fileName = fields["fileName"].orEmpty()
            )
        }
    }
}

data class NotificationPayload(
    val packageName: String,
    val appName: String,
    val title: String,
    val text: String,
    val timestamp: Long = System.currentTimeMillis()
) {
    fun toJson(): String = JsonCodec.buildFlatObject(
        "packageName" to packageName,
        "appName" to appName,
        "title" to title,
        "text" to text,
        "timestamp" to timestamp
    )

    companion object {
        fun decode(raw: String): NotificationPayload? {
            val fields = JsonCodec.parseFlatObject(raw) ?: return null
            val packageName = fields["packageName"]?.takeIf { it.isNotBlank() } ?: return null
            return NotificationPayload(
                packageName = packageName,
                appName = fields["appName"].orEmpty(),
                title = fields["title"].orEmpty(),
                text = fields["text"].orEmpty(),
                timestamp = fields["timestamp"]?.toLongOrNull() ?: System.currentTimeMillis()
            )
        }
    }
}
