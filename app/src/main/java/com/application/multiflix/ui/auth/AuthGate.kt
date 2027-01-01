package com.application.multiflix.ui.auth

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.application.multiflix.BuildConfig
import com.application.multiflix.core.auth.AuthActionResult
import com.application.multiflix.core.auth.AuthRepository
import com.application.multiflix.core.auth.AuthState
import com.application.multiflix.core.auth.AuthTime
import com.application.multiflix.core.auth.EntitlementSnapshot
import com.application.multiflix.core.auth.PlanDto
import com.application.multiflix.core.auth.SubscriptionAlerts
import com.application.multiflix.i18n.AppLanguage
import com.application.multiflix.i18n.AppStrings
import com.application.multiflix.i18n.l
import com.application.multiflix.ui.LocalAppContainer
import com.application.multiflix.ui.MultiFlixRoot
import com.application.multiflix.ui.payments.PaymentFlow
import com.application.multiflix.ui.components.AppButton
import com.application.multiflix.ui.components.AppDialog
import com.application.multiflix.ui.components.AppText
import com.application.multiflix.ui.components.AppTextField
import com.application.multiflix.ui.components.ButtonStyle
import com.application.multiflix.ui.components.FocusOnEnter
import com.application.multiflix.ui.components.WrapRow
import com.application.multiflix.ui.theme.MultiFlixColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private sealed interface AuthRoute {
    data object Account : AuthRoute
    data object Login : AuthRoute
    data object Register : AuthRoute
    data object Forgot : AuthRoute
    data class Verify(val email: String) : AuthRoute
    data class Reset(val email: String) : AuthRoute
}

