package com.ofetv.app.analytics

import android.content.Context
import com.ofetv.app.BuildConfig
import com.ofetv.core.data.analytics.AnalyticsTracker
import com.posthog.PersonProfiles
import com.posthog.PostHog
import com.posthog.android.PostHogAndroid
import com.posthog.android.PostHogAndroidConfig
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PostHogAnalyticsTracker @Inject constructor(
    @ApplicationContext private val context: Context,
) : AnalyticsTracker {

    private val initialized = AtomicBoolean(false)

    override fun initialize() {
        val apiKey = BuildConfig.POSTHOG_API_KEY.trim()
        if (apiKey.isEmpty()) return
        if (!initialized.compareAndSet(false, true)) return

        val config = PostHogAndroidConfig(
            apiKey = apiKey,
            host = BuildConfig.POSTHOG_HOST.trim().ifEmpty { "https://us.i.posthog.com" },
        ).apply {
            personProfiles = PersonProfiles.NEVER
            captureApplicationLifecycleEvents = true
            captureScreenViews = false
            captureDeepLinks = false
        }

        PostHogAndroid.setup(context, config)
        // Register global super-property so all automatic & custom events carry system="ofe-tv"
        PostHog.register(AnalyticsTracker.SYSTEM_TAG_KEY, AnalyticsTracker.SYSTEM_TAG_VALUE)
    }

    override fun track(event: String, properties: Map<String, Any>) {
        if (!initialized.get()) return
        PostHog.capture(
            event = event,
            properties = AnalyticsTracker.enrichProperties(properties),
        )
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class AnalyticsModule {
    @Binds
    @Singleton
    abstract fun bindAnalyticsTracker(impl: PostHogAnalyticsTracker): AnalyticsTracker
}
