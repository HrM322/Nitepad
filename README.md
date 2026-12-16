<div align="center">

<picture>
  <img src="docs/assets/nitepad-banner.png" alt="Nitepad — Notes, PDFs, ExamSIDE & Spotify for Android" width="100%" />
</picture>

<br />

### Your complete late-night study desk on Android.
Write fluid vector notes, sketch on an infinite canvas, annotate PDFs, solve ExamSIDE past-year questions side by side, and play Spotify in the background — all in one fast, smooth, local-first app.

<p>
  <a href="https://github.com/HrM322/Nitepad/releases/latest"><img src="https://img.shields.io/github/v/release/HrM322/Nitepad?style=for-the-badge&color=4AE8A8&labelColor=0E1422" alt="Latest Release" /></a>
  <a href="https://github.com/HrM322/Nitepad/actions/workflows/android-release.yml"><img src="https://img.shields.io/github/actions/workflow/status/HrM322/Nitepad/android-release.yml?style=for-the-badge&label=CI&color=6C63FF&labelColor=0E1422" alt="Build Status" /></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-1ED760?style=for-the-badge&logo=android&logoColor=white&labelColor=0E1422" alt="Android 8.0+" />
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-94A3B8?style=for-the-badge&labelColor=0E1422" alt="MIT License" /></a>
</p>

