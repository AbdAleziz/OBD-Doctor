package com.obddoctor.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import java.io.File

/**
 * فحص ملف الـ APK قبل تثبيته — يُرفض الملف ويُحذف عند أي فشل.
 *
 * الفحوص بالترتيب:
 * 1. الحجم يطابق `update.json`.
 * 2. بصمة SHA-256 تطابق `update.json`.
 * 3. اسم الحزمة يساوي حزمة التطبيق المثبَّتة (`com.obddoctor`).
 * 4. رقم الإصدار في الملف أكبر من رقم الإصدار المثبَّت.
 * 5. شهادة التوقيع مطابقة لشهادة التطبيق المثبَّت (مع اختلاف طريقة القراءة بين 26–27 و28+).
 */
internal object ApkVerifier {

    /** نتيجة الفحص. */
    sealed class Result {
        /** الملف صالح. */
        object Ok : Result()

        /** الملف مرفوض مع سبب. */
        data class Failed(val reason: String) : Result()
    }

    fun verify(context: Context, file: File, info: UpdateInfo): Result {
        if (!file.isFile) return Result.Failed("file missing")
        if (file.length() != info.size) {
            return Result.Failed("size mismatch: ${file.length()} != ${info.size}")
        }
        val digest = sha256(file) ?: return Result.Failed("cannot compute sha256")
        if (!digest.equals(info.sha256, ignoreCase = true)) {
            return Result.Failed("sha256 mismatch")
        }

        val pm = context.packageManager
        val flags = signingFlags()
        val archive = try {
            pm.getPackageArchiveInfo(file.absolutePath, flags)
        } catch (e: Exception) {
            null
        } ?: return Result.Failed("not a valid APK")

        if (archive.packageName != context.packageName) {
            return Result.Failed("package mismatch: ${archive.packageName}")
        }

        val installed = try {
            pm.getPackageInfo(context.packageName, flags)
        } catch (e: PackageManager.NameNotFoundException) {
            return Result.Failed("installed package not found")
        }

        val archiveCode = versionCodeOf(archive)
        val installedCode = versionCodeOf(installed)
        // رقم الإصدار داخل الملف يجب أن يطابق المعلن: لا يُقبل ملف يعلن رقماً ويحمل آخر
        if (archiveCode != info.versionCode) {
            return Result.Failed("versionCode differs from manifest: $archiveCode != ${info.versionCode}")
        }
        if (archiveCode <= installedCode) {
            return Result.Failed("versionCode not newer: $archiveCode <= $installedCode")
        }

        val archiveCerts = certificatesOf(archive)
        val installedCerts = certificatesOf(installed)
        if (archiveCerts.isEmpty() || installedCerts.isEmpty()) return Result.Failed("certificate missing")
        if (archiveCerts != installedCerts) return Result.Failed("certificate mismatch")

        return Result.Ok
    }

    /** رايات قراءة التوقيع: API 28+ تستخدم GET_SIGNING_CERTIFICATES. */
    @Suppress("DEPRECATION")
    private fun signingFlags(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }

    /** رقم الإصدار (long على API 28+). */
    @Suppress("DEPRECATION")
    private fun versionCodeOf(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()

    /** بصمات شهادات التوقيع (Set — الترتيب غير مهم). */
    @Suppress("DEPRECATION")
    private fun certificatesOf(info: PackageInfo): Set<String> {
        val signatures: Array<Signature> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signing = info.signingInfo ?: return emptySet()
            signing.apkContentsSigners ?: return emptySet()
        } else {
            info.signatures ?: return emptySet()
        }
        return signatures.mapNotNull { sha256(it.toByteArray()) }.toSet()
    }
}
