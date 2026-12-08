package com.kevingeorge.androidcompanion

/**
 * Pure-JVM filter rules for [NotificationMirrorService].
 * Author: kevingeorge
 */
object NotificationMirrorFilter {

    fun shouldForward(
        packageName: String,
        ownPackageName: String,
        isOngoing: Boolean,
        isGroupSummary: Boolean,
        mirrorEnabled: Boolean,
        allowedPackages: Set<String>
    ): Boolean {
        if (!mirrorEnabled) return false
        if (packageName.isBlank() || packageName == ownPackageName) return false
        if (isOngoing || isGroupSummary) return false
        if (allowedPackages.isNotEmpty() && packageName !in allowedPackages) return false
        return true
    }
}
