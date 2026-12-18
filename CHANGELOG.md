# Changelog

All notable changes to **Nitepad** are documented in this file.

## [1.2.3] - 2026-12-18 (versionCode 83)

### Added
- **Exam Shield (anti-automation & integrity protection):**
  - Added `MockExamSecurity.kt` and `MockExamSecurityUi.kt` with a pre-exam readiness check on the instructions screen blocking start on split-screen/PiP, external or virtual capture displays, attached debuggers, or active UI-automation accessibility services (with quick **Open settings** shortcuts and re-check).
  - Scoped runtime window protections strictly to active/paused Mock Tests: `FLAG_SECURE`, Android 12+ `setHideOverlayWindows(true)` (with `HIDE_OVERLAY_WINDOWS` permission), `filterTouchesWhenObscured`, `DisplayManager.DisplayListener`, `onProvideAssistData` / `onProvideAssistContent` suppression, WebView `importantForContentCapture` / `accessibilityDataSensitive` hardening, blocked copy/selection/drag/context-menu/shortcuts, `ProtectedExamWebView` action-mode suppression, and `QuickSearchGuard` (disables Quick Search only during a running mock test).
  - Added synthetic/obscured touch rejection, wall-clock drift detection, answering-cadence monitoring (rapid-fire bursts with prior-dwell exemption + robotic uniform timing), an on-demand 2-step **Human Check** overlay (press-and-hold + 4-choice arithmetic), and a tamper-evident SHA-256 hash-chained **Exam Shield Integrity** report (`MockAttempt` JSON v3, backwards-compatible with v2) rendered in **Analysis**, a live header status pill, and shared summaries.
