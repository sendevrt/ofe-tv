package com.ofetv.core.data.analytics

/**
 * Anonymous, privacy-preserving product telemetry contract.
 * Never pass playlist URLs, credentials, MAC addresses, channel names, or watched titles.
 * Every emitted event automatically carries the `system = "ofe-tv-android"` tag.
 */
interface AnalyticsTracker {
    fun initialize()

    fun track(event: String, properties: Map<String, Any> = emptyMap())

    fun trackAppOpened(deviceType: String) {
        track(
            event = "app_opened",
            properties = mapOf("device_type" to deviceType),
        )
    }

    fun trackScreenViewed(screen: String, deviceType: String) {
        track(
            event = "screen_viewed",
            properties = mapOf(
                "screen" to screen,
                "device_type" to deviceType,
            ),
        )
    }

    fun trackPlaylistAdded(playlistType: String, deviceType: String) {
        track(
            event = "playlist_added",
            properties = mapOf(
                "playlist_type" to playlistType,
                "device_type" to deviceType,
            ),
        )
    }

    fun trackFeatureUsed(feature: String, deviceType: String) {
        track(
            event = "feature_used",
            properties = mapOf(
                "feature" to feature,
                "device_type" to deviceType,
            ),
        )
    }

    companion object {
        const val SYSTEM_TAG_KEY = "system"
        const val SYSTEM_TAG_VALUE = "ofe-tv-android"

        fun enrichProperties(properties: Map<String, Any>): Map<String, Any> =
            buildMap(properties.size + 1) {
                putAll(properties)
                put(SYSTEM_TAG_KEY, SYSTEM_TAG_VALUE)
            }
    }
}
