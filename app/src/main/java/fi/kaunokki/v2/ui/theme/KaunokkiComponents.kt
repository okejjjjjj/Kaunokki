package fi.kaunokki.v2.ui.theme

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fi.kaunokki.v2.data.ChildInfo
import fi.kaunokki.v2.data.KaunokkiCookieJar
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import java.net.URI
import java.util.concurrent.atomic.AtomicLong
import androidx.compose.ui.res.stringResource
import fi.kaunokki.v2.R

object KaunokkiDimens {
    val CardRadius = 18.dp
    val CardRadiusCompact = 16.dp
    val ControlRadius = 14.dp
    val FieldRadius = 12.dp
    val GridCellRadius = 10.dp
    val ChipRadius = 8.dp
    val MiniBarRadius = 6.dp
    val GridPillRadius = 5.dp
    val LegendSwatchRadius = 3.dp
    val GridMiniBarRadius = 2.dp
    val PillRadius = 99.dp
    val ScreenHorizontalPadding = 14.dp
    val ListBottomPadding = 24.dp
    val ListBottomPaddingWithFab = 84.dp
}

@Composable
fun rememberIsLandscape(): Boolean {
    val config = LocalConfiguration.current
    return config.orientation == Configuration.ORIENTATION_LANDSCAPE || config.screenWidthDp >= 600
}

fun DrawScope.drawDiagonalHatch(
    color: Color,
    stepPx: Float,
    strokeWidthPx: Float,
    startX: Float = 0f,
    endX: Float = size.width,
    cap: StrokeCap = StrokeCap.Round
) {
    val safeStart = startX.coerceIn(0f, size.width)
    val safeEnd = endX.coerceIn(safeStart, size.width)
    if (safeEnd <= safeStart || stepPx <= 0f) return
    var xBottom = safeStart - size.height
    while (xBottom < safeEnd) {
        val tStart = maxOf(0f, safeStart - xBottom)
        val tEnd = minOf(size.height, safeEnd - xBottom)
        if (tEnd > tStart) {
            drawLine(
                color = color,
                start = Offset(xBottom + tStart, size.height - tStart),
                end = Offset(xBottom + tEnd, size.height - tEnd),
                strokeWidth = strokeWidthPx,
                cap = cap
            )
        }
        xBottom += stepPx
    }
}

fun DrawScope.drawDiagonalHatch(
    brush: Brush,
    stepPx: Float,
    strokeWidthPx: Float,
    startX: Float = 0f,
    endX: Float = size.width,
    cap: StrokeCap = StrokeCap.Round
) {
    val safeStart = startX.coerceIn(0f, size.width)
    val safeEnd = endX.coerceIn(safeStart, size.width)
    if (safeEnd <= safeStart || stepPx <= 0f) return
    var xBottom = safeStart - size.height
    while (xBottom < safeEnd) {
        val tStart = maxOf(0f, safeStart - xBottom)
        val tEnd = minOf(size.height, safeEnd - xBottom)
        if (tEnd > tStart) {
            drawLine(
                brush = brush,
                start = Offset(xBottom + tStart, size.height - tStart),
                end = Offset(xBottom + tEnd, size.height - tEnd),
                strokeWidth = strokeWidthPx,
                cap = cap
            )
        }
        xBottom += stepPx
    }
}

@Composable
fun Modifier.kaunokkiScreenBackdrop(): Modifier {
    val kk = LocalKaunokkiColors.current
    val bg = MaterialTheme.colorScheme.background
    return this.background(
        Brush.verticalGradient(
            0.0f to kk.ambientTopGlow,
            0.22f to kk.ambientMidFade,
            0.48f to bg,
            1.0f to bg
        )
    )
}

