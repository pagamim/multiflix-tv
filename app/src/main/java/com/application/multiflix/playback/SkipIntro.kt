package com.application.multiflix.playback

import com.application.multiflix.core.database.IntroSegmentEntity

/**
 * Pure rules of Phase 1 Skip Intro (manual start/end timestamps, stored locally).
 * The player computes playback position and shows the UI; these helpers keep the
 * content key, active-window and mark rules deterministic and unit-testable.
 */
internal const val INTRO_MIN_SEGMENT_SECONDS = 2.0
internal const val INTRO_MIN_WINDOW_SECONDS = 1.0
internal const val INTRO_END_MARGIN_SECONDS = 0.5

/** Stable local key for one movie or episode (item id, falling back to page URI). */
internal fun buildIntroContentKey(
    itemId: String?,
    pageUri: String,
    seasonNumber: Int?,
    episodeNumber: Int?
): String = buildString {
    append(itemId ?: pageUri)
    if (seasonNumber != null && episodeNumber != null) {
        append(":S${seasonNumber}E${episodeNumber}")
    }
}

/** True when the playback position is inside a valid saved intro segment. */
internal fun isIntroSegmentActive(
    segment: IntroSegmentEntity?,
    positionSeconds: Double
): Boolean = segment != null &&
    segment.endSeconds > segment.startSeconds + INTRO_MIN_WINDOW_SECONDS &&
    positionSeconds >= segment.startSeconds &&
    positionSeconds < segment.endSeconds - INTRO_END_MARGIN_SECONDS

/**
 * Builds the manual segment from the pending start point and the current position.
 * Returns null when either point is invalid or the segment is shorter than 2 seconds.
 */
internal fun buildManualIntroSegment(
    contentKey: String,
    markStartSeconds: Double?,
    positionSeconds: Double,
    nowMillis: Long
): IntroSegmentEntity? {
    if (markStartSeconds == null || markStartSeconds < 0.0 || positionSeconds < 0.0) return null
    val start = minOf(markStartSeconds, positionSeconds)
    val end = maxOf(markStartSeconds, positionSeconds)
    if (end - start < INTRO_MIN_SEGMENT_SECONDS) return null
    return IntroSegmentEntity(
        contentKey = contentKey,
        startSeconds = start,
        endSeconds = end,
        source = "manual",
        updatedAt = nowMillis
    )
}

/** Seek target in milliseconds for skipping to the end of the saved segment. */
internal fun introSkipTargetMs(segment: IntroSegmentEntity): Long? =
    if (segment.endSeconds > segment.startSeconds) {
        (segment.endSeconds * 1000.0).toLong().coerceAtLeast(0L)
    } else {
        null
    }
