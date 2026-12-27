# Architecture decision

## Decision

MultiFlix TV is a clean Kotlin / Jetpack Compose for TV implementation.
No third-party application code was copied or adapted.
The reference repositories were used only to study TV layout, navigation and
source-configuration ideas.

## Reference projects reviewed

| Project | Licence | Why it was not adapted |
|---|---|---|
| Lumera | GPL-3.0 | Built around the Stremio addon protocol, not a public HTML catalogue. A fork would carry GPL-3.0 source obligations and a large codebase to remove. |
| Wholphin | GPL-2.0 | Client for a Jellyfin server. MultiFlix does not expose the Jellyfin API. |
| Jellyfin Android TV | GPL-2.0 | Same reason: it depends on a Jellyfin server API. |
| GoAnime | MIT | Flutter application. Its source connector was a research reference only: it supports search, but not episode retrieval or native streaming. No code was copied. |
| StreamVault | Source-available, non-commercial | Not an open-source licence. IPTV/XTREAM oriented. Not reusable here. |

## Why a clean implementation

- MultiFlix integration needs a small, custom HTML parsing and source-config layer.
  Replacing the data layer inside any reference project would cost more than writing
  a focused TV app.
- A clean codebase keeps the licence simple. GPL-2.0 and GPL-3.0 obligations from
  Lumera, Wholphin or Jellyfin Android TV do not apply to original code.
- The TV experience can be built directly on Compose for TV with D-pad focus rules
  suited to this app.

## Reusable components retained

No source code was retained from the reference projects. Only general interface
ideas were kept:

- Top navigation tabs (Home, Movies, Series, Collections, Genres, Search, My List,
  Settings).
- Hero area, horizontal content rows, poster grids and a modern details screen.
- A source settings screen with profiles, alternate URLs and health checks.

The app uses its own libraries instead: Compose for TV, Coil, OkHttp, Jsoup, Room,
DataStore, WorkManager and Media3.

## Licence implications

- Original app code: no copyleft obligation from the reference projects.
- Third-party libraries keep their own licences (mostly Apache-2.0, Jsoup MIT,
  JUnit EPL-1.0). See `LICENSE_NOTICES.md`.
- MultiFlix content, artwork and trademarks belong to their owners. This is an
  unofficial personal client with no affiliation.

## Technical limitations found in the MultiFlix integration

1. **No official public API.** The site does not document an integration interface.
   The app uses only public HTML pages: home, movies, series, categories, year
   listings, collections, search, title details, seasons and episodes.
2. **`/wp-json/` is disallowed by `robots.txt`.** It is not used. No private API,
   hidden media URL, authentication bypass or anti-bot bypass is used.
3. **Playback through the source's public player page (hybrid).** MultiFlix
   publishes no documented media endpoint. Its playback page embeds the source's
   player (plenoflu.com), which owns the Dublado/Legendado tabs, the channels and
   the subtitle files. A helper WebView loads the public playback page; an
   origin-limited script (AndroidX WebKit `addDocumentStartJavaScript` and
   `addWebMessageListener`, origin `https://plenoflu.com` only) reads the channel
   list the page renders and asks the page's own `/api` for the chosen channel,
   exactly as the page's click handler does.
   - Direct answers (HLS/MP4) are handed to Media3 ExoPlayer.
   - Channels the source returns only as an external embed page (vaiquecol,
     superflix, streambetter, vidsrc on the tested title) cannot be played by
     ExoPlayer without extracting the provider's stream, and those providers use
     obfuscated loaders, Cloudflare Turnstile checks or anti-inspection code.
     The app does not extract, decrypt or bypass any of that. Instead, the
     source page is asked to mount its own provider player using the page's own
     channel click handler (the source selector is driven automatically and
     the source preroll prompt is bypassed so the provider's player mounts
     directly). A main-frame script hides every other element of the source
     page and stretches the player iframe to the full screen. So the provider's
     own player runs inside the app screen, with no browser chrome and no site
     menus.
   The helper uses HTTPS only, blocks new windows, has no file access,
   geolocation, camera or microphone permission and no TLS bypass. Its network
   images are off except while an embed player is on screen. Turnstile checks
   are not solved. `/wp-json/` is not used.
4. **In-app player UI.** "Assistir" opens a full-screen Compose picker: idioma
   tabs (Dublado, Legendado), the channels of each idioma, and - on Legendado -
   the legenda choice (Português / Desligado). Idioma tabs and legenda chips
   change when OK is pressed; moving focus alone does not change them.
   - Direct channels: ExoPlayer plays the HLS/MP4 stream with WebVTT subtitles.
     Compose controls: play/pause, -10s, +10s, Legendas, Canais e idiomas;
     D-pad focuses the controls; OK on hidden controls toggles play/pause;
     Left/Right seeks; Back hides controls or closes.
   - Embed channels: the provider's player fills the screen inside the app. A
     native top bar (title, idioma - canal, "player da fonte") shows for a few
     seconds and on key press. The D-pad moves an on-screen cursor that shows on
     a key press and hides 1 s after the last press, with a vertical guide line
     through the cursor. OK taps the point under the cursor (finger down on
     press, up on release); holding OK for 0.5 s keeps the finger down on the
     provider's time bar (scrub mode): the D-pad drags the finger, the provider
     shows the time, and OK lifts the finger (seek); Back cancels the scrub.
     Held D-pad presses move the cursor in fine steps (8 dp). Back removes the
     embed player and returns to the native picker. Loading and failure states
     are native cards ("Tentar de novo", "Escolher outro canal", "Voltar").
   Only HTTPS stream and caption URLs are accepted. For embed channels the
   provider's own player handles its internal controls and captions. No browser
   page and no external-app handoff exist.
