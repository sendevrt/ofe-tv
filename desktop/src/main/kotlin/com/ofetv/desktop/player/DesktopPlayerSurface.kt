package com.ofetv.desktop.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ofetv.desktop.data.DesktopSentry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.factory.discovery.NativeDiscovery
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import uk.co.caprica.vlcj.player.embedded.EmbeddedMediaPlayer
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.BufferFormat
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.BufferFormatCallbackAdapter
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.RenderCallback
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.format.RV32BufferFormat
import uk.co.caprica.vlcj.player.renderer.RendererItem
import java.awt.Desktop
import java.net.URI
import java.nio.ByteBuffer
import kotlin.math.roundToInt

enum class DesktopAspectMode(val label: String) {
    FIT("Fit"),
    FILL("Fill"),
    ZOOM("Zoom"),
}

data class DesktopPlaybackState(
    val currentUrl: String? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val errorMessage: String? = null,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val volumePercent: Int = 80,
    val isMuted: Boolean = false,
    val aspectMode: DesktopAspectMode = DesktopAspectMode.FIT,
)

object DesktopVlcSupport {
    val isLibVlcAvailable: Boolean by lazy {
        val ok = runCatching { NativeDiscovery().discover() }.getOrDefault(false)
        DesktopSentry.setTag("libvlc_available", ok.toString())
        ok
    }

    /** Shared libVLC factory reused by main player and multiview tiles. */
    val sharedFactory: MediaPlayerFactory? by lazy {
        if (!isLibVlcAvailable) return@lazy null
        runCatching {
            MediaPlayerFactory("--no-video-title-show", "--quiet")
        }.getOrNull()
    }

    fun openExternally(streamUrl: String) {
        runCatching {
            val os = System.getProperty("os.name").lowercase()
            when {
                os.contains("mac") -> {
                    val vlcBin = "/Applications/VLC.app/Contents/MacOS/VLC"
                    if (java.io.File(vlcBin).exists()) {
                        ProcessBuilder(vlcBin, streamUrl).start()
                    } else {
                        ProcessBuilder("open", streamUrl).start()
                    }
                }
                os.contains("win") -> {
                    ProcessBuilder("cmd", "/c", "start", "", streamUrl).start()
                }
                else -> {
                    if (Desktop.isDesktopSupported()) {
                        Desktop.getDesktop().browse(URI(streamUrl))
                    }
                }
            }
        }
    }
}

/**
 * Pure-Compose video player controller backed by libVLC's [CallbackVideoSurface].
 * Renders decoded frames directly into Compose Skia [ImageBitmap]s instead of a SwingPanel,
 * completely eliminating Swing/AWT z-order occlusion, mouse-event interception, and focus theft
 * across macOS and Windows.
 */
