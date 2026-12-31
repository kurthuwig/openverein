package org.openverein.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openverein.app.core.PairingParseResult
import org.openverein.app.core.PairingUriParser

class PairingUriParserTest {
    private val validCode = "ovp1.11111111-2222-4333-8444-555555555555.1750000120.AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"

    @Test
    fun parsesValidHttpsPairingUri() {
        val uri = "openverein://pair?url=https%3A%2F%2Fev.clocktower.de%2F&code=$validCode"
        val result = PairingUriParser.parseUri(uri, allowLocalHttp = false)
        assertTrue(result is PairingParseResult.Valid)
        val payload = (result as PairingParseResult.Valid).payload
        assertEquals("https://ev.clocktower.de", payload.serverUrl)
        assertEquals(validCode, payload.code)
    }

    @Test
    fun rejectsPlainHttpInReleaseMode() {
        val uri = "openverein://pair?url=http%3A%2F%2Fev.clocktower.de&code=$validCode"
        val result = PairingUriParser.parseUri(uri, allowLocalHttp = false)
        assertTrue(result is PairingParseResult.Invalid)
    }

    @Test
    fun allowsLocalEmulatorHttpInDebugMode() {
        val uri = "openverein://pair?url=http%3A%2F%2F10.0.2.2%3A3300&code=$validCode"
        val result = PairingUriParser.parseUri(uri, allowLocalHttp = true)
        assertTrue(result is PairingParseResult.Valid)
        assertEquals("http://10.0.2.2:3300", (result as PairingParseResult.Valid).payload.serverUrl)
    }

    @Test
    fun rejectsMalformedCode() {
        val uri = "openverein://pair?url=https%3A%2F%2Fev.clocktower.de&code=invalid"
        val result = PairingUriParser.parseUri(uri, allowLocalHttp = false)
        assertTrue(result is PairingParseResult.Invalid)
    }
}
