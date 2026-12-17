<p>
  <img src="docs/assets/nitepad-icon.png" alt="Nitepad icon" width="64" align="left" style="margin-right: 14px;" />
  <h1>Nitepad</h1>
</p>

An open-source, local-first handwriting notes and study app for Android (8.0+, API 26–36), based on [xnotes-android](https://github.com/shardulvs/xnotes-android).

[![Latest Release](https://img.shields.io/github/v/release/HrM322/Nitepad)](https://github.com/HrM322/Nitepad/releases/latest)
[![Build](https://img.shields.io/github/actions/workflow/status/HrM322/Nitepad/android-release.yml?label=build)](https://github.com/HrM322/Nitepad/actions/workflows/android-release.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)

Your notebooks, PDFs, voice notes, and mock test history stay on your device. There are no accounts, ads, or analytics.

---

## Features

- **Vector ink & stylus support:** Pen, calligraphy, ballpoint, and highlighter tools with pressure and tilt, shape snapping, lasso select, and unbuffered stylus input.
- **Notebooks and infinite canvas:** Multi-page `.xnote` notebooks (ruled, grid, dot, Cornell, isometric, blank, and bundled covers) alongside `.xcanvas` whiteboards powered by OpenGL ES 3.0.
- **PDFs and rich content:** PDF rendering via PDFium, PDF export, typed text, Markdown, LaTeX math, Tree-sitter syntax-highlighted code blocks, images, and audio recordings.
- **Android Notes integration:** Supports `ACTION_CREATE_NOTE` (Android 14+ default Notes role, with lock-screen quick notes kept separate from existing notebooks), plus sharing text or opening `.txt` files to create a new note or append to an existing one.
- **Themes & display:** Light, dark, and OLED themes, custom accent colours, optional Liquid Glass, high-refresh-rate display support (90/120/144 Hz), and a merged ART baseline profile on release builds.

### ExamSIDE & JEE Mock Tests

<p>
  <a href="https://questions.examside.com/">
    <picture>
      <source media="(prefers-color-scheme: dark)" srcset="docs/assets/examside-banner-dark.png" />
      <img src="docs/assets/examside-banner-light.png" alt="ExamSIDE Questions — Powered by ExamGOAL" width="100%" />
    </picture>
  </a>
</p>

Built-in access to [ExamSIDE Questions](https://questions.examside.com/) (powered by ExamGOAL) for past-year questions and timed JEE practice:

- **ExamSIDE browser:** Browse chapter-wise and paper-wise PYQs full-screen or docked beside a note, invert page colours, adjust text size (70%–150%, saved across restarts), and download paper PDFs straight into your library.
- **JEE Main & Advanced Mock Tests:** Timed CBT-style mocks covering the JEE Main (95 chapters) and JEE Advanced (79 chapters) syllabus, with 5 official patterns, full-syllabus/chapter-wise/past-paper modes, **Normal / Easy / Medium / Hard** difficulty levels, spoiler-free exam mode, NTA question palette, docked rough sheet, and automatic keep-screen-awake while the timer runs.
- **Post-mock review:** Score breakdown, accuracy and pacing stats, difficulty-wise accuracy, comparison against earlier mocks, subject priorities, a **Retry wrong** button to re-attempt missed questions, and **Share report** to export a plain-text summary (including straight back into a Nitepad note).

All questions, solutions, and paper PDFs are served live by and credited to [ExamSIDE](https://questions.examside.com/) (powered by ExamGOAL); only the public chapter list and paper links are bundled. See [docs/examside.md](docs/examside.md) and [docs/mock-tests.md](docs/mock-tests.md).

### Spotify *(optional edition)*

<p>
  <a href="https://open.spotify.com/">
    <img src="docs/assets/spotify-banner.png" alt="Spotify" width="100%" />
  </a>
</p>

Included in the **With Spotify** APK; completely removed from the **Without Spotify** APK.

- Opens the official [Spotify Web Player](https://open.spotify.com/) (**Made For You**) full-screen or docked beside your notes, and stays alive when you hide it or switch the side pane to ExamSIDE.
- Supports signing in to your own Spotify account (with scoped cookies kept separate from ExamSIDE) and scoped **Sign out**.
- Optional background playback across apps and with the screen off, with notification controls and a system `MediaSession` for Bluetooth earbuds, headphones, and wearables.
- Only created when you tap Spotify; **Stop & close** tears down the player and service.

Streaming, accounts, the Web Player, and the official Spotify logo are provided by and credited to [Spotify](https://open.spotify.com/) (Spotify AB). See [docs/spotify.md](docs/spotify.md) for sign-in caveats, OEM battery tips, and host/DRM rules.

---

## Screenshots

Real captures of the editor and library explorer (new study pane screenshots are not checked in yet):

| Editor | Library |
| --- | --- |
| ![Nitepad editor](docs/screenshots/editor.png) | ![Nitepad library explorer](docs/screenshots/explorer.png) |

---

## Download

APKs are published on [GitHub Releases](https://github.com/HrM322/Nitepad/releases/latest) in **two editions**:

| Edition | Includes Spotify? | Extra permissions | Filename pattern |
| --- | --- | --- | --- |
| **With Spotify** | Yes | `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `WAKE_LOCK` | `nitepad-<version>-spotify-<abi>.apk` |
| **Without Spotify** | No (UI, service, and permissions removed) | None beyond notes/ExamSIDE | `nitepad-<version>-nospotify-<abi>.apk` |

Pick the ABI for your device:

- **`arm64-v8a`** — most modern Android phones and tablets (recommended, smallest download)
- **`universal`** — works on any supported device if you are unsure
- **`armeabi-v7a`** — older 32-bit ARM devices
- **`x86_64`** — Chromebooks and x86_64 emulators

Every release also includes `SHA256SUMS.txt` for verifying downloads.

**Upgrading and switching editions:** Both editions use package ID `com.nitepad`, the same `versionCode`, and the same signing key. You can upgrade from `v1.0.0`+ or switch between **With Spotify** and **Without Spotify** without losing your notes. Because they share one package ID, they cannot be installed side by side. (If you are still on an early `v0.9.13` or `v0.9.15` preview, back up your notes first and uninstall the old preview after migrating.)

**Signing:** Until private `KEYSTORE_*` repository secrets are set, release APKs are signed (v2 + v3) with the public keystore in `app/signing/dev-public.p12` (SHA-256 `42:97:EB:D2:0E:A9:5D:3A:82:CB:4D:D0:23:1A:3D:4D:C8:BA:74:DE:38:0F:50:3C:26:0C:46:5A:55:1E:2D:4C`). Because that key is public, only install APKs downloaded directly from this repository's GitHub Releases and check them against `SHA256SUMS.txt`.

---

## Building from source

You need JDK 17, Android SDK (`compileSdk 36`, `build-tools 35.0.0`, `platform-tools`), Android NDK `27.0.12077973`, and CMake `3.22.1`.

```bash
git clone https://github.com/HrM322/Nitepad.git
cd Nitepad

# Run unit tests and compile release Kotlin for all four variants (Nitepad & Notepad × Spotify / No Spotify)
./gradlew :app:testNitepadSpotifyDebugUnitTest \
  :app:compileNitepadSpotifyReleaseKotlin :app:compileNitepadNospotifyReleaseKotlin \
  :app:compileNotepadSpotifyReleaseKotlin :app:compileNotepadNospotifyReleaseKotlin

# Build release APKs for Nitepad (with and without Spotify)
./gradlew :app:assembleNitepadSpotifyRelease :app:assembleNitepadNospotifyRelease -PsplitApks=true -PincludeArtProfile=true -PusePublicSigning=true

# Build release APKs for Notepad (with and without Spotify)
./gradlew :app:assembleNotepadSpotifyRelease :app:assembleNotepadNospotifyRelease -PsplitApks=true -PincludeArtProfile=true -PusePublicSigning=true

# Single unsigned universal APK (matches F-Droid)
./gradlew :app:assembleNitepadNospotifyRelease
```

For private signing (`keystore.properties` or `KEYSTORE_*` secrets) and `tools/verify-apk.sh`, see [docs/building.md](docs/building.md).

---

## Repository structure

```text
app/            Android app (Kotlin/Compose, C++ PDFium/Tree-sitter, signing)
docs/           Guides, logos, and screenshots
fastlane/       Store metadata and per-version changelogs
fdroid/         F-Droid build recipe (com.nitepad.yml)
tools/          APK verification script and PDFium sync helpers
.github/        GitHub Actions workflow, Dependabot, and issue/PR templates
```

More documentation: [docs/README.md](docs/README.md) · [CHANGELOG.md](CHANGELOG.md) · [PRIVACY.md](PRIVACY.md) · [SECURITY.md](SECURITY.md) · [CONTRIBUTING.md](CONTRIBUTING.md)

---

## Credits & license

- **Maintainer:** [@HrM322](https://github.com/HrM322).
- **Upstream project:** Built on [xnotes-android](https://github.com/shardulvs/xnotes-android) by Shardul Vikram Singh.
- **ExamSIDE & ExamGOAL:** Full credit to [ExamSIDE Questions](https://questions.examside.com/) (powered by ExamGOAL) for the free previous-year question archive, worked solutions, and paper PDFs accessed inside the ExamSIDE browser and JEE Mock Tests.
- **Spotify:** Full credit to [Spotify](https://open.spotify.com/) (Spotify AB) for the Spotify Web Player and music streaming service embedded in the **With Spotify** edition, as well as the official Spotify logo.
- **License:** Nitepad is released under the [MIT License](LICENSE).

*Nitepad is an independent project and is not affiliated with, endorsed by, or sponsored by ExamSIDE, ExamGOAL, or Spotify AB. All trademarks, logos, and third-party content belong to their respective owners.*
