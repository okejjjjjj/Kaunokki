package fi.kaunokki.v2.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import fi.kaunokki.v2.data.CalendarDay
import fi.kaunokki.v2.data.CareTimeInterval
import fi.kaunokki.v2.data.ChildDayEntry
import fi.kaunokki.v2.data.ChildInfo
import fi.kaunokki.v2.data.DayMealMenu
import fi.kaunokki.v2.data.TimeFormatHelper
import fi.kaunokki.v2.ui.theme.AccentPalette
import fi.kaunokki.v2.ui.theme.KaunokkiBadge
import fi.kaunokki.v2.ui.theme.KaunokkiCard
import fi.kaunokki.v2.ui.theme.KaunokkiDimens
import fi.kaunokki.v2.ui.theme.drawDiagonalHatch
import fi.kaunokki.v2.ui.theme.KaunokkiIcons
import fi.kaunokki.v2.ui.theme.LocalKaunokkiColors
import fi.kaunokki.v2.ui.theme.resolveChildPalette
import java.time.LocalDate
import kotlin.math.abs
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.unit.sp
import fi.kaunokki.v2.data.DiffBarSegment
import fi.kaunokki.v2.data.DiffSegmentKind
import androidx.compose.ui.res.stringResource
import fi.kaunokki.v2.R

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun CalendarDayCard(
    day: CalendarDay,
    todayIso: String = LocalDate.now().toString(),
    isToday: Boolean,
    isInteractive: Boolean,
    childBadge: String?,
    children: List<ChildInfo>,
    childPalettes: List<AccentPalette>,
    showAllChildren: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    dayMealMenu: DayMealMenu? = null,
    onMealMenuClick: ((DayMealMenu) -> Unit)? = null,
    missingMealNotice: MissingMealNotice? = null
) {
    val kk = LocalKaunokkiColors.current

    val leftBg = when {
        !day.canEdit -> kk.lockedDayTint
        day.isWeekend -> kk.weekendDayTint
        else -> kk.openDayTint
    }

    val multiEntries = if (showAllChildren && day.childEntries.size > 1) day.childEntries else null
    val baseAccentStripe = when {
        (multiEntries?.any { it.isSick } ?: day.isSick) -> MaterialTheme.colorScheme.error
        (multiEntries?.any { it.isAbsent } ?: day.isAbsent) -> kk.warnOnContainer.copy(alpha = 0.85f)
        (multiEntries?.any { it.hasCareTime } ?: day.hasCareTime) -> kk.careBarFill
        (multiEntries?.any { it.isCompDay } ?: day.isCompDay) -> kk.compDayOnContainer
        else -> Color.Transparent
    }
    val accentStripeColor = when {
        baseAccentStripe == Color.Transparent -> Color.Transparent
        !day.canEdit -> baseAccentStripe.copy(alpha = if (kk.isDark) 0.65f else 0.80f)
        else -> baseAccentStripe
    }

    val weekdayColor = when {
        isToday -> MaterialTheme.colorScheme.primary
        !day.canEdit -> MaterialTheme.colorScheme.onSurfaceVariant
        day.isWeekend -> kk.weekendAccentText
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val durationMinutes = if (day.reservedMinutes > 0) {
        day.reservedMinutes
    } else {
        day.effectiveCareIntervals.sumOf { it.durationMinutes }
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
        else -> 1.dp
    }
    val density = LocalDensity.current
    val defaultDateColWidthPx = remember(density) { with(density) { 74.dp.toPx() } }
    var dateColWidthPx by remember(day.dateIso) { mutableFloatStateOf(defaultDateColWidthPx) }

    KaunokkiCard(
        containerColor = cardContainerColor,
        gradientColors = cardGradient,
        borderColor = cardBorderColor,
        borderWidth = cardBorderWidth,
        modifier = Modifier
            .clip(RoundedCornerShape(KaunokkiDimens.CardRadius))
            .combinedClickable(
                enabled = isInteractive,
                onClick = onTap,
                onLongClick = onLongPress
            )
    ) {
        // Single-pass drawBehind avoids double measurement inside LazyColumn
        val isPastDay = !isToday && day.dateIso < todayIso
        val useLockedStyle = !day.canEdit || isToday
        val pastHatchColor = kk.pastHatch
        val lockHatchColor = kk.lockHatch
        val lockWatermarkColor = kk.lockWatermark
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val stripePx = 3.5.dp.toPx()
                    val isRtl = layoutDirection == LayoutDirection.Rtl
                    val stripeX = if (isRtl) size.width - stripePx else 0f

                    // Menneessä päivässä yhtenäinen pohja + viivoitus koko korttiin
                    if (isPastDay) {
                        drawRect(
                            color = leftBg,
                            topLeft = Offset(0f, 0f),
                            size = Size(size.width, size.height)
                        )
                        drawDiagonalHatch(
                            color = pastHatchColor,
                            stepPx = 15.dp.toPx(),
                            strokeWidthPx = 1.6.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }

                    // Vasen korostusraita jatkuu katkeamatta ylärivin ja ruokalistaraidan yli
                    if (accentStripeColor != Color.Transparent) {
                        drawRect(
                            color = accentStripeColor,
                            topLeft = Offset(stripeX, 0f),
                            size = Size(stripePx, size.height)
                        )
                    }
                }
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Yläosa: lukitun/tämän päivän vasen sävy + vinoviivoitus rajataan tähän,
                // jolloin alapuolinen ruokalistaraita jatkuu puhtaana kortin omalla taustavärillä.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .drawBehind {
                            if (!isPastDay && useLockedStyle) {
                                val stripePx = 3.5.dp.toPx()
                                val dateColPx = dateColWidthPx
                                val isRtl = layoutDirection == LayoutDirection.Rtl
                                val colX = if (isRtl) (size.width - stripePx - dateColPx).coerceAtLeast(0f) else stripePx
                                val colEndX = (colX + dateColPx).coerceAtMost(size.width)

                                val fadeSpanPx = 28.dp.toPx()
                                val softInsetPx = 4.dp.toPx()
                                if (!isRtl) {
                                    val fadeEndX = (colEndX + fadeSpanPx).coerceAtMost(size.width)
                                    val span = (fadeEndX - colX).coerceAtLeast(1f)
                                    val solidEndFrac = ((colEndX - softInsetPx - colX) / span).coerceIn(0f, 1f)
                                    drawRect(
                                        brush = Brush.horizontalGradient(
                                            0f to leftBg,
                                            solidEndFrac to leftBg,
                                            1f to leftBg.copy(alpha = 0f),
                                            startX = colX,
                                            endX = fadeEndX
                                        ),
                                        topLeft = Offset(colX, 0f),
                                        size = Size(fadeEndX - colX, size.height)
                                    )
                                } else {
                                    val fadeStartX = (colX - fadeSpanPx).coerceAtLeast(0f)
                                    val span = (colEndX - fadeStartX).coerceAtLeast(1f)
                                    val solidStartFrac = ((colX + softInsetPx - fadeStartX) / span).coerceIn(0f, 1f)
                                    drawRect(
                                        brush = Brush.horizontalGradient(
                                            0f to leftBg.copy(alpha = 0f),
                                            solidStartFrac to leftBg,
                                            1f to leftBg,
                                            startX = fadeStartX,
                                            endX = colEndX
                                        ),
                                        topLeft = Offset(fadeStartX, 0f),
                                        size = Size(colEndX - fadeStartX, size.height)
                                    )
                                }

                                val hatchFadePx = 26.dp.toPx()
                                val hatchStartX = if (!isRtl) colX else (colX - hatchFadePx).coerceAtLeast(0f)
                                val hatchEndX = if (!isRtl) (colEndX + hatchFadePx).coerceAtMost(size.width) else colEndX
                                val hSpan = (hatchEndX - hatchStartX).coerceAtLeast(1f)
                                val hatchBrush = if (!isRtl) {
                                    val solidEndFrac = ((colEndX - softInsetPx - hatchStartX) / hSpan).coerceIn(0f, 1f)
                                    Brush.horizontalGradient(
                                        0f to lockHatchColor,
                                        solidEndFrac to lockHatchColor,
                                        1f to lockHatchColor.copy(alpha = 0f),
                                        startX = hatchStartX,
                                        endX = hatchEndX
                                    )
                                } else {
                                    val solidStartFrac = ((colX + softInsetPx - hatchStartX) / hSpan).coerceIn(0f, 1f)
                                    Brush.horizontalGradient(
                                        0f to lockHatchColor.copy(alpha = 0f),
                                        solidStartFrac to lockHatchColor,
                                        1f to lockHatchColor,
                                        startX = hatchStartX,
                                        endX = hatchEndX
                                    )
                                }
                                drawDiagonalHatch(
                                    brush = hatchBrush,
                                    stepPx = 11.dp.toPx(),
                                    strokeWidthPx = 1.5.dp.toPx(),
                                    startX = hatchStartX,
                                    endX = hatchEndX,
                                    cap = StrokeCap.Round
                                )
                            }
                        }
                ) {
                    if (!day.canEdit) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .padding(end = 14.dp),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            Icon(
                                imageVector = KaunokkiIcons.Lock,
                                contentDescription = null,
                                tint = lockWatermarkColor,
                                modifier = Modifier.size(48.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Spacer(Modifier.width(3.5.dp))

                        Column(
                            modifier = Modifier
                                .widthIn(min = 74.dp)
                                .onSizeChanged { dateColWidthPx = it.width.toFloat() }
                                .padding(vertical = 7.dp, horizontal = 5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
                        ) {
                            Text(
                                text = day.dayMonthShort,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (day.canEdit) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = day.weekdayShort,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isToday || day.isWeekend) FontWeight.Bold else FontWeight.Medium,
                                color = weekdayColor
                            )
                            if (day.onVacation) {
                                KaunokkiBadge(
                                    text = stringResource(R.string.day_vacation_short),
                                    containerColor = kk.vacationContainer,
                                    contentColor = kk.vacationOnContainer,
                                    textStyle = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 10.sp),
                                    cornerRadius = 5.dp,
                                    horizontalPadding = 5.dp,
                                    verticalPadding = 1.dp
                                )
                            }
                            if (isToday) {
                                KaunokkiBadge(
                                    text = stringResource(R.string.day_today_badge),
                                    containerColor = kk.accentTeal.container,
                                    contentColor = kk.accentTeal.content,
                                    borderColor = kk.accentTeal.border,
                                    textStyle = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 10.sp),
                                    cornerRadius = 5.dp,
                                    horizontalPadding = 5.dp,
                                    verticalPadding = 1.dp
                                )
                            }
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val multiChildMode = showAllChildren && day.childEntries.size > 1
                            val showChildBadge = !multiChildMode && !childBadge.isNullOrBlank() && (day.hasCareTime || day.isSick || day.isAbsent || day.isCompDay)
                            val mergeStatusWithBadges = !multiChildMode && (day.isSick || day.isAbsent || (!day.hasCareTime && day.isCompDay))
                            val renderMetaBadges: @Composable () -> Unit = {
                                if (day.holidayName != null) {
                                    KaunokkiBadge(
                                        text = day.holidayName,
                                        containerColor = kk.holidayContainer,
                                        contentColor = kk.holidayOnContainer,
                                        cornerRadius = KaunokkiDimens.ChipRadius,
                                        horizontalPadding = 7.dp,
                                        verticalPadding = 2.dp
                                    )
                                }
                                val badgeText = childBadge
                                if (showChildBadge && !badgeText.isNullOrBlank()) {
                                    KaunokkiBadge(
                                        text = badgeText,
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = FontWeight.Normal,
                                        horizontalPadding = 7.dp,
                                        verticalPadding = 2.dp
                                    )
                                }
                            }
                            if (!mergeStatusWithBadges && (day.holidayName != null || showChildBadge)) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    renderMetaBadges()
                                }
                            }

                if (multiChildMode) {
                    if (day.childEntries.size == 2) {
                        val entry0 = day.childEntries[0]
                        val entry1 = day.childEntries[1]
                        val name0 = children.firstOrNull { it.id == entry0.childId }?.displayName ?: stringResource(R.string.label_child_numbered, 1)
                        val name1 = children.firstOrNull { it.id == entry1.childId }?.displayName ?: stringResource(R.string.label_child_numbered, 2)
                        val pal0 = resolveChildPalette(entry0.childId, 0, children, childPalettes)
                        val pal1 = resolveChildPalette(entry1.childId, 1, children, childPalettes)

                        val ivs0 = entry0.effectiveCareIntervals
                        val ivs1 = entry1.effectiveCareIntervals
                        val showBar0 = !entry0.isSick && !entry0.isAbsent && ivs0.isNotEmpty()
                        val showBar1 = !entry1.isSick && !entry1.isAbsent && ivs1.isNotEmpty()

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
                                        topIntervals = ivs0,
                                        topPalette = pal0,
                                        bottomIntervals = ivs1,
                                        bottomPalette = pal1,
                                        muted = !day.canEdit,
                                        topActualIn = entry0.actualIn,
                                        topActualOut = entry0.actualOut,
                                        bottomActualIn = entry1.actualIn,
                                        bottomActualOut = entry1.actualOut
                                    )
                                }
                                showBar0 -> {
                                    CareTimeTimelineBar(
                                        intervals = ivs0,
                                        muted = !day.canEdit,
                                        palette = pal0,
                                        actualIn = entry0.actualIn,
                                        actualOut = entry0.actualOut
                                    )
                                }
                                showBar1 -> {
                                    CareTimeTimelineBar(
                                        intervals = ivs1,
                                        muted = !day.canEdit,
                                        palette = pal1,
                                        actualIn = entry1.actualIn,
                                        actualOut = entry1.actualOut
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
                        val forceFullDay3 = day.childEntries.any { ce ->
                            !ce.isSick && !ce.isAbsent && ce.hasCareTime &&
                                !TimeFormatHelper.areIntervalsDaytime(ce.effectiveCareIntervals)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            day.childEntries.forEachIndexed { idx, entry ->
                                if (idx > 0) {
                                    HorizontalDivider(color = kk.subtleBorder.copy(alpha = 0.6f))
                                }
                                val childName = children.firstOrNull { it.id == entry.childId }?.displayName ?: stringResource(R.string.label_child_numbered, idx + 1)
                                val palette = resolveChildPalette(entry.childId, idx, children, childPalettes)
                                MultiChildDayEntryRow(
                                    childName = childName,
                                    palette = palette,
                                    entry = entry,
                                    canEdit = day.canEdit,
                                    showTimelineBar = true,
                                    forceFullDayWindow = forceFullDay3
                                )
                            }
                        }
                    }
                } else when {
                    day.isSick -> {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            KaunokkiBadge(
                                text = stringResource(R.string.day_status_sick),
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                textStyle = MaterialTheme.typography.labelMedium,
                                horizontalPadding = 11.dp,
                                verticalPadding = 3.dp
                            )
                            renderMetaBadges()
                        }
                        if (day.hasCareTime) {
                            Text(
                                text = stringResource(R.string.day_original_reservation, day.careStart.orEmpty(), day.careEnd.orEmpty()),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    day.isAbsent -> {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            KaunokkiBadge(
                                text = stringResource(R.string.day_status_absent_free),
                                containerColor = kk.warnContainer,
                                contentColor = kk.warnOnContainer,
                                borderColor = kk.warnBorder,
                                borderWidth = 0.9.dp,
                                leadingIcon = KaunokkiIcons.BeachAccess,
                                textStyle = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                horizontalPadding = 10.dp,
                                verticalPadding = 3.dp
                            )
                            renderMetaBadges()
                        }
                        if (day.hasCareTime) {
                            Text(
                                text = stringResource(R.string.day_original_reservation, day.careStart.orEmpty(), day.careEnd.orEmpty()),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    day.hasCareTime -> {
                        val dayIvs = day.effectiveCareIntervals
                        val hasActual = !day.actualIn.isNullOrBlank() || !day.actualOut.isNullOrBlank()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = KaunokkiIcons.Clock,
                                    contentDescription = null,
                                    tint = if (day.canEdit) kk.accentTeal.content else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                if (dayIvs.size <= 1) {
                                    Text(
                                        text = "${day.careStart}–${day.careEnd}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                        dayIvs.forEach { iv ->
                                            Text(
                                                text = "${iv.start}–${iv.end}",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                            if (durationMinutes > 0) {
                                Spacer(Modifier.width(6.dp))
                                KaunokkiBadge(
                                    text = TimeFormatHelper.formatHoursMinutes(durationMinutes),
                                    containerColor = kk.accentTeal.container,
                                    contentColor = kk.accentTeal.content,
                                    borderColor = kk.accentTeal.border,
                                    verticalPadding = 2.dp
                                )
                            }
                        }
                        if (dayIvs.isNotEmpty() && !hasActual) {
                            CareTimeTimelineBar(
                                intervals = dayIvs,
                                muted = !day.canEdit,
                                barHeight = 6.dp
                            )
                        } else if (dayIvs.isNotEmpty()) {
                            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                val showFullRange = maxWidth >= 255.dp
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    CareTimeTimelineBar(
                                        intervals = dayIvs,
                                        muted = !day.canEdit,
                                        barHeight = 7.dp,
                                        actualIn = day.actualIn,
                                        actualOut = day.actualOut,
                                        modifier = Modifier.weight(1f)
                                    )
                                    ActualCompactBadge(
                                        actualIn = day.actualIn,
                                        actualOut = day.actualOut,
                                        actualMinutes = day.actualMinutes,
                                        reservedMinutes = durationMinutes,
                                        showTimeRange = showFullRange
                                    )
                                }
                            }
                        } else if (hasActual) {
                            ActualCompactBadge(
                                actualIn = day.actualIn,
                                actualOut = day.actualOut,
                                actualMinutes = day.actualMinutes,
                                reservedMinutes = durationMinutes,
                                showTimeRange = true
                            )
                        }
                    }
                    day.isCompDay -> {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            renderMetaBadges()
                            KaunokkiBadge(
                                text = stringResource(R.string.day_status_comp_day),
                                containerColor = kk.compDayContainer,
                                contentColor = kk.compDayOnContainer,
                                textStyle = MaterialTheme.typography.labelMedium,
                                horizontalPadding = 11.dp,
                                verticalPadding = 3.dp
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
                                text = stringResource(R.string.day_status_empty_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    else -> {
                        Text(
                            text = if (day.actualIn != null || day.actualOut != null) {
                                stringResource(R.string.day_actual_range, day.actualIn ?: "?", day.actualOut ?: "?")
                            } else {
                                stringResource(R.string.day_status_no_care_time)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                        }
                    }
                }
                if (dayMealMenu != null && onMealMenuClick != null) {
                    val activeMealIntervals = remember(day.childEntries, day.hasCareTime, day.isSick, day.isAbsent, day.effectiveCareIntervals) {
                        if (day.childEntries.isNotEmpty()) {
                            day.childEntries
                                .filter { it.hasCareTime && !it.isSick && !it.isAbsent }
                                .flatMap { it.effectiveCareIntervals }
                        } else if (day.hasCareTime && !day.isSick && !day.isAbsent) {
                            day.effectiveCareIntervals
                        } else {
                            emptyList()
                        }
                    }
                    CalendarDayMealStrip(
                        mealMenu = dayMealMenu,
                        careIntervals = activeMealIntervals,
                        onClick = { onMealMenuClick(dayMealMenu) },
                        modifier = Modifier.padding(start = 3.5.dp),
                        containerColor = if (isPastDay) leftBg else MaterialTheme.colorScheme.surface.copy(alpha = if (kk.isDark) 0.24f else 0.40f),
                        compactFullWidth = true
                    )
                } else if (missingMealNotice != null) {
                    CalendarDayMissingMealStrip(
                        notice = missingMealNotice,
                        modifier = Modifier.padding(start = 3.5.dp),
                        containerColor = if (isPastDay) leftBg else MaterialTheme.colorScheme.surface.copy(alpha = if (kk.isDark) 0.24f else 0.40f)
                    )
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
    showTimelineBar: Boolean = true,
    forceFullDayWindow: Boolean = false
) {
    val kk = LocalKaunokkiColors.current
    val entryIvs = entry.effectiveCareIntervals
    val durationMins = if (entry.reservedMinutes > 0) {
        entry.reservedMinutes
    } else {
        entryIvs.sumOf { it.durationMinutes }
    }

    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            KaunokkiBadge(
                text = childName,
                containerColor = palette.container,
                contentColor = palette.content,
                borderColor = palette.border,
                horizontalPadding = 8.dp,
                verticalPadding = 2.dp
            )

            when {
                entry.isSick -> {
                    KaunokkiBadge(
                        text = stringResource(R.string.day_status_sick),
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        verticalPadding = 2.dp
                    )
                }
                entry.isAbsent -> {
                    KaunokkiBadge(
                        text = stringResource(R.string.day_status_absent_free),
                        containerColor = kk.warnContainer,
                        contentColor = kk.warnOnContainer,
                        borderColor = kk.warnBorder,
                        leadingIcon = KaunokkiIcons.BeachAccess,
                        leadingIconSize = 12.dp,
                        fontWeight = FontWeight.SemiBold,
                        horizontalPadding = 8.dp,
                        verticalPadding = 2.dp
                    )
                }
                entry.hasCareTime -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (entryIvs.size <= 1) {
                            Text(
                                text = "${entry.careStart} – ${entry.careEnd}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        } else {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(1.dp),
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                entryIvs.forEach { iv ->
                                    Text(
                                        text = "${iv.start} – ${iv.end}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                        if (durationMins > 0) {
                            KaunokkiBadge(
                                text = TimeFormatHelper.formatHoursMinutes(durationMins),
                                containerColor = palette.container,
                                contentColor = palette.content,
                                borderColor = palette.border,
                                borderWidth = 0.7.dp,
                                horizontalPadding = 7.dp,
                                verticalPadding = 2.dp
                            )
                        }
                    }
                }
                entry.isCompDay -> {
                    KaunokkiBadge(
                        text = stringResource(R.string.day_status_comp_day),
                        containerColor = kk.compDayContainer,
                        contentColor = kk.compDayOnContainer,
                        verticalPadding = 2.dp
                    )
                }
                canEdit && entry.isEmpty -> {
                    Text(
                        text = stringResource(R.string.day_status_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                else -> {
                    Text(
                        text = stringResource(R.string.day_status_no_care_time),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if ((entry.isSick || entry.isAbsent) && entry.hasCareTime) {
            Text(
                text = stringResource(R.string.day_original_reservation, entry.careStart.orEmpty(), entry.careEnd.orEmpty()),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else if (entry.hasCareTime) {
            if (showTimelineBar && entryIvs.isNotEmpty()) {
                CareTimeTimelineBar(intervals = entryIvs, muted = !canEdit, palette = palette, actualIn = entry.actualIn, actualOut = entry.actualOut, forceFullDayWindow = forceFullDayWindow)
            }
            ActualVsReservedRow(
                actualIn = entry.actualIn,
                actualOut = entry.actualOut,
                actualMinutes = 0,
                reservedMinutes = durationMins
            )
        }
    }
}

private fun formatDiffMinutesLabel(diffMinutes: Int): String {
    if (diffMinutes == 0) return "±0 min"
    val a = abs(diffMinutes)
    val h = a / 60
    val m = a % 60
    val mag = when {
        h > 0 && m > 0 -> "$h h $m min"
        h > 0 -> "$h h"
        else -> "$m min"
    }
    return if (diffMinutes > 0) "+$mag" else "−$mag"
}

private data class ActualDiffVisual(
    val hasBoth: Boolean,
    val hasDiff: Boolean,
    val diffLabel: String,
    val containerColor: Color,
    val contentColor: Color,
    val borderColor: Color
)

@Composable
private fun resolveActualDiffVisual(
    actualIn: String?,
    actualOut: String?,
    actualMinutes: Int,
    reservedMinutes: Int
): ActualDiffVisual {
    val kk = LocalKaunokkiColors.current
    val hasBoth = !actualIn.isNullOrBlank() && !actualOut.isNullOrBlank()
    val effectiveActualMinutes = when {
        actualMinutes > 0 -> actualMinutes
        hasBoth -> TimeFormatHelper.computeIntervalMinutes(actualIn, actualOut)
        else -> 0
    }
    val hasDiff = effectiveActualMinutes > 0 && reservedMinutes > 0
    val diffMinutes = if (hasDiff) effectiveActualMinutes - reservedMinutes else 0
    val container = when {
        hasDiff && diffMinutes > 0 -> kk.warnContainer
        hasDiff && diffMinutes < 0 -> kk.accentEmerald.container
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val content = when {
        hasDiff && diffMinutes > 0 -> kk.warnOnContainer
        hasDiff && diffMinutes < 0 -> kk.accentEmerald.content
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val border = when {
        hasDiff && diffMinutes > 0 -> kk.warnBorder
        hasDiff && diffMinutes < 0 -> kk.accentEmerald.border
        else -> kk.subtleBorder
    }
    return ActualDiffVisual(
        hasBoth = hasBoth,
        hasDiff = hasDiff,
        diffLabel = if (hasDiff) formatDiffMinutesLabel(diffMinutes) else "",
        containerColor = container,
        contentColor = content,
        borderColor = border
    )
}

@Composable
private fun ActualCompactBadge(
    actualIn: String?,
    actualOut: String?,
    actualMinutes: Int,
    reservedMinutes: Int,
    showTimeRange: Boolean,
    modifier: Modifier = Modifier
) {
    if (actualIn.isNullOrBlank() && actualOut.isNullOrBlank()) return
    val vis = resolveActualDiffVisual(actualIn, actualOut, actualMinutes, reservedMinutes)
    val badgeText = when {
        vis.hasBoth && vis.hasDiff -> if (showTimeRange) "${actualIn}–${actualOut} · ${vis.diffLabel}" else vis.diffLabel
        vis.hasBoth -> "${actualIn}–${actualOut}"
        !actualIn.isNullOrBlank() -> stringResource(R.string.day_actual_in, actualIn.orEmpty())
        else -> stringResource(R.string.day_actual_out, actualOut ?: "")
    }
    KaunokkiBadge(
        text = badgeText,
        containerColor = vis.containerColor,
        contentColor = vis.contentColor,
        borderColor = vis.borderColor,
        textStyle = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 11.sp),
        horizontalPadding = 6.dp,
        verticalPadding = 1.dp,
        modifier = modifier
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActualVsReservedRow(
    actualIn: String?,
    actualOut: String?,
    actualMinutes: Int,
    reservedMinutes: Int
) {
    if (actualIn.isNullOrBlank() && actualOut.isNullOrBlank()) return
    val vis = resolveActualDiffVisual(actualIn, actualOut, actualMinutes, reservedMinutes)

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = stringResource(R.string.day_actual_range, actualIn ?: "?", actualOut ?: "?"),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterVertically)
        )
        if (vis.hasDiff) {
            KaunokkiBadge(
                text = vis.diffLabel,
                containerColor = vis.containerColor,
                contentColor = vis.contentColor,
                borderColor = vis.borderColor,
                textStyle = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 11.sp),
                horizontalPadding = 6.dp,
                verticalPadding = 1.dp,
                modifier = Modifier.align(Alignment.CenterVertically)
            )
        }
    }
}

@Composable
private fun PairedCareTimeTimelineBar(
    topIntervals: List<CareTimeInterval>,
    topPalette: AccentPalette,
    bottomIntervals: List<CareTimeInterval>,
    bottomPalette: AccentPalette,
    muted: Boolean,
    topActualIn: String? = null,
    topActualOut: String? = null,
    bottomActualIn: String? = null,
    bottomActualOut: String? = null
) {
    val kk = LocalKaunokkiColors.current
    val bothDaytime = TimeFormatHelper.areIntervalsDaytime(topIntervals) &&
        TimeFormatHelper.areIntervalsDaytime(bottomIntervals)
    val forceFullDay = !bothDaytime

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(KaunokkiDimens.MiniBarRadius))
            .background(kk.careBarTrack),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        CareTimeTimelineBar(
            intervals = topIntervals,
            muted = muted,
            palette = topPalette,
            barHeight = 6.dp,
            trackShape = RoundedCornerShape(0.dp),
            fillShape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 0.dp, bottomEnd = 0.dp),
            forceFullDayWindow = forceFullDay,
            actualIn = topActualIn,
            actualOut = topActualOut
        )
        CareTimeTimelineBar(
            intervals = bottomIntervals,
            muted = muted,
            palette = bottomPalette,
            barHeight = 6.dp,
            trackShape = RoundedCornerShape(0.dp),
            fillShape = RoundedCornerShape(topStart = 0.dp, topEnd = 0.dp, bottomStart = 6.dp, bottomEnd = 6.dp),
            forceFullDayWindow = forceFullDay,
            actualIn = bottomActualIn,
            actualOut = bottomActualOut
        )
    }
}

@Composable
private fun CareTimeTimelineBar(
    intervals: List<CareTimeInterval>,
    muted: Boolean = false,
    palette: AccentPalette? = null,
    barHeight: Dp = 7.dp,
    trackShape: RoundedCornerShape = RoundedCornerShape(KaunokkiDimens.PillRadius),
    fillShape: RoundedCornerShape = RoundedCornerShape(KaunokkiDimens.PillRadius),
    forceFullDayWindow: Boolean = false,
    actualIn: String? = null,
    actualOut: String? = null,
    modifier: Modifier = Modifier
) {
    val kk = LocalKaunokkiColors.current
    val isTeal = palette == null || palette == kk.accentTeal
    val baseStart = if (isTeal) kk.careBarFill else palette.content
    val baseEnd = if (isTeal) kk.careBarFillEnd else palette.content
    val baseEndAlpha = if (isTeal) 1f else 0.92f
    val mutedAlpha = kk.mutedBarAlpha
    val fillStart = if (muted) baseStart.copy(alpha = mutedAlpha) else baseStart
    val fillEnd = baseEnd.copy(alpha = if (muted) baseEndAlpha * mutedAlpha else baseEndAlpha)
    val extraColor = MaterialTheme.colorScheme.tertiary.let { if (muted) it.copy(alpha = 0.90f) else it }
    val unusedBgColor = kk.accentEmerald.content.copy(alpha = if (kk.isDark) 0.28f else 0.24f)
    val unusedHatchColor = kk.accentEmerald.content.copy(alpha = if (kk.isDark) 0.72f else 0.65f)

    val diffSegments: List<DiffBarSegment> = remember(intervals, actualIn, actualOut, forceFullDayWindow) {
        TimeFormatHelper.computeDiffBarSegments(
            reservedIntervals = intervals,
            actualIn = actualIn,
            actualOut = actualOut,
            forceFullDayWindow = forceFullDayWindow
        )
    }

    if (diffSegments.isNotEmpty()) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .height(barHeight)
                .clip(trackShape)
                .background(kk.careBarTrack)
        ) {
            diffSegments.forEachIndexed { idx, seg ->
                if (seg.kind == DiffSegmentKind.EMPTY) {
                    Spacer(modifier = Modifier.weight(seg.weight))
                } else {
                    val roundLeft = idx == 0 || diffSegments[idx - 1].kind == DiffSegmentKind.EMPTY
                    val roundRight = idx == diffSegments.lastIndex || diffSegments[idx + 1].kind == DiffSegmentKind.EMPTY
                    val segShape = if (roundLeft && roundRight) {
                        fillShape
                    } else if (roundLeft) {
                        RoundedCornerShape(topStart = KaunokkiDimens.PillRadius, bottomStart = KaunokkiDimens.PillRadius)
                    } else if (roundRight) {
                        RoundedCornerShape(topEnd = KaunokkiDimens.PillRadius, bottomEnd = KaunokkiDimens.PillRadius)
                    } else {
                        RoundedCornerShape(0.dp)
                    }
                    when (seg.kind) {
                        DiffSegmentKind.OVERLAP -> {
                            Box(
                                modifier = Modifier
                                    .weight(seg.weight)
                                    .fillMaxHeight()
                                    .clip(segShape)
                                    .background(Brush.horizontalGradient(listOf(fillStart, fillEnd)))
                            )
                        }
                        DiffSegmentKind.EXTRA -> {
                            Box(
                                modifier = Modifier
                                    .weight(seg.weight)
                                    .fillMaxHeight()
                                    .clip(segShape)
                                    .background(extraColor)
                            )
                        }
                        DiffSegmentKind.UNUSED -> {
                            Box(
                                modifier = Modifier
                                    .weight(seg.weight)
                                    .fillMaxHeight()
                                    .clip(segShape)
                                    .background(unusedBgColor)
                                    .drawBehind {
                                        drawDiagonalHatch(
                                            color = unusedHatchColor,
                                            stepPx = 4.5.dp.toPx(),
                                            strokeWidthPx = 1.dp.toPx(),
                                            cap = StrokeCap.Butt
                                        )
                                    }
                            )
                        }
                        DiffSegmentKind.EMPTY -> Unit
                    }
                }
            }
        }
        return
    }

    val segments = remember(intervals, forceFullDayWindow) {
        TimeFormatHelper.computeBarSegmentsForIntervals(intervals, forceFullDayWindow, minFillFrac = 0.06f)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(barHeight)
            .clip(trackShape)
            .background(kk.careBarTrack)
    ) {
        segments.forEach { seg ->
            if (seg.fill) {
                Box(
                    modifier = Modifier
                        .weight(seg.weight)
                        .fillMaxHeight()
                        .clip(fillShape)
                        .background(Brush.horizontalGradient(listOf(fillStart, fillEnd)))
                )
            } else {
                Spacer(modifier = Modifier.weight(seg.weight))
            }
        }
    }
}
