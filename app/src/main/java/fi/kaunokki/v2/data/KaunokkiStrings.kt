package fi.kaunokki.v2.data

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes

/**
 * Kevyt merkkijonoresurssiapuri ei-Composable-kerroksille (ViewModel, Worker, API/helperit).
 * Alustetaan sovelluskontekstilla MainActivityssa, KaunokkiViewModelissa ja ReminderWorkerissa.
 */
object KaunokkiStrings {

    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun get(@StringRes resId: Int, vararg args: Any): String {
        val ctx = appContext ?: return ""
        return if (args.isEmpty()) ctx.getString(resId) else ctx.getString(resId, *args)
    }

    fun getQuantity(@PluralsRes resId: Int, quantity: Int, vararg args: Any): String {
        val ctx = appContext ?: return ""
        return if (args.isEmpty()) {
            ctx.resources.getQuantityString(resId, quantity)
        } else {
            ctx.resources.getQuantityString(resId, quantity, *args)
        }
    }
}
