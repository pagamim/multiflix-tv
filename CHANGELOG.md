# Changelog

All notable changes to MultiFlix TV are listed here. The app shows the same notes in a
small "Novidades" / "What's new" popup once after each update.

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
  Dubbed) and the vidsrc/stellar subtitle list (Subbed and Canal 2).
- Canal 2 (superflix): the provider "Voltar" pill is hidden while watching.
- Home: the "Ver tudo" tile only appears after RIGHT on the last card of a mapped row.
- Includes all v1.2.1 fixes (player fixes, password mask, English UI, "Ver tudo" tabs).

## v1.2.0 — 2026-12-26

- MultiFlix rebrand, launcher icon, banner, Settings rework with Portuguese/English.
- Home hero slideshow, service filters, autoplay countdown, in-app update from GitHub.
