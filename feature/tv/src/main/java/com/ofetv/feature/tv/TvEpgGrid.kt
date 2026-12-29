package com.ofetv.feature.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.ofetv.core.data.model.Channel
import com.ofetv.core.data.model.EpgProgram
import com.ofetv.core.player.CatchupUrlResolver
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvEpgGrid(
    channels: List<Channel>,
    epgByChannel: Map<String, List<EpgProgram>>,
    onSelectChannel: (Channel) -> Unit,
    onPlayCatchup: (Channel, EpgProgram) -> Unit,
    onScheduleRecording: (Channel, EpgProgram) -> Unit,
) {
    if (channels.isEmpty()) {
        Text(
            text = "No channels available. Add a playlist with an XMLTV EPG source to view the TV Guide.",
            style = MaterialTheme.typography.bodyLarge,
            color = Color(0xFF94A3B8),
        )
        return
    }

    val now = System.currentTimeMillis()
    val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(channels.take(150), key = { it.id }) { channel ->
            val programs = channel.epgChannelId?.let { epgByChannel[it] }.orEmpty()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0F172A), RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = { onSelectChannel(channel) },
                    modifier = Modifier.width(210.dp),
                ) {
                    Column {
                        Text(
                            text = "${channel.channelNumber}. ${channel.name}",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = channel.groupTitle,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (programs.isEmpty()) {
                    Text(
                        text = "No EPG data available",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF64748B),
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                } else {
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(programs.take(8), key = { "${it.epgChannelId}_${it.startEpochMs}" }) { program ->
                            val isNow = now in program.startEpochMs..program.endEpochMs
                            val isCatchup = CatchupUrlResolver.canPlayCatchup(channel, program, now)
                            val isFuture = program.startEpochMs > now
                            Button(
                                onClick = {
                                    when {
                                        isCatchup -> onPlayCatchup(channel, program)
                                        isFuture -> onScheduleRecording(channel, program)
                                        else -> onSelectChannel(channel)
                                    }
                                },
                                modifier = Modifier.width(240.dp),
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    val prefix = when {
                                        isCatchup -> "↺ "
                                        isFuture -> "⏰ "
                                        else -> ""
                                    }
                                    Text(
                                        text = "$prefix${program.title}",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontWeight = if (isNow) FontWeight.Bold else FontWeight.Medium,
                                    )
                                    Text(
                                        text = "${timeFormat.format(Date(program.startEpochMs))} - ${timeFormat.format(Date(program.endEpochMs))}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isNow) Color(0xFF38BDF8) else Color(0xFF94A3B8),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
