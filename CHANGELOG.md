# Changelog

All notable changes to **Nitepad** are documented in this file.

## [0.9.14] - 2026-12-16

### Added
- **Spotify account login** — Direct **Log in** button (`accounts.spotify.com`), per-WebView third-party cookies (scoped strictly to Spotify so ExamSIDE stays isolated), an in-app popup overlay (`onCreateWindow`) for federated OAuth flows (Apple, Facebook, Google) that survives switching away for OTP/2FA codes, session detection across all Spotify cookie jars (`sp_dc`), and **Account** / ExamSIDE-safe **Sign out** actions in `⋮`.
- **Background Spotify playback** — Dedicated `SpotifyPlaybackService` (`foregroundServiceType="mediaPlayback"`, notification ID `43`) with **Play / Pause**, **Next**, and **Stop** notification controls, one-shot Android 13+ notification permission prompt, `SpotifyWebView` window-visibility keep-alive, a conditional 4-hour `PARTIAL_WAKE_LOCK` held only while backgrounded, and a **⋮ → Background playback: On / Off** toggle.
- **Sanitized mobile User-Agent** — Mobile site mode strips only `; wv` and `Version/4.0` while keeping the device's real Chromium version.
- **Documentation & visuals** — Added `docs/spotify.md`, `docs/previews/spotify-split.png`, `CHANGELOG.md`, and `fastlane/metadata/android/en-US/changelogs/75.txt`; refreshed `README.md`, banner/feature graphics, `docs/architecture.md`, `PRIVACY.md`, `CONTRIBUTING.md`, `fastlane/`, and `fdroid/com.nitepad.yml`.
- **Unit tests** — Expanded `SpotifyUrlTest` covering auth/popup routing, `hasSessionCookie` across multiple cookie jars, `extractCookieNames`, `mobileUserAgent`, `shouldFlushCookies`, DRM origin guards, and `notificationText`.

### Changed
- **Initial built-in Spotify Web Player** (from `8c5872c`, shipping in its first release here) — Embedded `open.spotify.com/section/0JQ5DAUnp4wcj0bCb3wh3S` (**Made For You**) in Home and as a docked split-screen companion pane beside notes and infinite canvases, with `SpotifyKeepAliveHost` offscreen playback when switching to ExamSIDE.
- Bumped version to `0.9.14` (`versionCode = 75`).

## [0.9.13] - 2026-12-16

### Added
- Rebranded upstream `xnotes-android` to **Nitepad** (`applicationId = "com.nitepad"`) with midnight mint/indigo default accents (`#4AE8A8` / `#6C63FF`), updated branding assets, and Fastlane/F-Droid metadata.
- Built-in **ExamSIDE** past-year question browser (`questions.examside.com`) with split-screen docking beside notes, one-tap PDF import, and `ExamSideUrlTest` / `SettingsTest`.
- GitHub Actions build and release workflow (`.github/workflows/android-release.yml`) running unit tests, producing debug and release APKs, and generating `SHA256SUMS.txt`.
