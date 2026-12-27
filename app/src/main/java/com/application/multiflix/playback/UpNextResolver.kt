package com.application.multiflix.playback

import com.application.multiflix.i18n.l
import com.application.multiflix.domain.model.Episode
import com.application.multiflix.domain.model.MediaType
import com.application.multiflix.domain.model.PlaybackAction
import com.application.multiflix.domain.repository.ContentRepository
import kotlinx.coroutines.CancellationException

/** The next automatic playback offered by the 5-second autoplay countdown at the end of a video. */
data class UpNextPlay(
    val action: PlaybackAction.OpenSourcePage,
    /** Short label of the offer: "Próximo episódio" or "Sugestão do Mais assistidos". */
    val heading: String,
    /** Title shown on the countdown card. */
    val title: String
)

/**
 * Autoplay policy:
 * 1. Series episode with a known season and episode: the next episode in order (next episode
 *    number of the same season, or the first episode of the following season).
 * 2. Otherwise (last episode, movie, or series opened from its series page): a suggestion from
 *    the "Mais assistidos" home row, same type first (series for series, movie for movie).
 */
class UpNextResolver(
    private val content: ContentRepository,
    private val playback: PlaybackResolver
) {
    suspend fun resolve(current: PlaybackAction.OpenSourcePage): UpNextPlay? {
        val itemId = current.itemId ?: return null
        val type = current.mediaType ?: return null
        if (type == MediaType.SERIES && current.seasonNumber != null && current.episodeNumber != null) {
            nextEpisode(current, itemId)?.let { return it }
        }
        return suggestion(current, itemId, type)
    }

    private suspend fun nextEpisode(
        current: PlaybackAction.OpenSourcePage,
        itemId: String
    ): UpNextPlay? {
        val details = try {
            content.getDetails(itemId)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return null
        }
        val episodes = details.seasons.flatMap { it.episodes }
            .sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
        val index = episodes.indexOfFirst {
            it.seasonNumber == current.seasonNumber && it.episodeNumber == current.episodeNumber
        }
        val next = episodes.getOrNull(index + 1) ?: return null
        val title = "${details.item.title} · T${next.seasonNumber} E${next.episodeNumber}"
        val action = playback.websiteAction(
            canonicalId = next.id,
            title = title,
            posterUrl = details.item.posterUrl ?: current.posterUrl,
            backdropUrl = details.item.backdropUrl ?: current.backdropUrl ?: next.thumbnailUrl,
            itemId = itemId,
            mediaType = MediaType.SERIES,
            seasonNumber = next.seasonNumber,
            episodeNumber = next.episodeNumber
        ) as? PlaybackAction.OpenSourcePage ?: return null
        return UpNextPlay(action = action, heading = l("Próximo episódio", "Next episode"), title = title)
    }

    private suspend fun suggestion(
        current: PlaybackAction.OpenSourcePage,
        itemId: String,
        type: MediaType
    ): UpNextPlay? {
        val home = try {
            content.peekHome() ?: content.getHome()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return null
        }
        val row = home.rows.firstOrNull { it.id == MOST_WATCHED_ROW_ID }
            ?: home.rows.firstOrNull { it.title.contains("mais assistidos", ignoreCase = true) }
            ?: return null
        val items = row.items
        if (items.isEmpty()) return null
        // Start after the current title so a series of suggestions does not repeat the same pick.
        val start = items.indexOfFirst { it.id == itemId }
        val rotated = if (start >= 0) items.drop(start + 1) + items.take(start) else items
        val pick = rotated.firstOrNull { it.id != itemId && it.type == type }
            ?: rotated.firstOrNull { it.id != itemId }
            ?: return null
        if (pick.type == MediaType.SERIES) {
            val episode = firstEpisode(pick.id)
            if (episode != null) {
                val title = "${pick.title} · T${episode.seasonNumber} E${episode.episodeNumber}"
                val action = playback.websiteAction(
                    canonicalId = episode.id,
                    title = title,
                    posterUrl = pick.posterUrl,
                    backdropUrl = pick.backdropUrl ?: episode.thumbnailUrl,
                    itemId = pick.id,
                    mediaType = MediaType.SERIES,
                    seasonNumber = episode.seasonNumber,
                    episodeNumber = episode.episodeNumber
                ) as? PlaybackAction.OpenSourcePage
                if (action != null) return UpNextPlay(action = action, heading = SUGGESTION_HEADING, title = title)
            }
        }
        val action = playback.websiteAction(
            canonicalId = pick.id,
            title = pick.title,
            posterUrl = pick.posterUrl,
            backdropUrl = pick.backdropUrl,
            itemId = pick.id,
            mediaType = pick.type
        ) as? PlaybackAction.OpenSourcePage ?: return null
        return UpNextPlay(action = action, heading = SUGGESTION_HEADING, title = pick.title)
    }

    private suspend fun firstEpisode(seriesId: String): Episode? {
        val details = try {
            content.getDetails(seriesId)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return null
        }
        return details.seasons.flatMap { it.episodes }
            .minWithOrNull(compareBy({ it.seasonNumber }, { it.episodeNumber }))
    }

    companion object {
        const val MOST_WATCHED_ROW_ID = "source:mais-assistidos"
        val SUGGESTION_HEADING: String get() = l("Sugestão do Mais assistidos", "Most watched suggestion")
    }
}
