# Licence notices

MultiFlix TV is an unofficial personal client for Android TV / Google TV.
It has no affiliation with MultiFlix. MultiFlix names, content, artwork and
trademarks belong to their owners.

## Application code

The application source in this project is original work written for this project.
No third-party application code was copied or adapted.

## Reference projects (reviewed, not included)

These projects were inspected for architecture and licence terms. None of their
code or assets is part of this application or APK.

| Project | Licence | Use |
|---|---|---|
| Lumera (LumeraD3v/Lumera) | GPL-3.0 | Reference for TV approach only. Not adapted. |
| Wholphin (damontecres/Wholphin) | GPL-2.0 | Reference only. Not adapted. |
| Jellyfin Android TV (jellyfin/jellyfin-androidtv) | GPL-2.0 | Reference only. Not adapted. |
| GoAnime (alvarorichard/GoAnime) | MIT | Research reference for source configuration and MultiFlix limits. No code copied. |
| StreamVault (kamalexandre/streamvault-iptv) | Source-available, non-commercial | Reference only. Not reused. |

Because no GPL code was copied or modified, the GPL obligations of those projects
do not apply to this codebase. This would change if any code from them were added
later.

## Third-party libraries in the app

Versions are declared in `gradle/libs.versions.toml`.

| Library | Version | Licence |
|---|---|---|
| Kotlin standard library | 2.0.21 | Apache-2.0 |
| kotlinx-coroutines (core, android, test) | 1.9.0 | Apache-2.0 |
| kotlinx-serialization-json | 1.7.3 | Apache-2.0 |
| AndroidX Core KTX | 1.15.0 | Apache-2.0 |
| AndroidX Activity Compose | 1.9.3 | Apache-2.0 |
| AndroidX Lifecycle (runtime, viewmodel-compose) | 2.8.7 | Apache-2.0 |
| Jetpack Compose (BOM; ui, graphics, foundation, material3, material-icons-extended) | 2025.02.00 | Apache-2.0 |
| AndroidX TV Material | 1.0.1 | Apache-2.0 |
| AndroidX Room (runtime, ktx, compiler) | 2.6.1 | Apache-2.0 |
| AndroidX DataStore Preferences | 1.1.3 | Apache-2.0 |
| AndroidX WorkManager | 2.10.0 | Apache-2.0 |
| AndroidX Media3 (ExoPlayer, UI) | 1.4.1 | Apache-2.0 |
| OkHttp | 4.12.0 | Apache-2.0 |
| Jsoup | 1.18.3 | MIT |
| Coil Compose | 2.7.0 | Apache-2.0 |

## Test-only libraries

| Library | Version | Licence |
|---|---|---|
| JUnit | 4.13.2 | Eclipse Public License 1.0 |
| MockK | 1.13.13 | Apache-2.0 |
| OkHttp MockWebServer | 4.12.0 | Apache-2.0 |
| AndroidX Test Core | 1.6.1 | Apache-2.0 |
| AndroidX Test Ext JUnit | 1.2.1 | Apache-2.0 |
| AndroidX Test Espresso Core | 3.6.1 | Apache-2.0 |
| AndroidX Room Testing | 2.6.1 | Apache-2.0 |
| Compose UI Test (JUnit4, Manifest) | 2025.02.00 BOM | Apache-2.0 |

Transitive dependencies keep their own licences (for example Okio under
Apache-2.0). Their POM files and licence texts are included in the resolved
artifacts in the Gradle cache. Before distributing an APK, include the applicable
licence texts and attribution notices for every bundled library (Apache-2.0
requires keeping its NOTICE and licence text; MIT requires its copyright and
permission notice).

## Content and playback

- The app reads public HTML catalogue pages only.
- It does not host, download or redistribute video streams.
- It does not use `/wp-json/`, private APIs, hidden media URLs, DRM or anti-bot
  bypasses, or TLS validation bypasses.
- Playback opens the public watch page of the source in a secure WebView or in the
  device browser.
