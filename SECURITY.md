# Security Policy

## Reporting a vulnerability

If you discover a security issue in Nitepad (for example, in URL routing, WebView permission grants, cookie isolation, or PDF download handling), please **do not** open a public issue with exploit details.

Instead, use GitHub's **Security → Report a vulnerability** tab (if enabled on the repository) or contact the repository maintainer (`@HrM322`) directly with:
- A concise description of the issue and affected version/variant
- Minimal steps to reproduce
- Any suggested fix or mitigation

## Signing keys & trust boundary

- **`app/signing/dev-public.p12`** is an **intentionally public, non-secret** dev-channel key (analogous to Android's standard `debug.keystore`) used only for `com.nitepad.dev` and `com.nitepad.debug` so CI dev builds upgrade without signature conflicts. Its presence in Git is expected and is **not** a leaked credential.
- Only install `*-dev.apk` builds downloaded from this repository's official [GitHub Releases](https://github.com/HrM322/Nitepad/releases) and verified against `SHA256SUMS.txt`.
- The production `release` build (`com.nitepad`) **never** uses `dev-public.p12`; it requires a private keystore supplied via gitignored `keystore.properties` or GitHub Actions secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`).
