package com.application.multiflix.core.payments

import com.application.multiflix.BuildConfig
import com.application.multiflix.core.auth.ApiResult
import com.application.multiflix.data.source.JsonCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * DEV payments client. Uses only the publishable key and the signed-in user's JWT.
 * Crypto orders are created by the payment_create RPC and polled with payment_status;
 * card checkout goes through the checkout-card Edge Function (Stripe hosted page).
 */
class PaymentsApi(
    private val baseUrl: String = BuildConfig.SUPABASE_URL,
    private val publishableKey: String = BuildConfig.SUPABASE_PUBLISHABLE_KEY,
    httpClient: OkHttpClient
) {
    private val json: Json = JsonCodec.json
    private val client: OkHttpClient = httpClient.newBuilder()
        .cache(null)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .callTimeout(40, TimeUnit.SECONDS)
        .build()
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val base = baseUrl.trimEnd('/')

    private suspend fun execute(request: Request): ApiResult<Pair<Int, String>> = withContext(Dispatchers.IO) {
        try {
            client.newCall(request).execute().use { resp -> ApiResult.Ok(resp.code to resp.body?.string().orEmpty()) }
        } catch (e: Exception) {
            ApiResult.Err("Sem ligação ao servidor. (${e.message ?: "rede"})")
        }
    }

    private fun friendly(status: Int, body: String): String {
        val raw = body.lowercase()
        return when {
            raw.contains("not_authenticated") -> "Inicie sessão para pagar."
            raw.contains("plan_price_missing") -> "O plano ainda não tem preço definido."
            raw.contains("amount_below_minimum") -> "Valor abaixo do mínimo para este método."
            raw.contains("method_not_available") -> "Método indisponível."
            raw.contains("not_authorized") -> "Sem permissão."
            raw.contains("card_not_configured") -> "Pagamento com cartão ainda não está configurado."
            raw.contains("stripe_error") -> "Não foi possível abrir o pagamento com cartão."
            raw.contains("jwt") || status == 401 -> "Sessão inválida. Entre novamente."
            else -> "Erro do servidor ($status)."
        }
    }

    suspend fun methods(): ApiResult<List<PaymentMethodDto>> {
        val req = Request.Builder()
            .url("$base/rest/v1/payment_methods?select=code,kind,label,currency,active,sort,provider,asset,network,address,token_contract,token_decimals,min_amount_cents&active=eq.true&order=sort.asc")
            .header("apikey", publishableKey)
            .header("Accept", "application/json")
            .get()
            .build()
        return when (val res = execute(req)) {
            is ApiResult.Err -> res
            is ApiResult.Ok -> {
                val (status, text) = res.value
                if (status !in 200..299) ApiResult.Err(friendly(status, text), status)
                else runCatching { json.decodeFromString<List<PaymentMethodDto>>(text) }
                    .fold({ ApiResult.Ok(it) }, { ApiResult.Err("Lista de métodos inválida.", status) })
            }
        }
    }

    suspend fun createOrder(accessToken: String, methodCode: String, planCode: String): ApiResult<PaymentOrderDto> {
        val body = "{\"p_method\":${JsonPrimitive(methodCode)},\"p_plan_code\":${JsonPrimitive(planCode)},\"p_currency\":\"EUR\"}"
        val req = Request.Builder()
            .url("$base/rest/v1/rpc/payment_create")
            .header("apikey", publishableKey)
            .header("Authorization", "Bearer $accessToken")
            .header("Accept", "application/json")
            .post(body.toRequestBody(jsonMedia))
            .build()
        return when (val res = execute(req)) {
            is ApiResult.Err -> res
            is ApiResult.Ok -> {
                val (status, text) = res.value
                if (status !in 200..299) ApiResult.Err(friendly(status, text), status)
                else runCatching { json.decodeFromString<PaymentOrderDto>(text) }
                    .fold({ ApiResult.Ok(it) }, { ApiResult.Err("Resposta de pagamento inválida.", status) })
            }
        }
    }

    suspend fun status(accessToken: String, paymentId: String): ApiResult<PaymentOrderDto> {
        val body = "{\"p_payment_id\":${JsonPrimitive(paymentId)}}"
        val req = Request.Builder()
            .url("$base/rest/v1/rpc/payment_status")
            .header("apikey", publishableKey)
            .header("Authorization", "Bearer $accessToken")
            .header("Accept", "application/json")
            .post(body.toRequestBody(jsonMedia))
            .build()
        return when (val res = execute(req)) {
            is ApiResult.Err -> res
            is ApiResult.Ok -> {
                val (status, text) = res.value
                if (status !in 200..299) ApiResult.Err(friendly(status, text), status)
                else runCatching { json.decodeFromString<PaymentOrderDto>(text) }
                    .fold({ ApiResult.Ok(it) }, { ApiResult.Err("Estado de pagamento inválido.", status) })
            }
        }
    }

    suspend fun cancel(accessToken: String, paymentId: String): ApiResult<Unit> {
        val body = "{\"p_payment_id\":${JsonPrimitive(paymentId)}}"
        val req = Request.Builder()
            .url("$base/rest/v1/rpc/payment_cancel")
            .header("apikey", publishableKey)
            .header("Authorization", "Bearer $accessToken")
            .header("Accept", "application/json")
            .post(body.toRequestBody(jsonMedia))
            .build()
        return when (val res = execute(req)) {
            is ApiResult.Err -> res
            is ApiResult.Ok -> {
                val (status, text) = res.value
                if (status !in 200..299) ApiResult.Err(friendly(status, text), status) else ApiResult.Ok(Unit)
            }
        }
    }

    /** Creates the Stripe Checkout session and returns its hosted URL. */
    suspend fun startCardCheckout(accessToken: String, paymentId: String): ApiResult<String> {
        val body = "{\"payment_id\":${JsonPrimitive(paymentId)}}"
        val req = Request.Builder()
            .url("$base/functions/v1/checkout-card")
            .header("apikey", publishableKey)
            .header("Authorization", "Bearer $accessToken")
            .header("Accept", "application/json")
            .header("Content-Type", "application/json")
            .post(body.toRequestBody(jsonMedia))
            .build()
        return when (val res = execute(req)) {
            is ApiResult.Err -> res
            is ApiResult.Ok -> {
                val (status, text) = res.value
                if (status !in 200..299) {
                    ApiResult.Err(friendly(status, text), status)
                } else {
                    val url = runCatching {
                        val obj = json.parseToJsonElement(text) as? kotlinx.serialization.json.JsonObject
                        (obj?.get("checkout_url") as? JsonPrimitive)?.content
                    }.getOrNull()
                    if (!url.isNullOrBlank()) ApiResult.Ok(url) else ApiResult.Err("Resposta de cartão inválida.", status)
                }
            }
        }
    }
}
