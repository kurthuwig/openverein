package org.openverein.app.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed class ApiException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    /** Network drops, timeouts, DNS errors, 408/429/5xx: safe to retry with backoff. */
    class Transient(message: String, val httpCode: Int? = null, cause: Throwable? = null) : ApiException(message, cause)

    /** 401 Unauthorized: token revoked or expired, user must re-pair. */
    class Unauthorized(message: String) : ApiException(message)

    /** 409 Conflict (e.g., invalid status transition after a dropped response on retry). */
    class Conflict(message: String, val problemType: String? = null) : ApiException(message)

    /** Permanent 4xx validation or permission error. */
    class Client(val httpCode: Int, message: String, val problemType: String? = null) : ApiException(message)
}

class OpenVereinApi(private val json: Json) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    suspend fun exchangePairingCode(
        serverUrl: String,
        code: String,
        deviceName: String,
    ): PairingExchangeResponse {
        val body = json.encodeToString(PairingExchangeRequest(code = code, deviceName = deviceName))
        val raw = execute(
            serverUrl = serverUrl,
            path = "/api/v1/auth/app-pairing/exchange",
            method = "POST",
            token = null,
            jsonBody = body,
        )
        return json.decodeFromString(raw)
    }

    suspend fun disconnect(serverUrl: String, token: String) {
        execute(
            serverUrl = serverUrl,
            path = "/api/v1/auth/app-pairing/disconnect",
            method = "POST",
            token = token,
            jsonBody = "{}",
        )
    }

    suspend fun getMe(serverUrl: String, token: String): MeDto {
        val raw = execute(
            serverUrl = serverUrl,
            path = "/api/v1/auth/me",
            method = "GET",
            token = token,
        )
        return json.decodeFromString(raw)
    }

    suspend fun getExitRules(serverUrl: String, token: String): ExitRulesDto {
        val raw = execute(
            serverUrl = serverUrl,
            path = "/api/v1/members/exit-rules",
            method = "GET",
            token = token,
        )
        return json.decodeFromString(raw)
    }

    suspend fun getMembersPage(
        serverUrl: String,
        token: String,
        cursor: String? = null,
        limit: Int = 200,
    ): MemberListResponse {
        val query = buildMap {
            put("includeFormer", "true")
            put("limit", limit.toString())
            if (!cursor.isNullOrBlank()) put("cursor", cursor)
        }
        val raw = execute(
            serverUrl = serverUrl,
            path = "/api/v1/members",
            method = "GET",
            token = token,
            query = query,
        )
        return json.decodeFromString(raw)
    }

    suspend fun getMemberDetail(serverUrl: String, token: String, memberId: String): MemberDetailDto {
        val raw = execute(
            serverUrl = serverUrl,
            path = "/api/v1/members/$memberId",
            method = "GET",
            token = token,
        )
        return json.decodeFromString(raw)
    }

    /**
     * Patches a member with `If-Match: *` (explicit last-one-wins semantics supported by OpenVerein).
     * Only modified fields are present in [patchPayload].
     */
    suspend fun patchMemberLastWins(
        serverUrl: String,
        token: String,
        memberId: String,
        patchPayload: JsonObject,
    ): MemberDetailDto {
        val raw = execute(
            serverUrl = serverUrl,
            path = "/api/v1/members/$memberId",
            method = "PATCH",
            token = token,
            jsonBody = json.encodeToString(JsonObject.serializer(), patchPayload),
            extraHeaders = mapOf("If-Match" to "*"),
        )
        return json.decodeFromString(raw)
    }

    suspend fun getTerminationPreview(
        serverUrl: String,
        token: String,
        memberId: String,
        noticeDate: String,
        exitDate: String? = null,
    ): TerminationPreviewDto {
        val query = buildMap {
            put("noticeDate", noticeDate)
            if (!exitDate.isNullOrBlank()) put("exitDate", exitDate)
        }
        val raw = execute(
            serverUrl = serverUrl,
            path = "/api/v1/members/$memberId/termination-preview",
            method = "GET",
            token = token,
            query = query,
        )
        return json.decodeFromString(raw)
    }

    suspend fun resignMember(
        serverUrl: String,
        token: String,
        memberId: String,
        request: ResignRequest,
    ): MemberDetailDto {
        val raw = execute(
            serverUrl = serverUrl,
            path = "/api/v1/members/$memberId/resign",
            method = "POST",
            token = token,
            jsonBody = json.encodeToString(request),
        )
        return json.decodeFromString(raw)
    }

    suspend fun withdrawResignation(
        serverUrl: String,
        token: String,
        memberId: String,
    ): MemberDetailDto {
        val raw = execute(
            serverUrl = serverUrl,
            path = "/api/v1/members/$memberId/withdraw-resignation",
            method = "POST",
            token = token,
            jsonBody = "{}",
        )
        return json.decodeFromString(raw)
    }

    private suspend fun execute(
        serverUrl: String,
        path: String,
        method: String,
        token: String?,
        query: Map<String, String> = emptyMap(),
        jsonBody: String? = null,
        extraHeaders: Map<String, String> = emptyMap(),
    ): String = withContext(Dispatchers.IO) {
        val base = serverUrl.trimEnd('/').toHttpUrlOrNull()
            ?: throw ApiException.Client(400, "Ungültige Server-Adresse: $serverUrl")
        val urlBuilder = base.newBuilder()
        path.trimStart('/').split('/').filter { it.isNotEmpty() }.forEach { urlBuilder.addPathSegment(it) }
        query.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }

        val reqBuilder = Request.Builder()
            .url(urlBuilder.build())
            .header("Accept", "application/json")

        if (token != null) {
            reqBuilder.header("Authorization", "Bearer $token")
        }
        extraHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }

        when (method) {
            "GET" -> reqBuilder.get()
            "POST" -> reqBuilder.post((jsonBody ?: "{}").toRequestBody(JSON_MEDIA_TYPE))
            "PATCH" -> reqBuilder.patch((jsonBody ?: "{}").toRequestBody(JSON_MEDIA_TYPE))
            else -> error("Unsupported HTTP method: $method")
        }

        try {
            client.newCall(reqBuilder.build()).execute().use { response ->
                val text = response.body.string()
                if (response.isSuccessful) {
                    return@withContext text
                }
                val problem = runCatching { json.decodeFromString<ProblemDto>(text) }.getOrNull()
                val fieldMsg = problem?.errors?.firstOrNull()?.message
                val humanMessage = fieldMsg
                    ?: listOfNotNull(problem?.title, problem?.detail)
                        .filter { it.isNotBlank() }
                        .joinToString(" ")
                        .ifBlank { "Serverfehler (HTTP ${response.code})" }
                val problemType = problem?.type?.substringAfterLast('/')

                when {
                    response.code == 401 -> throw ApiException.Unauthorized(humanMessage)
                    response.code == 409 -> throw ApiException.Conflict(humanMessage, problemType)
                    response.code == 408 || response.code == 429 || response.code >= 500 ->
                        throw ApiException.Transient(humanMessage, response.code)
                    else -> throw ApiException.Client(response.code, humanMessage, problemType)
                }
            }
        } catch (e: ApiException) {
            throw e
        } catch (e: IOException) {
            throw ApiException.Transient("Keine Verbindung zum Server.", cause = e)
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
