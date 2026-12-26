package fi.kaunokki.v2.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.Locale
import fi.kaunokki.v2.R

class KaunokkiStore(context: Context) {

    init {
        KaunokkiStrings.init(context)
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun readSecret(key: String): String? {
        val raw = prefs.getString(key, null)
        if (raw.isNullOrEmpty()) {
            secretCache.remove(key)
            return null
        }
        secretCache[key]?.let { (cachedRaw, cachedPlain) ->
            if (cachedRaw == raw) return cachedPlain
        }
        val plain = KaunokkiCrypto.decrypt(raw)
        if (plain != null) {
            secretCache[key] = raw to plain
        }
        return plain
    }

    private fun writeSecret(key: String, value: String): Boolean {
        if (value.isEmpty()) {
            secretCache.remove(key)
            prefs.edit().remove(key).apply()
            return true
        }
        val encrypted = KaunokkiCrypto.encrypt(value)
        if (encrypted.isNotEmpty()) {
            secretCache[key] = encrypted to value
            prefs.edit().putString(key, encrypted).apply()
            return true
        }
        secretCache.remove(key)
        return false
    }

    fun getTemplates(): List<ShiftTemplate> {
        val raw = prefs.getString(KEY_TEMPLATES, null) ?: return defaultTemplates()
        val result = mutableListOf<ShiftTemplate>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                result.add(
                    ShiftTemplate(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        label = obj.optString("label", ""),
                        startTime = obj.getString("startTime"),
                        endTime = obj.getString("endTime")
                    )
                )
            }
        } catch (_: Throwable) {
            return defaultTemplates()
        }
        return sortTemplates(result)
    }

    private fun sortTemplates(list: List<ShiftTemplate>): List<ShiftTemplate> =
        list.sortedWith(
            compareBy<ShiftTemplate>(
                { TimeFormatHelper.timeToMinutes(it.startTime, allow2400 = false) ?: Int.MAX_VALUE },
                { TimeFormatHelper.timeToMinutes(it.endTime, allow2400 = true) ?: Int.MAX_VALUE },
                { it.label.lowercase(Locale.ROOT) }
            )
        )

    fun addTemplate(label: String, startTime: String, endTime: String): ShiftTemplate {
        val list = getTemplates().toMutableList()
        val item = ShiftTemplate(
            id = UUID.randomUUID().toString(),
            label = label.ifBlank { "$startTime–$endTime" },
            startTime = startTime,
            endTime = endTime
        )
        list.add(item)
        saveTemplates(list)
        return item
    }

    fun updateTemplate(id: String, label: String, startTime: String, endTime: String) {
        val updated = getTemplates().map { t ->
            if (t.id == id) {
                t.copy(
                    label = label.ifBlank { "$startTime–$endTime" },
                    startTime = startTime,
                    endTime = endTime
                )
            } else {
                t
            }
        }
        saveTemplates(updated)
    }

    fun removeTemplate(id: String) {
        saveTemplates(getTemplates().filterNot { it.id == id })
    }

    private fun saveTemplates(list: List<ShiftTemplate>) {
        val arr = JSONArray()
        sortTemplates(list).forEach { t ->
            arr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("label", t.label)
                    put("startTime", t.startTime)
                    put("endTime", t.endTime)
                }
            )
        }
        prefs.edit().putString(KEY_TEMPLATES, arr.toString()).apply()
    }

    fun defaultTemplates(): List<ShiftTemplate> = listOf(
        ShiftTemplate("default_morning", KaunokkiStrings.get(R.string.template_default_morning), "07:00", "15:00"),
        ShiftTemplate("default_day", KaunokkiStrings.get(R.string.template_default_day), "08:00", "16:00"),
        ShiftTemplate("default_evening", KaunokkiStrings.get(R.string.template_default_evening), "11:00", "17:00")
    )

    fun getBaseUrl(): String? = prefs.getString(KEY_BASE_URL, null)
    fun getSiteName(): String? = prefs.getString(KEY_SITE_NAME, null)
    fun saveSite(name: String, url: String) {
        prefs.edit()
            .putString(KEY_SITE_NAME, name)
            .putString(KEY_BASE_URL, url.trimEnd('/'))
            .apply()
    }

    fun getUsername(): String = readSecret(KEY_USERNAME) ?: ""
    fun getPassword(): String = readSecret(KEY_PASSWORD) ?: ""
    fun hasCompleteCredentials(): Boolean =
        !getBaseUrl().isNullOrBlank() && getUsername().isNotBlank() && getPassword().isNotBlank()

    fun saveCredentials(username: String, password: String) {
        writeSecret(KEY_USERNAME, username.trim())
        writeSecret(KEY_PASSWORD, password)
    }

    fun clearCredentialsAndSession() {
        secretCache.remove(KEY_USERNAME)
        secretCache.remove(KEY_PASSWORD)
        secretCache.remove(KEY_AUTH_HEADER)
        prefs.edit()
            .remove(KEY_USERNAME)
            .remove(KEY_PASSWORD)
            .remove(KEY_AUTH_HEADER)
            .remove(KEY_PERSON_ID)
            .remove(KEY_SELECTED_CHILD_ID)
            .remove(KEY_MONTHLY_HOUR_LIMIT)
            .remove(KEY_HIDE_ACK_BULLETINS)
            .remove(KEY_LAST_SYNC_MS)
            .remove(KEY_LAST_MISSING_NOTIF_DATE)
            .remove(KEY_LAST_MISSING_NOTIF_COUNT)
            .remove(KEY_LAST_FINAL_LOCK_NOTIF_DATE)
            .remove(KEY_KNOWN_BULLETIN_IDS_ORD)
            .remove(KEY_ACK_BULLETIN_IDS_ORD)
            .remove(KEY_SEEN_BULLETIN_IDS_ORD)
            .remove(KEY_MISSING_COUNT)
            .remove(KEY_PERIOD_LABEL)
            .remove(KEY_SHORTEST_LOCK)
            .remove(KEY_ROUND_THE_CLOCK)
            .remove(KEY_OPEN_WEEKEND)
            .remove(KEY_LAST_NOTIF_UNREAD)
            .remove(KEY_LAST_NOTIF_PERMS)
            .remove(KEY_LAST_NOTIF_DISCUSSIONS)
            .remove(KEY_BG_CONSECUTIVE_FAILURES)
            .remove(KEY_BG_AUTH_PAUSED)
            .remove(KEY_BG_BACKOFF_UNTIL_MS)
            .remove(KEY_LAST_CONN_ERR_DATE)
            .remove(KEY_LAST_CONN_ERR_REASON)
            .remove(KEY_MEAL_MENU_CUSTOM_URL)
            .remove(KEY_MEAL_MENU_OPTION_ID)
            .remove(KEY_MEAL_MENU_KITCHEN_ID)
            .apply()
    }

    fun clearAllData() {
        secretCache.clear()
        prefs.edit().clear().commit()
    }

    fun getAuthHeader(): String? = readSecret(KEY_AUTH_HEADER)
    fun saveAuthHeader(header: String) {
        writeSecret(KEY_AUTH_HEADER, header)
    }

    fun getPersonId(): String? = prefs.getString(KEY_PERSON_ID, null)
    fun savePersonId(personId: String?) {
        if (!personId.isNullOrBlank() && personId != "null") {
            prefs.edit().putString(KEY_PERSON_ID, personId).apply()
        }
    }

    fun getSelectedChildId(): String = prefs.getString(KEY_SELECTED_CHILD_ID, "") ?: ""
    fun saveSelectedChildId(childId: String) {
        prefs.edit().putString(KEY_SELECTED_CHILD_ID, childId).apply()
    }

    fun getThemeMode(): ThemeMode {
        val raw = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name
        return try {
            ThemeMode.valueOf(raw)
        } catch (_: Throwable) {
            ThemeMode.SYSTEM
        }
    }

    fun saveThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
    }

    fun getAppLanguage(): AppLanguage {
        val raw = prefs.getString(KEY_APP_LANGUAGE, AppLanguage.SYSTEM.name) ?: AppLanguage.SYSTEM.name
        return runCatching { AppLanguage.valueOf(raw) }.getOrDefault(AppLanguage.SYSTEM)
    }

    fun saveAppLanguage(language: AppLanguage) {
        prefs.edit().putString(KEY_APP_LANGUAGE, language.name).commit()
    }

    fun getReminderHours(): Int = prefs.getInt(KEY_REMINDER_HOURS, 12).coerceIn(1, 72)
    fun saveReminderHours(hours: Int) {
        prefs.edit().putInt(KEY_REMINDER_HOURS, hours.coerceIn(1, 72)).apply()
    }

    fun isIncludeWeekendsOverride(): Boolean = prefs.getBoolean(KEY_INCLUDE_WEEKENDS, false)
    fun saveIncludeWeekendsOverride(include: Boolean) {
        prefs.edit().putBoolean(KEY_INCLUDE_WEEKENDS, include).apply()
    }

    fun isCalendarGridView(): Boolean = prefs.getBoolean(KEY_CALENDAR_GRID_VIEW, false)
    fun saveCalendarGridView(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CALENDAR_GRID_VIEW, enabled).apply()
    }

    fun getMonthlyHourLimit(): Int = prefs.getInt(KEY_MONTHLY_HOUR_LIMIT, 0).coerceIn(0, 400)
    fun saveMonthlyHourLimit(hours: Int) {
        prefs.edit().putInt(KEY_MONTHLY_HOUR_LIMIT, hours.coerceIn(0, 400)).apply()
    }

    // Granular notification preferences
    fun isNotificationsEnabled(): Boolean = prefs.getBoolean(KEY_NOTIFS_ENABLED, true)
    fun saveNotificationsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFS_ENABLED, enabled).apply()
    }

    fun isNotifyMissingShifts(): Boolean = prefs.getBoolean(KEY_NOTIFY_MISSING_SHIFTS, true)
    fun saveNotifyMissingShifts(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFY_MISSING_SHIFTS, enabled).apply()
    }

    fun isNotifyMessages(): Boolean = prefs.getBoolean(KEY_NOTIFY_MESSAGES, true)
    fun saveNotifyMessages(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFY_MESSAGES, enabled).apply()
    }

    fun isNotifyBulletins(): Boolean = prefs.getBoolean(KEY_NOTIFY_BULLETINS, true)
    fun saveNotifyBulletins(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFY_BULLETINS, enabled).apply()
    }

    fun isNotifyPermissions(): Boolean = prefs.getBoolean(KEY_NOTIFY_PERMISSIONS, true)
    fun saveNotifyPermissions(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFY_PERMISSIONS, enabled).apply()
    }

    fun isNotifyDiscussions(): Boolean = prefs.getBoolean(KEY_NOTIFY_DISCUSSIONS, true)
    fun saveNotifyDiscussions(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFY_DISCUSSIONS, enabled).apply()
    }

    fun getNotifWindowStartHour(): Int = prefs.getInt(KEY_NOTIF_WINDOW_START, 9).coerceIn(0, 23)
    fun getNotifWindowEndHour(): Int = prefs.getInt(KEY_NOTIF_WINDOW_END, 20).coerceIn(1, 24)
    fun saveNotifWindow(startHour: Int, endHour: Int) {
        prefs.edit()
            .putInt(KEY_NOTIF_WINDOW_START, startHour.coerceIn(0, 23))
            .putInt(KEY_NOTIF_WINDOW_END, endHour.coerceIn(1, 24))
            .apply()
    }

    fun getMissingReminderDays(): Int = prefs.getInt(KEY_MISSING_REMINDER_DAYS, 2).coerceIn(1, 5)
    fun saveMissingReminderDays(days: Int) {
        prefs.edit().putInt(KEY_MISSING_REMINDER_DAYS, days.coerceIn(1, 5)).apply()
    }

    fun getLockCutoffHour(): Int = prefs.getInt(KEY_LOCK_CUTOFF_HOUR, 23).coerceIn(0, 23)
    fun saveLockCutoffHour(hour: Int) {
        prefs.edit().putInt(KEY_LOCK_CUTOFF_HOUR, hour.coerceIn(0, 23)).apply()
    }

    fun getLastNotifiedUnreadThreads(): Int = prefs.getInt(KEY_LAST_NOTIF_UNREAD, 0)
    fun saveLastNotifiedUnreadThreads(count: Int) {
        prefs.edit().putInt(KEY_LAST_NOTIF_UNREAD, count.coerceAtLeast(0)).apply()
    }

    fun getLastNotifiedPermissions(): Int = prefs.getInt(KEY_LAST_NOTIF_PERMS, 0)
    fun saveLastNotifiedPermissions(count: Int) {
        prefs.edit().putInt(KEY_LAST_NOTIF_PERMS, count.coerceAtLeast(0)).apply()
    }

    fun getLastNotifiedDiscussions(): Int = prefs.getInt(KEY_LAST_NOTIF_DISCUSSIONS, 0)
    fun saveLastNotifiedDiscussions(count: Int) {
        prefs.edit().putInt(KEY_LAST_NOTIF_DISCUSSIONS, count.coerceAtLeast(0)).apply()
    }

    private fun readOrderedIdList(jsonKey: String): List<String> {
        val raw = prefs.getString(jsonKey, null) ?: return emptyList()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i -> arr.optString(i, "").takeIf { it.isNotBlank() } }
        }.getOrDefault(emptyList())
    }

    private fun writeOrderedIdList(jsonKey: String, ids: Collection<String>, maxSize: Int) {
        val deduped = LinkedHashSet<String>(ids.size)
        ids.forEach { if (it.isNotBlank()) deduped.add(it) }
        val trimmed = if (deduped.size > maxSize) deduped.toList().takeLast(maxSize) else deduped.toList()
        val arr = JSONArray()
        trimmed.forEach { arr.put(it) }
        prefs.edit().putString(jsonKey, arr.toString()).apply()
    }

    fun getKnownBulletinIds(): Set<String> =
        readOrderedIdList(KEY_KNOWN_BULLETIN_IDS_ORD).toCollection(LinkedHashSet())

    fun saveKnownBulletinIds(ids: Set<String>) {
        writeOrderedIdList(KEY_KNOWN_BULLETIN_IDS_ORD, ids, 250)
    }

    fun getAcknowledgedBulletinIds(): Set<String> =
        readOrderedIdList(KEY_ACK_BULLETIN_IDS_ORD).toCollection(LinkedHashSet())

    fun saveAcknowledgedBulletinIds(ids: Set<String>) {
        writeOrderedIdList(KEY_ACK_BULLETIN_IDS_ORD, ids, 300)
    }

    fun getSeenBulletinIds(): Set<String> =
        readOrderedIdList(KEY_SEEN_BULLETIN_IDS_ORD).toCollection(LinkedHashSet())

    fun saveSeenBulletinIds(ids: Set<String>) {
        writeOrderedIdList(KEY_SEEN_BULLETIN_IDS_ORD, ids, 300)
    }

    fun getLastMissingNotifDate(): String = prefs.getString(KEY_LAST_MISSING_NOTIF_DATE, "") ?: ""
    fun getLastMissingNotifCount(): Int = prefs.getInt(KEY_LAST_MISSING_NOTIF_COUNT, 0)
    fun saveLastMissingNotif(dateIso: String, count: Int) {
        prefs.edit()
            .putString(KEY_LAST_MISSING_NOTIF_DATE, dateIso)
            .putInt(KEY_LAST_MISSING_NOTIF_COUNT, count)
            .apply()
    }

    fun getLastFinalLockNotifDate(): String = prefs.getString(KEY_LAST_FINAL_LOCK_NOTIF_DATE, "") ?: ""
    fun saveLastFinalLockNotifDate(dateIso: String) {
        prefs.edit().putString(KEY_LAST_FINAL_LOCK_NOTIF_DATE, dateIso).apply()
    }

    fun getBgConsecutiveFailures(): Int = prefs.getInt(KEY_BG_CONSECUTIVE_FAILURES, 0)
    fun saveBgConsecutiveFailures(count: Int) {
        prefs.edit().putInt(KEY_BG_CONSECUTIVE_FAILURES, count.coerceAtLeast(0)).apply()
    }

    fun isBgAuthPaused(): Boolean = prefs.getBoolean(KEY_BG_AUTH_PAUSED, false)
    fun saveBgAuthPaused(paused: Boolean) {
        prefs.edit().putBoolean(KEY_BG_AUTH_PAUSED, paused).apply()
    }

    fun getBgBackoffUntilMs(): Long = prefs.getLong(KEY_BG_BACKOFF_UNTIL_MS, 0L)
    fun saveBgBackoffUntilMs(epochMs: Long) {
        prefs.edit().putLong(KEY_BG_BACKOFF_UNTIL_MS, epochMs.coerceAtLeast(0L)).apply()
    }

    fun getLastConnErrNotifDate(): String = prefs.getString(KEY_LAST_CONN_ERR_DATE, "") ?: ""
    fun getLastConnErrNotifReason(): String = prefs.getString(KEY_LAST_CONN_ERR_REASON, "") ?: ""
    fun saveLastConnErrNotif(dateIso: String, reason: String) {
        prefs.edit()
            .putString(KEY_LAST_CONN_ERR_DATE, dateIso)
            .putString(KEY_LAST_CONN_ERR_REASON, reason)
            .apply()
    }

    fun clearBgConnectionErrorState() {
        prefs.edit()
            .remove(KEY_BG_CONSECUTIVE_FAILURES)
            .remove(KEY_BG_AUTH_PAUSED)
            .remove(KEY_BG_BACKOFF_UNTIL_MS)
            .remove(KEY_LAST_CONN_ERR_DATE)
            .remove(KEY_LAST_CONN_ERR_REASON)
            .apply()
    }

    fun isHideAcknowledgedBulletins(): Boolean = prefs.getBoolean(KEY_HIDE_ACK_BULLETINS, false)
    fun saveHideAcknowledgedBulletins(hide: Boolean) {
        prefs.edit().putBoolean(KEY_HIDE_ACK_BULLETINS, hide).apply()
    }

    fun getLastSyncEpochMs(): Long = prefs.getLong(KEY_LAST_SYNC_MS, 0L)
    fun saveLastSyncEpochMs(epochMs: Long) {
        prefs.edit().putLong(KEY_LAST_SYNC_MS, epochMs).apply()
    }

    fun saveMissingSnapshot(
        missingCount: Int,
        periodLabel: String,
        shortestLockTime: String,
        isRoundTheClock: Boolean,
        isOpenWeekend: Boolean = isRoundTheClock
    ) {
        prefs.edit()
            .putInt(KEY_MISSING_COUNT, missingCount)
            .putString(KEY_PERIOD_LABEL, periodLabel)
            .putString(KEY_SHORTEST_LOCK, shortestLockTime)
            .putBoolean(KEY_ROUND_THE_CLOCK, isRoundTheClock)
            .putBoolean(KEY_OPEN_WEEKEND, isOpenWeekend)
            .apply()
    }

    fun getMissingCount(): Int = prefs.getInt(KEY_MISSING_COUNT, 0)
    fun getPeriodLabel(): String = prefs.getString(KEY_PERIOD_LABEL, "") ?: ""
    fun getShortestLockTime(): String = prefs.getString(KEY_SHORTEST_LOCK, "") ?: ""
    fun isRoundTheClock(): Boolean = prefs.getBoolean(KEY_ROUND_THE_CLOCK, false)
    fun isOpenWeekend(): Boolean = prefs.getBoolean(KEY_OPEN_WEEKEND, isRoundTheClock())

    fun isMealMenuEnabled(): Boolean = prefs.getBoolean(KEY_MEAL_MENU_ENABLED, false)
    fun saveMealMenuEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MEAL_MENU_ENABLED, enabled).apply()
    }

    fun getMealMenuCustomUrl(): String = prefs.getString(KEY_MEAL_MENU_CUSTOM_URL, "") ?: ""
    fun saveMealMenuCustomUrl(url: String) {
        prefs.edit().putString(KEY_MEAL_MENU_CUSTOM_URL, url.trim()).apply()
    }

    fun getMealMenuOptionId(): String = prefs.getString(KEY_MEAL_MENU_OPTION_ID, "") ?: ""
    fun saveMealMenuOptionId(optionId: String) {
        prefs.edit().putString(KEY_MEAL_MENU_OPTION_ID, optionId.trim()).apply()
    }

    fun getMealMenuKitchenId(): String = prefs.getString(KEY_MEAL_MENU_KITCHEN_ID, "") ?: ""
    fun saveMealMenuKitchenId(kitchenId: String) {
        prefs.edit().putString(KEY_MEAL_MENU_KITCHEN_ID, kitchenId.trim()).apply()
    }

    fun isMealMenuShowOnFreeDays(): Boolean = prefs.getBoolean(KEY_MEAL_MENU_SHOW_ON_FREE, false)
    fun saveMealMenuShowOnFreeDays(show: Boolean) {
        prefs.edit().putBoolean(KEY_MEAL_MENU_SHOW_ON_FREE, show).apply()
    }

    fun getMealMenuPresetsLastFetchMs(): Long = prefs.getLong(KEY_MEAL_PRESETS_LAST_FETCH_MS, 0L)
    fun saveMealMenuPresetsLastFetchMs(epochMs: Long) {
        prefs.edit().putLong(KEY_MEAL_PRESETS_LAST_FETCH_MS, epochMs).apply()
    }

    fun getMealMenuPresetsEtag(): String = prefs.getString(KEY_MEAL_PRESETS_ETAG, "") ?: ""
    fun saveMealMenuPresetsEtag(etag: String) {
        prefs.edit().putString(KEY_MEAL_PRESETS_ETAG, etag.trim()).apply()
    }

    companion object {
        private val secretCache = ConcurrentHashMap<String, Pair<String, String>>()
        private const val PREFS_NAME = "kaunokki2_prefs"
        private const val KEY_TEMPLATES = "shift_templates"
        private const val KEY_BASE_URL = "base_url"
        private const val KEY_SITE_NAME = "site_name"
        private const val KEY_USERNAME = "login_username"
        private const val KEY_PASSWORD = "login_password"
        private const val KEY_AUTH_HEADER = "auth_header"
        private const val KEY_PERSON_ID = "person_id"
        private const val KEY_SELECTED_CHILD_ID = "selected_child_id"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_REMINDER_HOURS = "reminder_hours"
        private const val KEY_INCLUDE_WEEKENDS = "include_weekends_override"
        private const val KEY_CALENDAR_GRID_VIEW = "calendar_grid_view"
        private const val KEY_MONTHLY_HOUR_LIMIT = "monthly_hour_limit"
        private const val KEY_NOTIFS_ENABLED = "notifications_enabled"
        private const val KEY_NOTIFY_MISSING_SHIFTS = "notify_missing_shifts"
        private const val KEY_NOTIFY_MESSAGES = "notify_messages"
        private const val KEY_NOTIFY_BULLETINS = "notify_bulletins"
        private const val KEY_NOTIFY_PERMISSIONS = "notify_permissions"
        private const val KEY_NOTIFY_DISCUSSIONS = "notify_discussions"
        private const val KEY_NOTIF_WINDOW_START = "notif_window_start_hour"
        private const val KEY_NOTIF_WINDOW_END = "notif_window_end_hour"
        private const val KEY_MISSING_REMINDER_DAYS = "missing_reminder_days"
        private const val KEY_LOCK_CUTOFF_HOUR = "lock_cutoff_hour"
        private const val KEY_LAST_NOTIF_UNREAD = "last_notif_unread_threads"
        private const val KEY_LAST_NOTIF_PERMS = "last_notif_permissions"
        private const val KEY_LAST_NOTIF_DISCUSSIONS = "last_notif_discussions"
        private const val KEY_HIDE_ACK_BULLETINS = "hide_acknowledged_bulletins"
        private const val KEY_LAST_SYNC_MS = "last_sync_epoch_ms"
        private const val KEY_MISSING_COUNT = "missing_count"
        private const val KEY_PERIOD_LABEL = "period_label"
        private const val KEY_SHORTEST_LOCK = "shortest_lock"
        private const val KEY_ROUND_THE_CLOCK = "round_the_clock"
        private const val KEY_OPEN_WEEKEND = "open_weekend"
        private const val KEY_KNOWN_BULLETIN_IDS_ORD = "known_bulletin_ids_ord"
        private const val KEY_ACK_BULLETIN_IDS_ORD = "acknowledged_bulletin_ids_ord"
        private const val KEY_SEEN_BULLETIN_IDS_ORD = "seen_bulletin_ids_ord"
        private const val KEY_LAST_MISSING_NOTIF_DATE = "last_missing_notif_date"
        private const val KEY_LAST_MISSING_NOTIF_COUNT = "last_missing_notif_count"
        private const val KEY_LAST_FINAL_LOCK_NOTIF_DATE = "last_final_lock_notif_date"
        private const val KEY_BG_CONSECUTIVE_FAILURES = "bg_consecutive_failures"
        private const val KEY_BG_AUTH_PAUSED = "bg_auth_paused"
        private const val KEY_BG_BACKOFF_UNTIL_MS = "bg_backoff_until_ms"
        private const val KEY_LAST_CONN_ERR_DATE = "last_conn_err_notif_date"
        private const val KEY_LAST_CONN_ERR_REASON = "last_conn_err_notif_reason"
        private const val KEY_MEAL_MENU_ENABLED = "meal_menu_enabled"
        private const val KEY_MEAL_MENU_CUSTOM_URL = "meal_menu_custom_url"
        private const val KEY_MEAL_MENU_OPTION_ID = "meal_menu_option_id"
        private const val KEY_MEAL_MENU_KITCHEN_ID = "meal_menu_kitchen_id"
        private const val KEY_MEAL_MENU_SHOW_ON_FREE = "meal_menu_show_on_free_days"
        private const val KEY_MEAL_PRESETS_LAST_FETCH_MS = "meal_menu_presets_last_fetch_ms"
        private const val KEY_MEAL_PRESETS_ETAG = "meal_menu_presets_etag"
        private const val KEY_APP_LANGUAGE = "app_language"
    }
}
