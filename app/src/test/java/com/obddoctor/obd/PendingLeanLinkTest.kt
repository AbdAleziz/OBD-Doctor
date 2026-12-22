package com.obddoctor.obd

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingLeanLinkTest {
    private val banks = listOf(BankTrim(bank = 1, step = TrimStep.IDLE, stft = 8f, ltft = 10f, total = 18f, samples = 10, severity = TrimSeverity.entries.last()))

    @Test
    fun pendingCodeLinksAndIsMarked() {
        assertTrue(FuelTrimAnalysis.leanCodeLinks(banks, emptyList(), listOf("P0171")).single().pending)
    }

    @Test
    fun storedWinsOverPending() {
        assertFalse(FuelTrimAnalysis.leanCodeLinks(banks, listOf("P0171"), listOf("P0171")).single().pending)
    }
}
