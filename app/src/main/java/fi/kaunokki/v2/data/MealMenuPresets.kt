package fi.kaunokki.v2.data

import org.json.JSONObject
import fi.kaunokki.v2.R

object MealMenuPresets {

    const val DEFAULT_REMOTE_PRESETS_URL = "https://raw.githubusercontent.com/okejjjjjj/Kaunokki/refs/heads/main/meal-menu-presets.json"

    /** Vähimmäisväli (24 h) taustalla tapahtuville uudelleentarkistuksille, jos kuntaa ei löydy tai haku epäonnistuu. */
    const val REMOTE_REFRESH_INTERVAL_MS = 24L * 60L * 60L * 1000L

    /** Sovelluksen sisäinen varalista (käytössä aina offline-tilassa tai ennen ensimmäistä hakua). */
    val presets: List<MealMenuPreset> = listOf(
        MealMenuPreset(
            subdomain = "outokumpu",
            municipalityName = "Outokumpu",
            provider = MealMenuProvider.AROMI,
            url = "https://aromimenu.cgisaas.fi/AromieMenus/FI/Outokumpu/Outokumpu/Paivakoti/Restaurant.aspx",
            defaultOptionId = "2df5372c-5171-43ee-9541-e379dc129559",
            roundTheClockOptionId = "a918b55e-8dbd-43e6-b483-e93a727fe257"
        ),
        MealMenuPreset(
            subdomain = "karkkila",
            municipalityName = "Karkkila",
            provider = MealMenuProvider.AROMI,
            url = "https://aromimenu.cgisaas.fi/KarkkilaAromieMenus/FI/Default/Karkkila/_/Page/home",
            defaultOptionId = "45ceec08-11a3-42a0-ade1-0334e6969bb9"
        )
    )

    @Volatile
    private var remotePresets: List<MealMenuPreset> = emptyList()

    fun setRemotePresets(list: List<MealMenuPreset>) {
        remotePresets = list
    }

    fun clearRemotePresets() {
        remotePresets = emptyList()
    }

    fun getRemotePresetCount(): Int = remotePresets.size

    fun allPresets(): List<MealMenuPreset> {
        val merged = linkedMapOf<String, MealMenuPreset>()
        presets.forEach { merged[it.subdomain.lowercase()] = it }
        remotePresets.forEach { merged[it.subdomain.lowercase()] = it }
        return merged.values.toList()
    }

    fun parseRemotePresetsJson(rawJson: String): Pair<String, List<MealMenuPreset>> {
        val clean = rawJson.trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        val root = JSONObject(clean)
        val updated = root.optString("updated", "").trim()
        val arr = root.optJSONArray("presets") ?: error(KaunokkiStrings.get(R.string.presets_err_missing_list))
        val out = mutableListOf<MealMenuPreset>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val subdomain = obj.optString("subdomain", "").trim().lowercase()
            val municipality = obj.optString("municipalityName", "").trim().ifBlank { subdomain }
            val providerName = obj.optString("provider", "").trim().uppercase()
            val provider = runCatching { MealMenuProvider.valueOf(providerName) }.getOrNull() ?: continue
            if (provider == MealMenuProvider.NONE) continue
            val url = obj.optString("url", "").trim()
            if (!url.startsWith("https://", ignoreCase = true) || subdomain.isBlank()) continue
            out.add(
                MealMenuPreset(
                    subdomain = subdomain,
                    municipalityName = municipality,
                    provider = provider,
                    url = url,
                    defaultOptionId = obj.optString("defaultOptionId", "").trim(),
                    roundTheClockOptionId = obj.optString("roundTheClockOptionId", "").trim()
                )
            )
        }
        return updated to out
    }

    fun extractSubdomain(baseUrl: String?, siteName: String?): String? {
        val candidates = listOfNotNull(
            baseUrl?.trim()?.takeIf { it.isNotBlank() },
            siteName?.trim()?.takeIf { it.isNotBlank() }?.let { KaunokkiSiteHelper.resolve(it)?.second }
        )
        for (url in candidates) {
            val host = url
                .substringAfter("://", url)
                .substringBefore("/")
                .lowercase()
            if (host.endsWith(".daisyfamily.fi")) {
                val sub = host.removeSuffix(".daisyfamily.fi").substringAfterLast(".")
                if (sub.isNotBlank()) return sub
            }
        }
        return null
    }

    fun isDaycareKeyword(raw: String): Boolean {
        val blob = raw.lowercase()
        return blob.contains("päiväkot") ||
            blob.contains("paivakot") ||
            blob.contains("päivähoit") ||
            blob.contains("paivahoit") ||
            blob.contains("varhaiskasvat") ||
            blob.contains("ryhmäperhepäivähoit") ||
            blob.contains("ryhmaperhepaivahoit") ||
            blob.contains("esiopet") ||
            blob.contains("daghem") ||
            blob.contains("förskola")
    }

    fun isDaycareGroupLabel(label: String): Boolean {
        val lbl = label.lowercase()
        val isDaycare = isDaycareKeyword(lbl) || lbl.contains("vuorohoit")
        return isDaycare && !lbl.contains("koulu") && !lbl.contains("hoiva") && !lbl.contains("kotiateria")
    }

    fun findForSite(baseUrl: String?, siteName: String?): MealMenuPreset? {
        val sub = extractSubdomain(baseUrl, siteName) ?: return null
        return allPresets().firstOrNull { it.subdomain.equals(sub, ignoreCase = true) }
    }
}