5. **Missing metadata.** Episode synopses and episode thumbnails are not present in
   the public markup; episode descriptions show as unavailable. The catalogue does
   not expose dubbing/subtitle labels; those come from the source player's own
   channel list. "Most Watched"/"Popular" rows are not invented. Ratings are shown only
   when the source provides them.
6. **Markup can change.** Parsers are covered by 12 real HTML fixtures so layout
   changes can be detected in tests.
7. **Site identity check is heuristic.** Health checks accept a page when its
   `<title>` or `og:site_name` contains a profile identity marker (default
   `pobreflix`). This detects wrong domains, not a perfect legal identity proof.
8. **Remote manifest is not digitally signed.** Its integrity relies on HTTPS and
   strict JSON validation. No signature scheme is implemented.
9. **Automated UI checks need a device.** Unit tests cover parsing, URL rules and
   repositories. The instrumentation smoke test checks package and application
   wiring on a connected device. Playback was checked visually on a Chromecast
   with Google TV 4K.

## Source and playback architecture (summary)

- `domain/model` holds source, media and playback models.
- `data/source` holds `ContentSource`, `MultiFlixSource`, HTML parsers, URL rules,
  config validation, health checks and the remote manifest fetcher.
- `data/repository` adds a short freshness memory cache (capped at 5 minutes), a
  Room cache-first/offline copy keyed by base URL (with `peekHome`, `refreshHome`
  and `homeAgeMs` for the home screen), local watchlist/recent history and
  source-profile persistence. Cache JSON encoding and decoding run on an IO
  dispatcher, never on the main thread.
- `playback/PlaybackResolver` maps a canonical id to the public playback page.
- `playback/SourceStreamSession` loads that page in a locked-down helper WebView
  and bridges the player frame (channels, stream address, caption URL) to the
  app through an origin-limited WebKit message channel; it also hosts the embed
  player surface (source page kept only as its player iframe) when a channel
  is embed-only.
- `playback/StreamModels` holds the stream models, kind detection (HLS, MP4,
  EMBED), HTTPS validation and `EmbedState`.
- `ui/player/InAppPlayerScreen` is the native picker + ExoPlayer + embed-player
  overlay screen.
- `ui` contains the Compose for TV screens and manual back stack.
- `di/AppContainer` is a small manual dependency graph, which avoids Hilt code
  generation for a single-module app. It also carries `refreshSignals`: a counter
  raised on app resume and on re-selecting the active tab, so visible screens
  refresh quietly when their data is stale.
- `work/WorkScheduler` runs a periodic refresh (1 h, network required, exponential
  backoff) to refresh a configured remote manifest, test the active source and warm
  the home cache with a forced home fetch.
- `ui/home/HomeViewModel` loads cache-first, refreshes in the background on open
  and on refresh signals, and shows source home rows that are not in the saved row
  settings yet right after the configured source rows.
- Performance choices: category rows wait for the first home request so Home
  never queues behind them; a Room page that is still inside the freshness window
  is reused after a process restart without a network call; WorkManager scheduling
  runs off the first-frame path; and the release build is R8 minified with
  resource shrinking.

Source ids are canonical relative paths such as `filmes/duna-parte-dois/`.
They never include the domain, so changing the base URL keeps My List and
Recently Opened history valid.

## Additions of 2026-12-25 (evening)

- **Visible-only focus scroll.** Compose Foundation 1.7 uses `PivotBringIntoViewSpec` on
  devices with the Leanback feature: each focus gain asks the parent scrollable to move
  the focused item to 30% of the viewport, even when the item is fully visible. Measured
  on the TV: focusing the home hero "Assistir" scrolled the home column about 95 dp
  (hero top hidden under the top bar). `ui/components/BringIntoView.kt` provides
  `VisibleOnlyBringIntoViewSpec` through `LocalBringIntoViewSpec` at the root
  (`MultiFlixRoot`). It returns 0 while the item is fully inside the viewport and the
  minimal distance otherwise. This is an app-level opt-out; no Compose source is changed.
