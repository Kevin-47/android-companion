package com.kevingeorge.androidcompanion

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.util.concurrent.TimeUnit

/**
 * Foreground service maintaining a bidirectional WebSocket connection to windows-companion.
 * Supports typed JSON [CompanionMessage] envelopes as well as legacy plain-text clipboard sync.
 * Author: kevingeorge
 */
class ClipboardSyncService : Service() {

    private val notificationId = 1
    private val channelId = "ClipboardSyncChannel"
    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val deviceId: String by lazy { "${Build.MANUFACTURER} ${Build.MODEL}".trim() }

    private lateinit var okHttpClient: OkHttpClient
    private lateinit var clipboardManager: ClipboardManager
    private lateinit var fileTransferManager: FileTransferManager

    @Volatile
    private var webSocket: WebSocket? = null

    @Volatile
    private var isServiceDestroyed = false

    @Volatile
    private var pendingOutgoingText: String? = null

    private var reconnectionJob: Job? = null

    private val webSocketListener = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            if (isServiceDestroyed || this@ClipboardSyncService.webSocket !== webSocket) {
                webSocket.close(1000, "Stale connection")
                return
            }
            reconnectionJob?.cancel()
            ClipboardState.updateStatus(ConnectionStatus.CONNECTED)
            Log.i(TAG, "WebSocket connected")

            // Identify this Android device to windows-companion.
            val hello = CompanionMessage(
                type = CompanionMessage.MessageType.DEVICE_INFO,
                payload = deviceId,
                deviceId = deviceId
            )
            webSocket.send(hello.toJson())

            // Flush any queued outbound text (e.g., from Share Sheet before connection completed).
            val queued = pendingOutgoingText
            if (!queued.isNullOrEmpty()) {
                pendingOutgoingText = null
                sendClipboardText(queued)
            }
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            if (isServiceDestroyed || this@ClipboardSyncService.webSocket !== webSocket) return

            val message = CompanionMessage.decode(text)
            Log.d(TAG, "Received message type=${message.type} (${message.payload.length} chars)")