class DesktopPlayerController(
    private val factoryProvider: () -> MediaPlayerFactory? = { DesktopVlcSupport.sharedFactory },
) {
    constructor(factory: MediaPlayerFactory?) : this({ factory })

    private val _state = MutableStateFlow(DesktopPlaybackState())
    val state: StateFlow<DesktopPlaybackState> = _state.asStateFlow()

    private val _currentFrame = MutableStateFlow<ImageBitmap?>(null)
    val currentFrame: StateFlow<ImageBitmap?> = _currentFrame.asStateFlow()

    private var mediaPlayer: EmbeddedMediaPlayer? = null
    private var released = false

    private val eventListener = object : MediaPlayerEventAdapter() {
        override fun playing(mediaPlayer: MediaPlayer) {
            _state.update { it.copy(isPlaying = true, isBuffering = false, errorMessage = null) }
            applyAudioState()
        }

        override fun paused(mediaPlayer: MediaPlayer) {
            _state.update { it.copy(isPlaying = false, isBuffering = false) }
        }

        override fun stopped(mediaPlayer: MediaPlayer) {
            _state.update { it.copy(isPlaying = false, isBuffering = false) }
        }

        override fun buffering(mediaPlayer: MediaPlayer, newCache: Float) {
            _state.update { it.copy(isBuffering = newCache < 99.5f) }
        }

        override fun error(mediaPlayer: MediaPlayer) {
            DesktopSentry.captureMessage(
                message = "Desktop libVLC playback error",
                category = "playback_error",
                extras = mapOf("aspect_mode" to _state.value.aspectMode.name),
            )
            _state.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = "Stream failed to play. Try Retry, Next Channel, or Open Externally.",
                )
            }
        }
    }

    private fun ensurePlayer(): EmbeddedMediaPlayer? {
        if (released) return null
        mediaPlayer?.let { return it }
        val f = factoryProvider() ?: return null

        val player = runCatching { f.mediaPlayers().newEmbeddedMediaPlayer() }.getOrNull() ?: return null
        val bufferCallback = object : BufferFormatCallbackAdapter() {
            override fun getBufferFormat(sourceWidth: Int, sourceHeight: Int): BufferFormat {
                val w = sourceWidth.coerceAtLeast(16)
                val h = sourceHeight.coerceAtLeast(16)
                _state.update { it.copy(videoWidth = w, videoHeight = h) }
                return RV32BufferFormat(w, h)
            }
        }
        val renderCallback = RenderCallback { _, nativeBuffers: Array<ByteBuffer>, bufferFormat: BufferFormat ->
            val buf = nativeBuffers.firstOrNull() ?: return@RenderCallback
            val w = bufferFormat.width
            val h = bufferFormat.height
            if (w <= 0 || h <= 0) return@RenderCallback
            val expectedBytes = w * h * 4
            if (buf.remaining() < expectedBytes) return@RenderCallback
            val pixels = ByteArray(expectedBytes)
            buf.duplicate().get(pixels, 0, expectedBytes)
            val skiaImage = Image.makeRaster(
                ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.OPAQUE),
                pixels,
                w * 4,
            )
            _currentFrame.value = skiaImage.toComposeImageBitmap()
        }

        player.videoSurface().set(
            f.videoSurfaces().newVideoSurface(bufferCallback, renderCallback, true),
        )
        player.events().addMediaPlayerEventListener(eventListener)
        mediaPlayer = player
        return player
    }

    private var lastUserAgent: String? = null
    private var lastReferrer: String? = null
    private var lastMaxVideoWidth: Int = 0
    private var lastMaxVideoHeight: Int = 0
    private var lastNetworkCachingMs: Int = 1500

    fun play(
        streamUrl: String,
        userAgent: String? = null,
        referrer: String? = null,
        maxVideoWidth: Int = lastMaxVideoWidth,
        maxVideoHeight: Int = lastMaxVideoHeight,
        networkCachingMs: Int = lastNetworkCachingMs,
    ) {
        lastUserAgent = userAgent
        lastReferrer = referrer
        lastMaxVideoWidth = maxVideoWidth
        lastMaxVideoHeight = maxVideoHeight
        lastNetworkCachingMs = networkCachingMs.coerceIn(300, 10_000)

        _state.update {
            it.copy(
                currentUrl = streamUrl,
                isBuffering = true,
                errorMessage = null,
            )
        }
        val mp = ensurePlayer() ?: return
        val options = buildList {
            userAgent?.ifBlank { null }?.let { add(":http-user-agent=$it") }
            referrer?.ifBlank { null }?.let { add(":http-referrer=$it") }
            add(":network-caching=$lastNetworkCachingMs")
            if (maxVideoHeight > 0) {
                add(":adaptive-maxheight=$maxVideoHeight")
                if (maxVideoWidth > 0) {
                    add(":adaptive-maxwidth=$maxVideoWidth")
                }
                if (maxVideoHeight <= 480) {
                    add(":adaptive-logic=lowest")
                }
            }
        }.toTypedArray()
        runCatching {
            mp.media().play(streamUrl, *options)
            applyAudioState()
        }.onFailure { err ->
            _state.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = err.message ?: "Failed to start playback",
                )
            }
        }
    }

    fun retry() {
        val url = _state.value.currentUrl ?: return
        play(
            streamUrl = url,
            userAgent = lastUserAgent,
            referrer = lastReferrer,
            maxVideoWidth = lastMaxVideoWidth,
            maxVideoHeight = lastMaxVideoHeight,
            networkCachingMs = lastNetworkCachingMs,
        )
    }

    fun togglePlayPause() {
        val mp = mediaPlayer ?: return
        if (_state.value.isPlaying) {
            runCatching { mp.controls().pause() }
        } else {
            runCatching { mp.controls().play() }
        }
    }

    fun setVolume(percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        _state.update { it.copy(volumePercent = clamped, isMuted = if (clamped > 0 && it.isMuted) false else it.isMuted) }
        applyAudioState()
    }

    fun adjustVolume(delta: Int) {
        setVolume(_state.value.volumePercent + delta)
    }

    fun toggleMute() {
        _state.update { it.copy(isMuted = !it.isMuted) }
        applyAudioState()
    }

    fun setMuted(muted: Boolean) {
        _state.update { it.copy(isMuted = muted) }
        applyAudioState()
    }

    fun cycleAspectMode(): DesktopAspectMode {
        val modes = DesktopAspectMode.entries
        val next = modes[(_state.value.aspectMode.ordinal + 1) % modes.size]
        _state.update { it.copy(aspectMode = next) }
        return next
    }

    fun setRenderer(rendererItem: RendererItem?) {
        val mp = ensurePlayer() ?: return
        runCatching {
            mp.setRenderer(rendererItem)
            _state.value.currentUrl?.let { url ->
                mp.media().play(url)
            }
        }
    }

    fun stop() {
        runCatching { mediaPlayer?.controls()?.stop() }
        _currentFrame.value = null
        _state.update { it.copy(currentUrl = null, isPlaying = false, isBuffering = false, errorMessage = null) }
    }

    fun release() {
        released = true
        runCatching {
            mediaPlayer?.events()?.removeMediaPlayerEventListener(eventListener)
            mediaPlayer?.controls()?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        _currentFrame.value = null
    }

    private fun applyAudioState() {
        val mp = mediaPlayer ?: return
        val s = _state.value
        runCatching {
            mp.audio().setMute(s.isMuted)
            mp.audio().setVolume(s.volumePercent)
        }
    }
}

