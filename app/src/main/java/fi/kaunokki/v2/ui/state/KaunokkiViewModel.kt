package fi.kaunokki.v2.ui.state

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fi.kaunokki.v2.data.AttachmentHelper
import fi.kaunokki.v2.data.DemoDataProvider
import fi.kaunokki.v2.data.ChildMessageRecipients
import fi.kaunokki.v2.data.MessageAttachment
import fi.kaunokki.v2.data.MessageItem
import fi.kaunokki.v2.data.MessageRecipient
import fi.kaunokki.v2.data.MockChildSupport
import fi.kaunokki.v2.data.ApiResult
import fi.kaunokki.v2.data.BackupPersonInfo
import fi.kaunokki.v2.data.BulletinItem
import fi.kaunokki.v2.data.CalendarBundle
import fi.kaunokki.v2.data.CalendarDay
import fi.kaunokki.v2.data.CentreInfo
import fi.kaunokki.v2.data.ChildInfo
import fi.kaunokki.v2.data.ChildProfileInfo
import fi.kaunokki.v2.data.CombinedPlanInfo
import fi.kaunokki.v2.data.DaisyApiClient
import fi.kaunokki.v2.data.DiscussionChildInfo
import fi.kaunokki.v2.data.GrowthFolderItem
import fi.kaunokki.v2.data.GrowthImageItem
import fi.kaunokki.v2.data.GuardianContactInfo
import fi.kaunokki.v2.data.KaunokkiCache
import fi.kaunokki.v2.data.KaunokkiCookieJar
import fi.kaunokki.v2.data.KaunokkiCrypto
import fi.kaunokki.v2.data.KaunokkiSiteHelper
import fi.kaunokki.v2.data.KaunokkiStore
import fi.kaunokki.v2.data.MainStats
import fi.kaunokki.v2.data.MessageThreadDetail
import fi.kaunokki.v2.data.MessageThreadSummary
import fi.kaunokki.v2.data.MonthlyHoursSummary
import fi.kaunokki.v2.data.PendingReservationBatch
import fi.kaunokki.v2.data.PermissionsBundle
import fi.kaunokki.v2.data.ReservationSpec
import fi.kaunokki.v2.data.ServerMonthSummary
import fi.kaunokki.v2.data.ShiftTemplate
import fi.kaunokki.v2.data.ThemeMode
import fi.kaunokki.v2.data.TimeFormatHelper
import fi.kaunokki.v2.ui.theme.KaunokkiImageLoader
import fi.kaunokki.v2.worker.ReminderWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.UUID

enum class MainTab { CALENDAR, BULLETINS, MESSAGES, MORE }

enum class MoreSection { HUB, CONTACTS, DISCUSSIONS, GROWTH_FOLDER, VASU, PERMISSIONS, SETTINGS }

data class CopyWeekPreviewItem(
    val sourceDay: CalendarDay,
    val targetDay: CalendarDay,
    val willCopyCare: Boolean,
    val willCopyFree: Boolean,
    val skippedReason: String?
)

data class KaunokkiUiState(
    val isLoggedIn: Boolean = false,
    val isDemoMode: Boolean = false,
    val isBooting: Boolean = true,
    val isBusy: Boolean = false,
    val isOfflineCacheShown: Boolean = false,
    val lastSyncEpochMs: Long = 0L,
    val siteName: String = "",
    val baseUrl: String = "",
    val username: String = "",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val nativeFailureCount: Int = 0,
    val lastError: String? = null,
    val toastMessage: String? = null,
    val activeTab: MainTab = MainTab.CALENDAR,
    val moreSection: MoreSection = MoreSection.HUB,
    // Children & Calendar
    val children: List<ChildInfo> = emptyList(),
    val selectedChildId: String = "",
    val days: List<CalendarDay> = emptyList(),
    val shortestLockTime: String = "",
    val isRoundTheClock: Boolean = false,
    val isOvertimeAnyChild: Boolean = false,
    val missingCount: Int = 0,
    val missingPeriodLabel: String = "",
    val templates: List<ShiftTemplate> = emptyList(),
    val includeWeekendsOverride: Boolean = false,
    val forceChildSwitcher: Boolean = false,
    val mockChildEnabled: Boolean = false,
    val reminderHours: Int = 12,
    val monthlyHourLimit: Int = 0,
    val detectedMonthlyHourLimit: Int = 0,
    val notificationsEnabled: Boolean = true,
    val notifyMissingShifts: Boolean = true,
    val notifyMessages: Boolean = true,
    val notifyBulletins: Boolean = true,
    val notifyPermissions: Boolean = true,
    val notifyDiscussions: Boolean = true,
    val notifWindowStartHour: Int = 9,
    val notifWindowEndHour: Int = 20,
    val missingReminderDays: Int = 2,
    val lockCutoffHour: Int = 23,
    val selectedSummaryMonth: String = TimeFormatHelper.currentYearMonthKey(),
    val availableSummaryMonths: List<String> = emptyList(),
    val serverMonthSummaries: Map<String, ServerMonthSummary> = emptyMap(),
    val monthlySummary: MonthlyHoursSummary? = null,
    val pendingRetrySave: PendingReservationBatch? = null,
    // Stats
    val stats: MainStats = MainStats(),
    // Bulletins
    val bulletins: List<BulletinItem> = emptyList(),
    val bulletinsLoading: Boolean = false,
    val acknowledgedBulletinIds: Set<String> = emptySet(),
    val seenBulletinIds: Set<String> = emptySet(),
    val hideAcknowledgedBulletins: Boolean = false,
    // Messages
    val messageThreads: List<MessageThreadSummary> = emptyList(),
    val messagesLoading: Boolean = false,
    val activeThread: MessageThreadDetail? = null,
    val activeThreadTitle: String = "",
    val threadLoading: Boolean = false,
    val messageRecipients: List<ChildMessageRecipients> = emptyList(),
    val recipientsLoading: Boolean = false,
    val messageSending: Boolean = false,
    // More sections
    val centres: List<CentreInfo> = emptyList(),
    val contactsLoading: Boolean = false,
    val discussions: List<DiscussionChildInfo> = emptyList(),
    val discussionsLoading: Boolean = false,
    val growthFolders: List<GrowthFolderItem> = emptyList(),
    val growthSorting: String = "NEW",
    val growthLoading: Boolean = false,
    val activeFolder: GrowthFolderItem? = null,
    val folderImages: List<GrowthImageItem> = emptyList(),
    val folderImagesLoading: Boolean = false,
    val combinedPlan: CombinedPlanInfo? = null,
    val planLoading: Boolean = false,
    val permissionsBundle: PermissionsBundle = PermissionsBundle(),
    val permissionsLoading: Boolean = false,
    val childProfileInfo: ChildProfileInfo? = null,
    val childProfilesById: Map<String, ChildProfileInfo> = emptyMap()
) {
    val activeChild: ChildInfo?
        get() = children.firstOrNull { it.id == selectedChildId } ?: children.firstOrNull()

    val effectiveTargetChildIds: List<String>
        get() = if (selectedChildId.isNotBlank() && children.any { it.id == selectedChildId }) {
            listOf(selectedChildId)
        } else {
            children.map { it.id }
        }

    val showChildSwitcher: Boolean
        get() = children.size > 1 || (forceChildSwitcher && children.isNotEmpty())

    val activeChildLabel: String
        get() = when {
            selectedChildId.isBlank() && showChildSwitcher -> "Kaikki lapset"
            else -> activeChild?.displayName ?: ""
        }

    val unacknowledgedBulletinCount: Int
        get() = bulletins.count { it.id.isNotBlank() && it.id !in acknowledgedBulletinIds }

    val unseenBulletinCount: Int
        get() = bulletins.count { it.id.isNotBlank() && it.id !in seenBulletinIds }

}

private data class OfflineSnapshot(
    val calendar: CalendarBundle?,
    val bulletins: List<BulletinItem>,
    val messages: List<MessageThreadSummary>,
    val centres: List<CentreInfo>,
    val stats: MainStats?,
    val pending: PendingReservationBatch?
)

class KaunokkiViewModel(application: Application) : AndroidViewModel(application) {

    val store = KaunokkiStore(application)
    private val cache = KaunokkiCache(application)

    private var pendingNotificationTarget: String? = null
    private var activeThreadJob: Job? = null
    private var demoDataset: DemoDataProvider.DemoDataset? = null
    private var realCalendarBundle: CalendarBundle? = null
    private var realCentres: List<CentreInfo> = emptyList()
    private var mockChildDays: List<CalendarDay> = emptyList()
    private var mockProfile: ChildProfileInfo = MockChildSupport.mockProfileInfo()

    private val _ui = MutableStateFlow(
        KaunokkiUiState(
            siteName = store.getSiteName() ?: "",
            baseUrl = store.getBaseUrl() ?: "",
            username = store.getUsername(),
            themeMode = store.getThemeMode(),
            selectedChildId = store.getSelectedChildId(),
            templates = store.getTemplates(),
            includeWeekendsOverride = store.isIncludeWeekendsOverride(),
            forceChildSwitcher = store.isForceChildSwitcher(),
            mockChildEnabled = store.isMockChildEnabled(),
            reminderHours = store.getReminderHours(),
            monthlyHourLimit = store.getMonthlyHourLimit(),
            notificationsEnabled = store.isNotificationsEnabled(),
            notifyMissingShifts = store.isNotifyMissingShifts(),
            notifyMessages = store.isNotifyMessages(),
            notifyBulletins = store.isNotifyBulletins(),
            notifyPermissions = store.isNotifyPermissions(),
            notifyDiscussions = store.isNotifyDiscussions(),
            notifWindowStartHour = store.getNotifWindowStartHour(),
            notifWindowEndHour = store.getNotifWindowEndHour(),
            missingReminderDays = store.getMissingReminderDays(),
            lockCutoffHour = store.getLockCutoffHour(),
            lastSyncEpochMs = store.getLastSyncEpochMs(),
            acknowledgedBulletinIds = store.getAcknowledgedBulletinIds(),
            seenBulletinIds = store.getSeenBulletinIds(),
            hideAcknowledgedBulletins = store.isHideAcknowledgedBulletins()
        )
    )
    val ui: StateFlow<KaunokkiUiState> = _ui.asStateFlow()

    init {
        if (store.hasCompleteCredentials()) {
            scheduleReminderWorker(replace = false)
        }
        hydrateFromOfflineCacheThenSync()
    }

    private fun hydrateFromOfflineCacheThenSync() {
        if (!store.hasCompleteCredentials()) {
            _ui.update { it.copy(isBooting = false, isLoggedIn = false) }
            return
        }

        viewModelScope.launch {
            val snap = withContext(Dispatchers.IO) {
                KaunokkiCookieJar.setActiveSession(store.getBaseUrl(), store.getAuthHeader())
                OfflineSnapshot(
                    calendar = cache.loadCalendar(),
                    bulletins = cache.loadBulletins(),
                    messages = cache.loadMessages(),
                    centres = cache.loadCentres(),
                    stats = cache.loadStats(),
                    pending = cache.loadPendingBatch()
                )
            }

            if (snap.centres.isNotEmpty()) realCentres = snap.centres
            if (snap.calendar != null && snap.calendar.days.isNotEmpty()) {
                applyCalendarBundleToState(
                    bundle = snap.calendar,
                    fromCache = true,
                    extraBulletins = snap.bulletins,
                    extraMessages = snap.messages,
                    extraCentres = snap.centres,
                    extraStats = snap.stats,
                    extraPending = snap.pending
                )
                _ui.update {
                    it.copy(
                        isBooting = false,
                        isLoggedIn = true,
                        isOfflineCacheShown = true
                    )
                }
                consumePendingNotificationTarget()
                bootSession(silentBackground = true)
            } else {
                _ui.update {
                    it.copy(
                        bulletins = snap.bulletins,
                        messageThreads = snap.messages,
                        centres = snap.centres,
                        stats = snap.stats ?: it.stats,
                        pendingRetrySave = snap.pending
                    )
                }
                bootSession(silentBackground = false)
            }
        }
    }

    private fun activeBaseUrl(): String? = _ui.value.baseUrl.ifBlank { store.getBaseUrl() }

    private fun effectiveCentres(raw: List<CentreInfo>, includeMock: Boolean): List<CentreInfo> {
        val cleaned = raw.filterNot { c ->
            c.groups.any { g -> g.children.any { MockChildSupport.isMockChildId(it.childId) } }
        }
        return if (includeMock) cleaned + MockChildSupport.mockCentreInfo() else cleaned
    }

    /**
     * Yhtenäinen API-kutsuapuri: ajaa pyynnön Dispatchers.IO-säikeellä ja käsittelee
     * AuthError / Failure / Ok -haarat yhdenmukaisesti ilman toistoa.
     */
    private fun <T> runApiCall(
        onStart: (() -> Unit)? = null,
        call: () -> ApiResult<T>,
        onSuccess: (T) -> Unit,
        onAuthError: ((String) -> Unit)? = null,
        onFailure: ((String) -> Unit)? = null,
        recordFailure: Boolean = true,
        toastOnFailure: Boolean = false
    ) {
        onStart?.invoke()
        viewModelScope.launch {
            when (val res = withContext(Dispatchers.IO) { call() }) {
                is ApiResult.Ok -> onSuccess(res.data)
                is ApiResult.AuthError -> {
                    if (onAuthError != null) {
                        onAuthError(res.message)
                    } else {
                        _ui.update { it.copy(isLoggedIn = false, lastError = res.message) }
                    }
                }
                is ApiResult.Failure -> {
                    val guidedMsg = if (res.message.contains("verkkosivu", ignoreCase = true)) {
                        res.message
                    } else {
                        "${res.message} Tarkista tilanne verkkosivuilta selaimessa."
                    }
                    if (recordFailure) recordNativeError(guidedMsg)
                    if (onFailure != null) {
                        onFailure(guidedMsg)
                    } else if (toastOnFailure) {
                        _ui.update { it.copy(toastMessage = guidedMsg) }
                    }
                }
            }
        }
    }

