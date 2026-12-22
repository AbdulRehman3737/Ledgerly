package com.ledgerly.app.data.export

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Base64

class BackupCryptoTest {

    private val plain = """{"ledgerly_backup":true,"file_version":2,"profiles":[{"name":"Ledger","note":"café ☕"}]}"""

    @Test
    fun `round trip restores the exact text`() {
        val env = BackupCrypto.encrypt(plain, "correct horse".toCharArray())
        assertTrue(BackupCrypto.isEncrypted(env))
        assertFalse(env.contains("ledgerly_backup"))
        assertEquals(plain, BackupCrypto.decrypt(env, "correct horse".toCharArray()))
    }

    @Test
    fun `envelope has the documented fields`() {
        val j = JSONObject(BackupCrypto.encrypt(plain, "pass phrase".toCharArray()))
        assertEquals(BackupCrypto.FORMAT, j.getString("format"))
        assertEquals(1, j.getInt("v"))
        assertEquals("PBKDF2WithHmacSHA256", j.getString("kdf"))
        assertTrue(j.getInt("iter") >= 210_000)
        assertEquals(16, Base64.getDecoder().decode(j.getString("salt")).size)
        assertEquals(12, Base64.getDecoder().decode(j.getString("iv")).size)
    }

    @Test
    fun `same input encrypts differently each time`() {
        val a = BackupCrypto.encrypt(plain, "pass phrase".toCharArray())
        val b = BackupCrypto.encrypt(plain, "pass phrase".toCharArray())
        assertNotEquals(JSONObject(a).getString("salt"), JSONObject(b).getString("salt"))
        assertNotEquals(JSONObject(a).getString("ct"), JSONObject(b).getString("ct"))
    }

    @Test
    fun `wrong passphrase is a clear error, not a crash`() {
        val env = BackupCrypto.encrypt(plain, "right one".toCharArray())
        try {
            BackupCrypto.decrypt(env, "wrong one".toCharArray())
            fail("expected WrongPassphraseException")
        } catch (e: BackupCrypto.WrongPassphraseException) {
            // expected
        }
    }

    @Test
    fun `tampered ciphertext is rejected`() {
        val j = JSONObject(BackupCrypto.encrypt(plain, "pass phrase".toCharArray()))
        val ct = Base64.getDecoder().decode(j.getString("ct"))
        ct[3] = (ct[3].toInt() xor 0x01).toByte()
        j.put("ct", Base64.getEncoder().encodeToString(ct))
        expectWrong(j.toString())
    }

    @Test
    fun `tampered header is rejected`() {
        val j = JSONObject(BackupCrypto.encrypt(plain, "pass phrase".toCharArray()))
        val iv = Base64.getDecoder().decode(j.getString("iv"))
        iv[0] = (iv[0].toInt() xor 0x01).toByte()
        j.put("iv", Base64.getEncoder().encodeToString(iv))
        expectWrong(j.toString())
    }

    @Test
    fun `damaged or unknown envelopes give a backup error`() {
        val j = JSONObject(BackupCrypto.encrypt(plain, "pass phrase".toCharArray()))
        expectBackupError(JSONObject(j.toString()).put("v", 99).toString())
        expectBackupError(JSONObject(j.toString()).put("iter", 10).toString())
        expectBackupError(JSONObject(j.toString()).put("salt", "!!!not base64").toString())
        expectBackupError(JSONObject(j.toString()).apply { remove("ct") }.toString())
        expectBackupError("not json at all")
    }

    @Test
    fun `key-based encryption opens with the passphrase alone`() {
        val salt = BackupCrypto.newSalt()
        val key = BackupCrypto.deriveKey("daily pass".toCharArray(), salt)
        val env = BackupCrypto.encryptWithKey(plain, key, salt, BackupCrypto.ITERATIONS)
        assertEquals(plain, BackupCrypto.decrypt(env, "daily pass".toCharArray()))
    }

    @Test
    fun `plain JSON backups are not mistaken for encrypted ones and still parse`() {
        val profile = com.ledgerly.app.data.db.ProfileEntity(id = 1, name = "Ledger", icon = "wallet", colorArgb = 0, currencyCode = "USD", createdAt = 0)
        val json = BackupCodec.encode(listOf(ExportProfile(profile, emptyList(), emptyList(), emptyList())))
        assertFalse(BackupCrypto.isEncrypted(json))
        assertFalse(BackupCrypto.isEncrypted(""))
        assertFalse(BackupCrypto.isEncrypted("garbage"))
        assertEquals("Ledger", BackupCodec.parse(json).profiles.single().name)
        // And an encrypted copy of it decrypts back to something BackupCodec reads.
        val env = BackupCrypto.encrypt(json, "pass phrase".toCharArray())
        assertEquals("Ledger", BackupCodec.parse(BackupCrypto.decrypt(env, "pass phrase".toCharArray())).profiles.single().name)
    }

    private fun expectWrong(env: String) {
        try {
            BackupCrypto.decrypt(env, "pass phrase".toCharArray())
            fail("expected WrongPassphraseException")
        } catch (e: BackupCrypto.WrongPassphraseException) {
            // expected
        }
    }

    private fun expectBackupError(env: String) {
        try {
            BackupCrypto.decrypt(env, "pass phrase".toCharArray())
            fail("expected BackupException")
        } catch (e: BackupException) {
            // expected
        }
    }
}
