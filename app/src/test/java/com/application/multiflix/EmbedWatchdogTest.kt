package com.application.multiflix

import com.application.multiflix.playback.EMBED_WATCHDOG_CHALLENGE_MS
import com.application.multiflix.playback.EMBED_WATCHDOG_MS
import com.application.multiflix.playback.EmbedStatus
import com.application.multiflix.playback.embedWatchdogTimeoutMs
import com.application.multiflix.playback.embedHasPlaybackEvidence
import com.application.multiflix.playback.embedWatchdogDue
import com.application.multiflix.playback.isCloudflareChallengeUrl
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmbedWatchdogTest {

    @Test
    fun cloudflareChallengeUrlsAreDetectedByHostOrPath() {
        assertTrue(isCloudflareChallengeUrl("challenges.cloudflare.com", "/turnstile/v0/api.js"))
        assertTrue(isCloudflareChallengeUrl("CHALLENGES.CLOUDFLARE.COM.", "/cdn-cgi/challenge-platform/x"))
        assertTrue(isCloudflareChallengeUrl("challenge-platform.com", "/h/b/orchestrate/chl_page/v1"))
        assertTrue(isCloudflareChallengeUrl("streambetter.example", "/cdn-cgi/challenge-platform/h/b/orchestrate"))

        assertFalse(isCloudflareChallengeUrl("streambetter.example", "/embed/abc"))
        assertFalse(isCloudflareChallengeUrl("cdn.example", "/video/master.m3u8"))
        assertFalse(isCloudflareChallengeUrl("cloudflare.com", "/"))
        assertFalse(isCloudflareChallengeUrl(null, null))
    }

    @Test
    fun playbackEvidenceAcceptsPlayingOrRealProgress() {
        assertFalse(embedHasPlaybackEvidence(false, null))
        assertTrue(embedHasPlaybackEvidence(true, null))
        assertFalse(
            embedHasPlaybackEvidence(
                false,
                EmbedStatus(positionSeconds = 0.0, durationSeconds = 3234.0, paused = true)
            )
        )
        assertTrue(
            embedHasPlaybackEvidence(
                false,
                EmbedStatus(positionSeconds = 12.5, durationSeconds = 3234.0, paused = true)
            )
        )
    }

    @Test
    fun watchdogWaitsWithoutEvidenceAndRespectsDismissal() {
        assertFalse(embedWatchdogDue(ready = true, hasEvidence = false, elapsedMs = 12_999L, dismissed = false))
        assertTrue(embedWatchdogDue(ready = true, hasEvidence = false, elapsedMs = EMBED_WATCHDOG_MS, dismissed = false))
        assertFalse(embedWatchdogDue(ready = true, hasEvidence = true, elapsedMs = 20_000L, dismissed = false))
        assertFalse(embedWatchdogDue(ready = false, hasEvidence = false, elapsedMs = 20_000L, dismissed = false))
        assertFalse(embedWatchdogDue(ready = true, hasEvidence = false, elapsedMs = 20_000L, dismissed = true))
    }

    @Test
    fun watchdogGivesChallengeAndProtectedHostsLongerGrace() {
        assertTrue(embedWatchdogTimeoutMs(challenge = false, protectedHost = false) == EMBED_WATCHDOG_MS)
        assertTrue(embedWatchdogTimeoutMs(challenge = true, protectedHost = false) == EMBED_WATCHDOG_CHALLENGE_MS)
        assertTrue(embedWatchdogTimeoutMs(challenge = false, protectedHost = true) == EMBED_WATCHDOG_CHALLENGE_MS)
        assertFalse(
            embedWatchdogDue(
                ready = true,
                hasEvidence = false,
                elapsedMs = 20_000L,
                dismissed = false,
                timeoutMs = EMBED_WATCHDOG_CHALLENGE_MS
            )
        )
        assertTrue(
            embedWatchdogDue(
                ready = true,
                hasEvidence = false,
                elapsedMs = EMBED_WATCHDOG_CHALLENGE_MS,
                dismissed = false,
                timeoutMs = EMBED_WATCHDOG_CHALLENGE_MS
            )
        )
    }
}
