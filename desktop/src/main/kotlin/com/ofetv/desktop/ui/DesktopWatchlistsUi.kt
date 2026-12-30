package com.ofetv.desktop.ui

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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ofetv.desktop.data.DesktopChannel
import com.ofetv.desktop.data.DesktopWatchlist
import com.ofetv.desktop.data.DesktopWatchlistColor
import com.ofetv.desktop.data.DesktopWatchlistIcon
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

fun desktopWatchlistIconVector(icon: DesktopWatchlistIcon): ImageVector = when (icon) {
    DesktopWatchlistIcon.STAR -> Icons.Default.Star
    DesktopWatchlistIcon.SPORTS -> Icons.Default.SportsSoccer
    DesktopWatchlistIcon.NEWS -> Icons.Default.Newspaper
    DesktopWatchlistIcon.MOVIE -> Icons.Default.Movie
    DesktopWatchlistIcon.TV -> Icons.Default.LiveTv
    DesktopWatchlistIcon.MUSIC -> Icons.Default.MusicNote
    DesktopWatchlistIcon.KIDS -> Icons.Default.ChildCare
    DesktopWatchlistIcon.GLOBE -> Icons.Default.Public
    DesktopWatchlistIcon.HEART -> Icons.Default.Favorite
    DesktopWatchlistIcon.BOLT -> Icons.Default.Bolt
}

private fun promptSaveM3uFile(defaultFileName: String): File? {
    val dialog = FileDialog(null as Frame?, "Export Watchlist as M3U", FileDialog.SAVE)
    dialog.file = defaultFileName
    dialog.isVisible = true
    val dir = dialog.directory ?: return null
    val file = dialog.file ?: return null
    val normalized = if (file.endsWith(".m3u", ignoreCase = true) || file.endsWith(".m3u8", ignoreCase = true)) {
        file
    } else {
        "$file.m3u"
    }
    return File(dir, normalized)
}