@Composable
fun KaunokkiCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = KaunokkiDimens.CardRadius,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = LocalKaunokkiColors.current.subtleBorder,
    borderWidth: Dp = 1.dp,
    gradientColors: List<Color>? = null,
    subtleSheen: Boolean = true,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val kk = LocalKaunokkiColors.current
    val shape = RoundedCornerShape(cornerRadius)
    val colors = CardDefaults.cardColors(
        containerColor = if (gradientColors != null) Color.Transparent else containerColor
    )
    val border = BorderStroke(borderWidth, borderColor)

    val innerContent: @Composable ColumnScope.() -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (gradientColors != null) {
                        Modifier.background(Brush.horizontalGradient(gradientColors))
                    } else {
                        Modifier
                    }
                )
                .drawBehind {
                    if (subtleSheen) {
                        val sheenColor = kk.cardSheenTop
                        drawLine(
                            brush = Brush.horizontalGradient(
                                0.0f to Color.Transparent,
                                0.25f to sheenColor,
                                0.75f to sheenColor,
                                1.0f to Color.Transparent
                            ),
                            start = Offset(0f, 0.8f),
                            end = Offset(size.width, 0.8f),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                },
            content = content
        )
    }

    if (onClick != null) {
        Card(
            onClick = onClick,
            shape = shape,
            colors = colors,
            border = border,
            modifier = modifier.fillMaxWidth(),
            content = innerContent
        )
    } else {
        Card(
            shape = shape,
            colors = colors,
            border = border,
            modifier = modifier.fillMaxWidth(),
            content = innerContent
        )
    }
}

