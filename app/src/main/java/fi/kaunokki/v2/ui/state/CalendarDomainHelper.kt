package fi.kaunokki.v2.ui.state

import fi.kaunokki.v2.data.CalendarDay
import fi.kaunokki.v2.data.CareTimeInterval
import fi.kaunokki.v2.data.ChildInfo
import fi.kaunokki.v2.data.MonthlyHoursSummary
import fi.kaunokki.v2.data.ReservationSpec
import fi.kaunokki.v2.data.ServerMonthSummary
import fi.kaunokki.v2.data.TimeFormatHelper
import java.time.LocalDate
import fi.kaunokki.v2.R
import fi.kaunokki.v2.data.KaunokkiStrings

internal data class CopyWeekMultiChildResult(
    val specsByChild: Map<String, List<ReservationSpec>>,
    val totalCare: Int,
    val totalFree: Int
)

internal data class CopyWeekSingleChildResult(
    val allSpecs: List<ReservationSpec>,
    val careCount: Int,
    val freeCount: Int
)

internal object CalendarDomainHelper {

    fun computeMonthlySummary(
        days: List<CalendarDay>,
        monthKey: String,
        manualHourLimit: Int,
        isServerOvertime: Boolean,
        serverSummary: ServerMonthSummary? = null,
        todayIso: String = LocalDate.now().toString()
    ): MonthlyHoursSummary? {
        val monthDays = days.filter { it.dateIso.startsWith(monthKey) }
        if (monthDays.isEmpty() && serverSummary == null) return null

        var reservedMins = 0
        var actualMins = 0
        var effectiveMins = 0
        var careDays = 0
        var stampedDays = 0
        var freeDays = 0
        var compDays = 0

        monthDays.forEach { d ->
            val rMin = if (d.reservedMinutes > 0) {
                d.reservedMinutes
            } else {
                d.effectiveCareIntervals.sumOf { it.durationMinutes }
            }
            val aMin = if (d.actualMinutes > 0) {
                d.actualMinutes
            } else {
                TimeFormatHelper.computeIntervalMinutes(d.actualIn, d.actualOut)
            }
            reservedMins += rMin
            actualMins += aMin
            if (aMin > 0) stampedDays++

            val dayEff = if (d.dateIso < todayIso && aMin > 0) aMin else rMin
            effectiveMins += dayEff

            if (rMin > 0 || aMin > 0) careDays++
            if (d.isAbsent) freeDays++
            if (d.isCompDay) compDays++
        }

        val currentYm = TimeFormatHelper.currentYearMonthKey()
        val hasOfficial = serverSummary != null && serverSummary.isHourBased &&
            (serverSummary.spentMinutes >= 0 || serverSummary.maxLimitMinutes > 0)
        val overtimeFlag = serverSummary?.isOverBookingWarning ?: (isServerOvertime && (monthKey == currentYm))

        return MonthlyHoursSummary(
            yearMonthKey = monthKey,
            monthLabel = TimeFormatHelper.formatYearMonthFi(monthKey),
            reservedMinutes = reservedMins,
            actualMinutes = actualMins,
            effectiveMinutes = effectiveMins,
            careDaysCount = careDays,
            actualStampedDaysCount = stampedDays,
            freeDaysCount = freeDays,
            compDaysCount = compDays,
            hourLimit = manualHourLimit,
            isServerOvertime = overtimeFlag,
            serverSpentLabel = serverSummary?.spentLabel?.takeIf { it.isNotBlank() },
            serverPaymentCategory = serverSummary?.paymentCategory?.takeIf { it.isNotBlank() },
            serverSpentMinutes = serverSummary?.spentMinutes ?: -1,
            serverLimitMinutes = serverSummary?.maxLimitMinutes ?: 0,
            isOfficialSummary = hasOfficial
        )
    }

    fun pickServerSummaryForChild(
        byChild: Map<String, ServerMonthSummary>?,
        selectedChildId: String
    ): ServerMonthSummary? {
        if (byChild.isNullOrEmpty()) return null
        return if (selectedChildId.isNotBlank()) {
            byChild[selectedChildId]
                ?: byChild.entries.firstOrNull { it.key.equals(selectedChildId, ignoreCase = true) }?.value
                ?: byChild.values.firstOrNull()
        } else {
            byChild.values.firstOrNull { it.isOverBookingWarning }
                ?: byChild.values.maxByOrNull { it.spentMinutes }
                ?: byChild.values.firstOrNull()
        }
    }

