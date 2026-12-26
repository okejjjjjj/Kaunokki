package fi.kaunokki.v2.ui.state

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fi.kaunokki.v2.data.AttachmentHelper
import fi.kaunokki.v2.data.DemoDataProvider
import fi.kaunokki.v2.data.ChildMessageRecipients
import fi.kaunokki.v2.data.MessageAttachment
import fi.kaunokki.v2.data.MessageItem
import fi.kaunokki.v2.data.MessageRecipient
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
import fi.kaunokki.v2.data.DayMealMenu
import fi.kaunokki.v2.data.MealMenuBundle
import fi.kaunokki.v2.data.MealMenuClient
import fi.kaunokki.v2.data.MealMenuPreset
import fi.kaunokki.v2.data.MealMenuPresets
import fi.kaunokki.v2.data.ThemeMode
import fi.kaunokki.v2.data.AppLanguage
import java.time.LocalDate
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
import java.time.LocalDateTime
import java.util.UUID
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import fi.kaunokki.v2.data.KaunokkiStrings
import fi.kaunokki.v2.R

enum class MainTab { CALENDAR, BULLETINS, MESSAGES, MORE }

enum class MoreSection { HUB, CONTACTS, DISCUSSIONS, GROWTH_FOLDER, VASU, PERMISSIONS }

@Immutable
data class CopyWeekPreviewItem(
    val sourceDay: CalendarDay,
    val targetDay: CalendarDay,
    val willCopyCare: Boolean,
    val willCopyFree: Boolean,
    val skippedReason: String?
)

@Immutable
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
    val appLanguage: AppLanguage = AppLanguage.SYSTEM,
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
    val isOpenWeekend: Boolean = false,
    val isOvertimeAnyChild: Boolean = false,
    val missingCount: Int = 0,
    val missingPeriodLabel: String = "",
    val templates: List<ShiftTemplate> = emptyList(),
    val includeWeekendsOverride: Boolean = false,
    val calendarGridView: Boolean = false,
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
    val serverMonthSummariesByMonth: Map<String, Map<String, ServerMonthSummary>> = emptyMap(),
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
    val childProfilesById: Map<String, ChildProfileInfo> = emptyMap(),
    // Meal Menu (optional)
    val mealMenuEnabled: Boolean = false,
    val mealMenuCustomUrl: String = "",
    val mealMenuOptionId: String = "",
    val mealMenuKitchenId: String = "",
    val mealMenuShowOnFreeDays: Boolean = false,
    val mealMenuBundle: MealMenuBundle? = null,
    val mealMenuLoading: Boolean = false,
    val mealMenuError: String? = null,
    val mealMenuRemotePresetCount: Int = 0
) {
    val activeChild: ChildInfo?
        get() = children.firstOrNull { it.id == selectedChildId } ?: children.firstOrNull()

    val effectiveTargetChildIds: List<String>
        get() = if (selectedChildId.isNotBlank() && children.any { it.id == selectedChildId }) {
            listOf(selectedChildId)
        } else {
            children.map { it.id }
        }

    val includeWeekendsEffective: Boolean
        get() = isOpenWeekend || isRoundTheClock || includeWeekendsOverride

    val showChildSwitcher: Boolean
        get() = children.size > 1

    val activeChildLabel: String
        get() = when {
            selectedChildId.isBlank() && showChildSwitcher -> KaunokkiStrings.get(R.string.label_all_children)
            else -> activeChild?.displayName ?: ""
        }

    val unacknowledgedBulletinCount: Int
        get() = bulletins.count { it.id.isNotBlank() && it.id !in acknowledgedBulletinIds }

    val unseenBulletinCount: Int
        get() = bulletins.count { it.id.isNotBlank() && it.id !in seenBulletinIds }

    val mealMenuPreset: MealMenuPreset?
        get() = MealMenuPresets.findForSite(baseUrl, siteName)

    val mealMenuEffectiveUrl: String
        get() = mealMenuCustomUrl.trim().ifBlank { mealMenuPreset?.url.orEmpty() }

    val mealMenuDays: Map<String, DayMealMenu>
        get() = mealMenuBundle?.days.orEmpty()

    val mealMenuWeekKeys: Set<String>
        get() = mealMenuDays.keys.map { TimeFormatHelper.isoWeekKey(it, 0) }.toSet()

    fun shouldShowMealMenuFor(day: CalendarDay): Boolean =
        mealMenuEnabled && (mealMenuShowOnFreeDays || (day.hasAnyCareTime && !day.isSick && !day.isAbsent))

    fun mealMenuFor(day: CalendarDay): DayMealMenu? =
        if (shouldShowMealMenuFor(day)) mealMenuDays[day.dateIso] else null

}

private data class OfflineSnapshot(
    val hasCredentials: Boolean,
    val username: String,
    val calendar: CalendarBundle?,
    val bulletins: List<BulletinItem>,
    val messages: List<MessageThreadSummary>,
    val centres: List<CentreInfo>,
    val stats: MainStats?,
    val pending: PendingReservationBatch?,
    val mealMenu: MealMenuBundle? = null,
    val mealMenuPresetsRaw: String? = null
)

class KaunokkiViewModel(application: Application) : AndroidViewModel(application) {

    val store = KaunokkiStore(application)
    private val cache = KaunokkiCache(application)
    private val cacheWriteQueue = Channel<() -> Unit>(Channel.UNLIMITED)
    private val cacheWriteMutex = Mutex()

    private var pendingNotificationTarget: String? = null
    private var activeThreadJob: Job? = null
    private var calendarJob: Job? = null
    private var mealMenuJob: Job? = null
    private var mealMenuPresetsJob: Job? = null
    private var demoDataset: DemoDataProvider.DemoDataset? = null
    private var realCalendarBundle: CalendarBundle? = null

    private val _ui = MutableStateFlow(
        KaunokkiUiState(
            siteName = store.getSiteName() ?: "",
            baseUrl = store.getBaseUrl() ?: "",
            username = "",
            themeMode = store.getThemeMode(),
            appLanguage = store.getAppLanguage(),
            selectedChildId = store.getSelectedChildId(),
            templates = store.getTemplates(),
            includeWeekendsOverride = store.isIncludeWeekendsOverride(),
            calendarGridView = store.isCalendarGridView(),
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
            hideAcknowledgedBulletins = store.isHideAcknowledgedBulletins(),
            mealMenuEnabled = store.isMealMenuEnabled(),
            mealMenuCustomUrl = store.getMealMenuCustomUrl(),
            mealMenuOptionId = store.getMealMenuOptionId(),
            mealMenuKitchenId = store.getMealMenuKitchenId(),
            mealMenuShowOnFreeDays = store.isMealMenuShowOnFreeDays()
        )
    )
    val ui: StateFlow<KaunokkiUiState> = _ui.asStateFlow()

    init {
        KaunokkiStrings.init(application)
        viewModelScope.launch(Dispatchers.IO) {
            for (task in cacheWriteQueue) {
                cacheWriteMutex.withLock {
                    runCatching { task() }
                }
            }
        }
        hydrateFromOfflineCacheThenSync()
    }

