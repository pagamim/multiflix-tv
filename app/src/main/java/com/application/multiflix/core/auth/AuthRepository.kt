package com.application.multiflix.core.auth

import android.content.Context
import android.os.Build
import android.provider.Settings
import com.application.multiflix.i18n.l
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import java.security.MessageDigest

sealed interface AuthState {
    data object Loading : AuthState
    data class Error(val message: String) : AuthState
    data class Ready(
        val loggedIn: Boolean,
        val email: String?,
        val entitlement: EntitlementSnapshot,
        val notice: String? = null,
        val deviceBlocked: Boolean = false,
        val activeDeviceName: String? = null
    ) : AuthState
}

sealed interface AuthActionResult {
    data object Ok : AuthActionResult
    data class NeedsConfirmation(val email: String) : AuthActionResult
    data class Err(val message: String) : AuthActionResult
}

/**
 * Dev app auth + 24h trial + entitlement state.
 *
 * The trial is created and timed by the Supabase function `entitlement_check` / `trial_check`
 * from a device id (app-scoped ANDROID_ID + device model): it survives logout/login and
 * reinstall (same signing key), and never restarts for the same device. A valid subscription
 * for the logged-in user overrides the trial.
 */
class AuthRepository(
    private val context: Context,
    httpClient: OkHttpClient,
    private val scope: CoroutineScope,
    private val api: SupabaseAuthApi = SupabaseAuthApi(httpClient = httpClient),
    private val storage: AuthStorage = AuthStorage(context)
) {
    private val _state = MutableStateFlow<AuthState>(AuthState.Loading)
    val state: StateFlow<AuthState> = _state.asStateFlow()

    private val mutex = Mutex()
    private var session: AuthSession? = null
    private var initialized = false

    val deviceId: String by lazy { buildDeviceId() }

    private fun buildDeviceId(): String {
        val androidId = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull().orEmpty()
        val base = "$androidId|${Build.MANUFACTURER}|${Build.MODEL}|com.application.multiflix.dev"
        return if (base.length >= 8) base else "multiflix-dev-${Build.FINGERPRINT.ifBlank { "device" }}"
    }

    fun initialize() {
        if (initialized) return
        initialized = true
        scope.launch { refreshAll(forceRefreshToken = true) }
    }

    fun retry() {
        scope.launch { refreshAll(forceRefreshToken = true) }
    }

    fun refreshEntitlement() {
        scope.launch { refreshAll(forceRefreshToken = false) }
    }

    private suspend fun refreshAll(forceRefreshToken: Boolean) = mutex.withLock {
        val current = _state.value
        if (current !is AuthState.Ready) _state.value = AuthState.Loading
        var loaded = storage.loadSession()
        // Access token expired (or close to): refresh with the stored refresh token.
        if (loaded != null && (forceRefreshToken && loaded.expiresAtMs <= System.currentTimeMillis() + 60_000L)) {
            when (val res = api.refresh(loaded.refreshToken)) {
                is ApiResult.Ok -> {
                    loaded = res.value.copy(email = res.value.email ?: loaded.email, userId = res.value.userId ?: loaded.userId)
                    storage.saveSession(loaded)
                }
                is ApiResult.Err -> {
                    if (res.status == 400 || res.status == 401) {
                        storage.clearSession()
                        loaded = null
                    }
                }
            }
        }
        session = loaded
        fetchEntitlement(loaded)
    }

    private fun deviceName(): String =
        "${Build.MANUFACTURER} ${Build.MODEL}".trim().ifBlank { "Android TV" }.take(120)

    /**
     * Enforces one active device per account. Uses the server RPC when deployed; when it is
     * missing, falls back to the account's Supabase user metadata (server-side, shared by all
     * devices of the same account). Network failures never block access.
     */
    private fun deviceHash(): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(deviceId.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
    }

    private suspend fun claimDeviceGate(sessionNow: AuthSession, takeover: Boolean): ApiResult<Pair<Boolean, String?>> {
        when (val gate = api.claimDeviceSession(deviceId, deviceName(), sessionNow.accessToken, takeover)) {
            is ApiResult.Ok -> return ApiResult.Ok(gate.value.blocked to gate.value.activeDeviceName)
            is ApiResult.Err -> if (gate.status != null && gate.status !in 400..404) return ApiResult.Err(gate.message, gate.status)
        }
        val hash = deviceHash()
        val user = when (val res = api.getUser(sessionNow.accessToken)) {
            is ApiResult.Ok -> res.value
            is ApiResult.Err -> return res
        }
        val meta = user.userMetadata
        val activeHash = meta?.activeDeviceHash.orEmpty()
        if (activeHash.isBlank() || activeHash == hash || takeover) {
            if (activeHash != hash || meta?.activeDeviceName != deviceName()) {
                api.updateDeviceMetadata(sessionNow.accessToken, hash, deviceName())
            }
            return ApiResult.Ok(false to null)
        }
        return ApiResult.Ok(true to meta?.activeDeviceName)
    }

    private suspend fun fetchDeviceGate(sessionNow: AuthSession?): Pair<Boolean, String?> {
        if (sessionNow == null) return false to null
        return when (val gate = claimDeviceGate(sessionNow, takeover = false)) {
            is ApiResult.Ok -> gate.value
            is ApiResult.Err -> false to null
        }
    }

    private suspend fun fetchEntitlement(sessionNow: AuthSession?) {
        when (val res = api.entitlement(deviceId, sessionNow?.accessToken)) {
            is ApiResult.Ok -> {
                storage.saveEntitlement(res.value, System.currentTimeMillis())
                val (blocked, activeName) = fetchDeviceGate(sessionNow)
                _state.value = AuthState.Ready(
                    loggedIn = sessionNow != null,
                    email = sessionNow?.email,
                    entitlement = snapshotFromDto(res.value, sessionNow, fromCache = false),
                    notice = null,
                    deviceBlocked = blocked,
                    activeDeviceName = activeName
                )
            }
            is ApiResult.Err -> {
                val cached = storage.loadEntitlement()
                if (cached != null) {
                    val now = System.currentTimeMillis()
                    val trialRemaining = cached.trialExpiresAtMs?.let { ((it - now) / 1000L).coerceAtLeast(0L) } ?: 0L
                    val subActive = cached.subscriptionActive && (cached.subscriptionExpiresAtMs ?: 0L) > now
                    val adminActive = cached.isAdmin && sessionNow != null
                    _state.value = AuthState.Ready(
                        loggedIn = sessionNow != null,
                        email = sessionNow?.email,
                        entitlement = EntitlementSnapshot(
                            hasAccess = adminActive || subActive || trialRemaining > 0L,
                            subscriptionActive = subActive,
                            planCode = if (subActive) cached.planCode else null,
                            subscriptionExpiresAtMs = cached.subscriptionExpiresAtMs,
                            trialExpiresAtMs = cached.trialExpiresAtMs,
                            remainingTrialSeconds = trialRemaining,
                            loggedIn = sessionNow != null,
                            email = sessionNow?.email,
                            isAdmin = adminActive,
                            fromCache = true
                        ),
                        notice = l("sem ligação — a usar o último estado guardado", "offline — using the last saved state")
                    )
                } else {
                    _state.value = AuthState.Error(res.message)
                }
            }
        }
    }

    private fun snapshotFromDto(dto: EntitlementDto, sessionNow: AuthSession?, fromCache: Boolean): EntitlementSnapshot {
        val trialMs = AuthTime.parseEpochMs(dto.trial?.trialExpiresAt)
        val subMs = AuthTime.parseEpochMs(dto.subscriptionExpiresAt)
        val trialRemaining = dto.trial?.remainingSeconds ?: 0L
        val loggedIn = sessionNow != null || dto.authenticated
        return EntitlementSnapshot(
            hasAccess = dto.isAdmin || dto.subscriptionActive || trialRemaining > 0L,
            subscriptionActive = dto.subscriptionActive,
            planCode = dto.planCode,
            subscriptionExpiresAtMs = subMs,
            trialExpiresAtMs = trialMs,
            remainingTrialSeconds = trialRemaining,
            loggedIn = loggedIn,
            email = sessionNow?.email,
            isAdmin = dto.isAdmin,
            fromCache = fromCache
        )
    }

    private suspend fun saveSessionAndRefresh(newSession: AuthSession) {
        session = newSession
        storage.saveSession(newSession)
        fetchEntitlement(newSession)
    }

    suspend fun signUp(email: String, password: String): AuthActionResult {
        val clean = email.trim().lowercase()
        if (!clean.contains("@") || clean.startsWith("@") || clean.endsWith("@")) {
            return AuthActionResult.Err(l("E-mail inválido.", "Invalid email."))
        }
        if (password.length < 6) {
            return AuthActionResult.Err(l("A palavra-passe precisa de pelo menos 6 caracteres.", "Password needs at least 6 characters."))
        }
        return when (val res = api.signUp(clean, password)) {
            is ApiResult.Err -> AuthActionResult.Err(res.message)
            is ApiResult.Ok -> when (val out = res.value) {
                is SignUpOutcome.Session -> {
                    mutex.withLock { saveSessionAndRefresh(out.session) }
                    AuthActionResult.Ok
                }
                SignUpOutcome.NeedsConfirmation -> AuthActionResult.NeedsConfirmation(clean)
            }
        }
    }

    suspend fun verifySignup(email: String, code: String): AuthActionResult {
        return when (val res = api.verifyOtp(email, code, "signup")) {
            is ApiResult.Err -> AuthActionResult.Err(res.message)
            is ApiResult.Ok -> {
                mutex.withLock { saveSessionAndRefresh(res.value) }
                AuthActionResult.Ok
            }
        }
    }

    suspend fun resendSignup(email: String): AuthActionResult {
        return when (val res = api.resendSignup(email)) {
            is ApiResult.Err -> AuthActionResult.Err(res.message)
            is ApiResult.Ok -> AuthActionResult.Ok
        }
    }

    suspend fun signIn(email: String, password: String): AuthActionResult {
        val clean = email.trim().lowercase()
        if (clean.isEmpty() || password.isEmpty()) {
            return AuthActionResult.Err(l("Preencha o e-mail e a palavra-passe.", "Fill in the email and password."))
        }
        return when (val res = api.signIn(clean, password)) {
            is ApiResult.Err -> AuthActionResult.Err(res.message)
            is ApiResult.Ok -> {
                mutex.withLock { saveSessionAndRefresh(res.value) }
                AuthActionResult.Ok
            }
        }
    }

    suspend fun signOut() {
        val current = session
        if (current != null) {
            val released = runCatching { api.releaseDeviceSession(deviceId, current.accessToken) }.getOrNull()
            if (released !is ApiResult.Ok) {
                runCatching {
                    val hash = deviceHash()
                    val user = (api.getUser(current.accessToken) as? ApiResult.Ok)?.value
                    if (user?.userMetadata?.activeDeviceHash == hash) {
                        api.updateDeviceMetadata(current.accessToken, "", "")
                    }
                }
            }
            runCatching { api.logout(current.accessToken) }
        }
        mutex.withLock {
            storage.clearSession()
            session = null
            fetchEntitlement(null)
        }
    }

    /** Retries the device gate; with [takeover] this device becomes the active one. */
    suspend fun claimDevice(takeover: Boolean): AuthActionResult {
        return mutex.withLock {
            val current = session ?: return@withLock AuthActionResult.Err(l("Sessão não iniciada.", "Not signed in."))
            when (val gate = claimDeviceGate(current, takeover)) {
                is ApiResult.Err -> AuthActionResult.Err(gate.message)
                is ApiResult.Ok -> {
                    fetchEntitlement(current)
                    if (gate.value.first) AuthActionResult.Err(l("Conta em uso noutro aparelho.", "Account in use on another device."))
                    else AuthActionResult.Ok
                }
            }
        }
    }

    suspend fun requestPasswordReset(email: String): AuthActionResult {
        val clean = email.trim().lowercase()
        if (!clean.contains("@")) return AuthActionResult.Err(l("E-mail inválido.", "Invalid email."))
        return when (val res = api.recover(clean)) {
            is ApiResult.Err -> AuthActionResult.Err(res.message)
            is ApiResult.Ok -> AuthActionResult.Ok
        }
    }

    /** Verifies the recovery code (returns a session), then sets the new password and keeps the user signed in. */
    suspend fun resetPassword(email: String, code: String, newPassword: String): AuthActionResult {
        if (newPassword.length < 6) {
            return AuthActionResult.Err(l("A palavra-passe precisa de pelo menos 6 caracteres.", "Password needs at least 6 characters."))
        }
        return when (val res = api.verifyOtp(email.trim().lowercase(), code, "recovery")) {
            is ApiResult.Err -> AuthActionResult.Err(res.message)
            is ApiResult.Ok -> {
                val newSession = res.value
                when (val upd = api.updatePassword(newSession.accessToken, newPassword)) {
                    is ApiResult.Err -> AuthActionResult.Err(upd.message)
                    is ApiResult.Ok -> {
                        mutex.withLock { saveSessionAndRefresh(newSession) }
                        AuthActionResult.Ok
                    }
                }
            }
        }
    }

    /** Returns a valid access token for the signed-in user (refreshing it if close to expiry). */
    suspend fun freshAccessToken(): String? = mutex.withLock {
        var current = session ?: return@withLock null
        if (current.expiresAtMs <= System.currentTimeMillis() + 60_000L) {
            when (val res = api.refresh(current.refreshToken)) {
                is ApiResult.Ok -> {
                    current = res.value.copy(email = res.value.email ?: current.email, userId = res.value.userId ?: current.userId)
                    session = current
                    storage.saveSession(current)
                }
                is ApiResult.Err -> {
                    if (res.status == 400 || res.status == 401) {
                        storage.clearSession()
                        session = null
                        return@withLock null
                    }
                }
            }
        }
        current.accessToken
    }

    suspend fun loadPlans(): List<PlanDto> {
        return when (val res = api.plans()) {
            is ApiResult.Ok -> res.value
            is ApiResult.Err -> emptyList()
        }
    }

    suspend fun signOutBlockingForTests() = signOut()
}
