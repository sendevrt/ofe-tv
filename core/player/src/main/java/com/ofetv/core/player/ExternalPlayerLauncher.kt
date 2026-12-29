package com.ofetv.core.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.ofetv.core.data.model.Channel

/**
 * Hands off a stream URL (with optional HTTP headers) to any installed external
 * Android video player (e.g., VLC, Nova, MX Player).
 */
object ExternalPlayerLauncher {

    fun launch(context: Context, channel: Channel): Boolean {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(channel.streamUrl), "video/*")
            putExtra("title", channel.name)
            val headers = mutableListOf<String>()
            channel.userAgent?.ifBlank { null }?.let {
                headers += "User-Agent"
                headers += it
            }
            channel.referrer?.ifBlank { null }?.let {
                headers += "Referer"
                headers += it
            }
            if (headers.isNotEmpty()) {
                putExtra("headers", headers.toTypedArray())
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(Intent.createChooser(intent, "Open stream with...").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
            true
        }.getOrDefault(false)
    }
}
