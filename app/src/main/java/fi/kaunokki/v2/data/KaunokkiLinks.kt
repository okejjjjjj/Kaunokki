package fi.kaunokki.v2.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import fi.kaunokki.v2.R

object KaunokkiLinks {
    const val SOURCE_REPO_URL = "https://github.com/okejjjjjj/Kaunokki"
    const val PRIVACY_URL = "https://github.com/okejjjjjj/Kaunokki/blob/main/PRIVACY.MD"
    const val ISSUES_URL = "https://github.com/okejjjjjj/Kaunokki/issues"

    /** Valinnainen julkinen yhteydenottosähköposti; tyhjänä ohjaa GitHub Issues -sivulle. */
    const val CONTACT_EMAIL = ""

    fun openExternalUrl(context: Context, rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return false
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(trimmed))
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openContact(context: Context): Boolean {
        return if (CONTACT_EMAIL.isNotBlank()) {
            KaunokkiShareHelper.openEmail(context, CONTACT_EMAIL, context.getString(R.string.contact_email_subject))
        } else {
            openExternalUrl(context, ISSUES_URL)
        }
    }
}