    fun projectServerSummaries(
        byMonth: Map<String, Map<String, ServerMonthSummary>>,
        selectedChildId: String
    ): Map<String, ServerMonthSummary> {
        val out = linkedMapOf<String, ServerMonthSummary>()
        byMonth.forEach { (ymKey, childMap) ->
            pickServerSummaryForChild(childMap, selectedChildId)?.let { out[ymKey] = it }
        }
        return out
    }

    fun buildEmptyChildrenFreeSpecs(
        days: List<CalendarDay>,
        datesFi: List<String>
    ): Map<String, List<ReservationSpec>> {
        val dayByFi = days.associateBy { it.dateFi }
        val specsByChild = linkedMapOf<String, MutableList<ReservationSpec>>()
        datesFi.forEach { dFi ->
            val day = dayByFi[dFi] ?: return@forEach
            val emptyChildIds = day.childEntries
                .filter { it.isEmpty && it.childId.isNotBlank() }
                .map { it.childId }
            emptyChildIds.forEach { cid ->
                specsByChild.getOrPut(cid) { mutableListOf() }
                    .add(ReservationSpec(dFi, "08:00", "16:00", "A"))
            }
        }
        return specsByChild
    }

    fun buildCopyPreviousWeekPreview(
        days: List<CalendarDay>,
        targetWeekKey: String,
        includeWeekends: Boolean,
        isAllChildrenMode: Boolean,
        sourceWeeksBack: Int = 1,
        repeatWeeks: Int = 1
    ): List<CopyWeekPreviewItem> {
        val allByIso = days.associateBy { it.dateIso }
        val baseTargetDays = days.filter {
            TimeFormatHelper.isoWeekKey(it.dateIso, it.weekNumber) == targetWeekKey
        }
        if (baseTargetDays.isEmpty()) return emptyList()

        val safeBack = sourceWeeksBack.coerceIn(1, 6)
        val safeRepeat = repeatWeeks.coerceIn(1, 4)
        val emptyReason = if (safeBack == 1) KaunokkiStrings.get(R.string.copy_skip_prev_week_empty) else KaunokkiStrings.get(R.string.copy_skip_weeks_ago_empty, safeBack)
        val out = mutableListOf<CopyWeekPreviewItem>()

        for (wOffset in 0 until safeRepeat) {
            baseTargetDays.forEach { baseTarget ->
                val baseTargetDate = try {
                    LocalDate.parse(baseTarget.dateIso)
                } catch (_: Throwable) {
                    return@forEach
                }
                val source = allByIso[baseTargetDate.minusDays(7L * safeBack).toString()] ?: return@forEach
                val target = if (wOffset == 0) {
                    baseTarget
                } else {
                    allByIso[baseTargetDate.plusDays(7L * wOffset).toString()] ?: return@forEach
                }

                val hasTargetCompDay = target.isCompDay || target.childEntries.any { it.isCompDay }
                val anyCare = if (source.childEntries.isNotEmpty()) {
                    source.childEntries.any { it.hasCareTime && !it.isSick && !it.isAbsent }
                } else {
                    source.hasCareTime && !source.isSick && !source.isAbsent
                }
                val anyFree = if (source.childEntries.isNotEmpty()) {
                    source.childEntries.any { it.isAbsent }
                } else {
                    source.isAbsent
                }
                val skipReason = when {
                    !target.canEdit -> KaunokkiStrings.get(R.string.status_locked)
                    hasTargetCompDay -> KaunokkiStrings.get(R.string.day_status_comp_day)
                    target.isWeekend && !includeWeekends && !anyCare -> KaunokkiStrings.get(R.string.copy_skip_weekend)
                    !anyCare && !anyFree -> emptyReason
                    else -> null
                }
                out.add(
                    CopyWeekPreviewItem(
                        sourceDay = source,
                        targetDay = target,
                        willCopyCare = skipReason == null && anyCare,
                        willCopyFree = skipReason == null && anyFree && (isAllChildrenMode || !anyCare),
                        skippedReason = skipReason
                    )
                )
            }
        }
        return out
    }

