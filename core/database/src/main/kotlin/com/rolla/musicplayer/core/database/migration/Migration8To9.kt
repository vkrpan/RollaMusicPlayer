package com.rolla.musicplayer.core.database.migration

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v8 -> v9: tag sync phase D. Adds `tag_sync_state.lists_hash`, the hash of the custom tag lists the last applied sync
 * left. Additive: every v8 row is kept; a migrated state row has no hash, so its lists read as changed until the next
 * sync.
 */
val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(database: SupportSQLiteDatabase) {
        database.execSQL("ALTER TABLE tag_sync_state ADD COLUMN lists_hash TEXT")
    }
}
