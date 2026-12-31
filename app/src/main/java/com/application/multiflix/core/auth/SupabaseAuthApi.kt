package com.application.multiflix.core.auth

import com.application.multiflix.BuildConfig
import com.application.multiflix.data.source.JsonCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.util.concurrent.TimeUnit

sealed interface ApiResult<out T> {
    data class Ok<T>(val value: T) : ApiResult<T>
    data class Err(val message: String, val status: Int? = null) : ApiResult<Nothing>
}

sealed interface SignUpOutcome {
    data class Session(val session: AuthSession) : SignUpOutcome
    data object NeedsConfirmation : SignUpOutcome
}

/**
 * Minimal Supabase REST client (Auth + PostgREST RPC) for the MultiFlix-dev app.
 * Uses only the publishable key and the user's JWT; no secret/service key is in the APK.
 */
class SupabaseAuthApi(
    private val baseUrl: String = BuildConfig.SUPABASE_URL,
    private val publishableKey: String = BuildConfig.SUPABASE_PUBLISHABLE_KEY,
    httpClient: OkHttpClient
) {
    private val json: Json = JsonCodec.json
    private val client: OkHttpClient = httpClient.newBuilder()
        .cache(null)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .callTimeout(35, TimeUnit.SECONDS)
        .build()
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val base = baseUrl.trimEnd('/')

    private suspend fun execute(request: Request): ApiResult<Pair<Int, String>> = withContext(Dispatchers.IO) {
        try {
            client.newCall(request).execute().use { resp -> ApiResult.Ok(resp.code to resp.body?.string().orEmpty()) }
        } catch (e: Exception) {
            ApiResult.Err("Sem ligação ao servidor. Verifique a internet. (${e.message ?: "erro de rede"})")
        }
    }

    private fun authRequest(
        path: String,
        body: String? = null,
        method: String = if (body == null) "GET" else "POST",
        bearer: String? = null,
        extraJson: Boolean = true
    ): Request {
        val builder = Request.Builder()
            .url(base + path)
            .header("apikey", publishableKey)
            .header("Accept", "application/json")
        if (bearer != null) builder.header("Authorization", "Bearer $bearer")
        if (body != null) {
            builder.method(method, body.toRequestBody(if (extraJson) jsonMedia else "text/plain".toMediaType()))
        } else {
            builder.method(method, null)
        }
        return builder.build()
    }

    private fun errorMessage(status: Int, body: String): String {
        val parsed = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()
        val msg = parsed?.let { obj ->
            listOf("error_description", "msg", "message", "error").firstNotNullOfOrNull { key ->
                (obj[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            }
        } ?: body.take(160)
        return when {
            msg.contains("Invalid login credentials", true) -> "E-mail ou palavra-passe incorretos. / Wrong email or password."
            msg.contains("Email not confirmed", true) -> "Confirme o e-mail primeiro. / Confirm your email first."
            msg.contains("User already registered", true) -> "Este e-mail já está registado. / This email is already registered."
            msg.contains("Password should be", true) -> "A palavra-passe é demasiado fraca (mínimo 6 caracteres). / Password is too weak."
            status == 429 -> "Demasiadas tentativas. Tente mais tarde. / Too many attempts, try later."
            status == 401 || status == 403 -> "Sessão inválida ou sem permissão. / Invalid session or not allowed."
            else -> msg
        }
    }

    private fun parseSession(body: String): AuthSession? {
        val dto = runCatching { json.decodeFromString<AuthTokenDto>(body) }.getOrNull() ?: return null
        if (dto.accessToken.isBlank() || dto.refreshToken.isBlank()) return null
        val expiresAtMs = dto.expiresAt?.let { it * 1000L }
            ?: (System.currentTimeMillis() + dto.expiresIn.coerceAtLeast(60L) * 1000L)
        return AuthSession(
            accessToken = dto.accessToken,
            refreshToken = dto.refreshToken,
            expiresAtMs = expiresAtMs,
            userId = dto.user?.id,
            email = dto.user?.email
        )
    }

    suspend fun signUp(email: String, password: String): ApiResult<SignUpOutcome> {
        val body = buildString {
            append("{\"email\":").append(JsonPrimitive(email).toString())
            append(",\"password\":").append(JsonPrimitive(password).toString())
            append("}")
        }
        return when (val res = execute(authRequest("/auth/v1/signup", body))) {
            is ApiResult.Err -> res
            is ApiResult.Ok -> {
                val (status, text) = res.value
                if (status !in 200..299) {
                    ApiResult.Err(errorMessage(status, text), status)
                } else {
                    val session = parseSession(text)
                    if (session != null) ApiResult.Ok(SignUpOutcome.Session(session))
                    else ApiResult.Ok(SignUpOutcome.NeedsConfirmation)
                }
            }
        }
    }

    suspend fun verifyOtp(email: String, token: String, type: String): ApiResult<AuthSession> {
        val body = buildString {
            append("{\"type\":").append(JsonPrimitive(type).toString())
            append(",\"email\":").append(JsonPrimitive(email).toString())
            append(",\"token\":").append(JsonPrimitive(token.trim()).toString())
            append("}")
        }
        return when (val res = execute(authRequest("/auth/v1/verify", body))) {
            is ApiResult.Err -> res
            is ApiResult.Ok -> {
                val (status, text) = res.value
                if (status !in 200..299) ApiResult.Err(errorMessage(status, text), status)
                else {
                    val session = parseSession(text)
                    if (session != null) ApiResult.Ok(session)
                    else ApiResult.Err("Código inválido ou expirado. / Invalid or expired code.", status)
                }
            }
        }
    }

    suspend fun signIn(email: String, password: String): ApiResult<AuthSession> {
        val body = "{\"email\":${JsonPrimitive(email)},\"password\":${JsonPrimitive(password)}}"
        return when (val res = execute(authRequest("/auth/v1/token?grant_type=password", body))) {
            is ApiResult.Err -> res
            is ApiResult.Ok -> {
                val (status, text) = res.value
                if (status !in 200..299) ApiResult.Err(errorMessage(status, text), status)
                else {
                    val session = parseSession(text)
                    if (session != null) ApiResult.Ok(session)
                    else ApiResult.Err("Resposta de login inválida. / Invalid login response.", status)
                }
            }
        }
    }

    suspend fun refresh(refreshToken: String): ApiResult<AuthSession> {
        val body = "{\"refresh_token\":${JsonPrimitive(refreshToken)}}"
        return when (val res = execute(authRequest("/auth/v1/token?grant_type=refresh_token", body))) {
            is ApiResult.Err -> res
            is ApiResult.Ok -> {
                val (status, text) = res.value
                if (status !in 200..299) ApiResult.Err(errorMessage(status, text), status)
                else {
                    val session = parseSession(text)
                    if (session != null) ApiResult.Ok(session)
                    else ApiResult.Err("Sessão expirada. / Session expired.", status)
                }
            }
        }
    }

    suspend fun logout(accessToken: String): ApiResult<Unit> {
        val req = Request.Builder()
            .url(base + "/auth/v1/logout")
            .header("apikey", publishableKey)
            .header("Authorization", "Bearer $accessToken")
            .post("{}".toRequestBody(jsonMedia))
            .build()
        return when (val res = execute(req)) {
            is ApiResult.Err -> res
            is ApiResult.Ok -> ApiResult.Ok(Unit)
        }
    }

    suspend fun recover(email: String): ApiResult<Unit> {
        val body = "{\"email\":${JsonPrimitive(email)}}"
        return when (val res = execute(authRequest("/auth/v1/recover", body))) {
            is ApiResult.Err -> res
            is ApiResult.Ok -> {
                val (status, text) = res.value
                if (status !in 200..299) ApiResult.Err(errorMessage(status, text), status) else ApiResult.Ok(Unit)
            }
        }
    }

    suspend fun resendSignup(email: String): ApiResult<Unit> {
        val body = "{\"type\":\"signup\",\"email\":${JsonPrimitive(email)}}"
        return when (val res = execute(authRequest("/auth/v1/resend", body))) {
            is ApiResult.Err -> res
            is ApiResult.Ok -> {
                val (status, text) = res.value
                if (status !in 200..299) ApiResult.Err(errorMessage(status, text), status) else ApiResult.Ok(Unit)
            }
        }
    }

    suspend fun updatePassword(accessToken: String, password: String): ApiResult<Unit> {
        val body = "{\"password\":${JsonPrimitive(password)}}"
        return when (val res = execute(authRequest("/auth/v1/user", body, method = "PUT", bearer = accessToken))) {
            is ApiResult.Err -> res
            is ApiResult.Ok -> {
                val (status, text) = res.value
                if (status !in 200..299) ApiResult.Err(errorMessage(status, text), status) else ApiResult.Ok(Unit)
            }
        }
    }

    suspend fun entitlement(deviceId: String, accessToken: String?): ApiResult<EntitlementDto> {
        val body = "{\"p_device_id\":${JsonPrimitive(deviceId)}}"
        val req = Request.Builder()
            .url(base + "/rest/v1/rpc/entitlement_check")
            .header("apikey", publishableKey)
            .apply { if (accessToken != null) header("Authorization", "Bearer $accessToken") }
            .post(body.toRequestBody(jsonMedia))
            .build()
        return when (val res = execute(req)) {
            is ApiResult.Err -> res
            is ApiResult.Ok -> {
                val (status, text) = res.value
                if (status !in 200..299) ApiResult.Err(errorMessage(status, text), status)
                else runCatching { json.decodeFromString<EntitlementDto>(text) }
                    .fold({ ApiResult.Ok(it) }, { ApiResult.Err("Resposta de estado inválida. / Invalid entitlement response.", status) })
            }
        }
    }

    suspend fun getUser(accessToken: String): ApiResult<AuthUserDto> {
        val req = Request.Builder()
            .url(base + "/auth/v1/user")
            .header("apikey", publishableKey)
            .header("Authorization", "Bearer $accessToken")
            .header("Accept", "application/json")
            .get()
            .build()
        return when (val res = execute(req)) {
            is ApiResult.Err -> res
            is ApiResult.Ok -> {
                val (status, text) = res.value
                if (status !in 200..299) ApiResult.Err(errorMessage(status, text), status)
                else runCatching { json.decodeFromString<AuthUserDto>(text) }
                    .fold({ ApiResult.Ok(it) }, { ApiResult.Err("Resposta de utilizador inválida. / Invalid user response.", status) })
            }
        }
    }

    suspend fun updateDeviceMetadata(
        accessToken: String,
        activeDeviceHash: String,
        activeDeviceName: String
    ): ApiResult<AuthUserDto> {
        val body = buildString {
            append("{\"data\":{\"active_device_hash\":").append(JsonPrimitive(activeDeviceHash))
            append(",\"active_device_name\":").append(JsonPrimitive(activeDeviceName))
            append("}}")
        }
        val req = Request.Builder()
            .url(base + "/auth/v1/user")
            .header("apikey", publishableKey)
            .header("Authorization", "Bearer $accessToken")
            .header("Accept", "application/json")
            .put(body.toRequestBody(jsonMedia))
            .build()
        return when (val res = execute(req)) {
            is ApiResult.Err -> res
            is ApiResult.Ok -> {
                val (status, text) = res.value
                if (status !in 200..299) ApiResult.Err(errorMessage(status, text), status)
                else runCatching { json.decodeFromString<AuthUserDto>(text) }
                    .fold({ ApiResult.Ok(it) }, { ApiResult.Err("Resposta de utilizador inválida. / Invalid user response.", status) })
            }
        }
    }

    /** Claims this device as the only active device for the signed-in account. */
    suspend fun claimDeviceSession(
        deviceId: String,
        deviceName: String,
        accessToken: String,
        takeover: Boolean = false
    ): ApiResult<DeviceSessionDto> {
        val body = buildString {
            append("{\"p_device_id\":").append(JsonPrimitive(deviceId))
            append(",\"p_device_name\":").append(JsonPrimitive(deviceName))
            append(",\"p_takeover\":").append(if (takeover) "true" else "false")
            append("}")
        }
        val req = Request.Builder()
            .url(base + "/rest/v1/rpc/device_session_claim")
            .header("apikey", publishableKey)
            .header("Authorization", "Bearer $accessToken")
            .header("Accept", "application/json")
            .post(body.toRequestBody(jsonMedia))
            .build()
        return when (val res = execute(req)) {
            is ApiResult.Err -> res
            is ApiResult.Ok -> {
                val (status, text) = res.value
                if (status !in 200..299) ApiResult.Err(errorMessage(status, text), status)
                else runCatching { json.decodeFromString<DeviceSessionDto>(text) }
                    .fold({ ApiResult.Ok(it) }, { ApiResult.Err("Resposta de dispositivo inválida. / Invalid device response.", status) })
            }
        }
    }

    /** Frees the active-device slot on sign-out (best effort). */
    suspend fun releaseDeviceSession(deviceId: String, accessToken: String): ApiResult<Unit> {
        val body = "{\"p_device_id\":${JsonPrimitive(deviceId)}}"
        val req = Request.Builder()
            .url(base + "/rest/v1/rpc/device_session_release")
            .header("apikey", publishableKey)
            .header("Authorization", "Bearer $accessToken")
            .header("Accept", "application/json")
            .post(body.toRequestBody(jsonMedia))
            .build()
        return when (val res = execute(req)) {
            is ApiResult.Err -> res
            is ApiResult.Ok -> {
                val (status, text) = res.value
                if (status !in 200..299) ApiResult.Err(errorMessage(status, text), status) else ApiResult.Ok(Unit)
            }
        }
    }

    suspend fun plans(): ApiResult<List<PlanDto>> {
        val req = Request.Builder()
            .url(base + "/rest/v1/plans?select=code,name,duration_days,price_brl_cents,price_eur_cents,recurring,active&active=eq.true&order=duration_days.asc")
            .header("apikey", publishableKey)
            .header("Accept", "application/json")
            .get()
            .build()
        return when (val res = execute(req)) {
            is ApiResult.Err -> res
            is ApiResult.Ok -> {
                val (status, text) = res.value
                if (status !in 200..299) ApiResult.Err(errorMessage(status, text), status)
                else runCatching { json.decodeFromString<List<PlanDto>>(text) }
                    .fold({ ApiResult.Ok(it) }, { ApiResult.Err("Lista de planos inválida. / Invalid plans.", status) })
            }
        }
    }
}