/** Dev app gate: 24h free trial or logged-in subscription unlocks MultiFlixRoot. */
@Composable
fun AuthGate() {
    val container = LocalAppContainer.current
    val repo = container.authRepository
    val state by repo.state.collectAsState()
    val language by container.preferences.appLanguage.collectAsState(initial = AppLanguage.PT)
    LaunchedEffect(language) { AppStrings.updateLanguage(language) }
    LaunchedEffect(Unit) {
        repo.initialize()
        // Periodic entitlement/expiry refresh while the app is open.
        while (true) {
            delay(180_000L)
            if (repo.state.value is AuthState.Ready) repo.refreshEntitlement()
        }
    }
    val routes = remember { mutableStateListOf<AuthRoute>() }
    val scope = rememberCoroutineScope()
    val payRequest by container.paymentFlowRequest.collectAsState()
    var paywallOpen by remember { mutableStateOf(false) }
    LaunchedEffect(payRequest) { if (payRequest > 0L) paywallOpen = true }
    fun open(route: AuthRoute) {
        if (routes.lastOrNull() != route) routes.add(route)
    }
    fun closeAll() {
        routes.clear()
    }
    fun back() {
        if (routes.isNotEmpty()) routes.removeAt(routes.lastIndex)
    }
    BackHandler(enabled = routes.isNotEmpty()) { back() }

    val ready = state as? AuthState.Ready
    val hasAccess = ready?.entitlement?.hasAccess == true && ready.deviceBlocked != true
    var settingsOpenRequest by remember { mutableStateOf(0) }
    var isPlayingFullscreen by remember { mutableStateOf(false) }
    var trialPopupEmail by remember { mutableStateOf<String?>(null) }
    var warningDismissed by remember { mutableStateOf(false) }
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }

    val entitlement = ready?.entitlement

    // Wake the warning exactly when the paid subscription enters the final 24 hours.
    LaunchedEffect(entitlement?.subscriptionActive, entitlement?.subscriptionExpiresAtMs, warningDismissed) {
        nowMs = System.currentTimeMillis()
        val expiresAt = entitlement?.subscriptionExpiresAtMs
        if (entitlement?.subscriptionActive != true || expiresAt == null || warningDismissed) return@LaunchedEffect
        val waitMs = expiresAt - SubscriptionAlerts.WARNING_WINDOW_MS - System.currentTimeMillis()
        if (waitMs > 0L) delay(waitMs)
        nowMs = System.currentTimeMillis()
    }

    // A new subscription expiry starts with a fresh warning; dismissals last for the session.
    LaunchedEffect(ready?.loggedIn, entitlement?.subscriptionExpiresAtMs) {
        warningDismissed = false
    }

    // Returning from playback (or closing an overlay) evaluates the warning immediately.
    LaunchedEffect(isPlayingFullscreen, routes.size) {
        if (!isPlayingFullscreen && routes.isEmpty()) nowMs = System.currentTimeMillis()
    }

    // One-time free-trial popup on first sign-in per account on this device.
    LaunchedEffect(ready?.loggedIn, ready?.email, ready?.entitlement?.isAdmin, ready?.entitlement?.subscriptionActive) {
        val s = state as? AuthState.Ready ?: return@LaunchedEffect
        val email = s.email?.trim()?.lowercase().orEmpty()
        val e = s.entitlement
        if (!s.loggedIn || s.deviceBlocked || email.isBlank() || e.isAdmin || e.subscriptionActive) return@LaunchedEffect
        if (!container.preferences.hasShownLoginTrialPopup(email)) {
            container.preferences.markLoginTrialPopupShown(email)
            trialPopupEmail = email
        }
    }

    val showSubscriptionWarning = ready?.loggedIn == true && ready.deviceBlocked != true &&
        routes.isEmpty() && !isPlayingFullscreen &&
        SubscriptionAlerts.shouldShowWarning(
            active = entitlement?.subscriptionActive == true,
            expiresAtMs = entitlement?.subscriptionExpiresAtMs,
            nowMs = nowMs,
            dismissed = warningDismissed
        )

    Box(modifier = Modifier.fillMaxSize().background(MultiFlixColors.Background)) {
        when (val s = state) {
            AuthState.Loading -> LoadingScreen()
            is AuthState.Error -> ErrorScreen(s.message, onRetry = repo::retry)
            is AuthState.Ready -> {
                if (s.deviceBlocked) {
                    DeviceBlockedScreen(
                        state = s,
                        onTakeover = { scope.launch { repo.claimDevice(takeover = true) } },
                        onRetry = repo::refreshEntitlement,
                        onLogout = { scope.launch { repo.signOut() } }
                    )
                } else if (hasAccess) {
                    val accountLabel = accountLabel(s)
                    MultiFlixRoot(
                        accountLabel = accountLabel,
                        onAccountClick = { open(AuthRoute.Account) },
                        openSettingsRequest = settingsOpenRequest,
                        onFullscreenChange = { isPlayingFullscreen = it }
                    )
                } else {
                    AccessScreen(
                        state = s,
                        onLogin = { open(AuthRoute.Login) },
                        onRegister = { open(AuthRoute.Register) },
                        onRefresh = repo::retry,
                        onLogout = { scope.launch { repo.signOut() } }
                    )
                }
            }
        }
        val route = routes.lastOrNull()
        if (route != null) {
            AuthOverlay(
                route = route,
                onBack = ::back,
                onOpen = ::open,
                onDone = ::closeAll,
                onReplace = { next ->
                    if (routes.isNotEmpty()) routes.removeAt(routes.lastIndex)
                    routes.add(next)
                }
            )
        }

        if (paywallOpen) {
            PaymentFlow(onDismiss = { paywallOpen = false })
        }

        val trialEmail = trialPopupEmail
        if (trialEmail != null && routes.isEmpty() && ready?.loggedIn == true &&
            ready.email?.trim()?.lowercase() == trialEmail
        ) {
            val e = ready.entitlement
            AppDialog(
                title = l("Período grátis de 24 h", "24-hour free trial"),
                onDismiss = { trialPopupEmail = null }
            ) {
                AppText(
                    text = if (e.remainingTrialSeconds > 0L) {
                        l(
                            "O período grátis deste dispositivo termina em ${AuthTime.formatRemaining(e.remainingTrialSeconds)}. Para continuar depois, renove a subscrição em Configurações → Subscrição.",
                            "The free trial on this device ends in ${AuthTime.formatRemaining(e.remainingTrialSeconds)}. To continue after it ends, renew your subscription in Settings → Subscription."
                        )
                    } else {
                        l(
                            "O período grátis de 24 horas deste dispositivo terminou. Para continuar, renove a subscrição (pagamento disponível em breve).",
                            "The 24-hour free trial on this device has ended. To continue, renew your subscription (payment available soon)."
                        )
                    },
                    size = 13.sp,
                    color = MultiFlixColors.TextSecondary,
                    lineHeight = 19.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AppButton(
                        text = l("Entendi", "Got it"),
                        onClick = { trialPopupEmail = null },
                        style = ButtonStyle.PRIMARY
                    )
                }
            }
        }

        if (showSubscriptionWarning && routes.isEmpty() && !isPlayingFullscreen) {
            val expiryMs = entitlement?.subscriptionExpiresAtMs
            if (expiryMs != null) {
                val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
                val remaining = AuthTime.formatRemaining(((expiryMs - nowMs) / 1000L).coerceAtLeast(0L))
                AppDialog(
                    title = l("Subscrição perto de terminar", "Subscription ending soon"),
                    onDismiss = { warningDismissed = true }
                ) {
                    AppText(
                        text = l(
                            "A sua subscrição termina em $remaining (${fmt.format(Date(expiryMs))}). Renove para continuar sem interrupções. Pagamento disponível em breve.",
                            "Your subscription ends in $remaining (${fmt.format(Date(expiryMs))}). Renew to keep watching without interruption. Payment available soon."
                        ),
                        size = 13.sp,
                        color = MultiFlixColors.TextSecondary,
                        lineHeight = 19.sp
                    )
                    WrapRow(count = 2, horizontalArrangement = Arrangement.spacedBy(10.dp)) { wrap ->
                        AppButton(
                            text = l("Ver subscrição", "View subscription"),
                            onClick = {
                                warningDismissed = true
                                settingsOpenRequest += 1
                            },
                            style = ButtonStyle.PRIMARY,
                            focusRequester = wrap.requester(0),
                            onFocusedChange = { wrap.onFocusedChange(0, it) }
                        )
                        AppButton(
                            text = l("Depois", "Later"),
                            onClick = { warningDismissed = true },
                            style = ButtonStyle.SECONDARY,
                            focusRequester = wrap.requester(1),
                            onFocusedChange = { wrap.onFocusedChange(1, it) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceBlockedScreen(
    state: AuthState.Ready,
    onTakeover: () -> Unit,
    onRetry: () -> Unit,
    onLogout: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .padding(28.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(MultiFlixColors.Surface)
                .border(1.dp, MultiFlixColors.Outline, RoundedCornerShape(18.dp))
                .padding(26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AppText(text = "MultiFlix-dev", size = 26.sp, weight = FontWeight.Black)
            AppText(
                text = l("Conta em uso noutro aparelho", "Account in use on another device"),
                size = 18.sp,
                weight = FontWeight.Bold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            AppText(
                text = l(
                    "Esta conta só pode estar ativa num aparelho de cada vez. Para continuar aqui, use “Continuar neste aparelho” — o outro aparelho perde o acesso.",
                    "This account can only be active on one device at a time. To continue here, use “Continue on this device” — the other device loses access."
                ),
                size = 13.sp,
                color = MultiFlixColors.TextSecondary,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                lineHeight = 19.sp
            )
            state.email?.let { email ->
                AppText(text = email, size = 12.sp, color = MultiFlixColors.TextMuted)
            }
            state.activeDeviceName?.takeIf { it.isNotBlank() }?.let { name ->
                AppText(
                    text = l("Aparelho ativo: ", "Active device: ") + name,
                    size = 12.sp,
                    color = MultiFlixColors.TextMuted
                )
            }
            WrapRow(count = 3, horizontalArrangement = Arrangement.spacedBy(10.dp)) { wrap ->
                AppButton(
                    text = l("Continuar neste aparelho", "Continue on this device"),
                    onClick = onTakeover,
                    style = ButtonStyle.PRIMARY,
                    focusRequester = wrap.requester(0, firstFocus),
                    onFocusedChange = { wrap.onFocusedChange(0, it) }
                )
                AppButton(
                    text = l("Tentar novamente", "Try again"),
                    onClick = onRetry,
                    style = ButtonStyle.SECONDARY,
                    focusRequester = wrap.requester(1),
                    onFocusedChange = { wrap.onFocusedChange(1, it) }
                )
                AppButton(
                    text = l("Sair", "Sign out"),
                    onClick = onLogout,
                    style = ButtonStyle.DANGER,
                    focusRequester = wrap.requester(2),
                    onFocusedChange = { wrap.onFocusedChange(2, it) }
                )
            }
        }
    }
    FocusOnEnter(firstFocus, delayMs = 180)
}

private fun accountLabel(state: AuthState.Ready): String {
    val e = state.entitlement
    val email = state.email
    return when {
        e.isAdmin -> "Admin" + (email?.let { " · $it" } ?: "")
        email != null -> email
        e.subscriptionActive -> l("Premium", "Premium")
        else -> l("Grátis", "Free")
    }
}

@Composable
private fun LoadingScreen() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            CircularProgressIndicator(color = MultiFlixColors.Accent, strokeWidth = 3.dp, modifier = Modifier.size(34.dp))
            AppText(text = l("A preparar a sessão…", "Preparing your session…"), size = 13.sp, color = MultiFlixColors.TextSecondary)
        }
    }
}

@Composable
private fun ErrorScreen(message: String, onRetry: () -> Unit) {
    val retryFocus = remember { FocusRequester() }
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            AppText(text = "MultiFlix-dev", size = 26.sp, weight = FontWeight.Black)
            AppText(
                text = message,
                size = 13.sp,
                color = MultiFlixColors.TextSecondary,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            AppButton(text = l("Tentar novamente", "Try again"), onClick = onRetry, style = ButtonStyle.PRIMARY, focusRequester = retryFocus)
        }
        FocusOnEnter(retryFocus, delayMs = 150)
    }
}

@Composable
private fun AccessScreen(
    state: AuthState.Ready,
    onLogin: () -> Unit,
    onRegister: () -> Unit,
    onRefresh: () -> Unit,
    onLogout: () -> Unit
) {
    val e = state.entitlement
    val firstFocus = remember { FocusRequester() }
    var plans by remember { mutableStateOf<List<PlanDto>>(emptyList()) }
    val scope = rememberCoroutineScope()
    val container = LocalAppContainer.current
    val repo = container.authRepository
    LaunchedEffect(state.loggedIn) { plans = repo.loadPlans() }
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth()
                .padding(28.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(MultiFlixColors.Surface)
                .border(1.dp, MultiFlixColors.Outline, RoundedCornerShape(18.dp))
                .padding(26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AppText(text = "MultiFlix-dev", size = 26.sp, weight = FontWeight.Black)
            if (state.loggedIn) {
                AppText(text = state.email ?: l("Sessão iniciada", "Signed in"), size = 13.sp, color = MultiFlixColors.TextSecondary)
                AppText(
                    text = l(
                        "As 24 horas grátis terminaram neste dispositivo e a conta não tem uma subscrição ativa. Criar outra conta neste dispositivo não dá novas 24 horas grátis — o período grátis é por dispositivo.",
                        "The 24 free hours ended on this device and the account has no active subscription. Creating another account on this device does not give new free 24 hours — the free period is per device."
                    ),
                    size = 14.sp,
                    weight = FontWeight.SemiBold,
                    lineHeight = 20.sp
                )
                if (plans.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        plans.forEach { plan ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MultiFlixColors.SurfaceHigh)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                AppText(text = plan.name.ifBlank { plan.code }, size = 13.sp, weight = FontWeight.SemiBold)
                                AppText(
                                    text = "${plan.durationDays} " + l("dias", "days"),
                                    size = 12.sp,
                                    color = MultiFlixColors.TextSecondary
                                )
                            }
                        }
                    }
                }
                AppText(
                    text = l(
                        "Renove com cartão ou cripto (fase de teste). A subscrição ativa o acesso neste aparelho.",
                        "Renew with card or crypto (test phase). An active subscription unlocks access on this device."
                    ),
                    size = 12.sp,
                    color = MultiFlixColors.Success,
                    lineHeight = 18.sp
                )
                WrapRow(count = 3, horizontalArrangement = Arrangement.spacedBy(10.dp)) { wrap ->
                    AppButton(
                        text = l("Pagar / renovar", "Pay / renew"),
                        onClick = { container.openPaymentFlow() },
                        style = ButtonStyle.PRIMARY,
                        enabled = plans.isNotEmpty(),
                        focusRequester = wrap.requester(0),
                        onFocusedChange = { wrap.onFocusedChange(0, it) }
                    )
                    AppButton(
                        text = l("Atualizar estado", "Refresh status"),
                        onClick = onRefresh,
                        style = ButtonStyle.SECONDARY,
                        focusRequester = wrap.requester(1),
                        onFocusedChange = { wrap.onFocusedChange(1, it) }
                    )
                    AppButton(
                        text = l("Sair", "Sign out"),
                        onClick = { scope.launch { onLogout() } },
                        style = ButtonStyle.DANGER,
                        focusRequester = wrap.requester(2),
                        onFocusedChange = { wrap.onFocusedChange(2, it) }
                    )
                }
            } else {
                AppText(
                    text = l(
                        "As 24 horas grátis deste dispositivo terminaram. Entre ou crie uma conta para continuar. Criar uma nova conta neste dispositivo não dá outras 24 horas grátis.",
                        "The 24 free hours on this device ended. Sign in or create an account to continue. Creating a new account on this device does not give another 24 free hours."
                    ),
                    size = 14.sp,
                    weight = FontWeight.SemiBold,
                    lineHeight = 20.sp
                )
                WrapRow(count = 3, horizontalArrangement = Arrangement.spacedBy(10.dp)) { wrap ->
                    AppButton(
                        text = l("Entrar", "Sign in"),
                        onClick = onLogin,
                        style = ButtonStyle.PRIMARY,
                        focusRequester = wrap.requester(0, firstFocus),
                        onFocusedChange = { wrap.onFocusedChange(0, it) }
                    )
                    AppButton(
                        text = l("Criar conta", "Create account"),
                        onClick = onRegister,
                        style = ButtonStyle.SECONDARY,
                        focusRequester = wrap.requester(1),
                        onFocusedChange = { wrap.onFocusedChange(1, it) }
                    )
                    AppButton(
                        text = l("Atualizar", "Refresh"),
                        onClick = onRefresh,
                        style = ButtonStyle.GHOST,
                        focusRequester = wrap.requester(2),
                        onFocusedChange = { wrap.onFocusedChange(2, it) }
                    )
                }
            }
            state.notice?.let { notice ->
                AppText(text = notice, size = 11.sp, color = MultiFlixColors.TextMuted)
            }
        }
    }
    FocusOnEnter(firstFocus, delayMs = 180)
}

@Composable
private fun AuthOverlay(
    route: AuthRoute,
    onBack: () -> Unit,
    onOpen: (AuthRoute) -> Unit,
    onDone: () -> Unit,
    onReplace: (AuthRoute) -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize().background(MultiFlixColors.Background).padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 620.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(MultiFlixColors.Surface)
                .border(1.dp, MultiFlixColors.Outline, RoundedCornerShape(18.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (route) {
                AuthRoute.Account -> AccountScreen(onBack = onBack, onOpen = onOpen, onDone = onDone)
                AuthRoute.Login -> LoginScreen(onBack = onBack, onOpen = onOpen, onDone = onDone)
                AuthRoute.Register -> RegisterScreen(onBack = onBack, onOpen = onOpen, onDone = onDone)
                AuthRoute.Forgot -> ForgotScreen(onBack = onBack, onOpen = onOpen)
                is AuthRoute.Verify -> VerifyScreen(email = route.email, onBack = onBack, onDone = onDone)
                is AuthRoute.Reset -> ResetScreen(email = route.email, onBack = onBack, onDone = onDone)
            }
        }
    }
}

@Composable
private fun AccountScreen(onBack: () -> Unit, onOpen: (AuthRoute) -> Unit, onDone: () -> Unit) {
    val repo = LocalAppContainer.current.authRepository
    val state by repo.state.collectAsState()
    val ready = state as? AuthState.Ready
    val e = ready?.entitlement
    val scope = rememberCoroutineScope()
    val closeFocus = remember { FocusRequester() }
    var busy by remember { mutableStateOf(false) }
    AppText(text = l("Conta", "Account"), size = 22.sp, weight = FontWeight.Bold)
    if (ready?.loggedIn == true) {
        AppText(text = ready.email ?: "", size = 14.sp, weight = FontWeight.SemiBold)
        StatusLines(e)
        WrapRow(count = 2, horizontalArrangement = Arrangement.spacedBy(10.dp)) { wrap ->
            AppButton(
                text = l("Sair", "Sign out"),
                onClick = {
                    busy = true
                    scope.launch {
                        repo.signOut()
                        busy = false
                        onDone()
                    }
                },
                style = ButtonStyle.DANGER,
                enabled = !busy,
                focusRequester = wrap.requester(0, closeFocus),
                onFocusedChange = { wrap.onFocusedChange(0, it) }
            )
            AppButton(
                text = l("Fechar", "Close"),
                onClick = onBack,
                style = ButtonStyle.SECONDARY,
                focusRequester = wrap.requester(1),
                onFocusedChange = { wrap.onFocusedChange(1, it) }
            )
        }
    } else {
        AppText(text = l("Sem sessão iniciada (a usar as 24 horas grátis).", "Not signed in (using the 24 free hours)."), size = 13.sp, color = MultiFlixColors.TextSecondary)
        StatusLines(e)
        WrapRow(count = 3, horizontalArrangement = Arrangement.spacedBy(10.dp)) { wrap ->
            AppButton(
                text = l("Entrar", "Sign in"),
                onClick = { onOpen(AuthRoute.Login) },
                style = ButtonStyle.PRIMARY,
                focusRequester = wrap.requester(0, closeFocus),
                onFocusedChange = { wrap.onFocusedChange(0, it) }
            )
            AppButton(
                text = l("Criar conta", "Create account"),
                onClick = { onOpen(AuthRoute.Register) },
                style = ButtonStyle.SECONDARY,
                focusRequester = wrap.requester(1),
                onFocusedChange = { wrap.onFocusedChange(1, it) }
            )
            AppButton(
                text = l("Fechar", "Close"),
                onClick = onBack,
                style = ButtonStyle.GHOST,
                focusRequester = wrap.requester(2),
                onFocusedChange = { wrap.onFocusedChange(2, it) }
            )
        }
    }
    FocusOnEnter(closeFocus, delayMs = 150)
}

@Composable
private fun StatusLines(e: EntitlementSnapshot?) {
    e ?: return
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
    if (e.isAdmin) {
        AppText(
            text = l("Administrador (dev) — acesso total", "Administrator (dev) — full access"),
            size = 13.sp,
            color = MultiFlixColors.Success,
            weight = FontWeight.Bold
        )
    }
    AppText(
        text = if (e.subscriptionActive) {
            l("Subscrição ativa", "Active subscription") + (e.planCode?.let { " · $it" } ?: "") +
                (e.subscriptionExpiresAtMs?.let { " · " + l("até", "until") + " " + fmt.format(Date(it)) } ?: "")
        } else {
            l("Período grátis: ", "Free trial: ") + AuthTime.formatRemaining(e.remainingTrialSeconds) + l(" restantes", " left")
        },
        size = 13.sp,
        color = if (e.subscriptionActive) MultiFlixColors.Success else MultiFlixColors.AccentWarm,
        weight = FontWeight.SemiBold
    )
    e.trialExpiresAtMs?.let { ms ->
        AppText(
            text = l("Fim das 24 h grátis: ", "24h free ends: ") + fmt.format(Date(ms)),
            size = 11.sp,
            color = MultiFlixColors.TextMuted
        )
    }
}

@Composable
private fun LoginScreen(onBack: () -> Unit, onOpen: (AuthRoute) -> Unit, onDone: () -> Unit) {
    val repo = LocalAppContainer.current.authRepository
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val firstFocus = remember { FocusRequester() }
    AppText(text = l("Entrar", "Sign in"), size = 22.sp, weight = FontWeight.Bold)
    AppTextField(value = email, onValueChange = { email = it }, placeholder = l("E-mail", "Email"), modifier = Modifier.fillMaxWidth(), focusRequester = firstFocus)
    AppTextField(value = password, onValueChange = { password = it }, placeholder = l("Palavra-passe", "Password"), modifier = Modifier.fillMaxWidth(), visualTransformation = PasswordVisualTransformation(), onImeAction = {
        if (!busy) {
            busy = true
            scope.launch {
                when (val res = repo.signIn(email, password)) {
                    AuthActionResult.Ok -> { busy = false; onDone() }
                    is AuthActionResult.Err -> { busy = false; error = res.message }
                    else -> { busy = false }
                }
            }
        }
    })
    error?.let { AppText(text = it, size = 12.sp, color = MultiFlixColors.Error) }
    WrapRow(count = 4, horizontalArrangement = Arrangement.spacedBy(10.dp)) { wrap ->
        AppButton(
            text = if (busy) l("A entrar…", "Signing in…") else l("Entrar", "Sign in"),
            onClick = {
                if (!busy) {
                    busy = true
                    scope.launch {
                        when (val res = repo.signIn(email, password)) {
                            AuthActionResult.Ok -> { busy = false; onDone() }
                            is AuthActionResult.Err -> { busy = false; error = res.message }
                            else -> { busy = false }
                        }
                    }
                }
            },
            style = ButtonStyle.PRIMARY,
            enabled = !busy,
            focusRequester = wrap.requester(0),
            onFocusedChange = { wrap.onFocusedChange(0, it) }
        )
        AppButton(
            text = l("Esqueci a senha", "Forgot password"),
            onClick = { onOpen(AuthRoute.Forgot) },
            style = ButtonStyle.SECONDARY,
            enabled = !busy,
            focusRequester = wrap.requester(1),
            onFocusedChange = { wrap.onFocusedChange(1, it) }
        )
        AppButton(
            text = l("Criar conta", "Create account"),
            onClick = { onOpen(AuthRoute.Register) },
            style = ButtonStyle.GHOST,
            enabled = !busy,
            focusRequester = wrap.requester(2),
            onFocusedChange = { wrap.onFocusedChange(2, it) }
        )
        AppButton(
            text = l("Voltar", "Back"),
            onClick = onBack,
            style = ButtonStyle.GHOST,
            enabled = !busy,
            focusRequester = wrap.requester(3),
            onFocusedChange = { wrap.onFocusedChange(3, it) }
        )
    }
    if (BuildConfig.DEV_BUILD) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AppButton(
                text = l("Entrar como Admin (dev)", "Sign in as Admin (dev)"),
                onClick = {
                    if (!busy) {
                        busy = true
                        error = null
                        scope.launch {
                            when (val res = repo.signIn(BuildConfig.DEV_ADMIN_EMAIL, BuildConfig.DEV_ADMIN_PASSWORD)) {
                                AuthActionResult.Ok -> { busy = false; onDone() }
                                is AuthActionResult.Err -> { busy = false; error = res.message }
                                else -> { busy = false }
                            }
                        }
                    }
                },
                style = ButtonStyle.SECONDARY,
                enabled = !busy
            )
            AppText(
                text = "${BuildConfig.DEV_ADMIN_EMAIL} / ${BuildConfig.DEV_ADMIN_PASSWORD}",
                size = 11.sp,
                color = MultiFlixColors.TextMuted,
                maxLines = 1
            )
        }
    }
    FocusOnEnter(firstFocus, delayMs = 150)
}

