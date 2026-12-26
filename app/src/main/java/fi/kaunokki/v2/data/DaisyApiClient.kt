package fi.kaunokki.v2.data

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.UnknownHostException
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.WeekFields
import java.util.Locale
import java.io.ByteArrayOutputStream
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import java.net.URI
import java.time.Instant
import java.time.ZonedDateTime
import java.util.concurrent.ConcurrentHashMap
import fi.kaunokki.v2.R

data class AuthSession(
    val authHeader: String?,
    val communeName: String?,
    val personId: String?
)

private data class RawHttpResponse(
    val code: Int,
    val body: String,
    val retryAfterMs: Long = 0L
)

object DaisyApiClient {

    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 18_000
    private const val MAX_RESPONSE_BYTES = 20 * 1024 * 1024
    private const val DEFAULT_RATE_LIMIT_MS = 60_000L
    private const val MAX_RETRY_AFTER_MS = 24L * 60L * 60L * 1000L
    private val rateLimitUntilByHost = ConcurrentHashMap<String, Long>()

    private val TIME_RANGE_REGEX = Regex("""(\d{1,2}[:.]\d{2})\s*[–\-]\s*(\d{1,2}[:.]\d{2})""")
    private val DELETE_ISO_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'00:00:00.000XXX")
    private val HOUR_UNIT_REGEX = Regex("""\d+\s*(?:h/kk|h\b|t/kk|tim|timmar|hour)""", RegexOption.IGNORE_CASE)
    private val DAY_CONTRACT_REGEX = Regex("""(?:\bpv\b|\bpäiväperust|\bhoitopäivä|\bdagar\b|\bdays\b|day-based|dagbaserad)""", RegexOption.IGNORE_CASE)
    private val authLock = Any()
    private val sessionEpoch = AtomicLong(0L)
    private val parallelExecutor = Executors.newFixedThreadPool(4) { r ->
        Thread(r, "kaunokki-net").apply { isDaemon = true }
    }

    fun clearCookies() {
        KaunokkiCookieJar.clear()
        sessionEpoch.incrementAndGet()
    }

    private fun hostOf(url: String): String? =
        runCatching { URI(url.trim()).host?.lowercase(Locale.ROOT) }.getOrNull()

    fun getRateLimitRemainingMs(baseUrl: String): Long {
        val host = hostOf(baseUrl) ?: return 0L
        val until = rateLimitUntilByHost[host] ?: return 0L
        val remaining = until - System.currentTimeMillis()
        if (remaining <= 0L) {
            rateLimitUntilByHost.remove(host, until)
            return 0L
        }
        return remaining
    }

    private fun recordRateLimit(url: String, retryAfterMs: Long): Long {
        val waitMs = if (retryAfterMs > 0L) {
            retryAfterMs.coerceIn(1_000L, MAX_RETRY_AFTER_MS)
        } else {
            DEFAULT_RATE_LIMIT_MS
        }
        hostOf(url)?.let { host ->
            rateLimitUntilByHost[host] = System.currentTimeMillis() + waitMs
        }
        return waitMs
    }

