package fi.kaunokki.v2.data

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import org.json.JSONTokener
import java.io.File
import java.util.Locale
import java.util.UUID
import android.content.ClipData
import android.net.Uri
import fi.kaunokki.v2.R

object AttachmentHelper {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val INVALID_FILENAME_CHARS = Regex("[\\\\/:*?\"<>|]")
    private val VALID_EXT_REGEX = Regex("^[a-z0-9]{2,5}$")
    private const val SHARED_DIR_NAME = "shared_files"
    private const val TEMP_TTL_MS = 60L * 60L * 1000L

    fun clearTempAttachments(context: Context) {
        runCatching {
            File(context.applicationContext.cacheDir, SHARED_DIR_NAME).deleteRecursively()
        }
    }

    internal fun prepareTempShareFile(context: Context, fileName: String): File {
        val appCtx = context.applicationContext
        val sharedDir = File(appCtx.cacheDir, SHARED_DIR_NAME).apply { mkdirs() }
        val cutoff = System.currentTimeMillis() - TEMP_TTL_MS
        sharedDir.listFiles()?.forEach { old ->
            if (old.lastModified() < cutoff) runCatching { old.deleteRecursively() }
        }
        val uniqueDir = File(sharedDir, UUID.randomUUID().toString().take(8)).apply { mkdirs() }
        return File(uniqueDir, fileName)
    }

    internal fun shareFileUri(context: Context, file: File): Uri {
        val appCtx = context.applicationContext
        return FileProvider.getUriForFile(appCtx, "${appCtx.packageName}.fileprovider", file)
    }

    fun resolveMimeAndFileName(rawFileName: String, rawMimeType: String): Pair<String, String> {
        val cleanMime = rawMimeType.substringBefore(';').trim().lowercase(Locale.ROOT)
        val candidateExt = rawFileName.trim().substringAfterLast('.', "").trim().lowercase(Locale.ROOT)
        val extFromName = if (rawFileName.contains('.') && VALID_EXT_REGEX.matches(candidateExt)) candidateExt else ""

        val resolvedMime = when {
            cleanMime.isNotBlank() && cleanMime != "application/octet-stream" -> cleanMime
            extFromName == "pdf" -> "application/pdf"
            extFromName == "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            extFromName == "doc" -> "application/msword"
            extFromName == "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            extFromName == "xls" -> "application/vnd.ms-excel"
            extFromName == "jpg" || extFromName == "jpeg" -> "image/jpeg"
            extFromName == "png" -> "image/png"
            extFromName.isNotBlank() -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(extFromName)
                ?: "application/octet-stream"
            else -> "application/pdf"
        }

        val ext = when {
            extFromName.isNotBlank() -> extFromName
            resolvedMime == "application/pdf" -> "pdf"
            resolvedMime == "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> "docx"
            resolvedMime == "application/msword" -> "doc"
            resolvedMime == "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" -> "xlsx"
            resolvedMime == "application/vnd.ms-excel" -> "xls"
            resolvedMime == "image/jpeg" -> "jpg"
            resolvedMime == "image/png" -> "png"
            else -> MimeTypeMap.getSingleton().getExtensionFromMimeType(resolvedMime) ?: "bin"
        }

        val sanitizedBase = rawFileName
            .trim()
            .replace(INVALID_FILENAME_CHARS, "_")
            .trim('.')
            .ifBlank { KaunokkiStrings.get(R.string.fallback_attachment_filename).ifBlank { "attachment" } }
        val finalName = if (extFromName.isNotEmpty() && sanitizedBase.lowercase(Locale.ROOT).endsWith(".$extFromName")) {
            sanitizedBase
        } else {
            "$sanitizedBase.$ext"
        }
        return resolvedMime to finalName
    }

    fun decodeBase64Payload(rawPayload: String): Pair<ByteArray, String>? {
        var trimmed = rawPayload.trim()
        if (trimmed.isEmpty()) return null

        if (trimmed.startsWith("\"") && trimmed.endsWith("\"") && trimmed.length >= 2) {
            trimmed = runCatching {
                JSONTokener(trimmed).nextValue().toString()
            }.getOrElse {
                trimmed.substring(1, trimmed.length - 1)
            }.trim()
        }

        var embeddedMime = ""
        if (trimmed.startsWith("data:", ignoreCase = true)) {
            val header = trimmed.substringAfter("data:", "").substringBefore(",")
            embeddedMime = header.substringBefore(";").trim()
            trimmed = trimmed.substringAfter(",", "").trim()
        }

        val bytes = runCatching { Base64.decode(trimmed, Base64.DEFAULT) }.getOrNull() ?: return null
        if (bytes.isEmpty()) return null
        return bytes to embeddedMime
    }

    fun openBase64Attachment(
        context: Context,
        rawPayload: String,
        rawFileName: String,
        rawMimeType: String,
        onToast: (String) -> Unit
    ) {
        val appCtx = context.applicationContext
        runCatching {
            val decoded = decodeBase64Payload(rawPayload)
            if (decoded == null) {
                mainHandler.post { onToast(appCtx.getString(R.string.attachment_err_decode)) }
                return
            }
            val (bytes, embeddedMime) = decoded
            val effectiveMimeInput = rawMimeType.ifBlank { embeddedMime }
            val (mimeType, fileName) = resolveMimeAndFileName(rawFileName, effectiveMimeInput)

            val outFile = prepareTempShareFile(appCtx, fileName)
            outFile.writeBytes(bytes)
            val uri = shareFileUri(appCtx, outFile)

            mainHandler.post {
                val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, mimeType)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val started = runCatching {
                    appCtx.startActivity(viewIntent)
                    true
                }.getOrDefault(false)

                if (!started) {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = mimeType
                        putExtra(Intent.EXTRA_STREAM, uri)
                        clipData = ClipData.newRawUri(fileName, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    val chooser = Intent.createChooser(shareIntent, appCtx.getString(R.string.attachment_open_or_share, fileName)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching {
                        appCtx.startActivity(chooser)
                    }.onFailure {
                        onToast(appCtx.getString(R.string.attachment_err_no_app, fileName))
                    }
                }
            }
        }.onFailure { err ->
            mainHandler.post {
                onToast(appCtx.getString(R.string.attachment_err_open, err.message ?: appCtx.getString(R.string.error_unknown)))
            }
        }
    }
}
