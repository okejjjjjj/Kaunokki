package fi.kaunokki.v2.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fi.kaunokki.v2.data.ChildMessageRecipients
import fi.kaunokki.v2.data.MessageAttachment
import fi.kaunokki.v2.data.MessageRecipient
import fi.kaunokki.v2.data.MessageItem
import fi.kaunokki.v2.data.MessageThreadSummary
import fi.kaunokki.v2.data.TimeFormatHelper
import fi.kaunokki.v2.ui.state.KaunokkiUiState
import fi.kaunokki.v2.ui.theme.EmptyStateBox
import fi.kaunokki.v2.ui.theme.KaunokkiBadge
import fi.kaunokki.v2.ui.theme.KaunokkiCard
import fi.kaunokki.v2.ui.theme.KaunokkiDimens
import fi.kaunokki.v2.ui.theme.MainScreenTopBar
import fi.kaunokki.v2.ui.theme.SubScreenTopBar
import fi.kaunokki.v2.ui.theme.KaunokkiConfirmDialog
import fi.kaunokki.v2.ui.theme.KaunokkiSheetActions
import fi.kaunokki.v2.ui.theme.KaunokkiIcons
import fi.kaunokki.v2.ui.theme.LocalKaunokkiColors
import fi.kaunokki.v2.ui.theme.TopBarCircleButton
import fi.kaunokki.v2.ui.theme.kaunokkiFilterChipBorder
import fi.kaunokki.v2.ui.theme.kaunokkiFilterChipColors
import fi.kaunokki.v2.ui.theme.kaunokkiScreenBackdrop
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.LocalContext
import fi.kaunokki.v2.data.KaunokkiShareHelper
import androidx.compose.material3.VerticalDivider
import androidx.compose.ui.unit.Dp
import fi.kaunokki.v2.ui.theme.rememberIsLandscape
import fi.kaunokki.v2.ui.theme.TopBarMenuButton
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import fi.kaunokki.v2.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessagesScreen(
    state: KaunokkiUiState,
    onRefresh: () -> Unit,
    onMarkAllRead: () -> Unit,
    onOpenThread: (MessageThreadSummary) -> Unit,
    onCloseThread: () -> Unit,
    onOpenAttachment: (MessageAttachment) -> Unit,
    onLoadRecipients: () -> Unit,
    onSendNewMessage: (recipients: List<MessageRecipient>, title: String, content: String, onSent: () -> Unit) -> Unit,
    onReplyToThread: (content: String, onSent: () -> Unit) -> Unit,
    onDeleteThread: () -> Unit,
    onOpenBrowserMessages: (String) -> Unit,
    onOpenSettings: () -> Unit = {}
) {
    val isLandscape = rememberIsLandscape()
    var searchQuery by remember { mutableStateOf("") }
    var showNewMessageSheet by remember { mutableStateOf(false) }

    if (!isLandscape && (state.activeThread != null || state.threadLoading)) {
        MessageThreadView(
            state = state,
            onBack = onCloseThread,
            onOpenAttachment = onOpenAttachment,
            onReplyToThread = onReplyToThread,
            onDeleteThread = onDeleteThread,
            onOpenInBrowser = { onOpenBrowserMessages("/messaging") },
            onOpenSettings = onOpenSettings
        )
        return
    }
    val filteredThreads = remember(state.messageThreads, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) state.messageThreads
        else state.messageThreads.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.senderName.contains(q, ignoreCase = true) ||
                it.preview.contains(q, ignoreCase = true)
        }
    }

    val inboxPane: @Composable (Modifier) -> Unit = { paneMod ->
    Box(modifier = paneMod) {
        Column(modifier = Modifier.fillMaxSize()) {
            MainScreenTopBar(
                title = stringResource(R.string.nav_messages),
                actions = {
                    if (state.stats.unreadThreads > 0 || state.messageThreads.any { it.unreadCount > 0 }) {
                        TopBarCircleButton(
                            icon = KaunokkiIcons.DoneAll,
                            contentDescription = stringResource(R.string.messages_mark_all_read),
                            onClick = onMarkAllRead
                        )
                    }
                    TopBarCircleButton(
                        icon = KaunokkiIcons.Refresh,
                        contentDescription = stringResource(R.string.action_refresh),
                        onClick = onRefresh
                    )
                    TopBarMenuButton(
                        onOpenSettings = onOpenSettings,
                        onOpenBrowser = { onOpenBrowserMessages("/messaging") }
                    )
                }
            )

            if (state.messagesLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(stringResource(R.string.messages_search_placeholder)) },
                singleLine = true,
                leadingIcon = { Icon(KaunokkiIcons.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(KaunokkiIcons.Close, contentDescription = stringResource(R.string.action_clear))
                        }
                    }
                },
                shape = RoundedCornerShape(KaunokkiDimens.CardRadiusCompact),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            )

            PullToRefreshBox(
                isRefreshing = state.messagesLoading,
                onRefresh = onRefresh,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (filteredThreads.isEmpty() && !state.messagesLoading) {
                    EmptyStateBox(
                        message = if (searchQuery.isBlank()) {
                            stringResource(R.string.messages_empty)
                        } else {
                            stringResource(R.string.messages_no_search_results)
                        },
                        actionLabel = if (searchQuery.isBlank()) stringResource(R.string.action_open_in_browser) else null,
                        onAction = if (searchQuery.isBlank()) ({ onOpenBrowserMessages("/messaging") }) else null
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = KaunokkiDimens.ScreenHorizontalPadding, end = KaunokkiDimens.ScreenHorizontalPadding, top = 4.dp, bottom = KaunokkiDimens.ListBottomPaddingWithFab),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(filteredThreads, key = { idx, t -> "${idx}_${t.threadId}" }) { _, thread ->
                            MessageThreadCard(thread = thread, onClick = { onOpenThread(thread) })
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                showNewMessageSheet = true
                onLoadRecipients()
            },
            shape = RoundedCornerShape(KaunokkiDimens.CardRadius),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        ) {
            Icon(KaunokkiIcons.Add, contentDescription = stringResource(R.string.messages_compose_cd))
        }
    }
    }

    if (isLandscape) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .kaunokkiScreenBackdrop()
        ) {
            inboxPane(
                Modifier
                    .weight(0.40f)
                    .fillMaxHeight()
            )
            VerticalDivider(
                thickness = 0.8.dp,
                color = LocalKaunokkiColors.current.subtleBorder
            )
            Box(
                modifier = Modifier
                    .weight(0.60f)
                    .fillMaxHeight()
            ) {
                if (state.activeThread != null || state.threadLoading) {
                    MessageThreadView(
                        state = state,
                        onBack = onCloseThread,
                        onOpenAttachment = onOpenAttachment,
                        onReplyToThread = onReplyToThread,
                        onDeleteThread = onDeleteThread,
                        onOpenInBrowser = { onOpenBrowserMessages("/messaging") },
                        maxBubbleWidth = 460.dp,
                        onOpenSettings = onOpenSettings
                    )
                } else {
                    EmptyStateBox(
                        title = stringResource(R.string.messages_select_thread_title),
                        message = stringResource(R.string.messages_select_thread_hint)
                    )
                }
            }
        }
    } else {
        inboxPane(
            Modifier
                .fillMaxSize()
                .kaunokkiScreenBackdrop()
        )
    }

    if (showNewMessageSheet) {
        NewMessageComposeSheet(
            recipientGroups = state.messageRecipients,
            recipientsLoading = state.recipientsLoading,
            isSending = state.messageSending,
            onRefreshRecipients = onLoadRecipients,
            onDismiss = { if (!state.messageSending) showNewMessageSheet = false },
            onSend = { recipients, title, content ->
                onSendNewMessage(recipients, title, content) {
                    showNewMessageSheet = false
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun NewMessageComposeSheet(
    recipientGroups: List<ChildMessageRecipients>,
    recipientsLoading: Boolean,
    isSending: Boolean,
    onRefreshRecipients: () -> Unit,
    onDismiss: () -> Unit,
    onSend: (recipients: List<MessageRecipient>, title: String, content: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val selectedRecipients = remember { mutableStateListOf<MessageRecipient>() }
    var recipientFilter by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        if (recipientGroups.isEmpty() && !recipientsLoading) {
            onRefreshRecipients()
        }
    }

    val canSend = !isSending &&
        selectedRecipients.isNotEmpty() &&
        title.trim().isNotEmpty() &&
        title.length <= 150 &&
        content.trim().isNotEmpty() &&
        content.length <= 5000

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.messages_new_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                if (selectedRecipients.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.messages_selected_count, selectedRecipients.size),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.messages_recipients_label),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                val totalRecCount = remember(recipientGroups) { recipientGroups.sumOf { it.recipients.size } }
                if (totalRecCount > 6) {
                    OutlinedTextField(
                        value = recipientFilter,
                        onValueChange = { recipientFilter = it },
                        placeholder = { Text(stringResource(R.string.messages_filter_recipients_placeholder)) },
                        singleLine = true,
                        leadingIcon = { Icon(KaunokkiIcons.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (recipientFilter.isNotEmpty()) {
                                IconButton(onClick = { recipientFilter = "" }) {
                                    Icon(KaunokkiIcons.Close, contentDescription = stringResource(R.string.action_clear), modifier = Modifier.size(16.dp))
                                }
                            }
                        },
                        shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (recipientsLoading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                } else if (recipientGroups.isEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.messages_recipients_load_error),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                        TextButton(
                            onClick = onRefreshRecipients,
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                        ) {
                            Icon(KaunokkiIcons.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.action_retry), fontWeight = FontWeight.SemiBold)
                        }
                    }
                } else {
                    val q = recipientFilter.trim()
                    recipientGroups.forEach { group ->
                        val visibleRecs = if (q.isEmpty()) {
                            group.recipients
                        } else {
                            group.recipients.filter { it.name.contains(q, ignoreCase = true) }
                        }
                        if (visibleRecs.isNotEmpty()) {
                            if (recipientGroups.size > 1 && group.childName.isNotBlank()) {
                                Text(
                                    text = group.childName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                visibleRecs.forEach { rec ->
                                    val isSel = selectedRecipients.any { it.id == rec.id && it.type == rec.type }
                                    FilterChip(
                                        selected = isSel,
                                        onClick = {
                                            if (isSel) {
                                                selectedRecipients.removeAll { it.id == rec.id && it.type == rec.type }
                                            } else {
                                                selectedRecipients.add(rec)
                                            }
                                        },
                                        label = { Text(rec.name, style = MaterialTheme.typography.labelMedium) },
                                        colors = kaunokkiFilterChipColors(),
                                        border = kaunokkiFilterChipBorder(isSel)
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = LocalKaunokkiColors.current.subtleBorder)

                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 150) title = it },
                    label = { Text(stringResource(R.string.messages_subject_label)) },
                    singleLine = true,
                    enabled = !isSending,
                    shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = content,
                    onValueChange = { if (it.length <= 5000) content = it },
                    label = { Text(stringResource(R.string.messages_body_label)) },
                    enabled = !isSending,
                    minLines = 5,
                    maxLines = 10,
                    supportingText = {
                        Text(
                            text = "${content.length} / 5000",
                            style = MaterialTheme.typography.labelSmall
                        )
                    },
                    shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            val missingHint = when {
                isSending -> null
                selectedRecipients.isEmpty() -> stringResource(R.string.messages_validation_recipient)
                title.trim().isEmpty() -> stringResource(R.string.messages_validation_subject)
                content.trim().isEmpty() -> stringResource(R.string.messages_validation_body)
                else -> null
            }
            if (missingHint != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = missingHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(10.dp))
            KaunokkiSheetActions(
                onCancel = onDismiss,
                confirmLabel = if (isSending) stringResource(R.string.messages_sending) else stringResource(R.string.messages_send_action),
                confirmEnabled = canSend,
                onConfirm = {
                    if (canSend) {
                        onSend(selectedRecipients.toList(), title.trim(), content.trim())
                    }
                }
            )
        }
    }
}

@Composable
private fun MessageThreadCard(
    thread: MessageThreadSummary,
    onClick: () -> Unit
) {
    val isUnread = thread.unreadCount > 0

    val kk = LocalKaunokkiColors.current

    if (!isUnread) {
        val shortDate = TimeFormatHelper.formatIsoToFiDate(thread.newestSaved)
        KaunokkiCard(cornerRadius = KaunokkiDimens.CardRadiusCompact, onClick = onClick) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = thread.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = listOfNotNull(
                        thread.senderName.takeIf { it.isNotBlank() },
                        if (thread.messageCount > 1) pluralStringResource(R.plurals.messages_count, thread.messageCount, thread.messageCount) else null
                    ).joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (thread.attachmentCount > 0) {
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        KaunokkiIcons.AttachFile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                }
                if (shortDate.isNotBlank()) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = shortDate,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        return
    }

    val dateText = TimeFormatHelper.formatIsoToFiDateTime(thread.newestSaved)
    KaunokkiCard(
        cornerRadius = KaunokkiDimens.CardRadius,
        gradientColors = listOf(kk.todayCardStart, kk.todayCardEnd),
        borderColor = MaterialTheme.colorScheme.primary,
        borderWidth = 1.4.dp,
        onClick = onClick
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = thread.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (thread.senderName.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = thread.senderName,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (thread.preview.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = thread.preview,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (thread.messageCount > 1 || thread.attachmentCount > 0) {
                Spacer(Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (thread.messageCount > 1) {
                        KaunokkiBadge(
                            text = pluralStringResource(R.plurals.messages_count, thread.messageCount, thread.messageCount),
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Normal,
                            horizontalPadding = 8.dp,
                            verticalPadding = 2.dp
                        )
                    }
                    if (thread.attachmentCount > 0) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                KaunokkiIcons.AttachFile,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(2.dp))
                            Text(
                                text = "${thread.attachmentCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MessageThreadView(
    state: KaunokkiUiState,
    onBack: () -> Unit,
    onOpenAttachment: (MessageAttachment) -> Unit,
    onReplyToThread: (content: String, onSent: () -> Unit) -> Unit,
    onDeleteThread: () -> Unit,
    onOpenInBrowser: () -> Unit,
    maxBubbleWidth: Dp = 330.dp,
    onOpenSettings: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val detail = state.activeThread
    var replyText by remember(detail?.threadId) { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .kaunokkiScreenBackdrop()
            .imePadding()
    ) {
        val defaultThreadTitle = stringResource(R.string.messages_thread_default_title)
        SubScreenTopBar(
            title = state.activeThreadTitle.ifBlank { defaultThreadTitle },
            subtitle = detail?.participants?.takeIf { it.isNotEmpty() }?.joinToString(", "),
            onBack = onBack,
            onOpenBrowser = onOpenInBrowser,
            onOpenSettings = onOpenSettings,
            trailingAction = if (detail != null) {
                {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TopBarCircleButton(
                            icon = KaunokkiIcons.Share,
                            contentDescription = stringResource(R.string.messages_share_thread_cd),
                            onClick = {
                                val title = state.activeThreadTitle.ifBlank { defaultThreadTitle }
                                val body = buildString {
                                    append(title)
                                    if (detail.participants.isNotEmpty()) {
                                        append("\n").append(detail.participants.joinToString(", "))
                                    }
                                    detail.messages.forEach { m ->
                                        append("\n\n")
                                        val hdr = listOf(
                                            m.senderName.trim(),
                                            TimeFormatHelper.formatIsoToFiDateTime(m.saved)
                                        ).filter { it.isNotBlank() }.joinToString(" · ")
                                        if (hdr.isNotBlank()) append(hdr).append("\n")
                                        append(m.content)
                                    }
                                }
                                if (!KaunokkiShareHelper.shareText(context, title, body)) {
                                    Toast.makeText(context, context.getString(R.string.toast_share_menu_failed), Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                        TopBarCircleButton(
                            icon = KaunokkiIcons.Delete,
                            contentDescription = stringResource(R.string.messages_delete_thread_cd),
                            onClick = { confirmDelete = true }
                        )
                    }
                }
            } else null
        )

        if (state.threadLoading || state.messageSending) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        if (detail != null) {
            val threadListState = rememberLazyListState()
            LaunchedEffect(detail.threadId, detail.messages.size) {
                if (detail.messages.isNotEmpty()) {
                    threadListState.scrollToItem(detail.messages.lastIndex)
                }
            }
            LazyColumn(
                state = threadListState,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                itemsIndexed(detail.messages, key = { idx, m -> "${idx}_${m.id}" }) { _, msg ->
                    MessageBubble(msg = msg, onOpenAttachment = onOpenAttachment, maxBubbleWidth = maxBubbleWidth)
                }
            }

            if (!detail.denyReply) {
                val canSendReply = !state.messageSending && replyText.trim().isNotEmpty() && replyText.length <= 5000
                HorizontalDivider(color = LocalKaunokkiColors.current.subtleBorder)
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (detail.massThread) {
                            Text(
                                text = stringResource(R.string.messages_mass_thread_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = replyText,
                                onValueChange = { if (it.length <= 5000) replyText = it },
                                placeholder = { Text(stringResource(R.string.messages_reply_placeholder)) },
                                enabled = !state.messageSending,
                                maxLines = 4,
                                shape = RoundedCornerShape(KaunokkiDimens.CardRadiusCompact),
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                onClick = {
                                    if (canSendReply) {
                                        onReplyToThread(replyText.trim()) {
                                            replyText = ""
                                        }
                                    }
                                },
                                enabled = canSendReply,
                                shape = CircleShape,
                                color = if (canSendReply) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (state.messageSending) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                    } else {
                                        Icon(
                                            imageVector = KaunokkiIcons.Send,
                                            contentDescription = stringResource(R.string.messages_send_reply_cd),
                                            tint = if (canSendReply) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmDelete && detail != null) {
        val threadTitleForDelete = state.activeThreadTitle.ifBlank { stringResource(R.string.messages_thread_default_title) }
        KaunokkiConfirmDialog(
            title = stringResource(R.string.messages_delete_dialog_title),
            text = stringResource(R.string.messages_delete_dialog_text, threadTitleForDelete),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = {
                confirmDelete = false
                onDeleteThread()
            },
            onDismiss = { confirmDelete = false }
        )
    }
}

@Composable
private fun MessageBubble(
    msg: MessageItem,
    onOpenAttachment: (MessageAttachment) -> Unit,
    maxBubbleWidth: Dp = 330.dp
) {
    val kk = LocalKaunokkiColors.current
    val context = LocalContext.current
    val bg = if (msg.isOutgoing) kk.outgoingBubble else kk.incomingBubble
    val fg = if (msg.isOutgoing) kk.onOutgoingBubble else kk.onIncomingBubble

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (msg.isOutgoing) Alignment.End else Alignment.Start
    ) {
        Surface(
            color = bg,
            shape = RoundedCornerShape(KaunokkiDimens.CardRadius),
            border = if (msg.isOutgoing) BorderStroke(1.dp, kk.subtleBorder) else null,
            modifier = Modifier.widthIn(max = maxBubbleWidth)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                if (msg.senderName.isNotBlank()) {
                    Text(
                        text = msg.senderName,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = fg.copy(alpha = 0.85f)
                    )
                    Spacer(Modifier.height(4.dp))
                }
                Text(text = msg.content, style = MaterialTheme.typography.bodyMedium, color = fg)
                if (msg.attachments.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    msg.attachments.forEach { att ->
                        Surface(
                            onClick = { onOpenAttachment(att) },
                            color = fg.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(KaunokkiDimens.GridCellRadius),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(KaunokkiIcons.AttachFile, contentDescription = null, tint = fg, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = att.fileName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = fg,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
                val ts = TimeFormatHelper.formatIsoToFiDateTime(msg.saved)
                val msgShareText = remember(msg, ts) {
                    buildString {
                        val hdr = listOf(msg.senderName.trim(), ts).filter { it.isNotBlank() }.joinToString(" · ")
                        if (hdr.isNotBlank()) append(hdr).append("\n\n")
                        append(msg.content)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = KaunokkiIcons.ContentCopy,
                            contentDescription = stringResource(R.string.messages_copy_message_cd),
                            tint = fg.copy(alpha = 0.72f),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    if (KaunokkiShareHelper.copyToClipboard(context, context.getString(R.string.messages_body_label), msgShareText)) {
                                        Toast.makeText(context, context.getString(R.string.messages_copied_toast), Toast.LENGTH_SHORT).show()
                                    }
                                }
                                .padding(5.dp)
                                .size(15.dp)
                        )
                        Icon(
                            imageVector = KaunokkiIcons.Share,
                            contentDescription = stringResource(R.string.messages_share_message_cd),
                            tint = fg.copy(alpha = 0.72f),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    KaunokkiShareHelper.shareText(
                                        context,
                                        msg.senderName.ifBlank { context.getString(R.string.messages_body_label) },
                                        msgShareText
                                    )
                                }
                                .padding(5.dp)
                                .size(15.dp)
                        )
                    }
                    if (ts.isNotBlank()) {
                        Text(
                            text = ts,
                            style = MaterialTheme.typography.labelSmall,
                            color = fg.copy(alpha = 0.72f)
                        )
                    }
                }
            }
        }
    }
}
