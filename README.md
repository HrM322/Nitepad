<p align="center">
  <img src="docs/nitepad-banner.png" width="100%" alt="Nitepad — Handwriting-first notes for Android" />
</p>

<h3 align="center">Think in ink. Annotate in the dark. Own every file.</h3>

<p align="center">
  A fast, private, stylus-first notebook, infinite canvas, PDF studio, and ExamSIDE study companion for Android.<br />
  No accounts. No ads. No lock-in. Based on <a href="https://github.com/shardulvs/xnotes-android">xnotes</a>.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-8.0%2B-4AE8A8?style=for-the-badge&logo=android&logoColor=05070A&labelColor=11161D" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Kotlin-2.2-6C63FF?style=for-the-badge&logo=kotlin&logoColor=white&labelColor=11161D" alt="Kotlin 2.2" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4AE8A8?style=for-the-badge&logo=jetpackcompose&logoColor=05070A&labelColor=11161D" alt="Jetpack Compose" />
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-F4F6F8?style=for-the-badge&labelColor=11161D" alt="MIT License" /></a>
</p>

<p align="center">
  <a href="#screenshots">Screenshots</a> &nbsp;·&nbsp;
  <a href="#highlights">Highlights</a> &nbsp;·&nbsp;
  <a href="#stylus-support">Stylus Support</a> &nbsp;·&nbsp;
  <a href="#tech-stack">Tech Stack</a> &nbsp;·&nbsp;
  <a href="#build-from-source">Build from Source</a> &nbsp;·&nbsp;
  <a href="#privacy--credits">Credits &amp; License</a>
</p>

---

## Screenshots

<p align="center">
  <img src="docs/screenshots/editor.png" width="92%" alt="Nitepad editor annotating a PDF in dark mode with inverted pages, handwritten notes, arrows, highlights, and page thumbnails on the left" />
  <br />
  <sub><strong>Dark-mode PDF annotation</strong> — inverted pages, crisp vector ink, margin notes, and quick thumbnail navigation.</sub>
</p>

<br />

<p align="center">
  <img src="docs/screenshots/explorer.png" width="92%" alt="Nitepad gallery file explorer displaying imported book covers with page counts" />
  <br />
  <sub><strong>Built-in file explorer</strong> — browse notebooks and imported PDFs across grid, gallery, list, column, and timeline views.</sub>
</p>

---

## Highlights

Whether you're tearing through a 500-page textbook at 2 AM, sketching architecture on an endless board, or mixing LaTeX with lecture audio, **Nitepad** stays fast, crisp, and out of your way.

<table>
  <tr>
    <td width="50%" valign="top">
      <h3>Ink &amp; Infinite Canvas</h3>
      <ul>
        <li><strong>Low-latency, pressure-sensitive ink</strong> — pen, dashed, calligraphy, speed, taper, and highlighter styles.</li>
        <li><strong>Neon glow</strong> — make any pen stroke pop on dark pages.</li>
        <li><strong>Disappearing ink</strong> — fades automatically while teaching or presenting.</li>
        <li><strong>Study tape</strong> — mask answers and tap to peel them back for active recall.</li>
        <li><strong>Shape snapping</strong> — draw rough, hold briefly, snap clean.</li>
        <li><strong>Pages or endless space</strong> — structured notebooks or an OpenGL ES 3.0 infinite canvas.</li>
        <li><strong>Always editable</strong> — strokes stay vector-sharp at any zoom and are never flattened.</li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>PDFs &amp; Night Reading</h3>
      <ul>
        <li><strong>Import &amp; annotate any PDF</strong> — open or share directly from other apps.</li>
        <li><strong>Expandable margins</strong> — widen any edge of a PDF to make room for side notes.</li>
        <li><strong>Insert space anywhere</strong> — drag open breathing room right in the middle of a page or PDF.</li>
        <li><strong>Text markups &amp; search</strong> — highlight, underline, squiggly, strike through, and attach notes.</li>
        <li><strong>Smart colour filters</strong> — invert, sepia, contrast, brightness, multiply, and screen <em>while keeping photos in true colour</em>.</li>
        <li><strong>Dark &amp; true-black OLED modes</strong> — easy on the eyes in low light.</li>
        <li><strong>Real vector PDF export</strong> — preserves selectable text, links, and bookmarks.</li>
      </ul>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>Typed Notes, Math &amp; Code</h3>
      <ul>
        <li><strong>Live Markdown</strong> — formats as you type with CommonMark tables, task lists, strikethrough, footnotes, frontmatter, and alerts.</li>
        <li><strong>LaTeX equations</strong> — typeset math directly on the page.</li>
        <li><strong>21-language syntax highlighting</strong> — powered by vendored native Tree-sitter grammars.</li>
        <li><strong>19 bundled font families</strong> — serif, sans, and coding monospaces ready offline.</li>
        <li><strong>Synced audio recording</strong> — record lectures as you write and watch your ink replay in sync.</li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>Your Workspace, Your Files</h3>
      <ul>
        <li><strong>Book layouts &amp; split view</strong> — single, double, or cover pages; scroll or flip; two notes side by side.</li>
        <li><strong>Built-in ExamSIDE viewer</strong> — browse <a href="https://questions.examside.com/">questions.examside.com</a> from Home or dock it beside any open note/canvas (resizable divider, swap sides, shared session without reloading, night-invert toggle, and PDF download-to-import).</li>
        <li><strong>33 built-in templates</strong> — 23 page templates plus 10 illustrated notebook covers.</li>
        <li><strong>Night-study theming</strong> — default Nitepad mint/indigo palette plus Midnight, Amber, Rosewood, 12 additional presets, custom dual tone, and Material You.</li>
        <li><strong>Modular toolbar</strong> — reorder tools, resize them, float the bar, or dock it to any edge.</li>
        <li><strong>Folder-first storage</strong> — notes live as regular files in a folder you choose, not buried in a private database.</li>
        <li><strong>Private by design</strong> — open source, no account, no ads, no analytics, and no tracking.</li>
      </ul>
    </td>
  </tr>
