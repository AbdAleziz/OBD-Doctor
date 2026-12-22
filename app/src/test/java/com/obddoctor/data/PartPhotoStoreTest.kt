package com.obddoctor.data

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PartPhotoStoreTest {
    @get:Rule val tmp = TemporaryFolder()
    private val jpg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2)

    @Test
    fun newPhotoReplacesSameCarAndCode() {
        val s = PartPhotoStore(tmp.newFolder())
        assertTrue(s.add("k", "car", "P0335", jpg, 1))
        val first = s.list().single().id
        assertTrue(s.add("k", "car", "P0335", jpg, 2))
        assertEquals(1, s.list().size)
        assertFalse(s.file(first).exists())
    }

    @Test
    fun backupRoundTripAndReplace() {
        val a = PartPhotoStore(tmp.newFolder())
        a.add("k", "car", "P0335", jpg, 1)
        a.mark(a.list().single().id, 0.25f, 0.75f)
        val b = PartPhotoStore(tmp.newFolder())
        b.add("other", "car2", "P0100", jpg, 1)
        assertEquals(1 to 1, b.importJson(a.exportJson(), replace = true))
        assertEquals(a.list(), b.list())
    }

    @Test
    fun rejectsPathInIdAndNonJpeg() {
        val s = PartPhotoStore(tmp.newFolder())
        val bad = JSONArray("""[{"id":"../x","car":"k","code":"P1","jpg":"/9gBAg=="},{"id":"ok","car":"k","code":"P2","jpg":"AAAAAA=="}]""")
        assertEquals(0 to 0, s.importJson(bad, replace = false))
    }

    @Test
    fun carKeyFallsBackToVin() {
        assertEquals("toyota|corolla|2015", partCarKey("Toyota", "Corolla", 2015, "v"))
        assertEquals("vin:ABC", partCarKey("Toyota", null, 2015, "abc"))
    }
}
