# Source configuration

The default and only preset source profile is **MultiFlix**: a configurable public
content source URL, stored only in the active profile.

No domain is hardcoded in content code. Every request resolves a canonical
relative path (for example `filmes/duna-parte-dois/`) against the base URL of the
active profile. Changing the domain keeps saved items usable.

## Change the source in the app

Open **Ajustes** (Settings):

- **Fonte ativa**: shows the active profile, URL, health badge, last successful
  check and last error.
- **Testar fonte**: checks the primary URL and each alternate URL one at a time.
- **Trocar perfil / Adicionar perfil**: switch or add profiles. A new profile is
  not activated automatically. Up to 20 profiles are allowed.
- **Editar URL principal**: set and test a new primary URL. The previous primary
  is kept at the top of the alternate list.
- **URLs alternativas**: add, remove, move up/down and promote to primary.
  Up to 12 alternates per profile.
- **Configuração remota (opcional)**: set an HTTPS URL for a JSON manifest and use
  **Atualizar agora**.
- **Importar, exportar e reverter**: paste JSON to import, view/copy JSON on export,
  save it to a file, or revert to the previous valid configuration.
- **Reprodução**: explains that playback uses the app's native player with a
  picker for idioma, canal and legenda, and that channels and streams come from
  the public page of the source's player.
- **Linhas da tela inicial**: turn home rows on/off, reorder them and restore the
  default order.

Export saves `multiflix-tv-config.json` in the app-specific external folder
`Android/data/com.application.multiflix/files/`; the full path is shown in the
dialog.

## Profile validation rules

- `configVersion` must be `1`.
- 1 to 20 profiles; at least one enabled; `activeSource` must exist and be enabled.
- `id`: lowercase letters, digits and hyphen, 2 to 32 characters, unique.
- `name`: not empty, at most 80 characters.
- `baseUrl` and each alternate URL:
  - HTTPS only (HTTP is refused).
  - Public hostname with a dot. No IP literal, `localhost`, `.local` or `.internal`.
  - No user name, password, query string or fragment.
  - At most 2048 characters.
  - Normalised with a trailing `/`; default port `:443` is removed.
- Alternates: at most 12, no duplicate and not equal to the primary URL.
- `requestTimeoutSeconds`: 5 to 60 (default 15).
- `cacheDurationMinutes`: 1 to 1440 (default 30). Freshness window for cached
  pages. The app caps it at 5 minutes so new content on the source appears
  quickly; a smaller value is respected. Older copies stay in Room for offline
  use. The home screen always refreshes in the background when the app opens,
  returns to the foreground or the active tab is chosen again (90 s window).
- `identityMarkers`: at least one non-empty string, each at most 60 characters.
  They are lowercased and matched against the homepage `<title>` and
  `og:site_name` during health checks (default is the site identity marker of the active profile).
- Imported JSON: object, at most 256 KB. Invalid JSON or invalid fields reject the
  whole file and leave the current configuration untouched.
- On import or normalise, `priority` is set to the list position. Profile order
  is the list order.

## JSON format

Example import/export file:

```json
{
  "configVersion": 1,
  "updatedAt": "2026-12-24T20:00:00Z",
  "activeSource": "principal",
  "sources": [
    {
      "id": "principal",
      "name": "Fonte principal",
      "baseUrl": "https://source.example/",
      "alternateBaseUrls": [
        "https://alt.example.org/"
      ],
      "enabled": true,
      "priority": 0,
      "requestTimeoutSeconds": 15,
      "cacheDurationMinutes": 30,
      "lastSuccessfulCheck": "2026-12-24T20:00:00Z",
      "lastKnownStatus": "OK",
      "identityMarkers": ["source-identity"]
    }
  ]
}
```

Notes:

- `updatedAt`, `lastSuccessfulCheck` and `lastKnownStatus` are status fields and
  may be omitted.
- The alternate domain above is an illustrative placeholder, not a real mirror.
- The app does not automatically rotate through alternates during browsing.
  It checks each URL, shows the state, and the user promotes the working URL to
  primary. This avoids aggressive mirror cycling.
