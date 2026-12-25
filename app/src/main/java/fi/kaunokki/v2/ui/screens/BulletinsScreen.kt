package fi.kaunokki.v2.ui.screens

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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import fi.kaunokki.v2.data.BulletinItem
import fi.kaunokki.v2.data.TimeFormatHelper
import fi.kaunokki.v2.ui.state.KaunokkiUiState
import fi.kaunokki.v2.ui.theme.EmptyStateBox
import fi.kaunokki.v2.ui.theme.KaunokkiBadge
import fi.kaunokki.v2.ui.theme.KaunokkiCard
import fi.kaunokki.v2.ui.theme.KaunokkiDimens
import fi.kaunokki.v2.ui.theme.MainScreenTopBar
import fi.kaunokki.v2.ui.theme.KaunokkiIcons
import fi.kaunokki.v2.ui.theme.LocalKaunokkiColors
import fi.kaunokki.v2.ui.theme.TopBarCircleButton
import fi.kaunokki.v2.ui.theme.kaunokkiFilterChipBorder
import fi.kaunokki.v2.ui.theme.kaunokkiFilterChipColors
import fi.kaunokki.v2.ui.theme.kaunokkiScreenBackdrop
import android.widget.Toast
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.platform.LocalContext
import fi.kaunokki.v2.data.KaunokkiShareHelper
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import fi.kaunokki.v2.ui.theme.rememberIsLandscape
import fi.kaunokki.v2.ui.theme.TopBarMenuButton
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import fi.kaunokki.v2.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BulletinsScreen(
    state: KaunokkiUiState,
    onRefresh: () -> Unit,
    onMarkAllSeen: () -> Unit,
    onToggleAcknowledged: (String) -> Unit,
    onAcknowledgeAll: () -> Unit,
    onToggleHideAcknowledged: (Boolean) -> Unit,
    onOpenBrowserBulletins: () -> Unit,
    onOpenSettings: () -> Unit = {}
) {
    LaunchedEffect(state.bulletins) {
        if (state.bulletins.isNotEmpty()) onMarkAllSeen()
    }

    val isLandscape = rememberIsLandscape()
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
            title = stringResource(R.string.bulletins_title),
            actions = {
                if (state.unacknowledgedBulletinCount > 0) {
                    TopBarCircleButton(
                        icon = KaunokkiIcons.DoneAll,
                        contentDescription = stringResource(R.string.bulletins_minimize_all),
                        onClick = onAcknowledgeAll
                    )
                }
                TopBarCircleButton(
                    icon = KaunokkiIcons.Refresh,
                    contentDescription = stringResource(R.string.action_refresh),
                    onClick = onRefresh
                )
                TopBarMenuButton(
                    onOpenSettings = onOpenSettings,
                    onOpenBrowser = onOpenBrowserBulletins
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
                            if (state.hideAcknowledgedBulletins) {
                                stringResource(R.string.bulletins_show_minimized, acknowledgedCount)
                            } else {
                                stringResource(R.string.bulletins_hide_minimized, acknowledgedCount)
                            }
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
                        message = stringResource(R.string.bulletins_empty_message),
                        actionLabel = stringResource(R.string.action_open_in_browser),
                        onAction = onOpenBrowserBulletins
                    )
                }
                visibleBulletins.isEmpty() && !state.bulletinsLoading -> {
                    EmptyStateBox(
                        message = stringResource(R.string.bulletins_all_hidden_message),
                        actionLabel = stringResource(R.string.bulletins_show_minimized_all, acknowledgedCount),
                        onAction = { onToggleHideAcknowledged(false) }
                    )
                }
                else -> {
                    LazyVerticalGrid(
                        columns = if (isLandscape) GridCells.Adaptive(minSize = 330.dp) else GridCells.Fixed(1),
                        contentPadding = PaddingValues(start = KaunokkiDimens.ScreenHorizontalPadding, end = KaunokkiDimens.ScreenHorizontalPadding, top = 8.dp, bottom = KaunokkiDimens.ListBottomPadding),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(visibleBulletins, key = { idx, b -> "${idx}_${b.id}" }) { _, item ->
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BulletinCard(
    item: BulletinItem,
    isAcknowledged: Boolean,
    onToggleAcknowledged: () -> Unit,
    onOpenAttachments: () -> Unit
) {
    val kk = LocalKaunokkiColors.current
    val context = LocalContext.current
    val dateLabel = TimeFormatHelper.formatIsoToFiDate(item.dateIso.ifBlank { item.startIso })
    val validUntil = TimeFormatHelper.formatIsoToFiDate(item.endIso)
    val defaultTitle = stringResource(R.string.bulletin_default_title)
    val bulletinShareText = remember(item, dateLabel, validUntil, defaultTitle, context) {
        buildString {
            val heading = item.title.ifBlank { item.recipientName.ifBlank { defaultTitle } }
            append(heading)
            val meta = listOfNotNull(
                item.recipientName.takeIf { it.isNotBlank() && it != heading },
                dateLabel.takeIf { it.isNotBlank() },
                validUntil.takeIf { it.isNotBlank() }?.let { context.getString(R.string.bulletin_valid_until, it) }
            ).joinToString(" · ")
            if (meta.isNotBlank()) append("\n").append(meta)
            if (item.content.isNotBlank()) append("\n\n").append(item.content)
        }
    }

    if (isAcknowledged) {
        KaunokkiCard(
            cornerRadius = KaunokkiDimens.CardRadiusCompact,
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
                    contentDescription = stringResource(R.string.bulletin_read_cd),
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title.ifBlank { item.recipientName.ifBlank { defaultTitle } },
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
                    contentDescription = stringResource(R.string.action_expand),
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
                    val stripeX = if (layoutDirection == LayoutDirection.Rtl) size.width - stripePx else 0f
                    drawRect(
                        brush = Brush.verticalGradient(listOf(kk.accentTeal.content, kk.accentIndigo.content)),
                        topLeft = Offset(stripeX, 0f),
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
                    KaunokkiBadge(
                        text = dateLabel,
                        containerColor = kk.accentIndigo.container,
                        contentColor = kk.accentIndigo.content,
                        borderColor = kk.accentIndigo.border,
                        horizontalPadding = 10.dp
                    )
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
            if (validUntil.isNotBlank() || item.attachmentCount > 0) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (validUntil.isNotBlank()) {
                        KaunokkiBadge(
                            text = stringResource(R.string.bulletin_valid_until, validUntil),
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Normal,
                            horizontalPadding = 10.dp,
                            verticalPadding = 4.dp
                        )
                    }
                    if (item.attachmentCount > 0) {
                        KaunokkiBadge(
                            text = pluralStringResource(R.plurals.bulletin_attachments, item.attachmentCount, item.attachmentCount),
                            containerColor = kk.accentTeal.container,
                            contentColor = kk.accentTeal.content,
                            borderColor = kk.accentTeal.border,
                            leadingIcon = KaunokkiIcons.AttachFile,
                            leadingIconContentDescription = stringResource(R.string.bulletin_open_attachments_cd),
                            horizontalPadding = 8.dp,
                            verticalPadding = 4.dp,
                            onClick = onOpenAttachments
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
            ) {
                KaunokkiBadge(
                    text = stringResource(R.string.action_copy),
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    leadingIcon = KaunokkiIcons.ContentCopy,
                    horizontalPadding = 9.dp,
                    verticalPadding = 5.dp,
                    onClick = {
                        if (KaunokkiShareHelper.copyToClipboard(context, item.title.ifBlank { defaultTitle }, bulletinShareText)) {
                            Toast.makeText(context, context.getString(R.string.toast_copied_clipboard), Toast.LENGTH_SHORT).show()
                        }
                    }
                )
                KaunokkiBadge(
                    text = stringResource(R.string.action_share),
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    leadingIcon = KaunokkiIcons.Share,
                    horizontalPadding = 9.dp,
                    verticalPadding = 5.dp,
                    onClick = {
                        if (!KaunokkiShareHelper.shareText(context, item.title.ifBlank { defaultTitle }, bulletinShareText)) {
                            Toast.makeText(context, context.getString(R.string.toast_share_menu_failed), Toast.LENGTH_SHORT).show()
                        }
                    }
                )
                KaunokkiBadge(
                    text = stringResource(R.string.action_minimize),
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    leadingIcon = KaunokkiIcons.Check,
                    trailingIcon = KaunokkiIcons.ExpandLess,
                    horizontalPadding = 10.dp,
                    verticalPadding = 5.dp,
                    onClick = onToggleAcknowledged
                )
            }
        }
    }
}
