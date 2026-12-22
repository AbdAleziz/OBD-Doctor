package com.obddoctor.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.obddoctor.MainActivity
import com.obddoctor.R

/**
 * إشعار «يتوفّر تحديث» — في قناة مستقلة عن إشعارات التذكيرات.
 *
 * يُنشر مرة واحدة لكل إصدار، ونقره يفتح التطبيق ويعرض نافذة التحديث.
 */
internal object UpdateNotifier {

    /** معرّف قناة الإشعارات (مستقلة عن قناة التذكيرات). */
    const val CHANNEL_ID = "app_updates"

    /** معرّف الإشعار. */
    const val NOTIFICATION_ID = 4301

    /** وسيلة إضافية في النية: افتح التطبيق مع عرض نافذة التحديث. */
    const val EXTRA_SHOW_UPDATE = "com.obddoctor.update.SHOW_UPDATE"

    /** هل المستخدم سمح بالإشعارات؟ */
    fun hasPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED

    /** ينشئ القناة (مرة واحدة — العملية آمنة التكرار). */
    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.upd_notify_channel),
            NotificationManager.IMPORTANCE_DEFAULT,
        )
        manager.createNotificationChannel(channel)
    }

    /** ينشر إشعار التحديث. */
    fun post(context: Context, versionName: String) {
        if (!hasPermission(context)) return
        ensureChannel(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra(EXTRA_SHOW_UPDATE, true)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = context.getString(R.string.upd_notify_text, versionName)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_update)
            .setContentTitle(context.getString(R.string.upd_notify_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            // بلا إذن إشعارات: تُتجاهل بهدوء (لا انهيار ولا إزعاج)
        }
    }
}
