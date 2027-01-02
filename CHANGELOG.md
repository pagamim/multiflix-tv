# Changelog

All notable changes to MultiFlix TV are listed here. The app shows the same notes in a
small "Novidades" / "What's new" popup once after each update.

## v1.2.16 — 2027-01-02

### Fixed
- The update check is safer: an error while reading a version's release notes can no longer block an update.

## v1.2.15 — 2027-01-01

### Fixed
- An error when checking for updates on some TVs is fixed; the update check works again.

## v1.2.14 — 2027-01-01

### Fixed
- Update dialogs and release notes now follow the language selected in Settings, including
  before installing a new version.
- Series whose source page has no episode list, or that were opened from recent episodes,
  now load their episodes and start playback correctly; the play button shows Assistir/Watch.

## v1.2.13 — 2026-12-31

### Fixed
- Home hero slideshow now shows the complete artwork for each title without zooming or cropping.
  The side areas are filled with a blurred, dimmed copy of the same artwork, so the whole image
  stays readable and the hero still fills the screen.

## v1.2.12 — 2026-12-31

### Added
- Refreshed Live TV "TV em Directo" hub: Portugal and Brazil flags, soccer-ball icon for Sports, Brazil
  categories with channel logos, EPG and offline cache fallback, and an always-refreshed Desporto
  matches/channels list with live/upcoming/finished states and best-link ranking on each entry.
- Three public Live TV providers merged with HTTPS filtering and blocked-host skip, plus a new embedded
  player with D-pad controls, auto-start, captcha helper, failover probes, and generic Link/Stream
  switching that recreates the player when the source changes.

### Fixed
- Home hero: "Assistir" / "Watch" on a series now opens the normal Details episode menu; movies still
  start direct playback. The hero no longer picks "Últimos episódios" cards.
- Home hero slideshow now uses one full-bleed cropped image with no side bands or visible seams.
- The update/changelog dialog is height-bounded and its notes scroll with D-pad or touch while the
  action button stays pinned at the bottom.

## v1.2.11 — 2026-12-31

### Added
- New opening loading screen (approved design). Input is ignored while the animation runs.
- Redesigned Home hero: centered full artwork over a dimmed backdrop, one dot per slide,
  controls aligned to the right.

### Fixed
- Filmes/Séries poster grid no longer jumps while moving focus. Up from the first row moves
  to the year/genre/service rows, and choosing a genre filters the titles and returns focus
  to the first card.
- "Últimos episódios" cards now show the series name with a season/episode label (for
  example `T2 E6`) and a localized `Novo` / `New` tag.
- The playback warning card no longer appears too early while a Cloudflare/captcha page is
  loading. Protected hosts get a 45-second grace period. While the timeline is preparing,
  Left/Right shows a "Preparing timeline…" message instead of doing nothing.
- In the source player, Back now hides the seek bar/OSD first; a second Back exits.
- The update/changelog dialog is limited in height and its notes scroll, so the action
  button stays visible with long notes.

## v1.2.10 — 2026-12-29

### Added
- Settings Support section with **Pedir suporte** / **Request support** (large text
  field of up to 4000 characters plus a contact e-mail field) and **Enviar feedback** /
  **Send feedback** (same large text field, no e-mail field), both with **Enviar** /
  **Cancelar** buttons. Messages are stored in Supabase `support_requests` and delivered
  by e-mail to the MultiFlix team (`mail.informacoes@gmail.com`).
- Automatic Skip Intro using public IntroDB metadata: the player reads the public
  IMDb/TMDB id from the source page, fetches the intro segment with conservative
  confidence/duration checks, caches it locally in Room (`intro_segments`) and shows
  **Pular abertura** / **Skip intro** in the player options and top-right pill (embed)
  and native controls while the intro is active. Manual marking controls remain removed.
- Settings update wording now says **Verificar atualizações** / **Check for updates** and
  the update description no longer mentions GitHub.

### Changed
- Fused non-pausing seek bar: one timeline for the embed and native players. Up opens
  the bar, Left/Right move the preview in 5-second steps (holding accelerates), OK
  confirms and Back cancels; playback is not paused while previewing and content info,
  current time and duration stay visible.
