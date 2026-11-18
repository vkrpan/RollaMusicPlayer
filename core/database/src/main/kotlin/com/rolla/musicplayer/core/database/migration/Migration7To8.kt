package com.rolla.musicplayer.core.database.migration

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v7 -> v8: tag sync phase B. Adds the single tag sync state row's table (`tag_sync_state`) and the per-song
 * file-update queue (`sync_file_updates`, deleted with its song), both empty.
 *
 * Additive: songs, playlists, the saved queue and the custom tag lists, counters and links are untouched; the phone
 * reads as never synced until its first sync.
 */
val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(database: SupportSQLiteDatabase) {
        MIGRATION_7_8_STATEMENTS.forEach(database::execSQL)
    }
}

// Mirrors the v8 schema Room exports (schemas/.../8.json); Room validates the result against it.
private val MIGRATION_7_8_STATEMENTS = listOf(
    """
    CREATE TABLE IF NOT EXISTS tag_sync_state (
        id INTEGER NOT NULL,
        revision INTEGER NOT NULL,
        last_synced_at INTEGER,
        last_new_count INTEGER NOT NULL DEFAULT 0,
        PRIMARY KEY(id)
    )
    """.trimIndent(),
    """
    CREATE TABLE IF NOT EXISTS sync_file_updates (
        song_id TEXT NOT NULL,
        removed_tag_ids TEXT NOT NULL,
        added_tag_ids TEXT NOT NULL,
        removed_sub_tag_ids TEXT NOT NULL,
        added_sub_tag_ids TEXT NOT NULL,
        created_at INTEGER NOT NULL,
        PRIMARY KEY(song_id),
        FOREIGN KEY(song_id) REFERENCES songs(id) ON UPDATE NO ACTION ON DELETE CASCADE
    )
    """.trimIndent(),
)
