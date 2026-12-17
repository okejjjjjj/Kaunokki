package fi.kaunokki.v2.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fi.kaunokki.v2.R
import fi.kaunokki.v2.data.CalendarDay
import fi.kaunokki.v2.data.ChildDayEntry
import fi.kaunokki.v2.data.ChildInfo
import fi.kaunokki.v2.data.MonthlyHoursSummary
import fi.kaunokki.v2.data.PendingReservationBatch
import fi.kaunokki.v2.data.TimeFormatHelper
import fi.kaunokki.v2.ui.state.KaunokkiUiState
import fi.kaunokki.v2.ui.theme.AccentPalette
import fi.kaunokki.v2.ui.theme.EmptyStateBox
import fi.kaunokki.v2.ui.theme.KaunokkiCard
import fi.kaunokki.v2.ui.theme.KaunokkiDimens
import fi.kaunokki.v2.ui.theme.ChildAvatarSwitcherButton
import fi.kaunokki.v2.ui.theme.TopBarCircleButton
import fi.kaunokki.v2.ui.theme.kaunokkiScreenBackdrop
import fi.kaunokki.v2.ui.theme.KaunokkiIcons
import fi.kaunokki.v2.ui.theme.LocalKaunokkiColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate

private sealed class CalendarRowItem {
    data class WeekHeader(
        val weekNumber: Int,
        val hasEditableDays: Boolean,
        val allLocked: Boolean,
        val hasLockWindowOpenDays: Boolean
    ) : CalendarRowItem()
    data class LockBoundaryDivider(val isPrimaryLockEdge: Boolean) : CalendarRowItem()
    data class DayCard(val day: CalendarDay) : CalendarRowItem()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
    state: KaunokkiUiState,
    onRefresh: () -> Unit,
    onSelectChild: (String) -> Unit,
    onCycleChild: () -> Unit,
    onSelectSummaryMonth: (String) -> Unit,
    onDayTap: (CalendarDay) -> Unit,
    onDayLongPress: (CalendarDay) -> Unit,
    onOpenMarkFree: () -> Unit,
    onOpenCopyWeek: (Int) -> Unit,
    onRetryPendingSave: () -> Unit,
    onDismissPendingSave: () -> Unit,
    onOpenBrowserCalendar: () -> Unit
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var autoScrolledOnce by remember(state.selectedChildId) { mutableStateOf(false) }

    // Päivämäärä päivittyy vain keskiyön yli (ei aiheuta minuutin välein koko kalenterin rekomponointia)
    val todayIso by produceState(initialValue = LocalDate.now().toString()) {
        while (true) {
            delay(60_000L)
            val current = LocalDate.now().toString()
            if (current != value) value = current
        }
    }

    val hasHeroCard = state.missingCount > 0
    val headerOffset = if (hasHeroCard) 1 else 0

