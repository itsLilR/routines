package dev.lilrajoo.routines.backup

import android.security.keystore.KeyProperties
import android.security.keystore.KeyProtection
import java.security.KeyStore
import javax.crypto.SecretKey

/**
 * Remembers backup keys in Android's key store, so auto-backup never has to ask for the password. The password
 * itself is not kept, and the key can be used by this app but not read out of the phone. Keys are found by their
 * salt; old ones stay, so copies made before a password change still open on this phone.
 */
object BackupKeyStore {
    private const val PROVIDER = "AndroidKeyStore"
    private const val PREFIX = "backup-"

    fun save(key: BackupKey) {
        val protection = KeyProtection.Builder(KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()
        open().setEntry(PREFIX + key.salt, KeyStore.SecretKeyEntry(key.secret), protection)
    }

    fun find(salt: String): SecretKey? = open().getKey(PREFIX + salt, null) as? SecretKey

    private fun open(): KeyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }
}
