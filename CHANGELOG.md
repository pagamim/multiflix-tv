# Changelog

All notable changes to MultiFlix TV are listed here. The app shows the same notes in a
small "Novidades" / "What's new" popup once after each update.

## v1.2.4 — 2026-12-27

### Fixed
- Startup crash (`IllegalStateException`: "Reading a state that was created after the
  snapshot was taken or in a snapshot that has not yet been applied") that could close
  the app on launch. The background TV-provider sync (recent titles) read the Compose
  language state through `l()` from an IO thread. `l()` now reads Compose state only on
  the main thread and uses a thread-safe copy on background threads; added `StringsTest`.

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
