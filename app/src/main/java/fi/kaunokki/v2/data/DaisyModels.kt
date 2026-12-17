package fi.kaunokki.v2.data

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
import java.util.Locale

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class ShiftTemplate(
    val id: String,
    val label: String,
    val startTime: String,
    val endTime: String
)

data class ReservationSpec(
    val dateFi: String,
    val startTime: String,
    val endTime: String,
    val type: String // "I" = hoitoaika, "A" = poissa/vapaa, "S" = sairas
)

data class PendingReservationBatch(
    val specs: List<ReservationSpec>,
    val targetChildIds: List<String>,
    val deleteOld: Boolean,
    val label: String,
    val errorMessage: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class ChildPlacement(
    val placementId: String,
    val centre: String,
    val centreId: String,
    val group: String,
    val groupId: String,
    val openTimes: String,
    val isRoundTheClock: Boolean,
    val checked: Boolean
)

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

    val displayName: String
        get() = firstName
            .substringBefore(" ")
            .ifBlank { name.substringAfter(",", "").trim().substringBefore(" ") }
            .ifBlank { name.substringBefore(",").trim().substringBefore(" ") }
            .ifBlank { "Lapsi" }

    val initials: String
        get() {
            val parts = displayName.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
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

data class MainStats(
    val unreadThreads: Int = 0,
    val unansweredPermissions: Int = 0,
    val availableDiscussionDates: Int = 0
)

data class ChildDayEntry(
    val childId: String,
    val careStart: String? = null,
    val careEnd: String? = null,
    val actualIn: String? = null,
    val actualOut: String? = null,
    val statusType: String? = null,
    val infoText: String = "",
    val reservedMinutes: Int = 0,
    val actualMinutes: Int = 0,
    val isEmpty: Boolean = false
) {
    val hasCareTime: Boolean get() = !careStart.isNullOrBlank() && !careEnd.isNullOrBlank()
    val isCompDay: Boolean get() = infoText.equals("Hyvityspäivä", ignoreCase = true)
    val isSick: Boolean
        get() = statusType.equals("S", ignoreCase = true) ||
            (!hasCareTime && infoText.contains("sairas", ignoreCase = true))
    val isAbsent: Boolean
        get() = !isSick && (
            statusType.equals("A", ignoreCase = true) ||
                (!hasCareTime && infoText.equals("Poissa", ignoreCase = true))
            )
    val summaryLabel: String
        get() = when {
            isSick -> "Sairas"
            isAbsent -> "Poissa"
            hasCareTime -> "${careStart}–${careEnd}"
            infoText.isNotBlank() && infoText != "Varaus/Toteuma" -> infoText
            else -> "Tyhjä"
        }
}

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
    val infoText: String,
    val careStart: String?,
    val careEnd: String?,
    val actualIn: String?,
    val actualOut: String?,
    val statusType: String?,
    val onVacation: Boolean,
    val reservedMinutes: Int = 0,
    val actualMinutes: Int = 0,
    val primaryChildId: String? = null,
    val childEntries: List<ChildDayEntry> = emptyList()
) {
    val canEdit: Boolean get() = !isLocked && !isNotSelectable
    val hasCareTime: Boolean get() = !careStart.isNullOrBlank() && !careEnd.isNullOrBlank()
    val isCompDay: Boolean get() = infoText.equals("Hyvityspäivä", ignoreCase = true)
    val isSick: Boolean
        get() = statusType.equals("S", ignoreCase = true) ||
            (!hasCareTime && infoText.contains("sairas", ignoreCase = true))
    val isAbsent: Boolean
        get() = !isSick && (
            statusType.equals("A", ignoreCase = true) ||
                (!hasCareTime && infoText.equals("Poissa", ignoreCase = true))
            )
    val summaryLabel: String
        get() = when {
            isSick -> "Sairas"
            isAbsent -> "Poissa"
            hasCareTime -> "${careStart}–${careEnd}"
            infoText.isNotBlank() && infoText != "Varaus/Toteuma" -> infoText
            else -> "Tyhjä"
        }
}

data class MissingShiftsInfo(
    val count: Int,
    val periodLabel: String
)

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

data class CalendarBundle(
    val children: List<ChildInfo>,
    val days: List<CalendarDay>,
    val shortestLockTime: String,
    val isRoundTheClock: Boolean,
    val isOvertimeAnyChild: Boolean = false,
    val detectedMonthlyHourLimit: Int = 0,
    val serverMonthSummary: ServerMonthSummary? = null
) {
    fun computeMissingShifts(
        includeWeekendsOverride: Boolean,
        todayIso: String = LocalDate.now().toString()
    ): MissingShiftsInfo {
        val includeWeekends = isRoundTheClock || includeWeekendsOverride
        val missing = days.filter { d ->
            d.dateIso >= todayIso && d.inLockWindow && d.isEmpty && (!d.isWeekend || includeWeekends)
        }
        val periodLabel = when {
            missing.isEmpty() -> ""
            missing.size == 1 -> "${missing.first().weekdayShort} ${missing.first().dayMonthShort}"
            else -> "${missing.first().weekdayShort} ${missing.first().dayMonthShort} – ${missing.last().weekdayShort} ${missing.last().dayMonthShort}"
        }
        return MissingShiftsInfo(count = missing.size, periodLabel = periodLabel)
    }
}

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

data class MessageAttachment(
    val id: String,
    val fileName: String,
    val fileType: String
)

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

data class MessageThreadDetail(
    val threadId: String,
    val denyReply: Boolean,
    val massThread: Boolean,
    val participants: List<String>,
    val messages: List<MessageItem>
)

data class MessageRecipient(
    val id: String,
    val type: String,
    val name: String
)

data class ChildMessageRecipients(
    val childId: String,
    val childName: String,
    val recipients: List<MessageRecipient>
)

data class ChildPlacementSummary(
    val childId: String,
    val childName: String,
    val start: String,
    val end: String
)

data class GroupInfo(
    val groupName: String,
    val groupPhone: String,
    val openTimes: List<String>,
    val children: List<ChildPlacementSummary>
)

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

data class DiscussionChildInfo(
    val childId: String,
    val childName: String,
    val bookableTimesAvailable: Boolean,
    val bookedTimesInFuture: Int,
    val discussionsSummary: List<String>
)

data class GrowthFolderItem(
    val id: String,
    val name: String,
    val description: String,
    val saved: String,
    val thumbnailBase64: String?,
    val thumbnailUrl: String?,
    val folderType: String
)

data class GrowthImageItem(
    val id: String,
    val title: String,
    val description: String,
    val saved: String,
    val imageUrl: String?,
    val base64: String?
)

data class PlanTextBlock(
    val title: String,
    val subtitle: String,
    val text: String,
    val saved: String
)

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

data class PermissionQuestion(
    val questionId: String,
    val questionName: String,
    val answerStatus: Boolean?,
    val priority: Int,
    val childPersonId: String? = null
)

data class ChildPermissionsSection(
    val childId: String,
    val childName: String,
    val questions: List<PermissionQuestion>
)

data class PermissionsBundle(
    val parentQuestions: List<PermissionQuestion> = emptyList(),
    val childSections: List<ChildPermissionsSection> = emptyList(),
    val announcementText: String? = null
) {
    val isEmpty: Boolean
        get() = parentQuestions.isEmpty() && childSections.all { it.questions.isEmpty() }
}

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
        get() = listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "Varahakija" }
}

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
    private val apiDateFmt = DateTimeFormatter.ofPattern("dd.MM.yyyy")
    private val shortDotFmt = DateTimeFormatter.ofPattern("d.M.")
    private val shortStampFmt = DateTimeFormatter.ofPattern("d.M. HH:mm")
    private val LOCALE_FI = Locale.forLanguageTag("fi-FI")
    private val REGEX_HM = Regex("""(\d+)\s*[th]\s*(\d+)\s*min""")
    private val REGEX_H_ONLY = Regex("""(\d+)\s*[th]\b""")
    private val REGEX_M_ONLY = Regex("""(\d+)\s*min\b""")
    private val REGEX_DECIMAL = Regex("""\d+(?:[.,]\d+)?""")

    fun weekdayShort(date: LocalDate): String = when (date.dayOfWeek) {
        DayOfWeek.MONDAY -> "ma"
        DayOfWeek.TUESDAY -> "ti"
        DayOfWeek.WEDNESDAY -> "ke"
        DayOfWeek.THURSDAY -> "to"
        DayOfWeek.FRIDAY -> "pe"
        DayOfWeek.SATURDAY -> "la"
        DayOfWeek.SUNDAY -> "su"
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
            1 -> "Tammikuu"
            2 -> "Helmikuu"
            3 -> "Maaliskuu"
            4 -> "Huhtikuu"
            5 -> "Toukokuu"
            6 -> "Kesäkuu"
            7 -> "Heinäkuu"
            8 -> "Elokuu"
            9 -> "Syyskuu"
            10 -> "Lokakuu"
            11 -> "Marraskuu"
            12 -> "Joulukuu"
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

    fun formatHoursDecimal(totalMinutes: Int): String {
        val safe = totalMinutes.coerceAtLeast(0)
        val hours = safe / 60.0
        return String.format(LOCALE_FI, "%.1f h", hours)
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
        return when {
            days > 0L && hours > 0L -> "Lukittuu $days pv $hours h päästä"
            days > 0L -> "Lukittuu $days pv päästä"
            hours > 0L && mins > 0L -> "Lukittuu $hours h $mins min päästä"
            hours > 0L -> "Lukittuu $hours h päästä"
            mins > 0L -> "Lukittuu $mins min päästä"
            else -> "Lukittuu alle minuutissa"
        }
    }

    fun normalizeFlexibleTime(rawInput: String): String? {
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
        if (h !in 0..23 || m !in 0..59) return null
        return String.format(Locale.US, "%02d:%02d", h, m)
    }

    fun timeToMinutes(hhmm: String?): Int? {
        if (hhmm.isNullOrBlank()) return null
        val norm = normalizeFlexibleTime(hhmm) ?: return null
        val parts = norm.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val m = parts.getOrNull(1)?.toIntOrNull() ?: return null
        return h * 60 + m
    }

    fun validateCareTimeRange(
        start: String?,
        end: String?,
        allowOvernight: Boolean = false
    ): String? {
        val s = timeToMinutes(start) ?: return "Tarkista kellonajat"
        val e = timeToMinutes(end) ?: return "Tarkista kellonajat"
        if (s == e) return "Alku- ja loppuaika eivät voi olla samat"
        if (e < s && !allowOvernight) return "Hoitoaika ei voi päättyä ennen alkamisaikaa"
        val duration = if (e > s) (e - s) else (1440 - s + e)
        if (duration < 15) return "Hoitoajan keston on oltava vähintään 15 min"
        return null
    }

    fun computeIntervalMinutes(start: String?, end: String?): Int {
        val s = timeToMinutes(start) ?: return 0
        val e = timeToMinutes(end) ?: return 0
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
