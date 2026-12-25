package fi.kaunokki.v2.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fi.kaunokki.v2.data.ChildInfo
import fi.kaunokki.v2.data.MonthlyHoursSummary
import fi.kaunokki.v2.data.PendingReservationBatch
import fi.kaunokki.v2.data.ServerMonthSummary
import fi.kaunokki.v2.data.TimeFormatHelper
import fi.kaunokki.v2.ui.state.KaunokkiUiState
import fi.kaunokki.v2.ui.theme.AccentPalette
import fi.kaunokki.v2.ui.theme.KaunokkiBadge
import fi.kaunokki.v2.ui.theme.KaunokkiCard
import fi.kaunokki.v2.ui.theme.KaunokkiDimens
import fi.kaunokki.v2.ui.theme.KaunokkiIcons
import fi.kaunokki.v2.ui.theme.LocalKaunokkiColors
import fi.kaunokki.v2.ui.theme.resolveChildPalette
import kotlinx.coroutines.delay
import java.time.Instant
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import fi.kaunokki.v2.R

@Composable
internal fun PendingSaveRetryCard(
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
                    text = stringResource(R.string.pending_save_title),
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
                    Text(
                        text = if (isBusy) stringResource(R.string.pending_save_saving) else stringResource(R.string.action_retry),
                        fontWeight = FontWeight.Bold
                    )
                }
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(stringResource(R.string.action_dismiss), color = MaterialTheme.colorScheme.onErrorContainer)
                }
            }
        }
    }
}

