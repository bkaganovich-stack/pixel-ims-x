package dev.bluehouse.enablevolte

/**
 * Lets a run of reads share one loaded value instead of loading it for every read.
 *
 * Every carrier config getter used to fetch the whole config (hundreds of keys) over Shizuku
 * to return one key: the SIM page read ~35 keys, the dump and Expert mode ~700. Inside [use],
 * the first [get] loads the value and the rest of the block on the same thread reuses it.
 * Outside [use], every [get] loads afresh, as before.
 *
 * The value is kept per thread, so a write verified on the [BrokerQueue] thread never reads a
 * snapshot taken by the UI before the write. Only wrap reads: a block that writes and then
 * reads back would see the old value.
 */
class ScopedSnapshot<T : Any>(
    private val load: () -> T,
) {
    private class Holder<T : Any> {
        var value: T? = null
    }

    private val current = ThreadLocal<Holder<T>?>()

    fun get(): T {
        val holder = current.get() ?: return load()
        return holder.value ?: load().also { holder.value = it }
    }

    /** Runs [block] with one shared value; a nested call joins the outer one. */
    fun <R> use(block: () -> R): R {
        if (current.get() != null) return block()
        current.set(Holder())
        try {
            return block()
        } finally {
            current.remove()
        }
    }
}
