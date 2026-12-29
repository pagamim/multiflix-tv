package com.application.multiflix.playback

/**
 * Pure rules of the selectable seek timeline in the player (premium seek experience).
 *
 * Interaction model:
 * - Precision seek: each Left/Right tap moves the selected position 5 seconds.
 * - Hold seek: after [SEEK_HOLD_START_DELAY_MS] the movement accelerates through
 *   [SEEK_ACCELERATION_STAGES] (seconds of content per second held), driven by a timer,
 *   not by the number of key-repeat events.
 * - The selected position is always clamped to the content bounds (never before 0:00 and
 *   never past the end guard). The selected position is a preview until confirmed (OK);
 *   Back cancels and restores the original position.
 * - Quick navigation (Up inside the seek overlay) jumps the preview to 0:00 or to the end
 *   guard; the user still confirms with OK, so an endpoint jump is never accidental.
 * - An ordinary timeline adjustment auto-confirms after [SEEK_AUTO_CONFIRM_MS] with no
 *   input; auto-confirm never runs while the quick-navigation area is open.
 */
internal const val SEEK_OVERLAY_STEP_SECONDS = 5
internal const val SEEK_HOLD_START_DELAY_MS = 450L
internal const val SEEK_TICK_MS = 100L
internal const val SEEK_AUTO_CONFIRM_MS = 6_000L
internal const val SEEK_END_GUARD_MS = 500L

/** One acceleration stage while Left/Right is held inside the seek overlay. */
internal data class SeekAccelerationStage(
    val minHoldMs: Long,
    val secondsPerSecond: Int
)

internal val SEEK_ACCELERATION_STAGES: List<SeekAccelerationStage> = listOf(
    SeekAccelerationStage(minHoldMs = 0L, secondsPerSecond = 20),
    SeekAccelerationStage(minHoldMs = 1_000L, secondsPerSecond = 120),
    SeekAccelerationStage(minHoldMs = 1_900L, secondsPerSecond = 480),
    SeekAccelerationStage(minHoldMs = 3_000L, secondsPerSecond = 1_800)
)

/**
 * Standard keyboard hold (outside the selectable timeline) keeps 1-second precision steps
 * for the first second, then grows the step so a long hold reaches distant positions
 * quickly. The steps are driven by a timer, not by key-repeat events.
 */
internal data class KeyboardHoldStage(
    val minHoldMs: Long,
    val stepSeconds: Int
)

internal val KEYBOARD_HOLD_STAGES: List<KeyboardHoldStage> = listOf(
    KeyboardHoldStage(minHoldMs = 0L, stepSeconds = 1),
    KeyboardHoldStage(minHoldMs = 1_200L, stepSeconds = 2),
    KeyboardHoldStage(minHoldMs = 2_500L, stepSeconds = 5),
    KeyboardHoldStage(minHoldMs = 4_000L, stepSeconds = 10)
)

/** Zero-based index of the standard hold stage for how long the key has been held. */
internal fun keyboardHoldStageIndex(heldMs: Long): Int =
    KEYBOARD_HOLD_STAGES.indexOfLast { heldMs >= it.minHoldMs }.coerceAtLeast(0)

/** Seconds added by one standard hold tick for how long the key has been held. */
internal fun keyboardHoldStepSeconds(heldMs: Long): Int =
    KEYBOARD_HOLD_STAGES[keyboardHoldStageIndex(heldMs)].stepSeconds

/** Zero-based index of the acceleration stage for how long the key has been held. */
internal fun seekAccelerationStageIndex(heldMs: Long): Int =
    SEEK_ACCELERATION_STAGES.indexOfLast { heldMs >= it.minHoldMs }.coerceAtLeast(0)

internal fun seekSecondsPerSecond(stageIndex: Int): Int =
    SEEK_ACCELERATION_STAGES[stageIndex.coerceIn(0, SEEK_ACCELERATION_STAGES.lastIndex)].secondsPerSecond

/** Content seconds moved in one timer tick for the stage (always at least 1 second). */
internal fun seekTickStepSeconds(stageIndex: Int, tickMs: Long = SEEK_TICK_MS): Int {
    val rate = seekSecondsPerSecond(stageIndex)
    return ((rate.toLong() * tickMs + 999) / 1000).toInt().coerceAtLeast(1)
}

/** Keeps a target between 0:00 and the end guard (duration minus a small safety margin). */
internal fun clampSeekTargetMs(
    targetMs: Long,
    durationMs: Long,
    guardMs: Long = SEEK_END_GUARD_MS
): Long {
    if (durationMs <= 0L) return 0L
    val max = (durationMs - guardMs).coerceAtLeast(0L)
    return targetMs.coerceIn(0L, max)
}

/** Moves the selected position one step (direction -1 or +1), clamped to the content. */
internal fun seekTargetAfterStep(
    currentMs: Long,
    direction: Int,
    stepMs: Long,
    durationMs: Long
): Long {
    val dir = if (direction < 0) -1 else 1
    return clampSeekTargetMs(currentMs + dir * stepMs, durationMs)
}

/** Quick navigation target: index 0 = beginning, any other index = end. */
internal fun seekQuickNavTargetMs(index: Int, durationMs: Long): Long =
    if (index <= 0) 0L else clampSeekTargetMs(durationMs, durationMs)

/** Visual acceleration level (1..4 chevrons) while holding; 0 when not moving. */
internal fun seekSpeedLevel(stageIndex: Int, holding: Boolean): Int =
    if (!holding) 0 else (stageIndex + 1).coerceIn(1, 4)

/** True when an ordinary preview should commit because the user stopped giving input. */
internal fun seekAutoConfirmDue(
    idleMs: Long,
    quickNavOpen: Boolean,
    holding: Boolean,
    timeoutMs: Long = SEEK_AUTO_CONFIRM_MS
): Boolean = !quickNavOpen && !holding && idleMs >= timeoutMs