/**
 * Pure Compose Canvas video surface. Renders frames from [DesktopPlayerController]
 * with proper FIT / FILL / ZOOM scaling so overlays, mouse events, and keyboard focus
 * work seamlessly above the video.
 */
@Composable
fun DesktopVideoCanvas(
    controller: DesktopPlayerController,
    streamUrl: String,
    modifier: Modifier = Modifier,
) {
    if (!DesktopVlcSupport.isLibVlcAvailable || DesktopVlcSupport.sharedFactory == null) {
        Box(
            modifier = modifier
                .background(Color.Black)
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Embedded Playback Requires VLC (libVLC)",
                    color = Color(0xFFF59E0B),
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Install free VLC Media Player for native embedded playback, or open this stream externally.",
                    color = Color(0xFFCBD5E1),
                )
                Button(onClick = { DesktopVlcSupport.openExternally(streamUrl) }) {
                    Text("Open Stream Externally")
                }
            }
        }
        return
    }

    val frame by controller.currentFrame.collectAsState()
    val state by controller.state.collectAsState()

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        val img = frame ?: return@Canvas
        val canvasW = size.width
        val canvasH = size.height
        val imgW = img.width.toFloat().coerceAtLeast(1f)
        val imgH = img.height.toFloat().coerceAtLeast(1f)

        val (dstW, dstH) = when (state.aspectMode) {
            DesktopAspectMode.FILL -> canvasW to canvasH
            DesktopAspectMode.FIT -> {
                val scale = minOf(canvasW / imgW, canvasH / imgH)
                (imgW * scale) to (imgH * scale)
            }
            DesktopAspectMode.ZOOM -> {
                val scale = maxOf(canvasW / imgW, canvasH / imgH)
                (imgW * scale) to (imgH * scale)
            }
        }

        val offsetX = ((canvasW - dstW) / 2f).roundToInt()
        val offsetY = ((canvasH - dstH) / 2f).roundToInt()
        drawImage(
            image = img,
            dstOffset = IntOffset(offsetX, offsetY),
            dstSize = IntSize(dstW.roundToInt().coerceAtLeast(1), dstH.roundToInt().coerceAtLeast(1)),
        )
    }
}

/**
 * Self-contained pure-Compose video tile for Desktop Multiview using the shared libVLC factory.
 */
@Composable
fun DesktopMultiviewVideoSurface(
    streamUrl: String,
    volumePercent: Int,
    muted: Boolean,
    modifier: Modifier = Modifier,
) {
    val tileController = remember { DesktopPlayerController() }

    LaunchedEffect(streamUrl) {
        tileController.play(streamUrl)
    }
    LaunchedEffect(volumePercent, muted) {
        tileController.setVolume(volumePercent)
        tileController.setMuted(muted)
    }
    DisposableEffect(tileController) {
        onDispose { tileController.release() }
    }

    DesktopVideoCanvas(
        controller = tileController,
        streamUrl = streamUrl,
        modifier = modifier,
    )
}
