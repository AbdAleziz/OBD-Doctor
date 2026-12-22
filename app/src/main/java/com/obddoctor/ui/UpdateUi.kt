package com.obddoctor.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.obddoctor.R
import com.obddoctor.update.UpdateCenter
import com.obddoctor.update.UpdateError
import com.obddoctor.update.UpdateInfo
import com.obddoctor.update.UpdatePhase
import com.obddoctor.update.UpdateUiState
import java.util.Locale

/**
 * واجهة التحديث داخل التطبيق.
 *
 * النافذة وشريط التنزيل يظهران فوق كل التبويبات (مضيف الواجهة في `MainShell`)
 * فيبقى التنزيل مرئياً حتى عند تبديل التبويب أو تدوير الشاشة.
 */

/**
 * نص رقمي (إصدار، حجم، نسبة) يُعرض باتجاه من اليسار لليمين.
 *
 * في الواجهة العربية (RTL) يضع خوارزمية bidi الرقم قبل الوحدة أحياناً
 * («12.3 م.ب» تظهر «م.ب 12.3»)، فنُثبّت اتجاه هذا النص بنفسه.
 */
@Composable
fun LtrText(
    text: String,
    fontSize: TextUnit = 14.sp,
    color: Color = Ink.text,
    fontWeight: FontWeight? = null,
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Text(
            text = text,
            fontSize = fontSize,
            color = color,
            fontWeight = fontWeight,
            textAlign = TextAlign.Start,
        )
    }
}

/** يعرض النافذة أو شريط التنزيل حسب حالة [UpdateCenter]. */
@Composable
fun UpdateHost() {
    val state by UpdateCenter.state.collectAsStateWithLifecycle()
    val recording by UpdateCenter.recording.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val requestNotificationPermission = rememberNotificationPermissionRequester()

    when (state.phase) {
        UpdatePhase.DIALOG -> {
            val info = state.info
            if (info != null) {
                UpdateAvailableDialog(
                    info = info,
                    recordingActive = recording,
                    onUpdateNow = {
                        // طلب إذن الإشعارات هنا (تفاعل صريح من المستخدم) — لا يُطلب عند فتح التطبيق
                        requestNotificationPermission()
                        UpdateCenter.startDownload(context)
                    },
                    onLater = { UpdateCenter.dismissDialog(context) },
                )
            }
        }
        UpdatePhase.DOWNLOADING -> UpdateDownloadDialog(
            state = state,
            onCancel = { UpdateCenter.cancelDownload(context) },
        )
        UpdatePhase.DOWNLOAD_FAILED -> UpdateDownloadFailedDialog(
            state = state,
            onRetry = { UpdateCenter.retryDownload(context) },
            onDismiss = { UpdateCenter.dismissDialog(context) },
        )
        UpdatePhase.NEEDS_PERMISSION -> UpdatePermissionDialog(
            onOpenSettings = { UpdateCenter.openInstallSettings(context) },
            onLater = { UpdateCenter.dismissDialog(context) },
        )
        else -> Unit
    }
}

/**
 * طلب إذن إشعارات التحديث — يُستدعى **بعد** تفاعل المستخدم فقط
 * (ضغط «تحديث الآن» أو «تحقق من التحديثات»)، ولا يُطلب عند إقلاع التطبيق.
 */
@Composable
fun rememberNotificationPermissionRequester(): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    return {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            runCatching { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
    }
}

/** نافذة «يتوفّر تحديث»: اسم الإصدار، الحجم، الملاحظات، وزرّان. */
@Composable
fun UpdateAvailableDialog(
    info: UpdateInfo,
    recordingActive: Boolean,
    onUpdateNow: () -> Unit,
    onLater: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onLater,
        title = {
            Text(stringResource(R.string.upd_available_title), fontSize = 17.sp, color = Ink.text)
        },
        text = {
            ProtectFromOverlays()
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.upd_version_label),
                        fontSize = 13.sp,
                        color = Ink.muted,
                        modifier = Modifier.weight(1f),
                    )
                    LtrText(
                        text = info.versionName,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.upd_size_label),
                        fontSize = 13.sp,
                        color = Ink.muted,
                        modifier = Modifier.weight(1f),
                    )
                    LtrText(text = formatSizeMb(info.size), fontSize = 13.sp)
                }
                if (info.notes.isNotBlank()) {
                    HorizontalDivider(color = Ink.line, modifier = Modifier.padding(vertical = 10.dp))
                    Text(stringResource(R.string.upd_notes_label), fontSize = 13.sp, color = Ink.muted)
                    Text(
                        info.notes,
                        fontSize = 13.sp,
                        color = Ink.text,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                if (recordingActive) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        stringResource(R.string.upd_recording_active),
                        fontSize = 12.sp,
                        color = Ink.warn,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onUpdateNow, enabled = !recordingActive) {
                Text(stringResource(R.string.upd_update_now), color = Ink.accent)
            }
        },
        dismissButton = {
            TextButton(onClick = onLater) {
                Text(stringResource(R.string.upd_later), color = Ink.textDim)
            }
        },
    )
}

