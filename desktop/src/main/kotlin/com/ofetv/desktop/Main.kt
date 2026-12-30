package com.ofetv.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.res.loadImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.LocalWindowExceptionHandlerFactory
import androidx.compose.ui.window.MenuBar
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowExceptionHandler
import androidx.compose.ui.window.WindowExceptionHandlerFactory
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import androidx.compose.foundation.shape.RoundedCornerShape
import com.ofetv.desktop.data.DesktopChannel
import com.ofetv.desktop.data.DesktopDvrRecorder
import com.ofetv.desktop.data.DesktopLocalStorage
import com.ofetv.desktop.data.DesktopPlaylistFetcher
import com.ofetv.desktop.data.DesktopPostHogClient
import com.ofetv.desktop.data.DesktopSentry
import com.ofetv.desktop.player.DesktopCastManager
import com.ofetv.desktop.player.DesktopPlayerController
import com.ofetv.desktop.ui.DesktopAddToWatchlistDialog
import com.ofetv.desktop.ui.DesktopAppState
import com.ofetv.desktop.ui.DesktopDesignTokens
import com.ofetv.desktop.ui.DesktopDisclaimerScreen
import com.ofetv.desktop.ui.DesktopEpgPane
import com.ofetv.desktop.ui.DesktopLiveTvPane
import com.ofetv.desktop.ui.DesktopMultiviewPane
import com.ofetv.desktop.ui.DesktopOverlayMode
import com.ofetv.desktop.ui.DesktopPlayerHost
import com.ofetv.desktop.ui.DesktopPlaylistsPane
import com.ofetv.desktop.ui.DesktopRecordingsPane
import com.ofetv.desktop.ui.DesktopSection
import com.ofetv.desktop.ui.DesktopSettingsPane
import com.ofetv.desktop.ui.DesktopSidebar
import com.ofetv.desktop.ui.DesktopVodPane
import com.ofetv.desktop.ui.DesktopWatchlistEditorDialog
import com.ofetv.desktop.ui.DesktopWatchlistsPane
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    DesktopSentry.initialize()

    application {
        val sentryWindowExceptionHandler = remember {
            WindowExceptionHandlerFactory { window ->
                WindowExceptionHandler { throwable ->
                    DesktopSentry.captureException(throwable, category = "compose_desktop_window")
                    DesktopSentry.close()
                    throw throwable
                }
            }
        }

        CompositionLocalProvider(LocalWindowExceptionHandlerFactory provides sentryWindowExceptionHandler) {
        val scope = rememberCoroutineScope()
        val okHttpClient = remember {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .followRedirects(true)
                .build()
        }
        val storage = remember { DesktopLocalStorage() }
        val fetcher = remember { DesktopPlaylistFetcher(okHttpClient) }
        val dvrRecorder = remember { DesktopDvrRecorder(okHttpClient, storage) }
        val analytics = remember { DesktopPostHogClient(okHttpClient) }
        val playerController = remember { DesktopPlayerController() }
        val castManager = remember { DesktopCastManager(okHttpClient) }

        val appState = remember {
            DesktopAppState(
                storage = storage,
                fetcher = fetcher,
                dvrRecorder = dvrRecorder,
                analytics = analytics,
                playerController = playerController,
                castManager = castManager,
                scope = scope,
            )
        }

        DisposableEffect(playerController, castManager) {
            onDispose {
                playerController.release()
                castManager.release()
            }
        }

        val windowState = rememberWindowState(width = 1280.dp, height = 800.dp)
        var lastNonFullscreenPlacement by remember { mutableStateOf(WindowPlacement.Floating) }

        LaunchedEffect(Unit) {
            analytics.track("app_opened", mapOf("device_type" to "desktop"))
        }

        // Sync appState.isFullscreen -> WindowPlacement while preserving Maximized vs Floating
        LaunchedEffect(appState.isFullscreen) {
            if (appState.isFullscreen) {
                if (windowState.placement != WindowPlacement.Fullscreen) {
                    lastNonFullscreenPlacement = windowState.placement
                    windowState.placement = WindowPlacement.Fullscreen
                }
            } else if (windowState.placement == WindowPlacement.Fullscreen) {
                windowState.placement = lastNonFullscreenPlacement
            }
        }

        // Bi-directional sync: if user exits macOS fullscreen via green button / swipe, keep state in sync!
        LaunchedEffect(windowState) {
            snapshotFlow { windowState.placement }.collect { placement ->
                val osIsFullscreen = placement == WindowPlacement.Fullscreen
                if (!osIsFullscreen) {
                    lastNonFullscreenPlacement = placement
                }
                if (appState.isFullscreen != osIsFullscreen) {
                    appState.isFullscreen = osIsFullscreen
                }
            }
        }

        val windowIcon = remember {
            runCatching {
                Thread.currentThread().contextClassLoader
                    ?.getResourceAsStream("icons/ofe_tv_icon.png")
                    ?.use { BitmapPainter(loadImageBitmap(it)) }
            }.getOrNull()
        }

        Window(
            onCloseRequest = {
                playerController.release()
                castManager.release()
                DesktopSentry.close()
                exitApplication()
            },
            title = "OFE TV — v${DesktopBuildConfig.VERSION_NAME}",
            icon = windowIcon,
            state = windowState,
            onPreviewKeyEvent = { event -> handleDesktopKeyEvent(event, appState) },
        ) {
            MenuBar {
                Menu("View") {
                    Item(
                        text = if (appState.isFullscreen) "Exit Full Screen" else "Enter Full Screen",
                        enabled = appState.activeChannel != null,
                        onClick = {
                            appState.isFullscreen = !appState.isFullscreen
                            appState.revealHud()
                        },
                    )
                    Item(
                        text = if (appState.isTheatreMode) "Exit Theatre Mode" else "Theatre Mode",
                        enabled = appState.activeChannel != null && !appState.isFullscreen,
                        onClick = {
                            appState.isTheatreMode = !appState.isTheatreMode
                            appState.revealHud()
                        },
                    )
                    Separator()
                    Item(
                        text = "Channels & Favorites",
                        enabled = appState.activeChannel != null,
                        onClick = {
                            appState.overlayMode = DesktopOverlayMode.CHANNEL_DRAWER
                            appState.bumpHud()
                        },
                    )
                    Item(
                        text = "TV Guide Overlay",
                        enabled = appState.activeChannel != null,
                        onClick = {
                            appState.overlayMode = DesktopOverlayMode.MINI_GUIDE
                            appState.bumpHud()
                        },
                    )
                }
                Menu("Playback") {
                    Item(
                        text = "Play / Pause",
                        enabled = appState.activeChannel != null,
                        onClick = { appState.playerController.togglePlayPause() },
                    )
                    Item(
                        text = "Next Channel",
                        enabled = appState.activeChannel != null,
                        onClick = { appState.zapChannel(1) },
                    )
                    Item(
                        text = "Previous Channel",
                        enabled = appState.activeChannel != null,
                        onClick = { appState.zapChannel(-1) },
                    )
                    Item(
                        text = "Last Channel",
                        enabled = appState.previousChannel != null,
                        onClick = { appState.recallLastChannel() },
                    )
                    Separator()
                    Item(
                        text = "Mute / Unmute",
                        enabled = appState.activeChannel != null,
                        onClick = { appState.playerController.toggleMute() },
                    )
                    Separator()
                    Item(
                        text = "Cast to TV...",
                        enabled = appState.activeChannel != null,
                        onClick = { appState.openCastDialog() },
                    )
                }
            }

            OfeTvDesktopRoot(appState = appState)
        }
        }
    }
}

