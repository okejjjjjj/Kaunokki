package fi.kaunokki.v2.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import fi.kaunokki.v2.data.BackupPersonInfo
import fi.kaunokki.v2.data.ChildInfo
import fi.kaunokki.v2.data.ChildProfileInfo
import fi.kaunokki.v2.data.GuardianContactInfo
import fi.kaunokki.v2.ui.state.KaunokkiUiState
import fi.kaunokki.v2.ui.theme.EmptyStateBox
import fi.kaunokki.v2.ui.theme.KaunokkiConfirmDialog
import fi.kaunokki.v2.ui.theme.KaunokkiSheetActions
import fi.kaunokki.v2.ui.theme.KaunokkiCard
import fi.kaunokki.v2.ui.theme.KaunokkiDimens
import fi.kaunokki.v2.ui.theme.kaunokkiSwitchColors
import fi.kaunokki.v2.ui.theme.kaunokkiScreenBackdrop
import fi.kaunokki.v2.ui.theme.KaunokkiIcons
import fi.kaunokki.v2.ui.theme.LocalKaunokkiColors
import fi.kaunokki.v2.ui.theme.SubScreenTopBar
import android.widget.Toast
import fi.kaunokki.v2.data.KaunokkiShareHelper
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import fi.kaunokki.v2.R

