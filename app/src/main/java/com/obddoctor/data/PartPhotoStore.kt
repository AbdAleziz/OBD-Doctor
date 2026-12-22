package com.obddoctor.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Base64
import java.util.UUID

/** صورة من الورشة لمكان القطعة: لكود معيّن على نوع سيارة معيّن. [x] و[y] موضع العلامة (0..1). */
data class PartPhoto(
    val id: String,
    val carKey: String,
    val carTitle: String,
    val code: String,
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val time: Long = 0L,
)

/** مفتاح نوع السيارة: الشركة والموديل والسنة؛ وإن لم يُعرف الموديل فالسيارة نفسها (VIN). */
fun partCarKey(make: String?, model: String?, year: Int?, vin: String): String =
    if (make.isNullOrBlank() || model.isNullOrBlank()) "vin:${vin.trim().uppercase()}"
    else listOf(make, model, year?.toString().orEmpty()).joinToString("|") { it.trim().lowercase() }

/**
 * صور أماكن القطع: ملف فهرس وملف JPEG لكل صورة.
 * العدد والحجم محدودان حتى يبقى ملف النسخة الاحتياطية ضمن حد الاستيراد.
 */
class PartPhotoStore(private val dir: File) {
    private val index = File(dir, "index.json")

    fun file(id: String) = File(dir, "$id.jpg")

    fun list(): List<PartPhoto> {
        val arr = runCatching { JSONArray(index.readText()) }.getOrNull() ?: return emptyList()
        return (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(::decode) }
            .filter { file(it.id).isFile }
    }

    /** يضيف صورة (تحلّ محل صورة الكود نفسه لنفس السيارة). يرجع false إن رُفضت. */
    @Synchronized
    fun add(carKey: String, carTitle: String, code: String, jpg: ByteArray, now: Long): Boolean {
        if (!validJpeg(jpg)) return false
        val all = list()
        val old = all.filter { it.carKey == carKey && it.code == code }
        if (all.size - old.size >= MAX_PHOTOS) return false
        val p = PartPhoto(UUID.randomUUID().toString(), carKey, carTitle, code, time = now)
        write(p.id, jpg)
        save(all - old.toSet() + p)
        old.forEach { file(it.id).delete() }
        return true
    }

    @Synchronized
    fun mark(id: String, x: Float, y: Float) =
        save(list().map { if (it.id == id) it.copy(x = x.coerceIn(0f, 1f), y = y.coerceIn(0f, 1f)) else it })

    @Synchronized
    fun delete(id: String) {
        save(list().filter { it.id != id })
        file(id).delete()
    }

    /** قسم النسخة الاحتياطية. */
    fun exportJson(): JSONArray {
        val arr = JSONArray()
        list().forEach { arr.put(encode(it).put("jpg", Base64.getEncoder().encodeToString(file(it.id).readBytes()))) }
        return arr
    }

    /**
     * يستورد قسم النسخة. في الدمج تبقى صور الجهاز عند التعارض.
     * يرجع (المضاف، المحذوف). المدخلات التالفة تُهمل.
     */
    @Synchronized
    fun importJson(arr: JSONArray, replace: Boolean): Pair<Int, Int> {
        val current = list()
        val result = if (replace) ArrayList() else ArrayList(current)
        var added = 0
        for (i in 0 until arr.length()) {
            if (result.size >= MAX_PHOTOS) break
            val o = arr.optJSONObject(i) ?: continue
            val p = decode(o) ?: continue
            if (result.any { it.id == p.id || (it.carKey == p.carKey && it.code == p.code) }) continue
            val jpg = runCatching { Base64.getDecoder().decode(o.optString("jpg")) }.getOrNull() ?: continue
            if (!validJpeg(jpg)) continue
            write(p.id, jpg)
            result += p
            added++
        }
        save(result)
        val kept = result.map { it.id }.toSet()
        val dropped = current.filter { it.id !in kept }
        dropped.forEach { file(it.id).delete() }
        return added to dropped.size
    }

    private fun validJpeg(b: ByteArray) =
        b.size in 4..MAX_BYTES && b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte()

    private fun write(id: String, jpg: ByteArray) {
        dir.mkdirs()
        file(id).writeBytes(jpg)
    }

    private fun save(items: List<PartPhoto>) {
        dir.mkdirs()
        val arr = JSONArray()
        items.forEach { arr.put(encode(it)) }
        val tmp = File(dir, "index.tmp")
        tmp.writeText(arr.toString())
        if (!tmp.renameTo(index)) {
            index.writeText(arr.toString())
            tmp.delete()
        }
    }

    private fun encode(p: PartPhoto) = JSONObject()
        .put("id", p.id).put("car", p.carKey).put("title", p.carTitle).put("code", p.code)
        .put("x", p.x.toDouble()).put("y", p.y.toDouble()).put("time", p.time)

    private fun decode(o: JSONObject): PartPhoto? {
        val id = o.optString("id")
        // المعرّف يصير اسم ملف: لا نقبل مسارات من ملف مستورد
        if (!ID.matches(id)) return null
        val car = o.optString("car")
        val code = o.optString("code")
        if (car.isBlank() || code.isBlank()) return null
        return PartPhoto(
            id, car, o.optString("title"), code,
            o.optDouble("x", 0.5).toFloat().coerceIn(0f, 1f),
            o.optDouble("y", 0.5).toFloat().coerceIn(0f, 1f),
            o.optLong("time"),
        )
    }

    companion object {
        const val MAX_PHOTOS = 80
        const val MAX_BYTES = 150 * 1024
        private val ID = Regex("[A-Za-z0-9-]{1,64}")
    }
}
