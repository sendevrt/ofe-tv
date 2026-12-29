package com.ofetv.feature.mobile

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.util.Rational
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.exoplayer.ExoPlayer
import com.ofetv.core.data.model.Channel
import com.ofetv.core.data.model.EpgProgram
import com.ofetv.core.player.ExternalPlayerLauncher
import com.ofetv.core.player.OfeVideoSurface
import com.ofetv.core.player.PlaybackUiState
import com.ofetv.core.player.TrackOption
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MobilePlayerScreen(
    channel: Channel,
    exoPlayer: ExoPlayer?,
    playbackState: PlaybackUiState,
    epgPrograms: List<EpgProgram>,
    isRecording: Boolean,
    onZapPrevious: () -> Unit,
    onZapNext: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekBackward: () -> Unit,
    onSeekForward: () -> Unit,
    onToggleRecord: () -> Unit,
    onCastChannel: () -> Unit,
    onCycleSleepTimer: () -> Unit,
    onCycleAspectRatio: () -> Unit,
    onToggleFavorite: () -> Unit,
    onSelectAudio: (TrackOption) -> Unit,
    onSelectSubtitle: (TrackOption?) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    var trackDialogMode by remember { mutableStateOf<String?>(null) }
    var gestureHudText by remember { mutableStateOf<String?>(null) }

    val now = System.currentTimeMillis()
    val currentProgram = epgPrograms.firstOrNull { now in it.startEpochMs..it.endEpochMs }
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Text(
                        text = channel.name,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    IconButton(onClick = onCastChannel) {
                        Icon(Icons.Default.Cast, contentDescription = "Cast to Chromecast")
                    }
                    IconButton(onClick = { ExternalPlayerLauncher.launch(context, channel) }) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open in External Player")
                    }
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            if (channel.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (channel.isFavorite) MaterialTheme.colorScheme.primary else Color.White,
                        )
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        IconButton(
                            onClick = {
                                val activity = context as? Activity ?: return@IconButton
                                val params = PictureInPictureParams.Builder()
                                    .setAspectRatio(Rational(16, 9))
                                    .build()
                                activity.enterPictureInPictureMode(params)
                            },
                        ) {
                            Icon(Icons.Default.PictureInPictureAlt, contentDescription = "PiP")
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(Color.Black)
                    .pointerInput(Unit) {
                        var isLeftSide = true
                        detectVerticalDragGestures(
                            onDragStart = { offset ->
                                isLeftSide = offset.x < size.width / 2f
                            },
                            onDragEnd = { gestureHudText = null },
                            onDragCancel = { gestureHudText = null },
                            onVerticalDrag = { _, dragAmount ->
                                val delta = -dragAmount / size.height.coerceAtLeast(1)
                                if (isLeftSide) {
                                    val activity = context as? Activity
                                    val window = activity?.window
                                    if (window != null) {
                                        val attrs = window.attributes
                                        val current = if (attrs.screenBrightness < 0f) 0.5f else attrs.screenBrightness
                                        val next = (current + delta).coerceIn(0.05f, 1f)
                                        attrs.screenBrightness = next
                                        window.attributes = attrs
                                        gestureHudText = "Brightness ${(next * 100).toInt()}%"
                                    }
                                } else {
                                    val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                                    if (audio != null) {
                                        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                        val cur = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                                        val step = if (delta > 0.03f) 1 else if (delta < -0.03f) -1 else 0
                                        if (step != 0) {
                                            val next = (cur + step).coerceIn(0, max)
                                            audio.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
                                            gestureHudText = "Volume ${(next * 100) / max}%"
                                        }
                                    }
                                }
                            },
                        )
                    },
            ) {
                OfeVideoSurface(
                    player = exoPlayer,
                    aspectRatioMode = playbackState.aspectRatioMode,
                    modifier = Modifier.fillMaxSize(),
                )
                gestureHudText?.let { hud ->
                    Text(
                        text = hud,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 14.dp)
                            .background(Color(0xCC0F172A), RoundedCornerShape(16.dp))
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
                if (playbackState.isBuffering) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
                playbackState.errorMessage?.let { error ->
                    Text(
                        text = error,
                        color = Color(0xFFF87171),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .background(Color(0xCC0F172A), RoundedCornerShape(8.dp))
                            .padding(12.dp),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0F172A))
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onZapPrevious) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "Previous")
                }
                IconButton(onClick = onSeekBackward) {
                    Icon(Icons.Default.Replay10, contentDescription = "Rewind")
                }
                IconButton(onClick = onTogglePlayPause) {
                    Icon(
                        if (playbackState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = "Play/Pause",
                    )
                }
                IconButton(onClick = onSeekForward) {
                    Icon(Icons.Default.Forward10, contentDescription = "Forward")
                }
                IconButton(onClick = onZapNext) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Next")
                }
                IconButton(onClick = onToggleRecord) {
                    Icon(
                        Icons.Default.FiberManualRecord,
                        contentDescription = "Record",
                        tint = if (isRecording) Color(0xFFEF4444) else Color.White,
                    )
                }
                IconButton(onClick = onCycleSleepTimer) {
                    Icon(
                        Icons.Default.Bedtime,
                        contentDescription = "Sleep Timer",
                        tint = if (playbackState.sleepTimerMinutes != null) MaterialTheme.colorScheme.primary else Color.White,
                    )
                }
                IconButton(onClick = onCycleAspectRatio) {
                    Icon(Icons.Default.AspectRatio, contentDescription = "Aspect Ratio")
                }
                IconButton(onClick = { trackDialogMode = "audio" }) {
                    Icon(Icons.Default.Audiotrack, contentDescription = "Audio Tracks")
                }
                IconButton(onClick = { trackDialogMode = "sub" }) {
                    Icon(Icons.Default.Subtitles, contentDescription = "Subtitles")
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "${channel.channelNumber}. ${channel.name}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = buildString {
                        append(channel.groupTitle)
                        if (playbackState.videoWidth > 0 && playbackState.videoHeight > 0) {
                            append(" • ${playbackState.videoWidth}x${playbackState.videoHeight}")
                        }
                        if (playbackState.videoFrameRate > 0f) {
                            append(" • ${playbackState.videoFrameRate.toInt()} fps")
                        }
                        append(" • ${playbackState.aspectRatioMode.label}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )

                currentProgram?.let { program ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Now: ${program.title}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "${timeFormat.format(Date(program.startEpochMs))} - ${timeFormat.format(Date(program.endEpochMs))}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF94A3B8),
                    )
                    program.description?.let { desc ->
                        Text(
                            text = desc,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFCBD5E1),
                        )
                    }
                }
            }
        }
    }

    if (trackDialogMode != null) {
        AlertDialog(
            onDismissRequest = { trackDialogMode = null },
            title = { Text(if (trackDialogMode == "audio") "Audio Tracks" else "Subtitles") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (trackDialogMode == "audio") {
                        if (playbackState.audioTracks.isEmpty()) {
                            Text("No alternate audio tracks detected.")
                        } else {
                            playbackState.audioTracks.forEach { track ->
                                Text(
                                    text = if (track.isSelected) "✓ ${track.label}" else track.label,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onSelectAudio(track)
                                            trackDialogMode = null
                                        }
                                        .padding(vertical = 8.dp),
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "Off",
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectSubtitle(null)
                                    trackDialogMode = null
                                }
                                .padding(vertical = 8.dp),
                        )
                        playbackState.subtitleTracks.forEach { track ->
                            Text(
                                text = if (track.isSelected) "✓ ${track.label}" else track.label,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectSubtitle(track)
                                        trackDialogMode = null
                                    }
                                    .padding(vertical = 8.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { trackDialogMode = null }) { Text("Close") }
            },
        )
    }
}