    val rowItems = remember(state.days) {
        val out = mutableListOf<CalendarRowItem>()
        var seenLocked = false
        var insertedPrimaryLockEdge = false
        var seenOpenInLockWindow = false
        var insertedWindowEdge = false

        state.days.groupBy { it.weekNumber }.forEach { (weekNum, wDays) ->
            val firstDay = wDays.firstOrNull()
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
        out
    }

    fun lazyIndexOfDate(predicate: (CalendarDay) -> Boolean): Int {
        val idx = rowItems.indexOfFirst { it is CalendarRowItem.DayCard && predicate(it.day) }
        if (idx < 0) return -1
        var target = idx
        if (target > 0 && rowItems[target - 1] is CalendarRowItem.WeekHeader) target--
        if (target > 0 && rowItems[target - 1] is CalendarRowItem.LockBoundaryDivider) target--
        return headerOffset + target
    }

    LaunchedEffect(rowItems.size, headerOffset, todayIso, state.shortestLockTime, state.lockCutoffHour) {
        if (!autoScrolledOnce && rowItems.isNotEmpty()) {
            autoScrolledOnce = true
            val includeWk = state.isRoundTheClock || state.includeWeekendsOverride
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
            val todayIdx = lazyIndexOfDate { it.dateIso >= todayIso }
            val target = if (firstMissingInLock != null) {
                val lockMissingIdx = lazyIndexOfDate { it.dateIso == firstMissingInLock.dateIso }
                if (lockMissingIdx >= 0) lockMissingIdx else todayIdx
            } else {
                todayIdx
            }
            if (target > 0) {
                listState.scrollToItem(target)
            }
        }
    }

    val kk = LocalKaunokkiColors.current
    val childPalettes = remember(kk) {
        listOf(kk.accentTeal, kk.accentIndigo, kk.accentCoral, kk.accentViolet)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .kaunokkiScreenBackdrop()
    ) {
        TopAppBar(
            windowInsets = WindowInsets(0, 0, 0, 0),
            navigationIcon = {
                if (state.showChildSwitcher) {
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
            },
            title = {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_kaunokki_mark),
                            contentDescription = null,
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Hoitoajat",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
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
                    val subtitle = listOfNotNull(
                        if (state.isDemoMode) "Demotila" else null,
                        childHeaderTag,
                        placeTag
                    ).joinToString(" · ")
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            },
            actions = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(end = 12.dp)
                ) {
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
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent
            )
        )

        if (state.isBusy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        if (state.isOfflineCacheShown && !state.isBusy) {
            val stamp = TimeFormatHelper.formatEpochShortFi(state.lastSyncEpochMs)
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        KaunokkiIcons.CloudOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (stamp.isNotBlank()) "Offline-välimuisti · päivitetty $stamp" else "Näytetään tallennettu välimuisti",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onRefresh,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text("Päivitä", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                }
            }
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
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        KaunokkiIcons.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = if (errMsg.contains("verkkosivu", ignoreCase = true)) errMsg else "$errMsg Tarkista verkkosivuilta selaimessa.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onOpenBrowserCalendar) {
                        Text("Selain", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
            }
        }

        val hasUnmarkedInLockWindow = remember(state.days, todayIso, state.isRoundTheClock, state.includeWeekendsOverride) {
            val includeWk = state.isRoundTheClock || state.includeWeekendsOverride
            state.days.any { d ->
                d.dateIso >= todayIso && d.inLockWindow && d.canEdit && d.isEmpty && (!d.isWeekend || includeWk)
            }
        }
        val subtleMarkFree = !hasUnmarkedInLockWindow && state.missingCount == 0

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                    val idx = lazyIndexOfDate { it.dateIso >= todayIso }
                    if (idx >= 0) scope.launch { listState.animateScrollToItem(idx) }
                },
                modifier = Modifier.weight(1f)
            )
            CalendarQuickActionPill(
                icon = KaunokkiIcons.LockOpen,
                label = "Lukittuva jakso",
                accent = kk.accentAmber,
                onClick = {
                    val idx = lazyIndexOfDate { it.dateIso >= todayIso && it.canEdit }
                    if (idx >= 0) scope.launch { listState.animateScrollToItem(idx) }
                },
                modifier = Modifier.weight(1f)
            )
        }

        state.monthlySummary?.let { summary ->
            PinnedMonthlyHoursBar(
                summary = summary,
                availableMonths = state.availableSummaryMonths,
                onSelectMonth = onSelectSummaryMonth,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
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
                        if (it.contains("verkkosivu", ignoreCase = true)) it else "$it Tarkista tilanne verkkosivuilta selaimessa."
                    } ?: "Vedä alas päivittääksesi tai tarkista tilanne verkkosivuilta selaimessa.",
                    actionLabel = "Yritä uudelleen",
                    onAction = onRefresh,
                    secondaryActionLabel = "Avaa selaimessa",
                    onSecondaryAction = onOpenBrowserCalendar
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
                                is CalendarRowItem.WeekHeader -> "w_${item.weekNumber}"
                                is CalendarRowItem.LockBoundaryDivider -> if (item.isPrimaryLockEdge) "lock_edge_primary" else "lock_edge_window"
                                is CalendarRowItem.DayCard -> item.day.dateIso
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
                                    onCopyWeek = { onOpenCopyWeek(item.weekNumber) }
                                )
                            }
                            is CalendarRowItem.DayCard -> {
                                val showAllChildren = state.children.size > 1 && state.selectedChildId.isBlank()
                                val dayChildName = if (showAllChildren) {
                                    state.children.firstOrNull { it.id == item.day.primaryChildId }?.displayName
                                        ?: state.activeChild?.displayName
                                } else null
                                val hasAnyCare = item.day.hasCareTime || item.day.childEntries.any { it.hasCareTime }
                                CalendarDayCard(
                                    day = item.day,
                                    isToday = item.day.dateIso == todayIso,
                                    isInteractive = item.day.canEdit || (item.day.dateIso >= todayIso && hasAnyCare),
                                    childBadge = dayChildName,
                                    children = state.children,
                                    childPalettes = childPalettes,
                                    showAllChildren = showAllChildren,
                                    onTap = { onDayTap(item.day) },
                                    onLongPress = { onDayLongPress(item.day) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PendingSaveRetryCard(
    batch: PendingReservationBatch,
    isBusy: Boolean,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    KaunokkiIcons.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Tallennus odottaa yhteyttä",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${batch.label} · ${batch.errorMessage}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onRetry,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(if (isBusy) "Tallennetaan..." else "Yritä uudelleen", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Hylkää", color = MaterialTheme.colorScheme.onErrorContainer)
                }
            }
        }
    }
}

