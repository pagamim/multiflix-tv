# MultiFlix TV

Native Android TV / Google TV client written in Kotlin with Jetpack Compose for TV.
MultiFlix is the app brand. The default and only preset content source is a
public content site configured in the active source profile (upstream source domain, required).
The source is configurable. If the site moves to a new address, the app follows the
redirect, confirms the source identity, adopts the new HTTPS address silently and
saves it in the active profile (the old address stays as an alternate). Existing
installs that still store a legacy default address move to the
current default at startup with no message on screen.

The app is an unofficial personal client. It reads the public catalogue pages
and the public page of the source's player. "Assistir" opens a full-screen
picker for idioma, canal and legenda inside the app. Direct channels (HLS/MP4)
play in the app's native player (Media3 ExoPlayer); channels that the source
serves only as an external player page open that page's player inside the same
app screen, with the rest of the page hidden and native overlay controls.

## v1.2.16 — Safer updater parsing (2027-01-02)

- The update check no longer uses a regex for the hidden release-notes block and never throws while parsing release data; an error while reading notes falls back to plain notes instead of failing the update.
- Release APK: `docs/multiflix-tv.apk` (versionCode 10216, versionName 1.2.16, signed with the MultiFlix release key, SHA-256 `319b08d2d236e2d8d184455c6daa4c7ec5921280e97bbb504ec252d7ec3fa130`); GitHub release: https://github.com/pagamim/multiflix-tv/releases/tag/v1.2.16

## v1.2.15 — Fix for the update check error on some TVs (2027-01-01)

