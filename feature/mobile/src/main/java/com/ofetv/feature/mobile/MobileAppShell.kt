package com.ofetv.feature.mobile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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

private enum class MobileTab(val label: String, val icon: ImageVector) {
    LIVE_TV("Live", Icons.Default.LiveTv),
    EPG("Guide", Icons.Default.CalendarMonth),
    VOD("VOD", Icons.Default.Movie),
    RECORDINGS("DVR", Icons.Default.FiberManualRecord),
    SETTINGS("Settings", Icons.Default.Settings),
}

@Composable
fun MobileAppShell(
    disclaimerAccepted: Boolean,
    onAcceptDisclaimer: () -> Unit,
) {
    val colorScheme = darkColorScheme(
        primary = Color(0xFF38BDF8),
        onPrimary = Color(0xFF082F49),
        background = Color(0xFF020617),
        surface = Color(0xFF0F172A),
        onBackground = Color(0xFFF8FAFC),
        onSurface = Color(0xFFF8FAFC),
    )

    MaterialTheme(colorScheme = colorScheme) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            if (!disclaimerAccepted) {
                MobileLegalDisclaimerScreen(onAccept = onAcceptDisclaimer)
            } else {
                MobileMainContent()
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
private fun MobileMainContent() {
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
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = selectedTab.label,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )

            val description = when (selectedTab) {
                MobileTab.LIVE_TV -> "No playlists configured yet. Add an M3U, Xtream Codes, or Stalker source to begin streaming."
                MobileTab.EPG -> "Link an XMLTV guide to view schedules and catch-up programs."
                MobileTab.VOD -> "Browse movies and series from your connected playlists."
                MobileTab.RECORDINGS -> "Manage local and network DVR recordings."
                MobileTab.SETTINGS -> "OFE TV v0.1.0 • GNU GPL v3.0.\n" +
                    "Media player only — no content or playlists are included."
            }

            Text(
                text = description,
                style = MaterialTheme.typography.bodyLarge,
                color = Color(0xFF94A3B8),
            )
        }
    }
}