    fun buildCopyWeekMultiChildSpecs(items: List<CopyWeekPreviewItem>): CopyWeekMultiChildResult {
        val specsByChild = linkedMapOf<String, MutableList<ReservationSpec>>()
        var totalCare = 0
        var totalFree = 0
        items.filter { it.willCopyCare || it.willCopyFree }.forEach { item ->
            val entries = item.sourceDay.childEntries
            if (entries.isNotEmpty()) {
                entries.forEach { ce ->
                    val list = specsByChild.getOrPut(ce.childId) { mutableListOf() }
                    when {
                        ce.hasCareTime && !ce.isSick && !ce.isAbsent -> {
                            ce.effectiveCareIntervals.forEach { iv ->
                                list.add(ReservationSpec(item.targetDay.dateFi, iv.start, iv.end, "I"))
                            }
                            totalCare++
                        }
                        ce.isAbsent -> {
                            list.add(ReservationSpec(item.targetDay.dateFi, "08:00", "16:00", "A"))
                            totalFree++
                        }
                    }
                }
            }
        }
        return CopyWeekMultiChildResult(specsByChild = specsByChild, totalCare = totalCare, totalFree = totalFree)
    }

    fun buildCopyWeekSingleChildSpecs(items: List<CopyWeekPreviewItem>): CopyWeekSingleChildResult {
        val careItems = items.filter { it.willCopyCare }
        val careSpecs = careItems.flatMap { item ->
            item.sourceDay.effectiveCareIntervals.map { iv ->
                ReservationSpec(
                    dateFi = item.targetDay.dateFi,
                    startTime = iv.start,
                    endTime = iv.end,
                    type = "I"
                )
            }
        }
        val freeSpecs = items.filter { it.willCopyFree }.map { item ->
            ReservationSpec(
                dateFi = item.targetDay.dateFi,
                startTime = "08:00",
                endTime = "16:00",
                type = "A"
            )
        }
        return CopyWeekSingleChildResult(
            allSpecs = careSpecs + freeSpecs,
            careCount = careItems.size,
            freeCount = freeSpecs.size
        )
    }

    private fun mergeDayIntervals(intervals: List<CareTimeInterval>): List<CareTimeInterval> {
        val spans = intervals.mapNotNull { iv ->
            val s = TimeFormatHelper.timeToMinutes(iv.start, allow2400 = false) ?: return@mapNotNull null
            val e = TimeFormatHelper.endTimeToMinutes(iv.start, iv.end, allowMidnightEnd = true) ?: return@mapNotNull null
            if (e > s) s to e else null
        }.sortedWith(compareBy<Pair<Int, Int>> { it.first }.thenBy { it.second })

        if (spans.isEmpty()) return emptyList()
        val merged = mutableListOf<Pair<Int, Int>>()
        spans.forEach { span ->
            val last = merged.lastOrNull()
            if (last == null || span.first > last.second) {
                merged.add(span)
            } else {
                merged[merged.lastIndex] = last.first to maxOf(last.second, span.second)
            }
        }
        return merged.map { (s, e) ->
            val sStr = String.format(java.util.Locale.US, "%02d:%02d", s / 60, s % 60)
            val eStr = if (e >= 1440) TimeFormatHelper.DAY_END_API_TIME else String.format(java.util.Locale.US, "%02d:%02d", e / 60, e % 60)
            CareTimeInterval(sStr, eStr)
        }
    }

    private fun intervalsOverlap(a: CareTimeInterval, b: CareTimeInterval): Boolean {
        val aS = TimeFormatHelper.timeToMinutes(a.start, allow2400 = false) ?: return false
        val aE = TimeFormatHelper.endTimeToMinutes(a.start, a.end) ?: return false
        val bS = TimeFormatHelper.timeToMinutes(b.start, allow2400 = false) ?: return false
        val bE = TimeFormatHelper.endTimeToMinutes(b.start, b.end) ?: return false
        return aS < bE && bS < aE
    }

