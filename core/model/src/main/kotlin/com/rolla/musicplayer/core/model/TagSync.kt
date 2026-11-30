package com.rolla.musicplayer.core.model

/** What a file op does to the files carrying [FileOp.from]. */
enum class FileOpKind { REMAP, STRIP }

/**
 * One file op from a tag sync answer, for the custom tag list [kind]: [REMAP][FileOpKind.REMAP] [from] to [to], or
 * [STRIP][FileOpKind.STRIP] [from] ([to] is null).
 */
data class FileOp(val kind: CustomTagKind, val op: FileOpKind, val from: Long, val to: Long?)

/**
 * The custom tag change one song's file still has to get (tag sync, the per-song file-update queue): [removed] and
 * [added] are relative to the song's current Room links (which mirror its file), and never share an ID within a kind.
 * Applying it to a file writes [applyTo]: `(inFile − removed) ∪ (added ∩ known)`.
 */
data class SongTagDiff(val songId: String, val removed: CustomTagIds, val added: CustomTagIds)

/**
 * The custom tag IDs to write into a file that now carries [inFile], per kind: `(inFile − removed) ∪ (added ∩ known)`,
 * where [known] holds the IDs in the current custom tag lists. Pure.
 *
 * `∩ known` exists because the diff was queued earlier: a tag deleted on the phone after its update was queued must
 * stay deleted, so an added ID missing from the current list is never written. IDs the diff does not name are kept as
 * they are, even ones missing from the list. Each kind is computed on its own.
 *
 * Idempotent: applying the result again gives the same IDs, so a write retried after a crash or a found-correct file
 * changes nothing.
 */
fun SongTagDiff.applyTo(inFile: CustomTagIds, known: CustomTagIds): CustomTagIds = CustomTagIds(
    tagIds = (inFile.tagIds - removed.tagIds) + (added.tagIds intersect known.tagIds),
    subTagIds = (inFile.subTagIds - removed.subTagIds) + (added.subTagIds intersect known.subTagIds),
)

/**
 * Where this phone's tag sync stands: the master's [revision] it last merged, when that sync was applied
 * ([lastSyncedAt], epoch milliseconds; null before the first), and how many tags that sync brought in ([lastNewCount]).
 */
data class TagSyncState(val revision: Long, val lastSyncedAt: Long?, val lastNewCount: Int)

/**
 * Turns a sync answer's file ops into per-song file updates. Pure; it reads and writes nothing.
 *
 * For each song: `before` = its Room links with its pending diff applied; `after` = the ops applied to `before` in
 * order (a remap replaces `from` with `to` when `from` is present, a strip removes `from`; an op touches only its own
 * kind). The row is always relative to the song's current links, which mirror its file: `removed = links − after`,
 * `added = after − links`, the pending diff composed with this batch's `before → after`. A pending removal of an ID the
 * links no longer hold is dropped (the file does not carry it, so removing it would write the file for nothing).
 *
 * Not idempotent: the same batch planned twice composes twice (a remap chain moves on). The caller stores the result in
 * the same transaction as the revision that answered it, so a batch is planned once.
 */
object TagFileUpdatePlanner {

    /**
     * Per-song diffs after [ops] (in order), composed onto [pending]; songs whose result equals their links are
     * dropped.
     *
     * Selection, the caller's duty: [links] (song ID to its Room links) must hold every song whose links **or** pending
     * `added` set hold any op's `from` (per kind), with [CustomTagIds.EMPTY] for a song that has no links; [pending]
     * holds those songs' pending rows, if any. Only the songs in [links] are planned.
     *
     * A song present in [pending] and absent from the result is a diff that cancelled out: the caller deletes its row.
     * Only keys of [links] can be cleared this way.
     *
     * @throws IllegalArgumentException when [pending] has a song that is not in [links].
     * @throws IllegalStateException for a remap with no `to` that meets its `from` (the wire decoder never yields one).
     */
    fun plan(
        ops: List<FileOp>,
        links: Map<String, CustomTagIds>,
        pending: Map<String, SongTagDiff>,
    ): Map<String, SongTagDiff> {
        require(pending.keys.all { it in links }) {
            "Every song with a pending row must be in links (CustomTagIds.EMPTY when it has none)"
        }
        return buildMap {
            links.forEach { (songId, linked) ->
                val row = pending[songId]
                val before = row?.let { (linked - it.removed) + it.added } ?: linked
                val after = ops.fold(before) { ids, op -> ids.apply(op) }
                if (after != linked) put(songId, SongTagDiff(songId, removed = linked - after, added = after - linked))
            }
        }
    }

    private fun CustomTagIds.apply(op: FileOp): CustomTagIds = when (op.kind) {
        CustomTagKind.TAG -> copy(tagIds = tagIds.apply(op))
        CustomTagKind.SUBTAG -> copy(subTagIds = subTagIds.apply(op))
    }

    private fun Set<Long>.apply(op: FileOp): Set<Long> = when {
        op.from !in this -> this
        op.op == FileOpKind.STRIP -> this - op.from
        else -> this - op.from + checkNotNull(op.to) { "A remap has a target" }
    }

    private operator fun CustomTagIds.minus(other: CustomTagIds) =
        CustomTagIds(tagIds = tagIds - other.tagIds, subTagIds = subTagIds - other.subTagIds)

    private operator fun CustomTagIds.plus(other: CustomTagIds) =
        CustomTagIds(tagIds = tagIds + other.tagIds, subTagIds = subTagIds + other.subTagIds)
}
