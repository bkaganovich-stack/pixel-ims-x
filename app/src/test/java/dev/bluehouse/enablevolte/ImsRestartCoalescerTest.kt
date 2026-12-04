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

class PendingImsResetsTest {
    /** A queue that only runs what it holds when told to, like a busy BrokerQueue. */
    private class ManualQueue {
        val tasks = mutableListOf<() -> Unit>()

        fun runAll() {
            while (tasks.isNotEmpty()) tasks.removeAt(0)()
        }
    }

    private fun PendingImsResets<String>.req(
        key: Int,
        queue: ManualQueue,
        name: String,
        runs: MutableList<String>,
    ) = request(key) { started ->
        queue.tasks.add {
            started()
            runs.add(name)
        }
        name
    }

    @Test
    fun aRequestWhileOneIsQueuedJoinsIt() {
        val queue = ManualQueue()
        val runs = mutableListOf<String>()
        val resets = PendingImsResets<String>()

        val first = resets.req(2, queue, "a", runs)
        val second = resets.req(2, queue, "b", runs)
        val third = resets.req(2, queue, "c", runs)
        queue.runAll()

        assertEquals(ResetRequest("a", joined = false), first)
        assertEquals(ResetRequest("a", joined = true), second)
        assertEquals(ResetRequest("a", joined = true), third)
        assertEquals(listOf("a"), runs)
    }

    @Test
    fun aRequestAfterTheResetStartedQueuesANewOne() {
        val queue = ManualQueue()
        val runs = mutableListOf<String>()
        val resets = PendingImsResets<String>()

        resets.req(2, queue, "a", runs)
        queue.runAll()
        val next = resets.req(2, queue, "b", runs)
        queue.runAll()

        assertEquals(false, next.joined)
        assertEquals(listOf("a", "b"), runs)
    }

    @Test
    fun aWriteQueuedAfterAPendingResetGetsItsOwnReset() {
        val queue = ManualQueue()
        val runs = mutableListOf<String>()
        val resets = PendingImsResets<String>()

        resets.req(2, queue, "reset1", runs)
        // A config write lands in the queue behind reset1.
        resets.invalidate(2)
        queue.tasks.add { runs.add("write") }
        val after = resets.req(2, queue, "reset2", runs)
        queue.runAll()

        assertEquals(false, after.joined)
        assertEquals(listOf("reset1", "write", "reset2"), runs)
    }

    @Test
    fun anInvalidatedResetStartingLaterDoesNotDropTheNewOne() {
        val queue = ManualQueue()
        val runs = mutableListOf<String>()
        val resets = PendingImsResets<String>()

        resets.req(2, queue, "reset1", runs)
        resets.invalidate(2)
        resets.req(2, queue, "reset2", runs)
        // reset1 starts: it must not remove reset2's entry.
        queue.tasks.removeAt(0)()
        val joined = resets.req(2, queue, "reset3", runs)
        queue.runAll()

        assertEquals(ResetRequest("reset2", joined = true), joined)
        assertEquals(listOf("reset1", "reset2"), runs)
    }

    @Test
    fun queuedWorkDropsThePendingResetAndRunsInOrder() {
        val queue = ManualQueue()
        val runs = mutableListOf<String>()
        val resets = PendingImsResets<String>()

        resets.req(2, queue, "reset1", runs)
        resets.queueWork(2) { queue.tasks.add { runs.add("write") } }
        val after = resets.req(2, queue, "reset2", runs)
        queue.runAll()

        assertEquals(false, after.joined)
        assertEquals(listOf("reset1", "write", "reset2"), runs)
    }

    @Test
    fun aResetRequestedFromAnotherThreadCannotSlipBetweenInvalidateAndQueue() {
        val queue = ManualQueue()
        val runs = mutableListOf<String>()
        val resets = PendingImsResets<String>()
        var other: Thread? = null

        resets.queueWork(2) {
            // A coalescer firing now must wait until the write is queued.
            other = Thread { resets.req(2, queue, "reset", runs) }.also { it.start() }
            Thread.sleep(100)
            queue.tasks.add { runs.add("write") }
        }
        other!!.join(2_000)
        assertEquals(false, other!!.isAlive)
        queue.runAll()

        assertEquals(listOf("write", "reset"), runs)
    }

    @Test
    fun requestsWhileTheResetWaitsJoinItUntilItCallsStarted() {
        val resets = PendingImsResets<String>()
        var started: () -> Unit = {}

        // The queued reset has begun and is waiting out the gate, not yet started().
        resets.request(2) { s ->
            started = s
            "reset1"
        }
        val during = resets.request(2) { "reset2" }
        started()
        val after = resets.request(2) { "reset3" }
        started()

        assertEquals(ResetRequest("reset1", joined = true), during)
        assertEquals(ResetRequest("reset3", joined = false), after)
    }

    @Test
    fun startedTwiceDoesNotDropANewerReset() {
        val resets = PendingImsResets<String>()
        var first: () -> Unit = {}
        resets.request(2) { s ->
            first = s
            "reset1"
        }
        first()
        resets.request(2) { "reset2" }
        // reset1's finally block calls started() again.
        first()

        assertEquals(ResetRequest("reset2", joined = true), resets.request(2) { "reset3" })
    }

    @Test
    fun keysAreIndependent() {
        val queue = ManualQueue()
        val runs = mutableListOf<String>()
        val resets = PendingImsResets<String>()

        resets.req(2, queue, "sim2", runs)
        val other = resets.req(3, queue, "sim3", runs)
        resets.invalidate(3)
        val sim2Again = resets.req(2, queue, "sim2b", runs)
        queue.runAll()

        assertEquals(false, other.joined)
        assertEquals(true, sim2Again.joined)
        assertEquals(listOf("sim2", "sim3"), runs)
    }

    @Test
    fun aTaskThatStartsAtOnceOnARealExecutorLeavesNothingBehind() {
        val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
        val resets = PendingImsResets<java.util.concurrent.Future<*>>()
        try {
            repeat(50) {
                val r = resets.request(2) { started -> executor.submit { started() } }
                r.future.get(2, TimeUnit.SECONDS)
                // The finished reset must never be joined.
                val next = resets.request(2) { started -> executor.submit { started() } }
                assertEquals(false, next.joined)
                next.future.get(2, TimeUnit.SECONDS)
            }
        } finally {
            executor.shutdownNow()
        }
    }
}