@Composable
private fun OfeTvDesktopRoot(appState: DesktopAppState) {
    val accent = appState.accentColor
    val colors = darkColorScheme(
        primary = accent,
        onPrimary = DesktopDesignTokens.BgCanvas,
        background = DesktopDesignTokens.BgCanvas,
        surface = DesktopDesignTokens.BgSurface,
        onBackground = DesktopDesignTokens.TextPrimary,
        onSurface = DesktopDesignTokens.TextPrimary,
    )

    // Single reusable PlayerHost via movableContentOf — smooth inline ↔ theatre ↔ fullscreen with ZERO reload!
    val sharedPlayerHost = remember(appState) {
        movableContentOf<DesktopChannel, Modifier> { channel, mod ->
            DesktopPlayerHost(
                appState = appState,
                channel = channel,
                modifier = mod,
            )
        }
    }

    MaterialTheme(colorScheme = colors) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            val active = appState.activeChannel
            when {
                !appState.store.preferences.disclaimerAccepted -> {
                    DesktopDisclaimerScreen(onAccept = appState::acceptDisclaimer)
                }
                active != null && (appState.isFullscreen || appState.isTheatreMode) -> {
                    // Edge-to-edge Fullscreen or Theatre Mode
                    sharedPlayerHost(active, Modifier.fillMaxSize())
                }
                else -> {
                    Row(modifier = Modifier.fillMaxSize()) {
                        DesktopSidebar(appState = appState)

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            appState.statusMessage?.let { msg ->
                                Text(text = msg, color = accent, style = MaterialTheme.typography.bodyMedium)
                            }

                            if (active != null) {
                                sharedPlayerHost(
                                    active,
                                    Modifier
                                        .fillMaxWidth()
                                        .height(380.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                )
                            }

                            when (appState.selectedSection) {
                                DesktopSection.LIVE_TV -> DesktopLiveTvPane(appState)
                                DesktopSection.WATCHLISTS -> DesktopWatchlistsPane(appState)
                                DesktopSection.EPG -> DesktopEpgPane(appState)
                                DesktopSection.MULTIVIEW -> DesktopMultiviewPane(appState)
                                DesktopSection.VOD -> DesktopVodPane(appState)
                                DesktopSection.RECORDINGS -> DesktopRecordingsPane(appState)
                                DesktopSection.PLAYLISTS -> DesktopPlaylistsPane(appState)
                                DesktopSection.SETTINGS -> DesktopSettingsPane(appState)
                            }
                        }
                    }
                }
            }

            appState.watchlistPickerChannel?.let { pickerCh ->
                DesktopAddToWatchlistDialog(
                    appState = appState,
                    channel = pickerCh,
                    onDismiss = { appState.watchlistPickerChannel = null },
                )
            }

            if (appState.showCreateWatchlistDialog) {
                DesktopWatchlistEditorDialog(
                    appState = appState,
                    initial = null,
                    onDismiss = { appState.showCreateWatchlistDialog = false },
                    onSave = { name, icon, colorArgb ->
                        appState.createWatchlist(name, icon, colorArgb)
                    },
                )
            }

            appState.editingWatchlist?.let { wl ->
                DesktopWatchlistEditorDialog(
                    appState = appState,
                    initial = wl,
                    onDismiss = { appState.editingWatchlist = null },
                    onSave = { name, icon, colorArgb ->
                        appState.updateWatchlist(wl.id, name, icon, colorArgb)
                    },
                )
            }
        }
    }
}

