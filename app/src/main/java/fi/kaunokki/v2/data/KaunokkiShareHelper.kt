package fi.kaunokki.v2.data

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

object KaunokkiShareHelper {

    private const val SHARED_DIR_NAME = "shared_files"
    private const val TEMP_TTL_MS = 60L * 60L * 1000L
    private val INVALID_FILENAME_CHARS = Regex("[\\\\/:*?\"<>|\\s]+")

    fun copyToClipboard(context: Context, label: String, text: String): Boolean {
        if (text.isBlank()) return false
        return runCatching {
            val cm = context.applicationContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                ?: return false
            cm.setPrimaryClip(ClipData.newPlainText(label, text))
            true
        }.getOrDefault(false)
    }

    fun shareText(context: Context, title: String, text: String): Boolean {
        if (text.isBlank()) return false
        return runCatching {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                if (title.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_TEXT, text)
            }
            val chooser = Intent.createChooser(sendIntent, title.ifBlank { "Jaa" })
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    fun openEmail(context: Context, rawEmail: String, subject: String = ""): Boolean {
        val cleaned = rawEmail.trim()
        if (cleaned.isBlank()) return false
        return runCatching {
            val intent = Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", cleaned, null)).apply {
                if (subject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, subject)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun sanitizeBaseName(rawTitle: String, fallback: String): String {
        val base = rawTitle.trim()
            .replace(INVALID_FILENAME_CHARS, "_")
            .trim('_', '.')
            .take(48)
        return base.ifBlank { fallback }.lowercase(Locale.ROOT)
    }

    suspend fun shareBitmap(
        context: Context,
        bitmap: Bitmap,
        rawTitle: String
    ): Result<Unit> = runCatching {
        val appCtx = context.applicationContext
        val (uri, fileName, mimeType) = withContext(Dispatchers.IO) {
            val sharedDir = File(appCtx.cacheDir, SHARED_DIR_NAME).apply { mkdirs() }
            val cutoff = System.currentTimeMillis() - TEMP_TTL_MS
            sharedDir.listFiles()?.forEach { old ->
                if (old.lastModified() < cutoff) runCatching { old.deleteRecursively() }
            }
            val usePng = bitmap.hasAlpha()
            val ext = if (usePng) "png" else "jpg"
            val mime = if (usePng) "image/png" else "image/jpeg"
            val format = if (usePng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
            val quality = if (usePng) 100 else 95

            val base = sanitizeBaseName(rawTitle, "kaunokki_kuva")
            val name = "${base}.$ext"
            val uniqueDir = File(sharedDir, UUID.randomUUID().toString().take(8)).apply { mkdirs() }
            val outFile = File(uniqueDir, name)
            FileOutputStream(outFile).use { out ->
                if (!bitmap.compress(format, quality, out)) {
                    error("Kuvan pakkaus epäonnistui.")
                }
            }
            val providerUri = FileProvider.getUriForFile(
                appCtx,
                "${appCtx.packageName}.fileprovider",
                outFile
            )
            Triple(providerUri, name, mime)
        }

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(fileName, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Jaa kuva").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appCtx.startActivity(chooser)
    }

    suspend fun saveBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        rawTitle: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                error("Käytä Android 8–9 -laitteella Jaa-painiketta kuvan tallentamiseen.")
            }
            val appCtx = context.applicationContext
            val usePng = bitmap.hasAlpha()
            val ext = if (usePng) "png" else "jpg"
            val mime = if (usePng) "image/png" else "image/jpeg"
            val format = if (usePng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
            val quality = if (usePng) 100 else 95
            val base = sanitizeBaseName(rawTitle, "kaunokki_kuva")
            val fileName = "${base}_${System.currentTimeMillis() % 100000}.$ext"

            val resolver = appCtx.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, mime)
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Kaunokki")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Kuvatiedoston luonti galleriaan epäonnistui.")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    if (!bitmap.compress(format, quality, out)) {
                        error("Kuvan pakkaus epäonnistui.")
                    }
                } ?: error("Galleriaan kirjoitus epäonnistui.")
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (t: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw t
            }
            "Tallennettu kansioon Kuvat/Kaunokki"
        }
    }
}
