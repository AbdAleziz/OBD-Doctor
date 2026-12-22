package com.obddoctor.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.obddoctor.ObdViewModel
import com.obddoctor.R
import com.obddoctor.data.PartPhotoStore
import com.obddoctor.data.partCarKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

/** زرّا «صورة المكان» و«وين مكانها؟» أسفل كل كود. */
@Composable
fun PartActions(vm: ObdViewModel, code: String) {
    val context = LocalContext.current
    val car = vm.car.collectAsStateWithLifecycle().value
    val photos = vm.partPhotos.collectAsStateWithLifecycle().value
    val key = car?.let { partCarKey(it.make, it.model, it.year, it.vin) }
    var open by rememberSaveable(code) { mutableStateOf(false) }
    val count = photos.count { it.code == code && (key == null || it.carKey == key) }

    Row {
        TextButton(onClick = { open = true }) {
            Text(stringResource(R.string.part_photo) + if (count > 0) " ($count)" else "")
        }
        TextButton(onClick = {
            // اسم السيارة والكود فقط؛ لا يُرسل رقم الهيكل
            val query = listOfNotNull(car?.make, car?.model, car?.year?.toString(), car?.engine, code, "sensor location")
                .joinToString(" ")
            val uri = Uri.parse("https://www.google.com/search?tbm=isch&q=" + Uri.encode(query))
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                .onFailure { toast(context, R.string.part_failed) }
        }) { Text(stringResource(R.string.part_search)) }
    }
    if (open) PartDialog(vm, code, key, listOfNotNull(car?.make, car?.model, car?.year?.toString()).joinToString(" ").ifBlank { car?.vin.orEmpty() }) { open = false }
}

@Composable
private fun PartDialog(vm: ObdViewModel, code: String, key: String?, carTitle: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val photos = vm.partPhotos.collectAsStateWithLifecycle().value
        .filter { it.code == code && (key == null || it.carKey == key) }
    var confirmDelete by remember { mutableStateOf<String?>(null) }
    // ملف ثابت حتى تبقى صورة الكاميرا معروفة لو أعاد النظام إنشاء الشاشة
    val capture = remember { File(context.cacheDir, "partcapture/shot.jpg") }

    fun save(uri: Uri) {
        val k = key ?: return
        scope.launch {
            val jpg = withContext(Dispatchers.IO) { runCatching { shrink(context, uri) }.getOrNull() }
            if (jpg == null) toast(context, R.string.part_failed)
            else vm.addPartPhoto(k, carTitle, code, jpg) { ok -> if (!ok) toast(context, R.string.part_full) }
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) save(Uri.fromFile(capture))
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) save(uri)
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("$code — " + stringResource(R.string.part_photo)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (photos.isEmpty()) Text(stringResource(R.string.part_empty))
                else Text(stringResource(R.string.part_tap_hint), fontSize = 13.sp)
                photos.forEach { p ->
                    val image = remember(p.id) { BitmapFactory.decodeFile(vm.partPhotoFile(p.id).path)?.asImageBitmap() }
                    Text(p.carTitle, fontSize = 14.sp)
                    if (image != null) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(image.width.toFloat() / image.height)
                                .pointerInput(p.id) {
                                    detectTapGestures { at ->
                                        vm.markPartPhoto(p.id, at.x / size.width, at.y / size.height)
                                    }
                                },
                        ) {
                            Image(image, contentDescription = code, modifier = Modifier.matchParentSize())
                            Canvas(Modifier.matchParentSize()) {
                                val c = Offset(p.x * size.width, p.y * size.height)
                                drawCircle(Color.Black, 18.dp.toPx(), c, style = Stroke(6.dp.toPx()))
                                drawCircle(Color.Yellow, 18.dp.toPx(), c, style = Stroke(3.dp.toPx()))
                            }
                        }
                    }
                    TextButton(onClick = {
                        if (confirmDelete == p.id) vm.deletePartPhoto(p.id) else confirmDelete = p.id
                    }) {
                        Text(stringResource(if (confirmDelete == p.id) R.string.part_delete_confirm else R.string.part_delete))
                    }
                }
                if (key == null) {
                    Text(stringResource(R.string.part_need_car), fontSize = 13.sp)
                } else {
                    TextButton(onClick = {
                        runCatching {
                            capture.parentFile?.mkdirs()
                            capture.delete()
                            camera.launch(FileProvider.getUriForFile(context, context.packageName + ".files", capture))
                        }.onFailure { toast(context, R.string.part_failed) }
                    }) { Text(stringResource(R.string.part_camera)) }
                    TextButton(onClick = {
                        runCatching {
                            gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }.onFailure { toast(context, R.string.part_failed) }
                    }) { Text(stringResource(R.string.part_gallery)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.part_close)) } },
    )
}

private fun toast(context: Context, res: Int) = Toast.makeText(context, res, Toast.LENGTH_LONG).show()

/** يصغّر الصورة ويعدّل اتجاهها ويضغطها تحت حد الحجم. */
private fun shrink(context: Context, uri: Uri): ByteArray? {
    fun open() = context.contentResolver.openInputStream(uri)
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2048) sample *= 2
    val raw = open()?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return null
    val turn = when (open()?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
    val scale = minOf(1f, 1024f / maxOf(raw.width, raw.height))
    val matrix = Matrix().apply { postScale(scale, scale); postRotate(turn) }
    val small = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
    for (quality in intArrayOf(80, 65, 50, 35)) {
        val out = ByteArrayOutputStream()
        small.compress(Bitmap.CompressFormat.JPEG, quality, out)
        if (out.size() <= PartPhotoStore.MAX_BYTES) return out.toByteArray()
    }
    return null
}
