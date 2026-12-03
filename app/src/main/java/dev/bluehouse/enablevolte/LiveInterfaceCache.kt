package dev.bluehouse.enablevolte

/**
 * Caches values by key, but never hands out one that [isAlive] says is dead.
 *
 * Used for the telephony Binder interfaces in [InterfaceCache]. They belong to the phone
 * process, which restarts on "Reset mobile network settings", a modem crash and the like.
 * A cached proxy to the old process then fails every call (or, through Shizuku, quietly
 * returns nothing), so it must be looked up again instead of kept for the life of our process.
 *
 * Pure Kotlin so the invalidation rules can be unit tested on the JVM.
 */
class LiveInterfaceCache<V : Any>(
    private val isAlive: (V) -> Boolean,
) {
    private val entries = HashMap<String, V>()

    /** Returns the cached value for [key] if it is still alive, else loads and caches a new one. */
    @Synchronized
    fun getOrLoad(
        key: String,
        load: () -> V,
    ): V {
        entries[key]?.let { cached ->
            if (checkAlive(cached)) return cached
            entries.remove(key)
        }
        return load().also { entries[key] = it }
    }

    /** Drops one entry, e.g. after a call on it threw DeadObjectException. */
    @Synchronized
    fun invalidate(key: String) {
        entries.remove(key)
    }

    /** Drops every entry, e.g. when the Shizuku service died. */
    @Synchronized
    fun clear() {
        entries.clear()
    }

    @get:Synchronized
    val size: Int get() = entries.size

    private fun checkAlive(value: V): Boolean =
        try {
            isAlive(value)
        } catch (e: Exception) {
            false
        }
}