@Composable
internal fun CalendarWeekHeaderRow(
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
                    text = stringResource(R.string.week_number_label, weekNumber),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (allLocked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        if (allLocked) {
            KaunokkiBadge(
                text = stringResource(R.string.status_locked),
                containerColor = kk.lockedDayTint,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                borderColor = kk.subtleBorder,
                fontWeight = FontWeight.SemiBold,
                verticalPadding = 4.dp
            )
        } else if (hasLockWindowOpenDays) {
            KaunokkiBadge(
                text = stringResource(R.string.status_locking_soon),
                containerColor = kk.warnContainer,
                contentColor = kk.warnOnContainer,
                borderColor = kk.warnBorder,
                verticalPadding = 4.dp
            )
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
                Text(stringResource(R.string.action_copy_prev_week_short), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun rememberLockCountdownTriple(
    shortestLockTime: String,
    lockCutoffHour: Int
): Triple<String?, String?, String?> {
    val triple by produceState(
        initialValue = Triple(
            TimeFormatHelper.formatLockCountdown(shortestLockTime, lockCutoffHour),
            TimeFormatHelper.formatLockCountdownDuration(shortestLockTime, lockCutoffHour),
            TimeFormatHelper.formatLockDeadline(shortestLockTime, lockCutoffHour)
        ),
        key1 = shortestLockTime,
        key2 = lockCutoffHour
    ) {
        while (true) {
            val now = Instant.now()
            value = Triple(
                TimeFormatHelper.formatLockCountdown(shortestLockTime, lockCutoffHour, now),
                TimeFormatHelper.formatLockCountdownDuration(shortestLockTime, lockCutoffHour, now),
                TimeFormatHelper.formatLockDeadline(shortestLockTime, lockCutoffHour, now)
            )
            delay(60_000L)
        }
    }
    return triple
}

@Composable
private fun rememberLockCountdownPair(
    shortestLockTime: String,
    lockCutoffHour: Int
): Pair<String?, String?> {
    val (countdown, _, deadline) = rememberLockCountdownTriple(shortestLockTime, lockCutoffHour)
    return countdown to deadline
}

@Composable
internal fun LockBoundaryDividerRow(
    isPrimaryLockEdge: Boolean,
    shortestLockTime: String,
    lockCutoffHour: Int
) {
    val kk = LocalKaunokkiColors.current
    val (countdownLabel, countdownDuration, lockDeadlineLabel) = if (isPrimaryLockEdge) {
        rememberLockCountdownTriple(shortestLockTime, lockCutoffHour)
    } else {
        Triple(null, null, null)
    }

    if (isPrimaryLockEdge) {
        val subtitle = when {
            lockDeadlineLabel != null && countdownDuration != null ->
                stringResource(R.string.lock_edge_next_with_countdown, lockDeadlineLabel, countdownDuration)
            countdownLabel != null -> countdownLabel
            lockDeadlineLabel != null -> stringResource(R.string.lock_edge_next, lockDeadlineLabel)
            else -> stringResource(R.string.lock_edge_editable_hint)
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
                        text = stringResource(R.string.lock_edge_primary_title),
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
                    text = stringResource(R.string.lock_edge_window_title),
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
internal fun PinnedMonthlyHoursBar(
    summary: MonthlyHoursSummary,
    availableMonths: List<String>,
    onSelectMonth: (String) -> Unit,
    modifier: Modifier = Modifier,
    summaryChildName: String? = null,
    children: List<ChildInfo> = emptyList(),
    childPalettes: List<AccentPalette> = emptyList(),
    childMonthSummaries: Map<String, ServerMonthSummary> = emptyMap(),
    isAllChildrenMode: Boolean = false,
    onSelectChild: ((String) -> Unit)? = null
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
        TimeFormatHelper.normalizeDurationUnits(summary.serverSpentLabel)
    } else {
        TimeFormatHelper.formatHoursMinutes(summary.displayUsedMinutes)
    }

    KaunokkiCard(
        cornerRadius = KaunokkiDimens.CardRadiusCompact,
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
                    text = if (!summaryChildName.isNullOrBlank()) "${summary.monthLabel} · $summaryChildName" else summary.monthLabel,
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
                    contentDescription = if (expanded) stringResource(R.string.action_minimize) else stringResource(R.string.action_expand),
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

                if (isAllChildrenMode && children.size > 1 && childMonthSummaries.isNotEmpty() && childPalettes.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.hours_bar_child_breakdown),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        children.forEachIndexed { idx, child ->
                            val cSum = childMonthSummaries[child.id]
                                ?: childMonthSummaries.entries.firstOrNull { it.key.equals(child.id, ignoreCase = true) }?.value
                            if (cSum != null) {
                                val pal = resolveChildPalette(child.id, idx, children, childPalettes)
                                val cLimitMins = if (summary.hourLimit > 0) summary.hourLimit * 60 else cSum.maxLimitMinutes
                                val cLimitHours = if (summary.hourLimit > 0) summary.hourLimit else cSum.maxLimitHours
                                val cOver = cSum.isOverBookingWarning || (cLimitMins > 0 && cSum.spentMinutes > cLimitMins)
                                val cRatio = if (cLimitMins > 0 && cSum.spentMinutes >= 0) {
                                    (cSum.spentMinutes.toFloat() / cLimitMins.toFloat()).coerceIn(0.03f, 1f)
                                } else 0f
                                val cUsed = if (cSum.spentLabel.isNotBlank()) {
                                    TimeFormatHelper.normalizeDurationUnits(cSum.spentLabel)
                                } else if (cSum.spentMinutes >= 0) {
                                    TimeFormatHelper.formatHoursMinutes(cSum.spentMinutes)
                                } else {
                                    "—"
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(KaunokkiDimens.GridCellRadius))
                                        .then(
                                            if (onSelectChild != null) Modifier.clickable { onSelectChild(child.id) }
                                            else Modifier
                                        )
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        KaunokkiBadge(
                                            text = child.displayName,
                                            containerColor = pal.container,
                                            contentColor = pal.content,
                                            borderColor = pal.border,
                                            horizontalPadding = 8.dp,
                                            verticalPadding = 2.dp
                                        )
                                        Text(
                                            text = if (cLimitHours > 0) "$cUsed / $cLimitHours h" else cUsed,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (cOver) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    if (cLimitMins > 0 && cSum.spentMinutes >= 0) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(5.dp)
                                                .clip(RoundedCornerShape(KaunokkiDimens.PillRadius))
                                                .background(kk.careBarTrack)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(cRatio)
                                                    .fillMaxHeight()
                                                    .clip(RoundedCornerShape(KaunokkiDimens.PillRadius))
                                                    .background(if (cOver) MaterialTheme.colorScheme.error else pal.content)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }

                if (availableMonths.size > 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = summary.serverPaymentCategory ?: stringResource(R.string.hours_bar_month_breakdown),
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
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(KaunokkiIcons.ChevronLeft, contentDescription = stringResource(R.string.month_prev_cd))
                            }
                            IconButton(
                                onClick = { if (canNext) onSelectMonth(availableMonths[currentIdx + 1]) },
                                enabled = canNext,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(KaunokkiIcons.ChevronRight, contentDescription = stringResource(R.string.month_next_cd))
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
                        label = stringResource(R.string.hours_stat_reserved),
                        value = TimeFormatHelper.formatHoursDecimal(summary.reservedMinutes),
                        modifier = Modifier.weight(1f)
                    )
                    HoursStatPill(
                        label = stringResource(R.string.hours_stat_actual),
                        value = TimeFormatHelper.formatHoursDecimal(summary.actualMinutes),
                        modifier = Modifier.weight(1f)
                    )
                    HoursStatPill(
                        label = stringResource(R.string.hours_stat_care_free),
                        value = stringResource(R.string.hours_stat_days_pair, summary.careDaysCount, summary.freeDaysCount),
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
                            text = if (summary.isOfficialSummary) {
                                stringResource(R.string.hours_bar_official_pct, pct)
                            } else {
                                stringResource(R.string.hours_bar_estimated_pct, pct)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (remaining >= 0) {
                                stringResource(R.string.hours_bar_remaining, TimeFormatHelper.formatHoursMinutes(remaining))
                            } else {
                                stringResource(R.string.hours_bar_over, TimeFormatHelper.formatHoursMinutes(-remaining))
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
                                    stringResource(R.string.hours_bar_warn_limit, summary.effectiveHourLimit)
                                } else {
                                    stringResource(R.string.hours_bar_warn_server)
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
internal fun CalendarHeroCard(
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
            val includeWk = state.includeWeekendsEffective
            val missingHeadline = if (includeWk) {
                pluralStringResource(R.plurals.calendar_missing_days, state.missingCount, state.missingCount)
            } else {
                pluralStringResource(R.plurals.calendar_missing_weekdays, state.missingCount, state.missingCount)
            }
            val lockDetailText = countdownLabel ?: lockDeadlineLabel?.let { stringResource(R.string.calendar_locks_at, it) }
            Surface(
                onClick = onMarkFreeClick,
                color = kk.warnContainer,
                shape = RoundedCornerShape(KaunokkiDimens.CardRadiusCompact),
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
                            text = missingHeadline,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = kk.warnOnContainer
                        )
                        val detail = listOfNotNull(
                            lockDetailText,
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
                        text = stringResource(R.string.calendar_hero_mark_action),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = kk.warnOnContainer
                    )
                }
            }
        }
    }
}

@Composable
internal fun CalendarQuickActionPill(
    icon: ImageVector,
    label: String,
    accent: AccentPalette,
    onClick: () -> Unit,
    subtle: Boolean = false,
    compact: Boolean = false,
    contentDescription: String = label,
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
        shape = RoundedCornerShape(KaunokkiDimens.CardRadiusCompact),
        border = BorderStroke(if (subtle) 0.8.dp else 1.dp, effectiveBorder),
        modifier = modifier
    ) {
        if (compact) {
            Row(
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
                    .padding(horizontal = 8.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = effectiveIconTint,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (subtle) FontWeight.Normal else FontWeight.SemiBold,
                    color = effectiveLabelColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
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
                    contentDescription = contentDescription,
                    tint = effectiveIconTint,
                    modifier = Modifier.size(19.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (subtle) FontWeight.Normal else FontWeight.SemiBold,
                    color = effectiveLabelColor,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
