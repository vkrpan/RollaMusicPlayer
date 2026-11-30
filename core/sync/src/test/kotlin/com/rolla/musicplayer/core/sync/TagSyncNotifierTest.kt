package com.rolla.musicplayer.core.sync

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Tag sync phase C, Task 6: a sync that queued file updates posts "Update N tracks for synced tag changes" on the
 * low-importance "Tag sync" channel, only when notifications are already allowed (enabled and, on 33+,
 * POST_NOTIFICATIONS granted; Manage tags asks after a pairing), and never while Manage tags is in the foreground
 * (its banner shows). Tapping it opens Manage tags through its deep link. N is the whole queue's count, and Manage
 * tags resuming cancels it (final review M2, M3).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class TagSyncNotifierTest {

    private val context: Application = ApplicationProvider.getApplicationContext()
    private val notificationManager = context.getSystemService(NotificationManager::class.java)
    private val manager = shadowOf(notificationManager)
    private val notifier = TagSyncNotifier(context)

    private fun synced(queuedSongs: Int) = SyncOutcome.Synced(newCount = 0, at = 0L, queuedSongs = queuedSongs)

    private fun grantPermission() = shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

    private val Notification.title get() = extras.getCharSequence(Notification.EXTRA_TITLE).toString()

    @Test
    fun allowed_postsOnceOnTheTagSyncChannel_andTheTapOpensManageTags() {
        grantPermission()

        notifier.onSyncEnded(synced(queuedSongs = 14), pendingFileUpdates = 14)

        val notification = manager.allNotifications.single()
        assertEquals("Update 14 tracks for synced tag changes", notification.title)
        val channel = notificationManager.getNotificationChannel(notification.channelId)
        assertEquals("Tag sync", channel.name)
        assertEquals(NotificationManager.IMPORTANCE_LOW, channel.importance)
        val tap = shadowOf(notification.contentIntent).savedIntent
        assertEquals(Intent.ACTION_VIEW, tap.action)
        assertEquals(TagSyncNotifier.MANAGE_TAGS_DEEP_LINK, tap.dataString)
        assertEquals(context.packageName, tap.`package`)

        // A later sync replaces it: still one notification, in the singular for one track.
        notifier.onSyncEnded(synced(queuedSongs = 1), pendingFileUpdates = 1)
        assertEquals("Update 1 track for synced tag changes", manager.allNotifications.single().title)
    }

    // Final review M2 (ruling): N is the whole queue after the sync (the banner's N), not the rows this sync queued: 14
    // left unapplied plus 1 new read "Update 15 tracks". Mutation: count queuedSongs → "Update 1 track" → RED.
    @Test
    fun aLaterSync_countsEveryPendingUpdate_asTheBannerDoes() {
        grantPermission()

        notifier.onSyncEnded(synced(queuedSongs = 1), pendingFileUpdates = 15)

        assertEquals("Update 15 tracks for synced tag changes", manager.allNotifications.single().title)
    }

    // Final review M3: Manage tags resuming (its banner shows) cancels a posted notification, so a later tap never
    // opens a screen with nothing to apply. Mutation: no cancel on resume → still posted → RED.
    @Test
    fun manageTagsResumed_cancelsThePostedNotification() {
        grantPermission()
        notifier.onSyncEnded(synced(queuedSongs = 14), pendingFileUpdates = 14)
        assertEquals("posted (control)", 1, manager.allNotifications.size)

        notifier.isManageTagsInForeground = true

        assertTrue("cancelled when Manage tags resumes", manager.allNotifications.isEmpty())
    }

    @Test
    @Config(sdk = [32])
    fun allowedBefore33_needsNoPermission_postsOnce() {
        notifier.onSyncEnded(synced(queuedSongs = 3), pendingFileUpdates = 3)

        assertEquals("Update 3 tracks for synced tag changes", manager.allNotifications.single().title)
    }

    @Test
    fun notAllowed_permissionNotGranted_postsNothing() {
        notifier.onSyncEnded(synced(queuedSongs = 14), pendingFileUpdates = 14)

        assertTrue(manager.allNotifications.isEmpty())
    }

    @Test
    @Config(sdk = [32])
    fun notAllowed_notificationsTurnedOff_postsNothing() {
        manager.setNotificationsEnabled(false)

        notifier.onSyncEnded(synced(queuedSongs = 14), pendingFileUpdates = 14)

        assertTrue(manager.allNotifications.isEmpty())
    }

    @Test
    fun manageTagsInForeground_postsNothing() {
        grantPermission()
        notifier.isManageTagsInForeground = true

        notifier.onSyncEnded(synced(queuedSongs = 14), pendingFileUpdates = 14)

        assertTrue(manager.allNotifications.isEmpty())
    }

    @Test
    fun nothingQueued_orAnotherOutcome_postsNothing() {
        grantPermission()

        notifier.onSyncEnded(synced(queuedSongs = 0), pendingFileUpdates = 0)
        notifier.onSyncEnded(SyncOutcome.PcNotReachable, pendingFileUpdates = 0)

        assertTrue(manager.allNotifications.isEmpty())
    }
}
