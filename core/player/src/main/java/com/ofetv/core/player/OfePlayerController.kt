package com.ofetv.core.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.ofetv.core.data.analytics.CrashReporter
import com.ofetv.core.data.analytics.PerformanceHandle
import com.ofetv.core.data.preferences.BufferProfile
import com.ofetv.core.data.preferences.DecoderMode
import com.ofetv.core.data.preferences.VideoQualityCap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

enum class AspectRatioMode(val label: String) {
    FIT("Fit"),
    FILL("Fill"),
    ZOOM("Zoom"),
}

data class TrackOption(
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val language: String?,
    val isSelected: Boolean,
)

data class PlaybackUiState(
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val errorMessage: String? = null,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val videoFrameRate: Float = 0f,
    val videoCodec: String? = null,
    val audioCodec: String? = null,
    val aspectRatioMode: AspectRatioMode = AspectRatioMode.FIT,
    val sleepTimerMinutes: Int? = null,
    val videoTracks: List<TrackOption> = emptyList(),
    val videoQualityCap: VideoQualityCap = VideoQualityCap.AUTO,
    val isManualVideoQuality: Boolean = false,
    val audioTracks: List<TrackOption> = emptyList(),
    val subtitleTracks: List<TrackOption> = emptyList(),
)

/**
 * Stateful wrapper around Media3 ExoPlayer exposing telemetry, track selection,
 * aspect ratio control, and error handling for both TV and mobile surfaces.
 */
