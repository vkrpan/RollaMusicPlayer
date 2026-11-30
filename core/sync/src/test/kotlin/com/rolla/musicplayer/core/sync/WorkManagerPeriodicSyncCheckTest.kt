package com.rolla.musicplayer.core.sync

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

/**
 * The 15-minute background check's scheduling (tag sync phase D, Task 4), through the real WorkManager on Robolectric.
 * The worker itself is one call through Hilt's entry point and is exercised on the phone.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class WorkManagerPeriodicSyncCheckTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var workManager: WorkManager
    private lateinit var check: WorkManagerPeriodicSyncCheck

    @Before
    fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder().setExecutor(SynchronousExecutor()).build(),
        )
        workManager = WorkManager.getInstance(context)
        check = WorkManagerPeriodicSyncCheck(context)
    }

    @Test
    fun schedule_enqueuesOneUnmeteredWorkEvery15Minutes() {
        check.schedule()

        val work = workInfos().single()
        assertEquals(WorkInfo.State.ENQUEUED, work.state)
        assertEquals(NetworkType.UNMETERED, work.constraints.requiredNetworkType)
        assertEquals(TimeUnit.MINUTES.toMillis(15), work.periodicityInfo?.repeatIntervalMillis)
    }

    @Test
    fun scheduleTwice_keepsTheFirstWork() {
        check.schedule()
        val first = workInfos().single().id

        check.schedule()

        assertEquals(first, workInfos().single { it.state == WorkInfo.State.ENQUEUED }.id)
    }

    @Test
    fun cancel_cancelsIt() {
        check.schedule()

        check.cancel()

        assertEquals(WorkInfo.State.CANCELLED, workInfos().single().state)
    }

    private fun workInfos(): List<WorkInfo> = workManager.getWorkInfosForUniqueWork(UNIQUE_WORK).get()

    private companion object {
        const val UNIQUE_WORK = "tag-sync-check"
    }
}
