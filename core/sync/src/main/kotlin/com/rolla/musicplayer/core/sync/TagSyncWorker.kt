package com.rolla.musicplayer.core.sync

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit
import com.rolla.musicplayer.core.sync.net.isOnWifi as activeNetworkIsWifi

/**
 * The 15-minute background check: one [TagSyncEngine.syncIfNeeded], on Wi-Fi only ([runPeriodicCheck]). WorkManager
 * builds the worker by reflection, so the engine comes from [TagSyncWorkerEntryPoint]. Always [Result.success]: a
 * failed check shows through the sync status line, and the next period checks again.
 */
class TagSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        runPeriodicCheck(
            isOnWifi = { activeNetworkIsWifi(applicationContext) },
            check = {
                EntryPointAccessors.fromApplication(applicationContext, TagSyncWorkerEntryPoint::class.java)
                    .tagSyncEngine()
                    .syncIfNeeded()
            },
            log = { Log.w(LOG_TAG, it) },
        )
        return Result.success()
    }

    private companion object {
        const val LOG_TAG = "TagSync"
    }
}

/**
 * The worker's one check: off Wi-Fi nothing goes out (the unmetered constraint alone lets Ethernet and unmetered
 * cellular through). Only cancellation escapes; a failure is logged by class name only.
 */
@Suppress("TooGenericExceptionCaught") // The worker must return success whatever the check throws.
internal suspend fun runPeriodicCheck(isOnWifi: () -> Boolean, check: suspend () -> Unit, log: (String) -> Unit) {
    try {
        if (isOnWifi()) check()
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        log("periodic check failed: ${error.javaClass.simpleName}")
    }
}

/** Hands [TagSyncWorker] the one [TagSyncEngine]. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface TagSyncWorkerEntryPoint {
    fun tagSyncEngine(): TagSyncEngine
}

/**
 * Schedules [TagSyncWorker] as the unique periodic work [UNIQUE_WORK_NAME]: every 15 minutes, on an unmetered network
 * only. [schedule] keeps work already enqueued, so app starts never reset its period.
 */
class WorkManagerPeriodicSyncCheck(private val context: Context) : PeriodicSyncCheck {

    override fun schedule() {
        val request = PeriodicWorkRequestBuilder<TagSyncWorker>(PERIOD_MINUTES, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(UNIQUE_WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    override fun cancel() {
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
    }

    private companion object {
        const val UNIQUE_WORK_NAME = "tag-sync-check"
        const val PERIOD_MINUTES = 15L
    }
}
