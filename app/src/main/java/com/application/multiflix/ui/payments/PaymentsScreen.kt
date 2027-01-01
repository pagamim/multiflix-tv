package com.application.multiflix.ui.payments

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.graphics.Bitmap
import com.application.multiflix.core.auth.ApiResult
import com.application.multiflix.core.auth.AuthTime
import com.application.multiflix.core.auth.PlanDto
import com.application.multiflix.core.payments.PaymentMethodDto
import com.application.multiflix.core.payments.PaymentOrderDto
import com.application.multiflix.core.payments.PaymentsFormat
import com.application.multiflix.i18n.l
import com.application.multiflix.ui.LocalAppContainer
import com.application.multiflix.ui.components.AppButton
import com.application.multiflix.ui.components.AppText
import com.application.multiflix.ui.components.ButtonStyle
import com.application.multiflix.ui.components.FocusOnEnter
import com.application.multiflix.ui.components.WrapRow
import com.application.multiflix.ui.theme.MultiFlixColors
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private sealed interface PayStep {
    data object Select : PayStep
    data class Order(val order: PaymentOrderDto, val method: PaymentMethodDto?) : PayStep
}

private data class PayMessage(val text: String, val error: Boolean = false)

/**
 * DEV payment flow overlay (TV remote friendly): choose plan -> choose method ->
 * crypto order (QR + unique amount + live poll) or card checkout (Stripe hosted page QR).
 */
@Composable
fun PaymentFlow(onDismiss: () -> Unit) {
    val container = LocalAppContainer.current
    val repo = container.paymentsRepository
    val authRepo = container.authRepository
    val scope = rememberCoroutineScope()

    var plans by remember { mutableStateOf<List<PlanDto>>(emptyList()) }
    var methods by remember { mutableStateOf<List<PaymentMethodDto>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var selectedPlan by remember { mutableStateOf<PlanDto?>(null) }
    var selectedMethod by remember { mutableStateOf<PaymentMethodDto?>(null) }
    var step by remember { mutableStateOf<PayStep>(PayStep.Select) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<PayMessage?>(null) }
    var cardUrl by remember { mutableStateOf<String?>(null) }
    var paid by remember { mutableStateOf(false) }
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        plans = authRepo.loadPlans()
        methods = repo.methods()
        selectedPlan = plans.firstOrNull { p -> (p.priceEurCents ?: 0) > 0 } ?: plans.firstOrNull()
        selectedMethod = methods.firstOrNull { it.kind == "crypto" } ?: methods.firstOrNull()
        loading = false
    }

    // ticking countdown for the order expiry
    LaunchedEffect(step) {
        if (step is PayStep.Order) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(1000L)
            }
        }
    }

    // poll the payment status while an order screen is open
    val orderStep = step as? PayStep.Order
    LaunchedEffect(orderStep?.order?.paymentId, paid) {
        val ord = (step as? PayStep.Order) ?: return@LaunchedEffect
        if (paid) return@LaunchedEffect
        val id = ord.order.paymentId
        val waitMs = if (ord.order.method?.startsWith("card") == true) 4000L else 5000L
        while (true) {
            delay(waitMs)
            when (val res = repo.status(id)) {
                is ApiResult.Ok -> {
                    if (res.value.isPaid) {
                        paid = true
                        authRepo.refreshEntitlement()
                        break
                    }
                    if (res.value.isExpired) {
                        step = PayStep.Order(res.value, ord.method)
                        break
                    }
                }
                is ApiResult.Err -> Unit
            }
        }
    }

    BackHandler(enabled = true) {
        if (step is PayStep.Order && !paid) {
            val current = step as PayStep.Order
            scope.launch {
                if (current.order.isOpen) repo.cancel(current.order.paymentId)
                cardUrl = null
                step = PayStep.Select
            }
        } else {
            onDismiss()
        }
    }

    fun startOrder() {
        val plan = selectedPlan ?: return
        val method = selectedMethod ?: return
        message = null
        cardUrl = null
        paid = false
        busy = true
        scope.launch {
            when (val res = repo.createOrder(method.code, plan.code)) {
                is ApiResult.Err -> message = PayMessage(res.message, true)
                is ApiResult.Ok -> {
                    val order = res.value
                    step = PayStep.Order(order, method)
                    if (method.kind == "card") {
                        when (val card = repo.startCardCheckout(order.paymentId)) {
                            is ApiResult.Ok -> cardUrl = card.value
                            is ApiResult.Err -> message = PayMessage(card.message, true)
                        }
                    }
                }
            }
            busy = false
        }
    }

    fun cancelOrderAndBack() {
        val current = step as? PayStep.Order
        if (current != null && current.order.isOpen) {
            scope.launch { repo.cancel(current.order.paymentId) }
        }
        cardUrl = null
        message = null
        step = PayStep.Select
    }

    Box(
        modifier = Modifier.fillMaxSize().background(MultiFlixColors.Background).padding(18.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 900.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(MultiFlixColors.Surface)
                .border(1.dp, MultiFlixColors.Outline, RoundedCornerShape(18.dp))
                .padding(22.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppText(
                    text = if (paid) l("Pagamento confirmado", "Payment confirmed")
                    else l("Renovar subscrição", "Renew subscription"),
                    size = 22.sp, weight = FontWeight.Bold, maxLines = 1
                )
                AppText(
                    text = l("MultiFlix-dev · fase de teste", "MultiFlix-dev · test phase"),
                    size = 11.sp, color = MultiFlixColors.TextMuted, maxLines = 1
                )
            }

            when {
                loading -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(color = MultiFlixColors.Accent, strokeWidth = 3.dp, modifier = Modifier.size(26.dp))
                    AppText(text = l("A carregar…", "Loading…"), size = 13.sp, color = MultiFlixColors.TextSecondary)
                }

                paid -> PaidScreen(onDone = onDismiss)

                step is PayStep.Order -> OrderScreen(
                    order = (step as PayStep.Order).order,
                    method = (step as PayStep.Order).method,
                    cardUrl = cardUrl,
                    nowMs = nowMs,
                    message = message,
                    onRefresh = {
                        val id = (step as PayStep.Order).order.paymentId
                        scope.launch {
                            when (val res = repo.status(id)) {
                                is ApiResult.Ok -> {
                                    if (res.value.isPaid) {
                                        paid = true
                                        authRepo.refreshEntitlement()
                                    } else {
                                        step = PayStep.Order(res.value, (step as? PayStep.Order)?.method)
                                        message = PayMessage(l("Ainda não recebemos o pagamento.", "Payment not received yet."))
                                    }
                                }
                                is ApiResult.Err -> message = PayMessage(res.message, true)
                            }
                        }
                    },
                    onBack = ::cancelOrderAndBack
                )

                else -> SelectScreen(
                    plans = plans,
                    methods = methods,
                    selectedPlan = selectedPlan,
                    selectedMethod = selectedMethod,
                    busy = busy,
                    message = message,
                    onPlan = { selectedPlan = it },
                    onMethod = { selectedMethod = it },
                    onPay = { startOrder() },
                    onClose = onDismiss
                )
            }
        }
    }
}

