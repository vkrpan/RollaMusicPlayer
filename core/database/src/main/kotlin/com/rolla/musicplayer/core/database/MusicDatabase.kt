package com.rolla.musicplayer.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.rolla.musicplayer.core.database.converter.ShortListConverter
import com.rolla.musicplayer.core.database.dao.AlbumDao
import com.rolla.musicplayer.core.database.dao.ArtistDao
import com.rolla.musicplayer.core.database.dao.CustomTagDao
import com.rolla.musicplayer.core.database.dao.EqualizerPresetDao
import com.rolla.musicplayer.core.database.dao.FolderDao
import com.rolla.musicplayer.core.database.dao.PlaybackQueueDao
import com.rolla.musicplayer.core.database.dao.PlaylistDao
import com.rolla.musicplayer.core.database.dao.SearchDao
import com.rolla.musicplayer.core.database.dao.SongDao
import com.rolla.musicplayer.core.database.dao.TagSyncDao
import com.rolla.musicplayer.core.database.entity.CustomTagCounterEntity
import com.rolla.musicplayer.core.database.entity.CustomTagEntity
import com.rolla.musicplayer.core.database.entity.EqualizerPresetEntity
import com.rolla.musicplayer.core.database.entity.PlaybackQueueEntity
import com.rolla.musicplayer.core.database.entity.PlaybackStateEntity
import com.rolla.musicplayer.core.database.entity.PlaylistEntity
import com.rolla.musicplayer.core.database.entity.PlaylistSongCrossRef
import com.rolla.musicplayer.core.database.entity.SongCustomTagCrossRef
import com.rolla.musicplayer.core.database.entity.SongEntity
import com.rolla.musicplayer.core.database.entity.SyncFileUpdateEntity
import com.rolla.musicplayer.core.database.entity.TagSyncStateEntity

@Database(
    entities = [
        SongEntity::class,
        PlaylistEntity::class,
        PlaylistSongCrossRef::class,
        EqualizerPresetEntity::class,
        PlaybackQueueEntity::class,
        PlaybackStateEntity::class,
        CustomTagEntity::class,
        CustomTagCounterEntity::class,
        SongCustomTagCrossRef::class,
        TagSyncStateEntity::class,
        SyncFileUpdateEntity::class,
    ],
    version = 9,
    exportSchema = true,
)
@TypeConverters(ShortListConverter::class)
abstract class MusicDatabase : RoomDatabase() {

    abstract fun songDao(): SongDao

    abstract fun playlistDao(): PlaylistDao

    abstract fun equalizerPresetDao(): EqualizerPresetDao

    // A new DAO getter over the existing `songs` table — not a schema change, so this does NOT
    // require a version bump or migration (see SearchDao's KDoc for the full rationale).
    abstract fun searchDao(): SearchDao

    // Same rationale as searchDao() above — album-detail queries over the existing `songs`
    // table, no schema change (see AlbumDao's KDoc).
    abstract fun albumDao(): AlbumDao

    // Same rationale as albumDao() above — artist-detail queries over the existing `songs`
    // table, no schema change (see ArtistDao's KDoc).
    abstract fun artistDao(): ArtistDao

    // Folder queries over `songs.folder_path`. Unlike the DAOs above, this one comes WITH a schema change:
    // the v4 column, added by MIGRATION_3_4 (see FolderDao's KDoc).
    abstract fun folderDao(): FolderDao

    // The saved playback queue and state (queue restore). Comes with a schema change: the v5 tables, added by
    // MIGRATION_4_5 (see PlaybackQueueDao's KDoc).
    abstract fun playbackQueueDao(): PlaybackQueueDao

    // The custom tag lists, counters and song links. Comes with a schema change: the v6 tables and the two songs
    // columns, added by MIGRATION_5_6 (see CustomTagDao's KDoc), and songs.file_tags_generation, added by
    // MIGRATION_6_7.
    abstract fun customTagDao(): CustomTagDao

    // The tag sync state and the per-song file-update queue. Comes with a schema change: the v8 tables, added by
    // MIGRATION_7_8 (see TagSyncDao's KDoc).
    abstract fun tagSyncDao(): TagSyncDao

    companion object {
        const val DATABASE_NAME = "music_database"
    }
}
