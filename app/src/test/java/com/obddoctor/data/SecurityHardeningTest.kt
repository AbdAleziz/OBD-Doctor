package com.obddoctor.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** اختبارات المراجعة الأمنية: كل اختبار يثبّت ثغرة أُغلقت. */
class SecurityHardeningTest {

    private fun doc(): JSONObject =
        buildBackupDocument(JSONObject().put("vehicles", org.json.JSONArray()), "1.0.0", 1L)

    @Test fun unencrypted_backup_without_checksum_is_rejected() {
        // قبل الإصلاح: حذف حقل البصمة كان يتجاوز الفحص كله
        val d = doc()
        d.remove("checksum")
        val r = checkBackupDocument(d.toString(), null)
        assertTrue(r is BackupCheck.Invalid)
        assertEquals(BackupProblem.CHECKSUM_MISMATCH, (r as BackupCheck.Invalid).problem)
    }

    @Test fun blank_checksum_is_rejected_too() {
        val d = doc().put("checksum", "")
        assertTrue(checkBackupDocument(d.toString(), null) is BackupCheck.Invalid)
    }

    @Test fun intact_backup_still_opens() {
        assertTrue(checkBackupDocument(doc().toString(), null) is BackupCheck.Valid)
    }

    @Test fun new_backups_use_at_least_600k_iterations() {
        assertTrue(BackupCrypto.ITERATIONS >= 600_000)
        val env = BackupCrypto.encrypt("x", "correct horse")
        assertEquals(BackupCrypto.ITERATIONS, env.getJSONObject("kdf").getInt("iterations"))
    }

    @Test fun weak_iteration_count_in_header_is_refused() {
        val env = BackupCrypto.encrypt("secret", "correct horse")
        env.getJSONObject("kdf").put("iterations", 1)
        assertNull(BackupCrypto.decrypt(env, "correct horse"))
    }

    @Test fun legacy_210k_backups_still_open() {
        // ملف أنتجه الإصدار السابق (210 ألف دورة): لا يجوز أن ينكسر
        val salt = ByteArray(16) { it.toByte() }
        val iv = ByteArray(12) { (it + 1).toByte() }
        val spec = javax.crypto.spec.PBEKeySpec("old password".toCharArray(), salt, 210_000, 256)
        val key = javax.crypto.spec.SecretKeySpec(
            javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES",
        )
        val c = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        c.init(javax.crypto.Cipher.ENCRYPT_MODE, key, javax.crypto.spec.GCMParameterSpec(128, iv))
        val data = c.doFinal("hello".toByteArray())
        val b64 = java.util.Base64.getEncoder()
        val env = JSONObject()
            .put("kdf", JSONObject().put("iterations", 210_000).put("salt", b64.encodeToString(salt)))
            .put("iv", b64.encodeToString(iv)).put("data", b64.encodeToString(data))
        assertEquals("hello", BackupCrypto.decrypt(env, "old password"))
    }

    @Test fun malformed_iv_or_salt_is_refused() {
        val env = BackupCrypto.encrypt("secret", "correct horse")
        env.put("iv", java.util.Base64.getEncoder().encodeToString(ByteArray(3)))
        assertNull(BackupCrypto.decrypt(env, "correct horse"))
        val env2 = BackupCrypto.encrypt("secret", "correct horse")
        env2.getJSONObject("kdf").put("salt", "")
        assertNull(BackupCrypto.decrypt(env2, "correct horse"))
    }

    @Test fun round_trip_works_and_wrong_password_fails() {
        val env = BackupCrypto.encrypt("بيانات الزبائن", "correct horse")
        assertEquals("بيانات الزبائن", BackupCrypto.decrypt(env, "correct horse"))
        assertNull(BackupCrypto.decrypt(env, "wrong password"))
    }

    @Test fun password_with_surrounding_spaces_opens_what_it_exported() {
        // التصدير يقلّم كلمة المرور، فالفتح يجب أن يقلّمها أيضاً
        val plain = doc().toString()
        val env = BackupCrypto.encrypt(plain, "correct horse")
        val r = checkBackupDocument(env.toString(), "  correct horse ")
        assertNotNull(r)
        assertTrue(r is BackupCheck.Valid)
    }

    @Test fun encrypted_backup_without_password_is_refused() {
        val env = BackupCrypto.encrypt(doc().toString(), "correct horse")
        val r = checkBackupDocument(env.toString(), "   ")
        assertTrue(r is BackupCheck.Invalid)
    }
}
