package fi.kaunokki.v2.data

import androidx.compose.runtime.Immutable
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale
import fi.kaunokki.v2.R

enum class ThemeMode { SYSTEM, LIGHT, DARK, AMOLED }

enum class AppLanguage(val tag: String) { SYSTEM(""), FI("fi"), EN("en") }

@Immutable
data class ShiftTemplate(
    val id: String,
    val label: String,
    val startTime: String,
    val endTime: String
)

@Immutable
data class ReservationSpec(
    val dateFi: String,
    val startTime: String,
    val endTime: String,
    val type: String // "I" = hoitoaika, "A" = poissa/vapaa, "S" = sairas
)

@Immutable
data class PendingReservationBatch(
    val specsByChild: Map<String, List<ReservationSpec>>,
    val deleteOld: Boolean,
    val label: String,
    val errorMessage: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Immutable
data class ChildPlacement(
    val placementId: String,
    val centre: String,
    val centreId: String,
    val group: String,
    val groupId: String,
    val openTimes: String,
    val isRoundTheClock: Boolean,
    val checked: Boolean,
    val isOpenWeekend: Boolean = isRoundTheClock
)

@Immutable
data class ChildInfo(
    val id: String,
    val name: String,
    val firstName: String,
    val placements: List<ChildPlacement>,
    val combinedPlanId: String?,
    val vasuId: String?,
    val photoUrl: String? = null,
    val photoBase64: String? = null
) {
    val activePlacement: ChildPlacement?
        get() = placements.firstOrNull { it.checked } ?: placements.firstOrNull()

    val hasRoundTheClock: Boolean
        get() = placements.any { it.isRoundTheClock }

    val hasOpenWeekend: Boolean
        get() = placements.any { it.isOpenWeekend || it.isRoundTheClock }

    val displayName: String
        get() = firstName
            .substringBefore(" ")
            .ifBlank { name.substringAfter(",", "").trim().substringBefore(" ") }
            .ifBlank { name.substringBefore(",").trim().substringBefore(" ") }
            .ifBlank { KaunokkiStrings.get(R.string.label_child_fallback) }

    val initials: String
        get() {
            val parts = displayName.trim().split(TimeFormatHelper.WHITESPACE_REGEX).filter { it.isNotBlank() }
            return when {
                parts.size >= 2 -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
                parts.size == 1 && parts[0].length >= 2 -> parts[0].take(2).uppercase(Locale.ROOT)
                parts.size == 1 -> parts[0].take(1).uppercase(Locale.ROOT)
                else -> "L"
            }
        }

    val detailLine: String
        get() = listOfNotNull(
            activePlacement?.group?.takeIf { it.isNotBlank() },
            activePlacement?.centre?.takeIf { it.isNotBlank() }
        ).joinToString(" · ")
}

@Immutable
data class MainStats(
    val unreadThreads: Int = 0,
    val unansweredPermissions: Int = 0,
    val availableDiscussionDates: Int = 0
)

@Immutable
data class CareTimeInterval(
    val start: String,
    val end: String
) {
    val label: String get() = "$start–$end"
    val durationMinutes: Int get() = TimeFormatHelper.computeIntervalMinutes(start, end)
}

interface DayEntryFields {
    val careStart: String?
    val careEnd: String?
    val careIntervals: List<CareTimeInterval>
    val statusType: String?
    val infoText: String

    val effectiveCareIntervals: List<CareTimeInterval>
        get() = when {
            careIntervals.isNotEmpty() -> careIntervals
            !careStart.isNullOrBlank() && !careEnd.isNullOrBlank() ->
                listOf(CareTimeInterval(careStart!!, careEnd!!))
            else -> emptyList()
        }

    val hasCareTime: Boolean get() = effectiveCareIntervals.isNotEmpty()
    val isCompDay: Boolean
        get() = TimeFormatHelper.isCompDayText(infoText)
    val isSick: Boolean
        get() = statusType.equals("S", ignoreCase = true) ||
            (!hasCareTime && TimeFormatHelper.isSickText(infoText))
    val isAbsent: Boolean
        get() = !isSick && (
            statusType.equals("A", ignoreCase = true) ||
                (!hasCareTime && TimeFormatHelper.isAbsentText(infoText))
            )
    val summaryLabel: String
        get() = when {
            isSick -> KaunokkiStrings.get(R.string.day_status_sick)
            isAbsent -> KaunokkiStrings.get(R.string.booking_absent_badge)
            hasCareTime -> effectiveCareIntervals.joinToString(" · ") { "${it.start}–${it.end}" }
            infoText.isNotBlank() && !TimeFormatHelper.isDefaultInfoLabel(infoText) -> infoText
            else -> KaunokkiStrings.get(R.string.day_status_empty)
        }
}

@Immutable
data class ChildDayEntry(
    val childId: String,
    override val careStart: String? = null,
    override val careEnd: String? = null,
    val actualIn: String? = null,
    val actualOut: String? = null,
    override val statusType: String? = null,
    override val infoText: String = "",
    val reservedMinutes: Int = 0,
    val actualMinutes: Int = 0,
    val isEmpty: Boolean = false,
    override val careIntervals: List<CareTimeInterval> = emptyList()
) : DayEntryFields

@Immutable
data class CalendarDay(
    val dateIso: String,
    val dateFi: String,
    val weekdayShort: String,
    val dayMonthShort: String,
    val weekNumber: Int,
    val isWeekend: Boolean,
    val isLocked: Boolean,
    val isNotSelectable: Boolean,
    val isEmpty: Boolean,
    val inLockWindow: Boolean,
    val holidayName: String?,
    override val infoText: String,
    override val careStart: String?,
    override val careEnd: String?,
    val actualIn: String?,
    val actualOut: String?,
    override val statusType: String?,
    val onVacation: Boolean,
    val reservedMinutes: Int = 0,
    val actualMinutes: Int = 0,
    val primaryChildId: String? = null,
    val childEntries: List<ChildDayEntry> = emptyList(),
    override val careIntervals: List<CareTimeInterval> = emptyList()
) : DayEntryFields {
    val canEdit: Boolean get() = !isLocked && !isNotSelectable
    val hasAnyCareTime: Boolean get() = hasCareTime || childEntries.any { it.hasCareTime }
    fun isInteractiveOn(todayIso: String): Boolean = canEdit || (dateIso >= todayIso && hasAnyCareTime)
}

@Immutable
data class BarSegment(
    val fill: Boolean,
    val weight: Float
)

enum class DiffSegmentKind {
    EMPTY,
    OVERLAP,
    UNUSED,
    EXTRA
}

@Immutable
data class DiffBarSegment(
    val kind: DiffSegmentKind,
    val weight: Float
)

@Immutable
data class MissingShiftsInfo(
    val count: Int,
    val periodLabel: String
)

@Immutable
data class ServerMonthSummary(
    val yearMonthKey: String,
    val childId: String,
    val serviceNeedType: String,
    val paymentCategory: String,
    val spentLabel: String,
    val spentMinutes: Int,
    val maxLimitMinutes: Int,
    val maxLimitHours: Int,
    val freeHoursLabel: String,
    val isOverBookingWarning: Boolean,
    val isHourBased: Boolean
)

@Immutable
data class MonthlyHoursSummary(
    val yearMonthKey: String,
    val monthLabel: String,
    val reservedMinutes: Int,
    val actualMinutes: Int,
    val effectiveMinutes: Int,
    val careDaysCount: Int,
    val actualStampedDaysCount: Int,
    val freeDaysCount: Int,
    val compDaysCount: Int,
    val hourLimit: Int,
    val isServerOvertime: Boolean,
    val serverSpentLabel: String? = null,
    val serverPaymentCategory: String? = null,
    val serverSpentMinutes: Int = -1,
    val serverLimitMinutes: Int = 0,
    val isOfficialSummary: Boolean = false
) {
    val displayUsedMinutes: Int
        get() = if (isOfficialSummary && serverSpentMinutes >= 0) serverSpentMinutes else effectiveMinutes

    val limitMinutes: Int
        get() = if (hourLimit > 0) hourLimit * 60 else serverLimitMinutes

    val effectiveHourLimit: Int
        get() = if (hourLimit > 0) hourLimit else (serverLimitMinutes / 60)

    val limitRatio: Float
        get() = if (limitMinutes > 0) (displayUsedMinutes.toFloat() / limitMinutes.toFloat()) else 0f

    val isOverCustomLimit: Boolean
        get() = limitMinutes > 0 && displayUsedMinutes > limitMinutes

    val isNearCustomLimit: Boolean
        get() = limitMinutes > 0 && limitRatio >= 0.85f && !isOverCustomLimit
}

@Immutable
data class CalendarBundle(
    val children: List<ChildInfo>,
    val days: List<CalendarDay>,
    val shortestLockTime: String,
    val isRoundTheClock: Boolean,
    val isOvertimeAnyChild: Boolean = false,
    val detectedMonthlyHourLimit: Int = 0,
    val serverMonthSummary: ServerMonthSummary? = null,
    val serverMonthSummariesByChild: Map<String, ServerMonthSummary> = emptyMap(),
    val isOpenWeekend: Boolean = isRoundTheClock
) {
    fun computeMissingShifts(
        includeWeekendsOverride: Boolean,
        todayIso: String = LocalDate.now().toString()
    ): MissingShiftsInfo {
        val includeWeekends = isOpenWeekend || isRoundTheClock || includeWeekendsOverride
        val missing = days.filter { d ->
            d.dateIso >= todayIso && d.canEdit && d.inLockWindow && d.isEmpty && (!d.isWeekend || includeWeekends)
        }
        val periodLabel = when {
            missing.isEmpty() -> ""
            missing.size == 1 -> "${missing.first().weekdayShort} ${missing.first().dayMonthShort}"
            else -> "${missing.first().weekdayShort} ${missing.first().dayMonthShort} – ${missing.last().weekdayShort} ${missing.last().dayMonthShort}"
        }
        return MissingShiftsInfo(count = missing.size, periodLabel = periodLabel)
    }
}

@Immutable
data class BulletinItem(
    val id: String,
    val title: String,
    val content: String,
    val dateIso: String,
    val startIso: String,
    val endIso: String,
    val recipientName: String,
    val attachmentCount: Int
)

@Immutable
data class MessageThreadSummary(
    val threadId: String,
    val title: String,
    val preview: String,
    val senderName: String,
    val newestSaved: String,
    val messageCount: Int,
    val unreadCount: Int,
    val attachmentCount: Int
)

@Immutable
data class MessageAttachment(
    val id: String,
    val fileName: String,
    val fileType: String
)

@Immutable
data class MessageItem(
    val id: String,
    val threadId: String,
    val senderName: String,
    val title: String,
    val content: String,
    val saved: String,
    val isOutgoing: Boolean,
    val denyReply: Boolean,
    val attachments: List<MessageAttachment>
)

@Immutable
data class MessageThreadDetail(
    val threadId: String,
    val denyReply: Boolean,
    val massThread: Boolean,
    val participants: List<String>,
    val messages: List<MessageItem>
)

@Immutable
data class MessageRecipient(
    val id: String,
    val type: String,
    val name: String
)

@Immutable
data class ChildMessageRecipients(
    val childId: String,
    val childName: String,
    val recipients: List<MessageRecipient>
)

@Immutable
data class ChildPlacementSummary(
    val childId: String,
    val childName: String,
    val start: String,
    val end: String
)

@Immutable
data class GroupInfo(
    val groupName: String,
    val groupPhone: String,
    val openTimes: List<String>,
    val children: List<ChildPlacementSummary>
)

@Immutable
data class CentreInfo(
    val centreName: String,
    val centreAddress: String,
    val centrePhone: String,
    val managerName: String,
    val managerPhone: String,
    val openType: String,
    val openTimes: String,
    val groups: List<GroupInfo>
)

@Immutable
data class DiscussionChildInfo(
    val childId: String,
    val childName: String,
    val bookableTimesAvailable: Boolean,
    val bookedTimesInFuture: Int,
    val discussionsSummary: List<String>
)

@Immutable
data class GrowthFolderItem(
    val id: String,
    val name: String,
    val description: String,
    val saved: String,
    val thumbnailBase64: String?,
    val thumbnailUrl: String?,
    val folderType: String
)

@Immutable
data class GrowthImageItem(
    val id: String,
    val title: String,
    val description: String,
    val saved: String,
    val imageUrl: String?,
    val base64: String?
)

@Immutable
data class PlanTextBlock(
    val title: String,
    val subtitle: String,
    val text: String,
    val saved: String
)

@Immutable
data class CombinedPlanInfo(
    val planId: String,
    val childName: String,
    val childBirthDate: String,
    val centreName: String,
    val groupName: String,
    val guardians: List<String>,
    val teachers: List<String>,
    val otherPersonnel: String,
    val groupObjectives: String,
    val groupValues: String,
    val prepSectionTitle: String,
    val prepModified: String,
    val discussionSectionTitle: String,
    val discussionModified: String,
    val learningAreas: List<PlanTextBlock>,
    val discussionObjectives: List<PlanTextBlock>,
    val discussionOtherItems: List<PlanTextBlock>
)

@Immutable
data class PermissionQuestion(
    val questionId: String,
    val questionName: String,
    val answerStatus: Boolean?,
    val priority: Int,
    val childPersonId: String? = null
)

@Immutable
data class ChildPermissionsSection(
    val childId: String,
    val childName: String,
    val questions: List<PermissionQuestion>
)

@Immutable
data class PermissionsBundle(
    val parentQuestions: List<PermissionQuestion> = emptyList(),
    val childSections: List<ChildPermissionsSection> = emptyList(),
    val announcementText: String? = null
) {
    val isEmpty: Boolean
        get() = parentQuestions.isEmpty() && childSections.all { it.questions.isEmpty() }
}

@Immutable
data class GuardianContactInfo(
    val personId: String,
    val name: String,
    val phone: String,
    val phoneId: String? = null,
    val workPhone: String = "",
    val workPhoneId: String? = null,
    val email: String,
    val streetAddress: String = "",
    val postalCode: String = "",
    val city: String = "",
    val address: String,
    val allowEmailMessage: Boolean = false,
    val allowPushMessage: Boolean = true,
    val allowView: Boolean = true,
    val priority: Int = 0,
    val rawJson: String = ""
)

@Immutable
data class BackupPersonInfo(
    val id: String,
    val firstName: String,
    val lastName: String,
    val phone: String,
    val phoneId: String? = null,
    val workPhone: String = "",
    val priority: Int = 10
) {
    val displayName: String
        get() = listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ").ifBlank { KaunokkiStrings.get(R.string.label_backup_person_fallback) }
}

@Immutable
data class ChildProfileInfo(
    val childId: String,
    val allergy: String,
    val phones: List<String>,
    val guardians: List<GuardianContactInfo>,
    val backupPersons: List<BackupPersonInfo> = emptyList(),
    val photoUrl: String? = null,
    val photoBase64: String? = null
)

sealed class ApiResult<out T> {
    data class Ok<T>(val data: T) : ApiResult<T>()
    data class AuthError(val message: String) : ApiResult<Nothing>()
    data class Failure(val message: String, val httpCode: Int = -1) : ApiResult<Nothing>()
}

object TimeFormatHelper {
    const val DAY_END_API_TIME = "24:00"
    const val DAY_END_SERVER_TIME = "23:59"
    internal val WHITESPACE_REGEX = Regex("""\s+""")
    private val OPEN_TIMES_RANGE_REGEX = Regex("""(\d{1,2}[:.]\d{2})\s*[–\-]\s*(\d{1,2}[:.]\d{2})""")
    private val apiDateFmt = DateTimeFormatter.ofPattern("dd.MM.yyyy")
    private val shortDotFmt = DateTimeFormatter.ofPattern("d.M.")
    private val shortStampFmt = DateTimeFormatter.ofPattern("d.M. HH:mm")
    private val REGEX_HM = Regex("""(\d+)\s*(?:timmar|tim|t|h)\s*(\d+)\s*(?:min|m)\b""")
    private val REGEX_H_ONLY = Regex("""(\d+)\s*(?:timmar|tim|t|h)\b""")
    private val REGEX_M_ONLY = Regex("""(\d+)\s*(?:min|m)\b""")
    private val REGEX_DECIMAL = Regex("""\d+(?:[.,]\d+)?""")
    private val REGEX_HOUR_T_UNIT = Regex("""(\d)\s*t\b""", RegexOption.IGNORE_CASE)

    fun isDefaultInfoLabel(raw: String): Boolean {
        val s = raw.trim()
        return s.equals("Varaus/Toteuma", ignoreCase = true) ||
            s.equals("Bokning/Utfall", ignoreCase = true) ||
            s.equals("Reservering/Utfall", ignoreCase = true) ||
            s.equals("Reservation/Actual", ignoreCase = true)
    }

    fun isCompDayText(raw: String): Boolean {
        val s = raw.trim()
        return s.equals("Hyvityspäivä", ignoreCase = true) ||
            s.equals("Gottgörelsedag", ignoreCase = true) ||
            s.equals("Kompensationsdag", ignoreCase = true) ||
            s.contains("compensation", ignoreCase = true)
    }

    fun isSickText(raw: String): Boolean =
        raw.contains("sairas", ignoreCase = true) ||
            raw.contains("sjuk", ignoreCase = true) ||
            raw.contains("sick", ignoreCase = true)

    fun isAbsentText(raw: String): Boolean {
        val s = raw.trim()
        return s.equals("Poissa", ignoreCase = true) ||
            s.equals("Frånvarande", ignoreCase = true) ||
            s.equals("Ledig", ignoreCase = true) ||
            s.equals("Absent", ignoreCase = true) ||
            s.equals("Free", ignoreCase = true)
    }

    fun parseApiDate(dateFi: String): LocalDate? =
        runCatching { LocalDate.parse(dateFi, apiDateFmt) }.getOrNull()

    fun isoWeekKey(dateIso: String, fallbackWeekNumber: Int): String {
        val parsed = runCatching { LocalDate.parse(dateIso) }.getOrNull()
        return if (parsed != null) {
            val wkYear = parsed.get(WeekFields.ISO.weekBasedYear())
            val wkNum = parsed.get(WeekFields.ISO.weekOfWeekBasedYear())
            "$wkYear-W$wkNum"
        } else {
            "W$fallbackWeekNumber"
        }
    }

    fun formatGuidedErrorMessage(raw: String): String {
        val alreadyGuided = raw.contains("verkkosivu", ignoreCase = true) ||
            raw.contains("website", ignoreCase = true) ||
            raw.contains("browser", ignoreCase = true) ||
            raw.contains("webbsid", ignoreCase = true) ||
            raw.contains("webbläs", ignoreCase = true)
        return if (alreadyGuided) raw else KaunokkiStrings.get(R.string.error_with_website_hint, raw)
    }

    fun isDaytimeRange(start: String?, end: String?): Boolean {
        val rawStart = (timeToMinutes(start, allow2400 = false) ?: 420).coerceIn(0, 1440)
        val rawEnd = (endTimeToMinutes(start, end) ?: 960).coerceIn(0, 1440)
        return rawStart >= 4 * 60 && rawEnd <= 22 * 60 && rawEnd > rawStart
    }

    fun areIntervalsDaytime(intervals: List<CareTimeInterval>): Boolean =
        intervals.size == 1 && isDaytimeRange(intervals.first().start, intervals.first().end)

    fun formatCompactGridTime(hhmm: String): String {
        val norm = normalizeFlexibleTime(hhmm, allow2400 = true) ?: return hhmm
        val parts = norm.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: return norm
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        return if (m == 0) "$h" else String.format(Locale.US, "%d:%02d", h, m)
    }

    fun computeBarSegmentsForIntervals(
        intervals: List<CareTimeInterval>,
        forceFullDayWindow: Boolean = false,
        minFillFrac: Float = 0.06f
    ): List<BarSegment> {
        if (intervals.isEmpty()) return emptyList()
        val rawSpans = mutableListOf<Pair<Int, Int>>()
        intervals.forEach { iv ->
            val s = (timeToMinutes(iv.start, allow2400 = false) ?: 420).coerceIn(0, 1440)
            val e = (endTimeToMinutes(iv.start, iv.end) ?: 960).coerceIn(0, 1440)
            when {
                e > s -> rawSpans.add(s to e)
                e < s && e > 0 -> {
                    rawSpans.add(0 to e)
                    rawSpans.add(s to 1440)
                }
                else -> rawSpans.add(s to (s + 60).coerceAtMost(1440))
            }
        }
        val sorted = rawSpans.sortedWith(compareBy<Pair<Int, Int>> { it.first }.thenBy { it.second })
        val merged = mutableListOf<Pair<Int, Int>>()
        sorted.forEach { span ->
            val last = merged.lastOrNull()
            if (last == null || span.first > last.second) {
                merged.add(span)
            } else {
                merged[merged.lastIndex] = last.first to maxOf(last.second, span.second)
            }
        }

        val isDaytime = !forceFullDayWindow &&
            merged.size == 1 &&
            merged.first().first >= 4 * 60 &&
            merged.first().second <= 22 * 60
        val windowStart = if (isDaytime) 4 * 60 else 0
        val windowEnd = if (isDaytime) 22 * 60 else 24 * 60
        val windowSpan = (windowEnd - windowStart).toFloat()

        val out = mutableListOf<BarSegment>()
        var cursor = 0f
        merged.forEach { (s, e) ->
            val sClamped = s.coerceIn(windowStart, windowEnd)
            val eClamped = e.coerceIn(windowStart, windowEnd)
            val startFrac = ((sClamped - windowStart) / windowSpan).coerceIn(cursor, 0.96f)
            val gap = (startFrac - cursor).coerceAtLeast(0f)
            if (gap > 0.002f) {
                out.add(BarSegment(fill = false, weight = gap))
                cursor += gap
            }
            val rawWidth = if (eClamped > sClamped) (eClamped - sClamped) / windowSpan else minFillFrac
            val remaining = (1f - cursor).coerceAtLeast(0.01f)
            val fillFrac = rawWidth.coerceIn(minOf(minFillFrac, remaining), remaining)
            if (fillFrac > 0.002f) {
                out.add(BarSegment(fill = true, weight = fillFrac))
                cursor += fillFrac
            }
        }
        val tail = (1f - cursor).coerceAtLeast(0f)
        if (tail > 0.002f) {
            out.add(BarSegment(fill = false, weight = tail))
        }
        return out
    }

    private fun splitToDaySpans(start: String, end: String): List<Pair<Int, Int>> {
        val s = (timeToMinutes(start, allow2400 = false) ?: return emptyList()).coerceIn(0, 1440)
        val e = (endTimeToMinutes(start, end, allowMidnightEnd = true) ?: return emptyList()).coerceIn(0, 1440)
        return when {
            e > s -> listOf(s to e)
            e < s && e > 0 -> listOf(0 to e, s to 1440)
            else -> emptyList()
        }
    }

    private fun mergeSpans(spans: List<Pair<Int, Int>>): List<Pair<Int, Int>> {
        if (spans.isEmpty()) return emptyList()
        val sorted = spans.sortedWith(compareBy<Pair<Int, Int>> { it.first }.thenBy { it.second })
        val merged = mutableListOf<Pair<Int, Int>>()
        sorted.forEach { span ->
            val last = merged.lastOrNull()
            if (last == null || span.first > last.second) {
                merged.add(span)
            } else {
                merged[merged.lastIndex] = last.first to maxOf(last.second, span.second)
            }
        }
        return merged
    }

    fun computeDiffBarSegments(
        reservedIntervals: List<CareTimeInterval>,
        actualIn: String?,
        actualOut: String?,
        forceFullDayWindow: Boolean = false,
        minDiffFrac: Float = 0.028f,
        minOverlapFrac: Float = 0.045f
    ): List<DiffBarSegment> {
        if (reservedIntervals.isEmpty() || actualIn.isNullOrBlank() || actualOut.isNullOrBlank()) {
            return emptyList()
        }
        val resSpans = mergeSpans(reservedIntervals.flatMap { splitToDaySpans(it.start, it.end) })
        val actSpans = mergeSpans(splitToDaySpans(actualIn, actualOut))
        if (resSpans.isEmpty() || actSpans.isEmpty()) return emptyList()

        val allMerged = mergeSpans(resSpans + actSpans)
        val isDaytime = !forceFullDayWindow &&
            allMerged.size == 1 &&
            allMerged.first().first >= 4 * 60 &&
            allMerged.first().second <= 22 * 60
        val windowStart = if (isDaytime) 4 * 60 else 0
        val windowEnd = if (isDaytime) 22 * 60 else 24 * 60
        val windowSpan = (windowEnd - windowStart).toFloat()

        val points = buildSet {
            add(windowStart)
            add(windowEnd)
            (resSpans + actSpans).forEach { (a, b) ->
                add(a.coerceIn(windowStart, windowEnd))
                add(b.coerceIn(windowStart, windowEnd))
            }
        }.sorted()

        val raw = mutableListOf<Pair<DiffSegmentKind, Float>>()
        for (i in 0 until points.lastIndex) {
            val a = points[i]
            val b = points[i + 1]
            if (b <= a) continue
            val inRes = resSpans.any { it.first <= a && it.second >= b }
            val inAct = actSpans.any { it.first <= a && it.second >= b }
            val kind = when {
                inRes && inAct -> DiffSegmentKind.OVERLAP
                inRes -> DiffSegmentKind.UNUSED
                inAct -> DiffSegmentKind.EXTRA
                else -> DiffSegmentKind.EMPTY
            }
            val w = (b - a) / windowSpan
            val prev = raw.lastOrNull()
            if (prev != null && prev.first == kind) {
                raw[raw.lastIndex] = kind to (prev.second + w)
            } else {
                raw.add(kind to w)
            }
        }

        val adjusted = raw.map { (kind, w) ->
            val target = when (kind) {
                DiffSegmentKind.EXTRA, DiffSegmentKind.UNUSED -> maxOf(w, minDiffFrac)
                DiffSegmentKind.OVERLAP -> maxOf(w, minOverlapFrac)
                DiffSegmentKind.EMPTY -> w
            }
            kind to target
        }.toMutableList()

        val excess = adjusted.sumOf { it.second.toDouble() }.toFloat() - 1f
        if (excess > 0.0001f) {
            val emptySum = adjusted.filter { it.first == DiffSegmentKind.EMPTY }.sumOf { it.second.toDouble() }.toFloat()
            if (emptySum > excess + 0.01f) {
                val scale = (emptySum - excess) / emptySum
                for (i in adjusted.indices) {
                    if (adjusted[i].first == DiffSegmentKind.EMPTY) {
                        adjusted[i] = DiffSegmentKind.EMPTY to (adjusted[i].second * scale)
                    }
                }
            } else {
                val tot = adjusted.sumOf { it.second.toDouble() }.toFloat().coerceAtLeast(0.001f)
                for (i in adjusted.indices) {
                    adjusted[i] = adjusted[i].first to (adjusted[i].second / tot)
                }
            }
        }

        return adjusted
            .filter { it.second > 0.002f }
            .map { DiffBarSegment(it.first, it.second) }
    }

    fun weekdayShort(date: LocalDate): String = when (date.dayOfWeek) {
        DayOfWeek.MONDAY -> KaunokkiStrings.get(R.string.weekday_mon)
        DayOfWeek.TUESDAY -> KaunokkiStrings.get(R.string.weekday_tue)
        DayOfWeek.WEDNESDAY -> KaunokkiStrings.get(R.string.weekday_wed)
        DayOfWeek.THURSDAY -> KaunokkiStrings.get(R.string.weekday_thu)
        DayOfWeek.FRIDAY -> KaunokkiStrings.get(R.string.weekday_fri)
        DayOfWeek.SATURDAY -> KaunokkiStrings.get(R.string.weekday_sat)
        DayOfWeek.SUNDAY -> KaunokkiStrings.get(R.string.weekday_sun)
    }

    fun formatShortWeekdayDate(date: LocalDate): String =
        "${weekdayShort(date)} ${date.format(shortDotFmt)}"

    fun formatApiDate(date: LocalDate): String = date.format(apiDateFmt)

    fun formatIsoToFiDate(raw: String?): String {
        if (raw.isNullOrBlank() || raw.length < 10) return ""
        val p = raw.substring(0, 10).split("-")
        return if (p.size == 3) "${p[2]}.${p[1]}.${p[0]}" else raw
    }

    fun formatIsoToFiDateTime(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val datePart = formatIsoToFiDate(raw)
        val timePart = if (raw.length >= 16 && raw[10] == 'T') raw.substring(11, 16) else ""
        return if (timePart.isNotBlank() && timePart != "00:00") "$datePart $timePart" else datePart
    }

    fun formatEpochShortFi(epochMs: Long): String {
        if (epochMs <= 0L) return ""
        return try {
            val ldt = LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMs), ZoneId.systemDefault())
            ldt.format(shortStampFmt)
        } catch (_: Throwable) {
            ""
        }
    }

    fun formatYearMonthFi(ymKey: String): String {
        val parts = ymKey.split("-")
        if (parts.size != 2) return ymKey
        val year = parts[0]
        val monthName = when (parts[1].toIntOrNull()) {
            1 -> KaunokkiStrings.get(R.string.month_jan)
            2 -> KaunokkiStrings.get(R.string.month_feb)
            3 -> KaunokkiStrings.get(R.string.month_mar)
            4 -> KaunokkiStrings.get(R.string.month_apr)
            5 -> KaunokkiStrings.get(R.string.month_may)
            6 -> KaunokkiStrings.get(R.string.month_jun)
            7 -> KaunokkiStrings.get(R.string.month_jul)
            8 -> KaunokkiStrings.get(R.string.month_aug)
            9 -> KaunokkiStrings.get(R.string.month_sep)
            10 -> KaunokkiStrings.get(R.string.month_oct)
            11 -> KaunokkiStrings.get(R.string.month_nov)
            12 -> KaunokkiStrings.get(R.string.month_dec)
            else -> parts[1]
        }
        return "$monthName $year"
    }

    fun formatHoursMinutes(totalMinutes: Int): String {
        val safe = totalMinutes.coerceAtLeast(0)
        val h = safe / 60
        val m = safe % 60
        return if (m == 0) "$h h" else "$h h ${m} min"
    }

    fun normalizeDurationUnits(raw: String): String =
        REGEX_HOUR_T_UNIT.replace(raw.trim()) { "${it.groupValues[1]} h" }

    fun formatHoursDecimal(totalMinutes: Int): String {
        val safe = totalMinutes.coerceAtLeast(0)
        val hours = safe / 60.0
        return String.format(Locale.getDefault(), "%.1f h", hours)
    }

    fun formatSignedDuration(diffMinutes: Int): String {
        if (diffMinutes == 0) return "±0 min"
        val a = kotlin.math.abs(diffMinutes)
        val h = a / 60
        val m = a % 60
        val mag = when {
            h > 0 && m > 0 -> "$h h $m min"
            h > 0 -> "$h h"
            else -> "$m min"
        }
        return if (diffMinutes > 0) "+$mag" else "−$mag"
    }

    fun parseLockDate(shortestLock: String?): LocalDate? {
        if (shortestLock.isNullOrBlank()) return null
        return try {
            OffsetDateTime.parse(shortestLock).toLocalDate()
        } catch (_: Throwable) {
            if (shortestLock.length >= 10) {
                try {
                    LocalDate.parse(shortestLock.substring(0, 10))
                } catch (_: Throwable) {
                    null
                }
            } else {
                null
            }
        }
    }

    fun cutoffMinuteForHour(cutoffHour: Int): Int = if (cutoffHour >= 23) 59 else 0

    fun formatCutoffClock(cutoffHour: Int): String {
        val h = cutoffHour.coerceIn(0, 23)
        val m = cutoffMinuteForHour(h)
        return String.format(Locale.US, "%02d:%02d", h, m)
    }

    fun computeNextLockInstant(
        shortestLock: String?,
        cutoffHour: Int = 23,
        nowInstant: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault()
    ): Instant? {
        val lastLockedDate = parseLockDate(shortestLock) ?: return null
        val h = cutoffHour.coerceIn(0, 23)
        val m = cutoffMinuteForHour(h)
        val today = nowInstant.atZone(zone).toLocalDate()
        val lockDayOfWeek = lastLockedDate.dayOfWeek

        var candidateDate = today.with(TemporalAdjusters.nextOrSame(lockDayOfWeek))
        var candidate = candidateDate.atTime(h, m).atZone(zone).toInstant()
        if (!candidate.isAfter(nowInstant)) {
            candidateDate = candidateDate.plusDays(7)
            candidate = candidateDate.atTime(h, m).atZone(zone).toInstant()
        }
        if (candidateDate.isAfter(lastLockedDate)) {
            candidate = lastLockedDate.atTime(h, m).atZone(zone).toInstant()
        }
        return if (candidate.isAfter(nowInstant)) candidate else null
    }

    fun isWithinLockReminderWindow(
        shortestLock: String?,
        cutoffHour: Int = 23,
        daysBeforeLock: Long = 2L,
        nowInstant: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        val target = computeNextLockInstant(shortestLock, cutoffHour, nowInstant, zone) ?: return false
        val today = nowInstant.atZone(zone).toLocalDate()
        val targetDate = target.atZone(zone).toLocalDate()
        return !today.isBefore(targetDate.minusDays(daysBeforeLock.coerceAtLeast(0L)))
    }

    fun formatLockDeadline(
        shortestLock: String?,
        cutoffHour: Int = 23,
        nowInstant: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault()
    ): String? {
        val next = computeNextLockInstant(shortestLock, cutoffHour, nowInstant, zone) ?: return null
        return formatShortWeekdayDate(next.atZone(zone).toLocalDate())
    }

    fun formatLockCountdown(
        shortestLock: String?,
        cutoffHour: Int = 23,
        nowInstant: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault()
    ): String? {
        val target = computeNextLockInstant(shortestLock, cutoffHour, nowInstant, zone) ?: return null
        val secs = Duration.between(nowInstant, target).seconds
        if (secs <= 0L) return null
        val days = secs / 86_400
        val hours = (secs % 86_400) / 3_600
        val mins = (secs % 3_600) / 60
        val durationText = when {
            days > 0L && hours > 0L -> KaunokkiStrings.get(R.string.lock_duration_days_hours, days, hours)
            days > 0L -> KaunokkiStrings.get(R.string.lock_duration_days, days)
            hours > 0L && mins > 0L -> KaunokkiStrings.get(R.string.lock_duration_hours_mins, hours, mins)
            hours > 0L -> KaunokkiStrings.get(R.string.lock_duration_hours, hours)
            mins > 0L -> KaunokkiStrings.get(R.string.lock_duration_mins, mins)
            else -> KaunokkiStrings.get(R.string.lock_duration_under_minute)
        }
        return KaunokkiStrings.get(R.string.lock_countdown_in, durationText)
    }

    fun formatLockCountdownDuration(
        shortestLock: String?,
        cutoffHour: Int,
        nowInstant: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault()
    ): String? {
        val target = computeNextLockInstant(shortestLock, cutoffHour, nowInstant, zone) ?: return null
        val secs = Duration.between(nowInstant, target).seconds
        if (secs <= 0L) return null
        val days = secs / 86_400
        val hours = (secs % 86_400) / 3_600
        val mins = (secs % 3_600) / 60
        return when {
            days > 0L && hours > 0L -> KaunokkiStrings.get(R.string.lock_duration_days_hours, days, hours)
            days > 0L -> KaunokkiStrings.get(R.string.lock_duration_days, days)
            hours > 0L && mins > 0L -> KaunokkiStrings.get(R.string.lock_duration_hours_mins, hours, mins)
            hours > 0L -> KaunokkiStrings.get(R.string.lock_duration_hours, hours)
            mins > 0L -> KaunokkiStrings.get(R.string.lock_duration_mins, mins)
            else -> KaunokkiStrings.get(R.string.lock_duration_under_minute)
        }
    }

    fun normalizeFlexibleTime(rawInput: String, allow2400: Boolean = false): String? {
        val cleaned = rawInput.trim().replace('.', ':').replace(',', ':').replace(" ", "")
        if (cleaned.isEmpty()) return null
        val h: Int
        val m: Int
        if (cleaned.contains(":")) {
            val parts = cleaned.split(":")
            if (parts.size != 2) return null
            h = parts[0].toIntOrNull() ?: return null
            m = parts[1].toIntOrNull() ?: return null
        } else {
            if (!cleaned.all { it.isDigit() }) return null
            when (cleaned.length) {
                1, 2 -> {
                    h = cleaned.toIntOrNull() ?: return null
                    m = 0
                }
                3 -> {
                    h = cleaned.substring(0, 1).toIntOrNull() ?: return null
                    m = cleaned.substring(1, 3).toIntOrNull() ?: return null
                }
                4 -> {
                    h = cleaned.substring(0, 2).toIntOrNull() ?: return null
                    m = cleaned.substring(2, 4).toIntOrNull() ?: return null
                }
                else -> return null
            }
        }
        if (allow2400 && h == 24 && m == 0) return DAY_END_API_TIME
        if (h !in 0..23 || m !in 0..59) return null
        return String.format(Locale.US, "%02d:%02d", h, m)
    }

    fun timeToMinutes(hhmm: String?, allow2400: Boolean = true): Int? {
        if (hhmm.isNullOrBlank()) return null
        val norm = normalizeFlexibleTime(hhmm, allow2400 = allow2400) ?: return null
        val parts = norm.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val m = parts.getOrNull(1)?.toIntOrNull() ?: return null
        return h * 60 + m
    }

    fun endTimeToMinutes(start: String?, end: String?, allowMidnightEnd: Boolean = true): Int? {
        val e = timeToMinutes(end, allow2400 = true) ?: return null
        if (e == 0 && allowMidnightEnd) {
            val s = timeToMinutes(start, allow2400 = false) ?: 0
            if (s > 0) return 1440
        }
        return e
    }

    fun isDayEndTime(hhmm: String?): Boolean {
        val norm = hhmm?.let { normalizeFlexibleTime(it, allow2400 = true) } ?: return false
        return norm == DAY_END_API_TIME || norm == DAY_END_SERVER_TIME
    }

    fun isMidnightStart(hhmm: String?): Boolean {
        val norm = hhmm?.let { normalizeFlexibleTime(it, allow2400 = false) } ?: return false
        return norm == "00:00"
    }

    fun parseOpenTimesWindow(openTimes: String?): Pair<Int, Int>? {
        if (openTimes.isNullOrBlank()) return null
        val match = OPEN_TIMES_RANGE_REGEX.find(openTimes) ?: return null
        val s = timeToMinutes(match.groupValues[1], allow2400 = false) ?: return null
        val rawE = timeToMinutes(match.groupValues[2], allow2400 = true) ?: return null
        val e = if (rawE == 0 || rawE >= 1439) 1440 else rawE
        if (e <= s) return null
        return s to e
    }

    fun isOutsideOpenTimes(start: String?, end: String?, openTimes: String?): Boolean {
        val (openStart, openEnd) = parseOpenTimesWindow(openTimes) ?: return false
        if (openStart == 0 && openEnd >= 1439) return false
        if (isOvernightRange(start, end)) return true
        val s = timeToMinutes(start, allow2400 = false) ?: return false
        val e = endTimeToMinutes(start, end, allowMidnightEnd = true) ?: return false
        return s < openStart || e > openEnd
    }

    fun isOvernightRange(start: String?, end: String?): Boolean {
        val s = timeToMinutes(start, allow2400 = false) ?: return false
        val e = timeToMinutes(end, allow2400 = true) ?: return false
        return e in 1 until s
    }

    fun effectiveExtraDays(start: String?, end: String?, extraEndDays: Int = 0): Int = when {
        extraEndDays > 0 -> extraEndDays
        isOvernightRange(start, end) -> 1
        else -> 0
    }

    fun validateCareTimeRange(
        start: String?,
        end: String?,
        allowOvernight: Boolean = false,
        extraEndDays: Int = 0
    ): String? {
        val s = timeToMinutes(start, allow2400 = false) ?: return KaunokkiStrings.get(R.string.validation_check_times)
        val rawE = timeToMinutes(end, allow2400 = true) ?: return KaunokkiStrings.get(R.string.validation_check_times)
        if (extraEndDays > 0 && !allowOvernight) {
            return KaunokkiStrings.get(R.string.validation_multi_night_rtc_only)
        }
        val effExtra = effectiveExtraDays(start, end, extraEndDays)
        val e = if (effExtra == 0 && rawE == 0 && s > 0 && allowOvernight) 1440 else rawE
        if (effExtra == 0 && s == e) return KaunokkiStrings.get(R.string.validation_same_start_end)
        if (effExtra == 0 && e < s && !allowOvernight) return KaunokkiStrings.get(R.string.validation_end_before_start)
        if (effExtra > 0 && !allowOvernight) return KaunokkiStrings.get(R.string.validation_end_before_start)
        val duration = effExtra * 1440 + e - s
        if (duration < 15) return KaunokkiStrings.get(R.string.validation_min_duration)
        return null
    }

    fun computeIntervalMinutes(start: String?, end: String?): Int {
        val s = timeToMinutes(start, allow2400 = false) ?: return 0
        val e = endTimeToMinutes(start, end, allowMidnightEnd = true) ?: return 0
        if (s == e) return 0
        return if (e > s) (e - s) else (1440 - s + e)
    }

    fun parseFinnishDurationMinutes(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        val s = raw.trim().lowercase(Locale.ROOT)
        val hm = REGEX_HM.find(s)
        if (hm != null) {
            val h = hm.groupValues[1].toIntOrNull() ?: return null
            val m = hm.groupValues[2].toIntOrNull() ?: return null
            return h * 60 + m
        }
        val hOnly = REGEX_H_ONLY.find(s)
        if (hOnly != null) {
            val h = hOnly.groupValues[1].toIntOrNull() ?: return null
            return h * 60
        }
        val mOnly = REGEX_M_ONLY.find(s)
        if (mOnly != null) {
            return mOnly.groupValues[1].toIntOrNull()
        }
        val dec = parseDecimalNumber(s)
        return if (dec != null && dec >= 0.0) (dec * 60.0).toInt() else null
    }

    fun parseDecimalNumber(raw: String?): Double? {
        if (raw.isNullOrBlank()) return null
        val match = REGEX_DECIMAL.find(raw) ?: return null
        return match.value.replace(',', '.').toDoubleOrNull()
    }

    fun currentYearMonthKey(): String = YearMonth.now().toString()
}
