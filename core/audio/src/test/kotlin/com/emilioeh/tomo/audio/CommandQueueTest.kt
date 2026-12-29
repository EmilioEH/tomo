package com.emilioeh.tomo.audio

import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CommandQueueTest {
    @Test
    fun first_in_first_out_and_full_says_so() {
        val queue = CommandQueue<Int>(4)
        repeat(3) { round ->
            assertEquals(listOf(true, true, true, true, false), List(5) { queue.offer(round * 10 + it) })
            assertEquals(listOf(0, 1, 2, 3, null), List(5) { queue.poll()?.minus(round * 10) })
        }
        assertNull(queue.poll())
    }

    @Test
    fun eight_threads_lose_nothing_and_keep_their_own_order() {
        val queue = CommandQueue<Int>(64)
        val running = AtomicInteger(8)
        repeat(8) { who ->
            thread {
                repeat(20_000) { i -> while (!queue.offer(who * 100_000 + i)) Thread.onSpinWait() }
                running.decrementAndGet()
            }
        }
        val seen = IntArray(8)
        while (true) {
            val done = running.get() == 0
            val item = queue.poll()
            if (item == null) {
                if (done) break else continue
            }
            assertEquals(seen[item / 100_000]++, item % 100_000)
        }
        assertTrue(seen.all { it == 20_000 }, seen.toList().toString())
    }
}
