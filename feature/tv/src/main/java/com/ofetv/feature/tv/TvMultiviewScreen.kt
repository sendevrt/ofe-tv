package com.ofetv.feature.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.ofetv.core.data.model.Channel
import com.ofetv.core.player.AspectRatioMode
import com.ofetv.core.player.MultiviewSlot
import com.ofetv.core.player.MultiviewUiState
import com.ofetv.core.player.OfeVideoSurface

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvMultiviewScreen(
    multiviewState: MultiviewUiState,
    availableChannels: List<Channel>,
    onAddChannel: (Channel) -> Unit,
    onFocusAudio: (Int) -> Unit,
    onExpandFullscreen: (Channel) -> Unit,
    onRemoveSlot: (Int) -> Unit,
    onCloseMultiview: () -> Unit,
) {
    BackHandler(enabled = true) {
        onCloseMultiview()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF020617))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Multiview (${multiviewState.slots.size}/${multiviewState.maxSlots})",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFF8FAFC),
            )
            Button(onClick = onCloseMultiview) {
                Icon(Icons.Default.Close, contentDescription = "Exit Multiview")
                Text(" Exit Multiview")
            }
        }

        if (multiviewState.slots.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Select up to 4 channels below to watch simultaneously.",
                    color = Color(0xFF94A3B8),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        } else {
            val topRow = multiviewState.slots.take(2)
            val bottomRow = multiviewState.slots.drop(2)

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    topRow.forEach { slot ->
                        MultiviewTile(
                            slot = slot,
                            isAudioFocused = slot.index == multiviewState.activeAudioSlotIndex,
                            onFocusAudio = { onFocusAudio(slot.index) },
                            onExpandFullscreen = { onExpandFullscreen(slot.channel) },
                            onRemove = { onRemoveSlot(slot.index) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize(),
                        )
                    }
                }
                if (bottomRow.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        bottomRow.forEach { slot ->
                            MultiviewTile(
                                slot = slot,
                                isAudioFocused = slot.index == multiviewState.activeAudioSlotIndex,
                                onFocusAudio = { onFocusAudio(slot.index) },
                                onExpandFullscreen = { onExpandFullscreen(slot.channel) },
                                onRemove = { onRemoveSlot(slot.index) },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }

        if (availableChannels.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(availableChannels.take(30), key = { it.id }) { channel ->
                    Button(onClick = { onAddChannel(channel) }) {
                        Text("+ ${channel.name}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun MultiviewTile(
    slot: MultiviewSlot,
    isAudioFocused: Boolean,
    onFocusAudio: () -> Unit,
    onExpandFullscreen: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val borderColor = if (isAudioFocused) Color(0xFF38BDF8) else Color(0xFF1E293B)

    Box(
        modifier = modifier
            .background(Color.Black, RoundedCornerShape(10.dp))
            .border(2.dp, borderColor, RoundedCornerShape(10.dp)),
    ) {
        OfeVideoSurface(
            player = slot.player,
            aspectRatioMode = AspectRatioMode.FIT,
            modifier = Modifier.fillMaxSize(),
        )

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color(0xB3020617))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = slot.channel.name,
                color = Color(0xFFF8FAFC),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = if (isAudioFocused) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier.weight(1f),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = onFocusAudio) {
                    Icon(
                        if (isAudioFocused) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                        contentDescription = "Audio Focus",
                    )
                }
                Button(onClick = onExpandFullscreen) {
                    Icon(Icons.Default.Fullscreen, contentDescription = "Fullscreen")
                }
                Button(onClick = onRemove) {
                    Icon(Icons.Default.Close, contentDescription = "Remove")
                }
            }
        }
    }
}
