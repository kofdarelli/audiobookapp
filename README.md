# Audiobooks — audio downloader and player for Android

Paste a supported media link (or share it from another app) and Audiobooks
downloads the audio track to your device and adds it to your local library.

## Features

- **Download from YouTube** — powered by the bundled `yt-dlp` runtime
  ([youtubedl-android](https://github.com/JunkFood02/youtubedl-android));
  audio is extracted to m4a at the best available quality. Downloads run in a
  foreground service with a progress notification, so they survive leaving the app.
- **Remembers where you left off** — the playback position of every book is
  checkpointed to a local Room database every 5 seconds and on every
  pause/stop, and playback always resumes from the saved position.
- **Background playback** — a Media3 `MediaSessionService` keeps playing with
  the screen off or the app in the background, with full media-notification
  controls (play/pause, skip ±) and Bluetooth/headset button support.
- **Playback speed** — 0.75x to 3x, remembered per book.
- **Sleep timer** — 5 to 60 minutes, runs inside the playback service.
- **Skip buttons** — rewind 10s / forward 30s (also from the notification).
- **Share-to-download** — share a video from the YouTube app to start a download.
- Library with cover art, progress bars, time remaining, and finished markers.

## Download

Install the latest APK from [GitHub Releases](https://github.com/kofdarelli/audiobookapp/releases/latest).
Because the app is distributed outside an app store, Android may ask you to
allow installation from your browser or file manager. Verify the SHA-256 digest
shown in the release notes before installing.

## Building

Requires JDK 17+ and the Android SDK (compileSdk 35).

```bash
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

Release builds require a local `keystore.properties` file containing
`storeFile`, `storePassword`, `keyAlias`, and `keyPassword`. Keystores and
credentials are ignored by Git. The **Build APK** workflow compiles a debug APK
as a CI artifact on every push; official release APKs are separately signed.

## Architecture

| Layer | Tech |
|---|---|
| UI | Jetpack Compose (Material 3), Navigation Compose |
| Playback | Media3 ExoPlayer + `MediaSessionService` |
| Downloads | WorkManager `CoroutineWorker` + youtubedl-android (yt-dlp) + ffmpeg |
| Storage | Room (`audiobooks.db`), audio files in app-private external storage |

Key classes:

- `playback/PlaybackService` — background playback, position/speed persistence, sleep timer.
- `download/DownloadWorker` — fetches video info, downloads + converts audio, inserts the book.
- `data/Audiobook` — one row per book: file path, duration, **positionMs**, playback speed, finished flag.
- `ui/LibraryScreen`, `ui/PlayerScreen` — the two screens.

## Legal and privacy

Only download content when you have permission from the copyright owner or
another valid legal right to do so, and when the source service permits it.
[YouTube's Terms](https://www.youtube.com/static?template=terms) generally
restrict downloading except where the service or the rights holder permits it.
You are responsible for complying with copyright law, the source website's
terms, and the laws that apply to you.

Audiobooks is an independent project. It is not affiliated with, endorsed by,
or sponsored by YouTube or Google. YouTube is a trademark of Google LLC.

- [Privacy policy](PRIVACY.md)
- [Third-party notices and source information](THIRD_PARTY_NOTICES.md)
- [GNU GPL v3 license](LICENSE)

Copyright © 2026 John Kofdarelli. This project is licensed under the GNU General
Public License v3.0 only. The GPL license is also compatible with the bundled
GPL-covered youtubedl-android component.
