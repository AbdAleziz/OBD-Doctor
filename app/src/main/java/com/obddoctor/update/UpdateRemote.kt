package com.obddoctor.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.io.IOException

/** نتيجة جلب بيانات التحديث من الشبكة. */
internal sealed class RemoteResult {

    /** بيانات صالحة. */
    data class Ok(val info: UpdateInfo) : RemoteResult()

    /** خطأ معروف (يُترجم إلى نص للمستخدم في الفحص اليدوي). */
    data class Error(val error: UpdateError) : RemoteResult()
}

/**
 * جلب بيانات التحديث من GitHub Releases وتحليلها.
 *
 * الفحص الخلفي يتجاهل كل خطأ بصمت (لا يزعج المستخدم)، أما الفحص اليدوي فيحتاج معرفة
 * نوع الخطأ ليعرض رسالة مفهومة.
 */
internal object UpdateRemote {

    suspend fun fetch(): RemoteResult = withContext(Dispatchers.IO) {
        try {
            val raw = UpdateHttp.fetchManifest(UpdateUrls.MANIFEST_URL)
            when (val parsed = UpdateManifest.parse(raw)) {
                is ManifestParse.Invalid -> RemoteResult.Error(UpdateError.BAD_RESPONSE)
                is ManifestParse.Ok -> RemoteResult.Ok(parsed.info)
            }
        } catch (e: FileNotFoundException) {
            // لا يوجد update.json منشور بعد (404): لا تحديث — وليس خطأ يُعرض للمستخدم
            RemoteResult.Error(UpdateError.BAD_RESPONSE)
        } catch (e: IOException) {
            RemoteResult.Error(UpdateError.OFFLINE)
        } catch (e: Exception) {
            RemoteResult.Error(UpdateError.BAD_RESPONSE)
        }
    }
}