    private fun hydrateFromOfflineCacheThenSync() {
        viewModelScope.launch {
            val snap = withContext(Dispatchers.IO) {
                val hasCreds = store.hasCompleteCredentials()
                val savedUser = if (hasCreds) store.getUsername() else ""
                if (!hasCreds) {
                    return@withContext OfflineSnapshot(
                        hasCredentials = false,
                        username = "",
                        calendar = null,
                        bulletins = emptyList(),
                        messages = emptyList(),
                        centres = emptyList(),
                        stats = null,
                        pending = null
                    )
                }
                KaunokkiCookieJar.setActiveSession(store.getBaseUrl(), store.getAuthHeader())
                OfflineSnapshot(
                    hasCredentials = true,
                    username = savedUser,
                    calendar = cache.loadCalendar(),
                    bulletins = cache.loadBulletins(),
                    messages = cache.loadMessages(),
                    centres = cache.loadCentres(),
                    stats = cache.loadStats(),
                    pending = cache.loadPendingBatch(),
                    mealMenu = if (store.isMealMenuEnabled()) cache.loadMealMenu() else null,
                    mealMenuPresetsRaw = cache.loadMealMenuPresetsJson()?.also { raw ->
                        runCatching {
                            val (_, list) = MealMenuPresets.parseRemotePresetsJson(raw)
                            MealMenuPresets.setRemotePresets(list)
                        }
                    }
                )
            }
            if (!snap.hasCredentials) {
                _ui.update { it.copy(isBooting = false, isLoggedIn = false, username = "") }
                return@launch
            }
            scheduleReminderWorker(replace = false)
            _ui.update { it.copy(username = snap.username, mealMenuBundle = snap.mealMenu, mealMenuRemotePresetCount = MealMenuPresets.getRemotePresetCount()) }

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

    /**
     * Yhtenäinen API-kutsuapuri: ajaa pyynnön Dispatchers.IO-säikeellä ja käsittelee
     * AuthError / Failure / Ok -haarat yhdenmukaisesti ilman toistoa.
     */
    private fun pauseBackgroundSyncOnAuthError() {
        store.saveBgAuthPaused(true)
        ReminderWorker.cancelScheduled(getApplication())
    }

    private fun <T> runApiCall(
        onStart: (() -> Unit)? = null,
        call: () -> ApiResult<T>,
        onSuccess: (T) -> Unit,
        onAuthError: ((String) -> Unit)? = null,
        onFailure: ((String) -> Unit)? = null,
        recordFailure: Boolean = true,
        toastOnFailure: Boolean = false,
        pauseBgOnAuthError: Boolean = true
    ): Job {
        onStart?.invoke()
        return viewModelScope.launch {
            when (val res = withContext(Dispatchers.IO) { call() }) {
                is ApiResult.Ok -> onSuccess(res.data)
                is ApiResult.AuthError -> {
                    if (pauseBgOnAuthError) {
                        pauseBackgroundSyncOnAuthError()
                    }
                    if (onAuthError != null) {
                        onAuthError(res.message)
                    } else {
                        _ui.update { it.copy(isLoggedIn = false, lastError = res.message) }
                    }
                }
                is ApiResult.Failure -> {
                    val guidedMsg = TimeFormatHelper.formatGuidedErrorMessage(res.message)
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
        cacheWriteQueue.trySend(action)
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
                val wasAuthPaused = store.isBgAuthPaused()
                store.clearBgConnectionErrorState()
                ReminderWorker.cancelConnectionErrorNotification(getApplication())
                if (wasAuthPaused) {
                    scheduleReminderWorker(replace = true)
                }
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
            onResult(false, KaunokkiStrings.get(R.string.login_err_missing_site))
            return
        }
        if (username.isBlank() || password.isBlank()) {
            onResult(false, KaunokkiStrings.get(R.string.login_err_missing_credentials))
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
                    calendarJob?.cancel()
                    calendarJob = null
                    realCalendarBundle = null
                    KaunokkiImageLoader.clearCache()
                    store.saveSelectedChildId("")
                    store.saveMissingSnapshot(0, "", "", false)
                    saveCacheAsync {
                        cache.clearAll(includePublicPresets = false)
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
                            serverMonthSummariesByMonth = emptyMap(),
                            monthlySummary = null,
                            stats = MainStats(),
                            pendingRetrySave = null,
                            missingCount = 0,
                            missingPeriodLabel = "",
                            mealMenuBundle = null,
                            mealMenuError = null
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
                        toastMessage = KaunokkiStrings.get(R.string.toast_logged_in, finalSite)
                    )
                }
                onResult(true, null)
                consumePendingNotificationTarget()
                refreshCoreData()
            },
            onAuthError = { msg -> onResult(false, msg) },
            onFailure = { msg -> onResult(false, msg) },
            recordFailure = false,
            pauseBgOnAuthError = false
        )
    }

    fun enterDemoMode() {
        calendarJob?.cancel()
        calendarJob = null
        activeThreadJob?.cancel()
        activeThreadJob = null
        val ds = DemoDataProvider.createInitialDataset()
        demoDataset = ds
        val initialChildId = ds.children.firstOrNull()?.id ?: ""
        val days = ds.daysByChild[initialChildId].orEmpty()
        val ym = TimeFormatHelper.currentYearMonthKey()
        val months = days.map { it.dateIso.take(7) }.filter { it.length == 7 }.distinct().sorted()
        val activeYm = ym.takeIf { it in months } ?: months.firstOrNull() ?: ym
        val demoByChild = DemoDataProvider.buildDemoServerSummariesByChild(ds, activeYm)
        val srvSummary = pickServerSummaryForChild(demoByChild, initialChildId)
            ?: DemoDataProvider.buildDemoServerSummary(days, activeYm, initialChildId)
        val manualLimit = _ui.value.monthlyHourLimit
        val summary = computeMonthlySummary(days, activeYm, manualLimit, srvSummary.isOverBookingWarning, srvSummary)
        val initialChildObj = ds.children.firstOrNull { it.id == initialChildId }
        val initialIsRtc = initialChildObj?.hasRoundTheClock == true
        val initialIsOpenWk = initialChildObj?.hasOpenWeekend == true
        val bundle = CalendarBundle(
            children = ds.children,
            days = days,
            shortestLockTime = ds.shortestLockTime,
            isRoundTheClock = initialIsRtc,
            isOpenWeekend = initialIsOpenWk,
            isOvertimeAnyChild = srvSummary.isOverBookingWarning,
            detectedMonthlyHourLimit = srvSummary.maxLimitHours,
            serverMonthSummary = srvSummary,
            serverMonthSummariesByChild = demoByChild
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
                siteName = KaunokkiStrings.get(R.string.demo_site_name),
                baseUrl = "https://demo.daisyfamily.fi",
                username = KaunokkiStrings.get(R.string.demo_username),
                themeMode = cur.themeMode,
                appLanguage = cur.appLanguage,
                templates = cur.templates,
                includeWeekendsOverride = cur.includeWeekendsOverride,
                calendarGridView = cur.calendarGridView,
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
                isRoundTheClock = initialIsRtc,
                isOpenWeekend = initialIsOpenWk,
                isOvertimeAnyChild = srvSummary.isOverBookingWarning,
                missingCount = missing.count,
                missingPeriodLabel = missing.periodLabel,
                selectedSummaryMonth = activeYm,
                availableSummaryMonths = months,
                serverMonthSummaries = mapOf(activeYm to srvSummary),
                serverMonthSummariesByMonth = mapOf(activeYm to demoByChild),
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
                mealMenuEnabled = true,
                mealMenuOptionId = "demo_vuorohoito",
                mealMenuShowOnFreeDays = cur.mealMenuShowOnFreeDays,
                mealMenuBundle = DemoDataProvider.createDemoMealMenuBundle(),
                toastMessage = KaunokkiStrings.get(R.string.toast_demo_active)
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
            ds.children.any { it.hasRoundTheClock }
        } else {
            activeChild?.hasRoundTheClock == true
        }
        val isOpenWk = if (selId.isBlank()) {
            ds.children.any { it.hasOpenWeekend }
        } else {
            activeChild?.hasOpenWeekend == true
        }
        val months = days.map { it.dateIso.take(7) }.filter { it.length == 7 }.distinct().sorted()
        val ym = cur.selectedSummaryMonth.takeIf { it in months }
            ?: TimeFormatHelper.currentYearMonthKey().takeIf { it in months }
            ?: months.firstOrNull()
            ?: TimeFormatHelper.currentYearMonthKey()
        val demoByChild = DemoDataProvider.buildDemoServerSummariesByChild(ds, ym)
        val srvSummary = pickServerSummaryForChild(demoByChild, selId)
            ?: DemoDataProvider.buildDemoServerSummary(days, ym, activeChild?.id ?: "")
        val anyDemoOvertime = if (selId.isBlank()) {
            demoByChild.values.any { it.isOverBookingWarning }
        } else {
            srvSummary.isOverBookingWarning
        }
        val manualLimit = cur.monthlyHourLimit
        val limitArg = if (manualLimit > 0) manualLimit else 0
        val summary = computeMonthlySummary(days, ym, limitArg, anyDemoOvertime, srvSummary)
        val bundle = CalendarBundle(
            children = ds.children,
            days = days,
            shortestLockTime = ds.shortestLockTime,
            isRoundTheClock = isRtc,
            isOpenWeekend = isOpenWk,
            isOvertimeAnyChild = anyDemoOvertime,
            detectedMonthlyHourLimit = srvSummary.maxLimitHours,
            serverMonthSummary = srvSummary,
            serverMonthSummariesByChild = demoByChild
        )
        val missing = bundle.computeMissingShifts(cur.includeWeekendsOverride)
        val nextByMonth = cur.serverMonthSummariesByMonth + (ym to demoByChild)
        val projected = projectServerSummaries(nextByMonth, selId)
        _ui.update { s ->
            s.copy(
                isBusy = false,
                children = ds.children,
                days = days,
                isRoundTheClock = isRtc,
                isOpenWeekend = isOpenWk,
                isOvertimeAnyChild = anyDemoOvertime,
                missingCount = missing.count,
                missingPeriodLabel = missing.periodLabel,
                selectedSummaryMonth = ym,
                availableSummaryMonths = months,
                serverMonthSummaries = projected,
                serverMonthSummariesByMonth = nextByMonth,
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
        calendarJob?.cancel()
        calendarJob = null
        mealMenuJob?.cancel()
        mealMenuJob = null
        mealMenuPresetsJob?.cancel()
        mealMenuPresetsJob = null
        KaunokkiImageLoader.clearCache()
        demoDataset = null
        realCalendarBundle = null
        if (!wasDemo) {
            store.clearCredentialsAndSession()
            DaisyApiClient.clearCookies()
            ReminderWorker.cancelScheduled(getApplication())
            ReminderWorker.cancelAllNotifications(getApplication())
            saveCacheAsync {
                cache.clearAll(includePublicPresets = false)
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
                appLanguage = store.getAppLanguage(),
                templates = store.getTemplates(),
                includeWeekendsOverride = store.isIncludeWeekendsOverride(),
                calendarGridView = store.isCalendarGridView(),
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
                mealMenuEnabled = store.isMealMenuEnabled(),
                mealMenuCustomUrl = store.getMealMenuCustomUrl(),
                mealMenuOptionId = store.getMealMenuOptionId(),
                mealMenuKitchenId = store.getMealMenuKitchenId(),
                mealMenuShowOnFreeDays = store.isMealMenuShowOnFreeDays(),
                mealMenuRemotePresetCount = MealMenuPresets.getRemotePresetCount(),
                toastMessage = if (wasDemo) KaunokkiStrings.get(R.string.toast_demo_reset) else KaunokkiStrings.get(R.string.toast_logged_out)
            )
        }
    }

    fun clearAllAppData() {
        activeThreadJob?.cancel()
        activeThreadJob = null
        calendarJob?.cancel()
        calendarJob = null
        mealMenuJob?.cancel()
        mealMenuJob = null
        mealMenuPresetsJob?.cancel()
        mealMenuPresetsJob = null
        MealMenuPresets.clearRemotePresets()
        demoDataset = null
        realCalendarBundle = null
        pendingNotificationTarget = null

        ReminderWorker.cancelScheduled(getApplication())
        ReminderWorker.cancelAllNotifications(getApplication())
        DaisyApiClient.clearCookies()
        KaunokkiImageLoader.clearCache()

        _ui.update { it.copy(isBooting = true, isBusy = true) }
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                while (cacheWriteQueue.tryReceive().isSuccess) {
                    // Tyhjennetään jonossa olleet vanhat välimuistitallennukset ennen täystyhjennystä
                }
                cacheWriteMutex.withLock {
                    store.clearAllData()
                    cache.clearAll(includePublicPresets = true)
                    AttachmentHelper.clearTempAttachments(getApplication())
                    KaunokkiCrypto.deleteKey()
                }
            }
            KaunokkiStrings.refreshLocale(getApplication())
            _ui.update {
                KaunokkiUiState(
                    isLoggedIn = false,
                    isDemoMode = false,
                    isBooting = false,
                    templates = store.defaultTemplates(),
                    toastMessage = KaunokkiStrings.get(R.string.toast_all_data_cleared)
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
            MoreSection.HUB -> Unit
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
        val clean = detail?.trim().orEmpty()
        val msg = if (clean.isNotBlank()) {
            KaunokkiStrings.get(R.string.toast_check_website_prefixed, clean)
        } else {
            KaunokkiStrings.get(R.string.toast_check_website_default)
        }
        showToast(msg)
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
        if (_ui.value.mealMenuEnabled) {
            refreshMealMenu(force = false)
        }
    }

    private fun computeMonthlySummary(
        days: List<CalendarDay>,
        monthKey: String,
        manualHourLimit: Int,
        isServerOvertime: Boolean,
        serverSummary: ServerMonthSummary? = null
    ): MonthlyHoursSummary? = CalendarDomainHelper.computeMonthlySummary(
        days = days,
        monthKey = monthKey,
        manualHourLimit = manualHourLimit,
        isServerOvertime = isServerOvertime,
        serverSummary = serverSummary
    )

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
        val effectiveChildren = bundle.children

        var selChild = store.getSelectedChildId()
        if (selChild.isNotBlank() && effectiveChildren.isNotEmpty() && effectiveChildren.none { it.id == selChild }) {
            selChild = if (effectiveChildren.size == 1) effectiveChildren.first().id else ""
            store.saveSelectedChildId(selChild)
        } else if (selChild.isBlank() && effectiveChildren.size == 1) {
            selChild = effectiveChildren.first().id
            store.saveSelectedChildId(selChild)
        }

        val missing = bundle.computeMissingShifts(store.isIncludeWeekendsOverride())
        if (!fromCache) {
            val coversAllChildren = effectiveChildren.size <= 1 || selChild.isBlank()
            if (coversAllChildren) {
                store.saveMissingSnapshot(
                    missingCount = missing.count,
                    periodLabel = missing.periodLabel,
                    shortestLockTime = bundle.shortestLockTime,
                    isRoundTheClock = bundle.isRoundTheClock,
                    isOpenWeekend = bundle.isOpenWeekend
                )
                if (missing.count == 0) {
                    ReminderWorker.cancelMissingNotification(getApplication())
                }
            }
            store.saveLastSyncEpochMs(System.currentTimeMillis())
            saveCacheAsync { cache.saveCalendar(bundle) }
        }

        val displayDays = bundle.days
        val months = displayDays
            .map { it.dateIso.take(7) }
            .filter { it.length == 7 }
            .distinct()
            .sorted()
        val curYm = _ui.value.selectedSummaryMonth.takeIf { it in months }
            ?: TimeFormatHelper.currentYearMonthKey().takeIf { it in months }
            ?: months.firstOrNull()
            ?: TimeFormatHelper.currentYearMonthKey()

        val mergedByMonth = _ui.value.serverMonthSummariesByMonth.toMutableMap()
        if (bundle.serverMonthSummariesByChild.isNotEmpty()) {
            val ymKey = bundle.serverMonthSummariesByChild.values.firstOrNull()?.yearMonthKey?.takeIf { it.isNotBlank() }
                ?: bundle.serverMonthSummary?.yearMonthKey?.takeIf { it.isNotBlank() }
                ?: curYm
            mergedByMonth[ymKey] = bundle.serverMonthSummariesByChild
        } else {
            bundle.serverMonthSummary?.let { sm ->
                if (sm.yearMonthKey.isNotBlank()) {
                    val keyId = sm.childId.ifBlank { "_default" }
                    val existingMonth = mergedByMonth[sm.yearMonthKey].orEmpty()
                    mergedByMonth[sm.yearMonthKey] = existingMonth + (keyId to sm)
                }
            }
        }
        val mergedServerSummaries = projectServerSummaries(mergedByMonth, selChild)
        val curServerSummary = mergedServerSummaries[curYm]
        val detectedLimit = curServerSummary?.maxLimitHours?.takeIf { it > 0 }
            ?: bundle.detectedMonthlyHourLimit.takeIf { it > 0 }
            ?: _ui.value.detectedMonthlyHourLimit

        val manualLimit = store.getMonthlyHourLimit()
        val effectiveManualOrFallback = if (manualLimit > 0) manualLimit else if (curServerSummary == null) detectedLimit else 0
        val summary = computeMonthlySummary(
            days = displayDays,
            monthKey = curYm,
            manualHourLimit = effectiveManualOrFallback,
            isServerOvertime = bundle.isOvertimeAnyChild,
            serverSummary = curServerSummary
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
                isRoundTheClock = bundle.isRoundTheClock,
                isOpenWeekend = bundle.isOpenWeekend,
                isOvertimeAnyChild = bundle.isOvertimeAnyChild,
                detectedMonthlyHourLimit = detectedLimit,
                missingCount = missing.count,
                missingPeriodLabel = missing.periodLabel,
                selectedSummaryMonth = curYm,
                availableSummaryMonths = months,
                serverMonthSummaries = mergedServerSummaries,
                serverMonthSummariesByMonth = mergedByMonth,
                monthlySummary = summary,
                bulletins = extraBulletins ?: cur.bulletins,
                messageThreads = extraMessages ?: cur.messageThreads,
                centres = extraCentres ?: cur.centres,
                stats = extraStats ?: cur.stats,
                pendingRetrySave = extraPending ?: cur.pendingRetrySave,
                lastError = if (fromCache) cur.lastError else null,
                nativeFailureCount = if (fromCache) cur.nativeFailureCount else 0
            )
        }
        if (!fromCache && mergedByMonth[curYm].isNullOrEmpty()) {
            fetchSummaryForMonth(curYm)
        }
    }

    private fun pickServerSummaryForChild(
        byChild: Map<String, ServerMonthSummary>?,
        selectedChildId: String
    ): ServerMonthSummary? = CalendarDomainHelper.pickServerSummaryForChild(byChild, selectedChildId)

    private fun projectServerSummaries(
        byMonth: Map<String, Map<String, ServerMonthSummary>>,
        selectedChildId: String
    ): Map<String, ServerMonthSummary> = CalendarDomainHelper.projectServerSummaries(byMonth, selectedChildId)

    fun selectSummaryMonth(monthKey: String) {
        _ui.update { cur ->
            var nextByMonth = cur.serverMonthSummariesByMonth
            var monthChildMap = nextByMonth[monthKey]
            if (monthChildMap.isNullOrEmpty() && cur.isDemoMode) {
                val ds = demoDataset
                if (ds != null) {
                    monthChildMap = DemoDataProvider.buildDemoServerSummariesByChild(ds, monthKey)
                    nextByMonth = nextByMonth + (monthKey to monthChildMap)
                }
            }
            val srv = pickServerSummaryForChild(monthChildMap, cur.selectedChildId)
                ?: cur.serverMonthSummaries[monthKey]
                ?: if (cur.isDemoMode) DemoDataProvider.buildDemoServerSummary(cur.days, monthKey, cur.activeChild?.id ?: "") else null
            val nextMap = if (nextByMonth !== cur.serverMonthSummariesByMonth) {
                projectServerSummaries(nextByMonth, cur.selectedChildId)
            } else if (srv != null && cur.serverMonthSummaries[monthKey] == null) {
                cur.serverMonthSummaries + (monthKey to srv)
            } else {
                cur.serverMonthSummaries
            }
            val limitArg = if (cur.monthlyHourLimit > 0) cur.monthlyHourLimit else if (srv == null) cur.detectedMonthlyHourLimit else 0
            val summary = computeMonthlySummary(cur.days, monthKey, limitArg, cur.isOvertimeAnyChild, srv)
            cur.copy(
                selectedSummaryMonth = monthKey,
                serverMonthSummaries = nextMap,
                serverMonthSummariesByMonth = nextByMonth,
                monthlySummary = summary
            )
        }
        if (!_ui.value.isDemoMode && _ui.value.serverMonthSummariesByMonth[monthKey].isNullOrEmpty()) {
            fetchSummaryForMonth(monthKey)
        }
    }

    private fun fetchSummaryForMonth(monthKey: String) {
        val baseUrl = activeBaseUrl() ?: return
        runApiCall(
            call = { DaisyApiClient.fetchMonthSummaries(baseUrl, store, monthKey) },
            onSuccess = { byChild ->
                if (byChild.isNotEmpty()) {
                    _ui.update { cur ->
                        val updatedByMonth = cur.serverMonthSummariesByMonth + (monthKey to byChild)
                        val updatedMap = projectServerSummaries(updatedByMonth, cur.selectedChildId)
                        val sm = updatedMap[monthKey]
                        val nextDetected = sm?.maxLimitHours?.takeIf { it > 0 } ?: cur.detectedMonthlyHourLimit
                        val limitArg = if (cur.monthlyHourLimit > 0) cur.monthlyHourLimit
                            else if (sm == null || sm.maxLimitMinutes <= 0) nextDetected else 0
                        val updatedSummary = if (cur.selectedSummaryMonth == monthKey) {
                            computeMonthlySummary(cur.days, monthKey, limitArg, cur.isOvertimeAnyChild, sm)
                        } else {
                            cur.monthlySummary
                        }
                        cur.copy(
                            serverMonthSummaries = updatedMap,
                            serverMonthSummariesByMonth = updatedByMonth,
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
        val requestedChildId = _ui.value.selectedChildId
        calendarJob?.cancel()
        calendarJob = runApiCall(
            onStart = { _ui.update { it.copy(isBusy = true) } },
            call = { DaisyApiClient.fetchCalendarBundle(baseUrl, store, selectedChildIdOverride = requestedChildId) },
            onSuccess = { bundle ->
                if (_ui.value.selectedChildId != requestedChildId) return@runApiCall
                val wasAuthPaused = store.isBgAuthPaused()
                store.clearBgConnectionErrorState()
                ReminderWorker.cancelConnectionErrorNotification(getApplication())
                if (wasAuthPaused) {
                    scheduleReminderWorker(replace = true)
                }
                applyCalendarBundleToState(bundle, fromCache = false)
            },
            onAuthError = { msg ->
                _ui.update { it.copy(isBusy = false, isLoggedIn = false, lastError = msg) }
            },
            onFailure = { _ ->
                if (_ui.value.selectedChildId != requestedChildId) return@runApiCall
                _ui.update { it.copy(isBusy = false, isOfflineCacheShown = it.days.isNotEmpty()) }
            }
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
                        pauseBackgroundSyncOnAuthError()
                        _ui.update { it.copy(threadLoading = false, isLoggedIn = false, lastError = res.message) }
                    }
                    is ApiResult.Failure -> {
                        val guided = TimeFormatHelper.formatGuidedErrorMessage(res.message)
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
            showToast(KaunokkiStrings.get(R.string.toast_opening_attachment, att.fileName))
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
            guideToWebsiteOnError(KaunokkiStrings.get(R.string.toast_attachment_direct_failed))
            return
        }
        showToast(KaunokkiStrings.get(R.string.toast_downloading_attachment, att.fileName))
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
                    toastMessage = KaunokkiStrings.get(R.string.toast_all_messages_read)
                )
            }
            return
        }
        val baseUrl = activeBaseUrl() ?: return
        runApiCall(
            call = { DaisyApiClient.markAllMessagesRead(baseUrl, store) },
            onSuccess = {
                _ui.update { it.copy(toastMessage = KaunokkiStrings.get(R.string.toast_all_messages_read)) }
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
            val nowIso = LocalDateTime.now().withNano(0).toString()
            val newId = "demo_t_${System.currentTimeMillis()}"
            val demoGuardian = KaunokkiStrings.get(R.string.demo_guardian_name)
            val participantNames = recipients.map { it.name }.ifEmpty { listOf(KaunokkiStrings.get(R.string.nav_daycare)) }
            val newSummary = MessageThreadSummary(
                threadId = newId,
                title = title,
                preview = content.take(80),
                senderName = demoGuardian,
                newestSaved = nowIso,
                messageCount = 1,
                unreadCount = 0,
                attachmentCount = 0
            )
            val newDetail = MessageThreadDetail(
                threadId = newId,
                denyReply = false,
                massThread = false,
                participants = participantNames + demoGuardian,
                messages = listOf(
                    MessageItem(
                        id = "demo_m_${System.currentTimeMillis()}",
                        threadId = newId,
                        senderName = demoGuardian,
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
                    toastMessage = KaunokkiStrings.get(R.string.toast_message_sent_demo)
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
                _ui.update { it.copy(messageSending = false, toastMessage = KaunokkiStrings.get(R.string.toast_message_sent)) }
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
            val nowIso = LocalDateTime.now().withNano(0).toString()
            val demoGuardian = KaunokkiStrings.get(R.string.demo_guardian_name)
            val newMsg = MessageItem(
                id = "demo_reply_${System.currentTimeMillis()}",
                threadId = detail.threadId,
                senderName = demoGuardian,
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
                    title = KaunokkiStrings.get(R.string.messages_reply_subject_prefix, threadTitle),
                    preview = content.take(80),
                    senderName = demoGuardian,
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
                        toastMessage = KaunokkiStrings.get(R.string.toast_reply_new_thread_demo)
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
                        toastMessage = KaunokkiStrings.get(R.string.toast_reply_sent_demo)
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
                        toastMessage = if (detail.massThread) {
                            KaunokkiStrings.get(R.string.toast_reply_new_thread)
                        } else {
                            KaunokkiStrings.get(R.string.toast_reply_sent)
                        }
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
                    toastMessage = KaunokkiStrings.get(R.string.toast_thread_deleted_demo)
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
                        toastMessage = KaunokkiStrings.get(R.string.toast_thread_deleted)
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
                saveCacheAsync { cache.saveCentres(list) }
                _ui.update { it.copy(centres = list, contactsLoading = false) }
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
        if (_ui.value.isDemoMode) {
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
                toastMessage = KaunokkiStrings.get(R.string.toast_bulletins_minimized)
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
            val realKids = curState.children
            viewModelScope.launch {
                val fetched = withContext(Dispatchers.IO) {
                    val map = linkedMapOf<String, ChildProfileInfo>()
                    realKids.forEach { rc ->
                        val res = DaisyApiClient.fetchChildProfileInfo(baseUrl, store, rc.id)
                        if (res is ApiResult.Ok) map[rc.id] = res.data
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
            _ui.update { it.copy(childProfileInfo = nextProfile, childProfilesById = nextMap, toastMessage = KaunokkiStrings.get(R.string.toast_guardian_saved_demo)) }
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
            _ui.update { it.copy(childProfileInfo = nextProf, childProfilesById = nextMap, toastMessage = KaunokkiStrings.get(R.string.toast_backup_saved_demo)) }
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
            _ui.update { it.copy(childProfileInfo = nextProf, childProfilesById = nextMap, toastMessage = KaunokkiStrings.get(R.string.toast_backup_deleted_demo)) }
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
    private fun resolveTargetChildIds(overrideIds: List<String>?): List<String> =
        overrideIds?.filter { it.isNotBlank() }?.distinct()?.takeIf { it.isNotEmpty() }
            ?: _ui.value.effectiveTargetChildIds

    fun saveCareTimes(
        datesFi: List<String>,
        startTime: String,
        endTime: String,
        targetChildIdsOverride: List<String>? = null,
        extraEndDays: Int = 0
    ) {
        val cur = _ui.value
        val targetIds = resolveTargetChildIds(targetChildIdsOverride)
        if (datesFi.isEmpty() || targetIds.isEmpty()) return
        val targetChildren = cur.children.filter { it.id in targetIds }
        val allowRtc = if (targetChildren.isNotEmpty()) {
            targetChildren.any { it.hasRoundTheClock }
        } else {
            cur.isRoundTheClock
        }
        val err = TimeFormatHelper.validateCareTimeRange(startTime, endTime, allowRtc, extraEndDays)
        if (err != null) {
            showToast(err)
            return
        }
        val expanded = CalendarDomainHelper.expandAndMergeCareTimeSpecs(
            days = cur.days,
            selectedDatesFi = datesFi,
            startTime = startTime,
            endTime = endTime,
            targetChildIds = targetIds,
            extraEndDays = extraEndDays,
            preserveNonOverlapping = true
        )
        if (expanded.lockedConflictDates.isNotEmpty()) {
            showToast(KaunokkiStrings.get(R.string.toast_overnight_locked_conflict, expanded.lockedConflictDates.first()))
            return
        }
        if (expanded.specsByChild.isEmpty()) return
        val displayEnd = if (endTime == "00:00" && extraEndDays == 0 && (TimeFormatHelper.timeToMinutes(startTime, false) ?: 0) > 0) {
            TimeFormatHelper.DAY_END_API_TIME
        } else {
            endTime
        }
        val lbl = when {
            expanded.isOvernightOrMultiDay && datesFi.size > 1 ->
                KaunokkiStrings.getQuantity(R.plurals.batch_label_nights, datesFi.size, datesFi.size, startTime, displayEnd)
            expanded.isOvernightOrMultiDay ->
                KaunokkiStrings.get(R.string.batch_label_single_overnight, datesFi.first(), startTime, displayEnd)
            datesFi.size == 1 -> "${datesFi.first()} · $startTime–$displayEnd"
            else -> KaunokkiStrings.get(R.string.batch_label_multi_days_time, datesFi.size, startTime, displayEnd)
        }
        saveChildReservationMapBatch(expanded.specsByChild, deleteOld = true, label = lbl)
    }

    fun markDaysFree(
        datesFi: List<String>,
        onlyEmptyChildren: Boolean = false,
        targetChildIdsOverride: List<String>? = null
    ) {
        if (datesFi.isEmpty()) return
        val cur = _ui.value
        val isAllChildren = cur.selectedChildId.isBlank() && cur.children.size > 1
        val freeWord = KaunokkiStrings.get(R.string.booking_free_day_title)
        if (onlyEmptyChildren && isAllChildren && targetChildIdsOverride.isNullOrEmpty()) {
            val specsByChild = CalendarDomainHelper.buildEmptyChildrenFreeSpecs(cur.days, datesFi)
            if (specsByChild.values.all { it.isEmpty() }) {
                showToast(KaunokkiStrings.get(R.string.toast_no_empty_entries))
                return
            }
            val lbl = if (datesFi.size == 1) {
                KaunokkiStrings.get(R.string.batch_label_single_status, datesFi.first(), freeWord)
            } else {
                KaunokkiStrings.get(R.string.batch_label_multi_status, datesFi.size, freeWord)
            }
            saveChildReservationMapBatch(specsByChild, deleteOld = true, label = lbl)
            return
        }

        val specs = datesFi.map { ReservationSpec(it, "08:00", "16:00", "A") }
        val lbl = if (datesFi.size == 1) {
            KaunokkiStrings.get(R.string.batch_label_single_status, datesFi.first(), freeWord)
        } else {
            KaunokkiStrings.get(R.string.batch_label_multi_status, datesFi.size, freeWord)
        }
        saveReservationBatch(specs, deleteOld = true, label = lbl, targetChildIdsOverride = targetChildIdsOverride)
    }

    fun markDaysSick(datesFi: List<String>, targetChildIdsOverride: List<String>? = null) {
        val specs = datesFi.map { ReservationSpec(it, "08:00", "16:00", "S") }
        val sickWord = KaunokkiStrings.get(R.string.day_status_sick)
        val lbl = if (datesFi.size == 1) {
            KaunokkiStrings.get(R.string.batch_label_single_status, datesFi.first(), sickWord)
        } else {
            KaunokkiStrings.get(R.string.batch_label_multi_status, datesFi.size, sickWord)
        }
        saveReservationBatch(specs, deleteOld = true, label = lbl, targetChildIdsOverride = targetChildIdsOverride)
    }

    fun markLockedDayStatus(
        day: CalendarDay,
        type: String,
        targetChildIdsOverride: List<String>? = null
    ) {
        val rawTargetIds = resolveTargetChildIds(targetChildIdsOverride)
        val targetIds = if (day.childEntries.size > 1 && rawTargetIds.size > 1) {
            rawTargetIds.filter { cid ->
                val ce = day.childEntries.firstOrNull { it.childId == cid }
                if (ce == null) true
                else if (type == "S") !ce.isSick
                else !ce.isAbsent
            }
        } else {
            rawTargetIds
        }
        if (targetIds.isEmpty()) {
            showToast(
                if (type == "S") KaunokkiStrings.get(R.string.toast_already_sick_period)
                else KaunokkiStrings.get(R.string.toast_already_absent_period)
            )
            return
        }
        val statusLabel = if (type == "S") {
            KaunokkiStrings.get(R.string.status_marked_sick_date, day.dateFi)
        } else {
            KaunokkiStrings.get(R.string.status_marked_absent_date, day.dateFi)
        }
        if (_ui.value.isDemoMode) {
            val ds = demoDataset ?: return
            val specs = listOf(ReservationSpec(day.dateFi, "08:00", "16:00", type))
            val updatedMap = ds.daysByChild.toMutableMap()
            targetIds.forEach { cid ->
                updatedMap[cid]?.let { updatedMap[cid] = DemoDataProvider.applyReservationSpecs(it, specs, preserveExistingCareTime = true) }
            }
            demoDataset = ds.copy(daysByChild = updatedMap)
            refreshDemoCalendarView(KaunokkiStrings.get(R.string.toast_demo_suffix, statusLabel))
            return
        }
        val baseUrl = activeBaseUrl() ?: return
        val childrenSnap = _ui.value.children
        runApiCall(
            onStart = { _ui.update { it.copy(isBusy = true) } },
            call = {
                DaisyApiClient.saveLockedDayStatus(
                    baseUrl = baseUrl,
                    store = store,
                    children = childrenSnap,
                    targetChildIds = targetIds,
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

    fun deleteDayReservation(day: CalendarDay, targetChildIdsOverride: List<String>? = null) {
        val cur = _ui.value
        val targetIds = resolveTargetChildIds(targetChildIdsOverride)
        if (targetIds.isEmpty()) return
        val plan = CalendarDomainHelper.buildDeleteDayPlan(cur.days, day, targetIds)
        val successMsg = if (plan.hasLinkedMorning) {
            KaunokkiStrings.get(R.string.toast_overnight_deleted, day.weekdayShort, day.dayMonthShort, plan.linkedMorningSummaries.first())
        } else {
            KaunokkiStrings.get(R.string.toast_entry_deleted, day.weekdayShort, day.dayMonthShort)
        }
        if (cur.isDemoMode) {
            val ds = demoDataset ?: return
            val updatedMap = ds.daysByChild.toMutableMap()
            plan.daysToDeleteByChild.forEach { (cid, delDays) ->
                var list = updatedMap[cid] ?: return@forEach
                delDays.forEach { delDay ->
                    list = DemoDataProvider.deleteDay(list, delDay.dateIso)
                }
                updatedMap[cid] = list
            }
            plan.replacementSpecsByChild.forEach { (cid, repSpecs) ->
                updatedMap[cid]?.let { updatedMap[cid] = DemoDataProvider.applyReservationSpecs(it, repSpecs) }
            }
            demoDataset = ds.copy(daysByChild = updatedMap)
            refreshDemoCalendarView(successMsg)
            return
        }
        val baseUrl = activeBaseUrl() ?: return
        val childrenSnap = cur.children
        runApiCall(
            onStart = { _ui.update { it.copy(isBusy = true) } },
            call = {
                val groupedDeletes = plan.daysToDeleteByChild.entries.groupBy { (_, delDays) ->
                    delDays.map { it.dateIso }
                }
                for ((_, entries) in groupedDeletes) {
                    val groupChildIds = entries.map { it.key }
                    val groupDays = entries.first().value
                    val delRes = DaisyApiClient.deleteReservations(
                        baseUrl = baseUrl,
                        store = store,
                        children = childrenSnap,
                        targetChildIds = groupChildIds,
                        days = groupDays
                    )
                    if (delRes !is ApiResult.Ok) return@runApiCall delRes
                }
                if (plan.replacementSpecsByChild.isNotEmpty()) {
                    val saveRes = DaisyApiClient.saveChildReservationsMap(
                        baseUrl = baseUrl,
                        store = store,
                        children = childrenSnap,
                        specsByChild = plan.replacementSpecsByChild,
                        deleteOld = true
                    )
                    if (saveRes !is ApiResult.Ok) return@runApiCall saveRes
                }
                ApiResult.Ok(successMsg)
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
                refreshCalendar()
            },
            recordFailure = false
        )
    }

    fun buildCopyPreviousWeekPreview(targetWeekKey: String, sourceWeeksBack: Int = 1, repeatWeeks: Int = 1): List<CopyWeekPreviewItem> {
        val cur = _ui.value
        return CalendarDomainHelper.buildCopyPreviousWeekPreview(
            days = cur.days,
            targetWeekKey = targetWeekKey,
            includeWeekends = cur.includeWeekendsEffective,
            isAllChildrenMode = cur.selectedChildId.isBlank() && cur.children.size > 1,
            sourceWeeksBack = sourceWeeksBack,
            repeatWeeks = repeatWeeks
        )
    }

    fun executeCopyPreviousWeek(items: List<CopyWeekPreviewItem>) {
        val cur = _ui.value
        val targetWkCount = items.map {
            TimeFormatHelper.isoWeekKey(it.targetDay.dateIso, it.targetDay.weekNumber)
        }.distinct().size
        val isAllChildren = cur.selectedChildId.isBlank() && cur.children.size > 1
        if (isAllChildren) {
            val result = CalendarDomainHelper.buildCopyWeekMultiChildSpecs(items)
            if (result.specsByChild.values.all { it.isEmpty() }) {
                showToast(KaunokkiStrings.get(R.string.toast_no_days_to_copy))
                return
            }
            val lbl = if (targetWkCount > 1) {
                KaunokkiStrings.get(R.string.batch_copy_multi_weeks_multi_child, targetWkCount, result.totalCare, result.totalFree)
            } else {
                KaunokkiStrings.get(R.string.batch_copy_single_week_multi_child, result.totalCare, result.totalFree)
            }
            saveChildReservationMapBatch(result.specsByChild, deleteOld = true, label = lbl)
            return
        }

        val result = CalendarDomainHelper.buildCopyWeekSingleChildSpecs(items)
        if (result.allSpecs.isEmpty()) {
            showToast(KaunokkiStrings.get(R.string.toast_no_days_to_copy))
            return
        }
        val lbl = if (targetWkCount > 1) {
            KaunokkiStrings.get(R.string.batch_copy_multi_weeks_single_child, targetWkCount, result.careCount, result.freeCount)
        } else {
            KaunokkiStrings.get(R.string.batch_copy_single_week_single_child, result.careCount, result.freeCount)
        }
        saveReservationBatch(result.allSpecs, deleteOld = true, label = lbl)
    }

    fun retryPendingSave() {
        val pending = _ui.value.pendingRetrySave ?: return
        saveChildReservationMapBatch(
            specsByChild = pending.specsByChild,
            deleteOld = pending.deleteOld,
            label = pending.label
        )
    }

    fun dismissPendingSave() {
        saveCacheAsync { cache.savePendingBatch(null) }
        _ui.update { it.copy(pendingRetrySave = null, toastMessage = KaunokkiStrings.get(R.string.toast_pending_save_dismissed)) }
    }

    private fun saveReservationBatch(
        specs: List<ReservationSpec>,
        deleteOld: Boolean,
        label: String,
        targetChildIdsOverride: List<String>? = null
    ) {
        val targetIds = resolveTargetChildIds(targetChildIdsOverride)
        if (specs.isEmpty() || targetIds.isEmpty()) return
        saveChildReservationMapBatch(
            specsByChild = targetIds.associateWith { specs },
            deleteOld = deleteOld,
            label = label
        )
    }

    private fun saveChildReservationMapBatch(
        specsByChild: Map<String, List<ReservationSpec>>,
        deleteOld: Boolean,
        label: String
    ) {
        val cleanMap = specsByChild.filter { it.key.isNotBlank() && it.value.isNotEmpty() }
        if (cleanMap.isEmpty()) return
        val cur = _ui.value
        if (cur.isDemoMode) {
            val ds = demoDataset ?: return
            val updatedMap = ds.daysByChild.toMutableMap()
            cleanMap.forEach { (cid, childSpecs) ->
                updatedMap[cid]?.let { updatedMap[cid] = DemoDataProvider.applyReservationSpecs(it, childSpecs) }
            }
            demoDataset = ds.copy(daysByChild = updatedMap)
            refreshDemoCalendarView(KaunokkiStrings.get(R.string.toast_saved_demo, label))
            return
        }
        val baseUrl = activeBaseUrl() ?: return
        val childrenSnap = cur.children
        runApiCall(
            onStart = { _ui.update { it.copy(isBusy = true) } },
            call = {
                DaisyApiClient.saveChildReservationsMap(
                    baseUrl = baseUrl,
                    store = store,
                    children = childrenSnap,
                    specsByChild = cleanMap,
                    deleteOld = deleteOld
                )
            },
            onSuccess = { msg ->
                saveCacheAsync { cache.savePendingBatch(null) }
                _ui.update { it.copy(pendingRetrySave = null, toastMessage = msg) }
                refreshCalendar()
            },
            onAuthError = { msg ->
                val batch = PendingReservationBatch(cleanMap, deleteOld, label, msg)
                saveCacheAsync { cache.savePendingBatch(batch) }
                _ui.update { it.copy(isBusy = false, isLoggedIn = false, pendingRetrySave = batch, lastError = msg) }
            },
            onFailure = { msg ->
                val batch = PendingReservationBatch(cleanMap, deleteOld, label, msg)
                saveCacheAsync { cache.savePendingBatch(batch) }
                _ui.update {
                    it.copy(
                        isBusy = false,
                        pendingRetrySave = batch,
                        toastMessage = KaunokkiStrings.get(R.string.toast_save_failed_kept)
                    )
                }
            }
        )
    }

    // -------------------------------------------------------------------------
    // SETTINGS, TEMPLATES & CHILD SELECTION
    // -------------------------------------------------------------------------
    fun selectChild(childId: String) {
        val prevCentre = _ui.value.activeChild?.activePlacement?.centre?.trim().orEmpty()
        if (!_ui.value.isDemoMode) {
            store.saveSelectedChildId(childId)
        }
        _ui.update { cur ->
            val projected = projectServerSummaries(cur.serverMonthSummariesByMonth, childId)
            val srv = projected[cur.selectedSummaryMonth]
            val limitArg = if (cur.monthlyHourLimit > 0) cur.monthlyHourLimit else if (srv == null) cur.detectedMonthlyHourLimit else 0
            val nextSummary = if (srv != null) {
                computeMonthlySummary(cur.days, cur.selectedSummaryMonth, limitArg, cur.isOvertimeAnyChild, srv)
            } else cur.monthlySummary
            cur.copy(
                selectedChildId = childId,
                combinedPlan = null,
                childProfileInfo = null,
                growthFolders = emptyList(),
                activeFolder = null,
                folderImages = emptyList(),
                serverMonthSummaries = projected,
                monthlySummary = nextSummary
            )
        }
        val nextState = _ui.value
        val nextCentre = nextState.activeChild?.activePlacement?.centre?.trim().orEmpty()
        if (nextState.isDemoMode) {
            refreshDemoCalendarView()
        } else {
            refreshCalendar()
            if (!nextState.isDemoMode && nextState.mealMenuEnabled && nextState.mealMenuKitchenId.isBlank() &&
                nextCentre.isNotBlank() && !nextCentre.equals(prevCentre, ignoreCase = true)
            ) {
                refreshMealMenu(force = true, allowPresetSync = false)
            }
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
            KaunokkiStrings.get(R.string.label_all_children)
        } else {
            kids.firstOrNull { it.id == nextId }?.displayName ?: KaunokkiStrings.get(R.string.label_child_fallback)
        }
        selectChild(nextId)
        showToast(KaunokkiStrings.get(R.string.toast_selected_child, nextLabel))
    }

    fun setThemeMode(mode: ThemeMode) {
        if (!_ui.value.isDemoMode) {
            store.saveThemeMode(mode)
        }
        _ui.update { it.copy(themeMode = mode) }
    }

    fun setAppLanguage(language: AppLanguage) {
        store.saveAppLanguage(language)
        KaunokkiStrings.refreshLocale(getApplication())
        _ui.update { cur ->
            val refreshedDays = cur.days.map { d ->
                val parsed = runCatching { LocalDate.parse(d.dateIso) }.getOrNull()
                if (parsed != null) d.copy(weekdayShort = TimeFormatHelper.weekdayShort(parsed)) else d
            }
            val srv = cur.serverMonthSummaries[cur.selectedSummaryMonth]
            val limitArg = if (cur.monthlyHourLimit > 0) cur.monthlyHourLimit else if (srv == null) cur.detectedMonthlyHourLimit else 0
            val nextSummary = computeMonthlySummary(refreshedDays, cur.selectedSummaryMonth, limitArg, cur.isOvertimeAnyChild, srv)
            val nextDemoMeal = if (cur.isDemoMode && cur.mealMenuEnabled) {
                DemoDataProvider.createDemoMealMenuBundle(optionId = cur.mealMenuOptionId.ifBlank { "demo_vuorohoito" })
            } else {
                cur.mealMenuBundle
            }
            cur.copy(
                appLanguage = language,
                days = refreshedDays,
                monthlySummary = nextSummary,
                mealMenuBundle = nextDemoMeal
            )
        }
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

    fun setCalendarGridView(enabled: Boolean) {
        if (!_ui.value.isDemoMode) {
            store.saveCalendarGridView(enabled)
        }
        _ui.update { it.copy(calendarGridView = enabled) }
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
                toastMessage = if (saved > 0) KaunokkiStrings.get(R.string.toast_custom_hour_limit_set, saved) else KaunokkiStrings.get(R.string.toast_auto_hour_limit_set)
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
                toastMessage = if (enabled) KaunokkiStrings.get(R.string.toast_bg_notifs_enabled) else KaunokkiStrings.get(R.string.toast_bg_notifs_disabled)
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
        val label = if (s == 0 && e >= 24) {
            KaunokkiStrings.get(R.string.notif_window_no_quiet_hours)
        } else {
            KaunokkiStrings.get(R.string.notif_window_clock_range, s, e)
        }
        _ui.update {
            it.copy(
                notifWindowStartHour = s,
                notifWindowEndHour = e,
                toastMessage = KaunokkiStrings.get(R.string.toast_notif_window_set, label)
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
                toastMessage = KaunokkiStrings.get(R.string.toast_missing_reminder_days_set, saved)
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
                toastMessage = KaunokkiStrings.get(R.string.toast_lock_cutoff_set, TimeFormatHelper.formatCutoffClock(saved))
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
                    toastMessage = if (existingId == null) {
                        KaunokkiStrings.get(R.string.toast_template_added_demo)
                    } else {
                        KaunokkiStrings.get(R.string.toast_template_updated_demo)
                    }
                )
            }
            return
        }
        if (existingId == null) {
            store.addTemplate(label, start, end)
            _ui.update { it.copy(templates = store.getTemplates(), toastMessage = KaunokkiStrings.get(R.string.toast_template_added)) }
        } else {
            store.updateTemplate(existingId, label, start, end)
            _ui.update { it.copy(templates = store.getTemplates(), toastMessage = KaunokkiStrings.get(R.string.toast_template_updated)) }
        }
    }

    fun deleteTemplate(id: String) {
        if (_ui.value.isDemoMode) {
            _ui.update { cur ->
                cur.copy(
                    templates = cur.templates.filterNot { it.id == id },
                    toastMessage = KaunokkiStrings.get(R.string.toast_template_deleted_demo)
                )
            }
            return
        }
        store.removeTemplate(id)
        _ui.update { it.copy(templates = store.getTemplates(), toastMessage = KaunokkiStrings.get(R.string.toast_template_deleted)) }
    }

    fun sendTestNotification() {
        val state = _ui.value
        val includeWk = state.includeWeekendsEffective
        val countdown = TimeFormatHelper.formatLockCountdown(state.shortestLockTime, state.lockCutoffHour)
        val deadline = TimeFormatHelper.formatLockDeadline(state.shortestLockTime, state.lockCutoffHour)
        val detail = countdown ?: deadline?.let { KaunokkiStrings.get(R.string.notif_detail_locks_at_lower, it) }
            ?: state.missingPeriodLabel.ifBlank { KaunokkiStrings.get(R.string.notif_detail_in_lock_window) }
        val text = if (state.missingCount > 0) {
            if (includeWk) {
                KaunokkiStrings.getQuantity(R.plurals.notif_test_missing_days, state.missingCount, state.missingCount, detail)
            } else {
                KaunokkiStrings.getQuantity(R.plurals.notif_test_missing_weekdays, state.missingCount, state.missingCount, detail)
            }
        } else {
            KaunokkiStrings.get(R.string.notif_test_all_marked, state.stats.unreadThreads)
        }
        val title = if (state.isDemoMode) {
            KaunokkiStrings.get(R.string.notif_test_title_demo)
        } else {
            KaunokkiStrings.get(R.string.notif_test_title)
        }
        ReminderWorker.showNotification(getApplication(), title, text)
        showToast(KaunokkiStrings.get(R.string.toast_test_notif_sent))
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

    fun setMealMenuEnabled(enabled: Boolean) {
        val isDemo = _ui.value.isDemoMode
        if (!isDemo) {
            store.saveMealMenuEnabled(enabled)
        }
        _ui.update {
            it.copy(
                mealMenuEnabled = enabled,
                mealMenuError = if (enabled) it.mealMenuError else null,
                toastMessage = if (enabled) KaunokkiStrings.get(R.string.toast_meal_menu_enabled) else KaunokkiStrings.get(R.string.toast_meal_menu_disabled)
            )
        }
        if (enabled) {
            refreshMealMenu(force = true)
        }
    }



    fun setMealMenuCustomUrl(rawUrl: String) {
        val cleaned = rawUrl.trim()
        val isDemo = _ui.value.isDemoMode
        if (!isDemo) {
            store.saveMealMenuCustomUrl(cleaned)
            store.saveMealMenuOptionId("")
            store.saveMealMenuKitchenId("")
        }
        _ui.update {
            it.copy(
                mealMenuCustomUrl = cleaned,
                mealMenuOptionId = "",
                mealMenuKitchenId = "",
                mealMenuError = null,
                toastMessage = if (cleaned.isBlank()) KaunokkiStrings.get(R.string.toast_meal_menu_auto_restored) else KaunokkiStrings.get(R.string.toast_meal_menu_url_saved)
            )
        }
        if (_ui.value.mealMenuEnabled) {
            refreshMealMenu(force = true)
        }
    }

    fun setMealMenuKitchen(kitchenId: String) {
        val cleaned = kitchenId.trim()
        if (_ui.value.isDemoMode) return
        store.saveMealMenuKitchenId(cleaned)
        store.saveMealMenuOptionId("")
        _ui.update {
            it.copy(
                mealMenuKitchenId = cleaned,
                mealMenuOptionId = "",
                mealMenuError = null
            )
        }
        if (_ui.value.mealMenuEnabled) {
            refreshMealMenu(force = true)
        }
    }

    fun setMealMenuOption(optionId: String) {
        val cleaned = optionId.trim()
        val isDemo = _ui.value.isDemoMode
        if (isDemo) {
            _ui.update {
                it.copy(
                    mealMenuOptionId = cleaned,
                    mealMenuBundle = DemoDataProvider.createDemoMealMenuBundle(optionId = cleaned)
                )
            }
            return
        }
        val allowSync = true
        if (allowSync) {
            store.saveMealMenuOptionId(cleaned)
        }
        _ui.update { it.copy(mealMenuOptionId = cleaned, mealMenuError = null) }
        if (_ui.value.mealMenuEnabled) {
            refreshMealMenu(force = true, allowPresetSync = allowSync)
        }
    }

    fun setMealMenuShowOnFreeDays(show: Boolean) {
        if (!_ui.value.isDemoMode) {
            store.saveMealMenuShowOnFreeDays(show)
        }
        _ui.update { it.copy(mealMenuShowOnFreeDays = show) }
    }

    fun refreshMealMenu(force: Boolean = true, allowPresetSync: Boolean = true) {
        val cur = _ui.value
        if (!cur.mealMenuEnabled) return
        if (allowPresetSync && !cur.isDemoMode && (force || MealMenuPresets.getRemotePresetCount() == 0 || (cur.mealMenuCustomUrl.isBlank() && cur.mealMenuPreset == null))) {
            refreshMealMenuPresetsIfNeeded(force = force)
        }
        if (cur.isDemoMode) {
            _ui.update {
                it.copy(
                    mealMenuBundle = DemoDataProvider.createDemoMealMenuBundle(
                        optionId = it.mealMenuOptionId.ifBlank { "demo_vuorohoito" }
                    ),
                    mealMenuLoading = false,
                    mealMenuError = null
                )
            }
            return
        }

        val effectiveUrl = cur.mealMenuEffectiveUrl
        if (effectiveUrl.isBlank()) {
            _ui.update {
                it.copy(
                    mealMenuLoading = false,
                    mealMenuError = KaunokkiStrings.get(R.string.meal_menu_err_no_auto_url)
                )
            }
            return
        }

        val existing = cur.mealMenuBundle
        val freshWindowMs = 6L * 60L * 60L * 1000L
        if (!force && existing != null &&
            existing.days.isNotEmpty() &&
            System.currentTimeMillis() - existing.fetchedAtEpochMs < freshWindowMs &&
            (cur.mealMenuOptionId.isBlank() || existing.selectedOptionId == cur.mealMenuOptionId) &&
            (cur.mealMenuKitchenId.isBlank() || existing.selectedKitchenId == cur.mealMenuKitchenId)
        ) {
            return
        }

        val preset = if (cur.mealMenuCustomUrl.isBlank()) {
            cur.mealMenuPreset
        } else {
            MealMenuPresets.allPresets().firstOrNull {
                it.url.equals(cur.mealMenuCustomUrl.trim(), ignoreCase = true)
            }
        }
        val preferredOpt = cur.mealMenuOptionId
        val preferRtc = cur.isRoundTheClock
        val preferredCentreName = cur.activeChild?.activePlacement?.centre?.trim().orEmpty()
            .ifBlank { cur.centres.firstOrNull()?.centreName?.trim().orEmpty() }

        mealMenuJob?.cancel()
        mealMenuJob = viewModelScope.launch {
            _ui.update { it.copy(mealMenuLoading = true, mealMenuError = null) }
            val result = withContext(Dispatchers.IO) {
                MealMenuClient.fetchMenu(
                    rawUrl = effectiveUrl,
                    preferredOptionId = preferredOpt,
                    preferRoundTheClock = preferRtc,
                    preset = preset,
                    preferredRestaurantId = cur.mealMenuKitchenId,
                    preferredCentreName = preferredCentreName
                )
            }
            result.fold(
                onSuccess = { bundle ->
                    saveCacheAsync { cache.saveMealMenu(bundle) }
                    if (preferredOpt.isBlank() && bundle.selectedOptionId.isNotBlank()) {
                        store.saveMealMenuOptionId(bundle.selectedOptionId)
                    }
                    // Säilytä mealMenuKitchenId tyhjänä automaattitilassa, jotta päiväkodin täsmäytys toimii jatkossakin
                    _ui.update {
                        it.copy(
                            mealMenuBundle = bundle,
                            mealMenuOptionId = bundle.selectedOptionId.ifBlank { it.mealMenuOptionId },
                            mealMenuLoading = false,
                            mealMenuError = null
                        )
                    }
                },
                onFailure = { err ->
                    _ui.update {
                        it.copy(
                            mealMenuLoading = false,
                            mealMenuError = err.message ?: KaunokkiStrings.get(R.string.meal_menu_err_fetch_failed)
                        )
                    }
                    val latest = _ui.value
                    if (allowPresetSync &&
                        !latest.isDemoMode &&
                        latest.mealMenuCustomUrl.isBlank() &&
                        (System.currentTimeMillis() - store.getMealMenuPresetsLastFetchMs()) >= MealMenuPresets.REMOTE_REFRESH_INTERVAL_MS
                    ) {
                        refreshMealMenuPresetsIfNeeded(force = false)
                    }
                }
            )
        }
    }


    fun refreshMealMenuPresetsIfNeeded(force: Boolean = true) {
        val cur = _ui.value
        if (cur.isDemoMode) return
        val url = MealMenuPresets.DEFAULT_REMOTE_PRESETS_URL
        if (url.isBlank()) return

        val hasRemoteLoaded = MealMenuPresets.getRemotePresetCount() > 0
        val lastFetch = store.getMealMenuPresetsLastFetchMs()
        val now = System.currentTimeMillis()
        if (!force && hasRemoteLoaded && lastFetch > 0L && (now - lastFetch) < MealMenuPresets.REMOTE_REFRESH_INTERVAL_MS) {
            return
        }

        val etag = if (force || !hasRemoteLoaded) "" else store.getMealMenuPresetsEtag()
        mealMenuPresetsJob?.cancel()
        mealMenuPresetsJob = viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                MealMenuClient.fetchRemotePresets(url, etag)
            }
            result.onSuccess { res ->
                val ts = System.currentTimeMillis()
                store.saveMealMenuPresetsLastFetchMs(ts)
                if (res.etag.isNotBlank()) {
                    store.saveMealMenuPresetsEtag(res.etag)
                }
                if (!res.notModified) {
                    saveCacheAsync { cache.saveMealMenuPresetsJson(res.rawJson) }
                    MealMenuPresets.setRemotePresets(res.presets)
                    _ui.update { it.copy(mealMenuRemotePresetCount = res.presets.size) }
                    if (_ui.value.mealMenuEnabled && _ui.value.mealMenuCustomUrl.isBlank()) {
                        refreshMealMenu(force = true, allowPresetSync = false)
                    }
                }
            }
        }
    }

    private fun scheduleReminderWorker(replace: Boolean) {
        ReminderWorker.schedule(getApplication(), replace = replace)
    }
}
