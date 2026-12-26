package fi.kaunokki.v2.data

import android.util.Xml
import org.json.JSONArray
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.time.LocalDate
import java.time.DayOfWeek
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.io.OutputStreamWriter
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import fi.kaunokki.v2.R

data class RemotePresetsResult(
    val notModified: Boolean,
    val updated: String,
    val presets: List<MealMenuPreset>,
    val rawJson: String,
    val etag: String
)

object MealMenuClient {

    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val MAX_MENU_RESPONSE_BYTES = 12 * 1024 * 1024
    private const val USER_AGENT = "Kaunokki/1.0 (Android)"

    private val DATE_FI_RE = Regex("(\\d{1,2})\\.(\\d{1,2})\\.(\\d{4})")
    private val BR_SPLIT_RE = Regex("(?:<br\\s*/?>\\s*)+", RegexOption.IGNORE_CASE)
    private val TRAILING_PARENS_RE = Regex("\\s*\\(([^()]+)\\)\\s*$")
    private val HTML_TAG_RE = Regex("<[^>]+>")
    private val MULTI_SPACE_RE = Regex("\\s+")
    private val AROMI_SELECT_RE = Regex(
        "<select[^>]*id=[\"']MainContent_ShowDinerGroupDropDownList[\"'][^>]*>(.*?)</select>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val OPTION_RE = Regex(
        "<option[^>]*value=[\"']([^\"']+)[\"'][^>]*>(.*?)</option>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val AROMI_RSS_HREF_RE = Regex(
        "href=[\"']([^\"']*Rss\\.aspx[^\"']*)[\"']",
        RegexOption.IGNORE_CASE
    )
    private val AROMI_RESTAURANT_HREF_RE = Regex(
        "href=[\"']([^\"']*Restaurant\\.aspx[^\"']*)[\"']",
        RegexOption.IGNORE_CASE
    )
    private val JAMIX_REST_RE = Regex(
        "/menuservice/rest/haku/menu/(\\d+)/(\\d+)",
        RegexOption.IGNORE_CASE
    )
    private val AROMI_V2_PAGE_RE = Regex(
        "^(https?://[^?#]+?)(?:/_)?/Page(?:/.*)?$",
        RegexOption.IGNORE_CASE
    )
    private val AROMI_V2_SEGMENT_PAGE_RE = Regex(
        "^(.*?)/([^/]+)/Page(?:/.*)?$",
        RegexOption.IGNORE_CASE
    )
    private val AROMI_V2_API_RE = Regex(
        "^(https?://[^?#]+?)/api/Common/Restaurant/RestaurantMeals(?:\\?.*)?$",
        RegexOption.IGNORE_CASE
    )
    private val AROMI_V2_DIET_SPLIT_RE = Regex("\\s*,\\s*")
    private val NUMERIC_ENTITY_RE = Regex("&#(\\d+);")
    private val MEALDOO_PATH_RE = Regex(
        "^(?:/(?:fi|sv|en))?/(?:week|presentation|feedback)/([^/]+)/([^/]+)/([^/]+)/?$",
        RegexOption.IGNORE_CASE
    )
    private val MEALDOO_PORT_IN_URL_RE = Regex("^https?://[^/]+:\\d+", RegexOption.IGNORE_CASE)
    private val ISO_DATE_RE = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    private const val MEALDOO_APP_CONFIG_URL = "https://mealdoo.com/assets/appConfig.json"

    @Volatile
    private var cachedMealdooBackendBaseUrl: String? = null

