package fi.kaunokki.v2

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import fi.kaunokki.v2.data.CalendarDay
import fi.kaunokki.v2.data.DayMealMenu
import fi.kaunokki.v2.data.ShiftTemplate
import fi.kaunokki.v2.ui.screens.BulletinsScreen
import fi.kaunokki.v2.ui.screens.CalendarScreen
import fi.kaunokki.v2.ui.screens.computeInitialCalendarListIndex
import fi.kaunokki.v2.ui.screens.CopyPreviousWeekSheet
import fi.kaunokki.v2.ui.screens.LockedDayAbsentSheet
import fi.kaunokki.v2.ui.screens.LoginScreen
import fi.kaunokki.v2.ui.screens.MarkFreeBatchSheet
import fi.kaunokki.v2.ui.screens.MealMenuDaySheet
import fi.kaunokki.v2.ui.screens.MessagesScreen
import fi.kaunokki.v2.ui.screens.MoreHubScreen
import fi.kaunokki.v2.ui.screens.MultiDayShiftSheet
import fi.kaunokki.v2.ui.screens.SingleDayBookingSheet
import fi.kaunokki.v2.ui.screens.TemplateEditorSheet
import fi.kaunokki.v2.ui.state.KaunokkiViewModel
import fi.kaunokki.v2.ui.state.MainTab
import fi.kaunokki.v2.ui.state.MoreSection
import fi.kaunokki.v2.ui.theme.KaunokkiIcons
import fi.kaunokki.v2.ui.theme.KaunokkiTheme
import fi.kaunokki.v2.ui.theme.LocalKaunokkiColors
import fi.kaunokki.v2.ui.theme.kaunokkiScreenBackdrop
import fi.kaunokki.v2.worker.ReminderWorker
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.LocalDate

class MainActivity : ComponentActivity() {

    private val viewModel: KaunokkiViewModel by viewModels()

    private val notificationPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* handled */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ensureNotificationPermission()

        intent?.getStringExtra(ReminderWorker.EXTRA_TARGET_DESTINATION)?.let { target ->
            viewModel.handleNotificationDestination(target)
        }

