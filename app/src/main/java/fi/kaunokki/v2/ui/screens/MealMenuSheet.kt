package fi.kaunokki.v2.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fi.kaunokki.v2.data.CalendarDay
import fi.kaunokki.v2.data.CareTimeInterval
import fi.kaunokki.v2.data.DayMealMenu
import fi.kaunokki.v2.ui.theme.KaunokkiBadge
import fi.kaunokki.v2.ui.theme.KaunokkiCard
import fi.kaunokki.v2.ui.theme.KaunokkiDimens
import fi.kaunokki.v2.ui.theme.KaunokkiIcons
import fi.kaunokki.v2.ui.theme.LocalKaunokkiColors
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import fi.kaunokki.v2.R
import androidx.compose.ui.graphics.vector.ImageVector
import fi.kaunokki.v2.data.TimeFormatHelper
import fi.kaunokki.v2.ui.state.KaunokkiUiState

@Composable
internal fun CalendarDayMealStrip(
    mealMenu: DayMealMenu,
    careIntervals: List<CareTimeInterval> = emptyList(),
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = Color.Transparent,
    compactFullWidth: Boolean = false
) {
    val summaries = remember(mealMenu, careIntervals) {
        mealMenu.mainMealSummaries(careIntervals)
    }
    if (summaries.isEmpty()) return
    val kk = LocalKaunokkiColors.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (containerColor != Color.Transparent) Modifier.background(containerColor) else Modifier
            )
    ) {
        HorizontalDivider(
            thickness = 0.8.dp,
            color = kk.subtleBorder.copy(alpha = 0.7f),
            modifier = if (compactFullWidth) Modifier.fillMaxWidth() else Modifier.padding(top = 4.dp, bottom = 3.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (compactFullWidth) {
                        Modifier
                            .clickable(onClick = onClick)
                            .padding(horizontal = 11.dp, vertical = 5.dp)
                    } else {
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onClick)
                            .padding(vertical = 2.dp)
                    }
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = KaunokkiIcons.Restaurant,
                contentDescription = stringResource(R.string.meal_menu_title),
                tint = kk.accentAmber.content,
                modifier = Modifier.size(13.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                summaries.forEach { summaryLine ->
                    Text(
                        text = summaryLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Icon(
                imageVector = KaunokkiIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

internal data class MissingMealNotice(
    val label: String,
    val isError: Boolean = false,
    val onAction: (() -> Unit)? = null,
    val actionIcon: ImageVector? = null
)

@Composable
internal fun resolveMissingMealNotice(
    state: KaunokkiUiState,
    day: CalendarDay,
    todayIso: String,
    currentWeekKey: String,
    weeksWithMealMenu: Set<String>,
    onRetryMealMenu: () -> Unit,
    onOpenSettings: () -> Unit
): MissingMealNotice? {
    val showMealForDay = state.mealMenuEnabled &&
        (state.mealMenuShowOnFreeDays || (day.hasAnyCareTime && !day.isSick && !day.isAbsent))
    if (!showMealForDay || state.mealMenuDays[day.dateIso] != null || state.mealMenuLoading) return null
    if (day.dateIso < todayIso) return null
    val dayWeekKey = TimeFormatHelper.isoWeekKey(day.dateIso, day.weekNumber)
    if (dayWeekKey != currentWeekKey && dayWeekKey !in weeksWithMealMenu) return null

    return when {
        !state.isDemoMode && state.mealMenuEffectiveUrl.isBlank() -> MissingMealNotice(
            label = stringResource(R.string.meal_menu_missing_url_short),
            isError = true,
            onAction = onOpenSettings,
            actionIcon = KaunokkiIcons.ChevronRight
        )
        !state.mealMenuError.isNullOrBlank() -> MissingMealNotice(
            label = stringResource(R.string.meal_menu_fetch_failed_short),
            isError = true,
            onAction = onRetryMealMenu,
            actionIcon = KaunokkiIcons.Refresh
        )
        else -> MissingMealNotice(
            label = stringResource(R.string.meal_menu_not_found),
            isError = false,
            onAction = null,
            actionIcon = null
        )
    }
}

@Composable
internal fun CalendarDayMissingMealStrip(
    notice: MissingMealNotice,
    modifier: Modifier = Modifier,
    containerColor: Color = Color.Transparent
) {
    val kk = LocalKaunokkiColors.current
    val iconTint = if (notice.isError) {
        MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.52f)
    }
    val textTint = if (notice.isError) {
        MaterialTheme.colorScheme.error.copy(alpha = 0.9f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (containerColor != Color.Transparent) Modifier.background(containerColor) else Modifier
            )
    ) {
        HorizontalDivider(
            thickness = 0.8.dp,
            color = kk.subtleBorder.copy(alpha = 0.7f),
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (notice.onAction != null) Modifier.clickable(onClick = notice.onAction) else Modifier
                )
                .padding(horizontal = 11.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (notice.isError) KaunokkiIcons.Warning else KaunokkiIcons.Restaurant,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = notice.label,
                style = MaterialTheme.typography.labelSmall,
                color = textTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (notice.actionIcon != null) {
                Icon(
                    imageVector = notice.actionIcon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MealMenuDaySheet(
    day: CalendarDay,
    mealMenu: DayMealMenu,
    kitchenName: String,
    optionLabel: String,
    sourceUrl: String,
    isLoading: Boolean,
    onRefresh: () -> Unit,
    onOpenSource: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val kk = LocalKaunokkiColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showIngredients by remember { mutableStateOf(false) }
    val hasAnyIngredients = remember(mealMenu) {
        mealMenu.meals.any { s -> s.dishes.any { it.ingredients.isNotBlank() } }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = KaunokkiIcons.Restaurant,
                    contentDescription = null,
                    tint = kk.accentAmber.content,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.meal_menu_day_title, day.weekdayShort, day.dateFi),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    val meta = listOf(kitchenName, optionLabel)
                        .filter { it.isNotBlank() }
                        .joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            mealMenu.meals.forEach { section ->
                KaunokkiCard(cornerRadius = KaunokkiDimens.CardRadiusCompact, borderWidth = 1.dp) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = section.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        section.dishes.forEach { dish ->
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = dish.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (dish.diets.isNotEmpty()) {
                                        KaunokkiBadge(
                                            text = dish.diets.joinToString(", "),
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            horizontalPadding = 6.dp,
                                            verticalPadding = 1.dp
                                        )
                                    }
                                }
                                if (showIngredients && dish.ingredients.isNotBlank()) {
                                    Text(
                                        text = dish.ingredients,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (hasAnyIngredients) {
                TextButton(
                    onClick = { showIngredients = !showIngredients },
                    modifier = Modifier.align(Alignment.Start)
                ) {
                    Text(
                        if (showIngredients) stringResource(R.string.meal_menu_hide_ingredients)
                        else stringResource(R.string.meal_menu_show_ingredients)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onRefresh,
                    enabled = !isLoading,
                    shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(KaunokkiIcons.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_refresh))
                }
                if (sourceUrl.isNotBlank()) {
                    OutlinedButton(
                        onClick = { onOpenSource(sourceUrl) },
                        shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(KaunokkiIcons.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.meal_menu_source_page))
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
        }
    }
}
