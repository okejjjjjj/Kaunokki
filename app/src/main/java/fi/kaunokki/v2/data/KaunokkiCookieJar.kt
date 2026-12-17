package fi.kaunokki.v2.data

import java.net.URI
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

object KaunokkiCookieJar {

    private val cookiesByHost = ConcurrentHashMap<String, ConcurrentHashMap<String, String>>()

    @Volatile
    private var activeSessionHost: String? = null

    @Volatile
    private var activeAuthHeader: String? = null

    private fun extractHost(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return runCatching { URI(url.trim()).host?.lowercase(Locale.ROOT) }.getOrNull()
    }

    fun setActiveSession(baseUrl: String?, authHeader: String?) {
        val host = extractHost(baseUrl)
        if (!host.isNullOrBlank()) {
            activeSessionHost = host
        }
        if (!authHeader.isNullOrBlank()) {
            activeAuthHeader = authHeader
        }
    }

    fun authHeaderFor(url: String): String? {
        val host = extractHost(url) ?: return null
        val sessionHost = activeSessionHost ?: return null
        return if (host == sessionHost) activeAuthHeader else null
    }

    fun saveFromHeaders(url: String, setCookieHeaders: List<String>) {
        if (setCookieHeaders.isEmpty()) return
        val host = extractHost(url) ?: return
        val jar = cookiesByHost.computeIfAbsent(host) { ConcurrentHashMap() }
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
                trimmed.startsWith("Max-Age=", ignoreCase = true) &&
                    (trimmed.substringAfter('=').trim().toLongOrNull() ?: 1L) <= 0L
            }
            if (expired || value.isEmpty()) {
                jar.remove(name)
            } else {
                jar[name] = value
            }
        }
    }

    fun getCookie(url: String): String? {
        val host = extractHost(url) ?: return null
        val jar = cookiesByHost[host] ?: return null
        if (jar.isEmpty()) return null
        return jar.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    fun clear() {
        cookiesByHost.clear()
        activeSessionHost = null
        activeAuthHeader = null
    }
}
