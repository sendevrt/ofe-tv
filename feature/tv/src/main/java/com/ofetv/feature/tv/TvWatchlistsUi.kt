package com.ofetv.feature.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.ofetv.core.data.model.Channel
import com.ofetv.core.data.model.Watchlist
import com.ofetv.core.data.model.WatchlistColor
import com.ofetv.core.data.model.WatchlistIcon

fun tvWatchlistIconVector(icon: WatchlistIcon): ImageVector = when (icon) {
    WatchlistIcon.STAR -> Icons.Default.Star
    WatchlistIcon.SPORTS -> Icons.Default.SportsSoccer
    WatchlistIcon.NEWS -> Icons.Default.Newspaper
    WatchlistIcon.MOVIE -> Icons.Default.Movie
    WatchlistIcon.TV -> Icons.Default.LiveTv
    WatchlistIcon.MUSIC -> Icons.Default.MusicNote
    WatchlistIcon.KIDS -> Icons.Default.ChildCare
    WatchlistIcon.GLOBE -> Icons.Default.Public
    WatchlistIcon.HEART -> Icons.Default.Favorite
    WatchlistIcon.BOLT -> Icons.Default.Bolt
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvWatchlistsPane(
    state: TvLibraryUiState,
    onSelectWatchlist: (Long) -> Unit,
    onCreateWatchlistClick: () -> Unit,
    onEditWatchlistClick: (Watchlist) -> Unit,
    onExportWatchlistM3u: (Long) -> Unit,
    onDeleteWatchlist: (Long) -> Unit,
    onPlayChannel: (Channel) -> Unit,
    onMoveItem: (Long, String, Boolean) -> Unit,
    onRemoveItem: (Long, String) -> Unit,
) {
    LaunchedEffect(state.watchlists.firstOrNull()?.id, state.selectedWatchlistId) {
        if (state.selectedWatchlistId == null && state.watchlists.isNotEmpty()) {
            onSelectWatchlist(state.watchlists.first().id)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(onClick = onCreateWatchlistClick) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("New Watchlist")
            }
            state.statusMessage?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (state.watchlists.isEmpty()) {
            Text(
                text = "No custom watchlists yet. Create a watchlist (e.g. Sports, News, Kids) and add stations from Live TV or the player overlay.",
                style = MaterialTheme.typography.bodyLarge,
                color = Color(0xFF94A3B8),
            )
            return
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(state.watchlists, key = { it.id }) { wl ->
                val isSelected = wl.id == state.selectedWatchlistId
                val badgeColor = Color(wl.colorArgb)
                Button(
                    onClick = { onSelectWatchlist(wl.id) },
                    modifier = Modifier.border(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) badgeColor else badgeColor.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(10.dp),
                    ),
                ) {
                    Icon(
                        imageVector = tvWatchlistIconVector(wl.icon),
                        contentDescription = null,
                        tint = badgeColor,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${wl.name} (${wl.itemCount})",
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }

        val activeWl = state.watchlists.firstOrNull { it.id == state.selectedWatchlistId }
            ?: state.watchlists.first()

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0F172A), RoundedCornerShape(10.dp))
                .border(1.dp, Color(activeWl.colorArgb).copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(activeWl.colorArgb).copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = tvWatchlistIconVector(activeWl.icon),
                        contentDescription = null,
                        tint = Color(activeWl.colorArgb),
                    )
                }
                Column {
                    Text(activeWl.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = "${state.selectedWatchlistChannels.size} stations",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF94A3B8),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onEditWatchlistClick(activeWl) }) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit")
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Edit")
                }
                Button(onClick = { onExportWatchlistM3u(activeWl.id) }) {
                    Icon(Icons.Default.Download, contentDescription = "Export M3U")
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Export M3U")
                }
                Button(onClick = { onDeleteWatchlist(activeWl.id) }) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete")
                }
            }
        }

        if (state.selectedWatchlistChannels.isEmpty()) {
            Text(
                text = "No stations in \"${activeWl.name}\" yet. Open Live TV or any playing channel and select + List.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF94A3B8),
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(state.selectedWatchlistChannels, key = { _, ch -> "${activeWl.id}_${ch.streamUrl}" }) { idx, ch ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0F172A), RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { onPlayChannel(ch) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = "${idx + 1}. ${ch.name}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (idx > 0) {
                            Button(onClick = { onMoveItem(activeWl.id, ch.streamUrl, true) }) {
                                Icon(Icons.Default.ArrowUpward, contentDescription = "Move Up")
                            }
                        }
                        if (idx < state.selectedWatchlistChannels.lastIndex) {
                            Button(onClick = { onMoveItem(activeWl.id, ch.streamUrl, false) }) {
                                Icon(Icons.Default.ArrowDownward, contentDescription = "Move Down")
                            }
                        }
                        Button(onClick = { onRemoveItem(activeWl.id, ch.streamUrl) }) {
                            Icon(Icons.Default.RemoveCircleOutline, contentDescription = "Remove")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TvWatchlistEditorDialog(
    initial: Watchlist? = null,
    onDismiss: () -> Unit,
    onSave: (name: String, icon: WatchlistIcon, colorArgb: Long) -> Unit,
) {
    var name by remember(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    var selectedIcon by remember(initial?.id) { mutableStateOf(initial?.icon ?: WatchlistIcon.STAR) }
    var selectedColor by remember(initial?.id) { mutableStateOf(initial?.colorArgb ?: WatchlistColor.GOLD.argb) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New Watchlist" else "Edit Watchlist") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Watchlist Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Color", style = MaterialTheme.typography.labelMedium, color = Color(0xFF94A3B8))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    WatchlistColor.entries.forEach { preset ->
                        val isSelected = selectedColor == preset.argb
                        Button(onClick = { selectedColor = preset.argb }) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(Color(preset.argb)),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isSelected) "✓ ${preset.label}" else preset.label)
                        }
                    }
                }
                Text("Icon", style = MaterialTheme.typography.labelMedium, color = Color(0xFF94A3B8))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    WatchlistIcon.entries.forEach { preset ->
                        val isSelected = selectedIcon == preset
                        Button(onClick = { selectedIcon = preset }) {
                            Icon(
                                imageVector = tvWatchlistIconVector(preset),
                                contentDescription = preset.label,
                                tint = if (isSelected) Color(selectedColor) else Color.White,
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(preset.label)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onSave(name.trim(), selectedIcon, selectedColor)
                        onDismiss()
                    }
                },
            ) {
                Text(if (initial == null) "Create" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvAddToWatchlistDialog(
    channel: Channel,
    watchlists: List<Watchlist>,
    memberWatchlistIds: Set<Long>,
    onToggleWatchlist: (Long) -> Unit,
    onRequestCreateWatchlist: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add \"${channel.name}\" to Watchlist") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (watchlists.isEmpty()) {
                    Text("No watchlists yet. Create one below.", color = Color(0xFF94A3B8))
                } else {
                    watchlists.forEach { wl ->
                        val checked = wl.id in memberWatchlistIds
                        Button(
                            onClick = { onToggleWatchlist(wl.id) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(
                                imageVector = if (checked) Icons.Default.Check else tvWatchlistIconVector(wl.icon),
                                contentDescription = null,
                                tint = Color(wl.colorArgb),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (checked) "${wl.name} (Added)" else wl.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Button(
                    onClick = onRequestCreateWatchlist,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("New Watchlist")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
    )
}
