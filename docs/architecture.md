# Repository Architecture

Nitepad is a single-module Android application (`:app`) written in Kotlin with Jetpack Compose for UI, OpenGL ES for stroke rendering, and two vendored native libraries (PDFium and Tree-sitter) built via CMake/NDK. It is based on [xnotes](https://github.com/shardulvs/xnotes-android).

## Top-Level Layout

```text
Nitepad/
├── .github/                 Issue & pull request templates
├── app/                     Android application module (applicationId: com.nitepad)
│   ├── build.gradle.kts     SDK 26–36, JVM 17, NDK 27.0.12077973, CMake 3.22.1
│   ├── proguard-rules.pro   R8 keep rules for release builds
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── assets/      19 bundled font families, templates, & licenses
│       │   ├── cpp/         Vendored PDFium & Tree-sitter C/C++ sources + JNI bridges
│       │   ├── java/com/xnotes/
│       │   │   ├── canvas/  OpenGL/surface view integration & stylus input
│       │   │   ├── core/    Pure-Kotlin document model, strokes, shapes, tabs, PDF, audio, text
│       │   │   ├── format/  .xnote / .xcanvas serialization & codecs
│       │   │   ├── gl/      GLSL shaders & GPU rendering pipeline
│       │   │   ├── platform/Storage, FileProvider, recording service, & system bridges
│       │   │   ├── settings/Preferences, themes, backups, & JSON migration
│       │   │   ├── ui/      Jetpack Compose screens, toolbars, Backstage, & ExamSIDE viewer
│       │   │   └── EditorActivity.kt
│       │   └── res/         Vector drawables, adaptive launcher icons, colours, & strings (EN / ZH)
│       └── test/java/com/xnotes/   JVM unit tests (JUnit 4)
├── docs/
│   ├── assets/              Banner, exact vector icon, & brand/theme showcase
│   ├── previews/            Deterministic UI layout previews rendered from the codebase
│   ├── screenshots/         Live Android captures of the core editor & file explorer
│   ├── architecture.md      This document
│   └── examside.md          ExamSIDE integration details & device smoke-test checklist
├── fastlane/metadata/       Store listing text, changelog, icon (512×512), & feature graphic (1024×500)
├── fdroid/                  F-Droid build metadata (com.nitepad.yml)
├── gradle/                  Gradle wrapper & version catalog (libs.versions.toml)
└── tools/                   Scripts & patches for syncing vendored PDFium
```

## `applicationId` vs Kotlin `namespace`

- **`applicationId`** is `com.nitepad` (`.debug` suffix on debug builds), so Nitepad installs side by side with upstream `xnotes`. `FileProvider` and `AppStorageDocumentsProvider` bind dynamically to `${applicationId}` / `context.packageName`.
- **Kotlin `namespace`** stays `com.xnotes` so existing JNI symbols (`Java_com_xnotes_*`, `libxnotespdf`, `libxnotests`), launcher icon activity-alias class names, and `.xnote` / `.xcanvas` format identifiers remain 100% compatible with upstream notebooks.

## Key Nitepad Additions

- **ExamSIDE viewer:** `ui/ExamSidePane.kt` (shared `ExamSideSession`, `WebView` lifecycle, split/full-screen UI, night-invert toggle, manual-redirect PDF downloader) and `ui/ExamSideUrl.kt` (pure-Kotlin host allowlists, navigation classifier, cookie scoping, and PDF stem formatter).
- **Split-screen & navigation:** `EditorActivity.kt` mounts the single `ExamSideSession` in either `Backstage` or the draggable split pane beside the editor; `ui/Toolbar.kt` and `ui/InfiniteToolbar.kt` pin the ExamSIDE toggle on the trailing edge.
- **Branding & themes:** `res/drawable/ic_launcher_{foreground,monochrome}.xml` and `res/values*/colors.xml` define the extruded mint/indigo adaptive `N` icon on `#080B12`. `settings/Preferences.kt` and `ui/MaterialColourPicker.kt` add the four night-study presets (**Nitepad**, **Midnight**, **Amber**, **Rosewood**) at the front of the colour picker.
