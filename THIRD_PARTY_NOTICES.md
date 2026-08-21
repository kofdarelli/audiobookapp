# Third-Party Notices

Audiobooks includes or depends on open-source software. Each component remains
under its own license. The project license does not replace those licenses.

## Components that require particular attention

- **youtubedl-android 0.18.1** (`library`, `common`, and `ffmpeg`), by
  yausername, JunkFood02, and contributors — GNU GPL v3. Source and build
  instructions and the exact 0.18.1 tag:
  https://github.com/yausername/youtubedl-android/releases/tag/0.18.1. The
  distributed Maven coordinates are recorded in `gradle/libs.versions.toml`.
- **yt-dlp**, bundled and updateable by youtubedl-android — The Unlicense, with
  separately licensed bundled components. Source and notices:
  https://github.com/yt-dlp/yt-dlp. The installed version can change after an
  in-app update.
- **FFmpeg**, bundled by youtubedl-android — primarily LGPL v2.1-or-later, with
  the effective license depending on enabled build options. The distributing
  youtubedl-android artifact declares GNU GPL v3. Upstream source and licensing:
  https://github.com/FFmpeg/FFmpeg.
- **Python**, bundled by youtubedl-android — Python Software Foundation License.
  Source and license: https://www.python.org/downloads/source/ and
  https://docs.python.org/3/license.html.
- **QuickJS**, bundled by youtubedl-android — MIT License. Source and license:
  https://github.com/bellard/quickjs.

## Other direct dependencies

AndroidX, Jetpack Compose, Media3, Room, WorkManager, Navigation, Jackson,
Apache Commons IO, and Apache Commons Compress are licensed under Apache License
2.0. Kotlin and kotlinx.coroutines are licensed under Apache License 2.0. Coil
is licensed under Apache License 2.0. Their precise versions and Maven
coordinates are in `gradle/libs.versions.toml`; transitive dependency
coordinates can be reproduced with:

```bash
./gradlew app:dependencies --configuration releaseRuntimeClasspath
```

## Corresponding source

The preferred form of this application's source code, build scripts, dependency
coordinates, and release tag are available in this repository. Source for the
bundled GPL-covered youtubedl-android and FFmpeg components, including their
build instructions, is available from the upstream links above. A source archive
for this release is attached beside the APK and is also generated automatically
by GitHub from the release tag.

No project or company named above is affiliated with or endorses Audiobooks.
