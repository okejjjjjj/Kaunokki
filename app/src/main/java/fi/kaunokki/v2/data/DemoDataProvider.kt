package fi.kaunokki.v2.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale

object DemoDataProvider {

    const val DEMO_CHILD_1_ID = "demo_child_onni"
    const val DEMO_CHILD_2_ID = "demo_child_elsa"
    const val DEMO_CHILD_3_ID = "demo_child_aino"

    const val DEMO_SAMPLE_PDF_BASE64 =
        "JVBERi0xLjQKMSAwIG9iago8PCAvVHlwZSAvQ2F0YWxvZyAvUGFnZXMgMiAwIFIgPj4KZW5kb2Jq" +
        "CjIgMCBvYmoKPDwgL1R5cGUgL1BhZ2VzIC9LaWRzIFszIDAgUl0gL0NvdW50IDEgPj4KZW5kb2Jq" +
        "CjMgMCBvYmoKPDwgL1R5cGUgL1BhZ2UgL1BhcmVudCAyIDAgUiAvTWVkaWFCb3ggWzAgMCAzMDAg" +
        "MTQ0XSAvQ29udGVudHMgNCAwIFIgL1Jlc291cmNlcyA8PCAvRm9udCA8PCAvRjEgNSAwIFIgPj4g" +
        "Pj4gPj4KZW5kb2JqCjQgMCBvYmoKPDwgL0xlbmd0aCA1NCA+PgpzdHJlYW0KQlQgL0YxIDE2IFRm" +
        "IDI0IDkwIFRkIChLYXVub2traSBEZW1vLUxpaXRlIFBERikgVGogRVQKZW5kc3RyZWFtCmVuZG9i" +
        "ago1IDAgb2JqCjw8IC9UeXBlIC9Gb250IC9TdWJ0eXBlIC9UeXBlMSAvQmFzZUZvbnQgL0hlbHZl" +
        "dGljYSA+PgplbmRvYmoKeHJlZgowIDYKMDAwMDAwMDAwMCA2NTUzNSBmIAowMDAwMDAwMDA5IDAw" +
        "MDAwIG4gCjAwMDAwMDAwNTggMDAwMDAgbiAKMDAwMDAwMDExNSAwMDAwMCBuIAowMDAwMDAwMjQ2" +
        "IDAwMDAwIG4gCjAwMDAwMDAzNTAgMDAwMDAgbiAKdHJhaWxlcgo8PCAvU2l6ZSA2IC9Sb290IDEg" +
        "MCBSID4+CnN0YXJ0eHJlZgo0MjAKJSVFT0YK"

    data class DemoDataset(
        val children: List<ChildInfo>,
        val daysByChild: Map<String, List<CalendarDay>>,
        val shortestLockTime: String,
        val bulletins: List<BulletinItem>,
        val messageThreads: List<MessageThreadSummary>,
        val threadDetails: Map<String, MessageThreadDetail>,
        val messageRecipients: List<ChildMessageRecipients>,
        val centres: List<CentreInfo>,
        val profilesByChild: Map<String, ChildProfileInfo>,
        val discussions: List<DiscussionChildInfo>,
        val growthFoldersByChild: Map<String, List<GrowthFolderItem>>,
        val plansByChild: Map<String, CombinedPlanInfo>,
        val permissions: PermissionsBundle
    )

