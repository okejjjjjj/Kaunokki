package fi.kaunokki.v2.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import fi.kaunokki.v2.MainActivity
import fi.kaunokki.v2.R
import fi.kaunokki.v2.data.ApiResult
import fi.kaunokki.v2.data.DaisyApiClient
import fi.kaunokki.v2.data.KaunokkiCache
import fi.kaunokki.v2.data.KaunokkiStore
import fi.kaunokki.v2.data.TimeFormatHelper
import java.time.DayOfWeek
import java.time.Duration
import java.time.temporal.TemporalAdjusters
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.ThreadLocalRandom
import java.util.concurrent.TimeUnit
import fi.kaunokki.v2.data.KaunokkiStrings

class ReminderWorker(
    context: Context,
    params: WorkerParameters
) : Worker(context, params) {

    private data class SyncFailureInfo(
        val isAuthError: Boolean,
        val httpCode: Int?,
        val rawMessage: String
    ) {
        val isImmediate: Boolean
            get() = isAuthError ||
                httpCode == 401 ||
                httpCode == 403 ||
                httpCode == 404 ||
                httpCode == 410 ||
                httpCode == 429 ||
                rawMessage.contains("ei vastaa DaisyFamily-rajapinnalta", ignoreCase = true) ||
                rawMessage.contains(KaunokkiStrings.get(R.string.api_err_not_daisy), ignoreCase = true) ||
                rawMessage.contains("luku epäonnistui", ignoreCase = true) ||
                rawMessage.contains("failed to parse", ignoreCase = true) ||
                rawMessage.contains("failed to read", ignoreCase = true) ||
                rawMessage.contains("misslyckades", ignoreCase = true)
    }

    override fun doWork(): Result {
        KaunokkiStrings.init(applicationContext)
        val store = KaunokkiStore(applicationContext)
        val cache = KaunokkiCache(applicationContext)
        val baseUrl = store.getBaseUrl()

        if (baseUrl.isNullOrBlank() || !store.hasCompleteCredentials() || !store.isNotificationsEnabled()) {
            return Result.success()
        }
        if (store.isBgAuthPaused()) {
            cancelScheduled(applicationContext)
            return Result.success()
        }
        if (store.getBgBackoffUntilMs() > System.currentTimeMillis()) {
            scheduleNextRun(context = applicationContext, replace = true, fromDoWork = true, isQuickRetry = false)
            return Result.success()
        }

        val wantMissing = store.isNotifyMissingShifts()
        val wantMessages = store.isNotifyMessages()
        val wantBulletins = store.isNotifyBulletins()
        val wantPermissions = store.isNotifyPermissions()
        val wantDiscussions = store.isNotifyDiscussions()
        if (!wantMissing && !wantMessages && !wantBulletins && !wantPermissions && !wantDiscussions) {
            return Result.success()
        }

        var scheduleQuickRetry = false
        try {
            val winStart = store.getNotifWindowStartHour()
            val winEnd = store.getNotifWindowEndHour()
            val allowedByWindow = isWithinNotificationWindow(
                startHour = winStart,
                endHour = winEnd
            )
            val isUnrestricted = winStart <= 0 && winEnd >= 24
            val nowHour = LocalTime.now().hour
            val allowedToSyncNow = if (isUnrestricted) {
                nowHour in 7..21
            } else {
                allowedByWindow
            }
            if (!allowedToSyncNow) {
                return Result.success()
            }

            val session = DaisyApiClient.ensureSession(
                baseUrl = baseUrl,
                username = store.getUsername(),
                password = store.getPassword(),
                store = store
            )
            when (session) {
                is ApiResult.AuthError -> {
                    handleConnectionFailure(
                        store = store,
                        baseUrl = baseUrl,
                        failure = SyncFailureInfo(isAuthError = true, httpCode = 401, rawMessage = session.message),
                        allowedNow = allowedByWindow
                    )
                    return Result.success()
                }
                is ApiResult.Failure -> {
                    scheduleQuickRetry = handleConnectionFailure(
                        store = store,
                        baseUrl = baseUrl,
                        failure = SyncFailureInfo(isAuthError = false, httpCode = session.httpCode, rawMessage = session.message),
                        allowedNow = allowedByWindow
                    )
                    return Result.success()
                }
                is ApiResult.Ok -> Unit
            }

            var anySuccess = false
            var firstFailure: SyncFailureInfo? = null

            if (wantMissing) {
                when (val calStatus = checkMissingShifts(baseUrl, store)) {
                    is ApiResult.AuthError -> {
                        if (firstFailure == null) {
                            firstFailure = SyncFailureInfo(true, 401, calStatus.message)
                        }
                    }
                    is ApiResult.Failure -> {
                        if (firstFailure == null) {
                            firstFailure = SyncFailureInfo(false, calStatus.httpCode, calStatus.message)
                        }
                    }
                    is ApiResult.Ok -> {
                        anySuccess = true
                        val missingCount = store.getMissingCount()
                        val shortestLock = store.getShortestLockTime()
                        val cutoffHour = store.getLockCutoffHour()
                        val daysBefore = store.getMissingReminderDays().toLong()
                        val withinWindow = TimeFormatHelper.isWithinLockReminderWindow(
                            shortestLock = shortestLock,
                            cutoffHour = cutoffHour,
                            daysBeforeLock = daysBefore
                        )
                        if (missingCount > 0 && withinWindow) {
                            val todayIso = LocalDate.now().toString()
                            val alreadyNotifiedToday = store.getLastMissingNotifDate() == todayIso &&
                                missingCount <= store.getLastMissingNotifCount()
                            val isFinalLockDay = TimeFormatHelper.isWithinLockReminderWindow(
                                shortestLock = shortestLock,
                                cutoffHour = cutoffHour,
                                daysBeforeLock = 0L
                            )
                            val allowFinalDayExtra = isFinalLockDay &&
                                alreadyNotifiedToday &&
                                store.getLastFinalLockNotifDate() != todayIso
                            if (allowedByWindow && (!alreadyNotifiedToday || allowFinalDayExtra)) {
                                val includeWeekends = store.isOpenWeekend() || store.isRoundTheClock() || store.isIncludeWeekendsOverride()
                                val countdown = TimeFormatHelper.formatLockCountdown(shortestLock, cutoffHour)
                                val deadline = TimeFormatHelper.formatLockDeadline(shortestLock, cutoffHour)
                                val detail = countdown ?: deadline?.let { KaunokkiStrings.get(R.string.notif_detail_locks_at_lower, it) }
                                    ?: store.getPeriodLabel().ifBlank { KaunokkiStrings.get(R.string.notif_detail_in_lock_window) }
                                val missingMsg = if (includeWeekends) {
                                    KaunokkiStrings.getQuantity(R.plurals.notif_missing_days_body, missingCount, missingCount, detail)
                                } else {
                                    KaunokkiStrings.getQuantity(R.plurals.notif_missing_weekdays_body, missingCount, missingCount, detail)
                                }

                                showNotification(
                                    context = applicationContext,
                                    title = KaunokkiStrings.get(R.string.notif_missing_title),
                                    message = missingMsg,
                                    notificationId = NOTIF_ID_MISSING,
                                    channelId = CHANNEL_REMINDERS,
                                    targetDestination = TARGET_CALENDAR
                                )
                                store.saveLastMissingNotif(todayIso, missingCount)
                                if (allowFinalDayExtra) {
                                    store.saveLastFinalLockNotifDate(todayIso)
                                }
                            }
                        } else if (missingCount == 0) {
                            cancelMissingNotification(applicationContext)
                        }
                    }
                }
            }

            if (wantMessages || wantPermissions || wantDiscussions || wantBulletins) {
                val (extOk, extFailure) = checkExtendedUpdates(
                    baseUrl = baseUrl,
                    store = store,
                    cache = cache,
                    allowedNow = allowedByWindow,
                    wantMessages = wantMessages,
                    wantPermissions = wantPermissions,
                    wantDiscussions = wantDiscussions,
                    wantBulletins = wantBulletins
                )
                if (extOk) anySuccess = true
                if (firstFailure == null && extFailure != null) {
                    firstFailure = extFailure
                }
            }

            if (firstFailure != null && (!anySuccess || firstFailure.isImmediate)) {
                scheduleQuickRetry = handleConnectionFailure(
                    store = store,
                    baseUrl = baseUrl,
                    failure = firstFailure,
                    allowedNow = allowedByWindow
                )
            } else {
                store.clearBgConnectionErrorState()
                cancelConnectionErrorNotification(applicationContext)
            }

            return Result.success()
        } finally {
            scheduleNextRun(
                context = applicationContext,
                replace = true,
                fromDoWork = true,
                isQuickRetry = scheduleQuickRetry
            )
        }
    }

    private fun handleConnectionFailure(
        store: KaunokkiStore,
        baseUrl: String,
        failure: SyncFailureInfo,
        allowedNow: Boolean
    ): Boolean {
        val nextCount = store.getBgConsecutiveFailures() + 1
        store.saveBgConsecutiveFailures(nextCount)
        val rng = ThreadLocalRandom.current()

        if (failure.isAuthError) {
            // Pysäytetään taustakyselyt heti kirjautumisvirheessä, ettei tili lukkiudu tai kuormitu turhaan.
            store.saveBgAuthPaused(true)
            store.saveBgBackoffUntilMs(0L)
        } else if (failure.httpCode == 429) {
            val serverRemainMs = DaisyApiClient.getRateLimitRemainingMs(baseUrl)
            val serverMin = if (serverRemainMs > 0L) {
                ((serverRemainMs + 59_999L) / 60_000L).coerceIn(15L, 24L * 60L)
            } else {
                0L
            }
            val expMin = when (nextCount) {
                1 -> rng.nextLong(60L, 121L)
                2 -> rng.nextLong(240L, 361L)
                3 -> rng.nextLong(480L, 721L)
                else -> rng.nextLong(1200L, 1441L)
            }
            val backoffMin = maxOf(expMin, serverMin).coerceAtMost(24L * 60L)
            store.saveBgBackoffUntilMs(System.currentTimeMillis() + backoffMin * 60_000L)
        } else if (!failure.isImmediate && nextCount < 2) {
            return true
        } else {
            val expMin = when {
                nextCount <= 2 -> rng.nextLong(240L, 361L)
                nextCount == 3 -> rng.nextLong(480L, 721L)
                else -> rng.nextLong(1200L, 1441L)
            }
            store.saveBgBackoffUntilMs(System.currentTimeMillis() + expMin * 60_000L)
        }

        val reasonText = describeConnectionFailure(
            isAuthError = failure.isAuthError,
            httpCode = failure.httpCode,
            rawMessage = failure.rawMessage
        )
        val todayIso = LocalDate.now().toString()
        val alreadySameToday = store.getLastConnErrNotifDate() == todayIso &&
            store.getLastConnErrNotifReason() == reasonText

        if (allowedNow && !alreadySameToday) {
            showNotification(
                context = applicationContext,
                title = KaunokkiStrings.get(R.string.notif_conn_err_title),
                message = reasonText,
                notificationId = NOTIF_ID_CONNECTION_ERROR,
                channelId = CHANNEL_UPDATES,
                targetDestination = TARGET_CALENDAR
            )
            store.saveLastConnErrNotif(todayIso, reasonText)
        }
        return false
    }

    private fun checkMissingShifts(baseUrl: String, store: KaunokkiStore): ApiResult<Unit> {
        val calRes = DaisyApiClient.fetchCalendarBundle(baseUrl, store, pastDays = 0, futureDays = 21, includeSummaries = false, selectedChildIdOverride = "")
        return when (calRes) {
            is ApiResult.AuthError -> calRes
            is ApiResult.Failure -> calRes
            is ApiResult.Ok -> {
                val bundle = calRes.data
                val missing = bundle.computeMissingShifts(store.isIncludeWeekendsOverride())
                store.saveMissingSnapshot(
                    missingCount = missing.count,
                    periodLabel = missing.periodLabel,
                    shortestLockTime = bundle.shortestLockTime,
                    isRoundTheClock = bundle.isRoundTheClock,
                    isOpenWeekend = bundle.isOpenWeekend
                )
                ApiResult.Ok(Unit)
            }
        }
    }

    private fun checkExtendedUpdates(
        baseUrl: String,
        store: KaunokkiStore,
        cache: KaunokkiCache,
        allowedNow: Boolean,
        wantMessages: Boolean,
        wantPermissions: Boolean,
        wantDiscussions: Boolean,
        wantBulletins: Boolean
    ): Pair<Boolean, SyncFailureInfo?> {
        var anyOk = false
        var firstFailure: SyncFailureInfo? = null

        if (wantMessages || wantPermissions || wantDiscussions) {
            when (val statsRes = DaisyApiClient.fetchMainStats(baseUrl, store)) {
                is ApiResult.AuthError -> {
                    if (firstFailure == null) firstFailure = SyncFailureInfo(true, 401, statsRes.message)
                }
                is ApiResult.Failure -> {
                    if (firstFailure == null) firstFailure = SyncFailureInfo(false, statsRes.httpCode, statsRes.message)
                }
                is ApiResult.Ok -> {
                    anyOk = true
                    val stats = statsRes.data
                    cache.saveStats(stats)

                    if (wantMessages) {
                        val prevUnread = store.getLastNotifiedUnreadThreads()
                        if (stats.unreadThreads > prevUnread && stats.unreadThreads > 0) {
                            if (allowedNow) {
                                val msg = KaunokkiStrings.getQuantity(
                                    R.plurals.notif_unread_messages_body,
                                    stats.unreadThreads,
                                    stats.unreadThreads
                                )
                                showNotification(
                                    context = applicationContext,
                                    title = KaunokkiStrings.get(R.string.notif_unread_messages_title),
                                    message = msg,
                                    notificationId = NOTIF_ID_MESSAGES,
                                    channelId = CHANNEL_UPDATES,
                                    targetDestination = TARGET_MESSAGES
                                )
                                store.saveLastNotifiedUnreadThreads(stats.unreadThreads)
                            }
                        } else if (stats.unreadThreads < prevUnread) {
                            store.saveLastNotifiedUnreadThreads(stats.unreadThreads)
                        }
                    }

                    if (wantPermissions) {
                        val prevPerms = store.getLastNotifiedPermissions()
                        if (stats.unansweredPermissions > prevPerms && stats.unansweredPermissions > 0) {
                            if (allowedNow) {
                                val msg = KaunokkiStrings.getQuantity(
                                    R.plurals.notif_permissions_body,
                                    stats.unansweredPermissions,
                                    stats.unansweredPermissions
                                )
                                showNotification(
                                    context = applicationContext,
                                    title = KaunokkiStrings.get(R.string.notif_permissions_title),
                                    message = msg,
                                    notificationId = NOTIF_ID_PERMISSIONS,
                                    channelId = CHANNEL_UPDATES,
                                    targetDestination = TARGET_PERMISSIONS
                                )
                                store.saveLastNotifiedPermissions(stats.unansweredPermissions)
                            }
                        } else if (stats.unansweredPermissions < prevPerms) {
                            store.saveLastNotifiedPermissions(stats.unansweredPermissions)
                        }
                    }

                    if (wantDiscussions) {
                        val prevDisc = store.getLastNotifiedDiscussions()
                        if (stats.availableDiscussionDates > prevDisc && stats.availableDiscussionDates > 0) {
                            if (allowedNow) {
                                showNotification(
                                    context = applicationContext,
                                    title = KaunokkiStrings.get(R.string.notif_discussions_title),
                                    message = KaunokkiStrings.getQuantity(
                                        R.plurals.notif_discussions_body,
                                        stats.availableDiscussionDates,
                                        stats.availableDiscussionDates
                                    ),
                                    notificationId = NOTIF_ID_DISCUSSIONS,
                                    channelId = CHANNEL_UPDATES,
                                    targetDestination = TARGET_DISCUSSIONS
                                )
                                store.saveLastNotifiedDiscussions(stats.availableDiscussionDates)
                            }
                        } else if (stats.availableDiscussionDates < prevDisc) {
                            store.saveLastNotifiedDiscussions(stats.availableDiscussionDates)
                        }
                    }
                }
            }
        }

        if (wantBulletins) {
            when (val bulRes = DaisyApiClient.fetchBulletins(baseUrl, store)) {
                is ApiResult.AuthError -> {
                    if (firstFailure == null) firstFailure = SyncFailureInfo(true, 401, bulRes.message)
                }
                is ApiResult.Failure -> {
                    if (firstFailure == null) firstFailure = SyncFailureInfo(false, bulRes.httpCode, bulRes.message)
                }
                is ApiResult.Ok -> {
                    anyOk = true
                    val bulletins = bulRes.data
                    cache.saveBulletins(bulletins)
                    val knownIds = store.getKnownBulletinIds()
                    val fetchedIds = bulletins.map { it.id }.filter { it.isNotBlank() }.toSet()
                    if (knownIds.isEmpty()) {
                        if (fetchedIds.isNotEmpty()) {
                            store.saveKnownBulletinIds(fetchedIds)
                        }
                    } else {
                        val brandNew = bulletins.filter { it.id.isNotBlank() && it.id !in knownIds }
                        if (brandNew.isNotEmpty() && allowedNow) {
                            val first = brandNew.first()
                            val body = when {
                                brandNew.size == 1 && first.title.isNotBlank() ->
                                    listOf(first.recipientName, first.title).filter { it.isNotBlank() }.joinToString(" · ")
                                else -> KaunokkiStrings.getQuantity(R.plurals.notif_bulletins_body, brandNew.size, brandNew.size)
                            }
                            showNotification(
                                context = applicationContext,
                                title = KaunokkiStrings.get(R.string.notif_bulletins_title),
                                message = body,
                                notificationId = NOTIF_ID_BULLETINS,
                                channelId = CHANNEL_UPDATES,
                                targetDestination = TARGET_BULLETINS
                            )
                            store.saveKnownBulletinIds(knownIds + fetchedIds)
                        }
                    }
                }
            }
        }

        return anyOk to firstFailure
    }

    companion object {
        const val WORK_NAME = "kaunokki2_bg_sync_v2"
        const val SUNDAY_WORK_NAME = "kaunokki2_sunday_lock_check"
        const val CHANNEL_REMINDERS = "kaunokki2_reminders"
        const val CHANNEL_UPDATES = "kaunokki2_updates"

        const val EXTRA_TARGET_DESTINATION = "kaunokki_target_destination"
        const val TARGET_CALENDAR = "CALENDAR"
        const val TARGET_BULLETINS = "BULLETINS"
        const val TARGET_MESSAGES = "MESSAGES"
        const val TARGET_PERMISSIONS = "PERMISSIONS"
        const val TARGET_DISCUSSIONS = "DISCUSSIONS"

        private const val NOTIF_ID_MISSING = 2001
        private const val NOTIF_ID_MESSAGES = 2002
        private const val NOTIF_ID_PERMISSIONS = 2003
        private const val NOTIF_ID_DISCUSSIONS = 2004
        private const val NOTIF_ID_BULLETINS = 2005
        private const val NOTIF_ID_CONNECTION_ERROR = 2006

        private val RAW_API_PATH_REGEX = Regex("""\s*\(/api/[^)]*\)""")

        fun isWithinNotificationWindow(
            startHour: Int = 9,
            endHour: Int = 20,
            now: LocalTime = LocalTime.now()
        ): Boolean {
            if (startHour <= 0 && endHour >= 24) return true
            val h = now.hour
            return if (startHour < endHour) {
                h in startHour until endHour
            } else {
                h >= startHour || h < endHour
            }
        }

        fun describeConnectionFailure(
            isAuthError: Boolean,
            httpCode: Int?,
            rawMessage: String
        ): String {
            val cleaned = rawMessage.replace(RAW_API_PATH_REGEX, "").trim()
            if (isAuthError) {
                val wrongCredsStr = KaunokkiStrings.get(R.string.api_err_wrong_credentials)
                val sessionExpiredStr = KaunokkiStrings.get(R.string.api_err_session_expired_401)
                return when {
                    cleaned.contains("403") ->
                        KaunokkiStrings.get(R.string.conn_err_auth_403)
                    cleaned.equals(wrongCredsStr, ignoreCase = true) ||
                        cleaned.contains("väärä", ignoreCase = true) ||
                        cleaned.contains("salasana", ignoreCase = true) ||
                        cleaned.contains("password", ignoreCase = true) ||
                        cleaned.contains("lösenord", ignoreCase = true) ->
                        KaunokkiStrings.get(R.string.conn_err_auth_password)
                    cleaned.equals(sessionExpiredStr, ignoreCase = true) ||
                        cleaned.contains("istunto", ignoreCase = true) ||
                        cleaned.contains("session", ignoreCase = true) ->
                        KaunokkiStrings.get(R.string.conn_err_auth_session, cleaned)
                    cleaned.isNotBlank() ->
                        KaunokkiStrings.get(R.string.conn_err_auth_detail, cleaned)
                    else ->
                        KaunokkiStrings.get(R.string.conn_err_auth_generic)
                }
            }
            val unreachableStr = KaunokkiStrings.get(R.string.api_err_server_unreachable)
            val notDaisyStr = KaunokkiStrings.get(R.string.api_err_not_daisy)
            return when {
                httpCode == 403 ->
                    KaunokkiStrings.get(R.string.conn_err_http_403)
                httpCode == 429 ->
                    KaunokkiStrings.get(R.string.conn_err_http_429)
                httpCode == 404 || httpCode == 410 ->
                    KaunokkiStrings.get(R.string.conn_err_http_not_found, httpCode)
                httpCode != null && httpCode in 500..599 ->
                    KaunokkiStrings.get(R.string.conn_err_http_5xx, httpCode)
                cleaned.equals(unreachableStr, ignoreCase = true) ||
                    cleaned.contains("ei löytynyt", ignoreCase = true) ||
                    cleaned.contains("ei saada yhteyttä", ignoreCase = true) ||
                    cleaned.contains("not found", ignoreCase = true) ||
                    cleaned.contains("unreachable", ignoreCase = true) ||
                    cleaned.contains("UnknownHost", ignoreCase = true) ->
                    KaunokkiStrings.get(R.string.conn_err_unreachable)
                cleaned.contains("timed out", ignoreCase = true) ||
                    cleaned.contains("timeout", ignoreCase = true) ->
                    KaunokkiStrings.get(R.string.conn_err_timeout)
                cleaned.contains("SSL", ignoreCase = true) ||
                    cleaned.contains("Cert", ignoreCase = true) ||
                    cleaned.contains("handshake", ignoreCase = true) ||
                    cleaned.contains("TLS", ignoreCase = true) ->
                    KaunokkiStrings.get(R.string.conn_err_ssl)
                cleaned.equals(notDaisyStr, ignoreCase = true) ||
                    cleaned.contains("ei vastaa DaisyFamily-rajapinnalta", ignoreCase = true) ||
                    cleaned.contains("luku epäonnistui", ignoreCase = true) ||
                    cleaned.contains("failed to parse", ignoreCase = true) ||
                    cleaned.contains("failed to read", ignoreCase = true) ||
                    cleaned.contains("JSON", ignoreCase = true) ->
                    KaunokkiStrings.get(R.string.conn_err_unexpected_format)
                cleaned.isNotBlank() ->
                    KaunokkiStrings.get(R.string.conn_err_detail, cleaned)
                else ->
                    KaunokkiStrings.get(R.string.conn_err_unknown)
            }
        }

        fun computeNextRunDelayMinutes(
            reminderHours: Int,
            windowStartHour: Int,
            windowEndHour: Int,
            now: LocalDateTime = LocalDateTime.now(),
            fromDoWork: Boolean = false,
            isQuickRetry: Boolean = false
        ): Long {
            val restrictedWindow = windowStartHour < windowEndHour && !(windowStartHour <= 0 && windowEndHour >= 24)
            val rng = ThreadLocalRandom.current()

            if (isQuickRetry) {
                val retryMin = rng.nextLong(45L, 76L)
                val candidate = now.plusMinutes(retryMin)
                val effStart = if (restrictedWindow) windowStartHour * 60 else (8 * 60 + 30)
                val effEnd = if (restrictedWindow) (windowEndHour * 60 - 15).coerceAtLeast(effStart + 15) else (19 * 60 + 45)
                val candMin = candidate.hour * 60 + candidate.minute
                if (candidate.toLocalDate() == now.toLocalDate() && candMin in effStart..effEnd) {
                    return retryMin
                }
            }

            val baseSlots: List<Pair<Int, Int>>
            val minGapMinutes: Long
            when {
                reminderHours <= 6 -> {
                    // Virka-aika aamupäivä, iltapäivä ja alkuilta (~4–6 h välein)
                    baseSlots = listOf(
                        (8 * 60 + 30) to (11 * 60 + 15),
                        (13 * 60) to (15 * 60 + 30),
                        (17 * 60) to (19 * 60 + 30)
                    )
                    minGapMinutes = if (fromDoWork) 150L else 15L
                }
                reminderHours <= 18 -> {
                    // Virka-aika aamupäivä ja alkuilta (~8–10 h välein)
                    baseSlots = listOf(
                        (8 * 60 + 30) to (11 * 60 + 30),
                        (17 * 60) to (19 * 60 + 30)
                    )
                    minGapMinutes = if (fromDoWork) 240L else 15L
                }
                else -> {
                    // Kerran päivässä satunnaisesti aamupäivään tai alkuiltaan (~24 h välein)
                    baseSlots = listOf(
                        (8 * 60 + 30) to (11 * 60 + 30),
                        (17 * 60) to (19 * 60 + 30)
                    )
                    minGapMinutes = 15L
                }
            }

            val slots: List<Pair<Int, Int>> = if (restrictedWindow) {
                val wStart = windowStartHour * 60
                val wEnd = (windowEndHour * 60 - 10).coerceAtLeast(wStart + 15)
                baseSlots.mapNotNull { (s, e) ->
                    val cs = s.coerceAtLeast(wStart)
                    val ce = e.coerceAtMost(wEnd)
                    if (ce >= cs + 10) cs to ce else null
                }.ifEmpty { listOf(wStart to wEnd) }
            } else {
                baseSlots
            }

            if (reminderHours > 18 && fromDoWork) {
                val nextDay = now.toLocalDate().plusDays(1).atStartOfDay()
                val (slotStart, slotEnd) = slots[rng.nextInt(slots.size)]
                val slotStartDt = nextDay.plusMinutes(slotStart.toLong())
                val slotEndDt = nextDay.plusMinutes(slotEnd.toLong())
                val span = Duration.between(slotStartDt, slotEndDt).toMinutes().coerceAtLeast(0L)
                val randomOffset = if (span > 0L) rng.nextLong(0L, span + 1L) else 0L
                val target = slotStartDt.plusMinutes(randomOffset)
                return Duration.between(now, target).toMinutes().coerceAtLeast(15L)
            }

            val earliest = now.plusMinutes(minGapMinutes)
            for (dayOffset in 0L..2L) {
                val dayStart = now.toLocalDate().plusDays(dayOffset).atStartOfDay()
                for ((slotStart, slotEnd) in slots) {
                    val slotStartDt = dayStart.plusMinutes(slotStart.toLong())
                    val slotEndDt = dayStart.plusMinutes(slotEnd.toLong())
                    if (slotEndDt.isBefore(earliest)) continue
                    val effectiveStart = if (earliest.isAfter(slotStartDt)) earliest else slotStartDt
                    val span = Duration.between(effectiveStart, slotEndDt).toMinutes().coerceAtLeast(0L)
                    val randomOffset = if (span > 0L) rng.nextLong(0L, span + 1L) else 0L
                    val target = effectiveStart.plusMinutes(randomOffset)
                    return Duration.between(now, target).toMinutes().coerceAtLeast(15L)
                }
            }
            return (reminderHours.coerceIn(6, 24) * 60L)
        }

        fun schedule(context: Context, replace: Boolean) {
            scheduleNextRun(context = context, replace = replace, fromDoWork = false, isQuickRetry = false)
        }

        fun cancelScheduled(context: Context) {
            val wm = WorkManager.getInstance(context.applicationContext)
            wm.cancelUniqueWork(WORK_NAME)
            wm.cancelUniqueWork(SUNDAY_WORK_NAME)
            wm.cancelAllWorkByTag(SUNDAY_WORK_NAME)
        }

        private fun scheduleNextRun(
            context: Context,
            replace: Boolean,
            fromDoWork: Boolean,
            isQuickRetry: Boolean
        ) {
            val appCtx = context.applicationContext
            val store = KaunokkiStore(appCtx)
            val wm = WorkManager.getInstance(appCtx)

            val anyCategoryEnabled = store.isNotifyMissingShifts() ||
                store.isNotifyMessages() ||
                store.isNotifyBulletins() ||
                store.isNotifyPermissions() ||
                store.isNotifyDiscussions()

            if (!store.hasCompleteCredentials() || !store.isNotificationsEnabled() || !anyCategoryEnabled || store.isBgAuthPaused()) {
                wm.cancelUniqueWork(WORK_NAME)
                wm.cancelUniqueWork(SUNDAY_WORK_NAME)
                wm.cancelAllWorkByTag(SUNDAY_WORK_NAME)
                return
            }
            val baseDelay = computeNextRunDelayMinutes(
                reminderHours = store.getReminderHours(),
                windowStartHour = store.getNotifWindowStartHour(),
                windowEndHour = store.getNotifWindowEndHour(),
                fromDoWork = fromDoWork,
                isQuickRetry = isQuickRetry
            )
            val backoffRemainMin = ((store.getBgBackoffUntilMs() - System.currentTimeMillis()) + 59_999L) / 60_000L
            val delayMinutes = if (backoffRemainMin > 0L) {
                maxOf(baseDelay, backoffRemainMin.coerceAtMost(24L * 60L))
            } else {
                baseDelay
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = OneTimeWorkRequestBuilder<ReminderWorker>()
                .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            val policy = when {
                fromDoWork -> ExistingWorkPolicy.APPEND_OR_REPLACE
                replace -> ExistingWorkPolicy.REPLACE
                else -> ExistingWorkPolicy.KEEP
            }
            wm.enqueueUniqueWork(WORK_NAME, policy, req)
            scheduleSundayLockCheck(appCtx, store, forceUpdate = replace && !fromDoWork)
        }

        fun scheduleSundayLockCheck(
            context: Context,
            store: KaunokkiStore = KaunokkiStore(context.applicationContext),
            forceUpdate: Boolean = false
        ) {
            val appCtx = context.applicationContext
            val wm = WorkManager.getInstance(appCtx)
            val anyCategoryEnabled = store.isNotifyMissingShifts() ||
                store.isNotifyMessages() ||
                store.isNotifyBulletins() ||
                store.isNotifyPermissions() ||
                store.isNotifyDiscussions()
            if (!store.hasCompleteCredentials() || !store.isNotificationsEnabled() || !anyCategoryEnabled || store.isBgAuthPaused()) {
                wm.cancelUniqueWork(SUNDAY_WORK_NAME)
                wm.cancelAllWorkByTag(SUNDAY_WORK_NAME)
                return
            }
            val now = LocalDateTime.now()
            val winStart = store.getNotifWindowStartHour()
            val winEnd = store.getNotifWindowEndHour()
            val restricted = winStart < winEnd && !(winStart <= 0 && winEnd >= 24)
            val targetHour = if (restricted) {
                val pref = 10
                if (pref in winStart until winEnd) pref else winStart.coerceIn(0, 23)
            } else {
                10
            }
            val rng = ThreadLocalRandom.current()
            val targetMin = rng.nextInt(0, 45)
            var nextSunday = now.toLocalDate().with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
            var targetDt = nextSunday.atTime(targetHour, targetMin)
            if (!targetDt.isAfter(now.plusMinutes(15))) {
                nextSunday = nextSunday.plusWeeks(1)
                targetDt = nextSunday.atTime(targetHour, targetMin)
            }
            val delayMinutes = Duration.between(now, targetDt).toMinutes().coerceAtLeast(15L)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val periodic = PeriodicWorkRequestBuilder<ReminderWorker>(7L, TimeUnit.DAYS)
                .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .addTag(SUNDAY_WORK_NAME)
                .build()
            wm.enqueueUniquePeriodicWork(
                SUNDAY_WORK_NAME,
                if (forceUpdate) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP,
                periodic
            )
        }

        fun cancelMissingNotification(context: Context) {
            runCatching {
                NotificationManagerCompat.from(context).cancel(NOTIF_ID_MISSING)
            }
        }

        fun cancelConnectionErrorNotification(context: Context) {
            runCatching {
                NotificationManagerCompat.from(context).cancel(NOTIF_ID_CONNECTION_ERROR)
            }
        }

        fun cancelAllNotifications(context: Context) {
            runCatching {
                NotificationManagerCompat.from(context).cancelAll()
            }
        }

        fun showNotification(
            context: Context,
            title: String,
            message: String,
            notificationId: Int = NOTIF_ID_MISSING,
            channelId: String = CHANNEL_REMINDERS,
            targetDestination: String = TARGET_CALENDAR
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_REMINDERS,
                        context.getString(R.string.notif_channel_reminders_name),
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply {
                        description = context.getString(R.string.notif_channel_reminders_desc)
                    }
                )
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_UPDATES,
                        context.getString(R.string.notif_channel_updates_name),
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply {
                        description = context.getString(R.string.notif_channel_updates_desc)
                    }
                )
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return
            }

            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_TARGET_DESTINATION, targetDestination)
            }
            val pi = PendingIntent.getActivity(
                context,
                notificationId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notif = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build()

            NotificationManagerCompat.from(context).notify(notificationId, notif)
        }
    }
}
