package fi.kaunokki.v2.ui.theme

import android.app.Activity
import android.graphics.drawable.ColorDrawable
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import fi.kaunokki.v2.data.ThemeMode

@Immutable
data class AccentPalette(
    val container: Color,
    val content: Color,
    val border: Color
)

@Immutable
data class KaunokkiSemanticColors(
    val isDark: Boolean,
    val ambientTopGlow: Color,
    val ambientMidFade: Color,
    val cardSheenTop: Color,
    val todayCardStart: Color,
    val todayCardEnd: Color,
    val vacationCardBg: Color,
    val careBarTrack: Color,
    val careBarFill: Color,
    val careBarFillEnd: Color,
    val openDayTint: Color,
    val weekendDayTint: Color,
    val lockedDayTint: Color,
    val weekendAccentText: Color,
    val holidayContainer: Color,
    val holidayOnContainer: Color,
    val warnContainer: Color,
    val warnOnContainer: Color,
    val warnBorder: Color,
    val compDayContainer: Color,
    val compDayOnContainer: Color,
    val incomingBubble: Color,
    val onIncomingBubble: Color,
    val outgoingBubble: Color,
    val onOutgoingBubble: Color,
    val vacationContainer: Color,
    val vacationOnContainer: Color,
    val vacationBorder: Color,
    val subtleBorder: Color,
    val pastHatch: Color,
    val lockHatch: Color,
    val lockWatermark: Color,
    val gridHatch: Color,
    val gridLegendHatch: Color,
    val mutedBarAlpha: Float,
    val pastBarAlpha: Float,
    val mediaScrim: Color,
    val mediaCaptionScrim: Color,
    val onMediaScrim: Color,
    val accentTeal: AccentPalette,
    val accentIndigo: AccentPalette,
    val accentCoral: AccentPalette,
    val accentAmber: AccentPalette,
    val accentViolet: AccentPalette,
    val accentEmerald: AccentPalette,
    val accentSky: AccentPalette
) {
    val childPalettes: List<AccentPalette> = listOf(accentTeal, accentIndigo, accentCoral, accentViolet, accentEmerald, accentSky, accentAmber)
}

private val LightSemantic = KaunokkiSemanticColors(
    isDark = false,
    ambientTopGlow = Color(0xFFDCEEEB),
    ambientMidFade = Color(0xFFE9EFF8),
    cardSheenTop = Color(0x66FFFFFF),
    todayCardStart = Color(0xFFE1F6F0),
    todayCardEnd = Color(0xFFF3FAF8),
    vacationCardBg = Color(0xFFEDF3FE),
    careBarTrack = Color(0xFFDFE7F0),
    careBarFill = Color(0xFF137362),
    careBarFillEnd = Color(0xFF188470),
    openDayTint = Color(0xFFEAF4F1),
    weekendDayTint = Color(0xFFE6ECF7),
    lockedDayTint = Color(0xFFEBEFF5),
    weekendAccentText = Color(0xFF7D4B0A),
    holidayContainer = Color(0xFFFDE9EC),
    holidayOnContainer = Color(0xFF961F31),
    warnContainer = Color(0xFFFDF2DA),
    warnOnContainer = Color(0xFF7A4E0B),
    warnBorder = Color(0xFFE9C783),
    compDayContainer = Color(0xFFDCF2EA),
    compDayOnContainer = Color(0xFF134E3F),
    incomingBubble = Color(0xFF1A6355),
    onIncomingBubble = Color(0xFFF4FBF8),
    outgoingBubble = Color(0xFFFFFFFF),
    onOutgoingBubble = Color(0xFF111C2A),
    vacationContainer = Color(0xFFDCE9FD),
    vacationOnContainer = Color(0xFF1E4E96),
    vacationBorder = Color(0xFFA2C2F4),
    subtleBorder = Color(0xFFD5DFEB),
    pastHatch = Color(0x1653647A),
    lockHatch = Color(0x2453647A),
    lockWatermark = Color(0x1253647A),
    gridHatch = Color(0x8CD5DFEB),
    gridLegendHatch = Color(0xB3D5DFEB),
    mutedBarAlpha = 0.92f,
    pastBarAlpha = 0.90f,
    mediaScrim = Color(0xF0000000),
    mediaCaptionScrim = Color(0xA6000000),
    onMediaScrim = Color(0xFFFFFFFF),
    accentTeal = AccentPalette(
        container = Color(0xFFDDF4EE),
        content = Color(0xFF0E6959),
        border = Color(0xFF9AD8C7)
    ),
    accentIndigo = AccentPalette(
        container = Color(0xFFE4ECFE),
        content = Color(0xFF2E4DA8),
        border = Color(0xFFB1C4F6)
    ),
    accentCoral = AccentPalette(
        container = Color(0xFFFDEBE6),
        content = Color(0xFFB3442C),
        border = Color(0xFFF2BBB0)
    ),
    accentAmber = AccentPalette(
        container = Color(0xFFFDF2D9),
        content = Color(0xFF8A590D),
        border = Color(0xFFEACA87)
    ),
    accentViolet = AccentPalette(
        container = Color(0xFFEEE8FD),
        content = Color(0xFF5A37A6),
        border = Color(0xFFCBBBF4)
    ),
    accentEmerald = AccentPalette(
        container = Color(0xFFDEF5E8),
        content = Color(0xFF146B3C),
        border = Color(0xFF9FD9B8)
    ),
    accentSky = AccentPalette(
        container = Color(0xFFE0F1FD),
        content = Color(0xFF135E96),
        border = Color(0xFFA2CFF2)
    )
)

