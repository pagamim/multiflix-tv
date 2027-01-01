package com.application.multiflix.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.CircularProgressIndicator
import com.application.multiflix.BuildConfig
import com.application.multiflix.core.auth.AuthState
import com.application.multiflix.core.auth.AuthTime
import com.application.multiflix.core.auth.EntitlementSnapshot
import com.application.multiflix.core.auth.PlanDto
import com.application.multiflix.core.support.SupportKind
import com.application.multiflix.domain.model.HomeRowConfig
import com.application.multiflix.domain.model.SourceConfig
import com.application.multiflix.i18n.AppLanguage
import com.application.multiflix.i18n.l
import com.application.multiflix.i18n.localizeHealthMessage
import com.application.multiflix.i18n.localizeLastStatus
import com.application.multiflix.ui.LocalAppContainer
import com.application.multiflix.ui.appViewModel
import com.application.multiflix.ui.components.AppButton
import com.application.multiflix.ui.components.AppChip
import com.application.multiflix.ui.components.AppDialog
import com.application.multiflix.ui.components.AppIconButton
import com.application.multiflix.ui.components.AppText
import com.application.multiflix.ui.components.AppTextArea
import com.application.multiflix.ui.components.AppTextField
import com.application.multiflix.ui.components.ButtonStyle
import com.application.multiflix.ui.components.FocusOnEnter
import com.application.multiflix.ui.components.FocusRevealColumn
import com.application.multiflix.ui.components.HealthBadge
import com.application.multiflix.ui.components.rememberHorizontalFocusWrap
import com.application.multiflix.ui.components.SmallBadge
import com.application.multiflix.ui.components.SnackbarMessage
import com.application.multiflix.ui.theme.MultiFlixColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.application.multiflix.update.UpdateState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import com.application.multiflix.ui.homeRowDisplayTitle

private sealed interface SettingsDialog {
    data object Profiles : SettingsDialog
    data object AddProfile : SettingsDialog
    data class EditPrimary(val current: String) : SettingsDialog
    data object AddAlternate : SettingsDialog
    data object RemoteUrl : SettingsDialog
    data object Import : SettingsDialog
    data object RenewSubscription : SettingsDialog
    data object Support : SettingsDialog
    data object Feedback : SettingsDialog
}

private const val ADVANCED_PASSWORD = "flixadmin"

@Composable
fun SettingsScreen() {
    val vm: SettingsViewModel = appViewModel { SettingsViewModel(it) }
    val container = LocalAppContainer.current
    val state by vm.uiState.collectAsState()
    val action by vm.actionState.collectAsState()
    val updateState by container.appUpdater.state.collectAsState()
    val language by container.preferences.appLanguage.collectAsState(initial = AppLanguage.PT)
    val authState by container.authRepository.state.collectAsState()
    val plans by produceState<List<PlanDto>>(initialValue = emptyList()) {
        value = container.authRepository.loadPlans()
    }
    var dialog by remember { mutableStateOf<SettingsDialog?>(null) }
    var advancedUnlocked by rememberSaveable { mutableStateOf(false) }
    var showPassword by remember { mutableStateOf(false) }
    val testFocus = remember { FocusRequester() }
    val languageFocus = remember { FocusRequester() }
    val advancedFocus = remember { FocusRequester() }
    FocusOnEnter(
        focusRequester = if (advancedUnlocked) testFocus else languageFocus,
        enabled = dialog == null && !showPassword,
        delayMs = 200
    )

    BackHandler(enabled = advancedUnlocked && dialog == null && !showPassword) {
        advancedUnlocked = false
    }

    if (advancedUnlocked) {
        AdvancedSettingsScreen(
            state = state,
            isTesting = action.isTesting,
            message = action.message,
            onDismissMessage = vm::clearMessage,
            testFocus = testFocus,
            onBack = { advancedUnlocked = false },
            onTest = vm::testActiveSource,
            onProfiles = { dialog = SettingsDialog.Profiles },
            onAddProfile = { dialog = SettingsDialog.AddProfile },
            onEditPrimary = { state.activeProfile?.let { dialog = SettingsDialog.EditPrimary(it.baseUrl) } },
            onAddAlternate = { dialog = SettingsDialog.AddAlternate },
            onRemoveAlternate = vm::removeAlternate,
            onMoveAlternate = vm::moveAlternate,
            onPromote = vm::promoteAlternate,
            onRemoteEdit = { dialog = SettingsDialog.RemoteUrl },
            onRemoteRefresh = vm::refreshRemote,
            onRemoteRemove = { vm.setRemoteUrl("") },
            onExport = vm::exportJson,
            onImport = { dialog = SettingsDialog.Import },
            onRevert = vm::revertToPrevious,
            onToggleRow = vm::toggleHomeRow,
            onMoveRow = vm::moveHomeRow,
            onResetRows = vm::resetHomeRows
        )
    } else {
        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = rememberLazyListState(),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 42.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "header") {
                    Column {
                        AppText(text = l("Configurações", "Settings"), size = 24.sp, weight = FontWeight.Bold, maxLines = 1)
                        AppText(
                            text = l(
                                "Subscrição, idioma, atualizações, suporte, configurações avançadas e sobre",
                                "Subscription, language, updates, support, advanced settings and about"
                            ),
                            size = 12.sp,
                            color = MultiFlixColors.TextSecondary,
                            maxLines = 1
                        )
                    }
                }
                item(key = "subscription") {
                    SubscriptionCard(
                        authState = authState,
                        plans = plans,
                        onRenew = { dialog = SettingsDialog.RenewSubscription },
                        onRefresh = container.authRepository::refreshEntitlement
                    )
                }
                item(key = "language") {
                    LanguageCard(
                        language = language,
                        onSelect = vm::setLanguage,
                        focusRequester = languageFocus
                    )
                }
                item(key = "update") {
                    UpdateCard(
                        state = updateState,
                        currentVersionName = BuildConfig.VERSION_NAME,
                        currentVersionCode = BuildConfig.VERSION_CODE,
                        onCheck = container.appUpdater::checkForUpdate,
                        onInstall = container.appUpdater::downloadAndInstall
                    )
                }
                item(key = "support") {
                    SupportCard(
                        onSupport = { dialog = SettingsDialog.Support },
                        onFeedback = { dialog = SettingsDialog.Feedback }
                    )
                }
                item(key = "advanced") {
                    AdvancedSettingsCard(
                        focusRequester = advancedFocus,
                        onOpen = { showPassword = true }
                    )
                }
                item(key = "about") {
                    AboutCard()
                }
            }
            SnackbarMessage(
                message = action.message,
                onDismiss = vm::clearMessage,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 22.dp)
            )
        }
    }

    if (showPassword) {
        PasswordDialog(
            onUnlock = {
                showPassword = false
                advancedUnlocked = true
            },
            onDismiss = { showPassword = false }
        )
    }

    when (val current = dialog) {
        SettingsDialog.Profiles -> ProfilesDialog(
            state = state,
            onActivate = vm::activateProfile,
            onDelete = vm::deleteProfile,
            onAdd = { dialog = SettingsDialog.AddProfile },
            onDismiss = { dialog = null }
        )
        SettingsDialog.AddProfile -> AddProfileDialog(
            onConfirm = vm::addProfile,
            onDismiss = { dialog = null }
        )
        is SettingsDialog.EditPrimary -> InputDialog(
            title = l("URL principal", "Primary URL"),
            label = l("Endereço HTTPS da fonte principal", "HTTPS address of the primary source"),
            initialValue = current.current,
            placeholder = "https://...",
            confirmLabel = l("Salvar URL", "Save URL"),
            onConfirm = vm::setPrimaryUrl,
            onDismiss = { dialog = null }
        )
        SettingsDialog.AddAlternate -> InputDialog(
            title = l("Adicionar URL alternativa", "Add alternate URL"),
            label = l("Endereço HTTPS alternativo", "Alternate HTTPS address"),
            initialValue = "",
            placeholder = l("https://alternativo.exemplo/", "https://alternate.example/"),
            confirmLabel = l("Adicionar", "Add"),
            onConfirm = vm::addAlternate,
            onDismiss = { dialog = null }
        )
        SettingsDialog.RemoteUrl -> InputDialog(
            title = l("Configuração remota", "Remote configuration"),
            label = l("URL HTTPS do manifesto JSON", "HTTPS URL of the JSON manifest"),
            initialValue = state.remote.url,
            placeholder = l("https://exemplo.com/multiflix-config.json", "https://example.com/multiflix-config.json"),
            confirmLabel = l("Salvar URL", "Save URL"),
            onConfirm = vm::setRemoteUrl,
            onDismiss = { dialog = null }
        )
        SettingsDialog.Import -> InputDialog(
            title = l("Importar configuração", "Import configuration"),
            label = l(
                "Cole o JSON exportado pelo app. A configuração atual será guardada para reversão.",
                "Paste the JSON exported by the app. The current configuration is saved for revert."
            ),
            initialValue = "",
            placeholder = "{ \"configVersion\": 1, \"activeSource\": \"principal\", \"sources\": [ ... ] }",
            confirmLabel = l("Importar", "Import"),
            onConfirm = vm::importJson,
            onDismiss = { dialog = null },
            multiline = true
        )
        SettingsDialog.RenewSubscription -> RenewSubscriptionDialog(
            plans = plans,
            onRefresh = container.authRepository::refreshEntitlement,
            onPay = {
                dialog = null
                container.openPaymentFlow()
            },
            onDismiss = { dialog = null }
        )
        SettingsDialog.Support -> SupportFormDialog(
            kind = SupportKind.SUPPORT,
            onSend = { message, email, onResult ->
                vm.submitSupport(SupportKind.SUPPORT, message, email, onResult)
            },
            onDismiss = { dialog = null }
        )
        SettingsDialog.Feedback -> SupportFormDialog(
            kind = SupportKind.FEEDBACK,
            onSend = { message, _, onResult ->
                vm.submitSupport(SupportKind.FEEDBACK, message, null, onResult)
            },
            onDismiss = { dialog = null }
        )
        null -> Unit
    }

    if (action.exportedJson != null) {
        ExportDialog(
            action = action,
            onSaveFile = vm::saveExportToFile,
            onDismiss = vm::clearExport
        )
    }
}