@Composable
private fun RegisterScreen(onBack: () -> Unit, onOpen: (AuthRoute) -> Unit, onDone: () -> Unit) {
    val repo = LocalAppContainer.current.authRepository
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val firstFocus = remember { FocusRequester() }
    fun submit() {
        if (busy) return
        error = null
        if (password != confirm) {
            error = l("As palavras-passe não coincidem.", "Passwords do not match.")
            return
        }
        busy = true
        scope.launch {
            when (val res = repo.signUp(email, password)) {
                AuthActionResult.Ok -> { busy = false; onDone() }
                is AuthActionResult.NeedsConfirmation -> { busy = false; onOpen(AuthRoute.Verify(res.email)) }
                is AuthActionResult.Err -> { busy = false; error = res.message }
            }
        }
    }
    AppText(text = l("Criar conta", "Create account"), size = 22.sp, weight = FontWeight.Bold)
    AppText(
        text = l("Vamos enviar um código de 8 dígitos para o seu e-mail.", "We will email you an 8-digit code."),
        size = 12.sp,
        color = MultiFlixColors.TextSecondary
    )
    AppTextField(value = email, onValueChange = { email = it }, placeholder = l("E-mail", "Email"), modifier = Modifier.fillMaxWidth(), focusRequester = firstFocus)
    AppTextField(value = password, onValueChange = { password = it }, placeholder = l("Palavra-passe (mín. 6)", "Password (min. 6)"), modifier = Modifier.fillMaxWidth(), visualTransformation = PasswordVisualTransformation())
    AppTextField(value = confirm, onValueChange = { confirm = it }, placeholder = l("Repetir palavra-passe", "Repeat password"), modifier = Modifier.fillMaxWidth(), visualTransformation = PasswordVisualTransformation(), onImeAction = { submit() })
    error?.let { AppText(text = it, size = 12.sp, color = MultiFlixColors.Error) }
    WrapRow(count = 3, horizontalArrangement = Arrangement.spacedBy(10.dp)) { wrap ->
        AppButton(
            text = if (busy) l("A criar…", "Creating…") else l("Criar conta", "Create account"),
            onClick = { submit() },
            style = ButtonStyle.PRIMARY,
            enabled = !busy,
            focusRequester = wrap.requester(0),
            onFocusedChange = { wrap.onFocusedChange(0, it) }
        )
        AppButton(
            text = l("Já tenho conta", "I have an account"),
            onClick = { onOpen(AuthRoute.Login) },
            style = ButtonStyle.SECONDARY,
            enabled = !busy,
            focusRequester = wrap.requester(1),
            onFocusedChange = { wrap.onFocusedChange(1, it) }
        )
        AppButton(
            text = l("Voltar", "Back"),
            onClick = onBack,
            style = ButtonStyle.GHOST,
            enabled = !busy,
            focusRequester = wrap.requester(2),
            onFocusedChange = { wrap.onFocusedChange(2, it) }
        )
    }
    FocusOnEnter(firstFocus, delayMs = 150)
}