- If a request fails, the app marks the profile state and serves the last cached
  copy from Room when one exists; otherwise it shows an error with a retry action.

## Health check states

`Testar fonte` sends one GET request per URL with a small app user agent
(`MultiFlixTV/1.0 (Android TV; personal client)`), a size limit of 600 KB and the
profile timeout:

| State | Meaning |
|---|---|
| `AVAILABLE` | HTTP 2xx and the page title or `og:site_name` contains an identity marker. |
| `UNREACHABLE` | Connection refused or other network error. |
| `DNS_ERROR` | Host name could not be resolved. |
| `TLS_ERROR` | Certificate or TLS handshake rejected. |
| `TIMEOUT` | Connect or total time expired. |
| `FORBIDDEN` | HTTP 403. |
| `NOT_FOUND` | HTTP 404 (also used if a source path is missing). |
| `RATE_LIMITED` | HTTP 429. |
| `SERVER_ERROR` | HTTP 5xx. |
| `UNEXPECTED_REDIRECT` | Too many redirects (>3), or a redirect to HTTP, another port, or a different host. Same host with or without `www` is allowed. |
| `INVALID_URL` | URL failed validation. |
| `UNEXPECTED_CONTENT` | HTTP 2xx, but the identity marker was not found. |
| `HTTP_ERROR` | Other unexpected HTTP status. |

TLS validation is never disabled. No IP override or certificate bypass exists.

## Remote manifest

- Optional; the host does not need to be the content domain.
- Must be HTTPS, public hostname, no credentials, no fragment, at most 2048
  characters, no IP literal.
- Fetch limits: 20 s call timeout, at most 2 redirects (each hop re-validated),
  response at most 256 KB, `Accept: application/json`, no cookies or JavaScript.
- Content must use the same JSON format as import.
- If the fetch or validation fails, the last valid configuration stays active and
  the error is shown in settings.
- A successful refresh saves the current configuration as the previous one, then
  applies the manifest as one atomic update.
- **Reverter** restores the one saved previous valid configuration.
- The manifest is **not digitally signed**. Trust comes from HTTPS plus schema
  validation. A signature scheme is not implemented.
- `WorkScheduler` checks a configured manifest and the active source, and forces a
  home page refresh, every 1 hour when the device has a network connection
  (exponential backoff, 30 s initial). The existing scheduled job is updated in
  place (WorkManager `UPDATE`).

## Behaviour on network failure

- Each source request has a read timeout and an HTML size limit of 3 MB.
- Redirects from the source client are accepted only for the same host (with or
  without `www`) and the same scheme. Other redirects raise an error asking the user
  to check the URL in settings.
- Responses are cached in memory for `min(cacheDurationMinutes, 5)` minutes and in
  Room. Cache keys include the base URL, so profiles never share cached pages.
- The home screen is cache-first: the saved Room copy is shown immediately at
  open, then fresh data replaces it when the source answers. New source rows that
  are not in the saved row settings are shown automatically after the last
  configured source row. A page saved in Room that is still inside the freshness
  window is used directly after an app restart, without a network call.
- If a fetch fails, the cached copy is returned when available. This allows
  offline browsing of pages already loaded.
- Background refresh deletes cache entries older than 30 days.
- HTTP 403, 404, 429 and 5xx responses show specific messages.

## Playback note

"Assistir" always opens the app's player screen (no browser page, no external
app). The flow has these steps:

1. **Picker.** The app loads the public playback page of the active source in a
   helper WebView. A script that runs only in the player frame origin
   (the source player origin) reads the channel list that the page itself renders
   (idioma tabs Dublado/Legendado and the channels of each idioma) and shows it in
   a native Compose picker. On Legendado the picker also shows **Legendas**
   (Português / Desligado). Idioma tabs and legenda chips change when OK is
   pressed; moving focus alone does not change them.
