package com.application.multiflix.playback

import com.application.multiflix.i18n.l
import com.application.multiflix.domain.model.MediaType
import com.application.multiflix.domain.model.PlaybackAction
import com.application.multiflix.domain.repository.ContentRepository

/**
 * Playback policy for MultiFlix. The source's public player page is the entry point: the app
 * opens it in a hidden helper and reads its channel list and stream addresses in the page's
 * own context, then plays the stream in the native player. NativePlayback remains part of the
 * sealed model for sources that return a direct media URI themselves.
 */
class PlaybackResolver(private val contentRepository: ContentRepository) {
    fun websiteAction(
        canonicalId: String,
        title: String,
        posterUrl: String? = null,
        backdropUrl: String? = null,
        itemId: String? = null,
        mediaType: MediaType? = null,
        seasonNumber: Int? = null,
        episodeNumber: Int? = null
    ): PlaybackAction {
        val pageUrl = contentRepository.resolvePageUrl(canonicalId)
            ?: return PlaybackAction.Unavailable(l("A página de reprodução não está disponível na fonte ativa.", "The playback page is not available on the active source."))
        if (!pageUrl.startsWith("https://", ignoreCase = true)) {
            return PlaybackAction.Unavailable(l("A fonte ativa precisa usar HTTPS para abrir a reprodução.", "The active source must use HTTPS to open playback."))
        }
        return PlaybackAction.OpenSourcePage(
            pageUri = pageUrl,
            title = title,
            posterUrl = posterUrl,
            backdropUrl = backdropUrl,
            itemId = itemId,
            mediaType = mediaType,
            seasonNumber = seasonNumber,
            episodeNumber = episodeNumber
        )
    }
}
