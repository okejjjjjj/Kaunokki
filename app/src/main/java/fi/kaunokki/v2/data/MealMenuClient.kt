package fi.kaunokki.v2.data

import android.util.Xml
import org.json.JSONArray
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.time.LocalDate
import java.io.ByteArrayOutputStream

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
    private val NUMERIC_ENTITY_RE = Regex("&#(\\d+);")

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
            lower.contains("aromimenu.cgisaas.fi") || lower.contains("/aromiemenus/") ->
                MealMenuProvider.AROMI
            lower.contains("jamix.cloud") &&
                (lower.contains("anro=") || lower.contains("/menuservice/rest/haku/menu/")) ->
                MealMenuProvider.JAMIX
            lower.startsWith("https://") || lower.startsWith("http://") ->
                MealMenuProvider.LINK
            else -> MealMenuProvider.NONE
        }
    }

    fun fetchMenu(
        rawUrl: String,
        preferredOptionId: String = "",
        preferRoundTheClock: Boolean = false,
        preset: MealMenuPreset? = null
    ): Result<MealMenuBundle> = runCatching {
        val normalized = normalizeUrl(rawUrl)
        require(normalized.isNotBlank()) { "Ruokalistan osoite puuttuu." }

        when (detectProvider(normalized)) {
            MealMenuProvider.AROMI -> fetchAromi(normalized, preferredOptionId, preferRoundTheClock, preset)
            MealMenuProvider.JAMIX -> fetchJamix(normalized, preferredOptionId)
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
            MealMenuProvider.NONE -> error("Virheellinen ruokalistan osoite.")
        }
    }

    private fun fetchAromi(
        normalizedUrl: String,
        preferredOptionId: String,
        preferRoundTheClock: Boolean,
        preset: MealMenuPreset?
    ): MealMenuBundle {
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
            "Aromi-ruokailijaryhmää ei löytynyt osoitteesta. Kokeile liittää suora Restaurant.aspx- tai Rss.aspx-osoite."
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
            error("Aromi-ruokalistaa ei saatu ladattua tälle tai seuraavalle viikolle.")
        }

        val sourceForBrowser = if (lower.contains("rss.aspx")) {
            "$baseDir/Restaurant.aspx"
        } else {
            normalizedUrl
        }

        return MealMenuBundle(
            provider = MealMenuProvider.AROMI,
            sourceUrl = sourceForBrowser,
            kitchenName = kitchenName.ifBlank { preset?.municipalityName ?: "Aromi-ruokalista" },
            selectedOptionId = selectedOption.id,
            selectedOptionLabel = selectedOption.label,
            availableOptions = discoveredOptions,
            days = mergedDays.toSortedMap(),
            fetchedAtEpochMs = System.currentTimeMillis()
        )
    }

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
                "Jamix-linkistä puuttuu päiväkodin keittiötunnus (k=...). Valitse ensin oma päiväkoti Jamixissa ja kopioi osoite."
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
        if (arr.length() == 0) error("Jamix-ruokalista oli tyhjä.")
        val kitchen = arr.getJSONObject(0)
        val kitchenName = kitchen.optString("kitchenName", "").trim()
        val menuTypesArr = kitchen.optJSONArray("menuTypes")
            ?: error("Jamix-vastauksesta puuttuu menuTypes-lista.")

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
        } ?: error("Jamix-ruokalistatyyppiä ei löytynyt.")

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
            error("Jamix-ruokalistalta ei löytynyt aterioita.")
        }

        return MealMenuBundle(
            provider = MealMenuProvider.JAMIX,
            sourceUrl = sourceUrl,
            kitchenName = kitchenName.ifBlank { "Jamix-ruokalista" },
            selectedOptionId = chosenOption.id,
            selectedOptionLabel = chosenOption.label,
            availableOptions = options,
            days = daysMap.toSortedMap(),
            fetchedAtEpochMs = System.currentTimeMillis()
        )
    }

    private fun httpGet(urlString: String): Pair<String, String> {
        var current = urlString
        repeat(5) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json, application/rss+xml, application/xml, text/xml, text/html;q=0.9, */*;q=0.8")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location")
                    if (!loc.isNullOrBlank()) {
                        current = resolveRelativeUrl(current, loc)
                        return@repeat
                    }
                }
                if (code !in 200..299) {
                    error("Ruokalistapalvelin vastasi virheellä HTTP $code.")
                }
                val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
                    .trimStart('\uFEFF')
                return current to body
            } finally {
                conn.disconnect()
            }
        }
        error("Ruokalistan uudelleenohjauksia oli liikaa.")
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
        val maxBytes = 256 * 1024
        var current = rawUrl.trim()
        require(current.startsWith("https://", ignoreCase = true)) {
            "Kuntalistan osoitteen on oltava HTTPS-osoite."
        }
        repeat(5) {
            require(current.startsWith("https://", ignoreCase = true)) {
                "Kuntalistan uudelleenohjaus ei käyttänyt HTTPS-yhteyttä."
            }
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
                if (currentEtag.isNotBlank()) {
                    setRequestProperty("If-None-Match", currentEtag)
                }
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location")
                    if (!loc.isNullOrBlank()) {
                        current = resolveRelativeUrl(current, loc)
                        return@repeat
                    }
                }
                if (code == HttpURLConnection.HTTP_NOT_MODIFIED) {
                    return@runCatching RemotePresetsResult(
                        notModified = true,
                        updated = "",
                        presets = emptyList(),
                        rawJson = "",
                        etag = conn.getHeaderField("ETag").orEmpty().ifBlank { currentEtag }
                    )
                }
                if (code !in 200..299) {
                    error("Kuntalistan palvelin vastasi virheellä HTTP $code.")
                }
                val out = ByteArrayOutputStream()
                conn.inputStream.use { input ->
                    val buf = ByteArray(4096)
                    var total = 0
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > maxBytes) error("Kuntalistan JSON-tiedosto ylitti kokorajan (256 kt).")
                        out.write(buf, 0, n)
                    }
                }
                val rawJson = String(out.toByteArray(), Charsets.UTF_8).trimStart('\uFEFF')
                val (updated, parsed) = MealMenuPresets.parseRemotePresetsJson(rawJson)
                if (parsed.isEmpty()) error("Kuntalistan JSON ei sisältänyt yhtään kelvollista kuntaa.")
                return@runCatching RemotePresetsResult(
                    notModified = false,
                    updated = updated,
                    presets = parsed,
                    rawJson = rawJson,
                    etag = conn.getHeaderField("ETag").orEmpty()
                )
            } finally {
                conn.disconnect()
            }
        }
        error("Kuntalistan uudelleenohjauksia oli liikaa.")
    }

    private fun cleanText(raw: String): String =
        MULTI_SPACE_RE.replace(raw, " ").trim()
}
