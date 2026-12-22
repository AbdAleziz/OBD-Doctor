package com.obddoctor.obd

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FaultLocationTest {
    @Test fun commonCodesHaveASpot() =
        listOf("P0300", "p0420", "P0171", "P0455", "P0700", "C0035").forEach { assertNotNull(it, FaultLocation.locate(it)) }

    @Test fun unknownAndMakerCodesAreNotGuessed() =
        listOf("P1420", "B0001", "U0100", "xx", "P0999").forEach { assertNull(it, FaultLocation.locate(it)) }

    @Test fun pointsStayInsideTheDrawing() =
        (0..0x0FFF).mapNotNull { FaultLocation.locate("P0%03X".format(it)) }
            .flatMap { it.points }.forEach { (x, y) -> assertTrue(x in 0f..1f && y in 0f..1f) }
}
