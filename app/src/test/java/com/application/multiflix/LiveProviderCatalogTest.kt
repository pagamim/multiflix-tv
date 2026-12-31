package com.application.multiflix

import com.application.multiflix.data.live.LIVE_PROVIDER_PRIMARY
import com.application.multiflix.data.live.LIVE_PROVIDER_SECONDARY
import com.application.multiflix.data.live.LIVE_PROVIDER_TERTIARY
import com.application.multiflix.data.live.LiveDirectoryChannel
import com.application.multiflix.data.live.LiveDirectoryMatch
import com.application.multiflix.data.live.LiveMatchStatus
import com.application.multiflix.data.live.LiveProvider
import com.application.multiflix.data.live.LiveSecondaryCatalog
import com.application.multiflix.data.live.LiveStream
import com.application.multiflix.data.live.LiveStreamProbe
import com.application.multiflix.data.live.LiveTertiaryCatalog
import com.application.multiflix.data.live.LiveDirectoryRepository
import com.application.multiflix.data.live.rankSportsDirectory
import com.application.multiflix.data.live.SecondaryChannel
import com.application.multiflix.data.live.SecondaryEvent
import com.application.multiflix.data.live.SecondaryOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveProviderCatalogTest {

    @Test
    fun parseChannelsBuildsPrimaryProviderAndFiltersNonHttps() {
        val raw = """
            {
              "success": true,
              "data": [
                {
                  "id": "globo",
                  "name": "Globo",
                  "category": "Canais Abertos",
                  "logo_url": "https://cdn.example/globo.png",
                  "embeds": [
                    {"provider": "Globo São Paulo", "quality": "FULL HD", "embed_url": "https://rdcanais.pro/globosp"},
                    {"provider": "Insecure", "quality": "HD", "embed_url": "http://insecure.example/globo"}
                  ]
                }
              ]
            }
        """.trimIndent()
        val channels = LiveDirectoryRepository.parseChannels(raw)
        assertEquals(1, channels.size)
        val channel = channels.single()
        assertEquals("Globo", channel.name)
        assertEquals(1, channel.providers.size)
        val provider = channel.providers.single()
        assertEquals(LIVE_PROVIDER_PRIMARY, provider.key)
        assertEquals(listOf("Globo São Paulo"), provider.playableStreams.map { it.label })
        assertEquals("FULL HD", provider.playableStreams.single().quality)
        assertTrue(channel.playable)
    }

    @Test
    fun glodoRegionalsBecomeLazySecondaryFeedsAndNonRegionalChildrenDoNot() {
        val primary = channel(
            id = "globo",
            name = "Globo",
            providers = listOf(
                LiveProvider(
                    key = LIVE_PROVIDER_PRIMARY,
                    streams = listOf(LiveStream("Globo São Paulo", "FULL HD", "https://primary.example/globosp"))
                )
            )
        )
        val secondary = listOf(
            secondaryChannel("1", "Assistir Globo SP ao vivo online", "https://secondary.example/canal/globo-sp-ao-vivo/"),
            secondaryChannel("2", "Assistir Globo RJ ao vivo online", "https://secondary.example/canal/globo-rj-ao-vivo/"),
            secondaryChannel("3", "Assistir Globo News ao vivo online", "https://secondary.example/canal/globo-news-ao-vivo/"),
            secondaryChannel("4", "Assistir Sportv ao vivo online", "https://secondary.example/canal/sportv-ao-vivo/")
        )

        val merged = LiveSecondaryCatalog.mergeChannels(listOf(primary), secondary)
        val providers = merged.single().providers
        assertEquals(2, providers.size)
        assertEquals(LIVE_PROVIDER_PRIMARY, providers[0].key)
        val link2 = providers[1]
        assertEquals(LIVE_PROVIDER_SECONDARY, link2.key)
        assertTrue(link2.needsResolve)
        assertEquals(
            listOf("Globo RJ", "Globo SP"),
            link2.lazyFeeds.map { it.label }.sorted()
        )
        assertFalse(link2.lazyFeeds.any { it.label.contains("News") })
        assertTrue(link2.lazyFeeds.all { it.url.startsWith("https://secondary.example/") })
    }

    @Test
    fun exactSecondaryChannelMatchesAndRegionalRules() {
        assertTrue(LiveSecondaryCatalog.matchesRegionalChild("Globo", "Globo SP"))
        assertTrue(LiveSecondaryCatalog.matchesRegionalChild("Globo", "Globo Rio de Janeiro"))
        assertFalse(LiveSecondaryCatalog.matchesRegionalChild("Globo", "Globo News"))
        assertFalse(LiveSecondaryCatalog.matchesRegionalChild("Globo", "Globo Novelas"))
        assertFalse(LiveSecondaryCatalog.matchesRegionalChild("Sportv", "Sportv 2"))

        val primary = channel(
            id = "sportv",
            name = "Sportv",
            providers = listOf(
                LiveProvider(
                    key = LIVE_PROVIDER_PRIMARY,
                    streams = listOf(LiveStream("Servidor Premium", "FULL HD", "https://primary.example/sportv"))
                )
            )
        )
        val merged = LiveSecondaryCatalog.mergeChannels(
            listOf(primary),
            listOf(secondaryChannel("9", "Assistir Sportv ao vivo online", "https://secondary.example/canal/sportv-ao-vivo/"))
        )
        assertEquals(2, merged.single().providers.size)
        assertEquals("Sportv", merged.single().providers[1].lazyFeeds.single().label)
    }

    @Test
    fun playerOptionsAreHttpsOnlyDeduplicatedAndSkipProtectedHosts() {
        val html = """
            <section>
              <button type="button" data-player-url="https://rdcanais.pro/sportv">▶ Assistir Sportv</button>
              <button type="button" data-player-url="https://rdcanais.pro/sportv">Opção 1</button>
              <button type="button" data-player-url="https://11fbec48f0c5040050899e0fc9278bf7.ebtv2.lat/sportv">Opção 3</button>
              <button type="button" data-player-url="http://insecure.example/sportv">Opção 4</button>
              <button type="button" data-player-url="https://v1.rdembed.online/sportv">Opção 5</button>
              <button type="button" data-player-url="https://embedzaum.st/espn">Opção 6</button>
            </section>
        """.trimIndent()
        val options = LiveSecondaryCatalog.parsePlayerOptions(html)
        assertEquals(
            listOf(
                "https://rdcanais.pro/sportv",
                "https://embedzaum.st/espn"
            ),
            options.map { it.url }
        )
    }

    @Test
    fun supportedPlayerUrlBlocksProtectedHostsOnly() {
        assertFalse(LiveSecondaryCatalog.isSupportedPlayerUrl("https://11fbec48f0c5040050899e0fc9278bf7.ebtv2.lat/sportv"))
        assertFalse(LiveSecondaryCatalog.isSupportedPlayerUrl("https://ebtv2.lat/sportv"))
        assertFalse(LiveSecondaryCatalog.isSupportedPlayerUrl("https://v1.rdembed.online/globosp"))
        assertTrue(LiveSecondaryCatalog.isSupportedPlayerUrl("https://rdcanais.pro/globosp"))
        assertTrue(LiveSecondaryCatalog.isSupportedPlayerUrl("https://embedzaum.st/espn4"))
        assertTrue(LiveSecondaryCatalog.isSupportedPlayerUrl("https://nphd.bar/tv/pt_eleven3"))
        assertTrue(LiveSecondaryCatalog.isSupportedPlayerUrl("https://ebtv2.lat.evil.example/stream"))
    }

    @Test
    fun eventMergeMatchesTeamOrderIgnoringDateAndAddsFeedLabels() {
        assertEquals(
            LiveSecondaryCatalog.eventMatchKey("Assistir Benfica x Sporting ao vivo online 30/12/2026"),
            LiveSecondaryCatalog.eventMatchKey("Sporting x Benfica")
        )
        val primary = LiveDirectoryMatch(
            id = "m1",
            title = "Benfica x Sporting",
            description = null,
            posterUrl = null,
            category = "Futebol",
            competition = "Liga Portugal",
            startMs = 1_700_000_000_000L,
            status = LiveMatchStatus.LIVE,
            popular = true,
            providers = listOf(
                LiveProvider(
                    key = LIVE_PROVIDER_PRIMARY,
                    streams = listOf(
                        LiveStream("ESPN 3", "HD", "https://embedzaum.st/benfica-x-sporting-1"),
                        LiveStream("Benfica TV", "HD", "https://embedzaum.st/benfica-x-sporting-2")
                    )
                )
            )
        )
        val event = SecondaryEvent(
            id = "e1",
            title = "Assistir Benfica x Sporting ao vivo online 30/12/2026",
            pageUrl = "https://secondary.example/event",
            startMs = 1_700_000_100_000L,
            options = listOf(
                SecondaryOption("https://embedzaum.st/benfica-x-sporting-1", "Opção 1"),
                SecondaryOption("https://nphd.bar/tv/pt_eleven2", "Opção 2"),
                SecondaryOption("https://b0f6cf3b6b71ba4b9bee5192e7d51f16.ebtv2.lat/espn3", "Opção 3"),
                SecondaryOption("http://insecure.example/event", "Opção 4")
            )
        )
        val merged = LiveSecondaryCatalog.mergeMatches(listOf(primary), listOf(event)).single()
        assertEquals(2, merged.providers.size)
        val link2 = merged.providers[1]
        assertEquals(LIVE_PROVIDER_SECONDARY, link2.key)
        assertEquals(listOf("Eleven 2"), link2.playableStreams.map { it.label })
        assertTrue(link2.playableStreams.none { it.url == "https://embedzaum.st/benfica-x-sporting-1" })
        assertTrue(link2.playableStreams.none { it.url.contains("ebtv2.lat") })
        assertFalse(link2.needsResolve)
        assertTrue(merged.playable)
    }

    @Test
    fun urlDerivedLabelsNeverExposeHost() {
        val streams = LiveSecondaryCatalog.buildEventStreams(
            listOf(
                SecondaryOption("https://some-host.example/espn4", "Opção 1"),
                SecondaryOption("https://other-host.example/tv/espn4", "Opção 2"),
                SecondaryOption("https://third-host.example/extra/eventos6", "Opção 3")
            )
        )
        assertEquals(listOf("ESPN 4", "ESPN 4 · 2", "Stream 3"), streams.map { it.label })
        assertTrue(streams.none { it.label.contains("host", ignoreCase = true) })
    }

    @Test
    fun tertiaryIndexListsChannelPagesAndPlayerOptionsUseDataUrl() {
        val index = """
            <html><body>
              <a href="https://multicanaistv.bid/canais/">Todos</a>
              <a href="https://multicanaistv.bid/canais/globo-sp/">Globo SP</a>
              <a href="https://multicanaistv.bid/canais/axn-alternativo/">AXN Alternativo</a>
              <a href="https://multicanaistv.bid/canais/globo-sp/">Globo SP</a>
              <a href="/canais/cnn-brasil/">CNN Brasil</a>
            </body></html>
        """.trimIndent()
        val channels = LiveTertiaryCatalog.parseIndex(index, "https://multicanaistv.bid")
        assertEquals(listOf("globo-sp", "axn-alternativo", "cnn-brasil"), channels.map { it.slug })
        assertTrue(channels.all { it.pageUrl.startsWith("https://multicanaistv.bid/canais/") })

        val page = """
            <div id="players">
              <a href="javascript:void(0);" data-url="https://embedprime.lat/e/?canal=globosp">Opção 1</a>
              <a data-url='https://rdcanais.pro/globosp'>Opção 2</a>
              <a data-url="https://rdcanais.pro/globosp">Repetido</a>
              <a data-url="http://insecure.example/globosp">Inseguro</a>
              <a data-url="https://v1.rdembed.online/globosp">Bloqueado</a>
            </div>
        """.trimIndent()
        val options = LiveTertiaryCatalog.parsePlayerOptions(page)
        assertEquals(
            listOf("https://embedprime.lat/e/?canal=globosp", "https://rdcanais.pro/globosp"),
            options.map { it.url }
        )
    }

    @Test
    fun tertiaryMergeMatchesRegionsAliasesAndAlternateFeeds() {
        val primary = listOf(
            channel("globo", "Globo", listOf(LiveProvider(LIVE_PROVIDER_PRIMARY, listOf(LiveStream("Globo SP", "HD", "https://primary.example/globo"))))),
            channel("globonews", "Globo News", listOf(LiveProvider(LIVE_PROVIDER_PRIMARY, listOf(LiveStream("Globo News", "HD", "https://primary.example/globonews"))))),
            channel("cazetv", "Caze TV", listOf(LiveProvider(LIVE_PROVIDER_PRIMARY, listOf(LiveStream("Caze TV", "HD", "https://primary.example/cazetv")))))
        )
        val tertiary = listOf(
            secondaryChannel("globo-sp", "Globo SP", "https://multicanaistv.bid/canais/globo-sp/"),
            secondaryChannel("globo-rj-alt", "Globo RJ Alternativo", "https://multicanaistv.bid/canais/globo-rj-alternativo/"),
            secondaryChannel("globo-news", "Globo News", "https://multicanaistv.bid/canais/globo-news/"),
            secondaryChannel("cazetv", "CazeTV", "https://multicanaistv.bid/canais/cazetv/")
        )
        val merged = LiveTertiaryCatalog.mergeChannels(primary, tertiary)
        val globo = merged.first { it.id == "globo" }
        val link3 = globo.providers.last()
        assertEquals(LIVE_PROVIDER_TERTIARY, link3.key)
        assertEquals(listOf("Globo RJ Alternativo", "Globo SP"), link3.lazyFeeds.map { it.label }.sorted())
        val news = merged.first { it.id == "globonews" }.providers.last()
        assertEquals(listOf("Globo News"), news.lazyFeeds.map { it.label })
        val caze = merged.first { it.id == "cazetv" }.providers.last()
        assertEquals(listOf("CazeTV"), caze.lazyFeeds.map { it.label })
        assertEquals("globo sao paulo", LiveTertiaryCatalog.matchKey("Globo SP"))
    }

    @Test
    fun sportsRankingPutsFastestHealthyProviderAndStreamsFirst() {
        val dead = LiveStream("Dead", "HD", "https://embed.example/dead")
        val slow = LiveStream("Slow", "HD", "https://embed.example/slow")
        val fast = LiveStream("Fast", "FHD", "https://embed.example/fast")
        val unknown = LiveStream("Unknown", "HD", "https://embed.example/unknown")
        val match = LiveDirectoryMatch(
            id = "m1",
            title = "Benfica x Sporting",
            description = null,
            posterUrl = null,
            category = "Futebol",
            competition = "Liga Portugal",
            startMs = 1_700_000_000_000L,
            status = LiveMatchStatus.LIVE,
            popular = true,
            providers = listOf(
                LiveProvider(LIVE_PROVIDER_PRIMARY, listOf(dead)),
                LiveProvider(LIVE_PROVIDER_SECONDARY, listOf(slow, fast, unknown))
            )
        )
        val probes = listOf(
            LiveStreamProbe(url = dead.url, healthy = false, elapsedMs = 90L),
            LiveStreamProbe(url = slow.url, healthy = true, elapsedMs = 800L),
            LiveStreamProbe(url = fast.url, healthy = true, elapsedMs = 140L)
        ).associateBy { it.url }

        val ranked = rankSportsDirectory(listOf(match), emptyList(), probes).first.single()
        assertEquals(
            listOf(LIVE_PROVIDER_SECONDARY, LIVE_PROVIDER_PRIMARY),
            ranked.providers.map { it.key }
        )
        assertEquals(listOf("Fast", "Slow", "Unknown"), ranked.providers.first().streams.map { it.label })
        assertEquals(listOf("Dead"), ranked.providers.last().streams.map { it.label })
    }

    @Test
    fun sportsRankingKeepsLazyProviderAheadOfDeadKnownProvider() {
        val dead = LiveStream("Dead", "HD", "https://embed.example/dead")
        val channel = channel(
            id = "sportv",
            name = "Sportv",
            providers = listOf(
                LiveProvider(LIVE_PROVIDER_PRIMARY, listOf(dead)),
                LiveProvider(
                    key = LIVE_PROVIDER_SECONDARY,
                    lazyFeeds = listOf(com.application.multiflix.data.live.LiveFeedRef("Sportv", "https://secondary.example/sportv"))
                )
            )
        )
        val probes = mapOf(dead.url to LiveStreamProbe(dead.url, healthy = false, elapsedMs = 50L))
        val ranked = rankSportsDirectory(emptyList(), listOf(channel), probes).second.single()
        assertEquals(
            listOf(LIVE_PROVIDER_SECONDARY, LIVE_PROVIDER_PRIMARY),
            ranked.providers.map { it.key }
        )
    }

    private fun channel(id: String, name: String, providers: List<LiveProvider>) = LiveDirectoryChannel(
        id = id,
        name = name,
        description = null,
        logoUrl = null,
        category = "Canais Abertos",
        providers = providers,
        now = null,
        next = null
    )

    private fun secondaryChannel(id: String, title: String, pageUrl: String) = SecondaryChannel(
        id = id,
        title = title,
        slug = title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-'),
        pageUrl = pageUrl
    )
}
