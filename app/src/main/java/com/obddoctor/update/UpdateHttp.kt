package com.obddoctor.update

import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * النقل عبر `HttpURLConnection` — بلا أي مكتبة خارجية وبلا أي رمز وصول.
 *
 * كل الاتصالات HTTPS فقط، ولا يُرسل التطبيق سوى ترويسة User-Agent عادية.
 */
internal object UpdateHttp {

    /** ترويسة User-Agent (GitHub لا يقبل الطلبات بدونها). */
    const val USER_AGENT = "OBD-Doctor-Update/1.0"

    /** أقصى حجم لملف بيانات التحديث (بالكيلوبايت). */
    const val MAX_MANIFEST_BYTES = 128 * 1024

    /** مهلة الاتصال (مللي ثانية). */
    const val CONNECT_TIMEOUT_MS = 15_000

    /** مهلة القراءة (مللي ثانية). */
    const val READ_TIMEOUT_MS = 30_000

    /**
     * ينزّل ملف بيانات التحديث كنص.
     *
     * @throws FileNotFoundException إذا لم يوجد الملف (404) — لا يوجد تحديث منشور بعد.
     * @throws IOException في أي خطأ شبكة أو استجابة غير سليمة.
     */
    fun fetchManifest(url: String): String {
        val conn = open(url)
        try {
            return conn.inputStream.use { readBounded(it, MAX_MANIFEST_BYTES) }
        } finally {
            conn.disconnect()
        }
    }

    /**
     * يفتح اتصال تنزيل ويعيده مفتوحاً — streaming بلا تحميل الملف في الذاكرة.
     */
    fun openDownload(url: String): HttpURLConnection {
        val conn = open(url)
        val code = conn.responseCode
        if (code != HttpURLConnection.HTTP_OK) {
            conn.disconnect()
            throw FileNotFoundException("HTTP $code for $url")
        }
        // الرابط النهائي بعد إعادة التوجيه (GitHub يوجّه إلى مستودع الملفات) يجب أن يبقى HTTPS
        return conn
    }

    /** أقصى عدد قفزات تحويل (GitHub يستعمل قفزة أو اثنتين). */
    private const val MAX_REDIRECTS = 5

    /**
     * يفتح اتصالاً ويتحقق من نجاح الاستجابة.
     *
     * التحويلات تُتبَّع يدوياً: كل قفزة يجب أن تكون HTTPS ومضيفها من القائمة البيضاء
     * ([UpdateUrls.isTrustedHost])، فلا يُرسَل الطلب أصلاً إلى مضيف غريب.
     */
    private fun open(url: String): HttpURLConnection {
        var current = url
        var hops = 0
        while (true) {
            if (!UpdateUrls.isTrustedHost(current)) throw IOException("refusing an untrusted URL: $current")
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                useCaches = false
                setRequestProperty("User-Agent", USER_AGENT)
            }
            val code = try {
                conn.responseCode
            } catch (e: IOException) {
                conn.disconnect()
                throw e
            }
            when (code) {
                HttpURLConnection.HTTP_OK -> return conn
                301, 302, 303, 307, 308 -> {
                    val location = conn.getHeaderField("Location")
                    conn.disconnect()
                    if (location.isNullOrBlank() || ++hops > MAX_REDIRECTS) throw IOException("bad redirect")
                    current = try {
                        URL(URL(current), location).toString()
                    } catch (e: Exception) {
                        throw IOException("bad redirect target")
                    }
                }
                else -> {
                    conn.disconnect()
                    throw FileNotFoundException("HTTP $code for $url")
                }
            }
        }
    }

    /** يقرأ حتى [limit] بايت فقط — لا ملف بلا سقف. */
    internal fun readBounded(input: InputStream, limit: Int): String {
        val buffer = ByteArray(8 * 1024)
        // تُجمَّع البايتات ثم تُفكّ مرة واحدة: الحرف العربي قد ينقسم بين دفعتين من الشبكة
        val out = ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > limit) throw IOException("response larger than $limit bytes")
            out.write(buffer, 0, read)
        }
        return String(out.toByteArray(), Charsets.UTF_8)
    }
}
