package com.rolla.musicplayer.core.sync

/** The longest device name YPS accepts, in UTF-16 units. */
private const val MAX_DEVICE_NAME_LENGTH = 64

/** The name sent when the model gives none. */
private const val FALLBACK_DEVICE_NAME = "Android phone"

/**
 * The name this phone pairs under, from [model] (`Build.MODEL`): control characters (`Character.isISOControl`, YPS's
 * rule) removed, trimmed, cut to 64 UTF-16 units without splitting a surrogate pair and trimmed again; "Android phone"
 * when nothing is left. The result always passes YPS's device-name rule (1 to 64 characters, no control character).
 */
fun deviceName(model: String?): String {
    val cleaned = model.orEmpty().filterNot { Character.isISOControl(it) }.trim()
    val cut = if (cleaned.length <= MAX_DEVICE_NAME_LENGTH) {
        cleaned
    } else {
        val end = if (Character.isHighSurrogate(cleaned[MAX_DEVICE_NAME_LENGTH - 1])) {
            MAX_DEVICE_NAME_LENGTH - 1
        } else {
            MAX_DEVICE_NAME_LENGTH
        }
        cleaned.substring(0, end).trimEnd()
    }
    return cut.ifEmpty { FALLBACK_DEVICE_NAME }
}