private fun handleDesktopKeyEvent(event: KeyEvent, appState: DesktopAppState): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    val active = appState.activeChannel ?: return false

    // Always allow Escape to back out of drawer / fullscreen even if search box has focus
    if (event.key == Key.Escape) {
        return appState.handleEscape()
    }

    // Ctrl+F / Cmd+F opens the in-player channel search drawer anytime
    if (event.key == Key.F && (event.isCtrlPressed || event.isMetaPressed)) {
        if (event.isCtrlPressed && event.isMetaPressed) {
            // macOS standard Cmd+Ctrl+F toggles native fullscreen
            appState.isFullscreen = !appState.isFullscreen
            appState.revealHud()
        } else {
            appState.overlayMode = DesktopOverlayMode.CHANNEL_DRAWER
            appState.bumpHud()
        }
        return true
    }

    // Never intercept typing shortcuts while any text field has focus!
    if (appState.isTextInputFocused || appState.overlayMode == DesktopOverlayMode.CHANNEL_DRAWER) {
        return false
    }

    // Direct digit entry (0-9) for instant channel tuning
    val digit = desktopKeyToDigit(event.key)
    if (digit != null) {
        appState.appendNumberDigit(digit)
        return true
    }

    return when (event.key) {
        Key.F, Key.F11 -> {
            appState.isFullscreen = !appState.isFullscreen
            appState.revealHud()
            true
        }
        Key.T -> {
            if (!appState.isFullscreen) {
                appState.isTheatreMode = !appState.isTheatreMode
                appState.revealHud()
            }
            true
        }
        Key.L, Key.Slash -> {
            appState.overlayMode = DesktopOverlayMode.CHANNEL_DRAWER
            appState.bumpHud()
            true
        }
        Key.G -> {
            appState.overlayMode = if (appState.overlayMode == DesktopOverlayMode.MINI_GUIDE) {
                DesktopOverlayMode.CONTROLS
            } else {
                DesktopOverlayMode.MINI_GUIDE
            }
            appState.bumpHud()
            true
        }
        Key.B -> {
            appState.toggleFavorite(active)
            appState.revealHud()
            true
        }
        Key.A -> {
            val next = appState.playerController.cycleAspectMode()
            appState.showToast("Aspect Ratio: ${next.label}")
            appState.revealHud()
            true
        }
        Key.Spacebar -> {
            appState.playerController.togglePlayPause()
            appState.revealHud()
            true
        }
        Key.M -> {
            appState.playerController.toggleMute()
            appState.showToast(if (appState.playerController.state.value.isMuted) "Muted" else "Unmuted")
            appState.revealHud()
            true
        }
        Key.DirectionUp, Key.PageUp -> {
            appState.zapChannel(-1)
            true
        }
        Key.DirectionDown, Key.PageDown -> {
            appState.zapChannel(1)
            true
        }
        Key.DirectionLeft, Key.Minus -> {
            appState.playerController.adjustVolume(-5)
            appState.showToast("Volume ${appState.playerController.state.value.volumePercent}%")
            appState.revealHud()
            true
        }
        Key.DirectionRight, Key.Equals, Key.Plus -> {
            appState.playerController.adjustVolume(5)
            appState.showToast("Volume ${appState.playerController.state.value.volumePercent}%")
            appState.revealHud()
            true
        }
        Key.Backspace -> {
            appState.recallLastChannel()
            true
        }
        Key.Enter -> {
            if (appState.numberTuneDigits.isNotEmpty()) {
                appState.commitNumberTune()
                true
            } else {
                false
            }
        }
        else -> false
    }
}

private fun desktopKeyToDigit(key: Key): Int? = when (key) {
    Key.Zero, Key.NumPad0 -> 0
    Key.One, Key.NumPad1 -> 1
    Key.Two, Key.NumPad2 -> 2
    Key.Three, Key.NumPad3 -> 3
    Key.Four, Key.NumPad4 -> 4
    Key.Five, Key.NumPad5 -> 5
    Key.Six, Key.NumPad6 -> 6
    Key.Seven, Key.NumPad7 -> 7
    Key.Eight, Key.NumPad8 -> 8
    Key.Nine, Key.NumPad9 -> 9
    else -> null
}
