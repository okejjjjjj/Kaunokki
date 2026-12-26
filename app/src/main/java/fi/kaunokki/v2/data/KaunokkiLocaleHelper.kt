package fi.kaunokki.v2.data

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import java.util.Locale

object KaunokkiLocaleHelper {

    private const val PREFS_NAME = "kaunokki2_prefs"
    private const val KEY_APP_LANGUAGE = "app_language"

    fun readSavedLanguage(context: Context): AppLanguage {
        val raw = runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_APP_LANGUAGE, AppLanguage.SYSTEM.name)
        }.getOrNull() ?: AppLanguage.SYSTEM.name
        return runCatching { AppLanguage.valueOf(raw) }.getOrDefault(AppLanguage.SYSTEM)
    }

    fun resolveLocale(language: AppLanguage): Locale {
        if (language.tag.isNotBlank()) {
            return Locale.forLanguageTag(language.tag)
        }
        val sysLocales = Resources.getSystem().configuration.locales
        return if (!sysLocales.isEmpty) sysLocales.get(0) else Locale.getDefault()
    }

    fun wrapContext(base: Context): Context {
        val lang = readSavedLanguage(base)
        val locale = resolveLocale(lang)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        return base.createConfigurationContext(config)
    }
}
