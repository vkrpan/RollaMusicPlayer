package com.rolla.musicplayer.feature.tageditor.managetags

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.util.TimeZone
import javax.inject.Qualifier

/**
 * Qualifies the `() -> TimeZone` Manage tags reads each time it writes "Last synced HH:mm": the device's zone in
 * production (read per line, so a zone change shows at the next update), a fixed one in tests. The sync time itself
 * is the epoch milliseconds the engine's own injectable clock (`SyncClock`) stored with the sync state.
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ManageTagsTimeZone

/** Binds [ManageTagsTimeZone] to the device's current zone. */
@Module
@InstallIn(SingletonComponent::class)
object ManageTagsTimeZoneModule {

    @Provides
    @ManageTagsTimeZone
    fun provideManageTagsTimeZone(): () -> TimeZone = TimeZone::getDefault
}