@Composable
private fun SubscriptionCard(
    authState: AuthState,
    plans: List<PlanDto>,
    onRenew: () -> Unit,
    onRefresh: () -> Unit
) {
    val ready = authState as? AuthState.Ready
    val e = ready?.entitlement
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
    val focusWrap = rememberHorizontalFocusWrap()
    SectionCard {
        AppText(
            text = l("Subscrição", "Subscription"),
            size = 15.sp,
            weight = FontWeight.Bold,
            maxLines = 1
        )
        if (ready?.loggedIn == true) {
            AppText(
                text = ready.email ?: "",
                size = 12.sp,
                color = MultiFlixColors.TextMuted,
                maxLines = 1
            )
        }
        if (e == null) {
            AppText(
                text = l("Estado da subscrição indisponível.", "Subscription status unavailable."),
                size = 12.sp,
                color = MultiFlixColors.TextSecondary
            )
        } else {
            SubscriptionStatus(e, fmt)
        }
        if (plans.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                plans.forEach { plan ->
                    AppText(
                        text = planSummary(plan),
                        size = 12.sp,
                        color = MultiFlixColors.TextSecondary,
                        lineHeight = 17.sp
                    )
                }
            }
        }
        AppText(
            text = l(
                "Pagamento com cartão ou cripto disponível na versão de desenvolvimento (fase de teste).",
                "Card or crypto payment available in the development build (test phase)."
            ),
            size = 12.sp,
            color = MultiFlixColors.Success,
            lineHeight = 17.sp
        )
        Row(
            modifier = Modifier.then(focusWrap.wrapModifier(2)),
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            AppButton(
                text = l("Renovar subscrição", "Renew subscription"),
                onClick = onRenew,
                style = ButtonStyle.PRIMARY,
                focusRequester = focusWrap.requester(0),
                onFocusedChange = { focusWrap.onFocusedChange(0, it) }
            )
            AppButton(
                text = l("Atualizar estado", "Refresh status"),
                onClick = onRefresh,
                style = ButtonStyle.SECONDARY,
                focusRequester = focusWrap.requester(1),
                onFocusedChange = { focusWrap.onFocusedChange(1, it) }
            )
        }
    }
}

@Composable
private fun SubscriptionStatus(e: EntitlementSnapshot, fmt: SimpleDateFormat) {
    when {
        e.isAdmin -> AppText(
            text = l("Administrador — acesso total", "Admin — full access"),
            size = 13.sp,
            color = MultiFlixColors.Accent,
            weight = FontWeight.SemiBold
        )
        e.subscriptionActive -> {
            AppText(
                text = l("Subscrição ativa", "Active subscription") +
                    (e.planCode?.let { " · $it" } ?: ""),
                size = 13.sp,
                color = MultiFlixColors.Success,
                weight = FontWeight.SemiBold
            )
            e.subscriptionExpiresAtMs?.let { ms ->
                AppText(
                    text = l("Termina em ", "Ends on ") + fmt.format(Date(ms)),
                    size = 11.sp,
                    color = MultiFlixColors.TextMuted
                )
            }
        }
        e.remainingTrialSeconds > 0L -> {
            AppText(
                text = l("Período grátis: ", "Free trial: ") +
                    AuthTime.formatRemaining(e.remainingTrialSeconds) +
                    l(" restantes", " left"),
                size = 13.sp,
                color = MultiFlixColors.AccentWarm,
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
        else -> AppText(
            text = l("Período grátis terminado", "Free trial ended"),
            size = 13.sp,
            color = MultiFlixColors.Warning,
            weight = FontWeight.SemiBold
        )
    }
}

private fun planSummary(plan: PlanDto): String {
    val name = plan.name.ifBlank { plan.code }
    val price = when {
        plan.priceBrlCents != null && plan.priceBrlCents > 0 ->
            "R$ " + String.format(Locale.US, "%.2f", plan.priceBrlCents / 100.0).replace('.', ',')
        plan.priceEurCents != null && plan.priceEurCents > 0 ->
            String.format(Locale.US, "€ %.2f", plan.priceEurCents / 100.0)
        else -> l("Grátis (dev)", "Free (dev)")
    }
    return "$name · ${plan.durationDays} ${l("dias", "days")} · $price"
}

@Composable
private fun RenewSubscriptionDialog(
    plans: List<PlanDto>,
    onRefresh: () -> Unit,
    onPay: () -> Unit,
    onDismiss: () -> Unit
) {
    val focusWrap = rememberHorizontalFocusWrap()
    AppDialog(
        title = l("Renovar subscrição", "Renew subscription"),
        onDismiss = onDismiss
    ) {
        AppText(
            text = l(
                "Escolha um plano e pague com cartão ou cripto (fase de teste, valores reais pequenos).",
                "Choose a plan and pay by card or crypto (test phase, small real amounts)."
            ),
            size = 12.sp,
            color = MultiFlixColors.TextSecondary,
            lineHeight = 17.sp
        )
        if (plans.isEmpty()) {
            AppText(
                text = l("Nenhum plano disponível neste momento.", "No plans available right now."),
                size = 12.sp,
                color = MultiFlixColors.TextMuted
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                plans.forEach { plan ->
                    AppText(
                        text = planSummary(plan),
                        size = 12.sp,
                        color = MultiFlixColors.TextSecondary,
                        lineHeight = 17.sp
                    )
                }
            }
        }
        Row(
            modifier = Modifier.then(focusWrap.wrapModifier(3)),
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            AppButton(
                text = l("Pagar agora", "Pay now"),
                onClick = onPay,
                style = ButtonStyle.PRIMARY,
                enabled = plans.isNotEmpty(),
                focusRequester = focusWrap.requester(0),
                onFocusedChange = { focusWrap.onFocusedChange(0, it) }
            )
            AppButton(
                text = l("Atualizar estado", "Refresh status"),
                onClick = onRefresh,
                style = ButtonStyle.SECONDARY,
                focusRequester = focusWrap.requester(1),
                onFocusedChange = { focusWrap.onFocusedChange(1, it) }
            )
            AppButton(
                text = l("Fechar", "Close"),
                onClick = onDismiss,
                style = ButtonStyle.GHOST,
                focusRequester = focusWrap.requester(2),
                onFocusedChange = { focusWrap.onFocusedChange(2, it) }
            )
        }
    }
}

@Composable
private fun LanguageCard(
    language: AppLanguage,
    onSelect: (AppLanguage) -> Unit,
    focusRequester: FocusRequester
) {
    val focusWrap = rememberHorizontalFocusWrap()
    SectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                AppText(
                    text = l("Idioma", "Language"),
                    size = 15.sp,
                    weight = FontWeight.Bold,
                    maxLines = 1
                )
                AppText(
                    text = l(
                        "Escolha o idioma do app. Mais idiomas estarão disponíveis em breve.",
                        "Choose the app language. More languages will be available soon."
                    ),
                    size = 12.sp,
                    color = MultiFlixColors.TextSecondary,
                    lineHeight = 17.sp
                )
            }
        }
        Row(
            modifier = Modifier.then(focusWrap.wrapModifier(AppLanguage.entries.size)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            AppLanguage.entries.forEachIndexed { index, option ->
                AppChip(
                    text = option.label,
                    selected = language == option,
                    onClick = { onSelect(option) },
                    focusRequester = focusWrap.requester(index, if (index == 0) focusRequester else null),
                    onFocusedChange = { focusWrap.onFocusedChange(index, it) }
                )
            }
        }
    }
}

