# Privacy Policy

**Nitepad** is built for focused, local-first study. Your notes stay on your device, and Nitepad does not collect analytics, crash reports, or telemetry.

## Notes and Local Data

- **Notes & sketches:** Stored locally inside the folder you choose or Nitepad's app-private storage (`.xnote`, `.xcanvas`, and imported PDFs). Nitepad has no account system and never uploads your notebooks to any server.
- **Settings & backups:** Saved on your device. If you export a settings backup (`nitepad-settings-*.zip`), it goes only where you choose to save it.

## Built-in ExamSIDE Viewer

Nitepad declares `INTERNET` and `ACCESS_NETWORK_STATE` permissions solely to load the embedded **ExamSIDE** question bank (`https://questions.examside.com/` and linked `*.examgoal.com` pages) when you open it, and to fetch its images and PDFs you choose to import (including redirects to ExamGOAL's CDN on `*.examgoal.net`).

- Until you open ExamSIDE, Nitepad makes no network requests on its own.
- While browsing ExamSIDE, Android's system WebView communicates directly with ExamSIDE / ExamGOAL over HTTPS and stores normal session cookies/cache on your device; your browsing on those sites is governed by their own privacy policies.
- PDF downloads follow HTTPS redirects only within the allowed `examside.com`, `examgoal.com`, and `examgoal.net` hosts and do not send WebView cookies to `*.examgoal.net`.
- Links to other websites open in your default external browser.

## Optional Permissions

- **Microphone (`RECORD_AUDIO` / foreground microphone service):** Requested only when you record an audio note inside a page.
- **Notifications (`POST_NOTIFICATIONS`):** Optional; used on Android 13+ while recording audio or saving a PDF in the background.
- **Camera:** Launched via Android's system camera intent only when you insert a photo.

## Changes & Contact

Questions or privacy concerns can be opened on the repository issue tracker:
https://github.com/HrM322/Nitepad/issues
