package com.application.multiflix.core.payments

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Payment rail/method offered by the DEV backend (public.payment_methods). */
@Serializable
data class PaymentMethodDto(
    val code: String,
    val kind: String = "crypto",
    val label: String = "",
    val currency: String = "EUR",
    val active: Boolean = true,
    val sort: Int = 0,
    val provider: String? = null,
    val asset: String? = null,
    val network: String? = null,
    val address: String? = null,
    @SerialName("token_contract") val tokenContract: String? = null,
    @SerialName("token_decimals") val tokenDecimals: Int? = null,
    @SerialName("min_amount_cents") val minAmountCents: Int = 0
)

/** Pending payment order returned by payment_create / payment_status. */
@Serializable
data class PaymentOrderDto(
    @SerialName("payment_id") val paymentId: String = "",
    val status: String = "pending",
    val method: String? = null,
    val rail: String? = null,
    @SerialName("plan_code") val planCode: String? = null,
    @SerialName("amount_cents") val amountCents: Int = 0,
    val currency: String? = null,
    @SerialName("amount_usd_cents") val amountUsdCents: Int? = null,
    @SerialName("crypto_amount") val cryptoAmount: Double? = null,
    @SerialName("crypto_asset") val cryptoAsset: String? = null,
    @SerialName("crypto_network") val cryptoNetwork: String? = null,
    val address: String? = null,
    @SerialName("order_note") val orderNote: String? = null,
    @SerialName("expires_at") val expiresAt: String? = null,
    @SerialName("checkout_url") val checkoutUrl: String? = null,
    @SerialName("tx_hash") val txHash: String? = null,
    @SerialName("paid_at") val paidAt: String? = null,
    @SerialName("checkout_session_id") val checkoutSessionId: String? = null
) {
    val isPaid: Boolean get() = status == "paid"
    val isOpen: Boolean get() = status == "pending" || status == "created"
    val isExpired: Boolean get() = status == "expired" || status == "canceled"
}

/** Payment methods + order helpers shared by UI and unit tests. */
object PaymentsFormat {
    fun formatEuro(cents: Int?): String {
        val v = (cents ?: 0) / 100.0
        return String.format(java.util.Locale.US, "€ %.2f", v)
    }

    fun formatAmount(value: Double, asset: String?): String {
        val a = asset?.takeIf { it.isNotBlank() } ?: "USDC"
        return String.format(java.util.Locale.US, "%.2f %s", value, a)
    }

    fun formatCryptoAmount(value: Double): String = String.format(java.util.Locale.US, "%.2f", value)

    /** EIP-681 ERC-20 transfer URI for EVM wallets (Base = chainId 8453). */
    fun evmTokenUri(contract: String, recipient: String, amount: Double, decimals: Int = 6): String {
        val units = Math.round(amount * Math.pow(10.0, decimals.toDouble()))
        return "ethereum:$contract@8453/transfer?address=$recipient&uint256=$units"
    }

    /** Solana Pay URI for SPL token transfers (Phantom/Solflare scan & prefill amount). */
    fun solanaPayUri(recipient: String, amount: Double, mint: String): String {
        val amt = String.format(java.util.Locale.US, "%.2f", amount)
        return "solana:$recipient?amount=$amt&spl-token=$mint"
    }

    fun qrContent(order: PaymentOrderDto, method: PaymentMethodDto?): String {
        val address = order.address.orEmpty()
        val amount = order.cryptoAmount ?: 0.0
        if (address.isBlank() || amount <= 0.0) return address
        return if (order.cryptoNetwork == "solana") {
            solanaPayUri(address, amount, method?.tokenContract ?: order.tokenContractFallback())
        } else if (!method?.tokenContract.isNullOrBlank()) {
            evmTokenUri(method!!.tokenContract!!, address, amount, method.tokenDecimals ?: 6)
        } else {
            address
        }
    }

    private fun PaymentOrderDto.tokenContractFallback(): String = when (cryptoAsset) {
        "USDT" -> "Es9vMFrzaCERmJfrF4H2FYD4KCoNkY11McCe8BenwNYB"
        else -> "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v"
    }
}
