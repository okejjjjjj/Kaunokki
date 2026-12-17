package fi.kaunokki.v2.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fi.kaunokki.v2.data.BulletinItem
import fi.kaunokki.v2.data.TimeFormatHelper
import fi.kaunokki.v2.ui.state.KaunokkiUiState
import fi.kaunokki.v2.ui.theme.EmptyStateBox
import fi.kaunokki.v2.ui.theme.KaunokkiCard
import fi.kaunokki.v2.ui.theme.KaunokkiDimens
import fi.kaunokki.v2.ui.theme.MainScreenTopBar
import fi.kaunokki.v2.ui.theme.KaunokkiIcons
import fi.kaunokki.v2.ui.theme.LocalKaunokkiColors
import fi.kaunokki.v2.ui.theme.TopBarCircleButton
import fi.kaunokki.v2.ui.theme.kaunokkiFilterChipBorder
import fi.kaunokki.v2.ui.theme.kaunokkiFilterChipColors
import fi.kaunokki.v2.ui.theme.kaunokkiScreenBackdrop

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BulletinsScreen(
    state: KaunokkiUiState,
    onRefresh: () -> Unit,
    onMarkAllSeen: () -> Unit,
    onToggleAcknowledged: (String) -> Unit,
    onAcknowledgeAll: () -> Unit,
    onToggleHideAcknowledged: (Boolean) -> Unit,
    onOpenBrowserBulletins: () -> Unit
) {
    LaunchedEffect(state.bulletins) {
        if (state.bulletins.isNotEmpty()) onMarkAllSeen()
    }

    val acknowledgedCount = remember(state.bulletins, state.acknowledgedBulletinIds) {
        state.bulletins.count { it.id in state.acknowledgedBulletinIds }
    }
    val visibleBulletins = remember(state.bulletins, state.acknowledgedBulletinIds, state.hideAcknowledgedBulletins) {
        if (state.hideAcknowledgedBulletins) {
            state.bulletins.filter { it.id !in state.acknowledgedBulletinIds }
        } else {
            state.bulletins
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .kaunokkiScreenBackdrop()
    ) {
        MainScreenTopBar(
            title = "Ilmoitukset",
            actions = {
                if (state.unacknowledgedBulletinCount > 0) {
                    TopBarCircleButton(
                        icon = KaunokkiIcons.DoneAll,
                        contentDescription = "Pienennä kaikki",
                        onClick = onAcknowledgeAll
                    )
                }
                TopBarCircleButton(
                    icon = KaunokkiIcons.Refresh,
                    contentDescription = "Päivitä",
                    onClick = onRefresh
                )
                TopBarCircleButton(
                    icon = KaunokkiIcons.OpenInBrowser,
                    contentDescription = "Avaa selaimessa",
                    onClick = onOpenBrowserBulletins
                )
            }
        )

        if (state.bulletinsLoading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        if (acknowledgedCount > 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = state.hideAcknowledgedBulletins,
                    onClick = { onToggleHideAcknowledged(!state.hideAcknowledgedBulletins) },
                    colors = kaunokkiFilterChipColors(),
                    border = kaunokkiFilterChipBorder(state.hideAcknowledgedBulletins),
                    leadingIcon = {
                        Icon(
                            imageVector = if (state.hideAcknowledgedBulletins) KaunokkiIcons.Visibility else KaunokkiIcons.VisibilityOff,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(
                            if (state.hideAcknowledgedBulletins) "Näytä pienennetyt ($acknowledgedCount)"
                            else "Piilota pienennetyt ($acknowledgedCount)"
                        )
                    }
                )
            }
        }

        PullToRefreshBox(
            isRefreshing = state.bulletinsLoading,
            onRefresh = onRefresh,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when {
                state.bulletins.isEmpty() && !state.bulletinsLoading -> {
                    EmptyStateBox(
                        message = "Ei aktiivisia ilmoituksia päiväkodilta. Jos päivityksessä tuli virhe, tarkista ilmoitukset verkkosivuilta selaimessa.",
                        actionLabel = "Avaa selaimessa",
                        onAction = onOpenBrowserBulletins
                    )
                }
                visibleBulletins.isEmpty() && !state.bulletinsLoading -> {
                    EmptyStateBox(
                        message = "Kaikki ilmoitukset on pienennetty ja piilotettu.",
                        actionLabel = "Näytä pienennetyt ilmoitukset ($acknowledgedCount)",
                        onAction = { onToggleHideAcknowledged(false) }
                    )
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(start = KaunokkiDimens.ScreenHorizontalPadding, end = KaunokkiDimens.ScreenHorizontalPadding, top = 8.dp, bottom = KaunokkiDimens.ListBottomPadding),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(visibleBulletins, key = { it.id }) { item ->
                            BulletinCard(
                                item = item,
                                isAcknowledged = item.id in state.acknowledgedBulletinIds,
                                onToggleAcknowledged = { onToggleAcknowledged(item.id) },
                                onOpenAttachments = onOpenBrowserBulletins
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BulletinCard(
    item: BulletinItem,
    isAcknowledged: Boolean,
    onToggleAcknowledged: () -> Unit,
    onOpenAttachments: () -> Unit
) {
    val kk = LocalKaunokkiColors.current
    val dateLabel = TimeFormatHelper.formatIsoToFiDate(item.dateIso.ifBlank { item.startIso })
    val validUntil = TimeFormatHelper.formatIsoToFiDate(item.endIso)

    if (isAcknowledged) {
        KaunokkiCard(
            cornerRadius = 16.dp,
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
            onClick = onToggleAcknowledged
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = KaunokkiIcons.CheckCircle,
                    contentDescription = "Luettu",
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title.ifBlank { item.recipientName.ifBlank { "Ilmoitus" } },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = listOf(item.recipientName, dateLabel).filter { it.isNotBlank() }.joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = KaunokkiIcons.ExpandMore,
                    contentDescription = "Laajenna",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        return
    }

    KaunokkiCard(cornerRadius = KaunokkiDimens.CardRadius, borderColor = kk.accentTeal.border.copy(alpha = 0.75f), borderWidth = 1.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val stripePx = 3.5.dp.toPx()
                    drawRect(
                        brush = Brush.verticalGradient(listOf(kk.accentTeal.content, kk.accentIndigo.content)),
                        topLeft = Offset.Zero,
                        size = Size(stripePx, size.height)
                    )
                }
                .padding(start = 18.dp, end = 16.dp, top = 16.dp, bottom = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (item.recipientName.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = KaunokkiIcons.Groups,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = item.recipientName,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }
                if (dateLabel.isNotBlank()) {
                    Surface(color = kk.accentIndigo.container, shape = RoundedCornerShape(99.dp), border = BorderStroke(0.8.dp, kk.accentIndigo.border)) {
                        Text(
                            text = dateLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = kk.accentIndigo.content,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            if (item.title.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (item.content.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = item.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = kk.subtleBorder)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (validUntil.isNotBlank()) {
                        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(99.dp)) {
                            Text(
                                text = "Voimassa $validUntil asti",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    if (item.attachmentCount > 0) {
                        Surface(
                            onClick = onOpenAttachments,
                            color = kk.accentTeal.container,
                            shape = RoundedCornerShape(99.dp),
                            border = BorderStroke(0.8.dp, kk.accentTeal.border)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    KaunokkiIcons.AttachFile,
                                    contentDescription = "Avaa liitteet",
                                    tint = kk.accentTeal.content,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(3.dp))
                                Text(
                                    text = if (item.attachmentCount == 1) "1 liite" else "${item.attachmentCount} liitettä",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = kk.accentTeal.content,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Surface(
                    onClick = onToggleAcknowledged,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(99.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = KaunokkiIcons.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Pienennä",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(Modifier.width(2.dp))
                        Icon(
                            imageVector = KaunokkiIcons.ExpandLess,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}
