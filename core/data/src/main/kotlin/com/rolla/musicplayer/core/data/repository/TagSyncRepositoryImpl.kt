package com.rolla.musicplayer.core.data.repository

import android.util.Log
import com.rolla.musicplayer.core.data.di.CoreDataIoDispatcher
import com.rolla.musicplayer.core.database.dao.TagSyncDao
import com.rolla.musicplayer.core.database.entity.CustomTagEntity
import com.rolla.musicplayer.core.database.entity.SyncFileUpdateEntity
import com.rolla.musicplayer.core.database.entity.TagSyncStateEntity
import com.rolla.musicplayer.core.model.CustomTag
import com.rolla.musicplayer.core.model.CustomTagIds
import com.rolla.musicplayer.core.model.CustomTagKind
import com.rolla.musicplayer.core.model.CustomTagListFile
import com.rolla.musicplayer.core.model.FileOp
import com.rolla.musicplayer.core.model.MAX_CUSTOM_TAG_ID
import com.rolla.musicplayer.core.model.TagSyncState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import javax.inject.Inject

/**
 * [TagSyncRepository] over [TagSyncDao]. The merged lists are checked by [importedEntities], the import's own rules,
 * and the counters and the sent entries by [checkAnswer], before the DAO is touched; a refusal is logged once at
 * warning level, naming the rule and the list but never a tag. The sent lists are not checked against the rules: the
 * DAO's compare-and-swap compares them with the stored rows, so a name saved under older rules cannot block every sync.
 * The compare-and-swap, the file-update planning and every write happen inside [TagSyncDao.applySync]'s one
 * transaction. A [PendingFileUpdate]'s token is the [SyncFileUpdateEntity] it was read from, which
 * [TagSyncDao.completeFileUpdate] compares with the row in its own transaction (and [isFileUpdatePending] with the
 * row it reads).
 */