- Hold Left/Right in standard keyboard mode uses timer-driven hold stages (initial
  delay then accelerating step sizes), fixing physical-remote hold seek that moved only
  one second at a time.
- Focus reveal: focused hero and cards scroll fully into view (`FocusReveal` /
  `BringIntoViewRequester`), keeping the Home hero slideshow and Settings cards visible
  after vertical navigation.
- Provider track/audio/subtitle labels are localized in Portuguese/English (`Português`
  / `Portuguese`, etc.); regex matching is precompiled and cached per language.
- Player CC/audio options auto-hide after 5 seconds; recently watched series dedupe
  prefers the clean series row.
- Embed D-pad handling: D-pad keys are forwarded to Compose before the provider WebView
  and focus restore/guards keep player controls and options reachable.
- TV text fields: OK opens the keyboard, D-pad moves between fields and editing stays
  active after the keyboard closes.

## v1.2.9 — 2026-12-28

### Added
- Circular horizontal focus wrap on every menu and row: Left on the first item jumps
  to the last item and Right on the last item jumps to the first item (top bar, settings,
  home hero, catalog filters, details seasons, search, live TV, dialogs and player
  controls).
- Hourly update check. When a newer GitHub release exists, a mandatory popup shows the
  version and the changelog (release notes, with the local changelog as fallback). The
  popup cannot be closed and stays through download, permission and install errors.
  While a player screen is open, the popup waits until playback finishes.

### Changed
- Removed the manual Skip Intro marking and skip controls from the production app
  (per the v1.2.8 next-release decision).

## v1.2.8 — 2026-12-28

### Added
- Skip Intro (Phase 1, manual timestamps): while playing a movie or episode, open the
  player options and use "Marcar intro: início" / "Marcar intro: fim" to save the opening
  range. The segment is stored locally in Room (`intro_segments`, keyed by the movie or
  season/episode) and survives app restarts. Inside the saved range, the embed player
  shows "Pular abertura" first in the options row (with the footer hint) and a persistent
  top-right "Pular abertura · Baixo + OK" pill, while the native player adds Skip intro
  and Mark intro buttons to its controls. OK/activate skips to the segment end and
  resumes playback, with a badge/hint confirmation. Entering the intro window shows the
  controls automatically; normal seek, OSD and CC/audio controls outside the window are
  unchanged. Manual timestamps only — IntroDB lookup is not included in this phase.

## v1.2.7 — 2026-12-28

### Added
- Selectable seek timeline in the player (the "premium" seek experience). When the
  timeline is selected, Left/Right move the preview 5 seconds per tap; holding accelerates
  through timed stages (about 20 s/s up to 30 min/s, driven by time held, not key-repeat
  count). Up opens quick navigation (Início / Fim) and OK selects the endpoint; OK confirms
  the preview, Back cancels and restores the playback state, and an untouched preview
  confirms after 6 s (never while quick navigation is open). The overlay shows the selected
  time, actual playback time, total, remaining time, a distinct selected knob, an actual
  playback marker, direction and speed chevrons. Endpoint jumps never start another episode.
  The normal player keys (CC/audio with Down, play/pause with OK, ±10 s clicks) remain
  available when the timeline is not selected. Works on the native player (Up shows
  controls, Up moves focus to the timeline, OK or Left/Right opens it) and on source-player
  channels (Up shows the OSD, Up again selects the timeline).

### Fixed
- Source domain changes no longer show "A fonte redirecionou para outro endereço". When a
  source request is redirected to a new HTTPS host that confirms the source identity, the
  app adopts the new address silently and saves it in the active profile (old URL kept as
  alternate); details, catalogue and playback continue with no message on screen. Existing
  installs that still store a legacy default domain move silently to
  the current default at startup; the health check now follows cross-host
  redirects and verifies identity on the final page.
- Subtitle/audio picker list: the list now scrolls with the selected row, so the active
  choice never leaves the screen on large CC lists. Back closes the list again (the key
  handler was consuming Back while the list was open).

