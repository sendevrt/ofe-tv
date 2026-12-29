package com.ofetv.desktop.player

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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import uk.co.caprica.vlcj.factory.discovery.NativeDiscovery
import uk.co.caprica.vlcj.player.component.CallbackMediaPlayerComponent
import java.awt.Desktop
import java.net.URI

object DesktopVlcSupport {
    val isLibVlcAvailable: Boolean by lazy {
        runCatching { NativeDiscovery().discover() }.getOrDefault(false)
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

@Composable
fun DesktopVideoSurface(
    streamUrl: String,
    isPlaying: Boolean,
    volumePercent: Int,
    muted: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!DesktopVlcSupport.isLibVlcAvailable) {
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
                    text = "Install free VLC Media Player for embedded playback, or open this stream externally.",
                    color = Color(0xFFCBD5E1),
                )
                Button(onClick = { DesktopVlcSupport.openExternally(streamUrl) }) {
                    Text("Open Stream Externally")
                }
            }
        }
        return
    }

    val mediaPlayerComponent = remember {
        runCatching { CallbackMediaPlayerComponent() }.getOrNull()
    }

    if (mediaPlayerComponent == null) {
        Box(
            modifier = modifier.background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            Button(onClick = { DesktopVlcSupport.openExternally(streamUrl) }) {
                Text("Open Stream in External Player")
            }
        }
        return
    }

    LaunchedEffect(streamUrl) {
        mediaPlayerComponent.mediaPlayer().media().play(streamUrl)
    }

    LaunchedEffect(isPlaying) {
        val mp = mediaPlayerComponent.mediaPlayer()
        if (isPlaying) mp.controls().play() else mp.controls().pause()
    }

    LaunchedEffect(volumePercent, muted) {
        val mp = mediaPlayerComponent.mediaPlayer()
        mp.audio().setMute(muted)
        mp.audio().setVolume(volumePercent.coerceIn(0, 100))
    }

    DisposableEffect(mediaPlayerComponent) {
        onDispose {
            runCatching {
                mediaPlayerComponent.mediaPlayer().controls().stop()
                mediaPlayerComponent.release()
            }
        }
    }

    SwingPanel(
        background = Color.Black,
        modifier = modifier.fillMaxSize(),
        factory = { mediaPlayerComponent },
    )
}
