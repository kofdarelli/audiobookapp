# Privacy Policy

Effective date: August 22, 2026

Audiobooks is an open-source Android application. This policy describes the
behavior of the version distributed from this repository's GitHub Releases.

## Data handled by the app

The app stores your library, source URLs, media metadata, downloaded audio,
playback position, playback speed, and update-check time locally on your device.
It does not include advertising, analytics, tracking SDKs, user accounts, or a
server operated by the app developer.

When you submit a URL, the app connects directly to that source and related
media hosts to retrieve metadata and audio. Those third parties receive ordinary
network information such as your IP address and request details and process it
under their own privacy policies. Cover art is also loaded directly from the URL
provided by the source. At most once per day, the app may contact GitHub to check
for a current yt-dlp component; a failed download may trigger another check.

Android may back up eligible local app data to the backup service configured on
your device because application backup is enabled. That backup is controlled by
your Android and Google account settings, not by the app developer.

## Permissions

- Internet: retrieve metadata, media, cover art, and yt-dlp updates.
- Notifications and foreground services: show download and playback controls
  and continue those operations in the background.
- Wake lock: keep playback functioning while the screen is off.

The app does not request access to your contacts, location, microphone, camera,
or shared photo and media library. Downloaded audio is stored in the app's
private external-files directory.

## Retention and deletion

Local library data remains until you delete an audiobook, clear the app's data,
or uninstall the app. Deleting an audiobook removes its database entry and its
downloaded audio file. Backup copies, if enabled at the operating-system level,
follow the retention rules of your configured backup provider.

## Children and changes

The app is not directed to children and the developer does not knowingly collect
personal information from children. Material changes to this policy will be
published in this repository with a new effective date.

## Contact

For privacy questions, open an issue at
https://github.com/kofdarelli/audiobookapp/issues.
