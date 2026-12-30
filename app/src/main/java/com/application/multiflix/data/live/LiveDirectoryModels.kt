package com.application.multiflix.data.live

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

data class LiveEmbed(
    val provider: String,
    val quality: String,
    val url: String
) {
    val isHttps: Boolean get() = url.startsWith("https://", ignoreCase = true)
    val playable: Boolean get() = isHttps && url.isNotBlank()
}

data class LiveGuideProgramme(
    val title: String,
    val description: String?,
    val startMs: Long,
    val stopMs: Long,
    val formattedTime: String?,
    val imageUrl: String?
) {
    fun progress(nowMs: Long): Float {
        val total = (stopMs - startMs).coerceAtLeast(1L)
        return ((nowMs - startMs).toFloat() / total.toFloat()).coerceIn(0f, 1f)
    }
}

data class LiveDirectoryChannel(
    val id: String,
    val name: String,
    val description: String?,
    val logoUrl: String?,
    val category: String,
    val embeds: List<LiveEmbed>,
    val now: LiveGuideProgramme?,
    val next: LiveGuideProgramme?
) {
    val playable: Boolean get() = embeds.any { it.playable }
    val hasEpg: Boolean get() = now != null || next != null
}

enum class LiveMatchStatus {
    LIVE,
    UPCOMING,
    FINISHED,
    UNKNOWN
}

data class LiveDirectoryMatch(
    val id: String,
    val title: String,
    val description: String?,
    val posterUrl: String?,
    val category: String?,
    val competition: String?,
    val startMs: Long,
    val status: LiveMatchStatus,
    val popular: Boolean,
    val embeds: List<LiveEmbed>
) {
    val playable: Boolean get() = embeds.any { it.playable }
}

/** One selectable live item handed to the in-app embed player. */
data class LiveEmbedItem(
    val id: String,
    val title: String,
    val subtitle: String?,
    val logoUrl: String?,
    val embeds: List<LiveEmbed>
) {
    val playableEmbeds: List<LiveEmbed> get() = embeds.filter { it.playable }
    val playable: Boolean get() = playableEmbeds.isNotEmpty()
}

fun liveChannelCategories(channels: List<LiveDirectoryChannel>): List<String> {
    val preferred = listOf(
        "Canais Abertos",
        "Esportes",
        "Filmes e Séries",
        "Entretenimento",
        "Documentários",
        "Infantil",
        "Notícias"
    )
    val present = channels.map { it.category.trim() }.filter { it.isNotEmpty() }.distinct()
    return present.sortedWith(
        compareBy<String> { category ->
            preferred.indexOfFirst { it.equals(category, ignoreCase = true) }.let {
                if (it < 0) preferred.size else it
            }
        }.thenBy { it.lowercase() }
    )
}

fun liveSportChannels(channels: List<LiveDirectoryChannel>): List<LiveDirectoryChannel> =
    channels.filter { it.category.equals("Esportes", ignoreCase = true) }

@Serializable
internal data class DirectoryEmbedDto(
    val provider: String = "",
    val quality: String = "",
    @SerialName("embed_url") val embedUrl: String = ""
)

@Serializable
internal data class DirectoryEpgSlotDto(
    val title: String = "",
    val description: String? = null,
    @SerialName("formatted_time") val formattedTime: String? = null,
    @SerialName("start_time") val startTime: Long? = null,
    @SerialName("end_time") val endTime: Long? = null,
    val image: String? = null
)

@Serializable
internal data class DirectoryEpgDto(
    val current: DirectoryEpgSlotDto? = null,
    val next: DirectoryEpgSlotDto? = null
)

@Serializable
internal data class DirectoryChannelDto(
    val id: String = "",
    val name: String = "",
    val description: String? = null,
    @SerialName("logo_url") val logoUrl: String? = null,
    val category: String = "",
    val embeds: List<DirectoryEmbedDto> = emptyList(),
    val epg: DirectoryEpgDto? = null
)

@Serializable
internal data class DirectoryChannelsEnvelope(
    val success: Boolean = false,
    val data: List<DirectoryChannelDto>? = null,
    val total: Int? = null,
    val error: String? = null
)

@Serializable
internal data class DirectoryMatchDto(
    val id: String = "",
    val title: String = "",
    val description: String? = null,
    val poster: String? = null,
    val category: String? = null,
    val competition: String? = null,
    @SerialName("start_time") val startTime: String? = null,
    @SerialName("start_timestamp") val startTimestamp: Long? = null,
    val status: String = "",
    val popular: Boolean = false,
    val embeds: List<DirectoryEmbedDto> = emptyList()
)

@Serializable
internal data class DirectoryMatchesEnvelope(
    val success: Boolean = false,
    val data: List<DirectoryMatchDto>? = null,
    val total: Int? = null,
    val error: String? = null
)