</table>

<details>
<summary><strong>Explore bundled templates, fonts &amp; syntax-highlighting languages</strong></summary>

<br />

- **Page templates (23):** `lines`, `grid`, `dots`, `ruled`, `primary-ruled`, `dot-grid`, `cornell`, `seyes`, `calligraphy`, `daily-planner`, `weekly-planner`, `todo`, `engineering`, `hexagons`, `isometric`, `isometric-dots`, `perspective`, `polar`, `semilog`, `musical-staves`, `guitar-tab`, `storyboard`, `pleading`
- **Notebook covers (10):** Almond Blossom, Book Cloth, Bubble Net, Cosmic Cliffs, Earthrise, Floe, Kanagawa, Pine Forest, Saint-Tropez, Strawberry Thief
- **Bundled font families (19):** Fira Code, Fira Sans, IBM Plex Mono, Inter, JetBrains Mono, Lato, Lora, Montserrat, Nunito, Open Sans, Playfair Display, Poppins, Raleway, Roboto, Roboto Mono, Source Code Pro, Source Sans 3, Ubuntu, Ubuntu Mono
- **Tree-sitter languages (21):** Assembly, Bash, C, C++, CSS, Diff, Dockerfile, Go, HTML, Java, JavaScript, JSON, Kotlin, Lua, PHP, Python, Rust, TOML, TypeScript, XML, YAML

</details>

---

## Stylus Support

Nitepad works with a wide range of Android styluses. Button behaviour follows what each pen reports to Android and can be customised in **Preferences → Input**:

- **Hold:** temporarily switches tools (e.g., eraser or pan) while writing — or while hovering when *Activate during hover* is enabled.
- **Click:** triggers an action (e.g., toggle eraser or undo).

