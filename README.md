<p align="center">
  <img src="docs/assets/nitepad-banner.png" alt="Nitepad — Handwriting-first notes, PDFs & built-in ExamSIDE for Android" width="100%" />
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Platform-Android%208.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Kotlin-2.2.21-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin 2.2.21" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/App%20ID-com.nitepad-4AE8A8?style=flat-square" alt="App ID com.nitepad" />
  <img src="https://img.shields.io/badge/License-MIT-blue?style=flat-square" alt="MIT License" />
</p>

<p align="center">
  <strong>Local-first handwriting notes, PDF annotation, infinite canvases, built-in <a href="https://questions.examside.com/">ExamSIDE</a> PYQ practice, and <a href="https://open.spotify.com/section/0JQ5DAUnp4wcj0bCb3wh3S">Spotify</a> Web Player for Android phones and tablets.</strong>
</p>

<p align="center">
  <a href="#brand--night-study-themes">Themes</a> ·
  <a href="#examside-integration">ExamSIDE</a> ·
  <a href="#spotify-integration">Spotify</a> ·
  <a href="#screenshots">Screenshots</a> ·
  <a href="#features">Features</a> ·
  <a href="#build-from-source">Build</a> ·
  <a href="#repository-layout">Repo Layout</a> ·
  <a href="#privacy--credits">Privacy</a>
</p>

---

