package fi.kaunokki.v2.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import fi.kaunokki.v2.R

class KaunokkiCache(context: Context) {

    private val cacheDir: File by lazy {
        File(context.applicationContext.filesDir, "kaunokki2_cache").apply { mkdirs() }
    }

    private fun writeText(name: String, text: String) {
        synchronized(ioLock) {
            runCatching {
                val encrypted = KaunokkiCrypto.encryptBytes(text.toByteArray(Charsets.UTF_8)) ?: return
                val target = File(cacheDir, name)
                val tmp = File(cacheDir, "$name.tmp")
                tmp.writeBytes(encrypted)
                if (!tmp.renameTo(target)) {
                    target.writeBytes(encrypted)
                    tmp.delete()
                }
            }
        }
    }

    private fun readText(name: String): String? = synchronized(ioLock) {
        runCatching {
            val f = File(cacheDir, name)
            if (!f.exists()) return@runCatching null
            val decrypted = KaunokkiCrypto.decryptBytes(f.readBytes())
            if (decrypted == null) {
                f.delete()
                null
            } else {
                String(decrypted, Charsets.UTF_8)
            }
        }.getOrNull()
    }

    fun clearAll(includePublicPresets: Boolean = true) {
        synchronized(ioLock) {
            runCatching {
                cacheDir.listFiles()?.forEach { file ->
                    if (includePublicPresets || file.name != FILE_MEAL_PRESETS) {
                        file.delete()
                    }
                }
            }
        }
    }

