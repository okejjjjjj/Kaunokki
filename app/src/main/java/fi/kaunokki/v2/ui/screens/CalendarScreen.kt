package fi.kaunokki.v2.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import fi.kaunokki.v2.R
import fi.kaunokki.v2.data.CalendarDay
import fi.kaunokki.v2.data.DayMealMenu
import fi.kaunokki.v2.data.TimeFormatHelper
import fi.kaunokki.v2.ui.state.KaunokkiUiState
import fi.kaunokki.v2.ui.theme.EmptyStateBox
import fi.kaunokki.v2.ui.theme.KaunokkiBanner
import fi.kaunokki.v2.ui.theme.KaunokkiDimens
import fi.kaunokki.v2.ui.theme.MainScreenTopBar
import fi.kaunokki.v2.ui.theme.ChildAvatarSwitcherButton
import fi.kaunokki.v2.ui.theme.TopBarCircleButton
import fi.kaunokki.v2.ui.theme.kaunokkiScreenBackdrop
import fi.kaunokki.v2.ui.theme.KaunokkiIcons
import fi.kaunokki.v2.ui.theme.LocalKaunokkiColors
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

private sealed class CalendarRowItem {
    data class WeekHeader(
        val weekNumber: Int,
        val isoWeekKey: String,
        val firstDateIso: String,
        val hasEditableDays: Boolean,
        val allLocked: Boolean,
        val hasLockWindowOpenDays: Boolean
    ) : CalendarRowItem()
    data class LockBoundaryDivider(val isPrimaryLockEdge: Boolean) : CalendarRowItem()
    data class DayCard(val day: CalendarDay) : CalendarRowItem()
}

private fun buildCalendarRowItems(days: List<CalendarDay>): List<CalendarRowItem> {
    val out = mutableListOf<CalendarRowItem>()
    var seenLocked = false
    var insertedPrimaryLockEdge = false
    var seenOpenInLockWindow = false
    var insertedWindowEdge = false

    days.groupBy { TimeFormatHelper.isoWeekKey(it.dateIso, it.weekNumber) }.forEach { (weekKey, wDays) ->
        val firstDay = wDays.firstOrNull()
        val weekNum = firstDay?.weekNumber ?: 0
        val hasEditable = wDays.any { it.canEdit }
        val allLocked = wDays.isNotEmpty() && !hasEditable
        val hasLockWindowOpen = wDays.any { it.canEdit && it.inLockWindow }

        if (firstDay != null && seenLocked && !insertedPrimaryLockEdge && firstDay.canEdit) {
            out.add(CalendarRowItem.LockBoundaryDivider(isPrimaryLockEdge = true))
            insertedPrimaryLockEdge = true
        } else if (firstDay != null && seenOpenInLockWindow && !insertedWindowEdge && firstDay.canEdit && !firstDay.inLockWindow) {
            out.add(CalendarRowItem.LockBoundaryDivider(isPrimaryLockEdge = false))
            insertedWindowEdge = true
        }

        out.add(
            CalendarRowItem.WeekHeader(
                weekNumber = weekNum,
                isoWeekKey = weekKey,
                firstDateIso = firstDay?.dateIso ?: "",
                hasEditableDays = hasEditable,
                allLocked = allLocked,
                hasLockWindowOpenDays = hasLockWindowOpen
            )
        )
        wDays.forEach { d ->
            if (!d.canEdit) {
                seenLocked = true
            } else {
                if (seenLocked && !insertedPrimaryLockEdge) {
                    out.add(CalendarRowItem.LockBoundaryDivider(isPrimaryLockEdge = true))
                    insertedPrimaryLockEdge = true
                }
                if (d.inLockWindow) {
                    seenOpenInLockWindow = true
                } else if (seenOpenInLockWindow && !insertedWindowEdge) {
                    out.add(CalendarRowItem.LockBoundaryDivider(isPrimaryLockEdge = false))
                    insertedWindowEdge = true
                }
            }
            out.add(CalendarRowItem.DayCard(d))
        }
    }
    return out
}