### Changed
- Release workflow uploads every APK with the fixed asset name `multiflix-tv.apk`, so
  `https://github.com/pagamim/multiflix-tv/releases/latest/download/multiflix-tv.apk` stays
  valid across releases. The in-app updater reads the version from the release tag for that
  asset and still accepts older `multiflix-tv-<versionCode>.apk` assets.

## v1.2.6 — 2026-12-27

### Fixed
- Recently-watched preview row deep link on Google TV Home: tapping a tile now opens the
  title's Details screen. `MultiFlixRoot` consumed the open request before suspending on
  `observeRecent().first()`, so changing the state cancelled the effect; it now looks up
  the item first (rethrowing `CancellationException`) and consumes the request after.
- Watchdog card focus: the helper WebView focus is cleared while the card is shown, so
  the first D-pad press selects "Tentar de novo" instead of landing on the wrong control.

### Added
- Stuck/dead provider watchdog for embed channels: after 13 seconds with the provider
  player mounted but no playback evidence (not playing and no progress after 0:00), the
  app shows a native card with "Tentar de novo / Escolher outro canal / Continuar
  esperando". Read-only request URL observation detects Cloudflare challenge hosts for a
  clearer message; requests are not changed or blocked.

## v1.2.5 — 2026-12-27

### Fixed
- Startup crash (`IllegalStateException`: "Reading a state that was created after the
  snapshot was taken or in a snapshot that has not yet been applied") that could close
  the app on launch, still present in 1.2.4. Root cause: the global Compose language
  state (`AppStrings.language`) was first created during the first composition, after
  the composition snapshot existed; the first `l()` call in the UI then threw.
  `AppStrings.ensureInitialized()` now creates the state on the main thread in
  `Application.onCreate()` before any composition, and `l()` falls back to the
  thread-safe language copy if a Compose state read ever fails. `HealthText` and
  `CountText` use the thread-safe accessor. Added tests in `StringsTest` and
  `ChangelogTest`.

## v1.2.4 — 2026-12-27

### Fixed
- First attempt at the startup crash fix: `l()` no longer reads the Compose language state
  from background threads (it uses a thread-safe copy there); added `StringsTest`.
  This did not stop the main-thread crash; the complete fix is in v1.2.5.

## v1.2.3 — 2026-12-27

### Added
- Quick subtitle and audio picker: OK on the Legenda or Áudio chip opens a list with every
  track reported by the player, plus **Desligado** / **Off** for subtitles.
- Small "what's new" popup shown once after the app updates to a new version.
- Recently opened titles are published to the TV provider as Watch Next programs and as a
  "MultiFlix" preview-channel row. The rows are stored, but the stock Google TV home only
  shows rows from apps approved by Google, so on Google TV these rows stay hidden.

### Changed
- Hold Left/Right while playing to seek at 1 second per step; a single click still jumps
  10 seconds, and fast clicks still stack (20 s, 30 s, ...). The OSD shows the position
  while seeking.
- Down on the player opens the options row; OK opens the new picker list instead of
  cycling track by track.
- Subtitle/audio picker works the same on Dubbed and Subbed streams.

### Fixed
- Subbed streams: choosing "Off" no longer needs repeated OK presses; the picker lists
  the active provider subtitle and Off directly.

## v1.2.2 — 2026-12-27

- Real CC/audio options in the DOWN menu: JW Player captions and audio tracks (Canal 1
  Dubbed) and the embedded player's subtitle list (Subbed and Canal 2).
- Canal 2 (embedded provider): the provider "Voltar" pill is hidden while watching.
- Home: the "Ver tudo" tile only appears after RIGHT on the last card of a mapped row.
- Includes all v1.2.1 fixes (player fixes, password mask, English UI, "Ver tudo" tabs).

## v1.2.0 — 2026-12-26

- MultiFlix rebrand, launcher icon, banner, Settings rework with Portuguese/English.
- Home hero slideshow, service filters, autoplay countdown, in-app update from GitHub.
