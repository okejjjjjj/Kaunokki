package fi.kaunokki.v2.ui.screens

import android.app.TimePickerDialog
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fi.kaunokki.v2.data.CalendarDay
import fi.kaunokki.v2.data.ShiftTemplate
import fi.kaunokki.v2.data.TimeFormatHelper
import fi.kaunokki.v2.ui.state.CopyWeekPreviewItem
import fi.kaunokki.v2.ui.theme.KaunokkiConfirmDialog
import fi.kaunokki.v2.ui.theme.KaunokkiIcons
import fi.kaunokki.v2.ui.theme.KaunokkiSheetActions
import fi.kaunokki.v2.ui.theme.LocalKaunokkiColors
import fi.kaunokki.v2.ui.theme.kaunokkiFilterChipBorder
import fi.kaunokki.v2.ui.theme.kaunokkiFilterChipColors
import java.util.Locale

private enum class DayBookingMode { CARE_TIME, FREE, SICK }

private fun findMatchingTemplate(
    templates: List<ShiftTemplate>,
    start: String?,
    end: String?
): ShiftTemplate? {
    val normStart = start?.let { TimeFormatHelper.normalizeFlexibleTime(it) } ?: return null
    val normEnd = end?.let { TimeFormatHelper.normalizeFlexibleTime(it) } ?: return null
    return templates.firstOrNull { tpl ->
        TimeFormatHelper.normalizeFlexibleTime(tpl.startTime) == normStart &&
            TimeFormatHelper.normalizeFlexibleTime(tpl.endTime) == normEnd
    }
}

private fun shiftTimeByMinutes(
    hhmm: String,
    deltaMinutes: Int,
    fallbackMinutes: Int,
    wrapMidnight: Boolean = false
): String {
    val base = TimeFormatHelper.timeToMinutes(hhmm) ?: fallbackMinutes
    val shifted = if (wrapMidnight) {
        ((base + deltaMinutes) % 1440 + 1440) % 1440
    } else {
        (base + deltaMinutes).coerceIn(0, 23 * 60 + 59)
    }
    return String.format(Locale.US, "%02d:%02d", shifted / 60, shifted % 60)
}

