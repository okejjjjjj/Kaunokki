package fi.kaunokki.v2.data

import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Eristetty kuvitteellisen testilapsen tuki monilapsikäytön testaamiseen oikean lapsen rinnalla.
 *
 * Turvallisuustakuu:
 * - Kaikki MOCK_CHILD_ID-tunnisteeseen kohdistuvat toiminnot pysyvät paikallisessa muistissa,
 *   eikä yhtäkään kutsua lähetetä DaisyFamilyn API:in tai oikeaan offline-välimuistiin.
 * - Helppo poistaa myöhemmin: poista tämä tiedosto ja kourallinen MockChildSupport-viittauksia.
 */
object MockChildSupport {

    const val MOCK_CHILD_ID = "__kaunokki_mock_child__"

    fun isMockChildId(childId: String?): Boolean = childId == MOCK_CHILD_ID

    fun createMockChild(): ChildInfo = ChildInfo(
        id = MOCK_CHILD_ID,
        name = "Malli, Aino Testi",
        firstName = "Aino",
        placements = listOf(
            ChildPlacement(
                placementId = "__kaunokki_mock_pl__",
                centre = "Testipäiväkoti",
                centreId = "__kaunokki_mock_centre__",
                group = "Nuppuset (testi)",
                groupId = "__kaunokki_mock_group__",
                openTimes = "MA–PE 06:30 – 17:00",
                isRoundTheClock = false,
                checked = true
            )
        ),
        combinedPlanId = "__kaunokki_mock_plan__",
        vasuId = "__kaunokki_mock_vasu__"
    )

    fun buildInitialDays(
        templateDays: List<CalendarDay>,
        todayIso: String = LocalDate.now().toString()
    ): List<CalendarDay> {
        return templateDays.map { base ->
            val parsed = runCatching { LocalDate.parse(base.dateIso) }.getOrNull()
            val isWeekend = base.isWeekend ||
                parsed?.dayOfWeek == DayOfWeek.SATURDAY ||
                parsed?.dayOfWeek == DayOfWeek.SUNDAY
            var start: String? = null
            var end: String? = null
            var status: String? = null
            var reserved = 0

            if (isWeekend) {
                status = "A"
            } else if (!base.canEdit || base.dateIso < todayIso) {
                start = "08:00"
                end = "15:30"
                reserved = 450
            } else if (base.inLockWindow && parsed != null && parsed.dayOfWeek.value <= 3) {
                start = "08:15"
                end = "15:45"
                reserved = 450
            }

            val hasData = start != null || status != null
            val actIn = if (base.dateIso < todayIso && start != null) "08:03" else null
            val actOut = if (base.dateIso < todayIso && end != null) "15:24" else null
            val actMin = if (base.dateIso < todayIso && start != null) 441 else 0
            val dayEmpty = base.canEdit && !hasData
            val infoStr = if (hasData) "Varaus/Toteuma" else ""
            base.copy(
                careStart = start,
                careEnd = end,
                actualIn = actIn,
                actualOut = actOut,
                statusType = status,
                isEmpty = dayEmpty,
                infoText = infoStr,
                reservedMinutes = reserved,
                actualMinutes = actMin,
                primaryChildId = MOCK_CHILD_ID,
                childEntries = listOf(
                    ChildDayEntry(
                        childId = MOCK_CHILD_ID,
                        careStart = start,
                        careEnd = end,
                        actualIn = actIn,
                        actualOut = actOut,
                        statusType = status,
                        infoText = infoStr,
                        reservedMinutes = reserved,
                        actualMinutes = actMin,
                        isEmpty = dayEmpty
                    )
                )
            )
        }
    }

    fun applyReservationSpecs(
        days: List<CalendarDay>,
        specs: List<ReservationSpec>,
        preserveExistingCareTime: Boolean = false
    ): List<CalendarDay> = DemoDataProvider.applyReservationSpecs(days, specs, preserveExistingCareTime)

    fun mockCentreInfo(): CentreInfo = CentreInfo(
        centreName = "Testipäiväkoti",
        centreAddress = "Testitie 1, 00100 Testilä",
        centrePhone = "040 000 0002",
        managerName = "Testi Johtaja",
        managerPhone = "040 000 0003",
        openType = "Päivähoito (testilapsi)",
        openTimes = "MA–PE 06:30 – 17:00",
        groups = listOf(
            GroupInfo(
                groupName = "Nuppuset (testi)",
                groupPhone = "040 000 0004",
                openTimes = listOf("MA–PE 06:30 – 17:00"),
                children = listOf(
                    ChildPlacementSummary(
                        childId = MOCK_CHILD_ID,
                        childName = "Malli, Aino Testi",
                        start = "01.08.2025",
                        end = ""
                    )
                )
            )
        )
    )

    fun deleteDay(days: List<CalendarDay>, dateIso: String): List<CalendarDay> =
        DemoDataProvider.deleteDay(days, dateIso)

    fun mockProfileInfo(): ChildProfileInfo = ChildProfileInfo(
        childId = MOCK_CHILD_ID,
        allergy = "Testilapsi – paikallinen tieto (ei synkronoidu DaisyFamilyyn)",
        phones = emptyList(),
        guardians = listOf(
            GuardianContactInfo(
                personId = "__kaunokki_mock_g1__",
                name = "Testi, Huoltaja (paikallinen)",
                phone = "040 000 0000",
                email = "testi@esimerkki.fi",
                address = "Testikuja 1"
            )
        ),
        backupPersons = listOf(
            BackupPersonInfo(
                id = "__kaunokki_mock_bp1__",
                firstName = "Testi",
                lastName = "Varahakija",
                phone = "040 000 0001"
            )
        )
    )

    fun mockGrowthFolders(): List<GrowthFolderItem> = listOf(
        GrowthFolderItem(
            id = "__kaunokki_mock_gf1__",
            name = "Testikansio (kuvitteellinen lapsi)",
            description = "Paikallinen testikansio monilapsivalitsimen kokeiluun",
            saved = "${LocalDate.now().minusDays(7)}T10:00:00",
            thumbnailBase64 = null,
            thumbnailUrl = null,
            folderType = "IMAGEFOLDER"
        )
    )

    fun mockCombinedPlan(): CombinedPlanInfo = CombinedPlanInfo(
        planId = "__kaunokki_mock_plan__",
        childName = "Malli, Aino Testi",
        childBirthDate = "01.05.2023",
        centreName = "Testipäiväkoti",
        groupName = "Nuppuset (testi)",
        guardians = listOf("Paikallinen testihuoltaja"),
        teachers = listOf("Testiopettaja"),
        otherPersonnel = "",
        groupObjectives = "Tämä on kuvitteellisen testilapsen paikallinen VASU-näkymä.",
        groupValues = "Ei lähetetä tai tallenneta DaisyFamilyyn.",
        prepSectionTitle = "Testihavainnot",
        prepModified = TimeFormatHelper.formatApiDate(LocalDate.now()),
        discussionSectionTitle = "Keskustelu",
        discussionModified = "",
        learningAreas = emptyList(),
        discussionObjectives = emptyList(),
        discussionOtherItems = emptyList()
    )
}