    internal fun parseRetryAfterMs(headerValue: String?): Long {
        val raw = headerValue?.trim().orEmpty()
        if (raw.isEmpty()) return 0L
        raw.toLongOrNull()?.let { seconds ->
            return if (seconds > 0L) {
                seconds.coerceAtMost(MAX_RETRY_AFTER_MS / 1000L) * 1000L
            } else {
                0L
            }
        }
        return runCatching {
            val target = ZonedDateTime.parse(raw, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant()
            val diffMs = target.toEpochMilli() - Instant.now().toEpochMilli()
            if (diffMs > 0L) diffMs.coerceAtMost(MAX_RETRY_AFTER_MS) else 0L
        }.getOrDefault(0L)
    }

    internal fun formatRetryWaitFi(waitMs: Long): String = when {
        waitMs < 60_000L -> "${((waitMs + 999L) / 1000L).coerceAtLeast(1L)} s"
        waitMs < 3_600_000L -> "${((waitMs + 59_999L) / 60_000L).coerceAtLeast(1L)} min"
        else -> "${((waitMs + 3_599_999L) / 3_600_000L).coerceAtLeast(1L)} h"
    }

    fun login(
        baseUrl: String,
        username: String,
        password: String,
        store: KaunokkiStore? = null
    ): ApiResult<AuthSession> {
        val cleanBase = baseUrl.trimEnd('/')
        val endpoint = "$cleanBase/api/auth/login"
        val primary = JSONObject().apply {
            put("UserName", username.trim())
            put("Password", password)
        }.toString()

        val first = executeAuthPost(endpoint, cleanBase, primary, null, null, store)
        if (first is ApiResult.Failure && first.httpCode == 400) {
            val fallback = JSONObject().apply {
                put("username", username.trim())
                put("password", password)
            }.toString()
            return executeAuthPost(endpoint, cleanBase, fallback, null, null, store)
        }
        return first
    }

    fun refreshSession(
        baseUrl: String,
        existingAuth: String?,
        store: KaunokkiStore? = null
    ): ApiResult<AuthSession> {
        val cleanBase = baseUrl.trimEnd('/')
        val cookie = KaunokkiCookieJar.getCookie(cleanBase)
        if (cookie.isNullOrBlank() && existingAuth.isNullOrBlank()) {
            return ApiResult.AuthError(KaunokkiStrings.get(R.string.api_err_no_session))
        }
        return executeAuthPost(
            "$cleanBase/api/auth/refresh-token",
            cleanBase,
            "{}",
            cookie,
            existingAuth,
            store
        )
    }

    fun ensureSession(
        baseUrl: String,
        username: String,
        password: String,
        store: KaunokkiStore
    ): ApiResult<AuthSession> = synchronized(authLock) {
        val refreshed = refreshSession(baseUrl, store.getAuthHeader(), store)
        if (refreshed is ApiResult.Ok) return@synchronized refreshed
        if (username.isBlank() || password.isBlank()) {
            return@synchronized ApiResult.AuthError(KaunokkiStrings.get(R.string.api_err_missing_creds))
        }
        login(baseUrl, username, password, store)
    }

    private fun executeHttp(
        method: String,
        fullUrl: String,
        cookieDomain: String,
        jsonBody: String?,
        cookie: String?,
        authHeader: String?,
        followRedirects: Boolean = false
    ): RawHttpResponse {
        var conn: HttpURLConnection? = null
        try {
            val sendBody = method == "POST" || method == "PUT" || (method == "DELETE" && jsonBody != null)
            conn = (URL(fullUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = followRedirects
                if (!cookie.isNullOrBlank()) setRequestProperty("Cookie", cookie)
                if (!authHeader.isNullOrBlank()) setRequestProperty("Authorization", authHeader)
                setRequestProperty("Accept", "application/json")
                setRequestProperty("X-Requested-With", "XMLHttpRequest")
                if (sendBody) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }
            }
            if (sendBody) {
                val payloadBytes = (jsonBody ?: "{}").toByteArray(Charsets.UTF_8)
                conn.outputStream.use { it.write(payloadBytes) }
            }

            val code = conn.responseCode
            val retryAfterMs = if (code == 429) parseRetryAfterMs(conn.getHeaderField("Retry-After")) else 0L
            val setCookies = conn.headerFields
                .filterKeys { it != null && it.equals("Set-Cookie", ignoreCase = true) }
                .values
                .flatten()
            if (setCookies.isNotEmpty()) {
                KaunokkiCookieJar.saveFromHeaders(cookieDomain, setCookies)
            }

            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = if (stream != null) {
                val out = ByteArrayOutputStream()
                stream.use { input ->
                    val buf = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > MAX_RESPONSE_BYTES) {
                            throw IllegalStateException(KaunokkiStrings.get(R.string.api_err_response_too_large))
                        }
                        out.write(buf, 0, n)
                    }
                }
                out.toString(Charsets.UTF_8.name())
            } else {
                ""
            }
            return RawHttpResponse(code, text, retryAfterMs)
        } finally {
            conn?.disconnect()
        }
    }

    private fun executeAuthPost(
        endpointUrl: String,
        baseUrl: String,
        jsonBody: String,
        cookie: String?,
        authHeader: String?,
        store: KaunokkiStore?
    ): ApiResult<AuthSession> {
        if (!endpointUrl.startsWith("https://", ignoreCase = true)) {
            return ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_https_only))
        }
        val activeCooldownMs = getRateLimitRemainingMs(baseUrl)
        if (activeCooldownMs > 0L) {
            return ApiResult.Failure(
                KaunokkiStrings.get(R.string.api_err_rate_limit, formatRetryWaitFi(activeCooldownMs)),
                429
            )
        }
        return try {
            val resp = executeHttp(
                method = "POST",
                fullUrl = endpointUrl,
                cookieDomain = baseUrl,
                jsonBody = jsonBody,
                cookie = cookie,
                authHeader = authHeader,
                followRedirects = false
            )
            if (resp.code == 429) {
                val waitMs = recordRateLimit(baseUrl, resp.retryAfterMs)
                return ApiResult.Failure(
                    KaunokkiStrings.get(R.string.api_err_rate_limit, formatRetryWaitFi(waitMs)),
                    429
                )
            }
            if (resp.code == 401 || resp.code == 403) {
                return ApiResult.AuthError(extractError(resp.body) ?: KaunokkiStrings.get(R.string.api_err_wrong_credentials))
            }
            if (resp.code !in 200..299) {
                return ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_http_generic, resp.code), resp.code)
            }

            val obj = try {
                JSONObject(resp.body)
            } catch (_: Throwable) {
                return ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_not_daisy), resp.code)
            }

            if (obj.has("Success") && !obj.optBoolean("Success", false)) {
                val detail = obj.optString("ErrorDetails", "")
                    .takeIf { it.isNotBlank() && it != "null" }
                    ?: KaunokkiStrings.get(R.string.api_err_wrong_credentials)
                return ApiResult.AuthError(detail)
            }

            val rawToken = obj.optString("Token", "")
                .ifBlank { obj.optString("token", "") }
                .ifBlank { obj.optString("accessToken", "") }

            val hasCookieAfter = !KaunokkiCookieJar.getCookie(baseUrl).isNullOrBlank()
            if (rawToken.isBlank() && !hasCookieAfter && !obj.has("Success")) {
                return ApiResult.AuthError(KaunokkiStrings.get(R.string.api_err_no_session_returned))
            }

            val newAuth = if (rawToken.isNotBlank()) {
                if (rawToken.startsWith("Bearer ", ignoreCase = true)) rawToken else "Bearer $rawToken"
            } else {
                authHeader
            }
            if (!newAuth.isNullOrBlank()) {
                store?.saveAuthHeader(newAuth)
            }
            KaunokkiCookieJar.setActiveSession(baseUrl, newAuth)

            val personId = obj.optString("PersonID", "")
                .ifBlank { obj.optString("UserId", "") }
                .takeIf { it.isNotBlank() && it != "null" }
            if (personId != null) {
                store?.savePersonId(personId)
            }

            sessionEpoch.incrementAndGet()
            val communeName = obj.optString("CommuneName", "").takeIf { it.isNotBlank() && it != "null" }
            ApiResult.Ok(AuthSession(newAuth, communeName, personId))
        } catch (_: UnknownHostException) {
            ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_host_not_found, baseUrl))
        } catch (e: Throwable) {
            ApiResult.Failure(
                KaunokkiStrings.get(R.string.api_err_connection, e.message ?: KaunokkiStrings.get(R.string.error_check_network))
            )
        }
    }

    private fun extractError(respText: String): String? {
        if (respText.isBlank()) return null
        return try {
            val obj = JSONObject(respText)
            obj.optString("ErrorDetails", "")
                .ifBlank { obj.optString("ErrorText", "") }
                .ifBlank { obj.optString("ExceptionMessage", "") }
                .ifBlank { obj.optString("Message", "") }
                .ifBlank { obj.optString("message", "") }
                .ifBlank { obj.optString("detail", "") }
                .ifBlank { obj.optString("title", "") }
                .takeIf { it.isNotBlank() && it != "null" && !it.equals("Unauthorized", ignoreCase = true) }
        } catch (_: Throwable) {
            null
        }
    }

    private fun extractHttpErrorDetail(respText: String): String? {
        extractError(respText)?.let { return it.take(180) }
        val trimmed = respText.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("<", ignoreCase = true) || trimmed.contains("<html", ignoreCase = true)) {
            return null
        }
        return trimmed.replace(TimeFormatHelper.WHITESPACE_REGEX, " ").take(160)
    }

    private fun checkJsonOperationError(respText: String): String? {
        val trimmed = respText.trim()
        if (!trimmed.startsWith("{")) return null
        return runCatching {
            val obj = JSONObject(trimmed)
            if (obj.has("Success") && !obj.optBoolean("Success", true)) {
                return@runCatching extractError(trimmed) ?: KaunokkiStrings.get(R.string.api_err_operation_failed)
            }
            if (obj.has("ErrorCode") && obj.optInt("ErrorCode", 0) != 0) {
                return@runCatching extractError(trimmed) ?: KaunokkiStrings.get(R.string.api_err_code, obj.optInt("ErrorCode", -1))
            }
            val errors = obj.optJSONArray("listErrors")
            if (errors != null && errors.length() > 0) {
                return@runCatching errors.opt(0)?.toString()?.cleanNull()?.ifBlank { KaunokkiStrings.get(R.string.api_err_operation_failed) }
            }
            if (obj.has("Code") && obj.optInt("Code", 0) != 0) {
                return@runCatching extractError(trimmed) ?: KaunokkiStrings.get(R.string.api_err_code, obj.optInt("Code", -1))
            }
            null
        }.getOrNull()
    }

    private fun requestRaw(
        method: String,
        baseUrl: String,
        path: String,
        jsonBody: String?,
        store: KaunokkiStore,
        allowRetryAuth: Boolean = true
    ): ApiResult<String> {
        val cleanBase = baseUrl.trimEnd('/')
        val fullUrl = if (path.startsWith("http")) path else "$cleanBase/${path.trimStart('/')}"
        val cookie = KaunokkiCookieJar.getCookie(cleanBase)
        val tokenBeforeCall = store.getAuthHeader()
        val epochBeforeCall = sessionEpoch.get()
        KaunokkiCookieJar.setActiveSession(cleanBase, tokenBeforeCall)

        if (!fullUrl.startsWith("https://", ignoreCase = true)) {
            return ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_https_only))
        }
        val activeCooldownMs = getRateLimitRemainingMs(cleanBase)
        if (activeCooldownMs > 0L) {
            return ApiResult.Failure(
                KaunokkiStrings.get(R.string.api_err_rate_limit, formatRetryWaitFi(activeCooldownMs)),
                429
            )
        }

        return try {
            val resp = executeHttp(
                method = method,
                fullUrl = fullUrl,
                cookieDomain = cleanBase,
                jsonBody = jsonBody,
                cookie = cookie,
                authHeader = tokenBeforeCall
            )

            if (resp.code == 429) {
                val waitMs = recordRateLimit(cleanBase, resp.retryAfterMs)
                return ApiResult.Failure(
                    KaunokkiStrings.get(R.string.api_err_rate_limit, formatRetryWaitFi(waitMs)),
                    429
                )
            }

            if (resp.code == 401 && allowRetryAuth && store.hasCompleteCredentials()) {
                val reAuthResult: ApiResult<Unit> = synchronized(authLock) {
                    val latestToken = store.getAuthHeader()
                    if (sessionEpoch.get() != epochBeforeCall || (!latestToken.isNullOrBlank() && latestToken != tokenBeforeCall)) {
                        // Another concurrent request already refreshed the session (token or cookie)
                        ApiResult.Ok(Unit)
                    } else {
                        when (val r = ensureSession(cleanBase, store.getUsername(), store.getPassword(), store)) {
                            is ApiResult.Ok -> ApiResult.Ok(Unit)
                            is ApiResult.AuthError -> r
                            is ApiResult.Failure -> r
                        }
                    }
                }
                return when (reAuthResult) {
                    is ApiResult.Ok -> requestRaw(method, cleanBase, path, jsonBody, store, allowRetryAuth = false)
                    is ApiResult.AuthError -> reAuthResult
                    is ApiResult.Failure -> reAuthResult
                }
            }

            if (resp.code == 403 && allowRetryAuth) {
                // HTTP 403 voi johtua myös pääsynestosta tai WAF-säännöstä: yritetään vain istunnon uusimista, ei automaattista salasanakirjautumista.
                val refreshResult: ApiResult<Unit> = synchronized(authLock) {
                    val latestToken = store.getAuthHeader()
                    if (sessionEpoch.get() != epochBeforeCall || (!latestToken.isNullOrBlank() && latestToken != tokenBeforeCall)) {
                        ApiResult.Ok(Unit)
                    } else {
                        when (val r = refreshSession(cleanBase, latestToken, store)) {
                            is ApiResult.Ok -> ApiResult.Ok(Unit)
                            is ApiResult.AuthError -> r
                            is ApiResult.Failure -> r
                        }
                    }
                }
                return when (refreshResult) {
                    is ApiResult.Ok -> requestRaw(method, cleanBase, path, jsonBody, store, allowRetryAuth = false)
                    is ApiResult.AuthError -> refreshResult
                    is ApiResult.Failure -> refreshResult
                }
            }

            if (resp.code in 200..299) {
                ApiResult.Ok(resp.body)
            } else if (resp.code == 401) {
                ApiResult.AuthError(KaunokkiStrings.get(R.string.api_err_session_expired_401))
            } else if (resp.code == 403) {
                ApiResult.AuthError(KaunokkiStrings.get(R.string.api_err_forbidden_403))
            } else {
                val detail = extractHttpErrorDetail(resp.body)
                val msg = if (!detail.isNullOrBlank()) {
                    KaunokkiStrings.get(R.string.api_err_server_http_detail, resp.code, path, detail)
                } else {
                    KaunokkiStrings.get(R.string.api_err_server_http, resp.code, path)
                }
                ApiResult.Failure(msg, resp.code)
            }
        } catch (_: UnknownHostException) {
            ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_server_unreachable))
        } catch (e: Throwable) {
            ApiResult.Failure(
                KaunokkiStrings.get(R.string.api_err_network, e.message ?: KaunokkiStrings.get(R.string.error_unknown))
            )
        }
    }

    // -------------------------------------------------------------------------
    // 1. CHILDREN + CALENDAR + NEXT NURSING TIME + OVERTIME (PARALLELIZED)
    // -------------------------------------------------------------------------
    fun fetchCalendarBundle(
        baseUrl: String,
        store: KaunokkiStore,
        pastDays: Long = 21,
        futureDays: Long = 49,
        includeSummaries: Boolean = true,
        selectedChildIdOverride: String? = null
    ): ApiResult<CalendarBundle> {
        val today = LocalDate.now()
        val monthStart = today.withDayOfMonth(1)
        val monthEnd = today.withDayOfMonth(today.lengthOfMonth())
        val rawStart = today.minusDays(pastDays)
        val rawEnd = today.plusDays(futureDays)
        val start = if (pastDays > 0 && monthStart.isBefore(rawStart)) monthStart else rawStart
        val end = if (monthEnd.isAfter(rawEnd)) monthEnd else rawEnd
        val month = String.format(Locale.US, "%02d", today.monthValue)

        val childrenFuture = CompletableFuture.supplyAsync(
            { requestRaw("GET", baseUrl, "/api/persons/getchildren/", null, store) },
            parallelExecutor
        )
        val calFuture = CompletableFuture.supplyAsync(
            { requestRaw("GET", baseUrl, "/api/nursingtimes/getnursingtimes2/$month/$start/$end", null, store) },
            parallelExecutor
        )
        val overtimeFuture = if (includeSummaries) {
            CompletableFuture.supplyAsync(
                { requestRaw("GET", baseUrl, "/api/nursingtimes/getmonthovertime", null, store) },
                parallelExecutor
            )
        } else null
        val currentYmKey = YearMonth.from(today).toString()
        val requestedChildId = selectedChildIdOverride ?: store.getSelectedChildId()
        val summaryFuture = if (includeSummaries) {
            CompletableFuture.supplyAsync(
                { fetchMonthSummaries(baseUrl, store, currentYmKey) },
                parallelExecutor
            )
        } else null

        fun <T> safeJoin(future: CompletableFuture<ApiResult<T>>): ApiResult<T> =
            runCatching { future.join() }.getOrElse { e ->
                val cause = e.cause ?: e
                ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_connection, cause.message ?: KaunokkiStrings.get(R.string.error_unknown)))
            }

        val childrenRes = safeJoin(childrenFuture)
        val calRes = safeJoin(calFuture)
        val overtimeRes = overtimeFuture?.let { safeJoin(it) }
        val summaryRes = summaryFuture?.let { safeJoin(it) }

        val children = mutableListOf<ChildInfo>()
        var shortestLock = ""
        var anyRtc = false
        var anyOpenWeekend = false

        when (childrenRes) {
            is ApiResult.AuthError -> return childrenRes
            is ApiResult.Failure -> return childrenRes
            is ApiResult.Ok -> {
                try {
                    val obj = JSONObject(childrenRes.data)
                    shortestLock = obj.optString("ShortestLockTime", "")
                    val arr = obj.optJSONArray("ListChildren")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val c = arr.optJSONObject(i) ?: continue
                            val id = c.optString("Id", "")
                                .ifBlank { c.optString("PersonId", "") }
                                .ifBlank { c.optString("ChildId", "") }
                            if (id.isBlank()) continue
                            val firstName = c.optString("FirstName", "").cleanNull()
                            val fullName = c.optString("Name", "").cleanNull()
                                .ifBlank { "$firstName ${c.optString("LastName", "").cleanNull()}".trim() }
                                .ifBlank { KaunokkiStrings.get(R.string.label_child_fallback) }

                            val placements = mutableListOf<ChildPlacement>()
                            val plArr = c.optJSONArray("Placements")
                            if (plArr != null) {
                                for (p in 0 until plArr.length()) {
                                    val pl = plArr.optJSONObject(p) ?: continue
                                    val isRtc = pl.optString("Type", "").equals("ROUND_THE_CLOCK", ignoreCase = true)
                                    val isOpenWk = isRtc || pl.optBoolean("IsOpenWeekend", false)
                                    if (isRtc) anyRtc = true
                                    if (isOpenWk) anyOpenWeekend = true
                                    placements.add(
                                        ChildPlacement(
                                            placementId = pl.optString("Id", ""),
                                            centre = pl.optString("Centre", "").cleanNull(),
                                            centreId = pl.optString("CentreId", "").cleanNull(),
                                            group = pl.optString("Group", "").cleanNull(),
                                            groupId = pl.optString("GroupId", "").cleanNull(),
                                            openTimes = pl.optString("OpenTimes", "").cleanNull(),
                                            isRoundTheClock = isRtc,
                                            checked = pl.optBoolean("Checked", false),
                                            isOpenWeekend = isOpenWk
                                        )
                                    )
                                }
                            }
                            val (photoUrl, photoB64) = extractOptionalPhotoFields(c)
                            children.add(
                                ChildInfo(
                                    id = id,
                                    name = fullName,
                                    firstName = firstName.ifBlank { fullName.substringBefore(",").trim() },
                                    placements = placements,
                                    combinedPlanId = c.optString("CombinedPlanId", "").cleanNull().ifBlank { null },
                                    vasuId = c.optString("VasuId", "").cleanNull().ifBlank { null },
                                    photoUrl = photoUrl,
                                    photoBase64 = photoB64
                                )
                            )
                        }
                    }
                } catch (e: Throwable) {
                    return ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_parse_children, e.message.orEmpty()))
                }
            }
        }

        val calObj = when (calRes) {
            is ApiResult.AuthError -> return calRes
            is ApiResult.Failure -> return calRes
            is ApiResult.Ok -> try {
                JSONObject(calRes.data)
            } catch (e: Throwable) {
                return ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_parse_calendar, e.message.orEmpty()))
            }
        }

        val calLock = calObj.optString("ShortestLockTime", "").cleanNull()
        if (calLock.isNotBlank()) shortestLock = calLock
        val lockDate = TimeFormatHelper.parseLockDate(shortestLock)
        val lockWindowEnd = lockDate?.plusDays(7) ?: today.plusDays(14)

        val effectiveChildId = if (requestedChildId.isNotBlank() && children.isNotEmpty() && children.none { it.id == requestedChildId }) {
            if (children.size == 1) children.first().id else ""
        } else {
            requestedChildId
        }
        val effectiveRtc = if (effectiveChildId.isNotBlank() && children.any { it.id == effectiveChildId }) {
            children.first { it.id == effectiveChildId }.hasRoundTheClock
        } else {
            anyRtc
        }
        val effectiveOpenWeekend = if (effectiveChildId.isNotBlank() && children.any { it.id == effectiveChildId }) {
            children.first { it.id == effectiveChildId }.hasOpenWeekend
        } else {
            anyOpenWeekend
        }
        val daysMap = linkedMapOf<String, CalendarDay>()

        val directDays = calObj.optJSONArray("NursingTimeDays")
        if (directDays != null && directDays.length() > 0) {
            for (i in 0 until directDays.length()) {
                val dObj = directDays.optJSONObject(i) ?: continue
                parseCalendarDay(dObj, 0, lockWindowEnd, effectiveChildId, children)?.let { daysMap[it.dateIso] = it }
            }
        }

        val weekList = calObj.optJSONArray("WeekList")
        if (weekList != null) {
            for (w in 0 until weekList.length()) {
                val wObj = weekList.optJSONObject(w) ?: continue
                val weekNum = wObj.optInt("WeekNumber", 0)
                val dayList = wObj.optJSONArray("DayList") ?: continue
                for (d in 0 until dayList.length()) {
                    val dObj = dayList.optJSONObject(d) ?: continue
                    val parsed = parseCalendarDay(dObj, weekNum, lockWindowEnd, effectiveChildId, children) ?: continue
                    val existing = daysMap[parsed.dateIso]
                    if (existing == null) {
                        daysMap[parsed.dateIso] = parsed
                    } else {
                        val mergedLocked = existing.isLocked || parsed.isLocked
                        val mergedNotSel = existing.isNotSelectable || parsed.isNotSelectable
                        val mergedCanEdit = !mergedLocked && !mergedNotSel
                        if ((existing.careStart == null && parsed.careStart != null) || (existing.childEntries.size < parsed.childEntries.size)) {
                            daysMap[parsed.dateIso] = parsed.copy(
                                isLocked = mergedLocked,
                                isNotSelectable = mergedNotSel,
                                isEmpty = parsed.isEmpty && mergedCanEdit
                            )
                        } else if (mergedLocked != existing.isLocked || mergedNotSel != existing.isNotSelectable || (weekNum > 0 && existing.weekNumber != weekNum)) {
                            daysMap[parsed.dateIso] = existing.copy(
                                isLocked = mergedLocked,
                                isNotSelectable = mergedNotSel,
                                isEmpty = existing.isEmpty && mergedCanEdit,
                                weekNumber = if (weekNum > 0) weekNum else existing.weekNumber
                            )
                        }
                    }
                }
            }
        }

        var isOvertimeAnyChild = false
        var detectedLimit = extractMonthlyHourLimit(calObj, effectiveChildId)
        if (overtimeRes is ApiResult.Ok && overtimeRes.data.trim().startsWith("{")) {
            runCatching {
                val ovObj = JSONObject(overtimeRes.data)
                isOvertimeAnyChild = ovObj.optBoolean("isOvertimeAnyChild", false)
                if (detectedLimit <= 0) {
                    detectedLimit = findHourLimitInJson(ovObj, depth = 0)
                }
            }
        }

        val serverSummariesByChild = (summaryRes as? ApiResult.Ok)?.data.orEmpty()
        val serverSummary = if (effectiveChildId.isNotBlank()) {
            serverSummariesByChild[effectiveChildId]
                ?: serverSummariesByChild.entries.firstOrNull { it.key.equals(effectiveChildId, ignoreCase = true) }?.value
                ?: serverSummariesByChild.values.firstOrNull()
        } else {
            serverSummariesByChild.values.firstOrNull { it.isOverBookingWarning }
                ?: serverSummariesByChild.values.maxByOrNull { it.spentMinutes }
                ?: serverSummariesByChild.values.firstOrNull()
        }
        if (serverSummary != null) {
            if (serverSummary.maxLimitHours > 0) {
                detectedLimit = serverSummary.maxLimitHours
            }
            if (serverSummary.isOverBookingWarning) {
                isOvertimeAnyChild = true
            }
        }
        if (effectiveChildId.isBlank() && serverSummariesByChild.values.any { it.isOverBookingWarning }) {
            isOvertimeAnyChild = true
        }

        val sortedDays = daysMap.values
            .filter { !it.dateIso.startsWith("0001") }
            .sortedBy { it.dateIso }

        return ApiResult.Ok(
            CalendarBundle(
                children = children,
                days = sortedDays,
                shortestLockTime = shortestLock,
                isRoundTheClock = effectiveRtc,
                isOvertimeAnyChild = isOvertimeAnyChild,
                detectedMonthlyHourLimit = detectedLimit,
                serverMonthSummary = serverSummary,
                serverMonthSummariesByChild = serverSummariesByChild,
                isOpenWeekend = effectiveOpenWeekend
            )
        )
    }

    private fun parseCalendarDay(
        obj: JSONObject,
        defaultWeek: Int,
        lockWindowEnd: LocalDate,
        selectedChildId: String,
        children: List<ChildInfo> = emptyList()
    ): CalendarDay? {
        val rawDate = obj.optString("Date", "")
        if (rawDate.length < 10) return null
        val iso = rawDate.substring(0, 10)
        val parsed = try {
            LocalDate.parse(iso)
        } catch (_: Throwable) {
            return null
        }

        val isWeekend = obj.optBoolean("IsWeekend", false)
        val isLocked = obj.optBoolean("IsLockedDate", false)
        val notSelectable = obj.optBoolean("NotSelectable", false)
        val holiday = obj.optString("WeekHoliday", "").cleanNull().ifBlank { null }
        val info = obj.optString("InfoToBeShown", "").cleanNull()
        val onVacation = obj.optBoolean("OnVacation", false) || obj.optBoolean("VacationPeriodFound", false)

        val ntArr = obj.optJSONArray("NursingTimes")
        val allNt = if (ntArr != null) (0 until ntArr.length()).mapNotNull { ntArr.optJSONObject(it) } else emptyList()
        val stArr = obj.optJSONArray("Statuses")
        val allSt = if (stArr != null) (0 until stArr.length()).mapNotNull { stArr.optJSONObject(it) } else emptyList()

        fun buildChildEntry(targetPid: String?): ChildDayEntry {
            val hasAnyNtPid = allNt.any { it.optString("PersonId", "").cleanNull().isNotBlank() }
            val matchingNt = if (!targetPid.isNullOrBlank()) {
                allNt.filter { nt ->
                    val pid = nt.optString("PersonId", "").cleanNull()
                    pid == targetPid || (pid.isBlank() && (!hasAnyNtPid || children.size <= 1))
                }
            } else {
                allNt
            }
            val rawIntervals = mutableListOf<CareTimeInterval>()
            matchingNt.forEach { nt ->
                val s = nt.optString("Start", "")
                val e = nt.optString("End", "")
                if (s.length >= 16 && e.length >= 16) {
                    val sDate = s.substring(0, 10)
                    val eDate = e.substring(0, 10)
                    val sHm = TimeFormatHelper.normalizeFlexibleTime(s.substring(11, 16), allow2400 = false)
                        ?: s.substring(11, 16)
                    val rawEHm = e.substring(11, 16)
                    val endsAtMidnight = rawEHm == TimeFormatHelper.DAY_END_API_TIME ||
                        rawEHm == TimeFormatHelper.DAY_END_SERVER_TIME ||
                        (rawEHm == "00:00" && (eDate > sDate || sHm != "00:00"))
                    val eHm = if (endsAtMidnight) {
                        TimeFormatHelper.DAY_END_API_TIME
                    } else {
                        TimeFormatHelper.normalizeFlexibleTime(rawEHm, allow2400 = true) ?: rawEHm
                    }
                    rawIntervals.add(CareTimeInterval(sHm, eHm))
                }
            }

            if (rawIntervals.isEmpty() && targetPid.isNullOrBlank() && info.isNotBlank()) {
                val m = TIME_RANGE_REGEX.find(info)
                if (m != null) {
                    val ns = TimeFormatHelper.normalizeFlexibleTime(m.groupValues[1], allow2400 = false)
                    val ne = TimeFormatHelper.normalizeFlexibleTime(m.groupValues[2], allow2400 = true)
                    if (ns != null && ne != null) {
                        val finalEnd = if (ne == "00:00" && ns != "00:00") TimeFormatHelper.DAY_END_API_TIME else ne
                        rawIntervals.add(CareTimeInterval(ns, finalEnd))
                    }
                }
            }

            val intervals = rawIntervals
                .distinct()
                .sortedWith(
                    compareBy<CareTimeInterval> { TimeFormatHelper.timeToMinutes(it.start, allow2400 = false) ?: 0 }
                        .thenBy { TimeFormatHelper.endTimeToMinutes(it.start, it.end) ?: 0 }
                )
            val cStart = intervals.firstOrNull()?.start
            val cEnd = intervals.firstOrNull()?.end
            val resMins = intervals.sumOf { it.durationMinutes }

            val hasAnyStatusPid = allSt.any { it.optString("PersonId", "").cleanNull().isNotBlank() }
            val inStamps = mutableListOf<String>()
            val outStamps = mutableListOf<String>()
            var stType: String? = null
            var matchedStCount = 0
            allSt.forEach { st ->
                val pid = st.optString("PersonId", "").cleanNull()
                if (!targetPid.isNullOrBlank()) {
                    if (pid.isNotBlank() && pid != targetPid) return@forEach
                    if (pid.isBlank() && hasAnyStatusPid && children.size > 1) return@forEach
                }
                val t = st.optString("Type", "").cleanNull()
                if (t == "S") {
                    stType = "S"
                    matchedStCount++
                } else if (t == "A") {
                    if (stType != "S") stType = "A"
                    matchedStCount++
                } else if (t == "I") {
                    val s = st.optString("Start", "")
                    val isMidnightPlaceholder = s.length >= 19 && s.substring(11, 19) == "00:00:00"
                    if (s.length >= 16 && !isMidnightPlaceholder) {
                        inStamps.add(s.substring(11, 16))
                        matchedStCount++
                    }
                } else if (t == "O") {
                    val e = st.optString("End", "")
                    val isEndOfDayPlaceholder = e.length >= 19 && e.substring(11, 19) == "23:59:59"
                    if (e.length >= 16 && !isEndOfDayPlaceholder) {
                        outStamps.add(e.substring(11, 16))
                        matchedStCount++
                    }
                }
            }

            inStamps.sort()
            outStamps.sort()
            val actIn = inStamps.firstOrNull()
            val actOut = outStamps.lastOrNull()
            var actMins = 0
            val pairs = minOf(inStamps.size, outStamps.size)
            for (i in 0 until pairs) {
                actMins += TimeFormatHelper.computeIntervalMinutes(inStamps[i], outStamps[i])
            }

            val hasTimes = matchingNt.isNotEmpty() || (cStart != null && cEnd != null)
            val hasStatuses = matchedStCount > 0
            val meaningfulInfo = info.isNotBlank() && !TimeFormatHelper.isDefaultInfoLabel(info)
            val hasInfo = meaningfulInfo && (targetPid.isNullOrBlank() || TimeFormatHelper.isCompDayText(info))
            val entryEmpty = !isLocked && !notSelectable && !hasTimes && !hasStatuses && !hasInfo

            return ChildDayEntry(
                childId = targetPid.orEmpty(),
                careStart = cStart,
                careEnd = cEnd,
                actualIn = actIn,
                actualOut = actOut,
                statusType = stType,
                infoText = if (hasInfo) info else "",
                reservedMinutes = resMins,
                actualMinutes = actMins,
                isEmpty = entryEmpty,
                careIntervals = intervals
            )
        }

        val childIdsToParse: List<String> = when {
            selectedChildId.isNotBlank() -> listOf(selectedChildId)
            children.isNotEmpty() -> children.map { it.id }
            else -> {
                val discovered = LinkedHashSet<String>()
                allNt.forEach { nt -> nt.optString("PersonId", "").cleanNull().takeIf { it.isNotBlank() }?.let { discovered.add(it) } }
                allSt.forEach { st -> st.optString("PersonId", "").cleanNull().takeIf { it.isNotBlank() }?.let { discovered.add(it) } }
                discovered.toList()
            }
        }

        val entries = if (childIdsToParse.isNotEmpty()) {
            childIdsToParse.map { cid -> buildChildEntry(cid) }
        } else {
            emptyList()
        }
        val primaryEntry = if (entries.isNotEmpty()) {
            entries.firstOrNull { it.hasCareTime || it.isSick || it.isAbsent || it.isCompDay } ?: entries.first()
        } else {
            buildChildEntry(null)
        }

        val isEmpty = if (entries.size > 1 && selectedChildId.isBlank()) {
            !isLocked && !notSelectable && entries.any { it.isEmpty }
        } else {
            primaryEntry.isEmpty
        }
        val weekNum = if (defaultWeek > 0) defaultWeek else parsed.get(WeekFields.ISO.weekOfWeekBasedYear())

        return CalendarDay(
            dateIso = iso,
            dateFi = TimeFormatHelper.formatApiDate(parsed),
            weekdayShort = TimeFormatHelper.weekdayShort(parsed),
            dayMonthShort = "${parsed.dayOfMonth}.${parsed.monthValue}.",
            weekNumber = weekNum,
            isWeekend = isWeekend,
            isLocked = isLocked,
            isNotSelectable = notSelectable,
            isEmpty = isEmpty,
            inLockWindow = !parsed.isAfter(lockWindowEnd),
            holidayName = holiday,
            infoText = info,
            careStart = primaryEntry.careStart,
            careEnd = primaryEntry.careEnd,
            actualIn = primaryEntry.actualIn,
            actualOut = primaryEntry.actualOut,
            statusType = primaryEntry.statusType,
            onVacation = onVacation,
            reservedMinutes = primaryEntry.reservedMinutes,
            actualMinutes = primaryEntry.actualMinutes,
            primaryChildId = primaryEntry.childId.takeIf { it.isNotBlank() },
            childEntries = entries,
            careIntervals = primaryEntry.careIntervals
        )
    }

    fun saveReservations(
        baseUrl: String,
        store: KaunokkiStore,
        children: List<ChildInfo>,
        targetChildIds: List<String>,
        specs: List<ReservationSpec>,
        deleteOld: Boolean
    ): ApiResult<String> {
        if (specs.isEmpty()) return ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_no_days_to_save))
        val ids = if (targetChildIds.isNotEmpty()) targetChildIds else children.map { it.id }
        if (ids.isEmpty()) return ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_no_child_id))
        val specsByChild = ids.associateWith { specs }
        return saveChildReservationsMap(baseUrl, store, children, specsByChild, deleteOld)
    }

    fun saveChildReservationsMap(
        baseUrl: String,
        store: KaunokkiStore,
        children: List<ChildInfo>,
        specsByChild: Map<String, List<ReservationSpec>>,
        deleteOld: Boolean
    ): ApiResult<String> {
        val nonEmpty = specsByChild.filter { it.key.isNotBlank() && it.value.isNotEmpty() }
        if (nonEmpty.isEmpty()) return ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_no_days_to_save))
        val allSpecs = nonEmpty.values.flatten()
        val firstDateFi = allSpecs.first().dateFi

        val placementByChild = children.associate { it.id to it.activePlacement?.placementId }
        val reservationsArr = JSONArray()
        for ((childId, childSpecs) in nonEmpty) {
            for (spec in childSpecs) {
                val placementId = if (spec.type == "I") placementByChild[childId] else null
                val apiEnd = if (spec.type == "I" && (TimeFormatHelper.isDayEndTime(spec.endTime) || spec.endTime == "00:00")) {
                    TimeFormatHelper.DAY_END_SERVER_TIME
                } else {
                    spec.endTime
                }
                reservationsArr.put(
                    JSONObject().apply {
                        put("PersonId", childId)
                        if (!placementId.isNullOrBlank()) {
                            put("PlacementId", placementId)
                        } else {
                            put("PlacementId", JSONObject.NULL)
                        }
                        put("Start", spec.startTime)
                        put("End", apiEnd)
                        put("Date", spec.dateFi)
                        put("Type", spec.type)
                    }
                )
            }
        }

        val payload = JSONObject().apply {
            put("MultiReservations", reservationsArr)
            put("DeleteOld", deleteOld)
            put("FocusDate", firstDateFi)
        }.toString()
        val res = requestRaw("POST", baseUrl, "/api/nursingtimes/savenursingtimes2/", payload, store)
        return when (res) {
            is ApiResult.AuthError -> res
            is ApiResult.Failure -> res
            is ApiResult.Ok -> {
                try {
                    val trimmed = res.data.trim()
                    val resultObj = if (trimmed.startsWith("[")) {
                        val arr = JSONArray(trimmed)
                        if (arr.length() > 1 && arr.opt(1) is JSONObject) arr.getJSONObject(1) else arr.optJSONObject(0)
                    } else {
                        JSONObject(trimmed)
                    }
                    val codeVal = resultObj?.optInt("Code", -1) ?: -1
                    val errors = resultObj?.optJSONArray("listErrors")
                    if (codeVal == 0 && (errors == null || errors.length() == 0)) {
                        val multiChild = nonEmpty.size > 1
                        val sickCount = allSpecs.filter { it.type == "S" }.map { it.dateFi }.distinct().size
                        val freeCount = allSpecs.filter { it.type == "A" }.map { it.dateFi }.distinct().size
                        val careCount = allSpecs.filter { it.type == "I" }.map { it.dateFi }.distinct().size
                        val suffix = if (multiChild) {
                            KaunokkiStrings.getQuantity(R.plurals.api_save_multi_child_suffix, nonEmpty.size, nonEmpty.size)
                        } else ""
                        val summary = when {
                            sickCount > 0 && careCount == 0 && freeCount == 0 ->
                                if (sickCount == 1) KaunokkiStrings.get(R.string.api_save_sick_single, firstDateFi, suffix)
                                else KaunokkiStrings.get(R.string.api_save_sick_multi, sickCount, suffix)
                            careCount > 0 && freeCount > 0 ->
                                KaunokkiStrings.get(R.string.api_save_care_and_free, careCount, freeCount, suffix)
                            freeCount > 0 ->
                                KaunokkiStrings.get(R.string.api_save_free_multi, freeCount, suffix)
                            careCount == 1 && allSpecs.size == 1 && !multiChild ->
                                KaunokkiStrings.get(R.string.api_save_single_time, allSpecs.first().startTime, allSpecs.first().endTime)
                            else ->
                                KaunokkiStrings.get(R.string.api_save_care_multi, careCount, suffix)
                        }
                        ApiResult.Ok(summary)
                    } else {
                        val errDetail = errors?.opt(0)?.toString() ?: KaunokkiStrings.get(R.string.api_err_code, codeVal)
                        ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_save_failed, errDetail))
                    }
                } catch (e: Throwable) {
                    ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_save_response, e.message.orEmpty()))
                }
            }
        }
    }

    fun saveLockedDayStatus(
        baseUrl: String,
        store: KaunokkiStore,
        children: List<ChildInfo>,
        targetChildIds: List<String>,
        dateFi: String,
        type: String // "S" = sairas, "A" = poissa
    ): ApiResult<String> {
        val label = if (type == "S") {
            KaunokkiStrings.get(R.string.status_marked_sick_date, dateFi)
        } else {
            KaunokkiStrings.get(R.string.status_marked_absent_date, dateFi)
        }
        val specs = listOf(ReservationSpec(dateFi = dateFi, startTime = "08:00", endTime = "16:00", type = type))
        val first = saveReservations(
            baseUrl = baseUrl,
            store = store,
            children = children,
            targetChildIds = targetChildIds,
            specs = specs,
            deleteOld = false
        )
        if (first is ApiResult.Ok) return ApiResult.Ok(label)
        if (first is ApiResult.AuthError) return first

        val retry = saveReservations(
            baseUrl = baseUrl,
            store = store,
            children = children,
            targetChildIds = targetChildIds,
            specs = specs,
            deleteOld = true
        )
        return when (retry) {
            is ApiResult.Ok -> ApiResult.Ok(label)
            else -> retry
        }
    }

    fun deleteReservations(
        baseUrl: String,
        store: KaunokkiStore,
        children: List<ChildInfo>,
        targetChildIds: List<String>,
        days: List<CalendarDay>
    ): ApiResult<String> {
        if (days.isEmpty()) return ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_no_days_to_delete))
        val ids = if (targetChildIds.isNotEmpty()) targetChildIds else children.map { it.id }
        if (ids.isEmpty()) return ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_no_child_id))

        val zone = ZoneId.systemDefault()
        val datesArr = JSONArray()
        days.forEach { d ->
            val formatted = runCatching {
                LocalDate.parse(d.dateIso).atStartOfDay(zone).format(DELETE_ISO_FMT)
            }.getOrElse { "${d.dateIso}T00:00:00.000+02:00" }
            datesArr.put(formatted)
        }

        val payload = JSONObject().apply {
            put("ChildIds", JSONArray(ids))
            put("ListDatesToDelete", datesArr)
            put("FocusDate", days.first().dateFi)
        }.toString()

        val res = requestRaw("DELETE", baseUrl, "/api/nursingtimes/deletemany2/", payload, store)
        return when (res) {
            is ApiResult.AuthError -> res
            is ApiResult.Failure -> res
            is ApiResult.Ok -> try {
                val obj = JSONObject(res.data)
                val codeVal = obj.optInt("Code", -1)
                val errors = obj.optJSONArray("listErrors")
                if (codeVal == 0 && (errors == null || errors.length() == 0)) {
                    val label = if (days.size == 1) {
                        KaunokkiStrings.get(R.string.toast_entry_deleted, days.first().weekdayShort, days.first().dayMonthShort)
                    } else {
                        KaunokkiStrings.get(R.string.api_delete_multi_days, days.size)
                    }
                    ApiResult.Ok(label)
                } else {
                    val errDetail = errors?.opt(0)?.toString() ?: KaunokkiStrings.get(R.string.api_err_code, codeVal)
                    ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_delete_failed, errDetail))
                }
            } catch (e: Throwable) {
                ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_delete_response, e.message.orEmpty()))
            }
        }
    }

    private fun extractMonthlyHourLimit(calObj: JSONObject, selectedChildId: String): Int {
        // 1. Check root level of calendar response
        val rootFound = findHourLimitInJson(calObj, depth = 0, skipDays = true)
        if (rootFound > 0) return rootFound

        // 2. Inspect CareTimeTest inside NursingTimeDays / WeekList
        val directDays = calObj.optJSONArray("NursingTimeDays")
        if (directDays != null) {
            for (i in 0 until directDays.length()) {
                val ctt = directDays.optJSONObject(i)?.optJSONArray("CareTimeTest") ?: continue
                val found = extractHourLimitFromCareTimeTest(ctt, selectedChildId)
                if (found > 0) return found
            }
        }
        val weekList = calObj.optJSONArray("WeekList")
        if (weekList != null) {
            for (w in 0 until weekList.length()) {
                val dList = weekList.optJSONObject(w)?.optJSONArray("DayList") ?: continue
                for (d in 0 until dList.length()) {
                    val ctt = dList.optJSONObject(d)?.optJSONArray("CareTimeTest") ?: continue
                    val found = extractHourLimitFromCareTimeTest(ctt, selectedChildId)
                    if (found > 0) return found
                }
            }
        }
        return 0
    }

    private fun extractHourLimitFromCareTimeTest(ctt: JSONArray, selectedChildId: String): Int {
        val objs = (0 until ctt.length()).mapNotNull { ctt.optJSONObject(it) }
        val preferred = if (selectedChildId.isNotBlank()) {
            objs.filter { it.optString("ChildId") == selectedChildId }.ifEmpty { objs }
        } else {
            objs
        }
        for (obj in preferred) {
            val found = findHourLimitInJson(obj, depth = 0)
            if (found > 0) return found
        }
        return 0
    }

    private fun findHourLimitInJson(node: Any?, depth: Int, skipDays: Boolean = false): Int {
        if (node == null || depth > 5) return 0
        when (node) {
            is JSONObject -> {
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    if (skipDays && (k == "NursingTimeDays" || k == "WeekList")) continue
                    val v = node.opt(k)
                    if (v is Number) {
                        val lower = k.lowercase(Locale.ROOT)
                        val isExcludedTime = lower.contains("overtime") ||
                            lower.contains("datetime") ||
                            lower.contains("timestamp") ||
                            lower.contains("starttime") ||
                            lower.contains("endtime")
                        val isLimitKey = !isExcludedTime &&
                            (lower.contains("hour") || lower.contains("caretime") || lower.contains("tunti") || lower.contains("timmar") || lower.contains("timgräns")) &&
                            (lower.contains("max") || lower.contains("limit") || lower.contains("contract") ||
                                lower.contains("agreed") || lower.contains("alloc") || lower.contains("month") ||
                                lower.contains("quota") || lower.contains("tier") || lower.contains("scope"))
                        if (isLimitKey) {
                            val num = v.toDouble()
                            if (num in 10.0..400.0) return num.toInt()
                        }
                    } else if (v is JSONObject || v is JSONArray) {
                        val sub = findHourLimitInJson(v, depth + 1, skipDays = false)
                        if (sub > 0) return sub
                    }
                }
            }
            is JSONArray -> {
                for (i in 0 until minOf(node.length(), 10)) {
                    val sub = findHourLimitInJson(node.opt(i), depth + 1, skipDays = false)
                    if (sub > 0) return sub
                }
            }
        }
        return 0
    }

    fun fetchMonthSummaries(
        baseUrl: String,
        store: KaunokkiStore,
        yearMonthKey: String
    ): ApiResult<Map<String, ServerMonthSummary>> {
        val ym = try {
            YearMonth.parse(yearMonthKey)
        } catch (_: Throwable) {
            return ApiResult.Ok(emptyMap())
        }
        val startStr = "${ym.atDay(1)}T00:00:00"
        val endStr = "${ym.atEndOfMonth()}T23:59:59"
        val res = requestRaw(
            "GET",
            baseUrl,
            "/api/nursingtimes/getSummary?start=$startStr&end=$endStr",
            null,
            store
        )
        return when (res) {
            is ApiResult.AuthError -> res
            is ApiResult.Failure -> res
            is ApiResult.Ok -> try {
                val root = JSONObject(res.data)
                val globalWarn = root.optBoolean("OneOrMoreChildrenOverBookingWarning", false)
                val arr = root.optJSONArray("ListChildStats") ?: return ApiResult.Ok(emptyMap())
                if (arr.length() == 0) return ApiResult.Ok(emptyMap())

                val allItems = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
                val singleItem = allItems.size == 1
                val out = linkedMapOf<String, ServerMonthSummary>()
                allItems.forEachIndexed { idx, item ->
                    val cid = item.optString("childPersonId", "").cleanNull().ifBlank { "_child_$idx" }
                    val serviceNeed = item.optString("serviceneedType", "").cleanNull()
                    val category = item.optString("paymentcategory", "").cleanNull()
                    val spentRaw = item.optString("spentHoursOrDays", "").cleanNull()
                    val maxRaw = item.optString("maxSpendAvailable", "").cleanNull()
                    val freeRaw = item.optString("freeHours", "").cleanNull()
                    val childWarn = item.optBoolean("specificChildOverBookingWarning", if (singleItem) globalWarn else false)
                    val hasHourHint = HOUR_UNIT_REGEX.containsMatchIn(serviceNeed) ||
                        HOUR_UNIT_REGEX.containsMatchIn(spentRaw) ||
                        HOUR_UNIT_REGEX.containsMatchIn(category)
                    val hasDayContractHint = DAY_CONTRACT_REGEX.containsMatchIn(serviceNeed) ||
                        DAY_CONTRACT_REGEX.containsMatchIn(spentRaw)
                    val isHourBased = hasHourHint || !hasDayContractHint

                    val maxHoursDouble = if (isHourBased) {
                        TimeFormatHelper.parseDecimalNumber(maxRaw)
                            ?: TimeFormatHelper.parseFinnishDurationMinutes(category)?.let { it / 60.0 }
                    } else {
                        null
                    }
                    val maxLimitMins = if (maxHoursDouble != null && maxHoursDouble > 0.0) {
                        (maxHoursDouble * 60.0).toInt()
                    } else {
                        0
                    }
                    val spentMins = if (isHourBased) {
                        TimeFormatHelper.parseFinnishDurationMinutes(spentRaw) ?: -1
                    } else {
                        -1
                    }
                    out[cid] = ServerMonthSummary(
                        yearMonthKey = yearMonthKey,
                        childId = item.optString("childPersonId", "").cleanNull(),
                        serviceNeedType = serviceNeed,
                        paymentCategory = category,
                        spentLabel = spentRaw,
                        spentMinutes = spentMins,
                        maxLimitMinutes = maxLimitMins,
                        maxLimitHours = maxHoursDouble?.toInt() ?: 0,
                        freeHoursLabel = freeRaw,
                        isOverBookingWarning = if (singleItem) (childWarn || globalWarn) else childWarn,
                        isHourBased = isHourBased
                    )
                }
                ApiResult.Ok(out)
            } catch (e: Throwable) {
                ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_parse_summary, e.message.orEmpty()))
            }
        }
    }

    // -------------------------------------------------------------------------
    // 2. MAIN STATS
    // -------------------------------------------------------------------------
    fun fetchMainStats(baseUrl: String, store: KaunokkiStore): ApiResult<MainStats> {
        val body = JSONObject().apply {
            store.getPersonId()?.let { put("PersonID", it) }
        }.toString()
        val res = requestRaw("POST", baseUrl, "/api/persons/getmainstats2", body, store)
        return when (res) {
            is ApiResult.AuthError -> res
            is ApiResult.Failure -> res
            is ApiResult.Ok -> try {
                val obj = JSONObject(res.data)
                obj.optString("PersonID", "").cleanNull().takeIf { it.isNotBlank() }?.let {
                    store.savePersonId(it)
                }
                val perms = obj.optInt("TotalUnansweredPermissions", 0) +
                    obj.optInt("TotalUnansweredChildPermPermissions", 0) +
                    obj.optInt("UnansweredParentConsents", 0) +
                    obj.optInt("UnansweredShortTermPermissions", 0)
                ApiResult.Ok(
                    MainStats(
                        unreadThreads = obj.optInt("NotReadThreads", 0),
                        unansweredPermissions = perms,
                        availableDiscussionDates = obj.optInt("AvailableDiscussionBookableDatesCount", 0)
                    )
                )
            } catch (e: Throwable) {
                ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_parse_stats, e.message.orEmpty()))
            }
        }
    }

    // -------------------------------------------------------------------------
    // 3. BULLETINS (Ilmoitukset)
    // -------------------------------------------------------------------------
    fun fetchBulletins(baseUrl: String, store: KaunokkiStore): ApiResult<List<BulletinItem>> {
        val res = requestRaw("GET", baseUrl, "/api/bulletinboards?type=parent", null, store)
        return when (res) {
            is ApiResult.AuthError -> res
            is ApiResult.Failure -> res
            is ApiResult.Ok -> try {
                val arr = JSONArray(res.data)
                val list = mutableListOf<BulletinItem>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val rec = o.optJSONObject("Recipient")
                    val recName = rec?.optString("Name", "")?.cleanNull() ?: ""
                    val recType = rec?.optString("Type", "")?.cleanNull() ?: ""
                    val recipientLabel = when {
                        recName.isBlank() -> ""
                        recType.equals("group", ignoreCase = true) -> KaunokkiStrings.get(R.string.contacts_group_name, recName)
                        else -> recName
                    }
                    list.add(
                        BulletinItem(
                            id = o.optString("Id", "$i"),
                            title = o.optString("Title", "").cleanNull(),
                            content = o.optString("Content", "").cleanNull(),
                            dateIso = o.optString("Date", "").cleanNull(),
                            startIso = o.optString("Start", "").cleanNull(),
                            endIso = o.optString("End", "").cleanNull(),
                            recipientName = recipientLabel,
                            attachmentCount = o.optJSONArray("ListAttachments")?.length() ?: 0
                        )
                    )
                }
                ApiResult.Ok(list)
            } catch (e: Throwable) {
                ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_parse_bulletins, e.message.orEmpty()))
            }
        }
    }

    // -------------------------------------------------------------------------
    // 4. MESSAGES (Viestit: lista, ketju, merkitse kaikki luetuiksi)
    // -------------------------------------------------------------------------
    fun fetchMessageList(baseUrl: String, store: KaunokkiStore): ApiResult<List<MessageThreadSummary>> {
        val res = requestRaw("POST", baseUrl, "/api/Messages/GetMessageList2/", "{}", store)
        return when (res) {
            is ApiResult.AuthError -> res
            is ApiResult.Failure -> res
            is ApiResult.Ok -> try {
                val root = JSONObject(res.data)
                val arr = root.optJSONArray("listMessage") ?: JSONArray()
                val out = mutableListOf<MessageThreadSummary>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val senderObj = o.optJSONObject("MessageSender")
                    val sender = senderObj?.optString("DisplayName", "")?.cleanNull()
                        ?.ifBlank { senderObj.optString("Name", "").cleanNull() }
                        ?: ""
                    out.add(
                        MessageThreadSummary(
                            threadId = o.optString("ThreadId", ""),
                            title = o.optString("Title", "").cleanNull().ifBlank { KaunokkiStrings.get(R.string.messages_no_subject) },
                            preview = o.optString("PartContent", "").cleanNull().replace("\r\n", " ").replace("\n", " ").trim(),
                            senderName = sender,
                            newestSaved = o.optString("NewestSaved", "").cleanNull(),
                            messageCount = o.optInt("CountMessages", 1),
                            unreadCount = o.optInt("CountNotReadMessages", 0),
                            attachmentCount = o.optInt("CountAttachment", 0)
                        )
                    )
                }
                ApiResult.Ok(out)
            } catch (e: Throwable) {
                ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_parse_messages, e.message.orEmpty()))
            }
        }
    }

    fun fetchMessageThread(
        baseUrl: String,
        store: KaunokkiStore,
        threadId: String
    ): ApiResult<MessageThreadDetail> {
        val body = JSONObject().apply {
            put("ThreadId", threadId)
            put("MessageId", "")
            put("HideRecipients", true)
        }.toString()
        val res = requestRaw("POST", baseUrl, "/api/Messages/GetMessageThread2", body, store)
        return when (res) {
            is ApiResult.AuthError -> res
            is ApiResult.Failure -> res
            is ApiResult.Ok -> try {
                val root = JSONObject(res.data)
                val participants = mutableListOf<String>()
                val pArr = root.optJSONArray("listThreadParticipants")
                if (pArr != null) {
                    for (i in 0 until pArr.length()) {
                        val n = pArr.optJSONObject(i)?.optString("Name", "")?.cleanNull()
                        if (!n.isNullOrBlank()) participants.add(n)
                    }
                }
                val myPersonId = store.getPersonId()
                val msgs = mutableListOf<MessageItem>()
                val mArr = root.optJSONArray("listMessageModels") ?: JSONArray()
                for (i in 0 until mArr.length()) {
                    val m = mArr.optJSONObject(i) ?: continue
                    val senderObj = m.optJSONObject("MessageSender")
                    val senderId = senderObj?.optString("Id", "")?.cleanNull() ?: ""
                    val senderName = senderObj?.optString("DisplayName", "")?.cleanNull()
                        ?.ifBlank { senderObj.optString("Name", "").cleanNull() }
                        ?: ""
                    val type = m.optString("Type", "").cleanNull()
                    val isOutgoing = (!myPersonId.isNullOrBlank() && senderId.equals(myPersonId, ignoreCase = true)) ||
                        type.equals("O", ignoreCase = true)

                    val attachments = mutableListOf<MessageAttachment>()
                    val attArr = m.optJSONArray("ListAttachments")
                    if (attArr != null) {
                        for (a in 0 until attArr.length()) {
                            val ao = attArr.optJSONObject(a) ?: continue
                            attachments.add(
                                MessageAttachment(
                                    id = ao.optClean("Id", "$a"),
                                    fileName = ao.optClean("FileName")
                                        .ifBlank { ao.optClean("Name", KaunokkiStrings.get(R.string.messages_attachment_fallback, a + 1)) },
                                    fileType = ao.optClean("MimeType")
                                        .ifBlank { ao.optClean("FileType") }
                                )
                            )
                        }
                    }

                    msgs.add(
                        MessageItem(
                            id = m.optString("Id", "$i"),
                            threadId = m.optString("ThreadId", threadId),
                            senderName = senderName,
                            title = m.optString("Title", "").cleanNull(),
                            content = m.optString("Content", "").cleanNull(),
                            saved = m.optString("Saved", "").cleanNull(),
                            isOutgoing = isOutgoing,
                            denyReply = m.optBoolean("DenyReply", false),
                            attachments = attachments
                        )
                    )
                }
                ApiResult.Ok(
                    MessageThreadDetail(
                        threadId = threadId,
                        denyReply = root.optBoolean("DenyReply", false),
                        massThread = root.optBoolean("MassThread", false),
                        participants = participants,
                        messages = msgs
                    )
                )
            } catch (e: Throwable) {
                ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_parse_thread, e.message.orEmpty()))
            }
        }
    }

    fun markAllMessagesRead(baseUrl: String, store: KaunokkiStore): ApiResult<Unit> {
        val res = requestRaw("POST", baseUrl, "/api/messages/setthreadread/all", "", store)
        return when (res) {
            is ApiResult.Ok -> ApiResult.Ok(Unit)
            is ApiResult.AuthError -> res
            is ApiResult.Failure -> res
        }
    }

    fun downloadAttachment(
        baseUrl: String,
        store: KaunokkiStore,
        fileId: String,
        mimeType: String
    ): ApiResult<String> {
        val payload = JSONObject().apply {
            put("FileId", fileId)
            put("FileType", "ATTACHMENT")
            put("FileMimeType", mimeType.ifBlank { "application/octet-stream" })
        }.toString()
        val first = requestRaw("POST", baseUrl, "/api/files/downloadFile", payload, store)
        if (first is ApiResult.Ok && first.data.isNotBlank()) return first
        if (first is ApiResult.AuthError) return first
        return requestRaw("POST", baseUrl, "/api/files/previewFile", payload, store)
    }

    fun fetchMessageRecipients(baseUrl: String, store: KaunokkiStore): ApiResult<List<ChildMessageRecipients>> {
        val res = requestRaw("GET", baseUrl, "/api/messages/getlistofmessagerecipients/", null, store)
        return when (res) {
            is ApiResult.AuthError -> res
            is ApiResult.Failure -> res
            is ApiResult.Ok -> try {
                val arr = JSONArray(res.data)
                val out = mutableListOf<ChildMessageRecipients>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val recArr = o.optJSONArray("Recipients") ?: JSONArray()
                    val recs = mutableListOf<MessageRecipient>()
                    for (r in 0 until recArr.length()) {
                        val ro = recArr.optJSONObject(r) ?: continue
                        val rid = ro.optClean("Id")
                        val rName = ro.optClean("Name")
                        if (rid.isBlank() && rName.isBlank()) continue
                        recs.add(
                            MessageRecipient(
                                id = rid,
                                type = ro.optClean("Type"),
                                name = rName
                            )
                        )
                    }
                    out.add(
                        ChildMessageRecipients(
                            childId = o.optClean("PersonId"),
                            childName = o.optClean("Name"),
                            recipients = recs
                        )
                    )
                }
                ApiResult.Ok(out)
            } catch (e: Throwable) {
                ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_parse_recipients, e.message.orEmpty()))
            }
        }
    }

    fun sendNewMessage(
        baseUrl: String,
        store: KaunokkiStore,
        recipients: List<MessageRecipient>,
        title: String,
        content: String
    ): ApiResult<Unit> {
        if (recipients.isEmpty()) return ApiResult.Failure(KaunokkiStrings.get(R.string.messages_validation_recipient))
        val cleanTitle = title.trim()
        val cleanContent = content.trim()
        if (cleanTitle.isEmpty()) return ApiResult.Failure(KaunokkiStrings.get(R.string.messages_validation_subject))
        if (cleanContent.isEmpty()) return ApiResult.Failure(KaunokkiStrings.get(R.string.messages_validation_body))

        val today = LocalDate.now()
        val startStr = "${today}T00:00:00"
        val endStr = "${today.plusYears(1)}T00:00:00"
        val recArr = JSONArray().apply {
            recipients.forEach { r ->
                val normType = if (r.type.equals("transport_centre", ignoreCase = true)) "centre" else r.type
                put(JSONObject().apply {
                    put("Id", r.id)
                    put("Type", normType)
                })
            }
        }
        val payload = JSONObject().apply {
            put("ListRecipients", recArr)
            put("Title", cleanTitle)
            put("Content", cleanContent)
            put("Start", startStr)
            put("End", endStr)
        }.toString()

        val res = requestRaw("POST", baseUrl, "/api/Messages/PostSendMessage", payload, store)
        return when (res) {
            is ApiResult.Ok -> {
                val err = checkJsonOperationError(res.data)
                if (err != null) ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_send_message, err))
                else ApiResult.Ok(Unit)
            }
            is ApiResult.AuthError -> res
            is ApiResult.Failure -> res
        }
    }

    fun replyToThread(
        baseUrl: String,
        store: KaunokkiStore,
        threadId: String,
        isMassThread: Boolean,
        content: String
    ): ApiResult<String?> {
        val cleanContent = content.trim()
        if (cleanContent.isEmpty()) return ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_reply_empty))
        val today = LocalDate.now()
        val startStr = "${today}T00:00:00"
        val endStr = "${today.plusYears(1)}T00:00:00"

        val payload = JSONObject().apply {
            if (isMassThread) {
                put("SplitThreadId", threadId)
                put("ThreadId", JSONObject.NULL)
            } else {
                put("ThreadId", threadId)
            }
            put("Content", cleanContent)
            put("Start", startStr)
            put("End", endStr)
        }.toString()

        val res = requestRaw("POST", baseUrl, "/api/Messages/PostSendMessage", payload, store)
        return when (res) {
            is ApiResult.AuthError -> res
            is ApiResult.Failure -> res
            is ApiResult.Ok -> {
                val err = checkJsonOperationError(res.data)
                if (err != null) return ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_send_reply, err))
                val returnedThreadId = runCatching {
                    val trimmed = res.data.trim()
                    if (trimmed.startsWith("{")) {
                        val o = JSONObject(trimmed)
                        o.optClean("ThreadId").ifBlank { o.optClean("Id") }.ifBlank { null }
                    } else null
                }.getOrNull()
                ApiResult.Ok(returnedThreadId)
            }
        }
    }

    fun setThreadRead(baseUrl: String, store: KaunokkiStore, threadId: String): ApiResult<Unit> {
        val payload = JSONObject().apply { put("Data", threadId) }.toString()
        val res = requestRaw("POST", baseUrl, "/api/messages/setthreadread/", payload, store)
        return when (res) {
            is ApiResult.Ok -> ApiResult.Ok(Unit)
            is ApiResult.AuthError -> res
            is ApiResult.Failure -> res
        }
    }

    fun deleteMessageThread(baseUrl: String, store: KaunokkiStore, threadId: String): ApiResult<Unit> {
        val res = requestRaw("DELETE", baseUrl, "/api/messages/thread/$threadId", null, store)
        return when (res) {
            is ApiResult.Ok -> ApiResult.Ok(Unit)
            is ApiResult.AuthError -> res
            is ApiResult.Failure -> res
        }
    }

    // -------------------------------------------------------------------------
    // 5. CENTRE / PLACEMENT INFO (Päiväkotitiedot)
    // -------------------------------------------------------------------------
    fun fetchCentreInfos(baseUrl: String, store: KaunokkiStore): ApiResult<List<CentreInfo>> {
        val res = requestRaw("GET", baseUrl, "/api/centre/getcentreinfos", null, store)
        return when (res) {
            is ApiResult.AuthError -> res
            is ApiResult.Failure -> res
            is ApiResult.Ok -> try {
                val arr = JSONArray(res.data)
                val out = mutableListOf<CentreInfo>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val openObj = o.optJSONObject("OpenTime")
                    val groups = mutableListOf<GroupInfo>()
                    val gArr = o.optJSONArray("GroupInfoList")
                    if (gArr != null) {
                        for (g in 0 until gArr.length()) {
                            val go = gArr.optJSONObject(g) ?: continue
                            val openTimes = mutableListOf<String>()
                            val otArr = go.optJSONArray("GroupOpenTimeList")
                            if (otArr != null) {
                                for (k in 0 until otArr.length()) {
                                    otArr.optString(k, "").cleanNull().takeIf { it.isNotBlank() }?.let { openTimes.add(it) }
                                }
                            }
                            val kids = mutableListOf<ChildPlacementSummary>()
                            val kArr = go.optJSONArray("ChildPlInfoList")
                            if (kArr != null) {
                                for (k in 0 until kArr.length()) {
                                    val ko = kArr.optJSONObject(k) ?: continue
                                    kids.add(
                                        ChildPlacementSummary(
                                            childId = ko.optString("ChildId", "").cleanNull(),
                                            childName = ko.optString("ChildName", "").cleanNull(),
                                            start = TimeFormatHelper.formatIsoToFiDate(ko.optString("PlacementStart", "").cleanNull()),
                                            end = TimeFormatHelper.formatIsoToFiDate(ko.optString("PlacementEnd", "").cleanNull())
                                        )
                                    )
                                }
                            }
                            groups.add(
                                GroupInfo(
                                    groupName = go.optString("GroupName", "").cleanNull(),
                                    groupPhone = go.optString("GroupPhone", "").cleanNull(),
                                    openTimes = openTimes,
                                    children = kids
                                )
                            )
                        }
                    }
                    out.add(
                        CentreInfo(
                            centreName = o.optString("CentreName", "").cleanNull(),
                            centreAddress = o.optString("CentreAddress", "").cleanNull(),
                            centrePhone = o.optString("CentrePhone", "").cleanNull(),
                            managerName = o.optString("ManagerName", "").cleanNull(),
                            managerPhone = o.optString("ManagerPhone", "").cleanNull(),
                            openType = openObj?.optString("CentreOpenType", "")?.cleanNull() ?: "",
                            openTimes = openObj?.optString("OpenTimes", "")?.cleanNull() ?: "",
                            groups = groups
                        )
                    )
                }
                ApiResult.Ok(out)
            } catch (e: Throwable) {
                ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_parse_centres, e.message.orEmpty()))
            }
        }
    }

    // -------------------------------------------------------------------------
    // 6. DISCUSSION TIMES (Keskusteluajat)
    // -------------------------------------------------------------------------
    fun fetchDiscussionTimes(
        baseUrl: String,
        store: KaunokkiStore,
        children: List<ChildInfo>
    ): ApiResult<List<DiscussionChildInfo>> {
        val res = requestRaw("GET", baseUrl, "/api/discussion/discussiontimes", null, store)
        return when (res) {
            is ApiResult.AuthError -> res
            is ApiResult.Failure -> res
            is ApiResult.Ok -> try {
                val root = JSONObject(res.data)
                val arr = root.optJSONArray("ChildDiscussions") ?: JSONArray()
                val nameById = children.associate { it.id to it.name }
                val out = mutableListOf<DiscussionChildInfo>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val cid = o.optString("ChildId", "").cleanNull()
                    val discArr = o.optJSONArray("Discussions")
                    val summaries = mutableListOf<String>()
                    if (discArr != null) {
                        for (d in 0 until discArr.length()) {
                            val dObj = discArr.optJSONObject(d)
                            if (dObj != null) {
                                val start = TimeFormatHelper.formatIsoToFiDateTime(
                                    dObj.optString("Start", dObj.optString("Date", ""))
                                )
                                val title = dObj.optString("Title", dObj.optString("Name", "")).cleanNull()
                                val line = listOf(start, title).filter { it.isNotBlank() }.joinToString(" · ")
                                if (line.isNotBlank()) summaries.add(line)
                            }
                        }
                    }
                    out.add(
                        DiscussionChildInfo(
                            childId = cid,
                            childName = nameById[cid] ?: KaunokkiStrings.get(R.string.label_child_fallback),
                            bookableTimesAvailable = o.optBoolean("BookableTimesAvailable", false),
                            bookedTimesInFuture = o.optInt("BookedTimesInFuture", 0),
                            discussionsSummary = summaries
                        )
                    )
                }
                ApiResult.Ok(out)
            } catch (e: Throwable) {
                ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_parse_discussions, e.message.orEmpty()))
            }
        }
    }

    // -------------------------------------------------------------------------
    // 7. GROWTH FOLDER (Pedagoginen dokumentaatio)
    // -------------------------------------------------------------------------
    fun fetchGrowthFolders(
        baseUrl: String,
        store: KaunokkiStore,
        childId: String,
        groupIds: List<String>,
        sorting: String = "NEW"
    ): ApiResult<List<GrowthFolderItem>> {
        val body = JSONObject().apply {
            put("groupIds", JSONArray(groupIds))
            put("ChildId", childId)
            put("type", "IMAGEFOLDER")
            put("sorting", sorting)
        }.toString()
        val res = requestRaw("POST", baseUrl, "/api/GrowthFolder/Folders", body, store)
        return when (res) {
            is ApiResult.AuthError -> res
            is ApiResult.Failure -> res
            is ApiResult.Ok -> try {
                val root = JSONObject(res.data)
                val arr = root.optJSONArray("listgrowthfolder") ?: JSONArray()
                val out = mutableListOf<GrowthFolderItem>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val folder = o.optJSONObject("imageStoreFolder") ?: continue
                    out.add(
                        GrowthFolderItem(
                            id = folder.optString("Id", "$i"),
                            name = folder.optString("Name", "Kansio").cleanNull(),
                            description = folder.optString("Description", "").cleanNull(),
                            saved = folder.optString("Saved", folder.optString("CreatedAt", "")).cleanNull(),
                            thumbnailBase64 = o.optString("Base64Image", "").cleanNull().ifBlank { null },
                            thumbnailUrl = o.optString("S3CoverThumbnailUrl", "").cleanNull().ifBlank { null },
                            folderType = folder.optString("Foldertype", "").cleanNull()
                        )
                    )
                }
                ApiResult.Ok(out)
            } catch (e: Throwable) {
                ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_parse_growth, e.message.orEmpty()))
            }
        }
    }

    fun fetchGrowthFolderImages(
        baseUrl: String,
        store: KaunokkiStore,
        folderId: String,
        childId: String
    ): ApiResult<List<GrowthImageItem>> {
        var res = requestRaw("GET", baseUrl, "/api/GrowthFolder/Images/$childId/$folderId", null, store)
        if (res is ApiResult.Failure && (res.httpCode == 400 || res.httpCode == 404)) {
            res = requestRaw("GET", baseUrl, "/api/GrowthFolder/Images/$folderId/$childId", null, store)
        }
        return when (res) {
            is ApiResult.AuthError -> res
            is ApiResult.Failure -> res
            is ApiResult.Ok -> try {
                val arr = JSONArray(res.data)
                val out = mutableListOf<GrowthImageItem>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    out.add(
                        GrowthImageItem(
                            id = o.optString("Id", "$i"),
                            title = o.optString("Title", o.optString("Name", "")).cleanNull(),
                            description = o.optString("Description", "").cleanNull(),
                            saved = o.optString("Saved", o.optString("CreatedAt", "")).cleanNull(),
                            imageUrl = o.optString("S3Url", o.optString("Url", "")).cleanNull().ifBlank { null },
                            base64 = o.optString("Base64Image", o.optString("ImageBase64", "")).cleanNull().ifBlank { null }
                        )
                    )
                }
                ApiResult.Ok(out)
            } catch (e: Throwable) {
                ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_parse_folder_images, e.message.orEmpty()))
            }
        }
    }

    // -------------------------------------------------------------------------
    // 8. COMBINED PLAN / VASU (Varhaiskasvatussuunnitelma)
    // -------------------------------------------------------------------------
    fun fetchCombinedPlan(
        baseUrl: String,
        store: KaunokkiStore,
        childId: String,
        combinedPlanId: String? = null
    ): ApiResult<CombinedPlanInfo> {
        var res = requestRaw("GET", baseUrl, "/api/combinedplan/getcombinedplan/$childId", null, store)
        if (res is ApiResult.Failure && (res.httpCode == 400 || res.httpCode == 404) && !combinedPlanId.isNullOrBlank() && combinedPlanId != childId) {
            res = requestRaw("GET", baseUrl, "/api/combinedplan/getcombinedplan/$combinedPlanId", null, store)
        }
        return when (res) {
            is ApiResult.AuthError -> res
            is ApiResult.Failure -> res
            is ApiResult.Ok -> try {
                val o = JSONObject(res.data)
                val guardians = listOf(
                    o.optString("Guardian1Name", "").cleanNull(),
                    o.optString("Guardian2Name", "").cleanNull()
                ).filter { it.isNotBlank() }
                val teachers = listOf(
                    o.optString("EceTeacherName", "").cleanNull(),
                    o.optString("PsTeacherName", "").cleanNull()
                ).filter { it.isNotBlank() }

                val learningAreas = mutableListOf<PlanTextBlock>()
                val laArr = o.optJSONArray("LearningAreas")
                if (laArr != null) {
                    for (i in 0 until laArr.length()) {
                        val la = laArr.optJSONObject(i) ?: continue
                        val combinedText = listOf(
                            la.optString("Parent", "").cleanNull().takeIf { it.isNotBlank() }?.let { KaunokkiStrings.get(R.string.vasu_role_guardian, it) },
                            la.optString("Employee", "").cleanNull().takeIf { it.isNotBlank() }?.let { KaunokkiStrings.get(R.string.vasu_role_staff, it) },
                            la.optString("Child", "").cleanNull().takeIf { it.isNotBlank() }?.let { KaunokkiStrings.get(R.string.vasu_role_child, it) }
                        ).filterNotNull().joinToString("\n\n")
                        learningAreas.add(
                            PlanTextBlock(
                                title = la.optString("Title", "").cleanNull(),
                                subtitle = la.optString("SubTitle", "").cleanNull(),
                                text = combinedText,
                                saved = la.optString("ParentSaved", la.optString("EmployeeSaved", "")).cleanNull()
                            )
                        )
                    }
                }

                fun parseEvalBlocks(parentObj: JSONObject?): List<PlanTextBlock> {
                    val list = mutableListOf<PlanTextBlock>()
                    val arr = parentObj?.optJSONArray("EvaluationSections") ?: return list
                    for (i in 0 until arr.length()) {
                        val s = arr.optJSONObject(i) ?: continue
                        list.add(
                            PlanTextBlock(
                                title = s.optString("Label", "").cleanNull(),
                                subtitle = "",
                                text = s.optString("MainText", "").cleanNull(),
                                saved = s.optString("MainTextSaved", "").cleanNull()
                            )
                        )
                    }
                    return list
                }

                ApiResult.Ok(
                    CombinedPlanInfo(
                        planId = o.optString("PlanId", "").cleanNull(),
                        childName = o.optString("ChildName", "").cleanNull(),
                        childBirthDate = o.optString("ChildBirthDate", "").cleanNull(),
                        centreName = o.optString("CentreName", "").cleanNull(),
                        groupName = o.optString("GroupName", "").cleanNull(),
                        guardians = guardians,
                        teachers = teachers,
                        otherPersonnel = o.optString("OtherPersonnel", "").cleanNull(),
                        groupObjectives = o.optString("GroupVasuObjectives", "").cleanNull(),
                        groupValues = o.optString("GroupVasuValues", "").cleanNull(),
                        prepSectionTitle = o.optString("LearningAreasSectionTitle", KaunokkiStrings.get(R.string.vasu_prep_default_title)).cleanNull(),
                        prepModified = o.optString("LearningAreasModificationDate", "").cleanNull(),
                        discussionSectionTitle = o.optString("DiscussionSectionTitle", KaunokkiStrings.get(R.string.vasu_discussion_default_title)).cleanNull(),
                        discussionModified = o.optString("DiscussionModificationDate", "").cleanNull(),
                        learningAreas = learningAreas,
                        discussionObjectives = parseEvalBlocks(o.optJSONObject("DiscussionObjectives")),
                        discussionOtherItems = parseEvalBlocks(o.optJSONObject("DiscussionOtherItems"))
                    )
                )
            } catch (e: Throwable) {
                ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_parse_vasu, e.message.orEmpty()))
            }
        }
    }

    // -------------------------------------------------------------------------
    // 9. PERMISSIONS (Huoltajan ja lasten luvat & suostumukset)
    // -------------------------------------------------------------------------
    private fun parsePermissionPayload(rawJson: String): Pair<List<PermissionQuestion>, String?> {
        val trimmed = rawJson.trim()
        val arr: JSONArray
        var announcement: String? = null
        if (trimmed.startsWith("[")) {
            arr = JSONArray(trimmed)
        } else {
            val root = JSONObject(trimmed)
            arr = root.optJSONArray("MunicipalPermissionQuestions")
                ?: root.optJSONArray("municipalPermissionQuestions")
                ?: JSONArray()
            announcement = root.optString("MunicipalAnnouncementText", "")
                .ifBlank { root.optString("municipalAnnouncementText", "") }
                .cleanNull()
                .ifBlank { null }
        }
        val out = mutableListOf<PermissionQuestion>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val ans: Boolean? = when {
                o.has("AnswerStatus") && !o.isNull("AnswerStatus") -> o.optBoolean("AnswerStatus")
                o.has("answerStatus") && !o.isNull("answerStatus") -> o.optBoolean("answerStatus")
                else -> null
            }
            val cid = o.optString("ChildPersonId", "")
                .ifBlank { o.optString("childPersonId", "") }
                .cleanNull()
                .ifBlank { null }
            val qName = o.optString("QuestionName", "")
                .ifBlank { o.optString("questionName", "") }
                .cleanNull()
            if (qName.isBlank()) continue
            out.add(
                PermissionQuestion(
                    questionId = o.optString("QuestionId", "")
                        .ifBlank { o.optString("questionId", "$i") }
                        .cleanNull(),
                    questionName = qName,
                    answerStatus = ans,
                    priority = o.optInt("Priority", o.optInt("priority", i)),
                    childPersonId = cid
                )
            )
        }
        return out.sortedBy { it.priority } to announcement
    }

    fun fetchPermissionQuestions(
        baseUrl: String,
        store: KaunokkiStore,
        children: List<ChildInfo> = emptyList()
    ): ApiResult<PermissionsBundle> {
        val parentRes = requestRaw("GET", baseUrl, "/api/municipalpermissionquestions/parent/", null, store)
        var parentQuestions = emptyList<PermissionQuestion>()
        var announcement: String? = null
        var firstError: ApiResult<Nothing>? = null

        when (parentRes) {
            is ApiResult.AuthError -> return parentRes
            is ApiResult.Failure -> firstError = parentRes
            is ApiResult.Ok -> runCatching {
                val (qs, ann) = parsePermissionPayload(parentRes.data)
                parentQuestions = qs
                if (!ann.isNullOrBlank()) announcement = ann
            }
        }

        val targetChildren: List<Pair<String, String>> = if (children.isNotEmpty()) {
            children.map { it.id to it.displayName }
        } else {
            val savedId = store.getSelectedChildId()
            if (savedId.isNotBlank()) listOf(savedId to KaunokkiStrings.get(R.string.label_child_fallback)) else emptyList()
        }

        val childSections = mutableListOf<ChildPermissionsSection>()
        for ((cid, cName) in targetChildren) {
            var cRes = requestRaw("GET", baseUrl, "/api/municipalpermissionquestions/child/$cid", null, store)
            if (cRes is ApiResult.Failure && (cRes.httpCode == 400 || cRes.httpCode == 404)) {
                cRes = requestRaw("GET", baseUrl, "/api/municipalpermissionquestions/child/$cid/", null, store)
            }
            when (cRes) {
                is ApiResult.AuthError -> return cRes
                is ApiResult.Failure -> if (firstError == null) firstError = cRes
                is ApiResult.Ok -> runCatching {
                    val (qs, ann) = parsePermissionPayload(cRes.data)
                    if (!ann.isNullOrBlank() && announcement.isNullOrBlank()) announcement = ann
                    if (qs.isNotEmpty()) {
                        childSections.add(
                            ChildPermissionsSection(
                                childId = cid,
                                childName = cName,
                                questions = qs
                            )
                        )
                    }
                }
            }
        }

        if (parentQuestions.isEmpty() && childSections.isEmpty() && firstError != null) {
            return firstError
        }
        return ApiResult.Ok(
            PermissionsBundle(
                parentQuestions = parentQuestions,
                childSections = childSections,
                announcementText = announcement
            )
        )
    }

    // -------------------------------------------------------------------------
    // 10. CHILD PROFILE INFO, GUARDIANS & BACKUP PICKUP PERSONS (Varahakijat)
    // -------------------------------------------------------------------------
    fun fetchChildProfileInfo(
        baseUrl: String,
        store: KaunokkiStore,
        childId: String
    ): ApiResult<ChildProfileInfo> {
        val res = requestRaw("GET", baseUrl, "/api/persons/getchildinfo/$childId", null, store)
        return when (res) {
            is ApiResult.AuthError -> res
            is ApiResult.Failure -> res
            is ApiResult.Ok -> try {
                val root = JSONObject(res.data)
                val phones = mutableListOf<String>()
                val pArr = root.optJSONArray("Phonenumbers")
                if (pArr != null) {
                    for (i in 0 until pArr.length()) {
                        val num = pArr.optJSONObject(i)?.optString("Number", "")?.cleanNull()
                        if (!num.isNullOrBlank()) phones.add(num)
                    }
                }
                val guardians = mutableListOf<GuardianContactInfo>()
                val backups = mutableListOf<BackupPersonInfo>()
                val gArr = root.optJSONArray("ParentsInfo")
                if (gArr != null) {
                    for (i in 0 until gArr.length()) {
                        val g = gArr.optJSONObject(i) ?: continue
                        val personId = g.optString("PersonID", "")
                            .cleanNull()
                            .ifBlank { g.optString("Id", "").cleanNull() }
                        val type = g.optString("Type", "").cleanNull()
                        val priority = g.optInt("Priority", 0)
                        val name = g.optString("Name", "").cleanNull()
                        var firstName = g.optString("FirstName", "").cleanNull()
                        var lastName = g.optString("LastName", "").cleanNull()
                        if (firstName.isBlank() && lastName.isBlank() && name.isNotBlank()) {
                            if (name.contains(",")) {
                                lastName = name.substringBefore(",").trim()
                                firstName = name.substringAfter(",").trim()
                            } else {
                                firstName = name.substringBefore(" ").trim()
                                lastName = name.substringAfter(" ", "").trim()
                            }
                        }

                        var homePhone = ""
                        var homePhoneId: String? = null
                        var workPhone = ""
                        var workPhoneId: String? = null

                        val gPhones = g.optJSONArray("Phonenumbers")
                        if (gPhones != null) {
                            for (p in 0 until gPhones.length()) {
                                val po = gPhones.optJSONObject(p) ?: continue
                                val pType = po.optInt("Type", 0)
                                val pNum = po.optString("Number", "").cleanNull()
                                val pId = po.optString("ID", "")
                                    .cleanNull()
                                    .ifBlank { po.optString("Id", "").cleanNull() }
                                    .ifBlank { null }
                                if (pType == 1) {
                                    if (workPhone.isBlank() || pNum.isNotBlank()) {
                                        workPhone = pNum
                                        workPhoneId = pId
                                    }
                                } else if (pType == 0 || homePhone.isBlank()) {
                                    if (homePhone.isBlank() || pNum.isNotBlank()) {
                                        homePhone = pNum
                                        homePhoneId = pId
                                    }
                                }
                            }
                        }
                        if (homePhone.isBlank()) {
                            g.optJSONObject("HomePhone")?.let { hp ->
                                homePhone = hp.optString("Number", "").cleanNull()
                                homePhoneId = hp.optString("ID", "")
                                    .cleanNull()
                                    .ifBlank { hp.optString("Id", "").cleanNull() }
                                    .ifBlank { null }
                            }
                        }
                        if (workPhone.isBlank()) {
                            g.optJSONObject("WorkPhone")?.let { wp ->
                                workPhone = wp.optString("Number", "").cleanNull()
                                workPhoneId = wp.optString("ID", "")
                                    .cleanNull()
                                    .ifBlank { wp.optString("Id", "").cleanNull() }
                                    .ifBlank { null }
                            }
                        }

                        val isBackup = priority >= 10 || (type.isNotBlank() && !type.equals("P", ignoreCase = true))
                        if (isBackup) {
                            if (personId.isNotBlank() || firstName.isNotBlank() || lastName.isNotBlank()) {
                                backups.add(
                                    BackupPersonInfo(
                                        id = personId,
                                        firstName = firstName,
                                        lastName = lastName,
                                        phone = homePhone,
                                        phoneId = homePhoneId,
                                        workPhone = workPhone,
                                        priority = priority
                                    )
                                )
                            }
                        } else if (name.isNotBlank() || firstName.isNotBlank()) {
                            val street = g.optString("StreetAddress", "").cleanNull()
                            val postal = g.optString("PostalCode", "").cleanNull()
                            val city = g.optString("City", "").cleanNull()
                            val fullAddr = listOf(street, listOf(postal, city).filter { it.isNotBlank() }.joinToString(" "))
                                .filter { it.isNotBlank() }
                                .joinToString(", ")
                            guardians.add(
                                GuardianContactInfo(
                                    personId = personId,
                                    name = name.ifBlank { "$lastName, $firstName".trim(',', ' ') },
                                    phone = homePhone,
                                    phoneId = homePhoneId,
                                    workPhone = workPhone,
                                    workPhoneId = workPhoneId,
                                    email = g.optString("EmailAddress", "").cleanNull(),
                                    streetAddress = street,
                                    postalCode = postal,
                                    city = city,
                                    address = fullAddr,
                                    allowEmailMessage = g.optBoolean("allowEmailMessage", false),
                                    allowPushMessage = g.optBoolean("allowPushMessage", true),
                                    allowView = g.optBoolean("allowView", true),
                                    priority = priority,
                                    rawJson = g.toString()
                                )
                            )
                        }
                    }
                }
                val (pUrl, pB64) = extractOptionalPhotoFields(root)
                ApiResult.Ok(
                    ChildProfileInfo(
                        childId = childId,
                        allergy = root.optString("Allergy", "").cleanNull(),
                        phones = phones,
                        guardians = guardians.sortedBy { it.priority },
                        backupPersons = backups.sortedBy { it.priority },
                        photoUrl = pUrl,
                        photoBase64 = pB64
                    )
                )
            } catch (e: Throwable) {
                ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_parse_child_profile, e.message.orEmpty()))
            }
        }
    }

    fun saveGuardianInfo(
        baseUrl: String,
        store: KaunokkiStore,
        childId: String,
        allGuardians: List<GuardianContactInfo>,
        updated: GuardianContactInfo
    ): ApiResult<String> {
        val parentsArr = JSONArray()
        allGuardians.forEach { g ->
            val obj = if (g.rawJson.isNotBlank()) {
                runCatching { JSONObject(g.rawJson) }.getOrElse { JSONObject() }
            } else {
                JSONObject()
            }
            if (g.personId == updated.personId) {
                obj.put("PersonID", updated.personId)
                obj.put("Name", updated.name)
                obj.put("EmailAddress", updated.email.trim())
                obj.put("StreetAddress", updated.streetAddress.trim())
                obj.put("PostalCode", updated.postalCode.trim())
                obj.put("City", updated.city.trim())
                obj.put("allowEmailMessage", updated.allowEmailMessage)
                obj.put("allowPushMessage", updated.allowPushMessage)
                obj.put("allowView", updated.allowView)
                if (!obj.has("Type") || obj.isNull("Type")) obj.put("Type", "P")

                val existingPhones = obj.optJSONArray("Phonenumbers")
                val newPhones = JSONArray()
                // Preserve any non-0, non-1 phone entries untouched
                if (existingPhones != null) {
                    for (i in 0 until existingPhones.length()) {
                        val po = existingPhones.optJSONObject(i) ?: continue
                        val pt = po.optInt("Type", -1)
                        if (pt != 0 && pt != 1) newPhones.put(po)
                    }
                }
                if (updated.phone.isNotBlank() || !updated.phoneId.isNullOrBlank()) {
                    newPhones.put(
                        JSONObject().apply {
                            if (!updated.phoneId.isNullOrBlank()) put("ID", updated.phoneId)
                            put("Number", updated.phone.trim())
                            put("Type", 0)
                        }
                    )
                }
                if (updated.workPhone.isNotBlank() || !updated.workPhoneId.isNullOrBlank()) {
                    newPhones.put(
                        JSONObject().apply {
                            if (!updated.workPhoneId.isNullOrBlank()) put("ID", updated.workPhoneId)
                            put("Number", updated.workPhone.trim())
                            put("Type", 1)
                        }
                    )
                } else {
                    newPhones.put(JSONObject().apply { put("Type", 1) })
                }
                obj.put("Phonenumbers", newPhones)
            }
            parentsArr.put(obj)
        }

        val payload = JSONObject().apply {
            put("PersonID", childId)
            put("Admin", store.getUsername())
            put("SavedInfoType", "ParentsInfo")
            put("ParentsInfo", parentsArr)
        }.toString()

        val res = requestRaw("POST", baseUrl, "/api/persons/savechildinfo", payload, store)
        return when (res) {
            is ApiResult.AuthError -> res
            is ApiResult.Failure -> res
            is ApiResult.Ok -> try {
                val obj = JSONObject(res.data)
                if (obj.optBoolean("Success", false) || obj.optInt("ErrorCode", -1) == 0) {
                    ApiResult.Ok(KaunokkiStrings.get(R.string.api_guardian_saved))
                } else {
                    val err = obj.optString("ErrorText", "").cleanNull().ifBlank { KaunokkiStrings.get(R.string.api_err_code, obj.optInt("ErrorCode", -1)) }
                    ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_save_generic, err))
                }
            } catch (e: Throwable) {
                ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_response_parse, e.message.orEmpty()))
            }
        }
    }

    fun addBackupPerson(
        baseUrl: String,
        store: KaunokkiStore,
        childId: String,
        firstName: String,
        lastName: String,
        phone: String
    ): ApiResult<String> {
        val payload = JSONObject().apply {
            put("FirstName", firstName.trim())
            put("LastName", lastName.trim())
            put(
                "HomePhone",
                JSONObject().apply {
                    put("Type", 0)
                    put("Number", phone.trim())
                }
            )
        }.toString()
        val res = requestRaw("POST", baseUrl, "/api/persons/backup-persons/$childId", payload, store)
        return when (res) {
            is ApiResult.AuthError -> res
            is ApiResult.Failure -> res
            is ApiResult.Ok -> {
                val err = checkJsonOperationError(res.data)
                if (err != null) ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_backup_add, err))
                else ApiResult.Ok(KaunokkiStrings.get(R.string.api_backup_added, "${firstName.trim()} ${lastName.trim()}".trim()))
            }
        }
    }

    fun updateBackupPerson(
        baseUrl: String,
        store: KaunokkiStore,
        childId: String,
        person: BackupPersonInfo
    ): ApiResult<String> {
        val payload = JSONObject().apply {
            put("Id", person.id)
            put("FirstName", person.firstName.trim())
            put("LastName", person.lastName.trim())
            put(
                "HomePhone",
                JSONObject().apply {
                    put("Type", 0)
                    if (!person.phoneId.isNullOrBlank()) put("Id", person.phoneId)
                    put("Number", person.phone.trim())
                }
            )
        }.toString()
        val res = requestRaw("PUT", baseUrl, "/api/persons/backup-persons/$childId", payload, store)
        return when (res) {
            is ApiResult.AuthError -> res
            is ApiResult.Failure -> res
            is ApiResult.Ok -> {
                val err = checkJsonOperationError(res.data)
                if (err != null) ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_backup_update, err))
                else ApiResult.Ok(KaunokkiStrings.get(R.string.api_backup_updated))
            }
        }
    }

    fun deleteBackupPerson(
        baseUrl: String,
        store: KaunokkiStore,
        childId: String,
        backupPersonId: String
    ): ApiResult<String> {
        val res = requestRaw("DELETE", baseUrl, "/api/persons/backup-persons/$childId/$backupPersonId", null, store)
        return when (res) {
            is ApiResult.AuthError -> res
            is ApiResult.Failure -> res
            is ApiResult.Ok -> {
                val err = checkJsonOperationError(res.data)
                if (err != null) ApiResult.Failure(KaunokkiStrings.get(R.string.api_err_backup_delete, err))
                else ApiResult.Ok(KaunokkiStrings.get(R.string.api_backup_deleted))
            }
        }
    }

    private fun extractOptionalPhotoFields(obj: JSONObject): Pair<String?, String?> {
        val urlKeys = listOf(
            "ImageUrl", "PhotoUrl", "ProfileImageUrl", "PictureUrl", "AvatarUrl",
            "S3ImageUrl", "S3Url", "ThumbnailUrl", "imageUrl", "photoUrl", "pictureUrl"
        )
        val b64Keys = listOf(
            "Base64Image", "ImageBase64", "PhotoBase64", "PictureBase64",
            "AvatarBase64", "ProfileImage", "Image", "Picture", "base64Image", "imageBase64"
        )
        var url: String? = null
        for (k in urlKeys) {
            val v = obj.optString(k, "").cleanNull()
            val safeUrl = when {
                v.startsWith("https://", ignoreCase = true) || v.startsWith("/") -> v
                v.startsWith("http://", ignoreCase = true) -> "https://" + v.substring(7)
                else -> null
            }
            if (safeUrl != null) {
                url = safeUrl
                break
            }
        }
        var b64: String? = null
        for (k in b64Keys) {
            val v = obj.optString(k, "").cleanNull()
            if (v.length > 64 && !v.startsWith("http", ignoreCase = true)) {
                b64 = v
                break
            }
        }
        return url to b64
    }

    private fun JSONObject.optClean(key: String, fallback: String = ""): String = optString(key, fallback).cleanNull()

    private fun String.cleanNull(): String = if (this == "null") "" else this.trim()

}