@Composable
private fun VerifyScreen(email: String, onBack: () -> Unit, onDone: () -> Unit) {
    val repo = LocalAppContainer.current.authRepository
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val firstFocus = remember { FocusRequester() }
    fun submit() {
        if (busy || code.trim().length < 4) return
        busy = true
        message = null
        scope.launch {
            when (val res = repo.verifySignup(email, code)) {
                AuthActionResult.Ok -> { busy = false; onDone() }
                is AuthActionResult.Err -> { busy = false; message = res.message }
                else -> { busy = false }
            }
        }
    }
    AppText(text = l("Confirmar e-mail", "Confirm email"), size = 22.sp, weight = FontWeight.Bold)
    AppText(
        text = l("Introduza o código de 8 dígitos enviado para ", "Enter the 8-digit code sent to ") + email,
        size = 13.sp,
        color = MultiFlixColors.TextSecondary,
        lineHeight = 19.sp
    )
    AppTextField(value = code, onValueChange = { code = it.filter { ch -> ch.isDigit() }.take(10) }, placeholder = "000000", modifier = Modifier.fillMaxWidth(), focusRequester = firstFocus, onImeAction = { submit() })
    message?.let { AppText(text = it, size = 12.sp, color = MultiFlixColors.Error) }
    WrapRow(count = 3, horizontalArrangement = Arrangement.spacedBy(10.dp)) { wrap ->
        AppButton(
            text = if (busy) l("A confirmar…", "Confirming…") else l("Confirmar", "Confirm"),
            onClick = { submit() },
            style = ButtonStyle.PRIMARY,
            enabled = !busy,
            focusRequester = wrap.requester(0),
            onFocusedChange = { wrap.onFocusedChange(0, it) }
        )
        AppButton(
            text = l("Reenviar código", "Resend code"),
            onClick = {
                if (!busy) {
                    busy = true
                    scope.launch {
                        when (val res = repo.resendSignup(email)) {
                            AuthActionResult.Ok -> message = l("Código reenviado.", "Code resent.")
                            is AuthActionResult.Err -> message = res.message
                            else -> Unit
                        }
                        busy = false
                    }
                }
            },
            style = ButtonStyle.SECONDARY,
            enabled = !busy,
            focusRequester = wrap.requester(1),
            onFocusedChange = { wrap.onFocusedChange(1, it) }
        )
        AppButton(
            text = l("Voltar", "Back"),
            onClick = onBack,
            style = ButtonStyle.GHOST,
            enabled = !busy,
            focusRequester = wrap.requester(2),
            onFocusedChange = { wrap.onFocusedChange(2, it) }
        )
    }
    FocusOnEnter(firstFocus, delayMs = 150)
}