    // --- CalendarBundle ---
    fun saveCalendar(bundle: CalendarBundle) {
        val root = JSONObject().apply {
            put("shortestLockTime", bundle.shortestLockTime)
            put("isRoundTheClock", bundle.isRoundTheClock)
            put("isOpenWeekend", bundle.isOpenWeekend)
            put("isOvertimeAnyChild", bundle.isOvertimeAnyChild)
            put("detectedMonthlyHourLimit", bundle.detectedMonthlyHourLimit)
            fun encodeServerSummary(sm: ServerMonthSummary): JSONObject = JSONObject().apply {
                put("yearMonthKey", sm.yearMonthKey)
                put("childId", sm.childId)
                put("serviceNeedType", sm.serviceNeedType)
                put("paymentCategory", sm.paymentCategory)
                put("spentLabel", sm.spentLabel)
                put("spentMinutes", sm.spentMinutes)
                put("maxLimitMinutes", sm.maxLimitMinutes)
                put("maxLimitHours", sm.maxLimitHours)
                put("freeHoursLabel", sm.freeHoursLabel)
                put("isOverBookingWarning", sm.isOverBookingWarning)
                put("isHourBased", sm.isHourBased)
            }
            bundle.serverMonthSummary?.let { sm ->
                put("serverMonthSummary", encodeServerSummary(sm))
            }
            if (bundle.serverMonthSummariesByChild.isNotEmpty()) {
                put("serverMonthSummariesByChild", JSONObject().apply {
                    bundle.serverMonthSummariesByChild.forEach { (cid, sm) ->
                        put(cid, encodeServerSummary(sm))
                    }
                })
            }

            put("children", JSONArray().apply {
                bundle.children.forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id)
                        put("name", c.name)
                        put("firstName", c.firstName)
                        put("combinedPlanId", c.combinedPlanId ?: JSONObject.NULL)
                        put("vasuId", c.vasuId ?: JSONObject.NULL)
                        put("photoUrl", c.photoUrl ?: JSONObject.NULL)
                        put("photoBase64", c.photoBase64 ?: JSONObject.NULL)
                        put("placements", JSONArray().apply {
                            c.placements.forEach { p ->
                                put(JSONObject().apply {
                                    put("placementId", p.placementId)
                                    put("centre", p.centre)
                                    put("centreId", p.centreId)
                                    put("group", p.group)
                                    put("groupId", p.groupId)
                                    put("openTimes", p.openTimes)
                                    put("isRoundTheClock", p.isRoundTheClock)
                                    put("isOpenWeekend", p.isOpenWeekend)
                                    put("checked", p.checked)
                                })
                            }
                        })
                    })
                }
            })

            put("days", JSONArray().apply {
                bundle.days.forEach { d ->
                    put(JSONObject().apply {
                        put("dateIso", d.dateIso)
                        put("dateFi", d.dateFi)
                        put("weekdayShort", d.weekdayShort)
                        put("dayMonthShort", d.dayMonthShort)
                        put("weekNumber", d.weekNumber)
                        put("isWeekend", d.isWeekend)
                        put("isLocked", d.isLocked)
                        put("isNotSelectable", d.isNotSelectable)
                        put("isEmpty", d.isEmpty)
                        put("inLockWindow", d.inLockWindow)
                        put("holidayName", d.holidayName ?: JSONObject.NULL)
                        put("infoText", d.infoText)
                        put("careStart", d.careStart ?: JSONObject.NULL)
                        put("careEnd", d.careEnd ?: JSONObject.NULL)
                        if (d.careIntervals.isNotEmpty()) {
                            put("careIntervals", encodeCareIntervals(d.careIntervals))
                        }
                        put("actualIn", d.actualIn ?: JSONObject.NULL)
                        put("actualOut", d.actualOut ?: JSONObject.NULL)
                        put("statusType", d.statusType ?: JSONObject.NULL)
                        put("onVacation", d.onVacation)
                        put("reservedMinutes", d.reservedMinutes)
                        put("actualMinutes", d.actualMinutes)
                        put("primaryChildId", d.primaryChildId ?: JSONObject.NULL)
                        put("childEntries", JSONArray().apply {
                            d.childEntries.forEach { ce ->
                                put(JSONObject().apply {
                                    put("childId", ce.childId)
                                    put("careStart", ce.careStart ?: JSONObject.NULL)
                                    put("careEnd", ce.careEnd ?: JSONObject.NULL)
                                    if (ce.careIntervals.isNotEmpty()) {
                                        put("careIntervals", encodeCareIntervals(ce.careIntervals))
                                    }
                                    put("actualIn", ce.actualIn ?: JSONObject.NULL)
                                    put("actualOut", ce.actualOut ?: JSONObject.NULL)
                                    put("statusType", ce.statusType ?: JSONObject.NULL)
                                    put("infoText", ce.infoText)
                                    put("reservedMinutes", ce.reservedMinutes)
                                    put("actualMinutes", ce.actualMinutes)
                                    put("isEmpty", ce.isEmpty)
                                })
                            }
                        })
                    })
                }
            })
        }
        writeText(FILE_CALENDAR, root.toString())
    }

    fun loadCalendar(): CalendarBundle? {
        val raw = readText(FILE_CALENDAR) ?: return null
        return runCatching {
            val root = JSONObject(raw)
            val children = mutableListOf<ChildInfo>()
            val cArr = root.optJSONArray("children") ?: JSONArray()
            for (i in 0 until cArr.length()) {
                val c = cArr.optJSONObject(i) ?: continue
                val pls = mutableListOf<ChildPlacement>()
                val pArr = c.optJSONArray("placements") ?: JSONArray()
                for (j in 0 until pArr.length()) {
                    val p = pArr.optJSONObject(j) ?: continue
                    val pIsRtc = p.optBoolean("isRoundTheClock", false)
                    pls.add(
                        ChildPlacement(
                            placementId = p.optString("placementId", ""),
                            centre = p.optString("centre", ""),
                            centreId = p.optString("centreId", ""),
                            group = p.optString("group", ""),
                            groupId = p.optString("groupId", ""),
                            openTimes = p.optString("openTimes", ""),
                            isRoundTheClock = pIsRtc,
                            checked = p.optBoolean("checked", false),
                            isOpenWeekend = p.optBoolean("isOpenWeekend", pIsRtc)
                        )
                    )
                }
                children.add(
                    ChildInfo(
                        id = c.optString("id", ""),
                        name = c.optString("name", ""),
                        firstName = c.optString("firstName", ""),
                        placements = pls,
                        combinedPlanId = c.optNullable("combinedPlanId"),
                        vasuId = c.optNullable("vasuId"),
                        photoUrl = c.optNullable("photoUrl"),
                        photoBase64 = c.optNullable("photoBase64")
                    )
                )
            }

            val days = mutableListOf<CalendarDay>()
            val dArr = root.optJSONArray("days") ?: JSONArray()
            for (i in 0 until dArr.length()) {
                val d = dArr.optJSONObject(i) ?: continue
                val ceList = mutableListOf<ChildDayEntry>()
                val ceArr = d.optJSONArray("childEntries")
                if (ceArr != null) {
                    for (ci in 0 until ceArr.length()) {
                        val ce = ceArr.optJSONObject(ci) ?: continue
                        val cid = ce.optString("childId", "")
                        if (cid.isBlank()) continue
                        ceList.add(
                            ChildDayEntry(
                                childId = cid,
                                careStart = ce.optNullable("careStart"),
                                careEnd = ce.optNullable("careEnd"),
                                actualIn = ce.optNullable("actualIn"),
                                actualOut = ce.optNullable("actualOut"),
                                statusType = ce.optNullable("statusType"),
                                infoText = ce.optString("infoText", ""),
                                reservedMinutes = ce.optInt("reservedMinutes", 0),
                                actualMinutes = ce.optInt("actualMinutes", 0),
                                isEmpty = ce.optBoolean("isEmpty", false),
                                careIntervals = decodeCareIntervals(ce.optJSONArray("careIntervals"))
                            )
                        )
                    }
                }
                days.add(
                    CalendarDay(
                        dateIso = d.optString("dateIso", ""),
                        dateFi = d.optString("dateFi", ""),
                        weekdayShort = d.optString("weekdayShort", ""),
                        dayMonthShort = d.optString("dayMonthShort", ""),
                        weekNumber = d.optInt("weekNumber", 0),
                        isWeekend = d.optBoolean("isWeekend", false),
                        isLocked = d.optBoolean("isLocked", false),
                        isNotSelectable = d.optBoolean("isNotSelectable", false),
                        isEmpty = d.optBoolean("isEmpty", false),
                        inLockWindow = d.optBoolean("inLockWindow", false),
                        holidayName = d.optNullable("holidayName"),
                        infoText = d.optString("infoText", ""),
                        careStart = d.optNullable("careStart"),
                        careEnd = d.optNullable("careEnd"),
                        actualIn = d.optNullable("actualIn"),
                        actualOut = d.optNullable("actualOut"),
                        statusType = d.optNullable("statusType"),
                        onVacation = d.optBoolean("onVacation", false),
                        reservedMinutes = d.optInt("reservedMinutes", 0),
                        actualMinutes = d.optInt("actualMinutes", 0),
                        primaryChildId = d.optNullable("primaryChildId"),
                        childEntries = ceList,
                        careIntervals = decodeCareIntervals(d.optJSONArray("careIntervals"))
                    )
                )
            }

            val bundleIsRtc = root.optBoolean("isRoundTheClock", false)
            CalendarBundle(
                children = children,
                days = days,
                shortestLockTime = root.optString("shortestLockTime", ""),
                isRoundTheClock = bundleIsRtc,
                isOpenWeekend = root.optBoolean("isOpenWeekend", bundleIsRtc),
                isOvertimeAnyChild = root.optBoolean("isOvertimeAnyChild", false),
                detectedMonthlyHourLimit = root.optInt("detectedMonthlyHourLimit", 0),
                serverMonthSummary = root.optJSONObject("serverMonthSummary")?.let { decodeServerSummary(it) },
                serverMonthSummariesByChild = buildMap {
                    val mapObj = root.optJSONObject("serverMonthSummariesByChild")
                    if (mapObj != null) {
                        val keys = mapObj.keys()
                        while (keys.hasNext()) {
                            val cid = keys.next()
                            val obj = mapObj.optJSONObject(cid) ?: continue
                            put(cid, decodeServerSummary(obj))
                        }
                    } else {
                        root.optJSONObject("serverMonthSummary")?.let { smObj ->
                            val sm = decodeServerSummary(smObj)
                            if (sm.childId.isNotBlank()) put(sm.childId, sm)
                        }
                    }
                }
            )
        }.getOrNull()
    }

    // --- Bulletins ---
    fun saveBulletins(items: List<BulletinItem>) {
        val arr = JSONArray()
        items.forEach { b ->
            arr.put(JSONObject().apply {
                put("id", b.id)
                put("title", b.title)
                put("content", b.content)
                put("dateIso", b.dateIso)
                put("startIso", b.startIso)
                put("endIso", b.endIso)
                put("recipientName", b.recipientName)
                put("attachmentCount", b.attachmentCount)
            })
        }
        writeText(FILE_BULLETINS, arr.toString())
    }

    fun loadBulletins(): List<BulletinItem> {
        val raw = readText(FILE_BULLETINS) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                BulletinItem(
                    id = o.optString("id", "$i"),
                    title = o.optString("title", ""),
                    content = o.optString("content", ""),
                    dateIso = o.optString("dateIso", ""),
                    startIso = o.optString("startIso", ""),
                    endIso = o.optString("endIso", ""),
                    recipientName = o.optString("recipientName", ""),
                    attachmentCount = o.optInt("attachmentCount", 0)
                )
            }
        }.getOrDefault(emptyList())
    }

    // --- Messages ---
    fun saveMessages(items: List<MessageThreadSummary>) {
        val arr = JSONArray()
        items.forEach { m ->
            arr.put(JSONObject().apply {
                put("threadId", m.threadId)
                put("title", m.title)
                put("preview", m.preview)
                put("senderName", m.senderName)
                put("newestSaved", m.newestSaved)
                put("messageCount", m.messageCount)
                put("unreadCount", m.unreadCount)
                put("attachmentCount", m.attachmentCount)
            })
        }
        writeText(FILE_MESSAGES, arr.toString())
    }

    fun loadMessages(): List<MessageThreadSummary> {
        val raw = readText(FILE_MESSAGES) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                MessageThreadSummary(
                    threadId = o.optString("threadId", ""),
                    title = o.optString("title", ""),
                    preview = o.optString("preview", ""),
                    senderName = o.optString("senderName", ""),
                    newestSaved = o.optString("newestSaved", ""),
                    messageCount = o.optInt("messageCount", 1),
                    unreadCount = o.optInt("unreadCount", 0),
                    attachmentCount = o.optInt("attachmentCount", 0)
                )
            }
        }.getOrDefault(emptyList())
    }

    // --- Centres ---
    fun saveCentres(items: List<CentreInfo>) {
        val arr = JSONArray()
        items.forEach { c ->
            arr.put(JSONObject().apply {
                put("centreName", c.centreName)
                put("centreAddress", c.centreAddress)
                put("centrePhone", c.centrePhone)
                put("managerName", c.managerName)
                put("managerPhone", c.managerPhone)
                put("openType", c.openType)
                put("openTimes", c.openTimes)
                put("groups", JSONArray().apply {
                    c.groups.forEach { g ->
                        put(JSONObject().apply {
                            put("groupName", g.groupName)
                            put("groupPhone", g.groupPhone)
                            put("openTimes", JSONArray(g.openTimes))
                            put("children", JSONArray().apply {
                                g.children.forEach { k ->
                                    put(JSONObject().apply {
                                        put("childId", k.childId)
                                        put("childName", k.childName)
                                        put("start", k.start)
                                        put("end", k.end)
                                    })
                                }
                            })
                        })
                    }
                })
            })
        }
        writeText(FILE_CENTRES, arr.toString())
    }

    fun loadCentres(): List<CentreInfo> {
        val raw = readText(FILE_CENTRES) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val c = arr.optJSONObject(i) ?: return@mapNotNull null
                val gArr = c.optJSONArray("groups") ?: JSONArray()
                val groups = (0 until gArr.length()).mapNotNull { gi ->
                    val g = gArr.optJSONObject(gi) ?: return@mapNotNull null
                    val otArr = g.optJSONArray("openTimes") ?: JSONArray()
                    val ot = (0 until otArr.length()).mapNotNull { oi -> otArr.optString(oi, "").takeIf { it.isNotBlank() } }
                    val kArr = g.optJSONArray("children") ?: JSONArray()
                    val kids = (0 until kArr.length()).mapNotNull { ki ->
                        val k = kArr.optJSONObject(ki) ?: return@mapNotNull null
                        ChildPlacementSummary(
                            childId = k.optString("childId", ""),
                            childName = k.optString("childName", ""),
                            start = k.optString("start", ""),
                            end = k.optString("end", "")
                        )
                    }
                    GroupInfo(
                        groupName = g.optString("groupName", ""),
                        groupPhone = g.optString("groupPhone", ""),
                        openTimes = ot,
                        children = kids
                    )
                }
                CentreInfo(
                    centreName = c.optString("centreName", ""),
                    centreAddress = c.optString("centreAddress", ""),
                    centrePhone = c.optString("centrePhone", ""),
                    managerName = c.optString("managerName", ""),
                    managerPhone = c.optString("managerPhone", ""),
                    openType = c.optString("openType", ""),
                    openTimes = c.optString("openTimes", ""),
                    groups = groups
                )
            }
        }.getOrDefault(emptyList())
    }

    // --- MainStats ---
    fun saveStats(stats: MainStats) {
        val o = JSONObject().apply {
            put("unreadThreads", stats.unreadThreads)
            put("unansweredPermissions", stats.unansweredPermissions)
            put("availableDiscussionDates", stats.availableDiscussionDates)
        }
        writeText(FILE_STATS, o.toString())
    }

    fun loadStats(): MainStats? {
        val raw = readText(FILE_STATS) ?: return null
        return runCatching {
            val o = JSONObject(raw)
            MainStats(
                unreadThreads = o.optInt("unreadThreads", 0),
                unansweredPermissions = o.optInt("unansweredPermissions", 0),
                availableDiscussionDates = o.optInt("availableDiscussionDates", 0)
            )
        }.getOrNull()
    }

    // --- Pending Retry Batch ---
    fun savePendingBatch(batch: PendingReservationBatch?) {
        val f = File(cacheDir, FILE_PENDING_SAVE)
        if (batch == null) {
            synchronized(ioLock) {
                runCatching { if (f.exists()) f.delete() }
            }
            return
        }
        val o = JSONObject().apply {
            put("deleteOld", batch.deleteOld)
            put("label", batch.label)
            put("errorMessage", batch.errorMessage)
            put("createdAtMs", batch.createdAtMs)
            put("specsByChild", JSONObject().apply {
                batch.specsByChild.forEach { (cid, list) ->
                    put(cid, JSONArray().apply {
                        list.forEach { s ->
                            put(JSONObject().apply {
                                put("dateFi", s.dateFi)
                                put("startTime", s.startTime)
                                put("endTime", s.endTime)
                                put("type", s.type)
                            })
                        }
                    })
                }
            })
        }
        writeText(FILE_PENDING_SAVE, o.toString())
    }

    fun loadPendingBatch(): PendingReservationBatch? {
        val raw = readText(FILE_PENDING_SAVE) ?: return null
        return runCatching {
            val o = JSONObject(raw)
            val mapObj = o.optJSONObject("specsByChild") ?: return null
            val specsByChild = linkedMapOf<String, List<ReservationSpec>>()
            val keys = mapObj.keys()
            while (keys.hasNext()) {
                val cid = keys.next()
                val arr = mapObj.optJSONArray(cid) ?: continue
                val list = (0 until arr.length()).mapNotNull { i ->
                    val s = arr.optJSONObject(i) ?: return@mapNotNull null
                    ReservationSpec(
                        dateFi = s.optString("dateFi", ""),
                        startTime = s.optString("startTime", "08:00"),
                        endTime = s.optString("endTime", "16:00"),
                        type = s.optString("type", "I")
                    )
                }
                if (cid.isNotBlank() && list.isNotEmpty()) specsByChild[cid] = list
            }
            val allSpecs = specsByChild.values.flatten()
            if (allSpecs.isEmpty()) return null
            val createdAt = o.optLong("createdAtMs", System.currentTimeMillis())
            val maxAgeMs = 7L * 24L * 60L * 60L * 1000L
            val today = LocalDate.now()
            val allExpiredDates = allSpecs.all { s ->
                TimeFormatHelper.parseApiDate(s.dateFi)?.isBefore(today) == true
            }
            if ((System.currentTimeMillis() - createdAt) > maxAgeMs || allExpiredDates) {
                savePendingBatch(null)
                return null
            }
            PendingReservationBatch(
                specsByChild = specsByChild,
                deleteOld = o.optBoolean("deleteOld", true),
                label = o.optString("label", KaunokkiStrings.get(R.string.settings_days_short, allSpecs.size)),
                errorMessage = o.optString("errorMessage", KaunokkiStrings.get(R.string.pending_save_title)),
                createdAtMs = createdAt
            )
        }.getOrNull()
    }

    private fun decodeServerSummary(sm: JSONObject): ServerMonthSummary = ServerMonthSummary(
        yearMonthKey = sm.optString("yearMonthKey", ""),
        childId = sm.optString("childId", ""),
        serviceNeedType = sm.optString("serviceNeedType", ""),
        paymentCategory = sm.optString("paymentCategory", ""),
        spentLabel = sm.optString("spentLabel", ""),
        spentMinutes = sm.optInt("spentMinutes", -1),
        maxLimitMinutes = sm.optInt("maxLimitMinutes", 0),
        maxLimitHours = sm.optInt("maxLimitHours", 0),
        freeHoursLabel = sm.optString("freeHoursLabel", ""),
        isOverBookingWarning = sm.optBoolean("isOverBookingWarning", false),
        isHourBased = sm.optBoolean("isHourBased", true)
    )

    private fun encodeCareIntervals(intervals: List<CareTimeInterval>): JSONArray = JSONArray().apply {
        intervals.forEach { iv ->
            put(JSONObject().apply {
                put("start", iv.start)
                put("end", iv.end)
            })
        }
    }

    private fun decodeCareIntervals(arr: JSONArray?): List<CareTimeInterval> {
        if (arr == null || arr.length() == 0) return emptyList()
        val out = mutableListOf<CareTimeInterval>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val s = o.optString("start", "").trim()
            val e = o.optString("end", "").trim()
            if (s.isNotBlank() && e.isNotBlank()) out.add(CareTimeInterval(s, e))
        }
        return out
    }

    private fun JSONObject.optNullable(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val v = optString(key, "")
        return if (v.isBlank() || v == "null") null else v
    }

    fun saveMealMenu(bundle: MealMenuBundle) {
        val root = JSONObject().apply {
            put("provider", bundle.provider.name)
            put("sourceUrl", bundle.sourceUrl)
            put("kitchenName", bundle.kitchenName)
            put("selectedOptionId", bundle.selectedOptionId)
            put("selectedOptionLabel", bundle.selectedOptionLabel)
            put("selectedKitchenId", bundle.selectedKitchenId)
            put("fetchedAtEpochMs", bundle.fetchedAtEpochMs)
            put("options", JSONArray().apply {
                bundle.availableOptions.forEach { opt ->
                    put(JSONObject().apply {
                        put("id", opt.id)
                        put("label", opt.label)
                    })
                }
            })
            put("kitchens", JSONArray().apply {
                bundle.availableKitchens.forEach { k ->
                    put(JSONObject().apply {
                        put("id", k.id)
                        put("label", k.label)
                    })
                }
            })
            put("days", JSONArray().apply {
                bundle.days.values.forEach { day ->
                    put(JSONObject().apply {
                        put("dateIso", day.dateIso)
                        put("meals", JSONArray().apply {
                            day.meals.forEach { sec ->
                                put(JSONObject().apply {
                                    put("title", sec.title)
                                    put("dishes", JSONArray().apply {
                                        sec.dishes.forEach { dish ->
                                            put(JSONObject().apply {
                                                put("name", dish.name)
                                                put("ingredients", dish.ingredients)
                                                put("diets", JSONArray().apply {
                                                    dish.diets.forEach { put(it) }
                                                })
                                            })
                                        }
                                    })
                                })
                            }
                        })
                    })
                }
            })
        }
        writeText(FILE_MEAL_MENU, root.toString())
    }

    fun loadMealMenu(): MealMenuBundle? {
        val raw = readText(FILE_MEAL_MENU) ?: return null
        return runCatching {
            val root = JSONObject(raw)
            val provider = runCatching {
                MealMenuProvider.valueOf(root.optString("provider", "NONE"))
            }.getOrDefault(MealMenuProvider.NONE)
            val options = mutableListOf<MealMenuOption>()
            val optArr = root.optJSONArray("options")
            if (optArr != null) {
                for (i in 0 until optArr.length()) {
                    val o = optArr.optJSONObject(i) ?: continue
                    options.add(MealMenuOption(o.optString("id", ""), o.optString("label", "")))
                }
            }
            val days = linkedMapOf<String, DayMealMenu>()
            val daysArr = root.optJSONArray("days")
            if (daysArr != null) {
                for (i in 0 until daysArr.length()) {
                    val dObj = daysArr.optJSONObject(i) ?: continue
                    val dateIso = dObj.optString("dateIso", "")
                    if (dateIso.isBlank()) continue
                    val meals = mutableListOf<MealSection>()
                    val mArr = dObj.optJSONArray("meals")
                    if (mArr != null) {
                        for (j in 0 until mArr.length()) {
                            val mObj = mArr.optJSONObject(j) ?: continue
                            val title = mObj.optString("title", "")
                            val dishes = mutableListOf<MealDish>()
                            val dishArr = mObj.optJSONArray("dishes")
                            if (dishArr != null) {
                                for (k in 0 until dishArr.length()) {
                                    val dishObj = dishArr.optJSONObject(k) ?: continue
                                    val diets = mutableListOf<String>()
                                    val dtArr = dishObj.optJSONArray("diets")
                                    if (dtArr != null) {
                                        for (t in 0 until dtArr.length()) {
                                            val code = dtArr.optString(t, "")
                                            if (code.isNotBlank()) diets.add(code)
                                        }
                                    }
                                    dishes.add(
                                        MealDish(
                                            name = dishObj.optString("name", ""),
                                            diets = diets,
                                            ingredients = dishObj.optString("ingredients", "")
                                        )
                                    )
                                }
                            }
                            if (title.isNotBlank() && dishes.isNotEmpty()) {
                                meals.add(MealSection(title, dishes))
                            }
                        }
                    }
                    if (meals.isNotEmpty()) {
                        days[dateIso] = DayMealMenu(dateIso, meals)
                    }
                }
            }
            val kitchens = mutableListOf<MealMenuOption>()
            root.optJSONArray("kitchens")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id", "").trim()
                    val label = o.optString("label", "").trim()
                    if (id.isNotBlank() && label.isNotBlank()) {
                        kitchens.add(MealMenuOption(id, label))
                    }
                }
            }
            MealMenuBundle(
                provider = provider,
                sourceUrl = root.optString("sourceUrl", ""),
                kitchenName = root.optString("kitchenName", ""),
                selectedOptionId = root.optString("selectedOptionId", ""),
                selectedOptionLabel = root.optString("selectedOptionLabel", ""),
                availableOptions = options,
                availableKitchens = kitchens,
                selectedKitchenId = root.optString("selectedKitchenId", ""),
                days = days,
                fetchedAtEpochMs = root.optLong("fetchedAtEpochMs", 0L)
            )
        }.getOrNull()
    }

    fun saveMealMenuPresetsJson(rawJson: String) {
        writeText(FILE_MEAL_PRESETS, rawJson)
    }

    fun loadMealMenuPresetsJson(): String? = readText(FILE_MEAL_PRESETS)

    companion object {
        private val ioLock = Any()
        private const val FILE_CALENDAR = "cache_calendar.enc"
        private const val FILE_BULLETINS = "cache_bulletins.enc"
        private const val FILE_MESSAGES = "cache_messages.enc"
        private const val FILE_CENTRES = "cache_centres.enc"
        private const val FILE_STATS = "cache_stats.enc"
        private const val FILE_PENDING_SAVE = "cache_pending_save.enc"
        private const val FILE_MEAL_MENU = "cache_meal_menu.enc"
        private const val FILE_MEAL_PRESETS = "cache_meal_presets.enc"
    }
}