    fun normalizeUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return ""
        return when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) ->
                "https://" + trimmed.substring(7)
            trimmed.contains(".") -> "https://$trimmed"
            else -> trimmed
        }
    }

    fun detectProvider(rawUrl: String): MealMenuProvider {
        val url = normalizeUrl(rawUrl)
        if (url.isBlank()) return MealMenuProvider.NONE
        val lower = url.lowercase()
        return when {
            lower.contains("aromimenu.cgisaas.fi") || lower.contains("aromiemenus/") ->
                MealMenuProvider.AROMI
            lower.contains("jamix.cloud") &&
                (lower.contains("anro=") || lower.contains("/menuservice/rest/haku/menu/")) ->
                MealMenuProvider.JAMIX
            lower.contains("mealdoo.com/") &&
                (lower.contains("/week/") || lower.contains("/presentation/") || lower.contains("/feedback/")) ->
                MealMenuProvider.MEALDOO
            lower.startsWith("https://") || lower.startsWith("http://") ->
                MealMenuProvider.LINK
            else -> MealMenuProvider.NONE
        }
    }

    fun fetchMenu(
        rawUrl: String,
        preferredOptionId: String = "",
        preferRoundTheClock: Boolean = false,
        preset: MealMenuPreset? = null,
        preferredRestaurantId: String = "",
        preferredCentreName: String = ""
    ): Result<MealMenuBundle> = runCatching {
        val normalized = normalizeUrl(rawUrl)
        require(normalized.isNotBlank()) { KaunokkiStrings.get(R.string.meal_err_url_missing) }

        when (detectProvider(normalized)) {
            MealMenuProvider.AROMI -> fetchAromi(normalized, preferredOptionId, preferRoundTheClock, preset, preferredRestaurantId, preferredCentreName)
            MealMenuProvider.JAMIX -> fetchJamix(normalized, preferredOptionId)
            MealMenuProvider.MEALDOO -> fetchMealdoo(normalized, preferredOptionId, preferRoundTheClock, preset)
            MealMenuProvider.LINK -> MealMenuBundle(
                provider = MealMenuProvider.LINK,
                sourceUrl = normalized,
                kitchenName = runCatching { URI(normalized).host.orEmpty() }.getOrDefault(""),
                selectedOptionId = "",
                selectedOptionLabel = "",
                availableOptions = emptyList(),
                days = emptyMap(),
                fetchedAtEpochMs = System.currentTimeMillis()
            )
            MealMenuProvider.NONE -> error(KaunokkiStrings.get(R.string.meal_err_url_invalid))
        }
    }

    internal fun isAromiV2Url(url: String): Boolean {
        val clean = url.trim()
        return AROMI_V2_PAGE_RE.containsMatchIn(clean) || AROMI_V2_API_RE.containsMatchIn(clean)
    }

    private fun fetchAromi(
        normalizedUrl: String,
        preferredOptionId: String,
        preferRoundTheClock: Boolean,
        preset: MealMenuPreset?,
        preferredRestaurantId: String = "",
        preferredCentreName: String = ""
    ): MealMenuBundle {
        if (isAromiV2Url(normalizedUrl)) {
            return fetchAromiV2(normalizedUrl, preferredOptionId, preferRoundTheClock, preset, preferredRestaurantId, preferredCentreName)
        }
        val lower = normalizedUrl.lowercase()
        var baseDir: String
        var discoveredOptions = emptyList<MealMenuOption>()
        var fallbackOptionId = ""

        if (lower.contains("rss.aspx")) {
            val query = parseQueryParams(normalizedUrl)
            fallbackOptionId = query["id"].orEmpty()
            baseDir = normalizedUrl.substringBefore("?").substringBeforeLast("/")
        } else {
            val (finalUrl, html) = httpGet(normalizedUrl)
            val resolvedHtmlUrl: String
            val pageHtml: String
            val directOptions = parseAromiDinerGroups(html)
            if (directOptions.isNotEmpty() || finalUrl.lowercase().contains("restaurant.aspx")) {
                resolvedHtmlUrl = finalUrl
                pageHtml = html
                discoveredOptions = directOptions
            } else {
                val restHref = AROMI_RESTAURANT_HREF_RE.find(html)?.groupValues?.getOrNull(1)
                if (!restHref.isNullOrBlank()) {
                    val restUrl = resolveRelativeUrl(finalUrl, decodeHtmlEntities(restHref))
                    val (rUrl, rHtml) = httpGet(restUrl)
                    resolvedHtmlUrl = rUrl
                    pageHtml = rHtml
                    discoveredOptions = parseAromiDinerGroups(rHtml)
                } else {
                    resolvedHtmlUrl = finalUrl
                    pageHtml = html
                }
            }

            baseDir = resolvedHtmlUrl.substringBefore("?").substringBeforeLast("/")
            val rssHref = AROMI_RSS_HREF_RE.find(pageHtml)?.groupValues?.getOrNull(1)
            if (!rssHref.isNullOrBlank()) {
                val rssFull = resolveRelativeUrl(resolvedHtmlUrl, decodeHtmlEntities(rssHref))
                baseDir = rssFull.substringBefore("?").substringBeforeLast("/")
                fallbackOptionId = parseQueryParams(rssFull)["id"].orEmpty()
            }
        }

        val selectedOption = pickAromiOption(
            options = discoveredOptions,
            preferredOptionId = preferredOptionId,
            preferRoundTheClock = preferRoundTheClock,
            preset = preset,
            fallbackOptionId = fallbackOptionId
        )
        require(selectedOption.id.isNotBlank()) {
            KaunokkiStrings.get(R.string.meal_err_aromi_no_group)
        }

        val mergedDays = linkedMapOf<String, DayMealMenu>()
        var kitchenName = ""
        for (dateMode in listOf(1, 2)) {
            val rssUrl = "$baseDir/Rss.aspx?Id=${selectedOption.id}&DateMode=$dateMode"
            val res = runCatching { httpGet(rssUrl).second }.getOrNull() ?: continue
            if (res.isBlank() || !res.contains("<rss", ignoreCase = true)) continue
            val (title, parsedDays) = runCatching { parseAromiRssXml(res) }.getOrNull() ?: continue
            if (kitchenName.isBlank() && title.isNotBlank()) {
                kitchenName = title
            }
            parsedDays.forEach { day ->
                mergedDays[day.dateIso] = day
            }
        }

        if (mergedDays.isEmpty()) {
            error(KaunokkiStrings.get(R.string.meal_err_aromi_empty))
        }

        val sourceForBrowser = if (lower.contains("rss.aspx")) {
            "$baseDir/Restaurant.aspx"
        } else {
            normalizedUrl
        }

        return MealMenuBundle(
            provider = MealMenuProvider.AROMI,
            sourceUrl = sourceForBrowser,
            kitchenName = kitchenName.ifBlank { preset?.municipalityName ?: KaunokkiStrings.get(R.string.meal_aromi_default_name) },
            selectedOptionId = selectedOption.id,
            selectedOptionLabel = selectedOption.label,
            availableOptions = discoveredOptions,
            days = mergedDays.toSortedMap(),
            fetchedAtEpochMs = System.currentTimeMillis()
        )
    }

    private fun fetchAromiV2(
        normalizedUrl: String,
        preferredOptionId: String,
        preferRoundTheClock: Boolean,
        preset: MealMenuPreset?,
        preferredRestaurantId: String = "",
        preferredCentreName: String = ""
    ): MealMenuBundle {
        val uri = URI(normalizedUrl)
        val origin = "${uri.scheme}://${uri.authority}"
        val rawPath = uri.rawPath.orEmpty()
        val pageMatch = AROMI_V2_SEGMENT_PAGE_RE.find(rawPath)
        val basePath: String
        val urlSeg: String
        if (pageMatch != null) {
            basePath = pageMatch.groupValues[1].trimEnd('/')
            urlSeg = URLDecoder.decode(pageMatch.groupValues[2], "UTF-8")
        } else {
            val apiPrefix = rawPath.substringBefore("/api/Common/Restaurant/RestaurantMeals").trimEnd('/')
            basePath = apiPrefix.substringBeforeLast('/')
            urlSeg = URLDecoder.decode(apiPrefix.substringAfterLast('/'), "UTF-8").ifBlank { "_" }
        }
        val baseUrl = "$origin$basePath"
        val encUrlSeg = java.net.URLEncoder.encode(urlSeg, "UTF-8").replace("+", "%20")
        val currentPagePath = if (pageMatch != null) rawPath else "$basePath/$encUrlSeg/Page/home"
        val pageReferer = "$origin$currentPagePath"

        // 1. GetPageInfo -> ravintolalistaus ja tyypit
        val infoUrl = "$baseUrl/$encUrlSeg/api/Common/Page/GetPageInfo?currentpage=" +
            java.net.URLEncoder.encode(currentPagePath, "UTF-8")
        val (_, infoBody) = httpGet(infoUrl)
        val pageInfo = JSONObject(infoBody.trimStart('\uFEFF', ' ', '\t', '\r', '\n'))

        val parsedQuery = parseQueryParams(normalizedUrl)
        val availableKitchens = parseAromiV2Restaurants(pageInfo)
        val explicitRestId = preferredRestaurantId.trim()
            .ifBlank { parsedQuery["id"].orEmpty() }
        val fallbackRestId = preset?.defaultOptionId.orEmpty()

        val chosenRest = pickAromiV2Restaurant(
            pageInfo = pageInfo,
            preferredId = explicitRestId,
            urlSegment = urlSeg,
            preferredCentreName = preferredCentreName,
            fallbackId = fallbackRestId
        )
            ?: error(KaunokkiStrings.get(R.string.meal_err_aromi_no_group))

        val restaurantId = chosenRest.optString("Id", "").trim()
        val uniqueCode = chosenRest.optString("UniqueCode", "").trim().ifBlank { urlSeg }
        val restaurantName = cleanText(decodeHtmlEntities(chosenRest.optString("Name", "")))
        require(restaurantId.isNotBlank()) { KaunokkiStrings.get(R.string.meal_err_aromi_no_group) }

        val zone = ZoneId.of("Europe/Helsinki")
        val startDate = LocalDate.now(zone).minusDays(7)
        val endDate = LocalDate.now(zone).plusDays(13)
        val fmt = DateTimeFormatter.ISO_OFFSET_DATE_TIME
        val startIso = startDate.atStartOfDay(zone).format(fmt)
        val endIso = endDate.atStartOfDay(zone).format(fmt)

        val encId = java.net.URLEncoder.encode(restaurantId, "UTF-8")
        val encStart = java.net.URLEncoder.encode(startIso, "UTF-8")
        val encEnd = java.net.URLEncoder.encode(endIso, "UTF-8")
        val encCode = java.net.URLEncoder.encode(uniqueCode, "UTF-8").replace("+", "%20")
        val restReferer = "$baseUrl/$encCode/Page/Restaurant"

        // 2. GetRestaurantPublicDinerGroups -> täysi ryhmäobjekti (dinerGroupId, dietGroupId jne.)
        val dgUrl = "$baseUrl/$encCode/api/GetRestaurantPublicDinerGroups?Id=$encId&StartDate=$encStart&EndDate=$encEnd"
        val (_, dgBody) = httpGet(dgUrl)
        val dgArr = JSONArray(dgBody.trimStart('\uFEFF', ' ', '\t', '\r', '\n'))
        val chosenGroup = pickAromiV2DinerGroup(dgArr, preferredOptionId, preferRoundTheClock)
            ?: error(KaunokkiStrings.get(R.string.meal_err_aromi_no_group))

        // 3. POST RestaurantMeals -> ruokalistadata JSONina
        val postUrl = "$baseUrl/$encCode/api/Common/Restaurant/RestaurantMeals?Id=$encId&StartDate=$encStart&EndDate=$encEnd"
        val payload = toCamelCaseDinerGroupJson(chosenGroup).toString()
        val mealsBody = httpPostJson(postUrl, payload, referer = restReferer.ifBlank { pageReferer })
        val parsedDays = parseAromiV2MealsJson(mealsBody)
        if (parsedDays.isEmpty()) {
            error(KaunokkiStrings.get(R.string.meal_err_aromi_empty))
        }

        val mergedDays = linkedMapOf<String, DayMealMenu>()
        parsedDays.forEach { mergedDays[it.dateIso] = it }

        val options = mutableListOf<MealMenuOption>()
        for (i in 0 until dgArr.length()) {
            val g = dgArr.optJSONObject(i) ?: continue
            val gId = g.optString("Id", "").trim()
            val gName = cleanText(decodeHtmlEntities(g.optString("Name", "")))
            if (gId.isNotBlank() && gName.isNotBlank()) {
                options.add(MealMenuOption(id = gId, label = gName))
            }
        }
        val selectedGroupId = chosenGroup.optString("Id", "").trim().ifBlank { restaurantId }
        val selectedGroupLabel = cleanText(decodeHtmlEntities(chosenGroup.optString("Name", "")))

        return MealMenuBundle(
            provider = MealMenuProvider.AROMI,
            sourceUrl = restReferer,
            kitchenName = restaurantName.ifBlank { preset?.municipalityName ?: "Aromi" },
            selectedOptionId = selectedGroupId,
            selectedOptionLabel = selectedGroupLabel,
            availableOptions = options,
            availableKitchens = availableKitchens,
            selectedKitchenId = restaurantId,
            days = mergedDays.toSortedMap(),
            fetchedAtEpochMs = System.currentTimeMillis()
        )
    }

    private fun isAromiV2DaycareRestaurant(
        restaurant: JSONObject,
        daycareTypeIds: Set<String>
    ): Boolean {
        val typeId = restaurant.optString("BcRestaurantTypeId", "").trim().lowercase()
        if (typeId.isNotBlank() && typeId in daycareTypeIds) return true
        val blob = "${restaurant.optString("Name", "")} ${restaurant.optString("UniqueCode", "")}".lowercase()
        val excluded = blob.contains("koulu") ||
            blob.contains("lukio") ||
            blob.contains("yliopisto") ||
            blob.contains("ammatti") ||
            blob.contains("palvelukeskus") ||
            blob.contains("hoivakoti") ||
            blob.contains("asumisyksikk") ||
            blob.contains("senior") ||
            blob.contains("henkilöstöravintola") ||
            blob.contains("henkilostoravintola") ||
            blob.contains("terveyskeskus") ||
            blob.contains("sairaala") ||
            blob.contains("työkeskus") ||
            blob.contains("tyokeskus")
        if (excluded) return false
        return MealMenuPresets.isDaycareKeyword(blob)
    }

    private fun parseAromiV2Restaurants(pageInfo: JSONObject): List<MealMenuOption> {
        val restArr = pageInfo.optJSONArray("Restaurants") ?: return emptyList()
        val daycareTypeIds = mutableSetOf<String>()
        val typesArr = pageInfo.optJSONArray("RestaurantTypes")
        if (typesArr != null) {
            for (i in 0 until typesArr.length()) {
                val t = typesArr.optJSONObject(i) ?: continue
                val blob = "${t.optString("Name", "")} ${t.optString("UniqueCode", "")}".lowercase()
                if (MealMenuPresets.isDaycareKeyword(blob)) {
                    t.optString("Id", "").trim().lowercase().takeIf { it.isNotBlank() }?.let { daycareTypeIds.add(it) }
                }
            }
        }
        val allActive = mutableListOf<MealMenuOption>()
        val filtered = mutableListOf<MealMenuOption>()
        for (i in 0 until restArr.length()) {
            val r = restArr.optJSONObject(i) ?: continue
            if (r.optBoolean("Passive", false)) continue
            val id = r.optString("Id", "").trim()
            val name = cleanText(decodeHtmlEntities(r.optString("Name", "")))
            if (id.isBlank() || name.isBlank()) continue
            val opt = MealMenuOption(id = id, label = name)
            allActive.add(opt)
            if (isAromiV2DaycareRestaurant(r, daycareTypeIds)) {
                filtered.add(opt)
            }
        }
        val chosen = if (filtered.isNotEmpty()) filtered else allActive
        return chosen.sortedBy { it.label.lowercase() }
    }

    private fun pickAromiV2Restaurant(
        pageInfo: JSONObject,
        preferredId: String,
        urlSegment: String,
        preferredCentreName: String = "",
        fallbackId: String = ""
    ): JSONObject? {
        val restArr = pageInfo.optJSONArray("Restaurants") ?: return null
        val active = mutableListOf<JSONObject>()
        for (i in 0 until restArr.length()) {
            val r = restArr.optJSONObject(i) ?: continue
            if (!r.optBoolean("Passive", false)) active.add(r)
        }
        if (active.isEmpty()) return null
        // 1. Käyttäjän käsin valitsema tai URL:n id
        if (preferredId.isNotBlank()) {
            active.firstOrNull { it.optString("Id", "").equals(preferredId, ignoreCase = true) }?.let { return it }
        }
        // 2. URL:n suora UniqueCode-segmentti (esim. TOHMAVA)
        if (urlSegment.isNotBlank() && urlSegment != "_") {
            active.firstOrNull { it.optString("UniqueCode", "").equals(urlSegment, ignoreCase = true) }?.let { return it }
        }
        val daycareTypeIds = mutableSetOf<String>()
        val typesArr = pageInfo.optJSONArray("RestaurantTypes")
        if (typesArr != null) {
            for (i in 0 until typesArr.length()) {
                val t = typesArr.optJSONObject(i) ?: continue
                val blob = "${t.optString("Name", "")} ${t.optString("UniqueCode", "")}".lowercase()
                if (MealMenuPresets.isDaycareKeyword(blob)) {
                    t.optString("Id", "").trim().lowercase().takeIf { it.isNotBlank() }?.let { daycareTypeIds.add(it) }
                }
            }
        }
        // 3. Automaattinen täsmäytys lapsen päiväkodin nimen perusteella
        if (preferredCentreName.isNotBlank()) {
            matchAromiV2RestaurantByName(active, preferredCentreName, daycareTypeIds)?.let { return it }
        }
        // 4. Esiasetuksen oletuskeittiö (fallback, jos nimitäsmäytys ei osunut)
        if (fallbackId.isNotBlank()) {
            active.firstOrNull { it.optString("Id", "").equals(fallbackId, ignoreCase = true) }?.let { return it }
        }
        active.firstOrNull { it.optString("BcRestaurantTypeId", "").trim().lowercase() in daycareTypeIds }?.let { return it }
        active.firstOrNull {
            val blob = "${it.optString("Name", "")} ${it.optString("UniqueCode", "")}".lowercase()
            MealMenuPresets.isDaycareKeyword(blob)
        }?.let { return it }
        return active.first()
    }

    private fun matchAromiV2RestaurantByName(
        active: List<JSONObject>,
        preferredCentreName: String,
        daycareTypeIds: Set<String>
    ): JSONObject? {
        val genericWords = setOf(
            "päiväkoti", "paivakoti", "päiväkodin", "paivakodin",
            "päivähoito", "paivahoito", "varhaiskasvatus", "vuorohoito",
            "vuoropäiväkoti", "vuoropaivakoti", "ryhmäperhepäivähoito",
            "ryhmaperhepaivahoito", "ryhmis", "esiopetus", "daghem",
            "förskola", "forskola", "pk", "keittiö", "keittio", "ravintola",
            "yksikkö", "yksikko", "toimipiste"
        )
        fun norm(raw: String): String =
            raw.lowercase()
                .replace(Regex("[^a-zåäö0-9]+"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
        fun meaningfulTokens(raw: String): List<String> =
            norm(raw).split(" ").filter { it.length >= 3 && it !in genericWords }
        fun commonPrefixLen(a: String, b: String): Int {
            val n = minOf(a.length, b.length)
            var i = 0
            while (i < n && a[i] == b[i]) i++
            return i
        }
        fun tokenMatches(a: String, b: String): Boolean {
            if (a == b) return true
            if (a.length >= 4 && b.length >= 4) {
                if (a.startsWith(b) || b.startsWith(a)) return true
                val cp = commonPrefixLen(a, b)
                if (cp >= 5 && cp >= minOf(a.length, b.length) - 2) return true
            }
            return false
        }

        val nc = norm(preferredCentreName)
        val tc = meaningfulTokens(preferredCentreName)
        if (nc.isBlank() || tc.isEmpty()) return null
        val sc = tc.joinToString(" ")

        var bestRest: JSONObject? = null
        var bestScore = 0
        for (r in active) {
            val rName = cleanText(decodeHtmlEntities(r.optString("Name", "")))
            val nr = norm(rName)
            if (nr.isBlank()) continue
            val tr = meaningfulTokens(rName)
            if (tr.isEmpty()) continue
            val sr = tr.joinToString(" ")

            var score = when {
                nc == nr -> 100
                sc == sr -> 90
                sc.length >= 4 && sr.length >= 4 && (sc in sr || sr in sc) -> 80
                else -> {
                    val matched = tc.count { a -> tr.any { b -> tokenMatches(a, b) } }
                    if (matched == 0) {
                        0
                    } else {
                        val strong = tc.any { a -> a.length >= 4 && tr.any { b -> tokenMatches(a, b) } }
                        if (!strong && matched < tc.size) 0
                        else 40 + ((matched * 100) / maxOf(tc.size, tr.size)) / 2
                    }
                }
            }
            if (score > 0 && isAromiV2DaycareRestaurant(r, daycareTypeIds)) {
                score += 5
            }
            if (score > bestScore) {
                bestScore = score
                bestRest = r
            }
        }
        return if (bestScore >= 50) bestRest else null
    }

    private fun pickAromiV2DinerGroup(
        dgArr: JSONArray,
        preferredOptionId: String,
        preferRoundTheClock: Boolean
    ): JSONObject? {
        val list = mutableListOf<JSONObject>()
        for (i in 0 until dgArr.length()) {
            dgArr.optJSONObject(i)?.let { list.add(it) }
        }
        if (list.isEmpty()) return null
        if (preferredOptionId.isNotBlank()) {
            list.firstOrNull {
                it.optString("Id", "").equals(preferredOptionId, ignoreCase = true) ||
                    it.optString("DinerGroupId", "").equals(preferredOptionId, ignoreCase = true)
            }?.let { return it }
        }
        if (preferRoundTheClock) {
            list.firstOrNull {
                "${it.optString("Name", "")} ${it.optString("UniqueCode", "")}".contains("vuorohoito", ignoreCase = true)
            }?.let { return it }
        }
        list.firstOrNull {
            val blob = "${it.optString("Name", "")} ${it.optString("UniqueCode", "")}".lowercase()
            MealMenuPresets.isDaycareKeyword(blob)
        }?.let { return it }
        return list.first()
    }

    private fun toCamelCaseDinerGroupJson(src: JSONObject): JSONObject {
        val out = JSONObject()
        val keys = src.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val ck = if (k.isNotEmpty()) k[0].lowercaseChar() + k.substring(1) else k
            val v = src.opt(k)
            if (ck == "suitabilityDietIds" && (v == null || v == JSONObject.NULL)) {
                out.put(ck, JSONArray())
            } else {
                out.put(ck, v)
            }
        }
        return out
    }

    internal fun parseAromiV2MealsJson(jsonText: String): List<DayMealMenu> {
        val clean = jsonText.trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        if (!clean.startsWith("[")) return emptyList()
        val arr = JSONArray(clean)
        val out = mutableListOf<DayMealMenu>()

        for (i in 0 until arr.length()) {
            val dayObj = arr.optJSONObject(i) ?: continue
            if (!dayObj.optBoolean("IsDinerGroupAvailable", true)) continue

            val dateIso = extractAromiV2DateIso(dayObj) ?: continue
            val mealsArr = dayObj.optJSONArray("Meals") ?: continue
            val mealEntries = mutableListOf<Pair<Int, MealSection>>()

            for (mIdx in 0 until mealsArr.length()) {
                val mObj = mealsArr.optJSONObject(mIdx) ?: continue
                val mealName = if (mObj.isNull("MealName")) "" else cleanText(decodeHtmlEntities(mObj.optString("MealName", "").let { if (it.equals("null", ignoreCase = true)) "" else it }))
                if (mealName.isBlank()) continue
                val mealOrder = mObj.optInt("IndexNumber", mIdx)

                val dishesArr = mObj.optJSONArray("Dishes") ?: JSONArray()
                val dishes = mutableListOf<MealDish>()
                for (dIdx in 0 until dishesArr.length()) {
                    val dObj = dishesArr.optJSONObject(dIdx) ?: continue
                    val dishName = if (dObj.isNull("DishName")) "" else cleanText(decodeHtmlEntities(dObj.optString("DishName", "").let { if (it.equals("null", ignoreCase = true)) "" else it }))
                    if (dishName.isBlank()) continue

                    val dietRaw = listOf("DietDetails", "DishDietDetails", "DishDiets")
                        .firstNotNullOfOrNull { key ->
                            if (dObj.isNull(key)) null
                            else dObj.optString(key, "").trim()
                                .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                        }.orEmpty()
                    val diets = decodeHtmlEntities(dietRaw)
                        .split(AROMI_V2_DIET_SPLIT_RE)
                        .map { cleanText(it) }
                        .filter { it.isNotBlank() && !it.equals("null", ignoreCase = true) }

                    val ingredientsRaw = if (dObj.isNull("DishIngredients")) ""
                    else dObj.optString("DishIngredients", "").trim()
                        .takeIf { !it.equals("null", ignoreCase = true) }.orEmpty()
                    val ingredients = if (ingredientsRaw.isBlank()) ""
                    else cleanText(HTML_TAG_RE.replace(decodeHtmlEntities(ingredientsRaw), ""))
                    dishes.add(MealDish(name = dishName, diets = diets, ingredients = ingredients))
                }
                if (dishes.isNotEmpty()) {
                    mealEntries.add(mealOrder to MealSection(title = mealName, dishes = dishes))
                }
            }
            if (mealEntries.isNotEmpty()) {
                val sortedMeals = mealEntries.sortedBy { it.first }.map { it.second }
                out.add(DayMealMenu(dateIso = dateIso, meals = sortedMeals))
            }
        }
        return out
    }

    private fun extractAromiV2DateIso(dayObj: JSONObject): String? {
        for (key in listOf("DateOffset", "Date")) {
            val raw = dayObj.optString(key, "").trim()
            if (raw.length >= 10) {
                val prefix = raw.substring(0, 10)
                runCatching { LocalDate.parse(prefix) }.getOrNull()?.let { return it.toString() }
            }
        }
        val menuDate = dayObj.optString("MenuDate", "").trim()
        val m = DATE_FI_RE.find(menuDate) ?: return null
        val d = m.groupValues[1].toIntOrNull() ?: return null
        val mo = m.groupValues[2].toIntOrNull() ?: return null
        val y = m.groupValues[3].toIntOrNull() ?: return null
        return runCatching { LocalDate.of(y, mo, d).toString() }.getOrNull()
    }

    private data class MealHttpResponse(
        val finalUrl: String,
        val code: Int,
        val body: String,
        val etag: String
    )

    private fun executeHttpRequest(
        urlString: String,
        method: String = "GET",
        accept: String = "application/json, application/rss+xml, application/xml, text/xml, text/html;q=0.9, */*;q=0.8",
        jsonBody: String? = null,
        referer: String = "",
        ifNoneMatch: String = "",
        allowNotModified: Boolean = false,
        maxBytes: Int = MAX_MENU_RESPONSE_BYTES,
        forPresets: Boolean = false
    ): MealHttpResponse {
        var current = urlString.trim()
        require(current.startsWith("https://", ignoreCase = true)) {
            KaunokkiStrings.get(if (forPresets) R.string.presets_err_https_only else R.string.meal_err_https_only)
        }
        repeat(5) {
            require(current.startsWith("https://", ignoreCase = true)) {
                KaunokkiStrings.get(if (forPresets) R.string.presets_err_redirect_https else R.string.meal_err_redirect_https)
            }
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", accept)
                if (jsonBody != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                if (referer.isNotBlank()) {
                    setRequestProperty("Referer", referer)
                }
                if (ifNoneMatch.isNotBlank()) {
                    setRequestProperty("If-None-Match", ifNoneMatch)
                }
            }
            try {
                if (jsonBody != null) {
                    OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                        writer.write(jsonBody)
                        writer.flush()
                    }
                }
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location")
                    if (!loc.isNullOrBlank()) {
                        current = resolveRelativeUrl(current, loc)
                        return@repeat
                    }
                }
                if (allowNotModified && code == HttpURLConnection.HTTP_NOT_MODIFIED) {
                    return MealHttpResponse(
                        finalUrl = current,
                        code = code,
                        body = "",
                        etag = conn.getHeaderField("ETag").orEmpty().ifBlank { ifNoneMatch }
                    )
                }
                if (code == 429) {
                    val waitLabel = parseRetryAfterLabel(conn.getHeaderField("Retry-After"))
                    if (waitLabel != null) {
                        error(KaunokkiStrings.get(if (forPresets) R.string.presets_err_rate_limit_wait else R.string.meal_err_rate_limit_wait, waitLabel))
                    } else {
                        error(KaunokkiStrings.get(if (forPresets) R.string.presets_err_rate_limit else R.string.meal_err_rate_limit))
                    }
                }
                if (code !in 200..299) {
                    error(KaunokkiStrings.get(if (forPresets) R.string.presets_err_http else R.string.meal_err_http, code))
                }
                val out = ByteArrayOutputStream()
                conn.inputStream.use { input ->
                    val buf = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > maxBytes) {
                            error(KaunokkiStrings.get(if (forPresets) R.string.presets_err_too_large else R.string.meal_err_too_large))
                        }
                        out.write(buf, 0, n)
                    }
                }
                val body = String(out.toByteArray(), Charsets.UTF_8).trimStart('\uFEFF')
                return MealHttpResponse(
                    finalUrl = current,
                    code = code,
                    body = body,
                    etag = conn.getHeaderField("ETag").orEmpty()
                )
            } finally {
                conn.disconnect()
            }
        }
        error(KaunokkiStrings.get(if (forPresets) R.string.presets_err_too_many_redirects else R.string.meal_err_too_many_redirects))
    }

    private fun httpPostJson(urlString: String, jsonBody: String, referer: String): String =
        executeHttpRequest(
            urlString = urlString,
            method = "POST",
            accept = "application/json, text/plain, */*",
            jsonBody = jsonBody,
            referer = referer
        ).body

    private fun pickAromiOption(
        options: List<MealMenuOption>,
        preferredOptionId: String,
        preferRoundTheClock: Boolean,
        preset: MealMenuPreset?,
        fallbackOptionId: String
    ): MealMenuOption {
        if (options.isNotEmpty()) {
            if (preferredOptionId.isNotBlank()) {
                options.firstOrNull { it.id.equals(preferredOptionId, ignoreCase = true) }?.let { return it }
            }
            if (preferRoundTheClock) {
                preset?.roundTheClockOptionId?.takeIf { it.isNotBlank() }?.let { rtcId ->
                    options.firstOrNull { it.id.equals(rtcId, ignoreCase = true) }?.let { return it }
                }
                options.firstOrNull { it.label.contains("vuorohoito", ignoreCase = true) }?.let { return it }
            }
            preset?.defaultOptionId?.takeIf { it.isNotBlank() }?.let { defId ->
                options.firstOrNull { it.id.equals(defId, ignoreCase = true) }?.let { return it }
            }
            options.firstOrNull {
                it.label.contains("päiväkoti", ignoreCase = true) ||
                    it.label.contains("paivakoti", ignoreCase = true)
            }?.let { return it }
            return options.first()
        }

        val id = when {
            preferredOptionId.isNotBlank() -> preferredOptionId
            preferRoundTheClock && !preset?.roundTheClockOptionId.isNullOrBlank() ->
                preset!!.roundTheClockOptionId
            !preset?.defaultOptionId.isNullOrBlank() -> preset!!.defaultOptionId
            else -> fallbackOptionId
        }
        return MealMenuOption(id = id, label = "")
    }

    internal fun parseAromiDinerGroups(html: String): List<MealMenuOption> {
        val selectBlock = AROMI_SELECT_RE.find(html)?.groupValues?.getOrNull(1) ?: return emptyList()
        val out = mutableListOf<MealMenuOption>()
        for (match in OPTION_RE.findAll(selectBlock)) {
            val id = match.groupValues[1].trim()
            val label = cleanText(decodeHtmlEntities(match.groupValues[2]))
            if (id.isNotBlank() && label.isNotBlank() && !label.startsWith("-")) {
                out.add(MealMenuOption(id = id, label = label))
            }
        }
        return out
    }

    internal fun parseAromiRssXml(xml: String): Pair<String, List<DayMealMenu>> {
        val trimmed = xml.trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        val ltIdx = trimmed.indexOf('<')
        val cleanXml = if (ltIdx > 0) trimmed.substring(ltIdx) else trimmed
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(cleanXml))

        var kitchenTitle = ""
        var inItem = false
        var currentTag = ""
        var itemTitle = ""
        var itemDesc = ""
        val days = mutableListOf<DayMealMenu>()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    currentTag = parser.name.orEmpty().lowercase()
                    if (currentTag == "item") {
                        inItem = true
                        itemTitle = ""
                        itemDesc = ""
                    }
                }
                XmlPullParser.TEXT, XmlPullParser.CDSECT -> {
                    val txt = parser.text.orEmpty()
                    if (!inItem && currentTag == "title" && kitchenTitle.isBlank()) {
                        kitchenTitle = txt.trim().removePrefix("RSS:").trim()
                    } else if (inItem) {
                        when (currentTag) {
                            "title" -> itemTitle += txt
                            "description" -> itemDesc += txt
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = parser.name.orEmpty().lowercase()
                    if (tag == "item" && inItem) {
                        parseAromiDayItem(itemTitle, itemDesc)?.let { days.add(it) }
                        inItem = false
                    }
                    currentTag = ""
                }
            }
            event = parser.next()
        }
        return kitchenTitle to days
    }

    private fun parseAromiDayItem(title: String, description: String): DayMealMenu? {
        val m = DATE_FI_RE.find(title) ?: return null
        val day = m.groupValues[1].toIntOrNull() ?: return null
        val month = m.groupValues[2].toIntOrNull() ?: return null
        val year = m.groupValues[3].toIntOrNull() ?: return null
        val dateIso = runCatching { LocalDate.of(year, month, day).toString() }.getOrNull() ?: return null

        val sections = mutableListOf<MealSection>()
        for (rawBlock in BR_SPLIT_RE.split(description)) {
            val block = rawBlock.trim()
            val colonIdx = block.indexOf(':')
            if (colonIdx <= 0) continue
            val mealTitle = cleanText(decodeHtmlEntities(block.substring(0, colonIdx)))
            val dishesRaw = decodeHtmlEntities(block.substring(colonIdx + 1))
            val dishes = splitOutsideParens(dishesRaw).mapNotNull { rawDish ->
                val cleaned = cleanText(rawDish)
                if (cleaned.isBlank()) return@mapNotNull null
                val dm = TRAILING_PARENS_RE.find(cleaned)
                if (dm != null) {
                    val tokens = dm.groupValues[1].split(",").map { it.trim() }.filter { it.isNotBlank() }
                    val looksLikeDiets = tokens.isNotEmpty() && tokens.all { tok ->
                        tok.length <= 4 && tok.all { ch -> ch.isUpperCase() || ch.isDigit() || ch == '*' || ch == '+' || ch == '-' }
                    }
                    if (looksLikeDiets) {
                        val dishName = cleaned.substring(0, dm.range.first).trim()
                        if (dishName.isNotBlank()) {
                            return@mapNotNull MealDish(name = dishName, diets = tokens)
                        }
                    }
                }
                MealDish(name = cleaned)
            }
            if (mealTitle.isNotBlank() && dishes.isNotEmpty()) {
                sections.add(MealSection(title = mealTitle, dishes = dishes))
            }
        }
        if (sections.isEmpty()) return null
        return DayMealMenu(dateIso = dateIso, meals = sections)
    }

    private fun fetchJamix(normalizedUrl: String, preferredOptionId: String): MealMenuBundle {
        val restMatch = JAMIX_REST_RE.find(normalizedUrl)
        val query = parseQueryParams(normalizedUrl)
        val anro: String
        val kitchenId: String
        val urlMenuType = query["mt"].orEmpty()

        if (restMatch != null) {
            anro = restMatch.groupValues[1]
            kitchenId = restMatch.groupValues[2]
        } else {
            anro = query["anro"].orEmpty()
            kitchenId = query["k"].orEmpty()
            require(anro.isNotBlank() && kitchenId.isNotBlank()) {
                KaunokkiStrings.get(R.string.meal_err_jamix_missing_kitchen)
            }
        }

        val apiUrl = "https://fi.jamix.cloud/apps/menuservice/rest/haku/menu/$anro/$kitchenId?lang=fi"
        val jsonText = httpGet(apiUrl).second
        return parseJamixJson(
            jsonText = jsonText,
            sourceUrl = "https://fi.jamix.cloud/apps/menu/?anro=$anro&k=$kitchenId" +
                if (urlMenuType.isNotBlank()) "&mt=$urlMenuType" else "",
            preferredOptionId = preferredOptionId.ifBlank { urlMenuType }
        )
    }

    internal fun parseJamixJson(
        jsonText: String,
        sourceUrl: String,
        preferredOptionId: String
    ): MealMenuBundle {
        val arr = JSONArray(jsonText)
        if (arr.length() == 0) error(KaunokkiStrings.get(R.string.meal_err_jamix_empty))
        val kitchen = arr.getJSONObject(0)
        val kitchenName = kitchen.optString("kitchenName", "").trim()
        val menuTypesArr = kitchen.optJSONArray("menuTypes")
            ?: error(KaunokkiStrings.get(R.string.meal_err_jamix_no_types))

        val options = mutableListOf<MealMenuOption>()
        for (i in 0 until menuTypesArr.length()) {
            val mt = menuTypesArr.optJSONObject(i) ?: continue
            val id = mt.optInt("menuTypeId", -1)
            val name = mt.optString("menuTypeName", "").trim()
            if (id >= 0 && name.isNotBlank()) {
                options.add(MealMenuOption(id = id.toString(), label = name))
            }
        }

        val chosenOption = when {
            preferredOptionId.isNotBlank() ->
                options.firstOrNull { it.id == preferredOptionId } ?: options.firstOrNull()
            else ->
                options.firstOrNull {
                    it.label.contains("päiväkoti", ignoreCase = true) ||
                        it.label.contains("varhaiskasvatus", ignoreCase = true)
                } ?: options.firstOrNull()
        } ?: error(KaunokkiStrings.get(R.string.meal_err_jamix_type_not_found))

        val chosenObj = (0 until menuTypesArr.length())
            .mapNotNull { menuTypesArr.optJSONObject(it) }
            .firstOrNull { it.optInt("menuTypeId", -1).toString() == chosenOption.id }
            ?: menuTypesArr.getJSONObject(0)

        val daysMap = linkedMapOf<String, DayMealMenu>()
        val menusArr = chosenObj.optJSONArray("menus") ?: JSONArray()
        for (mi in 0 until menusArr.length()) {
            val menuObj = menusArr.optJSONObject(mi) ?: continue
            val daysArr = menuObj.optJSONArray("days") ?: continue
            for (di in 0 until daysArr.length()) {
                val dayObj = daysArr.optJSONObject(di) ?: continue
                val dateInt = dayObj.optInt("date", 0)
                if (dateInt < 20000101) continue
                val y = dateInt / 10000
                val m = (dateInt % 10000) / 100
                val d = dateInt % 100
                val dateIso = runCatching { LocalDate.of(y, m, d).toString() }.getOrNull() ?: continue

                val mealOptsArr = dayObj.optJSONArray("mealoptions") ?: continue
                val rawSections = mutableListOf<Pair<Int, MealSection>>()
                for (oi in 0 until mealOptsArr.length()) {
                    val optObj = mealOptsArr.optJSONObject(oi) ?: continue
                    val mealTitle = optObj.optString("name", "").trim()
                    val orderNum = optObj.optInt("orderNumber", oi)
                    val itemsArr = optObj.optJSONArray("menuItems") ?: continue
                    val rawDishes = mutableListOf<Pair<Int, MealDish>>()
                    for (ii in 0 until itemsArr.length()) {
                        val itemObj = itemsArr.optJSONObject(ii) ?: continue
                        val dishName = cleanText(itemObj.optString("name", ""))
                        if (dishName.isBlank()) continue
                        val itemOrder = itemObj.optInt("orderNumber", ii)
                        val diets = itemObj.optString("diets", "")
                            .split(",")
                            .map { it.trim() }
                            .filter { it.isNotBlank() && it.length <= 4 }
                        val ingredients = cleanText(
                            HTML_TAG_RE.replace(itemObj.optString("ingredients", ""), "")
                        )
                        rawDishes.add(itemOrder to MealDish(dishName, diets, ingredients))
                    }
                    val dishes = rawDishes.sortedBy { it.first }.map { it.second }
                    if (mealTitle.isNotBlank() && dishes.isNotEmpty()) {
                        rawSections.add(orderNum to MealSection(mealTitle, dishes))
                    }
                }
                val sections = rawSections.sortedBy { it.first }.map { it.second }
                if (sections.isNotEmpty()) {
                    daysMap[dateIso] = DayMealMenu(dateIso = dateIso, meals = sections)
                }
            }
        }

        if (daysMap.isEmpty()) {
            error(KaunokkiStrings.get(R.string.meal_err_jamix_no_meals))
        }

        return MealMenuBundle(
            provider = MealMenuProvider.JAMIX,
            sourceUrl = sourceUrl,
            kitchenName = kitchenName.ifBlank { KaunokkiStrings.get(R.string.meal_jamix_default_name) },
            selectedOptionId = chosenOption.id,
            selectedOptionLabel = chosenOption.label,
            availableOptions = options,
            days = daysMap.toSortedMap(),
            fetchedAtEpochMs = System.currentTimeMillis()
        )
    }

    private fun fetchMealdoo(
        normalizedUrl: String,
        preferredOptionId: String,
        preferRoundTheClock: Boolean,
        preset: MealMenuPreset?
    ): MealMenuBundle {
        val uri = runCatching { URI(normalizedUrl) }.getOrNull()
        val rawPath = uri?.rawPath.orEmpty()
        val pathMatch = MEALDOO_PATH_RE.find(rawPath)
            ?: error(KaunokkiStrings.get(R.string.meal_err_mealdoo_invalid_url))

        val tenant = safeDecodeUrlPart(pathMatch.groupValues[1])
        val site = safeDecodeUrlPart(pathMatch.groupValues[2])
        val urlMenu = safeDecodeUrlPart(pathMatch.groupValues[3])
        if (tenant.isBlank() || site.isBlank() || urlMenu.isBlank()) {
            error(KaunokkiStrings.get(R.string.meal_err_mealdoo_invalid_url))
        }

        val query = parseQueryParams(normalizedUrl)
        val lang = pickMealdooLanguage(query["lang"])
        val backendBase = resolveMealdooBackendBaseUrl()
        val encTenant = encodeMealdooSegment(tenant)
        val encSite = encodeMealdooSegment(site)

        // 1. Hae kohteen saatavilla olevat ruokalistat (esim. päivähoito / vuorohoito)
        val availableOptions = runCatching {
            val menusUrl = "$backendBase/publicmenu/menus/$encTenant/$encSite/"
            val menusResp = executeHttpRequest(urlString = menusUrl, accept = "application/json")
            parseMealdooMenusJson(menusResp.body, lang)
        }.getOrDefault(emptyList())

        val chosenOption = pickMealdooOption(
            options = availableOptions,
            urlMenu = urlMenu,
            preferredOptionId = preferredOptionId,
            preferRoundTheClock = preferRoundTheClock,
            preset = preset
        )
        val effectiveOptions = if (availableOptions.isNotEmpty()) availableOptions else listOf(chosenOption)
        val encMenu = encodeMealdooSegment(chosenOption.id)

        // 2. Hae edellinen, kuluva ja seuraava viikko yhdellä kutsulla (21 pv), varalla 2 viikkoa (14 pv)
        val zone = ZoneId.of("Europe/Helsinki")
        val currentMonday = LocalDate.now(zone).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val threeWeekDates = (0L until 21L).map { currentMonday.minusWeeks(1).plusDays(it).toString() }
        val parsedDays = runCatching {
            val datesUrl = "$backendBase/publicmenu/dates/$encTenant/$encSite/?menu=$encMenu&dates=${threeWeekDates.joinToString(",")}"
            val resp = executeHttpRequest(urlString = datesUrl, accept = "application/json")
            parseMealdooDatesJson(resp.body, lang)
        }.getOrElse {
            val twoWeekDates = (0L until 14L).map { currentMonday.plusDays(it).toString() }
            val datesUrl = "$backendBase/publicmenu/dates/$encTenant/$encSite/?menu=$encMenu&dates=${twoWeekDates.joinToString(",")}"
            val resp = executeHttpRequest(urlString = datesUrl, accept = "application/json")
            parseMealdooDatesJson(resp.body, lang)
        }

        if (parsedDays.isEmpty()) {
            error(KaunokkiStrings.get(R.string.meal_err_mealdoo_empty))
        }

        val mergedDays = linkedMapOf<String, DayMealMenu>()
        parsedDays.forEach { mergedDays[it.dateIso] = it }

        val fallbackName = tenant.replaceFirstChar { it.uppercaseChar() }
            .ifBlank { KaunokkiStrings.get(R.string.meal_mealdoo_default_name) }
        val kitchenName = preset?.municipalityName?.takeIf { it.isNotBlank() } ?: fallbackName
        val sourceUrl = "https://mealdoo.com/$lang/week/$encTenant/$encSite/$encMenu"

        return MealMenuBundle(
            provider = MealMenuProvider.MEALDOO,
            sourceUrl = sourceUrl,
            kitchenName = kitchenName,
            selectedOptionId = chosenOption.id,
            selectedOptionLabel = chosenOption.label,
            availableOptions = effectiveOptions,
            days = mergedDays.toSortedMap(),
            fetchedAtEpochMs = System.currentTimeMillis()
        )
    }

    private fun resolveMealdooBackendBaseUrl(): String {
        cachedMealdooBackendBaseUrl?.let { return it }
        val resp = executeHttpRequest(
            urlString = MEALDOO_APP_CONFIG_URL,
            accept = "application/json"
        )
        val obj = runCatching { JSONObject(resp.body.trim()) }.getOrNull()
            ?: error(KaunokkiStrings.get(R.string.meal_err_mealdoo_config))
        val rawUrl = if (obj.isNull("backendUrl")) "" else obj.optString("backendUrl", "").trim().trimEnd('/')
        if (rawUrl.isBlank()) {
            error(KaunokkiStrings.get(R.string.meal_err_mealdoo_config))
        }
        val normalizedBase = when {
            rawUrl.startsWith("https://", ignoreCase = true) -> rawUrl
            rawUrl.startsWith("http://", ignoreCase = true) -> "https://" + rawUrl.substring(7)
            else -> "https://$rawUrl"
        }
        val port = if (obj.isNull("backendPort")) "" else obj.optString("backendPort", "").trim()
        val hasPort = MEALDOO_PORT_IN_URL_RE.containsMatchIn(normalizedBase)
        val resolved = if (!hasPort && port.isNotBlank() && port != "443" && port != "0") {
            "$normalizedBase:$port"
        } else {
            normalizedBase
        }
        cachedMealdooBackendBaseUrl = resolved
        return resolved
    }

    private fun pickMealdooLanguage(queryLang: String?): String {
        val allowed = setOf("fi", "sv", "en")
        val q = queryLang?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (q in allowed) return q
        val appLang = Locale.getDefault().language.lowercase(Locale.ROOT)
        if (appLang in allowed) return appLang
        return "fi"
    }

    private fun safeDecodeUrlPart(raw: String): String =
        runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw).trim()

    private fun encodeMealdooSegment(raw: String): String =
        java.net.URLEncoder.encode(safeDecodeUrlPart(raw), "UTF-8").replace("+", "%20")

    internal fun parseMealdooMenusJson(jsonText: String, preferredLang: String = "fi"): List<MealMenuOption> {
        val trimmed = jsonText.trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        if (!trimmed.startsWith("[")) return emptyList()
        val arr = JSONArray(trimmed)
        val out = mutableListOf<MealMenuOption>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val publishUrl = if (obj.isNull("publishUrl")) "" else safeDecodeUrlPart(obj.optString("publishUrl", ""))
            if (publishUrl.isBlank()) continue
            val label = pickMealdooLocalized(obj.optJSONArray("menuNames"), preferredLang, "name")
                .ifBlank { publishUrl }
            out.add(MealMenuOption(id = publishUrl, label = label))
        }
        return out
    }

    private fun pickMealdooOption(
        options: List<MealMenuOption>,
        urlMenu: String,
        preferredOptionId: String,
        preferRoundTheClock: Boolean,
        preset: MealMenuPreset?
    ): MealMenuOption {
        val cleanUrlMenu = safeDecodeUrlPart(urlMenu)
        if (options.isEmpty()) {
            return MealMenuOption(id = cleanUrlMenu, label = cleanUrlMenu)
        }
        if (preferredOptionId.isNotBlank()) {
            val cleanPref = safeDecodeUrlPart(preferredOptionId)
            options.firstOrNull {
                it.id.equals(cleanPref, ignoreCase = true) || it.label.equals(cleanPref, ignoreCase = true)
            }?.let { return it }
        }
        if (preferRoundTheClock) {
            val rtcPreset = preset?.roundTheClockOptionId.orEmpty()
            if (rtcPreset.isNotBlank()) {
                options.firstOrNull { it.id.equals(rtcPreset, ignoreCase = true) }?.let { return it }
            }
            options.firstOrNull {
                it.label.contains("vuorohoit", ignoreCase = true) ||
                    it.id.contains("vuorohoit", ignoreCase = true)
            }?.let { return it }
        }
        if (cleanUrlMenu.isNotBlank()) {
            options.firstOrNull { it.id.equals(cleanUrlMenu, ignoreCase = true) }?.let { return it }
        }
        val defPreset = preset?.defaultOptionId.orEmpty()
        if (defPreset.isNotBlank()) {
            options.firstOrNull { it.id.equals(defPreset, ignoreCase = true) }?.let { return it }
        }
        options.firstOrNull { MealMenuPresets.isDaycareGroupLabel(it.label) }?.let { return it }
        return options.first()
    }

    internal fun parseMealdooDatesJson(jsonText: String, preferredLang: String = "fi"): List<DayMealMenu> {
        val trimmed = jsonText.trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        if (!trimmed.startsWith("[")) return emptyList()
        val rootArr = JSONArray(trimmed)
        val out = mutableListOf<DayMealMenu>()

        for (i in 0 until rootArr.length()) {
            val dayObj = rootArr.optJSONObject(i) ?: continue
            val dateIso = if (dayObj.isNull("date")) "" else dayObj.optString("date", "").trim().take(10)
            if (!ISO_DATE_RE.matches(dateIso)) continue

            val dataObj = dayObj.optJSONObject("data") ?: continue
            val mealOptionsArr = dataObj.optJSONArray("mealOptions") ?: continue
            val sections = mutableListOf<MealSection>()

            for (mi in 0 until mealOptionsArr.length()) {
                val moObj = mealOptionsArr.optJSONObject(mi) ?: continue
                val mealTitle = pickMealdooLocalized(moObj.optJSONArray("names"), preferredLang, "name")
                val rowsArr = moObj.optJSONArray("rows") ?: continue
                val dishes = mutableListOf<MealDish>()

                for (ri in 0 until rowsArr.length()) {
                    val rowObj = rowsArr.optJSONObject(ri) ?: continue
                    val dishName = pickMealdooLocalized(rowObj.optJSONArray("names"), preferredLang, "name")
                    if (dishName.isBlank()) continue

                    val dietsArr = rowObj.optJSONArray("diets")
                    val diets = pickMealdooLocalizedArray(dietsArr, preferredLang, "dietShorts")
                        .ifEmpty { pickMealdooLocalizedArray(dietsArr, preferredLang, "diets") }
                        .filter { it.length <= 12 }
                    val rawIngredients = pickMealdooLocalized(rowObj.optJSONArray("ingredients"), preferredLang, "ingredients")
                    val publicInfo = pickMealdooLocalized(rowObj.optJSONArray("publicInfos"), preferredLang, "publicInfo")
                    val combinedDetails = listOf(rawIngredients, publicInfo)
                        .filter { it.isNotBlank() }
                        .distinct()
                        .joinToString(" · ")

                    dishes.add(
                        MealDish(
                            name = dishName,
                            diets = diets,
                            ingredients = combinedDetails
                        )
                    )
                }

                if (dishes.isNotEmpty()) {
                    sections.add(
                        MealSection(
                            title = mealTitle.ifBlank { KaunokkiStrings.get(R.string.meal_menu_title) },
                            dishes = dishes
                        )
                    )
                }
            }

            if (sections.isNotEmpty()) {
                out.add(DayMealMenu(dateIso = dateIso, meals = sections))
            }
        }
        return out
    }

    private fun pickMealdooLocalized(arr: JSONArray?, preferredLang: String, valueKey: String): String {
        if (arr == null || arr.length() == 0) return ""
        val order = listOf(preferredLang, "fi", "en", "sv").distinct()
        for (lang in order) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val itemLang = if (obj.isNull("language")) "" else obj.optString("language", "").trim()
                if (itemLang.equals(lang, ignoreCase = true) && !obj.isNull(valueKey)) {
                    val v = cleanText(decodeHtmlEntities(HTML_TAG_RE.replace(obj.optString(valueKey, ""), "")))
                    if (v.isNotBlank()) return v
                }
            }
        }
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            if (!obj.isNull(valueKey)) {
                val v = cleanText(decodeHtmlEntities(HTML_TAG_RE.replace(obj.optString(valueKey, ""), "")))
                if (v.isNotBlank()) return v
            }
        }
        return ""
    }

    private fun pickMealdooLocalizedArray(arr: JSONArray?, preferredLang: String, arrayKey: String): List<String> {
        if (arr == null || arr.length() == 0) return emptyList()
        fun extract(obj: JSONObject): List<String> {
            val inner = obj.optJSONArray(arrayKey) ?: return emptyList()
            val res = mutableListOf<String>()
            for (j in 0 until inner.length()) {
                if (!inner.isNull(j)) {
                    val s = cleanText(inner.optString(j, ""))
                    if (s.isNotBlank()) res.add(s)
                }
            }
            return res
        }
        val order = listOf(preferredLang, "fi", "en", "sv").distinct()
        for (lang in order) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val itemLang = if (obj.isNull("language")) "" else obj.optString("language", "").trim()
                if (itemLang.equals(lang, ignoreCase = true)) {
                    val res = extract(obj)
                    if (res.isNotEmpty()) return res
                }
            }
        }
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val res = extract(obj)
            if (res.isNotEmpty()) return res
        }
        return emptyList()
    }

    private fun parseRetryAfterLabel(headerValue: String?): String? {
        val waitMs = DaisyApiClient.parseRetryAfterMs(headerValue)
        return if (waitMs > 0L) DaisyApiClient.formatRetryWaitFi(waitMs) else null
    }

    private fun httpGet(urlString: String): Pair<String, String> {
        val resp = executeHttpRequest(urlString = urlString)
        return resp.finalUrl to resp.body
    }

    private fun resolveRelativeUrl(baseUrl: String, href: String): String {
        return runCatching { URI(baseUrl).resolve(href).toString() }.getOrDefault(href)
    }

    private fun parseQueryParams(url: String): Map<String, String> {
        val query = url.substringAfter("?", "").substringBefore("#")
        if (query.isBlank()) return emptyMap()
        val out = linkedMapOf<String, String>()
        for (part in query.split("&")) {
            val eq = part.indexOf('=')
            if (eq <= 0) continue
            val k = runCatching { URLDecoder.decode(part.substring(0, eq), "UTF-8") }.getOrDefault(part.substring(0, eq)).lowercase()
            val v = runCatching { URLDecoder.decode(part.substring(eq + 1), "UTF-8") }.getOrDefault(part.substring(eq + 1))
            out[k] = v
        }
        return out
    }

    private fun splitOutsideParens(text: String): List<String> {
        val parts = mutableListOf<String>()
        val buf = StringBuilder()
        var depth = 0
        for (ch in text) {
            when (ch) {
                '(' -> {
                    depth++
                    buf.append(ch)
                }
                ')' -> {
                    if (depth > 0) depth--
                    buf.append(ch)
                }
                ',' -> {
                    if (depth == 0) {
                        val s = buf.toString().trim()
                        if (s.isNotEmpty()) parts.add(s)
                        buf.setLength(0)
                    } else {
                        buf.append(ch)
                    }
                }
                else -> buf.append(ch)
            }
        }
        val tail = buf.toString().trim()
        if (tail.isNotEmpty()) parts.add(tail)
        return parts
    }

    private fun decodeHtmlEntities(raw: String): String {
        var s = raw
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&nbsp;", " ")
        s = NUMERIC_ENTITY_RE.replace(s) { m ->
            val code = m.groupValues[1].toIntOrNull()
            if (code != null) code.toChar().toString() else m.value
        }
        return s
    }

    fun fetchRemotePresets(
        rawUrl: String,
        currentEtag: String = ""
    ): Result<RemotePresetsResult> = runCatching {
        val resp = executeHttpRequest(
            urlString = rawUrl,
            method = "GET",
            accept = "application/json",
            ifNoneMatch = currentEtag,
            allowNotModified = true,
            maxBytes = 256 * 1024,
            forPresets = true
        )
        if (resp.code == HttpURLConnection.HTTP_NOT_MODIFIED) {
            return@runCatching RemotePresetsResult(
                notModified = true,
                updated = "",
                presets = emptyList(),
                rawJson = "",
                etag = resp.etag
            )
        }
        val (updated, parsed) = MealMenuPresets.parseRemotePresetsJson(resp.body)
        if (parsed.isEmpty()) error(KaunokkiStrings.get(R.string.presets_err_empty))
        RemotePresetsResult(
            notModified = false,
            updated = updated,
            presets = parsed,
            rawJson = resp.body,
            etag = resp.etag
        )
    }

    private fun cleanText(raw: String): String =
        MULTI_SPACE_RE.replace(raw, " ").trim()
}