@Composable
private fun ForgotScreen(onBack: () -> Unit, onOpen: (AuthRoute) -> Unit) {
    val repo = LocalAppContainer.current.authRepository
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val firstFocus = remember { FocusRequester() }
    fun submit() {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            when (val res = repo.requestPasswordReset(email)) {
                AuthActionResult.Ok -> { busy = false; onOpen(AuthRoute.Reset(email.trim().lowercase())) }
                is AuthActionResult.Err -> { busy = false; error = res.message }
                else -> busy = false
            }
        }
    }
    AppText(text = l("Esqueci a palavra-passe", "Forgot password"), size = 22.sp, weight = FontWeight.Bold)
    AppText(
        text = l("Vamos enviar um código de 8 dígitos para o seu e-mail.", "We will send an 8-digit code to your email."),
        size = 12.sp,
        color = MultiFlixColors.TextSecondary
    )
    AppTextField(value = email, onValueChange = { email = it }, placeholder = l("E-mail", "Email"), modifier = Modifier.fillMaxWidth(), focusRequester = firstFocus, onImeAction = { submit() })
    error?.let { AppText(text = it, size = 12.sp, color = MultiFlixColors.Error) }
    WrapRow(count = 2, horizontalArrangement = Arrangement.spacedBy(10.dp)) { wrap ->
        AppButton(
            text = if (busy) l("A enviar…", "Sending…") else l("Enviar código", "Send code"),
            onClick = { submit() },
            style = ButtonStyle.PRIMARY,
            enabled = !busy,
            focusRequester = wrap.requester(0),
            onFocusedChange = { wrap.onFocusedChange(0, it) }
        )
        AppButton(
            text = l("Voltar", "Back"),
            onClick = onBack,
            style = ButtonStyle.SECONDARY,
            enabled = !busy,
            focusRequester = wrap.requester(1),
            onFocusedChange = { wrap.onFocusedChange(1, it) }
        )
    }
    FocusOnEnter(firstFocus, delayMs = 150)
}

