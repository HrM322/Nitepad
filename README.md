<div align="center">

<picture>
  <img src="docs/assets/nitepad-banner.png" alt="Nitepad — Notes, PDFs, ExamSIDE & Spotify for Android" width="100%" />
</picture>

<br />

### Your complete late-night study desk on Android.
Write fluid vector notes, annotate PDFs, solve ExamSIDE past-year questions side by side, and play Spotify in the background — all in one fast, local-first app.

<p>
  <a href="https://github.com/HrM322/Nitepad/releases"><img src="https://img.shields.io/github/v/release/HrM322/Nitepad?include_prereleases&style=for-the-badge&color=4AE8A8&labelColor=0E1422" alt="Latest Release" /></a>
  <a href="https://github.com/HrM322/Nitepad/actions/workflows/android-release.yml"><img src="https://img.shields.io/github/actions/workflow/status/HrM322/Nitepad/android-release.yml?style=for-the-badge&label=CI&color=6C63FF&labelColor=0E1422" alt="Build Status" /></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-1ED760?style=for-the-badge&logo=android&logoColor=white&labelColor=0E1422" alt="Android 8.0+" />
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-94A3B8?style=for-the-badge&labelColor=0E1422" alt="MIT License" /></a>
</p>

[Download APK](https://github.com/HrM322/Nitepad/releases) · [Highlights](#-everything-in-one-place) · [Previews](#-see-it-in-action) · [Spotify Guide](docs/spotify.md) · [ExamSIDE Guide](docs/examside.md) · [Build from Source](#-build-from-source)

</div>

---

## ✨ Everything in one place

Stop juggling four different apps while revising. Nitepad keeps your **ink, PDFs, question bank, and focus playlist** in a single distraction-free workspace.

| | Feature | What you get |
| :---: | :--- | :--- |
| ✒️ | **Fluid Vector Ink** | OpenGL ES 3.0 rendering with fountain/ballpoint/highlighter tools, pressure & tilt support, shape snapping, lasso select, and crisp zoom at any scale. |
| ♾️ | **Notebooks & Infinite Canvas** | Create structured multi-page `.xnote` notebooks (ruled, grid, dot, blank, custom templates) or boundless `.xcanvas` mind-maps and scratchpads. |
| 📄 | **PDFs & Rich Blocks** | Native PDFium rendering for fast annotation, one-tap PDF export, typed text boxes, syntax-highlighted code blocks (Tree-sitter), images, and voice recordings. |
| 🎓 | **Built-in ExamSIDE** | Browse 39+ free competitive-exam PYQ banks (`questions.examside.com`) full-screen or docked beside your rough work, with one-tap PDF paper import. |
| 🎧 | **Spotify with Login & Background Play** | Built-in **Made For You** Web Player with **account login**, scoped OAuth popups, split-screen docking, seamless playback when swapping to ExamSIDE, and **background playback** (screen off & across apps) with shade controls. |
| 🌙 | **Themes & Local-First Privacy** | Midnight mint & indigo defaults, adaptive dark/light themes, Material You accents, zero ads, zero telemetry, and everything saved straight to your device. |

---

## 🎧 Built-in Spotify — Now with Login & Background Playback

Queue your playlists without leaving your notes — and keep them playing even after you lock your phone or jump to another app.

- **Log in to your account** — Tap **Log in** to sign in via `accounts.spotify.com`, with an in-app popup for federated OAuth providers (Apple, Facebook, Google) that stays open if you switch apps for an OTP. Third-party cookies are enabled **only** for Spotify (ExamSIDE stays isolated), and **Sign out** clears only Spotify's session.
- **Plays in the background** — Powered by a dedicated `mediaPlayback` foreground service, window-visibility keep-alive, and a conditional wake lock held only while backgrounded. Control playback right from the notification shade (**Play / Pause**, **Next**, **Stop**), or flip **⋮ → Background playback** off anytime.
- **Zero-interruption study flow** — Start a track, dock Spotify next to a notebook, or tap the graduation cap to swap the companion pane to ExamSIDE — your music keeps rolling seamlessly.
- **Full controls, zero bloat** — Opens lazily on first tap, starts in desktop player mode (with a sanitized mobile-site toggle), and shuts down completely on **Stop & close**.

> See [**`docs/spotify.md`**](docs/spotify.md) for sign-in tips (including Google WebView & OEM battery settings) and full host/DRM security boundaries.

---

## 📸 See it in action

### Spotify docked beside your notes *(with background playback)*
<p align="center">
  <img src="docs/previews/spotify-split.png" alt="Spotify Web Player docked beside a Nitepad study note with background playback notification" width="96%" />
</p>

### ExamSIDE PYQs side by side with rough work
<p align="center">
  <img src="docs/previews/examside-split.png" alt="ExamSIDE question docked beside a Nitepad physics notebook" width="96%" />
</p>

<details>
<summary><strong>More screenshots &amp; layout previews</strong> (Editor, Explorer, ExamSIDE Home, Themes)</summary>
<br />
<p align="center">
  <img src="docs/previews/examside-home.png" alt="ExamSIDE full-screen browser inside Nitepad" width="96%" />
</p>
<p align="center">
  <img src="docs/screenshots/editor.png" alt="Nitepad handwriting and PDF editor" width="47%" />
  &nbsp;
  <img src="docs/screenshots/explorer.png" alt="Nitepad library and notebook explorer" width="47%" />
</p>
<p align="center">
  <img src="docs/assets/brand-and-themes.png" alt="Nitepad branding and dark/light theme palettes" width="96%" />
</p>
</details>

---

## 📥 Download & Install

Grab the latest APK directly from [**GitHub Releases**](https://github.com/HrM322/Nitepad/releases):

1. Open the newest release (e.g. `v0.9.14`).
2. Download **`nitepad-<version>-debug.apk`** to install right away (ready-to-install debug-signed build), or **`nitepad-<version>-release.apk`** when a signed release build is published *(if only `release-unsigned.apk` is listed, sign it locally with `apksigner` before installing)*.
3. Optionally verify integrity against **`SHA256SUMS.txt`**.
4. Open the APK on Android 8.0+ and allow installs from your browser/files app.

> **Note:** Debug (`com.nitepad.debug`) and release (`com.nitepad`) APKs can be installed side by side without overwriting each other's notes.

---

## 🛠️ Build from Source

### Requirements
- **JDK 17**
- **Android SDK** (`compileSdk 36`, `build-tools 36.0.0`, `platform-tools`)
- **Android NDK `27.0.12077973`** & **CMake `3.22.1`** (for vendored PDFium and Tree-sitter)

### Commands

```bash
git clone https://github.com/HrM322/Nitepad.git
cd Nitepad

# Run JVM unit tests
./gradlew :app:testDebugUnitTest

# Build installable debug APK
./gradlew :app:assembleDebug

# Build release APK (unsigned unless keystore.properties is configured)
./gradlew :app:assembleRelease
```

Optional release signing: create a gitignored `keystore.properties` in the repo root (or supply `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` as GitHub Actions secrets) with `storeFile`, `storePassword`, `keyAlias`, and `keyPassword`.

---

## 🗂️ Repository Layout

```text
Nitepad/
├── app/
│   └── src/
│       ├── main/
│       │   ├── java/com/xnotes/   # Compose UI, ExamSIDE & Spotify panes, services, core
│       │   ├── cpp/               # Vendored PDFium, Tree-sitter & JNI bindings
│       │   ├── res/               # Layouts, icons, themes, localized strings
│       │   └── assets/            # Bundled fonts, templates & third-party licenses
│       └── test/java/com/xnotes/  # JUnit 4 tests (ExamSideUrl, SpotifyUrl, Settings)
├── docs/                          # Feature guides, architecture, banners & screenshots
│   ├── assets/                    # App icon, README banner & theme showcase
│   ├── previews/                  # Spotify & ExamSIDE layout previews
│   └── screenshots/               # Editor & explorer captures
├── fastlane/                      # Store metadata, graphics & release changelogs
├── fdroid/                        # F-Droid metadata recipe (com.nitepad.yml)
├── tools/                         # PDFium sync scripts & patches
├── .github/                       # CI/release workflow & issue/PR templates
├── CHANGELOG.md                   # Release history
├── CONTRIBUTING.md                # Development & commit guidelines
└── PRIVACY.md                     # Local-first privacy policy & permissions
```

---

## 📚 Documentation

- [**Spotify Guide**](docs/spotify.md) — login setup, background playback, OEM battery tips & security table
- [**ExamSIDE Guide**](docs/examside.md) — PYQ browsing, split-screen workflow & PDF import
- [**Architecture**](docs/architecture.md) — module structure, services & native build details
- [**Changelog**](CHANGELOG.md) — version-by-version release notes
- [**Privacy Policy**](PRIVACY.md) — permissions and network usage
- [**Contributing**](CONTRIBUTING.md) — tests, conventions & pull requests

---

## 📄 Credits & License

- Built on top of the open-source [**xnotes-android**](https://github.com/shardulvs/xnotes-android) project.
- ExamSIDE integration loads the official [questions.examside.com](https://questions.examside.com/) site; Spotify integration loads the official [open.spotify.com](https://open.spotify.com/) Web Player. Nitepad is unaffiliated with either service.
- Released under the [**MIT License**](LICENSE).
