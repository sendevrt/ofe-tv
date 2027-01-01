package com.ofetv.desktop.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.loadImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ofetv.desktop.DesktopBuildConfig
import com.ofetv.desktop.data.DesktopAccentTheme
import com.ofetv.desktop.data.DesktopBufferProfile
import com.ofetv.desktop.data.DesktopChannel
import com.ofetv.desktop.data.DesktopPlaylist
import com.ofetv.desktop.data.DesktopPlaylistFetcher
import com.ofetv.desktop.data.DesktopPlaylistType
import com.ofetv.desktop.data.DesktopSentry
import com.ofetv.desktop.data.DesktopVideoQualityCap
import com.ofetv.desktop.player.DesktopMultiviewVideoSurface
import com.ofetv.desktop.player.DesktopVlcSupport
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun DesktopSection.icon(): ImageVector = when (this) {
    DesktopSection.LIVE_TV -> Icons.Default.Home
    DesktopSection.WATCHLISTS -> Icons.AutoMirrored.Filled.PlaylistPlay
    DesktopSection.EPG -> Icons.Default.DateRange
    DesktopSection.MULTIVIEW -> Icons.AutoMirrored.Filled.List
    DesktopSection.VOD -> Icons.Default.PlayArrow
    DesktopSection.RECORDINGS -> Icons.Default.Star
    DesktopSection.PLAYLISTS -> Icons.Default.Add
    DesktopSection.SETTINGS -> Icons.Default.Settings
}

@Composable
fun DesktopBrandLogoMark(modifier: Modifier = Modifier) {
    val painter = remember {
        runCatching {
            Thread.currentThread().contextClassLoader
                ?.getResourceAsStream("icons/ofe_tv_icon.png")
                ?.use { BitmapPainter(loadImageBitmap(it)) }
        }.getOrNull()
    }
    if (painter != null) {
        Image(
            painter = painter,
            contentDescription = "OFE TV Logo",
            modifier = modifier,
        )
    }
}

