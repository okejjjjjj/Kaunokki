package fi.kaunokki.v2.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fi.kaunokki.v2.data.CalendarDay
import fi.kaunokki.v2.data.ChildInfo
import fi.kaunokki.v2.data.ShiftTemplate
import fi.kaunokki.v2.data.TimeFormatHelper
import fi.kaunokki.v2.ui.state.CalendarDomainHelper
import fi.kaunokki.v2.ui.state.CopyWeekPreviewItem
import fi.kaunokki.v2.ui.theme.KaunokkiBadge
import fi.kaunokki.v2.ui.theme.KaunokkiBanner
import fi.kaunokki.v2.ui.theme.KaunokkiConfirmDialog
import fi.kaunokki.v2.ui.theme.KaunokkiDimens
import fi.kaunokki.v2.ui.theme.KaunokkiIcons
import fi.kaunokki.v2.ui.theme.KaunokkiSheetActions
import fi.kaunokki.v2.ui.theme.KaunokkiTimePickerDialog
import fi.kaunokki.v2.ui.theme.LocalKaunokkiColors
import fi.kaunokki.v2.ui.theme.kaunokkiFilterChipBorder
import fi.kaunokki.v2.ui.theme.kaunokkiFilterChipColors
import fi.kaunokki.v2.ui.theme.resolveChildPalette
import java.util.Locale
import androidx.compose.material3.VerticalDivider
import fi.kaunokki.v2.ui.theme.rememberIsLandscape
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import fi.kaunokki.v2.R

private enum class DayBookingMode { CARE_TIME, FREE, SICK }

private fun findMatchingTemplate(
    templates: List<ShiftTemplate>,
    start: String?,
    end: String?
): ShiftTemplate? {
    val normStart = start?.let { TimeFormatHelper.normalizeFlexibleTime(it, allow2400 = false) } ?: return null
    val normEnd = end?.let { TimeFormatHelper.normalizeFlexibleTime(it, allow2400 = true) } ?: return null
    return templates.firstOrNull { tpl ->
        TimeFormatHelper.normalizeFlexibleTime(tpl.startTime, allow2400 = false) == normStart &&
            TimeFormatHelper.normalizeFlexibleTime(tpl.endTime, allow2400 = true) == normEnd
    }
}

private fun shiftTimeByMinutes(
    hhmm: String,
    deltaMinutes: Int,
    fallbackMinutes: Int,
    wrapMidnight: Boolean = false,
    allow2400: Boolean = false
): String {
    val base = TimeFormatHelper.timeToMinutes(hhmm, allow2400 = allow2400) ?: fallbackMinutes
    if (allow2400) {
        val raw = base + deltaMinutes
        if (raw == 1440) return TimeFormatHelper.DAY_END_API_TIME
        if (base == 1440 && deltaMinutes < 0) {
            val prev = (1440 + deltaMinutes).coerceAtLeast(0)
            return String.format(Locale.US, "%02d:%02d", prev / 60, prev % 60)
        }
        val shifted = if (wrapMidnight) {
            ((raw % 1440) + 1440) % 1440
        } else {
            raw.coerceIn(0, 1440)
        }
        return if (shifted == 1440) TimeFormatHelper.DAY_END_API_TIME
        else String.format(Locale.US, "%02d:%02d", shifted / 60, shifted % 60)
    }
    val shifted = if (wrapMidnight) {
        ((base + deltaMinutes) % 1440 + 1440) % 1440
    } else {
        (base + deltaMinutes).coerceIn(0, 23 * 60 + 59)
    }
    return String.format(Locale.US, "%02d:%02d", shifted / 60, shifted % 60)
}

@Composable
private fun formatDayStatusSubtitle(
    day: CalendarDay,
    activeChildLabel: String,
    children: List<ChildInfo>
): String {
    val childFallback = stringResource(R.string.label_child_fallback)
    val statusLine = if (day.childEntries.size > 1) {
        day.childEntries.joinToString(" · ") { ce ->
            val name = children.firstOrNull { it.id == ce.childId }?.displayName ?: childFallback
            "$name: ${ce.summaryLabel}"
        }
    } else {
        stringResource(R.string.booking_current_status, day.summaryLabel)
    }
    return listOfNotNull(
        activeChildLabel.takeIf { it.isNotBlank() },
        statusLine
    ).joinToString(" · ")
}