@Composable
private fun SupportCard(
    onSupport: () -> Unit,
    onFeedback: () -> Unit
) {
    val focusWrap = rememberHorizontalFocusWrap()
    SectionCard {
        AppText(
            text = l("Suporte", "Support"),
            size = 15.sp,
            weight = FontWeight.Bold,
            maxLines = 1
        )
        AppText(
            text = l(
                "Peça ajuda ou envie a sua opinião para a equipa MultiFlix.",
                "Ask for help or send your feedback to the MultiFlix team."
            ),
            size = 12.sp,
            color = MultiFlixColors.TextSecondary,
            lineHeight = 17.sp
        )
        Row(
            modifier = Modifier.then(focusWrap.wrapModifier(2)),
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            AppButton(
                text = l("Pedir suporte", "Request support"),
                onClick = onSupport,
                style = ButtonStyle.PRIMARY,
                focusRequester = focusWrap.requester(0),
                onFocusedChange = { focusWrap.onFocusedChange(0, it) }
            )
            AppButton(
                text = l("Enviar feedback", "Send feedback"),
                onClick = onFeedback,
                style = ButtonStyle.SECONDARY,
                focusRequester = focusWrap.requester(1),
                onFocusedChange = { focusWrap.onFocusedChange(1, it) }
            )
        }
    }
}

@Composable
private fun AdvancedSettingsCard(
    focusRequester: FocusRequester,
    onOpen: () -> Unit
) {
    SectionCard {
        AppText(
            text = l("Configurações avançadas", "Advanced settings"),
            size = 15.sp,
            weight = FontWeight.Bold,
            maxLines = 1
        )
        AppText(
            text = l(
                "Endereços da fonte, perfis, configuração remota, importar/exportar, reprodução e linhas da tela inicial. Requer senha.",
                "Source addresses, profiles, remote configuration, import/export, playback and home rows. Password required."
            ),
            size = 12.sp,
            color = MultiFlixColors.TextSecondary,
            lineHeight = 17.sp
        )
        Row {
            AppButton(
                text = l("Abrir configurações avançadas", "Open advanced settings"),
                onClick = onOpen,
                icon = Icons.Filled.Lock,
                style = ButtonStyle.SECONDARY,
                focusRequester = focusRequester
            )
        }
    }
}

@Composable
private fun PasswordDialog(
    onUnlock: () -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val fieldFocus = remember { FocusRequester() }
    val focusWrap = rememberHorizontalFocusWrap()
    AppDialog(title = l("Configurações avançadas", "Advanced settings"), onDismiss = onDismiss) {
        AppText(
            text = l(
                "Digite a senha para abrir as configurações avançadas.",
                "Enter the password to open advanced settings."
            ),
            size = 12.sp,
            color = MultiFlixColors.TextSecondary,
            lineHeight = 17.sp
        )
        AppTextField(
            value = text,
            onValueChange = {
                text = it
                error = null
            },
            placeholder = l("Senha", "Password"),
            focusRequester = fieldFocus,
            visualTransformation = PasswordVisualTransformation()
        )
        if (error != null) {
            AppText(text = error.orEmpty(), size = 12.sp, color = MultiFlixColors.Error, maxLines = 2)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(focusWrap.wrapModifier(2)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.End)
        ) {
            AppButton(
                text = l("Cancelar", "Cancel"),
                onClick = onDismiss,
                style = ButtonStyle.SECONDARY,
                focusRequester = focusWrap.requester(0),
                onFocusedChange = { focusWrap.onFocusedChange(0, it) }
            )
            AppButton(
                text = l("Entrar", "Unlock"),
                onClick = {
                    if (text.trim() == ADVANCED_PASSWORD) onUnlock()
                    else error = l("Senha incorreta.", "Wrong password.")
                },
                style = ButtonStyle.PRIMARY,
                enabled = text.isNotBlank(),
                focusRequester = focusWrap.requester(1),
                onFocusedChange = { focusWrap.onFocusedChange(1, it) }
            )
        }
        FocusOnEnter(fieldFocus, delayMs = 240)
    }
}

@Composable
private fun AdvancedSettingsScreen(
    state: SettingsUiState,
    isTesting: Boolean,
    message: String?,
    onDismissMessage: () -> Unit,
    testFocus: FocusRequester,
    onBack: () -> Unit,
    onTest: () -> Unit,
    onProfiles: () -> Unit,
    onAddProfile: () -> Unit,
    onEditPrimary: () -> Unit,
    onAddAlternate: () -> Unit,
    onRemoveAlternate: (String) -> Unit,
    onMoveAlternate: (String, Int) -> Unit,
    onPromote: (String) -> Unit,
    onRemoteEdit: () -> Unit,
    onRemoteRefresh: () -> Unit,
    onRemoteRemove: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onRevert: () -> Unit,
    onToggleRow: (String) -> Unit,
    onMoveRow: (String, Int) -> Unit,
    onResetRows: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = rememberLazyListState(),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 42.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "header") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppChip(text = l("‹ Voltar", "‹ Back"), onClick = onBack)
                    Column {
                        AppText(
                            text = l("Configurações avançadas", "Advanced settings"),
                            size = 24.sp,
                            weight = FontWeight.Bold,
                            maxLines = 1
                        )
                        AppText(
                            text = l(
                                "Fonte, perfis, reprodução e linhas da tela inicial",
                                "Source, profiles, playback and home rows"
                            ),
                            size = 12.sp,
                            color = MultiFlixColors.TextSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
            item(key = "source") {
                SourceStatusCard(
                    state = state,
                    isTesting = isTesting,
                    testFocus = testFocus,
                    onTest = onTest,
                    onProfiles = onProfiles,
                    onAddProfile = onAddProfile
                )
            }
            item(key = "urls-title") {
                SectionTitle(
                    title = l("Endereços da fonte", "Source addresses"),
                    subtitle = l(
                        "HTTPS obrigatório. Itens salvos usam caminhos relativos; trocar o domínio não perde a lista.",
                        "HTTPS required. Saved items use relative paths; changing the domain keeps the list."
                    )
                )
            }
            item(key = "urls") {
                UrlCard(
                    state = state,
                    onEditPrimary = onEditPrimary,
                    onAddAlternate = onAddAlternate,
                    onRemoveAlternate = onRemoveAlternate,
                    onMoveAlternate = onMoveAlternate,
                    onPromote = onPromote
                )
            }
            item(key = "remote") {
                RemoteCard(
                    state = state,
                    onEdit = onRemoteEdit,
                    onRefresh = onRemoteRefresh,
                    onRemove = onRemoteRemove
                )
            }
            item(key = "transfer") {
                TransferCard(
                    hasPrevious = state.hasPrevious,
                    onExport = onExport,
                    onImport = onImport,
                    onRevert = onRevert
                )
            }
            item(key = "playback") {
                PlaybackInfoCard()
            }
            item(key = "home-header") {
                HomeRowsHeader(onReset = onResetRows)
            }
            itemsIndexed(state.homeRows, key = { _, row -> row.id }) { index, row ->
                HomeRowSetting(
                    index = index,
                    count = state.homeRows.size,
                    row = row,
                    onToggle = { onToggleRow(row.id) },
                    onMoveUp = { onMoveRow(row.id, -1) },
                    onMoveDown = { onMoveRow(row.id, 1) }
                )
            }
        }
        SnackbarMessage(
            message = message,
            onDismiss = onDismissMessage,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 22.dp)
        )
    }
}

