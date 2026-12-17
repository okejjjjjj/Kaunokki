package fi.kaunokki.v2.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fi.kaunokki.v2.data.GrowthFolderItem
import fi.kaunokki.v2.data.GrowthImageItem
import fi.kaunokki.v2.data.TimeFormatHelper
import fi.kaunokki.v2.ui.state.KaunokkiUiState
import fi.kaunokki.v2.ui.theme.EmptyStateBox
import fi.kaunokki.v2.ui.theme.KaunokkiCard
import fi.kaunokki.v2.ui.theme.KaunokkiDimens
import fi.kaunokki.v2.ui.theme.TopBarCircleButton
import fi.kaunokki.v2.ui.theme.kaunokkiFilterChipBorder
import fi.kaunokki.v2.ui.theme.kaunokkiFilterChipColors
import fi.kaunokki.v2.ui.theme.kaunokkiScreenBackdrop
import fi.kaunokki.v2.ui.theme.KaunokkiIcons
import fi.kaunokki.v2.ui.theme.LocalKaunokkiColors
import fi.kaunokki.v2.ui.theme.SubScreenTopBar
import fi.kaunokki.v2.ui.theme.rememberKaunokkiImage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GrowthFolderSubScreen(
    state: KaunokkiUiState,
    onBack: () -> Unit,
    onSelectChild: (String) -> Unit,
    onCycleChild: () -> Unit,
    onSortChange: (String) -> Unit,
    onOpenFolder: (GrowthFolderItem) -> Unit,
    onOpenBrowser: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .kaunokkiScreenBackdrop()
    ) {
        SubScreenTopBar(
            title = state.activeFolder?.name ?: "Pedagoginen dokumentaatio",
            onBack = onBack,
            onRefresh = {
                val curFolder = state.activeFolder
                if (curFolder != null) onOpenFolder(curFolder) else onSortChange(state.growthSorting)
            },
            onOpenBrowser = onOpenBrowser,
            showChildSwitcher = state.showChildSwitcher && state.activeFolder == null,
            children = state.children,
            selectedChildId = state.selectedChildId,
            onCycleChild = onCycleChild,
            onSelectChild = onSelectChild
        )

        if (state.growthLoading || state.folderImagesLoading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        if (state.activeFolder == null && state.showChildSwitcher && state.selectedChildId.isBlank() && state.children.size > 1) {
            ChildContextBannerRow(
                children = state.children,
                activeChildId = state.activeChild?.id.orEmpty(),
                onSelectChild = onSelectChild
            )
        }

        var fullscreenImage by remember { mutableStateOf<GrowthImageItem?>(null) }

        val currentFolder = state.activeFolder
        if (currentFolder != null) {
            PullToRefreshBox(
                isRefreshing = state.folderImagesLoading,
                onRefresh = { onOpenFolder(currentFolder) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (state.folderImages.isEmpty() && !state.folderImagesLoading) {
                    EmptyStateBox(
                        message = "Kansiossa ei ole kuvia tai latauksessa tuli virhe. Tarkista tilanne verkkosivuilta selaimessa.",
                        actionLabel = "Avaa selaimessa",
                        onAction = onOpenBrowser
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = KaunokkiDimens.ScreenHorizontalPadding, end = KaunokkiDimens.ScreenHorizontalPadding, top = 12.dp, bottom = KaunokkiDimens.ListBottomPadding),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(state.folderImages, key = { it.id }) { img ->
                            KaunokkiCard(borderWidth = 1.dp) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    val bmp = rememberKaunokkiImage(base64 = img.base64, url = img.imageUrl)
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = img.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(220.dp)
                                                .clickable { fullscreenImage = img }
                                        )
                                        Spacer(Modifier.height(8.dp))
                                    }
                                    if (img.title.isNotBlank()) {
                                        Text(img.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    }
                                    if (img.description.isNotBlank()) {
                                        Text(img.description, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            fullscreenImage?.let { img ->
                FullscreenGrowthImageDialog(
                    image = img,
                    onDismiss = { fullscreenImage = null }
                )
            }
            return
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val isNew = state.growthSorting == "NEW"
            FilterChip(
                selected = isNew,
                onClick = { onSortChange("NEW") },
                label = { Text("Uusin") },
                colors = kaunokkiFilterChipColors(),
                border = kaunokkiFilterChipBorder(isNew)
            )
            FilterChip(
                selected = !isNew,
                onClick = { onSortChange("OLD") },
                label = { Text("Vanhin") },
                colors = kaunokkiFilterChipColors(),
                border = kaunokkiFilterChipBorder(!isNew)
            )
        }

        PullToRefreshBox(
            isRefreshing = state.growthLoading,
            onRefresh = { onSortChange(state.growthSorting) },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (state.growthFolders.isEmpty() && !state.growthLoading) {
                EmptyStateBox(
                    message = "Kasvunkansion kansioita ei saatu ladattua. Tarkista tilanne verkkosivuilta selaimessa.",
                    actionLabel = "Avaa selaimessa",
                    onAction = onOpenBrowser
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = KaunokkiDimens.ScreenHorizontalPadding, end = KaunokkiDimens.ScreenHorizontalPadding, top = 12.dp, bottom = KaunokkiDimens.ListBottomPadding),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
            items(state.growthFolders, key = { it.id }) { folder ->
                KaunokkiCard(cornerRadius = KaunokkiDimens.CardRadius, borderWidth = 1.dp, onClick = { onOpenFolder(folder) }) {
                    val bmp = rememberKaunokkiImage(base64 = folder.thumbnailBase64, url = folder.thumbnailUrl)
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = folder.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(110.dp)
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                KaunokkiIcons.Folder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp)
                            )
                        }
                    }
                    HorizontalDivider(color = LocalKaunokkiColors.current.subtleBorder)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = folder.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = TimeFormatHelper.formatIsoToFiDate(folder.saved),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
            }
        }
    }
}

@Composable
private fun FullscreenGrowthImageDialog(
    image: GrowthImageItem,
    onDismiss: () -> Unit
) {
    val bmp = rememberKaunokkiImage(base64 = image.base64, url = image.imageUrl)
    var scale by remember(image.id) { mutableFloatStateOf(1f) }
    var offsetX by remember(image.id) { mutableFloatStateOf(0f) }
    var offsetY by remember(image.id) { mutableFloatStateOf(0f) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
                .pointerInput(image.id) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (scale * zoom).coerceIn(1f, 4f)
                        scale = nextScale
                        if (nextScale > 1f) {
                            offsetX += pan.x
                            offsetY += pan.y
                        } else {
                            offsetX = 0f
                            offsetY = 0f
                        }
                    }
                }
        ) {
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = image.title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .align(Alignment.Center)
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offsetX,
                            translationY = offsetY
                        )
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(16.dp)
            ) {
                TopBarCircleButton(
                    icon = KaunokkiIcons.Close,
                    contentDescription = "Sulje",
                    onClick = onDismiss
                )
            }
            if (image.title.isNotBlank() || image.description.isNotBlank()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.65f))
                        .navigationBarsPadding()
                        .padding(16.dp)
                ) {
                    if (image.title.isNotBlank()) {
                        Text(image.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    if (image.description.isNotBlank()) {
                        Text(image.description, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VasuSubScreen(
    state: KaunokkiUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSelectChild: (String) -> Unit,
    onCycleChild: () -> Unit,
    onOpenBrowser: () -> Unit
) {
    val plan = state.combinedPlan

    Column(
        modifier = Modifier
            .fillMaxSize()
            .kaunokkiScreenBackdrop()
    ) {
        SubScreenTopBar(
            title = "Varhaiskasvatussuunnitelma",
            onBack = onBack,
            onRefresh = onRefresh,
            onOpenBrowser = onOpenBrowser,
            showChildSwitcher = state.showChildSwitcher,
            children = state.children,
            selectedChildId = state.selectedChildId,
            onCycleChild = onCycleChild,
            onSelectChild = onSelectChild
        )
        if (state.planLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

        if (state.showChildSwitcher && state.selectedChildId.isBlank() && state.children.size > 1) {
            ChildContextBannerRow(
                children = state.children,
                activeChildId = state.activeChild?.id.orEmpty(),
                onSelectChild = onSelectChild
            )
        }

        PullToRefreshBox(
            isRefreshing = state.planLoading,
            onRefresh = onRefresh,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (plan == null && !state.planLoading) {
            EmptyStateBox(
                message = "Suunnitelmaa ei voitu ladata. Tarkista tiedot verkkosivuilta selaimessa.",
                actionLabel = "Avaa selaimessa",
                onAction = onOpenBrowser
            )
        } else if (plan != null) {
            LazyColumn(
                contentPadding = PaddingValues(start = KaunokkiDimens.ScreenHorizontalPadding, end = KaunokkiDimens.ScreenHorizontalPadding, top = 12.dp, bottom = KaunokkiDimens.ListBottomPadding),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "vasu_header") {
                    KaunokkiCard(cornerRadius = KaunokkiDimens.CardRadius, borderWidth = 1.dp) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = plan.childName.ifBlank { state.activeChild?.name ?: "" },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = listOf(plan.centreName, plan.groupName).filter { it.isNotBlank() }.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (plan.childBirthDate.isNotBlank()) {
                                Text("Syntymäaika: ${plan.childBirthDate}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (plan.guardians.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                Text("Huoltajat: ${plan.guardians.joinToString(", ")}", style = MaterialTheme.typography.bodySmall)
                            }
                            if (plan.teachers.isNotEmpty()) {
                                Spacer(Modifier.height(2.dp))
                                Text("Opettaja: ${plan.teachers.joinToString(", ")}", style = MaterialTheme.typography.bodySmall)
                            }
                            if (plan.otherPersonnel.isNotBlank()) {
                                Text(plan.otherPersonnel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                if (plan.groupValues.isNotBlank() || plan.groupObjectives.isNotBlank()) {
                    item(key = "vasu_group") {
                        ExpandablePlanCard(
                            title = "Ryhmän varhaiskasvatussuunnitelma",
                            subtitle = null,
                            body = listOfNotNull(
                                plan.groupValues.takeIf { it.isNotBlank() }?.let { "Arvot:\n$it" },
                                plan.groupObjectives.takeIf { it.isNotBlank() }?.let { "Tavoitteet:\n$it" }
                            ).joinToString("\n\n")
                        )
                    }
                }

                if (plan.learningAreas.isNotEmpty()) {
                    item(key = "vasu_prep_hdr") {
                        val modStr = if (plan.prepModified.isNotBlank()) " · ${plan.prepModified}" else ""
                        Text(
                            text = "1. ${plan.prepSectionTitle}$modStr",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                        )
                    }
                    itemsIndexed(plan.learningAreas, key = { i, a -> "la_${i}_${a.title}" }) { _, area ->
                        ExpandablePlanCard(
                            title = area.title.ifBlank { "Osa-alue" },
                            subtitle = area.subtitle.takeIf { it.isNotBlank() },
                            body = area.text.ifBlank { "Ei vielä merkintöjä." },
                            initiallyExpanded = area.text.isNotBlank()
                        )
                    }
                }

                val filledObjectives = plan.discussionObjectives.filter { it.text.isNotBlank() }
                if (filledObjectives.isNotEmpty()) {
                    item(key = "vasu_disc_hdr") {
                        Text(
                            text = "${plan.discussionSectionTitle} ${if (plan.discussionModified.isNotBlank()) "· ${plan.discussionModified}" else ""}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                        )
                    }
                    itemsIndexed(filledObjectives, key = { i, b -> "obj_${i}_${b.title}" }) { _, blk ->
                        ExpandablePlanCard(
                            title = blk.title,
                            subtitle = blk.saved.takeIf { it.isNotBlank() },
                            body = blk.text,
                            initiallyExpanded = true
                        )
                    }
                }

                val filledOther = plan.discussionOtherItems.filter { it.text.isNotBlank() }
                itemsIndexed(filledOther, key = { i, b -> "oth_${i}_${b.title}" }) { _, blk ->
                    ExpandablePlanCard(
                        title = blk.title,
                        subtitle = blk.saved.takeIf { it.isNotBlank() },
                        body = blk.text
                    )
                }

                item(key = "vasu_browser_btn") {
                    OutlinedButton(
                        onClick = onOpenBrowser,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(KaunokkiIcons.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Muokkaa tai täytä havaintoja selaimessa")
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun ExpandablePlanCard(
    title: String,
    subtitle: String?,
    body: String,
    initiallyExpanded: Boolean = false
) {
    val kk = LocalKaunokkiColors.current
    var expanded by remember(title) { mutableStateOf(initiallyExpanded) }
    KaunokkiCard(borderWidth = 1.dp, onClick = { expanded = !expanded }) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    if (!subtitle.isNullOrBlank()) {
                        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text(
                    text = if (expanded) "Piilota" else "Näytä",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
            if (expanded && body.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = kk.subtleBorder)
                Spacer(Modifier.height(10.dp))
                Text(body, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun ChildContextBannerRow(
    children: List<fi.kaunokki.v2.data.ChildInfo>,
    activeChildId: String,
    onSelectChild: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Lapsi:",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        children.forEach { child ->
            val isSel = child.id == activeChildId
            FilterChip(
                selected = isSel,
                onClick = { onSelectChild(child.id) },
                label = { Text(child.displayName) },
                colors = kaunokkiFilterChipColors(),
                border = kaunokkiFilterChipBorder(isSel)
            )
        }
    }
}
