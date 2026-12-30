package com.ofetv.app.analytics

import android.content.Context
import com.ofetv.app.BuildConfig
import com.ofetv.core.data.analytics.AnalyticsTracker
import com.ofetv.core.data.analytics.CrashReporter
import com.ofetv.core.data.analytics.NoOpPerformanceHandle
import com.ofetv.core.data.analytics.PerformanceHandle
import com.ofetv.core.data.analytics.SentryPrivacyScrubber
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.sentry.Breadcrumb
import io.sentry.ITransaction
import io.sentry.Sentry
import io.sentry.SentryEvent
import io.sentry.SentryLevel
import io.sentry.SpanStatus
import io.sentry.android.core.SentryAndroid
import io.sentry.protocol.SentryTransaction
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SentryCrashReporter @Inject constructor(
    @ApplicationContext private val context: Context,
) : CrashReporter {

    private val initialized = AtomicBoolean(false)

    override fun initialize(deviceType: String) {
        val dsn = BuildConfig.SENTRY_DSN.trim()
        if (dsn.isEmpty()) return
        if (!initialized.compareAndSet(false, true)) return

        SentryAndroid.init(context) { options ->
            options.dsn = dsn
            options.environment = if (BuildConfig.DEBUG) "debug" else "production"
            options.release = "ofe-tv-android@${BuildConfig.VERSION_NAME}+${BuildConfig.VERSION_CODE}"
            options.isSendDefaultPii = false
            options.isAttachScreenshot = false
            options.isAttachViewHierarchy = false
            options.isAnrEnabled = true
            options.anrTimeoutIntervalMillis = 5_000L
            options.isEnableAutoSessionTracking = true
            options.tracesSampleRate = if (BuildConfig.DEBUG) 1.0 else 0.2
            options.isEnableFramesTracking = true

            options.setBeforeSend { event, _ -> scrubEvent(event) }
            options.setBeforeBreadcrumb { breadcrumb, _ -> scrubBreadcrumb(breadcrumb) }
            options.setBeforeSendTransaction { tx, _ -> scrubTransaction(tx) }
        }

        Sentry.configureScope { scope ->
            scope.setTag(AnalyticsTracker.SYSTEM_TAG_KEY, AnalyticsTracker.SYSTEM_TAG_VALUE)
            scope.setTag("device_type", deviceType)
        }
    }

    override fun setTag(key: String, value: String) {
        if (!initialized.get()) return
        Sentry.setTag(key, SentryPrivacyScrubber.scrub(value).orEmpty())
    }

    override fun addBreadcrumb(category: String, message: String, data: Map<String, String>) {
        if (!initialized.get()) return
        val crumb = Breadcrumb().apply {
            this.category = category
            this.message = SentryPrivacyScrubber.scrub(message)
            this.level = SentryLevel.INFO
            data.forEach { (k, v) ->
                setData(k, SentryPrivacyScrubber.scrub(v).orEmpty())
            }
        }
        Sentry.addBreadcrumb(crumb)
    }

    override fun recordException(
        throwable: Throwable,
        category: String,
        extras: Map<String, String>,
    ) {
        if (!initialized.get()) return
        Sentry.withScope { scope ->
            scope.setTag("error_category", category)
            extras.forEach { (k, v) ->
                scope.setExtra(k, SentryPrivacyScrubber.scrub(v).orEmpty())
            }
            Sentry.captureException(throwable)
        }
    }

    override fun recordMessage(
        message: String,
        category: String,
        extras: Map<String, String>,
    ) {
        if (!initialized.get()) return
        Sentry.withScope { scope ->
            scope.setTag("error_category", category)
            extras.forEach { (k, v) ->
                scope.setExtra(k, SentryPrivacyScrubber.scrub(v).orEmpty())
            }
            Sentry.captureMessage(SentryPrivacyScrubber.scrub(message).orEmpty(), SentryLevel.WARNING)
        }
    }

    override fun startTransaction(name: String, operation: String): PerformanceHandle {
        if (!initialized.get()) return NoOpPerformanceHandle
        val tx = runCatching { Sentry.startTransaction(name, operation) }.getOrNull()
            ?: return NoOpPerformanceHandle
        return SentryPerformanceHandle(tx)
    }

    private fun scrubEvent(event: SentryEvent): SentryEvent {
        event.message?.let { msg ->
            msg.message = SentryPrivacyScrubber.scrub(msg.message)
            msg.formatted = SentryPrivacyScrubber.scrub(msg.formatted)
        }
        event.exceptions?.forEach { ex ->
            ex.value = SentryPrivacyScrubber.scrub(ex.value)
        }
        event.breadcrumbs?.forEach { crumb ->
            scrubBreadcrumb(crumb)
        }
        event.request = null
        event.user = null
        return event
    }

    private fun scrubTransaction(tx: SentryTransaction): SentryTransaction {
        tx.request = null
        tx.user = null
        tx.breadcrumbs?.forEach { crumb -> scrubBreadcrumb(crumb) }
        return tx
    }

    private fun scrubBreadcrumb(breadcrumb: Breadcrumb): Breadcrumb {
        breadcrumb.message = SentryPrivacyScrubber.scrub(breadcrumb.message)
        val keys = breadcrumb.data.keys.toList()
        keys.forEach { key ->
            val v = breadcrumb.data[key]
            if (key.equals("url", ignoreCase = true) || key.equals("http.url", ignoreCase = true)) {
                breadcrumb.setData(key, "[REDACTED_URL]")
            } else if (v is String) {
                breadcrumb.setData(key, SentryPrivacyScrubber.scrub(v).orEmpty())
            }
        }
        return breadcrumb
    }

    private class SentryPerformanceHandle(
        private val transaction: ITransaction,
    ) : PerformanceHandle {
        private val finished = AtomicBoolean(false)

        override fun setTag(key: String, value: String) {
            if (!finished.get()) {
                transaction.setTag(key, SentryPrivacyScrubber.scrub(value).orEmpty())
            }
        }

        override fun finish(ok: Boolean) {
            if (finished.compareAndSet(false, true)) {
                transaction.status = if (ok) SpanStatus.OK else SpanStatus.INTERNAL_ERROR
                transaction.finish()
            }
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class CrashReportingModule {
    @Binds
    @Singleton
    abstract fun bindCrashReporter(impl: SentryCrashReporter): CrashReporter
}