@Composable
private fun SectionCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    FocusRevealColumn(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MultiFlixColors.Surface)
            .border(1.dp, MultiFlixColors.Outline.copy(alpha = 0.65f), shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

@Composable
private fun SectionTitle(title: String, subtitle: String? = null) {
    Column(
        modifier = Modifier.padding(top = 6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(18.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MultiFlixColors.Accent)
            )
            AppText(text = title, size = 17.sp, weight = FontWeight.Bold, maxLines = 1)
        }
        if (subtitle != null) {
            AppText(
                text = subtitle,
                size = 12.sp,
                color = MultiFlixColors.TextSecondary,
                lineHeight = 17.sp,
                modifier = Modifier.padding(start = 12.dp)
            )
        }
    }
}

@Composable
private fun SourceStatusCard(
    state: SettingsUiState,
    isTesting: Boolean,
    testFocus: FocusRequester,
    onTest: () -> Unit,
    onProfiles: () -> Unit,
    onAddProfile: () -> Unit
) {
    val profile = state.activeProfile
    val primaryHealth = profile?.let { state.health[it.baseUrl] }
    val focusWrap = rememberHorizontalFocusWrap()
    SectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppText(text = l("Fonte ativa", "Active source"), size = 12.sp, weight = FontWeight.SemiBold, color = MultiFlixColors.TextMuted, maxLines = 1)
                    HealthBadge(primaryHealth)
                }
                AppText(
                    text = profile?.name?.let(::profileDisplayName) ?: l("Nenhum perfil ativo", "No active profile"),
                    size = 20.sp,
                    weight = FontWeight.Bold,
                    maxLines = 1
                )
                AppText(
                    text = profile?.baseUrl ?: "—",
                    size = 12.sp,
                    color = MultiFlixColors.TextSecondary,
                    maxLines = 1
                )
                if (!profile?.lastSuccessfulCheck.isNullOrBlank()) {
                    AppText(
                        text = l("Último teste OK: ${formatIso(profile?.lastSuccessfulCheck)}", "Last OK check: ${formatIso(profile?.lastSuccessfulCheck)}"),
                        size = 11.sp,
                        color = MultiFlixColors.TextMuted,
                        maxLines = 1
                    )
                }
            }
        }
        if (profile?.lastKnownStatus != null && primaryHealth?.ok != true) {
            AppText(
                text = l("Último estado: ${localizeLastStatus(profile.lastKnownStatus)}", "Last status: ${localizeLastStatus(profile.lastKnownStatus)}"),
                size = 11.sp,
                color = MultiFlixColors.TextMuted,
                maxLines = 2,
                lineHeight = 15.sp
            )
        }
        Row(
            modifier = Modifier.then(focusWrap.wrapModifier(3)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            AppButton(
                text = if (isTesting) l("Testando…", "Testing…") else l("Testar fonte", "Test source"),
                onClick = onTest,
                icon = Icons.Filled.Refresh,
                style = ButtonStyle.PRIMARY,
                enabled = !isTesting && profile != null,
                focusRequester = focusWrap.requester(0, testFocus),
                onFocusedChange = { focusWrap.onFocusedChange(0, it) }
            )
            AppButton(
                text = l("Trocar perfil", "Switch profile"),
                onClick = onProfiles,
                style = ButtonStyle.SECONDARY,
                focusRequester = focusWrap.requester(1),
                onFocusedChange = { focusWrap.onFocusedChange(1, it) }
            )
            AppButton(
                text = l("Adicionar perfil", "Add profile"),
                onClick = onAddProfile,
                icon = Icons.Filled.Add,
                style = ButtonStyle.SECONDARY,
                focusRequester = focusWrap.requester(2),
                onFocusedChange = { focusWrap.onFocusedChange(2, it) }
            )
            if (isTesting) {
                CircularProgressIndicator(
                    color = MultiFlixColors.Accent,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        AppText(
            text = l("Testar fonte verifica a URL principal e as alternativas, uma por vez, e mostra o estado de cada uma.", "Test source checks the main URL and the alternates, one at a time, and shows the status of each."),
            size = 11.sp,
            color = MultiFlixColors.TextMuted,
            lineHeight = 15.sp
        )
    }
}

@Composable
private fun UrlCard(
    state: SettingsUiState,
    onEditPrimary: () -> Unit,
    onAddAlternate: () -> Unit,
    onRemoveAlternate: (String) -> Unit,
    onMoveAlternate: (String, Int) -> Unit,
    onPromote: (String) -> Unit
) {
    val profile: SourceConfig? = state.activeProfile
    SectionCard {
        if (profile == null) {
            AppText(text = l("Nenhum perfil ativo. Escolha ou adicione um perfil acima.", "No active profile. Choose or add a profile above."), size = 13.sp, color = MultiFlixColors.TextSecondary)
            return@SectionCard
        }
        val primaryHealth = state.health[profile.baseUrl]
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SmallBadge(text = l("Principal", "Main"))
                AppText(
                    text = profile.baseUrl,
                    size = 13.sp,
                    weight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                HealthBadge(primaryHealth)
            }
            if (primaryHealth != null) {
                AppText(
                    text = "${localizeHealthMessage(primaryHealth.message)} (${primaryHealth.elapsedMs} ms)",
                    size = 11.sp,
                    color = MultiFlixColors.TextMuted,
                    maxLines = 2,
                    lineHeight = 15.sp
                )
            }
            Row(modifier = Modifier.padding(top = 2.dp)) {
                AppButton(
                    text = l("Editar URL principal", "Edit main URL"),
                    onClick = onEditPrimary,
                    style = ButtonStyle.SECONDARY
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(MultiFlixColors.Outline.copy(alpha = 0.5f))
        )
        AppText(
            text = l("URLs alternativas (${profile.alternateBaseUrls.size})", "Alternate URLs (${profile.alternateBaseUrls.size})"),
            size = 13.sp,
            weight = FontWeight.SemiBold,
            color = MultiFlixColors.TextSecondary,
            maxLines = 1
        )
        if (profile.alternateBaseUrls.isEmpty()) {
            AppText(
                text = l("Nenhuma URL alternativa. Adicione domínios de reserva para trocar rápido quando o principal mudar.", "No alternate URLs. Add backup domains to switch quickly when the main one changes."),
                size = 12.sp,
                color = MultiFlixColors.TextMuted,
                lineHeight = 17.sp
            )
        } else {
            profile.alternateBaseUrls.forEachIndexed { index, url ->
                val health = state.health[url]
                val rowWrap = rememberHorizontalFocusWrap()
                val upEnabled = index > 0
                val downEnabled = index < profile.alternateBaseUrls.lastIndex
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(rowWrap.wrapModifier(4) { idx ->
                            when (idx) {
                                0 -> upEnabled
                                1 -> downEnabled
                                else -> true
                            }
                        })
                        .clip(RoundedCornerShape(10.dp))
                        .background(MultiFlixColors.BackgroundElevated)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        AppText(text = url, size = 13.sp, weight = FontWeight.Medium, maxLines = 1)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            HealthBadge(health)
                            if (health != null) {
                                AppText(text = "${health.elapsedMs} ms", size = 10.sp, color = MultiFlixColors.TextMuted, maxLines = 1)
                            }
                        }
                        if (health != null) {
                            AppText(text = localizeHealthMessage(health.message), size = 11.sp, color = MultiFlixColors.TextMuted, maxLines = 2, lineHeight = 15.sp)
                        }
                    }
                    AppIconButton(
                        icon = Icons.Filled.KeyboardArrowUp,
                        contentDescription = l("Mover para cima", "Move up"),
                        onClick = { onMoveAlternate(url, -1) },
                        enabled = upEnabled,
                        size = 36.dp,
                        focusRequester = rowWrap.requester(0),
                        onFocusedChange = { rowWrap.onFocusedChange(0, it) }
                    )
                    AppIconButton(
                        icon = Icons.Filled.KeyboardArrowDown,
                        contentDescription = l("Mover para baixo", "Move down"),
                        onClick = { onMoveAlternate(url, 1) },
                        enabled = downEnabled,
                        size = 36.dp,
                        focusRequester = rowWrap.requester(1),
                        onFocusedChange = { rowWrap.onFocusedChange(1, it) }
                    )
                    AppIconButton(
                        icon = Icons.Filled.Star,
                        contentDescription = l("Promover a URL principal", "Promote to main URL"),
                        onClick = { onPromote(url) },
                        style = ButtonStyle.SECONDARY,
                        size = 36.dp,
                        focusRequester = rowWrap.requester(2),
                        onFocusedChange = { rowWrap.onFocusedChange(2, it) }
                    )
                    AppIconButton(
                        icon = Icons.Filled.Delete,
                        contentDescription = l("Remover URL alternativa", "Remove alternate URL"),
                        onClick = { onRemoveAlternate(url) },
                        style = ButtonStyle.DANGER,
                        size = 36.dp,
                        focusRequester = rowWrap.requester(3),
                        onFocusedChange = { rowWrap.onFocusedChange(3, it) }
                    )
                }
            }
        }
        Row {
            AppButton(
                text = l("Adicionar URL alternativa", "Add alternate URL"),
                onClick = onAddAlternate,
                icon = Icons.Filled.Add,
                style = ButtonStyle.SECONDARY
            )
        }
    }
}

