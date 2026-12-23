package fi.kaunokki.v2.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fi.kaunokki.v2.data.BackupPersonInfo
import fi.kaunokki.v2.data.GrowthFolderItem
import fi.kaunokki.v2.data.GuardianContactInfo
import fi.kaunokki.v2.data.ShiftTemplate
import fi.kaunokki.v2.data.ThemeMode
import fi.kaunokki.v2.ui.state.KaunokkiUiState
import fi.kaunokki.v2.ui.state.MoreSection
import fi.kaunokki.v2.ui.theme.AccentPalette
import fi.kaunokki.v2.ui.theme.ChildAvatarSwitcherButton
import fi.kaunokki.v2.ui.theme.KaunokkiBadge
import fi.kaunokki.v2.ui.theme.KaunokkiCard
import fi.kaunokki.v2.ui.theme.KaunokkiDimens
import fi.kaunokki.v2.ui.theme.MainScreenTopBar
import fi.kaunokki.v2.ui.theme.kaunokkiScreenBackdrop
import fi.kaunokki.v2.ui.theme.KaunokkiIcons
import fi.kaunokki.v2.ui.theme.LocalKaunokkiColors

@Composable
fun MoreHubScreen(
    state: KaunokkiUiState,
    onSelectSection: (MoreSection) -> Unit,
    onSelectChild: (String) -> Unit,
    onCycleChild: () -> Unit,
    onRefreshContacts: () -> Unit,
    onSaveGuardian: (String, GuardianContactInfo) -> Unit,
    onSaveBackupPerson: (String, BackupPersonInfo?, String, String, String) -> Unit,
    onDeleteBackupPerson: (String, String) -> Unit,
    onRefreshDiscussions: () -> Unit,
    onRefreshGrowth: (String) -> Unit,
    onOpenFolder: (GrowthFolderItem) -> Unit,
    onCloseFolder: () -> Unit,
    onRefreshPlan: () -> Unit,
    onRefreshPermissions: () -> Unit,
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
    onOpenBrowserPath: (String) -> Unit,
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
    when (state.moreSection) {
        MoreSection.HUB -> MoreHubLanding(
            state = state,
            onSelectSection = onSelectSection,
            onSelectChild = onSelectChild,
            onCycleChild = onCycleChild,
            onOpenBrowserPath = onOpenBrowserPath
        )
        MoreSection.CONTACTS -> ContactsSubScreen(
            state = state,
            onBack = { onSelectSection(MoreSection.HUB) },
            onRefresh = onRefreshContacts,
            onSelectChild = onSelectChild,
            onCycleChild = onCycleChild,
            onSaveGuardian = onSaveGuardian,
            onSaveBackupPerson = onSaveBackupPerson,
            onDeleteBackupPerson = onDeleteBackupPerson,
            onOpenBrowser = { onOpenBrowserPath("/childInfo") }
        )
        MoreSection.DISCUSSIONS -> DiscussionsSubScreen(
            state = state,
            onBack = { onSelectSection(MoreSection.HUB) },
            onRefresh = onRefreshDiscussions,
            onOpenBrowser = { onOpenBrowserPath("/discussionBooking") }
        )
        MoreSection.GROWTH_FOLDER -> GrowthFolderSubScreen(
            state = state,
            onBack = {
                if (state.activeFolder != null) onCloseFolder()
                else onSelectSection(MoreSection.HUB)
            },
            onSelectChild = onSelectChild,
            onCycleChild = onCycleChild,
            onSortChange = onRefreshGrowth,
            onOpenFolder = onOpenFolder,
            onOpenBrowser = { onOpenBrowserPath("/growthfolder") }
        )
        MoreSection.VASU -> VasuSubScreen(
            state = state,
            onBack = { onSelectSection(MoreSection.HUB) },
            onRefresh = onRefreshPlan,
            onSelectChild = onSelectChild,
            onCycleChild = onCycleChild,
            onOpenBrowser = {
                val cid = state.activeChild?.id
                onOpenBrowserPath(if (cid != null) "/combinedplan/$cid" else "/caretimecalendar")
            }
        )
        MoreSection.PERMISSIONS -> PermissionsSubScreen(
            state = state,
            onBack = { onSelectSection(MoreSection.HUB) },
            onRefresh = onRefreshPermissions,
            onOpenBrowser = { onOpenBrowserPath("/permissions") }
        )
        MoreSection.SETTINGS -> SettingsSubScreen(
            state = state,
            onBack = { onSelectSection(MoreSection.HUB) },
            onThemeModeChange = onThemeModeChange,
            onWeekendsOverrideChange = onWeekendsOverrideChange,
            onReminderHoursChange = onReminderHoursChange,
            onMonthlyHourLimitChange = onMonthlyHourLimitChange,
            onNotificationsEnabledChange = onNotificationsEnabledChange,
            onNotifyMissingShiftsChange = onNotifyMissingShiftsChange,
            onNotifyMessagesChange = onNotifyMessagesChange,
            onNotifyBulletinsChange = onNotifyBulletinsChange,
            onNotifyPermissionsChange = onNotifyPermissionsChange,
            onNotifyDiscussionsChange = onNotifyDiscussionsChange,
            onNotifWindowChange = onNotifWindowChange,
            onMissingReminderDaysChange = onMissingReminderDaysChange,
            onLockCutoffHourChange = onLockCutoffHourChange,
            onEditTemplate = onEditTemplate,
            onTestNotification = onTestNotification,
            onOpenBrowser = { onOpenBrowserPath("/caretimecalendar") },
            onOpenChangePasswordBrowser = { onOpenBrowserPath("/settings") },
            onMealMenuEnabledChange = onMealMenuEnabledChange,
            onMealMenuCustomUrlChange = onMealMenuCustomUrlChange,
            onMealMenuOptionChange = onMealMenuOptionChange,
            onMealMenuShowOnFreeDaysChange = onMealMenuShowOnFreeDaysChange,
            onRefreshMealMenu = onRefreshMealMenu,
            onMealMenuPresetsJsonUrlChange = onMealMenuPresetsJsonUrlChange,
            onRefreshMealMenuPresets = onRefreshMealMenuPresets,
            onLogout = onLogout,
            onClearAllAppData = onClearAllAppData
        )
    }
}

