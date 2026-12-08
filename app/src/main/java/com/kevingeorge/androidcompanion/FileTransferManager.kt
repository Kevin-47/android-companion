package com.kevingeorge.androidcompanion

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Base64
import android.util.Log
import androidx.core.app.NotificationCompat
import okhttp3.WebSocket
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Handles chunked bidirectional file & image transfers over WebSocket
 * and saves incoming files to Downloads/android-companion.
 * Author: kevingeorge
 */
class FileTransferManager(private val context: Context) {

    private data class IncomingSession(
        val meta: FileMetaPayload,
        val tempFile: File,
        val outputStream: FileOutputStream,
        var bytesReceived: Long = 0L
    )

    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val incomingSessions = ConcurrentHashMap<String, IncomingSession>()

    init {
        ensureNotificationChannel()
    }

    /**
     * Streams a local [uri] to `windows-companion` in Base64-encoded chunks.
     */
    fun sendFile(uri: Uri, webSocket: WebSocket?, deviceId: String): Boolean {
        if (webSocket == null || ClipboardState.connectionStatus.value != ConnectionStatus.CONNECTED) {
            return false
        }

        val (fileName, fileSize) = queryFileMetadata(uri)
        val mimeType = context.contentResolver.getType(uri) ?: "application/octet-stream"
        val transferId = UUID.randomUUID().toString()
        val totalChunks = if (fileSize > 0L) {
            ((fileSize + CHUNK_SIZE_BYTES - 1) / CHUNK_SIZE_BYTES).toInt()
        } else {
            0
        }

        val notifId = transferId.hashCode()
        ClipboardState.upsertTransfer(
            TransferProgress(
                transferId = transferId,
                fileName = fileName,
                direction = TransferProgress.Direction.UPLOAD,
                bytesTransferred = 0L,
                totalBytes = fileSize,
                status = TransferProgress.Status.IN_PROGRESS
            )
        )
        postProgressNotification(notifId, "Sending $fileName", 0, fileSize.toInt(), indeterminate = fileSize <= 0L)

        return try {
            val meta = FileMetaPayload(
                transferId = transferId,
                fileName = fileName,
                mimeType = mimeType,
                sizeBytes = fileSize,
                totalChunks = totalChunks
            )
            val metaMsg = CompanionMessage(
                type = CompanionMessage.MessageType.FILE_META,
                payload = meta.toJson(),
                deviceId = deviceId
            )
            if (!webSocket.send(metaMsg.toJson())) {
                throw IllegalStateException("WebSocket rejected file metadata frame")
            }

            var bytesSent = 0L
            var chunkIndex = 0
            context.contentResolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(CHUNK_SIZE_BYTES)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break

                    val encoded = Base64.encodeToString(buffer, 0, read, Base64.NO_WRAP)
                    val chunkMsg = CompanionMessage(
                        type = CompanionMessage.MessageType.FILE_CHUNK,
                        payload = FileChunkPayload(transferId, chunkIndex, encoded).toJson(),
                        deviceId = deviceId
                    )
                    if (!webSocket.send(chunkMsg.toJson())) {
                        throw IllegalStateException("WebSocket closed during file upload")
                    }

                    bytesSent += read
                    chunkIndex++
                    ClipboardState.upsertTransfer(
                        TransferProgress(
                            transferId = transferId,
                            fileName = fileName,
                            direction = TransferProgress.Direction.UPLOAD,
                            bytesTransferred = bytesSent,
                            totalBytes = fileSize.coerceAtLeast(bytesSent),
                            status = TransferProgress.Status.IN_PROGRESS
                        )
                    )
                    postProgressNotification(
                        notifId,
                        "Sending $fileName",
                        bytesSent.toInt(),
                        fileSize.coerceAtLeast(bytesSent).toInt(),
                        indeterminate = false
                    )
                }
            } ?: throw IllegalStateException("Unable to open selected file")

            val completeMsg = CompanionMessage(
                type = CompanionMessage.MessageType.FILE_COMPLETE,
                payload = FileCompletePayload(transferId, fileName).toJson(),
                deviceId = deviceId
            )
            webSocket.send(completeMsg.toJson())

