package com.obddoctor.update

import android.content.Context
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * مركز التحديث: نقطة واحدة تربط الفحص والتنزيل والتثبيت والواجهة.
 *
 * النطاق هنا **على مستوى التطبيق** لا على مستوى الشاشة: التنزيل يستمر عند تدوير الشاشة
 * أو تبديل التبويبات، والواجهة تشترك في الحالة عبر [state].
 */
object UpdateCenter {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(UpdateUiState())

    /** الحالة الحالية للتحديث (تدرّج التنزيل ونافذة العرض). */
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<UpdateEvent>(extraBufferCapacity = 8)

    /** أحداث لحظية (رسالة قصيرة بعد الفحص اليدوي). */
    val events = _events.asSharedFlow()

    private var downloadJob: Job? = null

    @Volatile
    private var cancelRequested = false

    private val _recording = MutableStateFlow(false)

    /** هل التطبيق يسجّل جلسة فحص الآن؟ (يمنع عرض خيار بدء التنزيل) */
    val recording: StateFlow<Boolean> = _recording.asStateFlow()

    private var pendingInstall: File? = null

    @Volatile
    private var lastForcedShowAtMs = 0L

    private const val FORCED_SHOW_COOLDOWN_MS = 60_000L

    /** تُستدعى من ObdViewModel عند بدء/إيقاف تسجيل الجلسة. */
    fun onRecordingStateChanged(active: Boolean) {
        _recording.value = active
    }

    /** تُستدعى عند فتح التطبيق. */
    fun onAppStart(context: Context, showUpdate: Boolean = false) {
        val app = context.applicationContext
        UpdateWorker.schedule(app)
        scope.launch { check(app, manual = false, forceShow = showUpdate) }
    }

    /** تُستدعى عند العودة إلى الشاشة (بعد إعدادات «مصادر غير معروفة» مثلاً). */
    fun onActivityResumed(context: Context) {
        if (_state.value.phase != UpdatePhase.NEEDS_PERMISSION) return
        val file = pendingInstall ?: return
        if (!UpdateInstaller.canRequestInstall(context)) return
        pendingInstall = null
        launchInstaller(context, file)
    }

    /** فحص يدوي من زر «تحقق من التحديثات» (يتجاوز فاصل 6 ساعات). */
    fun checkNow(context: Context) {
        val app = context.applicationContext
        scope.launch { check(app, manual = true, forceShow = false) }
    }

    /** إعادة العرض عند فتح التطبيق من إشعار التحديث. */
    fun showUpdate(context: Context) {
        // النشاط الرئيسي مُصدَّر، فأي تطبيق قادر على إرسال هذه النية: نحدّ التكرار كي لا تُستعمل لإغراق الشبكة
        val now = System.currentTimeMillis()
        if (now - lastForcedShowAtMs < FORCED_SHOW_COOLDOWN_MS) return
        lastForcedShowAtMs = now
        val app = context.applicationContext
        scope.launch { check(app, manual = false, forceShow = true) }
    }

    /**
     * «لاحقاً»: إخفاء هذه النسخة 24 ساعة.
     *
     * الإخفاء يُسجَّل لنافذة التحديث فقط — فإغلاق رسالة خطأ التنزيل لا يخفي التحديث.
     */
    fun dismissDialog(context: Context) {
        val current = _state.value
        val info = current.info
        if (info != null && current.phase == UpdatePhase.DIALOG) {
            val prefs = UpdatePrefs(context)
            prefs.dismissedVersionCode = info.versionCode
            prefs.dismissedAtMs = System.currentTimeMillis()
        }
        _state.value = UpdateUiState()
    }

    /** بدء تنزيل التحديث المعروض. */
    fun startDownload(context: Context) {
        if (_recording.value) {
            _state.value = _state.value.copy(error = UpdateError.RECORDING_ACTIVE)
            _events.tryEmit(UpdateEvent.Failed(UpdateError.RECORDING_ACTIVE))
            return
        }
        val info = _state.value.info ?: return
        downloadJob?.cancel()
        cancelRequested = false
        val app = context.applicationContext
        downloadJob = scope.launch {
            try {
                _state.value = UpdateUiState(phase = UpdatePhase.DOWNLOADING, info = info, bytesTotal = info.size)
                val file = UpdateDownloader(app).download(
                    info = info,
                    onProgress = { done, total ->
                        _state.value = _state.value.copy(bytesDone = done, bytesTotal = total)
                    },
                    isCancelled = { cancelRequested },
                )
                val verified = ApkVerifier.verify(app, file, info)
                if (verified is ApkVerifier.Result.Failed) {
                    file.delete()
                    fail(UpdateError.VERIFY_FAILED, info)
                    return@launch
                }
                _state.value = UpdateUiState(phase = UpdatePhase.INSTALLING, info = info, file = file)
                launchInstaller(app, file)
            } catch (e: kotlinx.coroutines.CancellationException) {
                _state.value = UpdateUiState()
                throw e
            } catch (e: UpdateException) {
                fail(e.error, info)
            } catch (e: Exception) {
                fail(UpdateError.DOWNLOAD_FAILED, info)
            }
        }
    }

