package com.rolla.musicplayer.core.sync.api

import com.rolla.musicplayer.core.model.CustomTag
import com.rolla.musicplayer.core.model.CustomTagKind
import com.rolla.musicplayer.core.model.CustomTagListFile
import com.rolla.musicplayer.core.model.MAX_CUSTOM_TAG_ID
import com.rolla.musicplayer.core.sync.boolean
import com.rolla.musicplayer.core.sync.long
import com.rolla.musicplayer.core.sync.net.Fingerprint
import com.rolla.musicplayer.core.sync.parseJsonObject
import com.rolla.musicplayer.core.sync.string
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Where YoutubePlaylistService's tag sync API listens: [host] (an address literal or a name), [port], and the
 * [fingerprint] of the certificate the phone paired with, already normalised (64 lowercase hex, see
 * [Fingerprint.normalize]). An endpoint that breaks one of these throws [IllegalArgumentException] when built, so the
 * client never meets one; the message never carries the value.
 */
data class SyncEndpoint(val host: String, val port: Int, val fingerprint: String) {
    init {
        require(host.isNotBlank()) { "The host must not be blank" }
        require(port in 1..MAX_PORT) { "The port must be from 1 to 65535" }
        require(Fingerprint.normalize(fingerprint) == fingerprint) {
            "The fingerprint must be 64 lowercase hex characters"
        }
    }

    /** Never the PC's address or its fingerprint: an endpoint may end up in a log line or a test failure. */
    override fun toString(): String = "SyncEndpoint(host=***, port=$port, fingerprint=***)"

    private companion object {
        const val MAX_PORT = 65_535
    }
}

/** `GET /tags/revision`: the master's [revision], and whether YPS still has file ops to apply to its own MP3s. */
data class RevisionResponse(val revision: Long, val localFileOpsPending: Boolean)

/** `POST /tags/sync` body: this phone's [clientId], the [baseRevision] it last merged, and its whole [lists]. */
data class SyncRequest(val clientId: String, val baseRevision: Long, val lists: CustomTagListFile)

/** The master's ID counters: the last ID issued per kind (0 before the first). */
data class SyncCounters(val tag: Long, val subTag: Long)

/** What a file op does to the files carrying [FileOp.from]. */
enum class FileOpKind { REMAP, STRIP }

/** One file op: [REMAP][FileOpKind.REMAP] [from] to [to], or [STRIP][FileOpKind.STRIP] [from] ([to] is null). */
data class FileOp(val kind: CustomTagKind, val op: FileOpKind, val from: Long, val to: Long?)

/** `POST /tags/sync` answer: the merged [lists] at [revision], the [counters], and the [fileOps] for this phone. */
data class SyncResponse(
    val revision: Long,
    val lists: CustomTagListFile,
    val counters: SyncCounters,
    val fileOps: List<FileOp>,
)

/** `POST /pairing/complete` answer. The [token] is shown once; it is stored in the pairing file and nowhere else. */
data class PairingResponse(val clientId: String, val token: String) {
    override fun toString(): String = "PairingResponse(clientId=$clientId, token=***)"
}

/**
 * The JSON of YoutubePlaylistService's `/api/v1` (its `04 API/Endpoints/Tag Sync API.md` is authoritative): camelCase,
 * numbers as JSON numbers. Decoding is strict: a body that is not the expected object, or whose required field is
 * missing or of another type, or whose ID, counter or file op is out of range, decodes to null. Unknown keys are
 * ignored. List names are not validated here (phase B's import checks the lists whole).
 */
internal object SyncWire {

    /** YPS's pairing code: exactly six ASCII digits. */
    private val pairingCode = Regex("[0-9]{6}")

    /** The longest device name YPS accepts, in UTF-16 units (YPS counts .NET `string.Length`). */
    private const val MAX_DEVICE_NAME_LENGTH = 64

    /** Visible ASCII only (base64url in practice): a token that can be an `Authorization` header value as it is. */
    private val headerSafeToken = Regex("[!-~]+") // U+0021 to U+007E

    fun encodeSyncRequest(request: SyncRequest): String = buildJsonObject {
        put(KEY_CLIENT_ID, request.clientId)
        put(KEY_BASE_REVISION, request.baseRevision)
        put(KEY_TAGS, request.lists.tags.toJsonArray())
        put(KEY_SUB_TAGS, request.lists.subTags.toJsonArray())
    }.toString()

    fun encodePairingRequest(code: String, deviceName: String): String = buildJsonObject {
        put(KEY_CODE, code)
        put(KEY_DEVICE_NAME, deviceName)
        put(KEY_KIND, KIND_ROLLA)
    }.toString()

    fun decodeRevision(text: String): RevisionResponse? {
        val json = parseJsonObject(text) ?: return null
        val revision = json.revision()
        val pending = json.boolean(KEY_PENDING)
        return if (revision == null || pending == null) null else RevisionResponse(revision, pending)
    }

    fun decodeSyncResponse(text: String): SyncResponse? {
        val json = parseJsonObject(text) ?: return null
        val revision = json.revision()
        val lists = json.lists()
        val counters = (json[KEY_COUNTERS] as? JsonObject)?.toCounters()
        val fileOps = (json[KEY_FILE_OPS] as? JsonArray)?.allOrNull { it.toFileOp() }
        return when {
            revision == null || lists == null -> null
            counters == null || fileOps == null -> null
            else -> SyncResponse(revision, lists, counters, fileOps)
        }
    }

