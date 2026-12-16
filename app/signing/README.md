# Signing Keys

| File | Track | Application ID | Secret? | SHA-256 Certificate Digest |
| --- | --- | --- | --- | --- |
| `dev-public.p12` | `dev`, `debug` | `com.nitepad.dev`, `com.nitepad.debug` | **No (public)** | `42:97:EB:D2:0E:A9:5D:3A:82:CB:4D:D0:23:1A:3D:4D:C8:BA:74:DE:38:0F:50:3C:26:0C:46:5A:55:1E:2D:4C` |
| Private keystore (outside Git) | `release` | `com.nitepad` | **Yes (private)** | Set via `keystore.properties` or GitHub Actions secrets |

## Why `dev-public.p12` is committed

Just like Android's standard `debug.keystore` (`androiddebugkey` / `android`), `dev-public.p12` is an **intentionally public, non-secret** signing key (alias `nitepad-dev`, password `android`, PKCS#12).

Without a shared dev keystore, every ephemeral GitHub Actions runner generates a random `~/.android/debug.keystore`, which causes Android to reject updating from one CI build to the next with *"App not installed as package conflicts with an existing package"* or *"package appears to be invalid"*.

Because this repository is public:
- `dev-public.p12` is **never** used for the production `release` build (`com.nitepad`).
- Anyone can sign an APK claiming to be `com.nitepad.dev` — only install `dev` APKs downloaded from this repository's official [GitHub Releases](https://github.com/HrM322/Nitepad/releases) and verified against `SHA256SUMS.txt`.
- Production `com.nitepad` remains strictly unsigned unless you supply your own private release keystore (see [`docs/building.md`](../../docs/building.md)).
