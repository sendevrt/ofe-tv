package com.ofetv.feature.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tv
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import androidx.tv.material3.darkColorScheme

private enum class TvSection(val label: String, val icon: ImageVector) {
    LIVE_TV("Live TV", Icons.Default.LiveTv),
    EPG("TV Guide", Icons.Default.CalendarMonth),
    MOVIES("Movies", Icons.Default.Movie),
    SERIES("Series", Icons.Default.Tv),
    RECORDINGS("Recordings", Icons.Default.FiberManualRecord),
    PLAYLISTS("Playlists", Icons.AutoMirrored.Filled.PlaylistAdd),
    SETTINGS("Settings & Legal", Icons.Default.Settings),
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvAppShell(
    disclaimerAccepted: Boolean,
    onAcceptDisclaimer: () -> Unit,
) {
    val tvColors = darkColorScheme(
        primary = Color(0xFF38BDF8),
        onPrimary = Color(0xFF082F49),
        surface = Color(0xFF0F172A),
        onSurface = Color(0xFFF8FAFC),
        background = Color(0xFF020617),
        onBackground = Color(0xFFF8FAFC),
    )

    MaterialTheme(colorScheme = tvColors) {
        Surface(modifier = Modifier.fillMaxSize()) {
            if (!disclaimerAccepted) {
                TvLegalDisclaimerScreen(onAccept = onAcceptDisclaimer)
            } else {
                TvMainContent()
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TvLegalDisclaimerScreen(onAccept: () -> Unit) {
    val acceptFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        acceptFocusRequester.requestFocus()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF020617))
            .padding(48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.75f)
                .background(Color(0xFF0F172A))
                .padding(36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = Color(0xFF38BDF8),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "Welcome to OFE TV — Legal Notice",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFF8FAFC),
                )
            }

            Text(
                text = "OFE TV is strictly a media player application. It does not provide, host, " +
                    "or include any television channels, playlists, EPG feeds, or media content.",
                style = MaterialTheme.typography.bodyLarge,
                color = Color(0xFFCBD5E1),
            )

            Text(
                text = "You are solely responsible for adding your own legally obtained playlists " +
                    "and complying with all applicable copyright and broadcasting laws. " +
                    "This software is distributed under the GNU GPL v3.0 without warranty.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF94A3B8),
            )

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = onAccept,
                modifier = Modifier.focusRequester(acceptFocusRequester),
            ) {
                Text("I Understand and Accept")
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TvMainContent() {
    var selectedSection by remember { mutableStateOf(TvSection.LIVE_TV) }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF020617)),
    ) {
        Column(
            modifier = Modifier
                .width(240.dp)
                .fillMaxHeight()
                .background(Color(0xFF0F172A))
                .padding(horizontal = 16.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "OFE TV",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF38BDF8),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )

            TvSection.entries.forEach { section ->
                val isSelected = section == selectedSection
                Button(
                    onClick = { selectedSection = section },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = section.icon,
                        contentDescription = section.label,
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = section.label,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(40.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = selectedSection.label,
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFF8FAFC),
            )

            val subtitle = when (selectedSection) {
                TvSection.LIVE_TV -> "No playlists configured yet. Add an M3U, Xtream Codes, or Stalker source to start watching."
                TvSection.EPG -> "Electronic Program Guide will populate once an XMLTV source is linked to a playlist."
                TvSection.MOVIES -> "On-demand movies from your playlists will appear here."
                TvSection.SERIES -> "On-demand series and episodes from your playlists will appear here."
                TvSection.RECORDINGS -> "Scheduled and completed local/network DVR recordings will appear here."
                TvSection.PLAYLISTS -> "Playlist ingestion (M3U/M3U8, Xtream Codes, Stalker Portal) will be enabled in Phase 2."
                TvSection.SETTINGS -> "OFE TV v0.1.0 • Licensed under GNU GPL v3.0.\n" +
                    "Media player only — no content or playlists are included."
            }

            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyLarge,
                color = Color(0xFF94A3B8),
            )
        }
    }
}