private fun toggleTargetChildSelection(
    current: Set<String>,
    allChildIds: Set<String>,
    tappedChildId: String
): Set<String> {
    if (allChildIds.isEmpty()) return current
    // Kun "Kaikki" on valittuna, lapsen napautus vaihtaa valinnan vain kyseiseen lapseen
    if (current.size >= allChildIds.size) {
        return setOf(tappedChildId)
    }
    return if (tappedChildId in current) {
        if (current.size > 1) current - tappedChildId else current
    } else {
        current + tappedChildId
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChildTargetSelectorRow(
    children: List<ChildInfo>,
    selectedChildIds: Set<String>,
    onToggleChild: (String) -> Unit,
    onSelectAll: () -> Unit
) {
    val kk = LocalKaunokkiColors.current
    val allSelected = selectedChildIds.size >= children.size
    val allChildrenLabel = stringResource(R.string.booking_all_children_count, children.size)
    val selectionSummary = if (allSelected) {
        allChildrenLabel
    } else {
        children.filter { it.id in selectedChildIds }.joinToString(", ") { it.displayName }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.booking_target_children, selectionSummary),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            FilterChip(
                selected = allSelected,
                onClick = onSelectAll,
                label = { Text(allChildrenLabel) },
                colors = kaunokkiFilterChipColors(),
                border = kaunokkiFilterChipBorder(allSelected)
            )
            children.forEachIndexed { idx, child ->
                val isSel = !allSelected && child.id in selectedChildIds
                val pal = resolveChildPalette(child.id, idx, children, kk.childPalettes)
                FilterChip(
                    selected = isSel,
                    onClick = { onToggleChild(child.id) },
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(pal.content)
                        )
                    },
                    label = { Text(child.displayName) },
                    colors = kaunokkiFilterChipColors(),
                    border = kaunokkiFilterChipBorder(isSel)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SingleDayBookingSheet(
    day: CalendarDay,
    templates: List<ShiftTemplate>,
    activeChildLabel: String,
    allowOvernight: Boolean = false,
    onOpenMultiDay: ((selectedChildIds: Set<String>?) -> Unit)? = null,
    onDismiss: () -> Unit,
    onSaveCareTime: (start: String, end: String, targetChildIds: List<String>?) -> Unit,
    onMarkFree: (targetChildIds: List<String>?) -> Unit,
    onMarkSick: (targetChildIds: List<String>?) -> Unit,
    onDeleteDay: (targetChildIds: List<String>?) -> Unit,
    children: List<ChildInfo> = emptyList(),
    isAllChildrenMode: Boolean = false,
    allDays: List<CalendarDay> = emptyList(),
    selectedChildId: String = "",
    includeWeekendsOverride: Boolean = false
) {
    val kk = LocalKaunokkiColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val defaultTemplate = templates.firstOrNull()
    val showChildSelector = isAllChildrenMode && children.size > 1
    val allChildIdSet = remember(children) { children.map { it.id }.toSet() }
    val weekendChildIdSet = remember(children) {
        children.filter { it.hasOpenWeekend }.map { it.id }.toSet()
    }
    val rtcChildIdSet = remember(children) {
        children.filter { it.hasRoundTheClock }.map { it.id }.toSet()
    }
    val initialSelectedChildIds = remember(day.dateIso, day.isWeekend, allChildIdSet, weekendChildIdSet, includeWeekendsOverride) {
        if (day.isWeekend && !includeWeekendsOverride && weekendChildIdSet.isNotEmpty() && weekendChildIdSet.size < allChildIdSet.size) {
            weekendChildIdSet
        } else {
            allChildIdSet
        }
    }
    var userPickedChildren by remember(day.dateIso, children, isAllChildrenMode) { mutableStateOf(false) }
    var selectedChildIds by remember(day.dateIso, children, isAllChildrenMode, initialSelectedChildIds) {
        mutableStateOf(initialSelectedChildIds)
    }
    val targetChildren = remember(children, selectedChildIds, showChildSelector, selectedChildId, day.primaryChildId) {
        when {
            showChildSelector -> children.filter { it.id in selectedChildIds }
            selectedChildId.isNotBlank() -> children.filter { it.id == selectedChildId }
            !day.primaryChildId.isNullOrBlank() -> children.filter { it.id == day.primaryChildId }.ifEmpty { children.take(1) }
            else -> children.take(1)
        }
    }
    val effectiveAllowOvernight = if (showChildSelector) {
        targetChildren.any { it.hasRoundTheClock }
    } else {
        allowOvernight
    }
    val selectedEntries = remember(day, selectedChildIds, showChildSelector) {
        if (showChildSelector && day.childEntries.isNotEmpty()) {
            day.childEntries.filter { it.childId in selectedChildIds }
        } else {
            day.childEntries
        }
    }
    val focusedEntry = if (showChildSelector && selectedChildIds.size == 1) {
        selectedEntries.firstOrNull()
    } else null

    val initialAllSick = if (day.childEntries.isNotEmpty()) day.childEntries.all { it.isSick } else day.isSick
    val initialAllAbsent = if (day.childEntries.isNotEmpty()) day.childEntries.all { it.isAbsent } else day.isAbsent
    val selectionKey = if (showChildSelector) selectedChildIds.sorted().joinToString(",") else ""

    var userEditedForm by remember(day.dateIso) { mutableStateOf(false) }
    var mode by remember(day.dateIso, initialAllSick, initialAllAbsent, day.hasCareTime) {
        mutableStateOf(
            when {
                initialAllSick -> DayBookingMode.SICK
                initialAllAbsent -> DayBookingMode.FREE
                else -> DayBookingMode.CARE_TIME
            }
        )
    }
    var careStart by remember(day.dateIso, day.careStart, defaultTemplate?.startTime) {
        mutableStateOf(
            day.careStart?.let { TimeFormatHelper.normalizeFlexibleTime(it, allow2400 = false) }
                ?: defaultTemplate?.startTime?.let { TimeFormatHelper.normalizeFlexibleTime(it, allow2400 = false) }
                ?: "08:00"
        )
    }
    var careEnd by remember(day.dateIso, day.careEnd, defaultTemplate?.endTime) {
        mutableStateOf(
            day.careEnd?.let { TimeFormatHelper.normalizeFlexibleTime(it, allow2400 = true) }
                ?: defaultTemplate?.endTime?.let { TimeFormatHelper.normalizeFlexibleTime(it, allow2400 = true) }
                ?: "16:00"
        )
    }

    LaunchedEffect(selectionKey) {
        if (!showChildSelector || userEditedForm) return@LaunchedEffect
        val entry = focusedEntry ?: return@LaunchedEffect
        if (entry.isEmpty) return@LaunchedEffect
        mode = when {
            entry.isSick -> DayBookingMode.SICK
            entry.isAbsent -> DayBookingMode.FREE
            else -> DayBookingMode.CARE_TIME
        }
        entry.careStart?.let { TimeFormatHelper.normalizeFlexibleTime(it, allow2400 = false) }?.let { careStart = it }
        entry.careEnd?.let { TimeFormatHelper.normalizeFlexibleTime(it, allow2400 = true) }?.let { careEnd = it }
    }

    val matchedTemplate = if (mode == DayBookingMode.CARE_TIME) {
        findMatchingTemplate(templates, careStart, careEnd)
    } else {
        null
    }
    val isOvernightSelection = mode == DayBookingMode.CARE_TIME && TimeFormatHelper.isOvernightRange(careStart, careEnd)
    LaunchedEffect(isOvernightSelection) {
        if (showChildSelector && !userPickedChildren && isOvernightSelection &&
            rtcChildIdSet.isNotEmpty() && rtcChildIdSet.size < allChildIdSet.size
        ) {
            selectedChildIds = rtcChildIdSet
        }
    }
    val careTimeValid = TimeFormatHelper.validateCareTimeRange(careStart, careEnd, effectiveAllowOvernight) == null
    val effectiveTargetIds: List<String>? = if (showChildSelector) {
        children.map { it.id }.filter { it in selectedChildIds }
    } else null
    var confirmDeleteDay by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 20.dp)
        ) {
            Text(
                text = stringResource(R.string.booking_single_day_title, day.weekdayShort, day.dayMonthShort, day.weekNumber),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = formatDayStatusSubtitle(day, activeChildLabel, children),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!day.actualIn.isNullOrBlank() || !day.actualOut.isNullOrBlank()) {
                val actualMins = if (day.actualMinutes > 0) {
                    day.actualMinutes
                } else if (!day.actualIn.isNullOrBlank() && !day.actualOut.isNullOrBlank()) {
                    TimeFormatHelper.computeIntervalMinutes(day.actualIn, day.actualOut)
                } else 0
                val resMins = if (day.reservedMinutes > 0) {
                    day.reservedMinutes
                } else {
                    day.effectiveCareIntervals.sumOf { it.durationMinutes }
                }
                val diffSuffix = if (actualMins > 0 && resMins > 0) {
                    val d = actualMins - resMins
                    when {
                        d > 0 -> " (+${TimeFormatHelper.formatHoursMinutes(d)})"
                        d < 0 -> " (−${TimeFormatHelper.formatHoursMinutes(-d)})"
                        else -> " (±0 min)"
                    }
                } else ""
                Text(
                    text = stringResource(R.string.booking_actual_line, day.actualIn ?: "?", day.actualOut ?: "?", diffSuffix),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (showChildSelector) {
                Spacer(Modifier.height(10.dp))
                ChildTargetSelectorRow(
                    children = children,
                    selectedChildIds = selectedChildIds,
                    onToggleChild = { cid ->
                        userPickedChildren = true
                        selectedChildIds = toggleTargetChildSelection(selectedChildIds, allChildIdSet, cid)
                    },
                    onSelectAll = {
                        userPickedChildren = true
                        selectedChildIds = allChildIdSet
                    }
                )
            }

            Spacer(Modifier.height(14.dp))

            templates.forEach { tpl ->
                SelectableOptionCard(
                    title = tpl.label,
                    badge = "${tpl.startTime}–${tpl.endTime}",
                    selected = mode == DayBookingMode.CARE_TIME && matchedTemplate?.id == tpl.id,
                    warm = false,
                    onClick = {
                        userEditedForm = true
                        careStart = TimeFormatHelper.normalizeFlexibleTime(tpl.startTime, allow2400 = false) ?: tpl.startTime
                        careEnd = TimeFormatHelper.normalizeFlexibleTime(tpl.endTime, allow2400 = true) ?: tpl.endTime
                        mode = DayBookingMode.CARE_TIME
                    }
                )
                Spacer(Modifier.height(8.dp))
            }

            if (mode == DayBookingMode.CARE_TIME) {
                val isCustom = matchedTemplate == null
                ClockTimeRangePicker(
                    start = careStart,
                    end = careEnd,
                    allowOvernight = effectiveAllowOvernight,
                    headerLabel = if (isCustom) {
                        stringResource(R.string.booking_custom_time)
                    } else {
                        stringResource(R.string.booking_adjust_time)
                    },
                    highlighted = isCustom,
                    onStartChange = { userEditedForm = true; careStart = it },
                    onEndChange = { userEditedForm = true; careEnd = it }
                )
                val overnightPreview = if (careTimeValid && effectiveAllowOvernight) {
                    CalendarDomainHelper.formatOvernightPreview(listOf(day.dateFi), careStart, careEnd)
                } else null
                if (!overnightPreview.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    KaunokkiBanner(
                        text = overnightPreview,
                        containerColor = kk.accentIndigo.container,
                        contentColor = kk.accentIndigo.content,
                        borderColor = kk.accentIndigo.border,
                        textStyle = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        horizontalPadding = 10.dp,
                        verticalPadding = 7.dp
                    )
                }
                val commonOpenTimes = targetChildren.mapNotNull { it.activePlacement?.openTimes?.takeIf { ot -> ot.isNotBlank() } }.distinct()
                if (commonOpenTimes.size == 1) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.booking_daycare_open_times, commonOpenTimes.first()),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                val placementWarnings = if (careTimeValid) {
                    CalendarDomainHelper.buildPlacementWarnings(
                        targetChildren = targetChildren,
                        startTime = careStart,
                        endTime = careEnd,
                        hasWeekendDay = day.isWeekend,
                        includeWeekendsOverride = includeWeekendsOverride,
                        isMultiChildContext = showChildSelector
                    )
                } else emptyList()
                placementWarnings.forEach { warn ->
                    Spacer(Modifier.height(6.dp))
                    KaunokkiBanner(
                        text = warn,
                        containerColor = kk.warnContainer,
                        contentColor = kk.warnOnContainer,
                        borderColor = kk.warnBorder,
                        textStyle = MaterialTheme.typography.labelSmall,
                        horizontalPadding = 10.dp,
                        verticalPadding = 6.dp
                    )
                }
                val existingIntervalsForFocus = focusedEntry?.effectiveCareIntervals ?: day.effectiveCareIntervals
                if (existingIntervalsForFocus.size > 1) {
                    Spacer(Modifier.height(6.dp))
                    KaunokkiBanner(
                        text = stringResource(
                            R.string.booking_multi_interval_hint,
                            existingIntervalsForFocus.joinToString(" · ") { it.label }
                        ),
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        textStyle = MaterialTheme.typography.labelSmall,
                        horizontalPadding = 10.dp,
                        verticalPadding = 6.dp
                    )
                }
            } else {
                SelectableOptionCard(
                    title = stringResource(R.string.booking_custom_time),
                    badge = "$careStart–$careEnd",
                    selected = false,
                    warm = false,
                    onClick = { userEditedForm = true; mode = DayBookingMode.CARE_TIME }
                )
            }

            Spacer(Modifier.height(8.dp))
            SelectableOptionCard(
                title = stringResource(R.string.booking_free_day_title),
                badge = stringResource(R.string.booking_absent_badge),
                selected = mode == DayBookingMode.FREE,
                warm = true,
                onClick = { userEditedForm = true; mode = DayBookingMode.FREE }
            )

            Spacer(Modifier.height(8.dp))
            SelectableOptionCard(
                title = stringResource(R.string.day_status_sick),
                badge = stringResource(R.string.day_status_sick),
                selected = mode == DayBookingMode.SICK,
                warm = false,
                danger = true,
                onClick = { userEditedForm = true; mode = DayBookingMode.SICK }
            )

            if (onOpenMultiDay != null) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { onOpenMultiDay(if (showChildSelector) selectedChildIds else null) },
                    shape = RoundedCornerShape(KaunokkiDimens.ControlRadius),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(KaunokkiIcons.EventNote, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.booking_multi_day_button))
                }
            }

            val hasAnyEntry = if (showChildSelector && selectedEntries.isNotEmpty()) {
                selectedEntries.any { !it.isEmpty }
            } else {
                !day.isEmpty || day.childEntries.any { !it.isEmpty }
            }
            if (hasAnyEntry) {
                Spacer(Modifier.height(10.dp))
                HorizontalDivider()
                TextButton(
                    onClick = { confirmDeleteDay = true }
                ) {
                    Icon(KaunokkiIcons.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.booking_delete_day_button), color = MaterialTheme.colorScheme.error)
                }
            }

            Spacer(Modifier.height(12.dp))
            KaunokkiSheetActions(
                onCancel = onDismiss,
                confirmLabel = stringResource(R.string.booking_confirm_save),
                confirmEnabled = when (mode) {
                    DayBookingMode.FREE, DayBookingMode.SICK -> true
                    DayBookingMode.CARE_TIME -> careTimeValid
                },
                onConfirm = {
                    when (mode) {
                        DayBookingMode.FREE -> {
                            onMarkFree(effectiveTargetIds)
                            onDismiss()
                        }
                        DayBookingMode.SICK -> {
                            onMarkSick(effectiveTargetIds)
                            onDismiss()
                        }
                        DayBookingMode.CARE_TIME -> if (careTimeValid) {
                            onSaveCareTime(careStart, careEnd, effectiveTargetIds)
                            onDismiss()
                        }
                    }
                }
            )
        }
    }

    if (confirmDeleteDay) {
        val targetNames = if (showChildSelector && selectedChildIds.size < children.size) {
            children.filter { it.id in selectedChildIds }.joinToString(", ") { it.displayName }
        } else ""
        val deleteScope = if (targetNames.isNotBlank()) targetNames else formatDayStatusSubtitle(day, "", children)
        val previewTargetIds = effectiveTargetIds ?: children.map { it.id }.ifEmpty { listOfNotNull(day.primaryChildId) }
        val deletePlan = if (allDays.isNotEmpty() && previewTargetIds.isNotEmpty()) {
            CalendarDomainHelper.buildDeleteDayPlan(allDays, day, previewTargetIds)
        } else null
        val confirmText = if (deletePlan != null && deletePlan.hasLinkedMorning) {
            stringResource(
                R.string.booking_delete_overnight_confirm,
                day.weekdayShort,
                day.dayMonthShort,
                deleteScope,
                deletePlan.linkedMorningSummaries.joinToString(", ")
            )
        } else {
            stringResource(R.string.booking_delete_day_confirm, day.weekdayShort, day.dayMonthShort, deleteScope)
        }
        KaunokkiConfirmDialog(
            title = if (deletePlan?.hasLinkedMorning == true) {
                stringResource(R.string.booking_delete_overnight_title)
            } else {
                stringResource(R.string.booking_delete_day_title)
            },
            text = confirmText,
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = {
                confirmDeleteDay = false
                onDeleteDay(effectiveTargetIds)
                onDismiss()
            },
            onDismiss = { confirmDeleteDay = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LockedDayAbsentSheet(
    day: CalendarDay,
    activeChildLabel: String,
    onDismiss: () -> Unit,
    onMarkSick: (targetChildIds: List<String>?) -> Unit,
    onMarkAbsent: (targetChildIds: List<String>?) -> Unit,
    onOpenBrowser: () -> Unit,
    children: List<ChildInfo> = emptyList(),
    isAllChildrenMode: Boolean = false
) {
    val kk = LocalKaunokkiColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val showChildSelector = isAllChildrenMode && children.size > 1
    val allChildIdSet = remember(children) { children.map { it.id }.toSet() }
    var selectedChildIds by remember(day.dateIso, children, isAllChildrenMode) {
        mutableStateOf(allChildIdSet)
    }
    val selectedEntries = remember(day, selectedChildIds, showChildSelector) {
        if (showChildSelector && day.childEntries.isNotEmpty()) {
            day.childEntries.filter { it.childId in selectedChildIds }
        } else {
            day.childEntries
        }
    }
    val allSick = if (selectedEntries.isNotEmpty()) selectedEntries.all { it.isSick } else day.isSick
    val allAbsent = if (selectedEntries.isNotEmpty()) selectedEntries.all { it.isAbsent } else day.isAbsent
    val effectiveTargetIds: List<String>? = if (showChildSelector) {
        children.map { it.id }.filter { it in selectedChildIds }
    } else null

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(KaunokkiIcons.Lock, contentDescription = null, tint = kk.warnOnContainer, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.booking_locked_day_title, day.weekdayShort, day.dayMonthShort),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = formatDayStatusSubtitle(day, activeChildLabel, children),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (showChildSelector) {
                Spacer(Modifier.height(10.dp))
                ChildTargetSelectorRow(
                    children = children,
                    selectedChildIds = selectedChildIds,
                    onToggleChild = { cid ->
                        selectedChildIds = toggleTargetChildSelection(selectedChildIds, allChildIdSet, cid)
                    },
                    onSelectAll = { selectedChildIds = allChildIdSet }
                )
            }

            Spacer(Modifier.height(14.dp))
            KaunokkiBanner(
                text = stringResource(R.string.booking_locked_day_info),
                containerColor = kk.warnContainer,
                contentColor = kk.warnOnContainer,
                borderColor = kk.warnBorder,
                borderWidth = 1.dp,
                cornerRadius = KaunokkiDimens.ControlRadius,
                verticalPadding = 12.dp
            )

            Spacer(Modifier.height(14.dp))
            Button(
                onClick = {
                    onMarkSick(effectiveTargetIds)
                    onDismiss()
                },
                enabled = !allSick,
                shape = RoundedCornerShape(KaunokkiDimens.ControlRadius),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(KaunokkiIcons.Warning, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (allSick) stringResource(R.string.booking_already_sick) else stringResource(R.string.booking_mark_sick),
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    onMarkAbsent(effectiveTargetIds)
                    onDismiss()
                },
                enabled = !allAbsent,
                shape = RoundedCornerShape(KaunokkiDimens.ControlRadius),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(KaunokkiIcons.BeachAccess, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (allAbsent) stringResource(R.string.booking_already_absent) else stringResource(R.string.booking_mark_absent),
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(KaunokkiDimens.ControlRadius),
                    modifier = Modifier.weight(1f)
                ) { Text(stringResource(R.string.action_cancel)) }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenBrowser()
                    },
                    shape = RoundedCornerShape(KaunokkiDimens.ControlRadius),
                    modifier = Modifier.weight(1.2f)
                ) {
                    Icon(KaunokkiIcons.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_browser_short))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CopyPreviousWeekSheet(
    targetWeek: Int,
    targetWeekKey: String,
    activeChildLabel: String,
    isAllChildrenMode: Boolean = false,
    buildPreview: (targetWeekKey: String, sourceWeeksBack: Int, repeatWeeks: Int) -> List<CopyWeekPreviewItem>,
    onDismiss: () -> Unit,
    onConfirmCopy: (List<CopyWeekPreviewItem>) -> Unit,
    refreshKey: Any = Unit
) {
    val kk = LocalKaunokkiColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var sourceWeeksBack by remember(targetWeekKey) { mutableStateOf(1) }
    var repeatWeeks by remember(targetWeekKey) { mutableStateOf(1) }
    val preview = remember(targetWeekKey, sourceWeeksBack, repeatWeeks, refreshKey) {
        buildPreview(targetWeekKey, sourceWeeksBack, repeatWeeks)
    }
    val checkedMap = remember(targetWeekKey, sourceWeeksBack, repeatWeeks, preview) {
        val m = mutableStateMapOf<String, Boolean>()
        preview.forEach { item ->
            m[item.targetDay.dateIso] = item.willCopyCare || item.willCopyFree
        }
        m
    }
    val chosenItems = preview.filter { (it.willCopyCare || it.willCopyFree) && checkedMap[it.targetDay.dateIso] == true }
    val overwriteCount = chosenItems.count { !it.targetDay.isEmpty }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(KaunokkiIcons.ContentCopy, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (sourceWeeksBack == 1 && repeatWeeks == 1) {
                        stringResource(R.string.copy_week_title_single)
                    } else {
                        stringResource(R.string.copy_week_title_multi)
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
            val targetWeekLabel = if (repeatWeeks == 1) {
                stringResource(R.string.copy_week_target_single, targetWeek)
            } else {
                stringResource(R.string.copy_week_target_multi, targetWeek, repeatWeeks)
            }
            Text(
                text = listOfNotNull(
                    activeChildLabel.takeIf { it.isNotBlank() },
                    targetWeekLabel
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.copy_week_source_label), style = MaterialTheme.typography.labelMedium)
                listOf(1, 2, 3, 4).forEach { w ->
                    val isSel = sourceWeeksBack == w
                    FilterChip(
                        selected = isSel,
                        onClick = { sourceWeeksBack = w },
                        label = { Text(pluralStringResource(R.plurals.copy_week_weeks_ago, w, w)) },
                        colors = kaunokkiFilterChipColors(),
                        border = kaunokkiFilterChipBorder(isSel)
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.copy_week_repeat_label), style = MaterialTheme.typography.labelMedium)
                listOf(1, 2, 3, 4).forEach { r ->
                    val isSel = repeatWeeks == r
                    FilterChip(
                        selected = isSel,
                        onClick = { repeatWeeks = r },
                        label = { Text(pluralStringResource(R.plurals.copy_week_repeat_count, r, r)) },
                        colors = kaunokkiFilterChipColors(),
                        border = kaunokkiFilterChipBorder(isSel)
                    )
                }
            }

            if (isAllChildrenMode) {
                Spacer(Modifier.height(10.dp))
                KaunokkiBanner(
                    text = stringResource(R.string.copy_week_multichild_note),
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    textStyle = MaterialTheme.typography.labelSmall,
                    horizontalPadding = 10.dp,
                    verticalPadding = 7.dp
                )
            }

            if (overwriteCount > 0) {
                Spacer(Modifier.height(10.dp))
                KaunokkiBanner(
                    text = pluralStringResource(R.plurals.copy_week_overwrite_warning, overwriteCount, overwriteCount),
                    containerColor = kk.warnContainer,
                    contentColor = kk.warnOnContainer,
                    borderColor = kk.warnBorder,
                    textStyle = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    horizontalPadding = 10.dp,
                    verticalPadding = 7.dp
                )
            }

            Spacer(Modifier.height(12.dp))
            if (preview.isEmpty()) {
                val srcAgo = pluralStringResource(R.plurals.copy_week_weeks_ago, sourceWeeksBack, sourceWeeksBack)
                Text(
                    text = stringResource(R.string.copy_week_empty, srcAgo),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    preview.forEach { item ->
                        val canCopy = item.willCopyCare || item.willCopyFree
                        val isChecked = canCopy && checkedMap[item.targetDay.dateIso] == true
                        val dayPrefix = if (repeatWeeks > 1) stringResource(R.string.week_short_prefix, item.targetDay.weekNumber) else ""
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = canCopy) {
                                    checkedMap[item.targetDay.dateIso] = !isChecked
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    enabled = canCopy,
                                    onCheckedChange = { if (canCopy) checkedMap[item.targetDay.dateIso] = it }
                                )
                                Text(
                                    text = "$dayPrefix${item.targetDay.weekdayShort} ${item.targetDay.dayMonthShort}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.widthIn(min = if (repeatWeeks > 1) 96.dp else 62.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    val srcHint = if (canCopy && sourceWeeksBack > 1) {
                                        stringResource(R.string.copy_week_source_hint, item.sourceDay.dayMonthShort)
                                    } else ""
                                    Text(
                                        text = when {
                                            item.willCopyCare && item.willCopyFree && isAllChildrenMode ->
                                                stringResource(R.string.copy_week_mixed_item, srcHint)
                                            item.willCopyCare -> "${item.sourceDay.careStart}–${item.sourceDay.careEnd}$srcHint"
                                            item.willCopyFree -> stringResource(R.string.copy_week_free_item, srcHint)
                                            else -> stringResource(R.string.copy_week_skipped_item, item.skippedReason.orEmpty())
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = if (canCopy) FontWeight.SemiBold else FontWeight.Normal,
                                        color = when {
                                            item.willCopyCare -> MaterialTheme.colorScheme.primary
                                            item.willCopyFree -> kk.warnOnContainer
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                    if (canCopy && !item.targetDay.isEmpty) {
                                        Text(
                                            text = stringResource(R.string.copy_week_replaces, item.targetDay.summaryLabel),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = kk.warnOnContainer
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            KaunokkiSheetActions(
                onCancel = onDismiss,
                confirmLabel = stringResource(R.string.copy_week_confirm, chosenItems.size),
                confirmEnabled = chosenItems.isNotEmpty(),
                onConfirm = {
                    onConfirmCopy(chosenItems)
                    onDismiss()
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarkFreeBatchSheet(
    emptyDays: List<CalendarDay>,
    isRoundTheClock: Boolean,
    activeChildLabel: String,
    isAllChildrenMode: Boolean = false,
    onDismiss: () -> Unit,
    onConfirmMarkFree: (List<String>) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val hasLockWindow = remember(emptyDays, isRoundTheClock) {
        emptyDays.any { it.inLockWindow && it.canEdit && (!it.isWeekend || isRoundTheClock) }
    }
    val checkedMap = remember(emptyDays, isRoundTheClock, hasLockWindow) {
        val map = mutableStateMapOf<String, Boolean>()
        emptyDays.forEach { d ->
            val eligible = !d.isWeekend || isRoundTheClock
            map[d.dateFi] = hasLockWindow && d.inLockWindow && eligible
        }
        map
    }
    val selectedDates by remember(emptyDays, checkedMap) { derivedStateOf { emptyDays.filter { checkedMap[it.dateFi] == true }.map { it.dateFi } } }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(KaunokkiIcons.BeachAccess, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.mark_free_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            Text(
                text = listOfNotNull(
                    activeChildLabel.takeIf { it.isNotBlank() },
                    stringResource(R.string.booking_selected_days_count, selectedDates.size)
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (emptyDays.isEmpty()) {
                Text(
                    text = stringResource(R.string.mark_free_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 18.dp)
                )
            } else {
                val firstEmpty = emptyDays.first()
                val weekendTag = stringResource(R.string.tag_weekend_short)
                val lockingSoonTag = stringResource(R.string.tag_locking_soon_lower)
                Spacer(Modifier.height(10.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val fullHint = if (isAllChildrenMode) {
                        stringResource(R.string.mark_free_hint_multichild, firstEmpty.weekdayShort, firstEmpty.dayMonthShort)
                    } else {
                        stringResource(R.string.mark_free_hint, firstEmpty.weekdayShort, firstEmpty.dayMonthShort)
                    }
                    Text(
                        text = fullHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }

                if (hasLockWindow || selectedDates.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (hasLockWindow) {
                            TextButton(
                                onClick = {
                                    emptyDays.forEach { d ->
                                        checkedMap[d.dateFi] = d.inLockWindow && d.canEdit && (!d.isWeekend || isRoundTheClock)
                                    }
                                }
                            ) { Text(stringResource(R.string.calendar_pill_lock_window)) }
                        }
                        if (selectedDates.isNotEmpty()) {
                            TextButton(
                                onClick = { emptyDays.forEach { checkedMap[it.dateFi] = false } }
                            ) { Text(stringResource(R.string.action_clear_all)) }
                        }
                    }
                } else {
                    Spacer(Modifier.height(10.dp))
                }

                WeekDaySelectionList(
                    days = emptyDays,
                    checkedMap = checkedMap,
                    maxHeight = 340.dp,
                    includeWeekendsInSelectAll = isRoundTheClock,
                    dayLabel = { d ->
                        val tags = listOfNotNull(
                            if (d.isWeekend) weekendTag else null,
                            if (d.inLockWindow) lockingSoonTag else null
                        ).joinToString(", ")
                        if (tags.isBlank()) "${d.weekdayShort} ${d.dayMonthShort}" else "${d.weekdayShort} ${d.dayMonthShort} ($tags)"
                    }
                )

                Spacer(Modifier.height(14.dp))
                KaunokkiSheetActions(
                    onCancel = onDismiss,
                    confirmLabel = stringResource(R.string.mark_free_confirm, selectedDates.size),
                    confirmEnabled = selectedDates.isNotEmpty(),
                    onConfirm = {
                        onConfirmMarkFree(selectedDates)
                        onDismiss()
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MultiDayShiftSheet(
    editableDays: List<CalendarDay>,
    preselectDateFi: String,
    templates: List<ShiftTemplate>,
    activeChildLabel: String,
    allowOvernight: Boolean = false,
    onDismiss: () -> Unit,
    onConfirmSave: (datesFi: List<String>, start: String, end: String, targetChildIds: List<String>?) -> Unit,
    isAllChildrenMode: Boolean = false,
    children: List<ChildInfo> = emptyList(),
    initialSelectedChildIds: Set<String>? = null,
    selectedChildId: String = "",
    includeWeekendsOverride: Boolean = false
) {
    val kk = LocalKaunokkiColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val showChildSelector = isAllChildrenMode && children.size > 1
    val preDay = remember(editableDays, preselectDateFi) {
        editableDays.firstOrNull { it.dateFi == preselectDateFi }
    }
    val allChildIdSet = remember(children) { children.map { it.id }.toSet() }
    val weekendChildIdSet = remember(children) {
        children.filter { it.hasOpenWeekend }.map { it.id }.toSet()
    }
    val rtcChildIdSet = remember(children) {
        children.filter { it.hasRoundTheClock }.map { it.id }.toSet()
    }
    var userPickedChildren by remember(preselectDateFi, children, isAllChildrenMode, initialSelectedChildIds) {
        mutableStateOf(initialSelectedChildIds != null)
    }
    var selectedChildIds by remember(preselectDateFi, children, isAllChildrenMode, initialSelectedChildIds, preDay?.isWeekend, includeWeekendsOverride) {
        val validInitial = initialSelectedChildIds?.intersect(allChildIdSet)?.takeIf { it.isNotEmpty() }
        val weekendDefault = if (preDay?.isWeekend == true && !includeWeekendsOverride &&
            weekendChildIdSet.isNotEmpty() && weekendChildIdSet.size < allChildIdSet.size
        ) weekendChildIdSet else null
        mutableStateOf(validInitial ?: weekendDefault ?: allChildIdSet)
    }
    val targetChildren = remember(children, selectedChildIds, showChildSelector, selectedChildId) {
        when {
            showChildSelector -> children.filter { it.id in selectedChildIds }
            selectedChildId.isNotBlank() -> children.filter { it.id == selectedChildId }
            else -> children.take(1)
        }
    }
    val effectiveAllowOvernight = if (showChildSelector) {
        targetChildren.any { it.hasRoundTheClock }
    } else {
        allowOvernight
    }
    val effectiveIncludeWeekends = includeWeekendsOverride || targetChildren.any { it.hasOpenWeekend }
    val effectiveTargetIds: List<String>? = if (showChildSelector) {
        children.map { it.id }.filter { it in selectedChildIds }
    } else null
    val defaultTemplate = templates.firstOrNull()

    var careStart by remember(preselectDateFi, preDay?.careStart, defaultTemplate?.startTime) {
        mutableStateOf(
            preDay?.careStart?.let { TimeFormatHelper.normalizeFlexibleTime(it) }
                ?: defaultTemplate?.startTime?.let { TimeFormatHelper.normalizeFlexibleTime(it) }
                ?: "08:00"
        )
    }
    var careEnd by remember(preselectDateFi, preDay?.careEnd, defaultTemplate?.endTime) {
        mutableStateOf(
            preDay?.careEnd?.let { TimeFormatHelper.normalizeFlexibleTime(it) }
                ?: defaultTemplate?.endTime?.let { TimeFormatHelper.normalizeFlexibleTime(it) }
                ?: "16:00"
        )
    }

    val matchedTpl = findMatchingTemplate(templates, careStart, careEnd)
    val checkedMap = remember(editableDays, preselectDateFi) {
        val m = mutableStateMapOf<String, Boolean>()
        editableDays.forEach { d -> m[d.dateFi] = (d.dateFi == preselectDateFi) }
        m
    }
    val selectedDays by remember(editableDays, checkedMap) { derivedStateOf { editableDays.filter { checkedMap[it.dateFi] == true } } }
    val selectedDates = selectedDays.map { it.dateFi }
    val isMultiOvernight = TimeFormatHelper.isOvernightRange(careStart, careEnd)
    LaunchedEffect(isMultiOvernight) {
        if (showChildSelector && !userPickedChildren && isMultiOvernight &&
            rtcChildIdSet.isNotEmpty() && rtcChildIdSet.size < allChildIdSet.size
        ) {
            selectedChildIds = rtcChildIdSet
        }
    }
    val timeReady = TimeFormatHelper.validateCareTimeRange(careStart, careEnd, effectiveAllowOvernight) == null

    val isLandscape = rememberIsLandscape()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        val headerRow: @Composable () -> Unit = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.booking_multi_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = listOfNotNull(
                        activeChildLabel.takeIf { it.isNotBlank() },
                        stringResource(R.string.booking_selected_days_count, selectedDates.size)
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        val controlsContent: @Composable () -> Unit = {

            if (templates.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    templates.forEach { tpl ->
                        val isSel = matchedTpl?.id == tpl.id
                        FilterChip(
                            selected = isSel,
                            onClick = {
                                careStart = TimeFormatHelper.normalizeFlexibleTime(tpl.startTime) ?: tpl.startTime
                                careEnd = TimeFormatHelper.normalizeFlexibleTime(tpl.endTime) ?: tpl.endTime
                            },
                            label = { Text("${tpl.label} (${tpl.startTime}–${tpl.endTime})") },
                            colors = kaunokkiFilterChipColors(),
                            border = kaunokkiFilterChipBorder(isSel)
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
            ClockTimeRangePicker(
                start = careStart,
                end = careEnd,
                allowOvernight = effectiveAllowOvernight,
                headerLabel = if (matchedTpl == null) {
                    stringResource(R.string.booking_custom_time)
                } else {
                    stringResource(R.string.booking_adjust_time)
                },
                highlighted = matchedTpl == null,
                onStartChange = { careStart = it },
                onEndChange = { careEnd = it }
            )
            val multiOvernightPreview = if (timeReady && effectiveAllowOvernight && selectedDates.isNotEmpty()) {
                CalendarDomainHelper.formatOvernightPreview(selectedDates, careStart, careEnd, 0)
            } else null
            if (!multiOvernightPreview.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                KaunokkiBanner(
                    text = multiOvernightPreview,
                    containerColor = kk.accentIndigo.container,
                    contentColor = kk.accentIndigo.content,
                    borderColor = kk.accentIndigo.border,
                    textStyle = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    horizontalPadding = 10.dp,
                    verticalPadding = 6.dp
                )
            }

            if (showChildSelector) {
                Spacer(Modifier.height(6.dp))
                ChildTargetSelectorRow(
                    children = children,
                    selectedChildIds = selectedChildIds,
                    onToggleChild = { cid ->
                        userPickedChildren = true
                        selectedChildIds = toggleTargetChildSelection(selectedChildIds, allChildIdSet, cid)
                    },
                    onSelectAll = {
                        userPickedChildren = true
                        selectedChildIds = allChildIdSet
                    }
                )
                Spacer(Modifier.height(6.dp))
                val overwriteNotice = if (selectedChildIds.size >= children.size) {
                    stringResource(R.string.booking_multi_children_overwrite_all)
                } else {
                    val pickedNames = children.filter { it.id in selectedChildIds }.joinToString(", ") { it.displayName }
                    stringResource(R.string.booking_multi_children_overwrite_selected, pickedNames)
                }
                KaunokkiBanner(
                    text = overwriteNotice,
                    containerColor = kk.warnContainer,
                    contentColor = kk.warnOnContainer,
                    borderColor = kk.warnBorder,
                    textStyle = MaterialTheme.typography.labelSmall,
                    horizontalPadding = 10.dp,
                    verticalPadding = 6.dp
                )
            }

            val multiPlacementWarnings = if (timeReady) {
                CalendarDomainHelper.buildPlacementWarnings(
                    targetChildren = targetChildren,
                    startTime = careStart,
                    endTime = careEnd,
                    hasWeekendDay = selectedDays.any { it.isWeekend },
                    includeWeekendsOverride = includeWeekendsOverride,
                    isMultiChildContext = showChildSelector
                )
            } else emptyList()
            multiPlacementWarnings.forEach { warn ->
                Spacer(Modifier.height(6.dp))
                KaunokkiBanner(
                    text = warn,
                    containerColor = kk.warnContainer,
                    contentColor = kk.warnOnContainer,
                    borderColor = kk.warnBorder,
                    textStyle = MaterialTheme.typography.labelSmall,
                    horizontalPadding = 10.dp,
                    verticalPadding = 6.dp
                )
            }

        }
        val daysList: @Composable (Modifier) -> Unit = { listMod ->
            WeekDaySelectionList(
                days = editableDays,
                checkedMap = checkedMap,
                focusDateFi = preselectDateFi,
                includeWeekendsInSelectAll = effectiveIncludeWeekends,
                modifier = listMod,
                dayLabel = { d ->
                    val status = if (isAllChildrenMode && d.childEntries.size > 1) {
                        d.childEntries.joinToString(", ") { ce ->
                            val name = children.firstOrNull { it.id == ce.childId }?.displayName ?: ""
                            if (name.isNotBlank()) "$name: ${ce.summaryLabel}" else ce.summaryLabel
                        }
                    } else {
                        d.summaryLabel
                    }
                    "${d.weekdayShort} ${d.dayMonthShort}  [$status]"
                }
            )
        }
        val actionsBar: @Composable () -> Unit = {
            KaunokkiSheetActions(
                onCancel = onDismiss,
                confirmLabel = stringResource(R.string.booking_multi_save_confirm, selectedDates.size),
                confirmEnabled = selectedDates.isNotEmpty() && timeReady,
                onConfirm = {
                    if (timeReady) {
                        onConfirmSave(selectedDates, careStart, careEnd, effectiveTargetIds)
                        onDismiss()
                    }
                }
            )
        }

        if (isLandscape) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.94f)
                    .padding(horizontal = 16.dp)
                    .navigationBarsPadding()
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.52f)
                        .fillMaxHeight()
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                    ) {
                        headerRow()
                        controlsContent()
                    }
                    Spacer(Modifier.height(8.dp))
                    actionsBar()
                }
                VerticalDivider(thickness = 0.8.dp, color = kk.subtleBorder)
                Column(
                    modifier = Modifier
                        .weight(0.48f)
                        .fillMaxHeight()
                ) {
                    Text(
                        text = stringResource(R.string.booking_multi_select_days, selectedDates.size),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(6.dp))
                    daysList(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.92f)
                    .padding(horizontal = 18.dp)
                    .navigationBarsPadding()
                    .padding(bottom = 14.dp)
            ) {
                headerRow()
                controlsContent()
                Spacer(Modifier.height(8.dp))
                daysList(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
                Spacer(Modifier.height(10.dp))
                actionsBar()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemplateEditorSheet(
    existing: ShiftTemplate?,
    allowOvernight: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (id: String?, label: String, start: String, end: String) -> Unit,
    onDelete: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var label by remember(existing?.id) { mutableStateOf(existing?.label ?: "") }
    var start by remember(existing?.id) { mutableStateOf(existing?.startTime ?: "08:00") }
    var end by remember(existing?.id) { mutableStateOf(existing?.endTime ?: "16:00") }
    var confirmDelete by remember { mutableStateOf(false) }
    val valid = TimeFormatHelper.validateCareTimeRange(start, end, allowOvernight) == null

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 20.dp)
        ) {
            Text(
                text = if (existing == null) stringResource(R.string.template_new_title) else stringResource(R.string.template_edit_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(R.string.template_pick_clock_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            val focusManager = LocalFocusManager.current
            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text(stringResource(R.string.template_name_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            ClockTimeRangePicker(
                start = start,
                end = end,
                allowOvernight = allowOvernight,
                onStartChange = { start = it },
                onEndChange = { end = it }
            )

            if (existing != null) {
                Spacer(Modifier.height(10.dp))
                HorizontalDivider()
                TextButton(onClick = { confirmDelete = true }) {
                    Icon(KaunokkiIcons.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.template_delete_button), color = MaterialTheme.colorScheme.error)
                }
            }

            Spacer(Modifier.height(12.dp))
            KaunokkiSheetActions(
                onCancel = onDismiss,
                confirmLabel = stringResource(R.string.action_save),
                confirmEnabled = valid,
                onConfirm = {
                    if (valid) {
                        onSave(existing?.id, label.trim(), start, end)
                        onDismiss()
                    }
                }
            )
        }
    }

    if (confirmDelete && existing != null) {
        KaunokkiConfirmDialog(
            title = stringResource(R.string.template_delete_dialog_title),
            text = stringResource(R.string.template_delete_dialog_text, existing.label, existing.startTime, existing.endTime),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = {
                confirmDelete = false
                onDelete(existing.id)
                onDismiss()
            },
            onDismiss = { confirmDelete = false }
        )
    }
}

@Composable
private fun ClockTimeRangePicker(
    start: String,
    end: String,
    allowOvernight: Boolean = false,
    headerLabel: String? = null,
    highlighted: Boolean = false,
    onStartChange: (String) -> Unit,
    onEndChange: (String) -> Unit
) {
    val kk = LocalKaunokkiColors.current
    var pickingField by remember { mutableStateOf<String?>(null) }
    val validationError = TimeFormatHelper.validateCareTimeRange(start, end, allowOvernight)
    val durationMins = if (validationError == null) {
        TimeFormatHelper.computeIntervalMinutes(start, end)
    } else 0
    val isOvernight = TimeFormatHelper.isOvernightRange(start, end)

    val containerBg = when {
        validationError != null -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
        highlighted -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.50f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.50f)
    }
    val containerBorder = when {
        validationError != null -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.error)
        highlighted -> BorderStroke(1.4.dp, MaterialTheme.colorScheme.primary)
        else -> BorderStroke(1.dp, kk.subtleBorder)
    }

    Surface(
        color = containerBg,
        shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
        border = containerBorder,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (highlighted) {
                        Icon(
                            imageVector = KaunokkiIcons.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text = headerLabel ?: stringResource(R.string.time_range_default_header),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (validationError == null && durationMins > 0) {
                    val durText = TimeFormatHelper.formatHoursMinutes(durationMins)
                    Text(
                        text = if (isOvernight) stringResource(R.string.time_range_overnight_duration, durText) else durText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ClockTimeColumn(
                    label = stringResource(R.string.time_range_start),
                    value = start,
                    borderColor = if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else kk.subtleBorder,
                    onPickClock = { pickingField = "start" },
                    onStepMinutes = { delta -> onStartChange(shiftTimeByMinutes(start, delta, 8 * 60, wrapMidnight = allowOvernight, allow2400 = false)) },
                    modifier = Modifier.weight(1f)
                )
                ClockTimeColumn(
                    label = stringResource(R.string.time_range_end),
                    value = end,
                    borderColor = if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else kk.subtleBorder,
                    onPickClock = { pickingField = "end" },
                    onStepMinutes = { delta -> onEndChange(shiftTimeByMinutes(end, delta, 16 * 60, wrapMidnight = allowOvernight, allow2400 = allowOvernight)) },
                    modifier = Modifier.weight(1f)
                )
            }

            if (validationError != null) {
                Text(
                    text = validationError,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }

    pickingField?.let { field ->
        val isStart = field == "start"
        val currentVal = if (isStart) start else end
        val defaultHour = if (isStart) 8 else 16
        val rawMins = TimeFormatHelper.timeToMinutes(currentVal, allow2400 = !isStart) ?: (defaultHour * 60)
        val dialogMins = if (rawMins >= 1440) 0 else rawMins
        KaunokkiTimePickerDialog(
            title = if (isStart) stringResource(R.string.time_picker_select_start) else stringResource(R.string.time_picker_select_end),
            initialHour = dialogMins / 60,
            initialMinute = dialogMins % 60,
            onDismiss = { pickingField = null },
            onConfirm = { h, m ->
                val startMins = TimeFormatHelper.timeToMinutes(start, allow2400 = false) ?: 0
                val formatted = if (!isStart && h == 0 && m == 0 && allowOvernight && startMins > 0) {
                    TimeFormatHelper.DAY_END_API_TIME
                } else {
                    String.format(Locale.US, "%02d:%02d", h, m)
                }
                if (isStart) onStartChange(formatted) else onEndChange(formatted)
                pickingField = null
            }
        )
    }
}

@Composable
private fun ClockTimeColumn(
    label: String,
    value: String,
    borderColor: Color,
    onPickClock: () -> Unit,
    onStepMinutes: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val kk = LocalKaunokkiColors.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Surface(
            onClick = onPickClock,
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(KaunokkiDimens.GridCellRadius),
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = KaunokkiIcons.Clock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            TimeStepChip(
                text = "−15",
                borderColor = kk.subtleBorder,
                onClick = { onStepMinutes(-15) },
                modifier = Modifier.weight(1f)
            )
            TimeStepChip(
                text = "+15",
                borderColor = kk.subtleBorder,
                onClick = { onStepMinutes(15) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun TimeStepChip(
    text: String,
    borderColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        shape = RoundedCornerShape(KaunokkiDimens.ChipRadius),
        border = BorderStroke(0.8.dp, borderColor),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 7.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun WeekDaySelectionList(
    days: List<CalendarDay>,
    checkedMap: SnapshotStateMap<String, Boolean>,
    maxHeight: Dp = 360.dp,
    focusDateFi: String? = null,
    includeWeekendsInSelectAll: Boolean = true,
    modifier: Modifier = Modifier,
    dayLabel: (CalendarDay) -> String
) {
    val weekEntries = remember(days) {
        days.groupBy { TimeFormatHelper.isoWeekKey(it.dateIso, it.weekNumber) }.toList()
    }
    val targetWeekIdx = remember(weekEntries, focusDateFi) {
        if (focusDateFi.isNullOrBlank()) -1
        else weekEntries.indexOfFirst { (_, wDays) -> wDays.any { it.dateFi == focusDateFi } }
    }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = targetWeekIdx.coerceAtLeast(0)
    )

    LaunchedEffect(focusDateFi, weekEntries.size) {
        if (targetWeekIdx >= 0 && targetWeekIdx < weekEntries.size) {
            listState.scrollToItem(targetWeekIdx)
        }
    }

    val listModifier = if (modifier != Modifier) {
        modifier
    } else {
        Modifier
            .fillMaxWidth()
            .heightIn(max = maxHeight)
    }

    LazyColumn(
        state = listState,
        modifier = listModifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(weekEntries, key = { idx, pair -> "${idx}_${pair.first}" }) { _, (_, wDays) ->
            val wNum = wDays.firstOrNull()?.weekNumber ?: 0
            val hasWeekends = wDays.any { it.isWeekend }
            val selectableForAll = if (includeWeekendsInSelectAll) {
                wDays
            } else {
                wDays.filter { !it.isWeekend }.ifEmpty { wDays }
            }
            val allSelected = selectableForAll.all { checkedMap[it.dateFi] == true }
            val selectLabel = if (!includeWeekendsInSelectAll && hasWeekends) {
                stringResource(R.string.action_select_weekdays)
            } else {
                stringResource(R.string.action_select_all)
            }
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(KaunokkiDimens.ControlRadius),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.week_number_label, wNum),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        TextButton(
                            onClick = {
                                if (allSelected) {
                                    wDays.forEach { checkedMap[it.dateFi] = false }
                                } else {
                                    selectableForAll.forEach { checkedMap[it.dateFi] = true }
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Text(if (allSelected) stringResource(R.string.action_clear) else selectLabel, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    wDays.forEach { d ->
                        val isPreselected = !focusDateFi.isNullOrBlank() && d.dateFi == focusDateFi
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp)
                                .clickable { checkedMap[d.dateFi] = !(checkedMap[d.dateFi] ?: false) }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checkedMap[d.dateFi] == true,
                                onCheckedChange = { checkedMap[d.dateFi] = it },
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = dayLabel(d),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isPreselected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isPreselected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectableOptionCard(
    title: String,
    badge: String,
    selected: Boolean,
    warm: Boolean,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    val kk = LocalKaunokkiColors.current
    val bg = when {
        selected && danger -> MaterialTheme.colorScheme.errorContainer
        selected && warm -> kk.warnContainer
        selected -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    }
    val stroke = when {
        selected && danger -> BorderStroke(1.8.dp, MaterialTheme.colorScheme.error)
        selected && warm -> BorderStroke(1.8.dp, kk.warnBorder)
        selected -> BorderStroke(1.8.dp, MaterialTheme.colorScheme.primary)
        else -> BorderStroke(1.dp, kk.subtleBorder)
    }
    val pillBg = when {
        danger -> MaterialTheme.colorScheme.errorContainer
        warm -> kk.warnContainer
        else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
    }
    val pillFg = when {
        danger -> MaterialTheme.colorScheme.onErrorContainer
        warm -> kk.warnOnContainer
        else -> MaterialTheme.colorScheme.primary
    }

    Surface(
        onClick = onClick,
        color = bg,
        shape = RoundedCornerShape(KaunokkiDimens.ControlRadius),
        border = stroke,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selected) {
                Icon(KaunokkiIcons.Check, contentDescription = null, tint = pillFg, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = when {
                    danger -> MaterialTheme.colorScheme.onErrorContainer
                    warm -> kk.warnOnContainer
                    else -> MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.weight(1f)
            )
            KaunokkiBadge(
                text = badge,
                containerColor = pillBg,
                contentColor = pillFg,
                textStyle = MaterialTheme.typography.labelMedium,
                horizontalPadding = 10.dp,
                verticalPadding = 4.dp
            )
        }
    }
}