private fun openSingleClock(
    context: Context,
    title: String,
    currentHhmm: String,
    defaultHour: Int,
    isDarkTheme: Boolean,
    onPicked: (String) -> Unit
) {
    val mins = TimeFormatHelper.timeToMinutes(currentHhmm) ?: (defaultHour * 60)
    val themeRes = if (isDarkTheme) {
        android.R.style.Theme_Material_Dialog_Alert
    } else {
        android.R.style.Theme_Material_Light_Dialog_Alert
    }
    TimePickerDialog(
        context,
        themeRes,
        { _, h, m -> onPicked(String.format(Locale.US, "%02d:%02d", h, m)) },
        mins / 60,
        mins % 60,
        true
    ).apply {
        setTitle(title)
        show()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SingleDayBookingSheet(
    day: CalendarDay,
    templates: List<ShiftTemplate>,
    activeChildLabel: String,
    allowOvernight: Boolean = false,
    onOpenMultiDay: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onSaveCareTime: (start: String, end: String) -> Unit,
    onMarkFree: () -> Unit,
    onMarkSick: () -> Unit,
    onDeleteDay: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val defaultTemplate = templates.firstOrNull()

    var mode by remember(day.dateIso, day.isSick, day.isAbsent, day.hasCareTime) {
        mutableStateOf(
            when {
                day.isSick -> DayBookingMode.SICK
                day.isAbsent -> DayBookingMode.FREE
                else -> DayBookingMode.CARE_TIME
            }
        )
    }
    var careStart by remember(day.dateIso, day.careStart, defaultTemplate?.startTime) {
        mutableStateOf(
            day.careStart?.let { TimeFormatHelper.normalizeFlexibleTime(it) }
                ?: defaultTemplate?.startTime?.let { TimeFormatHelper.normalizeFlexibleTime(it) }
                ?: "08:00"
        )
    }
    var careEnd by remember(day.dateIso, day.careEnd, defaultTemplate?.endTime) {
        mutableStateOf(
            day.careEnd?.let { TimeFormatHelper.normalizeFlexibleTime(it) }
                ?: defaultTemplate?.endTime?.let { TimeFormatHelper.normalizeFlexibleTime(it) }
                ?: "16:00"
        )
    }

    val matchedTemplate = if (mode == DayBookingMode.CARE_TIME) {
        findMatchingTemplate(templates, careStart, careEnd)
    } else {
        null
    }
    val careTimeValid = TimeFormatHelper.validateCareTimeRange(careStart, careEnd, allowOvernight) == null
    var confirmDeleteDay by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 20.dp)
        ) {
            Text(
                text = "${day.weekdayShort} ${day.dayMonthShort} · viikko ${day.weekNumber}",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = listOfNotNull(
                    activeChildLabel.takeIf { it.isNotBlank() },
                    "Nykyinen: ${day.summaryLabel}"
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(14.dp))

            templates.forEach { tpl ->
                SelectableOptionCard(
                    title = tpl.label,
                    badge = "${tpl.startTime}–${tpl.endTime}",
                    selected = mode == DayBookingMode.CARE_TIME && matchedTemplate?.id == tpl.id,
                    warm = false,
                    onClick = {
                        careStart = TimeFormatHelper.normalizeFlexibleTime(tpl.startTime) ?: tpl.startTime
                        careEnd = TimeFormatHelper.normalizeFlexibleTime(tpl.endTime) ?: tpl.endTime
                        mode = DayBookingMode.CARE_TIME
                    }
                )
                Spacer(Modifier.height(8.dp))
            }

            if (mode == DayBookingMode.CARE_TIME) {
                val isCustom = matchedTemplate == null
                ClockTimeRangePicker(
                    start = careStart,
                    end = careEnd,
                    allowOvernight = allowOvernight,
                    headerLabel = if (isCustom) "Oma aika" else "Hienosäädä valittua aikaa",
                    highlighted = isCustom,
                    onStartChange = { careStart = it },
                    onEndChange = { careEnd = it }
                )
            } else {
                SelectableOptionCard(
                    title = "Oma aika",
                    badge = "$careStart–$careEnd",
                    selected = false,
                    warm = false,
                    onClick = { mode = DayBookingMode.CARE_TIME }
                )
            }

            Spacer(Modifier.height(8.dp))
            SelectableOptionCard(
                title = "Vapaapäivä",
                badge = "Poissa",
                selected = mode == DayBookingMode.FREE,
                warm = true,
                onClick = { mode = DayBookingMode.FREE }
            )

            Spacer(Modifier.height(8.dp))
            SelectableOptionCard(
                title = "Sairas",
                badge = "Sairas",
                selected = mode == DayBookingMode.SICK,
                warm = false,
                danger = true,
                onClick = { mode = DayBookingMode.SICK }
            )

            if (onOpenMultiDay != null) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onOpenMultiDay,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(KaunokkiIcons.EventNote, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Varaa sama aika usealle päivälle")
                }
            }

            if (!day.isEmpty) {
                Spacer(Modifier.height(10.dp))
                HorizontalDivider()
                TextButton(
                    onClick = { confirmDeleteDay = true }
                ) {
                    Icon(KaunokkiIcons.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(6.dp))
                    Text("Poista päivän merkintä", color = MaterialTheme.colorScheme.error)
                }
            }

            Spacer(Modifier.height(12.dp))
            KaunokkiSheetActions(
                onCancel = onDismiss,
                confirmLabel = "Vahvista ja tallenna",
                confirmEnabled = when (mode) {
                    DayBookingMode.FREE, DayBookingMode.SICK -> true
                    DayBookingMode.CARE_TIME -> careTimeValid
                },
                onConfirm = {
                    when (mode) {
                        DayBookingMode.FREE -> {
                            onMarkFree()
                            onDismiss()
                        }
                        DayBookingMode.SICK -> {
                            onMarkSick()
                            onDismiss()
                        }
                        DayBookingMode.CARE_TIME -> if (careTimeValid) {
                            onSaveCareTime(careStart, careEnd)
                            onDismiss()
                        }
                    }
                }
            )
        }
    }

    if (confirmDeleteDay) {
        KaunokkiConfirmDialog(
            title = "Poista päivän merkintä?",
            text = "Poistetaanko ${day.weekdayShort} ${day.dayMonthShort} merkintä (${day.summaryLabel})?",
            confirmLabel = "Poista",
            onConfirm = {
                confirmDeleteDay = false
                onDeleteDay()
                onDismiss()
            },
            onDismiss = { confirmDeleteDay = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LockedDayAbsentSheet(
    day: CalendarDay,
    activeChildLabel: String,
    onDismiss: () -> Unit,
    onMarkSick: () -> Unit,
    onMarkAbsent: () -> Unit,
    onOpenBrowser: () -> Unit
) {
    val kk = LocalKaunokkiColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val allSick = if (day.childEntries.size > 1) day.childEntries.all { it.isSick } else day.isSick
    val allAbsent = if (day.childEntries.size > 1) day.childEntries.all { it.isAbsent } else day.isAbsent

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(KaunokkiIcons.Lock, contentDescription = null, tint = kk.warnOnContainer, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "${day.weekdayShort} ${day.dayMonthShort} · Lukittu päivä",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = listOfNotNull(
                    activeChildLabel.takeIf { it.isNotBlank() },
                    "Nykyinen: ${day.summaryLabel}"
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(14.dp))
            Surface(
                color = kk.warnContainer,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, kk.warnBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Hoitoaikoja ei voi muuttaa lukitulle päivälle, mutta lapsen voi merkitä sairaaksi tai poissaolevaksi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = kk.warnOnContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }

            Spacer(Modifier.height(14.dp))
            Button(
                onClick = {
                    onMarkSick()
                    onDismiss()
                },
                enabled = !allSick,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(KaunokkiIcons.Warning, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (allSick) "Merkitty jo sairaaksi" else "Merkitse sairaaksi",
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    onMarkAbsent()
                    onDismiss()
                },
                enabled = !allAbsent,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(KaunokkiIcons.BeachAccess, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (allAbsent) "Merkitty jo poissaolevaksi" else "Merkitse poissaolevaksi",
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) { Text("Peruuta") }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenBrowser()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1.2f)
                ) {
                    Icon(KaunokkiIcons.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Selain")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CopyPreviousWeekSheet(
    targetWeek: Int,
    activeChildLabel: String,
    isAllChildrenMode: Boolean = false,
    buildPreview: (Int) -> List<CopyWeekPreviewItem>,
    onDismiss: () -> Unit,
    onConfirmCopy: (List<CopyWeekPreviewItem>) -> Unit
) {
    val kk = LocalKaunokkiColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val preview = remember(targetWeek) { buildPreview(targetWeek) }
    val checkedMap = remember(targetWeek, preview) {
        val m = mutableStateMapOf<String, Boolean>()
        preview.forEach { item ->
            m[item.targetDay.dateIso] = item.willCopyCare || item.willCopyFree
        }
        m
    }
    val chosenItems = preview.filter { (it.willCopyCare || it.willCopyFree) && checkedMap[it.targetDay.dateIso] == true }
    val overwriteCount = chosenItems.count { !it.targetDay.isEmpty }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(KaunokkiIcons.ContentCopy, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Kopioi edellinen viikko", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            Text(
                text = listOfNotNull(
                    activeChildLabel.takeIf { it.isNotBlank() },
                    "Kohdeviikko: Viikko $targetWeek"
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (isAllChildrenMode) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Monilapsitila: jokaiselle lapselle kopioidaan hänen oma edellisen viikon vuoronsa erikseen.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
            }

            if (overwriteCount > 0) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    color = kk.warnContainer,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(0.9.dp, kk.warnBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Huom: $overwriteCount valitulla päivällä on jo merkintä, joka korvataan.",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = kk.warnOnContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            if (preview.isEmpty()) {
                Text(
                    text = "Ei kopioitavia päiviä tälle viikolle.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    preview.forEach { item ->
                        val canCopy = item.willCopyCare || item.willCopyFree
                        val isChecked = canCopy && checkedMap[item.targetDay.dateIso] == true
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = canCopy) {
                                    checkedMap[item.targetDay.dateIso] = !isChecked
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    enabled = canCopy,
                                    onCheckedChange = { if (canCopy) checkedMap[item.targetDay.dateIso] = it }
                                )
                                Text(
                                    text = "${item.targetDay.weekdayShort} ${item.targetDay.dayMonthShort}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.width(62.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = when {
                                            item.willCopyCare -> "${item.sourceDay.careStart} – ${item.sourceDay.careEnd}"
                                            item.willCopyFree -> "Vapaapäivä (Poissa)"
                                            else -> "Ohitetaan (${item.skippedReason})"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = if (canCopy) FontWeight.SemiBold else FontWeight.Normal,
                                        color = when {
                                            item.willCopyCare -> MaterialTheme.colorScheme.primary
                                            item.willCopyFree -> kk.warnOnContainer
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                    if (canCopy && !item.targetDay.isEmpty) {
                                        Text(
                                            text = "Korvaa: ${item.targetDay.summaryLabel}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = kk.warnOnContainer
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            KaunokkiSheetActions(
                onCancel = onDismiss,
                confirmLabel = "Kopioi ${chosenItems.size} pv",
                confirmEnabled = chosenItems.isNotEmpty(),
                onConfirm = {
                    onConfirmCopy(chosenItems)
                    onDismiss()
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarkFreeBatchSheet(
    emptyDays: List<CalendarDay>,
    isRoundTheClock: Boolean,
    activeChildLabel: String,
    isAllChildrenMode: Boolean = false,
    onDismiss: () -> Unit,
    onConfirmMarkFree: (List<String>) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val hasLockWindow = remember(emptyDays, isRoundTheClock) {
        emptyDays.any { it.inLockWindow && it.canEdit && (!it.isWeekend || isRoundTheClock) }
    }
    val checkedMap = remember(emptyDays, isRoundTheClock, hasLockWindow) {
        val map = mutableStateMapOf<String, Boolean>()
        emptyDays.forEach { d ->
            val eligible = !d.isWeekend || isRoundTheClock
            map[d.dateFi] = hasLockWindow && d.inLockWindow && eligible
        }
        map
    }
    val selectedDates = emptyDays.filter { checkedMap[it.dateFi] == true }.map { it.dateFi }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(KaunokkiIcons.BeachAccess, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Merkitse vapaiksi", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            Text(
                text = listOfNotNull(
                    activeChildLabel.takeIf { it.isNotBlank() },
                    "Valittu: ${selectedDates.size} pv"
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (emptyDays.isEmpty()) {
                Text(
                    text = "Ei tyhjiä avoimia päiviä kalenterissa.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 18.dp)
                )
            } else {
                val firstEmpty = emptyDays.first()
                Spacer(Modifier.height(10.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val baseHint = "Listaus alkaa ensimmäisestä päivästä, jolla ei ole vielä varauksia tai merkintöjä (${firstEmpty.weekdayShort} ${firstEmpty.dayMonthShort})."
                    val fullHint = if (isAllChildrenMode) {
                        "$baseHint Monilapsitilassa vapaaksi merkitään vain ne lapset, joilla päivä on tyhjä – olemassa olevia hoitovarauksia ei korvata."
                    } else {
                        baseHint
                    }
                    Text(
                        text = fullHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }

                if (hasLockWindow || selectedDates.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (hasLockWindow) {
                            TextButton(
                                onClick = {
                                    emptyDays.forEach { d ->
                                        checkedMap[d.dateFi] = d.inLockWindow && (!d.isWeekend || isRoundTheClock)
                                    }
                                }
                            ) { Text("Lukittuva jakso") }
                        }
                        if (selectedDates.isNotEmpty()) {
                            TextButton(
                                onClick = { emptyDays.forEach { checkedMap[it.dateFi] = false } }
                            ) { Text("Tyhjennä kaikki") }
                        }
                    }
                } else {
                    Spacer(Modifier.height(10.dp))
                }

                WeekDaySelectionList(
                    days = emptyDays,
                    checkedMap = checkedMap,
                    maxHeight = 340.dp,
                    dayLabel = { d ->
                        val tags = listOfNotNull(
                            if (d.isWeekend) "vkl" else null,
                            if (d.inLockWindow) "lukittuu pian" else null
                        ).joinToString(", ")
                        if (tags.isBlank()) "${d.weekdayShort} ${d.dayMonthShort}" else "${d.weekdayShort} ${d.dayMonthShort} ($tags)"
                    }
                )

                Spacer(Modifier.height(14.dp))
                KaunokkiSheetActions(
                    onCancel = onDismiss,
                    confirmLabel = "Vahvista (${selectedDates.size} pv)",
                    confirmEnabled = selectedDates.isNotEmpty(),
                    onConfirm = {
                        onConfirmMarkFree(selectedDates)
                        onDismiss()
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MultiDayShiftSheet(
    editableDays: List<CalendarDay>,
    preselectDateFi: String,
    templates: List<ShiftTemplate>,
    activeChildLabel: String,
    allowOvernight: Boolean = false,
    onDismiss: () -> Unit,
    onConfirmSave: (datesFi: List<String>, start: String, end: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val preDay = remember(editableDays, preselectDateFi) {
        editableDays.firstOrNull { it.dateFi == preselectDateFi }
    }
    val defaultTemplate = templates.firstOrNull()

    var careStart by remember(preselectDateFi, preDay?.careStart, defaultTemplate?.startTime) {
        mutableStateOf(
            preDay?.careStart?.let { TimeFormatHelper.normalizeFlexibleTime(it) }
                ?: defaultTemplate?.startTime?.let { TimeFormatHelper.normalizeFlexibleTime(it) }
                ?: "08:00"
        )
    }
    var careEnd by remember(preselectDateFi, preDay?.careEnd, defaultTemplate?.endTime) {
        mutableStateOf(
            preDay?.careEnd?.let { TimeFormatHelper.normalizeFlexibleTime(it) }
                ?: defaultTemplate?.endTime?.let { TimeFormatHelper.normalizeFlexibleTime(it) }
                ?: "16:00"
        )
    }

    val matchedTpl = findMatchingTemplate(templates, careStart, careEnd)
    val checkedMap = remember(editableDays, preselectDateFi) {
        val m = mutableStateMapOf<String, Boolean>()
        editableDays.forEach { d -> m[d.dateFi] = (d.dateFi == preselectDateFi) }
        m
    }
    val selectedDates = editableDays.filter { checkedMap[it.dateFi] == true }.map { it.dateFi }
    val timeReady = TimeFormatHelper.validateCareTimeRange(careStart, careEnd, allowOvernight) == null

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .padding(horizontal = 18.dp)
                .navigationBarsPadding()
                .padding(bottom = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Monipäivävaraus",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = listOfNotNull(
                        activeChildLabel.takeIf { it.isNotBlank() },
                        "Valittu: ${selectedDates.size} pv"
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (templates.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    templates.forEach { tpl ->
                        val isSel = matchedTpl?.id == tpl.id
                        FilterChip(
                            selected = isSel,
                            onClick = {
                                careStart = TimeFormatHelper.normalizeFlexibleTime(tpl.startTime) ?: tpl.startTime
                                careEnd = TimeFormatHelper.normalizeFlexibleTime(tpl.endTime) ?: tpl.endTime
                            },
                            label = { Text("${tpl.label} (${tpl.startTime}–${tpl.endTime})") },
                            colors = kaunokkiFilterChipColors(),
                            border = kaunokkiFilterChipBorder(isSel)
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
            ClockTimeRangePicker(
                start = careStart,
                end = careEnd,
                allowOvernight = allowOvernight,
                headerLabel = if (matchedTpl == null) "Oma aika" else "Hienosäädä valittua aikaa",
                highlighted = matchedTpl == null,
                onStartChange = { careStart = it },
                onEndChange = { careEnd = it }
            )

            Spacer(Modifier.height(8.dp))
            WeekDaySelectionList(
                days = editableDays,
                checkedMap = checkedMap,
                focusDateFi = preselectDateFi,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                dayLabel = { d -> "${d.weekdayShort} ${d.dayMonthShort}  [${d.summaryLabel}]" }
            )

            Spacer(Modifier.height(10.dp))
            KaunokkiSheetActions(
                onCancel = onDismiss,
                confirmLabel = "Tallenna (${selectedDates.size} pv)",
                confirmEnabled = selectedDates.isNotEmpty() && timeReady,
                onConfirm = {
                    if (timeReady) {
                        onConfirmSave(selectedDates, careStart, careEnd)
                        onDismiss()
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemplateEditorSheet(
    existing: ShiftTemplate?,
    allowOvernight: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (id: String?, label: String, start: String, end: String) -> Unit,
    onDelete: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var label by remember(existing?.id) { mutableStateOf(existing?.label ?: "") }
    var start by remember(existing?.id) { mutableStateOf(existing?.startTime ?: "08:00") }
    var end by remember(existing?.id) { mutableStateOf(existing?.endTime ?: "16:00") }
    var confirmDelete by remember { mutableStateOf(false) }
    val valid = TimeFormatHelper.validateCareTimeRange(start, end, allowOvernight) == null

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 20.dp)
        ) {
            Text(
                text = if (existing == null) "Uusi vuoropohja" else "Muokkaa vuoropohjaa",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Valitse alku- ja loppuaika kellosta",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text("Nimi (valinnainen, esim. Aamu)") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            ClockTimeRangePicker(
                start = start,
                end = end,
                allowOvernight = allowOvernight,
                onStartChange = { start = it },
                onEndChange = { end = it }
            )

            if (existing != null) {
                Spacer(Modifier.height(10.dp))
                HorizontalDivider()
                TextButton(onClick = { confirmDelete = true }) {
                    Icon(KaunokkiIcons.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(6.dp))
                    Text("Poista vuoropohja", color = MaterialTheme.colorScheme.error)
                }
            }

            Spacer(Modifier.height(12.dp))
            KaunokkiSheetActions(
                onCancel = onDismiss,
                confirmLabel = "Tallenna",
                confirmEnabled = valid,
                onConfirm = {
                    if (valid) {
                        onSave(existing?.id, label.trim(), start, end)
                        onDismiss()
                    }
                }
            )
        }
    }

    if (confirmDelete && existing != null) {
        KaunokkiConfirmDialog(
            title = "Poista vuoropohja?",
            text = "Poistetaanko vuoropohja \"${existing.label}\" (${existing.startTime}–${existing.endTime})?",
            confirmLabel = "Poista",
            onConfirm = {
                confirmDelete = false
                onDelete(existing.id)
                onDismiss()
            },
            onDismiss = { confirmDelete = false }
        )
    }
}

@Composable
private fun ClockTimeRangePicker(
    start: String,
    end: String,
    allowOvernight: Boolean = false,
    headerLabel: String? = null,
    highlighted: Boolean = false,
    onStartChange: (String) -> Unit,
    onEndChange: (String) -> Unit
) {
    val context = LocalContext.current
    val kk = LocalKaunokkiColors.current
    val validationError = TimeFormatHelper.validateCareTimeRange(start, end, allowOvernight)
    val durationMins = if (validationError == null) TimeFormatHelper.computeIntervalMinutes(start, end) else 0

    val containerBg = when {
        validationError != null -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
        highlighted -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.50f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.50f)
    }
    val containerBorder = when {
        validationError != null -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.error)
        highlighted -> BorderStroke(1.4.dp, MaterialTheme.colorScheme.primary)
        else -> BorderStroke(1.dp, kk.subtleBorder)
    }

    Surface(
        color = containerBg,
        shape = RoundedCornerShape(12.dp),
        border = containerBorder,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (highlighted) {
                        Icon(
                            imageVector = KaunokkiIcons.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text = headerLabel ?: "Kellonaika",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (validationError == null && durationMins > 0) {
                    Text(
                        text = TimeFormatHelper.formatHoursMinutes(durationMins),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ClockTimeColumn(
                    label = "Alku",
                    value = start,
                    borderColor = if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else kk.subtleBorder,
                    onPickClock = { openSingleClock(context, "Valitse alkuaika", start, 8, kk.isDark, onStartChange) },
                    onStepMinutes = { delta -> onStartChange(shiftTimeByMinutes(start, delta, 8 * 60, wrapMidnight = allowOvernight)) },
                    modifier = Modifier.weight(1f)
                )
                ClockTimeColumn(
                    label = "Loppu",
                    value = end,
                    borderColor = if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else kk.subtleBorder,
                    onPickClock = { openSingleClock(context, "Valitse loppuaika", end, 16, kk.isDark, onEndChange) },
                    onStepMinutes = { delta -> onEndChange(shiftTimeByMinutes(end, delta, 16 * 60, wrapMidnight = allowOvernight)) },
                    modifier = Modifier.weight(1f)
                )
            }

            if (validationError != null) {
                Text(
                    text = validationError,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun ClockTimeColumn(
    label: String,
    value: String,
    borderColor: androidx.compose.ui.graphics.Color,
    onPickClock: () -> Unit,
    onStepMinutes: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val kk = LocalKaunokkiColors.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Surface(
            onClick = onPickClock,
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = KaunokkiIcons.Clock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            TimeStepChip(
                text = "−15",
                borderColor = kk.subtleBorder,
                onClick = { onStepMinutes(-15) },
                modifier = Modifier.weight(1f)
            )
            TimeStepChip(
                text = "+15",
                borderColor = kk.subtleBorder,
                onClick = { onStepMinutes(15) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun TimeStepChip(
    text: String,
    borderColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(0.8.dp, borderColor),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 3.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun WeekDaySelectionList(
    days: List<CalendarDay>,
    checkedMap: SnapshotStateMap<String, Boolean>,
    maxHeight: Dp = 360.dp,
    focusDateFi: String? = null,
    modifier: Modifier = Modifier,
    dayLabel: (CalendarDay) -> String
) {
    val weekEntries = remember(days) { days.groupBy { it.weekNumber }.toList() }
    val targetWeekIdx = remember(weekEntries, focusDateFi) {
        if (focusDateFi.isNullOrBlank()) -1
        else weekEntries.indexOfFirst { (_, wDays) -> wDays.any { it.dateFi == focusDateFi } }
    }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = targetWeekIdx.coerceAtLeast(0)
    )

    LaunchedEffect(focusDateFi, weekEntries.size) {
        if (targetWeekIdx >= 0 && targetWeekIdx < weekEntries.size) {
            listState.scrollToItem(targetWeekIdx)
        }
    }

    val listModifier = if (modifier != Modifier) {
        modifier
    } else {
        Modifier
            .fillMaxWidth()
            .heightIn(max = maxHeight)
    }

    LazyColumn(
        state = listState,
        modifier = listModifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(weekEntries, key = { _, pair -> pair.first }) { _, (wNum, wDays) ->
            val allSelected = wDays.all { checkedMap[it.dateFi] == true }
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Viikko $wNum",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        TextButton(
                            onClick = {
                                val target = !allSelected
                                wDays.forEach { checkedMap[it.dateFi] = target }
                            },
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Text(if (allSelected) "Tyhjennä" else "Valitse kaikki", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    wDays.forEach { d ->
                        val isPreselected = !focusDateFi.isNullOrBlank() && d.dateFi == focusDateFi
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { checkedMap[d.dateFi] = !(checkedMap[d.dateFi] ?: false) }
                                .padding(vertical = 1.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checkedMap[d.dateFi] == true,
                                onCheckedChange = { checkedMap[d.dateFi] = it },
                                modifier = Modifier.size(34.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = dayLabel(d),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isPreselected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isPreselected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectableOptionCard(
    title: String,
    badge: String,
    selected: Boolean,
    warm: Boolean,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    val kk = LocalKaunokkiColors.current
    val bg = when {
        selected && danger -> MaterialTheme.colorScheme.errorContainer
        selected && warm -> kk.warnContainer
        selected -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    }
    val stroke = when {
        selected && danger -> BorderStroke(1.8.dp, MaterialTheme.colorScheme.error)
        selected && warm -> BorderStroke(1.8.dp, kk.warnBorder)
        selected -> BorderStroke(1.8.dp, MaterialTheme.colorScheme.primary)
        else -> BorderStroke(1.dp, kk.subtleBorder)
    }
    val pillBg = when {
        danger -> MaterialTheme.colorScheme.errorContainer
        warm -> kk.warnContainer
        else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
    }
    val pillFg = when {
        danger -> MaterialTheme.colorScheme.onErrorContainer
        warm -> kk.warnOnContainer
        else -> MaterialTheme.colorScheme.primary
    }

    Surface(
        onClick = onClick,
        color = bg,
        shape = RoundedCornerShape(14.dp),
        border = stroke,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selected) {
                Icon(KaunokkiIcons.Check, contentDescription = null, tint = pillFg, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = when {
                    danger -> MaterialTheme.colorScheme.onErrorContainer
                    warm -> kk.warnOnContainer
                    else -> MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.weight(1f)
            )
            Surface(color = pillBg, shape = RoundedCornerShape(99.dp)) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = pillFg,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}
