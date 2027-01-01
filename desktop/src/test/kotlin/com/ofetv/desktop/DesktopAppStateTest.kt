package com.ofetv.desktop

import com.ofetv.desktop.data.DesktopBufferProfile
import com.ofetv.desktop.data.DesktopChannel
import com.ofetv.desktop.data.DesktopDvrRecorder
import com.ofetv.desktop.data.DesktopLocalStorage
import com.ofetv.desktop.data.DesktopMediaType
import com.ofetv.desktop.data.DesktopPlaylist
import com.ofetv.desktop.data.DesktopPlaylistFetcher
import com.ofetv.desktop.data.DesktopPlaylistType
import com.ofetv.desktop.data.DesktopPostHogClient
import com.ofetv.desktop.data.DesktopPreferences
import com.ofetv.desktop.data.DesktopStateStore
import com.ofetv.desktop.data.DesktopVideoQualityCap
import com.ofetv.desktop.data.DesktopWatchlistColor
import com.ofetv.desktop.data.DesktopWatchlistIcon
import java.io.File
import com.ofetv.desktop.player.DesktopCastManager
import com.ofetv.desktop.player.DesktopPlayerController
import com.ofetv.desktop.ui.DesktopAppState
import com.ofetv.desktop.ui.DesktopChannelFilter
import com.ofetv.desktop.ui.DesktopOverlayMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DesktopAppStateTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun createSeededState(
        channels: List<DesktopChannel> = emptyList(),
        favs: List<String> = emptyList(),
    ): DesktopAppState {
        val storage = DesktopLocalStorage(tempFolder.newFolder())
        val playlist = DesktopPlaylist(
            id = "p1",
            name = "Test Playlist",
            type = DesktopPlaylistType.M3U,
            url = "https://example.com/list.m3u",
        )
        storage.save(
            DesktopStateStore(
                preferences = DesktopPreferences(disclaimerAccepted = true, favoriteUrls = favs),
                playlists = listOf(playlist),
                channels = channels,
            ),
        )
        val client = OkHttpClient()
        val controller = DesktopPlayerController(factory = null)
        return DesktopAppState(
            storage = storage,
            fetcher = DesktopPlaylistFetcher(client),
            dvrRecorder = DesktopDvrRecorder(client, storage),
            analytics = DesktopPostHogClient(client),
            playerController = controller,
            castManager = DesktopCastManager(client),
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
        )
    }

    @Test
    fun `layered Escape exits drawer then fullscreen then theatre then hides HUD without closing player`() {
        val ch = DesktopChannel(
            id = "ch1",
            playlistId = "p1",
            name = "BBC One",
            groupTitle = "UK",
            streamUrl = "https://example.com/1.m3u8",
            mediaType = DesktopMediaType.LIVE,
            channelNumber = 101,
        )
        val state = createSeededState(listOf(ch))
        state.playChannel(ch)
        state.isTheatreMode = true
        state.isFullscreen = true
        state.overlayMode = DesktopOverlayMode.CHANNEL_DRAWER

        assertTrue(state.handleEscape())
        assertEquals(DesktopOverlayMode.CONTROLS, state.overlayMode)
        assertTrue(state.isFullscreen)

        assertTrue(state.handleEscape())
        assertFalse(state.isFullscreen)
        assertTrue(state.isTheatreMode)

        assertTrue(state.handleEscape())
        assertFalse(state.isTheatreMode)
        assertNotNull(state.activeChannel)

        assertTrue(state.handleEscape())
        assertEquals(DesktopOverlayMode.CLEAN, state.overlayMode)
        assertNotNull(state.activeChannel)

        state.playerController.release()
    }

    @Test
    fun `zapChannel respects drawer filter context and recallLastChannel swaps back`() {
        val ch1 = DesktopChannel("c1", "p1", "News 1", "News", "https://example.com/1.m3u8", channelNumber = 10)
        val ch2 = DesktopChannel("c2", "p1", "Sports 2", "Sports", "https://example.com/2.m3u8", channelNumber = 20)
        val ch3 = DesktopChannel("c3", "p1", "Cinema 3", "Movies", "https://example.com/3.m3u8", channelNumber = 30)

        val state = createSeededState(
            channels = listOf(ch1, ch2, ch3),
            favs = listOf(ch1.streamUrl, ch3.streamUrl),
        )
        state.playChannel(ch1)
        state.drawerFilter = DesktopChannelFilter.FAVORITES

        // Next in Favorites skips ch2 and goes straight to ch3
        state.zapChannel(1)
        assertEquals("c3", state.activeChannel?.id)
        assertEquals("c1", state.previousChannel?.id)

        // Recall last swaps back to ch1
        state.recallLastChannel()
        assertEquals("c1", state.activeChannel?.id)

        state.playerController.release()
    }

    @Test
    fun `direct number tuning matches channel number and persists favorites`() {
        val ch1 = DesktopChannel("c1", "p1", "News 1", "News", "https://example.com/1.m3u8", channelNumber = 101)
        val ch2 = DesktopChannel("c2", "p1", "Sports 2", "Sports", "https://example.com/2.m3u8", channelNumber = 205)

        val state = createSeededState(listOf(ch1, ch2))
        state.appendNumberDigit(2)
        state.appendNumberDigit(0)
        state.appendNumberDigit(5)
        state.commitNumberTune()
        assertEquals("c2", state.activeChannel?.id)

        state.toggleFavorite(ch2)
        assertTrue(ch2.streamUrl in state.favoriteUrls)
        state.toggleFavorite(ch2)
        assertFalse(ch2.streamUrl in state.favoriteUrls)

        state.playerController.release()
    }

    @Test
    fun `curates custom watchlists with icons colors reordering drawer filter and M3U export`() {
        val ch1 = DesktopChannel("c1", "p1", "News 1", "News", "https://example.com/1.m3u8", channelNumber = 10)
        val ch2 = DesktopChannel("c2", "p1", "Sports 2", "Sports", "https://example.com/2.m3u8", channelNumber = 20)
        val ch3 = DesktopChannel("c3", "p1", "Kids 3", "Kids", "https://example.com/3.m3u8", channelNumber = 30)

        val state = createSeededState(listOf(ch1, ch2, ch3))

        val wl = state.createWatchlist("Weekend", DesktopWatchlistIcon.SPORTS, DesktopWatchlistColor.EMERALD.argb)
        assertNotNull(wl)
        val wlId = wl!!.id

        assertTrue(state.toggleChannelInWatchlist(wlId, ch1))
        assertTrue(state.toggleChannelInWatchlist(wlId, ch3))
        assertEquals(listOf("c1", "c3"), state.channelsForWatchlist(wlId).map { it.id })
        assertTrue(wlId in state.watchlistIdsForChannel(ch1.streamUrl))

        // Reorder ch3 above ch1
        state.moveWatchlistItem(wlId, ch3.streamUrl, moveUp = true)
        assertEquals(listOf("c3", "c1"), state.channelsForWatchlist(wlId).map { it.id })

        // Drawer filter by watchlist scopes playerChannelList
        state.drawerWatchlistId = wlId
        assertEquals(listOf("c3", "c1"), state.playerChannelList().map { it.id })

        // Update name/icon/color
        state.updateWatchlist(wlId, "Matchday", DesktopWatchlistIcon.BOLT, DesktopWatchlistColor.CRIMSON.argb)
        assertEquals("Matchday", state.watchlists.first().name)
        assertEquals(DesktopWatchlistIcon.BOLT, state.watchlists.first().icon)

        // Export to M3U file
        val outFile = File(tempFolder.newFolder(), "matchday.m3u")
        assertTrue(state.exportWatchlistM3uToFile(wlId, outFile))
        val m3uText = outFile.readText(Charsets.UTF_8)
        assertTrue(m3uText.startsWith("#EXTM3U\n"))
        assertTrue(m3uText.contains("group-title=\"Matchday\",Kids 3"))
        assertTrue(m3uText.contains("https://example.com/3.m3u8"))

        // Delete cleans up drawer filter
        state.deleteWatchlist(wlId)
        assertTrue(state.watchlists.isEmpty())
        assertEquals(null, state.drawerWatchlistId)

        state.playerController.release()
    }

    @Test
    fun `persists video quality cap and slow-network buffer profile`() {
        val state = createSeededState()
        assertEquals(DesktopVideoQualityCap.AUTO, state.store.preferences.videoQualityCap)
        assertEquals(DesktopBufferProfile.BALANCED, state.store.preferences.bufferProfile)

        state.setVideoQualityCap(DesktopVideoQualityCap.P480)
        state.setBufferProfile(DesktopBufferProfile.LARGE_BUFFER)

        assertEquals(DesktopVideoQualityCap.P480, state.store.preferences.videoQualityCap)
        assertEquals(DesktopBufferProfile.LARGE_BUFFER, state.store.preferences.bufferProfile)

        state.playerController.release()
    }
}