            ClipboardState.upsertTransfer(
                TransferProgress(
                    transferId = transferId,
                    fileName = fileName,
                    direction = TransferProgress.Direction.UPLOAD,
                    bytesTransferred = bytesSent,
                    totalBytes = bytesSent,
                    status = TransferProgress.Status.COMPLETED
                )
            )
            postCompletionNotification(notifId, "Sent $fileName", "Delivered to windows-companion", openDownloads = false)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send file $fileName: ${e.message}", e)
            ClipboardState.upsertTransfer(
                TransferProgress(
                    transferId = transferId,
                    fileName = fileName,
                    direction = TransferProgress.Direction.UPLOAD,
                    bytesTransferred = 0L,
                    totalBytes = fileSize,
                    status = TransferProgress.Status.FAILED,
                    errorMessage = e.message
                )
            )
            postCompletionNotification(notifId, "Send failed: $fileName", e.message ?: "Transfer error", openDownloads = false)
            false
        }
    }

    fun handleIncomingMeta(rawPayload: String) {
        val meta = FileMetaPayload.decode(rawPayload) ?: run {
            Log.w(TAG, "Invalid FILE_META payload")
            return
        }
        val safeName = sanitizeFileName(meta.fileName)
        val tempFile = File(context.cacheDir, "incoming_${meta.transferId}_$safeName.tmp")
        try {
            val stream = FileOutputStream(tempFile)
            incomingSessions[meta.transferId] = IncomingSession(
                meta = meta.copy(fileName = safeName),
                tempFile = tempFile,
                outputStream = stream
            )
            ClipboardState.upsertTransfer(
                TransferProgress(
                    transferId = meta.transferId,
                    fileName = safeName,
                    direction = TransferProgress.Direction.DOWNLOAD,
                    bytesTransferred = 0L,
                    totalBytes = meta.sizeBytes,
                    status = TransferProgress.Status.IN_PROGRESS
                )
            )
            postProgressNotification(
                meta.transferId.hashCode(),
                "Receiving $safeName",
                0,
                meta.sizeBytes.toInt(),
                indeterminate = meta.sizeBytes <= 0L
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to prepare incoming file ${meta.fileName}: ${e.message}", e)
        }
    }

    fun handleIncomingChunk(rawPayload: String) {
        val chunk = FileChunkPayload.decode(rawPayload) ?: return
        val session = incomingSessions[chunk.transferId] ?: return
        try {
            val decoded = Base64.decode(chunk.dataBase64, Base64.DEFAULT)
            session.outputStream.write(decoded)
            session.bytesReceived += decoded.size

            val total = session.meta.sizeBytes.coerceAtLeast(session.bytesReceived)
            ClipboardState.upsertTransfer(
                TransferProgress(
                    transferId = session.meta.transferId,
                    fileName = session.meta.fileName,
                    direction = TransferProgress.Direction.DOWNLOAD,
                    bytesTransferred = session.bytesReceived,
                    totalBytes = total,
                    status = TransferProgress.Status.IN_PROGRESS
                )
            )
            postProgressNotification(
                session.meta.transferId.hashCode(),
                "Receiving ${session.meta.fileName}",
                session.bytesReceived.toInt(),
                total.toInt(),
                indeterminate = false
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error writing chunk ${chunk.index}: ${e.message}", e)
            abortSession(chunk.transferId, e.message)
        }
    }

    fun handleIncomingComplete(rawPayload: String) {
        val complete = FileCompletePayload.decode(rawPayload) ?: return
        val session = incomingSessions.remove(complete.transferId) ?: return
        val notifId = session.meta.transferId.hashCode()

        try {
            session.outputStream.flush()
            session.outputStream.close()
            saveToDownloads(session.tempFile, session.meta.fileName, session.meta.mimeType)

            ClipboardState.upsertTransfer(
                TransferProgress(
                    transferId = session.meta.transferId,
                    fileName = session.meta.fileName,
                    direction = TransferProgress.Direction.DOWNLOAD,
                    bytesTransferred = session.bytesReceived,
                    totalBytes = session.bytesReceived,
                    status = TransferProgress.Status.COMPLETED
                )
            )
            postCompletionNotification(
                notifId,
                "Received ${session.meta.fileName}",
                "Saved to Downloads/android-companion",
                openDownloads = true
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to finalize incoming file ${session.meta.fileName}: ${e.message}", e)
            ClipboardState.upsertTransfer(
                TransferProgress(
                    transferId = session.meta.transferId,
                    fileName = session.meta.fileName,
                    direction = TransferProgress.Direction.DOWNLOAD,
                    bytesTransferred = session.bytesReceived,
                    totalBytes = session.meta.sizeBytes,
                    status = TransferProgress.Status.FAILED,
                    errorMessage = e.message
                )
            )
            postCompletionNotification(
                notifId,
                "Download failed: ${session.meta.fileName}",
                e.message ?: "Could not save file",
                openDownloads = false
            )
        } finally {
            session.tempFile.delete()
        }
    }

    fun closeAllSessions() {
        incomingSessions.keys.toList().forEach { id ->
            abortSession(id, "Connection closed")
        }
    }

    private fun abortSession(transferId: String, reason: String?) {
        val session = incomingSessions.remove(transferId) ?: return
        try {
            session.outputStream.close()
        } catch (_: Exception) {
        }
        session.tempFile.delete()
        ClipboardState.upsertTransfer(
            TransferProgress(
                transferId = session.meta.transferId,
                fileName = session.meta.fileName,
                direction = TransferProgress.Direction.DOWNLOAD,
                bytesTransferred = session.bytesReceived,
                totalBytes = session.meta.sizeBytes,
                status = TransferProgress.Status.FAILED,
                errorMessage = reason
            )
        )
    }

    private fun saveToDownloads(sourceFile: File, fileName: String, mimeType: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(
                    MediaStore.Downloads.RELATIVE_PATH,
                    "${Environment.DIRECTORY_DOWNLOADS}/android-companion"
                )
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("MediaStore rejected file insert")

            try {
                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { input -> input.copyTo(out) }
                } ?: throw IllegalStateException("Unable to open MediaStore output stream")

                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
        } else {
            @Suppress("DEPRECATION")
            val downloadsRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val targetDir = File(downloadsRoot, "android-companion").apply { mkdirs() }
            val targetFile = File(targetDir, fileName)
            sourceFile.inputStream().use { input ->
                FileOutputStream(targetFile).use { out -> input.copyTo(out) }
            }
        }
    }

    private fun queryFileMetadata(uri: Uri): Pair<String, Long> {
        var name = "shared_file_${System.currentTimeMillis()}"
        var size = 0L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) {
                    cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { name = it }
                }
                if (sizeIdx >= 0) {
                    size = cursor.getLong(sizeIdx)
                }
            }
        }
        return sanitizeFileName(name) to size
    }

    private fun sanitizeFileName(raw: String): String =
        raw.replace(Regex("""[\\/:*?"<>|]"""), "_").ifBlank { "file_${System.currentTimeMillis()}" }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "File Transfers",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Progress and completion alerts for android-companion file transfers"
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun postProgressNotification(
        notifId: Int,
        title: String,
        progress: Int,
        max: Int,
        indeterminate: Boolean
    ) {
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setOngoing(true)
            .setSilent(true)
            .setProgress(max.coerceAtLeast(1), progress.coerceAtLeast(0), indeterminate)
        notificationManager.notify(notifId, builder.build())
    }

    private fun postCompletionNotification(
        notifId: Int,
        title: String,
        text: String,
        openDownloads: Boolean
    ) {
        val intent = if (openDownloads) {
            Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS)
        } else {
            Intent(context, MainActivity::class.java)
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val pendingIntent = PendingIntent.getActivity(context, notifId, intent, flags)

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
        notificationManager.notify(notifId, builder.build())
    }

    companion object {
        private const val TAG = "FileTransferManager"
        private const val CHANNEL_ID = "FileTransferChannel"
        private const val CHUNK_SIZE_BYTES = 48 * 1024
    }
}
