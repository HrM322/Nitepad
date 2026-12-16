# Privacy Policy

**Nitepad** is built for focused, local-first study. Your notes stay on your device, and Nitepad does not collect analytics, crash reports, or telemetry.

## Notes and Local Data

- **Notes & sketches:** Stored locally inside the folder you choose or Nitepad's app-private storage (`.xnote`, `.xcanvas`, and imported PDFs). Nitepad has no account system and never uploads your notebooks to any server.
- **Settings & backups:** Saved on your device. If you export a settings backup (`nitepad-settings-*.zip`), it goes only where you choose to save it.

## Built-in ExamSIDE & Spotify Viewers

Nitepad declares `INTERNET` and `ACCESS_NETWORK_STATE` permissions solely to load the embedded **ExamSIDE** question bank (`https://questions.examside.com/` and linked `*.examgoal.com` pages) and the embedded **Spotify Web Player** (`https://open.spotify.com/` and `*.spotify.com`, including `spotify.link` redirects) when you open them, and to fetch ExamSIDE images and PDFs you choose to import (including redirects to ExamGOAL's CDN on `*.examgoal.net`).

- Until you open ExamSIDE or Spotify, Nitepad makes no network requests on its own.
- While using either viewer, Android's system WebView communicates directly with the respective service over HTTPS and stores normal first-party session cookies/cache on your device (third-party cookies are disabled); your usage on those sites is governed by their own privacy policies.
- For Spotify playback, Nitepad grants Android WebView's `RESOURCE_PROTECTED_MEDIA_ID` (Widevine EME) permission strictly to HTTPS `spotify.com` / `*.spotify.com` origins and denies all other protected WebView permissions (camera, microphone, MIDI, etc.). It also uses a desktop Linux Chrome User-Agent string (reusing the device WebView's Chromium version) so `open.spotify.com` serves the Web Player, and keeps the WebView attached offscreen inside the app while you close the pane or switch to ExamSIDE so audio stays playing (pausing when Nitepad leaves the screen, or immediately when you choose **Stop & close**).
- ExamSIDE PDF downloads follow HTTPS redirects only within the allowed `examside.com`, `examgoal.com`, and `examgoal.net` hosts and do not send WebView cookies to `*.examgoal.net`.
- Links to other websites open in your default external browser; non-HTTP(S) schemes (such as `spotify:` or `intent:`) are blocked inside the WebView.

## Optional Permissions

- **Microphone (`RECORD_AUDIO` / foreground microphone service):** Requested only when you record an audio note inside a page.
- **Notifications (`POST_NOTIFICATIONS`):** Optional; used on Android 13+ while recording audio or saving a PDF in the background.
- **Camera:** Launched via Android's system camera intent only when you insert a photo.

## Changes & Contact

Questions or privacy concerns can be opened on the repository issue tracker:
https://github.com/HrM322/Nitepad/issues
