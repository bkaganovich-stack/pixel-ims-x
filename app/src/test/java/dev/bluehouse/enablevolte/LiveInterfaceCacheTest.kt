package dev.bluehouse.enablevolte

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

class LiveInterfaceCacheTest {
    /** Stand-in for a Binder proxy: dies when the phone process restarts. */
    class FakeBinder(
        val generation: Int,
    ) {
        var alive = true
    }

    private var loads = 0
    private val cache = LiveInterfaceCache<FakeBinder> { it.alive }

    private fun load(): FakeBinder = FakeBinder(++loads)

    @Test
    fun `live entry is reused`() {
        val first = cache.getOrLoad("ISub", ::load)
        val second = cache.getOrLoad("ISub", ::load)

        assertSame(first, second)
        assertEquals(1, loads)
    }

    @Test
    fun `dead entry is replaced on next access`() {
        val first = cache.getOrLoad("ISub", ::load)
        first.alive = false

        val second = cache.getOrLoad("ISub", ::load)

        assertNotSame(first, second)
        assertEquals(2, second.generation)
        assertSame(second, cache.getOrLoad("ISub", ::load))
        assertEquals(2, loads)
    }

    @Test
    fun `keys are independent`() {
        val sub = cache.getOrLoad("ISub", ::load)
        val telephony = cache.getOrLoad("ITelephony", ::load)
        sub.alive = false

        assertSame(telephony, cache.getOrLoad("ITelephony", ::load))
        assertNotSame(sub, cache.getOrLoad("ISub", ::load))
    }

    @Test
    fun `clear drops everything, as on a death notification`() {
        val sub = cache.getOrLoad("ISub", ::load)
        cache.getOrLoad("ITelephony", ::load)

        cache.clear()

        assertEquals(0, cache.size)
        assertNotSame(sub, cache.getOrLoad("ISub", ::load))
    }

    @Test
    fun `invalidate drops one entry`() {
        val sub = cache.getOrLoad("ISub", ::load)
        val telephony = cache.getOrLoad("ITelephony", ::load)

        cache.invalidate("ISub")

        assertNotSame(sub, cache.getOrLoad("ISub", ::load))
        assertSame(telephony, cache.getOrLoad("ITelephony", ::load))
    }

    @Test
    fun `liveness check that throws counts as dead`() {
        val throwing = LiveInterfaceCache<FakeBinder> { if (it.generation == 1) throw IllegalStateException() else true }
        val first = throwing.getOrLoad("ISub", ::load)

        val second = throwing.getOrLoad("ISub", ::load)

        assertNotSame(first, second)
    }

    @Test
    fun `failed load caches nothing`() {
        try {
            cache.getOrLoad("ISub") { throw IllegalStateException("phone process starting") }
        } catch (_: IllegalStateException) {
        }

        assertEquals(0, cache.size)
        assertEquals(1, cache.getOrLoad("ISub", ::load).generation)
    }
}