@Composable
private fun RemoteCard(
    state: SettingsUiState,
    onEdit: () -> Unit,
    onRefresh: () -> Unit,
    onRemove: () -> Unit
) {
    val remote = state.remote
    val focusWrap = rememberHorizontalFocusWrap()
    SectionCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AppText(
                text = l("Configuração remota (opcional)", "Remote configuration (optional)"),
                size = 15.sp,
                weight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
                maxLines = 1
            )
            AppText(
                text = if (remote.url.isBlank()) l("Sem URL", "No URL") else l("Ativa", "Active"),
                size = 11.sp,
                weight = FontWeight.SemiBold,
                color = if (remote.url.isBlank()) MultiFlixColors.TextMuted else MultiFlixColors.Success,
                maxLines = 1
            )
        }
        AppText(
            text = if (remote.url.isBlank()) l("Nenhuma URL de manifesto configurada.", "No manifest URL configured.") else remote.url,
            size = 13.sp,
            color = if (remote.url.isBlank()) MultiFlixColors.TextMuted else MultiFlixColors.TextPrimary,
            lineHeight = 18.sp
        )
        if (!remote.lastFetch.isNullOrBlank()) {
            AppText(
                text = l("Última atualização: ${formatIso(remote.lastFetch)}", "Last update: ${formatIso(remote.lastFetch)}"),
                size = 11.sp,
                color = MultiFlixColors.TextMuted,
                maxLines = 1
            )
        }
        if (!remote.lastError.isNullOrBlank()) {
            AppText(
                text = l("Último erro: ${remote.lastError}", "Last error: ${remote.lastError}"),
                size = 11.sp,
                color = MultiFlixColors.Error,
                lineHeight = 15.sp
            )
        }
        Row(
            modifier = Modifier.then(focusWrap.wrapModifier(if (remote.url.isNotBlank()) 3 else 2)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            AppButton(
                text = l("Definir URL", "Set URL"),
                onClick = onEdit,
                style = ButtonStyle.SECONDARY,
                focusRequester = focusWrap.requester(0),
                onFocusedChange = { focusWrap.onFocusedChange(0, it) }
            )
            AppButton(
                text = l("Atualizar agora", "Refresh now"),
                onClick = onRefresh,
                icon = Icons.Filled.Refresh,
                style = ButtonStyle.PRIMARY,
                enabled = remote.url.isNotBlank(),
                focusRequester = focusWrap.requester(1),
                onFocusedChange = { focusWrap.onFocusedChange(1, it) }
            )
            if (remote.url.isNotBlank()) {
                AppButton(
                    text = l("Remover URL", "Remove URL"),
                    onClick = onRemove,
                    style = ButtonStyle.DANGER,
                    focusRequester = focusWrap.requester(2),
                    onFocusedChange = { focusWrap.onFocusedChange(2, it) }
                )
            }
        }
        AppText(
            text = l("O manifesto é um JSON no mesmo formato exportado pelo app. Se a busca falhar, o app mantém a última configuração válida.", "The manifest is a JSON in the same format exported by the app. If the fetch fails, the app keeps the last valid configuration."),
            size = 11.sp,
            color = MultiFlixColors.TextMuted,
            lineHeight = 16.sp
        )
    }
}