    fun expandRawShiftIntervalsByDate(
        selectedDatesFi: List<String>,
        startTime: String,
        endTime: String,
        extraEndDays: Int = 0
    ): Map<LocalDate, List<CareTimeInterval>> {
        val normStart = TimeFormatHelper.normalizeFlexibleTime(startTime, allow2400 = false) ?: startTime
        val startMin = TimeFormatHelper.timeToMinutes(normStart, allow2400 = false) ?: 0
        val effExtra = TimeFormatHelper.effectiveExtraDays(startTime, endTime, extraEndDays)
        val rawNormEnd = TimeFormatHelper.normalizeFlexibleTime(endTime, allow2400 = true) ?: endTime
        val normEnd = if (effExtra == 0 && rawNormEnd == "00:00" && startMin > 0) {
            TimeFormatHelper.DAY_END_API_TIME
        } else {
            rawNormEnd
        }

        val byDate = linkedMapOf<LocalDate, MutableList<CareTimeInterval>>()
        selectedDatesFi.mapNotNull { TimeFormatHelper.parseApiDate(it) }.distinct().sorted().forEach { d ->
            if (effExtra == 0) {
                byDate.getOrPut(d) { mutableListOf() }.add(CareTimeInterval(normStart, normEnd))
            } else {
                byDate.getOrPut(d) { mutableListOf() }.add(CareTimeInterval(normStart, TimeFormatHelper.DAY_END_API_TIME))
                for (offset in 1 until effExtra) {
                    byDate.getOrPut(d.plusDays(offset.toLong())) { mutableListOf() }
                        .add(CareTimeInterval("00:00", TimeFormatHelper.DAY_END_API_TIME))
                }
                if (normEnd != "00:00") {
                    byDate.getOrPut(d.plusDays(effExtra.toLong())) { mutableListOf() }
                        .add(CareTimeInterval("00:00", normEnd))
                }
            }
        }
        val sortedResult = linkedMapOf<LocalDate, List<CareTimeInterval>>()
        byDate.entries.sortedBy { it.key }.forEach { (date, list) ->
            sortedResult[date] = mergeDayIntervals(list)
        }
        return sortedResult
    }

    fun expandAndMergeCareTimeSpecs(
        days: List<CalendarDay>,
        selectedDatesFi: List<String>,
        startTime: String,
        endTime: String,
        targetChildIds: List<String>,
        extraEndDays: Int = 0,
        preserveNonOverlapping: Boolean = true
    ): OvernightExpansionResult {
        val effExtra = TimeFormatHelper.effectiveExtraDays(startTime, endTime, extraEndDays)
        val selectedDateSet = selectedDatesFi.mapNotNull { TimeFormatHelper.parseApiDate(it) }.toSet()
        val rawByDate = expandRawShiftIntervalsByDate(selectedDatesFi, startTime, endTime, extraEndDays)
        if (rawByDate.isEmpty() || targetChildIds.isEmpty()) {
            return OvernightExpansionResult(
                specsByChild = emptyMap(),
                lockedConflictDates = emptyList(),
                affectedDateCount = 0,
                isOvernightOrMultiDay = effExtra > 0
            )
        }

        val dayByIso = days.associateBy { it.dateIso }
        val lockedConflicts = rawByDate.keys.mapNotNull { d ->
            val calDay = dayByIso[d.toString()]
            if (calDay != null && !calDay.canEdit) "${calDay.weekdayShort} ${calDay.dayMonthShort}" else null
        }

        val specsByChild = linkedMapOf<String, List<ReservationSpec>>()
        targetChildIds.forEach { cid ->
            val childSpecs = mutableListOf<ReservationSpec>()
            rawByDate.forEach { (date, newIntervals) ->
                val calDay = dayByIso[date.toString()]
                val existingEntry = calDay?.childEntries?.firstOrNull { it.childId == cid }
                val existingIntervals = when {
                    existingEntry != null && !existingEntry.isSick && !existingEntry.isAbsent ->
                        existingEntry.effectiveCareIntervals
                    existingEntry == null && calDay != null && calDay.childEntries.size <= 1 && !calDay.isSick && !calDay.isAbsent ->
                        calDay.effectiveCareIntervals
                    else -> emptyList()
                }
                val isSpilloverOnly = date !in selectedDateSet
                val shouldPreserve = preserveNonOverlapping && (isSpilloverOnly || effExtra > 0)
                val keptExisting = if (shouldPreserve) {
                    existingIntervals.filter { oldIv -> newIntervals.none { newIv -> intervalsOverlap(oldIv, newIv) } }
                } else {
                    emptyList()
                }
                val finalIntervals = mergeDayIntervals(keptExisting + newIntervals)
                val dateFi = TimeFormatHelper.formatApiDate(date)
                finalIntervals.forEach { iv ->
                    childSpecs.add(ReservationSpec(dateFi = dateFi, startTime = iv.start, endTime = iv.end, type = "I"))
                }
            }
            if (childSpecs.isNotEmpty()) {
                specsByChild[cid] = childSpecs
            }
        }

        return OvernightExpansionResult(
            specsByChild = specsByChild,
            lockedConflictDates = lockedConflicts,
            affectedDateCount = rawByDate.size,
            isOvernightOrMultiDay = effExtra > 0
        )
    }

