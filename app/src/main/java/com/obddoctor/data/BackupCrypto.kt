package com.obddoctor.data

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
 * تشفير ملف النسخة بكلمة مرور (اختياري): AES-GCM بمفتاح مشتق بـ PBKDF2.
 *
 * يستعمل مكتبات التشفير القياسية في أندرويد (javax.crypto) بلا أي خوارزمية
 * مختلقة: PBKDF2-HMAC-SHA256 لتفريع المفتاح، وAES/GCM/NoPadding للتشفير
 * مع مصادقة (GCM يكشف أي تلاعب بنفسه).
 */
object BackupCrypto {

    /** خوارزمية تفريع المفتاح. */
    const val KDF_ALGO = "PBKDF2WithHmacSHA256"

    /**
     * عدد دورات التفريع (أعلى = أبطأ وأقوى). 600 ألف هو توصية OWASP الحالية لـ PBKDF2-HMAC-SHA256.
     * العدد يُكتب داخل الملف، فتبقى النسخ القديمة (210 ألف) قابلة للفتح.
     */
    const val ITERATIONS = 600_000

    /** أدنى عدد دورات يُقبل عند الفتح: ملف بدورات ضعيفة لا يُفتح (يمنع إضعاف التفريع بتعديل الترويسة). */
    const val MIN_ITERATIONS = 100_000

    /** أقصر كلمة مرور تُقبل عند التشفير (حرف). */
    const val MIN_PASSWORD_CHARS = 8

    /**
     * أقصى عدد دورات يُقبل من ملف خارجي. الرقم يُقرأ من الملف نفسه، فلولا هذا السقف لعلّق ملفٌ
     * مصنوع عمداً (بمليارات الدورات) التطبيق عند محاولة فتحه.
     */
    const val MAX_ITERATIONS = 2_000_000

    /** طول مفتاح AES (بت). */
    const val KEY_BITS = 256

    /** حجم الملح (بايت). */
    private const val SALT_BYTES = 16

    /** حجم متجه التهيئة لوضع GCM (بايت). */
    private const val IV_BYTES = 12

    /** طول وسم المصادقة (بت). */
    private const val TAG_BITS = 128

    private val random = SecureRandom()

    /**
     * يشفّر نصاً بكلمة مرور ويرجع غلافاً جاهزاً للكتابة في الملف.
     * الغلاف يحمل خوارزمية التفريع والملح والمتجه والبيانات المشفّرة.
     */
    fun encrypt(plainText: String, password: String): JSONObject {
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val key = deriveKey(password, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))

        val out = JSONObject()
        out.put("format", BACKUP_FORMAT)
        out.put("formatVersion", BACKUP_FORMAT_VERSION)
        out.put("encrypted", true)
        val kdf = JSONObject()
        kdf.put("algo", KDF_ALGO)
        kdf.put("iterations", ITERATIONS)
        kdf.put("salt", Base64.getEncoder().encodeToString(salt))
        out.put("kdf", kdf)
        out.put("cipher", "AES/GCM/NoPadding")
        out.put("iv", Base64.getEncoder().encodeToString(iv))
        out.put("data", Base64.getEncoder().encodeToString(encrypted))
        return out
    }

    /**
     * يفكّ غلافاً مشفّراً. يرجع null إن كانت كلمة المرور خاطئة أو الملف تالفاً
     * (وضع GCM يكشف التلاعب بنفسه فلا نصّ تالفاً يُقبل).
     */
    fun decrypt(envelope: JSONObject, password: String): String? {
        return try {
            val kdf = envelope.optJSONObject("kdf") ?: return null
            val salt = Base64.getDecoder().decode(kdf.optString("salt"))
            val iv = Base64.getDecoder().decode(envelope.optString("iv"))
            val data = Base64.getDecoder().decode(envelope.optString("data"))
            val iterations = kdf.optInt("iterations", ITERATIONS)
            if (iterations !in MIN_ITERATIONS..MAX_ITERATIONS) return null
            // أطوال المعاملات تُفحص صراحةً: ملح قصير أو متجه غير 12 بايت = ملف غير سليم
            if (salt.size < SALT_BYTES || iv.size != IV_BYTES || data.size < TAG_BITS / 8) return null
            val key = deriveKey(password, salt, iterations)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
            String(cipher.doFinal(data), Charsets.UTF_8)
        } catch (e: AEADBadTagException) {
            null
        } catch (e: Exception) {
            null
        }
    }

    /** يفكّ مشتق المفتاح من كلمة المرور والملح (PBKDF2). */
    private fun deriveKey(password: String, salt: ByteArray, iterations: Int = ITERATIONS): SecretKeySpec {
        val chars = password.toCharArray()
        val spec = PBEKeySpec(chars, salt, iterations, KEY_BITS)
        try {
            val factory = SecretKeyFactory.getInstance(KDF_ALGO)
            val bytes = factory.generateSecret(spec).encoded
            return try {
                SecretKeySpec(bytes, "AES")
            } finally {
                // SecretKeySpec ينسخ المصفوفة، فنمسح الأصل من الذاكرة
                java.util.Arrays.fill(bytes, 0.toByte())
            }
        } finally {
            spec.clearPassword()
            java.util.Arrays.fill(chars, '\u0000')
        }
    }
}
