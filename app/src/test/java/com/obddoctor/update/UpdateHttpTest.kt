package com.obddoctor.update

import java.io.ByteArrayInputStream
import java.io.FilterInputStream
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Test

class UpdateHttpTest {

    /** يحاكي شبكة تسلّم بايتاً واحداً في كل قراءة، فينقسم كل حرف عربي. */
    private fun trickle(text: String) =
        object : FilterInputStream(ByteArrayInputStream(text.toByteArray(Charsets.UTF_8))) {
            override fun read(b: ByteArray, off: Int, len: Int) = super.read(b, off, minOf(len, 1))
        }

    @Test
    fun arabicSurvivesSplitReads() {
        val text = "{\"notes\":\"إصلاح أخطاء وتحسينات\"}"
        assertEquals(text, UpdateHttp.readBounded(trickle(text), 1024))
    }

    @Test(expected = IOException::class)
    fun oversizedResponseIsRejected() {
        UpdateHttp.readBounded(trickle("abcdef"), 5)
    }
}
