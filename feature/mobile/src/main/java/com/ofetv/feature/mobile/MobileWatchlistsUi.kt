package com.ofetv.feature.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.ofetv.core.data.model.Channel
import com.ofetv.core.data.model.Watchlist
import com.ofetv.core.data.model.WatchlistColor
import com.ofetv.core.data.model.WatchlistIcon

fun watchlistIconVector(icon: WatchlistIcon): ImageVector = when (icon) {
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

@Composable
fun MobileSelectedWatchlistView(
    watchlist: Watchlist,
    channels: List<Channel>,
    onPlayChannel: (Channel) -> Unit,
    onMoveItem: (streamUrl: String, moveUp: Boolean) -> Unit,
    onRemoveItem: (streamUrl: String) -> Unit,
    onEditWatchlist: () -> Unit,
    onExportM3u: () -> Unit,
    onDeleteWatchlist: () -> Unit,
) {
    val badgeColor = Color(watchlist.colorArgb)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, badgeColor.copy(alpha = 0.55f), RoundedCornerShape(12.dp)),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(badgeColor.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = watchlistIconVector(watchlist.icon),
                            contentDescription = watchlist.name,
                            tint = badgeColor,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = watchlist.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${channels.size} station${if (channels.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF94A3B8),
                        )
                    }
                    IconButton(onClick = onEditWatchlist) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit Watchlist")
                    }
                    IconButton(onClick = onExportM3u, enabled = channels.isNotEmpty()) {
                        Icon(Icons.Default.Share, contentDescription = "Export M3U")
                    }
                    IconButton(onClick = onDeleteWatchlist) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete Watchlist")
                    }
                }
            }
        }

        if (channels.isEmpty()) {
            Text(
                text = "This watchlist is empty. Tap the + button on any station (or in the player) to add stations here.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF94A3B8),
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(channels, key = { _, ch -> "${watchlist.id}_${ch.streamUrl}" }) { index, channel ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPlayChannel(channel) },
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MobileChannelAvatar(
                                channel = channel,
                                accent = badgeColor,
                                sizeDp = 38,
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = channel.name,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = channel.groupTitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF94A3B8),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(
                                onClick = { onMoveItem(channel.streamUrl, true) },
                                enabled = index > 0,
                            ) {
                                Icon(Icons.Default.ArrowUpward, contentDescription = "Move up")
                            }
                            IconButton(
                                onClick = { onMoveItem(channel.streamUrl, false) },
                                enabled = index < channels.lastIndex,
                            ) {
                                Icon(Icons.Default.ArrowDownward, contentDescription = "Move down")
                            }
                            IconButton(onClick = { onRemoveItem(channel.streamUrl) }) {
                                Icon(Icons.Default.RemoveCircleOutline, contentDescription = "Remove")
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MobileWatchlistEditorDialog(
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
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Watchlist Name") },
                    placeholder = { Text("e.g. Sports, News, Kids") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Color", style = MaterialTheme.typography.labelMedium, color = Color(0xFF94A3B8))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    WatchlistColor.entries.forEach { preset ->
                        val isSelected = selectedColor == preset.argb
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color(preset.argb))
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) Color.White else Color.Transparent,
                                    shape = CircleShape,
                                )
                                .clickable { selectedColor = preset.argb },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isSelected) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = preset.label,
                                    tint = Color(0xFF020617),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
                Text("Icon", style = MaterialTheme.typography.labelMedium, color = Color(0xFF94A3B8))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    WatchlistIcon.entries.forEach { preset ->
                        val isSelected = selectedIcon == preset
                        val tint = if (isSelected) Color(selectedColor) else Color(0xFF94A3B8)
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSelected) Color(selectedColor).copy(alpha = 0.2f) else Color(0xFF1E293B))
                                .border(
                                    width = if (isSelected) 1.5.dp else 0.dp,
                                    color = if (isSelected) Color(selectedColor) else Color.Transparent,
                                    shape = RoundedCornerShape(8.dp),
                                )
                                .clickable { selectedIcon = preset },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = watchlistIconVector(preset),
                                contentDescription = preset.label,
                                tint = tint,
                                modifier = Modifier.size(20.dp),
                            )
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
                enabled = name.isNotBlank(),
            ) {
                Text(if (initial == null) "Create" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun MobileAddToWatchlistDialog(
    channel: Channel,
    watchlists: List<Watchlist>,
    memberWatchlistIds: Set<Long>,
    onToggleWatchlist: (Long) -> Unit,
    onRequestCreateWatchlist: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Add to Watchlist")
                Text(
                    text = channel.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF94A3B8),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (watchlists.isEmpty()) {
                    Text(
                        text = "No watchlists yet. Create your first custom watchlist below.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF94A3B8),
                    )
                } else {
                    watchlists.forEach { wl ->
                        val checked = wl.id in memberWatchlistIds
                        val badgeColor = Color(wl.colorArgb)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onToggleWatchlist(wl.id) }
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { onToggleWatchlist(wl.id) },
                            )
                            Icon(
                                imageVector = watchlistIconVector(wl.icon),
                                contentDescription = null,
                                tint = badgeColor,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = wl.name,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${wl.itemCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF94A3B8),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedButton(
                    onClick = onRequestCreateWatchlist,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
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
