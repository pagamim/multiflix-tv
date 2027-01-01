package com.application.multiflix.core.payments

import com.application.multiflix.core.auth.ApiResult
import okhttp3.OkHttpClient

/** Payments facade used by the DEV app screens. */
class PaymentsRepository(
    httpClient: OkHttpClient,
    private val api: PaymentsApi = PaymentsApi(httpClient = httpClient),
    private val tokenProvider: suspend () -> String?
) {
    suspend fun methods(): List<PaymentMethodDto> =
        (api.methods() as? ApiResult.Ok)?.value ?: emptyList()

    suspend fun createOrder(methodCode: String, planCode: String): ApiResult<PaymentOrderDto> {
        val token = tokenProvider() ?: return ApiResult.Err("Inicie sessão para pagar.")
        return api.createOrder(token, methodCode, planCode)
    }

    suspend fun status(paymentId: String): ApiResult<PaymentOrderDto> {
        val token = tokenProvider() ?: return ApiResult.Err("Inicie sessão para pagar.")
        return api.status(token, paymentId)
    }

    suspend fun cancel(paymentId: String): ApiResult<Unit> {
        val token = tokenProvider() ?: return ApiResult.Err("Inicie sessão para pagar.")
        return api.cancel(token, paymentId)
    }

    suspend fun startCardCheckout(paymentId: String): ApiResult<String> {
        val token = tokenProvider() ?: return ApiResult.Err("Inicie sessão para pagar.")
        return api.startCardCheckout(token, paymentId)
    }
}