    fun formatOvernightPreview(
        selectedDatesFi: List<String>,
        startTime: String,
        endTime: String,
        extraEndDays: Int = 0
    ): String? {
        val effExtra = TimeFormatHelper.effectiveExtraDays(startTime, endTime, extraEndDays)
        val rawEndNorm = TimeFormatHelper.normalizeFlexibleTime(endTime, allow2400 = true)
        val isMidnightSameDay = effExtra == 0 && (rawEndNorm == TimeFormatHelper.DAY_END_API_TIME || (rawEndNorm == "00:00" && (TimeFormatHelper.timeToMinutes(startTime, false) ?: 0) > 0))
        if (effExtra == 0 && !isMidnightSameDay) return null
        if (selectedDatesFi.isEmpty()) return null

        val expanded = expandRawShiftIntervalsByDate(selectedDatesFi, startTime, endTime, extraEndDays)
        if (expanded.isEmpty()) return null

        val parts = expanded.entries.take(4).map { (date, ivs) ->
            val dayLabel = TimeFormatHelper.formatShortWeekdayDate(date)
            val ivText = ivs.joinToString(" & ") { "${it.start}–${it.end}" }
            "$dayLabel $ivText"
        }
        val suffix = if (expanded.size > 4) KaunokkiStrings.get(R.string.overnight_preview_more_days, expanded.size - 4) else ""
        val joined = parts.joinToString(" · ")
        return when {
            selectedDatesFi.size > 1 && effExtra > 0 ->
                KaunokkiStrings.getQuantity(R.plurals.overnight_preview_streak, selectedDatesFi.size, selectedDatesFi.size, expanded.size, joined, suffix)
            effExtra > 1 ->
                KaunokkiStrings.get(R.string.overnight_preview_multi_night, joined, suffix)
            effExtra == 1 ->
                KaunokkiStrings.get(R.string.overnight_preview_split, joined)
            else ->
                KaunokkiStrings.get(R.string.overnight_preview_midnight, joined)
        }
    }

    fun buildDeleteDayPlan(
        days: List<CalendarDay>,
        targetDay: CalendarDay,
        targetChildIds: List<String>
    ): DeleteDayPlan {
        val cleanChildIds = targetChildIds.filter { it.isNotBlank() }.distinct()
        if (cleanChildIds.isEmpty()) {
            return DeleteDayPlan(emptyMap(), emptyMap(), emptyList())
        }
        val targetDate = runCatching { LocalDate.parse(targetDay.dateIso) }.getOrNull()
        val nextDateIso = targetDate?.plusDays(1)?.toString()
        val nextDay = nextDateIso?.let { iso -> days.firstOrNull { it.dateIso == iso } }

        val daysToDeleteByChild = linkedMapOf<String, List<CalendarDay>>()
        val replacementSpecsByChild = linkedMapOf<String, List<ReservationSpec>>()
        val linkedSummaries = mutableListOf<String>()

        cleanChildIds.forEach { cid ->
            val delDays = mutableListOf(targetDay)
            val entry = targetDay.childEntries.firstOrNull { it.childId == cid }
            val dayIvs = when {
                entry != null && !entry.isSick && !entry.isAbsent -> entry.effectiveCareIntervals
                entry == null && targetDay.childEntries.size <= 1 && !targetDay.isSick && !targetDay.isAbsent ->
                    targetDay.effectiveCareIntervals
                else -> emptyList()
            }
            val endsAtMidnight = dayIvs.any {
                TimeFormatHelper.isDayEndTime(it.end) || TimeFormatHelper.isOvernightRange(it.start, it.end)
            }
            if (endsAtMidnight && nextDay != null && nextDay.canEdit) {
                val nextEntry = nextDay.childEntries.firstOrNull { it.childId == cid }
                val nextBlockedStatus = if (nextEntry != null) {
                    nextEntry.isSick || nextEntry.isAbsent
                } else {
                    nextDay.isSick || nextDay.isAbsent
                }
                val nextIvs = when {
                    nextBlockedStatus -> emptyList()
                    nextEntry != null -> nextEntry.effectiveCareIntervals
                    nextDay.childEntries.size <= 1 -> nextDay.effectiveCareIntervals
                    else -> emptyList()
                }
                val (morningTails, remainingNextIvs) = nextIvs.partition {
                    TimeFormatHelper.isMidnightStart(it.start) && !TimeFormatHelper.isDayEndTime(it.end)
                }
                if (morningTails.isNotEmpty()) {
                    val tailText = morningTails.joinToString(" · ") { "${it.start}–${it.end}" }
                    linkedSummaries.add("${nextDay.weekdayShort} ${nextDay.dayMonthShort} $tailText")
                    if (remainingNextIvs.isEmpty()) {
                        delDays.add(nextDay)
                    } else {
                        replacementSpecsByChild[cid] = remainingNextIvs.map { iv ->
                            ReservationSpec(
                                dateFi = nextDay.dateFi,
                                startTime = iv.start,
                                endTime = iv.end,
                                type = "I"
                            )
                        }
                    }
                }
            }
            daysToDeleteByChild[cid] = delDays
        }

        return DeleteDayPlan(
            daysToDeleteByChild = daysToDeleteByChild,
            replacementSpecsByChild = replacementSpecsByChild,
            linkedMorningSummaries = linkedSummaries.distinct()
        )
    }

