package com.obddoctor.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SavedFreezeTest {
    private val store = FaultLogStore(File("unused.json"))
    private val base = FaultSnapshot(
        id = "a", vin = "V", carTitle = "car", timestamp = 1L,
        kind = SnapshotKind.BEFORE_CLEAR, mil = true, codes = listOf(FaultCode("P0171", false, false)),
    )

    @Test
    fun freezeSurvivesEncodeDecode() {
        val s = base.copy(freezeDtc = "P0171", freeze = mapOf("COOLANT" to 91f, "LONG_TRIM" to 13.5f))
        assertEquals(s, store.decodeAll(store.encodeAll(listOf(s))).single())
    }

    @Test
    fun oldSnapshotWithoutFreezeStillReads() {
        val r = store.decodeAll(store.encodeAll(listOf(base))).single()
        assertNull(r.freezeDtc)
        assertTrue(r.freeze.isEmpty())
    }
}