@Composable
fun DesktopWatchlistsPane(appState: DesktopAppState) {
    val watchlists = appState.watchlists
    LaunchedEffect(watchlists.firstOrNull()?.id, appState.selectedWatchlistId) {
        if (appState.selectedWatchlistId == null && watchlists.isNotEmpty()) {
            appState.selectedWatchlistId = watchlists.first().id
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Text(
                text = "Custom Watchlists",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = DesktopDesignTokens.TextPrimary,
            )
            Text(
                text = "Curate stations from any playlist, customize icons & colors, and export as .m3u.",
                style = MaterialTheme.typography.bodySmall,
                color = DesktopDesignTokens.TextMuted,
            )
        }
        Button(onClick = { appState.showCreateWatchlistDialog = true }) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text("New Watchlist")
        }
    }

    if (watchlists.isEmpty()) {
        Card(
            colors = CardDefaults.cardColors(containerColor = DesktopDesignTokens.BgSurface),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "No watchlists yet",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = DesktopDesignTokens.TextPrimary,
                )
                Text(
                    text = "Create your first custom watchlist (e.g. Sports, News, Weekend Movies) and click the + button on any station to add it.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = DesktopDesignTokens.TextMuted,
                )
            }
        }
        return
    }

    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(watchlists, key = { it.id }) { wl ->
            val selected = wl.id == appState.selectedWatchlistId
            val color = Color(wl.colorArgb)
            FilterChip(
                selected = selected,
                onClick = { appState.selectedWatchlistId = wl.id },
                leadingIcon = {
                    Icon(
                        imageVector = desktopWatchlistIconVector(wl.icon),
                        contentDescription = null,
                        tint = color,
                        modifier = Modifier.size(16.dp),
                    )
                },
                label = { Text("${wl.name} (${wl.items.size})") },
            )
        }
    }

    val activeWl = watchlists.firstOrNull { it.id == appState.selectedWatchlistId } ?: watchlists.first()
    val channels = remember(activeWl, appState.store.channels, appState.store.playlists) {
        appState.channelsForWatchlist(activeWl.id)
    }
    val badgeColor = Color(activeWl.colorArgb)

    Card(
        colors = CardDefaults.cardColors(containerColor = DesktopDesignTokens.BgSurface),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, badgeColor.copy(alpha = 0.45f), RoundedCornerShape(12.dp)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(badgeColor.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = desktopWatchlistIconVector(activeWl.icon),
                    contentDescription = activeWl.name,
                    tint = badgeColor,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = activeWl.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = DesktopDesignTokens.TextPrimary,
                )
                Text(
                    text = "${channels.size} station${if (channels.size == 1) "" else "s"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = DesktopDesignTokens.TextMuted,
                )
            }
            OutlinedButton(onClick = { appState.editingWatchlist = activeWl }) {
                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Edit")
            }
            OutlinedButton(
                onClick = {
                    val (defaultName, _) = appState.buildWatchlistM3u(activeWl.id) ?: return@OutlinedButton
                    val chosen = promptSaveM3uFile(defaultName)
                    if (chosen != null) {
                        appState.exportWatchlistM3uToFile(activeWl.id, chosen)
                    }
                },
                enabled = channels.isNotEmpty(),
            ) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Export .m3u")
            }
            IconButton(onClick = { appState.deleteWatchlist(activeWl.id) }) {
                Icon(Icons.Default.Delete, contentDescription = "Delete Watchlist", tint = DesktopDesignTokens.DangerSoft)
            }
        }
    }

    if (channels.isEmpty()) {
        Text(
            text = "No stations in \"${activeWl.name}\" yet. Click the + Watchlist button on any station in Live TV or the fullscreen player.",
            color = DesktopDesignTokens.TextMuted,
        )
    } else {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(channels, key = { _, ch -> "${activeWl.id}_${ch.streamUrl}" }) { idx, ch ->
                val isCurrent = ch.streamUrl == appState.activeChannel?.streamUrl
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isCurrent) badgeColor.copy(alpha = 0.18f) else DesktopDesignTokens.BgSurface,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            appState.drawerWatchlistId = activeWl.id
                            appState.playChannel(ch)
                        },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        DesktopChannelAvatar(channel = ch, accent = badgeColor, sizeDp = 34)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${idx + 1}. ${ch.name}",
                                fontWeight = FontWeight.SemiBold,
                                color = if (isCurrent) badgeColor else DesktopDesignTokens.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = ch.groupTitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = DesktopDesignTokens.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = { appState.moveWatchlistItem(activeWl.id, ch.streamUrl, true) },
                            enabled = idx > 0,
                        ) {
                            Icon(Icons.Default.ArrowUpward, contentDescription = "Move Up")
                        }
                        IconButton(
                            onClick = { appState.moveWatchlistItem(activeWl.id, ch.streamUrl, false) },
                            enabled = idx < channels.lastIndex,
                        ) {
                            Icon(Icons.Default.ArrowDownward, contentDescription = "Move Down")
                        }
                        IconButton(onClick = { appState.removeChannelFromWatchlist(activeWl.id, ch.streamUrl) }) {
                            Icon(Icons.Default.RemoveCircleOutline, contentDescription = "Remove")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopWatchlistEditorDialog(
    appState: DesktopAppState,
    initial: DesktopWatchlist? = null,
    onDismiss: () -> Unit,
    onSave: (name: String, icon: DesktopWatchlistIcon, colorArgb: Long) -> Unit,
) {
    var name by remember(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    var selectedIcon by remember(initial?.id) { mutableStateOf(initial?.icon ?: DesktopWatchlistIcon.STAR) }
    var selectedColor by remember(initial?.id) { mutableStateOf(initial?.colorArgb ?: DesktopWatchlistColor.GOLD.argb) }

    DisposableEffect(Unit) {
        onDispose { appState.isTextInputFocused = false }
    }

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
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { appState.isTextInputFocused = it.isFocused },
                )
                Text("Color", style = MaterialTheme.typography.labelMedium, color = DesktopDesignTokens.TextMuted)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DesktopWatchlistColor.entries.forEach { preset ->
                        val isSelected = selectedColor == preset.argb
                        Box(
                            modifier = Modifier
                                .size(30.dp)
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
                                    tint = DesktopDesignTokens.BgCanvas,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
                Text("Icon", style = MaterialTheme.typography.labelMedium, color = DesktopDesignTokens.TextMuted)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DesktopWatchlistIcon.entries.forEach { preset ->
                        val isSelected = selectedIcon == preset
                        val tint = if (isSelected) Color(selectedColor) else DesktopDesignTokens.TextMuted
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSelected) Color(selectedColor).copy(alpha = 0.2f) else DesktopDesignTokens.BgElevated)
                                .border(
                                    width = if (isSelected) 1.5.dp else 0.dp,
                                    color = if (isSelected) Color(selectedColor) else Color.Transparent,
                                    shape = RoundedCornerShape(8.dp),
                                )
                                .clickable { selectedIcon = preset },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = desktopWatchlistIconVector(preset),
                                contentDescription = preset.label,
                                tint = tint,
                                modifier = Modifier.size(18.dp),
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
fun DesktopAddToWatchlistDialog(
    appState: DesktopAppState,
    channel: DesktopChannel,
    onDismiss: () -> Unit,
) {
    val memberIds = appState.watchlistIdsForChannel(channel.streamUrl)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Add to Watchlist")
                Text(
                    text = channel.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = DesktopDesignTokens.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (appState.watchlists.isEmpty()) {
                    Text(
                        text = "No custom watchlists yet. Create your first watchlist below.",
                        color = DesktopDesignTokens.TextMuted,
                    )
                } else {
                    appState.watchlists.forEach { wl ->
                        val checked = wl.id in memberIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { appState.toggleChannelInWatchlist(wl.id, channel) }
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { appState.toggleChannelInWatchlist(wl.id, channel) },
                            )
                            Icon(
                                imageVector = desktopWatchlistIconVector(wl.icon),
                                contentDescription = null,
                                tint = Color(wl.colorArgb),
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = wl.name,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${wl.items.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = DesktopDesignTokens.TextMuted,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedButton(
                    onClick = { appState.showCreateWatchlistDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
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
