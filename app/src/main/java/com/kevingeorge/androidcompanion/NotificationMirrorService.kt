package com.kevingeorge.androidcompanion

import android.app.Notification
import android.content.Intent
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log

/**
 * Listens for incoming Android notifications and forwards allowed ones
 * to windows-companion over [ClipboardSyncService].
 * Author: kevingeorge
 */
class NotificationMirrorService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val posted = sbn ?: return
        val notification = posted.notification ?: return

        val isOngoing = (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0
        val isGroupSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0

        val shouldForward = NotificationMirrorFilter.shouldForward(
            packageName = posted.packageName.orEmpty(),
            ownPackageName = packageName,
            isOngoing = isOngoing,
            isGroupSummary = isGroupSummary,
            mirrorEnabled = ClipboardState.notificationMirrorEnabled.value,
            allowedPackages = ClipboardState.mirroredAppPackages.value
        )
        if (!shouldForward) return
        if (ClipboardState.connectionStatus.value != ConnectionStatus.CONNECTED) return

        val extras = notification.extras
        val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras?.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()

        if (title.isBlank() && text.isBlank()) return

        val appName = resolveAppName(posted.packageName)
        val payload = NotificationPayload(
            packageName = posted.packageName,
            appName = appName,
            title = title,
            text = text,
            timestamp = posted.postTime
        )

        val intent = Intent(this, ClipboardSyncService::class.java).apply {
            action = ClipboardSyncService.ACTION_SEND_NOTIFICATION
            putExtra(ClipboardSyncService.EXTRA_NOTIFICATION_JSON, payload.toJson())
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to forward notification: ${e.message}")
        }
    }

    private fun resolveAppName(pkg: String): String = try {
        val appInfo = packageManager.getApplicationInfo(pkg, 0)
        packageManager.getApplicationLabel(appInfo).toString()
    } catch (_: Exception) {
        pkg
    }

    companion object {
        private const val TAG = "NotificationMirrorSvc"
    }
}
