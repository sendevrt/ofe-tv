package com.ofetv.desktop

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
}