Nitepad is based on [xnotes](https://github.com/shardulvs/xnotes-android) and ships under its own package ID (`com.nitepad`) so it installs cleanly alongside upstream `xnotes` while staying fully compatible with `.xnote` and `.xcanvas` notebooks. Your notes stay on your device with no account required, no ads, and no telemetry.

## Brand & Night-Study Themes

Nitepad introduces an adaptive extruded **`N`** launcher icon (with an Android 13+ monochrome themed layer) rendered from `ic_launcher_{foreground,monochrome}.xml`, plus four night-study palettes leading the **Material Colour Picker** alongside 12 classic and Base2Tone presets.

<p align="center">
  <img src="docs/assets/brand-and-themes.png" alt="Nitepad adaptive launcher icon variants (squircle, circle, monochrome) and the four night-study colour presets: Nitepad, Midnight, Amber, and Rosewood" width="100%" />
</p>

## ExamSIDE Integration

Browse **39 free exams across 10 categories** directly from [questions.examside.com](https://questions.examside.com/) without switching apps. A single shared `WebView` session keeps your current question and history intact when moving between full-screen browsing and side-by-side solving.

- **Full-screen browser & quick access:** Open **ExamSIDE** from the Backstage sidebar/rail, the Home header, an empty folder, or the first-run welcome screen.
- **Split-screen solving:** Tap **Solve** in the ExamSIDE bar — or the pinned graduation-cap toggle on the trailing edge of the paged and infinite-canvas toolbars — to open your notes beside (tablets/landscape) or below (phones) the question with a draggable divider, swap-side button, and expand toggle.
- **Direct PDF import:** Tap any light or dark paper PDF (English or Hindi) on `pdf.questions.examgoal.com`. Nitepad follows HTTPS redirects to `pdf-cdn.examgoal.net` without forwarding WebView cookies to the CDN, verifies the `%PDF` header (64 MB cap), converts generic names like `en-dark.pdf` into readable note titles, and opens the import dialog without closing your active note.
- **Night invert:** Optional CSS inversion tuned for late-night practice that automatically disables Chromium algorithmic darkening while active (preventing double-inversion) and preserves visibility of black-ink physics and chemistry PNG diagrams.
- **Scoped navigation:** Only `examside.com` / `*.examside.com` and `examgoal.com` / `*.examgoal.com` render inside the viewer; external links open in your default browser. For ExamGOAL Room Google Sign-In, use **⋮ → Open in browser**.

Read the full routing table, security details, and on-device smoke-test checklist in [docs/examside.md](docs/examside.md).

## Spotify Integration

Play music directly from the [Spotify Web Player](https://open.spotify.com/section/0JQ5DAUnp4wcj0bCb3wh3S) (**Made For You**) without leaving Nitepad.

- **Quick access:** Open **Spotify** from the Backstage sidebar/rail, the Home header, the first-run welcome screen, or the pinned headphones toggle on the paged and infinite-canvas toolbars.
- **Continuous playback while studying:** Once opened, hiding the Spotify pane or switching the split pane to ExamSIDE parks the shared `WebView` offscreen so playback keeps running while you write notes or solve PYQs. Playback pauses automatically when Nitepad leaves the screen, or immediately via **⋮ → Stop & close**.
- **Web Player compatibility & scoping:** Uses a desktop Chrome User-Agent (matching the device WebView's Chromium version, with a **⋮ → Mobile site / Desktop site** toggle), grants `RESOURCE_PROTECTED_MEDIA_ID` (Widevine EME) strictly to HTTPS `spotify.com` / `*.spotify.com` origins, disables algorithmic darkening to preserve Spotify's native dark UI and album art, blocks `spotify:`/`intent:` auto-redirects, and opens non-Spotify links externally. Sign in with your Spotify email/password or one-time code; third-party OAuth (such as Google Sign-In) should be completed in your browser.

<table>
  <tr>
    <td width="50%">
      <img src="docs/previews/examside-home.png" alt="Layout preview of Nitepad's Backstage sidebar with the full-screen ExamSIDE question bank" width="100%" />
      <p align="center"><sub><strong>Full-screen ExamSIDE</strong> — layout preview rendered from Nitepad's UI spec</sub></p>
    </td>
    <td width="50%">
      <img src="docs/previews/examside-split.png" alt="Layout preview of Nitepad's split-screen ExamSIDE question viewer beside a dark dot-grid notebook" width="100%" />
      <p align="center"><sub><strong>Split-screen solving</strong> — layout preview with draggable divider and toolbar toggle</sub></p>
    </td>
  </tr>
</table>

## Screenshots

The two captures below show the underlying note editor and file explorer running on Android (before the pinned trailing ExamSIDE toggle and ExamSIDE sidebar/header shortcut were added):

<table>
  <tr>
    <td width="50%">
      <img src="docs/screenshots/editor.png" alt="Nitepad PDF and handwriting editor in dark mode" width="100%" />
      <p align="center"><sub><strong>Editor</strong> — PDF annotation, dark-mode page inversion, and stylus toolbar</sub></p>
    </td>
    <td width="50%">
      <img src="docs/screenshots/explorer.png" alt="Nitepad file explorer showing notebook and PDF book covers" width="100%" />
      <p align="center"><sub><strong>Explorer</strong> — Local-first notebook gallery with cover previews</sub></p>
    </td>
  </tr>
</table>

> <sub>*Note: The two images in `docs/previews/` are deterministic layout previews built from Nitepad's Compose layout, colour tokens, and strings (not emulator captures). Stale upstream store screenshots carrying the old `xnotes` watermark were removed from `fastlane/metadata/android/en-US/images/`.*</sub>

## Features

| Category | Highlights |
| --- | --- |
| **Ink & Drawing** | Low-latency OpenGL ES vector ink with pressure sensitivity, pen/highlighter tools, shapes, ruler, hold-to-snap, stroke/object erasers, and box/lasso selection. |
| **Pages & Canvas** | Multi-page notebooks (A4, Letter, custom sizes, ruled/grid/dot templates), zoomable infinite canvases (`.xcanvas`), open tabs, and undo/redo history. |
| **PDF Engine** | Vendored native PDFium renderer (`libxnotespdf`) for importing, reading, inverting, annotating, outlining, bookmarking, and exporting PDFs. |
| **Rich Content** | Text boxes with 19 bundled font families, Markdown & LaTeX math rendering, syntax-highlighted code blocks (vendored Tree-sitter), images, and audio recordings. |
| **ExamSIDE Study** | Built-in `questions.examside.com` viewer, split-screen solving, night-invert filter, and direct PYQ PDF import. |
| **Spotify Player** | Built-in `open.spotify.com` Web Player (opening on Made For You), split-screen docking, offscreen keep-alive while studying, and scoped Widevine DRM grant. |
| **Local-First & Themes** | Choose any device folder or app-private storage, export/import `.zip` settings backups, pick light/dark/OLED themes, and switch between 16 Material colour presets. |

## Build from Source

### Requirements

- **JDK 17**
- **Android SDK 36** (minimum Android 8.0 / API 26)
- **Android NDK `27.0.12077973`** and **CMake `3.22.1`** (pinned in `app/build.gradle.kts` for the vendored PDFium and Tree-sitter builds)

### Commands

```sh
# Clone the repository
git clone https://github.com/HrM322/Nitepad.git
cd Nitepad

# Run JVM unit tests (including ExamSideUrlTest, SpotifyUrlTest, and SettingsTest)
./gradlew :app:testDebugUnitTest

# Build a debug APK (package ID: com.nitepad.debug)
./gradlew :app:assembleDebug

# Optional: build a minified release APK (reads gitignored keystore.properties if present)
./gradlew :app:assembleRelease
```

Release builds produce an unsigned APK when `keystore.properties` is absent (for reproducible F-Droid builds).

## Repository Layout

```text
Nitepad/
├── .github/                  Issue & pull request templates
├── app/                      Android application module (com.nitepad)
│   └── src/
│       ├── main/assets/      Bundled fonts, templates, & third-party licenses
│       ├── main/cpp/         Vendored PDFium & Tree-sitter native libraries
│       ├── main/java/        Kotlin source (canvas, core, format, gl, platform, settings, ui)
│       ├── main/res/         Adaptive icons, drawables, colours, & strings (EN / ZH)
│       └── test/java/        JUnit 4 JVM unit tests
├── docs/
│   ├── assets/               Banner, exact vector icon, & brand/theme showcase
│   ├── previews/             Deterministic UI layout previews
│   ├── screenshots/          Core Android runtime captures
│   ├── architecture.md       Architecture & namespace compatibility notes
│   └── examside.md           ExamSIDE integration guide & verification checklist
├── fastlane/                 Store metadata, icon (512×512), & feature graphic (1024×500)
├── fdroid/                   F-Droid metadata (com.nitepad.yml)
├── gradle/                   Gradle wrapper & version catalog
└── tools/                    PDFium sync scripts & patches
```

See [docs/architecture.md](docs/architecture.md) for more detail on the package structure and why the Kotlin namespace stays `com.xnotes`.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) for build setup, style conventions, and commit message formatting.

## Privacy & Credits

- **Privacy:** Nitepad does not collect analytics, crash reports, or telemetry. `INTERNET` and `ACCESS_NETWORK_STATE` are used solely when you open the built-in ExamSIDE or Spotify viewer (or download an ExamSIDE PDF). See [PRIVACY.md](PRIVACY.md).
- **Upstream:** Based on [shardulvs/xnotes-android](https://github.com/shardulvs/xnotes-android) under the [MIT License](LICENSE).
- **Third-Party Services:** ExamSIDE content is served live from [questions.examside.com](https://questions.examside.com/) (ExamSIDE / ExamGOAL), and Spotify is served live from [open.spotify.com](https://open.spotify.com/) (Spotify AB). Nitepad is an independent project and is not affiliated with ExamSIDE, ExamGOAL, or Spotify.
