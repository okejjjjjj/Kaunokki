package fi.kaunokki.v2.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fi.kaunokki.v2.data.CalendarDay
import fi.kaunokki.v2.data.ChildDayEntry
import fi.kaunokki.v2.data.ChildInfo
import fi.kaunokki.v2.data.DayMealMenu
import fi.kaunokki.v2.data.TimeFormatHelper
import fi.kaunokki.v2.ui.state.KaunokkiUiState
import fi.kaunokki.v2.ui.theme.AccentPalette
import fi.kaunokki.v2.ui.theme.KaunokkiCard
import fi.kaunokki.v2.ui.theme.KaunokkiDimens
import fi.kaunokki.v2.ui.theme.KaunokkiIcons
import fi.kaunokki.v2.ui.theme.LocalKaunokkiColors
import fi.kaunokki.v2.ui.theme.drawDiagonalHatch
import fi.kaunokki.v2.ui.theme.resolveChildPalette
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import androidx.compose.ui.res.stringResource
import fi.kaunokki.v2.R

private val WEEKDAY_HEADER_RES = listOf(
    R.string.weekday_mon,
    R.string.weekday_tue,
    R.string.weekday_wed,
    R.string.weekday_thu,
    R.string.weekday_fri,
    R.string.weekday_sat,
    R.string.weekday_sun
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MonthCalendarGridSection(
    state: KaunokkiUiState,
    displayedMonth: YearMonth,
    availableMonths: List<YearMonth>,
    selectedDateIso: String,
    todayIso: String,
    onChangeMonth: (YearMonth) -> Unit,
    onSelectDate: (String) -> Unit,
    onDayTap: (CalendarDay) -> Unit,
    onDayLongPress: (CalendarDay) -> Unit,
    onOpenMarkFree: () -> Unit,
    onOpenMealMenu: (CalendarDay, DayMealMenu) -> Unit = { _, _ -> },
    onRefreshMealMenu: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    isLandscape: Boolean = false,
    modifier: Modifier = Modifier
) {
    val kk = LocalKaunokkiColors.current
    val includeWeekends = state.includeWeekendsEffective
    val showAllChildren = state.children.size > 1 && state.selectedChildId.isBlank()

    val daysByIso = remember(state.days) {
        state.days.associateBy { it.dateIso }
    }
    val weeks = remember(displayedMonth) {
        buildMonthGridWeeks(displayedMonth)
    }
    val currentIdx = availableMonths.indexOf(displayedMonth)
    val canPrev = currentIdx > 0
    val canNext = currentIdx >= 0 && currentIdx < availableMonths.lastIndex

    val monthFlags = remember(state.days, displayedMonth, todayIso, includeWeekends) {
        val prefix = displayedMonth.toString()
        val mDays = state.days.filter { it.dateIso.startsWith(prefix) }
        val hasVacation = mDays.any { it.onVacation }
        val hasHoliday = mDays.any { it.holidayName != null }
        val hasMissing = mDays.any { d ->
            d.dateIso >= todayIso && d.canEdit && d.inLockWindow && d.isEmpty && (!d.isWeekend || includeWeekends)
        }
        Triple(hasVacation, hasHoliday, hasMissing)
    }
    val (hasAnyVacationInMonth, hasAnyHolidayInMonth, hasAnyMissingInMonth) = monthFlags

    val selectedDay = daysByIso[selectedDateIso]

    val monthGridCard: @Composable () -> Unit = {
        KaunokkiCard(cornerRadius = KaunokkiDimens.CardRadiusCompact) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = if (isLandscape) 6.dp else 10.dp),
                verticalArrangement = Arrangement.spacedBy(if (isLandscape) 3.dp else 6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = { if (canPrev) onChangeMonth(availableMonths[currentIdx - 1]) },
                        enabled = canPrev,
                        modifier = Modifier.size(if (isLandscape) 34.dp else 40.dp)
                    ) {
                        Icon(
                            imageVector = KaunokkiIcons.ChevronLeft,
                            contentDescription = stringResource(R.string.month_prev_cd)
                        )
                    }
                    Text(
                        text = TimeFormatHelper.formatYearMonthFi(displayedMonth.toString()),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    IconButton(
                        onClick = { if (canNext) onChangeMonth(availableMonths[currentIdx + 1]) },
                        enabled = canNext,
                        modifier = Modifier.size(if (isLandscape) 34.dp else 40.dp)
                    ) {
                        Icon(
                            imageVector = KaunokkiIcons.ChevronRight,
                            contentDescription = stringResource(R.string.month_next_cd)
                        )
                    }
                }

                // Weekday headers
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = stringResource(R.string.grid_week_col),
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(20.dp)
                    )
                    WEEKDAY_HEADER_RES.forEachIndexed { idx, labelRes ->
                        val isWknd = idx >= 5
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isWknd) kk.weekendAccentText else MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Week rows
                weeks.forEach { weekDates ->
                    val weekNum = remember(weekDates) {
                        weekDates.first().get(WeekFields.ISO.weekOfWeekBasedYear())
                    }
                    val weekContainsToday = weekDates.any { it.toString() == todayIso }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "$weekNum",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            fontWeight = if (weekContainsToday) FontWeight.Bold else FontWeight.Normal,
                            color = if (weekContainsToday) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(20.dp)
                        )
                        weekDates.forEach { date ->
                            val dateIso = date.toString()
                            val inCurrentMonth = date.month == displayedMonth.month
                            val day = daysByIso[dateIso]
                            val isSelected = dateIso == selectedDateIso
                            val isToday = dateIso == todayIso
                            val isPast = dateIso < todayIso
                            MonthGridDayCell(
                                dayOfMonth = date.dayOfMonth,
                                isWeekend = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY,
                                inCurrentMonth = inCurrentMonth,
                                isPast = isPast,
                                isToday = isToday,
                                isSelected = isSelected,
                                day = day,
                                children = state.children,
                                childPalettes = kk.childPalettes,
                                showAllChildren = showAllChildren,
                                includeWeekends = includeWeekends,
                                canNavigateOutOfMonth = !inCurrentMonth && (YearMonth.from(date) in availableMonths || day != null),
                                onClick = {
                                    if (!inCurrentMonth) {
                                        val targetYm = YearMonth.from(date)
                                        if (targetYm in availableMonths) {
                                            onChangeMonth(targetYm)
                                            onSelectDate(dateIso)
                                        } else if (day != null) {
                                            onSelectDate(dateIso)
                                        }
                                    } else if (isSelected && day != null) {
                                        if (day.isInteractiveOn(todayIso)) onDayTap(day)
                                    } else {
                                        onSelectDate(dateIso)
                                    }
                                },
                                onLongClick = {
                                    if (!inCurrentMonth || day == null || isPast) return@MonthGridDayCell
                                    onSelectDate(dateIso)
                                    onDayLongPress(day)
                                },
                                compact = isLandscape,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Compact legend
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, start = 2.dp, end = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    GridLegendItem(
                        swatchColor = MaterialTheme.colorScheme.primary,
                        label = stringResource(R.string.calendar_pill_today),
                        isCircle = true
                    )
                    GridLegendItem(
                        swatchColor = if (kk.isDark) {
                            MaterialTheme.colorScheme.surfaceContainerLowest
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                        borderColor = kk.subtleBorder,
                        label = stringResource(R.string.grid_legend_past),
                        hatched = true
                    )
                    GridLegendItem(
                        swatchColor = kk.lockedDayTint,
                        borderColor = kk.subtleBorder,
                        label = stringResource(R.string.status_locked),
                        showLock = true
                    )
                    GridLegendItem(
                        swatchColor = MaterialTheme.colorScheme.surface,
                        borderColor = kk.warnBorder,
                        label = stringResource(R.string.calendar_pill_lock_short)
                    )
                    if (hasAnyMissingInMonth) {
                        GridLegendItem(
                            swatchColor = kk.warnOnContainer,
                            label = stringResource(R.string.grid_legend_missing),
                            isCircle = true
                        )
                    }
                    GridLegendItem(
                        swatchColor = MaterialTheme.colorScheme.errorContainer,
                        label = stringResource(R.string.day_status_sick),
                        letter = stringResource(R.string.grid_status_sick_letter),
                        letterColor = MaterialTheme.colorScheme.onErrorContainer
                    )
                    GridLegendItem(
                        swatchColor = kk.warnContainer,
                        label = stringResource(R.string.grid_legend_free),
                        letter = stringResource(R.string.grid_status_free_letter),
                        letterColor = kk.warnOnContainer
                    )
                    GridLegendItem(
                        swatchColor = kk.compDayContainer,
                        label = stringResource(R.string.grid_legend_comp),
                        letter = stringResource(R.string.grid_status_comp_letter),
                        letterColor = kk.compDayOnContainer
                    )
                    if (hasAnyHolidayInMonth) {
                        GridLegendItem(
                            swatchColor = kk.holidayOnContainer,
                            label = stringResource(R.string.grid_legend_holiday),
                            isCircle = true
                        )
                    }
                    if (hasAnyVacationInMonth) {
                        GridLegendItem(
                            swatchColor = kk.vacationCardBg,
                            borderColor = kk.vacationBorder,
                            label = stringResource(R.string.day_vacation_short)
                        )
                    }
                    if (showAllChildren) {
                        state.children.forEachIndexed { idx, child ->
                            val pal = resolveChildPalette(child.id, idx, state.children, kk.childPalettes)
                            GridLegendItem(
                                swatchColor = pal.content,
                                label = child.displayName,
                                isCircle = true
                            )
                        }
                    }
                }
            }
        }
    }

    val selectedDayCard: @Composable () -> Unit = {
        // Selected day full detail card (reuses existing CalendarDayCard directly)
        if (selectedDay != null) {
            val dayChildName = if (showAllChildren) {
                state.children.firstOrNull { it.id == selectedDay.primaryChildId }?.displayName
                    ?: state.activeChild?.displayName
            } else null
            val showMealForDay = state.mealMenuEnabled &&
                (state.mealMenuShowOnFreeDays || (selectedDay.hasAnyCareTime && !selectedDay.isSick && !selectedDay.isAbsent))
            val selectedDayMeal = if (showMealForDay) state.mealMenuDays[selectedDay.dateIso] else null
            val currentWeekKey = remember(todayIso) { TimeFormatHelper.isoWeekKey(todayIso, 0) }
            val weeksWithMealMenu = remember(state.mealMenuDays) {
                state.mealMenuDays.keys.map { TimeFormatHelper.isoWeekKey(it, 0) }.toSet()
            }
            val selectedMissingMealNotice = resolveMissingMealNotice(
                state = state,
                day = selectedDay,
                todayIso = todayIso,
                currentWeekKey = currentWeekKey,
                weeksWithMealMenu = weeksWithMealMenu,
                onRetryMealMenu = onRefreshMealMenu,
                onOpenSettings = onOpenSettings
            )
            CalendarDayCard(
                day = selectedDay,
                todayIso = todayIso,
                isToday = selectedDay.dateIso == todayIso,
                isInteractive = selectedDay.isInteractiveOn(todayIso),
                childBadge = dayChildName,
                children = state.children,
                childPalettes = kk.childPalettes,
                showAllChildren = showAllChildren,
                onTap = { onDayTap(selectedDay) },
                onLongPress = { onDayLongPress(selectedDay) },
                dayMealMenu = selectedDayMeal,
                onMealMenuClick = { menu -> onOpenMealMenu(selectedDay, menu) },
                missingMealNotice = selectedMissingMealNotice
            )
        } else {
            KaunokkiCard(cornerRadius = KaunokkiDimens.CardRadiusCompact) {
                Text(
                    text = stringResource(R.string.grid_day_not_loaded, TimeFormatHelper.formatIsoToFiDate(selectedDateIso)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    }

    if (isLandscape) {
        Row(
            modifier = modifier
                .fillMaxSize()
                .padding(
                    start = KaunokkiDimens.ScreenHorizontalPadding,
                    end = KaunokkiDimens.ScreenHorizontalPadding,
                    top = 2.dp
                ),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1.15f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = KaunokkiDimens.ListBottomPadding)
            ) {
                monthGridCard()
            }
            Column(
                modifier = Modifier
                    .weight(0.85f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = KaunokkiDimens.ListBottomPadding),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (state.missingCount > 0) {
                    CalendarHeroCard(
                        state = state,
                        onMarkFreeClick = onOpenMarkFree
                    )
                }
                selectedDayCard()
            }
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = KaunokkiDimens.ScreenHorizontalPadding,
                    end = KaunokkiDimens.ScreenHorizontalPadding,
                    top = 4.dp,
                    bottom = KaunokkiDimens.ListBottomPadding
                ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (state.missingCount > 0) {
                CalendarHeroCard(
                    state = state,
                    onMarkFreeClick = onOpenMarkFree
                )
            }
            monthGridCard()
            selectedDayCard()
        }
    }
}

private fun buildMonthGridWeeks(yearMonth: YearMonth): List<List<LocalDate>> {
    val first = yearMonth.atDay(1).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val last = yearMonth.atEndOfMonth().with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
    val weeks = mutableListOf<List<LocalDate>>()
    var cur = first
    while (!cur.isAfter(last)) {
        val row = (0L..6L).map { cur.plusDays(it) }
        weeks.add(row)
        cur = cur.plusDays(7)
    }
    return weeks
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MonthGridDayCell(
    dayOfMonth: Int,
    isWeekend: Boolean,
    inCurrentMonth: Boolean,
    isPast: Boolean,
    isToday: Boolean,
    isSelected: Boolean,
    day: CalendarDay?,
    children: List<ChildInfo>,
    childPalettes: List<AccentPalette>,
    showAllChildren: Boolean,
    includeWeekends: Boolean,
    canNavigateOutOfMonth: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val kk = LocalKaunokkiColors.current
    val shape = RoundedCornerShape(KaunokkiDimens.GridCellRadius)

    if (!inCurrentMonth) {
        val outAlpha = if (kk.isDark) 0.80f else 0.90f
        Box(
            modifier = modifier
                .heightIn(min = if (compact) 36.dp else 52.dp)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (kk.isDark) 0.14f else 0.28f))
                .then(
                    if (canNavigateOutOfMonth) Modifier.combinedClickable(onClick = onClick, onLongClick = {})
                    else Modifier
                )
                .padding(top = if (compact) 3.dp else 5.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Text(
                text = "$dayOfMonth",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = outAlpha),
                maxLines = 1,
                softWrap = false
            )
        }
        return
    }

    val isLocked = day != null && !day.canEdit
    val isMissingInLock = day != null && !isPast && day.canEdit && day.inLockWindow && day.isEmpty && (!isWeekend || includeWeekends)
    val hatchColor = kk.gridHatch

    val solidBg = when {
        day == null -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
        isPast -> if (kk.isDark) MaterialTheme.colorScheme.surfaceContainerLowest else MaterialTheme.colorScheme.surfaceContainerHighest
        day.onVacation -> kk.vacationCardBg
        isLocked -> kk.lockedDayTint
        isWeekend -> kk.weekendDayTint
        else -> MaterialTheme.colorScheme.surface
    }

    val borderColor = when {
        isToday -> MaterialTheme.colorScheme.primary
        isSelected -> kk.accentIndigo.content
        isMissingInLock -> kk.warnBorder
        !isPast && day?.onVacation == true -> kk.vacationBorder
        isPast -> kk.subtleBorder.copy(alpha = 0.55f)
        day?.canEdit == true && day.inLockWindow -> kk.warnBorder.copy(alpha = 0.72f)
        else -> kk.subtleBorder
    }
    val borderWidth = when {
        isToday && isSelected -> 2.2.dp
        isToday || isSelected -> 1.8.dp
        isMissingInLock -> 1.2.dp
        else -> 0.8.dp
    }

    val dayNumColor = when {
        isToday -> MaterialTheme.colorScheme.onPrimary
        isPast -> MaterialTheme.colorScheme.onSurfaceVariant
        day?.holidayName != null -> kk.holidayOnContainer
        isLocked -> MaterialTheme.colorScheme.onSurfaceVariant
        isWeekend -> kk.weekendAccentText
        else -> MaterialTheme.colorScheme.onSurface
    }

    Box(
        modifier = modifier
            .heightIn(min = if (compact) 36.dp else 52.dp)
            .clip(shape)
            .then(
                if (isToday) {
                    Modifier.background(Brush.verticalGradient(listOf(kk.todayCardStart, kk.todayCardEnd)))
                } else {
                    Modifier.background(solidBg)
                }
            )
            .drawBehind {
                if (isPast) {
                    drawDiagonalHatch(
                        color = hatchColor,
                        stepPx = 7.dp.toPx(),
                        strokeWidthPx = 0.8.dp.toPx(),
                        cap = StrokeCap.Butt
                    )
                }
            }
            .border(BorderStroke(borderWidth, borderColor), shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 2.dp, vertical = if (compact) 2.dp else 4.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            // Top row: day number (+ compact lock icon on future locked days)
            Box(modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.align(Alignment.Center)) {
                    if (isToday) {
                        Box(
                            modifier = Modifier
                                .sizeIn(minWidth = 19.dp, minHeight = 19.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .padding(horizontal = 4.dp, vertical = 1.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "$dayOfMonth",
                                fontSize = 11.sp,
                                lineHeight = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = dayNumColor,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    } else {
                        Text(
                            text = "$dayOfMonth",
                            fontSize = 11.sp,
                            lineHeight = 13.sp,
                            fontWeight = when {
                                isSelected || day?.holidayName != null || isWeekend -> FontWeight.Bold
                                isPast -> FontWeight.Normal
                                else -> FontWeight.SemiBold
                            },
                            color = dayNumColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                if (isLocked && !isPast) {
                    Icon(
                        imageVector = KaunokkiIcons.Lock,
                        contentDescription = stringResource(R.string.status_locked),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(8.dp)
                    )
                }
            }

            // Body: Single child -> NO timeline bar (compact times / status pills). Multi-child -> color-coded minibar/dots!
            if (day != null) {
                if (showAllChildren && day.childEntries.size > 1) {
                    MultiChildGridIndicators(
                        entries = day.childEntries,
                        children = children,
                        childPalettes = childPalettes,
                        muted = isPast || isLocked,
                        isPast = isPast
                    )
                } else {
                    SingleChildGridContent(
                        day = day,
                        isPast = isPast,
                        isLocked = isLocked,
                        isMissingInLock = isMissingInLock
                    )
                }
            }
        }
    }
}

@Composable
private fun SingleChildGridContent(
    day: CalendarDay,
    isPast: Boolean,
    isLocked: Boolean,
    isMissingInLock: Boolean
) {
    val kk = LocalKaunokkiColors.current
    val timeColor = when {
        isPast || isLocked -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onSurface
    }
    when {
        day.isSick -> {
            GridStatusPill(
                label = stringResource(R.string.grid_status_sick_letter),
                bg = MaterialTheme.colorScheme.errorContainer,
                fg = MaterialTheme.colorScheme.onErrorContainer
            )
        }
        day.isAbsent -> {
            GridStatusPill(
                label = stringResource(R.string.grid_status_free_letter),
                bg = kk.warnContainer,
                fg = kk.warnOnContainer
            )
        }
        day.hasCareTime -> {
            val ivs = day.effectiveCareIntervals
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                if (ivs.size <= 1) {
                    val s = ivs.firstOrNull()?.start ?: day.careStart.orEmpty()
                    val e = ivs.firstOrNull()?.end ?: day.careEnd.orEmpty()
                    val isOvernight = TimeFormatHelper.isOvernightRange(s, e)
                    Text(
                        text = s,
                        fontSize = 8.5.sp,
                        lineHeight = 10.sp,
                        letterSpacing = (-0.3).sp,
                        fontWeight = if (isPast) FontWeight.Normal else FontWeight.SemiBold,
                        color = timeColor,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = if (isOvernight) "$e+" else e,
                        fontSize = 8.5.sp,
                        lineHeight = 10.sp,
                        letterSpacing = (-0.3).sp,
                        fontWeight = FontWeight.Normal,
                        color = timeColor,
                        maxLines = 1,
                        softWrap = false
                    )
                } else {
                    ivs.take(2).forEachIndexed { idx, iv ->
                        val compact = "${TimeFormatHelper.formatCompactGridTime(iv.start)}–${TimeFormatHelper.formatCompactGridTime(iv.end)}"
                        Text(
                            text = compact,
                            fontSize = 7.8.sp,
                            lineHeight = 9.5.sp,
                            letterSpacing = (-0.4).sp,
                            fontWeight = if (idx == 0 && !isPast) FontWeight.SemiBold else FontWeight.Normal,
                            color = timeColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
        day.isCompDay -> {
            GridStatusPill(
                label = stringResource(R.string.grid_status_comp_letter),
                bg = kk.compDayContainer,
                fg = kk.compDayOnContainer
            )
        }
        isMissingInLock -> {
            Spacer(Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(kk.warnOnContainer)
            )
        }
        day.holidayName != null -> {
            Spacer(Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(kk.holidayOnContainer)
            )
        }
    }
}

@Composable
private fun MultiChildGridIndicators(
    entries: List<ChildDayEntry>,
    children: List<ChildInfo>,
    childPalettes: List<AccentPalette>,
    muted: Boolean,
    isPast: Boolean
) {
    val kk = LocalKaunokkiColors.current
    val barAlpha = when {
        isPast -> kk.pastBarAlpha
        muted -> kk.mutedBarAlpha
        else -> 1f
    }
    val sickTextColor = if (kk.isDark) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onErrorContainer
    val maxShown = 6
    val shown = entries.take(maxShown)
    val barHeight = if (shown.size > 3) 3.dp else 4.dp
    val forceFullDay = shown.any { ce ->
        !ce.isSick && !ce.isAbsent && ce.hasCareTime &&
            !TimeFormatHelper.areIntervalsDaytime(ce.effectiveCareIntervals)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        shown.forEachIndexed { idx, entry ->
            val pal = resolveChildPalette(entry.childId, idx, children, childPalettes)
            val barColor = pal.content.copy(alpha = barAlpha)
            when {
                entry.isSick -> MultiChildStatusRow(pal.content, stringResource(R.string.grid_status_sick_letter), sickTextColor)
                entry.isAbsent -> MultiChildStatusRow(pal.content, stringResource(R.string.grid_status_free_letter), kk.warnOnContainer)
                entry.isCompDay -> MultiChildStatusRow(pal.content, stringResource(R.string.grid_status_comp_letter), kk.compDayOnContainer)
                entry.hasCareTime -> {
                    val segments = TimeFormatHelper.computeBarSegmentsForIntervals(
                        intervals = entry.effectiveCareIntervals,
                        forceFullDayWindow = forceFullDay,
                        minFillFrac = 0.12f
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(barHeight)
                            .clip(RoundedCornerShape(KaunokkiDimens.GridMiniBarRadius))
                            .background(kk.careBarTrack.copy(alpha = if (isPast) 0.55f else 1f))
                    ) {
                        segments.forEach { seg ->
                            if (seg.fill) {
                                Box(
                                    modifier = Modifier
                                        .weight(seg.weight)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(KaunokkiDimens.GridMiniBarRadius))
                                        .background(barColor)
                                )
                            } else {
                                Spacer(Modifier.weight(seg.weight))
                            }
                        }
                    }
                }
                else -> {
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .border(0.8.dp, pal.border.copy(alpha = if (isPast) 0.65f else 0.90f), CircleShape)
                    )
                }
            }
        }
        if (entries.size > maxShown) {
            Text(
                text = "+${entries.size - maxShown}",
                fontSize = 7.sp,
                lineHeight = 8.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MultiChildStatusRow(
    dotColor: Color,
    letter: String,
    textColor: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Box(Modifier.size(4.dp).clip(CircleShape).background(dotColor))
        Text(
            text = letter,
            fontSize = 8.sp,
            lineHeight = 9.sp,
            fontWeight = FontWeight.Bold,
            color = textColor
        )
    }
}

@Composable
private fun GridStatusPill(
    label: String,
    bg: Color,
    fg: Color
) {
    Surface(
        color = bg,
        shape = RoundedCornerShape(KaunokkiDimens.GridPillRadius)
    ) {
        Text(
            text = label,
            fontSize = 9.sp,
            lineHeight = 11.sp,
            fontWeight = FontWeight.Bold,
            color = fg,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
        )
    }
}

@Composable
private fun GridLegendItem(
    swatchColor: Color,
    label: String,
    borderColor: Color? = null,
    isCircle: Boolean = false,
    hatched: Boolean = false,
    showLock: Boolean = false,
    letter: String? = null,
    letterColor: Color = MaterialTheme.colorScheme.onSurface
) {
    val kk = LocalKaunokkiColors.current
    val shape = if (isCircle) CircleShape else RoundedCornerShape(KaunokkiDimens.LegendSwatchRadius)
    val hatchColor = kk.gridLegendHatch
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        when {
            showLock -> {
                Icon(
                    imageVector = KaunokkiIcons.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(11.dp)
                )
            }
            letter != null -> {
                Surface(color = swatchColor, shape = RoundedCornerShape(4.dp)) {
                    Text(
                        text = letter,
                        fontSize = 8.sp,
                        lineHeight = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = letterColor,
                        modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp)
                    )
                }
            }
            else -> {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(shape)
                        .background(swatchColor)
                        .drawBehind {
                            if (hatched) {
                                drawLine(hatchColor, Offset(0f, size.height), Offset(size.width, 0f), strokeWidth = 1.dp.toPx())
                            }
                        }
                        .then(
                            if (borderColor != null) Modifier.border(BorderStroke(1.dp, borderColor), shape)
                            else Modifier
                        )
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