2. **Channel resolve.** Choosing a channel makes the page's own script request
   that channel (the same `/api` call the page's click handler makes) and return
   the address.
   - **HLS/MP4 (direct channel):** the app plays it in Media3 ExoPlayer, full
     screen, directly from the original source, with WebVTT legendas. App
     controls: Pausar/Continuar, -10s, +10s, Legendas, Canais e idiomas.
   - **Embed page (external player):** the app asks the source page to mount its
     own provider player using the page's own channel click handler (the source
     preroll prompt is bypassed so the chosen channel mounts directly). A
     main-frame script hides all other elements of the source page and stretches
     the player iframe to the full screen. The provider's player thus runs inside
     the app screen with a native top bar (title, idioma, canal, "player da
     fonte"), an on-screen remote cursor (shown on a key press, hidden 1 s after
     the last press) with a vertical guide line, scrubbing of the provider's
     time bar (hold OK, slide with the D-pad, OK to fix) and Back returning to
     the native picker.
     The helper WebView network images are enabled only while this player is on
     screen.

Limits and safety rules:

- Only `https://` stream and subtitle URLs are accepted. HTTP, cleartext and
  mixed content are refused.
- The app does not extract, decrypt or bypass external player providers
  (third-party embedded web players and similar). Those providers use
  obfuscated loaders, Cloudflare Turnstile checks or anti-inspection code. If a
  provider blocks the helper WebView, the app shows a native error card with
  "Tentar de novo", "Escolher outro canal" and "Voltar".
- The helper WebView has JavaScript enabled, DOM storage on, third-party cookies
  on (needed by some embed players), no file or content access, no camera or
  microphone permission, no geolocation permission, an HTTPS-only main frame on
  the profile host, new windows blocked, Safe Browsing and
  `MIXED_CONTENT_NEVER_ALLOW`. The message bridge is limited to the
  the source player origin and exposes no Android API. No TLS bypass, no
  CAPTCHA/Turnstile solving and no `/wp-json/` use. HTTPS sub-frames are allowed
  (the provider players are cross-origin iframes).
- The player frame origin is fixed to the source player host (the player used by
  the source's playback page). If the source switches to another player host, the
  helper gets no answer and the picker shows an error after the timeout.

Controls on a TV remote:

- Picker: D-pad moves focus; OK on an idioma tab, legenda chip or channel
  activates it; Back closes the player.
- Direct channel, controls hidden: OK shows the controls and toggles play/pause;
  Left/Right seeks -10s/+10s; Up/Down shows the controls; Back closes the player.
- Direct channel, controls shown: Left/Right moves between the buttons; OK
  activates (Pausar/Continuar, -10s, +10s, Legendas, Canais e idiomas); Back hides
  the controls and keeps playing.
- Embed channel: D-pad moves the on-screen cursor (it shows on a key press and
  hides 1 s after the last press; a vertical guide line marks its column; a held
  D-pad press moves in 8 dp steps); OK taps the point under the cursor (finger
  down on press, up on release); hold OK for 0.5 s to scrub the provider's time
  bar (the finger stays down: the D-pad drags it and the provider shows the
  time; OK lifts the finger and fixes the seek; Back cancels the scrub); Back
  removes the embed player and returns to the picker (choose another idioma,
  canal or legenda). The top bar shows for 5 seconds at start and again on key
  press; the hint pill is at the top of the screen so it never covers the
  provider's control bar.
- Legendas sheet: choose Português or Desligado with OK. Canais e idiomas sheet:
  pick another idioma, channel or legenda.

## Service filter catalog (2026-12-25)

The "Serviço" chips in Buscar, Filmes and Séries do not use the configured source. They use
`app/src/main/assets/platforms.json`, built from the public platform pages
the companion catalogue site's public service pages (one per service and page number)
(captured 2026-12-25; 385 pages, 15,265 titles; cards after the "Catálogo Completo"
heading; path, title, date, poster). Because it is bundled, switching source profiles
does not change the service lists. Opening a title or long-pressing it resolves the
title through the active source's own search (`?s=<title>`) before Details, My List
or playback; a title missing from the active source shows a message instead. To
refresh the snapshot, regenerate `platforms.json` (see the project state file,
section 10) and rebuild the APK.
