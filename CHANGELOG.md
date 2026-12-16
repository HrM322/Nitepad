# Changelog

All notable changes to **Nitepad** are documented in this file.

## [1.1.0] - 2026-12-16

### Added
- **Android Notes integration & default-app compatibility** — Added `android.intent.action.CREATE_NOTE` (`CATEGORY_DEFAULT`) with `android:showWhenLocked="true"` and `android:turnScreenOn="true"` on `.EditorActivity` so Nitepad qualifies for Android 14+'s `RoleManager.ROLE_NOTES` (plus `com.google.android.gms.actions.CREATE_NOTE` for compatible launchers/assistants). `EditorActivity` drops `showWhenLocked`/`turnScreenOn` programmatically on every normal launch, isolates lock-screen quick notes behind `KeyguardManager` (hiding `Backstage`, the tab bar, and companion panes until unlocked), and honors `EXTRA_USE_STYLUS_MODE` (`Tool.PEN` vs `Tool.TEXT`).
- **Default notes app setting** — Added a **Default notes app** row under **Preferences → General** gated on Android 14+ `RoleManager.isRoleAvailable(ROLE_NOTES)` (launching `createRequestRoleIntent(ROLE_NOTES)` and tracking `isRoleHeld`), while honestly noting on older Android versions or devices without the role that Android does not provide a universal default Notes app setting.
- **Share text & open `.txt` files** — Added `ACTION_SEND` (`text/plain`, inline `EXTRA_TEXT` or `.txt` `EXTRA_STREAM`) and `ACTION_VIEW` (`text/plain` restricted to `content://` and `file://` schemes). Shared text and `.txt` files preserve content verbatim (only normalizing UTF-8 BOM and CRLF/CR line endings) and open a native `IncomingTextImportDialog` to either **Save as new note** or **Add to existing note** (as a single undoable edit with automatic page growth). Existing PDF and Markdown import flows remain unchanged.
- **Unit tests & manifest verification** — Added `IncomingNoteIntentTest`, expanded `SpotifyUrlTest` for `isWebPlayerUrl` and `splitViewportSpec`, and extended `tools/verify-apk.sh` to verify `CREATE_NOTE`, `showWhenLocked`/`turnScreenOn`, `ACTION_SEND text/plain`, and `ACTION_VIEW text/plain` on `.EditorActivity`.

### Fixed
- **Spotify Web split-screen layout & input** —
  - Added dynamic narrow-pane desktop viewport scaling (`SpotifyUrl.splitViewportSpec` + `SpotifySession.updateViewportWidth`, debounced 140 ms during divider drags) strictly on `https://open.spotify.com` when **Desktop site** is active and the pane is narrower than `860 dp` (clamped at `0.38×` with `overflow-x: auto !important` fallback and pinch-zoom kept enabled). Auth/OAuth pages, **Mobile site**, and wide panes are left untouched at `1:1`, with `setInitialScale(0)` explicitly configured.
  - Added `.clipToBounds()` to `CompanionSplitLayout`'s note and companion slots, `SpotifyPane`'s compact container, and its `WebView` host container so pane edges cannot bleed across the split seam.
  - Added `.imePadding()` on the companion split container (and full-screen `SpotifyPane`) so the soft keyboard does not cover Spotify or ExamSIDE in fullscreen mode.
  - Added `SwallowTouches` on the open-editor container so pointer events on companion panes cannot leak through to the composed `Backstage` underneath.
  - Reset `SpotifyWebView` visibility, alpha, translation, scale, layout, and timers on `SpotifySession.acquire` reparenting, and reset cached viewport state on desktop/mobile toggle, `stopAndReset`, and renderer crash recovery.
  - Surfaced a compact **Log in** pill directly in the split-screen Spotify header when signed out and at least `380 dp` wide.

### Changed
- **Upgrading** — Keeps `applicationId = "com.nitepad"`, the `Nitepad` label, storage schema, and signing identity unchanged; updates cleanly **in place** from `v1.0.0` (`77`) without losing saved notes, settings, or themes.
- Bumped version to `1.1.0` (`versionCode = 78`).