@Composable
private fun ResetScreen(email: String, onBack: () -> Unit, onDone: () -> Unit) {
    val repo = LocalAppContainer.current.authRepository
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val firstFocus = remember { FocusRequester() }
    fun submit() {
        if (busy) return
        message = null
        if (password != confirm) {
            message = l("As palavras-passe não coincidem.", "Passwords do not match.")
            return
        }
        busy = true
        scope.launch {
            when (val res = repo.resetPassword(email, code, password)) {
                AuthActionResult.Ok -> { busy = false; onDone() }
                is AuthActionResult.Err -> { busy = false; message = res.message }
                else -> { busy = false }
            }
        }
    }
    AppText(text = l("Nova palavra-passe", "New password"), size = 22.sp, weight = FontWeight.Bold)
    AppText(
        text = l("Introduza o código enviado para ", "Enter the code sent to ") + email,
        size = 13.sp,
        color = MultiFlixColors.TextSecondary
    )
    AppTextField(value = code, onValueChange = { code = it.filter { ch -> ch.isDigit() }.take(10) }, placeholder = l("Código de 8 dígitos", "8-digit code"), modifier = Modifier.fillMaxWidth(), focusRequester = firstFocus)
    AppTextField(value = password, onValueChange = { password = it }, placeholder = l("Nova palavra-passe (mín. 6)", "New password (min. 6)"), modifier = Modifier.fillMaxWidth(), visualTransformation = PasswordVisualTransformation())
    AppTextField(value = confirm, onValueChange = { confirm = it }, placeholder = l("Repetir palavra-passe", "Repeat password"), modifier = Modifier.fillMaxWidth(), visualTransformation = PasswordVisualTransformation(), onImeAction = { submit() })
    message?.let { AppText(text = it, size = 12.sp, color = MultiFlixColors.Error) }
    WrapRow(count = 2, horizontalArrangement = Arrangement.spacedBy(10.dp)) { wrap ->
        AppButton(
            text = if (busy) l("A guardar…", "Saving…") else l("Guardar", "Save"),
            onClick = { submit() },
            style = ButtonStyle.PRIMARY,
            enabled = !busy,
            focusRequester = wrap.requester(0),
            onFocusedChange = { wrap.onFocusedChange(0, it) }
        )
        AppButton(
            text = l("Voltar", "Back"),
            onClick = onBack,
            style = ButtonStyle.GHOST,
            enabled = !busy,
            focusRequester = wrap.requester(1),
            onFocusedChange = { wrap.onFocusedChange(1, it) }
        )
    }
    FocusOnEnter(firstFocus, delayMs = 150)
}
