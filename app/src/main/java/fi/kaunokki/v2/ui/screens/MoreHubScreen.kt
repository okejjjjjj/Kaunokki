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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import fi.kaunokki.v2.ui.theme.rememberIsLandscape
import fi.kaunokki.v2.ui.theme.TopBarMenuButton
import androidx.compose.ui.res.stringResource
import fi.kaunokki.v2.R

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
    onOpenBrowserPath: (String) -> Unit,
    onOpenSettings: () -> Unit = {}
) {
    when (state.moreSection) {
        MoreSection.HUB -> MoreHubLanding(
            state = state,
            onSelectSection = onSelectSection,
            onSelectChild = onSelectChild,
            onCycleChild = onCycleChild,
            onOpenBrowserPath = onOpenBrowserPath,
            onOpenSettings = onOpenSettings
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
            onOpenBrowser = { onOpenBrowserPath("/childInfo") },
            onOpenSettings = onOpenSettings
        )
        MoreSection.DISCUSSIONS -> DiscussionsSubScreen(
            state = state,
            onBack = { onSelectSection(MoreSection.HUB) },
            onRefresh = onRefreshDiscussions,
            onOpenBrowser = { onOpenBrowserPath("/discussionBooking") },
            onOpenSettings = onOpenSettings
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
            onOpenBrowser = { onOpenBrowserPath("/growthfolder") },
            onOpenSettings = onOpenSettings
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
            },
            onOpenSettings = onOpenSettings
        )
        MoreSection.PERMISSIONS -> PermissionsSubScreen(
            state = state,
            onBack = { onSelectSection(MoreSection.HUB) },
            onRefresh = onRefreshPermissions,
            onOpenBrowser = { onOpenBrowserPath("/permissions") },
            onOpenSettings = onOpenSettings
        )
    }
}

@Composable
private fun MoreHubLanding(
    state: KaunokkiUiState,
    onSelectSection: (MoreSection) -> Unit,
    onSelectChild: (String) -> Unit,
    onCycleChild: () -> Unit,
    onOpenBrowserPath: (String) -> Unit,
    onOpenSettings: () -> Unit = {}
) {
    val kk = LocalKaunokkiColors.current
    val isLandscape = rememberIsLandscape()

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
            title = stringResource(R.string.nav_daycare),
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
            } else null,
            actions = {
                TopBarMenuButton(
                    onOpenSettings = onOpenSettings,
                    onOpenBrowser = { onOpenBrowserPath("/caretimecalendar") }
                )
            }
        )

        val hubItems = listOf<Pair<String, @Composable () -> Unit>>(
            "hub_contacts" to {
                HubTileCard(
                    icon = KaunokkiIcons.Home,
                    title = stringResource(R.string.hub_contacts_title),
                    subtitle = stringResource(R.string.hub_contacts_subtitle),
                    accent = kk.accentTeal,
                    borderColor = kk.subtleBorder,
                    onClick = { onSelectSection(MoreSection.CONTACTS) }
                )
            },
            "hub_discussions" to {
                val badge = if (state.stats.availableDiscussionDates > 0) {
                    stringResource(R.string.hub_discussions_badge_available, state.stats.availableDiscussionDates)
                } else null
                HubTileCard(
                    icon = KaunokkiIcons.EventNote,
                    title = stringResource(R.string.hub_discussions_title),
                    subtitle = stringResource(R.string.hub_discussions_subtitle),
                    badge = badge,
                    accent = kk.accentIndigo,
                    borderColor = kk.subtleBorder,
                    onClick = { onSelectSection(MoreSection.DISCUSSIONS) }
                )
            },
            "hub_growth" to {
                HubTileCard(
                    icon = KaunokkiIcons.Folder,
                    title = stringResource(R.string.hub_growth_title),
                    subtitle = stringResource(R.string.hub_growth_subtitle),
                    accent = kk.accentAmber,
                    borderColor = kk.subtleBorder,
                    onClick = { onSelectSection(MoreSection.GROWTH_FOLDER) }
                )
            },
            "hub_vasu" to {
                HubTileCard(
                    icon = KaunokkiIcons.Description,
                    title = stringResource(R.string.hub_vasu_title),
                    subtitle = stringResource(R.string.hub_vasu_subtitle),
                    accent = kk.accentViolet,
                    borderColor = kk.subtleBorder,
                    onClick = { onSelectSection(MoreSection.VASU) }
                )
            },
            "hub_permissions" to {
                val openPerms = state.stats.unansweredPermissions
                HubTileCard(
                    icon = KaunokkiIcons.VerifiedUser,
                    title = stringResource(R.string.hub_permissions_title),
                    subtitle = if (openPerms > 0) {
                        stringResource(R.string.hub_permissions_subtitle_open)
                    } else {
                        stringResource(R.string.hub_permissions_subtitle_default)
                    },
                    badge = if (openPerms > 0) {
                        stringResource(R.string.hub_permissions_badge_open, openPerms)
                    } else null,
                    accent = kk.accentEmerald,
                    borderColor = if (openPerms > 0) kk.warnBorder else kk.subtleBorder,
                    onClick = { onSelectSection(MoreSection.PERMISSIONS) }
                )
            }
        )
        LazyVerticalGrid(
            columns = if (isLandscape) GridCells.Adaptive(minSize = 290.dp) else GridCells.Fixed(1),
            contentPadding = PaddingValues(start = KaunokkiDimens.ScreenHorizontalPadding, end = KaunokkiDimens.ScreenHorizontalPadding, top = 8.dp, bottom = KaunokkiDimens.ListBottomPadding),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            hubItems.forEach { (key, tile) ->
                item(key = key) { tile() }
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
