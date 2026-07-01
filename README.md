# Audiobooks — YouTube audiobook player for Android

Paste a YouTube link (or share it straight from the YouTube app) and the app
downloads the audio track to your device and adds it to your audiobook library.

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

## Building

Requires JDK 17+ and the Android SDK (compileSdk 35).

```bash
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

Or push to GitHub — the **Build APK** workflow compiles the project and
uploads the debug APK as a downloadable artifact on every push.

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

## Note

Downloading YouTube content may violate YouTube's Terms of Service; use for
content you have the right to download (your own uploads, Creative Commons,
public-domain audiobooks, etc.).
