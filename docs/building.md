# Building, Signing & Verification

## Prerequisites

- **JDK 17** (Temurin / OpenJDK)
- **Android SDK** (`compileSdk 36`, `build-tools 35.0.0`, `platform-tools`)
- **Android NDK `27.0.12077973`** and **CMake `3.22.1`** (for vendored PDFium and Tree-sitter)

## Build commands

```bash
# 1. Run JVM unit tests & compile dev Kotlin
./gradlew :app:testDebugUnitTest :app:compileDevKotlin

# 2. Build optimized, dev-signed APKs (com.nitepad.dev — ready to install)
./gradlew :app:assembleDev -PsplitApks=true

# 3. Build single reproducible universal release APK (com.nitepad — matches F-Droid)
./gradlew :app:assembleRelease

# 4. Build per-ABI + universal release APKs (all share the same versionCode)
./gradlew :app:assembleRelease -PsplitApks=true

# 5. Build debug APK (com.nitepad.debug)
./gradlew :app:assembleDebug
```

> **Why all ABI splits share one `versionCode`:** On GitHub Releases, keeping the same `versionCode` across `arm64-v8a`, `armeabi-v7a`, `x86_64`, and `universal` lets users switch freely between a single-ABI APK and the universal APK without triggering `INSTALL_FAILED_VERSION_DOWNGRADE`.

## Signing channels

Nitepad defines three Gradle build types:

| Build type | Application ID | Launcher name | Optimized (R8) | Keystore |
| --- | --- | --- | :---: | --- |
| `release` | `com.nitepad` | Nitepad | Yes | Private (`keystore.properties` / GitHub Secrets); otherwise unsigned |
| `dev` | `com.nitepad.dev` | Nitepad Dev | Yes | Public `app/signing/dev-public.p12` (consistent across CI runs) |
| `debug` | `com.nitepad.debug` | Nitepad Debug | No | Public `app/signing/dev-public.p12` (when present) |

All signing configs explicitly enable **APK Signature Scheme v1 + v2 + v3** (with v4 disabled) so every signed APK installs cleanly from **Android 8.0 (API 26)** through **Android 16 (API 36)** (where `targetSdk >= 30` requires v2 or newer).

### Setting up private production release signing (`com.nitepad`)

1. Generate a private PKCS#12/JKS keystore once (store it safely **outside** Git):
   ```bash
   keytool -genkeypair -v -keystore nitepad-release.jks \
     -storetype PKCS12 -keyalg RSA -keysize 2048 -validity 10000 \
     -alias nitepad
   ```
2. **Local builds:** copy `keystore.properties.example` to `keystore.properties` (gitignored) and fill in the four values.
3. **GitHub Actions releases:** base64-encode the keystore (`base64 -w0 nitepad-release.jks`) and add four repository secrets under **Settings → Secrets and variables → Actions**:
   - `KEYSTORE_BASE64`
   - `KEYSTORE_PASSWORD`
   - `KEY_ALIAS`
   - `KEY_PASSWORD`

   Once set, CI automatically switches from publishing `*-dev.apk` + `release-unsigned.apk` to publishing privately signed `*-release.apk` builds (`com.nitepad`).

## Verifying an APK

CI runs `tools/verify-apk.sh` on every generated APK before uploading. You can run it locally too:

```bash
tools/verify-apk.sh app/build/outputs/apk/dev/app-arm64-v8a-dev.apk \
  --package com.nitepad.dev \
  --version-code 76 \
  --abis arm64-v8a \
  --signed \
  --expected-sha256 4297ebd20ea95d3a82cb4dd0231a3d4dc8ba74de380f503c260c465a551e2d4c
```

It checks:
- ZIP integrity (`testzip`), absence of duplicate entries, and presence of `AndroidManifest.xml`, `resources.arsc`, and `classes.dex`
- `resources.arsc` stored uncompressed (required for `targetSdk >= 30`)
- `zipalign -c -p 4` alignment
- `aapt2` badging & manifest XML tree (`package`, `versionCode`, `minSdk = 26`, `targetSdk = 36`, not `debuggable`, not `testOnly`, `launchable-activity`, `FileProvider`/`AppStorageDocumentsProvider` authorities, `android:exported` on every component with an `intent-filter`, and matching `native-code` ABIs)
- 16 KB ELF `PT_LOAD` segment alignment (`p_align >= 16384`) on all 64-bit `.so` files
- `apksigner verify --verbose --print-certs` confirming v2 + v3, single signer, and matching certificate SHA-256

## Troubleshooting APK installation

- **"App not installed as package appears to be invalid":**
  1. Make sure you did **not** download `*-release-unsigned.apk` (unsigned APKs cannot be installed without signing via `apksigner`). Download **`nitepad-<version>-arm64-v8a-dev.apk`** (or `universal-dev.apk`) instead.
  2. Verify the download completed cleanly by comparing against **`SHA256SUMS.txt`** (`sha256sum -c SHA256SUMS.txt`).
  3. Confirm your device matches the APK ABI (`arm64-v8a` for most modern phones/tablets; `universal` if unsure) and runs **Android 8.0 or newer**.
  4. If installing from a PC, run `adb install -r nitepad-*.apk` to print the exact `INSTALL_FAILED_*` / `INSTALL_PARSE_FAILED_*` code.
- **"Package conflicts with an existing package":**
  - Releases `v0.9.13` and `v0.9.14` shipped `debug` APKs (`com.nitepad.debug`) signed with an ephemeral per-run key. Starting in `v0.9.15`, `dev` APKs use `com.nitepad.dev` (**Nitepad Dev**) with a **consistent** public dev key, so they install cleanly side by side without conflicting — and all future `dev` updates install right on top.