@Composable
private fun TransferCard(
    hasPrevious: Boolean,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onRevert: () -> Unit
) {
    val focusWrap = rememberHorizontalFocusWrap()
    SectionCard {
        AppText(text = l("Importar, exportar e reverter", "Import, export and revert"), size = 15.sp, weight = FontWeight.Bold, maxLines = 1)
        Row(
            modifier = Modifier.then(focusWrap.wrapModifier(3)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            AppButton(
                text = l("Exportar JSON", "Export JSON"),
                onClick = onExport,
                style = ButtonStyle.SECONDARY,
                focusRequester = focusWrap.requester(0),
                onFocusedChange = { focusWrap.onFocusedChange(0, it) }
            )
            AppButton(
                text = l("Importar JSON", "Import JSON"),
                onClick = onImport,
                style = ButtonStyle.SECONDARY,
                focusRequester = focusWrap.requester(1),
                onFocusedChange = { focusWrap.onFocusedChange(1, it) }
            )
            AppButton(
                text = l("Reverter", "Revert"),
                onClick = onRevert,
                icon = Icons.Filled.Refresh,
                style = ButtonStyle.DANGER,
                enabled = hasPrevious,
                focusRequester = focusWrap.requester(2),
                onFocusedChange = { focusWrap.onFocusedChange(2, it) }
            )
        }
        AppText(
            text = if (hasPrevious) {
                l("Reverter restaura a última configuração válida anterior.", "Revert restores the last valid previous configuration.")
            } else {
                l("Ainda não há configuração anterior para restaurar.", "There is no previous configuration to restore yet.")
            },
            size = 11.sp,
            color = MultiFlixColors.TextMuted,
            lineHeight = 16.sp
        )
    }
}

@Composable
private fun PlaybackInfoCard() {
    SectionCard {
        AppText(text = l("Reprodução", "Playback"), size = 15.sp, weight = FontWeight.Bold, maxLines = 1)
        AppText(
            text = l("O player fica dentro do app. “Assistir” mostra um seletor com os idiomas (dublado e legendado), os canais de cada idioma e a legenda do canal legendado. Canais diretos tocam em tela cheia no player nativo, com controles do app: pausar, -10s, +10s, Legendas e Canais e idiomas. Canais que a fonte entrega como player externo abrem esse player em tela cheia dentro do app, com barra do app e Voltar para o seletor. No player da fonte, o modo teclas é o padrão: Esquerda/Direita voltam ou avançam 10 s por toque (cliques seguidos somam 10 s) e, se segurar, movem 1 s de cada vez; OK pausa ou continua; Baixo abre as opções; segurar OK troca para o modo cursor. Em Baixo, Esquerda/Direita escolhem Legenda ou Áudio e OK abre a lista para escolher direto o idioma ou Desligado.", "The player runs inside the app. “Watch” shows a picker with the languages (dubbed and subtitled), the channels of each language and the subtitle of the subtitled channel. Direct channels play full screen in the native player, with app controls: pause, -10s, +10s, Subtitles and Channels and languages. Channels the source delivers as an external player open that player full screen inside the app, with the app bar and Back to the picker. In the source player, keys mode is the default: Left/Right rewind or forward 10 s per click (repeated clicks add 10 s) and, when held, seek 1 second at a time; OK pauses or resumes; Down opens the options; holding OK switches to cursor mode. In Down, Left/Right choose Subtitles or Audio and OK opens the list to pick the language or Off directly."),
            size = 13.sp,
            color = MultiFlixColors.TextSecondary,
            lineHeight = 19.sp
        )
        AppText(
            text = l("A lista de canais e os endereços de vídeo são lidos na própria página pública do player da fonte, no contexto dela. O app não extrai nem descriptografa players externos, não resolve desafios, não ignora HTTPS e não acessa /wp-json/.", "The channel list and video addresses are read on the source player public page itself, in its own context. The app does not extract or decrypt external players, does not solve challenges, does not ignore HTTPS and does not access /wp-json/."),
            size = 12.sp,
            color = MultiFlixColors.TextMuted,
            lineHeight = 18.sp
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            InfoBullet(l("Seletor de idioma, canal e legenda dentro do app: disponível.", "Language, channel and subtitle picker inside the app: available."))
            InfoBullet(l("Player nativo para canais diretos e player da fonte para canais externos: disponível.", "Native player for direct channels and source player for external channels: available."))
            InfoBullet(l("Modo teclas no player da fonte (10 s por toque, segurar = 1 s por passo, OK pausa, Baixo opções com lista, segurar OK = cursor): disponível.", "Keys mode in the source player (10 s per click, hold = 1 s steps, OK play/pause, Down options with a list, hold OK = cursor): available."))
            InfoBullet(l("Fluxo de mídia resolvido pela página do player da fonte: disponível.", "Media stream resolved by the source player page: available."))
            InfoBullet(l("Sinopse de episódios na fonte: não disponível.", "Episode synopsis at the source: not available."))
        }
    }
}

@Composable
private fun InfoBullet(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(MultiFlixColors.Accent)
        )
        AppText(text = text, size = 12.sp, color = MultiFlixColors.TextSecondary, lineHeight = 17.sp)
    }
}

@Composable
private fun HomeRowsHeader(onReset: () -> Unit) {
    Column(
        modifier = Modifier.padding(top = 6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(18.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MultiFlixColors.Accent)
            )
            AppText(
                text = l("Linhas da tela inicial", "Home screen rows"),
                size = 17.sp,
                weight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
                maxLines = 1
            )
            AppButton(
                text = l("Restaurar padrão", "Restore defaults"),
                onClick = onReset,
                icon = Icons.Filled.Refresh,
                style = ButtonStyle.SECONDARY
            )
        }
        AppText(
            text = l("Ligue, desligue e ordene as linhas. “Abertos recentemente” usa só dados locais do aparelho.", "Turn rows on or off and reorder them. “Recently opened” uses only local data on the device."),
            size = 12.sp,
            color = MultiFlixColors.TextSecondary,
            lineHeight = 17.sp,
            modifier = Modifier.padding(start = 12.dp)
        )
    }
}

@Composable
private fun HomeRowSetting(
    index: Int,
    count: Int,
    row: HomeRowConfig,
    onToggle: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    val rowWrap = rememberHorizontalFocusWrap()
    val upEnabled = index > 0
    val downEnabled = index < count - 1
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(rowWrap.wrapModifier(3) { idx ->
                when (idx) {
                    1 -> upEnabled
                    2 -> downEnabled
                    else -> true
                }
            })
            .clip(RoundedCornerShape(12.dp))
            .background(if (row.enabled) MultiFlixColors.Surface else MultiFlixColors.Surface.copy(alpha = 0.5f))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AppText(
            text = (index + 1).toString().padStart(2, '0'),
            size = 11.sp,
            weight = FontWeight.SemiBold,
            color = MultiFlixColors.TextMuted,
            modifier = Modifier.width(24.dp),
            maxLines = 1
        )
        AppText(
            text = homeRowDisplayTitle(row.id, row.title),
            size = 14.sp,
            weight = if (row.enabled) FontWeight.SemiBold else FontWeight.Normal,
            color = if (row.enabled) MultiFlixColors.TextPrimary else MultiFlixColors.TextMuted,
            modifier = Modifier.weight(1f),
            maxLines = 1
        )
        AppChip(
            text = if (row.enabled) l("Ativa", "Shown") else l("Oculta", "Hidden"),
            selected = row.enabled,
            onClick = onToggle,
            focusRequester = rowWrap.requester(0),
            onFocusedChange = { rowWrap.onFocusedChange(0, it) }
        )
        AppIconButton(
            icon = Icons.Filled.KeyboardArrowUp,
            contentDescription = l("Mover para cima", "Move up"),
            onClick = onMoveUp,
            enabled = upEnabled,
            size = 34.dp,
            focusRequester = rowWrap.requester(1),
            onFocusedChange = { rowWrap.onFocusedChange(1, it) }
        )
        AppIconButton(
            icon = Icons.Filled.KeyboardArrowDown,
            contentDescription = l("Mover para baixo", "Move down"),
            onClick = onMoveDown,
            enabled = downEnabled,
            size = 34.dp,
            focusRequester = rowWrap.requester(2),
            onFocusedChange = { rowWrap.onFocusedChange(2, it) }
        )
    }
}

@Composable
private fun AboutCard() {
    SectionCard {
        AppText(text = l("Sobre", "About"), size = 15.sp, weight = FontWeight.Bold, maxLines = 1)
        AppText(
            text = l(
                "MultiFlix ${BuildConfig.VERSION_NAME} · cliente não oficial para Android TV / Google TV.",
                "MultiFlix ${BuildConfig.VERSION_NAME} · unofficial client for Android TV / Google TV."
            ),
            size = 12.sp,
            color = MultiFlixColors.TextSecondary,
            lineHeight = 17.sp
        )
        AppText(
            text = l(
                "Sem afiliação com a fonte. Configuração, lista e histórico ficam no aparelho. Licenças de terceiros: LICENSE_NOTICES.md no projeto.",
                "No affiliation with the content source. Configuration, list and history stay on the device. Third-party licenses: LICENSE_NOTICES.md in the project."
            ),
            size = 12.sp,
            color = MultiFlixColors.TextMuted,
            lineHeight = 17.sp
        )
    }
}

