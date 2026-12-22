package com.obddoctor.update

/**
 * سياسات التحديث: المقارنة بين الإصدارات، وفترات التوقيت، وقواعد الروابط.
 *
 * كل ما هنا شيفرة صرفة بلا أندرويد — تُختبر مباشرة على JVM.
 */
object UpdatePolicy {

    /** أقل فاصل بين فحوصتين تلقائيتين: 6 ساعات. */
    const val CHECK_INTERVAL_MS: Long = 6L * 60L * 60L * 1000L

    /** مدة إخفاء التحديث بعد اختيار «لاحقاً»: 24 ساعة. */
    const val DISMISS_WINDOW_MS: Long = 24L * 60L * 60L * 1000L

    /** هامش مساحة إضافية لازم فوق حجم الملف (للملفات المؤقتة ونظام الملفات). */
    const val FREE_SPACE_MARGIN_BYTES: Long = 16L * 1024L * 1024L

    /**
     * يوجد تحديث فقط إذا كان رقم الإصدار البعيد **أكبر** من المثبَّت.
     *
     * رقم الإصدار دقائق منذ 1970 فيتزايد دائماً، فلا يتساوى مع نسخة مثبتة إلا لو كانت نفس النسخة.
     */
    fun isUpdateAvailable(remoteVersionCode: Long, installedVersionCode: Long): Boolean =
        remoteVersionCode > installedVersionCode

    /** هل يُسمح بفحص تلقائي الآن؟ (لا أكثر من مرة كل 6 ساعات) */
    fun shouldAutoCheck(nowMs: Long, lastCheckAtMs: Long): Boolean =
        lastCheckAtMs <= 0L || nowMs - lastCheckAtMs >= CHECK_INTERVAL_MS

    /**
     * هل التحديث مخفي بعد اختيار «لاحقاً»؟
     *
     * الإخفاء يخص إصداراً بعينه فقط، وينتهي بعد 24 ساعة.
     */
    fun isDismissed(
        nowMs: Long,
        dismissedVersionCode: Long,
        dismissedAtMs: Long,
        versionCode: Long,
    ): Boolean {
        if (dismissedVersionCode <= 0L || dismissedAtMs <= 0L) return false
        if (dismissedVersionCode != versionCode) return false
        return nowMs - dismissedAtMs < DISMISS_WINDOW_MS
    }

    /** هل نُشعر المستخدم بهذا الإصدار؟ (إشعار واحد لكل إصدار) */
    fun shouldNotifyVersion(lastNotifiedVersionCode: Long, versionCode: Long): Boolean =
        versionCode != lastNotifiedVersionCode

    /** هل تكفي المساحة الحرة لتنزيل ملف بحجم معيّن؟ */
    fun hasFreeSpace(freeBytes: Long, requiredBytes: Long): Boolean =
        requiredBytes > 0L && freeBytes >= requiredBytes + FREE_SPACE_MARGIN_BYTES
}

/**
 * قواعد الروابط: HTTPS فقط، ورابط الـ APK من صفحة Releases الرسمية فقط.
 */
object UpdateUrls {

    /** صاحب المستودع. */
    const val OWNER = "AbdAleziz"

    /** اسم المستودع. */
    const val REPO = "OBD-Doctor"

    /** ملف بيانات التحديث في أحدث إصدار منشور (لا يشمل الإصدارات المؤقتة prerelease). */
    const val MANIFEST_URL = "https://github.com/$OWNER/$REPO/releases/latest/download/update.json"

    /** بادئة مسارات تنزيل الإصدارات — أي رابط APK يجب أن يبدأ بها. */
    const val DOWNLOAD_PREFIX = "https://github.com/$OWNER/$REPO/releases/download/"

    /** هل الرابط HTTPS؟ */
    fun isHttps(url: String): Boolean = url.regionMatches(0, "https://", 0, 8, ignoreCase = true)

    /**
     * هل يُسمح برابط الـ APK؟
     *
     * يجب أن يكون HTTPS وأن يبدأ ببادئة [DOWNLOAD_PREFIX] (إصدارات المستودع فقط)،
     * وألا يحتوي مسارات ملتوية (`..`) ولا مسافات (تحقّق إضافي من التنزيل).
     */
    fun isAllowedApkUrl(url: String): Boolean {
        if (!isHttps(url)) return false
        if (!url.startsWith(DOWNLOAD_PREFIX)) return false
        if (url.any { it.isWhitespace() || it.isISOControl() }) return false
        if (url.contains("..")) return false
        // لا ترميز نسبة مئوية (يخفي ../ بعد فك الترميز على الخادم)، ولا شرطة معكوسة، ولا استعلام أو شظية،
        // ولا @ (يحوّل المضيف الحقيقي): رابط إصدار GitHub العادي لا يحتاج أياً منها
        if (url.any { it == '%' || it == '\\' || it == '?' || it == '#' || it == '@' }) return false
        return true
    }

    /** المضيفون المسموحون في سلسلة التنزيل: GitHub ومستودع ملفات إصداراته فقط. */
    private val TRUSTED_HOSTS = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "github-releases.githubusercontent.com",
    )

    /**
     * هل الرابط HTTPS ومضيفه من القائمة البيضاء؟ يُفحص عند كل قفزة تحويل
     * فلا يستطيع تحويل خبيث إرسالنا إلى مضيف آخر.
     */
    fun isTrustedHost(url: String): Boolean {
        if (!isHttps(url)) return false
        val host = try {
            java.net.URI(url).host
        } catch (e: Exception) {
            null
        } ?: return false
        return host.lowercase() in TRUSTED_HOSTS
    }
}