    /** إلغاء التنزيل وحذف الملفات الناقصة. */
    fun cancelDownload(context: Context) {
        cancelRequested = true
        downloadJob?.cancel()
        downloadJob = null
        val app = context.applicationContext
        scope.launch { UpdateDownloader(app).cleanup() }
        _state.value = UpdateUiState()
    }

    /** إعادة المحاولة بعد فشل (تبدأ من الصفر بملف نظيف). */
    fun retryDownload(context: Context) {
        val info = _state.value.info ?: return
        _state.value = UpdateUiState(phase = UpdatePhase.DIALOG, info = info)
        startDownload(context)
    }

    /** فتح إعدادات «تثبيت من مصادر غير معروفة» لهذا التطبيق. */
    fun openInstallSettings(context: Context) {
        UpdateInstaller.openUnknownSourcesSettings(context.applicationContext)
    }

    /** الفحص نفسه: يدوي (يتجاوز الفاصل) أو تلقائي (مرة كل 6 ساعات). */
    private suspend fun check(context: Context, manual: Boolean, forceShow: Boolean) {
        // لا يُمسح تنزيل جارٍ أو تثبيت ينتظر الإذن بفحص جديد (ضغط الإشعار أو إعادة إنشاء الشاشة)
        if (isBusy()) return
        val prefs = UpdatePrefs(context)
        val now = System.currentTimeMillis()
        if (!manual && !forceShow && !UpdatePolicy.shouldAutoCheck(now, prefs.lastCheckAtMs)) return
        prefs.lastCheckAtMs = now
        _state.value = UpdateUiState(phase = UpdatePhase.CHECKING)

        val result = UpdateRemote.fetch()
        // قد يكون التنزيل بدأ أثناء انتظار الرد
        if (isBusy()) return
        when (result) {
            is RemoteResult.Error -> {
                _state.value = UpdateUiState()
                if (manual) _events.tryEmit(UpdateEvent.CheckFailed(result.error))
            }
            is RemoteResult.Ok -> {
                val info = result.info
                prefs.lastKnownVersionName = info.versionName
                if (!UpdatePolicy.isUpdateAvailable(info.versionCode, installedVersionCode(context))) {
                    _state.value = UpdateUiState()
                    if (manual) _events.tryEmit(UpdateEvent.UpToDate(installedVersionName(context)))
                    return
                }
                val suppressed = UpdatePolicy.isDismissed(
                    now,
                    prefs.dismissedVersionCode,
                    prefs.dismissedAtMs,
                    info.versionCode,
                )
                if (suppressed && !manual && !forceShow) {
                    _state.value = UpdateUiState()
                    return
                }
                _state.value = UpdateUiState(phase = UpdatePhase.DIALOG, info = info)
                if (manual) _events.tryEmit(UpdateEvent.Available(info))
            }
        }
    }

    private fun isBusy(): Boolean =
        _state.value.phase == UpdatePhase.DOWNLOADING || _state.value.phase == UpdatePhase.NEEDS_PERMISSION

    /** فتح مثبّت النظام أو طلب الإذن اللازم. */
    private fun launchInstaller(context: Context, file: File) {
        when (val outcome = UpdateInstaller.install(context, file)) {
            UpdateInstaller.Outcome.Started ->
                _state.value = _state.value.copy(phase = UpdatePhase.INSTALLING)
            UpdateInstaller.Outcome.NeedsPermission -> {
                pendingInstall = file
                _state.value = _state.value.copy(phase = UpdatePhase.NEEDS_PERMISSION)
            }
            is UpdateInstaller.Outcome.Failed -> {
                file.delete()
                fail(UpdateError.INSTALL_FAILED, _state.value.info)
            }
        }
    }

    /** حالة فشل مع رسالة. */
    private fun fail(error: UpdateError, info: UpdateInfo?) {
        _state.value = UpdateUiState(phase = UpdatePhase.DOWNLOAD_FAILED, info = info, error = error)
        _events.tryEmit(UpdateEvent.Failed(error))
    }
}

/** رقم الإصدار المثبَّت (دقائق منذ 1970). */
internal fun installedVersionCode(context: Context): Long = try {
    val info = context.packageManager.getPackageInfo(context.packageName, 0)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()
} catch (e: Exception) {
    0L
}

/** اسم الإصدار المثبَّت. */
internal fun installedVersionName(context: Context): String = try {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
} catch (e: Exception) {
    ""
}