- **Service filter = bundled catalog index + active-source resolution.** The active source
  (`www.pobreflix.here`) exposes no streaming-service data. The public platform pages of
  `www.pobreflixtv.productions/plataforma/<slug>` list titles per service (Netflix, Prime
  Video, Disney+, HBO Max, Apple TV+; 40 cards per page, newest first). A snapshot of
  all 385 pages is bundled as `app/src/main/assets/platforms.json` (15,265 unique
  titles; compact rows `[path, title, date, poster]`). `data/platform/PlatformCatalog`
  loads it once on `Dispatchers.IO`, normalizes text (NFD, no accents, lowercase) and
  filters by service, query words and type. Service items get synthetic ids
  `platform:<slug>:<path>`; they are never stored or opened directly.
  `data/platform/PlatformItemResolver` maps a service title to the active source with
  `content.search(title)` and `PlatformTitleMatcher` (exact normalized title, same type
  first; trailing " (YYYY)" ignored; for titles of 8+ characters a candidate ending in
  the full query also matches). Details, My List and playback then use active-source
  ids. A PC check of 30 sampled titles against the live active source returned search
  results for 30/30 and a title match for 29/30 with these rules. Why bundled and not
  live: the new site's `/buscar` has no service filter and no pagination, and live
  scanning is too slow on the TV; the trade-off is a fixed snapshot (no auto update).
  The same "Serviço" chips are also in the Filmes and Séries catalogues
  (`CatalogScreen`/`CatalogViewModel`): `CatalogUiState` gains `service`,
  `serviceItems`, `serviceTotal` and `serviceLoading`; with a service selected the
  grid lists `PlatformCatalogFilter.filter(catalog, service, query, contentType)`
  (only movies in Filmes, only series in Séries), the source search field only
  filters this list locally, and the sort, genre and year chips are hidden. Source
  items stay loaded while a service is shown, so "Todos" returns to them at once
  (a non-blank query then runs a regular source search). Clicking a service card
  calls the same `openPlatformItem` as Buscar; long-press resolves through
  `PlatformItemResolver` before `library.toggleWatchlist`.
- **Autoplay.** `PlaybackAction.OpenSourcePage` now carries `itemId`, `mediaType`,
  `seasonNumber` and `episodeNumber` (filled by `DetailsViewModel.episodePlayAction`,
  `mainPlayAction` and `MultiFlixRoot.playItem`). `playback/UpNextResolver` computes the
  offer: next episode in order from `content.getDetails(itemId)`, otherwise a suggestion
  from the home row `source:mais-assistidos` (same type first, rotated after the current
  title, suggested series start at their first episode). End detection:
  - native channels: ExoPlayer `STATE_ENDED`;
  - embed channels: `SourceStreamSession` adds a second, strict WebView bridge
    (`MultiFlixMedia`, wildcard origin, HTTPS only) and a document-start script in every
    frame (`MEDIA_SCRIPT`) that only listens to standard `<video>` `ended`/`timeupdate`
    and `playing`/`timeupdate` events and posts `{pft:"media", state:"ended"|"playing",
    dur}`. `parseEmbedMediaEvent` accepts only that shape with a finite duration of at
    least 90 s (ads, clips and live streams are ignored). It is passive: no access to
    provider code or protection.
  `InAppPlayerScreen` keeps the current action in state, rebuilds the session and the
  helper view when the action changes (`key(session)`), shows an "A seguir" stage while
  the new page loads, and selects the same idioma/canal/legenda when the new options
  arrive. The countdown card and the "Fim do vídeo" card are shared by native and embed
  channels (`EndedAutoPlayOverlay`). Replay on embed channels re-mounts the provider
  player on the same channel.
  **Auto-start on embed channels:** `SourceStreamSession.embedPlaying` stores the
  passive `playing` event. After an autoplay transition (`autoStartEmbed =
  autoStart && stream.kind == EMBED`), a `LaunchedEffect` waits 2.5 s after
  `embed-ready` and sends up to two center taps (70 ms each, 4 s apart) only while the
  video is not playing, the embed is running, no user touch/scrub is down, and
  `allowsAutoStartTap(url)` is true (blank hosts and hosts containing `streambetter` or
  `cloudflare` are rejected, so Turnstile is never tapped). If the provider already
  plays, the tap is skipped (`auto-start skipped: playing`); manual starts keep
  `autoStartEmbed = false` and wait for OK. User key presses, Back, channel change,
  ended or failed state clear the flag. The plenoflu frame script waits for
  DOMContentLoaded and retries `TVSHOW_TOKEN`/`player_token` and jQuery lookup up to
  40 × 150 ms before reporting a stream error; `startEmbed` also waits for DOM ready.
  This fixes the auto-next race "A fonte não informou o token do player." when the
  source replaces its player frame.
- **Icon.** `drawable-nodpi/ic_launcher_foreground.png` (432x432, site favicon art inside
  the adaptive-icon safe zone), `drawable-nodpi/app_banner.png` (640x360 TV banner),
  `drawable-nodpi/ic_brand.png` (top bar) and the solid `#111323` adaptive background
  replace the previous vector icon/banner. The manifest resource names do not change.
