package fi.kaunokki.v2.data

import androidx.compose.runtime.Immutable

enum class MealMenuProvider {
    NONE,
    AROMI,
    JAMIX,
    LINK
}

@Immutable
data class MealDish(
    val name: String,
    val diets: List<String> = emptyList(),
    val ingredients: String = ""
)

@Immutable
data class MealSection(
    val title: String,
    val dishes: List<MealDish>
)

@Immutable
data class DayMealMenu(
    val dateIso: String,
    val meals: List<MealSection>
) {
    fun lunchSummary(): String? {
        val primary = meals.firstOrNull { it.title.contains("lounas", ignoreCase = true) }
            ?: meals.firstOrNull()
            ?: return null
        return formatSectionSummary(primary)
    }

    /**
     * Palauttaa päiväkorttiin vain pääruoat (Lounas / Päivällinen), joiden tarjoiluaika
     * osuu lapsen hoitojaksoihin. Jos careIntervals on tyhjä (esim. vapaapäivänä asetus päällä),
     * palautetaan päivän pääruoat.
     */
    fun mainMealSummaries(
        careIntervals: List<CareTimeInterval>,
        lunchStartMin: Int = DEFAULT_LUNCH_START_MIN,
        lunchEndMin: Int = DEFAULT_LUNCH_END_MIN,
        dinnerStartMin: Int = DEFAULT_DINNER_START_MIN,
        dinnerEndMin: Int = DEFAULT_DINNER_END_MIN
    ): List<String> {
        val includeAllMain = careIntervals.isEmpty()
        val showLunch = includeAllMain || overlapsWindow(careIntervals, lunchStartMin, lunchEndMin)
        val showDinner = includeAllMain || overlapsWindow(careIntervals, dinnerStartMin, dinnerEndMin)

        val picked = mutableListOf<MealSection>()
        if (showLunch) {
            meals.firstOrNull { isLunchSection(it.title) }?.let { picked.add(it) }
        }
        if (showDinner) {
            meals.firstOrNull { isDinnerSection(it.title) && it !in picked }?.let { picked.add(it) }
        }
        return picked.mapNotNull { formatSectionSummary(it) }
    }

    private fun formatSectionSummary(section: MealSection): String? {
        val dishNames = section.dishes
            .map { it.name.trim() }
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString(", ")
        return if (dishNames.isBlank()) null else "${section.title}: $dishNames"
    }

    private fun isLunchSection(rawTitle: String): Boolean {
        val t = rawTitle.trim().lowercase()
        if (t.contains("välipala") || t.contains("valipala")) return false
        return t.contains("lounas") || t.contains("lunch")
    }

    private fun isDinnerSection(rawTitle: String): Boolean {
        val t = rawTitle.trim().lowercase()
        return t.contains("päivällinen") || t.contains("paivallinen") || t.contains("middag")
    }

    private fun overlapsWindow(
        intervals: List<CareTimeInterval>,
        windowStartMin: Int,
        windowEndMin: Int
    ): Boolean = intervals.any { iv ->
        val s = TimeFormatHelper.timeToMinutes(iv.start, allow2400 = false) ?: return@any false
        val e = TimeFormatHelper.endTimeToMinutes(iv.start, iv.end, allowMidnightEnd = true) ?: return@any false
        when {
            e > s -> s < windowEndMin && e > windowStartMin
            e < s && e > 0 -> (s < windowEndMin && 1440 > windowStartMin) || (0 < windowEndMin && e > windowStartMin)
            else -> false
        }
    }

    companion object {
        // Oletustarjoiluajat (muokattavissa tarvittaessa päiväkodin mukaan):
        // Lounas 10:30–12:00, Päivällinen 16:00–17:30
        const val DEFAULT_LUNCH_START_MIN = 10 * 60 + 30
        const val DEFAULT_LUNCH_END_MIN = 12 * 60
        const val DEFAULT_DINNER_START_MIN = 16 * 60
        const val DEFAULT_DINNER_END_MIN = 17 * 60 + 30
    }
}

@Immutable
data class MealMenuOption(
    val id: String,
    val label: String
)

@Immutable
data class MealMenuBundle(
    val provider: MealMenuProvider,
    val sourceUrl: String,
    val kitchenName: String,
    val selectedOptionId: String,
    val selectedOptionLabel: String,
    val availableOptions: List<MealMenuOption>,
    val days: Map<String, DayMealMenu>,
    val fetchedAtEpochMs: Long
)

@Immutable
data class MealMenuPreset(
    val subdomain: String,
    val municipalityName: String,
    val provider: MealMenuProvider,
    val url: String,
    val defaultOptionId: String = "",
    val roundTheClockOptionId: String = ""
)