            when (message.type) {
                CompanionMessage.MessageType.CLIPBOARD -> applyIncomingClipboard(message.payload)
                CompanionMessage.MessageType.FILE_META -> fileTransferManager.handleIncomingMeta(message.payload)
                CompanionMessage.MessageType.FILE_CHUNK -> fileTransferManager.handleIncomingChunk(message.payload)
                CompanionMessage.MessageType.FILE_COMPLETE -> fileTransferManager.handleIncomingComplete(message.payload)
                CompanionMessage.MessageType.PING -> {
                    val pong = CompanionMessage(
                        type = CompanionMessage.MessageType.PONG,
                        payload = "pong",
                        deviceId = deviceId
                    )
                    webSocket.send(pong.toJson())
                }
                else -> Log.d(TAG, "Unhandled message type: ${message.type}")
            }
        }

        override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
            Log.d(TAG, "Binary message received (${bytes.size} bytes), ignoring")
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            Log.i(TAG, "WebSocket closing: $code / $reason")
            if (isServiceDestroyed || this@ClipboardSyncService.webSocket !== webSocket) return
            this@ClipboardSyncService.webSocket = null
            ClipboardState.updateStatus(ConnectionStatus.DISCONNECTED)
            if (code != 1000 && code != 1001) {
                scheduleReconnect()
            }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            Log.e(TAG, "WebSocket failure: ${t.message}", t)
            if (isServiceDestroyed || this@ClipboardSyncService.webSocket !== webSocket) return
            this@ClipboardSyncService.webSocket = null
            ClipboardState.updateStatus(
                ConnectionStatus.ERROR,
                t.message ?: "Unable to reach windows-companion server"
            )
            scheduleReconnect()
        }
    }

    private fun applyIncomingClipboard(text: String) {
        // ClipboardManager must be accessed on the main thread.
        serviceScope.launch(Dispatchers.Main) {
            if (isServiceDestroyed) return@launch
            try {
                val currentClip = clipboardManager.primaryClip
                val currentText = if (currentClip != null && currentClip.itemCount > 0) {
                    currentClip.getItemAt(0)?.text?.toString()
                } else {
                    null
                }
                if (currentText != text) {
                    val clip = ClipData.newPlainText("PC Sync", text)
                    clipboardManager.setPrimaryClip(clip)
                    ClipboardState.updateLastSyncedText(text)
                    Log.d(TAG, "Updated phone clipboard")
                } else {
                    Log.d(TAG, "Received text matches current clipboard, ignoring")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error setting clipboard: ${e.message}", e)
            }
        }
    }

    private fun sendClipboardText(text: String): Boolean {
        val activeSocket = webSocket
        if (activeSocket == null || ClipboardState.connectionStatus.value != ConnectionStatus.CONNECTED) {
            pendingOutgoingText = text
            return false
        }
        val envelope = CompanionMessage(
            type = CompanionMessage.MessageType.CLIPBOARD,
            payload = text,
            deviceId = deviceId
        )
        val sent = activeSocket.send(envelope.toJson())
        if (sent) {
            ClipboardState.updateLastPushedText(text)
            Log.d(TAG, "Sent clipboard text to PC (${text.length} chars)")
        } else {
            Log.w(TAG, "Failed to enqueue clipboard text on WebSocket")
        }
        return sent
    }

    override fun onCreate() {
        super.onCreate()
        isServiceDestroyed = false
        createNotificationChannel()
        startForeground(notificationId, createNotification())

        okHttpClient = OkHttpClient.Builder()
            .pingInterval(30, TimeUnit.SECONDS)
            .build()

        clipboardManager = ContextCompat.getSystemService(this, ClipboardManager::class.java)
            ?: throw IllegalStateException("ClipboardManager not available.")
        fileTransferManager = FileTransferManager(this)

        Log.i(TAG, "Service created")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "onStartCommand action=${intent?.action}")

        when (intent?.action) {
            ACTION_CONNECT -> {
                val rawAddress = intent.getStringExtra(EXTRA_SERVER_ADDRESS)
                    ?: intent.getStringExtra(EXTRA_IP_ADDRESS)
                val config = ConnectionConfig.parse(rawAddress)
                if (config != null) {
                    ClipboardState.updateServerAddress(config.displayAddress())
                    connectWebSocket(config)
                } else {
                    Log.w(TAG, "CONNECT action received with invalid address: $rawAddress")
                    ClipboardState.updateStatus(ConnectionStatus.ERROR, "Invalid server address")
                }
            }

            ACTION_SEND_TEXT -> {
                val text = intent.getStringExtra(EXTRA_TEXT)
                if (!text.isNullOrEmpty()) {
                    val sent = sendClipboardText(text)
                    if (!sent && webSocket == null) {
                        val stored = ConnectionConfig.parse(ClipboardState.serverAddress.value)
                        if (stored != null) {
                            connectWebSocket(stored)
                        }
                    }
                }
            }

            ACTION_SEND_FILES -> {
                @Suppress("DEPRECATION")
                val uris = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(EXTRA_FILE_URIS, Uri::class.java)
                } else {
                    intent.getParcelableArrayListExtra(EXTRA_FILE_URIS)
                }
                if (!uris.isNullOrEmpty()) {
                    serviceScope.launch {
                        uris.forEach { uri ->
                            fileTransferManager.sendFile(uri, webSocket, deviceId)
                        }
                    }
                }
            }

            ACTION_SEND_COMMAND -> {
                val commandJson = intent.getStringExtra(EXTRA_COMMAND_JSON)
                if (!commandJson.isNullOrEmpty()) {
                    sendTypedMessage(CompanionMessage.MessageType.COMMAND, commandJson)
                }
            }

            ACTION_SEND_NOTIFICATION -> {
                val notifJson = intent.getStringExtra(EXTRA_NOTIFICATION_JSON)
                if (!notifJson.isNullOrEmpty()) {
                    sendTypedMessage(CompanionMessage.MessageType.NOTIFICATION, notifJson)
                }
            }

            else -> {
                if (webSocket == null) {
                    val stored = ConnectionConfig.parse(ClipboardState.serverAddress.value)
                    if (stored != null) {
                        Log.i(TAG, "Service restarted, connecting to stored address")
                        connectWebSocket(stored)
                    }
                }
            }
        }

        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        isServiceDestroyed = true
        pendingOutgoingText = null
        Log.i(TAG, "Service destroying")
        reconnectionJob?.cancel()
        fileTransferManager.closeAllSessions()
        val socketToClose = webSocket
        webSocket = null
        socketToClose?.close(1000, "Service shutting down")
        serviceScope.cancel()
        okHttpClient.dispatcher.executorService.shutdown()
        ClipboardState.updateStatus(ConnectionStatus.DISCONNECTED)
        super.onDestroy()
    }

    private fun connectWebSocket(config: ConnectionConfig) {
        if (isServiceDestroyed) return
        reconnectionJob?.cancel()

        val previousSocket = webSocket
        if (previousSocket != null) {
            Log.d(TAG, "Closing existing connection before new attempt")
            webSocket = null
            previousSocket.close(1001, "New connection requested")
        }

        val serverUrl = config.toWebSocketUrl()
        Log.i(TAG, "Connecting to $serverUrl")
        ClipboardState.updateStatus(ConnectionStatus.CONNECTING)

        val request = Request.Builder().url(serverUrl).build()
        webSocket = okHttpClient.newWebSocket(request, webSocketListener)
    }

    private fun scheduleReconnect() {
        if (isServiceDestroyed) return
        if (reconnectionJob?.isActive == true) {
            Log.d(TAG, "Reconnect already scheduled")
            return
        }
        val config = ConnectionConfig.parse(ClipboardState.serverAddress.value)
        if (config == null) {
            Log.w(TAG, "Cannot schedule reconnect, server address is missing or invalid")
            ClipboardState.updateStatus(ConnectionStatus.ERROR, "Server address is missing")
            return
        }

        reconnectionJob = serviceScope.launch {
            try {
                Log.i(TAG, "Scheduling reconnect in ${RECONNECT_DELAY_MS / 1000}s")
                delay(RECONNECT_DELAY_MS)
                if (!isServiceDestroyed) {
                    connectWebSocket(config)
                }
            } catch (_: CancellationException) {
                Log.d(TAG, "Reconnection cancelled")
            } catch (e: Exception) {
                Log.e(TAG, "Error during reconnection: ${e.message}", e)
                ClipboardState.updateStatus(ConnectionStatus.ERROR, e.message)
            }
        }
    }

    private fun sendTypedMessage(type: CompanionMessage.MessageType, payload: String): Boolean {
        val activeSocket = webSocket
        if (activeSocket == null || ClipboardState.connectionStatus.value != ConnectionStatus.CONNECTED) {
            return false
        }
        val envelope = CompanionMessage(
            type = type,
            payload = payload,
            deviceId = deviceId
        )
        return activeSocket.send(envelope.toJson())
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val serviceChannel = NotificationChannel(
                channelId,
                "Clipboard Sync Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Background sync channel for android-companion"
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(serviceChannel)
        }
    }

    private fun createNotification(): Notification {
        val notificationIntent = Intent(this, MainActivity::class.java)
        val pendingIntentFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val pendingIntent = PendingIntent.getActivity(this, 0, notificationIntent, pendingIntentFlags)

        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("android-companion Sync Active")
            .setContentText("Bidirectional clipboard sync with windows-companion is running.")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    companion object {
        private const val TAG = "ClipboardSyncService"
        const val ACTION_CONNECT = "com.kevingeorge.androidcompanion.CONNECT"
        const val ACTION_SEND_TEXT = "com.kevingeorge.androidcompanion.SEND_TEXT"
        const val ACTION_SEND_FILES = "com.kevingeorge.androidcompanion.SEND_FILES"
        const val ACTION_SEND_COMMAND = "com.kevingeorge.androidcompanion.SEND_COMMAND"
        const val ACTION_SEND_NOTIFICATION = "com.kevingeorge.androidcompanion.SEND_NOTIFICATION"
        const val EXTRA_SERVER_ADDRESS = "com.kevingeorge.androidcompanion.SERVER_ADDRESS"
        const val EXTRA_IP_ADDRESS = "com.kevingeorge.androidcompanion.IP_ADDRESS"
        const val EXTRA_TEXT = "com.kevingeorge.androidcompanion.TEXT"
        const val EXTRA_FILE_URIS = "com.kevingeorge.androidcompanion.FILE_URIS"
        const val EXTRA_COMMAND_JSON = "com.kevingeorge.androidcompanion.COMMAND_JSON"
        const val EXTRA_NOTIFICATION_JSON = "com.kevingeorge.androidcompanion.NOTIFICATION_JSON"
        private const val RECONNECT_DELAY_MS = 5000L
    }
}
