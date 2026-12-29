package com.ofetv.core.epg

import com.ofetv.core.data.model.EpgProgram
import org.junit.Assert.assertEquals
import org.junit.Test

class EpgTimeOffsetHelperTest {

    @Test
    fun `shifts EPG program timestamps by configured hour offset`() {
        val baseStart = 1_700_000_000_000L
        val baseEnd = baseStart + 3_600_000L
        val programs = listOf(
            EpgProgram(
                epgChannelId = "ch.1",
                title = "News",
                startEpochMs = baseStart,
                endEpochMs = baseEnd,
            ),
        )

        val plusTwo = EpgTimeOffsetHelper.applyOffset(programs, 2)
        assertEquals(baseStart + 7_200_000L, plusTwo[0].startEpochMs)
        assertEquals(baseEnd + 7_200_000L, plusTwo[0].endEpochMs)

        val minusOne = EpgTimeOffsetHelper.applyOffset(programs, -1)
        assertEquals(baseStart - 3_600_000L, minusOne[0].startEpochMs)
        assertEquals(baseEnd - 3_600_000L, minusOne[0].endEpochMs)
    }
}
