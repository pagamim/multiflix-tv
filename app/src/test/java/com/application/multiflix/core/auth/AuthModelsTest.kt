package com.application.multiflix.core.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthModelsTest {
    @Test
    fun parsesSupabaseOffsetTimestamp() {
        val ms = AuthTime.parseEpochMs("2026-12-28T16:39:59.717705+00:00")
        assertEquals(1798475999717L, ms)
    }

    @Test
    fun parsesUtcZTimestampAndRejectsInvalid() {
        assertEquals(0L, AuthTime.parseEpochMs("1970-01-01T00:00:00Z"))
        assertNull(AuthTime.parseEpochMs(null))
        assertNull(AuthTime.parseEpochMs("not-a-date"))
    }

    @Test
    fun formatsRemainingTrialTime() {
        assertEquals("24h 00m", AuthTime.formatRemaining(86_400))
        assertEquals("1m", AuthTime.formatRemaining(1))
        assertEquals("0m", AuthTime.formatRemaining(0))
        assertEquals("0m", AuthTime.formatRemaining(-10))
    }

    @Test
    fun trialSnapshotGrantsAccessOnlyWhileTimeRemainsOrSubscriptionActive() {
        val trialActive = EntitlementSnapshot(
            hasAccess = true,
            subscriptionActive = false,
            planCode = null,
            subscriptionExpiresAtMs = null,
            trialExpiresAtMs = 100L,
            remainingTrialSeconds = 3600,
            loggedIn = false,
            email = null
        )
        assertTrue(trialActive.isTrialOnly)
        val expired = trialActive.copy(hasAccess = false, remainingTrialSeconds = 0)
        assertFalse(expired.hasAccess)
        assertFalse(expired.isTrialOnly)
        val subscriber = trialActive.copy(subscriptionActive = true, planCode = "dev_monthly")
        assertTrue(subscriber.hasAccess)
        assertFalse(subscriber.isTrialOnly)
        val admin = EntitlementSnapshot(
            hasAccess = true,
            subscriptionActive = false,
            planCode = null,
            subscriptionExpiresAtMs = null,
            trialExpiresAtMs = null,
            remainingTrialSeconds = 0,
            loggedIn = true,
            email = "multiflixadmin@multiflix.com",
            isAdmin = true
        )
        assertTrue(admin.hasAccess)
        assertFalse(admin.isTrialOnly)
    }

    @Test
    fun subscriptionWarningFiresWithin24hAndRearmsAfterIdleDismiss() {
        val now = 1_000_000_000L
        val in12h = now + 12L * 60L * 60L * 1000L
        val in48h = now + 48L * 60L * 60L * 1000L
        val before = now - 1_000L
        assertTrue(SubscriptionAlerts.shouldShowWarning(true, in12h, now, 0L))
        assertFalse(SubscriptionAlerts.shouldShowWarning(false, in12h, now, 0L))
        assertFalse(SubscriptionAlerts.shouldShowWarning(true, in48h, now, 0L))
        assertFalse(SubscriptionAlerts.shouldShowWarning(true, before, now, 0L))
        assertFalse(SubscriptionAlerts.shouldShowWarning(true, in12h, now, now - 60_000L))
        assertTrue(SubscriptionAlerts.shouldShowWarning(true, in12h, now, now - SubscriptionAlerts.IDLE_REARM_MS))
    }
}