private fun findCalendarLazyIndex(
    rowItems: List<CalendarRowItem>,
    headerOffset: Int,
    predicate: (CalendarDay) -> Boolean
): Int {
    val idx = rowItems.indexOfFirst { it is CalendarRowItem.DayCard && predicate(it.day) }
    if (idx < 0) return -1
    var target = idx
    if (target > 0 && rowItems[target - 1] is CalendarRowItem.WeekHeader) target--
    if (target > 0 && rowItems[target - 1] is CalendarRowItem.LockBoundaryDivider) target--
    return headerOffset + target
}

private fun computeCalendarTargetIndex(
    state: KaunokkiUiState,
    rowItems: List<CalendarRowItem>,
    headerOffset: Int,
    todayIso: String
): Int {
    if (rowItems.isEmpty()) return 0
    val includeWk = state.includeWeekendsEffective
    val lockWithinFiveDays = TimeFormatHelper.isWithinLockReminderWindow(
        shortestLock = state.shortestLockTime,
        cutoffHour = state.lockCutoffHour,
        daysBeforeLock = 5L,
        nowInstant = Instant.now()
    )
    val firstMissingInLock = if (lockWithinFiveDays) {
        state.days.firstOrNull { d ->
            d.dateIso >= todayIso && d.inLockWindow && d.canEdit && d.isEmpty && (!d.isWeekend || includeWk)
        }
    } else {
        null
    }
    val todayIdx = findCalendarLazyIndex(rowItems, headerOffset) { it.dateIso >= todayIso }
    val target = if (firstMissingInLock != null) {
        val lockMissingIdx = findCalendarLazyIndex(rowItems, headerOffset) { it.dateIso == firstMissingInLock.dateIso }
        if (lockMissingIdx >= 0) lockMissingIdx else todayIdx
    } else {
        todayIdx
    }
    return target.coerceAtLeast(0)
}

