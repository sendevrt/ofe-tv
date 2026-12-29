package com.ofetv.core.data.analytics

import org.junit.Assert.assertEquals
import org.junit.Test

class AnalyticsTrackerTest {

    @Test
    fun `always attaches system=ofe-tv-android tag to event properties`() {
        val enriched = AnalyticsTracker.enrichProperties(
            mapOf("feature" to "multiview", "device_type" to "tv"),
        )

        assertEquals("ofe-tv-android", enriched["system"])
        assertEquals("multiview", enriched["feature"])
        assertEquals("tv", enriched["device_type"])

        // Even if caller passes a different system value, system=ofe-tv-android is enforced
        val overridden = AnalyticsTracker.enrichProperties(mapOf("system" to "other"))
        assertEquals("ofe-tv-android", overridden["system"])
    }
}