## [1.0.0] - 2026-12-16

### Added
- **ART baseline profile & high refresh rate** — Added `androidx.profileinstaller:1.4.1` and opt-in `-PincludeArtProfile=true` (enabled in CI releases; off by default so `./gradlew :app:assembleRelease` remains reproducible for F-Droid) to ship the merged `assets/dexopt/baseline.prof` for AOT Compose compilation. Added `enableHighRefreshRate()` in `EditorActivity` to prefer the highest refresh-rate display mode (90/120/144 Hz) matching the current physical resolution.
- **Expanded repository visual gallery** — Added 5 new dark-mode 8-bit PNG showcases: `docs/previews/infinite-canvas.png`, `docs/previews/templates-and-covers.png`, `docs/previews/rich-blocks-and-code.png`, `docs/previews/spotify-lockscreen.png`, and `docs/assets/architecture-overview.png`, displayed in a visible 2-column gallery in `README.md`.
- **APK verification checks** — Extended `tools/verify-apk.sh` with `--label` (verifies `application-label:` matches `Nitepad`) and `--expect-profile` (verifies `assets/dexopt/baseline.prof` is packaged).

### Changed
- **Unified official app identity (`Nitepad` / `com.nitepad`)** — Removed the separate `dev` build type (`com.nitepad.dev` / **Nitepad Dev**) and `app/src/{dev,debug}/` label overrides so there is a single R8-optimized release app named **Nitepad** (`com.nitepad`). Added opt-in `-PusePublicSigning=true` to fall back to the consistent public keystore (`app/signing/dev-public.p12`, v2 + v3) in CI when private `KEYSTORE_*` secrets are absent, while keeping bare `./gradlew :app:assembleRelease` strictly unsigned for F-Droid.
- **Simplified CI & release pipeline** — Consolidated `.github/workflows/android-release.yml` into a single `build-apk` job publishing `nitepad-1.0.0-{arm64-v8a,armeabi-v7a,x86_64,universal}.apk` + `SHA256SUMS.txt` as the latest full GitHub Release, and stripped `android.util.Log.v`/`d` calls in R8 release builds.
- **Smoothness & lag fixes**:
  - Moved `FontCatalog.init`, `TemplateLibrary.init`, `AudioPlayback.init`, and `AudioRecording.init` off the main thread onto `Dispatchers.IO` before `compose()`.
  - Extracted `CompanionSplitLayout` + `CompanionSplitState` using a custom Compose `Layout` measure pass so dragging the split-screen divider performs zero recompositions; annotated `PaneActions` `@Immutable` and memoized it with `remember`.
  - Skipped drawing `Backstage` via `drawWithContent` while completely occluded by an open note (preserving scroll state without overdraw).
  - Offloaded Spotify `CookieManager.getCookie` (2-second cooldown + `force` on auth/popup completion) and `flush()` to `Dispatchers.IO`, deduplicated `SpotifyPlaybackService.update` via `lastNotifiedTitle`, skipped redundant `progress` state writes, and configured `setRendererPriorityPolicy(RENDERER_PRIORITY_IMPORTANT, !backgroundPlayback)`.
  - Removed `.alpha(0f)` offscreen layer from parked `SpotifyKeepAliveHost` (adding `.clipToBounds()`), and extracted `SpotifyProgressBar` / `ExamSideProgressBar` into isolated `drawBehind` composables.
  - Updated `ExamSideSession.release` to call `webView.onPause()` immediately when closed/hidden, and skipped redundant `progress` writes.
  - Guarded Liquid Glass `moved++` invalidations in `GlassBackdrop` and `GlassSurface` so they only increment when `positionInWindow()` or `size` actually change, and reused cached `Outline`/`Path` and `RuntimeShader` objects across draws.
- **Upgrading note** — Because `v0.9.13` shipped under an ephemeral CI debug key and `v0.9.15` used `com.nitepad.dev`, upgrading to `v1.0.0` is a one-time backup + install + uninstall of the older preview. Future releases from `v1.0.0` onward update in place.
- Bumped version to `1.0.0` (`versionCode = 77`).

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
