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

@Composable
internal fun CalendarDayMealStrip(
    mealMenu: DayMealMenu,
    careIntervals: List<CareTimeInterval> = emptyList(),
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val summaries = remember(mealMenu, careIntervals) {
        mealMenu.mainMealSummaries(careIntervals)
    }
    if (summaries.isEmpty()) return
    val kk = LocalKaunokkiColors.current

    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalDivider(
            color = kk.subtleBorder.copy(alpha = 0.65f),
            modifier = Modifier.padding(top = 6.dp, bottom = 5.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onClick)
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = KaunokkiIcons.Restaurant,
                contentDescription = "Ruokalista",
                tint = kk.accentAmber.content,
                modifier = Modifier.size(14.dp)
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
                        text = "Ruokalista · ${day.weekdayShort} ${day.dateFi}",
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
                    Text(if (showIngredients) "Piilota ainesosat" else "Näytä ainesosat")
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
                    Text("Päivitä")
                }
                if (sourceUrl.isNotBlank()) {
                    OutlinedButton(
                        onClick = { onOpenSource(sourceUrl) },
                        shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(KaunokkiIcons.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Lähdesivu")
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
        }
    }
}
