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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PermissionsSubScreen(
    state: KaunokkiUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpenBrowser: () -> Unit
) {
    val bundle = state.permissionsBundle

    Column(
        modifier = Modifier
            .fillMaxSize()
            .kaunokkiScreenBackdrop()
    ) {
        SubScreenTopBar("Luvat ja suostumukset", onBack, onRefresh, onOpenBrowser)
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
                message = "Lupakysymyksiä ei näy tai latauksessa tuli virhe. Tarkista ja muokkaa luvat verkkosivuilta selaimessa.",
                actionLabel = "Avaa selaimessa",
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
                            text = if (bundle.childSections.size > 1) "Lapsen luvat · ${sec.childName}" else "Lapsen luvat",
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
                            text = "Huoltajan luvat",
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
                        Text("Muokkaa lupia selaimessa")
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
        true -> "Hyväksytty"
        false -> "Ei sallittu"
        null -> "Vastaamatta"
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
    onMealMenuOptionChange: (String) -> Unit = {},
    onMealMenuShowOnFreeDaysChange: (Boolean) -> Unit = {},
    onRefreshMealMenu: () -> Unit = {},
    onMealMenuPresetsJsonUrlChange: (String) -> Unit = {},
    onRefreshMealMenuPresets: () -> Unit = {},
    onLogout: () -> Unit,
    onClearAllAppData: () -> Unit
) {
    val context = LocalContext.current
    var confirmLogout by remember { mutableStateOf(false) }
    var confirmClearAll by remember { mutableStateOf(false) }
    val versionLabel = remember(context) {
        runCatching {
            @Suppress("DEPRECATION")
            val pi = context.packageManager.getPackageInfo(context.packageName, 0)
            val code = PackageInfoCompat.getLongVersionCode(pi)
            "Kaunokki v${pi.versionName} (build $code)"
        }.getOrDefault("Kaunokki")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .kaunokkiScreenBackdrop()
    ) {
        SubScreenTopBar("Asetukset", onBack)

        LazyColumn(
            contentPadding = PaddingValues(start = KaunokkiDimens.ScreenHorizontalPadding, end = KaunokkiDimens.ScreenHorizontalPadding, top = 12.dp, bottom = KaunokkiDimens.ListBottomPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(key = "settings_theme") {
                KaunokkiCard(cornerRadius = KaunokkiDimens.CardRadius, borderWidth = 1.dp) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Teema", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(
                                ThemeMode.SYSTEM to "Järjestelmä",
                                ThemeMode.LIGHT to "Vaalea",
                                ThemeMode.DARK to "Tumma",
                                ThemeMode.AMOLED to "AMOLED"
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

            item(key = "settings_templates") {
                KaunokkiCard(cornerRadius = KaunokkiDimens.CardRadius, borderWidth = 1.dp) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Vuoropohjat", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            TextButton(onClick = { onEditTemplate(null) }) {
                                Icon(KaunokkiIcons.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Uusi")
                            }
                        }
                        state.templates.forEach { tpl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onEditTemplate(tpl) }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(tpl.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text("${tpl.startTime}–${tpl.endTime}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }

            item(key = "settings_hour_limit") {
                var customLimitText by remember(state.monthlyHourLimit) {
                    mutableStateOf(if (state.monthlyHourLimit > 0) state.monthlyHourLimit.toString() else "")
                }
                KaunokkiCard(cornerRadius = KaunokkiDimens.CardRadius, borderWidth = 1.dp) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Kuukauden tuntiraja", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        val currentSrv = state.serverMonthSummaries[state.selectedSummaryMonth]
                        val isDayBasedContract = currentSrv != null && !currentSrv.isHourBased
                        Text(
                            text = when {
                                isDayBasedContract -> "DaisyFamilyn sopimus on päiväperusteinen (${currentSrv?.serviceNeedType?.ifBlank { "päiväperusteinen" }}). Oma tuntiraja on käytettävissä vain seurantaan."
                                state.detectedMonthlyHourLimit > 0 && state.monthlyHourLimit == 0 ->
                                    "Haettu automaattisesti DaisyFamilystä: ${state.detectedMonthlyHourLimit} h/kk. Voit halutessasi asettaa oman rajan."
                                else ->
                                    "Näyttää kalenterissa kuukauden hoitotuntien kertymäpalkin ja varoittaa rajan lähestyessä."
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
                            listOf(0 to (if (state.detectedMonthlyHourLimit > 0) "Automaattinen (${state.detectedMonthlyHourLimit} h)" else "Automaattinen"), 84 to "84 h", 110 to "110 h", 140 to "140 h", 160 to "160 h").forEach { (h, lbl) ->
                                val isSel = state.monthlyHourLimit == h
                                FilterChip(
                                    selected = isSel,
                                    onClick = { onMonthlyHourLimitChange(h) },
                                    label = { Text(lbl) },
                                    colors = kaunokkiFilterChipColors(),
                                    border = kaunokkiFilterChipBorder(isSel)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = customLimitText,
                                onValueChange = { txt -> customLimitText = txt.filter { it.isDigit() }.take(3) },
                                label = { Text("Oma raja (h/kk)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = { onMonthlyHourLimitChange(customLimitText.toIntOrNull() ?: 0) },
                                shape = RoundedCornerShape(KaunokkiDimens.FieldRadius)
                            ) {
                                Text("Aseta")
                            }
                        }
                    }
                }
            }

            item(key = "settings_calendar") {
                KaunokkiCard(cornerRadius = KaunokkiDimens.CardRadius, borderWidth = 1.dp) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Kalenteri & lukitus", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)

                        val autoWeekends = state.isOpenWeekend || state.isRoundTheClock
                        SettingsSwitchRow(
                            title = "Huomioi viikonloput puuttuvissa",
                            subtitle = if (autoWeekends) "Päiväkodin viikonloppuaukiolon mukaan päällä automaattisesti" else "Sisällytä la–su puuttuviin vuoroihin ja kalenterin muistutuksiin",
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
                            Text("Lukituskellonaika:", style = MaterialTheme.typography.bodySmall)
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
                            text = "Päiväkodin ruokalista",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        SettingsSwitchRow(
                            title = "Näytä hoitopäivän ruokalista",
                            subtitle = "Näyttää hoitoajan pääruoat päiväkortissa ja koko päivän ateriat napauttamalla",
                            checked = state.mealMenuEnabled,
                            onCheckedChange = onMealMenuEnabledChange
                        )

                        if (state.mealMenuEnabled) {
                            val sourceInfo = when {
                                state.isDemoMode -> "Demotilan esimerkkiruokalista (paikallinen)"
                                state.mealMenuCustomUrl.isNotBlank() -> "Käytössä oma ruokalistalinkki"
                                preset != null -> "Automaattinen lähde: ${preset.municipalityName} (${preset.provider.name})"
                                else -> "Kunnalle ei löytynyt ruokalistaa automaattisesti. Lisää oman päiväkodin tai kunnan Aromi- tai Jamix-linkki alle manuaalisesti."
                            }
                            Text(
                                text = sourceInfo,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (bundle != null && bundle.days.isNotEmpty()) {
                                val kitchenSummary = listOf(bundle.kitchenName, bundle.selectedOptionLabel)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" · ")
                                Text(
                                    text = "$kitchenSummary (${bundle.days.size} päivää ladattu)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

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

                            if (bundle != null && bundle.availableOptions.size > 1) {
                                Text("Ruokalistaryhmä:", style = MaterialTheme.typography.bodySmall)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    bundle.availableOptions.forEach { opt ->
                                        val isSel = opt.id == (state.mealMenuOptionId.ifBlank { bundle.selectedOptionId })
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

                            SettingsSwitchRow(
                                title = "Näytä myös vapaapäivinä",
                                subtitle = "Kun pois päältä, ruokalista näkyy vain hoitopäivien korteissa",
                                checked = state.mealMenuShowOnFreeDays,
                                onCheckedChange = onMealMenuShowOnFreeDaysChange
                            )

                            if (!state.isDemoMode) {
                                OutlinedTextField(
                                    value = customUrlText,
                                    onValueChange = { customUrlText = it },
                                    label = {
                                        Text(
                                            if (preset != null) "Oma ruokalistalinkki (valinnainen yliajo)"
                                            else "Aromi- tai Jamix-ruokalistan osoite"
                                        )
                                    },
                                    placeholder = { Text("https://aromimenu.cgisaas.fi/... tai https://fi.jamix.cloud/...") },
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
                                        Text("Tallenna")
                                    }
                                    OutlinedButton(
                                        onClick = onRefreshMealMenu,
                                        enabled = !state.mealMenuLoading,
                                        shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Päivitä lista")
                                    }
                                }
                                if (preset != null && state.mealMenuCustomUrl.isNotBlank()) {
                                    TextButton(onClick = {
                                        customUrlText = ""
                                        onMealMenuCustomUrlChange("")
                                    }) {
                                        Text("Palauta kunnan automaattinen lähde")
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
                        Text("Ilmoitukset & muistutukset", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)

                        SettingsSwitchRow(
                            title = "Taustailmoitukset käytössä",
                            subtitle = if (notifsOn) "Sovellus tarkistaa päivitykset taustalla" else "Kaikki taustailmoitukset pois päältä",
                            checked = notifsOn,
                            onCheckedChange = onNotificationsEnabledChange
                        )

                        if (notifsOn) {
                            HorizontalDivider(color = kk.subtleBorder)

                            SettingsSwitchRow(
                                title = "Puuttuvat hoitovuorot",
                                subtitle = "Muistuttaa lukittuvista tyhjistä päivistä ${state.missingReminderDays} pv ennen lukitusta",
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
                                    Text("Muistuta ennen lukitusta:", style = MaterialTheme.typography.bodySmall)
                                    listOf(1 to "1 pv", 2 to "2 pv", 3 to "3 pv").forEach { (d, lbl) ->
                                        val isSel = state.missingReminderDays == d
                                        FilterChip(
                                            selected = isSel,
                                            onClick = { onMissingReminderDaysChange(d) },
                                            label = { Text(lbl) },
                                            colors = kaunokkiFilterChipColors(),
                                            border = kaunokkiFilterChipBorder(isSel)
                                        )
                                    }
                                }
                            }

                            SettingsSwitchRow(
                                title = "Uudet viestit",
                                subtitle = "Ilmoita lukemattomista viestiketjuista",
                                checked = state.notifyMessages,
                                onCheckedChange = onNotifyMessagesChange
                            )

                            SettingsSwitchRow(
                                title = "Päiväkodin ilmoitukset",
                                subtitle = "Ilmoita uusista ilmoitustaulun tiedotteista",
                                checked = state.notifyBulletins,
                                onCheckedChange = onNotifyBulletinsChange
                            )

                            SettingsSwitchRow(
                                title = "Luvat ja suostumukset",
                                subtitle = "Ilmoita vastaamattomista lupakysymyksistä",
                                checked = state.notifyPermissions,
                                onCheckedChange = onNotifyPermissionsChange
                            )

                            SettingsSwitchRow(
                                title = "Keskusteluajat",
                                subtitle = "Ilmoita kun uusia keskusteluaikoja avautuu",
                                checked = state.notifyDiscussions,
                                onCheckedChange = onNotifyDiscussionsChange
                            )

                            HorizontalDivider(color = kk.subtleBorder)

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Ilmoitusikkuna (hiljaiset tunnit):", style = MaterialTheme.typography.bodySmall)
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
                                        Triple(0, 24, "Ei hiljaisia")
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
                                    Text("Tarkistusväli:", style = MaterialTheme.typography.bodySmall)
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
                                    text = "Taustahaut ajoitetaan satunnaisesti virka-aikaan aamupäivään ja alkuiltaan (ei yöaikaan). Yhteysvirheistä lähetetään ilmoitus.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(onClick = onTestNotification, shape = RoundedCornerShape(KaunokkiDimens.FieldRadius)) {
                                Icon(KaunokkiIcons.Notifications, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Testaa ilmoitus")
                            }
                            OutlinedButton(onClick = onOpenBrowser, shape = RoundedCornerShape(KaunokkiDimens.FieldRadius)) {
                                Icon(KaunokkiIcons.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Avaa selaimessa")
                            }
                        }
                    }
                }
            }

            item(key = "settings_account") {
                KaunokkiCard(cornerRadius = KaunokkiDimens.CardRadius, borderWidth = 1.dp) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (state.isDemoMode) "Demotila" else "Tili",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (state.isDemoMode) "Paikallinen esimerkkidata · ei yhteyttä DaisyFamilyyn" else "${state.siteName} · ${state.username}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (!state.isDemoMode && state.baseUrl.isNotBlank()) {
                            Text(state.baseUrl, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (!state.isDemoMode) {
                            OutlinedButton(
                                onClick = onOpenChangePasswordBrowser,
                                shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(KaunokkiIcons.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Vaihda DaisyFamily-salasana (selaimessa)")
                            }
                        }
                        OutlinedButton(
                            onClick = { confirmLogout = true },
                            shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(KaunokkiIcons.PowerSettingsNew, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (state.isDemoMode) "Poistu demotilasta" else "Kirjaudu ulos / vaihda tili",
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        OutlinedButton(
                            onClick = { confirmClearAll = true },
                            shape = RoundedCornerShape(KaunokkiDimens.FieldRadius),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(KaunokkiIcons.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Tyhjennä kaikki sovelluksen tiedot",
                                color = MaterialTheme.colorScheme.error
                            )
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
            title = if (state.isDemoMode) "Poistu demotilasta?" else "Kirjaudu ulos?",
            text = if (state.isDemoMode) {
                "Demotilan paikalliset muutokset ja asetuskokeilut nollataan ja palataan kirjautumisnäkymään."
            } else {
                "Käyttäjätunnus, salasana, istunto, salattu välimuisti, tilapäiset liitteet ja taustamuistutukset poistetaan tältä laitteelta. Kunta ja sovelluksen perusasetukset (teema, vuoropohjat) säilyvät."
            },
            confirmLabel = if (state.isDemoMode) "Poistu" else "Kirjaudu ulos",
            onConfirm = {
                confirmLogout = false
                onLogout()
            },
            onDismiss = { confirmLogout = false }
        )
    }

    if (confirmClearAll) {
        KaunokkiConfirmDialog(
            title = "Tyhjennä kaikki tiedot?",
            text = "Kaikki tallennetut tunnukset, kunta, asetukset, vuoropohjat, salattu välimuisti, salausavain, tilapäiset liitteet ja taustamuistutukset poistetaan tältä laitteelta pysyvästi.",
            confirmLabel = "Tyhjennä kaikki",
            onConfirm = {
                confirmClearAll = false
                onClearAllAppData()
            },
            onDismiss = { confirmClearAll = false }
        )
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