@Composable
private fun PaidScreen(onDone: () -> Unit) {
    val focus = remember { FocusRequester() }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        AppText(
            text = l(
                "Pagamento recebido. A subscrição foi ativada neste momento.",
                "Payment received. Your subscription is active now."
            ),
            size = 15.sp, weight = FontWeight.SemiBold, color = MultiFlixColors.Success, textAlign = TextAlign.Center
        )
        AppButton(
            text = l("Continuar", "Continue"),
            onClick = onDone,
            style = ButtonStyle.PRIMARY,
            focusRequester = focus
        )
    }
    FocusOnEnter(focus, delayMs = 120)
}

@Composable
private fun SelectScreen(
    plans: List<PlanDto>,
    methods: List<PaymentMethodDto>,
    selectedPlan: PlanDto?,
    selectedMethod: PaymentMethodDto?,
    busy: Boolean,
    message: PayMessage?,
    onPlan: (PlanDto) -> Unit,
    onMethod: (PaymentMethodDto) -> Unit,
    onPay: () -> Unit,
    onClose: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    AppText(text = l("Escolha o plano", "Choose a plan"), size = 14.sp, weight = FontWeight.SemiBold)
    if (plans.isEmpty()) {
        AppText(text = l("Nenhum plano disponível.", "No plans available."), size = 12.sp, color = MultiFlixColors.TextMuted)
    }
    WrapRow(count = plans.size.coerceAtLeast(1), horizontalArrangement = Arrangement.spacedBy(10.dp)) { wrap ->
        plans.forEachIndexed { i, plan ->
            val price = planPriceLabel(plan)
            AppButton(
                text = "${plan.name.ifBlank { plan.code }} · $price",
                onClick = { onPlan(plan) },
                style = if (selectedPlan?.code == plan.code) ButtonStyle.PRIMARY else ButtonStyle.SECONDARY,
                focusRequester = wrap.requester(i, if (i == 0) firstFocus else null),
                onFocusedChange = { wrap.onFocusedChange(i, it) }
            )
        }
    }

    AppText(text = l("Escolha o método de pagamento", "Choose the payment method"), size = 14.sp, weight = FontWeight.SemiBold)
    if (methods.isEmpty()) {
        AppText(
            text = l("Nenhum método de pagamento ativo.", "No payment method is active."),
            size = 12.sp, color = MultiFlixColors.Warning
        )
    }
    WrapRow(count = methods.size.coerceAtLeast(1), horizontalArrangement = Arrangement.spacedBy(10.dp)) { wrap ->
        methods.forEachIndexed { i, method ->
            val kindLabel = if (method.kind == "card") l("Cartão", "Card") else l("Cripto", "Crypto")
            AppButton(
                text = "${method.label.ifBlank { method.code }} · $kindLabel",
                onClick = { onMethod(method) },
                style = if (selectedMethod?.code == method.code) ButtonStyle.PRIMARY else ButtonStyle.SECONDARY,
                focusRequester = wrap.requester(i),
                onFocusedChange = { wrap.onFocusedChange(i, it) }
            )
        }
    }

    selectedMethod?.let { m ->
        AppText(
            text = if (m.kind == "card") {
                l(
                    "Vai abrir uma página de pagamento segura (Stripe) num QR code para ler com o telemóvel. O cartão nunca passa pela app.",
                    "A secure hosted payment page (Stripe) opens as a QR code to scan with your phone. Card details never touch the app."
                )
            } else {
                l(
                    "Envie o valor exato em USDC/USDT para o endereço indicado. O pagamento é reconhecido automaticamente na rede indicada.",
                    "Send the exact USDC/USDT amount to the address shown. The payment is matched automatically on the shown network."
                )
            },
            size = 12.sp, color = MultiFlixColors.TextSecondary, lineHeight = 17.sp
        )
    }

    message?.let { msg ->
        AppText(
            text = msg.text,
            size = 12.sp,
            color = if (msg.error) MultiFlixColors.Warning else MultiFlixColors.TextSecondary,
            lineHeight = 17.sp
        )
    }

    WrapRow(count = 2, horizontalArrangement = Arrangement.spacedBy(10.dp)) { wrap ->
        AppButton(
            text = if (busy) l("A preparar…", "Preparing…") else l("Pagar", "Pay"),
            onClick = onPay,
            style = ButtonStyle.PRIMARY,
            enabled = !busy && selectedPlan != null && selectedMethod != null,
            focusRequester = wrap.requester(0),
            onFocusedChange = { wrap.onFocusedChange(0, it) }
        )
        AppButton(
            text = l("Fechar", "Close"),
            onClick = onClose,
            style = ButtonStyle.SECONDARY,
            focusRequester = wrap.requester(1),
            onFocusedChange = { wrap.onFocusedChange(1, it) }
        )
    }
    FocusOnEnter(firstFocus, enabled = plans.isNotEmpty(), delayMs = 200)
}