class TagSyncRepositoryImpl @Inject constructor(
    private val tagSyncDao: TagSyncDao,
    @CoreDataIoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : TagSyncRepository {

    override fun observeState(): Flow<TagSyncState?> =
        tagSyncDao.observeState().map { it?.toModel() }.distinctUntilChanged()

    override fun observePendingFileUpdateCount(): Flow<Int> = tagSyncDao.observePendingCount().distinctUntilChanged()

    override suspend fun state(): TagSyncState? = withContext(ioDispatcher) { tagSyncDao.state()?.toModel() }

    override suspend fun hasUnsyncedListChanges(): Boolean = withContext(ioDispatcher) {
        tagSyncDao.state()?.listsHash != listsHash(tagSyncDao.currentTags())
    }

    override suspend fun applySyncResult(
        sent: CustomTagListFile,
        merged: CustomTagListFile,
        counters: CustomTagIds,
        revision: Long,
        ops: List<FileOp>,
        now: Long,
    ): ApplySyncResult = withContext(ioDispatcher) {
        val checked = when (val check = checkAnswer(sent, merged, counters, ops)) {
            is AnswerCheck.Valid -> check
            is AnswerCheck.Refused -> {
                Log.w(LOG_TAG, "sync answer refused: ${check.rule} in ${check.kind.listName}")
                return@withContext ApplySyncResult.InvalidLists
            }
        }
        val newCount = newEntryCount(sent, merged)
        val queuedSongs = tagSyncDao.applySync(
            expectedTags = sentEntities(CustomTagKind.TAG, sent.tags),
            expectedSubTags = sentEntities(CustomTagKind.SUBTAG, sent.subTags),
            newTags = checked.tags,
            newSubTags = checked.subTags,
            counterTag = checked.counterTag,
            counterSubTag = checked.counterSubTag,
            state = TagSyncStateEntity(
                revision = revision,
                lastSyncedAt = now,
                lastNewCount = newCount,
                listsHash = listsHash(checked.tags + checked.subTags),
            ),
            ops = ops,
            now = now,
        )
        if (queuedSongs != null) ApplySyncResult.Applied(newCount, queuedSongs) else ApplySyncResult.ListsChanged
    }

    override suspend fun pendingFileUpdates(): List<PendingFileUpdate> = withContext(ioDispatcher) {
        tagSyncDao.pendingRows().map { row -> PendingFileUpdate(diff = row.toDiff(), token = row) }
    }

    override suspend fun isFileUpdatePending(update: PendingFileUpdate): Boolean = withContext(ioDispatcher) {
        val row = update.row()
        tagSyncDao.pendingRow(row.songId) == row
    }

    override suspend fun completeFileUpdate(update: PendingFileUpdate, fileIds: CustomTagIds?): Boolean =
        withContext(ioDispatcher) { tagSyncDao.completeFileUpdate(expected = update.row(), fileIds = fileIds) }

    private fun PendingFileUpdate.row(): SyncFileUpdateEntity =
        requireNotNull(token as? SyncFileUpdateEntity) { "not a token pendingFileUpdates made" }

    override suspend fun clearSyncState(): Unit = withContext(ioDispatcher) { tagSyncDao.clearState() }
}

/** [checkAnswer]'s verdict on a sync answer. */
private sealed interface AnswerCheck {
    /** The merged lists as rows and each kind's counter (0 for none), all within the rules. */
    class Valid(
        val tags: List<CustomTagEntity>,
        val subTags: List<CustomTagEntity>,
        val counterTag: Long,
        val counterSubTag: Long,
    ) : AnswerCheck

    /** [rule] is broken in [kind]'s list; [rule] names no tag, so it is safe to log. */
    class Refused(val rule: String, val kind: CustomTagKind) : AnswerCheck
}

/**
 * Checks [counters], then [merged] like an import, then that [merged] still holds every entry the phone [sent]. A
 * kind's counter set holds at most one ID (the master's counter; empty reads as 0, which the DAO ignores), in
 * 0..[MAX_CUSTOM_TAG_ID]: one past the ceiling would leave the list unable to issue an ID. The first broken rule is the
 * verdict.
 */
private fun checkAnswer(
    sent: CustomTagListFile,
    merged: CustomTagListFile,
    counters: CustomTagIds,
    ops: List<FileOp>,
): AnswerCheck {
    val counterRefusal = counterProblem(counters.tagIds)?.let { AnswerCheck.Refused(it, CustomTagKind.TAG) }
        ?: counterProblem(counters.subTagIds)?.let { AnswerCheck.Refused(it, CustomTagKind.SUBTAG) }
    val valid = counterRefusal ?: try {
        AnswerCheck.Valid(
            tags = importedEntities(CustomTagKind.TAG, merged.tags),
            subTags = importedEntities(CustomTagKind.SUBTAG, merged.subTags),
            counterTag = counters.tagIds.singleOrNull() ?: 0L,
            counterSubTag = counters.subTagIds.singleOrNull() ?: 0L,
        )
    } catch (e: ImportRuleException) {
        AnswerCheck.Refused(e.rule.description, e.kind)
    }
    return if (valid is AnswerCheck.Valid) {
        missingSentEntry(CustomTagKind.TAG, sent.tags, merged.tags, ops)
            ?: missingSentEntry(CustomTagKind.SUBTAG, sent.subTags, merged.subTags, ops)
            ?: valid
    } else {
        valid
    }
}

/**
 * The phone's own check of the anti-goal "a tag on the phone never disappears because a sync replaced the list": a
 * refusal when [merged] (of [kind]) lacks an ID that [sent] holds, unless an op of [kind] has that ID as its `from` (a
 * strip of a tag deleted elsewhere, or a remap of one joined into another; YPS's Y8 and Y13). Without it, a YPS fault
 * would delete phone entries silently and leave their links as unknown IDs.
 */
private fun missingSentEntry(
    kind: CustomTagKind,
    sent: List<CustomTag>,
    merged: List<CustomTag>,
    ops: List<FileOp>,
): AnswerCheck.Refused? {
    val kept = merged.mapTo(mutableSetOf()) { it.id }
    val removedByOps = ops.filter { it.kind == kind }.mapTo(mutableSetOf()) { it.from }
    val missing = sent.any { it.id !in kept && it.id !in removedByOps }
    return if (missing) AnswerCheck.Refused("sent entry missing", kind) else null
}

/** The counter rule [ids] break, or null. */
private fun counterProblem(ids: Set<Long>): String? = when {
    ids.size > 1 -> "more than one counter"
    ids.any { it !in COUNTER_RANGE } -> "counter out of range"
    else -> null
}

/**
 * [entries] as [kind] rows for the compare-and-swap, as sent: not checked against the rules (the DAO compares kind, ID
 * and name with the stored rows; the key is derived only to fill the row).
 */
private fun sentEntities(kind: CustomTagKind, entries: List<CustomTag>): List<CustomTagEntity> =
    entries.map { CustomTagEntity(kind = kind, id = it.id, name = it.name, nameKey = nameKeyOf(it.name)) }

/** The list's name in the wire format and in log lines. */
private val CustomTagKind.listName: String
    get() = when (this) {
        CustomTagKind.TAG -> "tags"
        CustomTagKind.SUBTAG -> "subTags"
    }

/** The entries of [merged], both kinds, whose ID [sent]'s list of the same kind does not hold. */
private fun newEntryCount(sent: CustomTagListFile, merged: CustomTagListFile): Int =
    merged.tags.countIdsNotIn(sent.tags) + merged.subTags.countIdsNotIn(sent.subTags)

private fun List<CustomTag>.countIdsNotIn(other: List<CustomTag>): Int {
    val otherIds = other.mapTo(mutableSetOf()) { it.id }
    return count { it.id !in otherIds }
}

/**
 * SHA-256, lowercase hex, of [rows] sorted by kind name, then ID, each written `"KIND\tid\tname\n"` (UTF-8). Applied
 * sync hashes the rows it writes, so the hash equals that of [TagSyncDao.currentTags] until the lists change.
 */
private fun listsHash(rows: List<CustomTagEntity>): String {
    val text = rows.sortedWith(compareBy({ it.kind.name }, { it.id }))
        .joinToString("") { "${it.kind.name}\t${it.id}\t${it.name}\n" }
    return MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
}

private fun TagSyncStateEntity.toModel() =
    TagSyncState(revision = revision, lastSyncedAt = lastSyncedAt, lastNewCount = lastNewCount)

/** A counter is the last ID issued: 0 before the first, at most the ceiling. */
private val COUNTER_RANGE = 0L..MAX_CUSTOM_TAG_ID

private const val LOG_TAG = "TagSyncRepository"
