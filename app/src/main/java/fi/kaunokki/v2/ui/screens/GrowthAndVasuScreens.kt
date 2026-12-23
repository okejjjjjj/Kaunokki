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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fi.kaunokki.v2.data.ChildInfo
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
import android.widget.Toast
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import fi.kaunokki.v2.data.KaunokkiShareHelper
import kotlinx.coroutines.launch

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
                        itemsIndexed(state.folderImages, key = { idx, img -> "${idx}_${img.id}" }) { _, img ->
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
            itemsIndexed(state.growthFolders, key = { idx, f -> "${idx}_${f.id}" }) { _, folder ->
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
    val kk = LocalKaunokkiColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bmp = rememberKaunokkiImage(base64 = image.base64, url = image.imageUrl)
    var actionBusy by remember(image.id) { mutableStateOf(false) }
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
                .background(kk.mediaScrim)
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
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (actionBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = kk.onMediaScrim
                    )
                }
                if (bmp != null) {
                    TopBarCircleButton(
                        icon = KaunokkiIcons.Download,
                        contentDescription = "Tallenna galleriaan",
                        onClick = {
                            if (actionBusy) return@TopBarCircleButton
                            actionBusy = true
                            scope.launch {
                                val res = KaunokkiShareHelper.saveBitmapToGallery(
                                    context,
                                    bmp,
                                    image.title.ifBlank { "kasvunkansio_${image.id}" }
                                )
                                actionBusy = false
                                val msg = res.getOrElse { it.message ?: "Tallennus epäonnistui." }
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                    TopBarCircleButton(
                        icon = KaunokkiIcons.Share,
                        contentDescription = "Jaa kuva",
                        onClick = {
                            if (actionBusy) return@TopBarCircleButton
                            actionBusy = true
                            scope.launch {
                                val res = KaunokkiShareHelper.shareBitmap(
                                    context,
                                    bmp,
                                    image.title.ifBlank { "kasvunkansio_${image.id}" }
                                )
                                actionBusy = false
                                res.onFailure {
                                    Toast.makeText(context, it.message ?: "Kuvan jako epäonnistui.", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    )
                }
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
                        .background(kk.mediaCaptionScrim)
                        .navigationBarsPadding()
                        .padding(16.dp)
                ) {
                    if (image.title.isNotBlank()) {
                        Text(image.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = kk.onMediaScrim)
                    }
                    if (image.description.isNotBlank()) {
                        Text(image.description, style = MaterialTheme.typography.bodySmall, color = kk.onMediaScrim.copy(alpha = 0.85f))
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
    val context = LocalContext.current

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
            onSelectChild = onSelectChild,
            trailingAction = if (plan != null) {
                {
                    TopBarCircleButton(
                        icon = KaunokkiIcons.Share,
                        contentDescription = "Jaa VASU",
                        onClick = {
                            val vasuText = buildString {
                                val childLabel = plan.childName.ifBlank { state.activeChild?.name.orEmpty() }
                                append("Varhaiskasvatussuunnitelma")
                                if (childLabel.isNotBlank()) append(" – ").append(childLabel)
                                val place = listOf(plan.centreName, plan.groupName).filter { it.isNotBlank() }.joinToString(" · ")
                                if (place.isNotBlank()) append("\n").append(place)
                                if (plan.childBirthDate.isNotBlank()) append("\nSyntymäaika: ").append(plan.childBirthDate)
                                if (plan.guardians.isNotEmpty()) append("\nHuoltajat: ").append(plan.guardians.joinToString(", "))
                                if (plan.teachers.isNotEmpty()) append("\nOpettaja: ").append(plan.teachers.joinToString(", "))
                                if (plan.groupValues.isNotBlank()) append("\n\nRyhmän arvot:\n").append(plan.groupValues)
                                if (plan.groupObjectives.isNotBlank()) append("\n\nRyhmän tavoitteet:\n").append(plan.groupObjectives)
                                plan.learningAreas.filter { it.text.isNotBlank() }.forEach { area ->
                                    append("\n\n").append(area.title.ifBlank { "Osa-alue" }).append("\n").append(area.text)
                                }
                                plan.discussionObjectives.filter { it.text.isNotBlank() }.forEach { blk ->
                                    append("\n\n").append(blk.title).append("\n").append(blk.text)
                                }
                                plan.discussionOtherItems.filter { it.text.isNotBlank() }.forEach { blk ->
                                    append("\n\n").append(blk.title).append("\n").append(blk.text)
                                }
                            }
                            if (!KaunokkiShareHelper.shareText(context, "Varhaiskasvatussuunnitelma", vasuText)) {
                                Toast.makeText(context, "Jakovalikkoa ei saatu avattua", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            } else null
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
                        shape = RoundedCornerShape(KaunokkiDimens.ControlRadius),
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
    val context = LocalContext.current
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
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = {
                        if (KaunokkiShareHelper.copyToClipboard(context, title, "$title\n\n$body")) {
                            Toast.makeText(context, "Osio kopioitu", Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Icon(KaunokkiIcons.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Kopioi")
                    }
                    TextButton(onClick = {
                        KaunokkiShareHelper.shareText(context, title, "$title\n\n$body")
                    }) {
                        Icon(KaunokkiIcons.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Jaa")
                    }
                }
            }
        }
    }
}

@Composable
private fun ChildContextBannerRow(
    children: List<ChildInfo>,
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
