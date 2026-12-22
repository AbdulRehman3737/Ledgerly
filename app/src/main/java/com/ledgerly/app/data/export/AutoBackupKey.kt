package com.ledgerly.app.data.export

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Keeps the passphrase-derived backup key for daily auto-backups. The passphrase itself is never
 * stored: we derive the AES key once (PBKDF2, random salt), then wrap it with a non-exportable
 * Android Keystore key and keep only the wrapped bytes, salt and iteration count in private
 * SharedPreferences. Every auto-backup file can therefore be opened with the passphrase alone,
 * on any device, while this phone can write new ones without asking for it.
 */
class AutoBackupKey(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    val isEnabled: Boolean get() = prefs.getString(KEY_WRAPPED, null) != null

    /** Derives and stores the key for [passphrase]. Slow (PBKDF2): call off the main thread. */
    fun enable(passphrase: CharArray) {
        val salt = BackupCrypto.newSalt()
        val derived = BackupCrypto.deriveKey(passphrase, salt, BackupCrypto.ITERATIONS)
        try {
            val cipher = Cipher.getInstance(TRANSFORM)
            cipher.init(Cipher.ENCRYPT_MODE, wrappingKey(create = true))
            val wrapped = cipher.doFinal(derived)
            prefs.edit()
                .putString(KEY_WRAPPED, b64(wrapped))
                .putString(KEY_WRAP_IV, b64(cipher.iv))
                .putString(KEY_SALT, b64(salt))
                .putInt(KEY_ITER, BackupCrypto.ITERATIONS)
                .apply()
        } finally {
            derived.fill(0)
        }
    }

    fun disable() {
        prefs.edit().clear().apply()
        runCatching { keyStore().deleteEntry(ALIAS) }
    }

    /**
     * Encrypts [plain] for an auto-backup file, or returns null if encryption is off.
     * Throws if the Keystore key is gone (e.g. after a device credential reset); the caller then
     * refuses to write a plain file and asks the user to set the passphrase again.
     */
    fun encryptOrNull(plain: String): String? {
        val wrapped = prefs.getString(KEY_WRAPPED, null) ?: return null
        val iv = unb64(prefs.getString(KEY_WRAP_IV, null) ?: error("missing iv"))
        val salt = unb64(prefs.getString(KEY_SALT, null) ?: error("missing salt"))
        val iter = prefs.getInt(KEY_ITER, BackupCrypto.ITERATIONS)
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.DECRYPT_MODE, wrappingKey(create = false), GCMParameterSpec(128, iv))
        val key = cipher.doFinal(unb64(wrapped))
        try {
            return BackupCrypto.encryptWithKey(plain, key, salt, iter)
        } finally {
            key.fill(0)
        }
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }

    private fun wrappingKey(create: Boolean): SecretKey {
        (keyStore().getKey(ALIAS, null) as? SecretKey)?.let { return it }
        check(create) { "Backup key is no longer available" }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    private fun b64(b: ByteArray) = Base64.getEncoder().encodeToString(b)
    private fun unb64(s: String) = Base64.getDecoder().decode(s)

    companion object {
        private const val FILE = "ledgerly_backup_key"
        private const val PROVIDER = "AndroidKeyStore"
        private const val ALIAS = "ledgerly_auto_backup_wrap"
        private const val TRANSFORM = "AES/GCM/NoPadding"
        private const val KEY_WRAPPED = "wrapped"
        private const val KEY_WRAP_IV = "wrap_iv"
        private const val KEY_SALT = "salt"
        private const val KEY_ITER = "iter"
    }
}