private val DarkSemantic = KaunokkiSemanticColors(
    isDark = true,
    ambientTopGlow = Color(0xFF13293A),
    ambientMidFade = Color(0xFF10192A),
    cardSheenTop = Color(0x14FFFFFF),
    todayCardStart = Color(0xFF112D37),
    todayCardEnd = Color(0xFF131E2E),
    vacationCardBg = Color(0xFF162138),
    careBarTrack = Color(0xFF1F2B3D),
    careBarFill = Color(0xFF3FD1A7),
    careBarFillEnd = Color(0xFF6CE6CC),
    openDayTint = Color(0xFF162233),
    weekendDayTint = Color(0xFF1B253A),
    lockedDayTint = Color(0xFF101723),
    weekendAccentText = Color(0xFFF2C274),
    holidayContainer = Color(0xFF3A1D29),
    holidayOnContainer = Color(0xFFFFB2C1),
    warnContainer = Color(0xFF312416),
    warnOnContainer = Color(0xFFF7C978),
    warnBorder = Color(0xFF664B26),
    compDayContainer = Color(0xFF133630),
    compDayOnContainer = Color(0xFF8BE8CA),
    incomingBubble = Color(0xFF153E3B),
    onIncomingBubble = Color(0xFFEDF8F6),
    outgoingBubble = Color(0xFF1A2538),
    onOutgoingBubble = Color(0xFFEAF0F8),
    vacationContainer = Color(0xFF1D3052),
    vacationOnContainer = Color(0xFF9DC4FF),
    vacationBorder = Color(0xFF35558C),
    subtleBorder = Color(0xFF233147),
    pastHatch = Color(0x1C90A3BC),
    lockHatch = Color(0x2E90A3BC),
    lockWatermark = Color(0x1690A3BC),
    gridHatch = Color(0x73233147),
    gridLegendHatch = Color(0xB3233147),
    mutedBarAlpha = 0.80f,
    pastBarAlpha = 0.78f,
    mediaScrim = Color(0xF0000000),
    mediaCaptionScrim = Color(0xA6000000),
    onMediaScrim = Color(0xFFFFFFFF),
    accentTeal = AccentPalette(
        container = Color(0xFF12323A),
        content = Color(0xFF66E4C2),
        border = Color(0xFF245C63)
    ),
    accentIndigo = AccentPalette(
        container = Color(0xFF1B2444),
        content = Color(0xFF99B8FF),
        border = Color(0xFF364982)
    ),
    accentCoral = AccentPalette(
        container = Color(0xFF341F27),
        content = Color(0xFFFF9C86),
        border = Color(0xFF693B43)
    ),
    accentAmber = AccentPalette(
        container = Color(0xFF302617),
        content = Color(0xFFF6C873),
        border = Color(0xFF634C27)
    ),
    accentViolet = AccentPalette(
        container = Color(0xFF251E40),
        content = Color(0xFFC5A6FF),
        border = Color(0xFF4C3C7E)
    ),
    accentEmerald = AccentPalette(
        container = Color(0xFF123128),
        content = Color(0xFF6CE2A0),
        border = Color(0xFF246346)
    ),
    accentSky = AccentPalette(
        container = Color(0xFF132A3E),
        content = Color(0xFF7ECAFF),
        border = Color(0xFF29587D)
    )
)

