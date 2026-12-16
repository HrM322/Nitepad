# Changelog

All notable changes to **Nitepad** are documented in this file.

## [0.9.15] - 2026-12-16

### Added
- **Optimized `dev` build channel & per-ABI APK splits** — Added a release-optimized (R8-minified, non-debuggable) `dev` build type (`com.nitepad.dev`, **Nitepad Dev**) signed with a consistent, intentionally public dev keystore (`app/signing/dev-public.p12`, SHA-256 `42:97:EB:D2:0E:A9:5D:3A:82:CB:4D:D0:23:1A:3D:4D:C8:BA:74:DE:38:0F:50:3C:26:0C:46:5A:55:1E:2D:4C`) so updates no longer fail with ephemeral-key signature mismatches and install side by side with `v0.9.13`/`v0.9.14` debug APKs. Added optional `-PsplitApks=true` to emit `arm64-v8a`, `armeabi-v7a`, `x86_64`, and `universal` APKs sharing the same `versionCode` (no downgrade errors when switching ABIs), keeping the default `./gradlew :app:assembleRelease` output compatible with F-Droid.
- **Explicit v2 + v3 signing & APK verification (`tools/verify-apk.sh`)** — Enabled APK Signature Scheme v2 and v3 (v1/v4 disabled; `minSdk = 26` always supports v2+) on both `dev` and `release` signing configs and added automated verification in CI (ZIP integrity, duplicate entries, uncompressed `resources.arsc`, `zipalign -c -p 4`, `aapt2` manifest/provider/`android:exported`/ABI checks, 16 KB ELF `PT_LOAD` alignment, and `apksigner verify --verbose --print-certs`) plus Android Lint summary.
- **Repository organization & documentation** — Split `SpotifySession.kt` out of `SpotifyPane.kt`; added `docs/building.md`, `docs/README.md`, `tools/README.md`, `app/signing/README.md`, `keystore.properties.example`, `SECURITY.md`, `.github/dependabot.yml`, `app/src/{dev,debug}/res/values/strings.xml`, and `fastlane/metadata/android/en-US/changelogs/76.txt`; updated GitHub issue templates with an APK variant selector and troubleshooting links.

### Changed
- **Spotify UX polish** — Added a live Spotify-green badge dot on the editor & infinite-canvas toolbar headphones icon while running in the background; showed the **Log in** pill down to `340.dp` in full-pane mode; added a compact sign-in tip banner on auth pages noting email/password and 6-digit email code options; deferred starting `SpotifyPlaybackService` until a track/episode title appears (`SpotifyUrl.hasTrackTitle`) or the user backgrounds Nitepad outside an auth page.
- **WebView crash hardening** — Handled `onRenderProcessGone` and missing/updating Android System WebView safely in both `SpotifySession` and `ExamSideSession`, resetting cleanly with a **Retry** / **Open in browser** overlay instead of crashing.
- **CI stability** — Bumped CI Gradle JVM heap to `4096m` and included full multi-line context after `* What went wrong:` in failure annotations.
- Bumped version to `0.9.15` (`versionCode = 76`).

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
