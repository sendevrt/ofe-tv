package com.ofetv.feature.tv

import android.app.Activity
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.ofetv.core.data.model.Channel
import com.ofetv.core.data.model.EpgProgram
import com.ofetv.core.data.preferences.VideoQualityCap
import com.ofetv.core.player.AutoFrameRateController
import com.ofetv.core.player.ChannelFilterMode
import com.ofetv.core.player.ChannelNavigator
import com.ofetv.core.player.ExternalPlayerLauncher
import com.ofetv.core.player.NumberTuneBuffer
import com.ofetv.core.player.OfeDesignTokens
import com.ofetv.core.player.PlaybackUiState
import com.ofetv.core.player.PlayerOverlayMode
import com.ofetv.core.player.TrackOption
import androidx.tv.material3.Button
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvPlayerOverlay(
    channel: Channel,
    allChannels: List<Channel>,
    zapFilterMode: ChannelFilterMode,
    hasPreviousChannel: Boolean,
    epgByChannel: Map<String, List<EpgProgram>>,
    playbackState: PlaybackUiState,
    epgPrograms: List<EpgProgram>,
    isRecording: Boolean,
    autoFrameRateEnabled: Boolean,
    videoSurface: @Composable (Modifier) -> Unit,
    onSelectChannel: (Channel) -> Unit,
    onChangeZapFilter: (ChannelFilterMode) -> Unit,
    onTuneByNumber: (Int) -> Boolean,
    onRecallLastChannel: () -> Unit,
    onPlayCatchup: (Channel, EpgProgram) -> Unit,
    onScheduleRecording: (Channel, EpgProgram) -> Unit,
    onOpenBrowseSection: (String) -> Unit,
    onZapPrevious: () -> Unit,
    onZapNext: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onRetry: () -> Unit,
    onSeekBackward: () -> Unit,
    onSeekForward: () -> Unit,
    onJumpToLive: () -> Unit,
    onToggleRecord: () -> Unit,
    onOpenMultiview: () -> Unit,
    onCycleSleepTimer: () -> Unit,
    onCycleAspectRatio: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToWatchlist: () -> Unit = {},
    onSelectVideoQualityCap: (VideoQualityCap) -> Unit = {},
    onSelectVideoTrack: (TrackOption?) -> Unit = {},
    onSelectAudio: (TrackOption) -> Unit,
    onSelectSubtitle: (TrackOption?) -> Unit,
    onOpenHomeKeepPlaying: () -> Unit,
    onStopAndExit: () -> Unit,
) {
    var overlayMode by remember { mutableStateOf(PlayerOverlayMode.BANNER) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var drawerSearch by remember { mutableStateOf("") }
    var showSearchDialog by remember { mutableStateOf(false) }
    var showDoubleBackHint by remember { mutableStateOf(false) }
    var transientToast by remember { mutableStateOf<String?>(null) }

    val numberBuffer = remember { NumberTuneBuffer(maxDigits = 4) }
    var numberDigitsText by remember { mutableStateOf("") }

    val activity = LocalContext.current as? Activity
    val rootFocusRequester = remember { FocusRequester() }
    val controlsPrimaryFocusRequester = remember { FocusRequester() }
    val drawerFallbackFocusRequester = remember { FocusRequester() }
    val settingsPrimaryFocusRequester = remember { FocusRequester() }
    val miniGuideCloseFocusRequester = remember { FocusRequester() }
    val errorRetryFocusRequester = remember { FocusRequester() }

    fun bumpInteraction() {
        interactionTick++
    }

    fun showToast(message: String) {
        transientToast = message
    }

    fun commitNumberTune() {
        val number = numberBuffer.valueOrNull()
        numberBuffer.clear()
        numberDigitsText = ""
        if (number != null) {
            val tuned = onTuneByNumber(number)
            if (!tuned) {
                showToast("Channel $number not found")
            } else {
                overlayMode = PlayerOverlayMode.BANNER
            }
        }
    }

    // Strict layered Back handling: never strands the user or accidentally kills the app.
    BackHandler(enabled = !showSearchDialog) {
        if (numberDigitsText.isNotEmpty()) {
            numberBuffer.clear()
            numberDigitsText = ""
            return@BackHandler
        }
        val nextMode = overlayMode.stepBack()
        if (nextMode != null) {
            overlayMode = nextMode
            showDoubleBackHint = false
            bumpInteraction()
        } else if (showDoubleBackHint) {
            showDoubleBackHint = false
            onOpenHomeKeepPlaying()
        } else {
            showDoubleBackHint = true
        }
    }

    LaunchedEffect(showDoubleBackHint) {
        if (showDoubleBackHint) {
            delay(OfeDesignTokens.DOUBLE_BACK_WINDOW_MS)
            showDoubleBackHint = false
        }
    }

    LaunchedEffect(transientToast) {
        if (transientToast != null) {
            delay(2_200)
            transientToast = null
        }
    }

    // Direct number-entry auto-commit timer
    LaunchedEffect(numberDigitsText) {
        if (numberDigitsText.isNotEmpty()) {
            delay(OfeDesignTokens.NUMBER_TUNE_COMMIT_MS)
            commitNumberTune()
        }
    }

    // Auto Frame Rate matching
    LaunchedEffect(playbackState.videoFrameRate, autoFrameRateEnabled) {
        if (autoFrameRateEnabled && activity != null && playbackState.videoFrameRate > 0f) {
            AutoFrameRateController.matchFrameRate(activity, playbackState.videoFrameRate)
        }
    }
    DisposableEffect(activity) {
        onDispose {
            if (activity != null) {
                AutoFrameRateController.restoreDefaultFrameRate(activity)
            }
        }
    }

    // Deterministic focus management after layout completes — eliminates "dead remote" bug.
    LaunchedEffect(overlayMode, playbackState.errorMessage != null, showSearchDialog) {
        if (showSearchDialog) return@LaunchedEffect
        withFrameNanos { }
        when {
            overlayMode == PlayerOverlayMode.CONTROLS -> {
                runCatching { controlsPrimaryFocusRequester.requestFocus() }
            }
            overlayMode == PlayerOverlayMode.SETTINGS -> {
                runCatching { settingsPrimaryFocusRequester.requestFocus() }
            }
            overlayMode == PlayerOverlayMode.MINI_GUIDE -> {
                runCatching { miniGuideCloseFocusRequester.requestFocus() }
            }
            overlayMode == PlayerOverlayMode.CHANNEL_DRAWER -> {
                // Drawer itself requests focus on active channel row or fallback chip
            }
            playbackState.errorMessage != null -> {
                runCatching { errorRetryFocusRequester.requestFocus() }
            }
            else -> {
                // CLEAN or BANNER: keep focus on root so ▲▼ zap continuously and ◀ ▶ OK work immediately.
                runCatching { rootFocusRequester.requestFocus() }
            }
        }
    }

    // Auto-hide HUD after inactivity; resets on every key press via interactionTick.
    LaunchedEffect(channel.id, overlayMode, interactionTick) {
        if (!overlayMode.suspendsAutoHide && overlayMode != PlayerOverlayMode.CLEAN) {
            val timeout = if (overlayMode == PlayerOverlayMode.BANNER) 3_800L else OfeDesignTokens.AUTO_HIDE_TV_MS
            delay(timeout)
            overlayMode = PlayerOverlayMode.CLEAN
        }
    }

    val now = System.currentTimeMillis()
    val currentProgram = epgPrograms.firstOrNull { now in it.startEpochMs..it.endEpochMs }
    val nextProgram = epgPrograms.firstOrNull { it.startEpochMs >= (currentProgram?.endEpochMs ?: now) }
    val accent = MaterialTheme.colorScheme.primary

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocusRequester)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (showSearchDialog) return@onPreviewKeyEvent false
                if (keyEvent.nativeKeyEvent.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                val code = keyEvent.nativeKeyEvent.keyCode
                bumpInteraction()

                // Direct digit entry (0-9) in CLEAN / BANNER
                val digit = keyCodeToDigit(code)
                if (digit != null && (overlayMode == PlayerOverlayMode.CLEAN || overlayMode == PlayerOverlayMode.BANNER)) {
                    numberDigitsText = numberBuffer.appendDigit(digit)
                    return@onPreviewKeyEvent true
                }

                // Dedicated hardware remote keys work from any overlay state
                when (code) {
                    KeyEvent.KEYCODE_CHANNEL_UP -> {
                        onZapNext()
                        if (overlayMode == PlayerOverlayMode.CLEAN) overlayMode = PlayerOverlayMode.BANNER
                        return@onPreviewKeyEvent true
                    }
                    KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                        onZapPrevious()
                        if (overlayMode == PlayerOverlayMode.CLEAN) overlayMode = PlayerOverlayMode.BANNER
                        return@onPreviewKeyEvent true
                    }
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                        onTogglePlayPause()
                        if (overlayMode == PlayerOverlayMode.CLEAN) overlayMode = PlayerOverlayMode.BANNER
                        return@onPreviewKeyEvent true
                    }
                    KeyEvent.KEYCODE_MEDIA_PLAY -> {
                        onPlay()
                        if (overlayMode == PlayerOverlayMode.CLEAN) overlayMode = PlayerOverlayMode.BANNER
                        return@onPreviewKeyEvent true
                    }
                    KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                        onPause()
                        if (overlayMode == PlayerOverlayMode.CLEAN) overlayMode = PlayerOverlayMode.BANNER
                        return@onPreviewKeyEvent true
                    }
                    KeyEvent.KEYCODE_INFO -> {
                        overlayMode = if (overlayMode == PlayerOverlayMode.CLEAN) {
                            PlayerOverlayMode.BANNER
                        } else {
                            PlayerOverlayMode.CLEAN
                        }
                        return@onPreviewKeyEvent true
                    }
                    KeyEvent.KEYCODE_GUIDE, KeyEvent.KEYCODE_TV_DATA_SERVICE -> {
                        overlayMode = if (overlayMode == PlayerOverlayMode.MINI_GUIDE) {
                            PlayerOverlayMode.CLEAN
                        } else {
                            PlayerOverlayMode.MINI_GUIDE
                        }
                        return@onPreviewKeyEvent true
                    }
                    KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_TV_CONTENTS_MENU -> {
                        overlayMode = when (overlayMode) {
                            PlayerOverlayMode.CONTROLS -> PlayerOverlayMode.SETTINGS
                            PlayerOverlayMode.SETTINGS -> PlayerOverlayMode.CONTROLS
                            PlayerOverlayMode.CHANNEL_DRAWER -> PlayerOverlayMode.CLEAN
                            else -> PlayerOverlayMode.CHANNEL_DRAWER
                        }
                        return@onPreviewKeyEvent true
                    }
                    KeyEvent.KEYCODE_LAST_CHANNEL -> {
                        if (hasPreviousChannel) {
                            onRecallLastChannel()
                            overlayMode = PlayerOverlayMode.BANNER
                        } else {
                            showToast("No previous channel")
                        }
                        return@onPreviewKeyEvent true
                    }
                }

                // In CLEAN or BANNER (with no error modal), root owns D-pad navigation:
                // ▲/▼ zap continuously, ◀ opens Channels, ▶ opens Mini-Guide, OK opens Controls.
                val rootOwnsDpad = (overlayMode == PlayerOverlayMode.CLEAN || overlayMode == PlayerOverlayMode.BANNER) &&
                    playbackState.errorMessage == null

                if (rootOwnsDpad) {
                    when (code) {
                        KeyEvent.KEYCODE_DPAD_UP -> {
                            onZapPrevious()
                            overlayMode = PlayerOverlayMode.BANNER
                            return@onPreviewKeyEvent true
                        }
                        KeyEvent.KEYCODE_DPAD_DOWN -> {
                            onZapNext()
                            overlayMode = PlayerOverlayMode.BANNER
                            return@onPreviewKeyEvent true
                        }
                        KeyEvent.KEYCODE_DPAD_LEFT -> {
                            overlayMode = PlayerOverlayMode.CHANNEL_DRAWER
                            return@onPreviewKeyEvent true
                        }
                        KeyEvent.KEYCODE_DPAD_RIGHT -> {
                            overlayMode = PlayerOverlayMode.MINI_GUIDE
                            return@onPreviewKeyEvent true
                        }
                        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                            if (numberDigitsText.isNotEmpty()) {
                                commitNumberTune()
                            } else {
                                overlayMode = PlayerOverlayMode.CONTROLS
                            }
                            return@onPreviewKeyEvent true
                        }
                    }
                }

                false
            },
    ) {
        // Live video fills the entire screen
        videoSurface(Modifier.fillMaxSize())

        // Buffering spinner
        if (playbackState.isBuffering) {
            CircularProgressIndicator(
                color = accent,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        // Stream error card with focusable recovery actions
        playbackState.errorMessage?.let { error ->
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(OfeDesignTokens.ScrimHeavy, RoundedCornerShape(16.dp))
                    .border(1.dp, OfeDesignTokens.BorderSubtle, RoundedCornerShape(16.dp))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Stream Unavailable",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = OfeDesignTokens.DangerSoft,
                )
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = OfeDesignTokens.TextSecondary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onRetry,
                        modifier = Modifier.focusRequester(errorRetryFocusRequester),
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Retry")
                    }
                    Button(onClick = onZapNext) {
                        Icon(Icons.Default.SkipNext, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Next Channel")
                    }
                    Button(onClick = { overlayMode = PlayerOverlayMode.CHANNEL_DRAWER }) {
                        Text("Channels")
                    }
                    Button(onClick = onOpenHomeKeepPlaying) {
                        Text("Home")
                    }
                }
            }
        }

        // Number-entry direct tune OSD
        if (numberDigitsText.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(32.dp)
                    .background(OfeDesignTokens.ScrimHeavy, RoundedCornerShape(12.dp))
                    .border(2.dp, accent, RoundedCornerShape(12.dp))
                    .padding(horizontal = 24.dp, vertical = 14.dp),
            ) {
                Text(
                    text = "CH $numberDigitsText",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                )
            }
        }

        // Double-Back hint or transient feedback toast
        val activeToast = when {
            showDoubleBackHint -> "Press Back again for Home Menu  •  ◀ Channels  •  ▶ TV Guide"
            transientToast != null -> transientToast
            else -> null
        }
        AnimatedVisibility(
            visible = activeToast != null && overlayMode == PlayerOverlayMode.CLEAN,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 36.dp),
        ) {
            Box(
                modifier = Modifier
                    .background(OfeDesignTokens.ScrimHeavy, RoundedCornerShape(24.dp))
                    .border(1.dp, OfeDesignTokens.BorderSubtle, RoundedCornerShape(24.dp))
                    .padding(horizontal = 22.dp, vertical = 10.dp),
            ) {
                Text(
                    text = activeToast.orEmpty(),
                    color = OfeDesignTokens.TextPrimary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        // Top & Bottom Info Banner + Controls HUD
        AnimatedVisibility(
            visible = overlayMode.showsHudChrome,
            enter = fadeIn() + slideInVertically { -it / 4 },
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(OfeDesignTokens.ScrimGradientTop, Color.Transparent)))
                    .padding(horizontal = 40.dp, vertical = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (overlayMode == PlayerOverlayMode.BANNER) {
                        "▲▼ Zap  •  OK Controls  •  ◀ Channels  •  ▶ Guide  •  0-9 Tune"
                    } else {
                        "◀▶ Navigate Controls  •  MENU Settings  •  Back Hide"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = OfeDesignTokens.TextSecondary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isRecording) {
                        TelemetryBadge("● REC", OfeDesignTokens.Danger)
                    }
                    if (playbackState.videoWidth > 0 && playbackState.videoHeight > 0) {
                        TelemetryBadge("${playbackState.videoWidth}x${playbackState.videoHeight}", accent)
                    }
                    if (playbackState.videoFrameRate > 0f) {
                        TelemetryBadge("${playbackState.videoFrameRate.toInt()} fps", accent)
                    }
                    playbackState.videoCodec?.let { TelemetryBadge(it.uppercase(), accent) }
                    playbackState.audioCodec?.let { TelemetryBadge(it.uppercase(), accent) }
                }
            }
        }

        AnimatedVisibility(
            visible = overlayMode.showsHudChrome,
            enter = fadeIn() + slideInVertically { it / 3 },
            exit = fadeOut() + slideOutVertically { it / 3 },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, OfeDesignTokens.ScrimGradientBottom)))
                    .padding(horizontal = 40.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        TvChannelAvatar(channel = channel, accent = accent, sizeDp = 52)
                        Spacer(modifier = Modifier.width(16.dp))
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "${channel.channelNumber}. ${channel.name}",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = OfeDesignTokens.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (channel.isFavorite) {
                                    Icon(
                                        Icons.Default.Favorite,
                                        contentDescription = "Favorite",
                                        tint = accent,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            Text(
                                text = "${channel.groupTitle}  •  ${zapFilterMode.label} List",
                                style = MaterialTheme.typography.bodyMedium,
                                color = accent,
                            )
                        }
                    }

                    if (overlayMode == PlayerOverlayMode.BANNER) {
                        TelemetryBadge("Press OK for Controls", OfeDesignTokens.TextSecondary)
                    }
                }

                if (currentProgram != null) {
                    val progress = ((now - currentProgram.startEpochMs).toFloat() /
                        (currentProgram.endEpochMs - currentProgram.startEpochMs).coerceAtLeast(1L))
                        .coerceIn(0f, 1f)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Now: ${currentProgram.title} (${formatTime(currentProgram.startEpochMs)} - ${formatTime(currentProgram.endEpochMs)})",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = OfeDesignTokens.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        LinearProgressIndicator(
                            progress = { progress },
                            color = accent,
                            trackColor = OfeDesignTokens.BgElevated,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp)),
                        )
                        nextProgram?.let { next ->
                            Text(
                                text = "Next: ${next.title} (${formatTime(next.startEpochMs)})",
                                style = MaterialTheme.typography.bodySmall,
                                color = OfeDesignTokens.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // Non-lazy Row with focusGroup so controlsPrimaryFocusRequester is ALWAYS composed & valid.
                if (overlayMode == PlayerOverlayMode.CONTROLS) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusGroup()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = { overlayMode = PlayerOverlayMode.CHANNEL_DRAWER },
                            modifier = Modifier.focusRequester(controlsPrimaryFocusRequester),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.List, contentDescription = "Channels")
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Channels")
                        }
                        Button(onClick = { overlayMode = PlayerOverlayMode.MINI_GUIDE }) {
                            Icon(Icons.Default.CalendarMonth, contentDescription = "TV Guide")
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Guide")
                        }
                        Button(onClick = onZapPrevious) {
                            Icon(Icons.Default.SkipPrevious, contentDescription = "Previous")
                        }
                        Button(onClick = onSeekBackward) {
                            Icon(Icons.Default.Replay10, contentDescription = "Rewind 10s")
                        }
                        Button(onClick = onTogglePlayPause) {
                            Icon(
                                if (playbackState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = "Play/Pause",
                            )
                        }
                        Button(onClick = onSeekForward) {
                            Icon(Icons.Default.Forward10, contentDescription = "Forward 10s")
                        }
                        Button(onClick = onJumpToLive) { Text("LIVE") }
                        Button(onClick = onZapNext) {
                            Icon(Icons.Default.SkipNext, contentDescription = "Next")
                        }
                        if (hasPreviousChannel) {
                            Button(onClick = onRecallLastChannel) {
                                Icon(Icons.Default.History, contentDescription = "Last Channel")
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Last")
                            }
                        }
                        Button(onClick = onToggleFavorite) {
                            Icon(
                                if (channel.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "Favorite",
                            )
                        }
                        Button(onClick = onAddToWatchlist) {
                            Icon(
                                Icons.AutoMirrored.Filled.PlaylistAdd,
                                contentDescription = "Add to Watchlist",
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("List")
                        }
                        Button(onClick = { overlayMode = PlayerOverlayMode.SETTINGS }) {
                            Icon(Icons.Default.Settings, contentDescription = "Settings")
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Options")
                        }
                        Button(onClick = onOpenHomeKeepPlaying) {
                            Icon(Icons.Default.Home, contentDescription = "Home")
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Home")
                        }
                    }
                }
            }
        }

        // Slide-over Quick Channel, Favorites & Menu Drawer over live video
        AnimatedVisibility(
            visible = overlayMode == PlayerOverlayMode.CHANNEL_DRAWER,
            enter = slideInHorizontally { -it } + fadeIn(),
            exit = slideOutHorizontally { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.CenterStart),
        ) {
            TvQuickOverlayDrawer(
                channels = allChannels,
                activeChannelId = channel.id,
                currentGroup = channel.groupTitle,
                epgByChannel = epgByChannel,
                filterMode = zapFilterMode,
                searchQuery = drawerSearch,
                accent = accent,
                fallbackFocusRequester = drawerFallbackFocusRequester,
                onFilterChange = onChangeZapFilter,
                onOpenSearchDialog = { showSearchDialog = true },
                onClearSearch = { drawerSearch = "" },
                onSelectChannel = { selected ->
                    onSelectChannel(selected)
                    overlayMode = PlayerOverlayMode.BANNER
                },
                onOpenMiniGuide = { overlayMode = PlayerOverlayMode.MINI_GUIDE },
                onOpenMultiview = onOpenMultiview,
                onNavigateToSection = { sectionName ->
                    overlayMode = PlayerOverlayMode.CLEAN
                    onOpenBrowseSection(sectionName)
                },
                onOpenHomeKeepPlaying = {
                    overlayMode = PlayerOverlayMode.CLEAN
                    onOpenHomeKeepPlaying()
                },
                onStopAndExit = onStopAndExit,
                onResumeVideo = { overlayMode = PlayerOverlayMode.CLEAN },
            )
        }

        // Over-video Mini EPG Guide (playback keeps running underneath!)
        AnimatedVisibility(
            visible = overlayMode == PlayerOverlayMode.MINI_GUIDE,
            enter = slideInVertically { it / 2 } + fadeIn(),
            exit = slideOutVertically { it / 2 } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.76f)
                    .background(OfeDesignTokens.ScrimHeavy, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                    .border(1.dp, OfeDesignTokens.BorderSubtle, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                    .padding(horizontal = 28.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = "TV Guide — Now & Next",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = OfeDesignTokens.TextPrimary,
                        )
                        Text(
                            text = "Select a live show to tune, past show for catch-up, or future show to schedule recording.",
                            style = MaterialTheme.typography.bodySmall,
                            color = OfeDesignTokens.TextMuted,
                        )
                    }
                    Button(
                        onClick = { overlayMode = PlayerOverlayMode.CLEAN },
                        modifier = Modifier.focusRequester(miniGuideCloseFocusRequester),
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close Guide")
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Close")
                    }
                }
                Box(modifier = Modifier.weight(1f)) {
                    TvEpgGrid(
                        channels = allChannels,
                        epgByChannel = epgByChannel,
                        onSelectChannel = { selected ->
                            onSelectChannel(selected)
                            overlayMode = PlayerOverlayMode.BANNER
                        },
                        onPlayCatchup = { ch, prog ->
                            onPlayCatchup(ch, prog)
                            overlayMode = PlayerOverlayMode.BANNER
                        },
                        onScheduleRecording = { ch, prog ->
                            onScheduleRecording(ch, prog)
                            showToast("Recording scheduled for ${prog.title}")
                        },
                    )
                }
            }
        }

        // Focused Settings & Tracks Sheet (Aspect, Sleep, Record, Audio, Subtitles, Multiview, External)
        AnimatedVisibility(
            visible = overlayMode == PlayerOverlayMode.SETTINGS,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            TvPlayerSettingsSheet(
                channel = channel,
                playbackState = playbackState,
                isRecording = isRecording,
                accent = accent,
                primaryFocusRequester = settingsPrimaryFocusRequester,
                onCycleAspectRatio = onCycleAspectRatio,
                onCycleSleepTimer = onCycleSleepTimer,
                onToggleRecord = onToggleRecord,
                onOpenMultiview = onOpenMultiview,
                onSelectVideoQualityCap = onSelectVideoQualityCap,
                onSelectVideoTrack = onSelectVideoTrack,
                onSelectAudio = onSelectAudio,
                onSelectSubtitle = onSelectSubtitle,
                onLaunchExternal = { activity?.let { ExternalPlayerLauncher.launch(it, channel) } },
                onClose = { overlayMode = PlayerOverlayMode.CONTROLS },
            )
        }
    }

    // Separate Search Dialog so inline OutlinedTextField never traps D-pad navigation in the drawer
    if (showSearchDialog) {
        var draftQuery by remember(drawerSearch) { mutableStateOf(drawerSearch) }
        AlertDialog(
            onDismissRequest = { showSearchDialog = false },
            title = { Text("Search Channels") },
            text = {
                OutlinedTextField(
                    value = draftQuery,
                    onValueChange = { draftQuery = it },
                    placeholder = { Text("Channel name, number, or group") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        drawerSearch = draftQuery
                        showSearchDialog = false
                    },
                ) { Text("Apply") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        drawerSearch = ""
                        showSearchDialog = false
                    },
                ) { Text("Clear") }
            },
        )
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TvQuickOverlayDrawer(
    channels: List<Channel>,
    activeChannelId: Long,
    currentGroup: String,
    epgByChannel: Map<String, List<EpgProgram>>,
    filterMode: ChannelFilterMode,
    searchQuery: String,
    accent: Color,
    fallbackFocusRequester: FocusRequester,
    onFilterChange: (ChannelFilterMode) -> Unit,
    onOpenSearchDialog: () -> Unit,
    onClearSearch: () -> Unit,
    onSelectChannel: (Channel) -> Unit,
    onOpenMiniGuide: () -> Unit,
    onOpenMultiview: () -> Unit,
    onNavigateToSection: (String) -> Unit,
    onOpenHomeKeepPlaying: () -> Unit,
    onStopAndExit: () -> Unit,
    onResumeVideo: () -> Unit,
) {
    val now = System.currentTimeMillis()
    val filtered = remember(channels, filterMode, currentGroup, searchQuery) {
        ChannelNavigator.filterChannels(
            channels = channels,
            filterMode = filterMode,
            currentGroup = currentGroup,
            query = searchQuery,
            isFavorite = { it.isFavorite },
            groupOf = { it.groupTitle },
            nameOf = { it.name },
            numberOf = { it.channelNumber },
        )
    }

    val listState = rememberLazyListState()
    val activeIndex = remember(filtered, activeChannelId) {
        filtered.indexOfFirst { it.id == activeChannelId }
    }
    val activeChannelFocusRequester = remember { FocusRequester() }

    // Scroll to & focus the active channel automatically whenever the drawer opens or filter changes
    LaunchedEffect(filtered.size, activeIndex) {
        if (activeIndex >= 0) {
            listState.scrollToItem((activeIndex - 2).coerceAtLeast(0))
            withFrameNanos { }
            runCatching { activeChannelFocusRequester.requestFocus() }
                .onFailure { runCatching { fallbackFocusRequester.requestFocus() } }
        } else {
            withFrameNanos { }
            runCatching { fallbackFocusRequester.requestFocus() }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth(0.76f)
            .background(OfeDesignTokens.ScrimHeavy)
            .border(1.dp, OfeDesignTokens.BorderSubtle)
            .padding(24.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // Left column: Filters + Menu (all keep live video playing except explicit Stop)
        Column(
            modifier = Modifier
                .width(210.dp)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "OFE TV Menu",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = accent,
            )
            Button(
                onClick = { onFilterChange(ChannelFilterMode.ALL) },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(fallbackFocusRequester),
            ) {
                Text(if (filterMode == ChannelFilterMode.ALL) "● All Channels" else "All Channels")
            }
            Button(
                onClick = { onFilterChange(ChannelFilterMode.FAVORITES) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (filterMode == ChannelFilterMode.FAVORITES) "● Favorites" else "Favorites")
            }
            Button(
                onClick = { onFilterChange(ChannelFilterMode.GROUP) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = if (filterMode == ChannelFilterMode.GROUP) "● ${currentGroup.take(12)}" else currentGroup.take(14),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Button(onClick = onOpenMiniGuide, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.CalendarMonth, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("TV Guide")
            }
            Button(onClick = onOpenMultiview, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.GridView, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Multiview")
            }
            Button(onClick = { onNavigateToSection("MOVIES") }, modifier = Modifier.fillMaxWidth()) {
                Text("Movies & Series")
            }
            Button(onClick = { onNavigateToSection("PLAYLISTS") }, modifier = Modifier.fillMaxWidth()) {
                Text("Playlists")
            }
            Button(onClick = { onNavigateToSection("SETTINGS") }, modifier = Modifier.fillMaxWidth()) {
                Text("App Settings")
            }

            Spacer(modifier = Modifier.height(10.dp))
            Button(onClick = onOpenHomeKeepPlaying, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Home, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Home (Keep Playing)")
            }
            Button(onClick = onResumeVideo, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Resume Fullscreen")
            }
            Button(onClick = onStopAndExit, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Close, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Stop Playback")
            }
        }

        // Right column: Search button (no auto-IME trap!) + Full virtualized channel list (no 150 cap!)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onOpenSearchDialog,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.Search, contentDescription = "Search")
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (searchQuery.isBlank()) {
                            "Search ${filtered.size} channels..."
                        } else {
                            "Filter: \"$searchQuery\" (${filtered.size})"
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (searchQuery.isNotBlank()) {
                    Button(onClick = onClearSearch) {
                        Icon(Icons.Default.Close, contentDescription = "Clear search")
                    }
                }
            }

            if (filtered.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (filterMode == ChannelFilterMode.FAVORITES) {
                            "No favorite channels yet. Press ★ in Controls to add one."
                        } else {
                            "No matching channels."
                        },
                        color = OfeDesignTokens.TextMuted,
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    itemsIndexed(filtered, key = { _, ch -> ch.id }) { index, ch ->
                        val isCurrent = ch.id == activeChannelId
                        val currentProg = ch.epgChannelId
                            ?.let { epgByChannel[it] }
                            ?.firstOrNull { now in it.startEpochMs..it.endEpochMs }
                        val rowModifier = if (index == activeIndex) {
                            Modifier
                                .fillMaxWidth()
                                .focusRequester(activeChannelFocusRequester)
                        } else {
                            Modifier.fillMaxWidth()
                        }

                        Button(
                            onClick = { onSelectChannel(ch) },
                            modifier = rowModifier,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    TvChannelAvatar(channel = ch, accent = accent, sizeDp = 34)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isCurrent) "▶ ${ch.channelNumber}. ${ch.name}" else "${ch.channelNumber}. ${ch.name}",
                                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = currentProg?.title ?: ch.groupTitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = OfeDesignTokens.TextMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                if (ch.isFavorite) {
                                    Icon(Icons.Default.Favorite, contentDescription = "Favorite", tint = accent)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TvPlayerSettingsSheet(
    channel: Channel,
    playbackState: PlaybackUiState,
    isRecording: Boolean,
    accent: Color,
    primaryFocusRequester: FocusRequester,
    onCycleAspectRatio: () -> Unit,
    onCycleSleepTimer: () -> Unit,
    onToggleRecord: () -> Unit,
    onOpenMultiview: () -> Unit,
    onSelectVideoQualityCap: (VideoQualityCap) -> Unit,
    onSelectVideoTrack: (TrackOption?) -> Unit,
    onSelectAudio: (TrackOption) -> Unit,
    onSelectSubtitle: (TrackOption?) -> Unit,
    onLaunchExternal: () -> Unit,
    onClose: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .width(380.dp)
            .background(OfeDesignTokens.ScrimHeavy)
            .border(1.dp, OfeDesignTokens.BorderSubtle)
            .padding(24.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Playback Options",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = accent,
            )
            Button(onClick = onClose) {
                Icon(Icons.Default.Close, contentDescription = "Close")
            }
        }

        Button(
            onClick = onCycleAspectRatio,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(primaryFocusRequester),
        ) {
            Icon(Icons.Default.AspectRatio, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Aspect Ratio: ${playbackState.aspectRatioMode.label}")
        }

        Button(onClick = onCycleSleepTimer, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Bedtime, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = playbackState.sleepTimerMinutes?.let { "Sleep Timer: ${it}m" } ?: "Sleep Timer: Off",
            )
        }

        Button(onClick = onToggleRecord, modifier = Modifier.fillMaxWidth()) {
            Icon(
                Icons.Default.FiberManualRecord,
                contentDescription = null,
                tint = if (isRecording) OfeDesignTokens.Danger else Color.White,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(if (isRecording) "Stop Recording (REC)" else "Record Channel")
        }

        Button(onClick = onOpenMultiview, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.GridView, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Open in Multiview")
        }

        Button(onClick = onLaunchExternal, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Open in External Player")
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Default.HighQuality, contentDescription = null, tint = accent)
            Text("Video Quality (Data Saver)", fontWeight = FontWeight.Bold, color = OfeDesignTokens.TextPrimary)
        }
        VideoQualityCap.entries.forEach { cap ->
            val isSelected = !playbackState.isManualVideoQuality && playbackState.videoQualityCap == cap
            Button(onClick = { onSelectVideoQualityCap(cap) }, modifier = Modifier.fillMaxWidth()) {
                Text(if (isSelected) "✓ ${cap.label}" else cap.label)
            }
        }
        if (playbackState.videoTracks.size > 1) {
            Text("Stream Qualities", style = MaterialTheme.typography.labelMedium, color = OfeDesignTokens.TextMuted)
            playbackState.videoTracks.forEach { track ->
                val isSelected = playbackState.isManualVideoQuality && track.isSelected
                Button(onClick = { onSelectVideoTrack(track) }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (isSelected) "✓ ${track.label}" else track.label)
                }
            }
        } else {
            Text(
                text = "Single fixed stream quality from provider.",
                style = MaterialTheme.typography.bodySmall,
                color = OfeDesignTokens.TextMuted,
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Default.Audiotrack, contentDescription = null, tint = accent)
            Text("Audio Tracks", fontWeight = FontWeight.Bold, color = OfeDesignTokens.TextPrimary)
        }
        if (playbackState.audioTracks.isEmpty()) {
            Text("Default audio track", style = MaterialTheme.typography.bodySmall, color = OfeDesignTokens.TextMuted)
        } else {
            playbackState.audioTracks.forEach { track ->
                Button(onClick = { onSelectAudio(track) }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (track.isSelected) "✓ ${track.label}" else track.label)
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Default.Subtitles, contentDescription = null, tint = accent)
            Text("Subtitles", fontWeight = FontWeight.Bold, color = OfeDesignTokens.TextPrimary)
        }
        Button(onClick = { onSelectSubtitle(null) }, modifier = Modifier.fillMaxWidth()) {
            Text("Subtitles Off")
        }
        playbackState.subtitleTracks.forEach { track ->
            Button(onClick = { onSelectSubtitle(track) }, modifier = Modifier.fillMaxWidth()) {
                Text(if (track.isSelected) "✓ ${track.label}" else track.label)
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun TvChannelAvatar(channel: Channel, accent: Color, sizeDp: Int) {
    if (!channel.logoUrl.isNullOrBlank()) {
        AsyncImage(
            model = channel.logoUrl,
            contentDescription = channel.name,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(OfeDesignTokens.BgElevated),
        )
    } else {
        val initials = channel.name
            .split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifBlank { "TV" }
        Box(
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(accent.copy(alpha = 0.2f))
                .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = initials,
                color = accent,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TelemetryBadge(label: String, accent: Color) {
    Box(
        modifier = Modifier
            .background(OfeDesignTokens.BgElevated, RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = accent)
    }
}

private fun keyCodeToDigit(keyCode: Int): Int? = when (keyCode) {
    KeyEvent.KEYCODE_0, KeyEvent.KEYCODE_NUMPAD_0 -> 0
    KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_NUMPAD_1 -> 1
    KeyEvent.KEYCODE_2, KeyEvent.KEYCODE_NUMPAD_2 -> 2
    KeyEvent.KEYCODE_3, KeyEvent.KEYCODE_NUMPAD_3 -> 3
    KeyEvent.KEYCODE_4, KeyEvent.KEYCODE_NUMPAD_4 -> 4
    KeyEvent.KEYCODE_5, KeyEvent.KEYCODE_NUMPAD_5 -> 5
    KeyEvent.KEYCODE_6, KeyEvent.KEYCODE_NUMPAD_6 -> 6
    KeyEvent.KEYCODE_7, KeyEvent.KEYCODE_NUMPAD_7 -> 7
    KeyEvent.KEYCODE_8, KeyEvent.KEYCODE_NUMPAD_8 -> 8
    KeyEvent.KEYCODE_9, KeyEvent.KEYCODE_NUMPAD_9 -> 9
    else -> null
}

private fun formatTime(epochMs: Long): String {
    val formatter = SimpleDateFormat("HH:mm", Locale.getDefault())
    return formatter.format(Date(epochMs))
}