@Composable
private fun CalendarWeekHeaderRow(
    weekNumber: Int,
    hasEditableDays: Boolean,
    allLocked: Boolean,
    hasLockWindowOpenDays: Boolean,
    onCopyWeek: () -> Unit
) {
    val kk = LocalKaunokkiColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            color = if (allLocked) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(99.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (allLocked) {
                    Icon(
                        imageVector = KaunokkiIcons.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                }
                Text(
                    text = "Viikko $weekNumber",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (allLocked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        if (allLocked) {
            Surface(
                color = kk.lockedDayTint,
                shape = RoundedCornerShape(99.dp),
                border = BorderStroke(0.8.dp, kk.subtleBorder)
            ) {
                Text(
                    text = "Lukittu",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        } else if (hasLockWindowOpenDays) {
            Surface(
                color = kk.warnContainer,
                shape = RoundedCornerShape(99.dp),
                border = BorderStroke(0.8.dp, kk.warnBorder)
            ) {
                Text(
                    text = "Lukittuu pian",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = kk.warnOnContainer,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(Modifier.weight(1f))

        if (hasEditableDays) {
            TextButton(
                onClick = onCopyWeek,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Icon(
                    KaunokkiIcons.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text("Kopioi ed. vko", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun rememberLockCountdownPair(
    shortestLockTime: String,
    lockCutoffHour: Int
): Pair<String?, String?> {
    val pair by produceState(
        initialValue = TimeFormatHelper.formatLockCountdown(shortestLockTime, lockCutoffHour) to
            TimeFormatHelper.formatLockDeadline(shortestLockTime, lockCutoffHour),
        key1 = shortestLockTime,
        key2 = lockCutoffHour
    ) {
        while (true) {
            val now = Instant.now()
            value = TimeFormatHelper.formatLockCountdown(shortestLockTime, lockCutoffHour, now) to
                TimeFormatHelper.formatLockDeadline(shortestLockTime, lockCutoffHour, now)
            delay(60_000L)
        }
    }
    return pair
}

@Composable
private fun LockBoundaryDividerRow(
    isPrimaryLockEdge: Boolean,
    shortestLockTime: String,
    lockCutoffHour: Int
) {
    val kk = LocalKaunokkiColors.current
    val (countdownLabel, lockDeadlineLabel) = if (isPrimaryLockEdge) {
        rememberLockCountdownPair(shortestLockTime, lockCutoffHour)
    } else {
        null to null
    }

    if (isPrimaryLockEdge) {
        val subtitle = when {
            lockDeadlineLabel != null && countdownLabel != null ->
                "Seuraava lukitus $lockDeadlineLabel · ${countdownLabel.removePrefix("Lukittuu ")}"
            countdownLabel != null -> countdownLabel
            lockDeadlineLabel != null -> "Seuraava lukitus $lockDeadlineLabel"
            else -> "Tästä eteenpäin hoitoajat ja vapaat ovat muokattavissa"
        }
        Surface(
            color = kk.warnContainer,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.5.dp, kk.warnBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = kk.warnOnContainer.copy(alpha = 0.14f),
                    shape = CircleShape,
                    modifier = Modifier.size(30.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = KaunokkiIcons.LockClock,
                            contentDescription = null,
                            tint = kk.warnOnContainer,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Lukittu jakso päättyy · Avoimet päivät alkavat",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = kk.warnOnContainer
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = kk.warnOnContainer.copy(alpha = 0.9f)
                    )
                }
            }
        }
        return
    }

    val badgeBg = MaterialTheme.colorScheme.secondaryContainer
    val badgeFg = MaterialTheme.colorScheme.onSecondaryContainer
    val lineColor = kk.subtleBorder

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HorizontalDivider(modifier = Modifier.weight(0.18f), thickness = 1.5.dp, color = lineColor)
        Surface(
            color = badgeBg,
            shape = RoundedCornerShape(99.dp),
            border = BorderStroke(1.dp, lineColor),
            modifier = Modifier.padding(horizontal = 8.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = KaunokkiIcons.LockOpen,
                    contentDescription = null,
                    tint = badgeFg,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Lukittuva jakso päättyy · Myöhemmät avoimet viikot",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = badgeFg
                )
            }
        }
        HorizontalDivider(modifier = Modifier.weight(0.18f), thickness = 1.5.dp, color = lineColor)
    }
}

@Composable
private fun PinnedMonthlyHoursBar(
    summary: MonthlyHoursSummary,
    availableMonths: List<String>,
    onSelectMonth: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val kk = LocalKaunokkiColors.current
    var expanded by remember { mutableStateOf(false) }

    val currentIdx = availableMonths.indexOf(summary.yearMonthKey)
    val canPrev = currentIdx > 0
    val canNext = currentIdx >= 0 && currentIdx < availableMonths.lastIndex

    val hasLimit = summary.limitMinutes > 0
    val hasWarning = summary.isOverCustomLimit || summary.isServerOvertime
    val barColor = when {
        hasWarning -> MaterialTheme.colorScheme.error
        summary.isNearCustomLimit -> kk.warnOnContainer
        else -> MaterialTheme.colorScheme.primary
    }
    val borderColor = when {
        hasWarning -> MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
        summary.isNearCustomLimit -> kk.warnBorder
        else -> kk.subtleBorder
    }

    val usedLabel = if (summary.isOfficialSummary && !summary.serverSpentLabel.isNullOrBlank()) {
        summary.serverSpentLabel
    } else {
        TimeFormatHelper.formatHoursMinutes(summary.displayUsedMinutes)
    }

    KaunokkiCard(
        cornerRadius = 16.dp,
        borderColor = borderColor,
        borderWidth = 1.dp,
        onClick = { expanded = !expanded },
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = KaunokkiIcons.Timer,
                    contentDescription = null,
                    tint = barColor,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = summary.monthLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = if (hasLimit) "$usedLabel / ${summary.effectiveHourLimit} h" else usedLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = barColor
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = if (expanded) KaunokkiIcons.ExpandLess else KaunokkiIcons.ExpandMore,
                    contentDescription = if (expanded) "Pienennä" else "Laajenna",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }

            if (hasLimit) {
                Spacer(Modifier.height(7.dp))
                val fillFrac = summary.limitRatio.coerceIn(0.03f, 1f)
                val barGradient = when {
                    hasWarning -> listOf(kk.accentIndigo.content, kk.careBarFill, MaterialTheme.colorScheme.error)
                    summary.isNearCustomLimit -> listOf(kk.careBarFill, kk.accentAmber.content)
                    else -> listOf(kk.accentSky.content, kk.careBarFill, kk.careBarFillEnd)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(kk.careBarTrack)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fillFrac)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(99.dp))
                            .background(Brush.horizontalGradient(barGradient))
                    )
                }
            }

            if (expanded) {
                Spacer(Modifier.height(10.dp))

                if (availableMonths.size > 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = summary.serverPaymentCategory ?: "Kuukauden erittely",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { if (canPrev) onSelectMonth(availableMonths[currentIdx - 1]) },
                                enabled = canPrev,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(KaunokkiIcons.ChevronLeft, contentDescription = "Edellinen kuukausi")
                            }
                            IconButton(
                                onClick = { if (canNext) onSelectMonth(availableMonths[currentIdx + 1]) },
                                enabled = canNext,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(KaunokkiIcons.ChevronRight, contentDescription = "Seuraava kuukausi")
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                } else if (!summary.serverPaymentCategory.isNullOrBlank()) {
                    Text(
                        text = summary.serverPaymentCategory,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HoursStatPill(
                        label = "Varattu",
                        value = TimeFormatHelper.formatHoursDecimal(summary.reservedMinutes),
                        modifier = Modifier.weight(1f)
                    )
                    HoursStatPill(
                        label = "Toteutunut",
                        value = TimeFormatHelper.formatHoursDecimal(summary.actualMinutes),
                        modifier = Modifier.weight(1f)
                    )
                    HoursStatPill(
                        label = "Hoito / Vapaa",
                        value = "${summary.careDaysCount} / ${summary.freeDaysCount} pv",
                        modifier = Modifier.weight(1f)
                    )
                }

                if (hasLimit) {
                    Spacer(Modifier.height(8.dp))
                    val pct = (summary.limitRatio * 100f).toInt()
                    val remaining = summary.limitMinutes - summary.displayUsedMinutes
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (summary.isOfficialSummary) "DaisyFamilyn kertymä ($pct %)" else "Kertymä ($pct %)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (remaining >= 0) {
                                "Jäljellä ${TimeFormatHelper.formatHoursMinutes(remaining)}"
                            } else {
                                "Yli ${TimeFormatHelper.formatHoursMinutes(-remaining)}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = barColor
                        )
                    }
                }

                if (hasWarning) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                KaunokkiIcons.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (hasLimit) {
                                    "Kuukauden tuntiraja (${summary.effectiveHourLimit} h) ylittyy"
                                } else {
                                    "DaisyFamily ilmoittaa kuukauden hoitoaikojen ylityksestä"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HoursStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CalendarHeroCard(
    state: KaunokkiUiState,
    onMarkFreeClick: () -> Unit
) {
    val kk = LocalKaunokkiColors.current
    val (countdownLabel, lockDeadlineLabel) = rememberLockCountdownPair(state.shortestLockTime, state.lockCutoffHour)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (state.missingCount > 0) {
            val includeWk = state.isRoundTheClock || state.includeWeekendsOverride
            val dayWord = if (includeWk) "päivää" else "arkipäivää"
            Surface(
                onClick = onMarkFreeClick,
                color = kk.warnContainer,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, kk.warnBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        KaunokkiIcons.EventAvailable,
                        contentDescription = null,
                        tint = kk.warnOnContainer,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Puuttuu ${state.missingCount} $dayWord",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = kk.warnOnContainer
                        )
                        val detail = listOfNotNull(
                            countdownLabel ?: lockDeadlineLabel?.let { "Lukittuu $it" },
                            state.missingPeriodLabel.takeIf { it.isNotBlank() }
                        ).joinToString(" · ")
                        if (detail.isNotBlank()) {
                            Text(
                                text = detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = kk.warnOnContainer
                            )
                        }
                    }
                    Text(
                        text = "Merkitse →",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = kk.warnOnContainer
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun CalendarDayCard(
    day: CalendarDay,
    isToday: Boolean,
    isInteractive: Boolean,
    childBadge: String?,
    children: List<ChildInfo>,
    childPalettes: List<AccentPalette>,
    showAllChildren: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit
) {
    val kk = LocalKaunokkiColors.current

    val leftBg = when {
        !day.canEdit -> kk.lockedDayTint
        day.isWeekend -> kk.weekendDayTint
        else -> kk.openDayTint
    }

    val baseAccentStripe = when {
        day.isSick -> MaterialTheme.colorScheme.error
        day.isAbsent -> kk.warnOnContainer.copy(alpha = 0.75f)
        day.hasCareTime -> kk.careBarFill
        day.isCompDay -> kk.compDayOnContainer
        else -> Color.Transparent
    }
    val accentStripeColor = when {
        baseAccentStripe == Color.Transparent -> Color.Transparent
        !day.canEdit -> baseAccentStripe.copy(alpha = 0.45f)
        else -> baseAccentStripe
    }

    val weekdayColor = when {
        isToday -> MaterialTheme.colorScheme.primary
        !day.canEdit -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
        day.isWeekend -> kk.weekendAccentText
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val durationMinutes = if (day.reservedMinutes > 0) {
        day.reservedMinutes
    } else {
        TimeFormatHelper.computeIntervalMinutes(day.careStart, day.careEnd)
    }

    val cardContainerColor = when {
        day.onVacation -> kk.vacationCardBg
        !day.canEdit -> kk.lockedDayTint
        else -> MaterialTheme.colorScheme.surface
    }
    val cardGradient = if (isToday) listOf(kk.todayCardStart, kk.todayCardEnd) else null
    val cardBorderColor = when {
        isToday -> MaterialTheme.colorScheme.primary
        day.onVacation -> kk.vacationBorder
        !day.canEdit -> kk.subtleBorder.copy(alpha = 0.72f)
        day.inLockWindow -> kk.warnBorder.copy(alpha = 0.65f)
        else -> kk.subtleBorder
    }
    val cardBorderWidth = when {
        isToday -> 1.4.dp
        day.onVacation -> 1.1.dp
        day.canEdit && day.inLockWindow -> 1.dp
        else -> 0.9.dp
    }
    val hatchColor = kk.subtleBorder.copy(alpha = 0.4f)

    KaunokkiCard(
        containerColor = cardContainerColor,
        gradientColors = cardGradient,
        borderColor = cardBorderColor,
        borderWidth = cardBorderWidth,
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .combinedClickable(
                enabled = isInteractive,
                onClick = onTap,
                onLongClick = onLongPress
            )
    ) {
        // Single-pass drawBehind avoids double measurement inside LazyColumn
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val stripePx = 3.5.dp.toPx()
                    val dateColPx = 70.dp.toPx()
                    if (accentStripeColor != Color.Transparent) {
                        drawRect(
                            color = accentStripeColor,
                            topLeft = Offset.Zero,
                            size = Size(stripePx, size.height)
                        )
                    }
                    drawRect(
                        color = leftBg,
                        topLeft = Offset(stripePx, 0f),
                        size = Size(dateColPx, size.height)
                    )
                    if (!day.canEdit) {
                        val stepPx = 10.dp.toPx()
                        val strokePx = 1.dp.toPx()
                        var offset = -size.height
                        while (offset < dateColPx) {
                            val tStart = maxOf(0f, -offset)
                            val tEnd = minOf(size.height, dateColPx - offset)
                            if (tEnd > tStart) {
                                drawLine(
                                    color = hatchColor,
                                    start = Offset(stripePx + offset + tStart, tStart),
                                    end = Offset(stripePx + offset + tEnd, tEnd),
                                    strokeWidth = strokePx
                                )
                            }
                            offset += stepPx
                        }
                    }
                },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(Modifier.width(3.5.dp))

            Column(
                modifier = Modifier
                    .width(70.dp)
                    .padding(vertical = 12.dp, horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = day.dayMonthShort,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (day.canEdit) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (isToday) "${day.weekdayShort} · nyt" else day.weekdayShort,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isToday || day.isWeekend) FontWeight.Bold else FontWeight.Medium,
                    color = weekdayColor
                )
                if (!day.canEdit) {
                    Spacer(Modifier.height(4.dp))
                    Icon(
                        imageVector = KaunokkiIcons.Lock,
                        contentDescription = "Lukittu",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(13.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                val multiChildMode = showAllChildren && day.childEntries.size > 1
                val showChildBadge = !multiChildMode && !childBadge.isNullOrBlank() && (day.hasCareTime || day.isSick || day.isAbsent || day.isCompDay)
                if (isToday || day.holidayName != null || day.onVacation || showChildBadge) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isToday) {
                            Surface(
                                color = kk.accentTeal.container,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(0.8.dp, kk.accentTeal.border)
                            ) {
                                Text(
                                    text = "TÄNÄÄN",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = kk.accentTeal.content,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (day.holidayName != null) {
                            Surface(color = kk.holidayContainer, shape = RoundedCornerShape(8.dp)) {
                                Text(
                                    text = day.holidayName,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = kk.holidayOnContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (day.onVacation) {
                            Surface(color = kk.vacationContainer, shape = RoundedCornerShape(8.dp)) {
                                Text(
                                    text = "Loma-aika",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = kk.vacationOnContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        val badgeText = childBadge
                        if (showChildBadge && !badgeText.isNullOrBlank()) {
                            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(99.dp)) {
                                Text(
                                    text = badgeText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                if (multiChildMode) {
                    if (day.childEntries.size == 2) {
                        val entry0 = day.childEntries[0]
                        val entry1 = day.childEntries[1]
                        val idx0 = children.indexOfFirst { it.id == entry0.childId }.coerceAtLeast(0)
                        val idx1 = children.indexOfFirst { it.id == entry1.childId }.coerceAtLeast(1)
                        val name0 = children.firstOrNull { it.id == entry0.childId }?.displayName ?: "Lapsi 1"
                        val name1 = children.firstOrNull { it.id == entry1.childId }?.displayName ?: "Lapsi 2"
                        val pal0 = childPalettes[idx0 % childPalettes.size]
                        val pal1 = childPalettes[idx1 % childPalettes.size]

                        val s0 = entry0.careStart
                        val e0 = entry0.careEnd
                        val s1 = entry1.careStart
                        val e1 = entry1.careEnd
                        val showBar0 = !entry0.isSick && !entry0.isAbsent && !s0.isNullOrBlank() && !e0.isNullOrBlank()
                        val showBar1 = !entry1.isSick && !entry1.isAbsent && !s1.isNullOrBlank() && !e1.isNullOrBlank()

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            MultiChildDayEntryRow(
                                childName = name0,
                                palette = pal0,
                                entry = entry0,
                                canEdit = day.canEdit,
                                showTimelineBar = false
                            )
                            when {
                                showBar0 && showBar1 -> {
                                    PairedCareTimeTimelineBar(
                                        topStart = s0.orEmpty(),
                                        topEnd = e0.orEmpty(),
                                        topPalette = pal0,
                                        bottomStart = s1.orEmpty(),
                                        bottomEnd = e1.orEmpty(),
                                        bottomPalette = pal1,
                                        muted = !day.canEdit
                                    )
                                }
                                showBar0 -> {
                                    CareTimeTimelineBar(
                                        start = s0.orEmpty(),
                                        end = e0.orEmpty(),
                                        muted = !day.canEdit,
                                        palette = pal0
                                    )
                                }
                                showBar1 -> {
                                    CareTimeTimelineBar(
                                        start = s1.orEmpty(),
                                        end = e1.orEmpty(),
                                        muted = !day.canEdit,
                                        palette = pal1
                                    )
                                }
                                else -> {
                                    HorizontalDivider(color = kk.subtleBorder.copy(alpha = 0.6f))
                                }
                            }
                            MultiChildDayEntryRow(
                                childName = name1,
                                palette = pal1,
                                entry = entry1,
                                canEdit = day.canEdit,
                                showTimelineBar = false
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            day.childEntries.forEachIndexed { idx, entry ->
                                if (idx > 0) {
                                    HorizontalDivider(color = kk.subtleBorder.copy(alpha = 0.6f))
                                }
                                val childIdx = children.indexOfFirst { it.id == entry.childId }.coerceAtLeast(idx)
                                val childName = children.firstOrNull { it.id == entry.childId }?.displayName ?: "Lapsi ${idx + 1}"
                                val palette = childPalettes[childIdx % childPalettes.size]
                                MultiChildDayEntryRow(
                                    childName = childName,
                                    palette = palette,
                                    entry = entry,
                                    canEdit = day.canEdit,
                                    showTimelineBar = true
                                )
                            }
                        }
                    }
                } else when {
                    day.isSick -> {
                        Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(99.dp)) {
                            Text(
                                text = "Sairas",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                        if (day.hasCareTime) {
                            Text(
                                text = "Alkuperäinen varaus ${day.careStart} – ${day.careEnd}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    day.isAbsent -> {
                        Surface(
                            color = kk.warnContainer,
                            shape = RoundedCornerShape(99.dp),
                            border = BorderStroke(0.9.dp, kk.warnBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = KaunokkiIcons.BeachAccess,
                                    contentDescription = null,
                                    tint = kk.warnOnContainer,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "Poissa / Vapaa",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = kk.warnOnContainer
                                )
                            }
                        }
                        if (day.hasCareTime) {
                            Text(
                                text = "Alkuperäinen varaus ${day.careStart} – ${day.careEnd}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    day.hasCareTime -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = KaunokkiIcons.Clock,
                                    contentDescription = null,
                                    tint = if (day.canEdit) kk.accentTeal.content else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "${day.careStart} – ${day.careEnd}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (durationMinutes > 0) {
                                Surface(
                                    color = kk.accentTeal.container,
                                    shape = RoundedCornerShape(99.dp),
                                    border = BorderStroke(0.8.dp, kk.accentTeal.border)
                                ) {
                                    Text(
                                        text = TimeFormatHelper.formatHoursMinutes(durationMinutes),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = kk.accentTeal.content,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                        val cStart = day.careStart
                        val cEnd = day.careEnd
                        if (!cStart.isNullOrBlank() && !cEnd.isNullOrBlank()) {
                            CareTimeTimelineBar(start = cStart, end = cEnd, muted = !day.canEdit)
                        }
                        if (!day.actualIn.isNullOrBlank() || !day.actualOut.isNullOrBlank()) {
                            Text(
                                text = "Toteuma ${day.actualIn ?: "?"} – ${day.actualOut ?: "?"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    day.isCompDay -> {
                        Surface(color = kk.compDayContainer, shape = RoundedCornerShape(99.dp)) {
                            Text(
                                text = "Hyvityspäivä",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = kk.compDayOnContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                    }
                    day.infoText.isNotBlank() && day.infoText != "Varaus/Toteuma" -> {
                        Text(
                            text = day.infoText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    day.canEdit -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Tyhjä · napauta tai pidä pohjassa",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    else -> {
                        Text(
                            text = if (day.actualIn != null || day.actualOut != null) {
                                "Toteuma ${day.actualIn ?: "?"} – ${day.actualOut ?: "?"}"
                            } else {
                                "Ei hoitoaikaa"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MultiChildDayEntryRow(
    childName: String,
    palette: AccentPalette,
    entry: ChildDayEntry,
    canEdit: Boolean,
    showTimelineBar: Boolean = true
) {
    val kk = LocalKaunokkiColors.current
    val durationMins = if (entry.reservedMinutes > 0) {
        entry.reservedMinutes
    } else {
        TimeFormatHelper.computeIntervalMinutes(entry.careStart, entry.careEnd)
    }

    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = palette.container,
                shape = RoundedCornerShape(99.dp),
                border = BorderStroke(0.8.dp, palette.border)
            ) {
                Text(
                    text = childName,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.content,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }

            when {
                entry.isSick -> {
                    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(99.dp)) {
                        Text(
                            text = "Sairas",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
                        )
                    }
                }
                entry.isAbsent -> {
                    Surface(
                        color = kk.warnContainer,
                        shape = RoundedCornerShape(99.dp),
                        border = BorderStroke(0.8.dp, kk.warnBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = KaunokkiIcons.BeachAccess,
                                contentDescription = null,
                                tint = kk.warnOnContainer,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Poissa / Vapaa",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = kk.warnOnContainer
                            )
                        }
                    }
                }
                entry.hasCareTime -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "${entry.careStart} – ${entry.careEnd}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (durationMins > 0) {
                            Surface(
                                color = palette.container,
                                shape = RoundedCornerShape(99.dp),
                                border = BorderStroke(0.7.dp, palette.border)
                            ) {
                                Text(
                                    text = TimeFormatHelper.formatHoursMinutes(durationMins),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.content,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
                entry.isCompDay -> {
                    Surface(color = kk.compDayContainer, shape = RoundedCornerShape(99.dp)) {
                        Text(
                            text = "Hyvityspäivä",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = kk.compDayOnContainer,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
                        )
                    }
                }
                canEdit && entry.isEmpty -> {
                    Text(
                        text = "Tyhjä",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                else -> {
                    Text(
                        text = "Ei hoitoaikaa",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if ((entry.isSick || entry.isAbsent) && entry.hasCareTime) {
            Text(
                text = "Alkuperäinen varaus ${entry.careStart} – ${entry.careEnd}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else if (entry.hasCareTime) {
            if (showTimelineBar) {
                val s = entry.careStart
                val e = entry.careEnd
                if (!s.isNullOrBlank() && !e.isNullOrBlank()) {
                    CareTimeTimelineBar(start = s, end = e, muted = !canEdit, palette = palette)
                }
            }
            if (!entry.actualIn.isNullOrBlank() || !entry.actualOut.isNullOrBlank()) {
                Text(
                    text = "Toteuma ${entry.actualIn ?: "?"} – ${entry.actualOut ?: "?"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PairedCareTimeTimelineBar(
    topStart: String,
    topEnd: String,
    topPalette: AccentPalette,
    bottomStart: String,
    bottomEnd: String,
    bottomPalette: AccentPalette,
    muted: Boolean
) {
    val kk = LocalKaunokkiColors.current
    val topRawStart = (TimeFormatHelper.timeToMinutes(topStart) ?: 420).coerceIn(0, 1440)
    val topRawEnd = (TimeFormatHelper.timeToMinutes(topEnd) ?: 960).coerceIn(0, 1440)
    val botRawStart = (TimeFormatHelper.timeToMinutes(bottomStart) ?: 420).coerceIn(0, 1440)
    val botRawEnd = (TimeFormatHelper.timeToMinutes(bottomEnd) ?: 960).coerceIn(0, 1440)
    val bothDaytime = topRawStart >= 4 * 60 && topRawEnd <= 22 * 60 && topRawEnd > topRawStart &&
        botRawStart >= 4 * 60 && botRawEnd <= 22 * 60 && botRawEnd > botRawStart
    val forceFullDay = !bothDaytime

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(kk.careBarTrack),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        CareTimeTimelineBar(
            start = topStart,
            end = topEnd,
            muted = muted,
            palette = topPalette,
            barHeight = 6.dp,
            trackShape = RoundedCornerShape(0.dp),
            fillShape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 0.dp, bottomEnd = 0.dp),
            forceFullDayWindow = forceFullDay
        )
        CareTimeTimelineBar(
            start = bottomStart,
            end = bottomEnd,
            muted = muted,
            palette = bottomPalette,
            barHeight = 6.dp,
            trackShape = RoundedCornerShape(0.dp),
            fillShape = RoundedCornerShape(topStart = 0.dp, topEnd = 0.dp, bottomStart = 6.dp, bottomEnd = 6.dp),
            forceFullDayWindow = forceFullDay
        )
    }
}

@Composable
private fun CareTimeTimelineBar(
    start: String,
    end: String,
    muted: Boolean = false,
    palette: AccentPalette? = null,
    barHeight: Dp = 7.dp,
    trackShape: RoundedCornerShape = RoundedCornerShape(99.dp),
    fillShape: RoundedCornerShape = RoundedCornerShape(99.dp),
    forceFullDayWindow: Boolean = false
) {
    val kk = LocalKaunokkiColors.current
    val rawStart = (TimeFormatHelper.timeToMinutes(start) ?: 420).coerceIn(0, 1440)
    val rawEnd = (TimeFormatHelper.timeToMinutes(end) ?: 960).coerceIn(0, 1440)
    val isOvernight = rawEnd < rawStart
    val baseStart = when {
        palette == null || palette == kk.accentTeal -> kk.careBarFill
        else -> palette.content
    }
    val baseEnd = when {
        palette == null || palette == kk.accentTeal -> kk.careBarFillEnd
        else -> palette.content.copy(alpha = 0.78f)
    }
    val fillStart = if (muted) baseStart.copy(alpha = 0.55f) else baseStart
    val fillEnd = if (muted) baseEnd.copy(alpha = 0.55f) else baseEnd

    if (isOvernight) {
        val morningFrac = (rawEnd / 1440f).coerceIn(0.04f, 0.85f)
        val eveningStartFrac = (rawStart / 1440f).coerceIn(morningFrac + 0.05f, 0.94f)
        val gapFrac = (eveningStartFrac - morningFrac).coerceAtLeast(0.02f)
        val eveningFrac = (1f - morningFrac - gapFrac).coerceAtLeast(0.04f)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight)
                .clip(trackShape)
                .background(kk.careBarTrack)
        ) {
            Box(
                modifier = Modifier
                    .weight(morningFrac)
                    .fillMaxHeight()
                    .clip(fillShape)
                    .background(Brush.horizontalGradient(listOf(fillStart, fillEnd)))
            )
            Spacer(modifier = Modifier.weight(gapFrac))
            Box(
                modifier = Modifier
                    .weight(eveningFrac)
                    .fillMaxHeight()
                    .clip(fillShape)
                    .background(Brush.horizontalGradient(listOf(fillStart, fillEnd)))
            )
        }
        return
    }

    val isDaytime = !forceFullDayWindow && rawStart >= 4 * 60 && rawEnd <= 22 * 60 && rawEnd > rawStart
    val windowStart = if (isDaytime) 4 * 60 else 0
    val windowEnd = if (isDaytime) 22 * 60 else 24 * 60
    val windowSpan = (windowEnd - windowStart).toFloat()

    val sClamped = rawStart.coerceIn(windowStart, windowEnd)
    val eClamped = rawEnd.coerceIn(windowStart, windowEnd)

    val startFrac = ((sClamped - windowStart) / windowSpan).coerceIn(0f, 0.94f)
    val rawWidth = if (eClamped > sClamped) (eClamped - sClamped) / windowSpan else 0.10f
    val fillFrac = rawWidth.coerceIn(0.06f, 1f - startFrac)
    val endSpacer = (1f - startFrac - fillFrac).coerceAtLeast(0f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(barHeight)
            .clip(trackShape)
            .background(kk.careBarTrack)
    ) {
        if (startFrac > 0.001f) {
            Spacer(modifier = Modifier.weight(startFrac))
        }
        Box(
            modifier = Modifier
                .weight(fillFrac)
                .fillMaxHeight()
                .clip(fillShape)
                .background(Brush.horizontalGradient(listOf(fillStart, fillEnd)))
        )
        if (endSpacer > 0.001f) {
            Spacer(modifier = Modifier.weight(endSpacer))
        }
    }
}

@Composable
private fun CalendarQuickActionPill(
    icon: ImageVector,
    label: String,
    accent: AccentPalette,
    onClick: () -> Unit,
    subtle: Boolean = false,
    modifier: Modifier = Modifier
) {
    val kk = LocalKaunokkiColors.current
    val effectiveBorder = if (subtle) kk.subtleBorder else accent.border
    val effectiveIconTint = if (subtle) MaterialTheme.colorScheme.onSurfaceVariant else accent.content
    val effectiveLabelColor = if (subtle) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
    val bgBrush = if (subtle) {
        Brush.verticalGradient(
            listOf(
                MaterialTheme.colorScheme.surface.copy(alpha = if (kk.isDark) 0.45f else 0.72f),
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (kk.isDark) 0.35f else 0.55f)
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(
                accent.container,
                accent.container.copy(alpha = if (kk.isDark) 0.65f else 0.85f)
            )
        )
    }

    Surface(
        onClick = onClick,
        color = Color.Transparent,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(if (subtle) 0.8.dp else 1.dp, effectiveBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(bgBrush)
                .drawBehind {
                    drawLine(
                        brush = Brush.horizontalGradient(
                            0.0f to Color.Transparent,
                            0.3f to kk.cardSheenTop,
                            0.7f to kk.cardSheenTop,
                            1.0f to Color.Transparent
                        ),
                        start = Offset(0f, 0.8f),
                        end = Offset(size.width, 0.8f),
                        strokeWidth = 1.dp.toPx()
                    )
                }
                .padding(horizontal = 4.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = effectiveIconTint,
                modifier = Modifier.size(19.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (subtle) FontWeight.Normal else FontWeight.SemiBold,
                color = effectiveLabelColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
