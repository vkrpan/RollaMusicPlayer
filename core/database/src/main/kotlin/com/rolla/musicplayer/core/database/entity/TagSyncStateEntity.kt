package com.rolla.musicplayer.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * The single tag sync state row (v8, tag sync phase B): the master's [revision] this phone last merged, when that
 * sync was applied ([lastSyncedAt], epoch milliseconds) and how many tags it brought in ([lastNewCount]). No row means
 * never synced. Written only by `TagSyncDao.applySync`, in the transaction that applies the sync answer.
 *
 * [listsHash] (v9, tag sync phase D) is the hash of the custom tag lists that sync left (`TagSyncRepositoryImpl`), so
 * the app can tell whether the lists changed since; null when a v8 row migrated, which reads as changed.
 */
@Entity(tableName = "tag_sync_state")
data class TagSyncStateEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: Int = SINGLE_ROW_ID,

    @ColumnInfo(name = "revision")
    val revision: Long,

    @ColumnInfo(name = "last_synced_at")
    val lastSyncedAt: Long?,

    @ColumnInfo(name = "last_new_count", defaultValue = "0")
    val lastNewCount: Int,

    @ColumnInfo(name = "lists_hash")
    val listsHash: String? = null,
) {
    companion object {
        const val SINGLE_ROW_ID = 1
    }
}
