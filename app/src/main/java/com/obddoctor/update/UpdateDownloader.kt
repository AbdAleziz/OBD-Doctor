package com.obddoctor.update

import android.content.Context
import android.os.StatFs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

/**
 * تنزيل ملف التحديث إلى `cacheDir/updates/`.
 *
 * قواعد مطبَّقة أثناء التنزيل:
 * - فحص المساحة الحرة قبل البدء (لا تنزيل يُفشل بسبب امتلاء المساحة).
 * - لا يُكتب أكثر من الحجم المعلن في `update.json` (سقف صارم).
 * - حذف كل الملفات الناقصة والقديمة قبل كل تنزيل جديد.
 * - أي فشل (أو إلغاء) يحذف الملف الناقص فوراً.
 * - البصمة تُحسب أثناء التنزيل وتُقارن بالمعلن قبل اعتماد الملف.
 */
internal class UpdateDownloader(context: Context) {

    private val dir = File(context.cacheDir, DIR_NAME)

    /**
     * ينزّل الملف ويعيده جاهزاً للفحص.
     *
     * @throws UpdateException عند الفشل (نوع الخطأ معروف لعرض رسالة مناسبة).
     * @throws CancellationException عند الإلغاء.
     */
    suspend fun download(
        info: UpdateInfo,
        onProgress: (Long, Long) -> Unit,
        isCancelled: () -> Boolean,
    ): File = withContext(Dispatchers.IO) {
        cleanup()
        if (!dir.exists() && !dir.mkdirs()) {
            throw UpdateException(UpdateError.DOWNLOAD_FAILED)
        }

        // المساحة الحرة أولاً: لا نبدأ تنزيلاً لن يُكمل
        val free = try {
            StatFs(dir.absolutePath).availableBytes
        } catch (e: Exception) {
            0L
        }
        if (!UpdatePolicy.hasFreeSpace(free, info.size)) {
            throw UpdateException(UpdateError.NO_SPACE)
        }

        val target = File(dir, "ObdDoctor-${sanitizeFileName(info.versionName)}.apk")
        val partial = File(dir, target.name + ".part")
        val conn = try {
            UpdateHttp.openDownload(info.apkUrl)
        } catch (e: Exception) {
            throw UpdateException(UpdateError.DOWNLOAD_FAILED)
        }

        try {
            val digest = MessageDigest.getInstance("SHA-256")
            var done = 0L
            conn.inputStream.use { input ->
                FileOutputStream(partial).use { out ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (done < info.size) {
                        coroutineContext.ensureActive()
                        if (isCancelled()) throw CancellationException("download cancelled")
                        val want = minOf(buffer.size.toLong(), info.size - done).toInt()
                        val read = input.read(buffer, 0, want)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        done += read
                        onProgress(done, info.size)
                    }
                    // بيانات بعد الحجم المعلن = الملف أكبر من المعلن: يُرفض
                    if (input.read() >= 0) throw UpdateException(UpdateError.VERIFY_FAILED)
                    out.flush()
                }
            }
            if (done != info.size) throw UpdateException(UpdateError.VERIFY_FAILED)
            val hex = digest.digest().toHex()
            if (!hex.equals(info.sha256, ignoreCase = true)) {
                throw UpdateException(UpdateError.VERIFY_FAILED)
            }
            if (!partial.renameTo(target)) throw UpdateException(UpdateError.DOWNLOAD_FAILED)
            target
        } catch (e: Exception) {
            partial.delete()
            target.delete()
            throw e
        } finally {
            conn.disconnect()
        }
    }

    /** يحذف كل الملفات الناقصة والقديمة من مجلد التنزيلات. */
    fun cleanup() {
        val files = dir.listFiles() ?: return
        files.forEach { it.delete() }
    }

    /**
     * اسم ملف آمن: لا مسارات ولا محارف غريبة (اسم الإصدار يأتي من الشبكة).
     */
    private fun sanitizeFileName(value: String): String {
        val cleaned = value.map { c ->
            if (c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c == '.' || c == '-' || c == '_') c else '_'
        }.joinToString("")
        return cleaned.ifBlank { "update" }.trim('.', '_').ifBlank { "update" }
    }

    companion object {
        /** اسم مجلد التنزيلات داخل cacheDir. */
        const val DIR_NAME = "updates"

        private const val BUFFER_SIZE = 64 * 1024
    }
}