@OptIn(UnstableApi::class)
@Singleton
class OfePlayerController @Inject constructor(
    private val playerFactory: PlayerFactory,
    private val crashReporter: CrashReporter,
) {
    private var _exoPlayer: ExoPlayer? = null
    val exoPlayer: ExoPlayer?
        get() = _exoPlayer

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private var currentUserAgent: String = PlayerFactory.DEFAULT_USER_AGENT
    private var currentReferrer: String? = null
    private var currentDecoderMode: DecoderMode = DecoderMode.AUTO
    private var currentBufferProfile: BufferProfile = BufferProfile.BALANCED
    private var currentVideoQualityCap: VideoQualityCap = VideoQualityCap.AUTO
    private var sleepTimerJob: Job? = null
    private var activeTuneSpan: PerformanceHandle? = null

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) {
                activeTuneSpan?.finish(ok = true)
                activeTuneSpan = null
            }
            _state.update {
                it.copy(
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    errorMessage = if (playbackState == Player.STATE_READY) null else it.errorMessage,
                )
            }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            _state.update {
                it.copy(videoWidth = videoSize.width, videoHeight = videoSize.height)
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            val videoList = mutableListOf<Pair<Int, TrackOption>>()
            val audioList = mutableListOf<TrackOption>()
            val subtitleList = mutableListOf<TrackOption>()
            var videoCodec: String? = null
            var videoFps = 0f
            var audioCodec: String? = null

            tracks.groups.forEachIndexed { groupIdx, group ->
                when (group.type) {
                    C.TRACK_TYPE_VIDEO -> {
                        for (i in 0 until group.length) {
                            val fmt = group.getTrackFormat(i)
                            val selected = group.isTrackSelected(i)
                            if (selected) {
                                videoCodec = fmt.codecs ?: fmt.sampleMimeType?.substringAfter("/")
                                if (fmt.frameRate > 0f) videoFps = fmt.frameRate
                            }
                            if (group.isTrackSupported(i)) {
                                val res = when {
                                    fmt.height > 0 -> "${fmt.height}p"
                                    fmt.width > 0 -> "${fmt.width}w"
                                    else -> "Video ${i + 1}"
                                }
                                val bitrateLabel = when {
                                    fmt.bitrate >= 1_000_000 -> "%.1f Mbps".format(fmt.bitrate / 1_000_000f)
                                    fmt.bitrate > 0 -> "${fmt.bitrate / 1_000} kbps"
                                    else -> null
                                }
                                val fpsLabel = if (fmt.frameRate >= 45f) "${fmt.frameRate.toInt()}fps" else null
                                val label = listOfNotNull(res, bitrateLabel, fpsLabel).joinToString(" • ")
                                val sortKey = (fmt.height.coerceAtLeast(0) * 10_000) + (fmt.bitrate.coerceAtLeast(0) / 10_000)
                                videoList += sortKey to TrackOption(groupIdx, i, label, null, selected)
                            }
                        }
                    }
                    C.TRACK_TYPE_AUDIO -> {
                        for (i in 0 until group.length) {
                            val fmt = group.getTrackFormat(i)
                            val selected = group.isTrackSelected(i)
                            if (selected) {
                                audioCodec = fmt.codecs ?: fmt.sampleMimeType?.substringAfter("/")
                            }
                            val lang = fmt.language?.uppercase() ?: "UND"
                            val ch = if (fmt.channelCount > 0) "${fmt.channelCount}ch" else ""
                            val label = listOfNotNull(fmt.label, lang, ch.ifEmpty { null }).joinToString(" • ")
                            audioList += TrackOption(groupIdx, i, label, fmt.language, selected)
                        }
                    }
                    C.TRACK_TYPE_TEXT -> {
                        for (i in 0 until group.length) {
                            val fmt = group.getTrackFormat(i)
                            val lang = fmt.language?.uppercase() ?: "SUB"
                            val label = listOfNotNull(fmt.label, lang).joinToString(" • ")
                            subtitleList += TrackOption(groupIdx, i, label, fmt.language, group.isTrackSelected(i))
                        }
                    }
                }
            }

            _state.update {
                it.copy(
                    videoCodec = videoCodec ?: it.videoCodec,
                    videoFrameRate = if (videoFps > 0f) videoFps else it.videoFrameRate,
                    audioCodec = audioCodec ?: it.audioCodec,
                    videoTracks = videoList.sortedByDescending { pair -> pair.first }.map { pair -> pair.second },
                    audioTracks = audioList,
                    subtitleTracks = subtitleList,
                )
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            activeTuneSpan?.setTag("error_code", error.errorCodeName)
            activeTuneSpan?.finish(ok = false)
            activeTuneSpan = null
            crashReporter.recordException(
                throwable = error,
                category = "playback_error",
                extras = mapOf(
                    "error_code" to error.errorCodeName,
                    "decoder_mode" to currentDecoderMode.name,
                    "buffer_profile" to currentBufferProfile.name,
                ),
            )
            _state.update {
                it.copy(
                    isBuffering = false,
                    isPlaying = false,
                    errorMessage = error.localizedMessage ?: "Playback error (${error.errorCodeName})",
                )
            }
        }
    }

    fun playStream(
        streamUrl: String,
        userAgent: String? = null,
        referrer: String? = null,
        startPositionMs: Long = 0L,
        decoderMode: DecoderMode = DecoderMode.AUTO,
        bufferProfile: BufferProfile = BufferProfile.BALANCED,
        videoQualityCap: VideoQualityCap = currentVideoQualityCap,
        title: String? = null,
        subtitle: String? = null,
    ): ExoPlayer {
        val targetAgent = userAgent?.ifBlank { null } ?: PlayerFactory.DEFAULT_USER_AGENT
        val targetRef = referrer?.ifBlank { null }

        if (_exoPlayer == null ||
            targetAgent != currentUserAgent ||
            targetRef != currentReferrer ||
            decoderMode != currentDecoderMode ||
            bufferProfile != currentBufferProfile
        ) {
            release()
            currentUserAgent = targetAgent
            currentReferrer = targetRef
            currentDecoderMode = decoderMode
            currentBufferProfile = bufferProfile
            _exoPlayer = playerFactory.createPlayer(
                userAgent = targetAgent,
                referrer = targetRef,
                decoderMode = decoderMode,
                bufferProfile = bufferProfile,
            ).also {
                it.addListener(listener)
            }
        }

        val player = _exoPlayer!!
        applyVideoQualityCap(videoQualityCap)
        activeTuneSpan?.finish(ok = true)
        activeTuneSpan = crashReporter.startTransaction("stream.tune", "media.playback").apply {
            setTag("decoder_mode", decoderMode.name)
            setTag("buffer_profile", bufferProfile.name)
        }
        crashReporter.addBreadcrumb(
            category = "playback",
            message = "Starting stream playback",
            data = mapOf("decoder_mode" to decoderMode.name, "buffer_profile" to bufferProfile.name),
        )
        _state.update {
            it.copy(
                isBuffering = true,
                errorMessage = null,
                videoWidth = 0,
                videoHeight = 0,
                videoFrameRate = 0f,
                videoCodec = null,
                audioCodec = null,
                videoTracks = emptyList(),
                audioTracks = emptyList(),
                subtitleTracks = emptyList(),
                isManualVideoQuality = false,
            )
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .build()
        val mediaItem = MediaItem.Builder()
            .setUri(streamUrl)
            .setMediaMetadata(metadata)
            .build()
        player.setMediaItem(mediaItem)
        player.prepare()
        if (startPositionMs > 5_000L) {
            player.seekTo(startPositionMs)
        }
        player.playWhenReady = true
        return player
    }

    fun currentPositionMs(): Long = _exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: 0L

    fun durationMs(): Long = _exoPlayer?.duration?.coerceAtLeast(0L) ?: 0L

    fun cycleSleepTimer(scope: CoroutineScope, onExpired: () -> Unit): Int? {
        val presets = listOf(null, 15, 30, 60, 90, 120)
        val currentIdx = presets.indexOf(_state.value.sleepTimerMinutes).coerceAtLeast(0)
        val nextMinutes = presets[(currentIdx + 1) % presets.size]

        sleepTimerJob?.cancel()
        sleepTimerJob = null
        _state.update { it.copy(sleepTimerMinutes = nextMinutes) }

        if (nextMinutes != null) {
            sleepTimerJob = scope.launch {
                delay(nextMinutes * 60_000L)
                _exoPlayer?.pause()
                _state.update { it.copy(sleepTimerMinutes = null) }
                onExpired()
            }
        }
        return nextMinutes
    }

    fun togglePlayPause() {
        val player = _exoPlayer ?: return
        if (player.isPlaying) player.pause() else player.play()
    }

    fun play() {
        _exoPlayer?.play()
    }

    fun pause() {
        _exoPlayer?.pause()
    }

    fun setAspectRatioMode(mode: AspectRatioMode) {
        _state.update { it.copy(aspectRatioMode = mode) }
    }

    fun seekRelativeMs(deltaMs: Long) {
        val player = _exoPlayer ?: return
        val target = (player.currentPosition + deltaMs).coerceAtLeast(0L)
        player.seekTo(target)
    }

    fun jumpToLiveEdge() {
        val player = _exoPlayer ?: return
        player.seekToDefaultPosition()
        player.playWhenReady = true
    }

    fun cycleAspectRatio(): AspectRatioMode {
        val modes = AspectRatioMode.entries
        val next = modes[(_state.value.aspectRatioMode.ordinal + 1) % modes.size]
        _state.update { it.copy(aspectRatioMode = next) }
        return next
    }

    fun selectVideoQualityCap(cap: VideoQualityCap) {
        applyVideoQualityCap(cap)
    }

    private fun applyVideoQualityCap(cap: VideoQualityCap) {
        currentVideoQualityCap = cap
        _state.update { it.copy(videoQualityCap = cap, isManualVideoQuality = false) }
        val player = _exoPlayer ?: return
        val builder = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        if (cap == VideoQualityCap.AUTO) {
            builder.clearVideoSizeConstraints()
                .setMaxVideoBitrate(Int.MAX_VALUE)
        } else {
            builder.setMaxVideoSize(cap.maxWidth, cap.maxHeight)
                .setMaxVideoBitrate(cap.maxBitrateBps)
        }
        player.trackSelectionParameters = builder.build()
    }

    fun selectVideoTrack(option: TrackOption?) {
        val player = _exoPlayer ?: return
        if (option == null) {
            applyVideoQualityCap(currentVideoQualityCap)
            return
        }
        val group = player.currentTracks.groups.getOrNull(option.groupIndex) ?: return
        val params = player.trackSelectionParameters.buildUpon()
            .clearVideoSizeConstraints()
            .setMaxVideoBitrate(Int.MAX_VALUE)
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
            .build()
        player.trackSelectionParameters = params
        _state.update { it.copy(isManualVideoQuality = true) }
    }

    fun selectAudioTrack(option: TrackOption) {
        val player = _exoPlayer ?: return
        val group = player.currentTracks.groups.getOrNull(option.groupIndex) ?: return
        val params = player.trackSelectionParameters.buildUpon()
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
            .build()
        player.trackSelectionParameters = params
    }

    fun selectSubtitleTrack(option: TrackOption?) {
        val player = _exoPlayer ?: return
        val builder = player.trackSelectionParameters.buildUpon()
        if (option == null) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        } else {
            val group = player.currentTracks.groups.getOrNull(option.groupIndex) ?: return
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            builder.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
        }
        player.trackSelectionParameters = builder.build()
    }

    fun release() {
        activeTuneSpan?.finish(ok = true)
        activeTuneSpan = null
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        _state.update { it.copy(sleepTimerMinutes = null) }
        _exoPlayer?.removeListener(listener)
        _exoPlayer?.release()
        _exoPlayer = null
    }
}
