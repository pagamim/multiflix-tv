package com.application.multiflix.core.support

import com.application.multiflix.BuildConfig
import com.application.multiflix.core.auth.ApiResult
import com.application.multiflix.i18n.l
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

enum class SupportKind(val wireName: String) {
    SUPPORT("support"),
    FEEDBACK("feedback")
}

/** Sends support requests and feedback to the MultiFlix support inbox via Supabase. */
class SupportRepository(
    private val baseUrl: String = BuildConfig.SUPABASE_URL,
    private val publishableKey: String = BuildConfig.SUPABASE_PUBLISHABLE_KEY,
    httpClient: OkHttpClient
) {
    private val client: OkHttpClient = httpClient.newBuilder()
        .cache(null)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .callTimeout(35, TimeUnit.SECONDS)
        .build()
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val base = baseUrl.trimEnd('/')

    suspend fun submit(
        kind: SupportKind,
        message: String,
        contactEmail: String?,
        appVersion: String = BuildConfig.VERSION_NAME
    ): ApiResult<Unit> = withContext(Dispatchers.IO) {
        val cleanMessage = message.trim()
        val cleanEmail = contactEmail?.trim()?.lowercase()?.ifBlank { null }
        val payload = buildString {
            append("{\"kind\":").append(JsonPrimitive(kind.wireName))
            append(",\"message\":").append(JsonPrimitive(cleanMessage))
            append(",\"contact_email\":")
            append(if (cleanEmail == null) "null" else JsonPrimitive(cleanEmail).toString())
            append(",\"app_version\":").append(JsonPrimitive(appVersion))
            append("}")
        }
        val request = Request.Builder()
            .url("$base/rest/v1/support_requests")
            .header("apikey", publishableKey)
            .header("Accept", "application/json")
            .header("Prefer", "return=minimal")
            .post(payload.toRequestBody(jsonMedia))
            .build()
        try {
            client.newCall(request).execute().use { resp ->
                if (resp.code in 200..299) {
                    ApiResult.Ok(Unit)
                } else {
                    ApiResult.Err(
                        l(
                            "Não foi possível enviar. Tente novamente. (${resp.code})",
                            "Could not send. Please try again. (${resp.code})"
                        ),
                        resp.code
                    )
                }
            }
        } catch (e: Exception) {
            ApiResult.Err(
                l(
                    "Sem ligação ao servidor. Verifique a internet.",
                    "No connection to the server. Check your internet."
                )
            )
        }
    }
}
