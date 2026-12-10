package dev.bluehouse.enablevolte

import android.os.BaseBundle

/**
 * One carrier config key around a write: its value before, the value we wrote, and the
 * value the platform reported afterwards.
 */
data class KeyChange(
    val key: String,
    val before: Any?,
    val wanted: Any?,
    val actual: Any?,
)

/**
 * Whether two carrier config values are the same. Int and long arrays compare as sets
 * (order carries no meaning in the keys we write, and the platform may reorder them),
 * other arrays by content.
 */
fun configValuesEqual(
    a: Any?,
    b: Any?,
): Boolean =
    when {
        a is IntArray && b is IntArray -> a.sortedArray().contentEquals(b.sortedArray())
        a is LongArray && b is LongArray -> a.sortedArray().contentEquals(b.sortedArray())
        a is BooleanArray && b is BooleanArray -> a.contentEquals(b)
        a is Array<*> && b is Array<*> -> a.contentEquals(b)
        else -> a == b
    }

/** Keys of [wanted] whose value read back after the write ([actual]) is not what we wrote. */
fun diffConfig(
    before: Map<String, Any?>,
    wanted: Map<String, Any?>,
    actual: Map<String, Any?>,
): List<KeyChange> =
    wanted
        .filter { (key, value) -> !configValuesEqual(value, actual[key]) }
        .map { (key, value) -> KeyChange(key, before[key], value, actual[key]) }

/** Keys of [wanted] whose value differed before the write: what the write changed. */
fun changedKeys(
    before: Map<String, Any?>,
    wanted: Map<String, Any?>,
): List<KeyChange> =
    wanted
        .filter { (key, value) -> !configValuesEqual(before[key], value) }
        .map { (key, value) -> KeyChange(key, before[key], value, value) }

/** At most this many keys per log line; the rest are counted. */
const val MAX_KEYS_PER_LINE = 5

/** Longer values (the IMS User-Agent) are cut to keep log lines readable. */
private const val MAX_VALUE_CHARS = 40

/** A config value as it appears in the log. */
fun formatConfigValue(value: Any?): String {
    val text =
        when (value) {
            null -> "unset"
            is IntArray -> value.joinToString(", ", "[", "]")
            is LongArray -> value.joinToString(", ", "[", "]")
            is BooleanArray -> value.joinToString(", ", "[", "]")
            is Array<*> -> value.joinToString(", ", "[", "]")
            else -> value.toString()
        }
    return if (text.length > MAX_VALUE_CHARS) text.take(MAX_VALUE_CHARS - 1) + "…" else text
}

private fun <T> List<T>.joinLimited(describe: (T) -> String): String {
    val shown = take(MAX_KEYS_PER_LINE).joinToString(", ", transform = describe)
    return if (size > MAX_KEYS_PER_LINE) "$shown, +${size - MAX_KEYS_PER_LINE} more" else shown
}

/**
 * Log lines for one applied slot: what changed (if anything), then whether every key
 * read back as written.
 */
fun applyResultLines(
    slot: Int,
    changed: List<KeyChange>,
    mismatched: List<KeyChange>,
): List<String> {
    val lines = mutableListOf<String>()
    if (changed.isNotEmpty()) {
        lines += "slot $slot: changed: " +
            changed.joinLimited { "${it.key} ${formatConfigValue(it.before)}→${formatConfigValue(it.wanted)}" }
    }
    lines +=
        if (mismatched.isEmpty()) {
            "slot $slot: applied and verified"
        } else {
            "slot $slot: applied, ${mismatched.size} key(s) did not take: " +
                mismatched.joinLimited { "${it.key} (wanted ${formatConfigValue(it.wanted)}, got ${formatConfigValue(it.actual)})" }
        }
    return lines
}

/** The keys and values of a Bundle or PersistableBundle, for the pure functions above. */
@Suppress("DEPRECATION")
fun BaseBundle.toValueMap(): Map<String, Any?> = keySet().associateWith { get(it) }

/** Like [toValueMap], with nested bundles turned into maps too, for [findEmergencyKey]. */
@Suppress("DEPRECATION")
fun BaseBundle.toNestedMap(): Map<String, Any?> =
    keySet().associateWith { key ->
        when (val value = get(key)) {
            is BaseBundle -> value.toNestedMap()
            else -> value
        }
    }
