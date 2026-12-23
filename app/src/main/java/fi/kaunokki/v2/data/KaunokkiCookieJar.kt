package fi.kaunokki.v2.data

import java.net.URI
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

object KaunokkiCookieJar {

    private val cookiesByHost = ConcurrentHashMap<String, ConcurrentHashMap<String, String>>()

    @Volatile
    private var activeBaseUrl: String? = null

    @Volatile
    private var activeSessionHost: String? = null

    @Volatile
    private var activeAuthHeader: String? = null

    private fun extractHost(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return runCatching { URI(url.trim()).host?.lowercase(Locale.ROOT) }.getOrNull()
    }

    private fun extractOrigin(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return runCatching {
            val u = URI(url.trim())
            val scheme = u.scheme?.lowercase(Locale.ROOT) ?: return@runCatching null
            val host = u.host?.lowercase(Locale.ROOT) ?: return@runCatching null
            if (u.port > 0) "$scheme://$host:${u.port}" else "$scheme://$host"
        }.getOrNull()
    }

    fun setActiveSession(baseUrl: String?, authHeader: String?) {
        val origin = extractOrigin(baseUrl)
        val host = extractHost(baseUrl)
        if (!origin.isNullOrBlank() && !host.isNullOrBlank()) {
            if (host != activeSessionHost) {
                activeAuthHeader = null
            }
            activeBaseUrl = origin
            activeSessionHost = host
        }
        activeAuthHeader = authHeader?.takeIf { it.isNotBlank() }
    }

    fun resolveUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return trimmed
        if (trimmed.startsWith("/")) {
            val base = activeBaseUrl?.trimEnd('/')
            if (!base.isNullOrBlank()) return "$base$trimmed"
        }
        return trimmed
    }

    fun authHeaderFor(url: String): String? {
        val host = extractHost(resolveUrl(url)) ?: return null
        val sessionHost = activeSessionHost ?: return null
        return if (host == sessionHost) activeAuthHeader else null
    }

    fun saveFromHeaders(url: String, setCookieHeaders: List<String>) {
        if (setCookieHeaders.isEmpty()) return
        val host = extractHost(url) ?: return
        val jar = cookiesByHost.computeIfAbsent(host) { ConcurrentHashMap() }
        val now = Instant.now()
        setCookieHeaders.forEach { rawHeader ->
            val parts = rawHeader.split(';')
            val firstPair = parts.firstOrNull()?.trim().orEmpty()
            val eqIdx = firstPair.indexOf('=')
            if (eqIdx <= 0) return@forEach
            val name = firstPair.substring(0, eqIdx).trim()
            val value = firstPair.substring(eqIdx + 1).trim()
            if (name.isEmpty()) return@forEach

            val expired = parts.drop(1).any { attr ->
                val trimmed = attr.trim()
                when {
                    trimmed.startsWith("Max-Age=", ignoreCase = true) ->
                        (trimmed.substringAfter('=').trim().toLongOrNull() ?: 1L) <= 0L
                    trimmed.startsWith("Expires=", ignoreCase = true) -> {
                        val expStr = trimmed.substringAfter('=').trim()
                        runCatching {
                            ZonedDateTime.parse(expStr, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().isBefore(now)
                        }.getOrDefault(false)
                    }
                    else -> false
                }
            }
            if (expired || value.isEmpty()) {
                jar.remove(name)
            } else {
                jar[name] = value
            }
        }
    }

    fun getCookie(url: String): String? {
        val host = extractHost(resolveUrl(url)) ?: return null
        val jar = cookiesByHost[host] ?: return null
        if (jar.isEmpty()) return null
        return jar.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    fun clear() {
        cookiesByHost.clear()
        activeBaseUrl = null
        activeSessionHost = null
        activeAuthHeader = null
    }
}
