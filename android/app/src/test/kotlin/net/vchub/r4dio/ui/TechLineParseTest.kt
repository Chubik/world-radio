package net.vchub.r4dio.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class TechLineParseTest {
    @Test fun parses_country_and_codec() {
        assertEquals("SA" to "MP3", parseTechLine("SA · MP3 · 128k"))
    }
    @Test fun handles_null_and_blank() {
        assertEquals(null to null, parseTechLine(null))
        assertEquals(null to null, parseTechLine(""))
    }
    @Test fun handles_missing_tokens() {
        assertEquals("US" to null, parseTechLine("US"))
    }
}
