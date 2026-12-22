package com.obddoctor.update

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/**
 * فحص يومي للتحديثات في الخلفية (يتطلب شبكة).
 *
 * الفحص الخلفي **لا يزعج المستخدم أبداً**: لا انهيار، ولا رسالة في الشاشة، ولا إشعار
 * إلا مرة واحدة لكل إصدار. أي خطأ (لا شبكة، 404، ملف تالف) يُتجاهل بصمت.
 */
class UpdateWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        try {
            val result = UpdateRemote.fetch()
            if (result !is RemoteResult.Ok) return Result.success()
            val info = result.info
            if (!UpdatePolicy.isUpdateAvailable(info.versionCode, installedVersionCode(context))) {
                return Result.success()
            }
            val prefs = UpdatePrefs(context)
            val now = System.currentTimeMillis()
            if (UpdatePolicy.isDismissed(now, prefs.dismissedVersionCode, prefs.dismissedAtMs, info.versionCode)) {
                return Result.success()
            }
            if (!UpdatePolicy.shouldNotifyVersion(prefs.lastNotifiedVersionCode, info.versionCode)) {
                return Result.success()
            }
            prefs.lastKnownVersionName = info.versionName
            if (UpdateNotifier.hasPermission(context)) {
                UpdateNotifier.post(context, info.versionName)
                prefs.lastNotifiedVersionCode = info.versionCode
                prefs.pendingNotificationVersionCode = 0L
            } else {
                // لا إذن إشعارات: يُحفظ الإصدار، ويظهر الإشعار بعد تفاعل المستخدم
                prefs.pendingNotificationVersionCode = info.versionCode
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // الفحص الخلفي لا يُظهر شيئاً ولا يُوقف التطبيق
        }
        return Result.success()
    }

    companion object {
        /** اسم العمل الدوري. */
        const val WORK_NAME = "app_update_check_daily"

        /** فترة التنفيذ (24 ساعة). */
        const val INTERVAL_HOURS = 24L

        /** يسجّل العمل الدوري (آمن التكرار). */
        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<UpdateWorker>(INTERVAL_HOURS, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