@Composable
fun TopBarCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier
) {
    val kk = LocalKaunokkiColors.current
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = if (kk.isDark) 0.78f else 0.92f),
        border = BorderStroke(0.9.dp, kk.subtleBorder),
        modifier = modifier.size(40.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
fun TopBarMenuButton(
    onOpenSettings: (() -> Unit)? = null,
    onOpenBrowser: (() -> Unit)? = null,
    openBrowserLabel: String = stringResource(R.string.action_open_in_browser),
    modifier: Modifier = Modifier
) {
    if (onOpenSettings == null && onOpenBrowser == null) return
    if (onOpenSettings == null && onOpenBrowser != null) {
        TopBarCircleButton(
            icon = KaunokkiIcons.OpenInBrowser,
            contentDescription = openBrowserLabel,
            onClick = onOpenBrowser,
            modifier = modifier
        )
        return
    }
    var menuExpanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        TopBarCircleButton(
            icon = KaunokkiIcons.MoreVert,
            contentDescription = stringResource(R.string.action_menu),
            onClick = { menuExpanded = true }
        )
        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false }
        ) {
            if (onOpenSettings != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_settings)) },
                    leadingIcon = {
                        Icon(
                            imageVector = KaunokkiIcons.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onOpenSettings()
                    }
                )
            }
            if (onOpenBrowser != null) {
                DropdownMenuItem(
                    text = { Text(openBrowserLabel) },
                    leadingIcon = {
                        Icon(
                            imageVector = KaunokkiIcons.OpenInBrowser,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onOpenBrowser()
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreenTopBar(
    title: String,
    subtitle: String? = null,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    titleLeadingIcon: (@Composable () -> Unit)? = null
) {
    TopAppBar(
        windowInsets = WindowInsets(0, 0, 0, 0),
        navigationIcon = { navigationIcon?.invoke() },
        title = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (titleLeadingIcon != null) {
                        titleLeadingIcon()
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        actions = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(end = 12.dp),
                content = actions
            )
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubScreenTopBar(
    title: String,
    onBack: () -> Unit,
    onRefresh: (() -> Unit)? = null,
    onOpenBrowser: (() -> Unit)? = null,
    showChildSwitcher: Boolean = false,
    children: List<ChildInfo> = emptyList(),
    selectedChildId: String = "",
    onCycleChild: (() -> Unit)? = null,
    onSelectChild: ((String) -> Unit)? = null,
    trailingAction: (@Composable () -> Unit)? = null,
    subtitle: String? = null,
    onOpenSettings: (() -> Unit)? = null
) {
    TopAppBar(
        windowInsets = WindowInsets(0, 0, 0, 0),
        navigationIcon = {
            Box(modifier = Modifier.padding(start = 10.dp)) {
                TopBarCircleButton(
                    icon = KaunokkiIcons.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                    onClick = onBack
                )
            }
        },
        title = {
            Column(modifier = Modifier.padding(start = 6.dp)) {
                Text(
                    text = title,
                    style = if (subtitle.isNullOrBlank()) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        actions = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(end = 12.dp)
            ) {
                if (showChildSwitcher && onCycleChild != null && onSelectChild != null && children.isNotEmpty()) {
                    ChildAvatarSwitcherButton(
                        children = children,
                        selectedChildId = selectedChildId,
                        onCycleChild = onCycleChild,
                        onSelectChild = onSelectChild,
                        showLabel = false
                    )
                }
                trailingAction?.invoke()
                if (onRefresh != null) {
                    TopBarCircleButton(
                        icon = KaunokkiIcons.Refresh,
                        contentDescription = stringResource(R.string.action_refresh),
                        onClick = onRefresh
                    )
                }
                if (onOpenSettings != null || onOpenBrowser != null) {
                    TopBarMenuButton(
                        onOpenSettings = onOpenSettings,
                        onOpenBrowser = onOpenBrowser
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
    )
}


@Composable
fun kaunokkiFilterChipColors(): SelectableChipColors {
    val kk = LocalKaunokkiColors.current
    return FilterChipDefaults.filterChipColors(
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = if (kk.isDark) 0.55f else 0.9f),
        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        selectedContainerColor = kk.accentTeal.container,
        selectedLabelColor = kk.accentTeal.content,
        selectedLeadingIconColor = kk.accentTeal.content
    )
}

@Composable
fun kaunokkiFilterChipBorder(selected: Boolean): BorderStroke {
    val kk = LocalKaunokkiColors.current
    return BorderStroke(
        width = if (selected) 1.2.dp else 1.dp,
        color = if (selected) kk.accentTeal.border else kk.subtleBorder
    )
}

@Composable
fun kaunokkiSwitchColors(): SwitchColors {
    val kk = LocalKaunokkiColors.current
    return SwitchDefaults.colors(
        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
        checkedTrackColor = MaterialTheme.colorScheme.primary,
        checkedBorderColor = MaterialTheme.colorScheme.primary,
        uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
        uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
        uncheckedBorderColor = kk.subtleBorder,
        disabledCheckedThumbColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f),
        disabledCheckedTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
        disabledCheckedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
        disabledUncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
        disabledUncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        disabledUncheckedBorderColor = kk.subtleBorder.copy(alpha = 0.55f)
    )
}


fun resolveChildPalette(
    childId: String,
    fallbackIdx: Int,
    children: List<ChildInfo>,
    palettes: List<AccentPalette>
): AccentPalette {
    val found = children.indexOfFirst { it.id == childId }
    val safeIdx = if (found >= 0) found else (children.size + fallbackIdx)
    return palettes[safeIdx % palettes.size]
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChildAvatarSwitcherButton(
    children: List<ChildInfo>,
    selectedChildId: String,
    onCycleChild: () -> Unit,
    onSelectChild: (String) -> Unit,
    showLabel: Boolean = false,
    modifier: Modifier = Modifier
) {
    val kk = LocalKaunokkiColors.current
    var menuExpanded by remember { mutableStateOf(false) }

    val selectedIndex = children.indexOfFirst { it.id == selectedChildId }
    val selectedChild = if (selectedIndex >= 0) children[selectedIndex] else null
    val palette = if (selectedChild != null) {
        kk.childPalettes[selectedIndex % kk.childPalettes.size]
    } else {
        kk.accentIndigo
    }

    val bmp = if (selectedChild != null) {
        rememberKaunokkiImage(base64 = selectedChild.photoBase64, url = selectedChild.photoUrl)
    } else {
        null
    }

    Box(modifier = modifier) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface.copy(alpha = if (kk.isDark) 0.85f else 0.95f),
            border = BorderStroke(1.1.dp, palette.border),
            modifier = Modifier
                .clip(CircleShape)
                .combinedClickable(
                    onClick = onCycleChild,
                    onLongClick = { menuExpanded = true }
                )
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = if (showLabel) {
                    Modifier.padding(start = 3.dp, end = 10.dp, top = 3.dp, bottom = 3.dp)
                } else {
                    Modifier.padding(3.dp)
                }
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    palette.container,
                                    palette.content.copy(alpha = if (kk.isDark) 0.32f else 0.24f)
                                )
                            )
                        )
                ) {
                    when {
                        bmp != null -> {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = selectedChild?.displayName ?: stringResource(R.string.child_photo_cd),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        selectedChild != null -> {
                            Text(
                                text = selectedChild.initials,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = palette.content
                            )
                        }
                        else -> {
                            Icon(
                                imageVector = KaunokkiIcons.Groups,
                                contentDescription = stringResource(R.string.child_all),
                                tint = palette.content,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (showLabel) {
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = selectedChild?.displayName ?: stringResource(R.string.child_all_short),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false }
        ) {
            children.forEach { child ->
                val isSelected = selectedChildId == child.id
                DropdownMenuItem(
                    text = {
                        Text(
                            text = child.displayName,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    },
                    trailingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = KaunokkiIcons.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    } else null,
                    onClick = {
                        menuExpanded = false
                        onSelectChild(child.id)
                    }
                )
            }
            val allSelected = selectedChildId.isBlank()
            DropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(R.string.child_all),
                        fontWeight = if (allSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (allSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                },
                trailingIcon = if (allSelected) {
                    {
                        Icon(
                            imageVector = KaunokkiIcons.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else null,
                onClick = {
                    menuExpanded = false
                    onSelectChild("")
                }
            )
        }
    }
}

@Composable
fun KaunokkiSheetActions(
    onCancel: () -> Unit,
    confirmLabel: String,
    confirmEnabled: Boolean = true,
    onConfirm: () -> Unit,
    cancelLabel: String = stringResource(R.string.action_cancel)
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedButton(
            onClick = onCancel,
            shape = RoundedCornerShape(KaunokkiDimens.ControlRadius),
            modifier = Modifier.weight(1f)
        ) { Text(cancelLabel) }
        Button(
            onClick = onConfirm,
            enabled = confirmEnabled,
            shape = RoundedCornerShape(KaunokkiDimens.ControlRadius),
            modifier = Modifier.weight(1.35f)
        ) { Text(confirmLabel, fontWeight = FontWeight.Bold) }
    }
}

@Composable
fun KaunokkiConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    isDestructive: Boolean = true,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = confirmLabel,
                    color = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

@Composable
fun EmptyStateBox(
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    title: String? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (!title.isNullOrBlank()) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
            }
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            val hasPrimary = !actionLabel.isNullOrBlank() && onAction != null
            val hasSecondary = !secondaryActionLabel.isNullOrBlank() && onSecondaryAction != null
            if (hasPrimary || hasSecondary) {
                Spacer(Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (hasPrimary) {
                        TextButton(onClick = onAction) { Text(actionLabel) }
                    }
                    if (hasSecondary) {
                        TextButton(onClick = onSecondaryAction) { Text(secondaryActionLabel) }
                    }
                }
            }
        }
    }
}

@Composable
fun KaunokkiBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    borderColor: Color? = null,
    borderWidth: Dp = 0.8.dp,
    cornerRadius: Dp = KaunokkiDimens.PillRadius,
    leadingIcon: ImageVector? = null,
    leadingIconSize: Dp = 14.dp,
    leadingIconContentDescription: String? = null,
    trailingIcon: ImageVector? = null,
    trailingIconSize: Dp = 15.dp,
    textStyle: TextStyle = MaterialTheme.typography.labelSmall,
    fontWeight: FontWeight = FontWeight.Bold,
    horizontalPadding: Dp = 9.dp,
    verticalPadding: Dp = 3.dp,
    onClick: (() -> Unit)? = null
) {
    val shape = RoundedCornerShape(cornerRadius)
    val border = borderColor?.let { BorderStroke(borderWidth, it) }
    val inner: @Composable () -> Unit = {
        Row(
            modifier = Modifier.padding(horizontal = horizontalPadding, vertical = verticalPadding),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = leadingIconContentDescription,
                    tint = contentColor,
                    modifier = Modifier.size(leadingIconSize)
                )
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = text,
                style = textStyle,
                fontWeight = fontWeight,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (trailingIcon != null) {
                Spacer(Modifier.width(2.dp))
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(trailingIconSize)
                )
            }
        }
    }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            color = containerColor,
            shape = shape,
            border = border,
            modifier = modifier,
            content = inner
        )
    } else {
        Surface(
            color = containerColor,
            shape = shape,
            border = border,
            modifier = modifier,
            content = inner
        )
    }
}

@Composable
fun KaunokkiBanner(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    borderColor: Color? = null,
    borderWidth: Dp = 0.9.dp,
    cornerRadius: Dp = KaunokkiDimens.FieldRadius,
    icon: ImageVector? = null,
    iconSize: Dp = 18.dp,
    textStyle: TextStyle = MaterialTheme.typography.bodySmall,
    fontWeight: FontWeight = FontWeight.Normal,
    horizontalPadding: Dp = 12.dp,
    verticalPadding: Dp = 9.dp,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(cornerRadius),
        border = borderColor?.let { BorderStroke(borderWidth, it) },
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = horizontalPadding, vertical = verticalPadding),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(iconSize)
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = textStyle,
                fontWeight = fontWeight,
                color = contentColor,
                modifier = Modifier.weight(1f)
            )
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                TextButton(
                    onClick = onAction,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = contentColor
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KaunokkiTimePickerDialog(
    title: String,
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (hour: Int, minute: Int) -> Unit
) {
    val kk = LocalKaunokkiColors.current
    val pickerState = rememberTimePickerState(
        initialHour = initialHour.coerceIn(0, 23),
        initialMinute = initialMinute.coerceIn(0, 59),
        is24Hour = true
    )
    val isLandscape = rememberIsLandscape()
    var useKeyboardInput by remember(isLandscape) { mutableStateOf(isLandscape) }
    val pickerColors = TimePickerDefaults.colors(
        clockDialColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        selectorColor = MaterialTheme.colorScheme.primary,
        containerColor = MaterialTheme.colorScheme.surface,
        periodSelectorBorderColor = kk.subtleBorder,
        clockDialSelectedContentColor = MaterialTheme.colorScheme.onPrimary,
        clockDialUnselectedContentColor = MaterialTheme.colorScheme.onSurface,
        timeSelectorSelectedContainerColor = kk.accentTeal.container,
        timeSelectorUnselectedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
        timeSelectorSelectedContentColor = kk.accentTeal.content,
        timeSelectorUnselectedContentColor = MaterialTheme.colorScheme.onSurface
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(KaunokkiDimens.CardRadius),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, kk.subtleBorder),
            tonalElevation = 6.dp,
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .widthIn(min = 300.dp, max = if (isLandscape) 420.dp else 380.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                )

                if (useKeyboardInput) {
                    TimeInput(state = pickerState, colors = pickerColors)
                } else {
                    TimePicker(state = pickerState, colors = pickerColors)
                }

                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = { useKeyboardInput = !useKeyboardInput }) {
                        Icon(
                            imageVector = if (useKeyboardInput) KaunokkiIcons.Clock else KaunokkiIcons.Keyboard,
                            contentDescription = if (useKeyboardInput) {
                                stringResource(R.string.time_picker_switch_to_clock)
                            } else {
                                stringResource(R.string.time_picker_switch_to_keyboard)
                            },
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onDismiss) {
                            Text(stringResource(R.string.action_cancel))
                        }
                        Button(
                            onClick = { onConfirm(pickerState.hour, pickerState.minute) },
                            shape = RoundedCornerShape(KaunokkiDimens.ControlRadius)
                        ) {
                            Text(stringResource(R.string.action_select), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

object KaunokkiImageLoader {

    private const val MAX_DIM_PX = 1080
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val MAX_REDIRECTS = 5

    private val memoryCache: LruCache<String, Bitmap> = run {
        val maxKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt()
        val cacheSizeKb = (maxKb / 8).coerceIn(4 * 1024, 24 * 1024)
        object : LruCache<String, Bitmap>(cacheSizeKb) {
            override fun sizeOf(key: String, bitmap: Bitmap): Int = bitmap.byteCount / 1024
        }
    }

    private val loaderScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<Bitmap?>>()
    private val cacheGeneration = AtomicLong(0L)

    fun cacheKeyFor(base64: String?, url: String?): String = when {
        !url.isNullOrBlank() -> "url:${KaunokkiCookieJar.resolveUrl(url)}"
        !base64.isNullOrBlank() -> {
            val len = base64.length
            val midStart = (len / 2 - 24).coerceAtLeast(0)
            val midEnd = (midStart + 48).coerceAtMost(len)
            "b64:$len:${base64.take(48).hashCode()}:${base64.substring(midStart, midEnd).hashCode()}:${base64.takeLast(48).hashCode()}"
        }
        else -> ""
    }

    fun getCached(key: String): Bitmap? = memoryCache.get(key)

    fun clearCache() {
        cacheGeneration.incrementAndGet()
        memoryCache.evictAll()
        inFlight.entries.forEach { (key, def) ->
            if (inFlight.remove(key, def)) {
                def.complete(null)
            }
        }
    }

    suspend fun load(base64: String?, url: String?): Bitmap? {
        val resolvedUrl = url?.takeIf { it.isNotBlank() }?.let { KaunokkiCookieJar.resolveUrl(it) }
        val cacheKey = cacheKeyFor(base64, resolvedUrl)
        if (cacheKey.isEmpty()) return null
        memoryCache.get(cacheKey)?.let { return it }

        inFlight[cacheKey]?.let { return it.await() }
        val gen = cacheGeneration.get()
        val deferred = CompletableDeferred<Bitmap?>()
        val existing = inFlight.putIfAbsent(cacheKey, deferred)
        if (existing != null) return existing.await()

        loaderScope.launch {
            try {
                val fromB64 = if (!base64.isNullOrBlank()) decodeSampledBase64(base64) else null
                val decoded = fromB64 ?: if (!resolvedUrl.isNullOrBlank()) downloadSampledUrl(resolvedUrl) else null
                if (decoded != null && cacheGeneration.get() == gen) {
                    memoryCache.put(cacheKey, decoded)
                    deferred.complete(decoded)
                } else {
                    deferred.complete(null)
                }
            } catch (_: Throwable) {
                deferred.complete(null)
            } finally {
                inFlight.remove(cacheKey, deferred)
            }
        }
        return deferred.await()
    }

    private fun decodeSampledBase64(raw: String): Bitmap? = runCatching {
        val pure = raw.substringAfter("base64,", raw)
        val bytes = Base64.decode(pure, Base64.DEFAULT)
        decodeSampledBytes(bytes)
    }.getOrNull()

    private fun downloadSampledUrl(urlStr: String): Bitmap? {
        var current = urlStr.trim()
        if (!current.startsWith("https://", ignoreCase = true)) return null
        return runCatching {
            repeat(MAX_REDIRECTS) {
                if (!current.startsWith("https://", ignoreCase = true)) return@runCatching null
                var conn: HttpURLConnection? = null
                try {
                    val activeConn = (URL(current).openConnection() as HttpURLConnection).apply {
                        connectTimeout = CONNECT_TIMEOUT_MS
                        readTimeout = READ_TIMEOUT_MS
                        instanceFollowRedirects = false
                        // Lähetetään istunto-otsikot vain tämän kierroksen isännälle (ei vuoda uudelleenohjauksissa)
                        KaunokkiCookieJar.authHeaderFor(current)?.let { setRequestProperty("Authorization", it) }
                        KaunokkiCookieJar.getCookie(current)?.let { setRequestProperty("Cookie", it) }
                    }
                    conn = activeConn
                    val code = activeConn.responseCode
                    if (code in 300..399) {
                        val loc = activeConn.getHeaderField("Location")?.trim()
                        if (loc.isNullOrBlank()) return@runCatching null
                        val nextUrl = runCatching { URI(current).resolve(loc).toString() }.getOrNull()
                            ?: return@runCatching null
                        if (!nextUrl.startsWith("https://", ignoreCase = true)) return@runCatching null
                        current = nextUrl
                        return@repeat
                    }
                    if (code !in 200..299) return@runCatching null
                    val out = ByteArrayOutputStream()
                    activeConn.inputStream.use { input ->
                        val buf = ByteArray(8192)
                        var total = 0
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            total += n
                            if (total > 12 * 1024 * 1024) return@runCatching null // 12 MB safety cap
                            out.write(buf, 0, n)
                        }
                    }
                    return@runCatching decodeSampledBytes(out.toByteArray())
                } finally {
                    conn?.disconnect()
                }
            }
            null
        }.getOrNull()
    }

    private fun decodeSampledBytes(bytes: ByteArray): Bitmap? {
        if (bytes.isEmpty()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while ((bounds.outWidth / sample) > MAX_DIM_PX || (bounds.outHeight / sample) > MAX_DIM_PX) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }
}

@Composable
fun rememberKaunokkiImage(base64: String?, url: String?): Bitmap? {
    val cacheKey = remember(base64, url) {
        KaunokkiImageLoader.cacheKeyFor(base64, url)
    }
    var bmp by remember(cacheKey) {
        mutableStateOf(if (cacheKey.isNotEmpty()) KaunokkiImageLoader.getCached(cacheKey) else null)
    }
    LaunchedEffect(cacheKey) {
        if (bmp == null && cacheKey.isNotEmpty()) {
            bmp = KaunokkiImageLoader.load(base64, url)
        }
    }
    return bmp
}