    fun buildPlacementWarnings(
        targetChildren: List<ChildInfo>,
        startTime: String?,
        endTime: String?,
        hasWeekendDay: Boolean,
        includeWeekendsOverride: Boolean,
        isMultiChildContext: Boolean
    ): List<String> {
        if (targetChildren.isEmpty()) return emptyList()
        val warnings = mutableListOf<String>()
        val overnight = TimeFormatHelper.isOvernightRange(startTime, endTime)

        if (hasWeekendDay && !includeWeekendsOverride) {
            val noWeekend = targetChildren.filter { !it.hasOpenWeekend }
            if (noWeekend.isNotEmpty()) {
                if (isMultiChildContext) {
                    val names = noWeekend.joinToString(", ") { it.displayName }
                    warnings.add(KaunokkiStrings.get(R.string.placement_warn_no_weekend_multi, names))
                } else {
                    warnings.add(KaunokkiStrings.get(R.string.placement_warn_no_weekend_single))
                }
            }
        }

        if (overnight && isMultiChildContext) {
            val noRtc = targetChildren.filter { !it.hasRoundTheClock }
            if (noRtc.isNotEmpty()) {
                val names = noRtc.joinToString(", ") { it.displayName }
                warnings.add(KaunokkiStrings.get(R.string.placement_warn_no_rtc_multi, names))
            }
        }

        if (!startTime.isNullOrBlank() && !endTime.isNullOrBlank()) {
            val outside = targetChildren.mapNotNull { child ->
                val openText = child.activePlacement?.openTimes?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                if (!overnight && TimeFormatHelper.isOutsideOpenTimes(startTime, endTime, openText)) {
                    child to openText
                } else null
            }
            if (outside.isNotEmpty()) {
                val uniqueOpenTimes = outside.map { it.second }.distinct()
                if (!isMultiChildContext) {
                    warnings.add(KaunokkiStrings.get(R.string.placement_warn_outside_open_single, uniqueOpenTimes.first()))
                } else if (uniqueOpenTimes.size == 1) {
                    val names = outside.joinToString(", ") { it.first.displayName }
                    warnings.add(KaunokkiStrings.get(R.string.placement_warn_outside_open_multi_same, uniqueOpenTimes.first(), names))
                } else {
                    val details = outside.joinToString("; ") { "${it.first.displayName} (${it.second})" }
                    warnings.add(KaunokkiStrings.get(R.string.placement_warn_outside_open_multi_diff, details))
                }
            }
        }

        return warnings
    }
}

internal data class OvernightExpansionResult(
    val specsByChild: Map<String, List<ReservationSpec>>,
    val lockedConflictDates: List<String>,
    val affectedDateCount: Int,
    val isOvernightOrMultiDay: Boolean
)

internal data class DeleteDayPlan(
    val daysToDeleteByChild: Map<String, List<CalendarDay>>,
    val replacementSpecsByChild: Map<String, List<ReservationSpec>>,
    val linkedMorningSummaries: List<String>
) {
    val hasLinkedMorning: Boolean get() = linkedMorningSummaries.isNotEmpty()
}
