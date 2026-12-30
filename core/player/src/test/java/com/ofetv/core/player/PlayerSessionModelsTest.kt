package com.ofetv.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerSessionModelsTest {

    private data class DummyChannel(
        val id: Long,
        val number: Int,
        val name: String,
        val group: String,
        val fav: Boolean = false,
    )

    private val sampleChannels = listOf(
        DummyChannel(1L, 101, "BBC One", "UK", fav = true),
        DummyChannel(2L, 102, "CNN International", "News", fav = false),
        DummyChannel(3L, 205, "Sky Sports", "Sports", fav = true),
        DummyChannel(4L, 301, "Al Jazeera", "News", fav = false),
    )

    @Test
    fun `overlay mode stepBack follows strict single-layer hierarchy`() {
        assertEquals(PlayerOverlayMode.CONTROLS, PlayerOverlayMode.SETTINGS.stepBack())
        assertEquals(PlayerOverlayMode.CLEAN, PlayerOverlayMode.MINI_GUIDE.stepBack())
        assertEquals(PlayerOverlayMode.CLEAN, PlayerOverlayMode.CHANNEL_DRAWER.stepBack())
        assertEquals(PlayerOverlayMode.CLEAN, PlayerOverlayMode.CONTROLS.stepBack())
        assertEquals(PlayerOverlayMode.CLEAN, PlayerOverlayMode.BANNER.stepBack())
        assertNull(PlayerOverlayMode.CLEAN.stepBack())
    }

    @Test
    fun `overlay mode auto-hide suspension flags are accurate`() {
        assertFalse(PlayerOverlayMode.CLEAN.suspendsAutoHide)
        assertFalse(PlayerOverlayMode.BANNER.suspendsAutoHide)
        assertFalse(PlayerOverlayMode.CONTROLS.suspendsAutoHide)
        assertTrue(PlayerOverlayMode.CHANNEL_DRAWER.suspendsAutoHide)
        assertTrue(PlayerOverlayMode.MINI_GUIDE.suspendsAutoHide)
        assertTrue(PlayerOverlayMode.SETTINGS.suspendsAutoHide)
    }

    @Test
    fun `ChannelNavigator next and previous wrap cleanly`() {
        val nextFromLast = ChannelNavigator.nextChannel(sampleChannels, 4L) { it.id }
        assertEquals(1L, nextFromLast?.id)

        val prevFromFirst = ChannelNavigator.previousChannel(sampleChannels, 1L) { it.id }
        assertEquals(4L, prevFromFirst?.id)

        val nextFromMissing = ChannelNavigator.nextChannel(sampleChannels, 999L) { it.id }
        assertEquals(1L, nextFromMissing?.id)

        val prevFromMissing = ChannelNavigator.previousChannel(sampleChannels, 999L) { it.id }
        assertEquals(4L, prevFromMissing?.id)
    }

    @Test
    fun `ChannelNavigator filters consistently by mode and query`() {
        val favs = ChannelNavigator.filterChannels(
            channels = sampleChannels,
            filterMode = ChannelFilterMode.FAVORITES,
            currentGroup = "News",
            isFavorite = { it.fav },
            groupOf = { it.group },
            nameOf = { it.name },
            numberOf = { it.number },
        )
        assertEquals(listOf(1L, 3L), favs.map { it.id })

        val groupNews = ChannelNavigator.filterChannels(
            channels = sampleChannels,
            filterMode = ChannelFilterMode.GROUP,
            currentGroup = "News",
            isFavorite = { it.fav },
            groupOf = { it.group },
            nameOf = { it.name },
            numberOf = { it.number },
        )
        assertEquals(listOf(2L, 4L), groupNews.map { it.id })

        val byNumberQuery = ChannelNavigator.filterChannels(
            channels = sampleChannels,
            filterMode = ChannelFilterMode.ALL,
            currentGroup = null,
            query = "205",
            isFavorite = { it.fav },
            groupOf = { it.group },
            nameOf = { it.name },
            numberOf = { it.number },
        )
        assertEquals(listOf(3L), byNumberQuery.map { it.id })
    }

    @Test
    fun `ChannelNavigator findByNumber matches exact channel number or falls back to 1-based index`() {
        assertEquals(3L, ChannelNavigator.findByNumber(sampleChannels, 205) { it.number }?.id)
        assertEquals(2L, ChannelNavigator.findByNumber(sampleChannels, 2) { it.number }?.id)
        assertNull(ChannelNavigator.findByNumber(sampleChannels, 0) { it.number })
    }

    @Test
    fun `NumberTuneBuffer appends, rolls over past maxDigits, and clears`() {
        val buffer = NumberTuneBuffer(maxDigits = 4)
        assertTrue(buffer.isEmpty)
        assertEquals("1", buffer.appendDigit(1))
        assertEquals("10", buffer.appendDigit(0))
        assertEquals("105", buffer.appendDigit(5))
        assertEquals(105, buffer.valueOrNull())
        assertEquals("10", buffer.backspace())
        assertEquals("102", buffer.appendDigit(2))
        assertEquals("1024", buffer.appendDigit(4))
        assertEquals("7", buffer.appendDigit(7)) // rolls over past 4 digits
        buffer.clear()
        assertTrue(buffer.isEmpty)
        assertNull(buffer.valueOrNull())
    }
}
