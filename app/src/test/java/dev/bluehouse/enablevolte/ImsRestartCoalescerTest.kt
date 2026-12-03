package dev.bluehouse.enablevolte

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class ImsRestartCoalescerTest {
    @Test
    fun quickCallsForOneKeyRunOnce() {
        val runs = Collections.synchronizedList(mutableListOf<String>())
        val done = CountDownLatch(1)
        val coalescer = ImsRestartCoalescer(delayMs = 200)

        coalescer.schedule(2) { runs.add("first") }
        coalescer.schedule(2) { runs.add("second") }
        coalescer.schedule(2) {
            runs.add("third")
            done.countDown()
        }

        done.await(2, TimeUnit.SECONDS)
        Thread.sleep(300)
        assertEquals(listOf("third"), runs)
    }

    @Test
    fun differentKeysRunIndependently() {
        val runs = Collections.synchronizedList(mutableListOf<Int>())
        val done = CountDownLatch(2)
        val coalescer = ImsRestartCoalescer(delayMs = 100)

        coalescer.schedule(2) {
            runs.add(2)
            done.countDown()
        }
        coalescer.schedule(3) {
            runs.add(3)
            done.countDown()
        }

        done.await(2, TimeUnit.SECONDS)
        assertEquals(setOf(2, 3), runs.toSet())
    }

    @Test
    fun aCallAfterTheActionRanSchedulesAgain() {
        val runs = Collections.synchronizedList(mutableListOf<String>())
        val first = CountDownLatch(1)
        val second = CountDownLatch(1)
        val coalescer = ImsRestartCoalescer(delayMs = 50)

        coalescer.schedule(2) {
            runs.add("a")
            first.countDown()
        }
        first.await(2, TimeUnit.SECONDS)
        coalescer.schedule(2) {
            runs.add("b")
            second.countDown()
        }
        second.await(2, TimeUnit.SECONDS)

        assertEquals(listOf("a", "b"), runs)
    }
}