        setContent {
            val themeMode by remember(viewModel) {
                viewModel.ui.map { it.themeMode }.distinctUntilChanged()
            }.collectAsState(initial = viewModel.ui.value.themeMode)
            KaunokkiTheme(themeMode = themeMode) {
                KaunokkiAppRoot(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(ReminderWorker.EXTRA_TARGET_DESTINATION)?.let { target ->
            viewModel.handleNotificationDestination(target)
        }
    }

    private fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

@Composable
private fun KaunokkiAppRoot(viewModel: KaunokkiViewModel) {
    val context = LocalContext.current
    val state by viewModel.ui.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    fun openInBrowser(path: String = "/caretimecalendar", note: String? = null) {
        if (state.isDemoMode) {
            viewModel.showToast("Verkkosivujen avaus ei ole käytettävissä demotilassa")
            return
        }
        val url = viewModel.buildBrowserUrl(path)
        if (!note.isNullOrBlank()) {
            viewModel.showToast(note)
        }
        val opened = runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        if (!opened) {
            viewModel.guideToWebsiteOnError("Selainta ei saatu avattua")
        }
    }

    LaunchedEffect(state.toastMessage) {
        val msg = state.toastMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    if (state.isBooting) {
        BootSplashScreen()
        return
    }

    if (!state.isLoggedIn) {
        Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { loginPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(loginPadding)
            ) {
                LoginScreen(
                    initialSite = state.siteName,
                    initialUsername = state.username,
                    initialError = state.lastError,
                    onLogin = { site, user, pass, done ->
                        viewModel.loginWithCredentials(site, user, pass, done)
                    },
                    onEnterDemoMode = { viewModel.enterDemoMode() }
                )
            }
        }
        return
    }

    BackHandler(
        enabled = (state.activeTab == MainTab.MESSAGES && (state.activeThread != null || state.threadLoading)) ||
            (state.activeTab == MainTab.MORE && state.moreSection != MoreSection.HUB)
    ) {
        when {
            state.activeTab == MainTab.MESSAGES && (state.activeThread != null || state.threadLoading) -> viewModel.closeMessageThread()
            state.activeTab == MainTab.MORE && state.activeFolder != null -> viewModel.closeGrowthFolder()
            state.activeTab == MainTab.MORE && state.moreSection != MoreSection.HUB -> viewModel.openMoreSection(MoreSection.HUB)
        }
    }

    var bookingDay by remember { mutableStateOf<CalendarDay?>(null) }
    var lockedAbsentDay by remember { mutableStateOf<CalendarDay?>(null) }
    var multiDayPreselectFi by remember { mutableStateOf<String?>(null) }
    var multiDayTargetChildIds by remember { mutableStateOf<Set<String>?>(null) }
    var showMarkFreeSheet by remember { mutableStateOf(false) }
    val todayIso by produceState(initialValue = LocalDate.now().toString()) {
        while (true) {
            delay(60_000L)
            val current = LocalDate.now().toString()
            if (current != value) value = current
        }
    }
    var copyWeekTarget by remember { mutableStateOf<Pair<Int, String>?>(null) }
    var mealMenuDay by remember { mutableStateOf<Pair<CalendarDay, DayMealMenu>?>(null) }
    var editingTemplate by remember { mutableStateOf<Pair<Boolean, ShiftTemplate?>>(false to null) }
    val hasCalendarDays = state.days.isNotEmpty()
    val calendarInitialIndex = remember(state.selectedChildId, hasCalendarDays) {
        computeInitialCalendarListIndex(state, todayIso)
    }
    val calendarListState = rememberSaveable(state.selectedChildId, hasCalendarDays, saver = LazyListState.Saver) {
        LazyListState(firstVisibleItemIndex = calendarInitialIndex)
    }
    var calendarAutoScrolled by rememberSaveable(state.selectedChildId, hasCalendarDays) {
        mutableStateOf(hasCalendarDays)
    }

    LaunchedEffect(state.selectedChildId, state.activeTab) {
        bookingDay = null
        lockedAbsentDay = null
        multiDayPreselectFi = null
        multiDayTargetChildIds = null
        showMarkFreeSheet = false
        copyWeekTarget = null
        mealMenuDay = null
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            val kk = LocalKaunokkiColors.current
            val navColors = NavigationBarItemDefaults.colors(
                selectedIconColor = kk.accentTeal.content,
                selectedTextColor = kk.accentTeal.content,
                indicatorColor = kk.accentTeal.container,
                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Column {
                HorizontalDivider(thickness = 0.8.dp, color = kk.subtleBorder)
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 0.dp
                ) {
                    NavigationBarItem(
                        selected = state.activeTab == MainTab.CALENDAR,
                        onClick = { viewModel.selectTab(MainTab.CALENDAR) },
                        icon = {
                            BadgedBox(
                                badge = {
                                    if (state.missingCount > 0) {
                                        Badge { Text("${state.missingCount}") }
                                    }
                                }
                            ) {
                                Icon(KaunokkiIcons.CalendarMonth, contentDescription = "Kalenteri")
                            }
                        },
                        label = { Text("Kalenteri") },
                        colors = navColors
                    )
                    NavigationBarItem(
                        selected = state.activeTab == MainTab.BULLETINS,
                        onClick = { viewModel.selectTab(MainTab.BULLETINS) },
                        icon = {
                            BadgedBox(
                                badge = {
                                    if (state.unseenBulletinCount > 0) {
                                        Badge { Text("${state.unseenBulletinCount}") }
                                    }
                                }
                            ) {
                                Icon(KaunokkiIcons.Campaign, contentDescription = "Ilmoitukset")
                            }
                        },
                        label = { Text("Ilmoitukset") },
                        colors = navColors
                    )
                    NavigationBarItem(
                        selected = state.activeTab == MainTab.MESSAGES,
                        onClick = { viewModel.selectTab(MainTab.MESSAGES) },
                        icon = {
                            BadgedBox(
                                badge = {
                                    if (state.stats.unreadThreads > 0) {
                                        Badge { Text("${state.stats.unreadThreads}") }
                                    }
                                }
                            ) {
                                Icon(KaunokkiIcons.Forum, contentDescription = "Viestit")
                            }
                        },
                        label = { Text("Viestit") },
                        colors = navColors
                    )
                    NavigationBarItem(
                        selected = state.activeTab == MainTab.MORE,
                        onClick = { viewModel.selectTab(MainTab.MORE) },
                        icon = {
                            BadgedBox(
                                badge = {
                                    val moreAlerts = state.stats.unansweredPermissions + state.stats.availableDiscussionDates
                                    if (moreAlerts > 0) {
                                        Badge { Text("$moreAlerts") }
                                    }
                                }
                            ) {
                                Icon(KaunokkiIcons.MoreHoriz, contentDescription = "Lisää")
                            }
                        },
                        label = { Text("Lisää") },
                        colors = navColors
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Crossfade(
                targetState = state.activeTab,
                animationSpec = tween(durationMillis = 160),
                modifier = Modifier.fillMaxSize(),
                label = "main_tab_crossfade"
            ) { tab ->
                when (tab) {
                    MainTab.CALENDAR -> CalendarScreen(
                        state = state,
                        todayIso = todayIso,
                        onRefresh = {
                            viewModel.refreshCalendar()
                            viewModel.refreshMainStats()
                            if (state.mealMenuEnabled) viewModel.refreshMealMenu(force = true)
                        },
                        onSelectChild = { viewModel.selectChild(it) },
                        onCycleChild = { viewModel.cycleSelectedChild() },
                        onSelectSummaryMonth = { viewModel.selectSummaryMonth(it) },
                        onDayTap = { day ->
                            when {
                                day.canEdit -> bookingDay = day
                                day.dateIso >= todayIso && day.hasAnyCareTime -> lockedAbsentDay = day
                                else -> Unit
                            }
                        },
                        onDayLongPress = { day ->
                            if (day.canEdit) {
                                multiDayTargetChildIds = null
                                multiDayPreselectFi = day.dateFi
                            } else {
                                viewModel.showToast("${day.weekdayShort} ${day.dayMonthShort} on lukittu.")
                            }
                        },
                        onOpenMarkFree = { showMarkFreeSheet = true },
                        onOpenCopyWeek = { weekNumber, isoWeekKey ->
                            copyWeekTarget = weekNumber to isoWeekKey
                        },
                        onRetryPendingSave = { viewModel.retryPendingSave() },
                        onDismissPendingSave = { viewModel.dismissPendingSave() },
                        onOpenBrowserCalendar = { openInBrowser("/caretimecalendar") },
                        onToggleCalendarView = { viewModel.setCalendarGridView(!state.calendarGridView) },
                        onOpenMealMenu = { day, menu -> mealMenuDay = day to menu },
                        externalListState = calendarListState,
                        externalAutoScrolled = calendarAutoScrolled,
                        onMarkAutoScrolled = { calendarAutoScrolled = true }
                    )

                    MainTab.BULLETINS -> BulletinsScreen(
                        state = state,
                        onRefresh = { viewModel.refreshBulletins() },
                        onMarkAllSeen = { viewModel.markAllBulletinsSeen() },
                        onToggleAcknowledged = { viewModel.toggleBulletinAcknowledged(it) },
                        onAcknowledgeAll = { viewModel.acknowledgeAllBulletins() },
                        onToggleHideAcknowledged = { viewModel.setHideAcknowledgedBulletins(it) },
                        onOpenBrowserBulletins = { openInBrowser("/bulletinBoard") }
                    )

                    MainTab.MESSAGES -> MessagesScreen(
                        state = state,
                        onRefresh = { viewModel.refreshMessages(); viewModel.refreshMainStats() },
                        onMarkAllRead = { viewModel.markAllMessagesRead() },
                        onOpenThread = { viewModel.openMessageThread(it) },
                        onCloseThread = { viewModel.closeMessageThread() },
                        onOpenAttachment = { viewModel.openMessageAttachment(it) },
                        onLoadRecipients = { viewModel.refreshMessageRecipients() },
                        onSendNewMessage = { recs, title, body, onSent -> viewModel.sendNewMessage(recs, title, body, onSent) },
                        onReplyToThread = { body, onSent -> viewModel.replyToActiveThread(body, onSent) },
                        onDeleteThread = { viewModel.deleteActiveThread() },
                        onOpenBrowserMessages = { path -> openInBrowser(path) }
                    )

                    MainTab.MORE -> MoreHubScreen(
                        state = state,
                        onSelectSection = { viewModel.openMoreSection(it) },
                        onSelectChild = { viewModel.selectChild(it) },
                        onCycleChild = { viewModel.cycleSelectedChild() },
                        onRefreshContacts = { viewModel.refreshContacts(); viewModel.refreshChildProfileInfo() },
                        onSaveGuardian = { cid, g -> viewModel.saveGuardianInfo(cid, g) },
                        onSaveBackupPerson = { cid, existing, first, last, phone ->
                            viewModel.addOrUpdateBackupPerson(cid, existing, first, last, phone)
                        },
                        onDeleteBackupPerson = { cid, bpId -> viewModel.deleteBackupPerson(cid, bpId) },
                        onRefreshDiscussions = { viewModel.refreshDiscussions() },
                        onRefreshGrowth = { viewModel.refreshGrowthFolders(it) },
                        onOpenFolder = { viewModel.openGrowthFolder(it) },
                        onCloseFolder = { viewModel.closeGrowthFolder() },
                        onRefreshPlan = { viewModel.refreshCombinedPlan() },
                        onRefreshPermissions = { viewModel.refreshPermissions() },
                        onThemeModeChange = { viewModel.setThemeMode(it) },
                        onWeekendsOverrideChange = { viewModel.setIncludeWeekendsOverride(it) },
                        onReminderHoursChange = { viewModel.setReminderHours(it) },
                        onMonthlyHourLimitChange = { viewModel.setMonthlyHourLimit(it) },
                        onNotificationsEnabledChange = { viewModel.setNotificationsEnabled(it) },
                        onNotifyMissingShiftsChange = { viewModel.setNotifyMissingShifts(it) },
                        onNotifyMessagesChange = { viewModel.setNotifyMessages(it) },
                        onNotifyBulletinsChange = { viewModel.setNotifyBulletins(it) },
                        onNotifyPermissionsChange = { viewModel.setNotifyPermissions(it) },
                        onNotifyDiscussionsChange = { viewModel.setNotifyDiscussions(it) },
                        onNotifWindowChange = { s, e -> viewModel.setNotifWindow(s, e) },
                        onMissingReminderDaysChange = { viewModel.setMissingReminderDays(it) },
                        onLockCutoffHourChange = { viewModel.setLockCutoffHour(it) },
                        onEditTemplate = { tpl -> editingTemplate = true to tpl },
                        onTestNotification = { viewModel.sendTestNotification() },
                        onOpenBrowserPath = { path -> openInBrowser(path) },
                        onMealMenuEnabledChange = { viewModel.setMealMenuEnabled(it) },
                        onMealMenuCustomUrlChange = { viewModel.setMealMenuCustomUrl(it) },
                        onMealMenuOptionChange = { viewModel.setMealMenuOption(it) },
                        onMealMenuShowOnFreeDaysChange = { viewModel.setMealMenuShowOnFreeDays(it) },
                        onRefreshMealMenu = { viewModel.refreshMealMenu(force = true) },
                        onMealMenuPresetsJsonUrlChange = { viewModel.setMealMenuPresetsJsonUrl(it) },
                        onRefreshMealMenuPresets = { viewModel.refreshMealMenuPresetsIfNeeded(force = true) },
                        onLogout = { viewModel.logout() },
                        onClearAllAppData = { viewModel.clearAllAppData() }
                    )
                }
            }
        }
    }

    val isAllChildrenMode = state.selectedChildId.isBlank() && state.children.size > 1
    bookingDay?.let { day ->
        SingleDayBookingSheet(
            day = day,
            templates = state.templates,
            activeChildLabel = state.activeChildLabel,
            children = state.children,
            isAllChildrenMode = isAllChildrenMode,
            allDays = state.days,
            selectedChildId = state.selectedChildId,
            includeWeekendsOverride = state.includeWeekendsOverride,
            allowOvernight = state.isRoundTheClock,
            onOpenMultiDay = { selectedIds ->
                bookingDay = null
                multiDayTargetChildIds = selectedIds
                multiDayPreselectFi = day.dateFi
            },
            onDismiss = { bookingDay = null },
            onSaveCareTime = { s, e, targetIds -> viewModel.saveCareTimes(listOf(day.dateFi), s, e, targetIds) },
            onMarkFree = { targetIds -> viewModel.markDaysFree(listOf(day.dateFi), targetChildIdsOverride = targetIds) },
            onMarkSick = { targetIds -> viewModel.markDaysSick(listOf(day.dateFi), targetIds) },
            onDeleteDay = { targetIds -> viewModel.deleteDayReservation(day, targetIds) }
        )
    }

    lockedAbsentDay?.let { day ->
        LockedDayAbsentSheet(
            day = day,
            activeChildLabel = state.activeChildLabel,
            children = state.children,
            isAllChildrenMode = isAllChildrenMode,
            onDismiss = { lockedAbsentDay = null },
            onMarkSick = { targetIds -> viewModel.markLockedDayStatus(day, "S", targetIds) },
            onMarkAbsent = { targetIds -> viewModel.markLockedDayStatus(day, "A", targetIds) },
            onOpenBrowser = { openInBrowser("/caretimecalendar") }
        )
    }

    multiDayPreselectFi?.let { preFi ->
        val editableDays = remember(state.days, todayIso) {
            state.days.filter { it.dateIso >= todayIso && it.canEdit }
        }
        MultiDayShiftSheet(
            editableDays = editableDays,
            preselectDateFi = preFi,
            templates = state.templates,
            activeChildLabel = state.activeChildLabel,
            allowOvernight = state.isRoundTheClock,
            onDismiss = {
                multiDayPreselectFi = null
                multiDayTargetChildIds = null
            },
            onConfirmSave = { dates, s, e, targetIds -> viewModel.saveCareTimes(dates, s, e, targetIds) },
            isAllChildrenMode = isAllChildrenMode,
            children = state.children,
            initialSelectedChildIds = multiDayTargetChildIds,
            selectedChildId = state.selectedChildId,
            includeWeekendsOverride = state.includeWeekendsOverride
        )
    }

    if (showMarkFreeSheet) {
        val emptyDays = remember(state.days, todayIso) {
            state.days.filter { it.dateIso >= todayIso && it.canEdit && it.isEmpty }
        }
        MarkFreeBatchSheet(
            emptyDays = emptyDays,
            isRoundTheClock = state.includeWeekendsEffective,
            activeChildLabel = state.activeChildLabel,
            isAllChildrenMode = state.selectedChildId.isBlank() && state.children.size > 1,
            onDismiss = { showMarkFreeSheet = false },
            onConfirmMarkFree = { dates -> viewModel.markDaysFree(dates, onlyEmptyChildren = true) }
        )
    }

    copyWeekTarget?.let { (targetWeek, targetWeekKey) ->
        CopyPreviousWeekSheet(
            targetWeek = targetWeek,
            targetWeekKey = targetWeekKey,
            activeChildLabel = state.activeChildLabel,
            isAllChildrenMode = state.selectedChildId.isBlank() && state.children.size > 1,
            buildPreview = { wkKey, weeksBack, repeatWks -> viewModel.buildCopyPreviousWeekPreview(wkKey, weeksBack, repeatWks) },
            onDismiss = { copyWeekTarget = null },
            onConfirmCopy = { items -> viewModel.executeCopyPreviousWeek(items) },
            refreshKey = state.days
        )
    }

    if (editingTemplate.first) {
        TemplateEditorSheet(
            existing = editingTemplate.second,
            allowOvernight = state.isRoundTheClock,
            onDismiss = { editingTemplate = false to null },
            onSave = { id, lbl, s, e -> viewModel.addOrUpdateTemplate(id, lbl, s, e) },
            onDelete = { id -> viewModel.deleteTemplate(id) }
        )
    }

    mealMenuDay?.let { (day, initialMenu) ->
        val liveMenu = state.mealMenuDays[day.dateIso] ?: initialMenu
        val bundle = state.mealMenuBundle
        MealMenuDaySheet(
            day = day,
            mealMenu = liveMenu,
            kitchenName = bundle?.kitchenName.orEmpty(),
            optionLabel = bundle?.selectedOptionLabel.orEmpty(),
            sourceUrl = bundle?.sourceUrl.orEmpty(),
            isLoading = state.mealMenuLoading,
            onRefresh = { viewModel.refreshMealMenu(force = true) },
            onOpenSource = { url -> openInBrowser(url) },
            onDismiss = { mealMenuDay = null }
        )
    }
}

@Composable
private fun BootSplashScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .kaunokkiScreenBackdrop(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_kaunokki_mark),
            contentDescription = "Kaunokki",
            modifier = Modifier.size(72.dp)
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = "Kaunokki",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(16.dp))
        CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
    }
}