@Composable
private fun UpdateCard(
    state: UpdateState,
    currentVersionName: String,
    currentVersionCode: Int,
    onCheck: () -> Unit,
    onInstall: () -> Unit
) {
    val focusWrap = rememberHorizontalFocusWrap()
    SectionCard {
        AppText(text = l("Atualizações", "Updates"), size = 15.sp, weight = FontWeight.Bold, maxLines = 1)
        AppText(
            text = l(
                "Versão atual: $currentVersionName ($currentVersionCode). Verifique se existe uma versão mais recente.",
                "Current version: $currentVersionName ($currentVersionCode). Check if a newer version is available."
            ),
            size = 12.sp,
            color = MultiFlixColors.TextSecondary,
            lineHeight = 17.sp
        )
        val statusText = when (state) {
            UpdateState.Idle -> l("Toque em Verificar atualizações para procurar uma versão nova.", "Press Check for updates to look for a new version.")
            UpdateState.Checking -> l("Verificando atualizações…", "Checking for updates…")
            UpdateState.UpToDate -> l("Você está na versão mais recente.", "You are on the latest version.")
            is UpdateState.Available -> l("Nova versão disponível: ${state.release.versionName} (${state.release.versionCode}).", "New version available: ${state.release.versionName} (${state.release.versionCode}).")
            is UpdateState.Downloading -> {
                val pct = if (state.totalBytes > 0) (state.downloadedBytes * 100 / state.totalBytes).coerceIn(0, 100) else 0
                l("Baixando ${state.release.versionName}… $pct%", "Downloading ${state.release.versionName}… $pct%")
            }
            is UpdateState.NeedsPermission -> l("Permita instalar apps desconhecidos para este app e toque de novo em Baixar e instalar.", "Allow installing unknown apps for this app, then press Download and install again.")
            is UpdateState.Installing -> l("Abrindo o instalador do Android para ${state.release.versionName}…", "Opening the Android installer for ${state.release.versionName}…")
            is UpdateState.Error -> state.message
        }
        AppText(
            text = statusText,
            size = 12.sp,
            color = if (state is UpdateState.Error) MultiFlixColors.Error else MultiFlixColors.TextSecondary,
            lineHeight = 17.sp
        )
        val hasInstall = state is UpdateState.Available || state is UpdateState.NeedsPermission
        Row(
            modifier = Modifier.then(focusWrap.wrapModifier(if (hasInstall) 2 else 1)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            val busy = state is UpdateState.Checking || state is UpdateState.Downloading || state is UpdateState.Installing
            AppButton(
                text = l("Verificar atualizações", "Check for updates"),
                onClick = onCheck,
                icon = Icons.Filled.Refresh,
                style = ButtonStyle.SECONDARY,
                enabled = !busy,
                focusRequester = focusWrap.requester(0),
                onFocusedChange = { focusWrap.onFocusedChange(0, it) }
            )
            if (hasInstall) {
                AppButton(
                    text = l("Baixar e instalar", "Download and install"),
                    onClick = onInstall,
                    style = ButtonStyle.PRIMARY,
                    enabled = !busy,
                    focusRequester = focusWrap.requester(1),
                    onFocusedChange = { focusWrap.onFocusedChange(1, it) }
                )
            }
        }
    }
}

@Composable
private fun ProfilesDialog(
    state: SettingsUiState,
    onActivate: (String) -> Unit,
    onDelete: (String) -> Unit,
    onAdd: () -> Unit,
    onDismiss: () -> Unit
) {
    val closeFocus = remember { FocusRequester() }
    val focusWrap = rememberHorizontalFocusWrap()
    AppDialog(title = l("Perfis de fonte", "Source profiles"), onDismiss = onDismiss, maxWidth = 640.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 270.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            state.bundle.sources.forEach { profile ->
                val active = profile.id == state.bundle.activeSource
                val deleteEnabled = state.bundle.sources.size > 1
                val profileWrap = rememberHorizontalFocusWrap()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(profileWrap.wrapModifier(2) { idx ->
                            if (idx == 0) !active else deleteEnabled
                        })
                        .clip(RoundedCornerShape(10.dp))
                        .background(MultiFlixColors.Surface)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AppText(text = profileDisplayName(profile.name), size = 14.sp, weight = FontWeight.SemiBold, maxLines = 1)
                            if (active) SmallBadge(text = l("Ativa", "Active"))
                        }
                        AppText(
                            text = profile.baseUrl,
                            size = 11.sp,
                            color = MultiFlixColors.TextSecondary,
                            maxLines = 1
                        )
                    }
                    if (!active) {
                        AppButton(
                            text = l("Ativar", "Activate"),
                            onClick = { onActivate(profile.id) },
                            style = ButtonStyle.PRIMARY,
                            focusRequester = profileWrap.requester(0),
                            onFocusedChange = { profileWrap.onFocusedChange(0, it) }
                        )
                    }
                    AppButton(
                        text = l("Excluir", "Delete"),
                        onClick = { onDelete(profile.id) },
                        style = ButtonStyle.DANGER,
                        enabled = deleteEnabled,
                        focusRequester = profileWrap.requester(1),
                        onFocusedChange = { profileWrap.onFocusedChange(1, it) }
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(focusWrap.wrapModifier(2)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.End)
        ) {
            AppButton(
                text = l("Adicionar perfil", "Add profile"),
                onClick = onAdd,
                icon = Icons.Filled.Add,
                style = ButtonStyle.SECONDARY,
                focusRequester = focusWrap.requester(0),
                onFocusedChange = { focusWrap.onFocusedChange(0, it) }
            )
            AppButton(
                text = l("Fechar", "Close"),
                onClick = onDismiss,
                style = ButtonStyle.PRIMARY,
                focusRequester = focusWrap.requester(1, closeFocus),
                onFocusedChange = { focusWrap.onFocusedChange(1, it) }
            )
        }
        FocusOnEnter(closeFocus, delayMs = 240)
    }
}

@Composable
private fun AddProfileDialog(
    onConfirm: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    val nameFocus = remember { FocusRequester() }
    val focusWrap = rememberHorizontalFocusWrap()
    AppDialog(title = l("Adicionar perfil", "Add profile"), onDismiss = onDismiss) {
        AppText(text = l("Nome do perfil", "Profile name"), size = 12.sp, weight = FontWeight.SemiBold, color = MultiFlixColors.TextSecondary)
        AppTextField(
            value = name,
            onValueChange = { name = it },
            placeholder = l("Ex.: MultiFlix reserva", "E.g.: MultiFlix backup"),
            focusRequester = nameFocus
        )
        AppText(text = l("URL base (HTTPS)", "Base URL (HTTPS)"), size = 12.sp, weight = FontWeight.SemiBold, color = MultiFlixColors.TextSecondary)
        AppTextField(
            value = url,
            onValueChange = { url = it },
            placeholder = l("https://exemplo.com/", "https://example.com/")
        )
        AppText(
            text = l("A URL precisa usar HTTPS e responder com a identidade do MultiFlix. O novo perfil não é ativado automaticamente.", "The URL must use HTTPS and respond with the MultiFlix identity. The new profile is not activated automatically."),
            size = 11.sp,
            color = MultiFlixColors.TextMuted,
            lineHeight = 15.sp
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(focusWrap.wrapModifier(2)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.End)
        ) {
            AppButton(
                text = l("Cancelar", "Cancel"),
                onClick = onDismiss,
                style = ButtonStyle.SECONDARY,
                focusRequester = focusWrap.requester(0),
                onFocusedChange = { focusWrap.onFocusedChange(0, it) }
            )
            AppButton(
                text = l("Adicionar", "Add"),
                onClick = {
                    if (name.isNotBlank() && url.isNotBlank()) {
                        onConfirm(name.trim(), url.trim())
                        onDismiss()
                    }
                },
                style = ButtonStyle.PRIMARY,
                enabled = name.isNotBlank() && url.isNotBlank(),
                focusRequester = focusWrap.requester(1),
                onFocusedChange = { focusWrap.onFocusedChange(1, it) }
            )
        }
        FocusOnEnter(nameFocus, delayMs = 240)
    }
}

