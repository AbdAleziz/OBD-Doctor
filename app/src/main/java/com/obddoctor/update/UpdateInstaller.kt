package com.obddoctor.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

/**
 * تثبيت ملف التحديث عبر مثبّت النظام.
 *
 * الملف داخل `cacheDir/updates/` ويُشارَك عبر FileProvider بصلاحية قراءة مؤقتة فقط،
 * فالتطبيق لا يشارك أي ملف من مساحة التطبيق الخاصة.
 */
internal object UpdateInstaller {

    /** نتيجة محاولة التثبيت. */
    sealed class Outcome {
        /** فُتح مثبّت النظام. */
        object Started : Outcome()

        /** المستخدم لم يسمح بعد بتثبيت الحزم — يلزم فتح إعدادات النظام. */
        object NeedsPermission : Outcome()

        /** فشل فتح المثبّت. */
        data class Failed(val reason: String) : Outcome()
    }

    /** هل يسمح التطبيق بتثبيت الحزم الآن؟ */
    fun canRequestInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    /** يفتح مثبّت النظام على ملف التحديث. */
    fun install(context: Context, file: File): Outcome {
        if (!file.isFile) return Outcome.Failed("file missing")
        if (!canRequestInstall(context)) return Outcome.NeedsPermission
        return try {
            val authority = "${context.packageName}.files"
            val uri = FileProvider.getUriForFile(context, authority, file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            Outcome.Started
        } catch (e: Exception) {
            Outcome.Failed(e.message ?: "cannot start installer")
        }
    }

    /** يفتح إعدادات «تثبيت من مصادر غير معروفة» لهذا التطبيق. */
    fun openUnknownSourcesSettings(context: Context): Boolean = try {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    } catch (e: Exception) {
        false
    }
}
