package dev.bluehouse.enablevolte

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class OnceGateTest {
    @Test
    fun threeCallsGrantOnce() {
        var grants = 0
        val gate = OnceGate(grant = { grants++ }, onError = { throw AssertionError("no error expected") })
        repeat(3) { gate.run() }
        assertEquals(1, grants)
    }

    @Test
    fun exceptionIsReportedNotThrown() {
        val boom = IllegalStateException("boom")
        val errors = mutableListOf<Throwable>()
        val gate = OnceGate(grant = { throw boom }, onError = { errors += it })
        gate.run()
        assertEquals(1, errors.size)
        assertSame(boom, errors[0])
    }

    @Test
    fun failedGrantIsNotRetried() {
        var grants = 0
        val gate =
            OnceGate(grant = {
                grants++
                throw IllegalStateException()
            }, onError = {})
        repeat(3) { gate.run() }
        assertEquals(1, grants)
    }

    @Test
    fun concurrentCallsGrantOnce() {
        val grants = AtomicInteger()
        val gate = OnceGate(grant = { grants.incrementAndGet() }, onError = {})
        val pool = Executors.newFixedThreadPool(8)
        val start = CountDownLatch(1)
        repeat(32) { pool.execute { start.await(); gate.run() } }
        start.countDown()
        pool.shutdown()
        pool.awaitTermination(5, TimeUnit.SECONDS)
        assertEquals(1, grants.get())
    }
}