    fun decodePairing(text: String): PairingResponse? {
        val json = parseJsonObject(text) ?: return null
        val clientId = json.string(KEY_CLIENT_ID)?.takeIf { it.isNotEmpty() }
        val token = json.string(KEY_TOKEN)?.takeIf { isHeaderSafeToken(it) }
        return if (clientId == null || token == null) null else PairingResponse(clientId, token)
    }

    /** The `error` string of an error body `{"error": "..."}`, or null when [text] is not one. */
    fun errorMessage(text: String): String? = parseJsonObject(text)?.string(KEY_ERROR)

    fun isHeaderSafeToken(token: String): Boolean = headerSafeToken.matches(token)

    fun isValidPairingCode(code: String): Boolean = pairingCode.matches(code)

    /**
     * YPS's rule for the device name, checked as sent (YPS trims it before storing): 1 to 64 characters, none of them a
     * control character (`Character.isISOControl`, the same set as .NET `char.IsControl`).
     */
    fun isValidDeviceName(deviceName: String): Boolean =
        deviceName.length in 1..MAX_DEVICE_NAME_LENGTH && deviceName.none { Character.isISOControl(it) }
}

private const val KEY_CLIENT_ID = "clientId"
private const val KEY_BASE_REVISION = "baseRevision"
private const val KEY_REVISION = "revision"
private const val KEY_PENDING = "localFileOpsPending"
private const val KEY_TAGS = "tags"
private const val KEY_SUB_TAGS = "subTags"
private const val KEY_ID = "id"
private const val KEY_NAME = "name"
private const val KEY_COUNTERS = "counters"
private const val KEY_COUNTER_TAG = "tag"
private const val KEY_COUNTER_SUB_TAG = "subTag"
private const val KEY_FILE_OPS = "fileOps"
private const val KEY_KIND = "kind"
private const val KEY_OP = "op"
private const val KEY_FROM = "from"
private const val KEY_TO = "to"
private const val KEY_CODE = "code"
private const val KEY_DEVICE_NAME = "deviceName"
private const val KEY_TOKEN = "token"
private const val KEY_ERROR = "error"
private const val KIND_ROLLA = "rolla"

/** IDs and file op IDs: 1 to [MAX_CUSTOM_TAG_ID]. */
private val idRange = 1..MAX_CUSTOM_TAG_ID

/** Counters are the last issued ID: 0 before the first (a registry seeded from an empty list). */
private val counterRange = 0..MAX_CUSTOM_TAG_ID

private val fileOpKinds = mapOf("tag" to CustomTagKind.TAG, "subTag" to CustomTagKind.SUBTAG)
private val fileOpOps = mapOf("remap" to FileOpKind.REMAP, "strip" to FileOpKind.STRIP)

private fun List<CustomTag>.toJsonArray(): JsonArray = buildJsonArray {
    sortedBy { it.id }.forEach { tag ->
        add(
            buildJsonObject {
                put(KEY_ID, tag.id)
                put(KEY_NAME, tag.name)
            },
        )
    }
}

private fun JsonObject.revision(): Long? = long(KEY_REVISION)?.takeIf { it >= 0 }

private fun JsonObject.lists(): CustomTagListFile? {
    val tags = listAt(KEY_TAGS, CustomTagKind.TAG)
    val subTags = listAt(KEY_SUB_TAGS, CustomTagKind.SUBTAG)
    return if (tags == null || subTags == null) null else CustomTagListFile(tags = tags, subTags = subTags)
}

/** The `{id, name}` entries at [key] as [kind]; names are kept as sent (not trimmed, not validated). */
private fun JsonObject.listAt(key: String, kind: CustomTagKind): List<CustomTag>? =
    (get(key) as? JsonArray)?.allOrNull { element ->
        val entry = element as? JsonObject
        val id = entry?.long(KEY_ID)?.takeIf { it in idRange }
        val name = entry?.string(KEY_NAME)
        if (id == null || name == null) null else CustomTag(kind = kind, id = id, name = name)
    }

private fun JsonObject.toCounters(): SyncCounters? {
    val tag = long(KEY_COUNTER_TAG)?.takeIf { it in counterRange }
    val subTag = long(KEY_COUNTER_SUB_TAG)?.takeIf { it in counterRange }
    return if (tag == null || subTag == null) null else SyncCounters(tag, subTag)
}

/** A file op; a remap needs a `to`, a strip must not have one. */
private fun JsonElement.toFileOp(): FileOp? {
    val json = this as? JsonObject
    val kind = json?.string(KEY_KIND)?.let { fileOpKinds[it] }
    val op = json?.string(KEY_OP)?.let { fileOpOps[it] }
    val from = json?.long(KEY_FROM)?.takeIf { it in idRange }
    val to = json?.long(KEY_TO)?.takeIf { it in idRange }
    val toIsRight = when (op) {
        FileOpKind.REMAP -> to != null
        FileOpKind.STRIP -> json?.containsKey(KEY_TO) == false
        null -> false
    }
    return when {
        kind == null || from == null -> null
        op == null || !toIsRight -> null
        else -> FileOp(kind, op, from, to)
    }
}

/** Every element mapped by [transform], or null when any of them maps to null. */
private fun <T : Any> JsonArray.allOrNull(transform: (JsonElement) -> T?): List<T>? {
    val mapped = mapNotNull(transform)
    return if (mapped.size == size) mapped else null
}
