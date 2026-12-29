package com.ofetv.core.player

import android.content.Context
import android.net.Uri
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.common.images.WebImage
import com.ofetv.core.data.model.Channel
import com.ofetv.core.data.model.MediaType
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Safe wrapper around Google Cast SDK so devices without Play Services
 * (e.g., Fire TV or AOSP boxes) never crash while phones/tablets can cast to Chromecast.
 */
@Singleton
class OfeCastController @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun isCastAvailable(): Boolean = runCatching {
        @Suppress("DEPRECATION")
        CastContext.getSharedInstance(context)
        true
    }.getOrDefault(false)

    fun isConnected(): Boolean = runCatching {
        @Suppress("DEPRECATION")
        CastContext.getSharedInstance(context).sessionManager.currentCastSession?.isConnected == true
    }.getOrDefault(false)

    /**
     * Loads the given channel onto the currently connected Chromecast receiver.
     * Returns true if a cast session was active and the load request was submitted.
     */
    fun castChannel(channel: Channel): Boolean = runCatching {
        @Suppress("DEPRECATION")
        val session = CastContext.getSharedInstance(context).sessionManager.currentCastSession
            ?: return false
        val remoteClient = session.remoteMediaClient ?: return false

        val metadata = MediaMetadata(
            if (channel.mediaType == MediaType.LIVE) {
                MediaMetadata.MEDIA_TYPE_TV_SHOW
            } else {
                MediaMetadata.MEDIA_TYPE_MOVIE
            },
        ).apply {
            putString(MediaMetadata.KEY_TITLE, channel.name)
            putString(MediaMetadata.KEY_SUBTITLE, channel.groupTitle)
            channel.logoUrl?.ifBlank { null }?.let { logo ->
                addImage(WebImage(Uri.parse(logo)))
            }
        }

        val streamType = if (channel.mediaType == MediaType.LIVE) {
            MediaInfo.STREAM_TYPE_LIVE
        } else {
            MediaInfo.STREAM_TYPE_BUFFERED
        }

        val contentType = when {
            channel.streamUrl.contains(".m3u8", ignoreCase = true) -> "application/x-mpegURL"
            channel.streamUrl.contains(".mpd", ignoreCase = true) -> "application/dash+xml"
            channel.streamUrl.endsWith(".mp4", ignoreCase = true) -> "video/mp4"
            else -> "video/mp2t"
        }

        val mediaInfo = MediaInfo.Builder(channel.streamUrl)
            .setStreamType(streamType)
            .setContentType(contentType)
            .setMetadata(metadata)
            .build()

        val loadRequest = MediaLoadRequestData.Builder()
            .setMediaInfo(mediaInfo)
            .setAutoplay(true)
            .build()

        remoteClient.load(loadRequest)
        true
    }.getOrDefault(false)
}
