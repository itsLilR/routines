package dev.lilrajoo.routines.backup

import java.security.SecureRandom
import java.text.Normalizer
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** An encryption key made from the backup password. [salt] is base64; it is stored in every file made with the key. */
class BackupKey(val secret: SecretKey, val salt: String, val iterations: Int)

/** The file was made with a password this phone doesn't know. */
class PasswordNeededException : Exception(BackupCodec.PASSWORD_NEEDED)

/**
 * Encrypts backup files with AES-256-GCM.
 *
 * Version 2 uses a key made from the user's password (PBKDF2), so only someone with the password can read it.
 * Version 1 (v2.2.0, and still used until a password is set) uses a key built into the app: that key is in this
 * public source code, so it only keeps the file from being readable at a glance.
 *
 * Never change [KEY] or how [deriveKey] works: existing backups would stop opening.
 */
object BackupCrypto {
    private const val FORMAT = "routines-encrypted-backup"
    private const val BUILT_IN = 1
    private const val PASSWORD = 2
    private const val KEY = "z8sgEKYSVzHR0sKhuoEpl2Ge1jx98ftN0XVc67Dlx+0="
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val SALT_BYTES = 16
    private const val ITERATIONS = 600_000

    /** Limits for the count read from a file, so a tampered one can't freeze the app. */
    private val ITERATION_RANGE = 100_000..5_000_000

    /** Still JSON, so the file keeps its name and type. [data] is base64 of the IV followed by the encrypted text. */
    @Serializable
    private data class Envelope(
        val format: String,
        val version: Int,
        val data: String,
        /** Version 2 only. */
        val salt: String? = null,
        val iterations: Int? = null,
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val builtIn = SecretKeySpec(Base64.getDecoder().decode(KEY), "AES")

    /** A key for a newly chosen password. Slow on purpose (it slows down guessing), so call it off the main thread. */
    fun newKey(password: String): BackupKey {
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        return deriveKey(password, Base64.getEncoder().encodeToString(salt), ITERATIONS)
    }

    private fun deriveKey(password: String, salt: String, iterations: Int): BackupKey {
        // The same accented letter can be typed as different characters on different keyboards.
        val chars = Normalizer.normalize(password, Normalizer.Form.NFC).toCharArray()
        val spec = PBEKeySpec(chars, Base64.getDecoder().decode(salt), iterations, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return BackupKey(SecretKeySpec(bytes, "AES"), salt, iterations)
    }

    /** Encrypts with [key], or with the built-in key when no password has been set. */
    fun encrypt(text: String, key: BackupKey?): String {
        // The cipher picks a fresh random IV itself; Android's key store allows nothing else.
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key?.secret ?: builtIn) }
        val sealed = cipher.doFinal(text.toByteArray(Charsets.UTF_8))
        val data = Base64.getEncoder().encodeToString(cipher.iv + sealed)
        val envelope = if (key == null) Envelope(FORMAT, BUILT_IN, data) else Envelope(FORMAT, PASSWORD, data, key.salt, key.iterations)
        return json.encodeToString(Envelope.serializer(), envelope)
    }

    /** Whether [raw] is already protected the way [encrypt] with [key] would do it. */
    fun isEncryptedWith(raw: String, key: BackupKey?): Boolean {
        val envelope = envelope(raw) ?: return false
        return if (key == null) envelope.version == BUILT_IN else envelope.version == PASSWORD && envelope.salt == key.salt
    }

    /** The key [password] gives for the file [raw]; null when the file isn't password-protected or is malformed. */
    fun keyFor(raw: String, password: String): BackupKey? {
        val envelope = envelope(raw)?.takeIf { it.version == PASSWORD } ?: return null
        val iterations = envelope.iterations?.takeIf { it in ITERATION_RANGE } ?: return null
        return try {
            deriveKey(password, envelope.salt ?: return null, iterations)
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    /**
     * The text inside an encrypted file; [raw] itself when it is not encrypted (backups from before v2.2.0).
     * [savedKey] looks up a key this phone already has by its salt; without one the result is [PasswordNeededException].
     */
    fun decrypt(raw: String, savedKey: (salt: String) -> SecretKey?): Result<String> {
        val envelope = envelope(raw) ?: return Result.success(raw)
        val secret = when (envelope.version) {
            BUILT_IN -> builtIn
            PASSWORD -> {
                val salt = envelope.salt ?: return failure(BackupCodec.DAMAGED)
                savedKey(salt) ?: return Result.failure(PasswordNeededException())
            }
            else -> return failure(BackupCodec.NEWER)
        }
        return try {
            val bytes = Base64.getDecoder().decode(envelope.data)
            require(bytes.size > IV_BYTES)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secret, GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
            Result.success(String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES), Charsets.UTF_8))
        } catch (e: Exception) {
            // The GCM tag also catches a file that was cut short or edited.
            failure(BackupCodec.DAMAGED)
        }
    }

    private fun failure(message: String): Result<String> = Result.failure(IllegalArgumentException(message))

    private fun envelope(raw: String): Envelope? = try {
        json.decodeFromString(Envelope.serializer(), raw).takeIf { it.format == FORMAT }
    } catch (e: Exception) {
        null
    }

    private const val TRANSFORMATION = "AES/GCM/NoPadding"
}
