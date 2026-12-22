package com.obddoctor.update

import java.io.File
import java.security.MessageDigest

/** محارف الست عشري. */
private const val HEX = "0123456789abcdef"

/** تحويل مصفوفة بايت إلى نص سداسي (أحرف صغيرة). */
internal fun ByteArray.toHex(): String {
    val out = StringBuilder(size * 2)
    for (b in this) {
        val v = b.toInt() and 0xff
        out.append(HEX[v ushr 4])
        out.append(HEX[v and 0x0f])
    }
    return out.toString()
}

/** بصمة SHA-256 لمصفوفة بايت (شهادة توقيع مثلاً). */
internal fun sha256(bytes: ByteArray): String = try {
    MessageDigest.getInstance("SHA-256").digest(bytes).toHex()
} catch (e: Exception) {
    ""
}

/**
 * بصمة SHA-256 لملف كامل.
 *
 * تُحسب من الملف النهائي بعد التنزيل (وليست أثناءه) — فحص مستقل يلتقط أي تبديل في النقل.
 */
internal fun sha256(file: File): String? = try {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    digest.digest().toHex()
} catch (e: Exception) {
    null
}
