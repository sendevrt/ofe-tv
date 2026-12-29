package com.ofetv.core.player

import org.junit.Assert.assertEquals
import org.junit.Test

class DvrSchedulerTest {

    @Test
    fun `computes positive delay and clamped duration for future EPG programs`() {
        val now = 1_000_000L
        val start = now + 600_000L // +10 min
        val end = start + 3_600_000L // +60 min

        assertEquals(600_000L, DvrScheduler.computeDelayMs(start, now))
        assertEquals(3_600_000L, DvrScheduler.computeDurationMs(start, end, now))

        // Already-started program has 0 delay and remaining duration
        assertEquals(0L, DvrScheduler.computeDelayMs(now - 60_000L, now))
        assertEquals(180_000L, DvrScheduler.computeDurationMs(now - 60_000L, now + 180_000L, now))
    }
}
