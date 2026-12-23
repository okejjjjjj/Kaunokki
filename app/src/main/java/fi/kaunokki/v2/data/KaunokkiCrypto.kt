package fi.kaunokki.v2.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object KaunokkiCrypto {

    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "kaunokki_aes256_gcm_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val IV_LENGTH_BYTES = 12
    private const val PREFIX = "enc1:"
    private val BINARY_MAGIC = byteArrayOf(0x4B, 0x45, 0x4E, 0x43) // "KENC"

    private val lock = Any()

    @Volatile
    private var cachedKey: SecretKey? = null

    fun encrypt(plainText: String): String {
        if (plainText.isEmpty()) return ""
        return synchronized(lock) {
            runCatching {
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
                val iv = cipher.iv
                val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
                val combined = ByteArray(iv.size + encrypted.size)
                System.arraycopy(iv, 0, combined, 0, iv.size)
                System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
                PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
            }.onFailure { cachedKey = null }.getOrDefault("")
        }
    }

    fun decrypt(storedValue: String?): String? {
        if (storedValue.isNullOrEmpty()) return null
        if (!storedValue.startsWith(PREFIX)) return null
        return synchronized(lock) {
            runCatching {
                val combined = Base64.decode(storedValue.removePrefix(PREFIX), Base64.NO_WRAP)
                if (combined.size <= IV_LENGTH_BYTES) return@runCatching null
                val iv = combined.copyOfRange(0, IV_LENGTH_BYTES)
                val cipherBytes = combined.copyOfRange(IV_LENGTH_BYTES, combined.size)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
                String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
            }.onFailure { cachedKey = null }.getOrNull()
        }
    }

    fun encryptBytes(plainBytes: ByteArray): ByteArray? {
        if (plainBytes.isEmpty()) return ByteArray(0)
        return synchronized(lock) {
            runCatching {
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
                val iv = cipher.iv
                val encrypted = cipher.doFinal(plainBytes)
                val out = ByteArray(BINARY_MAGIC.size + iv.size + encrypted.size)
                System.arraycopy(BINARY_MAGIC, 0, out, 0, BINARY_MAGIC.size)
                System.arraycopy(iv, 0, out, BINARY_MAGIC.size, iv.size)
                System.arraycopy(encrypted, 0, out, BINARY_MAGIC.size + iv.size, encrypted.size)
                out
            }.onFailure { cachedKey = null }.getOrNull()
        }
    }

    fun decryptBytes(storedBytes: ByteArray?): ByteArray? {
        if (storedBytes == null) return null
        if (storedBytes.isEmpty()) return ByteArray(0)
        val headerSize = BINARY_MAGIC.size + IV_LENGTH_BYTES
        if (storedBytes.size <= headerSize) return null
        for (i in BINARY_MAGIC.indices) {
            if (storedBytes[i] != BINARY_MAGIC[i]) return null
        }
        return synchronized(lock) {
            runCatching {
                val iv = storedBytes.copyOfRange(BINARY_MAGIC.size, headerSize)
                val cipherBytes = storedBytes.copyOfRange(headerSize, storedBytes.size)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
                cipher.doFinal(cipherBytes)
            }.onFailure { cachedKey = null }.getOrNull()
        }
    }

    fun deleteKey() {
        synchronized(lock) {
            cachedKey = null
            runCatching {
                val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
                if (ks.containsAlias(KEY_ALIAS)) {
                    ks.deleteEntry(KEY_ALIAS)
                }
            }
        }
    }

    private fun getOrCreateKey(): SecretKey {
        cachedKey?.let { return it }
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) {
            cachedKey = existing
            return existing
        }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        val created = generator.generateKey()
        cachedKey = created
        return created
    }
}