@Composable
private fun MoreHubLanding(
    state: KaunokkiUiState,
    onSelectSection: (MoreSection) -> Unit,
    onSelectChild: (String) -> Unit,
    onCycleChild: () -> Unit,
    onOpenBrowserPath: (String) -> Unit
) {
    val kk = LocalKaunokkiColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .kaunokkiScreenBackdrop()
    ) {
        val meta = listOfNotNull(
            if (state.showChildSwitcher) state.activeChildLabel.takeIf { it.isNotBlank() } else null,
            state.siteName.takeIf { it.isNotBlank() },
            state.username.takeIf { it.isNotBlank() }
        ).joinToString(" · ")
        MainScreenTopBar(
            title = "Lisää",
            subtitle = meta,
            navigationIcon = if (state.showChildSwitcher) {
                {
                    Box(modifier = Modifier.padding(start = 12.dp, end = 4.dp)) {
                        ChildAvatarSwitcherButton(
                            children = state.children,
                            selectedChildId = state.selectedChildId,
                            onCycleChild = onCycleChild,
                            onSelectChild = onSelectChild,
                            showLabel = false
                        )
                    }
                }
            } else null
        )

        LazyColumn(
            contentPadding = PaddingValues(start = KaunokkiDimens.ScreenHorizontalPadding, end = KaunokkiDimens.ScreenHorizontalPadding, top = 8.dp, bottom = KaunokkiDimens.ListBottomPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(key = "hub_contacts") {
                HubTileCard(
                    icon = KaunokkiIcons.Home,
                    title = "Päiväkoti & perhe",
                    subtitle = "Yhteystiedot, aukioloajat, huoltajat ja varahakijat",
                    accent = kk.accentTeal,
                    borderColor = kk.subtleBorder,
                    onClick = { onSelectSection(MoreSection.CONTACTS) }
                )
            }
            item(key = "hub_discussions") {
                val badge = if (state.stats.availableDiscussionDates > 0) "${state.stats.availableDiscussionDates} vapaata" else null
                HubTileCard(
                    icon = KaunokkiIcons.EventNote,
                    title = "Keskusteluajat",
                    subtitle = "Varattavat ja tulevat keskusteluajat",
                    badge = badge,
                    accent = kk.accentIndigo,
                    borderColor = kk.subtleBorder,
                    onClick = { onSelectSection(MoreSection.DISCUSSIONS) }
                )
            }
            item(key = "hub_growth") {
                HubTileCard(
                    icon = KaunokkiIcons.Folder,
                    title = "Pedagoginen dokumentaatio",
                    subtitle = "Kasvunkansion kuvat ja kansiot",
                    accent = kk.accentAmber,
                    borderColor = kk.subtleBorder,
                    onClick = { onSelectSection(MoreSection.GROWTH_FOLDER) }
                )
            }
            item(key = "hub_vasu") {
                HubTileCard(
                    icon = KaunokkiIcons.Description,
                    title = "Varhaiskasvatussuunnitelma",
                    subtitle = "Lapsen VASU, ryhmän tavoitteet ja keskustelut",
                    accent = kk.accentViolet,
                    borderColor = kk.subtleBorder,
                    onClick = { onSelectSection(MoreSection.VASU) }
                )
            }
            item(key = "hub_permissions") {
                val openPerms = state.stats.unansweredPermissions
                HubTileCard(
                    icon = KaunokkiIcons.VerifiedUser,
                    title = "Luvat ja suostumukset",
                    subtitle = if (openPerms > 0) "Vastaamattomia lupia odottaa" else "Kunnan ja päiväkodin suostumukset",
                    badge = if (openPerms > 0) "$openPerms avointa" else null,
                    accent = kk.accentEmerald,
                    borderColor = if (openPerms > 0) kk.warnBorder else kk.subtleBorder,
                    onClick = { onSelectSection(MoreSection.PERMISSIONS) }
                )
            }
            item(key = "hub_browser") {
                HubTileCard(
                    icon = KaunokkiIcons.OpenInBrowser,
                    title = "Avaa DaisyFamily selaimessa",
                    subtitle = "Avaa verkkopalvelun ulkoisessa selaimessa",
                    accent = kk.accentSky,
                    borderColor = kk.subtleBorder,
                    onClick = { onOpenBrowserPath("/caretimecalendar") }
                )
            }
            item(key = "hub_settings") {
                HubTileCard(
                    icon = KaunokkiIcons.Settings,
                    title = "Asetukset & vuoropohjat",
                    subtitle = "Teema, vuoropohjat, muistutukset ja tili",
                    accent = kk.accentCoral,
                    borderColor = kk.subtleBorder,
                    onClick = { onSelectSection(MoreSection.SETTINGS) }
                )
            }
        }
    }
}

@Composable
private fun HubTileCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badge: String? = null,
    accent: AccentPalette,
    borderColor: Color,
    onClick: () -> Unit
) {
    KaunokkiCard(borderColor = borderColor, borderWidth = 1.dp, onClick = onClick) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = accent.container,
                shape = RoundedCornerShape(KaunokkiDimens.ControlRadius),
                border = BorderStroke(0.9.dp, accent.border),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent.content,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!badge.isNullOrBlank()) {
                KaunokkiBadge(
                    text = badge,
                    containerColor = accent.container,
                    contentColor = accent.content,
                    borderColor = accent.border,
                    horizontalPadding = 8.dp
                )
                Spacer(Modifier.width(6.dp))
            }
            Icon(
                KaunokkiIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
