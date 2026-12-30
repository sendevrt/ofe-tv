package com.ofetv.desktop.data

import com.ofetv.desktop.DesktopBuildConfig
import io.sentry.Breadcrumb
import io.sentry.ITransaction
import io.sentry.Sentry
import io.sentry.SentryEvent
import io.sentry.SentryLevel
import io.sentry.SpanStatus
import io.sentry.protocol.SentryTransaction
import java.util.concurrent.atomic.AtomicBoolean

object DesktopSentryScrubber {
    private val urlRegex = Regex("""(?i)\b(?:https?|rtsp|rtmp|mms|udp|rtp|file)://[^\s"'<>]+""")
    private val credentialRegex = Regex("""(?i)\b(username|user|password|pass|pwd|token|api[_-]?key|secret)\s*([=:])\s*[^\s&;,"']+""")
    private val macRegex = Regex("""(?i)\b(?:[0-9a-f]{2}[:-]){5}[0-9a-f]{2}\b""")
    private val unixHomeRegex = Regex("""(?:/Users|/home)/[^/\s"'<>]+""")
    private val windowsHomeRegex = Regex("""(?i)[a-z]:\\Users\\[^\\\s"'<>]+""")

    fun scrub(input: String?): String? {
        if (input.isNullOrEmpty()) return input
        var out = input
        out = urlRegex.replace(out, "[REDACTED_URL]")
        out = credentialRegex.replace(out) { m -> "${m.groupValues[1]}${m.groupValues[2]}[REDACTED]" }
        out = macRegex.replace(out, "[REDACTED_MAC]")
        out = unixHomeRegex.replace(out, "[USER_HOME]")
        out = windowsHomeRegex.replace(out, "[USER_HOME]")
        return out
    }
}

/**
 * Privacy-preserving Sentry crash & performance reporter for macOS and Windows desktop builds.
 * Stays safely disabled when [DesktopBuildConfig.SENTRY_DSN] is blank.
 */
object DesktopSentry {
    private val initialized = AtomicBoolean(false)

    val osPlatform: String
        get() {
            val os = System.getProperty("os.name").orEmpty().lowercase()
            return when {
                os.contains("mac") -> "macos"
                os.contains("win") -> "windows"
                else -> "linux"
            }
        }

    val systemTag: String
        get() = when (osPlatform) {
            "macos" -> "ofe-tv-macos"
            "windows" -> "ofe-tv-windows"
            else -> "ofe-tv-desktop"
        }

    fun initialize() {
        val dsn = DesktopBuildConfig.SENTRY_DSN.trim()
        if (dsn.isEmpty()) return
        if (!initialized.compareAndSet(false, true)) return

        runCatching {
            Sentry.init { options ->
                options.dsn = dsn
                options.release = "ofe-tv-desktop@${DesktopBuildConfig.VERSION_NAME}"
                options.environment = "production"
                options.isSendDefaultPii = false
                options.tracesSampleRate = 0.2
                options.isEnableUncaughtExceptionHandler = true
                options.setBeforeSend { event, _ -> scrubEvent(event) }
                options.setBeforeBreadcrumb { crumb, _ -> scrubBreadcrumb(crumb) }
                options.setBeforeSendTransaction { tx, _ -> scrubTransaction(tx) }
            }

            Sentry.configureScope { scope ->
                scope.setTag("system", systemTag)
                scope.setTag("os_platform", osPlatform)
                scope.setTag("os_arch", System.getProperty("os.arch").orEmpty())
                scope.setTag("java_version", System.getProperty("java.version").orEmpty())
            }
            Sentry.startSession()
        }
    }

    fun setTag(key: String, value: String) {
        if (!initialized.get()) return
        runCatching { Sentry.setTag(key, DesktopSentryScrubber.scrub(value).orEmpty()) }
    }

    fun captureException(
        throwable: Throwable,
        category: String,
        extras: Map<String, String> = emptyMap(),
    ) {
        if (!initialized.get()) return
        runCatching {
            Sentry.withScope { scope ->
                scope.setTag("error_category", category)
                extras.forEach { (k, v) ->
                    scope.setExtra(k, DesktopSentryScrubber.scrub(v).orEmpty())
                }
                Sentry.captureException(throwable)
            }
        }
    }

    fun captureMessage(
        message: String,
        category: String,
        extras: Map<String, String> = emptyMap(),
    ) {
        if (!initialized.get()) return
        runCatching {
            Sentry.withScope { scope ->
                scope.setTag("error_category", category)
                extras.forEach { (k, v) ->
                    scope.setExtra(k, DesktopSentryScrubber.scrub(v).orEmpty())
                }
                Sentry.captureMessage(DesktopSentryScrubber.scrub(message).orEmpty(), SentryLevel.WARNING)
            }
        }
    }

    fun startTransaction(name: String, operation: String): ITransaction? {
        if (!initialized.get()) return null
        return runCatching { Sentry.startTransaction(name, operation) }.getOrNull()
    }

    fun finishTransaction(tx: ITransaction?, ok: Boolean) {
        if (tx == null) return
        runCatching {
            tx.status = if (ok) SpanStatus.OK else SpanStatus.INTERNAL_ERROR
            tx.finish()
        }
    }

    fun close() {
        if (!initialized.get()) return
        runCatching {
            Sentry.endSession()
            Sentry.flush(2_000)
            Sentry.close()
        }
    }

    private fun scrubEvent(event: SentryEvent): SentryEvent {
        event.message?.let { msg ->
            msg.message = DesktopSentryScrubber.scrub(msg.message)
            msg.formatted = DesktopSentryScrubber.scrub(msg.formatted)
        }
        event.exceptions?.forEach { ex ->
            ex.value = DesktopSentryScrubber.scrub(ex.value)
        }
        event.breadcrumbs?.forEach { scrubBreadcrumb(it) }
        event.request = null
        event.user = null
        return event
    }

    private fun scrubTransaction(tx: SentryTransaction): SentryTransaction {
        tx.request = null
        tx.user = null
        tx.breadcrumbs?.forEach { scrubBreadcrumb(it) }
        return tx
    }

    private fun scrubBreadcrumb(crumb: Breadcrumb): Breadcrumb {
        crumb.message = DesktopSentryScrubber.scrub(crumb.message)
        crumb.data.keys.toList().forEach { key ->
            val v = crumb.data[key]
            if (key.equals("url", ignoreCase = true) || key.equals("http.url", ignoreCase = true)) {
                crumb.setData(key, "[REDACTED_URL]")
            } else if (v is String) {
                crumb.setData(key, DesktopSentryScrubber.scrub(v).orEmpty())
            }
        }
        return crumb
    }
}
