package dev.lilrajoo.routines.backup

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Encrypts backup files with a key built into the app (AES-256-GCM), so a backup restores on any phone without a
 * password. This only keeps places and webhook links from being readable at a glance or found by a file search:
 * the key is in this public source code, so anyone who looks for it can open a backup. It is not a secret.
 *
 * Never change [KEY]: every backup made with it would stop opening. A new key needs a new [Envelope.version].
 */
object BackupCrypto {
    private const val FORMAT = "routines-encrypted-backup"
    private const val VERSION = 1
    private const val KEY = "z8sgEKYSVzHR0sKhuoEpl2Ge1jx98ftN0XVc67Dlx+0="
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    /** Still JSON, so the file keeps its name and type. [data] is base64 of the IV followed by the encrypted text. */
    @Serializable
    private data class Envelope(val format: String, val version: Int, val data: String)

    private val json = Json { ignoreUnknownKeys = true }

    fun encrypt(text: String): String {
        val iv = ByteArray(IV_BYTES).also { SecureRandom().nextBytes(it) }
        val sealed = cipher(Cipher.ENCRYPT_MODE, iv).doFinal(text.toByteArray(Charsets.UTF_8))
        val envelope = Envelope(FORMAT, VERSION, Base64.getEncoder().encodeToString(iv + sealed))
        return json.encodeToString(Envelope.serializer(), envelope)
    }

    /** Whether [raw] is one of our encrypted files, readable or not. */
    fun isEncrypted(raw: String): Boolean = envelope(raw) != null

    /** The text inside an encrypted file; [raw] itself when it is not encrypted (backups from before v2.2.0). */
    fun decrypt(raw: String): Result<String> {
        val envelope = envelope(raw) ?: return Result.success(raw)
        if (envelope.version > VERSION) return Result.failure(IllegalArgumentException(BackupCodec.NEWER))
        return try {
            val bytes = Base64.getDecoder().decode(envelope.data)
            require(bytes.size > IV_BYTES)
            val plain = cipher(Cipher.DECRYPT_MODE, bytes.copyOf(IV_BYTES)).doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES)
            Result.success(String(plain, Charsets.UTF_8))
        } catch (e: Exception) {
            // The GCM tag also catches a file that was cut short or edited.
            Result.failure(IllegalArgumentException(BackupCodec.DAMAGED))
        }
    }

    private fun envelope(raw: String): Envelope? = try {
        json.decodeFromString(Envelope.serializer(), raw).takeIf { it.format == FORMAT }
    } catch (e: Exception) {
        null
    }

    private fun cipher(mode: Int, iv: ByteArray): Cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode, SecretKeySpec(Base64.getDecoder().decode(KEY), "AES"), GCMParameterSpec(TAG_BITS, iv))
    }
}
