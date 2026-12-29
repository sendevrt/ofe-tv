package com.ofetv.feature.tv

import android.app.Activity
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.media3.exoplayer.ExoPlayer
import androidx.tv.material3.Button
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.ofetv.core.data.model.Channel
import com.ofetv.core.data.model.EpgProgram
import com.ofetv.core.player.AutoFrameRateController
import com.ofetv.core.player.ExternalPlayerLauncher
import com.ofetv.core.player.OfeVideoSurface
import com.ofetv.core.player.PlaybackUiState
import com.ofetv.core.player.TrackOption
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvPlayerOverlay(
    channel: Channel,
    exoPlayer: ExoPlayer?,
    playbackState: PlaybackUiState,
    epgPrograms: List<EpgProgram>,
    isRecording: Boolean,
    autoFrameRateEnabled: Boolean,
    onZapPrevious: () -> Unit,
    onZapNext: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekBackward: () -> Unit,
    onSeekForward: () -> Unit,
    onJumpToLive: () -> Unit,
    onToggleRecord: () -> Unit,
    onOpenMultiview: () -> Unit,
    onCycleSleepTimer: () -> Unit,
    onCycleAspectRatio: () -> Unit,
    onToggleFavorite: () -> Unit,
    onSelectAudio: (TrackOption) -> Unit,
    onSelectSubtitle: (TrackOption?) -> Unit,
    onClose: () -> Unit,
) {
    var showOverlay by remember { mutableStateOf(true) }
    var showTrackPanel by remember { mutableStateOf<String?>(null) }
    val activity = LocalContext.current as? Activity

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

    LaunchedEffect(channel.id, showOverlay, showTrackPanel) {
        if (showOverlay && showTrackPanel == null) {
            delay(6_000)
            showOverlay = false
        }
    }

    val now = System.currentTimeMillis()
    val currentProgram = epgPrograms.firstOrNull { now in it.startEpochMs..it.endEpochMs }
    val nextProgram = epgPrograms.firstOrNull { it.startEpochMs >= (currentProgram?.endEpochMs ?: now) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.nativeKeyEvent.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                when (keyEvent.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_BACK -> {
                        if (showTrackPanel != null) {
                            showTrackPanel = null
                        } else {
                            onClose()
                        }
                        true
                    }
                    KeyEvent.KEYCODE_CHANNEL_UP -> {
                        showOverlay = true
                        onZapNext()
                        true
                    }
                    KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                        showOverlay = true
                        onZapPrevious()
                        true
                    }
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                        showOverlay = true
                        onTogglePlayPause()
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                        if (!showOverlay) {
                            showOverlay = true
                            true
                        } else {
                            false
                        }
                    }
                    else -> {
                        showOverlay = true
                        false
                    }
                }
            },
    ) {
        OfeVideoSurface(
            player = exoPlayer,
            aspectRatioMode = playbackState.aspectRatioMode,
            modifier = Modifier.fillMaxSize(),
        )

        if (playbackState.isBuffering) {
            CircularProgressIndicator(
                color = Color(0xFF38BDF8),
                modifier = Modifier.align(Alignment.Center),
            )
        }

        playbackState.errorMessage?.let { error ->
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color(0xCC0F172A), RoundedCornerShape(12.dp))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(text = "Stream Error", fontWeight = FontWeight.Bold, color = Color(0xFFF87171))
                Text(text = error, color = Color(0xFFF8FAFC))
                Button(onClick = onClose) { Text("Back to Channels") }
            }
        }

        if (showOverlay) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0xE6020617)),
                        ),
                    )
                    .padding(horizontal = 40.dp, vertical = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!channel.logoUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = channel.logoUrl,
                                contentDescription = channel.name,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF1E293B)),
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                        }
                        Column {
                            Text(
                                text = "${channel.channelNumber}. ${channel.name}",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFF8FAFC),
                            )
                            Text(
                                text = channel.groupTitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFF94A3B8),
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (playbackState.videoWidth > 0 && playbackState.videoHeight > 0) {
                            TelemetryBadge("${playbackState.videoWidth}x${playbackState.videoHeight}")
                        }
                        if (playbackState.videoFrameRate > 0f) {
                            TelemetryBadge("${playbackState.videoFrameRate.toInt()} fps")
                        }
                        playbackState.videoCodec?.let { TelemetryBadge(it.uppercase()) }
                        playbackState.audioCodec?.let { TelemetryBadge(it.uppercase()) }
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
                            color = Color(0xFFF8FAFC),
                        )
                        LinearProgressIndicator(
                            progress = { progress },
                            color = Color(0xFF38BDF8),
                            trackColor = Color(0xFF334155),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp),
                        )
                        nextProgram?.let { next ->
                            Text(
                                text = "Next: ${next.title} (${formatTime(next.startEpochMs)})",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF94A3B8),
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onZapPrevious) {
                        Icon(Icons.Default.SkipPrevious, contentDescription = "Previous")
                    }
                    Button(onClick = onSeekBackward) {
                        Icon(Icons.Default.Replay10, contentDescription = "Rewind")
                    }
                    Button(onClick = onTogglePlayPause) {
                        Icon(
                            if (playbackState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Play/Pause",
                        )
                    }
                    Button(onClick = onSeekForward) {
                        Icon(Icons.Default.Forward10, contentDescription = "Forward")
                    }
                    Button(onClick = onJumpToLive) {
                        Text("LIVE")
                    }
                    Button(onClick = onZapNext) {
                        Icon(Icons.Default.SkipNext, contentDescription = "Next")
                    }
                    Button(onClick = onToggleRecord) {
                        Icon(
                            Icons.Default.FiberManualRecord,
                            contentDescription = "Record",
                            tint = if (isRecording) Color(0xFFEF4444) else Color.White,
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isRecording) "REC" else "Rec")
                    }
                    Button(onClick = onOpenMultiview) {
                        Icon(Icons.Default.GridView, contentDescription = "Multiview")
                    }
                    Button(onClick = onCycleSleepTimer) {
                        Icon(Icons.Default.Bedtime, contentDescription = "Sleep Timer")
                        playbackState.sleepTimerMinutes?.let { mins ->
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("${mins}m")
                        }
                    }
                    Button(onClick = onCycleAspectRatio) {
                        Icon(Icons.Default.AspectRatio, contentDescription = "Aspect Ratio")
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(playbackState.aspectRatioMode.label)
                    }
                    Button(onClick = { showTrackPanel = if (showTrackPanel == "audio") null else "audio" }) {
                        Icon(Icons.Default.Audiotrack, contentDescription = "Audio")
                    }
                    Button(onClick = { showTrackPanel = if (showTrackPanel == "sub") null else "sub" }) {
                        Icon(Icons.Default.Subtitles, contentDescription = "Subtitles")
                    }
                    Button(onClick = onToggleFavorite) {
                        Icon(
                            if (channel.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favorite",
                        )
                    }
                    Button(onClick = { activity?.let { ExternalPlayerLauncher.launch(it, channel) } }) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "External Player")
                    }
                    Button(onClick = onClose) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }
            }
        }

        if (showTrackPanel != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(32.dp)
                    .width(340.dp)
                    .background(Color(0xF00F172A), RoundedCornerShape(12.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = if (showTrackPanel == "audio") "Audio Tracks" else "Subtitles",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFF8FAFC),
                )
                if (showTrackPanel == "audio") {
                    if (playbackState.audioTracks.isEmpty()) {
                        Text("No alternate audio tracks detected.", color = Color(0xFF94A3B8))
                    } else {
                        playbackState.audioTracks.forEach { track ->
                            Button(
                                onClick = {
                                    onSelectAudio(track)
                                    showTrackPanel = null
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(if (track.isSelected) "✓ ${track.label}" else track.label)
                            }
                        }
                    }
                } else {
                    Button(
                        onClick = {
                            onSelectSubtitle(null)
                            showTrackPanel = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Off")
                    }
                    playbackState.subtitleTracks.forEach { track ->
                        Button(
                            onClick = {
                                onSelectSubtitle(track)
                                showTrackPanel = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (track.isSelected) "✓ ${track.label}" else track.label)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TelemetryBadge(label: String) {
    Box(
        modifier = Modifier
            .background(Color(0xFF1E293B), RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = Color(0xFF38BDF8))
    }
}

private fun formatTime(epochMs: Long): String {
    val formatter = SimpleDateFormat("HH:mm", Locale.getDefault())
    return formatter.format(Date(epochMs))
}
