package com.application.multiflix.core.auth

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.OffsetDateTime

/** Session returned by Supabase Auth token endpoints (stored locally for the dev app). */
data class AuthSession(
    val accessToken: String,
    val refreshToken: String,
    val expiresAtMs: Long,
    val userId: String?,
    val email: String?
)

@Serializable
data class UserMetadataDto(
    @SerialName("active_device_hash") val activeDeviceHash: String? = null,
    @SerialName("active_device_name") val activeDeviceName: String? = null
)

@Serializable
data class AuthUserDto(
    val id: String = "",
    val email: String? = null,
    @SerialName("email_confirmed_at") val emailConfirmedAt: String? = null,
    @SerialName("user_metadata") val userMetadata: UserMetadataDto? = null
)

@Serializable
data class AuthTokenDto(
    @SerialName("access_token") val accessToken: String = "",
    @SerialName("refresh_token") val refreshToken: String = "",
    @SerialName("expires_in") val expiresIn: Long = 3600,
    @SerialName("expires_at") val expiresAt: Long? = null,
    val user: AuthUserDto? = null
)

@Serializable
data class TrialInfoDto(
    val state: String? = null,
    @SerialName("server_time") val serverTime: String? = null,
    @SerialName("trial_started_at") val trialStartedAt: String? = null,
    @SerialName("trial_expires_at") val trialExpiresAt: String? = null,
    @SerialName("remaining_seconds") val remainingSeconds: Long = 0
)

@Serializable
data class EntitlementDto(
    val authenticated: Boolean = false,
    @SerialName("user_id") val userId: String? = null,
    @SerialName("subscription_active") val subscriptionActive: Boolean = false,
    @SerialName("plan_code") val planCode: String? = null,
    @SerialName("subscription_expires_at") val subscriptionExpiresAt: String? = null,
    val trial: TrialInfoDto? = null,
    @SerialName("is_admin") val isAdmin: Boolean = false,
    @SerialName("server_time") val serverTime: String? = null
)

@Serializable
data class DeviceSessionDto(
    val active: Boolean = false,
    val blocked: Boolean = false,
    val reason: String? = null,
    @SerialName("active_device_name") val activeDeviceName: String? = null,
    @SerialName("claimed_at") val claimedAt: String? = null
)

@Serializable
data class PlanDto(
    val code: String,
    val name: String = "",
    @SerialName("duration_days") val durationDays: Int = 0,
    @SerialName("price_brl_cents") val priceBrlCents: Int? = null,
    @SerialName("price_eur_cents") val priceEurCents: Int? = null,
    val recurring: Boolean = false,
    val active: Boolean = true
)

/** Entitlement snapshot used by the auth gate. */
data class EntitlementSnapshot(
    val hasAccess: Boolean,
    val subscriptionActive: Boolean,
    val planCode: String?,
    val subscriptionExpiresAtMs: Long?,
    val trialExpiresAtMs: Long?,
    val remainingTrialSeconds: Long,
    val loggedIn: Boolean,
    val email: String?,
    val isAdmin: Boolean = false,
    val fromCache: Boolean = false
) {
    val isTrialOnly: Boolean get() = hasAccess && !subscriptionActive && !isAdmin
}

/** Rules for the paid-subscription expiry warning popup (shown immediately inside 24 h). */
object SubscriptionAlerts {
    const val WARNING_WINDOW_MS = 24L * 60L * 60L * 1000L

    fun isExpiringWithin24h(active: Boolean, expiresAtMs: Long?, nowMs: Long): Boolean =
        active && expiresAtMs != null && expiresAtMs > nowMs && expiresAtMs - nowMs <= WARNING_WINDOW_MS

    fun shouldShowWarning(
        active: Boolean,
        expiresAtMs: Long?,
        nowMs: Long,
        dismissed: Boolean
    ): Boolean = !dismissed && isExpiringWithin24h(active, expiresAtMs, nowMs)
}

/** Server-free helpers for Supabase ISO timestamps ("2026-12-28T16:39:59.717705+00:00" or Z). */
object AuthTime {
    fun parseEpochMs(iso: String?): Long? {
        if (iso.isNullOrBlank()) return null
        return runCatching { OffsetDateTime.parse(iso).toInstant().toEpochMilli() }
            .recoverCatching { Instant.parse(iso).toEpochMilli() }
            .getOrNull()
    }

    fun formatRemaining(seconds: Long): String {
        val totalMinutes = (seconds.coerceAtLeast(0L) + 59L) / 60L
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return if (hours > 0) "${hours}h ${minutes.toString().padStart(2, '0')}m" else "${minutes}m"
    }
}