@Composable
private fun OrderScreen(
    order: PaymentOrderDto,
    method: PaymentMethodDto?,
    cardUrl: String?,
    nowMs: Long,
    message: PayMessage?,
    onRefresh: () -> Unit,
    onBack: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    val expiresMs = remember(order.expiresAt) { AuthTime.parseEpochMs(order.expiresAt) }
    val remainingSec = expiresMs?.let { ((it - nowMs) / 1000L).coerceAtLeast(0L) } ?: 0L
    val expired = order.isExpired || (expiresMs != null && remainingSec <= 0L)
    val isCard = order.method?.startsWith("card") == true || method?.kind == "card"
    val qrText = remember(order, method, cardUrl) {
        if (isCard) cardUrl.orEmpty() else PaymentsFormat.qrContent(order, method)
    }

    AppText(
        text = if (isCard) l("Pagamento com cartão", "Card payment") else l("Pagamento em cripto", "Crypto payment"),
        size = 15.sp, weight = FontWeight.SemiBold
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // QR
        Box(
            modifier = Modifier
                .size(230.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(androidx.compose.ui.graphics.Color.White)
                .padding(10.dp),
            contentAlignment = Alignment.Center
        ) {
            val bmp = remember(qrText) { qrBitmap(qrText, 512) }
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                AppText(text = "…", size = 18.sp, color = MultiFlixColors.Ink)
            }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (isCard) {
                AppText(
                    text = l(
                        "Leia o QR code com o telemóvel (ou abra a ligação) para pagar na página segura do Stripe. Esta TV deteta o pagamento automaticamente.",
                        "Scan the QR code with your phone (or open the link) to pay on Stripe's secure page. This TV detects the payment automatically."
                    ),
                    size = 13.sp, lineHeight = 18.sp
                )
                if (cardUrl.isNullOrBlank()) {
                    AppText(
                        text = if (message != null) message.text else l("A abrir a página de pagamento…", "Opening the payment page…"),
                        size = 12.sp,
                        color = MultiFlixColors.Warning,
                        lineHeight = 17.sp
                    )
                } else {
                    SelectionContainer {
                        AppText(text = cardUrl!!, size = 11.sp, color = MultiFlixColors.TextSecondary)
                    }
                }
            } else {
                AppText(
                    text = l("Enviar exatamente", "Send exactly"),
                    size = 10.sp, color = MultiFlixColors.TextMuted
                )
                AppText(
                    text = PaymentsFormat.formatAmount(order.cryptoAmount ?: 0.0, order.cryptoAsset),
                    size = 26.sp, weight = FontWeight.Black, color = MultiFlixColors.Accent
                )
                AppText(
                    text = l(
                        "Rede: ${networkLabel(order.cryptoNetwork)} · Plano: ${order.planCode ?: "-"} · ${PaymentsFormat.formatEuro(order.amountCents)}",
                        "Network: ${networkLabel(order.cryptoNetwork)} · Plan: ${order.planCode ?: "-"} · ${PaymentsFormat.formatEuro(order.amountCents)}"
                    ),
                    size = 12.sp, color = MultiFlixColors.TextSecondary, lineHeight = 17.sp
                )
                AppText(text = l("Endereço de destino", "Destination address"), size = 10.sp, color = MultiFlixColors.TextMuted)
                SelectionContainer {
                    AppText(
                        text = order.address.orEmpty(),
                        size = 12.sp,
                        lineHeight = 17.sp
                    )
                }
                AppText(
                    text = l("Referência: ", "Reference: ") + (order.orderNote ?: "-"),
                    size = 12.sp, color = MultiFlixColors.TextSecondary
                )
                AppText(
                    text = l(
                        "Envie apenas ${order.cryptoAsset ?: "USDC"} na rede ${networkLabel(order.cryptoNetwork)}. O valor inclui cêntimos únicos para identificar o seu pagamento. Envios de outra rede ou valor errado não são reconhecidos automaticamente.",
                        "Send only ${order.cryptoAsset ?: "USDC"} on ${networkLabel(order.cryptoNetwork)}. The amount has unique cents to identify your payment. Wrong network or amount is not matched automatically."
                    ),
                    size = 11.sp, color = MultiFlixColors.TextMuted, lineHeight = 16.sp
                )
            }
            AppText(
                text = if (expired) l("Ordem expirada. Volte atrás para criar uma nova.", "Order expired. Go back to create a new one.")
                else l("Expira em ", "Expires in ") + AuthTime.formatRemaining(remainingSec),
                size = 12.sp,
                color = if (expired) MultiFlixColors.Error else MultiFlixColors.Warning,
                weight = FontWeight.SemiBold
            )
            message?.let { msg ->
                AppText(text = msg.text, size = 12.sp, color = if (msg.error) MultiFlixColors.Warning else MultiFlixColors.TextSecondary)
            }
        }
    }

    WrapRow(count = 3, horizontalArrangement = Arrangement.spacedBy(10.dp)) { wrap ->
        AppButton(
            text = l("Já paguei · verificar", "I paid · check now"),
            onClick = onRefresh,
            style = ButtonStyle.PRIMARY,
            enabled = !expired,
            focusRequester = wrap.requester(0, firstFocus),
            onFocusedChange = { wrap.onFocusedChange(0, it) }
        )
        AppButton(
            text = l("Cancelar", "Cancel"),
            onClick = onBack,
            style = ButtonStyle.SECONDARY,
            focusRequester = wrap.requester(1),
            onFocusedChange = { wrap.onFocusedChange(1, it) }
        )
    }
    AppText(
        text = l(
            "Pode sair desta janela: o pagamento continua a ser verificado. Volte a Subscrição → Renovar para ver o estado.",
            "You can close this window: the payment keeps being checked. Return to Subscription → Renew to see the status."
        ),
        size = 11.sp, color = MultiFlixColors.TextMuted, lineHeight = 16.sp
    )
    FocusOnEnter(firstFocus, enabled = !expired, delayMs = 160)
}

private fun planPriceLabel(plan: PlanDto): String {
    val eur = plan.priceEurCents ?: 0
    return if (eur > 0) PaymentsFormat.formatEuro(eur) else l("Grátis (dev)", "Free (dev)")
}

private fun networkLabel(network: String?): String = when (network?.lowercase()) {
    "base" -> "Base"
    "solana" -> "Solana"
    "ethereum" -> "Ethereum"
    else -> network?.ifBlank { "-" } ?: "-"
}

private fun qrBitmap(content: String, size: Int): ImageBitmap? {
    if (content.isBlank()) return null
    return runCatching {
        val hints = mapOf(
            EncodeHintType.MARGIN to 1,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, hints)
        val pixels = IntArray(size * size)
        for (y in 0 until size) {
            val offset = y * size
            for (x in 0 until size) {
                pixels[offset + x] = if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
            }
        }
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        bmp.setPixels(pixels, 0, size, 0, 0, size, size)
        bmp.asImageBitmap()
    }.getOrNull()
}
