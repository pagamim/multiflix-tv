package com.application.multiflix

import com.application.multiflix.playback.SEEK_OVERLAY_STEP_SECONDS
import com.application.multiflix.playback.clampSeekTargetMs
import com.application.multiflix.playback.keyboardHoldStepSeconds
import com.application.multiflix.playback.seekAccelerationStageIndex
import com.application.multiflix.playback.seekAutoConfirmDue
import com.application.multiflix.playback.seekQuickNavTargetMs
import com.application.multiflix.playback.seekSecondsPerSecond
import com.application.multiflix.playback.seekSpeedLevel
import com.application.multiflix.playback.seekTargetAfterStep
import com.application.multiflix.playback.seekTickStepSeconds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeekExperienceTest {

    @Test
    fun precisionStepIsFiveSecondsAndStaysInsideBounds() {
        assertEquals(5, SEEK_OVERLAY_STEP_SECONDS)
        assertEquals(15_000L, seekTargetAfterStep(currentMs = 10_000L, direction = 1, stepMs = 5_000L, durationMs = 120_000L))
        assertEquals(5_000L, seekTargetAfterStep(currentMs = 10_000L, direction = -1, stepMs = 5_000L, durationMs = 120_000L))
        assertEquals(0L, seekTargetAfterStep(currentMs = 2_000L, direction = -1, stepMs = 5_000L, durationMs = 120_000L))
        assertEquals(119_500L, seekTargetAfterStep(currentMs = 119_000L, direction = 1, stepMs = 5_000L, durationMs = 120_000L))
        assertEquals(119_500L, clampSeekTargetMs(999_999L, durationMs = 120_000L))
    }

    @Test
    fun holdAccelerationGrowsWithTimeHeld() {
        assertEquals(0, seekAccelerationStageIndex(0L))
        assertEquals(0, seekAccelerationStageIndex(999L))
        assertEquals(1, seekAccelerationStageIndex(1_000L))
        assertEquals(2, seekAccelerationStageIndex(1_900L))
        assertEquals(3, seekAccelerationStageIndex(3_000L))
        assertEquals(3, seekAccelerationStageIndex(60_000L))
        assertEquals(20, seekSecondsPerSecond(0))
        assertEquals(1_800, seekSecondsPerSecond(3))
        assertEquals(2, seekTickStepSeconds(0))
        assertEquals(180, seekTickStepSeconds(3))
        assertTrue(seekTickStepSeconds(3) > seekTickStepSeconds(1))
        assertTrue(seekTickStepSeconds(1) > seekTickStepSeconds(0))
    }

    @Test
    fun standardHoldKeepsPrecisionThenAccelerates() {
        assertEquals(1, keyboardHoldStepSeconds(0L))
        assertEquals(1, keyboardHoldStepSeconds(450L))
        assertEquals(1, keyboardHoldStepSeconds(1_199L))
        assertEquals(2, keyboardHoldStepSeconds(1_200L))
        assertEquals(2, keyboardHoldStepSeconds(2_499L))
        assertEquals(5, keyboardHoldStepSeconds(2_500L))
        assertEquals(5, keyboardHoldStepSeconds(3_999L))
        assertEquals(10, keyboardHoldStepSeconds(4_000L))
        assertEquals(10, keyboardHoldStepSeconds(60_000L))
    }

    @Test
    fun quickNavigationTargetsBeginningAndEnd() {
        assertEquals(0L, seekQuickNavTargetMs(0, durationMs = 100_000L))
        assertEquals(99_500L, seekQuickNavTargetMs(1, durationMs = 100_000L))
    }

    @Test
    fun speedLevelShowsChevronsOnlyWhileHolding() {
        assertEquals(0, seekSpeedLevel(3, holding = false))
        assertEquals(1, seekSpeedLevel(0, holding = true))
        assertEquals(2, seekSpeedLevel(1, holding = true))
        assertEquals(4, seekSpeedLevel(3, holding = true))
    }

    @Test
    fun autoConfirmWaitsAndNeverRunsInQuickNavigation() {
        assertFalse(seekAutoConfirmDue(0L, quickNavOpen = false, holding = false))
        assertFalse(seekAutoConfirmDue(5_999L, quickNavOpen = false, holding = false))
        assertTrue(seekAutoConfirmDue(6_000L, quickNavOpen = false, holding = false))
        assertFalse(seekAutoConfirmDue(60_000L, quickNavOpen = true, holding = false))
        assertFalse(seekAutoConfirmDue(60_000L, quickNavOpen = false, holding = true))
    }

    @Test
    fun veryShortAndUnknownDurationStayAtBeginning() {
        assertEquals(0L, clampSeekTargetMs(5_000L, durationMs = 300L))
        assertEquals(0L, seekTargetAfterStep(0L, direction = 1, stepMs = 5_000L, durationMs = 300L))
        assertEquals(0L, seekQuickNavTargetMs(1, durationMs = 300L))
        assertEquals(0L, clampSeekTargetMs(5_000L, durationMs = 0L))
    }
}
