package com.rolla.musicplayer.core.sync

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.longOrNull

// Strict JSON field readers shared by the sync API's wire format (`SyncWire`) and UDP discovery (`YpsDiscovery`):
// a field of the wrong JSON type reads as null, never coerced.

/** [text] as a JSON object, or null when it is not JSON or not an object. */
internal fun parseJsonObject(text: String): JsonObject? = try {
    Json.parseToJsonElement(text) as? JsonObject
} catch (_: SerializationException) {
    null
}

/** A JSON number that is a whole `Long`; a string, boolean, null or fraction is null. */
internal fun JsonObject.long(key: String): Long? = (get(key) as? JsonPrimitive)?.takeUnless { it.isString }?.longOrNull

/** A JSON `true` or `false`; a string `"true"` is null. */
internal fun JsonObject.boolean(key: String): Boolean? =
    (get(key) as? JsonPrimitive)?.takeUnless { it.isString }?.booleanOrNull

/** A JSON string; a number, boolean or null is null. */
internal fun JsonObject.string(key: String): String? = (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content
