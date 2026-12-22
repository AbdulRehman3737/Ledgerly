package com.ledgerly.app.data.export

import org.json.JSONObject
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Optional passphrase encryption for backups. Pure JVM crypto so it is unit tested:
 * AES-256-GCM, key from PBKDF2-HMAC-SHA256 (210,000 iterations, random 16-byte salt),
 * random 12-byte IV, wrapped in a small versioned JSON envelope:
 *
 *   {"format":"ledgerly-encrypted-backup","v":1,"kdf":"PBKDF2WithHmacSHA256",
 *    "iter":210000,"salt":"…","iv":"…","ct":"…"}        (base64; ct includes the GCM tag)
 *
 * The envelope header is bound to the ciphertext as GCM associated data, so editing the
 * iteration count or salt fails authentication just like editing the ciphertext.
 */
object BackupCrypto {
    const val FORMAT = "ledgerly-encrypted-backup"
    const val VERSION = 1
    const val KDF = "PBKDF2WithHmacSHA256"
    const val ITERATIONS = 210_000
    const val MIN_ITERATIONS = 100_000
    const val MAX_ITERATIONS = 10_000_000
    const val SALT_BYTES = 16
    const val IV_BYTES = 12
    private const val KEY_BITS = 256
    private const val TAG_BITS = 128

    class WrongPassphraseException : Exception("Wrong passphrase, or the file was changed.")

    private val random = SecureRandom()
    private val b64e = Base64.getEncoder()
    private val b64d = Base64.getDecoder()

    /** True when [raw] looks like an encrypted Ledgerly envelope (cheap check, no crypto). */
    fun isEncrypted(raw: String): Boolean {
        val t = raw.trimStart()
        if (!t.startsWith("{")) return false
        return runCatching { JSONObject(t).optString("format") == FORMAT }.getOrDefault(false)
    }

    fun newSalt(): ByteArray = ByteArray(SALT_BYTES).also { random.nextBytes(it) }

    /** Derives the 256-bit AES key. Slow on purpose (~0.3–1 s on a phone). */
    fun deriveKey(passphrase: CharArray, salt: ByteArray, iterations: Int = ITERATIONS): ByteArray {
        val spec = PBEKeySpec(passphrase, salt, iterations, KEY_BITS)
        try {
            return SecretKeyFactory.getInstance(KDF).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    /** Encrypts with a passphrase, deriving a fresh key from a new random salt. */
    fun encrypt(plain: String, passphrase: CharArray, iterations: Int = ITERATIONS): String {
        require(passphrase.isNotEmpty()) { "Empty passphrase" }
        val salt = newSalt()
        val key = deriveKey(passphrase, salt, iterations)
        try {
            return encryptWithKey(plain, key, salt, iterations)
        } finally {
            key.fill(0)
        }
    }

    /**
     * Encrypts with an already-derived key (daily auto-backup keeps the derived key wrapped in
     * Android Keystore). The file still records [salt] and [iterations], so the passphrase alone
     * decrypts it on any device.
     */
    fun encryptWithKey(plain: String, key: ByteArray, salt: ByteArray, iterations: Int): String {
        require(key.size == KEY_BITS / 8) { "Key must be 256 bits" }
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val header = header(iterations, salt, iv)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(aad(header))
        val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return header.put("ct", b64e.encodeToString(ct)).toString()
    }

    /**
     * Decrypts an envelope. Throws [WrongPassphraseException] for a wrong passphrase or any
     * tampering, and [BackupException] when the file isn't a readable envelope at all.
     */
    fun decrypt(envelope: String, passphrase: CharArray): String {
        val j = runCatching { JSONObject(envelope.trim()) }.getOrNull() ?: throw BackupException("Not an encrypted Ledgerly backup.")
        if (j.optString("format") != FORMAT) throw BackupException("Not an encrypted Ledgerly backup.")
        val v = j.optInt("v", -1)
        if (v != VERSION) throw BackupException("This backup was made by a newer Ledgerly. Update the app to open it.")
        if (j.optString("kdf") != KDF) throw BackupException("Unsupported key derivation in this backup.")
        val iter = j.optInt("iter", -1)
        if (iter < MIN_ITERATIONS || iter > MAX_ITERATIONS) throw BackupException("This backup's settings look damaged.")
        val salt = decode(j, "salt")
        val iv = decode(j, "iv")
        val ct = decode(j, "ct")
        if (salt.size != SALT_BYTES || iv.size != IV_BYTES || ct.size < TAG_BITS / 8) throw BackupException("This backup looks damaged.")
        val key = deriveKey(passphrase, salt, iter)
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(aad(header(iter, salt, iv)))
            val plain = try {
                cipher.doFinal(ct)
            } catch (e: AEADBadTagException) {
                throw WrongPassphraseException()
            } catch (e: javax.crypto.BadPaddingException) {
                throw WrongPassphraseException()
            }
            return String(plain, Charsets.UTF_8)
        } finally {
            key.fill(0)
        }
    }

    private fun header(iter: Int, salt: ByteArray, iv: ByteArray): JSONObject = JSONObject()
        .put("format", FORMAT)
        .put("v", VERSION)
        .put("kdf", KDF)
        .put("iter", iter)
        .put("salt", b64e.encodeToString(salt))
        .put("iv", b64e.encodeToString(iv))

    /** Canonical associated data, independent of JSON key order. */
    private fun aad(h: JSONObject): ByteArray =
        listOf(h.getString("format"), h.getInt("v").toString(), h.getString("kdf"), h.getInt("iter").toString(), h.getString("salt"), h.getString("iv"))
            .joinToString("|").toByteArray(Charsets.UTF_8)

    private fun decode(j: JSONObject, name: String): ByteArray =
        runCatching { b64d.decode(j.getString(name)) }.getOrNull() ?: throw BackupException("This backup looks damaged.")
}
