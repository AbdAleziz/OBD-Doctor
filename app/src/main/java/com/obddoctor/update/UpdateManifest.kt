package com.obddoctor.update

import org.json.JSONException
import org.json.JSONObject

/**
 * بيانات تحديث واحدة كما وُصفت في ملف `update.json` المرفوع مع كل إصدار على GitHub Releases.
 *
 * الملف يُنشأ في CI عبر `jq` بعد حساب الحجم والبصمة من ملف الـ APK النهائي، فلا يدخل أي مفتاح
 * أو رمز داخل التطبيق: التطبيق يقرأ ملفاً عاماً عبر HTTPS فقط.
 */
data class UpdateInfo(
    /** رقم الإصدار الرقمي (دقائق منذ 1970) — هو معيار المقارنة الوحيد. */
    val versionCode: Long,
    /** اسم الإصدار الظاهر للمستخدم (مثال: 1.2.0). */
    val versionName: String,
    /** رابط الـ APK على GitHub Releases. */
    val apkUrl: String,
    /** الحجم المعلن للملف بالبايت. */
    val size: Long,
    /** بصمة SHA-256 hexadecimal للملف النهائي. */
    val sha256: String,
    /** ملاحظات الإصدار (من رسالة الوسم المُعنون) — قد تكون فارغة. */
    val notes: String,
)

/** نتيجة قراءة ملف التحديث. */
sealed class ManifestParse {

    /** ملف صالح. */
    data class Ok(val info: UpdateInfo) : ManifestParse()

    /** ملف مرفوض مع سبب مكتوب (للتشخيص لا للعرض للمستخدم). */
    data class Invalid(val reason: String) : ManifestParse()
}

/**
 * قارئ `update.json`: شيفرة صرفة بلا أندرويد (قابلة للاختبار على JVM).
 *
 * القواعد: كل حقل إلزامي موجود ونوعه صحيح، ورقم الإصدار موجب صحيح، والبصمة 64 خانة سداسية،
 * ورابط الـ APK HTTPS ويبدأ ببادئة Releases الرسمية. أي خلل يُنتج [ManifestParse.Invalid]
 * بدل رمي استثناء — الملف يأتي من الشبكة فلا يُفترض أن يكون سليماً.
 */
object UpdateManifest {

    /** أقصى حجم مقبول لملف JSON (128 ألف حرف) — الملف ملف بيانات صغير. */
    const val MAX_MANIFEST_CHARS = 128 * 1024

    fun parse(raw: String): ManifestParse {
        if (raw.length > MAX_MANIFEST_CHARS) {
            return ManifestParse.Invalid("manifest too large: ${raw.length}")
        }
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ManifestParse.Invalid("empty manifest")

        val obj = try {
            JSONObject(trimmed)
        } catch (e: JSONException) {
            return ManifestParse.Invalid("malformed json: ${e.message}")
        }

        val versionCode = positiveLong(obj, "versionCode")
            ?: return ManifestParse.Invalid("versionCode missing or not a positive integer")

        val versionName = stringField(obj, "versionName")
            ?: return ManifestParse.Invalid("versionName missing or not a string")
        if (versionName.isBlank()) return ManifestParse.Invalid("versionName is blank")

        val apkUrl = stringField(obj, "apkUrl")
            ?: return ManifestParse.Invalid("apkUrl missing or not a string")
        if (!UpdateUrls.isAllowedApkUrl(apkUrl)) {
            return ManifestParse.Invalid("apkUrl is not an allowed release URL")
        }

        val size = positiveLong(obj, "size")
            ?: return ManifestParse.Invalid("size missing or not a positive integer")

        val sha256 = stringField(obj, "sha256")
            ?: return ManifestParse.Invalid("sha256 missing or not a string")
        if (!isSha256Hex(sha256)) return ManifestParse.Invalid("sha256 is not 64 hex chars")

        // الملاحظات اختيارية: قد تكون فارغة، لكن إن وُجدت فلن تكون من نوع غير النص
        val notes: String
        if (!obj.has("notes") || obj.isNull("notes")) {
            notes = ""
        } else {
            val rawNotes = obj.opt("notes")
            if (rawNotes !is String) return ManifestParse.Invalid("notes is not a string")
            notes = rawNotes
        }

        return ManifestParse.Ok(
            UpdateInfo(
                versionCode = versionCode,
                versionName = versionName.trim(),
                apkUrl = apkUrl,
                size = size,
                sha256 = sha256.lowercase(),
                notes = notes.trim(),
            ),
        )
    }

    /** حقل رقمي موجب صحيح (يُرفض الكسر والرقم السالب والصفر). */
    private fun positiveLong(obj: JSONObject, key: String): Long? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val value = obj.opt(key) ?: return null
        if (value !is Number) return null
        val d = value.toDouble()
        if (d <= 0.0 || d != Math.floor(d) || d > Long.MAX_VALUE.toDouble()) return null
        return value.toLong()
    }

    /** حقل نصي (null إن كان غائباً أو من نوع آخر). */
    private fun stringField(obj: JSONObject, key: String): String? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val value = obj.opt(key) ?: return null
        if (value !is String) return null
        return value
    }

    /** بصمة SHA-256: 64 خانة سداسية (لا تحتمل أي حرف آخر). */
    fun isSha256Hex(value: String): Boolean {
        if (value.length != 64) return false
        return value.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
    }
}
