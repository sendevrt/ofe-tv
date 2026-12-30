package com.ofetv.core.data.analytics

/**
 * Privacy-preserving crash & performance diagnostics contract.
 * Implementations must scrub playlist URLs, credentials, MAC addresses,
 * channel names, and local user paths before transmitting any telemetry.
 */
interface CrashReporter {
    fun initialize(deviceType: String)

    fun setTag(key: String, value: String)

    fun addBreadcrumb(
        category: String,
        message: String,
        data: Map<String, String> = emptyMap(),
    )

    fun recordException(
        throwable: Throwable,
        category: String,
        extras: Map<String, String> = emptyMap(),
    )

    fun recordMessage(
        message: String,
        category: String,
        extras: Map<String, String> = emptyMap(),
    )

    fun startTransaction(name: String, operation: String): PerformanceHandle
}

interface PerformanceHandle {
    fun setTag(key: String, value: String)
    fun finish(ok: Boolean = true)
}

object NoOpPerformanceHandle : PerformanceHandle {
    override fun setTag(key: String, value: String) = Unit
    override fun finish(ok: Boolean) = Unit
}

/**
 * Redacts user-sensitive IPTV data (playlist/stream URLs, Xtream credentials,
 * Stalker MAC addresses, and OS user home paths) from diagnostic strings.
 */
object SentryPrivacyScrubber {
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
