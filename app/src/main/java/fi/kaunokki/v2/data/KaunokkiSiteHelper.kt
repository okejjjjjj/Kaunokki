package fi.kaunokki.v2.data

import java.util.Locale

object KaunokkiSiteHelper {

    private val SLUG_STRIP_REGEX = Regex("[^a-z0-9-]")

    data class Preset(val name: String, val subdomain: String) {
        val url: String get() = "https://$subdomain.daisyfamily.fi"
        override fun toString(): String = name
    }

    val presets: List<Preset> = listOf(
        Preset("Akaa", "akaa"),
        Preset("Alavieska", "alavieska"),
        Preset("Askola", "askola"),
        Preset("Enonkoski", "enonkoski"),
        Preset("Enontekiö", "enontekio"),
        Preset("Hamina", "hamina"),
        Preset("Hartola", "hartola"),
        Preset("Hattula", "hattula"),
        Preset("Hausjärvi", "hausjarvi"),
        Preset("Hirvensalmi", "hirvensalmi"),
        Preset("Hyrynsalmi", "hyrynsalmi"),
        Preset("Hyvinkää", "hyvinkaa"),
        Preset("Inkoo", "inkoo"),
        Preset("Isokyrö", "isokyro"),
        Preset("Joensuu", "joensuu"),
        Preset("Joutsa", "joutsa"),
        Preset("Juuka", "juuka"),
        Preset("Juva", "juva"),
        Preset("Jämsä", "jamsa"),
        Preset("Järvenpää", "jarvenpaa"),
        Preset("Kalajoki", "kalajoki"),
        Preset("Kangasniemi", "kangasniemi"),
        Preset("Karkkila", "karkkila"),
        Preset("Kauhava", "kauhava"),
        Preset("Kemi", "kemi"),
        Preset("Kemijärvi", "kemijarvi"),
        Preset("Keminmaa", "keminmaa"),
        Preset("Keuruu", "keuruu"),
        Preset("Kitee", "kitee"),
        Preset("Kittilä", "kittila"),
        Preset("Konnevesi", "konnevesi"),
        Preset("Kontiolahti", "kontiolahti"),
        Preset("Kustavi", "kustavi"),
        Preset("Kuusamo", "kuusamo"),
        Preset("Kärsämäki", "karsamaki"),
        Preset("Laihia", "laihia"),
        Preset("Laitila", "laitila"),
        Preset("Lappeenranta", "lappeenranta"),
        Preset("Lapua", "lapua"),
        Preset("Leppävirta", "leppavirta"),
        Preset("Lieksa", "lieksa"),
        Preset("Liperi", "liperi"),
        Preset("Lohja", "lohja"),
        Preset("Loppi", "loppi"),
        Preset("Merijärvi", "merijarvi"),
        Preset("Mikkeli", "mikkeli"),
        Preset("Muonio", "muonio"),
        Preset("Mäntsälä", "mantsala"),
        Preset("Mäntyharju", "mantyharju"),
        Preset("Nivala", "nivala"),
        Preset("Nurmes", "nurmes"),
        Preset("Oripää", "oripaa"),
        Preset("Outokumpu", "outokumpu"),
        Preset("Paimio", "paimio"),
        Preset("Parikkala", "parikkala"),
        Preset("Pello", "pello"),
        Preset("Perho", "perho"),
        Preset("Pilke päiväkodit", "pilke"),
        Preset("Polvijärvi", "polvijarvi"),
        Preset("Pornainen", "pornainen"),
        Preset("Punkalaidun", "punkalaidun"),
        Preset("Pyhäjoki", "pyhajoki"),
        Preset("Pyhäntä", "pyhanta"),
        Preset("Raahe", "raahe"),
        Preset("Ranua", "ranua"),
        Preset("Rautjärvi", "rautjarvi"),
        Preset("Reisjärvi", "reisjarvi"),
        Preset("Riihimäki", "riihimaki"),
        Preset("Ristijärvi", "ristijarvi"),
        Preset("Ruokolahti", "ruokolahti"),
        Preset("Sauvo", "sauvo"),
        Preset("Savukoski", "savukoski"),
        Preset("Sievi", "sievi"),
        Preset("Siikajoki", "siikajoki"),
        Preset("Sipoo", "sipoo"),
        Preset("Taipalsaari", "taipalsaari"),
        Preset("Tohmajärvi", "tohmajarvi"),
        Preset("Tornio", "tornio"),
        Preset("Tuusula", "tuusula"),
        Preset("Urjala", "urjala"),
        Preset("Uurainen", "uurainen"),
        Preset("Uusikaupunki", "uusikaupunki"),
        Preset("Valkeakoski", "valkeakoski"),
        Preset("Veteli", "veteli"),
        Preset("Viitasaari", "viitasaari"),
        Preset("Virrat", "virrat"),
        Preset("Ylivieska", "ylivieska")
    )

    fun resolve(rawInput: String): Pair<String, String>? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null

        val preset = presets.firstOrNull {
            it.name.equals(trimmed, ignoreCase = true) ||
                it.subdomain.equals(trimmed, ignoreCase = true)
        }
        if (preset != null) {
            return preset.name to preset.url
        }

        if (trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("http://", ignoreCase = true)
        ) {
            val hostPart = trimmed
                .substringAfter("://")
                .substringBefore("/")
                .substringBefore("?")
                .substringBefore("#")
                .trim()
            if (hostPart.isEmpty()) return null
            val cleanUrl = "https://$hostPart"
            val hostLabel = hostPart
                .substringBefore(":")
                .substringBefore(".")
                .replaceFirstChar { it.uppercaseChar() }
            return hostLabel.ifBlank { "Kaunokki" } to cleanUrl
        }

        if (trimmed.contains(".")) {
            val hostPart = trimmed
                .substringBefore("/")
                .substringBefore("?")
                .substringBefore("#")
                .trim()
            if (hostPart.isEmpty()) return null
            val cleanUrl = "https://$hostPart"
            val hostLabel = hostPart
                .substringBefore(":")
                .substringBefore(".")
                .replaceFirstChar { it.uppercaseChar() }
            return hostLabel.ifBlank { "Kaunokki" } to cleanUrl
        }

        val slug = trimmed.lowercase(Locale.ROOT)
            .replace("ä", "a")
            .replace("ö", "o")
            .replace("å", "a")
            .replace(SLUG_STRIP_REGEX, "")

        if (slug.isEmpty()) return null

        val displayName = trimmed.replaceFirstChar { it.uppercaseChar() }
        return displayName to "https://$slug.daisyfamily.fi"
    }
}