private const val SUPPORT_MAX_CHARS = 4000

@Composable
private fun SupportFormDialog(
    kind: SupportKind,
    onSend: (message: String, email: String?, onResult: (Boolean, String?) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val isSupport = kind == SupportKind.SUPPORT
    var message by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    val messageFocus = remember { FocusRequester() }
    val emailFocus = remember { FocusRequester() }
    val focusWrap = rememberHorizontalFocusWrap()
    AppDialog(
        title = if (isSupport) l("Pedir suporte", "Request support") else l("Enviar feedback", "Send feedback"),
        onDismiss = onDismiss,
        maxWidth = 760.dp,
        dismissible = !sending
    ) {
        AppText(
            text = if (isSupport) {
                l("Descreva o problema ou pedido de suporte.", "Describe the problem or support request.")
            } else {
                l("Escreva a sua opinião ou sugestão.", "Write your feedback or suggestion.")
            },
            size = 12.sp,
            color = MultiFlixColors.TextSecondary,
            lineHeight = 17.sp
        )
        AppTextArea(
            value = message,
            onValueChange = { if (it.length <= SUPPORT_MAX_CHARS) { message = it; error = null } },
            placeholder = l("Escreva aqui…", "Write here…"),
            focusRequester = messageFocus
        )
        AppText(
            text = l("${message.length}/$SUPPORT_MAX_CHARS caracteres", "${message.length}/$SUPPORT_MAX_CHARS characters"),
            size = 11.sp,
            color = MultiFlixColors.TextMuted
        )
        if (isSupport) {
            AppText(
                text = l("E-mail de contacto", "Contact email"),
                size = 12.sp,
                weight = FontWeight.SemiBold,
                color = MultiFlixColors.TextSecondary
            )
            AppTextField(
                value = email,
                onValueChange = { if (it.length <= 254) { email = it; error = null } },
                placeholder = l("O seu e-mail para resposta", "Your email for a reply"),
                focusRequester = emailFocus
            )
        }
        if (error != null) {
            AppText(text = error!!, size = 12.sp, color = MultiFlixColors.Error, lineHeight = 17.sp)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(focusWrap.wrapModifier(2)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.End)
        ) {
            AppButton(
                text = l("Cancelar", "Cancel"),
                onClick = onDismiss,
                style = ButtonStyle.SECONDARY,
                enabled = !sending,
                focusRequester = focusWrap.requester(0),
                onFocusedChange = { focusWrap.onFocusedChange(0, it) }
            )
            AppButton(
                text = if (sending) l("A enviar…", "Sending…") else l("Enviar", "Send"),
                onClick = {
                    val cleanMessage = message.trim()
                    val cleanEmail = email.trim()
                    when {
                        cleanMessage.isEmpty() -> error = l("Escreva a sua mensagem.", "Write your message.")
                        isSupport && !isValidContactEmail(cleanEmail) ->
                            error = l("Introduza um e-mail de contacto válido.", "Enter a valid contact email.")
                        else -> {
                            sending = true
                            error = null
                            onSend(cleanMessage, cleanEmail.takeIf { isSupport && it.isNotEmpty() }) { ok, err ->
                                sending = false
                                if (ok) onDismiss() else error = err
                            }
                        }
                    }
                },
                style = ButtonStyle.PRIMARY,
                enabled = !sending,
                focusRequester = focusWrap.requester(1),
                onFocusedChange = { focusWrap.onFocusedChange(1, it) }
            )
        }
        FocusOnEnter(messageFocus, delayMs = 240)
    }
}

private fun isValidContactEmail(value: String): Boolean {
    val at = value.indexOf('@')
    return at > 0 && at == value.lastIndexOf('@') && at < value.length - 1 &&
        value.substring(at + 1).contains('.') && !value.contains(' ')
}

@Composable
private fun InputDialog(
    title: String,
    label: String,
    initialValue: String,
    placeholder: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    multiline: Boolean = false
) {
    var text by remember { mutableStateOf(initialValue) }
    val fieldFocus = remember { FocusRequester() }
    val focusWrap = rememberHorizontalFocusWrap()
    AppDialog(title = title, onDismiss = onDismiss, maxWidth = if (multiline) 620.dp else 560.dp) {
        AppText(text = label, size = 12.sp, color = MultiFlixColors.TextSecondary, lineHeight = 17.sp)
        if (multiline) {
            AppTextArea(
                value = text,
                onValueChange = { text = it },
                placeholder = placeholder,
                focusRequester = fieldFocus
            )
        } else {
            AppTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = placeholder,
                focusRequester = fieldFocus
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(focusWrap.wrapModifier(2)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.End)
        ) {
            AppButton(
                text = l("Cancelar", "Cancel"),
                onClick = onDismiss,
                style = ButtonStyle.SECONDARY,
                focusRequester = focusWrap.requester(0),
                onFocusedChange = { focusWrap.onFocusedChange(0, it) }
            )
            AppButton(
                text = confirmLabel,
                onClick = {
                    val value = text.trim()
                    if (value.isNotEmpty()) {
                        onConfirm(value)
                        onDismiss()
                    }
                },
                style = ButtonStyle.PRIMARY,
                enabled = text.isNotBlank(),
                focusRequester = focusWrap.requester(1),
                onFocusedChange = { focusWrap.onFocusedChange(1, it) }
            )
        }
        FocusOnEnter(fieldFocus, delayMs = 240)
    }
}

@Composable
private fun ExportDialog(
    action: SettingsActionState,
    onSaveFile: () -> Unit,
    onDismiss: () -> Unit
) {
    val json = action.exportedJson ?: return
    val closeFocus = remember { FocusRequester() }
    val focusWrap = rememberHorizontalFocusWrap()
    AppDialog(title = l("Exportar configuração", "Export configuration"), onDismiss = onDismiss, maxWidth = 620.dp) {
        AppText(text = l("JSON da configuração atual", "Current configuration JSON"), size = 12.sp, weight = FontWeight.SemiBold, color = MultiFlixColors.TextSecondary)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 200.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MultiFlixColors.Background)
                .border(1.dp, MultiFlixColors.Outline, RoundedCornerShape(10.dp))
                .verticalScroll(rememberScrollState())
                .padding(12.dp)
        ) {
            AppText(text = json, size = 11.sp, color = MultiFlixColors.TextSecondary, lineHeight = 16.sp)
        }
        if (action.exportedFilePath != null) {
            AppText(
                text = l("Arquivo salvo em: ${action.exportedFilePath}", "File saved to: ${action.exportedFilePath}"),
                size = 11.sp,
                color = MultiFlixColors.Success,
                lineHeight = 15.sp
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(focusWrap.wrapModifier(2)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.End)
        ) {
            AppButton(
                text = l("Salvar em arquivo", "Save to file"),
                onClick = onSaveFile,
                style = ButtonStyle.SECONDARY,
                focusRequester = focusWrap.requester(0),
                onFocusedChange = { focusWrap.onFocusedChange(0, it) }
            )
            AppButton(
                text = l("Fechar", "Close"),
                onClick = onDismiss,
                style = ButtonStyle.PRIMARY,
                focusRequester = focusWrap.requester(1, closeFocus),
                onFocusedChange = { focusWrap.onFocusedChange(1, it) }
            )
        }
        FocusOnEnter(closeFocus, delayMs = 240)
    }
}

/** Shows built-in default profile names in the current language; custom names stay unchanged. */
private fun profileDisplayName(name: String): String {
    if (name == "Fonte principal") return l("Fonte principal", "Main source")
    val numbered = Regex("^Fonte (\\d+)$").find(name)
    if (numbered != null) return l(name, "Source ${numbered.groupValues[1]}")
    return name
}

private fun formatIso(iso: String?): String {
    if (iso.isNullOrBlank()) return "—"
    return runCatching {
        DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
            .withZone(ZoneId.systemDefault())
            .format(Instant.parse(iso))
    }.getOrDefault(iso)
}