/** شريط التنزيل: النسبة، والميغابايت المنجزة من الإجمالي، وزرّ الإلغاء. */
@Composable
fun UpdateDownloadDialog(
    state: UpdateUiState,
    onCancel: () -> Unit,
) {
    val percent = if (state.bytesTotal > 0L) {
        ((state.bytesDone * 100L) / state.bytesTotal).toInt().coerceIn(0, 100)
    } else {
        0
    }
    AlertDialog(
        onDismissRequest = {},
        title = {
            Text(stringResource(R.string.upd_downloading), fontSize = 17.sp, color = Ink.text)
        },
        text = {
            Column {
                LinearProgressIndicator(
                    progress = { percent / 100f },
                    modifier = Modifier.fillMaxWidth(),
                    color = Ink.accent,
                    trackColor = Ink.surface,
                )
                Spacer(Modifier.height(10.dp))
                LtrText(
                    text = "$percent%",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LtrText(text = formatSizeMb(state.bytesDone), fontSize = 13.sp, color = Ink.textDim)
                    Text(
                        stringResource(R.string.upd_of),
                        fontSize = 13.sp,
                        color = Ink.muted,
                        modifier = Modifier.padding(horizontal = 6.dp),
                    )
                    LtrText(text = formatSizeMb(state.bytesTotal), fontSize = 13.sp, color = Ink.textDim)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onCancel) {
                Text(stringResource(R.string.upd_cancel_download), color = Ink.bad)
            }
        },
    )
}

/** فشل التنزيل أو التحقق: مع إعادة المحاولة. */
@Composable
fun UpdateDownloadFailedDialog(
    state: UpdateUiState,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(R.string.upd_download_failed), fontSize = 17.sp, color = Ink.text)
        },
        text = {
            Text(
                stringResource(updateErrorRes(state.error)),
                fontSize = 13.sp,
                color = Ink.text,
            )
        },
        confirmButton = {
            TextButton(onClick = onRetry) {
                Text(stringResource(R.string.upd_retry), color = Ink.accent)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.upd_later), color = Ink.textDim)
            }
        },
    )
}

/** طلب إذن تثبيت الحزم (مصدر التثبيت غير المعروفة) مع شرح السبب. */
@Composable
fun UpdatePermissionDialog(
    onOpenSettings: () -> Unit,
    onLater: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onLater,
        title = {
            Text(stringResource(R.string.upd_install_permission_title), fontSize = 17.sp, color = Ink.text)
        },
        text = {
            ProtectFromOverlays()
            Text(
                stringResource(R.string.upd_install_permission_body),
                fontSize = 13.sp,
                color = Ink.text,
            )
        },
        confirmButton = {
            TextButton(onClick = onOpenSettings) {
                Text(stringResource(R.string.upd_open_settings), color = Ink.accent)
            }
        },
        dismissButton = {
            TextButton(onClick = onLater) {
                Text(stringResource(R.string.upd_later), color = Ink.textDim)
            }
        },
    )
}

/** الحجم بالميغابايت (سطر واحد + كسر واحد). */
@Composable
private fun formatSizeMb(bytes: Long): String {
    val mb = String.format(Locale.US, "%.1f", bytes / (1024.0 * 1024.0))
    return stringResource(R.string.upd_size_value, mb)
}

/** نص الخطأ المناسب لكل نوع خطأ. */
fun updateErrorRes(error: UpdateError): Int = when (error) {
    UpdateError.OFFLINE -> R.string.upd_offline
    UpdateError.BAD_RESPONSE -> R.string.upd_bad_response
    UpdateError.NO_SPACE -> R.string.upd_no_space
    UpdateError.DOWNLOAD_FAILED -> R.string.upd_download_failed
    UpdateError.VERIFY_FAILED -> R.string.upd_verify_failed
    UpdateError.RECORDING_ACTIVE -> R.string.upd_recording_active
    UpdateError.INSTALL_FAILED -> R.string.upd_install_failed
    UpdateError.NONE -> R.string.upd_check_failed
}
