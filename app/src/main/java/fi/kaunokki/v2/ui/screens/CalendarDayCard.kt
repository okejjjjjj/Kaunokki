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
    onMealMenuClick: ((DayMealMenu) -> Unit)? = null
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
    val defaultDateColWidthPx = remember(density) { with(density) { 70.dp.toPx() } }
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
                    val dateColPx = dateColWidthPx
                    val isRtl = layoutDirection == LayoutDirection.Rtl
                    val stripeX = if (isRtl) size.width - stripePx else 0f
                    val colX = if (isRtl) (size.width - stripePx - dateColPx).coerceAtLeast(0f) else stripePx
                    val colEndX = (colX + dateColPx).coerceAtMost(size.width)

                    // 1. Pohjasävy: menneessä koko kortti leftBg, muuten KaunokkiCardin pohja / TÄNÄÄN-liukuväri säilyy
                    if (isPastDay) {
                        drawRect(
                            color = leftBg,
                            topLeft = Offset(0f, 0f),
                            size = Size(size.width, size.height)
                        )
                    } else if (useLockedStyle) {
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
                    }

                    // 2. Viivoitus: menneessä koko kortissa, tulevassa lukitussa / tänään pvm-osiossa alfahäivytetyllä siveltimellä
                    if (isPastDay) {
                        drawDiagonalHatch(
                            color = pastHatchColor,
                            stepPx = 15.dp.toPx(),
                            strokeWidthPx = 1.6.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    } else if (useLockedStyle) {
                        val hatchFadePx = 26.dp.toPx()
                        val softInsetPx = 4.dp.toPx()
                        val hatchStartX = if (!isRtl) colX else (colX - hatchFadePx).coerceAtLeast(0f)
                        val hatchEndX = if (!isRtl) (colEndX + hatchFadePx).coerceAtMost(size.width) else colEndX
                        val span = (hatchEndX - hatchStartX).coerceAtLeast(1f)
                        val hatchBrush = if (!isRtl) {
                            val solidEndFrac = ((colEndX - softInsetPx - hatchStartX) / span).coerceIn(0f, 1f)
                            Brush.horizontalGradient(
                                0f to lockHatchColor,
                                solidEndFrac to lockHatchColor,
                                1f to lockHatchColor.copy(alpha = 0f),
                                startX = hatchStartX,
                                endX = hatchEndX
                            )
                        } else {
                            val solidStartFrac = ((colX + softInsetPx - hatchStartX) / span).coerceIn(0f, 1f)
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

                    // 3. Vasen korostusraita
                    if (accentStripeColor != Color.Transparent) {
                        drawRect(
                            color = accentStripeColor,
                            topLeft = Offset(stripeX, 0f),
                            size = Size(stripePx, size.height)
                        )
                    }
                }
        ) {
            if (!day.canEdit) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .padding(end = 18.dp),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Icon(
                        imageVector = KaunokkiIcons.Lock,
                        contentDescription = null,
                        tint = lockWatermarkColor,
                        modifier = Modifier.size(64.dp)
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
                    .widthIn(min = 70.dp)
                    .onSizeChanged { dateColWidthPx = it.width.toFloat() }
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
                    text = day.weekdayShort,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isToday || day.isWeekend) FontWeight.Bold else FontWeight.Medium,
                    color = weekdayColor
                )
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
                            KaunokkiBadge(
                                text = "TÄNÄÄN",
                                containerColor = kk.accentTeal.container,
                                contentColor = kk.accentTeal.content,
                                borderColor = kk.accentTeal.border,
                                cornerRadius = KaunokkiDimens.ChipRadius,
                                horizontalPadding = 7.dp,
                                verticalPadding = 2.dp
                            )
                        }
                        if (day.holidayName != null) {
                            KaunokkiBadge(
                                text = day.holidayName,
                                containerColor = kk.holidayContainer,
                                contentColor = kk.holidayOnContainer,
                                cornerRadius = KaunokkiDimens.ChipRadius,
                                horizontalPadding = 8.dp,
                                verticalPadding = 2.dp
                            )
                        }
                        if (day.onVacation) {
                            KaunokkiBadge(
                                text = "Loma-aika",
                                containerColor = kk.vacationContainer,
                                contentColor = kk.vacationOnContainer,
                                cornerRadius = KaunokkiDimens.ChipRadius,
                                horizontalPadding = 8.dp,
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
                                horizontalPadding = 8.dp,
                                verticalPadding = 2.dp
                            )
                        }
                    }
                }

                if (multiChildMode) {
                    if (day.childEntries.size == 2) {
                        val entry0 = day.childEntries[0]
                        val entry1 = day.childEntries[1]
                        val name0 = children.firstOrNull { it.id == entry0.childId }?.displayName ?: "Lapsi 1"
                        val name1 = children.firstOrNull { it.id == entry1.childId }?.displayName ?: "Lapsi 2"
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
                                        muted = !day.canEdit
                                    )
                                }
                                showBar0 -> {
                                    CareTimeTimelineBar(
                                        intervals = ivs0,
                                        muted = !day.canEdit,
                                        palette = pal0
                                    )
                                }
                                showBar1 -> {
                                    CareTimeTimelineBar(
                                        intervals = ivs1,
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
                        val forceFullDay3 = day.childEntries.any { ce ->
                            !ce.isSick && !ce.isAbsent && ce.hasCareTime &&
                                !TimeFormatHelper.areIntervalsDaytime(ce.effectiveCareIntervals)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            day.childEntries.forEachIndexed { idx, entry ->
                                if (idx > 0) {
                                    HorizontalDivider(color = kk.subtleBorder.copy(alpha = 0.6f))
                                }
                                val childName = children.firstOrNull { it.id == entry.childId }?.displayName ?: "Lapsi ${idx + 1}"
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
                        KaunokkiBadge(
                            text = "Sairas",
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            textStyle = MaterialTheme.typography.labelMedium,
                            horizontalPadding = 12.dp,
                            verticalPadding = 4.dp
                        )
                        if (day.hasCareTime) {
                            Text(
                                text = "Alkuperäinen varaus ${day.careStart} – ${day.careEnd}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    day.isAbsent -> {
                        KaunokkiBadge(
                            text = "Poissa / Vapaa",
                            containerColor = kk.warnContainer,
                            contentColor = kk.warnOnContainer,
                            borderColor = kk.warnBorder,
                            borderWidth = 0.9.dp,
                            leadingIcon = KaunokkiIcons.BeachAccess,
                            textStyle = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            horizontalPadding = 11.dp,
                            verticalPadding = 4.dp
                        )
                        if (day.hasCareTime) {
                            Text(
                                text = "Alkuperäinen varaus ${day.careStart} – ${day.careEnd}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    day.hasCareTime -> {
                        val dayIvs = day.effectiveCareIntervals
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
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                if (dayIvs.size <= 1) {
                                    Text(
                                        text = "${day.careStart} – ${day.careEnd}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                        dayIvs.forEach { iv ->
                                            Text(
                                                text = "${iv.start} – ${iv.end}",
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
                                    borderColor = kk.accentTeal.border
                                )
                            }
                        }
                        if (dayIvs.isNotEmpty()) {
                            CareTimeTimelineBar(intervals = dayIvs, muted = !day.canEdit)
                        }
                        ActualVsReservedRow(
                            actualIn = day.actualIn,
                            actualOut = day.actualOut,
                            actualMinutes = day.actualMinutes,
                            reservedMinutes = durationMinutes
                        )
                    }
                    day.isCompDay -> {
                        KaunokkiBadge(
                            text = "Hyvityspäivä",
                            containerColor = kk.compDayContainer,
                            contentColor = kk.compDayOnContainer,
                            textStyle = MaterialTheme.typography.labelMedium,
                            horizontalPadding = 12.dp,
                            verticalPadding = 4.dp
                        )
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
                if (dayMealMenu != null && onMealMenuClick != null) {
                    val activeMealIntervals = remember(day) {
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
                        onClick = { onMealMenuClick(dayMealMenu) }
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
                        text = "Sairas",
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        verticalPadding = 2.dp
                    )
                }
                entry.isAbsent -> {
                    KaunokkiBadge(
                        text = "Poissa / Vapaa",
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
                        text = "Hyvityspäivä",
                        containerColor = kk.compDayContainer,
                        contentColor = kk.compDayOnContainer,
                        verticalPadding = 2.dp
                    )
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
            if (showTimelineBar && entryIvs.isNotEmpty()) {
                CareTimeTimelineBar(intervals = entryIvs, muted = !canEdit, palette = palette, forceFullDayWindow = forceFullDayWindow)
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActualVsReservedRow(
    actualIn: String?,
    actualOut: String?,
    actualMinutes: Int,
    reservedMinutes: Int
) {
    if (actualIn.isNullOrBlank() && actualOut.isNullOrBlank()) return
    val kk = LocalKaunokkiColors.current
    val effectiveActualMinutes = if (actualMinutes > 0) {
        actualMinutes
    } else {
        TimeFormatHelper.computeIntervalMinutes(actualIn, actualOut)
    }
    val hasDiff = effectiveActualMinutes > 0 && reservedMinutes > 0
    val diffMinutes = if (hasDiff) effectiveActualMinutes - reservedMinutes else 0

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = "Toteuma ${actualIn ?: "?"} – ${actualOut ?: "?"}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterVertically)
        )
        if (hasDiff) {
            val diffLabel = if (diffMinutes == 0) {
                "±0 min"
            } else {
                val a = abs(diffMinutes)
                val h = a / 60
                val m = a % 60
                val mag = when {
                    h > 0 && m > 0 -> "$h h $m min"
                    h > 0 -> "$h h"
                    else -> "$m min"
                }
                if (diffMinutes > 0) "+$mag" else "−$mag"
            }
            val bg = when {
                diffMinutes > 0 -> kk.warnContainer
                diffMinutes < 0 -> kk.accentEmerald.container
                else -> MaterialTheme.colorScheme.surfaceVariant
            }
            val fg = when {
                diffMinutes > 0 -> kk.warnOnContainer
                diffMinutes < 0 -> kk.accentEmerald.content
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            val border = when {
                diffMinutes > 0 -> kk.warnBorder
                diffMinutes < 0 -> kk.accentEmerald.border
                else -> kk.subtleBorder
            }
            KaunokkiBadge(
                text = diffLabel,
                containerColor = bg,
                contentColor = fg,
                borderColor = border,
                horizontalPadding = 7.dp,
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
    muted: Boolean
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
            forceFullDayWindow = forceFullDay
        )
        CareTimeTimelineBar(
            intervals = bottomIntervals,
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
    intervals: List<CareTimeInterval>,
    muted: Boolean = false,
    palette: AccentPalette? = null,
    barHeight: Dp = 7.dp,
    trackShape: RoundedCornerShape = RoundedCornerShape(KaunokkiDimens.PillRadius),
    fillShape: RoundedCornerShape = RoundedCornerShape(KaunokkiDimens.PillRadius),
    forceFullDayWindow: Boolean = false
) {
    val kk = LocalKaunokkiColors.current
    val isTeal = palette == null || palette == kk.accentTeal
    val baseStart = if (isTeal) kk.careBarFill else palette.content
    val baseEnd = if (isTeal) kk.careBarFillEnd else palette.content
    val baseEndAlpha = if (isTeal) 1f else 0.92f
    val mutedAlpha = kk.mutedBarAlpha
    val fillStart = if (muted) baseStart.copy(alpha = mutedAlpha) else baseStart
    val fillEnd = baseEnd.copy(alpha = if (muted) baseEndAlpha * mutedAlpha else baseEndAlpha)
    val segments = TimeFormatHelper.computeBarSegmentsForIntervals(intervals, forceFullDayWindow, minFillFrac = 0.06f)

    Row(
        modifier = Modifier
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
