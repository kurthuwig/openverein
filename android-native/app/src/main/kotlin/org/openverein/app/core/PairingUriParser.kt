package org.openverein.app.core

import java.net.URI
import java.net.URLDecoder

data class PairingPayload(
    val serverUrl: String,
    val code: String,
)

sealed interface PairingParseResult {
    data class Valid(val payload: PairingPayload) : PairingParseResult
    data class Invalid(val message: String) : PairingParseResult
}

/**
 * Pure Kotlin parser for OpenVerein QR codes, deep links and pasted pairing codes:
 * `openverein://pair?url=https%3A%2F%2Fev.clocktower.de&code=ovp1....`
 */
object PairingUriParser {
    private val LOCAL_HTTP_HOSTS = setOf("localhost", "127.0.0.1", "10.0.2.2")
    private val CODE_REGEX = Regex("^ovp1\\.[0-9a-fA-F-]{36}\\.\\d{10,12}\\.[A-Za-z0-9_-]{43}$")

    fun parseUri(rawInput: String, allowLocalHttp: Boolean): PairingParseResult {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return PairingParseResult.Invalid("Bitte gib einen Kopplungscode ein oder scanne den QR-Code.")
        }
        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: return PairingParseResult.Invalid("Der Code hat kein gültiges OpenVerein-Format.")
        if (!uri.scheme.equals("openverein", ignoreCase = true) || !uri.host.equals("pair", ignoreCase = true)) {
            return PairingParseResult.Invalid("Das ist kein gültiger OpenVerein-Kopplungslink (erwartet openverein://pair?... ).")
        }
        val params = parseQuery(uri.rawQuery.orEmpty())
        val rawUrl = params["url"]?.trim().orEmpty()
        val rawCode = params["code"]?.trim().orEmpty()
        return validateParts(rawUrl, rawCode, allowLocalHttp)
    }

    fun validateParts(rawUrl: String, rawCode: String, allowLocalHttp: Boolean): PairingParseResult {
        val url = rawUrl.trim().trimEnd('/')
        val code = rawCode.trim()
        if (url.isEmpty()) {
            return PairingParseResult.Invalid("Die Server-Adresse fehlt im Kopplungscode.")
        }
        val parsedUrl = runCatching { URI(url) }.getOrNull()
            ?: return PairingParseResult.Invalid("Die Server-Adresse ist keine gültige URL.")
        val scheme = parsedUrl.scheme?.lowercase()
        val host = parsedUrl.host?.lowercase()
        if (host.isNullOrBlank()) {
            return PairingParseResult.Invalid("Die Server-Adresse enthält keinen gültigen Hostnamen.")
        }
        val isHttps = scheme == "https"
        val isAllowedLocalHttp = allowLocalHttp && scheme == "http" && host in LOCAL_HTTP_HOSTS
        if (!isHttps && !isAllowedLocalHttp) {
            return PairingParseResult.Invalid("Die Server-Adresse muss mit https:// beginnen.")
        }
        if (!CODE_REGEX.matches(code)) {
            return PairingParseResult.Invalid("Der Kopplungscode ist unvollständig oder ungültig.")
        }
        return PairingParseResult.Valid(PairingPayload(serverUrl = url, code = code))
    }

    private fun parseQuery(rawQuery: String): Map<String, String> {
        if (rawQuery.isBlank()) return emptyMap()
        return rawQuery.split('&').mapNotNull { part ->
            val idx = part.indexOf('=')
            if (idx <= 0) return@mapNotNull null
            val key = URLDecoder.decode(part.substring(0, idx), Charsets.UTF_8.name())
            val value = URLDecoder.decode(part.substring(idx + 1), Charsets.UTF_8.name())
            key to value
        }.toMap()
    }
}