internal fun computeInitialCalendarListIndex(
    state: KaunokkiUiState,
    todayIso: String = LocalDate.now().toString()
): Int {
    if (state.days.isEmpty()) return 0
    val rowItems = buildCalendarRowItems(state.days)
    val headerOffset = if (state.missingCount > 0) 1 else 0
    return computeCalendarTargetIndex(state, rowItems, headerOffset, todayIso)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
    state: KaunokkiUiState,
    todayIso: String = LocalDate.now().toString(),
    onRefresh: () -> Unit,
    onSelectChild: (String) -> Unit,
    onCycleChild: () -> Unit,
    onSelectSummaryMonth: (String) -> Unit,
    onDayTap: (CalendarDay) -> Unit,
    onDayLongPress: (CalendarDay) -> Unit,
    onOpenMarkFree: () -> Unit,
    onOpenCopyWeek: (weekNumber: Int, isoWeekKey: String) -> Unit,
    onRetryPendingSave: () -> Unit,
    onDismissPendingSave: () -> Unit,
    onOpenBrowserCalendar: () -> Unit,
    onToggleCalendarView: () -> Unit = {},
    onOpenMealMenu: (CalendarDay, DayMealMenu) -> Unit = { _, _ -> },
    externalListState: LazyListState? = null,
    externalAutoScrolled: Boolean? = null,
    onMarkAutoScrolled: (() -> Unit)? = null
) {
    val scope = rememberCoroutineScope()
    val gridAvailableMonths = remember(state.days, todayIso) {
        val fromDays = state.days.mapNotNull { d ->
            runCatching { YearMonth.parse(d.dateIso.take(7)) }.getOrNull()
        }
        val currentYm = runCatching { YearMonth.parse(todayIso.take(7)) }.getOrElse { YearMonth.now() }
        (fromDays + currentYm).distinct().sorted()
    }
    var prevTodayIso by rememberSaveable { mutableStateOf(todayIso) }
    var selectedDateIso by rememberSaveable { mutableStateOf(todayIso) }
    var displayedGridMonthKey by rememberSaveable {
        mutableStateOf(
            runCatching { YearMonth.parse(state.selectedSummaryMonth).toString() }
                .getOrElse { todayIso.take(7) }
        )
    }
    val displayedGridMonth = remember(displayedGridMonthKey, todayIso) {
        runCatching { YearMonth.parse(displayedGridMonthKey) }
            .getOrElse { runCatching { YearMonth.parse(todayIso.take(7)) }.getOrElse { YearMonth.now() } }
    }
    LaunchedEffect(todayIso) {
        if (todayIso != prevTodayIso) {
            if (selectedDateIso == prevTodayIso) {
                selectedDateIso = todayIso
                displayedGridMonthKey = todayIso.take(7)
            }
            prevTodayIso = todayIso
        }
    }
    LaunchedEffect(state.selectedSummaryMonth, gridAvailableMonths, state.days) {
        val sumYm = runCatching { YearMonth.parse(state.selectedSummaryMonth) }.getOrNull()
        val targetYm = when {
            sumYm != null && sumYm in gridAvailableMonths && sumYm != displayedGridMonth -> sumYm
            displayedGridMonth !in gridAvailableMonths && gridAvailableMonths.isNotEmpty() -> gridAvailableMonths.first()
            else -> null
        }
        if (targetYm != null) {
            val targetKey = targetYm.toString()
            displayedGridMonthKey = targetKey
            if (!selectedDateIso.startsWith(targetKey)) {
                selectedDateIso = if (todayIso.startsWith(targetKey)) {
                    todayIso
                } else {
                    state.days.firstOrNull { it.dateIso.startsWith(targetKey) }?.dateIso
                        ?: targetYm.atDay(1).toString()
                }
            }
        }
    }

    val hasHeroCard = state.missingCount > 0
    val headerOffset = if (hasHeroCard) 1 else 0

    val rowItems = remember(state.days) {
        buildCalendarRowItems(state.days)
    }

    val initialTargetIndex = remember(state.selectedChildId, rowItems.isNotEmpty()) {
        computeCalendarTargetIndex(state, rowItems, headerOffset, todayIso)
    }
    val fallbackListState = rememberLazyListState(initialFirstVisibleItemIndex = initialTargetIndex)
    val listState = externalListState ?: fallbackListState
    var localAutoScrolledOnce by remember(state.selectedChildId, rowItems.isNotEmpty()) {
        mutableStateOf(rowItems.isNotEmpty())
    }
    val autoScrolledOnce = externalAutoScrolled ?: localAutoScrolledOnce
    val markAutoScrolled: () -> Unit = onMarkAutoScrolled ?: { localAutoScrolledOnce = true }

    fun lazyIndexOfDate(predicate: (CalendarDay) -> Boolean): Int =
        findCalendarLazyIndex(rowItems, headerOffset, predicate)

    LaunchedEffect(rowItems.size, headerOffset, todayIso, state.shortestLockTime, state.lockCutoffHour, autoScrolledOnce) {
        if (!autoScrolledOnce && rowItems.isNotEmpty()) {
            markAutoScrolled()
            val target = computeCalendarTargetIndex(state, rowItems, headerOffset, todayIso)
            if (target > 0) {
                listState.scrollToItem(target)
            }
        }
    }

    val kk = LocalKaunokkiColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .kaunokkiScreenBackdrop()
    ) {
        val isAllKids = state.children.size > 1 && state.selectedChildId.isBlank()
        val childHeaderTag = if (state.showChildSwitcher) {
            state.activeChildLabel.takeIf { it.isNotBlank() }
        } else null
        val placeTag = if (isAllKids) {
            state.siteName.takeIf { it.isNotBlank() }
        } else {
            state.activeChild?.detailLine?.takeIf { it.isNotBlank() }
                ?: state.siteName.takeIf { it.isNotBlank() }
        }
        val calSubtitle = listOfNotNull(
            if (state.isDemoMode) "Demotila" else null,
            childHeaderTag,
            placeTag
        ).joinToString(" · ")

        MainScreenTopBar(
            title = "Hoitoajat",
            subtitle = calSubtitle,
            titleLeadingIcon = {
                Image(
                    painter = painterResource(id = R.drawable.ic_kaunokki_mark),
                    contentDescription = null,
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                )
            },
            navigationIcon = if (state.showChildSwitcher) {
                {
                    Box(modifier = Modifier.padding(start = 12.dp, end = 4.dp)) {
                        ChildAvatarSwitcherButton(
                            children = state.children,
                            selectedChildId = state.selectedChildId,
                            onCycleChild = onCycleChild,
                            onSelectChild = onSelectChild,
                            showLabel = false
                        )
                    }
                }
            } else null,
            actions = {
                TopBarCircleButton(
                    icon = KaunokkiIcons.Refresh,
                    contentDescription = "Päivitä",
                    onClick = onRefresh
                )
                TopBarCircleButton(
                    icon = KaunokkiIcons.OpenInBrowser,
                    contentDescription = "Avaa verkkosivut selaimessa",
                    onClick = onOpenBrowserCalendar
                )
            }
        )

        if (state.isBusy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        if (state.isOfflineCacheShown && !state.isBusy) {
            val stamp = TimeFormatHelper.formatEpochShortFi(state.lastSyncEpochMs)
            KaunokkiBanner(
                text = if (stamp.isNotBlank()) "Offline-välimuisti · päivitetty $stamp" else "Näytetään tallennettu välimuisti",
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                icon = KaunokkiIcons.CloudOff,
                iconSize = 16.dp,
                textStyle = MaterialTheme.typography.labelSmall,
                verticalPadding = 7.dp,
                actionLabel = "Päivitä",
                onAction = onRefresh,
                modifier = Modifier.padding(horizontal = KaunokkiDimens.ScreenHorizontalPadding, vertical = 4.dp)
            )
        }

        state.pendingRetrySave?.let { pending ->
            PendingSaveRetryCard(
                batch = pending,
                isBusy = state.isBusy,
                onRetry = onRetryPendingSave,
                onDismiss = onDismissPendingSave
            )
        }

        val errMsg = state.lastError
        if (!errMsg.isNullOrBlank() && state.pendingRetrySave == null) {
            KaunokkiBanner(
                text = TimeFormatHelper.formatGuidedErrorMessage(errMsg),
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                cornerRadius = KaunokkiDimens.CardRadiusCompact,
                icon = KaunokkiIcons.Warning,
                horizontalPadding = 14.dp,
                verticalPadding = 10.dp,
                actionLabel = "Selain",
                onAction = onOpenBrowserCalendar,
                modifier = Modifier.padding(horizontal = KaunokkiDimens.ScreenHorizontalPadding, vertical = 6.dp)
            )
        }

        val hasUnmarkedInLockWindow = remember(state.days, todayIso, state.includeWeekendsEffective) {
            val includeWk = state.includeWeekendsEffective
            state.days.any { d ->
                d.dateIso >= todayIso && d.inLockWindow && d.canEdit && d.isEmpty && (!d.isWeekend || includeWk)
            }
        }
        val subtleMarkFree = !hasUnmarkedInLockWindow && state.missingCount == 0

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = KaunokkiDimens.ScreenHorizontalPadding, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CalendarQuickActionPill(
                icon = KaunokkiIcons.BeachAccess,
                label = "Merkitse vapaat",
                accent = kk.accentTeal,
                subtle = subtleMarkFree,
                onClick = onOpenMarkFree,
                modifier = Modifier.weight(1f)
            )
            CalendarQuickActionPill(
                icon = KaunokkiIcons.Today,
                label = "Tänään",
                accent = kk.accentCoral,
                onClick = {
                    if (state.calendarGridView) {
                        val todayYm = runCatching { YearMonth.parse(todayIso.take(7)) }.getOrElse { YearMonth.now() }
                        displayedGridMonthKey = todayYm.toString()
                        selectedDateIso = todayIso
                        val key = todayYm.toString()
                        if (key in state.availableSummaryMonths && key != state.selectedSummaryMonth) {
                            onSelectSummaryMonth(key)
                        }
                    } else {
                        val idx = lazyIndexOfDate { it.dateIso >= todayIso }
                        if (idx >= 0) scope.launch { listState.animateScrollToItem(idx) }
                    }
                },
                modifier = Modifier.weight(1f)
            )
            CalendarQuickActionPill(
                icon = KaunokkiIcons.LockOpen,
                label = "Lukittuva jakso",
                accent = kk.accentAmber,
                onClick = {
                    if (state.calendarGridView) {
                        val target = state.days.firstOrNull { it.dateIso >= todayIso && it.canEdit }
                        if (target != null) {
                            val ym = runCatching { YearMonth.parse(target.dateIso.take(7)) }.getOrNull()
                            if (ym != null) {
                                val key = ym.toString()
                                displayedGridMonthKey = key
                                if (key in state.availableSummaryMonths && key != state.selectedSummaryMonth) {
                                    onSelectSummaryMonth(key)
                                }
                            }
                            selectedDateIso = target.dateIso
                        }
                    } else {
                        val idx = lazyIndexOfDate { it.dateIso >= todayIso && it.canEdit }
                        if (idx >= 0) scope.launch { listState.animateScrollToItem(idx) }
                    }
                },
                modifier = Modifier.weight(1f)
            )
            CalendarQuickActionPill(
                icon = if (state.calendarGridView) KaunokkiIcons.ViewList else KaunokkiIcons.CalendarGrid,
                label = if (state.calendarGridView) "Lista" else "Ruudukko",
                accent = kk.accentIndigo,
                onClick = onToggleCalendarView,
                modifier = Modifier.weight(1f)
            )
        }

        state.monthlySummary?.let { summary ->
            val childMonthSummaries = state.serverMonthSummariesByMonth[summary.yearMonthKey].orEmpty()
            val summaryChildName = if (isAllKids && summary.isOfficialSummary) {
                val srvChildId = state.serverMonthSummaries[summary.yearMonthKey]?.childId
                state.children.firstOrNull { it.id == srvChildId }?.displayName
                    ?: state.children.firstOrNull()?.displayName
            } else null
            PinnedMonthlyHoursBar(
                summary = summary,
                availableMonths = state.availableSummaryMonths,
                onSelectMonth = onSelectSummaryMonth,
                modifier = Modifier.padding(horizontal = KaunokkiDimens.ScreenHorizontalPadding, vertical = 4.dp),
                summaryChildName = summaryChildName,
                children = state.children,
                childPalettes = kk.childPalettes,
                childMonthSummaries = childMonthSummaries,
                isAllChildrenMode = isAllKids,
                onSelectChild = onSelectChild
            )
        }

        PullToRefreshBox(
            isRefreshing = state.isBusy,
            onRefresh = onRefresh,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (rowItems.isEmpty() && !state.isBusy) {
                EmptyStateBox(
                    title = "Kalenteria ei voitu ladata",
                    message = state.lastError?.let {
                        TimeFormatHelper.formatGuidedErrorMessage(it)
                    } ?: "Vedä alas päivittääksesi tai tarkista tilanne verkkosivuilta selaimessa.",
                    actionLabel = "Yritä uudelleen",
                    onAction = onRefresh,
                    secondaryActionLabel = "Avaa selaimessa",
                    onSecondaryAction = onOpenBrowserCalendar
                )
            } else {
                Crossfade(
                    targetState = state.calendarGridView,
                    animationSpec = tween(durationMillis = 160),
                    label = "calendar_view_crossfade"
                ) { isGrid ->
                    if (isGrid) {
                        MonthCalendarGridSection(
                            state = state,
                            displayedMonth = displayedGridMonth,
                            availableMonths = gridAvailableMonths,
                            selectedDateIso = selectedDateIso,
                            todayIso = todayIso,
                            onChangeMonth = { ym ->
                                val key = ym.toString()
                                displayedGridMonthKey = key
                                if (key in state.availableSummaryMonths && key != state.selectedSummaryMonth) {
                                    onSelectSummaryMonth(key)
                                }
                            },
                            onSelectDate = { dateIso -> selectedDateIso = dateIso },
                            onDayTap = onDayTap,
                            onDayLongPress = onDayLongPress,
                            onOpenMarkFree = onOpenMarkFree,
                            onOpenMealMenu = onOpenMealMenu
                        )
                    } else {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(start = KaunokkiDimens.ScreenHorizontalPadding, end = KaunokkiDimens.ScreenHorizontalPadding, top = 4.dp, bottom = KaunokkiDimens.ListBottomPadding),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            if (hasHeroCard) {
                                item(key = "hero_card") {
                                    CalendarHeroCard(
                                        state = state,
                                        onMarkFreeClick = onOpenMarkFree
                                    )
                                }
                            }

                            items(
                                items = rowItems,
                                key = { item ->
                                    when (item) {
                                        is CalendarRowItem.WeekHeader -> "w_${item.weekNumber}_${item.firstDateIso}"
                                        is CalendarRowItem.LockBoundaryDivider -> if (item.isPrimaryLockEdge) "lock_edge_primary" else "lock_edge_window"
                                        is CalendarRowItem.DayCard -> "day_${item.day.dateIso}"
                                    }
                                },
                                contentType = { item ->
                                    when (item) {
                                        is CalendarRowItem.WeekHeader -> "week_header"
                                        is CalendarRowItem.LockBoundaryDivider -> "lock_divider"
                                        is CalendarRowItem.DayCard -> "day_card"
                                    }
                                }
                            ) { item ->
                                when (item) {
                                    is CalendarRowItem.LockBoundaryDivider -> {
                                        LockBoundaryDividerRow(
                                            isPrimaryLockEdge = item.isPrimaryLockEdge,
                                            shortestLockTime = state.shortestLockTime,
                                            lockCutoffHour = state.lockCutoffHour
                                        )
                                    }
                                    is CalendarRowItem.WeekHeader -> {
                                        CalendarWeekHeaderRow(
                                            weekNumber = item.weekNumber,
                                            hasEditableDays = item.hasEditableDays,
                                            allLocked = item.allLocked,
                                            hasLockWindowOpenDays = item.hasLockWindowOpenDays,
                                            onCopyWeek = { onOpenCopyWeek(item.weekNumber, item.isoWeekKey) }
                                        )
                                    }
                                    is CalendarRowItem.DayCard -> {
                                        val showAllChildren = state.children.size > 1 && state.selectedChildId.isBlank()
                                        val dayChildName = if (showAllChildren) {
                                            state.children.firstOrNull { it.id == item.day.primaryChildId }?.displayName
                                                ?: state.activeChild?.displayName
                                        } else null
                                        val showMealForDay = state.mealMenuEnabled &&
                                            (state.mealMenuShowOnFreeDays || (item.day.hasAnyCareTime && !item.day.isSick && !item.day.isAbsent))
                                        val dayMeal = if (showMealForDay) state.mealMenuDays[item.day.dateIso] else null
                                        CalendarDayCard(
                                            day = item.day,
                                            todayIso = todayIso,
                                            isToday = item.day.dateIso == todayIso,
                                            isInteractive = item.day.isInteractiveOn(todayIso),
                                            childBadge = dayChildName,
                                            children = state.children,
                                            childPalettes = kk.childPalettes,
                                            showAllChildren = showAllChildren,
                                            onTap = { onDayTap(item.day) },
                                            onLongPress = { onDayLongPress(item.day) },
                                            dayMealMenu = dayMeal,
                                            onMealMenuClick = { menu -> onOpenMealMenu(item.day, menu) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
