# Privacy Policy

Nitepad is designed to be **local-first**. Your notes, sketches, PDFs, voice recordings, and preferences stay on your device.

## What Nitepad does not collect

- No Nitepad account or sign-up is required.
- No analytics, telemetry, crash-reporting SDKs, or advertising trackers are bundled.
- `dependenciesInfo` is disabled in the release APK, and your `.xnote`, `.xcanvas`, and imported PDF files are never uploaded by Nitepad.

## When Nitepad uses the network

Nitepad only initiates network requests when **you** explicitly open one of its two built-in web panes:

1. **ExamSIDE** (`questions.examside.com` and ExamGOAL paper/asset CDNs) — loads past-year exam questions and downloads PDFs you choose to import. Third-party cookies remain **disabled** on the ExamSIDE `WebView`.
2. **Spotify Web Player** (`open.spotify.com` and `accounts.spotify.com`) — loads the embedded Spotify Web Player and plays audio streams (using Android Widevine protected-media playback, granted strictly to HTTPS `spotify.com` origins).
   - **Third-party cookies (scoped):** Enabled **only** on the Spotify `WebView` and its sign-in popup so Spotify's login flow and anti-bot challenges (such as reCAPTCHA / Turnstile) can complete. They remain disabled on ExamSIDE.
   - **Federated sign-in hosts:** If you choose a third-party sign-in option on Spotify's login screen, the embedded view or popup may also load `appleid.apple.com`, `facebook.com` (`www.` / `m.`), or `accounts.google.com` (`accounts.youtube.com`, `myaccount.google.com`).
   - **Credentials & sign-out:** Nitepad never reads or stores your Spotify password. It checks Android's `CookieManager` only for the presence of Spotify's `sp_dc` cookie to show whether you are signed in. Choosing **⋮ → Sign out** clears cookies and `WebStorage` for Spotify's origins (`open.spotify.com`, `accounts.spotify.com`, `spotify.com`) without touching ExamSIDE cookies.
   - Neither `WebView` is created until you open its pane for the first time.

Both ExamSIDE and Spotify are independent third-party services governed by their own privacy policies and terms of service.

## Android permissions

| Permission | Why it is requested |
| --- | --- |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Load ExamSIDE and the Spotify Web Player when opened. |
| `RECORD_AUDIO`, `FOREGROUND_SERVICE_MICROPHONE` | Record optional voice notes inside the editor (`RecordingService`). |
| `FOREGROUND_SERVICE_DATA_SYNC` | Finish exporting large notebooks to PDF (`PdfExportService`). |
| `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Keep Spotify Web Player audio running while you switch apps or lock the screen (`SpotifyPlaybackService`). |
| `WAKE_LOCK` | Hold a partial CPU wake lock **only** while Spotify background playback is active and Nitepad is in the background, preventing premature sleep interruption. Released on resume or stop. |
| `POST_NOTIFICATIONS` | Show ongoing controls for active voice recording, PDF export, and Spotify background playback on Android 13+. |

## Deleting your data

You can delete notes inside the app (and empty Trash), clear your Spotify session via **⋮ → Sign out**, or uninstall Nitepad / clear app data in Android Settings to remove all local files, caches, and WebView cookies completely.