@Composable
fun DesktopSidebar(
    appState: DesktopAppState,
    modifier: Modifier = Modifier,
) {
    val accent = appState.accentColor
    Column(
        modifier = modifier
            .width(228.dp)
            .fillMaxHeight()
            .background(DesktopDesignTokens.BgSurface)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DesktopBrandLogoMark(modifier = Modifier.size(36.dp))
            Column {
                Text(
                    text = "OFE TV",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                )
                Text(
                    text = "STREAM • WATCH • REPEAT",
                    style = MaterialTheme.typography.labelSmall,
                    color = DesktopDesignTokens.TextMuted,
                )
            }
        }
        DesktopSection.entries.forEach { section ->
            val selected = section == appState.selectedSection
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        if (selected) accent.copy(alpha = 0.2f) else Color.Transparent,
                        RoundedCornerShape(8.dp),
                    )
                    .clickable {
                        appState.selectedSection = section
                        if (section == DesktopSection.MULTIVIEW) {
                            appState.analytics.track("feature_used", mapOf("feature" to "multiview"))
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = section.icon(),
                    contentDescription = section.label,
                    tint = if (selected) accent else DesktopDesignTokens.TextMuted,
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = section.label,
                    color = if (selected) DesktopDesignTokens.TextPrimary else DesktopDesignTokens.TextSecondary,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = "v${DesktopBuildConfig.VERSION_NAME} • ${DesktopSentry.osPlatform}",
            style = MaterialTheme.typography.labelSmall,
            color = DesktopDesignTokens.TextMuted,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun DesktopLiveTvPane(appState: DesktopAppState) {
    val accent = appState.accentColor
    val liveChannels = remember(appState.store.channels, appState.store.playlists) { appState.liveChannels }
    val favSet = appState.favoriteUrls
    val groups = remember(liveChannels) {
        listOf("All", "Favorites") + liveChannels.map { it.groupTitle }.distinct().sorted()
    }
    val filtered = remember(liveChannels, appState.browseSelectedGroup, appState.browseSearchQuery, favSet) {
        val q = appState.browseSearchQuery.trim()
        liveChannels.filter { ch ->
            val matchesGroup = when (appState.browseSelectedGroup) {
                "All" -> true
                "Favorites" -> ch.streamUrl in favSet
                else -> ch.groupTitle == appState.browseSelectedGroup
            }
            val matchesQuery = q.isEmpty() ||
                ch.name.contains(q, ignoreCase = true) ||
                ch.groupTitle.contains(q, ignoreCase = true) ||
                ch.channelNumber.toString().contains(q)
            matchesGroup && matchesQuery
        }
    }
    val now = System.currentTimeMillis()

    OutlinedTextField(
        value = appState.browseSearchQuery,
        onValueChange = { appState.browseSearchQuery = it },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        placeholder = { Text("Search live channels...") },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { appState.isTextInputFocused = it.isFocused },
    )
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(groups, key = { it }) { group ->
            FilterChip(
                selected = appState.browseSelectedGroup == group,
                onClick = { appState.browseSelectedGroup = group },
                label = { Text(group) },
            )
        }
    }
    if (filtered.isEmpty()) {
        Text(
            "No channels loaded. Open Playlists to add an M3U, Xtream Codes, or Stalker source.",
            color = DesktopDesignTokens.TextMuted,
        )
    } else {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(filtered, key = { it.id }) { ch ->
                val isFav = ch.streamUrl in favSet
                val isCurrent = ch.id == appState.activeChannel?.id
                val (curProg, _) = appState.currentAndNextProgram(ch, now)
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isCurrent) accent.copy(alpha = 0.18f) else DesktopDesignTokens.BgSurface,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { appState.playChannel(ch) },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        DesktopChannelAvatar(channel = ch, accent = accent, sizeDp = 36)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${ch.channelNumber}. ${ch.name}",
                                fontWeight = FontWeight.SemiBold,
                                color = if (isCurrent) accent else DesktopDesignTokens.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = curProg?.title ?: ch.groupTitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = DesktopDesignTokens.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { appState.toggleFavorite(ch) }) {
                            Icon(
                                if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "Favorite",
                                tint = if (isFav) accent else DesktopDesignTokens.TextMuted,
                            )
                        }
                        IconButton(onClick = { appState.watchlistPickerChannel = ch }) {
                            Icon(
                                Icons.AutoMirrored.Filled.PlaylistAdd,
                                contentDescription = "Add to Watchlist",
                                tint = DesktopDesignTokens.TextMuted,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DesktopEpgPane(appState: DesktopAppState) {
    val accent = appState.accentColor
    val fmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val now = System.currentTimeMillis()
    val offsetMs = appState.store.preferences.epgTimeOffsetHours * 3_600_000L
    val liveChannels = remember(appState.store.channels, appState.store.playlists) { appState.liveChannels }

    if (liveChannels.isEmpty()) {
        Text("Add a playlist with an XMLTV guide to browse the TV Guide.", color = DesktopDesignTokens.TextMuted)
    } else {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(liveChannels, key = { it.id }) { ch ->
                val progs = ch.epgChannelId?.let { appState.epgByChannel[it] }.orEmpty()
                Card(colors = CardDefaults.cardColors(containerColor = DesktopDesignTokens.BgSurface)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Button(onClick = { appState.playChannel(ch) }, modifier = Modifier.width(210.dp)) {
                            Text(ch.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (progs.isEmpty()) {
                            Text("No EPG data", color = DesktopDesignTokens.TextDim)
                        } else {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(progs.take(8)) { p ->
                                    val start = p.startEpochMs + offsetMs
                                    val end = p.endEpochMs + offsetMs
                                    val isPast = end < now && ch.catchupDays > 0
                                    Card(
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (now in start..end) accent.copy(alpha = 0.25f) else DesktopDesignTokens.BgElevated,
                                        ),
                                        modifier = Modifier
                                            .width(220.dp)
                                            .clickable {
                                                if (isPast) {
                                                    val cu = DesktopPlaylistFetcher.resolveCatchupUrl(ch, p)
                                                    if (cu != null) {
                                                        appState.playChannel(
                                                            ch.copy(
                                                                id = "${ch.id}_cu_${p.startEpochMs}",
                                                                streamUrl = cu,
                                                                name = "${ch.name} (↺ ${p.title})",
                                                            ),
                                                        )
                                                    }
                                                } else {
                                                    appState.playChannel(ch)
                                                }
                                            },
                                    ) {
                                        Column(modifier = Modifier.padding(8.dp)) {
                                            Text(
                                                text = if (isPast) "↺ ${p.title}" else p.title,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                fontWeight = FontWeight.Medium,
                                            )
                                            Text(
                                                text = "${fmt.format(Date(start))} - ${fmt.format(Date(end))}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = DesktopDesignTokens.TextMuted,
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
    }
}

@Composable
fun DesktopMultiviewPane(appState: DesktopAppState) {
    val liveChannels = remember(appState.store.channels, appState.store.playlists) { appState.liveChannels }
    val volume = appState.playerController.state.value.volumePercent

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "Multiview (${appState.multiviewChannels.size}/4) — click a channel below to add",
            fontWeight = FontWeight.Bold,
        )
        Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            appState.multiviewChannels.take(4).forEachIndexed { idx, ch ->
                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        DesktopMultiviewVideoSurface(
                            streamUrl = ch.streamUrl,
                            volumePercent = volume,
                            muted = idx != appState.multiviewAudioIdx,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().background(DesktopDesignTokens.BgSurface).padding(6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(ch.name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Button(onClick = { appState.multiviewAudioIdx = idx }) {
                            Text(if (idx == appState.multiviewAudioIdx) "Audio ON" else "Muted")
                        }
                        IconButton(onClick = {
                            appState.multiviewChannels = appState.multiviewChannels.filterNot { it.id == ch.id }
                        }) {
                            Icon(Icons.Default.Close, contentDescription = "Remove")
                        }
                    }
                }
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(liveChannels, key = { it.id }) { ch ->
                Button(onClick = {
                    if (appState.multiviewChannels.size < 4 && appState.multiviewChannels.none { it.id == ch.id }) {
                        appState.multiviewChannels = appState.multiviewChannels + ch
                    }
                }) {
                    Text("+ ${ch.name}")
                }
            }
        }
    }
}

@Composable
fun DesktopVodPane(appState: DesktopAppState) {
    val vodChannels = remember(appState.store.channels, appState.store.playlists) { appState.vodChannels }
    if (vodChannels.isEmpty()) {
        Text("No movies or series found in your playlists yet.", color = DesktopDesignTokens.TextMuted)
    } else {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(vodChannels, key = { it.id }) { item ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = DesktopDesignTokens.BgSurface),
                    modifier = Modifier.fillMaxWidth().clickable { appState.playChannel(item) },
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(item.name, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${item.mediaType.name} • ${item.groupTitle}",
                            style = MaterialTheme.typography.bodySmall,
                            color = DesktopDesignTokens.TextMuted,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DesktopRecordingsPane(appState: DesktopAppState) {
    if (appState.store.recordings.isEmpty()) {
        Text("No DVR recordings yet. Click the record icon while watching any channel.", color = DesktopDesignTokens.TextMuted)
    } else {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(appState.store.recordings, key = { it.id }) { rec ->
                Card(colors = CardDefaults.cardColors(containerColor = DesktopDesignTokens.BgSurface)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${rec.channelName} — ${rec.programTitle}", fontWeight = FontWeight.Bold)
                            Text(
                                "${rec.status} • ${rec.bytesWritten / (1024 * 1024)} MB • ${rec.filePath}",
                                style = MaterialTheme.typography.bodySmall,
                                color = DesktopDesignTokens.TextMuted,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (rec.status == "RECORDING") {
                                Button(onClick = { appState.stopRecording(rec.id) }) { Text("Stop") }
                            } else {
                                Button(onClick = { DesktopVlcSupport.openExternally(rec.filePath) }) { Text("Play") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DesktopPlaylistsPane(appState: DesktopAppState) {
    var type by remember { mutableStateOf(DesktopPlaylistType.M3U) }
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var mac by remember { mutableStateOf("") }
    var epgUrl by remember { mutableStateOf("") }

    val focusTracker = Modifier.onFocusChanged { appState.isTextInputFocused = it.isFocused }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DesktopPlaylistType.entries.forEach { t ->
                FilterChip(
                    selected = type == t,
                    onClick = { type = t },
                    label = { Text(t.name) },
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name") },
                singleLine = true,
                modifier = Modifier.weight(1f).then(focusTracker),
            )
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                label = { Text("URL or Local File Path") },
                singleLine = true,
                modifier = Modifier.weight(2f).then(focusTracker),
            )
        }
        when (type) {
            DesktopPlaylistType.M3U -> OutlinedTextField(
                value = epgUrl,
                onValueChange = { epgUrl = it },
                label = { Text("Optional XMLTV EPG URL") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().then(focusTracker),
            )
            DesktopPlaylistType.XTREAM_CODES -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).then(focusTracker),
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).then(focusTracker),
                )
            }
            DesktopPlaylistType.STALKER_PORTAL -> OutlinedTextField(
                value = mac,
                onValueChange = { mac = it },
                label = { Text("MAC Address") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().then(focusTracker),
            )
        }
        Button(
            enabled = !appState.isSyncing && name.isNotBlank() && url.isNotBlank(),
            onClick = {
                appState.addAndSyncPlaylist(
                    DesktopPlaylist(
                        id = DesktopPlaylistFetcher.newId(),
                        name = name.trim(),
                        type = type,
                        url = url.trim(),
                        username = username.ifBlank { null },
                        password = password.ifBlank { null },
                        macAddress = mac.ifBlank { null },
                        epgUrl = epgUrl.ifBlank { null },
                    ),
                )
                name = ""; url = ""; username = ""; password = ""; mac = ""; epgUrl = ""
            },
        ) {
            Text(if (appState.isSyncing) "Syncing..." else "Add & Sync Playlist")
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(appState.store.playlists, key = { it.id }) { pl ->
                val count = appState.store.channels.count { it.playlistId == pl.id }
                Card(colors = CardDefaults.cardColors(containerColor = DesktopDesignTokens.BgSurface)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("${pl.name} (${pl.type.name})", fontWeight = FontWeight.Bold)
                            Text("$count channels", style = MaterialTheme.typography.bodySmall, color = DesktopDesignTokens.TextMuted)
                        }
                        Row {
                            IconButton(onClick = { appState.addAndSyncPlaylist(pl) }, enabled = !appState.isSyncing) {
                                Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                            }
                            IconButton(onClick = { appState.deletePlaylist(pl.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DesktopSettingsPane(appState: DesktopAppState) {
    val accent = appState.accentColor
    val osArch = remember { System.getProperty("os.arch").orEmpty() }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = DesktopDesignTokens.BgSurface),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    DesktopBrandLogoMark(modifier = Modifier.size(48.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Installed Version",
                            style = MaterialTheme.typography.labelMedium,
                            color = DesktopDesignTokens.TextMuted,
                        )
                        Text(
                            text = "OFE TV Desktop v${DesktopBuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = accent,
                        )
                        Text(
                            text = "${DesktopSentry.osPlatform.uppercase()} ($osArch) • GNU GPL v3.0",
                            style = MaterialTheme.typography.bodySmall,
                            color = DesktopDesignTokens.TextMuted,
                        )
                    }
                }
                Text(
                    text = "Cached EPG: ${appState.epgByChannel.size} ch",
                    style = MaterialTheme.typography.labelMedium,
                    color = DesktopDesignTokens.TextSecondary,
                )
            }
        }
        Text("Accent Theme", fontWeight = FontWeight.Bold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(DesktopAccentTheme.entries, key = { it.name }) { theme ->
                FilterChip(
                    selected = appState.store.preferences.accentTheme == theme,
                    onClick = { appState.setAccentTheme(theme) },
                    label = { Text(theme.label) },
                )
            }
        }
        Text("Max Video Quality (Data Saver)", fontWeight = FontWeight.Bold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(DesktopVideoQualityCap.entries, key = { it.name }) { cap ->
                FilterChip(
                    selected = appState.store.preferences.videoQualityCap == cap,
                    onClick = { appState.setVideoQualityCap(cap) },
                    label = { Text(cap.label) },
                )
            }
        }
        Text("Network Buffer Profile", fontWeight = FontWeight.Bold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(DesktopBufferProfile.entries, key = { it.name }) { profile ->
                FilterChip(
                    selected = appState.store.preferences.bufferProfile == profile,
                    onClick = { appState.setBufferProfile(profile) },
                    label = { Text(profile.label) },
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("EPG Time Offset: ${appState.store.preferences.epgTimeOffsetHours}h")
            Button(onClick = { appState.adjustEpgOffset(-1) }) { Text("-1h") }
            Button(onClick = { appState.adjustEpgOffset(1) }) { Text("+1h") }
        }
        Text(
            text = "Keyboard Shortcuts (when not typing):\n" +
                "• F / F11 / Double-click: Fullscreen   • T: Theatre Mode\n" +
                "• L / / / Cmd+F: Channels & Search Drawer   • G: Mini TV Guide\n" +
                "• ↑↓ / PgUp-PgDn / Shift+Wheel: Zap   • 0-9: Direct Tune   • Backspace: Last Channel\n" +
                "• Space: Play/Pause   • M: Mute   • ←→ / Wheel: Volume   • B: Favorite   • A: Aspect   • Esc: Back",
            color = accent,
            style = MaterialTheme.typography.bodySmall,
        )
        Text(
            text = "OFE TV Desktop v${DesktopBuildConfig.VERSION_NAME} • GNU GPL v3.0\n" +
                "Media player only — no channels, playlists, or media content are provided.\n" +
                "Cached EPG channels: ${appState.epgByChannel.size} • Analytics tag: system = ${appState.analytics.systemTag()}",
            color = DesktopDesignTokens.TextMuted,
        )
    }
}

@Composable
fun DesktopDisclaimerScreen(onAccept: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().padding(48.dp), contentAlignment = Alignment.Center) {
        Card(
            colors = CardDefaults.cardColors(containerColor = DesktopDesignTokens.BgSurface),
            modifier = Modifier.width(640.dp),
        ) {
            Column(modifier = Modifier.padding(32.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    DesktopBrandLogoMark(modifier = Modifier.size(54.dp))
                    Column {
                        Text(
                            "Welcome to OFE TV — Legal Notice",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            "STREAM  •  WATCH  •  REPEAT",
                            style = MaterialTheme.typography.labelMedium,
                            color = DesktopDesignTokens.TextMuted,
                        )
                    }
                }
                Text(
                    "OFE TV is strictly a media player application. It does not provide, host, or include any television channels, playlists, EPG feeds, or media content.",
                )
                Text(
                    "You are solely responsible for supplying your own legal media sources and complying with applicable copyright laws. Anonymous app usage, crash, and performance diagnostics (never playlists, credentials, or viewing history) are collected to improve stability. Distributed under GNU GPL v3.0 without warranty.",
                    color = DesktopDesignTokens.TextMuted,
                    style = MaterialTheme.typography.bodySmall,
                )
                Button(onClick = onAccept) {
                    Text("I Understand and Accept")
                }
            }
        }
    }
}
