package com.ofetv.feature.mobile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ofetv.core.data.model.PlaylistType

private enum class MobileTab(val label: String, val icon: ImageVector) {
    LIVE_TV("Live", Icons.Default.LiveTv),
    EPG("Guide", Icons.Default.CalendarMonth),
    VOD("VOD", Icons.Default.Movie),
    PLAYLISTS("Playlists", Icons.AutoMirrored.Filled.PlaylistAdd),
    SETTINGS("Settings", Icons.Default.Settings),
}

@Composable
fun MobileAppShell(
    disclaimerAccepted: Boolean,
    onAcceptDisclaimer: () -> Unit,
    libraryViewModel: MobileLibraryViewModel = hiltViewModel(),
) {
    val colorScheme = darkColorScheme(
        primary = Color(0xFF38BDF8),
        onPrimary = Color(0xFF082F49),
        background = Color(0xFF020617),
        surface = Color(0xFF0F172A),
        onBackground = Color(0xFFF8FAFC),
        onSurface = Color(0xFFF8FAFC),
    )

    val libraryState by libraryViewModel.uiState.collectAsStateWithLifecycle()

    MaterialTheme(colorScheme = colorScheme) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            if (!disclaimerAccepted) {
                MobileLegalDisclaimerScreen(onAccept = onAcceptDisclaimer)
            } else {
                MobileMainContent(
                    state = libraryState,
                    onAddPlaylist = libraryViewModel::addAndSyncPlaylist,
                    onSyncPlaylist = libraryViewModel::syncPlaylist,
                    onTogglePlaylist = libraryViewModel::togglePlaylist,
                    onDeletePlaylist = libraryViewModel::deletePlaylist,
                )
            }
        }
    }
}

@Composable
private fun MobileLegalDisclaimerScreen(onAccept: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "Welcome to OFE TV",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "OFE TV is strictly a media player application. It does not provide, " +
                        "host, or include any television channels, playlists, EPG feeds, or media content.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "You are solely responsible for supplying your own legal media sources " +
                        "and complying with applicable copyright laws. Distributed under GNU GPL v3.0 without warranty.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF94A3B8),
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onAccept,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("I Understand and Accept")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MobileMainContent(
    state: MobileLibraryUiState,
    onAddPlaylist: (String, PlaylistType, String, String?, String?, String?, String?) -> Unit,
    onSyncPlaylist: (Long) -> Unit,
    onTogglePlaylist: (Long, Boolean) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
) {
    var selectedTab by remember { mutableStateOf(MobileTab.LIVE_TV) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "OFE TV — ${selectedTab.label}",
                        fontWeight = FontWeight.SemiBold,
                    )
                },
            )
        },
        bottomBar = {
            NavigationBar {
                MobileTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = tab == selectedTab,
                        onClick = { selectedTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                    )
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (selectedTab) {
                MobileTab.PLAYLISTS -> {
                    MobilePlaylistsPane(
                        state = state,
                        onAddPlaylist = onAddPlaylist,
                        onSyncPlaylist = onSyncPlaylist,
                        onTogglePlaylist = onTogglePlaylist,
                        onDeletePlaylist = onDeletePlaylist,
                    )
                }
                MobileTab.LIVE_TV -> {
                    if (state.liveChannels.isEmpty()) {
                        Text(
                            text = "No playlists configured yet. Tap Playlists to add an M3U, Xtream Codes, or Stalker source.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color(0xFF94A3B8),
                        )
                    } else {
                        Text(
                            text = "${state.liveChannels.size} channels • ${state.epgProgramCount} EPG programs",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(state.liveChannels.take(100), key = { it.id }) { channel ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(
                                            text = "${channel.channelNumber}. ${channel.name}",
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = channel.groupTitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFF94A3B8),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                MobileTab.EPG -> {
                    Text(
                        text = "${state.epgProgramCount} EPG programs stored locally. Interactive guide lands in Phase 3.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color(0xFF94A3B8),
                    )
                }
                MobileTab.VOD -> {
                    Text(
                        text = "Movies and series from connected playlists will appear here.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color(0xFF94A3B8),
                    )
                }
                MobileTab.SETTINGS -> {
                    Text(
                        text = "OFE TV v0.1.0 • GNU GPL v3.0.\n" +
                            "Media player only — no content or playlists are included.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color(0xFF94A3B8),
                    )
                }
            }
        }
    }
}

@Composable
private fun MobilePlaylistsPane(
    state: MobileLibraryUiState,
    onAddPlaylist: (String, PlaylistType, String, String?, String?, String?, String?) -> Unit,
    onSyncPlaylist: (Long) -> Unit,
    onTogglePlaylist: (Long, Boolean) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
) {
    var selectedType by remember { mutableStateOf(PlaylistType.M3U) }
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var macAddress by remember { mutableStateOf("") }
    var epgUrl by remember { mutableStateOf("") }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            state.statusMessage?.let { msg ->
                Text(text = msg, color = MaterialTheme.colorScheme.primary)
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PlaylistType.entries.forEach { type ->
                    FilterChip(
                        selected = selectedType == type,
                        onClick = { selectedType = type },
                        label = {
                            Text(
                                when (type) {
                                    PlaylistType.M3U -> "M3U"
                                    PlaylistType.XTREAM_CODES -> "Xtream"
                                    PlaylistType.STALKER_PORTAL -> "Stalker"
                                },
                            )
                        },
                    )
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Playlist Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(if (selectedType == PlaylistType.M3U) "M3U URL" else "Server / Portal URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                when (selectedType) {
                    PlaylistType.M3U -> {
                        OutlinedTextField(
                            value = epgUrl,
                            onValueChange = { epgUrl = it },
                            label = { Text("Optional XMLTV EPG URL") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    PlaylistType.XTREAM_CODES -> {
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text("Username") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Password") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    PlaylistType.STALKER_PORTAL -> {
                        OutlinedTextField(
                            value = macAddress,
                            onValueChange = { macAddress = it },
                            label = { Text("MAC Address") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                Button(
                    onClick = {
                        onAddPlaylist(
                            name,
                            selectedType,
                            url,
                            username.ifBlank { null },
                            password.ifBlank { null },
                            macAddress.ifBlank { null },
                            epgUrl.ifBlank { null },
                        )
                        name = ""
                        url = ""
                        username = ""
                        password = ""
                        macAddress = ""
                        epgUrl = ""
                    },
                    enabled = !state.isSyncing,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (state.isSyncing) "Syncing..." else "Add & Sync Playlist")
                }
            }
        }

        items(state.playlists, key = { it.id }) { playlist ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = playlist.name, fontWeight = FontWeight.Bold)
                        Text(
                            text = "${playlist.type.name} • ${playlist.channelCount} channels",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF94A3B8),
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(
                            checked = playlist.isEnabled,
                            onCheckedChange = { onTogglePlaylist(playlist.id, it) },
                        )
                        IconButton(
                            onClick = { onSyncPlaylist(playlist.id) },
                            enabled = !state.isSyncing,
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Sync")
                        }
                        IconButton(onClick = { onDeletePlaylist(playlist.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete")
                        }
                    }
                }
            }
        }
    }
}