- Fixed an error in the in-app update check on some TVs (the hidden release-notes pattern used an unescaped brace that Android's regex engine rejects); checking for updates works again.
- Release APK: `docs/multiflix-tv.apk` (versionCode 10215, versionName 1.2.15, signed with the MultiFlix release key, SHA-256 `3fcb0fe491c1a9c11f883f4ca9597f7f4edfdb47f64b7c366690b3e795a2779c`); GitHub release: https://github.com/pagamim/multiflix-tv/releases/tag/v1.2.15

## v1.2.14 — Update notes language and series episode fixes (2027-01-01)

- Update dialogs and release notes now follow the language selected in Settings (Portuguese or English), including the update prompt before installing a new version.
- Series whose source page has no episode list, or that were opened from recent episodes, now load their episodes and open playback; the Details button shows Assistir/Watch.
- Release APK: `docs/multiflix-tv.apk` (versionCode 10214, versionName 1.2.14, signed with the MultiFlix release key, SHA-256 `e5c7c3740929af8fa1f0a5a4e553208195cc6b6bfa9d819eaacdc938ebb8ae33`); GitHub release: https://github.com/pagamim/multiflix-tv/releases/tag/v1.2.14

## v1.2.13 — Full hero artwork over blurred ambient backdrop (2026-12-31)

- Home hero slideshow now shows the complete artwork for each highlight without zooming or cropping. The side areas are filled with a blurred, dimmed copy of the same artwork, keeping the full image readable while filling the screen.
- Release APK: `docs/multiflix-tv.apk` (versionCode 10213, versionName 1.2.13, signed with the MultiFlix release key, SHA-256 `e3eb22d775573b3b423ff6e22aac802148cc921c8911df6d77990b204c321e62`); GitHub release: https://github.com/pagamim/multiflix-tv/releases/tag/v1.2.13

## v1.2.12 — Live TV “TV em Directo” refresh and Home hero fixes (2026-12-31)

- Live TV hub refreshed: Portugal and Brazil flags, soccer-ball Sports icon, Brazil categories with channel logos, EPG and offline cache fallback, plus an always-refreshed Desporto list of matches and sports channels with best-link ranking.
- Three public Live TV providers merged with HTTPS filtering and blocked-host skip. New embedded player with D-pad controls, auto-start, captcha helper, failover probes, and generic Link/Stream switching that recreates the player when the source changes.
- Home hero fixes: “Assistir” / “Watch” on a series opens the normal Details episode menu (movies still play directly), episode cards are skipped in the hero, and the slideshow uses one full-bleed cropped image with no side bands or seams.
- Update/changelog dialog is height-bounded and scrollable with D-pad or touch while the action button stays pinned.
- Release APK: `docs/multiflix-tv.apk` (versionCode 10212, versionName 1.2.12, signed with the MultiFlix release key, SHA-256 `512e59b69d5f771775af6e1aa6dd3508252a5fda9088a321cc09a18664757030`); GitHub release: https://github.com/pagamim/multiflix-tv/releases/tag/v1.2.12

## v1.2.10 — Support/feedback forms, automatic IntroDB Skip Intro, fused seek bar (2026-12-29)

- Settings Support: **Pedir suporte** / **Request support** opens a large message field (up to 4000 characters) with a contact e-mail field; **Enviar feedback** / **Send feedback** has the same message field without e-mail. Both have **Enviar** / **Cancelar** buttons, store the message in Supabase and deliver it by e-mail to the MultiFlix team (`mail.informacoes@gmail.com`).
- Automatic Skip Intro via public IntroDB metadata: the player reads the IMDb/TMDB id from the source page, checks conservative confidence/duration limits, caches the segment in Room and shows **Pular abertura** / **Skip intro** while the intro is active. Manual marking controls remain removed.
- Fused non-pausing seek bar: one timeline for embed and native playback; Up opens it, Left/Right preview moves (5 s steps, hold accelerates), OK confirms and Back cancels without pausing playback; content info, current time and duration stay visible.
- Hold Left/Right acceleration works with the physical remote; focused hero/cards scroll fully into view; provider audio/subtitle labels are localized in PT/EN; CC/audio options auto-hide after 5 s; recently watched series dedupe; embed D-pad forwarding/focus fixes; TV text fields open the keyboard with OK.
- Settings update text now uses **Verificar atualizações** / **Check for updates** without public GitHub wording.
- Release APK: `docs/multiflix-tv.apk` (versionCode 10210, versionName 1.2.10, signed with the MultiFlix release key, SHA-256 `49205a345dc36487d94d97a198e0f067c2e43d755d2c96d43db316fac8c66bae`); GitHub release: https://github.com/pagamim/multiflix-tv/releases/tag/v1.2.10

## v1.2.9 — Horizontal focus wrap and mandatory hourly update popup (2026-12-28)

- Circular horizontal focus wrap on every menu and row: Left on the first item jumps to the last item and Right on the last item jumps to the first item (top bar, settings, home hero, catalog filters, details seasons, search, live TV, dialogs and player controls).
- Hourly update check. When a newer GitHub release exists, a mandatory popup shows the version and changelog (local bilingual note when present, release notes as fallback). It cannot be closed and stays through download, permission and install errors; while a player screen is open it waits until playback finishes.
- Release workflow now puts the matching `CHANGELOG.md` section into the GitHub release body so the mandatory popup can show the release notes.
- Removed the manual Skip Intro marking and skip controls from production (per the v1.2.8 next-release decision).
- Release APK: `docs/multiflix-tv.apk` (versionCode 10209, versionName 1.2.9, signed with the MultiFlix release key, SHA-256 `b5409ab2287cd711ad47667f77f4b2cfb9df945156bca5c5ab814c50e012c343`); GitHub release: https://github.com/pagamim/multiflix-tv/releases/tag/v1.2.9

## v1.2.8 — Skip Intro / Pular abertura (2026-12-28)

- Skip Intro Phase 1 (manual timestamps): in the player options, mark the start and end of an opening ("Marcar intro: início" / "Marcar intro: fim"); the range is stored locally in Room per movie or season/episode and survives app restarts.
- Inside the saved range, the source-player options row lists "Pular abertura" first (with the footer hint) and a top-right "Pular abertura · Baixo + OK" pill stays visible; the native player shows Skip intro and Mark intro buttons in its controls. Activating skip seeks to the segment end, resumes playback and shows a confirmation badge/hint. Entering the window auto-shows the controls; normal playback, seek and CC/audio behavior outside the window is unchanged.
- Manual timestamps only in this phase; IntroDB external lookup is not included.
- Release APK: `docs/multiflix-tv.apk` (versionCode 10208, versionName 1.2.8, signed with the MultiFlix release key, SHA-256 `d09a21466d9a4b9bd7fbadb59803b2e62386d69f4ebfead2a61b0ab8f3951a06`); GitHub release: https://github.com/pagamim/multiflix-tv/releases/tag/v1.2.8

## v1.2.7 — Auto source domain, selectable seek timeline, CC list scroll, fixed APK name (2026-12-28)

- Auto source domain: when the source redirects to a new HTTPS address that confirms the source identity (title/site name marker), the app adopts the new base URL silently and saves it in the active profile (old URL kept as alternate). Details, catalogue and playback continue with no message on screen. Existing installs with a legacy default address move to the current default at startup; the health check follows cross-host redirects and verifies identity on the final page.
- Selectable seek timeline: while the timeline is selected, Left/Right preview 5 s per tap; holding accelerates in timed stages (about 20 s/s to 30 min/s); Up opens quick navigation (Início / Fim) and OK selects the endpoint; OK confirms, Back cancels (play state restored), idle preview auto-confirms after 6 s (never during quick navigation). The overlay shows selected time, current time, total, remaining, a distinct selected knob, an actual-position marker, direction and speed chevrons. It never starts another episode at the end. Down (CC/audio), OK play/pause and ±10 s clicks stay available when the timeline is not selected. Works on the native player (Up shows controls, Up moves focus to the timeline, OK or Left/Right opens it) and source-player channels (Up shows the OSD, Up again selects the timeline).
- CC/audio picker list: now a lazy list that scrolls to the selected row, so the active language/option stays on screen even on long lists. Back closes the list again.
- Fixed APK asset name: the release workflow uploads `multiflix-tv.apk` on every release, so `https://github.com/pagamim/multiflix-tv/releases/latest/download/multiflix-tv.apk` stays permanent; the in-app updater derives the version from the release tag for that asset and still accepts older `multiflix-tv-<versionCode>.apk` assets.
- Release APK: `docs/multiflix-tv.apk` (versionCode 10207, versionName 1.2.7, signed with the MultiFlix release key, SHA-256 `b5f3303852fee903be5e63d98943651095079828dfef8572d27d9c4be9bc29e3`); GitHub release: https://github.com/pagamim/multiflix-tv/releases/tag/v1.2.7

## v1.2.6 — Recently-watched tile fix and stuck-channel watchdog (2026-12-27)

- Fixed the Google TV Home recent-row deep link: tapping a title in the MultiFlix recent preview row ("Abertos recentemente") now opens its Details screen. The open request was consumed before the recent-list lookup finished, cancelling the effect; it is now consumed after the lookup.
- Added a watchdog for provider channels: if the source player opens but does not start playing (no playing state and no progress after 0:00) within 13 seconds, a native card shows **Tentar de novo**, **Escolher outro canal** and **Continuar esperando**. A read-only request URL check detects Cloudflare challenge hosts and shows a specific message; requests are not changed or bypassed. The helper WebView focus is cleared while the card is shown so the first D-pad press selects "Tentar de novo".
- Release APK: `docs/multiflix-tv.apk` (versionCode 10206, versionName 1.2.6, signed with the MultiFlix release key, SHA-256 `467c01d0f4edf86d80b0c3e37aac78bdea27a4353a6ccc95d9090364ce3c5e72`); GitHub release: https://github.com/pagamim/multiflix-tv/releases/tag/v1.2.6

## v1.2.5 — Startup crash fix, complete (2026-12-27)

- Fixed the startup crash for good: the global Compose language state (`AppStrings.language`) is now created on the main thread in `Application.onCreate()` before the first composition (`AppStrings.ensureInitialized()`), so the first `l()` call in the UI cannot read a Compose state that was created after the composition snapshot was taken. `l()` also falls back to the thread-safe language copy if a Compose state read ever fails; `HealthText` and `CountText` use the same accessor. The 1.2.4 change only covered background-thread reads.
- Includes all v1.2.3 changes below.
- Release APK: `docs/multiflix-tv.apk` (versionCode 10205, versionName 1.2.5, signed with the MultiFlix release key, SHA-256 `31d4ac5cff0d15e672c87ced93ee9d929c4336b6ff071e532da0b1cd682e072d`); GitHub release: https://github.com/pagamim/multiflix-tv/releases/tag/v1.2.5

## v1.2.4 — Startup crash fix, first attempt (2026-12-27)

- `l()` now reads Compose state only on the main thread and a thread-safe copy elsewhere; added `StringsTest`. This did not stop the startup crash (the main-thread "state created after the snapshot" path remained); fixed in v1.2.5.
- Release: https://github.com/pagamim/multiflix-tv/releases/tag/v1.2.4

## v1.2.3 — What's new popup, track picker, 1 s hold seek (2026-12-27)

- "Novidades" / "What's new" popup: shown once after the app updates to a new version, with a short list of the changes. Fresh installs do not show it; the last seen version is stored in DataStore.
- Player track picker: DOWN opens the options row (CC / Áudio), OK opens a popup list of every track reported by the provider. For subtitles the list ends with **Desligado** / **Off**; the active track is marked "Atual" / "Current". Up/Down chooses, OK applies, Back returns to the options row. The same logic works on direct player tracks and embedded player subtitle lists.
- Hold Left/Right while playing to seek at 1 second per step; a single click still jumps 10 s and fast clicks stack (20 s, 30 s, ...). The OSD shows the position and the `± s` seek preview; release stops seeking.
- Recently opened titles are published to the TV provider (Watch Next programs plus a "MultiFlix" preview channel with the same tiles) for launchers that show rows from installed apps. **Limit:** the stock Google TV home only shows rows from apps approved by Google, so on Google TV the rows are stored but not shown.

## v1.2.2 — Player options, provider back pill, "Ver tudo" tile (2026-12-27)

Includes the v1.2.1 work (never released on its own: §13 player fixes — no dead subtitle selector, reliable return from cursor mode, Teclas default — plus masked advanced-settings password, English UI completion, real catalog sorts and data-preservation hardening) and:

- Player DOWN options now list the provider's real tracks: JW Player captions and audio (e.g. Canal 1 Dublado captions `Portuguese`/`Romanian`, audio `English`/`Portuguese`) and the embedded player's subtitle list (Legendado and Canal 2; `CC: <subtitle file>` or `CC: desligado`). OK cycles and switches the provider's active caption/audio track. Providers that expose no audio languages show only the CC option.
- The provider's own "Voltar" pill on embedded channels (Canal 2) is hidden while watching; playback is untouched.
- Home "Ver tudo" is now a tile after the last card of each mapped row (Filmes Online, Séries Online, Filmes/Séries mais bem avaliados, category rows). It appears and takes focus only when RIGHT is pressed on the last card; OK opens the matching Filmes/Séries tab (with its sort) or the genre catalog. The header chip was removed.

## v1.2.0 — MultiFlix (2026-12-26)

- Brand: MultiFlix (`com.application.multiflix`), new launcher icon, brand mark and TV banner; default source profile
  `principal` ("Fonte principal") keeps the upstream source URL and the configured site identity marker.
- Settings: top-level Idioma (Português / English), Atualizações and Sobre; server/profile/remote/playback/home-row options moved to
  "Configurações avançadas" protected by password `flixadmin`.
- Home hero: 3 s slideshow with new series/movies first (popular fallback); arrows and dots next to "Minha Lista".
- Search field text alignment fixed; grid focus scroll jumps fixed; top menu order has "Buscar" after "TV em Directo".
- Source player ("modo teclas"): LEFT/RIGHT 10 s per click with stacking, hold repeats with the current stacked step and keeps the
  OSD preview visible; DOWN opens player options (CC, Áudio, Cursor do player, Teclas); hold OK 5 s enters/leaves cursor mode.
- Update check on startup and hourly (popup only on normal menus), plus manual "Verificar" in Settings.

## Features

- TV-first dark interface with top navigation: Início, Filmes, Séries,
  Coleções, Gêneros, Buscar, Minha Lista, TV em Directo, Configurações. All
  screens use D-pad focus.
- Home: cinematic hero (title, year, genres, description, rating and type when the
  source supplies them), recently opened row and configurable source rows.
- Movies and Series catalogues: poster grid, pagination with infinite scroll,
  search within the catalogue, genre and year filters, local sorting by recent,
  rating, year or title, and a "Serviço" chip row (see "Filter by service" below).
- Details: backdrop, poster, title, year, synopsis, runtime, rating, genres,
  cast, season selector and episode list. "Assistir" opens the in-app player.
- Search: debounced global search with local history.
- Filter by service (Buscar, Filmes, Séries): these screens have a "Serviço" chip
  row: Todos (regular source results), Netflix, Prime Video, Disney+, HBO Max and
  Apple TV+. The catalogs come from the public platform pages of
  the companion catalogue site's public service pages and ship as a bundled index
  (`assets/platforms.json`, 15,265 titles, snapshot of 2026-12-25: Netflix 3,967;
  Prime Video 6,807; Disney+ 1,367; HBO Max 1,581; Apple TV+ 1,543). In Buscar the
  subtitle shows the service and the number of titles; Tudo/Filmes/Séries still
  apply. In Filmes and Séries a service shows only its movies or only its series,
  with the count; the sort, genre and year chips are hidden while a service is
  selected, and "Todos" returns to the regular source catalog. On all three screens
  typing filters the chosen service catalog locally by title (case and accents
  ignored, all words must match); the service catalog needs no network. Opening a
  service title looks up the same title on the active source (exact match, year
  suffix like "(2021)" and punctuation ignored; active-source type and id are used)
  and opens the regular Details page; long-press adds the active-source item to My
  List. A title the active source does not list shows "não está disponível na fonte
  ativa". The bundled index is a fixed snapshot, so titles added to the website
  later appear only after a new app build.
- My List and Recently Opened: stored on the device with Room. Items use
  canonical relative paths, so a domain change keeps the list valid.
- Source settings: profiles, primary and alternate URLs, health checks with
  explicit states, JSON import/export, optional HTTPS remote manifest, previous
  configuration revert, and home row toggles and order.
- Fresh content automatically: when the app opens, the home screen shows the last
  saved page at once and then refreshes from the source in the background. It
  refreshes again when the app returns to the foreground, when the active tab is
  chosen again, and every hour in the background through WorkManager. Cached pages
  are never served for more than 5 minutes without a network check. Rows found on
  the source home page that are not in the saved row settings (for example "Mais
  assistidos", "Últimos episódios", "Filmes mais bem avaliados") are shown
  automatically after the "Filmes Online"/"Séries Online" rows.
- Caching: memory cache with a 5-minute freshness cap, Room cache-first copy for
  the home screen and Room offline fallback, keyed by base URL. Cache writes run
  off the main thread.
- Playback: "Assistir" opens the app's player screen, never a browser page. The
  picker lists every idioma of the source player (Dublado, Legendado) and the
  canais of each idioma; on Legendado it also shows the legenda choice
  (Português / Desligado). Idioma tabs and legenda chips change with OK.
  - Direct channels (HLS/MP4): the video plays full-screen in ExoPlayer with app
    controls: pausar/continuar, -10s, +10s, Legendas and Canais e idiomas.
  - Embed-only channels: the provider's player that the source page itself
    mounts fills the screen inside the app; the rest of the source page and its
    menus are hidden, and the source channel click is done automatically for
    the chosen channel. A native top bar shows title, idioma and canal for a
    few seconds. The D-pad moves an on-screen cursor (shown on a key press,
    hidden 1 s after the last press) with a vertical guide line; OK taps the
    point under the cursor. Hold OK for 0.5 s to grab the provider's time bar:
    the D-pad slides the finger (the provider shows the time), OK fixes it and
    Back cancels. Held D-pad presses move in fine steps (8 dp). Back returns
    to the picker.
    There is no address bar, tab or site menu, and no external app.
    Embed keyboard mode (default for embed channels): LEFT/RIGHT seek -10 s / +10 s
    per click; clicks in the same direction within 1.5 s stack (2 clicks = 20 s,
    3 clicks = 30 s) and a direction change or a new run starts again at 10 s.
    OK = play/pause, UP/DOWN = the provider's own controls, hold OK for 0.6 s =
    switch to the cursor mode (the cursor starts centred on each new channel).
    The top overlay shows the mode label ("Teclas" / "Cursor"), clock and
    progress.
  In both cases the channel list and the stream come from the source's own
  public player page through a locked-down helper WebView, and play from the
  original source.
- TV em Directo (live TV tab):
  - Canais de Portugal: channels from a public IPTV playlist
    in the groups TV (general channels, news, sport...), Rádios, Beachcam and
    Outros (Fallback). VOD, test and adult groups are skipped. Channels marked
    DRM (ClearKey) or plain HTTP are listed dimmed and cannot be played; the app
    does not decrypt or bypass DRM.
  - Canais do Brasil: TV/Fallback channels with a Brazilian EPG id or name.
  - Jogos de Futebol: sports channels plus football programmes from the next
    72 h of the EPG.
  - EPG from the public IPTV guide (XMLTV, gzip) with "Agora" / "A seguir",
    progress bar and per-channel guide (UP in the player). The list is cached
    on the device for 6 h and the guide for 12 h (first EPG parse takes about
    40-50 s on the TV; later opens use the cache).
  - Player (ExoPlayer, HLS/DASH): LEFT/RIGHT zap channels (skips unplayable
    channels), OK toggles the overlay or retries after an error, UP opens the
    guide, DOWN closes the guide/overlay, Back returns to the list. Channel
    headers from the playlist (User-Agent, Origin, Referer) are sent.
- Auto-update: on start (4 s delay) and from Configurações > Atualizações, the
  app checks the latest GitHub Release of `pagamim/multiflix-tv`. If a newer
  `multiflix-tv-<versionCode>.apk` exists, it downloads it, checks the size and
  the `sha256:` digest in the release notes when present, and opens the system
  install confirmation screen (the user must confirm). The app does not install
  silently.
- Autoplay: when a video ends (native player `STATE_ENDED`, or the embed player's own
  video `ended` event read by a passive observer injected into the player frame), a
  card shows a 5-second countdown with the next title, a progress bar,
  "Assistir agora" (focused) and "Cancelar".
  - Series episode with known season/episode: the next episode in order (next number
    of the same season, or the first episode of the following season).
  - Last episode, series opened from its series page, or movie: a suggestion from the
    home row "Mais assistidos" (`source:mais-assistidos`), same type first (series
    for a series, movie for a movie), never the title that just ended; a suggested
    series starts at its first episode.
  - The next title opens with the same idioma and canal (matched by name, then by
    position, then the first option) and the same legenda choice, shown on an
    "A seguir" stage while the new page loads. Back or "Cancelar" stops the countdown
    and shows the "Fim do vídeo" card (Reproduzir de novo / Escolher outro canal /
    Voltar). Ad clips (under 90 s) and live streams never trigger the countdown. The
    passive media event script only reads standard video events; it does not touch the
    player, the page or any protection.
  - Autoplay auto-start on embed channels: the passive observer also reports when the
    provider's main video is `playing` (`embedPlaying`). If the video is still paused
    2.5 s after the provider iframe mounts, the app sends up to two center taps (70 ms
    each, 4 s apart) — the same synthetic tap as the TV cursor. If the provider already
    plays, the tap is skipped so it cannot pause the video; providers whose host matches known
    challenge/CDN patterns are never tapped automatically (Turnstile stays untouched). Manual channel starts keep the flag off and wait for OK. The
    source player script waits for DOMContentLoaded and retries the token/jQuery lookup
    (40 × 150 ms) before reporting a stream error, fixing the auto-next race when the
    source replaces its player frame ("A fonte não informou o token do player.").
- Focus scrolling: the app replaces the Compose for TV focus rule (pivot: every focus
  gain moved the focused item to 30% of the viewport, which scrolled the home hero,
  rows, chips and grids on each D-pad press). `VisibleOnlyBringIntoViewSpec` is
  provided at the root: a focused item that is already fully visible does not move
  the screen; a partly hidden item scrolls by the smallest distance that shows it.
  Poster grids (Filmes, Séries, Buscar results, Minha Lista, Coleções, Gêneros)
  use `rememberGridKeyModifier`: UP/DOWN scrolls the grid by the minimum distance
  and focuses the card in the same column of the next/previous row; LEFT/RIGHT at
  the first/last column of a row stays there.
- Search bars: focusing a search bar does not open the keyboard. A click or OK/Enter
  on the bar starts editing and opens the on-screen keyboard; Back closes the
  keyboard and returns the bar to normal D-pad focus; Enter on the field runs the
  search and closes editing.
- App icon and TV banner: the website icon (purple "P" with ghost, background
  `#111323`, from the 512 px site favicon) is the adaptive launcher icon (bitmap
  foreground inside the safe zone), the 640x360 TV banner (icon + "MULTIFLIX TV") and
  the top-bar mark in the app.

## Requirements

- JDK 17
- Android SDK platform 35 and build-tools 35 (minSdk 26, targetSdk 35)
- Gradle 8.9 wrapper (included)

On this machine the toolchain is in `$HOME/tools/multiflix-tv/`. Set it before
running Gradle:

```bash
export JAVA_HOME="$HOME/tools/multiflix-tv/jdk"
export ANDROID_HOME="$HOME/tools/multiflix-tv/sdk"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export PATH="$JAVA_HOME/bin:$PATH"
```

## Build and test commands

**Do not build APK files on the local machine.** Local release builds use too much RAM.
Use GitHub Actions: push a `v*` tag for a PROD release (`Android Release` workflow) or push
to `dev` for a DEV build (`Dev Build` workflow).

```bash
# Debug APK (also: ./scripts/build-debug.sh)
./gradlew :app:assembleDebug

# Release APK: R8 minified and resource shrunk, signed with the local debug key
# (also: ./scripts/build-release.sh). Takes several minutes on a 7 GB machine.
./gradlew :app:assembleRelease

# JVM unit tests
./gradlew :app:testDebugUnitTest

# Compile the instrumentation test (needs no device)
./gradlew :app:compileDebugAndroidTestKotlin

# Lint report
./gradlew :app:lintDebug

# On a connected device or emulator: run the smoke test
./gradlew :app:connectedDebugAndroidTest
```

Lint reports are written to `app/build/reports/lint-results-debug.txt` (and
`.html`). Unit test results are in `app/build/test-results/testDebugUnitTest/`.

## APK and installation

Delivered APK (release build):

- `docs/multiflix-tv.apk` (copy for delivery)
- `app/build/outputs/apk/release/app-release.apk` (Gradle output)
- Debug build (not delivered): `app/build/outputs/apk/debug/app-debug.apk`

Details: package `com.application.multiflix`, version `1.1.0` (code 10100),
minSdk 26, targetSdk 35, release build, R8 minified, resources shrunk,
3,833,521 bytes (build of 2026-12-26 18:41 UTC). It is signed with the personal
release key (`CN=MultiFlix TV`, certificate SHA-256
`51bea0fa430765fef662d5ca387f6ff026bf42353776d67156da87278609e47d`). It is not a
Play Store signing key. The previous 1.0.0 APK was signed with the local Android debug
key (certificate SHA-256 `281a40a5f00b07b40ad5432a17c8edbe83f09f888021ff8e3237ca232ce95abd`),
so an install over a 1.0.0 debug-key app needs one uninstall first (app data is lost);
later 1.1.x updates keep the data.
SHA-256: `60cd65c27b9d7d897d596bbbe167d19486da5b98999d9b8be3ffd13be61e0d0f`.
GitHub Releases (same APK, built and signed by GitHub Actions from a `v*` tag):
`https://github.com/pagamim/multiflix-tv/releases`.

Install with ADB from a computer on the same network as the TV:

```bash
# 1. On the TV: enable Developer options and USB/network debugging.
#    Settings > System > About > press Build several times.
# 2. Find the TV IP address (Settings > Network) and connect:
adb connect <TV_IP>:5555

# 3. Install (or update) the app:
adb install -r docs/multiflix-tv.apk

# 4. Optional: start it from the terminal:
adb shell am start -n com.application.multiflix/.MainActivity
```

The app then appears in the Android TV / Google TV apps row as **MultiFlix TV**.
No external account is required. All settings, My List and history stay on the
device.

## Verified results (2026-12-26, v1.1.0)

- `./gradlew :app:testDebugUnitTest :app:assembleRelease` on the final sources:
  **106 tests, 0 failures, 0 errors, 0 skipped**; `BUILD SUCCESSFUL` in 5m 33s;
  release APK 3,833,521 bytes, SHA-256
  `60cd65c27b9d7d897d596bbbe167d19486da5b98999d9b8be3ffd13be61e0d0f`, signer
  certificate SHA-256 `51bea0fa430765fef662d5ca387f6ff026bf42353776d67156da87278609e47d`
  (equals the release keystore), versionCode 10100, versionName 1.1.0. Copied to
  `docs/multiflix-tv.apk`. New tests: `StreamModelsTest` (embed status, seek click
  stacking), `LiveModelsTest` (public M3U parse, EPG parse, Brazil/football filters,
  football events), `AppUpdaterTest` (release JSON parse, version compare, digest).
- TV: release APK installed 2026-12-26 18:40 UTC after one `adb uninstall` of the old
  debug-key app (data reset once). Release tested on the TV:
  - Filmes grid: row 1 col 3 → DOWN → row 2 col 3 (same column; header and rows do
    not jump); DOWN again row 3; UP back; LEFT/RIGHT at column ends stay.
  - Search bar (Filmes): focus on the bar → keyboard stays closed (`mInputShown=false`);
    OK → keyboard opens (`mInputShown=true`); typing filters the list; Back closes the
    keyboard and returns focus to the bar; DOWN then moves to the Serviço chip; a
    click on the bar also opens the keyboard.
  - TV em Directo: hub and Canais de Portugal list load; RTP 2 is dimmed and shows the
    DRM message; RTP 1 plays in ExoPlayer (MediaCodec c2.amlogic.avc.decoder; only an
    audio sink error because this TV has no audio output); overlay shows "EM DIRETO ·
    RTP 1 · 1 / 157".
  - Embed keyboard mode on "Adhure Hum Adhure Tum" (Dublado Canal 1, embedded player): paused
    at 00:05; RIGHT → badge "+10 s", time 00:15; RIGHT×2 fast → badge "+20 s", time
    00:35; LEFT×3 fast → badge "−30 s", time 00:05; OK plays (badge "Reproduzir", time
    advances) and pauses (badge "Pausar"); top bar shows "teclas" and the new hints.
  - Debug build with the same Live TV code: EPG loaded after ~40–50 s and cached
    (epg.tsv 1,860,054 B); "Agora/A seguir" and the UP guide ("Guia · SIC" with
    programmes) shown; RIGHT zapped past DRM RTP 2 to SIC (2 / 157, playing with the
    playlist Origin/Referer headers).
- GitHub Actions: tag `v1.1.0` push ran workflow `Android Release` (run 51992439751,
  18:49:26–18:53:58 UTC, success: tests, release build, signature check, publish).
  That early tag and release are not published anymore: the repository was recreated
  with clean history on 2026-12-27, and v1.2.4 is the first release of the new repository. Settings >
  Atualizações on the TV shows "Versão atual: 1.1.0 (10100)" and, after "Verificar"
  with the release published, "Você está na versão mais recente.".
- TV em Directo lists (release): Canais do Brasil shows "16 canais brasileiros" (CNN
  Brasil, ConecTV Algarve, RFPtv, TV Brasil...) with EPG "Agora/A seguir"; Jogos de
  Futebol shows tabs "Canais (9)" and "Jogos (80)" with sports channels and EPG
  programmes (for example "SL Benfica x CS São João (Direto) · 18:55–20:30"). The UP
  guide inside the live player was opened on the debug build ("Guia · SIC").
- Not verified on the TV: hold OK 0.6 s → cursor mode (`input keyevent --longpress` is
  shorter than 600 ms and only toggled play/pause); GitHub release download and system
  installer end-to-end (tested after the first CI release exists); the UP guide
  inside the release live player (checked on debug); custom M3U/EPG URL and fixture API
  (not implemented).

## Verified results (2026-12-25)

- `./gradlew :app:testDebugUnitTest` on the final sources: 97 tests (13 in
  `ServiceFilterAndAutoplayTest`: platform index parsing and filter, title
  matcher, next-episode and "Mais assistidos" suggestion rules; 2 new tests in
  `StreamModelsTest`: media `playing`/`ended` event parsing and the auto-start
  host gate), 0 failures, 0 errors, 0 skipped (run of 2026-12-25 15:29 UTC on
  the sources of the 15:49 build).
- `./gradlew :app:assembleRelease`: `BUILD SUCCESSFUL` (3m 47s),
  release APK 3,717,789 bytes, SHA-256
  `16faf246c1993bb2a1b67124d15206de2c1852aef55380c6d1607d803b431400` (built 15:49 UTC, installed 15:49:56 UTC over
  the debug test build, data kept; copied to `docs/multiflix-tv.apk`). Earlier
  builds of the day: 15:04 UTC `d703066d…` (3,717,789 bytes), 14:40 UTC
  `6a4a365d…`, 13:51 UTC `4fede724…`, 02:56 UTC `5f556046…` (2,877,778 bytes).
- Autoplay auto-start fix (15:49 build):
  - Debug build (24,228,380 bytes, SHA-256 `d7ff4f1f…`, built 15:31 UTC,
    installed 15:32:01 UTC while the TV was idle): episode "Dexter: Ressurreição
    dublado (2025) · T2 E6" → T2 E7 on Dublado Canal 1 (embedded player), seeked to
    1:04:04 / 1:04:39: `media ended dur=3879` 15:38:40.091, frame-ready/options
    ×2 15:38:51–53, stream `dyn:episode:287225:provider` 15:38:53.995,
    embed-ready 15:38:54.371, `auto-start tap attempt=1` 15:38:56.940, `media
    playing dur=3421` 15:38:57.874, `auto-start skipped: playing` 15:38:57.920.
    T2 E7 started playing automatically.
  - Debug build, movie suggestion: "Adhure Hum Adhure Tum" → "Vingadores:
    Doutor Destino" on Dublado Canal 1 (embedded player), seeked to 1:58:50 / 1:59:32:
    `media ended dur=7172` 15:43:37.737, frame-ready/options ×2 15:43:44–46,
    stream `1065899` 15:43:46.789, embed-ready 15:43:47.183, `auto-start tap
    attempt=1` 15:43:49.782, `media playing dur=8942` 15:43:51.042, `auto-start
    skipped: playing` 15:43:51.082. The suggestion started playing automatically.
  - Manual start check (debug): "Adhure Hum Adhure Tum" started by choosing
    Dublado Canal 1: embed-ready 15:42:32.380, no auto-start tap; one user OK
    press started playback (`media playing dur=7172` 15:42:38.297).
  - No `A fonte não informou o token do player.` in logcat; no `FATAL EXCEPTION`.
  - Release build (15:49 UTC, installed 15:49:56 UTC): manual start of "Adhure Hum
    Adhure Tum" (Dublado Canal 1, embedded player) stayed paused at 0 s (Play button) and
    started after one OK press (audio player started 15:52:41.506; provider clock
    00:28 at 15:53:13, 01:14 at 15:53:57, 02:20 at 15:55:03). Seek to the end
    (~15:55:16; 1:59:32 / 1:59:32, Replay): countdown card "Sugestão do Mais
    assistidos / Vingadores: Doutor Destino" at 15:55:19; old audio player stopped
    15:55:21.428; new audio player started 15:55:27.058 (no input after the seek);
    new title "tt21357150-Vingadores: Doutor Destino Dublado" mounted by 15:55:34;
    provider clock 02:12 → 02:23 of 2:29:02 at 15:56:47–58 with Pause button; no
    `FATAL EXCEPTION`. TV left idle on the Buscar results screen, no active media
    player.
- Requests of 2026-12-25 afternoon (focus scrolling, filter by service,
  autoplay, icon) on the TV with the release APK:
  - Focus scrolling (13:51 build, same code in the 15:04 build): on Home the
    hero buttons no longer move the screen on RIGHT/LEFT (screen-recording
    frames: no movement). Moving RIGHT across visible cards of the recent row
    does not scroll the row; only a card cut off at the edge scrolls, by the
    minimum distance to show it fully. Moving DOWN into a cut row scrolls the
    column once.
  - Filter by service (15:04 build): Filmes and Séries show the "Serviço" chip
    row (Todos, Netflix, Prime Video, Disney+, HBO Max, Apple TV+). Filmes →
    Netflix: subtitle "Netflix · 2.414 filmes no catálogo", sort, genre and year
    chips hidden, local query "dando" → "Netflix · 1 resultado para “dando”";
    tapping the card resolved "Dando o Troco" on the active source and opened
    its Details page. Séries → Netflix: "Netflix · 1.553 séries no catálogo"
    (series only); "Todos" returned to the source list ("30 títulos
    carregados · role para carregar mais"). In Buscar, Netflix + "harry" gave
    3 results; "Limpar" returned to "Netflix · 3.967 títulos no catálogo" with
    the grid at the top. No `FATAL EXCEPTION`.
  - Autoplay (15:04 build, before the auto-start fix): at the end of an embed
    video the app shows a 5-second countdown card; then the next title opens
    with the same idioma and canal.
    - Episode: "Dexter: Ressurreição dublado (2025) · T2 E6" (Dublado Canal 1,
      embedded player) seeked to 1:03:59 of 1:04:39; log `media ended dur=3879` at
      14:47:39; recording frames show "Próximo episódio … T2 E7 … começa em 5s /
      3s / 1s" → "A seguir" → options, stream `dyn:episode:287225:provider`,
      embed-ready at 14:47:50 (Dublado · Canal 1). One OK on the provider
      poster started playback (JW controls showed 00:32 / 57:01; audio focus
      requested).
    - Movie suggestion: "Adhure Hum Adhure Tum" (Dublado Canal 1, embedded player)
      seeked to 1:58:16 of 1:59:32; log `media ended dur=7172`; countdown card
      "Sugestão do Mais assistidos / Vingadores: Doutor Destino / … começa em
      1s" (`/tmp/hump/ms1.jpg`) → "A seguir" → new page with the same idioma and
      canal. The first try failed: the source page replaces its player frame
      once right after load, so the commands sent to the first frame were lost
      ("A fonte demorou para abrir o player deste canal"). Fix: the frame script
      tags each message with a frame id; the app ignores replaced frames and
      repeats a pending play/embed command once for the new frame. After the
      rebuild the same test logged frame-ready, options, frame-ready, options,
      stream 1065899 (embedded player), embed-ready (15:08:09–10) and the provider
      player of "Vingadores: Doutor Destino" was on screen (paused poster with
      the play icon, as on a manual channel start).
    - Note: in the 15:04 build the provider player started paused; after the
      next page opened, one OK press started the video (same as a manual start).
      The later 15:49 build starts it automatically (see the
      auto-start fix entry above).
  - Icon (15:04 build): the app top bar shows the purple P mark; the Google TV
    launcher "As suas apps" row shows the "MultiFlix TV" tile with the new
    purple P icon (`/tmp/hump/ico7.jpg`). The TV banner was not seen in the
    launcher's home rows.
- Earlier device checks on a Chromecast with Google TV 4K (`sabrina`, Android 14 /
  SDK 34), builds up to 02:56 UTC:
  - New source rows appear on Home: the source home page returned 7 rows
    (Destaques, Mais assistidos, Filmes Online, Séries Online, Últimos episódios,
    Filmes mais bem avaliados, Séries mais bem avaliadas). On the TV, Home showed
    "Mais assistidos" right after "Séries Online", then "Últimos episódios" and
    "Filmes mais bem avaliados". "Séries mais bem avaliadas" is in the saved home
    data and sits below them (not scrolled into view).
  - Cache-first start (debug build with temporary timing logs, removed from the
    final source): after the saved home page was read, the hero with 5 slides and
    14 rows replaced the loading state in about 1.1 s (two launches: 1.26 s and
    1.08 s). The home request got a network slot at once; the fetch took 1.3 s
    and the HTML parse 6.1 s on this device while the UI was busy. The rows from
    the fresh fetch (7 source rows) replaced the saved rows after that.
  - Refresh when the app returns to the foreground: the home cache time in Room
    changed from 01:06 to 01:22:13 (local time) after HOME then relaunch, more
    than 90 s after the last fetch (debug build, database read with `run-as`).
  - Startup force refresh when the saved page is older than 5 minutes: logged as
    `mustFetchNow=true`, followed by the 7-row home fetch (debug build).
  - Release APK (installed over the debug app with `adb install -r`): cold start
    "Displayed ... +1s429ms" (debug build: +5s612ms and +6s013ms). The home
    skeleton showed at about 3.5 s with "Carregando destaques..."; the full hero
    and "Abertos recentemente" posters were on screen at about 7 s. The Details
    screen of "O Segredo de Um Milhão de Dólares: México" rendered, and the
    Filmes tab loaded "30 títulos carregados" with filters and sort chips. No
    `FATAL EXCEPTION` in logcat.
  - Startup jank in logcat: the debug build logged about 10 `Davey! duration`
    frames (up to 7.9 s) and 7 "Skipped frames" lines; the release build logged
    3 `Davey! duration` frames and 2 "Skipped frames" lines.
  - Embed cursor auto-hide (release APK rebuilt at 01:46 UTC, installed 01:46:39,
    cold start +1s211ms): "O Segredo de Um Milhão de Dólares: México · T1 E1" was
    started on Canal 1 Dublado (embedded player). At 14 s after start the screen
    showed the video with no cursor, no top bar and no hint. One D-pad RIGHT
    press plus an immediate device-side capture showed the cursor next to the
    player's pause icon, with the top bar and hint. A capture 2.5 s after the
    press showed no cursor, with the top bar and hint still visible (they hide at
    5 s). No `FATAL EXCEPTION`. Screenshots `/tmp/pft-u0.jpg`-`u2.jpg`.
  - Tile layout / embed seek scrub (release APK built 02:56 UTC, SHA-256
    `5f556046…`, installed 02:56:34): Home row tiles now have one fixed height
    (2 title lines + 1 subtitle line; loading placeholders match; row headers
    keep 36 dp), so a row does not change height when the focus moves or when
    its content arrives. On the TV ("Dexter: Ressurreição dublado (2025) · T2
    E6", Dublado Canal 1, embedded player): a long OK press entered scrub
    mode (hint "Direcional: ajustar o tempo · OK: fixar · Voltar: cancelar",
    bright guide line); two D-pad RIGHT presses moved the player's drag
    tooltip to 30:06 with the progress at the cursor; OK committed the seek
    and playback continued (30:28 after the next controls tap). A short OK tap
    still clicks (the finger lifts on OK release). No `FATAL EXCEPTION`.
    Screenshots `/tmp/pq-s0.jpg`-`s9.jpg`, `/tmp/pq-h0.jpg`, `/tmp/pq-h1.jpg`.
- Earlier playback checks (debug build, same day): "Assistir" opened the in-app
  picker (Dublado/Legendado, Canal 1-4 on Dublado, Canal 1 + Legendas
  Português/Desligado on Legendado). Canal 1 Dublado (embedded third-party player)
  played full-screen with the native top bar, cursor, OK pause and Back to the
  picker; Legendado Canal 1 (embedded third-party player) also played ("Legendado ·
  Canal 1 · player da fonte"). No crash.
- Live source check: for the tested title the source player lists Dublado
  channels (several embedded player providers) and Legendado
  (another embedded player); all returned embed pages, not HLS/MP4. A desktop
  `curl` check showed packed player setup, obfuscated scripts and challenge pages.

### What was not verified

- Re-tap of the active tab on the device: the refresh signal is wired in
  `MultiFlixRoot.selectTab` and consumed by the Home and Catalog view models.
  This gesture was not run on the device on this build.
- Startup force refresh and resume refresh in the release build itself: R8
  strips `Log.d`, and the release package is not debuggable (`run-as` cannot
  read its database). Both paths were verified on the debug build with the same
  code.
- Cache-first speed: the saved home is not shown instantly. On the release build
  the hero still showed "Carregando destaques..." at about 3.5 s after start and
  the full home was visible at about 7 s (cold start).
- Playback on the release build: the 15:04 release was checked for the embed
  mount during the cursor check only. The 15:49 release was used for the
  autoplay auto-start check (movie suggestion "Adhure Hum Adhure Tum" → "Vingadores:
  Doutor Destino" on Dublado Canal 1), including provider playback time advancing;
  manual OK tap-to-pause on a release build was not re-tested (verified on debug
  builds).
- Native ExoPlayer playback with subtitles on the device: no channel tried
  returned an HLS/MP4 address (all returned embed pages). The HLS/MP4 path,
  the caption mapping and the validation rules are covered by unit tests only.
- Embed providers: only one embedded player was fully verified on the device.
  Playback and autoplay auto-start on the other embedded providers were not
  tested. The auto-start host gate never taps challenge/CDN hosts.
- The provider player's own controls (play/pause, seek, settings, CC, fullscreen)
  belong to the provider and were not tested beyond tap-to-pause through the
  cursor.
- Long sessions, WebView memory use and behaviour after network loss were not
  measured.
- Re-run of lint, instrumentation test and earlier UI screens (Search, My List,
  Settings dialogs, import/export, home row edits) on this build were not
  repeated. Lint on the previous build: 0 errors, 62 warnings.
- Episodes are parsed from fixtures; live episode synopses are not supplied by
  the source and are shown as unavailable.

## Device cleanup (Chromecast with Google TV 4K, 2026-12-25)

Optional steps done on this device to free memory and reduce UI lag. They do not
change the system image, and all of them can be undone.

- Uninstalled for user 0 (reversible; other users and app data are not touched):
  - `com.google.android.videos` (Play Filmes)
  - `com.google.android.play.games` (Play Games)
  - `com.google.android.feedback` (Feedback do Google TV)
  Restore with: `adb shell cmd package install-existing <package>`.
- Already disabled on this device before this work (not changed):
  `com.google.android.apps.education.cast2class` (Classroom) and
  `com.google.android.tvrecommendations` (home screen recommendations).
- Kept: Play Store (`com.android.vending`), the Google TV launcher, Google Play
  services, Android System WebView, the input method and the Cast/MediaShell
  components.
- Animation scales set to 0.5 for faster menu response:
  `adb shell settings put global window_animation_scale 0.5`,
  `adb shell settings put global transition_animation_scale 0.5`,
  `adb shell settings put global animator_duration_scale 0.5`.
  Restore with `1.0` for each key.
- Free memory on the device after cleanup: `MemAvailable` 768-860 MB of
  1,974,804 kB total (it changes with the running apps).

## Tests

- `ParserFixturesTest`: 12 real HTML fixtures (home, movie/series listings,
  categories, year, search, collections, movie details, series details, empty
  search, not found) covering parsing, canonical ids, pagination totals and
  episode lists.
- `SourceConfigValidatorTest`: URL rules, HTTPS-only, IP/host refusal, limits,
  import/export validation, normalisation.
- `SourceUrlTest`: relative canonical ids, trailing slash, disallowed paths
  (`wp-json`), cross-domain path reuse.
- `SourceHealthCheckerTest`: available, DNS failure, timeout, 403/404/429/5xx,
  unexpected content, redirect handling.
- `RemoteConfigFetcherTest`: HTTPS, size limit, redirect limit and rejection,
  HTTP errors.
- `PlaybackResolverTest`: website action only, HTTPS required, invalid id.
- `StreamModelsTest`: HLS/MP4/embed detection, HTTPS-only stream and caption rules,
  picker/options and error messages, embed links kept for the in-app source
  player, invalid addresses rejected, subbed-language detection, clock format,
  media playing/ended event parsing and the auto-start host gate (14 tests).
- `DefaultContentRepositoryTest`: 5-minute freshness cap, profile cache duration
  below the cap, forced home refresh, cache-first peek after restart, fresh Room
  copy reused inside the freshness window, home age, failed refresh keeping the
  saved copy, offline fallback, host-scoped cache keys, failure recording.
- `DefaultLibraryRepositoryTest`: My List toggle and Recently Opened.
- `DefaultSourceRepositoryTest`: profiles, URL priority, import/export, revert,
  remote manifest apply and failure retention.

`app/src/androidTest/.../AppSmokeTest.kt` checks that the target package and
application class are wired on a device. It passed on the Chromecast 4K device
with `connectedDebugAndroidTest`.

## Configuration

See `SOURCE_CONFIGURATION.md` for the JSON schema, settings instructions, health
states and remote manifest rules.

## Playback and limitations

- Every play action resolves to `PlaybackAction.OpenSourcePage` (the public
  playback page of the active source). MultiFlix publishes no documented media
  endpoint. The playback page embeds the source's player (hosted on the source player origin), which
  owns the Dublado/Legendado tabs, channels and subtitle files.
- The player works in two steps. A helper WebView loads the public playback
  page in a locked-down configuration (HTTPS only, no mixed content, no file
  access, no geolocation/camera/microphone, no TLS bypass, new windows blocked).
  A small script runs only in the player frame origin (limited to the source player host,
  AndroidX WebKit origin rules) and reads the channel list the page itself
  renders. When a channel is chosen, the script asks the page's own arena API
  for that channel (the same request the page's click handler makes) and posts
  the stream address to the app.
- Direct channels (HLS/MP4) are played by Media3 ExoPlayer from the original
  source; the helper page is hidden behind the app UI. Only HTTPS stream and
  subtitle URLs are accepted. Subtitles come from the source as WebVTT
  ("Português") and are selected in the player (Legendas).
- Many channels on the tested source are external embed pages from third-party
  web players, not HLS/MP4. Those providers use
  obfuscated loaders, Cloudflare Turnstile checks or anti-inspection code, so
  the app does not extract or decrypt their streams. For these channels the app
  lets the source page mount the provider player and shows only that player
  full-screen inside the app (main-frame script hides all siblings of the player
  iframe; the source's preroll prompt is bypassed so the chosen channel mounts
  right away; the helper domain's `RteamPreroll` prompt is not shown). Playback
  of those channels is done by the provider's own web player, with the app's
  top bar, cursor and Back-to-picker around it. Turnstile checks are not solved; if a provider blocks the WebView, the app shows
  the error card with "Tentar de novo", "Escolher outro canal" and "Voltar".
  `/wp-json/` is not used.
- `NativePlayerScreen` exists for a future direct-URI interface only and is not
  reachable from MultiFlix content.
- The catalogue pages do not expose episode descriptions or "Most Watched"/
  "Popular" feeds. Those are not invented. Cast, rating, runtime, year and genres
  appear only when present in the page. Idioma/canal/legenda choices come from
  the source player's own channel list.
- "Abertos recentemente" is local and tracks opened titles, not video progress.
- The remote manifest is not digitally signed. It is protected by HTTPS and
  strict validation only.
- Live TV (TV em Directo): the channels and the guide come from a public IPTV
  playlist and guide service, a list of official public streams. The app does not host
  or decrypt streams. Channels marked DRM (ClearKey) or plain HTTP are shown dimmed
  and cannot be played; a dead or geo-blocked official stream shows the error
  message and a retry. A custom M3U/EPG URL is not implemented.
- Embed keyboard mode sends only standard HTML5 video commands (play, pause,
  currentTime) to the provider's own video element; it does not read or decrypt
  provider streams. Providers that use Turnstile or other protections are still
  not bypassed.
- Auto-update is not silent: Android shows its own install confirmation screen
  and the user must accept it. The first install of this version required one
  uninstall/reinstall because the signing key changed from the debug key to the
  release key (app data on the TV was reset once).
- The delivered APK is a release build (R8 minified) signed with the personal
  release key stored in `~/.multiflix-tv-release/` (certificate SHA-256
  `51bea0fa430765fef662d5ca387f6ff026bf42353776d67156da87278609e47d`). This is
  not a Play Store key; keep the keystore and its backup safe. The same key is
  stored in the GitHub Actions secrets for the release workflow.
- GitHub releases: push a tag `vX.Y.Z` (for example `v1.1.0`) to run
  `.github/workflows/android-release.yml`. The workflow runs the JVM tests, builds
  and signs the release APK with versionCode `MAJ*10000 + MIN*100 + PATCH`, checks
  the signature and publishes a GitHub Release with the asset
  `multiflix-tv-<versionCode>.apk` and a SHA-256 in the notes. The app checks the
  latest release of `pagamim/multiflix-tv`.

## Documentation

- `ARCHITECTURE_DECISION.md`: reference project review, why the app is a clean
  implementation, licence implications and integration limits.
- `SOURCE_CONFIGURATION.md`: settings, JSON format, validation rules, health
  states, remote manifest and caching behaviour.
- `LICENSE_NOTICES.md`: reference projects and third-party libraries.
- Project state file (full context for another agent):
  `~/Documents/Default Project/MultiFlix_TV_State.md`.

## Project layout

```
app/src/main/java/com/application/multiflix/
  core/        network, database (Room), datastore, error text
  data/        source client, parsers, validator, repositories
  domain/      models and repository interfaces
  playback/    PlaybackResolver, stream models, source page helper (native ExoPlayer bridge + embed player surface)
  ui/          Compose for TV screens, components (GridFocus, SearchField), theme
  ui/live/     TV em Directo screens and LiveViewModel
  update/      GitHub Release auto-update (AppUpdater, UpdateInstallReceiver)
  data/live/   public IPTV M3U/EPG parsers, filters and LiveRepository
  work/        WorkManager refresh
  di/          AppContainer (manual dependency graph)
.github/workflows/android-release.yml  tag v* -> tests -> signed APK -> GitHub Release
app/src/test/             JVM tests and 12 HTML fixtures
app/src/androidTest/      Compose smoke test
docs/                     delivered APK (release build)
scripts/build-debug.sh    debug build helper
scripts/build-release.sh  release build helper
```
