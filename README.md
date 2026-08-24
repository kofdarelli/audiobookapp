# Audiobooks for Android

[![Build APK](https://github.com/kofdarelli/audiobookapp/actions/workflows/build.yml/badge.svg)](https://github.com/kofdarelli/audiobookapp/actions/workflows/build.yml)
[![Latest release](https://img.shields.io/github/v/release/kofdarelli/audiobookapp?color=8c2f26)](https://github.com/kofdarelli/audiobookapp/releases/latest)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-1a1a1a?logo=kotlin&logoColor=white)](app/src/main/java)
[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-8c2f26.svg)](LICENSE)

Turn authorized media into an offline Android audiobook library with resumable playback, background controls, speed adjustment, and sleep timers.

[**Download the latest signed APK →**](https://github.com/kofdarelli/audiobookapp/releases/latest)

> Download content only when you have permission from the copyright owner or another valid legal right, and when the source service permits downloading.

## Highlights

- **Link-to-library downloads** — paste a supported link or share it from another Android application.
- **Reliable progress** — playback position is checkpointed every five seconds and on pause or stop.
- **Background playback** — Media3 provides a media session, notification controls, screen-off playback, and headset controls.
- **Per-book speed** — choose 0.75× through 3× and retain the selection for each title.
- **Sleep timer** — stop playback automatically after 5–60 minutes.
- **Audiobook-friendly seeking** — rewind 10 seconds or advance 30 seconds from the player and notification.
- **Local library** — cover art, progress bars, remaining time, and finished markers stay on the device.

## App tour

| Library and player | Shared-link download |
| --- | --- |
| ![Two Samsung Galaxy S24 phones showing the audiobook player and local library](docs/images/library-and-player.png) | ![Samsung Galaxy S24 showing an audiobook download prepared from a shared YouTube link](docs/images/shared-link-download.png) |
| Save authorized recordings locally, resume from the exact position, and keep playback controls close at hand. | Share or paste a link and follow the WorkManager download before the finished book joins the local library. |

| Per-book playback speed | Sleep timer |
| --- | --- |
| ![Samsung Galaxy S24 showing the per-book playback speed dialog](docs/images/playback-speed.png) | ![Two Samsung Galaxy S24 phones showing sleep-timer setup and an active countdown](docs/images/sleep-timer.png) |
| Store a playback speed from 0.75× to 3× for each book. | Set a 5–60 minute timer and see the active countdown while the playback service manages it. |

## Architecture

```mermaid
flowchart LR
    L[Shared or pasted link] --> W[WorkManager download]
    W --> Y[yt-dlp and ffmpeg]
    Y --> F[App-private audio file]
    F --> R[(Room library)]
    R --> P[Media3 playback service]
    P --> U[Compose library and player]
    P --> N[Media notification and headset controls]
```

| Layer | Implementation |
| --- | --- |
| Interface | Jetpack Compose with Material 3 and Navigation Compose |
| Playback | Media3 ExoPlayer and `MediaSessionService` |
| Downloads | WorkManager, youtubedl-android, yt-dlp, and ffmpeg |
| Persistence | Room database and app-private external storage |

## Install

1. Download the APK and SHA-256 digest from the [latest release](https://github.com/kofdarelli/audiobookapp/releases/latest).
2. Verify the digest against the value in the release notes.
3. Allow installation from the browser or file manager when Android requests it.
4. Open Audiobooks and paste or share a link you are legally permitted to save.

The project is distributed outside an app store. Android may therefore describe it as an unknown-source installation.

## Build from source

You need JDK 17 and an Android SDK capable of compiling API 35.

```bash
git clone https://github.com/kofdarelli/audiobookapp.git
cd audiobookapp
./gradlew assembleDebug
```

The debug APK is written to:

```text
app/build/outputs/apk/debug/app-debug.apk
```

The **Build APK** workflow compiles a debug artifact for every push and pull request. Official release APKs are separately signed. Local release builds require an ignored `keystore.properties` file containing the signing configuration; never commit a keystore or its credentials.

## Important components

- `playback/PlaybackService` owns background playback, speed, sleep timers, and progress persistence.
- `playback/PlayerConnection` exposes service state to the Compose interface.
- `download/DownloadWorker` retrieves metadata, downloads and converts audio, then inserts the library record.
- `data/Audiobook` stores the file, duration, position, speed, and completion state.
- `ui/LibraryScreen` and `ui/PlayerScreen` implement the primary user experience.

## Privacy

Library metadata and downloaded audio are stored locally in the application's private storage. The application needs network access to retrieve source metadata and media. It does not provide a hosted account or synchronize the library to a project-operated server.

Read the full [privacy policy](PRIVACY.md).

## Legal use

[YouTube's Terms](https://www.youtube.com/static?template=terms) generally restrict downloading except where the service or rights holder permits it. You are responsible for complying with copyright law, source-service terms, and the laws that apply to you.

Audiobooks is independent and is not affiliated with, endorsed by, or sponsored by YouTube or Google. YouTube is a trademark of Google LLC.

See [third-party notices](THIRD_PARTY_NOTICES.md) for bundled component licenses and source information. The project is licensed under the [GNU General Public License v3.0 only](LICENSE), consistent with the bundled GPL-covered youtubedl-android component.

## Contributing and security

Read [CONTRIBUTING.md](CONTRIBUTING.md) before opening a pull request. Report vulnerabilities privately through [SECURITY.md](SECURITY.md).