| Stylus | Input | Configurable behaviour |
| :--- | :--- | :--- |
| **Samsung S Pen** | Hold | Tool while held |
| **OnePlus Stylo** | Hold &amp; click | Tool while held, action on click |
| **Xiaomi Focus Pen Pro** | Pinch (hold &amp; click) | Tool while pinched, action on quick pinch *(double-tap and slides require Xiaomi's software — upstream [#378](https://github.com/shardulvs/xnotes-android/issues/378))* |
| **Redmi Smart Pen** | Two buttons (click) | Action for each button |
| **Positivo Vision Pen** | Two buttons (hold) | Tool for each button |
| **Honor Magic-Pencil 4s** | Click | Action on click |
| **Huawei M-Pencil 3** | Barrel double-tap | Action on double-tap |
| **Lenovo Tab Pen Plus** | Click | Action on click |

> **Button not working on your pen?** Capture a button event with [stylus-diagnostics](https://github.com/shardulvs/stylus-diagnostics/releases) and attach it to a [new issue](https://github.com/HrM322/Nitepad/issues/new). If Android exposes the button event to apps, support can usually be added.

---

## Tech Stack

All native dependencies (PDFium and Tree-sitter) are vendored directly under [`app/src/main/cpp/`](app/src/main/cpp/) — no extra native downloads happen at build time.

| Layer | Technology |
| :--- | :--- |
| **UI** | Kotlin `2.2.21`, Jetpack Compose (BOM `2026.05.01`), Material 3 |
| **Infinite Canvas** | OpenGL ES 3.0 *(optional feature; paged notebooks work without it)* |
| **PDF Rendering & Export** | Vendored [PDFium](app/src/main/cpp/THIRD_PARTY) (via JNI) + `pdfbox-android` |
| **Code Highlighting** | Vendored Tree-sitter `0.25.6` + 21 grammars (`libxnotests`) |
| **Markdown, Math &amp; SVG** | CommonMark `0.30.1`, `latex-renderer`, `AndroidSVG` |
| **Android &amp; Build** | `minSdk 26` · `compileSdk / targetSdk 36` · Gradle `8.13` · AGP `8.12.3` |
| **Native ABIs** | `arm64-v8a`, `armeabi-v7a`, `x86_64` |

```text
Nitepad/
├── app/src/main/java/com/xnotes/   # App source (canvas, core, format, gl, platform, settings, ui)
├── app/src/main/cpp/               # Vendored PDFium, Tree-sitter + 21 grammars, JNI bridges
├── app/src/main/assets/            # 19 fonts, 33 templates, Tree-sitter highlight queries
├── app/src/test/                   # JVM unit tests
├── docs/                           # Banner and screenshots
├── fastlane/ & fdroid/             # Store and F-Droid metadata (`com.nitepad`)
└── tools/                          # PDFium vendoring scripts and patches
```

---

## Build from Source

### Prerequisites

- **JDK 17**
- **Android SDK 36**
- **Android NDK `27.0.12077973`**
- **CMake `3.22.1`**

### Clone & build

```bash
git clone https://github.com/HrM322/Nitepad.git
cd Nitepad

# Build the debug APK (note: the first native build compiles PDFium & Tree-sitter)
JAVA_HOME=/path/to/jdk-17 ./gradlew assembleDebug

# Run JVM unit tests
JAVA_HOME=/path/to/jdk-17 ./gradlew testDebugUnitTest
```

### Signed release builds *(optional)*

Create a gitignored `keystore.properties` in the repository root with `storeFile`, `storePassword`, `keyAlias`, and `keyPassword`, then run:

```bash
JAVA_HOME=/path/to/jdk-17 ./gradlew assembleRelease
```

> **Note:** The app label, Gradle project name, and user-facing branding are **Nitepad**, with `applicationId = "com.nitepad"` (installable alongside upstream xnotes). The Kotlin `namespace` (`com.xnotes`), JNI symbols (`libxnotests`, `libxnotespdf`), and `.xnote`/`.xcanvas` file formats are preserved for compatibility.

---

## Privacy & Credits

- **Privacy:** Nitepad has no account, no ads, no analytics, and no tracking. Your notes stay on your device; [`AndroidManifest.xml`](app/src/main/AndroidManifest.xml) declares `INTERNET` and `ACCESS_NETWORK_STATE` solely for the built-in ExamSIDE viewer (`questions.examside.com` / `*.examgoal.com`) and importing PDFs you download from it. See [`PRIVACY.md`](PRIVACY.md) for full details.
- **Upstream attribution:** Nitepad is built from [**shardulvs/xnotes-android**](https://github.com/shardulvs/xnotes-android) by **Shardul Vikram Singh** (imported from `master@471c558`).
- **Third-party notices:** See [`app/src/main/cpp/THIRD_PARTY`](app/src/main/cpp/THIRD_PARTY) and [`app/src/main/assets/licenses/`](app/src/main/assets/licenses/) (and each bundled font's `LICENSE.txt`).
- **Contributing:** Guidelines from upstream are in [`CONTRIBUTING.md`](CONTRIBUTING.md).

## License

Released under the [MIT License](LICENSE). Copyright &copy; 2026 Shardul Vikram Singh.
