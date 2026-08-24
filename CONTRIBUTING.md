# Contributing

Contributions are welcome when they preserve legal-use guidance, offline-first behavior, and reliable playback state.

## Build

```bash
./gradlew assembleDebug
```

JDK 17 and an Android SDK capable of compiling API 35 are required.

## Pull requests

- Open an issue before broad playback, download, or database changes.
- Keep network and file operations off the main thread.
- Preserve background playback and progress persistence across process and activity changes.
- Include Android screenshots or a short recording for interface changes.
- Never commit APK signing credentials, keystores, downloaded media, or copyrighted test content.
- Ensure new dependencies are compatible with GPL-3.0-only licensing and update `THIRD_PARTY_NOTICES.md`.