    fun createInitialDataset(today: LocalDate = LocalDate.now()): DemoDataset {
        val child1 = ChildInfo(
            id = DEMO_CHILD_1_ID,
            name = "Mallinen, Onni Oskari",
            firstName = "Onni",
            placements = listOf(
                ChildPlacement(
                    placementId = "demo_pl_1",
                    centre = "Aurinkolan päiväkoti",
                    centreId = "demo_c_1",
                    group = "Tähdet",
                    groupId = "demo_g_1",
                    openTimes = "MA-SU 00:00 - 23:59",
                    isRoundTheClock = true,
                    checked = true
                )
            ),
            combinedPlanId = "demo_plan_1",
            vasuId = "demo_vasu_1"
        )
        val child2 = ChildInfo(
            id = DEMO_CHILD_2_ID,
            name = "Mallinen, Elsa Emilia",
            firstName = "Elsa",
            placements = listOf(
                ChildPlacement(
                    placementId = "demo_pl_2",
                    centre = "Aurinkolan päiväkoti",
                    centreId = "demo_c_1",
                    group = "Pilvet",
                    groupId = "demo_g_2",
                    openTimes = "MA-PE 06:30 - 17:00",
                    isRoundTheClock = false,
                    checked = true
                )
            ),
            combinedPlanId = "demo_plan_2",
            vasuId = "demo_vasu_2"
        )
        val child3 = ChildInfo(
            id = DEMO_CHILD_3_ID,
            name = "Mallinen, Aino Aurora",
            firstName = "Aino",
            placements = listOf(
                ChildPlacement(
                    placementId = "demo_pl_3",
                    centre = "Aurinkolan päiväkoti",
                    centreId = "demo_c_1",
                    group = "Sateenkaari",
                    groupId = "demo_g_3",
                    openTimes = "MA-PE 07:00 - 17:00",
                    isRoundTheClock = false,
                    checked = true
                )
            ),
            combinedPlanId = "demo_plan_3",
            vasuId = "demo_vasu_3"
        )

        val nextSunday = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
        val lockEnd = nextSunday.plusDays(7)
        val lockWindowEnd = lockEnd.plusDays(7)
        val shortestLockIso = "${lockEnd}T23:59:00+02:00"

        val firstOfCurrentMonth = today.withDayOfMonth(1)
        val endOfNextMonth = today.plusMonths(1).let { it.withDayOfMonth(it.lengthOfMonth()) }
        val startDate = minOf(today.minusDays(14), firstOfCurrentMonth).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val endDate = maxOf(today.plusDays(35), endOfNextMonth).with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))

        fun buildDaysForChild(child: ChildInfo): List<CalendarDay> {
            val isRtc = child.activePlacement?.isRoundTheClock == true
            val isChild3 = child.id == DEMO_CHILD_3_ID
            val list = mutableListOf<CalendarDay>()
            var d = startDate
            while (!d.isAfter(endDate)) {
                val iso = d.toString()
                val wk = d.get(WeekFields.ISO.weekOfWeekBasedYear())
                val isWeekend = d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY
                val isLocked = !d.isAfter(lockEnd)
                val inLockWindow = !d.isAfter(lockWindowEnd)

                var careStart: String? = null
                var careEnd: String? = null
                var actualIn: String? = null
                var actualOut: String? = null
                var statusType: String? = null
                var reservedMin = 0
                var actualMin = 0

                if (d.isBefore(today)) {
                    if (!isWeekend) {
                        careStart = when {
                            isRtc -> "07:00"
                            isChild3 -> "08:30"
                            else -> "08:00"
                        }
                        careEnd = when {
                            isRtc -> "15:15"
                            isChild3 -> "14:30"
                            else -> "15:30"
                        }
                        actualIn = when {
                            isRtc -> "07:04"
                            isChild3 -> "08:33"
                            else -> "08:02"
                        }
                        actualOut = when {
                            isRtc -> "15:10"
                            isChild3 -> "14:28"
                            else -> "15:25"
                        }
                        reservedMin = TimeFormatHelper.computeIntervalMinutes(careStart, careEnd)
                        actualMin = TimeFormatHelper.computeIntervalMinutes(actualIn, actualOut)
                    } else {
                        statusType = "A"
                    }
                } else if (isLocked) {
                    if (!isWeekend) {
                        careStart = when {
                            isRtc -> "06:45"
                            isChild3 -> "08:30"
                            else -> "08:00"
                        }
                        careEnd = when {
                            isRtc -> "14:30"
                            isChild3 -> "14:30"
                            else -> "15:30"
                        }
                        reservedMin = TimeFormatHelper.computeIntervalMinutes(careStart, careEnd)
                    } else {
                        statusType = "A"
                    }
                } else if (inLockWindow) {
                    when (d.dayOfWeek) {
                        DayOfWeek.MONDAY, DayOfWeek.TUESDAY -> {
                            careStart = when {
                                isRtc -> "09:30"
                                isChild3 -> "08:30"
                                else -> "08:15"
                            }
                            careEnd = when {
                                isRtc -> "15:30"
                                isChild3 -> "15:00"
                                else -> "15:45"
                            }
                            reservedMin = TimeFormatHelper.computeIntervalMinutes(careStart, careEnd)
                        }
                        DayOfWeek.WEDNESDAY -> {
                            if (isChild3) {
                                statusType = "A"
                            } else {
                                careStart = if (isRtc) "09:30" else "08:15"
                                careEnd = if (isRtc) "15:30" else "15:45"
                                reservedMin = TimeFormatHelper.computeIntervalMinutes(careStart, careEnd)
                            }
                        }
                        DayOfWeek.SATURDAY, DayOfWeek.SUNDAY -> {
                            if (!isRtc) statusType = "A"
                        }
                        else -> Unit
                    }
                }

                val hasData = careStart != null || statusType != null
                val dayEmpty = !isLocked && !d.isBefore(today) && !hasData
                val infoStr = if (hasData) "Varaus/Toteuma" else ""
                val dayIntervals = if (careStart != null && careEnd != null) {
                    listOf(CareTimeInterval(careStart, careEnd))
                } else emptyList()
                list.add(
                    CalendarDay(
                        dateIso = iso,
                        dateFi = TimeFormatHelper.formatApiDate(d),
                        weekdayShort = TimeFormatHelper.weekdayShort(d),
                        dayMonthShort = "${d.dayOfMonth}.${d.monthValue}.",
                        weekNumber = wk,
                        isWeekend = isWeekend,
                        isLocked = isLocked,
                        isNotSelectable = d.isBefore(today),
                        isEmpty = dayEmpty,
                        inLockWindow = inLockWindow,
                        holidayName = null,
                        infoText = infoStr,
                        careStart = careStart,
                        careEnd = careEnd,
                        actualIn = actualIn,
                        actualOut = actualOut,
                        statusType = statusType,
                        onVacation = false,
                        reservedMinutes = reservedMin,
                        actualMinutes = actualMin,
                        primaryChildId = child.id,
                        childEntries = listOf(
                            ChildDayEntry(
                                childId = child.id,
                                careStart = careStart,
                                careEnd = careEnd,
                                actualIn = actualIn,
                                actualOut = actualOut,
                                statusType = statusType,
                                infoText = infoStr,
                                reservedMinutes = reservedMin,
                                actualMinutes = actualMin,
                                isEmpty = dayEmpty,
                                careIntervals = dayIntervals
                            )
                        ),
                        careIntervals = dayIntervals
                    )
                )
                d = d.plusDays(1)
            }
            return list
        }

        val daysByChild = mapOf(
            child1.id to buildDaysForChild(child1),
            child2.id to buildDaysForChild(child2),
            child3.id to buildDaysForChild(child3)
        )

        val bulletins = listOf(
            BulletinItem(
                id = "demo_bul_1",
                title = "Viikko-ohjelma ja retkipäivä",
                content = "Tiistaina teemme metsäretken lähilaavulle klo 9.00. Pakatkaa mukaan säänmukaiset varusteet ja pieni juomapullo.\n\nTorstaina ryhmässä askarrellaan ja vietetään yhteinen lelupäivä.",
                dateIso = "${today.minusDays(1)}T08:30:00",
                startIso = "${today.minusDays(1)}T00:00:00",
                endIso = "${today.plusDays(6)}T00:00:00",
                recipientName = "Ryhmä Tähdet",
                attachmentCount = 0
            ),
            BulletinItem(
                id = "demo_bul_2",
                title = "Loma-ajan hoitoaikojen ilmoittaminen",
                content = "Muistattehan ilmoittaa tulevan lomaviikon hoitoajat ja vapaapäivät lukitusrajaan mennessä, jotta voimme suunnitella henkilöstömitoituksen.",
                dateIso = "${today.minusDays(4)}T11:15:00",
                startIso = "${today.minusDays(4)}T00:00:00",
                endIso = "${today.plusDays(14)}T00:00:00",
                recipientName = "Aurinkolan päiväkoti",
                attachmentCount = 2
            )
        )

        val attPdf = MessageAttachment(
            id = "demo_att_pdf",
            fileName = "Retkiohje_demo.pdf",
            fileType = "application/pdf"
        )
        val threads = listOf(
            MessageThreadSummary(
                threadId = "demo_t1",
                title = "Tervetuloa kevätkaudelle & retkiohje",
                preview = "Hei! Liitteenä kevään retkiohje ja varustelista. Kysykää rohkeasti jos jokin mietityttää.",
                senderName = "Sari Opettaja",
                newestSaved = "${today.minusDays(1)}T09:15:00",
                messageCount = 1,
                unreadCount = 1,
                attachmentCount = 1
            ),
            MessageThreadSummary(
                threadId = "demo_t2",
                title = "Varavaatteet lokerossa",
                preview = "Kurahanskat jäivät kuivauskaappiin, nostettiin ne takaisin omaan naulakkoon.",
                senderName = "Mikko Hoitaja",
                newestSaved = "${today.minusDays(5)}T14:40:00",
                messageCount = 2,
                unreadCount = 0,
                attachmentCount = 0
            )
        )

        val threadDetails = mapOf(
            "demo_t1" to MessageThreadDetail(
                threadId = "demo_t1",
                denyReply = false,
                massThread = true,
                participants = listOf("Sari Opettaja"),
                messages = listOf(
                    MessageItem(
                        id = "demo_m1",
                        threadId = "demo_t1",
                        senderName = "Sari Opettaja",
                        title = "Tervetuloa kevätkaudelle & retkiohje",
                        content = "Hei!\n\nLiitteenä kevään retkiohje ja varustelista. Voit avata PDF-liitteen suoraan alta napauttamalla.\n\nTerveisin Tähdet-ryhmän tiimi",
                        saved = "${today.minusDays(1)}T09:15:00",
                        isOutgoing = false,
                        denyReply = false,
                        attachments = listOf(attPdf)
                    )
                )
            ),
            "demo_t2" to MessageThreadDetail(
                threadId = "demo_t2",
                denyReply = false,
                massThread = false,
                participants = listOf("Mikko Hoitaja", "Demo Huoltaja"),
                messages = listOf(
                    MessageItem(
                        id = "demo_m2a",
                        threadId = "demo_t2",
                        senderName = "Mikko Hoitaja",
                        title = "Varavaatteet lokerossa",
                        content = "Hei, kurahanskat jäivät kuivauskaappiin ja nostettiin ne nyt omaan lokeroon.",
                        saved = "${today.minusDays(5)}T14:20:00",
                        isOutgoing = false,
                        denyReply = false,
                        attachments = emptyList()
                    ),
                    MessageItem(
                        id = "demo_m2b",
                        threadId = "demo_t2",
                        senderName = "Demo Huoltaja",
                        title = "",
                        content = "Kiitos tiedosta, napataan mukaan kotiin lähtiessä!",
                        saved = "${today.minusDays(5)}T14:40:00",
                        isOutgoing = true,
                        denyReply = false,
                        attachments = emptyList()
                    )
                )
            )
        )

        val centres = listOf(
            CentreInfo(
                centreName = "Aurinkolan päiväkoti",
                centreAddress = "Esimerkkitie 12, 00100 Esimerkkilä",
                centrePhone = "040 123 4567",
                managerName = "Laura Johtaja",
                managerPhone = "040 123 4500",
                openType = "Vuorohoito",
                openTimes = "MA–SU 00:00 – 23:59",
                groups = listOf(
                    GroupInfo(
                        groupName = "Tähdet",
                        groupPhone = "040 123 4568",
                        openTimes = listOf("MA–SU 00:00–23:59"),
                        children = listOf(ChildPlacementSummary(child1.id, child1.name, "01.08.2025", ""))
                    ),
                    GroupInfo(
                        groupName = "Pilvet",
                        groupPhone = "040 123 4569",
                        openTimes = listOf("MA–PE 06:30–17:00"),
                        children = listOf(ChildPlacementSummary(child2.id, child2.name, "01.08.2025", ""))
                    ),
                    GroupInfo(
                        groupName = "Sateenkaari",
                        groupPhone = "040 123 4570",
                        openTimes = listOf("MA–PE 07:00–17:00"),
                        children = listOf(ChildPlacementSummary(child3.id, child3.name, "01.08.2025", ""))
                    )
                )
            )
        )

        val guardians = listOf(
            GuardianContactInfo(
                personId = "demo_g1",
                name = "Mallinen, Demo Huoltaja",
                phone = "040 555 1234",
                email = "demo.huoltaja@esimerkki.fi",
                streetAddress = "Koivukuja 4",
                postalCode = "00100",
                city = "Esimerkkilä",
                address = "Koivukuja 4, 00100 Esimerkkilä"
            )
        )
        val backups = listOf(
            BackupPersonInfo(
                id = "demo_bp1",
                firstName = "Mummi",
                lastName = "Mallinen",
                phone = "040 555 9876"
            )
        )
        val profiles = mapOf(
            child1.id to ChildProfileInfo(child1.id, "Ei allergioita", listOf("040 555 1234"), guardians, backups),
            child2.id to ChildProfileInfo(child2.id, "Laktoositon ruokavalio", listOf("040 555 1234"), guardians, backups),
            child3.id to ChildProfileInfo(child3.id, "Pähkinäallergia", listOf("040 555 1234"), guardians, backups)
        )

        val discussions = listOf(
            DiscussionChildInfo(
                childId = child1.id,
                childName = child1.name,
                bookableTimesAvailable = true,
                bookedTimesInFuture = 0,
                discussionsSummary = listOf("Kevään VASU-keskustelu avoinna varattavaksi")
            ),
            DiscussionChildInfo(
                childId = child2.id,
                childName = child2.name,
                bookableTimesAvailable = false,
                bookedTimesInFuture = 1,
                discussionsSummary = listOf("${TimeFormatHelper.formatApiDate(today.plusDays(12))} 14:30 · Kevään VASU-keskustelu")
            ),
            DiscussionChildInfo(
                childId = child3.id,
                childName = child3.name,
                bookableTimesAvailable = false,
                bookedTimesInFuture = 0,
                discussionsSummary = listOf("Syksyn aloituskeskustelu pidetty")
            )
        )

        val growth = mapOf(
            child1.id to listOf(
                GrowthFolderItem("demo_gf_1", "Syksyn metsäretket", "Kuvia ja havaintoja luontoretkiltä", "${today.minusDays(20)}T12:00:00", null, null, "IMAGEFOLDER")
            ),
            child2.id to listOf(
                GrowthFolderItem("demo_gf_2", "Kevään taideprojekti", "Vesivärimaalauksia ja savitöitä", "${today.minusDays(10)}T10:00:00", null, null, "IMAGEFOLDER")
            ),
            child3.id to listOf(
                GrowthFolderItem("demo_gf_3", "Pihaleikit ja lauluhetket", "Sateenkaari-ryhmän arkea ja musiikkihetkiä", "${today.minusDays(6)}T09:30:00", null, null, "IMAGEFOLDER")
            )
        )

        val plans = mapOf(
            child1.id to CombinedPlanInfo(
                planId = "demo_plan_1",
                childName = child1.name,
                childBirthDate = "15.04.2023",
                centreName = "Aurinkolan päiväkoti",
                groupName = "Tähdet",
                guardians = listOf("Demo Huoltaja"),
                teachers = listOf("Sari Opettaja"),
                otherPersonnel = "Mikko Hoitaja",
                groupObjectives = "Arjen kiireettömyys, turvallinen vuorovaikutus ja leikkirauha.",
                groupValues = "Lapsen osallisuus, yhdenvertaisuus ja ilo oppimisesta.",
                prepSectionTitle = "Valmistavat havainnot",
                prepModified = TimeFormatHelper.formatApiDate(today.minusDays(30)),
                discussionSectionTitle = "VASU-keskustelu",
                discussionModified = TimeFormatHelper.formatApiDate(today.minusDays(25)),
                learningAreas = listOf(
                    PlanTextBlock(
                        title = "Vahvuudet ja mielenkiinnon kohteet",
                        subtitle = "Leikki ja arki",
                        text = "Huoltaja: Pitää erityisesti rakenteluleikeistä, ulkoilusta ja musiikista.\n\nHenkilökunta: Osallistuu innokkaasti lauluhetkiin ja tutkii ympäristöä uteliaasti.",
                        saved = TimeFormatHelper.formatApiDate(today.minusDays(25))
                    )
                ),
                discussionObjectives = listOf(
                    PlanTextBlock("Tavoitteet toimintakaudelle", "", "Tuetaan omatoimisuutta pukemisessa ja kaveritaitoja pienryhmäleikeissä.", TimeFormatHelper.formatApiDate(today.minusDays(25)))
                ),
                discussionOtherItems = emptyList()
            ),
            child2.id to CombinedPlanInfo(
                planId = "demo_plan_2",
                childName = child2.name,
                childBirthDate = "03.03.2022",
                centreName = "Aurinkolan päiväkoti",
                groupName = "Pilvet",
                guardians = listOf("Demo Huoltaja"),
                teachers = listOf("Sari Opettaja"),
                otherPersonnel = "",
                groupObjectives = "Kaveritaidot, omatoimisuus ja monipuolinen ilmaisu.",
                groupValues = "Uteliaisuus, myötätunto ja yhdessä tekeminen.",
                prepSectionTitle = "Valmistavat havainnot",
                prepModified = TimeFormatHelper.formatApiDate(today.minusDays(28)),
                discussionSectionTitle = "VASU-keskustelu",
                discussionModified = TimeFormatHelper.formatApiDate(today.minusDays(22)),
                learningAreas = listOf(
                    PlanTextBlock(
                        title = "Ilmaisun monet muodot",
                        subtitle = "Kädentaidot",
                        text = "Huoltaja: Tykkää piirtää ja kuunnella satuja.\n\nHenkilökunta: Keskittyy pitkäjänteisesti askarteluun ja kertoo tarinoita kuvistaan.",
                        saved = TimeFormatHelper.formatApiDate(today.minusDays(22))
                    )
                ),
                discussionObjectives = emptyList(),
                discussionOtherItems = emptyList()
            ),
            child3.id to CombinedPlanInfo(
                planId = "demo_plan_3",
                childName = child3.name,
                childBirthDate = "22.08.2024",
                centreName = "Aurinkolan päiväkoti",
                groupName = "Sateenkaari",
                guardians = listOf("Demo Huoltaja"),
                teachers = listOf("Sari Opettaja"),
                otherPersonnel = "Mikko Hoitaja",
                groupObjectives = "Turvallinen arki, syli, loruttelu ja liikkumisen ilo.",
                groupValues = "Lämpö, kiireettömyys ja yksilöllinen rytmi.",
                prepSectionTitle = "Valmistavat havainnot",
                prepModified = TimeFormatHelper.formatApiDate(today.minusDays(18)),
                discussionSectionTitle = "VASU-keskustelu",
                discussionModified = TimeFormatHelper.formatApiDate(today.minusDays(14)),
                learningAreas = listOf(
                    PlanTextBlock(
                        title = "Kasvan, liikun ja kehityn",
                        subtitle = "Arjen taidot",
                        text = "Huoltaja: Iloinen ja utelias tutkija, nauttii musiikista ja kirjojen katselusta.\n\nHenkilökunta: Sopeutunut ryhmään hienosti ja osallistuu innokkaasti laulutuokioihin.",
                        saved = TimeFormatHelper.formatApiDate(today.minusDays(14))
                    )
                ),
                discussionObjectives = emptyList(),
                discussionOtherItems = emptyList()
            )
        )

        val permissions = PermissionsBundle(
            parentQuestions = listOf(
                PermissionQuestion("demo_pq1", "Sallin päiväkodin lähettää sähköpostitiedotteita", true, 1)
            ),
            childSections = listOf(
                ChildPermissionsSection(
                    childId = child1.id,
                    childName = child1.displayName,
                    questions = listOf(
                        PermissionQuestion("demo_cq1", "Lapsi saa osallistua lähiympäristön retkille", true, 1, child1.id),
                        PermissionQuestion("demo_cq2", "Lapsesta otettuja kuvia saa jakaa ryhmän kasvunkansiossa", null, 2, child1.id)
                    )
                ),
                ChildPermissionsSection(
                    childId = child2.id,
                    childName = child2.displayName,
                    questions = listOf(
                        PermissionQuestion("demo_cq3", "Lapsi saa osallistua lähiympäristön retkille", true, 1, child2.id)
                    )
                ),
                ChildPermissionsSection(
                    childId = child3.id,
                    childName = child3.displayName,
                    questions = listOf(
                        PermissionQuestion("demo_cq4", "Lapsi saa osallistua lähiympäristön retkille", true, 1, child3.id)
                    )
                )
            ),
            announcementText = "Demotilan esimerkkiluvat. Muutokset oikeassa tilissä tehdään DaisyFamilyssä."
        )

        val demoRecipients = listOf(
            ChildMessageRecipients(
                childId = child1.id,
                childName = child1.name,
                recipients = listOf(
                    MessageRecipient("demo_g_1", "group", "Tähdet (ryhmä)"),
                    MessageRecipient("demo_staff_1", "person", "Sari Opettaja"),
                    MessageRecipient("demo_staff_2", "person", "Mikko Hoitaja"),
                    MessageRecipient("demo_c_1", "centre", "Aurinkolan päiväkoti")
                )
            ),
            ChildMessageRecipients(
                childId = child2.id,
                childName = child2.name,
                recipients = listOf(
                    MessageRecipient("demo_g_2", "group", "Pilvet (ryhmä)"),
                    MessageRecipient("demo_staff_1", "person", "Sari Opettaja")
                )
            ),
            ChildMessageRecipients(
                childId = child3.id,
                childName = child3.name,
                recipients = listOf(
                    MessageRecipient("demo_g_3", "group", "Sateenkaari (ryhmä)"),
                    MessageRecipient("demo_staff_2", "person", "Mikko Hoitaja")
                )
            )
        )

        return DemoDataset(
            children = listOf(child1, child2, child3),
            daysByChild = daysByChild,
            shortestLockTime = shortestLockIso,
            bulletins = bulletins,
            messageThreads = threads,
            threadDetails = threadDetails,
            messageRecipients = demoRecipients,
            centres = centres,
            profilesByChild = profiles,
            discussions = discussions,
            growthFoldersByChild = growth,
            plansByChild = plans,
            permissions = permissions
        )
    }

    fun applyReservationSpecs(
        days: List<CalendarDay>,
        specs: List<ReservationSpec>,
        preserveExistingCareTime: Boolean = false
    ): List<CalendarDay> {
        val byDateFi = specs.groupBy { it.dateFi }
        return days.map { d ->
            val daySpecs = byDateFi[d.dateFi] ?: return@map d
            val careSpecs = daySpecs.filter { it.type.equals("I", ignoreCase = true) }
            val lastStatusSpec = daySpecs.lastOrNull { !it.type.equals("I", ignoreCase = true) }
            val updated = when {
                careSpecs.isNotEmpty() -> {
                    val intervals = careSpecs.map { sp ->
                        val endNorm = if (sp.endTime == "00:00") TimeFormatHelper.DAY_END_API_TIME else sp.endTime
                        CareTimeInterval(sp.startTime, endNorm)
                    }.distinct().sortedWith(
                        compareBy<CareTimeInterval> { TimeFormatHelper.timeToMinutes(it.start, allow2400 = false) ?: 0 }
                            .thenBy { TimeFormatHelper.endTimeToMinutes(it.start, it.end) ?: 0 }
                    )
                    d.copy(
                        careStart = intervals.firstOrNull()?.start,
                        careEnd = intervals.firstOrNull()?.end,
                        careIntervals = intervals,
                        statusType = null,
                        isEmpty = false,
                        infoText = "Varaus/Toteuma",
                        reservedMinutes = intervals.sumOf { it.durationMinutes }
                    )
                }
                lastStatusSpec?.type.equals("A", ignoreCase = true) -> if (preserveExistingCareTime || !d.canEdit) {
                    d.copy(
                        statusType = "A",
                        isEmpty = false,
                        infoText = "Poissa"
                    )
                } else {
                    d.copy(
                        careStart = null,
                        careEnd = null,
                        careIntervals = emptyList(),
                        statusType = "A",
                        isEmpty = false,
                        infoText = "Poissa",
                        reservedMinutes = 0
                    )
                }
                lastStatusSpec?.type.equals("S", ignoreCase = true) -> d.copy(
                    statusType = "S",
                    isEmpty = false,
                    infoText = "Sairas"
                )
                else -> d
            }
            val cid = updated.primaryChildId.orEmpty()
            if (cid.isNotBlank()) {
                updated.copy(
                    childEntries = listOf(
                        ChildDayEntry(
                            childId = cid,
                            careStart = updated.careStart,
                            careEnd = updated.careEnd,
                            actualIn = updated.actualIn,
                            actualOut = updated.actualOut,
                            statusType = updated.statusType,
                            infoText = updated.infoText,
                            reservedMinutes = updated.reservedMinutes,
                            actualMinutes = updated.actualMinutes,
                            isEmpty = updated.isEmpty,
                            careIntervals = updated.careIntervals
                        )
                    )
                )
            } else {
                updated
            }
        }
    }

    fun mergeDaysForAllChildren(
        children: List<ChildInfo>,
        daysByChild: Map<String, List<CalendarDay>>
    ): List<CalendarDay> {
        val orderedIds = children.map { it.id }
        val byIso = linkedMapOf<String, MutableList<Pair<String, CalendarDay>>>()
        orderedIds.forEach { cid ->
            daysByChild[cid].orEmpty().forEach { day ->
                byIso.getOrPut(day.dateIso) { mutableListOf() }.add(cid to day)
            }
        }
        return byIso.entries
            .sortedBy { it.key }
            .mapNotNull { (_, pairs) ->
                val base = pairs.firstOrNull()?.second ?: return@mapNotNull null
                val entries = pairs.map { (cid, d) ->
                    d.childEntries.firstOrNull { it.childId == cid } ?: ChildDayEntry(
                        childId = cid,
                        careStart = d.careStart,
                        careEnd = d.careEnd,
                        actualIn = d.actualIn,
                        actualOut = d.actualOut,
                        statusType = d.statusType,
                        infoText = d.infoText,
                        reservedMinutes = d.reservedMinutes,
                        actualMinutes = d.actualMinutes,
                        isEmpty = d.isEmpty,
                        careIntervals = d.effectiveCareIntervals
                    )
                }
                val primary = entries.firstOrNull { it.hasCareTime || it.isSick || it.isAbsent || it.isCompDay }
                    ?: entries.firstOrNull()
                base.copy(
                    careStart = primary?.careStart,
                    careEnd = primary?.careEnd,
                    actualIn = primary?.actualIn,
                    actualOut = primary?.actualOut,
                    statusType = primary?.statusType,
                    infoText = primary?.infoText ?: base.infoText,
                    reservedMinutes = primary?.reservedMinutes ?: 0,
                    actualMinutes = primary?.actualMinutes ?: 0,
                    isEmpty = base.canEdit && entries.any { it.isEmpty },
                    primaryChildId = primary?.childId ?: base.primaryChildId,
                    childEntries = entries,
                    careIntervals = primary?.effectiveCareIntervals.orEmpty()
                )
            }
    }

    fun deleteDay(days: List<CalendarDay>, dateIso: String): List<CalendarDay> {
        return days.map { d ->
            if (d.dateIso != dateIso) d
            else {
                val cleared = d.copy(
                    careStart = null,
                    careEnd = null,
                    careIntervals = emptyList(),
                    statusType = null,
                    isEmpty = d.canEdit,
                    infoText = "",
                    reservedMinutes = 0
                )
                val cid = cleared.primaryChildId.orEmpty()
                if (cid.isNotBlank()) {
                    cleared.copy(
                        childEntries = listOf(
                            ChildDayEntry(
                                childId = cid,
                                actualIn = cleared.actualIn,
                                actualOut = cleared.actualOut,
                                actualMinutes = cleared.actualMinutes,
                                isEmpty = cleared.isEmpty
                            )
                        )
                    )
                } else cleared
            }
        }
    }

    fun buildDemoServerSummariesByChild(
        ds: DemoDataset,
        monthKey: String
    ): Map<String, ServerMonthSummary> {
        val out = linkedMapOf<String, ServerMonthSummary>()
        ds.children.forEach { child ->
            val childDays = ds.daysByChild[child.id].orEmpty()
            out[child.id] = buildDemoServerSummary(childDays, monthKey, child.id)
        }
        return out
    }

    fun buildDemoServerSummary(
        days: List<CalendarDay>,
        monthKey: String,
        childId: String
    ): ServerMonthSummary {
        val usedMins = days
            .filter { it.dateIso.startsWith(monthKey) }
            .sumOf { if (it.actualMinutes > 0) it.actualMinutes else it.reservedMinutes }
        val limitHours = 110
        val h = usedMins / 60
        val m = usedMins % 60
        val spentLabel = if (m == 0) "$h t" else "$h t $m min"
        return ServerMonthSummary(
            yearMonthKey = monthKey,
            childId = childId,
            serviceNeedType = "Tuntiperusteinen (Demo)",
            paymentCategory = "85–110 h/kk",
            spentLabel = spentLabel,
            spentMinutes = usedMins,
            maxLimitMinutes = limitHours * 60,
            maxLimitHours = limitHours,
            freeHoursLabel = "",
            isOverBookingWarning = usedMins > limitHours * 60,
            isHourBased = true
        )
    }

    fun createDemoMealMenuBundle(
        today: LocalDate = LocalDate.now(),
        optionId: String = "demo_vuorohoito"
    ): MealMenuBundle {
        val isEn = Locale.getDefault().language.equals("en", ignoreCase = true)
        val start = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val includeDinner = optionId == "demo_vuorohoito"
        val lunchCycle = if (isEn) listOf(
            listOf(MealDish("Root vegetable & minced beef soup", listOf("L", "G", "M")), MealDish("Oat roll", listOf("L", "M"))),
            listOf(MealDish("Chicken coconut sauce", listOf("L", "G", "M")), MealDish("Wholegrain oats", listOf("L", "G", "M")), MealDish("Cabbage & blackcurrant salad", listOf("L", "G", "M"))),
            listOf(MealDish("Spinach pancakes", listOf("L")), MealDish("Mashed potatoes", listOf("L", "G")), MealDish("Lingonberry jam", listOf("L", "G", "M"))),
            listOf(MealDish("Salmon balls", listOf("L", "G", "M")), MealDish("Boiled potatoes", listOf("L", "G", "M")), MealDish("Herb sour cream sauce", listOf("L", "G"))),
            listOf(MealDish("Macaroni casserole", listOf("L")), MealDish("Grated carrot", listOf("L", "G", "M"))),
            listOf(MealDish("Lemon baked fish", listOf("L", "G")), MealDish("Mashed potatoes", listOf("L", "G")), MealDish("Fresh cucumber", listOf("L", "G", "M"))),
            listOf(MealDish("Chicken potato bake", listOf("L", "G")), MealDish("Tomato & lettuce salad", listOf("L", "G", "M")))
        ) else listOf(
            listOf(MealDish("Juures-jauhelihakeitto", listOf("L", "G", "M")), MealDish("Kaurasämpylä", listOf("L", "M"))),
            listOf(MealDish("Kana-kookoskastike", listOf("L", "G", "M")), MealDish("Täysjyväkaura", listOf("L", "G", "M")), MealDish("Kaali-mustaherukkasalaatti", listOf("L", "G", "M"))),
            listOf(MealDish("Pinaattiohukainen", listOf("L")), MealDish("Perunasose", listOf("L", "G")), MealDish("Puolukkahilloke", listOf("L", "G", "M"))),
            listOf(MealDish("Lohipyörykkä", listOf("L", "G", "M")), MealDish("Keitetyt perunat", listOf("L", "G", "M")), MealDish("Kermaviili-yrttikastike", listOf("L", "G"))),
            listOf(MealDish("Jauheliha-makaronilaatikko", listOf("L")), MealDish("Porkkanaraaste", listOf("L", "G", "M"))),
            listOf(MealDish("Sitruunainen uunikala", listOf("L", "G")), MealDish("Perunasose", listOf("L", "G")), MealDish("Tuorekurkku", listOf("L", "G", "M"))),
            listOf(MealDish("Broilerikiusaus", listOf("L", "G")), MealDish("Tomaatti-jääsalaatti", listOf("L", "G", "M")))
        )
        val snackCycle = if (isEn) listOf(
            listOf(MealDish("Mango-peach yogurt", listOf("L", "G")), MealDish("Bell pepper strips", listOf("L", "G", "M"))),
            listOf(MealDish("Rosehip-apple kissel", listOf("L", "G", "M")), MealDish("Rye bread", listOf("L", "M"))),
            listOf(MealDish("Berry smoothie", listOf("L", "G")), MealDish("Oat roll", listOf("L", "M"))),
            listOf(MealDish("Fruit salad", listOf("L", "G", "M")), MealDish("Sliced cucumber", listOf("L", "G", "M"))),
            listOf(MealDish("Puffed rice & berry soup", listOf("L", "M")), MealDish("Banana", listOf("L", "G", "M")))
        ) else listOf(
            listOf(MealDish("Mango-persikkajogurtti", listOf("L", "G")), MealDish("Paprikasuikale", listOf("L", "G", "M"))),
            listOf(MealDish("Ruusunmarja-omenakiisseli", listOf("L", "G", "M")), MealDish("Ruisleipä", listOf("L", "M"))),
            listOf(MealDish("Marjasmoothie", listOf("L", "G")), MealDish("Kaurasämpylä", listOf("L", "M"))),
            listOf(MealDish("Hedelmäsalaatti", listOf("L", "G", "M")), MealDish("Viipaloitu kurkku", listOf("L", "G", "M"))),
            listOf(MealDish("Riisimuro & marjakeitto", listOf("L", "M")), MealDish("Banaani", listOf("L", "G", "M")))
        )
        val days = linkedMapOf<String, DayMealMenu>()
        for (offset in 0L until 14L) {
            val d = start.plusDays(offset)
            val idx = offset.toInt()
            val meals = mutableListOf(
                MealSection(
                    title = if (isEn) "Breakfast" else "Aamupala",
                    dishes = listOf(
                        MealDish(
                            if (isEn) (if (idx % 2 == 0) "Oatmeal" else "Four-grain porridge")
                            else (if (idx % 2 == 0) "Kaurapuuro" else "Neljänviljanpuuro"),
                            listOf("L", "M")
                        ),
                        MealDish(if (isEn) "Berry puree" else "Marjasose", listOf("L", "G", "M")),
                        MealDish(if (isEn) "Fresh veggies" else "Tuorepala", listOf("L", "G", "M"))
                    )
                ),
                MealSection(title = if (isEn) "Lunch" else "Lounas", dishes = lunchCycle[idx % lunchCycle.size]),
                MealSection(title = if (isEn) "Snack" else "Välipala", dishes = snackCycle[idx % snackCycle.size])
            )
            if (includeDinner) {
                meals.add(
                    MealSection(
                        title = if (isEn) "Dinner" else "Päivällinen",
                        dishes = listOf(
                            MealDish(
                                if (isEn) (if (idx % 2 == 0) "Potato & sausage hash" else "Potato soup & cheese roll")
                                else (if (idx % 2 == 0) "Pyttipannu" else "Perunavelli & juustosämpylä"),
                                listOf("L", "G")
                            ),
                            MealDish(if (isEn) "Tomato slices" else "Tomaattiviipale", listOf("L", "G", "M"))
                        )
                    )
                )
            }
            days[d.toString()] = DayMealMenu(dateIso = d.toString(), meals = meals)
        }
        val opts = listOf(
            MealMenuOption("demo_paivakoti", if (isEn) "Daycare" else "Päiväkoti"),
            MealMenuOption("demo_vuorohoito", if (isEn) "Round-the-clock care" else "Vuorohoito")
        )
        val sel = opts.firstOrNull { it.id == optionId } ?: opts.last()
        return MealMenuBundle(
            provider = MealMenuProvider.AROMI,
            sourceUrl = "",
            kitchenName = if (isEn) "Demo Municipality Daycares" else "Demo-kunnan päiväkodit",
            selectedOptionId = sel.id,
            selectedOptionLabel = sel.label,
            availableOptions = opts,
            days = days,
            fetchedAtEpochMs = System.currentTimeMillis()
        )
    }

}