private val AmoledSemantic = DarkSemantic.copy(
    isDark = true,
    ambientTopGlow = Color(0xFF000000),
    ambientMidFade = Color(0xFF000000),
    cardSheenTop = Color(0x00000000),
    todayCardStart = Color(0xFF061616),
    todayCardEnd = Color(0xFF000000),
    vacationCardBg = Color(0xFF050B16),
    careBarTrack = Color(0xFF141A24),
    openDayTint = Color(0xFF050B0E),
    weekendDayTint = Color(0xFF080D16),
    lockedDayTint = Color(0xFF030508),
    incomingBubble = Color(0xFF0B2825),
    outgoingBubble = Color(0xFF0B1119),
    subtleBorder = Color(0xFF202A38),
    gridHatch = Color(0x73202A38),
    gridLegendHatch = Color(0xB3202A38),
    mediaScrim = Color(0xFF000000)
)

val LocalKaunokkiColors = staticCompositionLocalOf { LightSemantic }

private val LightColors = lightColorScheme(
    primary = Color(0xFF166B5B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD8F1EA),
    onPrimaryContainer = Color(0xFF0C3B32),
    secondary = Color(0xFF3C5DC0),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE2EAFC),
    onSecondaryContainer = Color(0xFF1A3170),
    tertiary = Color(0xFFB87618),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF2F5FA),
    onBackground = Color(0xFF111C2A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111C2A),
    surfaceVariant = Color(0xFFE7EDF6),
    onSurfaceVariant = Color(0xFF53647A),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF6F9FD),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFEAF0F8),
    surfaceContainerHighest = Color(0xFFE0E8F3),
    outline = Color(0xFFC3D0E0),
    outlineVariant = Color(0xFFD7E1EE),
    error = Color(0xFFC43642),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFDEBED),
    onErrorContainer = Color(0xFF831D27)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF5CE1B8),
    onPrimary = Color(0xFF062920),
    primaryContainer = Color(0xFF143A3B),
    onPrimaryContainer = Color(0xFFBFF7E6),
    secondary = Color(0xFF8EB3FF),
    onSecondary = Color(0xFF0F2557),
    secondaryContainer = Color(0xFF1D2847),
    onSecondaryContainer = Color(0xFFCFDFFF),
    tertiary = Color(0xFFF4C16B),
    onTertiary = Color(0xFF362205),
    background = Color(0xFF0B111A),
    onBackground = Color(0xFFEAF0F7),
    surface = Color(0xFF131C2B),
    onSurface = Color(0xFFEAF0F7),
    surfaceVariant = Color(0xFF1B273A),
    onSurfaceVariant = Color(0xFF90A3BC),
    surfaceContainerLowest = Color(0xFF080D14),
    surfaceContainerLow = Color(0xFF0F1724),
    surfaceContainer = Color(0xFF101927),
    surfaceContainerHigh = Color(0xFF1A2639),
    surfaceContainerHighest = Color(0xFF223047),
    outline = Color(0xFF33445E),
    outlineVariant = Color(0xFF212E42),
    error = Color(0xFFFF7E8A),
    onError = Color(0xFF541019),
    errorContainer = Color(0xFF3F1B24),
    onErrorContainer = Color(0xFFFFD4D9)
)

private val AmoledColors = DarkColors.copy(
    background = Color(0xFF000000),
    surface = Color(0xFF000000),
    surfaceVariant = Color(0xFF101620),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF000000),
    surfaceContainer = Color(0xFF000000),
    surfaceContainerHigh = Color(0xFF0B1017),
    surfaceContainerHighest = Color(0xFF131B26),
    outline = Color(0xFF2D3A4E),
    outlineVariant = Color(0xFF1A2433)
)

private val KaunokkiShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun KaunokkiTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isAmoled = themeMode == ThemeMode.AMOLED
    val dark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colors = when {
        isAmoled -> AmoledColors
        dark -> DarkColors
        else -> LightColors
    }
    val semantic = when {
        isAmoled -> AmoledSemantic
        dark -> DarkSemantic
        else -> LightSemantic
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                window.setBackgroundDrawable(ColorDrawable(colors.background.toArgb()))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    window.isNavigationBarContrastEnforced = false
                }
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !dark
                controller.isAppearanceLightNavigationBars = !dark
            }
        }
    }

    CompositionLocalProvider(LocalKaunokkiColors provides semantic) {
        MaterialTheme(
            colorScheme = colors,
            shapes = KaunokkiShapes,
            content = content
        )
    }
}