private fun dialPhoneNumber(context: Context, rawPhone: String) {
    val cleaned = rawPhone.trim()
    if (cleaned.isEmpty()) return
    runCatching {
        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", cleaned, null)))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ContactsSubScreen(
    state: KaunokkiUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSelectChild: (String) -> Unit,
    onCycleChild: () -> Unit,
    onSaveGuardian: (childId: String, GuardianContactInfo) -> Unit,
    onSaveBackupPerson: (childId: String, existing: BackupPersonInfo?, firstName: String, lastName: String, phone: String) -> Unit,
    onDeleteBackupPerson: (childId: String, String) -> Unit,
    onOpenBrowser: () -> Unit,
    onOpenSettings: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val kk = LocalKaunokkiColors.current

    var editingGuardian by remember { mutableStateOf<Pair<String, GuardianContactInfo>?>(null) }
    var editingBackup by remember { mutableStateOf<Triple<Boolean, String, BackupPersonInfo?>>(Triple(false, "", null)) }

    val visibleCentres = remember(state.centres, state.selectedChildId) {
        if (state.selectedChildId.isBlank()) {
            state.centres
        } else {
            val filtered = state.centres.mapNotNull { c ->
                val matchingGroups = c.groups.filter { g -> g.children.any { it.childId == state.selectedChildId } }
                if (matchingGroups.isNotEmpty()) c.copy(groups = matchingGroups) else null
            }
            filtered.ifEmpty { state.centres }
        }
    }
    val profilesToShow: List<Pair<ChildInfo?, ChildProfileInfo>> = remember(
        state.children,
        state.selectedChildId,
        state.childProfilesById,
        state.childProfileInfo
    ) {
        if (state.selectedChildId.isBlank() && state.children.size > 1) {
            state.children.mapNotNull { child ->
                state.childProfilesById[child.id]?.let { child to it }
            }.ifEmpty {
                state.childProfileInfo?.let { listOf(state.activeChild to it) } ?: emptyList()
            }
        } else {
            val active = state.activeChild
            val prof = active?.id?.let { state.childProfilesById[it] } ?: state.childProfileInfo
            if (prof != null) listOf(active to prof) else emptyList()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .kaunokkiScreenBackdrop()
    ) {
        SubScreenTopBar(
            title = stringResource(R.string.hub_contacts_title),
            onBack = onBack,
            onRefresh = onRefresh,
            onOpenBrowser = onOpenBrowser,
            onOpenSettings = onOpenSettings,
            showChildSwitcher = state.showChildSwitcher,
            children = state.children,
            selectedChildId = state.selectedChildId,
            onCycleChild = onCycleChild,
            onSelectChild = onSelectChild
        )
        if (state.contactsLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

        PullToRefreshBox(
            isRefreshing = state.contactsLoading,
            onRefresh = onRefresh,
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 760.dp)
                .fillMaxWidth()
                .align(Alignment.CenterHorizontally)
        ) {
            if (visibleCentres.isEmpty() && profilesToShow.isEmpty() && !state.contactsLoading) {
                EmptyStateBox(
                    message = stringResource(R.string.contacts_empty_message),
                    actionLabel = stringResource(R.string.action_retry),
                    onAction = onRefresh
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = KaunokkiDimens.ScreenHorizontalPadding, end = KaunokkiDimens.ScreenHorizontalPadding, top = 12.dp, bottom = KaunokkiDimens.ListBottomPadding),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
            itemsIndexed(visibleCentres, key = { idx, c -> "${idx}_${c.centreName}" }) { _, c ->
                KaunokkiCard(cornerRadius = KaunokkiDimens.CardRadius, borderWidth = 1.dp) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = c.centreName.ifBlank { stringResource(R.string.nav_daycare) },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (c.openTimes.isNotBlank() || c.openType.isNotBlank()) {
                            Text(
                                text = listOf(c.openType, c.openTimes).filter { it.isNotBlank() }.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (c.centreAddress.isNotBlank()) {
                            ActionInfoRow(
                                icon = KaunokkiIcons.LocationOn,
                                label = stringResource(R.string.contacts_address_label),
                                value = c.centreAddress,
                                onClick = {
                                    val uri = Uri.parse("geo:0,0?q=" + Uri.encode(c.centreAddress))
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                                }
                            )
                        }
                        if (c.centrePhone.isNotBlank()) {
                            ActionInfoRow(
                                icon = KaunokkiIcons.Phone,
                                label = stringResource(R.string.nav_daycare),
                                value = c.centrePhone,
                                onClick = {
                                    dialPhoneNumber(context, c.centrePhone)
                                }
                            )
                        }
                        if (c.managerName.isNotBlank()) {
                            ActionInfoRow(
                                icon = KaunokkiIcons.Phone,
                                label = stringResource(R.string.contacts_manager_label, c.managerName),
                                value = c.managerPhone.ifBlank { "—" },
                                onClick = {
                                    if (c.managerPhone.isNotBlank()) {
                                        dialPhoneNumber(context, c.managerPhone)
                                    }
                                }
                            )
                        }

                        c.groups.forEach { g ->
                            HorizontalDivider(color = kk.subtleBorder)
                            Text(
                                text = stringResource(R.string.contacts_group_name, g.groupName),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (g.openTimes.isNotEmpty()) {
                                Text(
                                    text = g.openTimes.joinToString(", "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (g.groupPhone.isNotBlank()) {
                                ActionInfoRow(
                                    icon = KaunokkiIcons.Phone,
                                    label = stringResource(R.string.contacts_group_phone_label),
                                    value = g.groupPhone,
                                    onClick = {
                                        dialPhoneNumber(context, g.groupPhone)
                                    }
                                )
                            }
                            g.children.forEach { kid ->
                                val range = listOf(kid.start, kid.end).filter { it.isNotBlank() }.joinToString(" – ")
                                Text(
                                    text = stringResource(R.string.contacts_child_placement, kid.childName, range),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            val multiProfiles = profilesToShow.size > 1
            profilesToShow.forEach { (childInfo, profile) ->
                val namedChild = multiProfiles && childInfo != null
                if (profile.allergy.isNotBlank() || profile.guardians.isNotEmpty()) {
                    item(key = "family_guardians_card_${profile.childId}") {
                        KaunokkiCard(cornerRadius = KaunokkiDimens.CardRadius, borderWidth = 1.dp) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = if (namedChild && childInfo != null) {
                                        stringResource(R.string.contacts_guardians_title_child, childInfo.displayName)
                                    } else {
                                        stringResource(R.string.contacts_guardians_title)
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (profile.allergy.isNotBlank()) {
                                    Surface(
                                        color = kk.warnContainer,
                                        shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = stringResource(R.string.contacts_allergy_label, profile.allergy),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = kk.warnOnContainer,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }
                                profile.guardians.forEach { g ->
                                    HorizontalDivider(color = kk.subtleBorder)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(g.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            if (g.address.isNotBlank()) {
                                                Text(g.address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                        IconButton(onClick = { editingGuardian = profile.childId to g }) {
                                            Icon(
                                                KaunokkiIcons.Edit,
                                                contentDescription = stringResource(R.string.contacts_edit_guardian_cd),
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    }
                                    if (g.email.isNotBlank()) {
                                        ActionInfoRow(
                                            icon = KaunokkiIcons.Email,
                                            label = stringResource(R.string.contacts_email_label),
                                            value = g.email,
                                            onClick = {
                                                if (!KaunokkiShareHelper.openEmail(context, g.email)) {
                                                    Toast.makeText(context, context.getString(R.string.toast_email_app_missing), Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        )
                                    }
                                    if (g.phone.isNotBlank()) {
                                        ActionInfoRow(
                                            icon = KaunokkiIcons.Phone,
                                            label = stringResource(R.string.contacts_phone_label),
                                            value = g.phone,
                                            onClick = {
                                                dialPhoneNumber(context, g.phone)
                                            }
                                        )
                                    }
                                    if (g.workPhone.isNotBlank()) {
                                        ActionInfoRow(
                                            icon = KaunokkiIcons.Phone,
                                            label = stringResource(R.string.contacts_work_phone_label),
                                            value = g.workPhone,
                                            onClick = {
                                                dialPhoneNumber(context, g.workPhone)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "family_backups_card_${profile.childId}") {
                    KaunokkiCard(cornerRadius = KaunokkiDimens.CardRadius, borderWidth = 1.dp) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (namedChild && childInfo != null) {
                                        stringResource(R.string.contacts_backups_title_child, childInfo.displayName)
                                    } else {
                                        stringResource(R.string.contacts_backups_title)
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                TextButton(onClick = { editingBackup = Triple(true, profile.childId, null) }) {
                                    Icon(KaunokkiIcons.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(stringResource(R.string.action_add))
                                }
                            }
                            if (profile.backupPersons.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.contacts_backups_empty),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                profile.backupPersons.forEach { bp ->
                                    HorizontalDivider(color = kk.subtleBorder)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(bp.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            if (bp.phone.isNotBlank()) {
                                                Text(bp.phone, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                        if (bp.phone.isNotBlank()) {
                                            IconButton(
                                                onClick = {
                                                    dialPhoneNumber(context, bp.phone)
                                                }
                                            ) {
                                                Icon(
                                                    KaunokkiIcons.Phone,
                                                    contentDescription = stringResource(R.string.action_call),
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(19.dp)
                                                )
                                            }
                                        }
                                        IconButton(onClick = { editingBackup = Triple(true, profile.childId, bp) }) {
                                            Icon(
                                                KaunokkiIcons.Edit,
                                                contentDescription = stringResource(R.string.contacts_edit_backup_cd),
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(19.dp)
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
            }
        }
    }

    editingGuardian?.let { (cid, g) ->
        GuardianEditorSheet(
            guardian = g,
            onDismiss = { editingGuardian = null },
            onSave = { updated ->
                onSaveGuardian(cid, updated)
                editingGuardian = null
            }
        )
    }

    if (editingBackup.first) {
        val targetCid = editingBackup.second
        val existingBp = editingBackup.third
        BackupPersonEditorSheet(
            existing = existingBp,
            onDismiss = { editingBackup = Triple(false, "", null) },
            onSave = { first, last, phone ->
                onSaveBackupPerson(targetCid, existingBp, first, last, phone)
                editingBackup = Triple(false, "", null)
            },
            onDelete = { id ->
                onDeleteBackupPerson(targetCid, id)
                editingBackup = Triple(false, "", null)
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GuardianEditorSheet(
    guardian: GuardianContactInfo,
    onDismiss: () -> Unit,
    onSave: (GuardianContactInfo) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var phone by remember(guardian.personId) { mutableStateOf(guardian.phone) }
    var workPhone by remember(guardian.personId) { mutableStateOf(guardian.workPhone) }
    var email by remember(guardian.personId) { mutableStateOf(guardian.email) }
    var street by remember(guardian.personId) { mutableStateOf(guardian.streetAddress) }
    var postal by remember(guardian.personId) { mutableStateOf(guardian.postalCode) }
    var city by remember(guardian.personId) { mutableStateOf(guardian.city) }
    var allowPush by remember(guardian.personId) { mutableStateOf(guardian.allowPushMessage) }
    var allowEmail by remember(guardian.personId) { mutableStateOf(guardian.allowEmailMessage) }

    val focusManager = LocalFocusManager.current
    val nextAction = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) })
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.contacts_edit_guardian_cd),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = guardian.name,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it },
                label = { Text(stringResource(R.string.contacts_phone_number_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Next),
                keyboardActions = nextAction,
                shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = workPhone,
                onValueChange = { workPhone = it },
                label = { Text(stringResource(R.string.contacts_work_phone_optional_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Next),
                keyboardActions = nextAction,
                shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text(stringResource(R.string.contacts_email_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                keyboardActions = nextAction,
                shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = street,
                onValueChange = { street = it },
                label = { Text(stringResource(R.string.contacts_street_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                keyboardActions = nextAction,
                shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = postal,
                    onValueChange = { postal = it },
                    label = { Text(stringResource(R.string.contacts_postal_code_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                    keyboardActions = nextAction,
                    shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                    modifier = Modifier.weight(0.45f)
                )
                OutlinedTextField(
                    value = city,
                    onValueChange = { city = it },
                    label = { Text(stringResource(R.string.contacts_city_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                    shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                    modifier = Modifier.weight(0.55f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(stringResource(R.string.contacts_push_notifications), style = MaterialTheme.typography.bodyMedium)
                Switch(checked = allowPush, onCheckedChange = { allowPush = it }, colors = kaunokkiSwitchColors())
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(stringResource(R.string.contacts_email_notifications), style = MaterialTheme.typography.bodyMedium)
                Switch(checked = allowEmail, onCheckedChange = { allowEmail = it }, colors = kaunokkiSwitchColors())
            }

            Spacer(Modifier.height(4.dp))
            KaunokkiSheetActions(
                onCancel = onDismiss,
                confirmLabel = stringResource(R.string.action_save),
                onConfirm = {
                    val fullAddr = listOf(
                        street.trim(),
                        listOf(postal.trim(), city.trim()).filter { it.isNotBlank() }.joinToString(" ")
                    ).filter { it.isNotBlank() }.joinToString(", ")
                    onSave(
                        guardian.copy(
                            phone = phone.trim(),
                            workPhone = workPhone.trim(),
                            email = email.trim(),
                            streetAddress = street.trim(),
                            postalCode = postal.trim(),
                            city = city.trim(),
                            address = fullAddr,
                            allowPushMessage = allowPush,
                            allowEmailMessage = allowEmail
                        )
                    )
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BackupPersonEditorSheet(
    existing: BackupPersonInfo?,
    onDismiss: () -> Unit,
    onSave: (firstName: String, lastName: String, phone: String) -> Unit,
    onDelete: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var firstName by remember(existing?.id) { mutableStateOf(existing?.firstName ?: "") }
    var lastName by remember(existing?.id) { mutableStateOf(existing?.lastName ?: "") }
    var phone by remember(existing?.id) { mutableStateOf(existing?.phone ?: "") }
    var confirmDelete by remember { mutableStateOf(false) }
    val valid = firstName.trim().isNotBlank() && lastName.trim().isNotBlank() && phone.trim().isNotBlank()

    val focusManager = LocalFocusManager.current
    val nextAction = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) })
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (existing == null) stringResource(R.string.contacts_add_backup_title) else stringResource(R.string.contacts_edit_backup_cd),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            OutlinedTextField(
                value = firstName,
                onValueChange = { firstName = it },
                label = { Text(stringResource(R.string.contacts_first_name_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                keyboardActions = nextAction,
                shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = lastName,
                onValueChange = { lastName = it },
                label = { Text(stringResource(R.string.contacts_last_name_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                keyboardActions = nextAction,
                shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it },
                label = { Text(stringResource(R.string.contacts_phone_number_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                modifier = Modifier.fillMaxWidth()
            )

            if (existing != null && existing.id.isNotBlank()) {
                HorizontalDivider()
                TextButton(onClick = { confirmDelete = true }) {
                    Icon(KaunokkiIcons.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.contacts_delete_backup_button), color = MaterialTheme.colorScheme.error)
                }
            }

            KaunokkiSheetActions(
                onCancel = onDismiss,
                confirmLabel = stringResource(R.string.action_save),
                confirmEnabled = valid,
                onConfirm = { if (valid) onSave(firstName.trim(), lastName.trim(), phone.trim()) }
            )
        }
    }

    if (confirmDelete && existing != null && existing.id.isNotBlank()) {
        KaunokkiConfirmDialog(
            title = stringResource(R.string.contacts_delete_backup_title),
            text = stringResource(R.string.contacts_delete_backup_confirm, existing.displayName),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = {
                confirmDelete = false
                onDelete(existing.id)
            },
            onDismiss = { confirmDelete = false }
        )
    }
}

@Composable
private fun ActionInfoRow(
    icon: ImageVector,
    label: String,
    value: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DiscussionsSubScreen(
    state: KaunokkiUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpenBrowser: () -> Unit,
    onOpenSettings: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .kaunokkiScreenBackdrop()
    ) {
        SubScreenTopBar(stringResource(R.string.hub_discussions_title), onBack, onRefresh, onOpenBrowser, onOpenSettings = onOpenSettings)
        if (state.discussionsLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

        PullToRefreshBox(
            isRefreshing = state.discussionsLoading,
            onRefresh = onRefresh,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (state.discussions.isEmpty() && !state.discussionsLoading) {
                EmptyStateBox(
                    message = stringResource(R.string.discussions_empty_message),
                    actionLabel = stringResource(R.string.action_open_in_browser),
                    onAction = onOpenBrowser
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = KaunokkiDimens.ScreenHorizontalPadding, end = KaunokkiDimens.ScreenHorizontalPadding, top = 12.dp, bottom = KaunokkiDimens.ListBottomPadding),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
            itemsIndexed(state.discussions, key = { idx, d -> "${idx}_${d.childId}" }) { _, item ->
                KaunokkiCard(cornerRadius = KaunokkiDimens.CardRadius, borderWidth = 1.dp) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(item.childName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = if (item.bookableTimesAvailable) {
                                        stringResource(R.string.discussions_times_available)
                                    } else {
                                        stringResource(R.string.discussions_no_times_available)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = if (item.bookedTimesInFuture > 0) {
                                        pluralStringResource(R.plurals.discussions_active_bookings, item.bookedTimesInFuture, item.bookedTimesInFuture)
                                    } else {
                                        stringResource(R.string.discussions_no_active_bookings)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                        item.discussionsSummary.forEach { s ->
                            Text(text = "• $s", style = MaterialTheme.typography.bodyMedium)
                        }
                        if (item.bookableTimesAvailable) {
                            Button(
                                onClick = onOpenBrowser,
                                shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(stringResource(R.string.discussions_book_in_browser))
                            }
                        }
                    }
                }
            }
        }
            }
        }
    }
}
