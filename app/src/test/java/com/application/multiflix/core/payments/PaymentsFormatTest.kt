package com.application.multiflix.core.payments

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentsFormatTest {
    private val baseUsdc = PaymentMethodDto(
        code = "crypto_base_usdc", kind = "crypto", label = "USDC · Base", asset = "USDC", network = "base",
        address = "0x0D312ceF2AE749C408d003eAd377EF16793AC107",
        tokenContract = "0x833589fCD6eDb6E08f4c7C32D4f71b54bdA02913", tokenDecimals = 6
    )

    @Test
    fun formatsEuroAndCryptoAmounts() {
        assertEquals("€ 2.99", PaymentsFormat.formatEuro(299))
        assertEquals("€ 19.99", PaymentsFormat.formatEuro(1999))
        assertEquals("€ 0.00", PaymentsFormat.formatEuro(null))
        assertEquals("3.17 USDC", PaymentsFormat.formatAmount(3.17, "USDC"))
        assertEquals("3.17 USDT", PaymentsFormat.formatAmount(3.17, "USDT"))
        assertEquals("3.17", PaymentsFormat.formatCryptoAmount(3.17))
    }

    @Test
    fun buildsEvmTokenTransferUriWithChainIdAndUnits() {
        val uri = PaymentsFormat.evmTokenUri(baseUsdc.tokenContract!!, baseUsdc.address!!, 3.17, 6)
        assertEquals(
            "ethereum:0x833589fCD6eDb6E08f4c7C32D4f71b54bdA02913@8453/transfer?address=0x0D312ceF2AE749C408d003eAd377EF16793AC107&uint256=3170000",
            uri
        )
    }

    @Test
    fun buildsSolanaPayUriWithMintAndAmount() {
        val mint = "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v"
        val uri = PaymentsFormat.solanaPayUri("P9FJbwrq3YwvfQR28SxDewUxtNewKgZtPG3sQad3taZ", 5.256, mint)
        assertEquals("solana:P9FJbwrq3YwvfQR28SxDewUxtNewKgZtPG3sQad3taZ?amount=5.26&spl-token=$mint", uri)
    }

    @Test
    fun qrContentPicksRailByNetwork() {
        val evmOrder = PaymentOrderDto(
            paymentId = "p1", status = "pending", method = "crypto_base_usdc", rail = "crypto_base_usdc",
            planCode = "dev_monthly", amountCents = 299, currency = "EUR",
            cryptoAmount = 3.17, cryptoAsset = "USDC", cryptoNetwork = "base",
            address = baseUsdc.address, orderNote = "MF-ABC"
        )
        assertTrue(PaymentsFormat.qrContent(evmOrder, baseUsdc).startsWith("ethereum:0x833589fCD6eDb6E08f4c7C32D4f71b54bdA02913@8453/transfer?"))

        val solOrder = evmOrder.copy(
            method = "crypto_sol_usdc", rail = "crypto_sol_usdc", cryptoNetwork = "solana",
            address = "P9FJbwrq3YwvfQR28SxDewUxtNewKgZtPG3sQad3taZ", cryptoAmount = 5.25
        )
        val solMethod = PaymentMethodDto(
            code = "crypto_sol_usdc", kind = "crypto", asset = "USDC", network = "solana",
            address = "P9FJbwrq3YwvfQR28SxDewUxtNewKgZtPG3sQad3taZ",
            tokenContract = "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v", tokenDecimals = 6
        )
        assertTrue(PaymentsFormat.qrContent(solOrder, solMethod).startsWith("solana:P9FJbwrq3YwvfQR28SxDewUxtNewKgZtPG3sQad3taZ?amount=5.25&spl-token="))

        // falls back to the plain address when there is no amount yet
        assertEquals("0xabc", PaymentsFormat.qrContent(evmOrder.copy(cryptoAmount = null, address = "0xabc"), baseUsdc))
    }

    @Test
    fun orderStateFlags() {
        val open = PaymentOrderDto(paymentId = "p", status = "pending")
        assertTrue(open.isOpen)
        assertTrue(!open.isPaid && !open.isExpired)
        assertTrue(PaymentOrderDto(paymentId = "p", status = "paid").isPaid)
        assertTrue(PaymentOrderDto(paymentId = "p", status = "expired").isExpired)
        assertTrue(PaymentOrderDto(paymentId = "p", status = "canceled").isExpired)
    }
}
