package com.application.multiflix.core.auth

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.authDataStore by preferencesDataStore(name = "multiflix_dev_auth")

/** Local persistence of the dev session and the last entitlement (survives app restart; app id is dev). */
class AuthStorage(private val context: Context) {
    private val dataStore = context.authDataStore

    private object Keys {
        val ACCESS_TOKEN = stringPreferencesKey("access_token")
        val REFRESH_TOKEN = stringPreferencesKey("refresh_token")
        val EXPIRES_AT = longPreferencesKey("expires_at")
        val USER_ID = stringPreferencesKey("user_id")
        val EMAIL = stringPreferencesKey("email")

        val CACHED_TRIAL_EXPIRES = longPreferencesKey("cached_trial_expires")
        val CACHED_SUB_ACTIVE = booleanPreferencesKey("cached_sub_active")
        val CACHED_SUB_EXPIRES = longPreferencesKey("cached_sub_expires")
        val CACHED_PLAN = stringPreferencesKey("cached_plan")
        val CACHED_AT = longPreferencesKey("cached_at")
        val CACHED_TRIAL_KNOWN = booleanPreferencesKey("cached_trial_known")
        val CACHED_IS_ADMIN = booleanPreferencesKey("cached_is_admin")
    }

    suspend fun loadSession(): AuthSession? {
        val prefs = dataStore.data.first()
        val access = prefs[Keys.ACCESS_TOKEN] ?: return null
        val refresh = prefs[Keys.REFRESH_TOKEN] ?: return null
        return AuthSession(
            accessToken = access,
            refreshToken = refresh,
            expiresAtMs = prefs[Keys.EXPIRES_AT] ?: 0L,
            userId = prefs[Keys.USER_ID],
            email = prefs[Keys.EMAIL]
        )
    }

    suspend fun saveSession(session: AuthSession) {
        dataStore.edit { prefs ->
            prefs[Keys.ACCESS_TOKEN] = session.accessToken
            prefs[Keys.REFRESH_TOKEN] = session.refreshToken
            prefs[Keys.EXPIRES_AT] = session.expiresAtMs
            session.userId?.let { prefs[Keys.USER_ID] = it }
            session.email?.let { prefs[Keys.EMAIL] = it }
        }
    }

    suspend fun clearSession() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.ACCESS_TOKEN)
            prefs.remove(Keys.REFRESH_TOKEN)
            prefs.remove(Keys.EXPIRES_AT)
            prefs.remove(Keys.USER_ID)
            prefs.remove(Keys.EMAIL)
        }
    }

    data class CachedEntitlement(
        val trialExpiresAtMs: Long?,
        val subscriptionActive: Boolean,
        val subscriptionExpiresAtMs: Long?,
        val planCode: String?,
        val fetchedAtMs: Long,
        val trialKnown: Boolean,
        val isAdmin: Boolean = false
    )

    suspend fun saveEntitlement(dto: EntitlementDto, nowMs: Long) {
        dataStore.edit { prefs ->
            val trialMs = AuthTime.parseEpochMs(dto.trial?.trialExpiresAt)
            val subMs = AuthTime.parseEpochMs(dto.subscriptionExpiresAt)
            if (trialMs != null) prefs[Keys.CACHED_TRIAL_EXPIRES] = trialMs else prefs.remove(Keys.CACHED_TRIAL_EXPIRES)
            prefs[Keys.CACHED_TRIAL_KNOWN] = trialMs != null
            prefs[Keys.CACHED_SUB_ACTIVE] = dto.subscriptionActive
            if (subMs != null) prefs[Keys.CACHED_SUB_EXPIRES] = subMs else prefs.remove(Keys.CACHED_SUB_EXPIRES)
            if (dto.planCode != null) prefs[Keys.CACHED_PLAN] = dto.planCode else prefs.remove(Keys.CACHED_PLAN)
            prefs[Keys.CACHED_IS_ADMIN] = dto.isAdmin
            prefs[Keys.CACHED_AT] = nowMs
        }
    }

    suspend fun loadEntitlement(): CachedEntitlement? {
        val prefs = dataStore.data.first()
        val trialKnown = prefs[Keys.CACHED_TRIAL_KNOWN] ?: false
        val fetched = prefs[Keys.CACHED_AT] ?: return null
        if (!trialKnown && !prefs[Keys.CACHED_SUB_ACTIVE].orFalse()) return null
        return CachedEntitlement(
            trialExpiresAtMs = prefs[Keys.CACHED_TRIAL_EXPIRES],
            subscriptionActive = prefs[Keys.CACHED_SUB_ACTIVE] ?: false,
            subscriptionExpiresAtMs = prefs[Keys.CACHED_SUB_EXPIRES],
            planCode = prefs[Keys.CACHED_PLAN],
            fetchedAtMs = fetched,
            trialKnown = trialKnown,
            isAdmin = prefs[Keys.CACHED_IS_ADMIN] ?: false
        )
    }

    private fun Boolean?.orFalse(): Boolean = this == true
}
