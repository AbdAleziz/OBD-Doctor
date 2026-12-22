package com.obddoctor.update

/** أخطاء التحديث المعروفة (تُترجم إلى نصوص في resources). */
enum class UpdateError {
    /** لا خطأ. */
    NONE,

    /** لا يوجد اتصال بالإنترنت. */
    OFFLINE,

    /** ردّ غير صالح أو ملف غير موجود (404). */
    BAD_RESPONSE,

    /** لا توجد مساحة كافية. */
    NO_SPACE,

    /** فشل التنزيل. */
    DOWNLOAD_FAILED,

    /** فشل التحقق من الملف (حجم/بصمة/توقيع). */
    VERIFY_FAILED,

    /** التطبيق يسجّل جلسة فحص حالياً. */
    RECORDING_ACTIVE,

    /** تعذّر فتح مثبّت النظام. */
    INSTALL_FAILED,
}

/** مرحلة واجهة التحديث. */
enum class UpdatePhase {
    /** لا شيء جارٍ. */
    IDLE,

    /** جارٍ الفحص. */
    CHECKING,

    /** تحديث متاح — نافذة العرض مفتوحة. */
    DIALOG,

    /** جارٍ التنزيل. */
    DOWNLOADING,

    /** فشل التنزيل أو التحقق — مع إمكانية إعادة المحاولة. */
    DOWNLOAD_FAILED,

    /** يلزم إذن تثبيت الحزم من إعدادات النظام. */
    NEEDS_PERMISSION,

    /** تم فتح مثبّت النظام. */
    INSTALLING,
}

/** حالة التحديث كما تراها الواجهة. */
data class UpdateUiState(
    val phase: UpdatePhase = UpdatePhase.IDLE,
    val info: UpdateInfo? = null,
    val file: java.io.File? = null,
    val bytesDone: Long = 0L,
    val bytesTotal: Long = 0L,
    val error: UpdateError = UpdateError.NONE,
)

/** أحداث لحظية تُعرض كرسالة قصيرة (Toast). */
sealed class UpdateEvent {
    /** التطبيق على أحدث إصدار. */
    data class UpToDate(val versionName: String) : UpdateEvent()

    /** فشل الفحص. */
    data class CheckFailed(val error: UpdateError) : UpdateEvent()

    /** يوجد تحديث. */
    data class Available(val info: UpdateInfo) : UpdateEvent()

    /** فشل أثناء التنزيل أو التثبيت. */
    data class Failed(val error: UpdateError) : UpdateEvent()
}

/** استثناء داخلي يحمل نوع الخطأ المعروف. */
internal class UpdateException(val error: UpdateError) : Exception("update error: $error")
