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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fi.kaunokki.v2.data.ChildInfo
import fi.kaunokki.v2.data.KaunokkiCookieJar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

object KaunokkiDimens {
    val CardRadius = 18.dp
    val CardRadiusCompact = 16.dp
    val ControlRadius = 14.dp
    val ScreenHorizontalPadding = 14.dp
    val ListBottomPadding = 24.dp
    val ListBottomPaddingWithFab = 84.dp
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
    cornerRadius: Dp = 18.dp,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = LocalKaunokkiColors.current.subtleBorder,
    borderWidth: Dp = 0.9.dp,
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
        modifier = modifier.size(38.dp)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreenTopBar(
    title: String,
    subtitle: String? = null,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    TopAppBar(
        windowInsets = WindowInsets(0, 0, 0, 0),
        navigationIcon = { navigationIcon?.invoke() },
        title = {
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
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
    trailingAction: (@Composable () -> Unit)? = null
) {
    TopAppBar(
        windowInsets = WindowInsets(0, 0, 0, 0),
        navigationIcon = {
            Box(modifier = Modifier.padding(start = 10.dp)) {
                TopBarCircleButton(
                    icon = KaunokkiIcons.ArrowBack,
                    contentDescription = "Takaisin",
                    onClick = onBack
                )
            }
        },
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 6.dp)
            )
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
                        contentDescription = "Päivitä",
                        onClick = onRefresh
                    )
                }
                if (onOpenBrowser != null) {
                    TopBarCircleButton(
                        icon = KaunokkiIcons.OpenInBrowser,
                        contentDescription = "Avaa selaimessa",
                        onClick = onOpenBrowser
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
        disabledCheckedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    )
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
    val childPalettes = listOf(kk.accentTeal, kk.accentIndigo, kk.accentCoral, kk.accentViolet)
    val palette = if (selectedChild != null) {
        childPalettes[selectedIndex % childPalettes.size]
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
                        .size(32.dp)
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
                                contentDescription = selectedChild?.displayName ?: "Lapsen kuva",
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
                                contentDescription = "Kaikki lapset",
                                tint = palette.content,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (showLabel) {
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = selectedChild?.displayName ?: "Kaikki",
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
                        text = "Kaikki lapset",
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
    cancelLabel: String = "Peruuta"
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedButton(
            onClick = onCancel,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.weight(1f)
        ) { Text(cancelLabel) }
        Button(
            onClick = onConfirm,
            enabled = confirmEnabled,
            shape = RoundedCornerShape(14.dp),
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
            TextButton(onClick = onDismiss) { Text("Peruuta") }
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

object KaunokkiImageLoader {

    private const val MAX_DIM_PX = 1080
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 15_000

    private val memoryCache: LruCache<String, Bitmap> = run {
        val maxKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt()
        val cacheSizeKb = (maxKb / 8).coerceIn(4 * 1024, 24 * 1024)
        object : LruCache<String, Bitmap>(cacheSizeKb) {
            override fun sizeOf(key: String, bitmap: Bitmap): Int = bitmap.byteCount / 1024
        }
    }

    fun getCached(key: String): Bitmap? = memoryCache.get(key)

    fun clearCache() {
        memoryCache.evictAll()
    }

    suspend fun load(base64: String?, url: String?): Bitmap? {
        val cacheKey = when {
            !url.isNullOrBlank() -> "url:$url"
            !base64.isNullOrBlank() -> "b64:${base64.length}:${base64.take(48).hashCode()}"
            else -> return null
        }
        memoryCache.get(cacheKey)?.let { return it }

        val decoded = withContext(Dispatchers.IO) {
            val fromB64 = if (!base64.isNullOrBlank()) decodeSampledBase64(base64) else null
            fromB64 ?: if (!url.isNullOrBlank()) downloadSampledUrl(url) else null
        }
        if (decoded != null) {
            memoryCache.put(cacheKey, decoded)
        }
        return decoded
    }

    private fun decodeSampledBase64(raw: String): Bitmap? = runCatching {
        val pure = raw.substringAfter("base64,", raw)
        val bytes = Base64.decode(pure, Base64.DEFAULT)
        decodeSampledBytes(bytes)
    }.getOrNull()

    private fun downloadSampledUrl(urlStr: String): Bitmap? {
        var conn: HttpURLConnection? = null
        return runCatching {
            val activeConn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                KaunokkiCookieJar.authHeaderFor(urlStr)?.let { setRequestProperty("Authorization", it) }
                KaunokkiCookieJar.getCookie(urlStr)?.let { setRequestProperty("Cookie", it) }
            }
            conn = activeConn
            if (activeConn.responseCode !in 200..299) return@runCatching null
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
            decodeSampledBytes(out.toByteArray())
        }.getOrNull().also {
            conn?.disconnect()
        }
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
        when {
            !url.isNullOrBlank() -> "url:$url"
            !base64.isNullOrBlank() -> "b64:${base64.length}:${base64.take(48).hashCode()}"
            else -> ""
        }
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
