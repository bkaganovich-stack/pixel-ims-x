package dev.bluehouse.enablevolte

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class ScopedSnapshotTest {
    private val loads = AtomicInteger()
    private val snapshot = ScopedSnapshot { "config#${loads.incrementAndGet()}" }

    @Test
    fun outsideUseEveryReadLoads() {
        snapshot.get()
        snapshot.get()
        assertEquals(2, loads.get())
    }

    @Test
    fun insideUseReadsShareOneLoad() {
        val values = snapshot.use { List(35) { snapshot.get() } }
        assertEquals(1, loads.get())
        assertTrue(values.all { it == "config#1" })
    }

    @Test
    fun useWithoutReadsLoadsNothing() {
        snapshot.use { }
        assertEquals(0, loads.get())
    }

    @Test
    fun nestedUseJoinsTheOuterOne() {
        snapshot.use {
            snapshot.get()
            snapshot.use { snapshot.get() }
            snapshot.get()
        }
        assertEquals(1, loads.get())
    }

    @Test
    fun nextUseLoadsAgain() {
        snapshot.use { snapshot.get() }
        val second = snapshot.use { snapshot.get() }
        assertEquals("config#2", second)
        assertEquals("config#3", snapshot.get())
    }

    @Test
    fun failedBlockDoesNotLeaveTheSnapshotBehind() {
        try {
            snapshot.use {
                snapshot.get()
                throw IllegalStateException("phone process died")
            }
        } catch (_: IllegalStateException) {
        }
        snapshot.get()
        assertEquals(2, loads.get())
    }

    @Test
    fun failedLoadIsNotCached() {
        var fail = true
        val flaky =
            ScopedSnapshot {
                loads.incrementAndGet()
                if (fail) throw IllegalStateException("not yet")
                "ok"
            }
        val value =
            flaky.use {
                try {
                    flaky.get()
                } catch (_: IllegalStateException) {
                }
                fail = false
                flaky.get()
            }
        assertEquals("ok", value)
        assertEquals(2, loads.get())
    }

    @Test
    fun otherThreadsDoNotSeeTheSnapshot() {
        var otherThreadValue: String? = null
        snapshot.use {
            snapshot.get()
            val t = Thread { otherThreadValue = snapshot.get() }
            t.start()
            t.join()
        }
        assertEquals("config#2", otherThreadValue)
    }
}