[Download APK](#-download--install) · [Highlights](#-everything-in-one-place) · [Gallery](#-see-it-in-action) · [Performance](#-built-to-feel-smooth) · [Spotify Guide](docs/spotify.md) · [ExamSIDE Guide](docs/examside.md) · [Build from Source](#-build-from-source)

</div>

---

## ✨ Everything in one place

Stop juggling four different apps while revising. Nitepad keeps your **ink, PDFs, question bank, and focus playlist** in a single distraction-free workspace.

| | Feature | What you get |
| :---: | :--- | :--- |
| ✒️ | **Fluid Vector Ink** | OpenGL ES 3.0 rendering with fountain/ballpoint/highlighter tools, pressure & tilt support, unbuffered stylus dispatch, shape snapping, lasso select, and crisp zoom at any scale. |
| ♾️ | **Notebooks & Infinite Canvas** | Structured multi-page `.xnote` notebooks (ruled, grid, dot, Cornell, isometric, music staff, blank, and 10 bundled covers) alongside boundless `.xcanvas` mind-maps and scratchpads. |
| 📄 | **PDFs & Rich Blocks** | Native PDFium rendering for fast annotation, one-tap PDF export, Markdown, LaTeX math, Tree-sitter syntax-highlighted code blocks, images, and inline voice recordings. |
| 🎓 | **Built-in ExamSIDE** | Browse 39+ free competitive-exam PYQ banks (`questions.examside.com`) full-screen or docked beside your rough work, with night invert and one-tap PDF paper import. |
| 🎧 | **Spotify with Login & Background Play** | Built-in **Made For You** Web Player with **account login**, scoped OAuth popups, split-screen docking, seamless playback when swapping to ExamSIDE, and **background playback** (screen off & across apps) with shade controls. |
| ⚡ | **Smooth & High Refresh Rate** | Ships with a merged ART baseline profile, native 90/120/144 Hz display mode request, off-thread startup & cookie I/O, zero-recomposition split-screen resizing, and automatic WebView/overdraw pausing. |
| 📥 | **Android Notes & `.txt` Integration** | Supports `ACTION_CREATE_NOTE` (Android 14+ `ROLE_NOTES` with lock-screen privacy guard and stylus/text mode), **Share** (`ACTION_SEND` `text/plain`), and **Open with** (`ACTION_VIEW` `.txt`) to save a new note or append verbatim to an existing `.xnote`. |
| 🌙 | **Themes & Local-First Privacy** | Midnight mint & indigo defaults, adaptive dark/light themes, optional Liquid Glass, zero ads, zero telemetry, and everything saved straight to your device. |

---

## 📸 See it in action

<table>
  <tr>
    <td width="50%" align="center">
      <img src="docs/previews/spotify-split.png" alt="Spotify Web Player docked beside a Nitepad study note" width="100%" /><br />
      <sub><strong>Spotify split-screen</strong> — Made For You docked beside notes</sub>
    </td>
    <td width="50%" align="center">
      <img src="docs/previews/examside-split.png" alt="ExamSIDE question docked beside a Nitepad notebook" width="100%" /><br />
      <sub><strong>ExamSIDE split-screen</strong> — solve PYQs right beside rough work</sub>
    </td>
  </tr>
  <tr>
    <td width="50%" align="center">
      <img src="docs/previews/infinite-canvas.png" alt="Nitepad Infinite Canvas OpenGL ES whiteboard" width="100%" /><br />
      <sub><strong>Infinite Canvas</strong> — OpenGL ES whiteboard for diagrams &amp; mind-maps</sub>
    </td>
    <td width="50%" align="center">
      <img src="docs/previews/rich-blocks-and-code.png" alt="Markdown, LaTeX, Tree-sitter code block, and audio voice note" width="100%" /><br />
      <sub><strong>Rich blocks &amp; audio</strong> — Markdown, LaTeX, Kotlin code &amp; voice notes</sub>
    </td>
  </tr>
  <tr>
    <td width="50%" align="center">
      <img src="docs/previews/templates-and-covers.png" alt="Notebook covers and study paper templates picker" width="100%" /><br />
      <sub><strong>Templates &amp; covers</strong> — bundled covers &amp; vector study papers</sub>
    </td>
    <td width="50%" align="center">
      <img src="docs/previews/spotify-lockscreen.png" alt="Spotify in-app login and Android lockscreen media notification" width="100%" /><br />
      <sub><strong>Login &amp; lockscreen play</strong> — OAuth popup &amp; mediaPlayback controls</sub>
    </td>
  </tr>
  <tr>
    <td width="50%" align="center">
      <img src="docs/screenshots/editor.png" alt="Nitepad handwriting and PDF editor screenshot" width="100%" /><br />
      <sub><strong>Editor</strong> — distraction-free handwriting &amp; PDF markup</sub>
    </td>
    <td width="50%" align="center">
      <img src="docs/screenshots/explorer.png" alt="Nitepad library and notebook explorer screenshot" width="100%" /><br />
      <sub><strong>Library Explorer</strong> — folders, search, bookmarks &amp; trash</sub>
    </td>
  </tr>
</table>

<p align="center">
  <img src="docs/previews/examside-home.png" alt="ExamSIDE full-screen browser inside Nitepad" width="49%" />
  &nbsp;
  <img src="docs/assets/brand-and-themes.png" alt="Nitepad branding and dark/light theme palettes" width="49%" />
</p>

<sub><em>Note:</em> <code>docs/screenshots/</code> contains real app captures; <code>docs/previews/</code> shows stylized UI showcase graphics rendered from the Nitepad feature set.</sub>

---

## ⚡ Built to feel smooth

`v1.0.0` eliminates the main sources of startup hitching, scroll jank, and split-screen lag:

- **Ahead-of-time Compose compilation** — Bundles the merged ART baseline profile (`assets/dexopt/baseline.prof`) with `androidx.profileinstaller` so Compose & navigation paths run AOT-compiled instead of JIT-compiling on first scroll (opt-in via `-PincludeArtProfile=true` so default F-Droid builds stay reproducible).
- **Native high refresh rate** — Automatically prefers the display's highest refresh-rate mode (90/120/144 Hz) matching its current physical resolution.
- **Off-thread startup & cookie I/O** — Moves `FontCatalog`, `TemplateLibrary`, `AudioPlayback`, and `AudioRecording` initialization onto `Dispatchers.IO`, and offloads Spotify `CookieManager` reads/flushes with a 2-second cooldown.
- **Zero-recomposition split dragging** — Isolates companion split-screen sizing inside a custom `CompanionSplitLayout` measure pass, annotates `PaneActions` `@Immutable`, and memoizes it so dragging the divider doesn't recompose `EditorScreen` or `Backstage`.
- **Less overdraw & idle WebView work** — Skips drawing `Backstage` while occluded by an open note, pauses ExamSIDE's `WebView` immediately when closed, drops the full-screen `alpha(0f)` offscreen layer from parked Spotify playback, moves WebView progress bars into `drawBehind`, deduplicates notification updates, and caches Liquid Glass `Path` / `RuntimeShader` instances.

---

## 🎧 Built-in Spotify — Login & Background Playback

Queue your playlists without leaving your notes — and keep them playing even after you lock your phone or jump to another app.

- **Log in to your account** — Tap **Log in** to sign in via `accounts.spotify.com`, with an in-app popup for federated OAuth providers (Apple, Facebook, Google) that stays open if you switch apps for an OTP. Third-party cookies are enabled **only** for Spotify (ExamSIDE stays isolated), and **Sign out** clears only Spotify's session.
- **Plays in the background** — Powered by a dedicated `mediaPlayback` foreground service, window-visibility keep-alive, `RENDERER_PRIORITY_IMPORTANT` renderer policy, and a conditional wake lock held only while backgrounded. Control playback right from the notification shade (**Play / Pause**, **Next**, **Stop**), or flip **⋮ → Background playback** off anytime.
- **Zero-interruption study flow** — Start a track, dock Spotify next to a notebook, or tap the graduation cap to swap the companion pane to ExamSIDE — your music keeps rolling seamlessly.
- **Full controls, zero bloat** — Opens lazily on first tap, starts in desktop player mode (with a sanitized mobile-site toggle), and shuts down completely on **Stop & close**.

> See [**`docs/spotify.md`**](docs/spotify.md) for sign-in tips (including Google WebView & OEM battery settings) and full host/DRM security boundaries.

---

## 📥 Download & Install

Grab the latest verified APK from [**GitHub Releases**](https://github.com/HrM322/Nitepad/releases/latest) — one unified **Nitepad** app (`com.nitepad`), Android 8.0+ (API 26–36):

| File | Device | Notes |
| --- | --- | --- |
| **`nitepad-<version>-arm64-v8a.apk`** | **Most Android phones & tablets (64-bit ARM)** | **Recommended** — smallest download, R8-optimized, ready to install |
| `nitepad-<version>-universal.apk` | Any supported Android device | All ABIs bundled in one APK |
| `nitepad-<version>-armeabi-v7a.apk` | Older 32-bit ARM phones | Smaller download for 32-bit ARM |
| `nitepad-<version>-x86_64.apk` | Chromebooks / x86_64 emulators | 64-bit x86 |
| `SHA256SUMS.txt` | Verification | SHA-256 checksums for every APK |

> **Upgrading:** From `v1.0.0` onward, **Nitepad** (`com.nitepad`) updates cleanly **in place** using the same package ID and signing key, preserving saved notes and settings. If you are still on an earlier preview (`v0.9.13` debug key or `v0.9.15` `com.nitepad.dev`), export/back up your notes first, install the latest release, move your files over, and uninstall the old preview.
>
> **Signing note:** Until private `KEYSTORE_*` repository secrets are configured, GitHub Release APKs are signed (APK Signature Scheme v2 + v3) with the repository's consistent public release keystore (`app/signing/dev-public.p12`, SHA-256 `42:97:EB:D2:0E:A9:5D:3A:82:CB:4D:D0:23:1A:3D:4D:C8:BA:74:DE:38:0F:50:3C:26:0C:46:5A:55:1E:2D:4C`). **Only download APKs directly from this repository's GitHub Releases** and verify against `SHA256SUMS.txt`. See [**docs/building.md**](docs/building.md) for switching to a private keystore or troubleshooting installs.

---

## 🛠️ Build from Source

### Requirements
- **JDK 17**
- **Android SDK** (`compileSdk 36`, `build-tools 35.0.0`, `platform-tools`)
- **Android NDK `27.0.12077973`** & **CMake `3.22.1`** (for vendored PDFium and Tree-sitter)

### Commands

```bash
git clone https://github.com/HrM322/Nitepad.git
cd Nitepad

# Run JVM unit tests & compile Release Kotlin
./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin

# Build ready-to-install per-ABI + universal release APKs (with ART baseline profile & public key)
./gradlew :app:assembleRelease -PsplitApks=true -PincludeArtProfile=true -PusePublicSigning=true

# Build single reproducible unsigned universal release APK (com.nitepad — matches F-Droid)
./gradlew :app:assembleRelease
```

Optional private release signing: copy `keystore.properties.example` to `keystore.properties` (gitignored) or configure `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD` in GitHub Actions secrets. Full details and `tools/verify-apk.sh` usage live in [**docs/building.md**](docs/building.md).

---

## 🏗️ Architecture & Layout

<p align="center">
  <img src="docs/assets/architecture-overview.png" alt="Nitepad v1.0 System and Build Architecture" width="100%" />
</p>

```text
Nitepad/
├── app/
│   ├── signing/                   # Public fallback keystore (dev-public.p12) & docs
│   └── src/
│       ├── main/
│       │   ├── java/com/xnotes/   # Compose UI, ExamSIDE & Spotify panes, services, core
│       │   ├── cpp/               # Vendored PDFium, Tree-sitter & JNI bindings
│       │   ├── res/               # Layouts, icons, themes, localized strings (Nitepad)
│       │   └── assets/            # Bundled fonts, templates, covers & licenses
│       └── test/java/com/xnotes/  # JUnit 4 tests (ExamSideUrl, SpotifyUrl, Settings)
├── docs/                          # Documentation hub, banners, previews & screenshots
│   ├── README.md                  # Index of all project docs
│   ├── assets/                    # Icon, banner, theme showcase & architecture diagram
│   ├── previews/                  # 7 UI feature previews (1600×1000)
│   └── screenshots/               # Editor & explorer captures
├── fastlane/                      # Store metadata, graphics & release changelogs
├── fdroid/                        # F-Droid metadata recipe (com.nitepad.yml)
├── tools/                         # verify-apk.sh verifier & PDFium sync scripts/patches
├── .github/                       # CI/release workflow, dependabot & issue/PR templates
├── CHANGELOG.md                   # Release history
├── CONTRIBUTING.md                # Development & commit guidelines
├── PRIVACY.md                     # Local-first privacy policy & permissions
├── SECURITY.md                    # Vulnerability reporting & signing-key trust boundary
└── keystore.properties.example    # Template for local private release signing
```

---

## 📚 Documentation

Browse the full index in [**docs/README.md**](docs/README.md):

- [**Building, Signing & Verification**](docs/building.md) — build commands, ABI splits, ART profiles, signing secrets, `verify-apk.sh` & install troubleshooting
- [**Spotify Guide**](docs/spotify.md) — login setup, background playback, OEM battery tips & security table
- [**ExamSIDE Guide**](docs/examside.md) — PYQ browsing, split-screen workflow & PDF import
- [**Architecture**](docs/architecture.md) — module structure, services & native build details
- [**Signing Keys**](app/signing/README.md) — public fallback keystore fingerprint vs. private release key
- [**Changelog**](CHANGELOG.md) · [**Privacy Policy**](PRIVACY.md) · [**Security Policy**](SECURITY.md) · [**Contributing**](CONTRIBUTING.md)

---

## 📄 Credits & License

- Built on top of the open-source [**xnotes-android**](https://github.com/shardulvs/xnotes-android) project.
- ExamSIDE integration loads the official [questions.examside.com](https://questions.examside.com/) site; Spotify integration loads the official [open.spotify.com](https://open.spotify.com/) Web Player. Nitepad is unaffiliated with either service.
- Released under the [**MIT License**](LICENSE).
