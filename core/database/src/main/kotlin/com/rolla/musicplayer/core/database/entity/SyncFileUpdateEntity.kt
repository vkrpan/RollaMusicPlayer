package com.rolla.musicplayer.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import com.rolla.musicplayer.core.model.CustomTagIds
import com.rolla.musicplayer.core.model.SongTagDiff

/**
 * One song's pending file update (v8, tag sync phase B): the custom tag IDs its file still has to lose and gain, per
 * kind, relative to the song's current links (see [SongTagDiff]). Each list is stored as ascending comma-separated
 * IDs, empty for none; build and read rows with [of] and [toDiff], which own that format.
 *
 * At most one row per song: a later sync batch composes onto it and replaces it. Deleting the song deletes its row
 * (the scanner writes songs with `@Upsert`, an update in place, so only a song leaving the library drops it).
 */
@Entity(
    tableName = "sync_file_updates",
    foreignKeys = [
        ForeignKey(
            entity = SongEntity::class,
            parentColumns = ["id"],
            childColumns = ["song_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class SyncFileUpdateEntity(
    @PrimaryKey
    @ColumnInfo(name = "song_id")
    val songId: String,

    @ColumnInfo(name = "removed_tag_ids")
    val removedTagIds: String,

    @ColumnInfo(name = "added_tag_ids")
    val addedTagIds: String,

    @ColumnInfo(name = "removed_sub_tag_ids")
    val removedSubTagIds: String,

    @ColumnInfo(name = "added_sub_tag_ids")
    val addedSubTagIds: String,

    @ColumnInfo(name = "created_at")
    val createdAt: Long,
) {
    /**
     * The diff this row stores.
     *
     * @throws NumberFormatException when a list is not one [of] wrote: the queue drives file writes, so a damaged row
     * is never read as fewer IDs.
     */
    fun toDiff(): SongTagDiff = SongTagDiff(
        songId = songId,
        removed = CustomTagIds(tagIds = decodeIds(removedTagIds), subTagIds = decodeIds(removedSubTagIds)),
        added = CustomTagIds(tagIds = decodeIds(addedTagIds), subTagIds = decodeIds(addedSubTagIds)),
    )

    companion object {
        /** The row for [diff], queued at [createdAt] (epoch milliseconds). */
        fun of(diff: SongTagDiff, createdAt: Long): SyncFileUpdateEntity = SyncFileUpdateEntity(
            songId = diff.songId,
            removedTagIds = encodeIds(diff.removed.tagIds),
            addedTagIds = encodeIds(diff.added.tagIds),
            removedSubTagIds = encodeIds(diff.removed.subTagIds),
            addedSubTagIds = encodeIds(diff.added.subTagIds),
            createdAt = createdAt,
        )

        private fun encodeIds(ids: Set<Long>): String = ids.sorted().joinToString(",")

        private fun decodeIds(text: String): Set<Long> =
            if (text.isEmpty()) emptySet() else text.split(',').map { it.toLong() }.toSet()
    }
}
