package com.rolla.musicplayer.core.sync

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tells the user, outside Manage tags, that a sync queued file updates: after a [SyncOutcome.Synced] with
 * `queuedSongs > 0` it posts "Update N tracks for synced tag changes" on the low-importance "Tag sync" channel, N being
 * every pending file update (the banner's N, not only this sync's); a tap opens Manage tags through
 * [MANAGE_TAGS_DEEP_LINK]. It posts only when notifications are allowed (enabled and, on 33+, POST_NOTIFICATIONS
 * granted; Manage tags asks for it after a pairing), and never while Manage tags is in the foreground
 * ([isManageTagsInForeground]), where the banner already shows. A later sync replaces the notification; Manage tags
 * resuming cancels it.
 */
@Singleton
class TagSyncNotifier @Inject constructor(@ApplicationContext private val context: Context) {

    /** Set by Manage tags while it is resumed; its resuming cancels a posted notification (its banner shows). */
    @Volatile
    var isManageTagsInForeground = false
        set(value) {
            field = value
            if (value) NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        }

    /**
     * Called by [TagSyncEngine] once per sync run, from any thread, with the whole file-update queue's count
     * ([pendingFileUpdates], the banner's N) when the run queued any, else 0.
     */
    fun onSyncEnded(outcome: SyncOutcome, pendingFileUpdates: Int) {
        val queued = (outcome as? SyncOutcome.Synced)?.queuedSongs ?: 0
        if (queued <= 0 || pendingFileUpdates <= 0) return
        if (isManageTagsInForeground || !areNotificationsAllowed()) return
        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName(CHANNEL_NAME)
                .build(),
        )
        val count = if (pendingFileUpdates == 1) "1 track" else "$pendingFileUpdates tracks"
        val text = "Update $count for synced tag changes"
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle(text)
            .setContentIntent(openManageTags())
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        post(manager, notification)
    }

    private fun areNotificationsAllowed(): Boolean {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PERMISSION_GRANTED
        return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    // The app's own deep link (MainActivity's intent filter); NavController builds Home under Manage tags.
    private fun openManageTags(): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(Intent.ACTION_VIEW, Uri.parse(MANAGE_TAGS_DEEP_LINK))
            .setPackage(context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    // MissingPermission: areNotificationsAllowed() checked it; a revocation in between throws SecurityException.
    @SuppressLint("MissingPermission")
    private fun post(manager: NotificationManagerCompat, notification: android.app.Notification) {
        try {
            manager.notify(NOTIFICATION_ID, notification)
        } catch (error: SecurityException) {
            Log.w(LOG_TAG, "posting the file-update notification failed: ${error.javaClass.simpleName}")
        }
    }

    companion object {
        /** Opens Manage tags (MainActivity's NavHost); the tap target of the notification. */
        const val MANAGE_TAGS_DEEP_LINK = "rollamusic://managetags"

        private const val CHANNEL_ID = "tag_sync"
        private const val CHANNEL_NAME = "Tag sync"
        private const val NOTIFICATION_ID = 2001
        private const val LOG_TAG = "TagSync"
    }
}
