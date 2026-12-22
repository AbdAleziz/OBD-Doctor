package com.obddoctor.update

import android.content.Context

/**
 * حالة التحديث المحفوظة على الجهاز.
 *
 * لا تُحفظ هنا أي بيانات شخصية ولا أي بيانات سيارات — أرقام إصدارات وأوقات فقط.
 */
class UpdatePrefs(context: Context) {

    private val sp = context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    /** وقت آخر فحص تم (تلقائي أو يدوي) — عليه يُطبَّق فاصل 6 ساعات. */
    var lastCheckAtMs: Long
        get() = sp.getLong(KEY_LAST_CHECK, 0L)
        set(value) {
            sp.edit().putLong(KEY_LAST_CHECK, value).apply()
        }

    /** رقم الإصدار الذي اختاره المستخدم «لاحقاً» في آخر مرة. */
    var dismissedVersionCode: Long
        get() = sp.getLong(KEY_DISMISSED_VERSION, 0L)
        set(value) {
            sp.edit().putLong(KEY_DISMISSED_VERSION, value).apply()
        }

    /** وقت اختيار «لاحقاً» (يبدأ منه العدّ 24 ساعة). */
    var dismissedAtMs: Long
        get() = sp.getLong(KEY_DISMISSED_AT, 0L)
        set(value) {
            sp.edit().putLong(KEY_DISMISSED_AT, value).apply()
        }

    /** آخر إصدار شُيّر عنه المستخدم بإشعار (إشعار واحد لكل إصدار). */
    var lastNotifiedVersionCode: Long
        get() = sp.getLong(KEY_NOTIFIED_VERSION, 0L)
        set(value) {
            sp.edit().putLong(KEY_NOTIFIED_VERSION, value).apply()
        }

    /** إصدار وُجد في الخلفية ولم يُشهر بعد (لأن إذن الإشعارات غير ممنوح). */
    var pendingNotificationVersionCode: Long
        get() = sp.getLong(KEY_PENDING_VERSION, 0L)
        set(value) {
            sp.edit().putLong(KEY_PENDING_VERSION, value).apply()
        }

    /** اسم آخر إصدار معروف (للعرض في سجل التشغيل). */
    var lastKnownVersionName: String
        get() = sp.getString(KEY_LAST_NAME, "").orEmpty()
        set(value) {
            sp.edit().putString(KEY_LAST_NAME, value).apply()
        }

    companion object {
        /** اسم ملف التفضيلات. */
        const val NAME = "update_state"

        private const val KEY_LAST_CHECK = "last_check_at"
        private const val KEY_DISMISSED_VERSION = "dismissed_version"
        private const val KEY_DISMISSED_AT = "dismissed_at"
        private const val KEY_NOTIFIED_VERSION = "notified_version"
        private const val KEY_PENDING_VERSION = "pending_version"
        private const val KEY_LAST_NAME = "last_version_name"
    }
}