- **8 Mock Test themes & live swatch picker:** Expanded `MockThemeStyle` to **ExamSIDE** (default), **App**, **NTA CBT**, **Paper Sepia**, **Midnight Ink**, **Emerald**, **Amber Slate**, and **High Contrast** — all adapting to Light, Dark, and OLED appearances with optional soft sheet tints (`Sepia`, `High Contrast`) — paired with a ring-free 2-column `MockThemePickerDialog` and a subtle 2 dp answered-progress rail in the runner.
- **Prominent xnotes credit:** Added a dedicated **Credits** card in **About** (plus a tappable credit line in the About hero and a credit subtitle on the Welcome screen) crediting [xnotes-android](https://github.com/shardulvs/xnotes-android) by Shardul Vikram Singh (MIT License), along with links to ExamSIDE (ExamGOAL) and Spotify.
- **Quick Note tile, launcher shortcuts, image sharing & Photo Note:**
  - Added a **Quick Note** Quick Settings tile (`QuickNoteTileService`, using `PendingIntent` on Android 14+) to launch a fresh pen-ready note in one tap, including over the lock screen while keeping existing notes behind the keyguard.
  - Added dynamic launcher shortcuts (`AppShortcuts`: **New note**, **Photo note**, **Text note**) registered against the installed package ID and refreshed across icon-alias switches.
  - Added **Photo Note** to the Home **+** menu, **⋮** menu, and empty-folder action buttons (in addition to `Insert → Take photo` inside paged notes and infinite canvases).
  - Added `ACTION_SEND` `image/*` support (bounded to 32 MB) so camera photos, partial screenshots, and Easy Jot captures can be shared straight into a fresh pen-ready note, plus an empty-MIME `com.google.android.gms.actions.CREATE_NOTE` filter and an **Open settings** button in **Preferences → Default notes app** when Android's `ROLE_NOTES` prompt is unavailable.
- **Notepad (`com.zui.notes`) variant alongside `com.nitepad.notepad`:** Added the `notepadZui` Gradle brand flavor (`applicationId = "com.zui.notes"`, reusing `src/notepad/res`) with both `spotify` and `nospotify` editions (6 variants / 24 APKs total: `nitepad-*`, `notepad-*`, `notepad-zui-*`). Note that because Android requires the exact same private signing key for in-place updates, `notepad-zui` cannot update stock Lenovo Notepad in place and only installs when stock `com.zui.notes` is completely removed first; `notepad-*` (`com.nitepad.notepad`) remains recommended for side-by-side install and in-place upgrades from `v1.2.2`.
- **Selectable Mock Tests themes (ExamSIDE & App):** Added a persisted 1-tap theme toggle in the Mock Tests hub header and review bar switching between **ExamSIDE** (default — crisp slate canvas, bordered cards, cobalt-blue accent, and emerald/amber/red status badges across Light, Dark, and OLED) and **App** (follows the app's active `LocalPalette`), keeping borderless, ring-free selection styling and gliding pills.

### Changed & Fixed
- **Strict 1-question-per-slot isolation in Mock Tests:** Rebuilt `EXAM_MODE_JS` (pure ES5, covered by a 16-case zero-dependency Node DOM suite in `tools/test-exam-isolation.mjs` run in CI) and `MockExamSession` isolation gating: strict standalone badge & exam-shift anchoring (`Integer`, bare `Numerical`, `Match List`, split-span badges), unified LCA slice isolation handling both nested-card and flat-sibling DOMs, trailing-boundary stops (`Free chapter test`, related question links, `by paper`, `questions per paper`, second `Answer`/`Explanation`), debounced `MutationObserver` hydration re-enforcement, dual class + `data-np-hide` attributes, `data-correct` stripping and delayed 800 ms spoiler text scrubbing (reloading cleanly when entering Solutions), Cloudflare challenge handling, and fail-closed hiding (removing the blind `document.body` / timeout reveal fallback). Also widened `MockExamParser` trailing-stop detection while keeping prose `"integer"` / `"numerical"` intact.
- **Post-mock solution review & marks for all questions:**
  - Updated `EXAM_MODE_JS` and `MockExamSession` to reveal and expand answer/explanation sections by default when viewing **Solutions** (removing collapsed `hidden` wrappers, opening `<details>`, auto-clicking `Show/View/Reveal Answer/Solution/Explanation` toggles with post-hydration retries without resetting scroll, stripping `Free chapter test` promo cards, raising card-length limits to 60,000 chars for long solutions, and hiding stale empty `Your answer —` prompts).
  - Updated **Solutions** question-strip tiles to show both question number and signed marks (`+4`, `−1`, `0`, `?`) and upgraded the question header badge to show explicit outcomes for every question (`+4 marks gained`, `−1 mark lost`, `0 marks (no negative)`, `0 marks (skipped)`, `Key pending`) via shared `MockExamEngine.formatMarksCompact` / `formatMarksDetail`, fixing `Needs key (0)` and ASCII minus signs.
- **Camera capture reliability & branding:** Persisted pending `TakePicture` output path/pane via `rememberSaveable` so activity recreation no longer discards taken photos, added optional `android.hardware.camera` / `autofocus` `<uses-feature>` entries and `IMAGE_CAPTURE` / `MANAGE_DEFAULT_APPS_SETTINGS` `<queries>`, updated bug/feature report URLs in **About** to use the active app name (`Nitepad` or `Notepad`), and updated the Welcome screen tagline for `nospotify` builds.

## [1.2.2] - 2026-12-18

### Added
- **Four build variants (`Nitepad` & `Notepad` × With / Without Spotify):** Added a Gradle `brand` flavor dimension (`nitepad` default + `notepad`) alongside `edition` (`spotify` + `nospotify`). The `notepad` variants use the **Notepad** app name, `applicationId = "com.nitepad.notepad"` (installable side by side with `com.nitepad`), and an original golden-yellow adaptive notepad default launcher icon (with monochrome themed layer). Both `spotify` and `nospotify` within each brand share that brand's package ID so switching editions keeps notes intact.
- **Quick Search on selected text (note & canvas):** Added a one-tap **Quick search** action across typed note flow text (double-tap, long-press, drag-handle menu, and active format bar), selected text boxes and labeled shapes/connectors on both paged notes and infinite canvases, highlighted text inside the in-place text editor bar, and PDF text selections. Launches the user's default browser directly (preferring its own `ACTION_WEB_SEARCH` with fallback to an HTTPS search URL inside that browser).

### Changed
- **Mock Tests ring-free selection styling:** Replaced harsh `selBorder` outline rings and hollow radio/checkbox rings across Light, Dark, and OLED themes with borderless tonal/accent fills, a smoothly gliding pill in `MockSegmented`, leading accent bars with checkmarks on exam/pattern/chapter selectors, solid accent MCQ pills, and a clean bottom indicator bar under the active question palette tile.
- **Mock Tests navigation & cleanup:** Wired `mock_mode_chapters` (`Chapter-wise`) into the builder mode switcher, added a **Night invert** toggle inside the question header on narrow screens, matched `INSTRUCTIONS` system Back to `discardResumable()`, highlighted active custom-count presets, automatically opened the drilled subject tab from subject-priority actions, ensured high-contrast text on tinted `MockButton`s (such as `Mark right` in dark mode), disabled `Prev` on single-question tests and showed `Save` on the last question, guarded `PastPaperPickerSection` empty state and unit `Select all` counts when deleted chapters are shown, removed unused `mock_*` strings and dead `goNextWithoutSaving()`, and updated `docs/mock-tests.md` chapter-fetch limits.

## [1.2.1] - 2026-12-17

### Fixed
- **Mock test generation crash, OOM & hang (replaces removed `v1.2.0`):**
  - Replaced whole-page `DOT_MATCHES_ALL` regexes in `MockExamParser` with a linear-time `O(n)` streaming HTML finite-state scanner (32 KB rolling char buffer, zero recursion, zero full-page HTML allocations) with Cloudflare challenge detection and rolling anchor-tail preservation so trailing year/shift labels are never clipped on long KaTeX stems.
  - Replaced `loaderWebView`'s multi-megabyte `outerHTML` JS-bridge copy with tiny compact-DOM ES5 JSON extractors (~10–25 KB), blocked images/fonts/stylesheets/third-party assets in the background loader, guaranteed the pending promise always resolves, added fast-fail after 3 consecutive failures with a 1-tap **Open ExamSIDE** button for Cloudflare verification, and destroyed `loaderWebView` immediately after every build.
  - Reduced full-syllabus fetch churn from 48 chapters (3 concurrent) to 8/subject interleaved `[P, C, M]` (4/subject under WebView fallback) with a single-chapter initial probe, `Semaphore(2)`, gzip decompression, early-stop once a subject reaches `≥5` chapters and `≥3×` needed PYQs, and compact JSON caching for past papers (removing legacy raw-HTML cache files automatically).
  - Replaced `WebSettings.getDefaultUserAgent` on background I/O threads with a static mobile Chrome user-agent, bounded all cache file reads, and added a `CoroutineExceptionHandler` plus `catch (Throwable)` guards across mock generation, paper refresh, and answer-key refresh so transient network, parser, or low-memory errors never terminate the app.

### Added
- **Two release editions (With Spotify / Without Spotify):** Added Gradle `edition` product flavors (`spotify` and `nospotify`) sharing `applicationId = "com.nitepad"` so users can switch editions in place without losing notes. The `nospotify` edition disables Spotify via `BuildConfig.ENABLE_SPOTIFY`, removes all Spotify UI entry points, strips `SpotifyPlaybackService`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, and `WAKE_LOCK` from its manifest, and is verified separately by `tools/verify-apk.sh --forbid-spotify`.
- **Retry wrong drill:** Added a **Retry wrong** button on the post-mock Analysis tab to launch a fresh drill using only the missed questions from that attempt (preserving answer keys and marking schemes while resetting responses, flags, and section caps).
- **Share mock test report:** Added a **Share report** button in the mock review bar to export a plain-text scorecard (score, accuracy, time, subject & difficulty breakdowns, weak chapters, and wrong-question links) via Android's share sheet (including saving straight back into a Nitepad note), with clipboard fallback.
- **Keep screen awake during active mock tests:** Automatically keeps the display on while a mock test timer is running (and restores cleanly when paused, hidden, or finished).
- **ExamSIDE text zoom & remembered display preferences:** Added text-size controls (70%–150%, with reset to 100%) to ExamSIDE's `⋮` menu and persisted both text zoom and invert-page-colours across restarts.
- **Difficulty levels for mock tests:** Choose **Normal (JEE)** (balanced real-exam mix: ~30% Easy / 50% Medium / 20% Hard for Main; ~20% / 45% / 35% for Advanced), **Easy**, **Medium**, or **Hard** when configuring a full-syllabus or chapter-wise mock test, with deterministic estimation from question type, format cues, length, images/tables, and KaTeX density (honoring explicit ExamSIDE badges if present), graceful fallback warnings, and a new **Difficulty-wise Accuracy** breakdown card in the post-mock **Analysis** tab.
- **ExamSIDE-inspired Mock Tests UI redesign:** Rebuilt the Mock Tests hub, chapter picker, difficulty selector, CBT runner, instructions, history, and review screens using ExamSIDE's crisp neutral-canvas / hairline-bordered card aesthetic (`Mock Tests [JEE]` navbar pill, **JEE Main** & **JEE Advanced** exam cards with inline mode buttons, high-contrast dot pills, 2-column unit-grouped chapter cards with 2026 count & weightage, and live `completed/total · PYQs` generation progress) in both Light and Dark themes.

### Changed
- **Spotify menu & icon cleanup:** Removed the `"Music"` badge from the Spotify sidebar item and replaced the headphones icon with the Spotify logo across the sidebar, rail, welcome chip, explorer header, editor toolbars, Spotify pane, and background-playback notification.
- **About & repository credits:** Updated the About pane to show the installed edition (`With Spotify` / `No Spotify`) alongside upstream `xnotes-android`. Removed fabricated preview/banner images from the repository, kept the real app icon and screenshots, added clean Spotify and ExamSIDE logos, and tightened the documentation.

## [1.2.0] - 2026-12-17 (yanked — replaced by 1.2.1)

### Added
- **JEE Main & Advanced Mock Tests (powered by ExamSIDE)** — Full CBT-style mock test section under **Backstage → Study → Mock Tests** covering all 95 JEE Main and 79 JEE Advanced syllabus chapters. Only the public chapter directory and seeded paper links are bundled; questions, diagrams, and explanations load live from `questions.examside.com` on your device with a 24-hour index cache.
  - **5 verified official patterns:** JEE Main 2025/2026 Paper 1 (75 Q / 300 M), JEE Main Legacy (90 Q, attempt 75 / 300 M with 5-of-10 Section B cap), JEE Advanced 2026 Paper 1 & Paper 2 (48 Q & 54 Q / 180 M, updated `−1` wrong on multi-correct), and JEE Advanced 2025 Paper 1 (51 Q / 180 M, `−2` wrong on multi-correct).
  - **Flexible test modes:** Full-syllabus smart mock (recent-first, unseen-only, balanced, or 2026 weightage-biased), custom chapter picker (with reduced/out-of-syllabus tags and optional custom question counts/timer), and **Past Paper Mode** (full shifts & papers from ExamSIDE).
  - **Spoiler-free Exam Mode & Rough Sheet:** Hides answers, explanations, and promo banners until submit, paired with native `(A)–(D)` / numeric keypad controls, a 5-state NTA question palette, countdown timer, auto-pause/resume across app switches, and a docked **Rough Sheet** split view alongside your notes.
- **Post-Mock Analytics, Answer Key & Adaptive Subject Priorities** — Three-tab post-submission review screen (`Analysis`, `Answer Key`, `Solutions`):
  - **Overall analysis:** Performance band, positive vs negative-marking loss breakdown, accuracy & attempt rate, time-per-question pacing (including right vs wrong time-trap alerts), and actionable insights after every mock.
  - **Comparison with previous mocks:** Chronological delta vs previous mock, prior average, personal best detection, visual score-trend bar chart, and a recent-mocks table per exam.
  - **Adaptive subject priorities:** Ranks Physics, Chemistry, and Mathematics with a 100% revision-time split, highlights **↑ Priority increased** alerts whenever a subject slips compared to your previous mock, lists weak chapters, and launches a targeted drill in one tap (also surfaced in Builder and History).
  - **Answer Key & Solutions:** Scannable, filterable Answer Key table with batch key loading for all questions (including skipped ones), plus tap-to-jump into live ExamSIDE explanations with Previous/Next navigation, night-invert toggle, and 1-tap manual override.
- **Spotify earbud & wearable controls** — Wired a framework `MediaSession` and `MediaStyle` playback notification with transport actions (`Previous`, `Play/Pause`, `Next`, `Stop`) so Bluetooth earbuds, headphones, lock-screen controls, and wearables can control the built-in Spotify Web Player.
- **Unit tests** — Added `MockExamTest` (official patterns, syllabus catalog, parser/answer-key heuristics, section caps, JEE Advanced partial marking, assembly, serialization round-trip, analytics, comparison, and adaptive priority shifts) and expanded `SpotifyUrlTest` for `MediaSession` helpers.

### Fixed
- Unified `AttemptReport.accuracyPct` with per-subject `BucketStats.accuracyPct` on JEE Advanced partial-credit questions.
- Persisted background-fetched answer keys into attempt history even if you navigate back to the Hub before loading completes, avoided rewriting `history.json` on every solution navigation step, allowed verified ExamSIDE server redirects inside Exam Mode, deferred initial `WebView` loading out of `AndroidView.factory`, reset `WebView` alpha/visibility/transforms on reparenting, hardened `Numerical` card isolation, and removed the last non-null assertion (`!!`) in `MockExamEngine`.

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
