package fi.kaunokki.v2.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import fi.kaunokki.v2.data.MealMenuPresets
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import fi.kaunokki.v2.data.ShiftTemplate
import fi.kaunokki.v2.data.ThemeMode
import fi.kaunokki.v2.data.AppLanguage
import fi.kaunokki.v2.ui.state.KaunokkiUiState
import fi.kaunokki.v2.ui.theme.EmptyStateBox
import fi.kaunokki.v2.ui.theme.KaunokkiBadge
import fi.kaunokki.v2.ui.theme.KaunokkiCard
import fi.kaunokki.v2.ui.theme.KaunokkiDimens
import fi.kaunokki.v2.ui.theme.KaunokkiConfirmDialog
import androidx.core.content.pm.PackageInfoCompat
import fi.kaunokki.v2.ui.theme.kaunokkiFilterChipBorder
import fi.kaunokki.v2.ui.theme.kaunokkiFilterChipColors
import fi.kaunokki.v2.ui.theme.kaunokkiScreenBackdrop
import fi.kaunokki.v2.ui.theme.kaunokkiSwitchColors
import fi.kaunokki.v2.ui.theme.KaunokkiIcons
import fi.kaunokki.v2.ui.theme.LocalKaunokkiColors
import fi.kaunokki.v2.ui.theme.SubScreenTopBar
import android.widget.Toast
import fi.kaunokki.v2.data.KaunokkiLinks
import androidx.compose.foundation.layout.widthIn
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.runtime.DisposableEffect
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import fi.kaunokki.v2.ui.theme.KaunokkiBanner
import androidx.compose.ui.res.stringResource
import fi.kaunokki.v2.R
import androidx.compose.ui.text.style.TextOverflow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PermissionsSubScreen(
    state: KaunokkiUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpenBrowser: () -> Unit,
    onOpenSettings: (() -> Unit)? = null
) {
    val bundle = state.permissionsBundle

    Column(
        modifier = Modifier
            .fillMaxSize()
            .kaunokkiScreenBackdrop()
    ) {
        SubScreenTopBar(stringResource(R.string.hub_permissions_title), onBack, onRefresh, onOpenBrowser, onOpenSettings = onOpenSettings)
        if (state.permissionsLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

        PullToRefreshBox(
            isRefreshing = state.permissionsLoading,
            onRefresh = onRefresh,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (bundle.isEmpty && !state.permissionsLoading) {
            EmptyStateBox(
                message = stringResource(R.string.permissions_empty_message),
                actionLabel = stringResource(R.string.action_open_in_browser),
                onAction = onOpenBrowser
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = KaunokkiDimens.ScreenHorizontalPadding, end = KaunokkiDimens.ScreenHorizontalPadding, top = 12.dp, bottom = KaunokkiDimens.ListBottomPadding),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (!bundle.announcementText.isNullOrBlank()) {
                    item(key = "perm_announcement") {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(KaunokkiDimens.ControlRadius),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = bundle.announcementText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                bundle.childSections.forEach { sec ->
                    item(key = "perm_child_hdr_${sec.childId}") {
                        Text(
                            text = if (bundle.childSections.size > 1) {
                                stringResource(R.string.permissions_child_header_named, sec.childName)
                            } else {
                                stringResource(R.string.permissions_child_header)
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                        )
                    }
                    itemsIndexed(sec.questions, key = { idx, q -> "c_${sec.childId}_${idx}_${q.questionId}" }) { _, q ->
                        PermissionQuestionCard(q.questionName, q.answerStatus)
                    }
                }

                if (bundle.parentQuestions.isNotEmpty()) {
                    item(key = "perm_parent_hdr") {
                        Text(
                            text = stringResource(R.string.permissions_parent_header),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                        )
                    }
                    itemsIndexed(bundle.parentQuestions, key = { idx, q -> "p_${idx}_${q.questionId}" }) { _, q ->
                        PermissionQuestionCard(q.questionName, q.answerStatus)
                    }
                }

                item(key = "perm_browser_btn") {
                    OutlinedButton(
                        onClick = onOpenBrowser,
                        shape = RoundedCornerShape(KaunokkiDimens.ControlRadius),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(KaunokkiIcons.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.permissions_edit_in_browser))
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun PermissionQuestionCard(
    questionName: String,
    answerStatus: Boolean?
) {
    val kk = LocalKaunokkiColors.current
    val statusText = when (answerStatus) {
        true -> stringResource(R.string.permissions_status_approved)
        false -> stringResource(R.string.permissions_status_denied)
        null -> stringResource(R.string.permissions_status_unanswered)
    }
    val badgeBg = when (answerStatus) {
        true -> MaterialTheme.colorScheme.primaryContainer
        false -> MaterialTheme.colorScheme.errorContainer
        null -> kk.warnContainer
    }
    val badgeFg = when (answerStatus) {
        true -> MaterialTheme.colorScheme.onPrimaryContainer
        false -> MaterialTheme.colorScheme.onErrorContainer
        null -> kk.warnOnContainer
    }
    KaunokkiCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text = questionName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            KaunokkiBadge(
                text = statusText,
                containerColor = badgeBg,
                contentColor = badgeFg,
                horizontalPadding = 10.dp,
                verticalPadding = 4.dp
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsSubScreen(
    state: KaunokkiUiState,
    onBack: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onAppLanguageChange: (AppLanguage) -> Unit = {},
    onWeekendsOverrideChange: (Boolean) -> Unit,
    onReminderHoursChange: (Int) -> Unit,
    onMonthlyHourLimitChange: (Int) -> Unit,
    onNotificationsEnabledChange: (Boolean) -> Unit,
    onNotifyMissingShiftsChange: (Boolean) -> Unit,
    onNotifyMessagesChange: (Boolean) -> Unit,
    onNotifyBulletinsChange: (Boolean) -> Unit,
    onNotifyPermissionsChange: (Boolean) -> Unit,
    onNotifyDiscussionsChange: (Boolean) -> Unit,
    onNotifWindowChange: (Int, Int) -> Unit,
    onMissingReminderDaysChange: (Int) -> Unit,
    onLockCutoffHourChange: (Int) -> Unit,
    onEditTemplate: (ShiftTemplate?) -> Unit,
    onTestNotification: () -> Unit,
    onOpenBrowser: () -> Unit,
    onOpenChangePasswordBrowser: () -> Unit,
    onMealMenuEnabledChange: (Boolean) -> Unit = {},
    onMealMenuCustomUrlChange: (String) -> Unit = {},
    onMealMenuKitchenChange: (String) -> Unit = {},
    onMealMenuOptionChange: (String) -> Unit = {},
    onMealMenuShowOnFreeDaysChange: (Boolean) -> Unit = {},
    onRefreshMealMenu: () -> Unit = {},
    onLogout: () -> Unit,
    onClearAllAppData: () -> Unit
) {
    val context = LocalContext.current
    var confirmLogout by remember { mutableStateOf(false) }
    var confirmClearAll by remember { mutableStateOf(false) }
    var systemNotifsEnabled by remember(context) {
        mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled())
    }
    val lifecycleOwner = remember(context) { context.findLifecycleOwner() }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                systemNotifsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
            }
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose { lifecycleOwner?.lifecycle?.removeObserver(observer) }
    }
    val versionLabel = remember(context) {
        runCatching {
            @Suppress("DEPRECATION")
            val pi = context.packageManager.getPackageInfo(context.packageName, 0)
            val code = PackageInfoCompat.getLongVersionCode(pi)
            context.getString(R.string.settings_version_format, pi.versionName ?: "", code)
        }.getOrDefault("Kaunokki")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .kaunokkiScreenBackdrop()
    ) {
        SubScreenTopBar(stringResource(R.string.action_settings), onBack)

        LazyColumn(
            contentPadding = PaddingValues(start = KaunokkiDimens.ScreenHorizontalPadding, end = KaunokkiDimens.ScreenHorizontalPadding, top = 12.dp, bottom = KaunokkiDimens.ListBottomPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 760.dp)
                .fillMaxWidth()
                .align(Alignment.CenterHorizontally)
        ) {
            item(key = "settings_theme") {
                KaunokkiCard(cornerRadius = KaunokkiDimens.CardRadius, borderWidth = 1.dp) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(stringResource(R.string.settings_theme_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(
                                ThemeMode.SYSTEM to stringResource(R.string.settings_theme_system),
                                ThemeMode.LIGHT to stringResource(R.string.settings_theme_light),
                                ThemeMode.DARK to stringResource(R.string.settings_theme_dark),
                                ThemeMode.AMOLED to stringResource(R.string.settings_theme_amoled)
                            ).forEach { (mode, label) ->
                                val isSel = state.themeMode == mode
                                FilterChip(
                                    selected = isSel,
                                    onClick = { onThemeModeChange(mode) },
                                    label = { Text(label) },
                                    colors = kaunokkiFilterChipColors(),
                                    border = kaunokkiFilterChipBorder(isSel)
                                )
                            }
                        }
                    }
                }
            }

            item(key = "settings_language") {
                KaunokkiCard(cornerRadius = KaunokkiDimens.CardRadius, borderWidth = 1.dp) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            stringResource(R.string.settings_language_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(
                                AppLanguage.SYSTEM to stringResource(R.string.settings_lang_system),
                                AppLanguage.FI to stringResource(R.string.settings_lang_fi),
                                AppLanguage.EN to stringResource(R.string.settings_lang_en)
                            ).forEach { (lang, label) ->
                                val isSel = state.appLanguage == lang
                                FilterChip(
                                    selected = isSel,
                                    onClick = { if (!isSel) onAppLanguageChange(lang) },
                                    label = { Text(label) },
                                    colors = kaunokkiFilterChipColors(),
                                    border = kaunokkiFilterChipBorder(isSel)
                                )
                            }
                        }
                    }
                }
            }

            item(key = "settings_templates") {
                KaunokkiCard(cornerRadius = KaunokkiDimens.CardRadius, borderWidth = 1.dp) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(stringResource(R.string.settings_templates_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            TextButton(onClick = { onEditTemplate(null) }) {
                                Icon(KaunokkiIcons.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.action_new))
                            }
                        }
                        val kk = LocalKaunokkiColors.current
                        state.templates.forEachIndexed { idx, tpl ->
                            if (idx > 0) {
                                HorizontalDivider(color = kk.subtleBorder.copy(alpha = 0.5f))
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onEditTemplate(tpl) }
                                    .padding(vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = tpl.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "${tpl.startTime}–${tpl.endTime}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Icon(
                                        imageVector = KaunokkiIcons.ChevronRight,
                                        contentDescription = stringResource(R.string.template_edit_title),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "settings_hour_limit") {
                val fixedLimitOptions = remember(state.detectedMonthlyHourLimit) {
                    listOf(84, 110, 140, 160).filter { it != state.detectedMonthlyHourLimit }
                }
                val presetValues = remember(fixedLimitOptions) { setOf(0) + fixedLimitOptions }
                val isCustomLimitActive = state.monthlyHourLimit > 0 && state.monthlyHourLimit !in presetValues
                var showCustomLimitInput by remember(isCustomLimitActive) { mutableStateOf(isCustomLimitActive) }
                var customLimitText by remember(state.monthlyHourLimit) {
                    mutableStateOf(if (state.monthlyHourLimit > 0) state.monthlyHourLimit.toString() else "")
                }
                KaunokkiCard(cornerRadius = KaunokkiDimens.CardRadius, borderWidth = 1.dp) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.settings_hour_limit_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        val currentSrv = state.serverMonthSummaries[state.selectedSummaryMonth]
                        val isDayBasedContract = currentSrv != null && !currentSrv.isHourBased
                        Text(
                            text = when {
                                isDayBasedContract -> stringResource(
                                    R.string.settings_hour_limit_day_based_info,
                                    currentSrv?.serviceNeedType?.ifBlank { stringResource(R.string.settings_hour_limit_day_based_fallback) }
                                        ?: stringResource(R.string.settings_hour_limit_day_based_fallback)
                                )
                                state.detectedMonthlyHourLimit > 0 && state.monthlyHourLimit == 0 ->
                                    stringResource(R.string.settings_hour_limit_auto_info, state.detectedMonthlyHourLimit)
                                else ->
                                    stringResource(R.string.settings_hour_limit_default_info)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val autoLabel = if (state.detectedMonthlyHourLimit > 0) {
                                stringResource(R.string.settings_hour_limit_auto_value, state.detectedMonthlyHourLimit)
                            } else {
                                stringResource(R.string.settings_hour_limit_auto)
                            }
                            val chips = listOf(0 to autoLabel) + fixedLimitOptions.map { it to "$it h" }
                            chips.forEach { (h, lbl) ->
                                val isSel = state.monthlyHourLimit == h && !showCustomLimitInput
                                FilterChip(
                                    selected = isSel,
                                    onClick = {
                                        showCustomLimitInput = false
                                        onMonthlyHourLimitChange(h)
                                    },
                                    label = { Text(lbl) },
                                    colors = kaunokkiFilterChipColors(),
                                    border = kaunokkiFilterChipBorder(isSel)
                                )
                            }
                            val customChipSel = showCustomLimitInput || isCustomLimitActive
                            FilterChip(
                                selected = customChipSel,
                                onClick = { showCustomLimitInput = !showCustomLimitInput },
                                label = {
                                    Text(
                                        if (state.monthlyHourLimit > 0 && state.monthlyHourLimit !in presetValues) {
                                            stringResource(R.string.settings_hour_limit_custom_value, state.monthlyHourLimit)
                                        } else {
                                            stringResource(R.string.settings_hour_limit_custom)
                                        }
                                    )
                                },
                                colors = kaunokkiFilterChipColors(),
                                border = kaunokkiFilterChipBorder(customChipSel)
                            )
                        }
                        if (showCustomLimitInput) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = customLimitText,
                                    onValueChange = { txt -> customLimitText = txt.filter { it.isDigit() }.take(3) },
                                    label = { Text(stringResource(R.string.settings_hour_limit_input_label)) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = {
                                        val parsed = customLimitText.toIntOrNull() ?: 0
                                        onMonthlyHourLimitChange(parsed)
                                        if (parsed in presetValues) showCustomLimitInput = false
                                    },
                                    shape = RoundedCornerShape(KaunokkiDimens.FieldRadius)
                                ) {
                                    Text(stringResource(R.string.action_set))
                                }
                            }
                        }
                    }
                }
            }

            item(key = "settings_calendar") {
                KaunokkiCard(cornerRadius = KaunokkiDimens.CardRadius, borderWidth = 1.dp) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(R.string.settings_calendar_lock_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)

                        val autoWeekends = state.isOpenWeekend || state.isRoundTheClock
                        SettingsSwitchRow(
                            title = stringResource(R.string.settings_include_weekends_title),
                            subtitle = if (autoWeekends) {
                                stringResource(R.string.settings_include_weekends_auto_sub)
                            } else {
                                stringResource(R.string.settings_include_weekends_manual_sub)
                            },
                            checked = state.includeWeekendsOverride || autoWeekends,
                            enabled = !autoWeekends,
                            onCheckedChange = onWeekendsOverrideChange
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stringResource(R.string.settings_lock_cutoff_label), style = MaterialTheme.typography.bodySmall)
                            listOf(12 to "12:00", 18 to "18:00", 23 to "23:59").forEach { (h, lbl) ->
                                val isSel = state.lockCutoffHour == h
                                FilterChip(
                                    selected = isSel,
                                    onClick = { onLockCutoffHourChange(h) },
                                    label = { Text(lbl) },
                                    colors = kaunokkiFilterChipColors(),
                                    border = kaunokkiFilterChipBorder(isSel)
                                )
                            }
                        }
                    }
                }
            }

            item(key = "settings_meal_menu") {
                var customUrlText by remember(state.mealMenuCustomUrl) {
                    mutableStateOf(state.mealMenuCustomUrl)
                }
                val preset = state.mealMenuPreset
                val bundle = state.mealMenuBundle
                KaunokkiCard(cornerRadius = KaunokkiDimens.CardRadius, borderWidth = 1.dp) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = stringResource(R.string.settings_meal_menu_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        SettingsSwitchRow(
                            title = stringResource(R.string.settings_meal_menu_enable_title),
                            subtitle = stringResource(R.string.settings_meal_menu_enable_sub),
                            checked = state.mealMenuEnabled,
                            onCheckedChange = onMealMenuEnabledChange
                        )

                        if (state.mealMenuEnabled) {
                            val mealStatusLine = when {
                                state.isDemoMode -> stringResource(R.string.settings_meal_menu_demo_status)
                                bundle != null && bundle.days.isNotEmpty() -> {
                                    val titlePart = bundle.kitchenName.ifBlank { preset?.municipalityName.orEmpty() }
                                    val providerPart = if (state.mealMenuCustomUrl.isNotBlank()) {
                                        stringResource(R.string.settings_meal_menu_custom_provider)
                                    } else {
                                        preset?.provider?.name.orEmpty()
                                    }
                                    listOf(
                                        titlePart,
                                        bundle.selectedOptionLabel,
                                        providerPart,
                                        stringResource(R.string.settings_meal_menu_days_count, bundle.days.size)
                                    ).filter { it.isNotBlank() }.joinToString(" · ")
                                }
                                state.mealMenuCustomUrl.isNotBlank() -> stringResource(R.string.settings_meal_menu_custom_active)
                                preset != null -> stringResource(R.string.settings_meal_menu_auto_source, preset.municipalityName, preset.provider.name)
                                else -> stringResource(R.string.settings_meal_menu_not_found_municipality)
                            }
                            Text(
                                text = mealStatusLine,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (bundle != null && bundle.days.isNotEmpty() && !state.isDemoMode) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )

                            if (state.mealMenuLoading) {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }

                            if (!state.mealMenuError.isNullOrBlank()) {
                                Text(
                                    text = state.mealMenuError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }

                            if (bundle != null && bundle.availableKitchens.size > 1) {
                                val selectedKitchenId = state.mealMenuKitchenId.ifBlank { bundle.selectedKitchenId }
                                val currentKitchenLabel = bundle.availableKitchens
                                    .firstOrNull { it.id.equals(selectedKitchenId, ignoreCase = true) }
                                    ?.label
                                    ?: bundle.kitchenName
                                val kitchenOptions = remember(bundle.availableKitchens) {
                                    bundle.availableKitchens.map { PickerOption(id = it.id, label = it.label) }
                                }
                                SearchablePickerField(
                                    label = stringResource(R.string.settings_meal_menu_kitchen_label),
                                    valueText = currentKitchenLabel,
                                    dialogTitle = stringResource(R.string.settings_meal_menu_kitchen_dialog_title),
                                    searchPlaceholder = stringResource(R.string.settings_meal_menu_kitchen_search),
                                    options = kitchenOptions,
                                    selectedId = selectedKitchenId,
                                    onSelect = { onMealMenuKitchenChange(it.id) }
                                )
                            }

                            if (bundle != null && bundle.availableOptions.size > 1) {
                                var showAllGroups by remember(bundle.sourceUrl, bundle.availableOptions.size) {
                                    mutableStateOf(bundle.availableOptions.size <= 4)
                                }
                                val selectedOptId = state.mealMenuOptionId.ifBlank { bundle.selectedOptionId }
                                val daycareOptions = remember(bundle.availableOptions, selectedOptId) {
                                    val matches = bundle.availableOptions.filter { opt ->
                                        MealMenuPresets.isDaycareGroupLabel(opt.label) || opt.id == selectedOptId
                                    }
                                    matches.ifEmpty { bundle.availableOptions }
                                }
                                val hasHiddenGroups = bundle.availableOptions.size > 4 &&
                                    daycareOptions.size < bundle.availableOptions.size
                                val visibleOptions = if (showAllGroups || !hasHiddenGroups) {
                                    bundle.availableOptions
                                } else {
                                    daycareOptions
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = stringResource(R.string.settings_meal_menu_group_label),
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        if (hasHiddenGroups) {
                                            TextButton(
                                                onClick = { showAllGroups = !showAllGroups },
                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                            ) {
                                                Text(
                                                    text = if (showAllGroups) {
                                                        stringResource(R.string.settings_meal_menu_groups_daycare_only)
                                                    } else {
                                                        stringResource(
                                                            R.string.settings_meal_menu_groups_show_all,
                                                            bundle.availableOptions.size
                                                        )
                                                    },
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                        }
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(0.dp)
                                    ) {
                                        visibleOptions.forEach { opt ->
                                            val isSel = opt.id == selectedOptId
                                            FilterChip(
                                                selected = isSel,
                                                onClick = { onMealMenuOptionChange(opt.id) },
                                                label = { Text(opt.label) },
                                                colors = kaunokkiFilterChipColors(),
                                                border = kaunokkiFilterChipBorder(isSel)
                                            )
                                        }
                                    }
                                }
                            }

                            if (!state.mealMenuLoading && bundle != null && bundle.days.isNotEmpty()) {
                                val kk = LocalKaunokkiColors.current
                                val excerptDays = remember(bundle) { bundle.days.entries.sortedBy { it.key }.take(3) }
                                val emptyMealText = stringResource(R.string.settings_meal_menu_excerpt_empty)
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                    shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                                    border = BorderStroke(0.7.dp, kk.subtleBorder.copy(alpha = 0.7f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.settings_meal_menu_excerpt_title),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        excerptDays.forEachIndexed { idx, (dateIso, dayMenu) ->
                                            if (idx > 0) HorizontalDivider(color = kk.subtleBorder.copy(alpha = 0.35f))
                                            val summary = dayMenu.meals.mapNotNull { sec ->
                                                val dishes = sec.dishes.map { it.name.trim() }.filter { it.isNotBlank() }.take(2)
                                                when {
                                                    sec.title.isNotBlank() && dishes.isNotEmpty() -> "${sec.title.trim()}: ${dishes.joinToString(", ")}"
                                                    dishes.isNotEmpty() -> dishes.joinToString(", ")
                                                    else -> sec.title.trim().takeIf { it.isNotBlank() }
                                                }
                                            }.joinToString(" · ").ifBlank { emptyMealText }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = dateIso,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                                Text(
                                                    text = summary,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            var mealMenuAdvancedExpanded by remember(state.mealMenuCustomUrl, preset == null) {
                                mutableStateOf(state.mealMenuCustomUrl.isNotBlank() || preset == null)
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { mealMenuAdvancedExpanded = !mealMenuAdvancedExpanded }
                                    .padding(horizontal = 4.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.settings_advanced_title),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (state.mealMenuShowOnFreeDays) {
                                            stringResource(R.string.settings_meal_menu_advanced_sub_on)
                                        } else {
                                            stringResource(R.string.settings_meal_menu_advanced_sub_off)
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = if (mealMenuAdvancedExpanded) KaunokkiIcons.ExpandLess else KaunokkiIcons.ExpandMore,
                                    contentDescription = if (mealMenuAdvancedExpanded) {
                                        stringResource(R.string.settings_advanced_hide_cd)
                                    } else {
                                        stringResource(R.string.settings_advanced_show_cd)
                                    },
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (mealMenuAdvancedExpanded) {
                                SettingsSwitchRow(
                                    title = stringResource(R.string.settings_meal_menu_free_days_title),
                                    subtitle = stringResource(R.string.settings_meal_menu_free_days_sub),
                                    checked = state.mealMenuShowOnFreeDays,
                                    onCheckedChange = onMealMenuShowOnFreeDaysChange
                                )

                                if (!state.isDemoMode) {
                                    val locationContext = listOfNotNull(
                                        preset?.municipalityName?.takeIf { it.isNotBlank() },
                                        bundle?.kitchenName?.takeIf { it.isNotBlank() },
                                        preset?.provider?.name?.takeIf { it.isNotBlank() }
                                    ).distinct().joinToString(" · ")
                                    if (locationContext.isNotBlank()) {
                                        Text(
                                            text = stringResource(R.string.settings_meal_menu_url_municipality, locationContext),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    val availablePresets = remember(state.mealMenuRemotePresetCount) {
                                        MealMenuPresets.allPresets().sortedBy { it.municipalityName.lowercase() }
                                    }
                                    val matchedCustomPreset = remember(state.mealMenuCustomUrl, availablePresets) {
                                        val u = state.mealMenuCustomUrl.trim()
                                        if (u.isBlank()) null else availablePresets.firstOrNull { it.url.equals(u, ignoreCase = true) }
                                    }
                                    val pickerValueText = when {
                                        matchedCustomPreset != null -> "${matchedCustomPreset.municipalityName} · ${matchedCustomPreset.provider.name}"
                                        state.mealMenuCustomUrl.isNotBlank() -> stringResource(R.string.settings_meal_menu_pick_custom)
                                        preset != null -> stringResource(R.string.settings_meal_menu_pick_auto_with_name, preset.municipalityName)
                                        else -> stringResource(R.string.settings_meal_menu_pick_auto)
                                    }
                                    val autoOptionLabel = if (preset != null) {
                                        stringResource(R.string.settings_meal_menu_pick_auto_with_name, preset.municipalityName)
                                    } else {
                                        stringResource(R.string.settings_meal_menu_pick_auto)
                                    }
                                    val presetOptions = remember(availablePresets) {
                                        availablePresets.map {
                                            PickerOption(
                                                id = it.subdomain,
                                                label = it.municipalityName,
                                                trailing = it.provider.name,
                                                searchExtra = "${it.subdomain} ${it.provider.name}",
                                                payload = it.url
                                            )
                                        }
                                    }
                                    SearchablePickerField(
                                        label = stringResource(R.string.settings_meal_menu_pick_label),
                                        valueText = pickerValueText,
                                        dialogTitle = stringResource(R.string.settings_meal_menu_pick_dialog_title),
                                        searchPlaceholder = stringResource(R.string.settings_meal_menu_pick_search),
                                        options = presetOptions,
                                        selectedId = matchedCustomPreset?.subdomain.orEmpty(),
                                        autoOptionLabel = autoOptionLabel,
                                        isAutoSelected = state.mealMenuCustomUrl.isBlank(),
                                        onSelectAuto = {
                                            customUrlText = ""
                                            onMealMenuCustomUrlChange("")
                                        },
                                        onSelect = { opt ->
                                            customUrlText = opt.payload
                                            onMealMenuCustomUrlChange(opt.payload)
                                        }
                                    )
                                    OutlinedTextField(
                                        value = customUrlText,
                                        onValueChange = { customUrlText = it },
                                        label = {
                                            Text(
                                                if (preset != null) stringResource(R.string.settings_meal_menu_custom_url_override)
                                                else stringResource(R.string.settings_meal_menu_custom_url_required)
                                            )
                                        },
                                        placeholder = { Text("https://aromimenu.cgisaas.fi/... / https://fi.jamix.cloud/... / https://mealdoo.com/...") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = { onMealMenuCustomUrlChange(customUrlText) },
                                            shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(stringResource(R.string.action_save))
                                        }
                                        OutlinedButton(
                                            onClick = onRefreshMealMenu,
                                            enabled = !state.mealMenuLoading,
                                            shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(stringResource(R.string.settings_meal_menu_refresh_list))
                                        }
                                    }
                                    if (preset != null && state.mealMenuCustomUrl.isNotBlank()) {
                                        TextButton(onClick = {
                                            customUrlText = ""
                                            onMealMenuCustomUrlChange("")
                                        }) {
                                            Text(stringResource(R.string.settings_meal_menu_reset_auto))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "settings_behavior") {
                val kk = LocalKaunokkiColors.current
                val notifsOn = state.notificationsEnabled
                KaunokkiCard(cornerRadius = KaunokkiDimens.CardRadius, borderWidth = 1.dp) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(R.string.settings_notifications_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)

                        SettingsSwitchRow(
                            title = stringResource(R.string.settings_bg_notifs_title),
                            subtitle = if (notifsOn) {
                                stringResource(R.string.settings_bg_notifs_on_sub)
                            } else {
                                stringResource(R.string.settings_bg_notifs_off_sub)
                            },
                            checked = notifsOn,
                            onCheckedChange = onNotificationsEnabledChange
                        )

                        if (notifsOn && !systemNotifsEnabled) {
                            KaunokkiBanner(
                                text = stringResource(R.string.settings_system_notifs_blocked),
                                containerColor = kk.warnContainer,
                                contentColor = kk.warnOnContainer,
                                borderColor = kk.warnBorder,
                                icon = KaunokkiIcons.Warning,
                                actionLabel = stringResource(R.string.action_settings),
                                onAction = { openAppNotificationSettings(context) }
                            )
                        }

                        if (notifsOn) {
                            HorizontalDivider(color = kk.subtleBorder)

                            SettingsSwitchRow(
                                title = stringResource(R.string.settings_notify_missing_title),
                                subtitle = stringResource(R.string.settings_notify_missing_sub, state.missingReminderDays),
                                checked = state.notifyMissingShifts,
                                onCheckedChange = onNotifyMissingShiftsChange
                            )

                            if (state.notifyMissingShifts) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(stringResource(R.string.settings_remind_before_lock_label), style = MaterialTheme.typography.bodySmall)
                                    listOf(1, 2, 3).forEach { d ->
                                        val isSel = state.missingReminderDays == d
                                        FilterChip(
                                            selected = isSel,
                                            onClick = { onMissingReminderDaysChange(d) },
                                            label = { Text(stringResource(R.string.settings_days_short, d)) },
                                            colors = kaunokkiFilterChipColors(),
                                            border = kaunokkiFilterChipBorder(isSel)
                                        )
                                    }
                                }
                            }

                            SettingsSwitchRow(
                                title = stringResource(R.string.settings_notify_messages_title),
                                subtitle = stringResource(R.string.settings_notify_messages_sub),
                                checked = state.notifyMessages,
                                onCheckedChange = onNotifyMessagesChange
                            )

                            SettingsSwitchRow(
                                title = stringResource(R.string.settings_notify_bulletins_title),
                                subtitle = stringResource(R.string.settings_notify_bulletins_sub),
                                checked = state.notifyBulletins,
                                onCheckedChange = onNotifyBulletinsChange
                            )

                            SettingsSwitchRow(
                                title = stringResource(R.string.hub_permissions_title),
                                subtitle = stringResource(R.string.settings_notify_permissions_sub),
                                checked = state.notifyPermissions,
                                onCheckedChange = onNotifyPermissionsChange
                            )

                            SettingsSwitchRow(
                                title = stringResource(R.string.hub_discussions_title),
                                subtitle = stringResource(R.string.settings_notify_discussions_sub),
                                checked = state.notifyDiscussions,
                                onCheckedChange = onNotifyDiscussionsChange
                            )

                            var notifScheduleExpanded by remember { mutableStateOf(false) }
                            val alwaysLabel = stringResource(R.string.settings_window_always)
                            val winSummary = if (state.notifWindowStartHour <= 0 && state.notifWindowEndHour >= 24) {
                                alwaysLabel
                            } else {
                                "${state.notifWindowStartHour.toString().padStart(2, '0')}–${state.notifWindowEndHour.toString().padStart(2, '0')}"
                            }
                            HorizontalDivider(color = kk.subtleBorder)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { notifScheduleExpanded = !notifScheduleExpanded }
                                    .padding(horizontal = 4.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.settings_schedule_title),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = stringResource(R.string.settings_schedule_summary, winSummary, state.reminderHours),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = if (notifScheduleExpanded) KaunokkiIcons.ExpandLess else KaunokkiIcons.ExpandMore,
                                    contentDescription = if (notifScheduleExpanded) {
                                        stringResource(R.string.settings_schedule_hide_cd)
                                    } else {
                                        stringResource(R.string.settings_schedule_show_cd)
                                    },
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (notifScheduleExpanded) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(stringResource(R.string.settings_notif_window_label), style = MaterialTheme.typography.bodySmall)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        listOf(
                                            Triple(9, 20, "09–20"),
                                            Triple(8, 20, "08–20"),
                                            Triple(7, 21, "07–21"),
                                            Triple(10, 18, "10–18"),
                                            Triple(0, 24, alwaysLabel)
                                        ).forEach { (sH, eH, lbl) ->
                                            val isSel = state.notifWindowStartHour == sH && state.notifWindowEndHour == eH
                                            FilterChip(
                                                selected = isSel,
                                                onClick = { onNotifWindowChange(sH, eH) },
                                                label = { Text(lbl) },
                                                colors = kaunokkiFilterChipColors(),
                                                border = kaunokkiFilterChipBorder(isSel)
                                            )
                                        }
                                    }
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(stringResource(R.string.settings_check_interval_label), style = MaterialTheme.typography.bodySmall)
                                        listOf(6, 12, 24).forEach { hrs ->
                                            val isSel = state.reminderHours == hrs
                                            FilterChip(
                                                selected = isSel,
                                                onClick = { onReminderHoursChange(hrs) },
                                                label = { Text("${hrs}h") },
                                                colors = kaunokkiFilterChipColors(),
                                                border = kaunokkiFilterChipBorder(isSel)
                                            )
                                        }
                                    }
                                    Text(
                                        text = stringResource(R.string.settings_bg_schedule_note),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                OutlinedButton(onClick = onTestNotification, shape = RoundedCornerShape(KaunokkiDimens.FieldRadius)) {
                                    Icon(KaunokkiIcons.Notifications, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.settings_test_notification))
                                }
                            }
                        }
                    }
                }
            }

            item(key = "settings_account") {
                KaunokkiCard(cornerRadius = KaunokkiDimens.CardRadius, borderWidth = 1.dp) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (state.isDemoMode) stringResource(R.string.label_demo_mode) else stringResource(R.string.settings_account_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (state.isDemoMode) stringResource(R.string.settings_demo_subtitle) else "${state.siteName} · ${state.username}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (!state.isDemoMode && state.baseUrl.isNotBlank()) {
                            Text(state.baseUrl, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (!state.isDemoMode) {
                            OutlinedButton(
                                onClick = onOpenBrowser,
                                shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(KaunokkiIcons.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.settings_open_daisy_browser))
                            }
                            OutlinedButton(
                                onClick = onOpenChangePasswordBrowser,
                                shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(KaunokkiIcons.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.settings_change_password_browser))
                            }
                        }
                        if (!state.isDemoMode) {
                            HorizontalDivider(
                                color = LocalKaunokkiColors.current.subtleBorder,
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                        val destructiveBorder = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f))
                        OutlinedButton(
                            onClick = { confirmLogout = true },
                            shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                            border = destructiveBorder,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(KaunokkiIcons.PowerSettingsNew, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (state.isDemoMode) stringResource(R.string.settings_exit_demo) else stringResource(R.string.settings_logout_switch),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        OutlinedButton(
                            onClick = { confirmClearAll = true },
                            shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                            border = destructiveBorder,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(KaunokkiIcons.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.settings_clear_all_data),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            item(key = "settings_about") {
                KaunokkiCard(cornerRadius = KaunokkiDimens.CardRadius, borderWidth = 1.dp) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_about_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = stringResource(R.string.settings_about_disclaimer),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = {
                                if (!KaunokkiLinks.openExternalUrl(context, KaunokkiLinks.PRIVACY_URL)) {
                                    Toast.makeText(context, context.getString(R.string.toast_browser_open_failed), Toast.LENGTH_SHORT).show()
                                }
                            },
                            shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(KaunokkiIcons.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.login_privacy_policy))
                        }
                        OutlinedButton(
                            onClick = {
                                if (!KaunokkiLinks.openExternalUrl(context, KaunokkiLinks.SOURCE_REPO_URL)) {
                                    Toast.makeText(context, context.getString(R.string.toast_browser_open_failed), Toast.LENGTH_SHORT).show()
                                }
                            },
                            shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(KaunokkiIcons.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.settings_public_source))
                        }
                        OutlinedButton(
                            onClick = {
                                if (!KaunokkiLinks.openContact(context)) {
                                    Toast.makeText(context, context.getString(R.string.toast_link_app_missing), Toast.LENGTH_SHORT).show()
                                }
                            },
                            shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(KaunokkiIcons.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.settings_contact_report))
                        }
                    }
                }
            }

            item(key = "settings_version") {
                Text(
                    text = versionLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
        }
    }

    if (confirmLogout) {
        KaunokkiConfirmDialog(
            title = if (state.isDemoMode) stringResource(R.string.settings_exit_demo_dialog_title) else stringResource(R.string.settings_logout_dialog_title),
            text = if (state.isDemoMode) {
                stringResource(R.string.settings_exit_demo_dialog_text)
            } else {
                stringResource(R.string.settings_logout_dialog_text)
            },
            confirmLabel = if (state.isDemoMode) stringResource(R.string.settings_exit_demo_confirm) else stringResource(R.string.settings_logout_confirm),
            onConfirm = {
                confirmLogout = false
                onLogout()
            },
            onDismiss = { confirmLogout = false }
        )
    }

    if (confirmClearAll) {
        KaunokkiConfirmDialog(
            title = stringResource(R.string.settings_clear_all_dialog_title),
            text = stringResource(R.string.settings_clear_all_dialog_text),
            confirmLabel = stringResource(R.string.action_clear_all),
            onConfirm = {
                confirmClearAll = false
                onClearAllAppData()
            },
            onDismiss = { confirmClearAll = false }
        )
    }
}

private tailrec fun Context.findLifecycleOwner(): LifecycleOwner? = when (this) {
    is LifecycleOwner -> this
    is ContextWrapper -> baseContext.findLifecycleOwner()
    else -> null
}

private fun openAppNotificationSettings(context: Context) {
    val notifIntent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    }
    val opened = runCatching {
        context.startActivity(notifIntent)
        true
    }.getOrDefault(false)
    if (!opened) {
        val fallback = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        )
        runCatching { context.startActivity(fallback) }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = null,
            colors = kaunokkiSwitchColors()
        )
    }
}

private data class PickerOption(
    val id: String,
    val label: String,
    val trailing: String = "",
    val searchExtra: String = "",
    val payload: String = ""
)

@Composable
private fun SearchablePickerField(
    label: String,
    valueText: String,
    dialogTitle: String,
    searchPlaceholder: String,
    options: List<PickerOption>,
    selectedId: String,
    autoOptionLabel: String? = null,
    isAutoSelected: Boolean = false,
    onSelectAuto: (() -> Unit)? = null,
    onSelect: (PickerOption) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    Surface(
        onClick = { open = true },
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
        border = BorderStroke(0.8.dp, LocalKaunokkiColors.current.subtleBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = KaunokkiIcons.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    if (open) {
        var query by remember { mutableStateOf("") }
        val filtered = remember(query, options) {
            val q = query.trim().lowercase()
            if (q.isBlank()) options
            else options.filter {
                it.label.lowercase().contains(q) || it.searchExtra.lowercase().contains(q)
            }
        }
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(dialogTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text(searchPlaceholder) },
                        singleLine = true,
                        shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (autoOptionLabel != null && onSelectAuto != null) {
                            Surface(
                                onClick = {
                                    onSelectAuto()
                                    open = false
                                },
                                color = if (isAutoSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = autoOptionLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isAutoSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isAutoSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)
                                )
                            }
                        }
                        if (filtered.isEmpty()) {
                            Text(
                                text = stringResource(R.string.common_no_matches),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        } else {
                            filtered.forEach { opt ->
                                val isSel = selectedId.isNotBlank() && opt.id.equals(selectedId, ignoreCase = true)
                                Surface(
                                    onClick = {
                                        onSelect(opt)
                                        open = false
                                    },
                                    color = if (isSel) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 9.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = opt.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (opt.trailing.isNotBlank()) {
                                            Text(
                                                text = opt.trailing,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { open = false }) {
                    Text(stringResource(R.string.action_close))
                }
            }
        )
    }
}