    private fun saveCacheAsync(action: () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) { action() }
    }

    fun clearToast() {
        _ui.update { it.copy(toastMessage = null) }
    }

    fun showToast(msg: String) {
        _ui.update { it.copy(toastMessage = msg) }
    }

    fun bootSession(silentBackground: Boolean = false) {
        if (!store.hasCompleteCredentials()) {
            _ui.update { it.copy(isBooting = false, isLoggedIn = false) }
            return
        }
        val baseUrl = store.getBaseUrl() ?: return
        runApiCall(
            onStart = {
                if (!silentBackground) {
                    _ui.update { it.copy(isBooting = true, lastError = null) }
                } else {
                    _ui.update { it.copy(isBusy = true) }
                }
            },
            call = { DaisyApiClient.ensureSession(baseUrl, store.getUsername(), store.getPassword(), store) },
            onSuccess = { session ->
                val commune = session.communeName
                if (!commune.isNullOrBlank()) {
                    store.saveSite(commune, baseUrl)
                }
                store.clearBgConnectionErrorState()
                ReminderWorker.cancelConnectionErrorNotification(getApplication())
                _ui.update {
                    it.copy(
                        isBooting = false,
                        isLoggedIn = true,
                        siteName = store.getSiteName() ?: it.siteName,
                        baseUrl = baseUrl,
                        nativeFailureCount = 0
                    )
                }
                consumePendingNotificationTarget()
                refreshCoreData()
            },
            onAuthError = { msg ->
                _ui.update { it.copy(isBooting = false, isBusy = false, isLoggedIn = false, lastError = msg) }
            },
            onFailure = { msg ->
                _ui.update { cur ->
                    val hasCache = cur.days.isNotEmpty()
                    val nextFailures = if (hasCache) cur.nativeFailureCount else cur.nativeFailureCount + 1
                    cur.copy(
                        isBooting = false,
                        isBusy = false,
                        isLoggedIn = true,
                        isOfflineCacheShown = hasCache,
                        lastError = msg,
                        nativeFailureCount = nextFailures
                    )
                }
            },
            recordFailure = false
        )
    }

    fun loginWithCredentials(
        rawSite: String,
        username: String,
        password: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        val resolved = KaunokkiSiteHelper.resolve(rawSite)
        if (resolved == null) {
            onResult(false, "Syötä kunnan nimi tai DaisyFamily-osoite.")
            return
        }
        if (username.isBlank() || password.isBlank()) {
            onResult(false, "Syötä sekä käyttäjätunnus että salasana.")
            return
        }
        val (resolvedName, resolvedUrl) = resolved
        runApiCall(
            call = {
                DaisyApiClient.clearCookies()
                DaisyApiClient.login(resolvedUrl, username, password, store)
            },
            onSuccess = { session ->
                val finalSite = session.communeName ?: resolvedName
                val prevUrl = store.getBaseUrl()
                val prevUser = store.getUsername()
                val accountChanged = (prevUrl != null && prevUrl != resolvedUrl) ||
                    (prevUser.isNotBlank() && !prevUser.equals(username.trim(), ignoreCase = true))
                store.saveSite(finalSite, resolvedUrl)
                store.saveCredentials(username, password)
                if (accountChanged) {
                    activeThreadJob?.cancel()
                    activeThreadJob = null
                    realCalendarBundle = null
                    realCentres = emptyList()
                    mockChildDays = emptyList()
                    KaunokkiImageLoader.clearCache()
                    store.saveSelectedChildId("")
                    store.saveMissingSnapshot(0, "", "", false)
                    saveCacheAsync {
                        cache.clearAll()
                        AttachmentHelper.clearTempAttachments(getApplication())
                    }
                }
                store.clearBgConnectionErrorState()
                ReminderWorker.cancelConnectionErrorNotification(getApplication())
                scheduleReminderWorker(replace = true)
                _ui.update { cur ->
                    val base = if (accountChanged) {
                        cur.copy(
                            children = emptyList(),
                            selectedChildId = "",
                            days = emptyList(),
                            bulletins = emptyList(),
                            messageThreads = emptyList(),
                            activeThread = null,
                            activeThreadTitle = "",
                            messageRecipients = emptyList(),
                            centres = emptyList(),
                            discussions = emptyList(),
                            growthFolders = emptyList(),
                            activeFolder = null,
                            folderImages = emptyList(),
                            combinedPlan = null,
                            permissionsBundle = PermissionsBundle(),
                            childProfileInfo = null,
                            childProfilesById = emptyMap(),
                            serverMonthSummaries = emptyMap(),
                            monthlySummary = null,
                            stats = MainStats(),
                            pendingRetrySave = null,
                            missingCount = 0,
                            missingPeriodLabel = ""
                        )
                    } else cur
                    base.copy(
                        isLoggedIn = true,
                        isDemoMode = false,
                        isBooting = false,
                        siteName = finalSite,
                        baseUrl = resolvedUrl,
                        username = username.trim(),
                        lastError = null,
                        nativeFailureCount = 0,
                        toastMessage = "Kirjauduttu: $finalSite"
                    )
                }
                onResult(true, null)
                consumePendingNotificationTarget()
                refreshCoreData()
            },
            onAuthError = { msg -> onResult(false, msg) },
            onFailure = { msg -> onResult(false, msg) },
            recordFailure = false
        )
    }

    fun enterDemoMode() {
        val ds = DemoDataProvider.createInitialDataset()
        demoDataset = ds
        val initialChildId = ds.children.firstOrNull()?.id ?: ""
        val days = ds.daysByChild[initialChildId].orEmpty()
        val ym = TimeFormatHelper.currentYearMonthKey()
        val srvSummary = DemoDataProvider.buildDemoServerSummary(days, ym, initialChildId)
        val months = days.map { it.dateIso.take(7) }.filter { it.length == 7 }.distinct().sorted()
        val activeYm = ym.takeIf { it in months } ?: months.firstOrNull() ?: ym
        val manualLimit = _ui.value.monthlyHourLimit
        val summary = computeMonthlySummary(days, activeYm, manualLimit, srvSummary.isOverBookingWarning, srvSummary)
        val bundle = CalendarBundle(
            children = ds.children,
            days = days,
            shortestLockTime = ds.shortestLockTime,
            isRoundTheClock = true,
            isOvertimeAnyChild = srvSummary.isOverBookingWarning,
            detectedMonthlyHourLimit = srvSummary.maxLimitHours,
            serverMonthSummary = srvSummary
        )
        val missing = bundle.computeMissingShifts(_ui.value.includeWeekendsOverride)
        val unreadCount = ds.messageThreads.count { it.unreadCount > 0 }
        val unansweredPerms = ds.permissions.parentQuestions.count { it.answerStatus == null } +
            ds.permissions.childSections.sumOf { s -> s.questions.count { it.answerStatus == null } }
        val availDisc = ds.discussions.count { it.bookableTimesAvailable }

        _ui.update { cur ->
            KaunokkiUiState(
                isLoggedIn = true,
                isDemoMode = true,
                isBooting = false,
                siteName = "Demo-kunta",
                baseUrl = "https://demo.daisyfamily.fi",
                username = "demo.huoltaja",
                themeMode = cur.themeMode,
                templates = cur.templates,
                includeWeekendsOverride = cur.includeWeekendsOverride,
                forceChildSwitcher = cur.forceChildSwitcher,
                mockChildEnabled = false,
                reminderHours = cur.reminderHours,
                monthlyHourLimit = cur.monthlyHourLimit,
                detectedMonthlyHourLimit = srvSummary.maxLimitHours,
                notificationsEnabled = cur.notificationsEnabled,
                notifyMissingShifts = cur.notifyMissingShifts,
                notifyMessages = cur.notifyMessages,
                notifyBulletins = cur.notifyBulletins,
                notifyPermissions = cur.notifyPermissions,
                notifyDiscussions = cur.notifyDiscussions,
                notifWindowStartHour = cur.notifWindowStartHour,
                notifWindowEndHour = cur.notifWindowEndHour,
                missingReminderDays = cur.missingReminderDays,
                lockCutoffHour = cur.lockCutoffHour,
                children = ds.children,
                selectedChildId = initialChildId,
                days = days,
                shortestLockTime = ds.shortestLockTime,
                isRoundTheClock = true,
                isOvertimeAnyChild = srvSummary.isOverBookingWarning,
                missingCount = missing.count,
                missingPeriodLabel = missing.periodLabel,
                selectedSummaryMonth = activeYm,
                availableSummaryMonths = months,
                serverMonthSummaries = mapOf(activeYm to srvSummary),
                monthlySummary = summary,
                stats = MainStats(unreadCount, unansweredPerms, availDisc),
                bulletins = ds.bulletins,
                messageThreads = ds.messageThreads,
                messageRecipients = ds.messageRecipients,
                centres = ds.centres,
                discussions = ds.discussions,
                growthFolders = ds.growthFoldersByChild[initialChildId].orEmpty(),
                combinedPlan = ds.plansByChild[initialChildId],
                permissionsBundle = ds.permissions,
                childProfileInfo = ds.profilesByChild[initialChildId],
                childProfilesById = ds.profilesByChild,
                toastMessage = "Demotila käytössä – kaikki muutokset pysyvät paikallisina"
            )
        }
        consumePendingNotificationTarget()
    }

    private fun refreshDemoCalendarView(toast: String? = null) {
        val ds = demoDataset ?: return
        val cur = _ui.value
        val selId = cur.selectedChildId
        val activeChild = ds.children.firstOrNull { it.id == selId } ?: ds.children.firstOrNull()
        val days = if (selId.isBlank() && ds.children.size > 1) {
            DemoDataProvider.mergeDaysForAllChildren(ds.children, ds.daysByChild)
        } else if (selId.isBlank()) {
            ds.daysByChild[ds.children.firstOrNull()?.id].orEmpty()
        } else {
            ds.daysByChild[selId].orEmpty()
        }
        val isRtc = if (selId.isBlank()) {
            ds.children.any { it.activePlacement?.isRoundTheClock == true }
        } else {
            activeChild?.activePlacement?.isRoundTheClock == true
        }
        val months = days.map { it.dateIso.take(7) }.filter { it.length == 7 }.distinct().sorted()
        val ym = cur.selectedSummaryMonth.takeIf { it in months }
            ?: TimeFormatHelper.currentYearMonthKey().takeIf { it in months }
            ?: months.firstOrNull()
            ?: TimeFormatHelper.currentYearMonthKey()
        val srvSummary = DemoDataProvider.buildDemoServerSummary(days, ym, activeChild?.id ?: "")
        val manualLimit = cur.monthlyHourLimit
        val limitArg = if (manualLimit > 0) manualLimit else 0
        val summary = computeMonthlySummary(days, ym, limitArg, srvSummary.isOverBookingWarning, srvSummary)
        val bundle = CalendarBundle(
            children = ds.children,
            days = days,
            shortestLockTime = ds.shortestLockTime,
            isRoundTheClock = isRtc,
            isOvertimeAnyChild = srvSummary.isOverBookingWarning,
            detectedMonthlyHourLimit = srvSummary.maxLimitHours,
            serverMonthSummary = srvSummary
        )
        val missing = bundle.computeMissingShifts(cur.includeWeekendsOverride)
        _ui.update { s ->
            s.copy(
                isBusy = false,
                children = ds.children,
                days = days,
                isRoundTheClock = isRtc,
                isOvertimeAnyChild = srvSummary.isOverBookingWarning,
                missingCount = missing.count,
                missingPeriodLabel = missing.periodLabel,
                selectedSummaryMonth = ym,
                availableSummaryMonths = months,
                serverMonthSummaries = mapOf(ym to srvSummary),
                monthlySummary = summary,
                growthFolders = ds.growthFoldersByChild[activeChild?.id].orEmpty(),
                combinedPlan = ds.plansByChild[activeChild?.id],
                childProfileInfo = ds.profilesByChild[activeChild?.id],
                childProfilesById = ds.profilesByChild,
                toastMessage = toast ?: s.toastMessage
            )
        }
    }

    private fun consumePendingNotificationTarget() {
        val pending = pendingNotificationTarget ?: return
        if (!_ui.value.isLoggedIn) return
        pendingNotificationTarget = null
        handleNotificationDestination(pending)
    }

    fun logout() {
        val wasDemo = _ui.value.isDemoMode
        activeThreadJob?.cancel()
        activeThreadJob = null
        KaunokkiImageLoader.clearCache()
        demoDataset = null
        realCalendarBundle = null
        realCentres = emptyList()
        mockChildDays = emptyList()
        mockProfile = MockChildSupport.mockProfileInfo()
        if (!wasDemo) {
            store.clearCredentialsAndSession()
            DaisyApiClient.clearCookies()
            ReminderWorker.cancelScheduled(getApplication())
            ReminderWorker.cancelAllNotifications(getApplication())
            saveCacheAsync {
                cache.clearAll()
                AttachmentHelper.clearTempAttachments(getApplication())
            }
        } else {
            saveCacheAsync {
                AttachmentHelper.clearTempAttachments(getApplication())
            }
        }
        _ui.update {
            KaunokkiUiState(
                isLoggedIn = false,
                isDemoMode = false,
                isBooting = false,
                siteName = store.getSiteName() ?: "",
                baseUrl = store.getBaseUrl() ?: "",
                username = store.getUsername(),
                themeMode = store.getThemeMode(),
                templates = store.getTemplates(),
                includeWeekendsOverride = store.isIncludeWeekendsOverride(),
                forceChildSwitcher = store.isForceChildSwitcher(),
                mockChildEnabled = store.isMockChildEnabled(),
                reminderHours = store.getReminderHours(),
                monthlyHourLimit = store.getMonthlyHourLimit(),
                notificationsEnabled = store.isNotificationsEnabled(),
                notifyMissingShifts = store.isNotifyMissingShifts(),
                notifyMessages = store.isNotifyMessages(),
                notifyBulletins = store.isNotifyBulletins(),
                notifyPermissions = store.isNotifyPermissions(),
                notifyDiscussions = store.isNotifyDiscussions(),
                notifWindowStartHour = store.getNotifWindowStartHour(),
                notifWindowEndHour = store.getNotifWindowEndHour(),
                missingReminderDays = store.getMissingReminderDays(),
                lockCutoffHour = store.getLockCutoffHour(),
                acknowledgedBulletinIds = store.getAcknowledgedBulletinIds(),
                seenBulletinIds = store.getSeenBulletinIds(),
                hideAcknowledgedBulletins = store.isHideAcknowledgedBulletins(),
                toastMessage = if (wasDemo) "Demotilan muutokset nollattu" else "Kirjauduttu ulos"
            )
        }
    }

    fun clearAllAppData() {
        activeThreadJob?.cancel()
        activeThreadJob = null
        demoDataset = null
        realCalendarBundle = null
        realCentres = emptyList()
        mockChildDays = emptyList()
        mockProfile = MockChildSupport.mockProfileInfo()
        pendingNotificationTarget = null

        ReminderWorker.cancelScheduled(getApplication())
        ReminderWorker.cancelAllNotifications(getApplication())
        DaisyApiClient.clearCookies()
        KaunokkiImageLoader.clearCache()

        _ui.update { it.copy(isBooting = true, isBusy = true) }
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                store.clearAllData()
                cache.clearAll()
                AttachmentHelper.clearTempAttachments(getApplication())
                KaunokkiCrypto.deleteKey()
            }
            _ui.update {
                KaunokkiUiState(
                    isLoggedIn = false,
                    isDemoMode = false,
                    isBooting = false,
                    templates = store.defaultTemplates(),
                    toastMessage = "Kaikki sovelluksen tiedot tyhjennetty"
                )
            }
        }
    }

    fun selectTab(tab: MainTab) {
        if (tab != MainTab.MESSAGES) {
            activeThreadJob?.cancel()
            activeThreadJob = null
        }
        _ui.update {
            it.copy(
                activeTab = tab,
                activeThread = if (tab != MainTab.MESSAGES) null else it.activeThread,
                activeThreadTitle = if (tab != MainTab.MESSAGES) "" else it.activeThreadTitle,
                threadLoading = if (tab != MainTab.MESSAGES) false else it.threadLoading
            )
        }
        when (tab) {
            MainTab.CALENDAR -> if (_ui.value.days.isEmpty()) refreshCalendar()
            MainTab.BULLETINS -> {
                markAllBulletinsSeen()
                if (_ui.value.bulletins.isEmpty()) refreshBulletins()
            }
            MainTab.MESSAGES -> if (_ui.value.messageThreads.isEmpty()) refreshMessages()
            MainTab.MORE -> Unit
        }
    }

    fun openMoreSection(section: MoreSection) {
        _ui.update { it.copy(activeTab = MainTab.MORE, moreSection = section, activeFolder = null) }
        when (section) {
            MoreSection.CONTACTS -> {
                if (_ui.value.centres.isEmpty()) refreshContacts()
                val cur = _ui.value
                val needProfiles = cur.childProfileInfo == null ||
                    (cur.selectedChildId.isBlank() && cur.childProfilesById.size < cur.children.size)
                if (needProfiles) refreshChildProfileInfo()
            }
            MoreSection.DISCUSSIONS -> if (_ui.value.discussions.isEmpty()) refreshDiscussions()
            MoreSection.GROWTH_FOLDER -> if (_ui.value.growthFolders.isEmpty()) refreshGrowthFolders()
            MoreSection.VASU -> if (_ui.value.combinedPlan == null) refreshCombinedPlan()
            MoreSection.PERMISSIONS -> {
                val b = _ui.value.permissionsBundle
                if (b.isEmpty || (b.childSections.isEmpty() && _ui.value.children.isNotEmpty())) {
                    refreshPermissions()
                }
            }
            MoreSection.HUB, MoreSection.SETTINGS -> Unit
        }
    }

    fun handleNotificationDestination(target: String?) {
        if (target.isNullOrBlank()) return
        if (!_ui.value.isLoggedIn) {
            pendingNotificationTarget = target
            return
        }
        when (target) {
            ReminderWorker.TARGET_BULLETINS -> selectTab(MainTab.BULLETINS)
            ReminderWorker.TARGET_MESSAGES -> selectTab(MainTab.MESSAGES)
            ReminderWorker.TARGET_PERMISSIONS -> openMoreSection(MoreSection.PERMISSIONS)
            ReminderWorker.TARGET_DISCUSSIONS -> openMoreSection(MoreSection.DISCUSSIONS)
            ReminderWorker.TARGET_CALENDAR -> selectTab(MainTab.CALENDAR)
        }
    }

    fun buildBrowserUrl(path: String = "/caretimecalendar"): String {
        val rawBase = activeBaseUrl()?.trim().orEmpty()
        val resolvedBase = if (rawBase.isNotBlank()) {
            rawBase
        } else {
            val site = _ui.value.siteName.trim()
            KaunokkiSiteHelper.resolve(site)?.second ?: "https://daisyfamily.fi"
        }
        val cleanBase = resolvedBase.trimEnd('/')
        if (path.startsWith("http://", ignoreCase = true) || path.startsWith("https://", ignoreCase = true)) {
            return path
        }
        val cleanPath = path.trim()
        return if (cleanPath.isBlank() || cleanPath == "/") cleanBase
        else "$cleanBase/${cleanPath.trimStart('/')}"
    }

    fun guideToWebsiteOnError(detail: String? = null) {
        val prefix = detail?.takeIf { it.isNotBlank() }?.let { "$it. " } ?: ""
        showToast("${prefix}Tarkista tilanne ja toiminnot verkkosivuilta selaimessa.")
    }

    fun refreshCoreData() {
        refreshCalendar()
        refreshMainStats()
        if (_ui.value.bulletins.isEmpty() || _ui.value.activeTab == MainTab.BULLETINS) {
            refreshBulletins()
        }
        if (_ui.value.messageThreads.isEmpty() || _ui.value.activeTab == MainTab.MESSAGES) {
            refreshMessages()
        }
    }

    private fun computeMonthlySummary(
        days: List<CalendarDay>,
        monthKey: String,
        manualHourLimit: Int,
        isServerOvertime: Boolean,
        serverSummary: ServerMonthSummary? = null
    ): MonthlyHoursSummary? {
        val monthDays = days.filter { it.dateIso.startsWith(monthKey) }
        if (monthDays.isEmpty() && serverSummary == null) return null

        val todayIso = LocalDate.now().toString()
        var reservedMins = 0
        var actualMins = 0
        var effectiveMins = 0
        var careDays = 0
        var stampedDays = 0
        var freeDays = 0
        var compDays = 0

        monthDays.forEach { d ->
            val rMin = if (d.reservedMinutes > 0) d.reservedMinutes else TimeFormatHelper.computeIntervalMinutes(d.careStart, d.careEnd)
            val aMin = if (d.actualMinutes > 0) d.actualMinutes else TimeFormatHelper.computeIntervalMinutes(d.actualIn, d.actualOut)
            reservedMins += rMin
            actualMins += aMin
            if (aMin > 0) stampedDays++

            val dayEff = if (d.dateIso < todayIso && aMin > 0) aMin else rMin
            effectiveMins += dayEff

            if (rMin > 0 || aMin > 0) careDays++
            if (d.isAbsent) freeDays++
            if (d.isCompDay) compDays++
        }

        val currentYm = TimeFormatHelper.currentYearMonthKey()
        val hasOfficial = serverSummary != null && serverSummary.isHourBased &&
            (serverSummary.spentMinutes >= 0 || serverSummary.maxLimitMinutes > 0)
        val overtimeFlag = serverSummary?.isOverBookingWarning ?: (isServerOvertime && (monthKey == currentYm))

        return MonthlyHoursSummary(
            yearMonthKey = monthKey,
            monthLabel = TimeFormatHelper.formatYearMonthFi(monthKey),
            reservedMinutes = reservedMins,
            actualMinutes = actualMins,
            effectiveMinutes = effectiveMins,
            careDaysCount = careDays,
            actualStampedDaysCount = stampedDays,
            freeDaysCount = freeDays,
            compDaysCount = compDays,
            hourLimit = manualHourLimit,
            isServerOvertime = overtimeFlag,
            serverSpentLabel = serverSummary?.spentLabel?.takeIf { it.isNotBlank() },
            serverPaymentCategory = serverSummary?.paymentCategory?.takeIf { it.isNotBlank() },
            serverSpentMinutes = serverSummary?.spentMinutes ?: -1,
            serverLimitMinutes = serverSummary?.maxLimitMinutes ?: 0,
            isOfficialSummary = hasOfficial
        )
    }

    private fun applyCalendarBundleToState(
        bundle: CalendarBundle,
        fromCache: Boolean,
        extraBulletins: List<BulletinItem>? = null,
        extraMessages: List<MessageThreadSummary>? = null,
        extraCentres: List<CentreInfo>? = null,
        extraStats: MainStats? = null,
        extraPending: PendingReservationBatch? = null
    ) {
        realCalendarBundle = bundle
        val mockEnabled = store.isMockChildEnabled() && !_ui.value.isDemoMode
        if (mockEnabled && mockChildDays.isEmpty() && bundle.days.isNotEmpty()) {
            mockChildDays = MockChildSupport.buildInitialDays(bundle.days)
        }

        val effectiveChildren = if (mockEnabled) {
            bundle.children + MockChildSupport.createMockChild()
        } else {
            bundle.children
        }

        var selChild = store.getSelectedChildId()
        if (MockChildSupport.isMockChildId(selChild) && !mockEnabled) {
            selChild = bundle.children.firstOrNull()?.id ?: ""
            store.saveSelectedChildId(selChild)
        }
        if (selChild.isBlank() && effectiveChildren.size == 1 && !store.isForceChildSwitcher()) {
            selChild = effectiveChildren.first().id
            store.saveSelectedChildId(selChild)
        }

        val realMissing = bundle.computeMissingShifts(store.isIncludeWeekendsOverride())
        if (!fromCache) {
            store.saveMissingSnapshot(
                missingCount = realMissing.count,
                periodLabel = realMissing.periodLabel,
                shortestLockTime = bundle.shortestLockTime,
                isRoundTheClock = bundle.isRoundTheClock
            )
            if (realMissing.count == 0) {
                ReminderWorker.cancelMissingNotification(getApplication())
            }
            store.saveLastSyncEpochMs(System.currentTimeMillis())
            saveCacheAsync { cache.saveCalendar(bundle) }
        }

        val isViewingMock = mockEnabled && MockChildSupport.isMockChildId(selChild)
        val isAllChildrenWithMock = mockEnabled && selChild.isBlank() && effectiveChildren.size > 1
        val displayDays = when {
            isViewingMock -> mockChildDays
            isAllChildrenWithMock -> {
                val realChildId = bundle.children.firstOrNull()?.id
                val mapByChild = linkedMapOf<String, List<CalendarDay>>()
                if (bundle.children.size == 1 && realChildId != null) {
                    mapByChild[realChildId] = bundle.days.map { d ->
                        if (d.primaryChildId.isNullOrBlank()) d.copy(primaryChildId = realChildId) else d
                    }
                } else {
                    bundle.children.forEach { rc ->
                        mapByChild[rc.id] = bundle.days.map { d ->
                            val ce = d.childEntries.firstOrNull { it.childId == rc.id }
                            if (ce != null) {
                                d.copy(
                                    careStart = ce.careStart,
                                    careEnd = ce.careEnd,
                                    actualIn = ce.actualIn,
                                    actualOut = ce.actualOut,
                                    statusType = ce.statusType,
                                    infoText = ce.infoText,
                                    reservedMinutes = ce.reservedMinutes,
                                    actualMinutes = ce.actualMinutes,
                                    isEmpty = ce.isEmpty,
                                    primaryChildId = rc.id,
                                    childEntries = listOf(ce)
                                )
                            } else {
                                d.copy(primaryChildId = rc.id)
                            }
                        }
                    }
                }
                mapByChild[MockChildSupport.MOCK_CHILD_ID] = mockChildDays
                DemoDataProvider.mergeDaysForAllChildren(effectiveChildren, mapByChild)
            }
            else -> bundle.days
        }
        val displayRtc = if (isViewingMock) false else bundle.isRoundTheClock
        val displayBundle = bundle.copy(children = effectiveChildren, days = displayDays, isRoundTheClock = displayRtc)
        val missing = if (isViewingMock || isAllChildrenWithMock) displayBundle.computeMissingShifts(store.isIncludeWeekendsOverride()) else realMissing

        val months = displayDays
            .map { it.dateIso.take(7) }
            .filter { it.length == 7 }
            .distinct()
            .sorted()
        val curYm = _ui.value.selectedSummaryMonth.takeIf { it in months }
            ?: TimeFormatHelper.currentYearMonthKey().takeIf { it in months }
            ?: months.firstOrNull()
            ?: TimeFormatHelper.currentYearMonthKey()

        val mergedServerSummaries = if (fromCache) {
            _ui.value.serverMonthSummaries.toMutableMap()
        } else {
            mutableMapOf()
        }
        bundle.serverMonthSummary?.let { sm ->
            if (sm.yearMonthKey.isNotBlank()) {
                mergedServerSummaries[sm.yearMonthKey] = sm
            }
        }
        val detectedLimit = bundle.detectedMonthlyHourLimit
            .takeIf { it > 0 }
            ?: mergedServerSummaries[curYm]?.maxLimitHours
            ?: _ui.value.detectedMonthlyHourLimit

        val manualLimit = store.getMonthlyHourLimit()
        val effectiveManualOrFallback = if (manualLimit > 0) manualLimit else if (mergedServerSummaries[curYm] == null) detectedLimit else 0
        val summary = computeMonthlySummary(
            days = displayDays,
            monthKey = curYm,
            manualHourLimit = effectiveManualOrFallback,
            isServerOvertime = if (isViewingMock) false else bundle.isOvertimeAnyChild,
            serverSummary = if (isViewingMock) null else mergedServerSummaries[curYm]
        )

        _ui.update { cur ->
            cur.copy(
                isBusy = if (fromCache) cur.isBusy else false,
                isOfflineCacheShown = fromCache,
                lastSyncEpochMs = store.getLastSyncEpochMs(),
                children = effectiveChildren.map { incoming ->
                    val prev = cur.children.firstOrNull { it.id == incoming.id }
                    incoming.copy(
                        photoUrl = incoming.photoUrl ?: prev?.photoUrl,
                        photoBase64 = incoming.photoBase64 ?: prev?.photoBase64
                    )
                },
                selectedChildId = selChild,
                days = displayDays,
                shortestLockTime = bundle.shortestLockTime,
                isRoundTheClock = displayRtc,
                isOvertimeAnyChild = bundle.isOvertimeAnyChild,
                detectedMonthlyHourLimit = detectedLimit,
                missingCount = missing.count,
                missingPeriodLabel = missing.periodLabel,
                selectedSummaryMonth = curYm,
                availableSummaryMonths = months,
                serverMonthSummaries = mergedServerSummaries,
                monthlySummary = summary,
                bulletins = extraBulletins ?: cur.bulletins,
                messageThreads = extraMessages ?: cur.messageThreads,
                centres = effectiveCentres(extraCentres ?: realCentres.ifEmpty { cur.centres }, mockEnabled),
                stats = extraStats ?: cur.stats,
                pendingRetrySave = extraPending ?: cur.pendingRetrySave,
                lastError = if (fromCache) cur.lastError else null,
                nativeFailureCount = if (fromCache) cur.nativeFailureCount else 0
            )
        }
        if (!fromCache && !isViewingMock && mergedServerSummaries[curYm] == null) {
            fetchSummaryForMonth(curYm)
        }
    }

    fun selectSummaryMonth(monthKey: String) {
        _ui.update { cur ->
            val existingSrv = cur.serverMonthSummaries[monthKey]
            val srv = if (existingSrv == null && cur.isDemoMode) {
                DemoDataProvider.buildDemoServerSummary(cur.days, monthKey, cur.activeChild?.id ?: "")
            } else existingSrv
            val nextMap = if (srv != null && existingSrv == null) {
                cur.serverMonthSummaries + (monthKey to srv)
            } else cur.serverMonthSummaries
            val limitArg = if (cur.monthlyHourLimit > 0) cur.monthlyHourLimit else if (srv == null) cur.detectedMonthlyHourLimit else 0
            val summary = computeMonthlySummary(cur.days, monthKey, limitArg, cur.isOvertimeAnyChild, srv)
            cur.copy(
                selectedSummaryMonth = monthKey,
                serverMonthSummaries = nextMap,
                monthlySummary = summary
            )
        }
        if (!_ui.value.isDemoMode && !MockChildSupport.isMockChildId(_ui.value.selectedChildId) && _ui.value.serverMonthSummaries[monthKey] == null) {
            fetchSummaryForMonth(monthKey)
        }
    }

    private fun fetchSummaryForMonth(monthKey: String) {
        val baseUrl = activeBaseUrl() ?: return
        val childId = _ui.value.selectedChildId
        runApiCall(
            call = { DaisyApiClient.fetchMonthSummary(baseUrl, store, monthKey, childId) },
            onSuccess = { sm ->
                if (sm != null) {
                    _ui.update { cur ->
                        val updatedMap = cur.serverMonthSummaries + (monthKey to sm)
                        val nextDetected = if (sm.maxLimitHours > 0) sm.maxLimitHours else cur.detectedMonthlyHourLimit
                        val limitArg = if (cur.monthlyHourLimit > 0) cur.monthlyHourLimit
                            else if (sm.maxLimitMinutes <= 0) nextDetected else 0
                        val updatedSummary = if (cur.selectedSummaryMonth == monthKey) {
                            computeMonthlySummary(cur.days, monthKey, limitArg, cur.isOvertimeAnyChild, sm)
                        } else {
                            cur.monthlySummary
                        }
                        cur.copy(
                            serverMonthSummaries = updatedMap,
                            detectedMonthlyHourLimit = nextDetected,
                            monthlySummary = updatedSummary
                        )
                    }
                }
            },
            onAuthError = {},
            onFailure = {},
            recordFailure = false
        )
    }

    fun refreshCalendar() {
        if (_ui.value.isDemoMode) {
            refreshDemoCalendarView()
            return
        }
        val baseUrl = activeBaseUrl() ?: return
        runApiCall(
            onStart = { _ui.update { it.copy(isBusy = true) } },
            call = { DaisyApiClient.fetchCalendarBundle(baseUrl, store) },
            onSuccess = { bundle ->
                store.clearBgConnectionErrorState()
                ReminderWorker.cancelConnectionErrorNotification(getApplication())
                applyCalendarBundleToState(bundle, fromCache = false)
            },
            onAuthError = { msg -> _ui.update { it.copy(isBusy = false, isLoggedIn = false, lastError = msg) } },
            onFailure = { _ -> _ui.update { it.copy(isBusy = false, isOfflineCacheShown = it.days.isNotEmpty()) } }
        )
    }

    fun refreshMainStats() {
        if (_ui.value.isDemoMode) return
        val baseUrl = activeBaseUrl() ?: return
        runApiCall(
            call = { DaisyApiClient.fetchMainStats(baseUrl, store) },
            onSuccess = { stats ->
                saveCacheAsync { cache.saveStats(stats) }
                store.saveLastNotifiedUnreadThreads(stats.unreadThreads)
                store.saveLastNotifiedPermissions(stats.unansweredPermissions)
                store.saveLastNotifiedDiscussions(stats.availableDiscussionDates)
                _ui.update { it.copy(stats = stats) }
            },
            onAuthError = {},
            onFailure = {},
            recordFailure = false
        )
    }

    fun refreshBulletins() {
        if (_ui.value.isDemoMode) {
            _ui.update { it.copy(bulletinsLoading = false) }
            return
        }
        val baseUrl = activeBaseUrl() ?: return
        runApiCall(
            onStart = { _ui.update { it.copy(bulletinsLoading = true) } },
            call = { DaisyApiClient.fetchBulletins(baseUrl, store) },
            onSuccess = { list ->
                saveCacheAsync { cache.saveBulletins(list) }
                val ids = list.map { it.id }.filter { it.isNotBlank() }.toSet()
                if (ids.isNotEmpty()) {
                    store.saveKnownBulletinIds(store.getKnownBulletinIds() + ids)
                }
                val markSeenNow = _ui.value.activeTab == MainTab.BULLETINS && ids.isNotEmpty()
                val nextSeen = if (markSeenNow) {
                    (_ui.value.seenBulletinIds + ids).also { store.saveSeenBulletinIds(it) }
                } else {
                    _ui.value.seenBulletinIds
                }
                _ui.update { it.copy(bulletins = list, bulletinsLoading = false, seenBulletinIds = nextSeen) }
            },
            onAuthError = { msg -> _ui.update { it.copy(bulletinsLoading = false, isLoggedIn = false, lastError = msg) } },
            onFailure = { msg -> _ui.update { it.copy(bulletinsLoading = false, toastMessage = msg) } }
        )
    }

    fun refreshMessages() {
        if (_ui.value.isDemoMode) {
            _ui.update { it.copy(messagesLoading = false) }
            return
        }
        val baseUrl = activeBaseUrl() ?: return
        runApiCall(
            onStart = { _ui.update { it.copy(messagesLoading = true) } },
            call = { DaisyApiClient.fetchMessageList(baseUrl, store) },
            onSuccess = { list ->
                saveCacheAsync { cache.saveMessages(list) }
                _ui.update { it.copy(messageThreads = list, messagesLoading = false) }
            },
            onAuthError = { msg -> _ui.update { it.copy(messagesLoading = false, isLoggedIn = false, lastError = msg) } },
            onFailure = { msg -> _ui.update { it.copy(messagesLoading = false, toastMessage = msg) } }
        )
    }

    fun openMessageThread(thread: MessageThreadSummary) {
        activeThreadJob?.cancel()
        activeThreadJob = null
        if (_ui.value.isDemoMode) {
            val ds = demoDataset ?: return
            val detail = ds.threadDetails[thread.threadId]
            val updatedThreads = ds.messageThreads.map { t ->
                if (t.threadId == thread.threadId) t.copy(unreadCount = 0) else t
            }
            demoDataset = ds.copy(messageThreads = updatedThreads)
            val unread = updatedThreads.count { it.unreadCount > 0 }
            _ui.update { cur ->
                cur.copy(
                    activeThread = detail,
                    activeThreadTitle = thread.title,
                    threadLoading = false,
                    messageThreads = updatedThreads,
                    stats = cur.stats.copy(unreadThreads = unread)
                )
            }
            return
        }
        val baseUrl = activeBaseUrl() ?: return
        _ui.update { it.copy(threadLoading = true, activeThreadTitle = thread.title) }
        activeThreadJob = viewModelScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    val fetched = DaisyApiClient.fetchMessageThread(baseUrl, store, thread.threadId)
                    if (fetched is ApiResult.Ok && thread.unreadCount > 0) {
                        DaisyApiClient.setThreadRead(baseUrl, store, thread.threadId)
                    }
                    fetched
                }
                when (res) {
                    is ApiResult.Ok -> {
                        val updatedThreads = _ui.value.messageThreads.map { t ->
                            if (t.threadId == thread.threadId && t.unreadCount > 0) t.copy(unreadCount = 0) else t
                        }
                        saveCacheAsync { cache.saveMessages(updatedThreads) }
                        _ui.update { cur ->
                            val nextUnread = if (thread.unreadCount > 0) {
                                (cur.stats.unreadThreads - 1).coerceAtLeast(0)
                            } else cur.stats.unreadThreads
                            cur.copy(
                                activeThread = res.data,
                                threadLoading = false,
                                messageThreads = updatedThreads,
                                stats = cur.stats.copy(unreadThreads = nextUnread)
                            )
                        }
                        refreshMainStats()
                    }
                    is ApiResult.AuthError -> {
                        _ui.update { it.copy(threadLoading = false, isLoggedIn = false, lastError = res.message) }
                    }
                    is ApiResult.Failure -> {
                        val guided = if (res.message.contains("verkkosivu", ignoreCase = true)) {
                            res.message
                        } else {
                            "${res.message} Tarkista tilanne verkkosivuilta selaimessa."
                        }
                        _ui.update { it.copy(threadLoading = false, toastMessage = guided) }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    fun closeMessageThread() {
        activeThreadJob?.cancel()
        activeThreadJob = null
        _ui.update { it.copy(activeThread = null, activeThreadTitle = "", threadLoading = false) }
    }

    fun openMessageAttachment(att: MessageAttachment) {
        if (_ui.value.isDemoMode) {
            showToast("Avataan liite: ${att.fileName}")
            viewModelScope.launch(Dispatchers.IO) {
                AttachmentHelper.openBase64Attachment(
                    context = getApplication(),
                    rawPayload = DemoDataProvider.DEMO_SAMPLE_PDF_BASE64,
                    rawFileName = att.fileName,
                    rawMimeType = att.fileType,
                    onToast = { showToast(it) }
                )
            }
            return
        }
        val baseUrl = activeBaseUrl() ?: return
        if (att.id.isBlank()) {
            guideToWebsiteOnError("Liitteen avaus ei onnistu suoraan")
            return
        }
        showToast("Ladataan liite: ${att.fileName}")
        runApiCall(
            call = { DaisyApiClient.downloadAttachment(baseUrl, store, att.id, att.fileType) },
            onSuccess = { payload ->
                viewModelScope.launch(Dispatchers.IO) {
                    AttachmentHelper.openBase64Attachment(
                        context = getApplication(),
                        rawPayload = payload,
                        rawFileName = att.fileName,
                        rawMimeType = att.fileType,
                        onToast = { showToast(it) }
                    )
                }
            },
            recordFailure = false,
            toastOnFailure = true
        )
    }

    fun markAllMessagesRead() {
        if (_ui.value.isDemoMode) {
            val ds = demoDataset ?: return
            val updated = ds.messageThreads.map { it.copy(unreadCount = 0) }
            demoDataset = ds.copy(messageThreads = updated)
            _ui.update {
                it.copy(
                    messageThreads = updated,
                    stats = it.stats.copy(unreadThreads = 0),
                    toastMessage = "Kaikki viestit merkitty luetuiksi"
                )
            }
            return
        }
        val baseUrl = activeBaseUrl() ?: return
        runApiCall(
            call = { DaisyApiClient.markAllMessagesRead(baseUrl, store) },
            onSuccess = {
                _ui.update { it.copy(toastMessage = "Kaikki viestit merkitty luetuiksi") }
                refreshMessages()
                refreshMainStats()
            },
            recordFailure = false,
            toastOnFailure = true
        )
    }

    fun refreshMessageRecipients() {
        if (_ui.value.isDemoMode) {
            _ui.update {
                it.copy(
                    messageRecipients = demoDataset?.messageRecipients.orEmpty(),
                    recipientsLoading = false
                )
            }
            return
        }
        val baseUrl = activeBaseUrl() ?: return
        runApiCall(
            onStart = { _ui.update { it.copy(recipientsLoading = true) } },
            call = { DaisyApiClient.fetchMessageRecipients(baseUrl, store) },
            onSuccess = { list ->
                _ui.update { it.copy(messageRecipients = list, recipientsLoading = false) }
            },
            onAuthError = { msg -> _ui.update { it.copy(recipientsLoading = false, isLoggedIn = false, lastError = msg) } },
            onFailure = { msg -> _ui.update { it.copy(recipientsLoading = false, toastMessage = msg) } },
            recordFailure = false
        )
    }

    fun sendNewMessage(
        recipients: List<MessageRecipient>,
        title: String,
        content: String,
        onSent: () -> Unit
    ) {
        if (_ui.value.isDemoMode) {
            val ds = demoDataset ?: return
            val nowIso = java.time.LocalDateTime.now().withNano(0).toString()
            val newId = "demo_t_${System.currentTimeMillis()}"
            val participantNames = recipients.map { it.name }.ifEmpty { listOf("Päiväkoti") }
            val newSummary = MessageThreadSummary(
                threadId = newId,
                title = title,
                preview = content.take(80),
                senderName = "Demo Huoltaja",
                newestSaved = nowIso,
                messageCount = 1,
                unreadCount = 0,
                attachmentCount = 0
            )
            val newDetail = MessageThreadDetail(
                threadId = newId,
                denyReply = false,
                massThread = false,
                participants = participantNames + "Demo Huoltaja",
                messages = listOf(
                    MessageItem(
                        id = "demo_m_${System.currentTimeMillis()}",
                        threadId = newId,
                        senderName = "Demo Huoltaja",
                        title = title,
                        content = content,
                        saved = nowIso,
                        isOutgoing = true,
                        denyReply = false,
                        attachments = emptyList()
                    )
                )
            )
            val nextThreads = listOf(newSummary) + ds.messageThreads
            demoDataset = ds.copy(
                messageThreads = nextThreads,
                threadDetails = ds.threadDetails + (newId to newDetail)
            )
            _ui.update {
                it.copy(
                    messageThreads = nextThreads,
                    messageSending = false,
                    toastMessage = "Viesti lähetetty (demo)"
                )
            }
            onSent()
            return
        }
        val baseUrl = activeBaseUrl() ?: return
        runApiCall(
            onStart = { _ui.update { it.copy(messageSending = true) } },
            call = { DaisyApiClient.sendNewMessage(baseUrl, store, recipients, title, content) },
            onSuccess = {
                _ui.update { it.copy(messageSending = false, toastMessage = "Viesti lähetetty") }
                onSent()
                refreshMessages()
                refreshMainStats()
            },
            onAuthError = { msg -> _ui.update { it.copy(messageSending = false, isLoggedIn = false, lastError = msg) } },
            onFailure = { msg -> _ui.update { it.copy(messageSending = false, toastMessage = msg) } },
            recordFailure = false
        )
    }

    fun replyToActiveThread(content: String, onSent: () -> Unit) {
        val detail = _ui.value.activeThread ?: return
        val threadTitle = _ui.value.activeThreadTitle
        if (_ui.value.isDemoMode) {
            val ds = demoDataset ?: return
            val nowIso = java.time.LocalDateTime.now().withNano(0).toString()
            val newMsg = MessageItem(
                id = "demo_reply_${System.currentTimeMillis()}",
                threadId = detail.threadId,
                senderName = "Demo Huoltaja",
                title = "",
                content = content,
                saved = nowIso,
                isOutgoing = true,
                denyReply = false,
                attachments = emptyList()
            )
            if (detail.massThread) {
                val splitId = "demo_split_${System.currentTimeMillis()}"
                val splitDetail = detail.copy(
                    threadId = splitId,
                    massThread = false,
                    messages = detail.messages + newMsg.copy(threadId = splitId)
                )
                val splitSummary = MessageThreadSummary(
                    threadId = splitId,
                    title = "Vastaus: $threadTitle",
                    preview = content.take(80),
                    senderName = "Demo Huoltaja",
                    newestSaved = nowIso,
                    messageCount = splitDetail.messages.size,
                    unreadCount = 0,
                    attachmentCount = 0
                )
                val nextThreads = listOf(splitSummary) + ds.messageThreads
                demoDataset = ds.copy(
                    messageThreads = nextThreads,
                    threadDetails = ds.threadDetails + (splitId to splitDetail)
                )
                _ui.update {
                    it.copy(
                        activeThread = splitDetail,
                        activeThreadTitle = splitSummary.title,
                        messageThreads = nextThreads,
                        messageSending = false,
                        toastMessage = "Vastaus lähetetty uuteen ketjuun (demo)"
                    )
                }
            } else {
                val updatedDetail = detail.copy(messages = detail.messages + newMsg)
                val updatedThreads = ds.messageThreads.map { t ->
                    if (t.threadId == detail.threadId) {
                        t.copy(preview = content.take(80), newestSaved = nowIso, messageCount = updatedDetail.messages.size)
                    } else t
                }
                demoDataset = ds.copy(
                    messageThreads = updatedThreads,
                    threadDetails = ds.threadDetails + (detail.threadId to updatedDetail)
                )
                _ui.update {
                    it.copy(
                        activeThread = updatedDetail,
                        messageThreads = updatedThreads,
                        messageSending = false,
                        toastMessage = "Vastaus lähetetty (demo)"
                    )
                }
            }
            onSent()
            return
        }

        val baseUrl = activeBaseUrl() ?: return
        runApiCall(
            onStart = { _ui.update { it.copy(messageSending = true) } },
            call = {
                DaisyApiClient.replyToThread(
                    baseUrl = baseUrl,
                    store = store,
                    threadId = detail.threadId,
                    isMassThread = detail.massThread,
                    content = content
                )
            },
            onSuccess = { returnedThreadId ->
                _ui.update {
                    it.copy(
                        messageSending = false,
                        toastMessage = if (detail.massThread) "Vastaus lähetetty uuteen ketjuun" else "Vastaus lähetetty"
                    )
                }
                onSent()
                refreshMessages()
                refreshMainStats()
                val reloadId = returnedThreadId?.takeIf { it.isNotBlank() } ?: if (!detail.massThread) detail.threadId else null
                if (reloadId != null) {
                    val existingSummary = _ui.value.messageThreads.firstOrNull { it.threadId == reloadId }
                        ?: MessageThreadSummary(reloadId, threadTitle, "", "", "", 1, 0, 0)
                    openMessageThread(existingSummary)
                } else {
                    closeMessageThread()
                }
            },
            onAuthError = { msg -> _ui.update { it.copy(messageSending = false, isLoggedIn = false, lastError = msg) } },
            onFailure = { msg -> _ui.update { it.copy(messageSending = false, toastMessage = msg) } },
            recordFailure = false
        )
    }

    fun deleteActiveThread() {
        val detail = _ui.value.activeThread ?: return
        if (_ui.value.isDemoMode) {
            val ds = demoDataset ?: return
            val nextThreads = ds.messageThreads.filterNot { it.threadId == detail.threadId }
            demoDataset = ds.copy(
                messageThreads = nextThreads,
                threadDetails = ds.threadDetails - detail.threadId
            )
            _ui.update {
                it.copy(
                    activeThread = null,
                    activeThreadTitle = "",
                    messageThreads = nextThreads,
                    toastMessage = "Viestiketju poistettu (demo)"
                )
            }
            return
        }
        val baseUrl = activeBaseUrl() ?: return
        runApiCall(
            onStart = { _ui.update { it.copy(threadLoading = true) } },
            call = { DaisyApiClient.deleteMessageThread(baseUrl, store, detail.threadId) },
            onSuccess = {
                val nextThreads = _ui.value.messageThreads.filterNot { it.threadId == detail.threadId }
                saveCacheAsync { cache.saveMessages(nextThreads) }
                _ui.update {
                    it.copy(
                        activeThread = null,
                        activeThreadTitle = "",
                        threadLoading = false,
                        messageThreads = nextThreads,
                        toastMessage = "Viestiketju poistettu"
                    )
                }
                refreshMainStats()
            },
            onAuthError = { msg -> _ui.update { it.copy(threadLoading = false, isLoggedIn = false, lastError = msg) } },
            onFailure = { msg -> _ui.update { it.copy(threadLoading = false, toastMessage = msg) } },
            recordFailure = false
        )
    }

    fun refreshContacts() {
        if (_ui.value.isDemoMode) {
            _ui.update { it.copy(contactsLoading = false) }
            return
        }
        val baseUrl = activeBaseUrl() ?: return
        runApiCall(
            onStart = { _ui.update { it.copy(contactsLoading = true) } },
            call = { DaisyApiClient.fetchCentreInfos(baseUrl, store) },
            onSuccess = { list ->
                realCentres = list
                saveCacheAsync { cache.saveCentres(list) }
                _ui.update { cur ->
                    cur.copy(
                        centres = effectiveCentres(list, cur.mockChildEnabled && !cur.isDemoMode),
                        contactsLoading = false
                    )
                }
            },
            onAuthError = { msg -> _ui.update { it.copy(contactsLoading = false, isLoggedIn = false, lastError = msg) } },
            onFailure = { msg -> _ui.update { it.copy(contactsLoading = false, toastMessage = msg) } }
        )
    }

    fun refreshDiscussions() {
        if (_ui.value.isDemoMode) {
            _ui.update { it.copy(discussionsLoading = false) }
            return
        }
        val baseUrl = activeBaseUrl() ?: return
        val kids = _ui.value.children
        runApiCall(
            onStart = { _ui.update { it.copy(discussionsLoading = true) } },
            call = { DaisyApiClient.fetchDiscussionTimes(baseUrl, store, kids) },
            onSuccess = { list -> _ui.update { it.copy(discussions = list, discussionsLoading = false) } },
            onAuthError = { msg -> _ui.update { it.copy(discussionsLoading = false, isLoggedIn = false, lastError = msg) } },
            onFailure = { msg -> _ui.update { it.copy(discussionsLoading = false, toastMessage = msg) } }
        )
    }

    fun refreshGrowthFolders(sorting: String = _ui.value.growthSorting) {
        val child = _ui.value.activeChild ?: return
        if (_ui.value.isDemoMode) {
            val list = demoDataset?.growthFoldersByChild?.get(child.id).orEmpty()
            _ui.update { it.copy(growthFolders = list, growthSorting = sorting, growthLoading = false) }
            return
        }
        if (MockChildSupport.isMockChildId(child.id)) {
            _ui.update { it.copy(growthFolders = MockChildSupport.mockGrowthFolders(), growthSorting = sorting, growthLoading = false) }
            return
        }
        val baseUrl = activeBaseUrl() ?: return
        val groupIds = child.placements.mapNotNull { it.groupId.takeIf { id -> id.isNotBlank() } }.distinct()
        runApiCall(
            onStart = { _ui.update { it.copy(growthLoading = true, growthSorting = sorting) } },
            call = { DaisyApiClient.fetchGrowthFolders(baseUrl, store, child.id, groupIds, sorting) },
            onSuccess = { list -> _ui.update { it.copy(growthFolders = list, growthLoading = false) } },
            onAuthError = { msg -> _ui.update { it.copy(growthLoading = false, isLoggedIn = false, lastError = msg) } },
            onFailure = { msg -> _ui.update { it.copy(growthLoading = false, toastMessage = msg) } }
        )
    }

    fun openGrowthFolder(folder: GrowthFolderItem) {
        val child = _ui.value.activeChild ?: return
        if (_ui.value.isDemoMode || MockChildSupport.isMockChildId(child.id)) {
            _ui.update { it.copy(activeFolder = folder, folderImages = emptyList(), folderImagesLoading = false) }
            return
        }
        val baseUrl = activeBaseUrl() ?: return
        runApiCall(
            onStart = { _ui.update { it.copy(activeFolder = folder, folderImages = emptyList(), folderImagesLoading = true) } },
            call = { DaisyApiClient.fetchGrowthFolderImages(baseUrl, store, folder.id, child.id) },
            onSuccess = { list -> _ui.update { it.copy(folderImages = list, folderImagesLoading = false) } },
            onAuthError = { msg -> _ui.update { it.copy(folderImagesLoading = false, isLoggedIn = false, lastError = msg) } },
            onFailure = { msg -> _ui.update { it.copy(folderImagesLoading = false, toastMessage = msg) } },
            recordFailure = false
        )
    }

    fun closeGrowthFolder() {
        _ui.update { it.copy(activeFolder = null, folderImages = emptyList()) }
    }

    fun refreshCombinedPlan() {
        val child = _ui.value.activeChild ?: return
        if (_ui.value.isDemoMode) {
            _ui.update { it.copy(combinedPlan = demoDataset?.plansByChild?.get(child.id), planLoading = false) }
            return
        }
        if (MockChildSupport.isMockChildId(child.id)) {
            _ui.update { it.copy(combinedPlan = MockChildSupport.mockCombinedPlan(), planLoading = false) }
            return
        }
        val baseUrl = activeBaseUrl() ?: return
        runApiCall(
            onStart = { _ui.update { it.copy(planLoading = true) } },
            call = { DaisyApiClient.fetchCombinedPlan(baseUrl, store, child.id, child.combinedPlanId) },
            onSuccess = { plan -> _ui.update { it.copy(combinedPlan = plan, planLoading = false) } },
            onAuthError = { msg -> _ui.update { it.copy(planLoading = false, isLoggedIn = false, lastError = msg) } },
            onFailure = { msg -> _ui.update { it.copy(planLoading = false, toastMessage = msg) } }
        )
    }

    fun refreshPermissions() {
        if (_ui.value.isDemoMode) {
            _ui.update { it.copy(permissionsLoading = false) }
            return
        }
        val baseUrl = activeBaseUrl() ?: return
        val kids = _ui.value.children
        runApiCall(
            onStart = { _ui.update { it.copy(permissionsLoading = true) } },
            call = { DaisyApiClient.fetchPermissionQuestions(baseUrl, store, kids) },
            onSuccess = { bundle -> _ui.update { it.copy(permissionsBundle = bundle, permissionsLoading = false) } },
            onAuthError = { msg -> _ui.update { it.copy(permissionsLoading = false, isLoggedIn = false, lastError = msg) } },
            onFailure = { msg -> _ui.update { it.copy(permissionsLoading = false, toastMessage = msg) } }
        )
    }

    fun markAllBulletinsSeen() {
        val allIds = _ui.value.bulletins.map { it.id }.filter { it.isNotBlank() }
        if (allIds.isEmpty()) return
        val merged = _ui.value.seenBulletinIds + allIds
        if (merged.size != _ui.value.seenBulletinIds.size) {
            if (!_ui.value.isDemoMode) {
                store.saveSeenBulletinIds(merged)
            }
            _ui.update { it.copy(seenBulletinIds = merged) }
        }
    }

    fun toggleBulletinAcknowledged(bulletinId: String) {
        if (bulletinId.isBlank()) return
        val current = _ui.value.acknowledgedBulletinIds.toMutableSet()
        if (bulletinId in current) {
            current.remove(bulletinId)
        } else {
            current.add(bulletinId)
        }
        val seen = _ui.value.seenBulletinIds + bulletinId
        if (!_ui.value.isDemoMode) {
            store.saveAcknowledgedBulletinIds(current)
            store.saveSeenBulletinIds(seen)
        }
        _ui.update { it.copy(acknowledgedBulletinIds = current, seenBulletinIds = seen) }
    }

    fun acknowledgeAllBulletins() {
        val allIds = _ui.value.bulletins.map { it.id }.filter { it.isNotBlank() }
        if (allIds.isEmpty()) return
        val mergedAck = _ui.value.acknowledgedBulletinIds + allIds
        val mergedSeen = _ui.value.seenBulletinIds + allIds
        if (!_ui.value.isDemoMode) {
            store.saveAcknowledgedBulletinIds(mergedAck)
            store.saveSeenBulletinIds(mergedSeen)
        }
        _ui.update {
            it.copy(
                acknowledgedBulletinIds = mergedAck,
                seenBulletinIds = mergedSeen,
                toastMessage = "Ilmoitukset pienennetty"
            )
        }
    }

    fun setHideAcknowledgedBulletins(hide: Boolean) {
        if (!_ui.value.isDemoMode) {
            store.saveHideAcknowledgedBulletins(hide)
        }
        _ui.update { it.copy(hideAcknowledgedBulletins = hide) }
    }

    fun refreshChildProfileInfo() {
        val curState = _ui.value
        val child = curState.activeChild ?: return
        if (curState.isDemoMode) {
            val allDemo = demoDataset?.profilesByChild.orEmpty()
            _ui.update { it.copy(childProfileInfo = allDemo[child.id], childProfilesById = allDemo) }
            return
        }
        if (curState.selectedChildId.isBlank() && curState.children.size > 1) {
            val baseUrl = activeBaseUrl() ?: return
            val realKids = curState.children.filterNot { MockChildSupport.isMockChildId(it.id) }
            val includeMock = curState.mockChildEnabled
            viewModelScope.launch {
                val fetched = withContext(Dispatchers.IO) {
                    val map = linkedMapOf<String, ChildProfileInfo>()
                    realKids.forEach { rc ->
                        val res = DaisyApiClient.fetchChildProfileInfo(baseUrl, store, rc.id)
                        if (res is ApiResult.Ok) map[rc.id] = res.data
                    }
                    if (includeMock) {
                        map[MockChildSupport.MOCK_CHILD_ID] = mockProfile
                    }
                    map
                }
                _ui.update { cur ->
                    val merged = cur.childProfilesById + fetched
                    val updatedKids = cur.children.map { c ->
                        val prof = merged[c.id]
                        if (prof != null && (!prof.photoUrl.isNullOrBlank() || !prof.photoBase64.isNullOrBlank())) {
                            c.copy(
                                photoUrl = prof.photoUrl ?: c.photoUrl,
                                photoBase64 = prof.photoBase64 ?: c.photoBase64
                            )
                        } else c
                    }
                    cur.copy(
                        childProfileInfo = merged[cur.activeChild?.id] ?: merged.values.firstOrNull(),
                        childProfilesById = merged,
                        children = updatedKids
                    )
                }
            }
            return
        }
        if (MockChildSupport.isMockChildId(child.id)) {
            _ui.update {
                it.copy(
                    childProfileInfo = mockProfile,
                    childProfilesById = it.childProfilesById + (MockChildSupport.MOCK_CHILD_ID to mockProfile)
                )
            }
            return
        }
        val baseUrl = activeBaseUrl() ?: return
        runApiCall(
            call = { DaisyApiClient.fetchChildProfileInfo(baseUrl, store, child.id) },
            onSuccess = { info ->
                _ui.update { cur ->
                    val updatedKids = if (!info.photoUrl.isNullOrBlank() || !info.photoBase64.isNullOrBlank()) {
                        cur.children.map { c ->
                            if (c.id == info.childId) {
                                c.copy(
                                    photoUrl = info.photoUrl ?: c.photoUrl,
                                    photoBase64 = info.photoBase64 ?: c.photoBase64
                                )
                            } else c
                        }
                    } else cur.children
                    cur.copy(
                        childProfileInfo = info,
                        childProfilesById = cur.childProfilesById + (info.childId to info),
                        children = updatedKids
                    )
                }
            },
            onAuthError = {},
            onFailure = {},
            recordFailure = false
        )
    }

    fun saveGuardianInfo(targetChildId: String, updated: GuardianContactInfo) {
        val profile = _ui.value.childProfilesById[targetChildId] ?: _ui.value.childProfileInfo ?: return
        if (_ui.value.isDemoMode) {
            val ds = demoDataset ?: return
            val nextProfile = profile.copy(guardians = profile.guardians.map { if (it.personId == updated.personId) updated else it })
            val nextMap = ds.profilesByChild + (profile.childId to nextProfile)
            demoDataset = ds.copy(profilesByChild = nextMap)
            _ui.update { it.copy(childProfileInfo = nextProfile, childProfilesById = nextMap, toastMessage = "Huoltajan tiedot tallennettu (demo)") }
            return
        }
        if (MockChildSupport.isMockChildId(profile.childId)) {
            mockProfile = mockProfile.copy(guardians = mockProfile.guardians.map { if (it.personId == updated.personId) updated else it })
            _ui.update {
                it.copy(
                    childProfileInfo = if (MockChildSupport.isMockChildId(it.selectedChildId)) mockProfile else it.childProfileInfo,
                    childProfilesById = it.childProfilesById + (MockChildSupport.MOCK_CHILD_ID to mockProfile),
                    toastMessage = "Testilapsen tiedot päivitetty paikallisesti"
                )
            }
            return
        }
        val baseUrl = activeBaseUrl() ?: return
        runApiCall(
            onStart = { _ui.update { it.copy(contactsLoading = true) } },
            call = {
                DaisyApiClient.saveGuardianInfo(
                    baseUrl = baseUrl,
                    store = store,
                    childId = profile.childId,
                    allGuardians = profile.guardians,
                    updated = updated
                )
            },
            onSuccess = { msg ->
                _ui.update { it.copy(contactsLoading = false, toastMessage = msg) }
                refreshChildProfileInfo()
            },
            onAuthError = { msg -> _ui.update { it.copy(contactsLoading = false, isLoggedIn = false, lastError = msg) } },
            onFailure = { msg -> _ui.update { it.copy(contactsLoading = false, toastMessage = msg) } },
            recordFailure = false
        )
    }

    fun addOrUpdateBackupPerson(targetChildId: String, existing: BackupPersonInfo?, firstName: String, lastName: String, phone: String) {
        val childId = targetChildId.ifBlank { _ui.value.childProfileInfo?.childId ?: _ui.value.activeChild?.id ?: return }
        if (_ui.value.isDemoMode) {
            val ds = demoDataset ?: return
            val prof = ds.profilesByChild[childId] ?: return
            val updatedList = if (existing == null) {
                prof.backupPersons + BackupPersonInfo("demo_bp_${System.currentTimeMillis()}", firstName, lastName, phone)
            } else {
                prof.backupPersons.map { if (it.id == existing.id) it.copy(firstName = firstName, lastName = lastName, phone = phone) else it }
            }
            val nextProf = prof.copy(backupPersons = updatedList)
            val nextMap = ds.profilesByChild + (childId to nextProf)
            demoDataset = ds.copy(profilesByChild = nextMap)
            _ui.update { it.copy(childProfileInfo = nextProf, childProfilesById = nextMap, toastMessage = "Varahakija tallennettu (demo)") }
            return
        }
        if (MockChildSupport.isMockChildId(childId)) {
            val updatedList = if (existing == null) {
                mockProfile.backupPersons + BackupPersonInfo("mock_bp_${System.currentTimeMillis()}", firstName, lastName, phone)
            } else {
                mockProfile.backupPersons.map { if (it.id == existing.id) it.copy(firstName = firstName, lastName = lastName, phone = phone) else it }
            }
            mockProfile = mockProfile.copy(backupPersons = updatedList)
            _ui.update {
                it.copy(
                    childProfileInfo = if (MockChildSupport.isMockChildId(it.selectedChildId)) mockProfile else it.childProfileInfo,
                    childProfilesById = it.childProfilesById + (MockChildSupport.MOCK_CHILD_ID to mockProfile),
                    toastMessage = "Testilapsen varahakija päivitetty paikallisesti"
                )
            }
            return
        }
        val baseUrl = activeBaseUrl() ?: return
        runApiCall(
            onStart = { _ui.update { it.copy(contactsLoading = true) } },
            call = {
                if (existing == null) {
                    DaisyApiClient.addBackupPerson(baseUrl, store, childId, firstName, lastName, phone)
                } else {
                    DaisyApiClient.updateBackupPerson(
                        baseUrl,
                        store,
                        childId,
                        existing.copy(firstName = firstName, lastName = lastName, phone = phone)
                    )
                }
            },
            onSuccess = { msg ->
                _ui.update { it.copy(contactsLoading = false, toastMessage = msg) }
                refreshChildProfileInfo()
            },
            onAuthError = { msg -> _ui.update { it.copy(contactsLoading = false, isLoggedIn = false, lastError = msg) } },
            onFailure = { msg -> _ui.update { it.copy(contactsLoading = false, toastMessage = msg) } },
            recordFailure = false
        )
    }

    fun deleteBackupPerson(targetChildId: String, backupPersonId: String) {
        val childId = targetChildId.ifBlank { _ui.value.childProfileInfo?.childId ?: _ui.value.activeChild?.id ?: return }
        if (_ui.value.isDemoMode) {
            val ds = demoDataset ?: return
            val prof = ds.profilesByChild[childId] ?: return
            val nextProf = prof.copy(backupPersons = prof.backupPersons.filterNot { it.id == backupPersonId })
            val nextMap = ds.profilesByChild + (childId to nextProf)
            demoDataset = ds.copy(profilesByChild = nextMap)
            _ui.update { it.copy(childProfileInfo = nextProf, childProfilesById = nextMap, toastMessage = "Varahakija poistettu (demo)") }
            return
        }
        if (MockChildSupport.isMockChildId(childId)) {
            mockProfile = mockProfile.copy(backupPersons = mockProfile.backupPersons.filterNot { it.id == backupPersonId })
            _ui.update {
                it.copy(
                    childProfileInfo = if (MockChildSupport.isMockChildId(it.selectedChildId)) mockProfile else it.childProfileInfo,
                    childProfilesById = it.childProfilesById + (MockChildSupport.MOCK_CHILD_ID to mockProfile),
                    toastMessage = "Testilapsen varahakija poistettu paikallisesti"
                )
            }
            return
        }
        val baseUrl = activeBaseUrl() ?: return
        runApiCall(
            onStart = { _ui.update { it.copy(contactsLoading = true) } },
            call = { DaisyApiClient.deleteBackupPerson(baseUrl, store, childId, backupPersonId) },
            onSuccess = { msg ->
                _ui.update { it.copy(contactsLoading = false, toastMessage = msg) }
                refreshChildProfileInfo()
            },
            onAuthError = { msg -> _ui.update { it.copy(contactsLoading = false, isLoggedIn = false, lastError = msg) } },
            onFailure = { msg -> _ui.update { it.copy(contactsLoading = false, toastMessage = msg) } },
            recordFailure = false
        )
    }

    // -------------------------------------------------------------------------
    // RESERVATIONS + RESILIENT RETRY QUEUE
    // -------------------------------------------------------------------------
    fun saveCareTimes(datesFi: List<String>, startTime: String, endTime: String) {
        val err = TimeFormatHelper.validateCareTimeRange(startTime, endTime, _ui.value.isRoundTheClock)
        if (err != null) {
            showToast(err)
            return
        }
        val specs = datesFi.map { ReservationSpec(it, startTime, endTime, "I") }
        val lbl = if (datesFi.size == 1) "${datesFi.first()} · $startTime–$endTime" else "${datesFi.size} pv · $startTime–$endTime"
        saveReservationBatch(specs, deleteOld = true, label = lbl)
    }

    fun markDaysFree(datesFi: List<String>, onlyEmptyChildren: Boolean = false) {
        if (datesFi.isEmpty()) return
        val cur = _ui.value
        val isAllChildren = cur.selectedChildId.isBlank() && cur.children.size > 1
        if (onlyEmptyChildren && isAllChildren) {
            val dayByFi = cur.days.associateBy { it.dateFi }
            val specsByChild = linkedMapOf<String, MutableList<ReservationSpec>>()
            datesFi.forEach { dFi ->
                val day = dayByFi[dFi] ?: return@forEach
                val emptyChildIds = day.childEntries
                    .filter { it.isEmpty && it.childId.isNotBlank() }
                    .map { it.childId }
                emptyChildIds.forEach { cid ->
                    specsByChild.getOrPut(cid) { mutableListOf() }
                        .add(ReservationSpec(dFi, "08:00", "16:00", "A"))
                }
            }
            if (specsByChild.values.all { it.isEmpty() }) {
                showToast("Valituilla päivillä ei ole tyhjiä merkintöjä.")
                return
            }
            val lbl = if (datesFi.size == 1) "${datesFi.first()} · Vapaapäivä" else "${datesFi.size} pv · Vapaapäivä"
            if (cur.isDemoMode) {
                val ds = demoDataset ?: return
                val updatedMap = ds.daysByChild.toMutableMap()
                specsByChild.forEach { (cid, childSpecs) ->
                    if (childSpecs.isNotEmpty()) {
                        updatedMap[cid]?.let { updatedMap[cid] = DemoDataProvider.applyReservationSpecs(it, childSpecs) }
                    }
                }
                demoDataset = ds.copy(daysByChild = updatedMap)
                refreshDemoCalendarView("Tallennettu (demo): $lbl")
                return
            }
            val mockSpecs = specsByChild[MockChildSupport.MOCK_CHILD_ID].orEmpty()
            val realMap = specsByChild.filterKeys { !MockChildSupport.isMockChildId(it) }.filterValues { it.isNotEmpty() }
            if (mockSpecs.isNotEmpty()) {
                mockChildDays = MockChildSupport.applyReservationSpecs(mockChildDays, mockSpecs)
                if (realMap.isEmpty()) {
                    realCalendarBundle?.let { applyCalendarBundleToState(it, fromCache = true) }
                    showToast("Tallennettu paikallisesti (testilapsi): $lbl")
                    return
                }
            }
            val baseUrl = activeBaseUrl() ?: return
            val realChildren = cur.children.filterNot { MockChildSupport.isMockChildId(it.id) }
            runApiCall(
                onStart = { _ui.update { it.copy(isBusy = true) } },
                call = {
                    DaisyApiClient.saveChildReservationsMap(
                        baseUrl = baseUrl,
                        store = store,
                        children = realChildren,
                        specsByChild = realMap,
                        deleteOld = true
                    )
                },
                onSuccess = { msg ->
                    _ui.update { it.copy(toastMessage = msg) }
                    refreshCalendar()
                },
                onAuthError = { msg -> _ui.update { it.copy(isBusy = false, isLoggedIn = false, lastError = msg) } },
                onFailure = { msg -> _ui.update { it.copy(isBusy = false, toastMessage = msg) } }
            )
            return
        }

        val specs = datesFi.map { ReservationSpec(it, "08:00", "16:00", "A") }
        val lbl = if (datesFi.size == 1) "${datesFi.first()} · Vapaapäivä" else "${datesFi.size} pv · Vapaapäivä"
        saveReservationBatch(specs, deleteOld = true, label = lbl)
    }

    fun markDaysSick(datesFi: List<String>) {
        val specs = datesFi.map { ReservationSpec(it, "08:00", "16:00", "S") }
        val lbl = if (datesFi.size == 1) "${datesFi.first()} · Sairas" else "${datesFi.size} pv · Sairas"
        saveReservationBatch(specs, deleteOld = true, label = lbl)
    }

    fun markLockedDayStatus(day: CalendarDay, type: String) {
        val targetIds = _ui.value.effectiveTargetChildIds
        val statusLabel = if (type == "S") "Merkitty sairaaksi (${day.dateFi})" else "Merkitty poissaolevaksi (${day.dateFi})"
        if (_ui.value.isDemoMode) {
            val ds = demoDataset ?: return
            val specs = listOf(ReservationSpec(day.dateFi, "08:00", "16:00", type))
            val updatedMap = ds.daysByChild.toMutableMap()
            targetIds.forEach { cid ->
                updatedMap[cid]?.let { updatedMap[cid] = DemoDataProvider.applyReservationSpecs(it, specs, preserveExistingCareTime = true) }
            }
            demoDataset = ds.copy(daysByChild = updatedMap)
            refreshDemoCalendarView("$statusLabel (demo)")
            return
        }
        val includesMock = targetIds.any { MockChildSupport.isMockChildId(it) }
        val realTargetIds = targetIds.filterNot { MockChildSupport.isMockChildId(it) }
        if (includesMock) {
            mockChildDays = MockChildSupport.applyReservationSpecs(
                mockChildDays,
                listOf(ReservationSpec(day.dateFi, "08:00", "16:00", type)),
                preserveExistingCareTime = true
            )
            if (realTargetIds.isEmpty()) {
                realCalendarBundle?.let { applyCalendarBundleToState(it, fromCache = true) }
                showToast("$statusLabel (testilapsi)")
                return
            }
        }
        val baseUrl = activeBaseUrl() ?: return
        val childrenSnap = _ui.value.children.filterNot { MockChildSupport.isMockChildId(it.id) }
        runApiCall(
            onStart = { _ui.update { it.copy(isBusy = true) } },
            call = {
                DaisyApiClient.saveLockedDayStatus(
                    baseUrl = baseUrl,
                    store = store,
                    children = childrenSnap,
                    targetChildIds = realTargetIds,
                    dateFi = day.dateFi,
                    type = type
                )
            },
            onSuccess = { msg ->
                _ui.update { it.copy(toastMessage = msg) }
                refreshCalendar()
            },
            onAuthError = { msg ->
                _ui.update { it.copy(isBusy = false, isLoggedIn = false, lastError = msg) }
            },
            onFailure = { msg ->
                _ui.update { it.copy(isBusy = false, toastMessage = msg) }
            },
            recordFailure = false
        )
    }

    fun deleteDayReservation(day: CalendarDay) {
        val targetIds = _ui.value.effectiveTargetChildIds
        if (_ui.value.isDemoMode) {
            val ds = demoDataset ?: return
            val updatedMap = ds.daysByChild.toMutableMap()
            targetIds.forEach { cid ->
                updatedMap[cid]?.let { updatedMap[cid] = DemoDataProvider.deleteDay(it, day.dateIso) }
            }
            demoDataset = ds.copy(daysByChild = updatedMap)
            refreshDemoCalendarView("Merkintä poistettu (${day.weekdayShort} ${day.dayMonthShort})")
            return
        }
        val includesMock = targetIds.any { MockChildSupport.isMockChildId(it) }
        val realTargetIds = targetIds.filterNot { MockChildSupport.isMockChildId(it) }
        if (includesMock) {
            mockChildDays = MockChildSupport.deleteDay(mockChildDays, day.dateIso)
            if (realTargetIds.isEmpty()) {
                realCalendarBundle?.let { applyCalendarBundleToState(it, fromCache = true) }
                showToast("Merkintä poistettu (testilapsi)")
                return
            }
        }
        val baseUrl = activeBaseUrl() ?: return
        val childrenSnap = _ui.value.children.filterNot { MockChildSupport.isMockChildId(it.id) }
        runApiCall(
            onStart = { _ui.update { it.copy(isBusy = true) } },
            call = {
                DaisyApiClient.deleteReservations(
                    baseUrl = baseUrl,
                    store = store,
                    children = childrenSnap,
                    targetChildIds = realTargetIds,
                    days = listOf(day)
                )
            },
            onSuccess = { msg ->
                _ui.update { it.copy(toastMessage = msg) }
                refreshCalendar()
            },
            onAuthError = { msg ->
                _ui.update { it.copy(isBusy = false, isLoggedIn = false, lastError = msg) }
            },
            onFailure = { msg ->
                _ui.update { it.copy(isBusy = false, toastMessage = msg) }
            },
            recordFailure = false
        )
    }

    fun buildCopyPreviousWeekPreview(targetWeekNumber: Int): List<CopyWeekPreviewItem> {
        val allByIso = _ui.value.days.associateBy { it.dateIso }
        val targetDays = _ui.value.days.filter { it.weekNumber == targetWeekNumber }
        if (targetDays.isEmpty()) return emptyList()

        val includeWk = _ui.value.isRoundTheClock || _ui.value.includeWeekendsOverride
        return targetDays.mapNotNull { target ->
            val targetDate = try { LocalDate.parse(target.dateIso) } catch (_: Throwable) { return@mapNotNull null }
            val sourceDateIso = targetDate.minusDays(7).toString()
            val source = allByIso[sourceDateIso] ?: return@mapNotNull null

            val skipReason = when {
                !target.canEdit -> "Lukittu"
                target.isCompDay -> "Hyvityspäivä"
                target.isWeekend && !includeWk && !source.hasCareTime -> "Viikonloppu"
                !source.hasCareTime && !source.isAbsent && source.childEntries.none { it.hasCareTime || it.isAbsent } -> "Ed. viikko tyhjä"
                else -> null
            }

            val anyCare = source.hasCareTime || source.childEntries.any { it.hasCareTime && !it.isSick && !it.isAbsent }
            val anyFree = source.isAbsent || source.childEntries.any { it.isAbsent }
            CopyWeekPreviewItem(
                sourceDay = source,
                targetDay = target,
                willCopyCare = skipReason == null && anyCare,
                willCopyFree = skipReason == null && !anyCare && anyFree,
                skippedReason = skipReason
            )
        }
    }

    fun executeCopyPreviousWeek(items: List<CopyWeekPreviewItem>) {
        val cur = _ui.value
        val isAllChildren = cur.selectedChildId.isBlank() && cur.children.size > 1
        if (isAllChildren) {
            val specsByChild = linkedMapOf<String, MutableList<ReservationSpec>>()
            var totalCare = 0
            var totalFree = 0
            items.filter { it.willCopyCare || it.willCopyFree }.forEach { item ->
                val entries = item.sourceDay.childEntries
                if (entries.isNotEmpty()) {
                    entries.forEach { ce ->
                        val list = specsByChild.getOrPut(ce.childId) { mutableListOf() }
                        when {
                            ce.hasCareTime && !ce.isSick && !ce.isAbsent -> {
                                list.add(ReservationSpec(item.targetDay.dateFi, ce.careStart ?: "08:00", ce.careEnd ?: "16:00", "I"))
                                totalCare++
                            }
                            ce.isAbsent -> {
                                list.add(ReservationSpec(item.targetDay.dateFi, "08:00", "16:00", "A"))
                                totalFree++
                            }
                        }
                    }
                }
            }
            if (specsByChild.values.all { it.isEmpty() }) {
                showToast("Ei kopioitavia päiviä tälle viikolle.")
                return
            }
            val lbl = "Kopioitu viikko ($totalCare hoito-, $totalFree vapaamerkintää)"
            if (cur.isDemoMode) {
                val ds = demoDataset ?: return
                val updatedMap = ds.daysByChild.toMutableMap()
                specsByChild.forEach { (cid, childSpecs) ->
                    if (childSpecs.isNotEmpty()) {
                        updatedMap[cid]?.let { updatedMap[cid] = DemoDataProvider.applyReservationSpecs(it, childSpecs) }
                    }
                }
                demoDataset = ds.copy(daysByChild = updatedMap)
                refreshDemoCalendarView("Tallennettu (demo): $lbl")
                return
            }
            val mockSpecs = specsByChild[MockChildSupport.MOCK_CHILD_ID].orEmpty()
            val realMap = specsByChild.filterKeys { !MockChildSupport.isMockChildId(it) }.filterValues { it.isNotEmpty() }
            if (mockSpecs.isNotEmpty()) {
                mockChildDays = MockChildSupport.applyReservationSpecs(mockChildDays, mockSpecs)
                if (realMap.isEmpty()) {
                    realCalendarBundle?.let { applyCalendarBundleToState(it, fromCache = true) }
                    showToast("Tallennettu paikallisesti (testilapsi): $lbl")
                    return
                }
            }
            val baseUrl = activeBaseUrl() ?: return
            val realChildren = cur.children.filterNot { MockChildSupport.isMockChildId(it.id) }
            runApiCall(
                onStart = { _ui.update { it.copy(isBusy = true) } },
                call = {
                    DaisyApiClient.saveChildReservationsMap(
                        baseUrl = baseUrl,
                        store = store,
                        children = realChildren,
                        specsByChild = realMap,
                        deleteOld = true
                    )
                },
                onSuccess = { msg ->
                    _ui.update { it.copy(toastMessage = msg) }
                    refreshCalendar()
                },
                onAuthError = { msg -> _ui.update { it.copy(isBusy = false, isLoggedIn = false, lastError = msg) } },
                onFailure = { msg -> _ui.update { it.copy(isBusy = false, toastMessage = msg) } }
            )
            return
        }

        val careSpecs = items.filter { it.willCopyCare }.map { item ->
            ReservationSpec(
                dateFi = item.targetDay.dateFi,
                startTime = item.sourceDay.careStart ?: "08:00",
                endTime = item.sourceDay.careEnd ?: "16:00",
                type = "I"
            )
        }
        val freeSpecs = items.filter { it.willCopyFree }.map { item ->
            ReservationSpec(
                dateFi = item.targetDay.dateFi,
                startTime = "08:00",
                endTime = "16:00",
                type = "A"
            )
        }
        val allSpecs = careSpecs + freeSpecs
        if (allSpecs.isEmpty()) {
            showToast("Ei kopioitavia päiviä tälle viikolle.")
            return
        }
        val lbl = "Kopioitu viikko (${careSpecs.size} hoitopv, ${freeSpecs.size} vapaa)"
        saveReservationBatch(allSpecs, deleteOld = true, label = lbl)
    }

    fun retryPendingSave() {
        val pending = _ui.value.pendingRetrySave ?: return
        saveReservationBatch(
            specs = pending.specs,
            deleteOld = pending.deleteOld,
            label = pending.label,
            explicitChildIds = pending.targetChildIds
        )
    }

    fun dismissPendingSave() {
        saveCacheAsync { cache.savePendingBatch(null) }
        _ui.update { it.copy(pendingRetrySave = null, toastMessage = "Odottava tallennus hylätty") }
    }

    private fun saveReservationBatch(
        specs: List<ReservationSpec>,
        deleteOld: Boolean,
        label: String,
        explicitChildIds: List<String>? = null
    ) {
        val targetIds = explicitChildIds?.takeIf { it.isNotEmpty() } ?: _ui.value.effectiveTargetChildIds
        if (_ui.value.isDemoMode) {
            val ds = demoDataset ?: return
            val updatedMap = ds.daysByChild.toMutableMap()
            targetIds.forEach { cid ->
                updatedMap[cid]?.let { updatedMap[cid] = DemoDataProvider.applyReservationSpecs(it, specs) }
            }
            demoDataset = ds.copy(daysByChild = updatedMap)
            refreshDemoCalendarView("Tallennettu (demo): $label")
            return
        }
        val includesMock = targetIds.any { MockChildSupport.isMockChildId(it) }
        val realTargetIds = targetIds.filterNot { MockChildSupport.isMockChildId(it) }
        if (includesMock) {
            mockChildDays = MockChildSupport.applyReservationSpecs(mockChildDays, specs)
            if (realTargetIds.isEmpty()) {
                realCalendarBundle?.let { applyCalendarBundleToState(it, fromCache = true) }
                showToast("Tallennettu paikallisesti (testilapsi): $label")
                return
            }
        }
        val baseUrl = activeBaseUrl() ?: return
        val childrenSnap = _ui.value.children.filterNot { MockChildSupport.isMockChildId(it.id) }
        runApiCall(
            onStart = { _ui.update { it.copy(isBusy = true) } },
            call = {
                DaisyApiClient.saveReservations(
                    baseUrl = baseUrl,
                    store = store,
                    children = childrenSnap,
                    targetChildIds = realTargetIds,
                    specs = specs,
                    deleteOld = deleteOld
                )
            },
            onSuccess = { msg ->
                saveCacheAsync { cache.savePendingBatch(null) }
                _ui.update { it.copy(pendingRetrySave = null, toastMessage = msg) }
                refreshCalendar()
            },
            onAuthError = { msg ->
                val batch = PendingReservationBatch(specs, realTargetIds, deleteOld, label, msg)
                saveCacheAsync { cache.savePendingBatch(batch) }
                _ui.update { it.copy(isBusy = false, isLoggedIn = false, pendingRetrySave = batch, lastError = msg) }
            },
            onFailure = { msg ->
                val batch = PendingReservationBatch(specs, realTargetIds, deleteOld, label, msg)
                saveCacheAsync { cache.savePendingBatch(batch) }
                _ui.update {
                    it.copy(
                        isBusy = false,
                        pendingRetrySave = batch,
                        toastMessage = "Tallennus ei onnistunut – valinnat pidettiin tallessa. Tarkista verkkosivuilta selaimessa."
                    )
                }
            }
        )
    }

    // -------------------------------------------------------------------------
    // SETTINGS, TEMPLATES & CHILD SELECTION
    // -------------------------------------------------------------------------
    fun selectChild(childId: String) {
        if (!_ui.value.isDemoMode) {
            store.saveSelectedChildId(childId)
        }
        _ui.update {
            it.copy(
                selectedChildId = childId,
                combinedPlan = null,
                childProfileInfo = null,
                growthFolders = emptyList(),
                activeFolder = null,
                folderImages = emptyList(),
                serverMonthSummaries = emptyMap()
            )
        }
        if (_ui.value.isDemoMode) {
            refreshDemoCalendarView()
        } else if (MockChildSupport.isMockChildId(childId)) {
            realCalendarBundle?.let { applyCalendarBundleToState(it, fromCache = true) }
        } else {
            refreshCalendar()
        }
        if (_ui.value.activeTab == MainTab.MORE) {
            when (_ui.value.moreSection) {
                MoreSection.CONTACTS -> refreshChildProfileInfo()
                MoreSection.GROWTH_FOLDER -> refreshGrowthFolders()
                MoreSection.VASU -> refreshCombinedPlan()
                else -> Unit
            }
        }
    }

    fun setMockChildEnabled(enabled: Boolean) {
        if (_ui.value.isDemoMode) return
        store.saveMockChildEnabled(enabled)
        if (!enabled) {
            mockChildDays = emptyList()
            if (MockChildSupport.isMockChildId(_ui.value.selectedChildId)) {
                val firstReal = realCalendarBundle?.children?.firstOrNull()?.id ?: ""
                store.saveSelectedChildId(firstReal)
            }
        }
        _ui.update { cur ->
            val nextProfiles = if (enabled) {
                cur.childProfilesById + (MockChildSupport.MOCK_CHILD_ID to mockProfile)
            } else {
                cur.childProfilesById - MockChildSupport.MOCK_CHILD_ID
            }
            cur.copy(
                mockChildEnabled = enabled,
                centres = effectiveCentres(realCentres.ifEmpty { cur.centres }, enabled),
                childProfilesById = nextProfiles,
                toastMessage = if (enabled) "Kuvitteellinen testilapsi (Aino) lisätty paikallisesti" else "Kuvitteellinen testilapsi poistettu"
            )
        }
        realCalendarBundle?.let { applyCalendarBundleToState(it, fromCache = true) }
    }

    fun cycleSelectedChild() {
        val cur = _ui.value
        val kids = cur.children
        if (kids.isEmpty()) return
        val currentIdx = kids.indexOfFirst { it.id == cur.selectedChildId }
        val nextId = when {
            cur.selectedChildId.isBlank() -> kids.first().id
            currentIdx in 0 until kids.lastIndex -> kids[currentIdx + 1].id
            else -> ""
        }
        val nextLabel = if (nextId.isBlank()) {
            "Kaikki lapset"
        } else {
            kids.firstOrNull { it.id == nextId }?.displayName ?: "Lapsi"
        }
        selectChild(nextId)
        showToast("Valittu: $nextLabel")
    }

    fun setForceChildSwitcher(enabled: Boolean) {
        val isDemo = _ui.value.isDemoMode
        if (!isDemo) {
            store.saveForceChildSwitcher(enabled)
        }
        _ui.update { cur ->
            val nextSelected = if (!enabled && cur.children.size == 1) {
                val onlyId = cur.children.first().id
                if (!isDemo) store.saveSelectedChildId(onlyId)
                onlyId
            } else {
                cur.selectedChildId
            }
            cur.copy(
                forceChildSwitcher = enabled,
                selectedChildId = nextSelected,
                toastMessage = if (enabled) "Lapsenvalitsin näkyy myös yhdellä lapsella" else "Lapsenvalitsin vain monilapsiperheessä"
            )
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        if (!_ui.value.isDemoMode) {
            store.saveThemeMode(mode)
        }
        _ui.update { it.copy(themeMode = mode) }
    }

    fun setIncludeWeekendsOverride(include: Boolean) {
        val isDemo = _ui.value.isDemoMode
        if (!isDemo) {
            store.saveIncludeWeekendsOverride(include)
        }
        _ui.update { it.copy(includeWeekendsOverride = include) }
        if (isDemo) {
            refreshDemoCalendarView()
        } else {
            val cachedBundle = realCalendarBundle
            if (cachedBundle != null) {
                applyCalendarBundleToState(cachedBundle, fromCache = true)
            } else {
                refreshCalendar()
            }
        }
    }

    fun setReminderHours(hours: Int) {
        val clamped = hours.coerceIn(1, 72)
        if (_ui.value.isDemoMode) {
            _ui.update { it.copy(reminderHours = clamped) }
            return
        }
        store.saveReminderHours(clamped)
        _ui.update { it.copy(reminderHours = store.getReminderHours()) }
        scheduleReminderWorker(replace = true)
    }

    fun setMonthlyHourLimit(hours: Int) {
        val saved = hours.coerceIn(0, 400)
        if (!_ui.value.isDemoMode) {
            store.saveMonthlyHourLimit(saved)
        }
        _ui.update { cur ->
            val srv = cur.serverMonthSummaries[cur.selectedSummaryMonth]
            val limitArg = if (saved > 0) saved else if (srv == null) cur.detectedMonthlyHourLimit else 0
            val summary = computeMonthlySummary(cur.days, cur.selectedSummaryMonth, limitArg, cur.isOvertimeAnyChild, srv)
            cur.copy(
                monthlyHourLimit = saved,
                monthlySummary = summary,
                toastMessage = if (saved > 0) "Oma tuntiraja asetettu: $saved h/kk" else "Käytetään DaisyFamilyn automaattista tuntirajaa"
            )
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        val isDemo = _ui.value.isDemoMode
        if (!isDemo) {
            store.saveNotificationsEnabled(enabled)
        }
        _ui.update {
            it.copy(
                notificationsEnabled = enabled,
                toastMessage = if (enabled) "Taustailmoitukset käytössä" else "Taustailmoitukset pois päältä"
            )
        }
        if (!isDemo) {
            if (!enabled) {
                ReminderWorker.cancelAllNotifications(getApplication())
            }
            scheduleReminderWorker(replace = true)
        }
    }

    fun setNotifyMissingShifts(enabled: Boolean) {
        val isDemo = _ui.value.isDemoMode
        if (!isDemo) {
            store.saveNotifyMissingShifts(enabled)
            if (!enabled) ReminderWorker.cancelMissingNotification(getApplication())
            scheduleReminderWorker(replace = true)
        }
        _ui.update { it.copy(notifyMissingShifts = enabled) }
    }

    fun setNotifyMessages(enabled: Boolean) {
        if (!_ui.value.isDemoMode) {
            store.saveNotifyMessages(enabled)
            scheduleReminderWorker(replace = true)
        }
        _ui.update { it.copy(notifyMessages = enabled) }
    }

    fun setNotifyBulletins(enabled: Boolean) {
        if (!_ui.value.isDemoMode) {
            store.saveNotifyBulletins(enabled)
            scheduleReminderWorker(replace = true)
        }
        _ui.update { it.copy(notifyBulletins = enabled) }
    }

    fun setNotifyPermissions(enabled: Boolean) {
        if (!_ui.value.isDemoMode) {
            store.saveNotifyPermissions(enabled)
            scheduleReminderWorker(replace = true)
        }
        _ui.update { it.copy(notifyPermissions = enabled) }
    }

    fun setNotifyDiscussions(enabled: Boolean) {
        if (!_ui.value.isDemoMode) {
            store.saveNotifyDiscussions(enabled)
            scheduleReminderWorker(replace = true)
        }
        _ui.update { it.copy(notifyDiscussions = enabled) }
    }

    fun setNotifWindow(startHour: Int, endHour: Int) {
        val s = startHour.coerceIn(0, 23)
        val e = endHour.coerceIn(1, 24)
        if (!_ui.value.isDemoMode) {
            store.saveNotifWindow(s, e)
            scheduleReminderWorker(replace = true)
        }
        val label = if (s == 0 && e >= 24) "ei hiljaisia tunteja (päivähaut)" else String.format(java.util.Locale.US, "klo %02d–%02d", s, e)
        _ui.update {
            it.copy(
                notifWindowStartHour = s,
                notifWindowEndHour = e,
                toastMessage = "Ilmoitusikkuna: $label"
            )
        }
    }

    fun setMissingReminderDays(days: Int) {
        val saved = days.coerceIn(1, 5)
        if (!_ui.value.isDemoMode) {
            store.saveMissingReminderDays(saved)
        }
        _ui.update {
            it.copy(
                missingReminderDays = saved,
                toastMessage = "Vuoromuistutus $saved pv ennen lukittumista"
            )
        }
    }

    fun setLockCutoffHour(hour: Int) {
        val saved = hour.coerceIn(0, 23)
        if (!_ui.value.isDemoMode) {
            store.saveLockCutoffHour(saved)
        }
        _ui.update {
            it.copy(
                lockCutoffHour = saved,
                toastMessage = "Lukitusaika asetettu: klo ${TimeFormatHelper.formatCutoffClock(saved)}"
            )
        }
    }

    fun addOrUpdateTemplate(existingId: String?, label: String, start: String, end: String) {
        val err = TimeFormatHelper.validateCareTimeRange(start, end, _ui.value.isRoundTheClock)
        if (err != null) {
            showToast(err)
            return
        }
        if (_ui.value.isDemoMode) {
            val cleanLabel = label.ifBlank { "$start–$end" }
            _ui.update { cur ->
                val next = if (existingId == null) {
                    cur.templates + ShiftTemplate(UUID.randomUUID().toString(), cleanLabel, start, end)
                } else {
                    cur.templates.map { t ->
                        if (t.id == existingId) t.copy(label = cleanLabel, startTime = start, endTime = end) else t
                    }
                }
                cur.copy(
                    templates = next,
                    toastMessage = if (existingId == null) "Vuoropohja lisätty (demo)" else "Vuoropohja päivitetty (demo)"
                )
            }
            return
        }
        if (existingId == null) {
            store.addTemplate(label, start, end)
            _ui.update { it.copy(templates = store.getTemplates(), toastMessage = "Vuoropohja lisätty") }
        } else {
            store.updateTemplate(existingId, label, start, end)
            _ui.update { it.copy(templates = store.getTemplates(), toastMessage = "Vuoropohja päivitetty") }
        }
    }

    fun deleteTemplate(id: String) {
        if (_ui.value.isDemoMode) {
            _ui.update { cur ->
                cur.copy(
                    templates = cur.templates.filterNot { it.id == id },
                    toastMessage = "Vuoropohja poistettu (demo)"
                )
            }
            return
        }
        store.removeTemplate(id)
        _ui.update { it.copy(templates = store.getTemplates(), toastMessage = "Vuoropohja poistettu") }
    }

    fun sendTestNotification() {
        val state = _ui.value
        val includeWk = state.isRoundTheClock || state.includeWeekendsOverride
        val dayWord = if (includeWk) "päivältä" else "arkipäivältä"
        val countdown = TimeFormatHelper.formatLockCountdown(state.shortestLockTime, state.lockCutoffHour)
        val deadline = TimeFormatHelper.formatLockDeadline(state.shortestLockTime, state.lockCutoffHour)
        val detail = countdown ?: deadline?.let { "lukittuu $it" }
            ?: state.missingPeriodLabel.ifBlank { "lukittuvalla jaksolla" }
        val text = if (state.missingCount > 0) {
            "${state.missingCount} $dayWord puuttuu hoitovuoro ($detail)."
        } else {
            "Kaikki lukittuvan jakson päivät on merkitty. Lukemattomia viestejä: ${state.stats.unreadThreads}."
        }
        val title = if (state.isDemoMode) "Kaunokki (Demotila) – tilannekatsaus" else "Kaunokki – tilannekatsaus"
        ReminderWorker.showNotification(getApplication(), title, text)
        showToast("Testi-ilmoitus lähetetty")
    }

    private fun recordNativeError(message: String) {
        _ui.update { cur ->
            val nextCount = cur.nativeFailureCount + 1
            cur.copy(
                lastError = message,
                nativeFailureCount = nextCount
            )
        }
    }

    private fun scheduleReminderWorker(replace: Boolean) {
        ReminderWorker.schedule(getApplication(), replace = replace)
    }
}
