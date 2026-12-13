# L's Music

[简体中文](README.md)

[![Android CI](https://github.com/bibibivlin/LsMusic/actions/workflows/android-ci.yml/badge.svg)](https://github.com/bibibivlin/LsMusic/actions/workflows/android-ci.yml)
[![GitHub Release](https://img.shields.io/github/v/release/bibibivlin/LsMusic)](https://github.com/bibibivlin/LsMusic/releases/latest)
[![MIT License](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)
![Android 12+](https://img.shields.io/badge/Android-12%2B-3DDC84?logo=android&logoColor=white)

L's Music is an Android DLNA / UPnP music controller. Browse music libraries on your home network and play music directly on DLNA players, or use this device as the player.

## Features

- Automatically discovers media servers and players on the local network.
- Browse, search, and sort folders, albums, and playlists.
- Search from your current position in a long list, and return to it when you clear the search.
- Restore the previous search, layout, and browse position when returning to the library.
- Play music on a remote DLNA device or on this device.
- Manage the playback queue with shuffle, repeat, track changes, and seeking.
- Supports Android notifications, the lock screen, and Bluetooth media controls; tap the playback notification to open Now playing.
- Optional online lyrics with line-by-line, word-by-word, and bilingual display.
- Optional ListenBrainz reporting, with offline listens retained and retried when the network returns.
- Supports phones, tablets, and foldables, plus dynamic colors and preset themes.
- Back up and transfer settings, the playback queue, and pending listens in one file, with optional inclusion of the ListenBrainz API token.

## Download and installation

1. Open [GitHub Releases](https://github.com/bibibivlin/LsMusic/releases).
2. Download an APK such as `LsMusic-vX.Y.Z.apk`.
3. Follow Android's prompt to allow installation from the current unknown-source app, then finish the installation.

Android 12 or later is required. The `SHA256SUMS.txt` file in a release can be used to verify the download.

## Getting started

1. Connect your phone, media server, and DLNA player to the same Wi-Fi network.
2. Open L's Music and grant the required local-network and notification permissions.
3. In Settings, scan for and select a music library and a player.
4. Browse the library and tap a song, album, or playlist to start playback.

After adding or removing music on the server, select **Scan devices and refresh this folder** in Settings. The previous list remains available if the refresh fails.

If no remote player is available, choose this device as the player.

The Settings home page keeps the complete media-library and player selection area. Appearance, Playback, Lyrics, and Network open as separate pages with slide and fade transitions. About & data provides backup and import, the app version, project home page, privacy information, and open-source notices. Predictive back gestures animate the current page as you swipe.

Double-tap an album cover on its detail page to view it full-screen against a black background. The status and navigation bars are hidden; tap the image or use Back to close it.

Pressing an album gently shrinks the whole card, including its cover and information. Releasing it expands the cover into the detail page with a slight bounce as it settles, while album information, playback buttons, and tracks appear. Returning brings the cover back to its card and restores your browsing position. Both grid and list layouts are supported; dragging to scroll cancels the tap, and animations follow the system animation duration setting.

As you scroll the library, album tracks, queue, or settings, content extends behind the status bar. Blur and a theme-colored overlay fade down from the top edge to help keep the icons readable. Returning to the top restores the original spacing.

On sufficiently wide screens, album details show the cover and information beside the track list, with playback and queue buttons at the bottom right.

## Playback settings

Settings > Playback provides the same controls for local and DLNA playback:

- **Add to queue instead of interrupting playback** is off by default. When enabled, tapping a library song, Play all, or Shuffle play adds the selected tracks to the end of the queue without interrupting the current song. It does not apply while paused or stopped.
- **Mini player** is on by default. Pressing it gently shrinks the whole player; releasing it opens Now playing with a continuous cover transition, smoothly changing corners and a slight settling bounce. When you open Now playing from the mini player, the back button or gesture returns you to the previous page. Bottom navigation uses the same cover transition when the mini player is visible. Turn it off to hide the mini player on other pages; playback controls remain available through bottom navigation.
- **Clear the current queue when starting playback** is on by default. Turn it off to append library selections and immediately play the first newly added track. The enqueue-only option above takes priority when it applies.
- **Volume control** is off by default. Turn it on to adjust the selected DLNA player with the phone’s volume buttons while the app is open. The overlay near the bottom shows the player name and offers minus and plus buttons. It shows the target volume while you adjust it and checks the player’s volume once you stop. Remote players need to support DLNA volume control. When this device is selected, Android shows its system volume panel.

The queue allows duplicate songs as separate entries. Tapping an entry in the queue always plays that occurrence. Pause/resume, previous/next, and system media controls are unaffected by the library playback preferences.

Local playback and the sleep timer continue in the background and while the screen is locked. Removing the app from Recents stops local playback and cancels the timer. For remote playback, this closes the controls on your phone, but the speaker may keep playing. To stop the speaker too, stop playback in the app first or choose Exit.

The same page includes a **sleep timer** with 15, 30, 45, 60, and 90 minute presets and custom durations from 1 to 180 minutes. You can view the remaining time, restart the timer, or cancel it. The app remembers your last duration and mode, but you must start each timer explicitly. On first use, grant Alarms & reminders access in Android settings before the countdown starts. Pausing, changing tracks or players, running in the background, and locking the screen do not reset the countdown.

By default, the timer pauses playback at the deadline and preserves your position. Enable **Finish the song playing when the timer expires** to stop after the song playing at the deadline ends, even when repeat is enabled. Pausing or stopping while waiting completes the timer; manually changing tracks or players cancels the wait. After the timer stops a finished track, playing again starts that track from the beginning. An active timer does not resume after exiting the app, process termination, or a device restart. If a DLNA device rejects Pause, the app tries Stop and keeps the queue. A disconnected device or an unconfirmed result is reported as a failure.

### Cast audio from other apps

1. Open **Settings > Playback** and enable **Cast system audio**.
2. On the main Settings page, select **System audio** under **Music from** and a DLNA player on the same LAN under **Play to**. Selecting this source stops the current song and keeps your queue.
3. Tap **Start casting**, grant recording permission and approve Android’s sharing prompt, then play a song, video, or game in another app. Android asks you to approve each new session.
4. Tap **Stop casting** in the app or the casting notification to finish. Selecting a media server or playing a queued track also ends the cast.

To hear only the receiver, enable **Mute phone while casting** in **Settings > Playback**. It defaults to off and can also be changed during a cast. Ending the cast restores the phone’s media volume. Android excludes calls, notifications and apps that block playback capture.

**Low latency mode** is on by default. Compatible players use a 256 kbps AAC live stream and start near the current audio. Delay varies with the network and player.

For lossless audio, stop casting, turn off **Low latency mode**, and start a new cast. Players use a supported LPCM or WAV format. Some players use a WAV stream lasting up to three hours.

## Exiting the app

Tap Exit at the bottom of the Settings home page. The app stops local playback and playback on the currently controlled DLNA device, then removes its media notification and system media-control connection. If the remote device disconnects, the app warns that it could not confirm the stop before exiting.

When ListenBrainz is enabled with a valid token, exiting clears the app's now-playing state and saves playback that meets the upload threshold as a permanent listen. The app waits up to five seconds for an upload attempt; failed listens are retained and retried later. If saving to local storage fails, playback still stops and the page remains available so you can retry saving before exiting.

## Online lyrics

Online lyrics are off by default. Enable them in Settings > Lyrics, then tap the album artwork on the Now playing page.

The app checks NetEase Cloud Music and QQ Music in the order configured by the user. Options include bilingual display, source labels, font size, and visual effects. If no match is found or the network fails, you can retry later.

Lyrics use public third-party interfaces, so changes on those services may temporarily make lyrics unavailable.

## ListenBrainz

ListenBrainz reporting is off by default. Before using it:

1. Copy a user token from your ListenBrainz account settings.
2. Validate and save it in L's Music under Settings > Network.
3. Enable reporting and, if needed, adjust the minimum playback duration or percentage.

Only playback that meets the configured threshold becomes a permanent listen. Unuploaded listens are stored on the device when offline and can be retried or deleted under Settings > Network > Pending uploads. Tokens are never included in project code, logs, or Android system backups; you can explicitly choose whether to include them in a manual export.

Before changing tokens, stop reported playback and upload or remove pending listens. If the old token has expired, you can clear it first. When saving a new token, confirm that pending listens belong to the validated account. Importing pending listens also requires account confirmation if a token is already saved or you choose to import one.

## Backup and transfer

Under Settings > About & data, export a single `.lsmusic.json` file containing settings, remembered devices, per-server album sorting, the playback queue and repeat/shuffle modes, and pending ListenBrainz listens. Choose a local or available cloud location in the system file picker. Audio files and lyrics and artwork caches are not included.

The ListenBrainz API token is excluded from exports and imports by default, while other ListenBrainz settings are retained. If you choose to include the token, anyone with the file can read and use it: the backup is not encrypted. Store and transfer it privately.

To restore, choose Import data and review the file before confirming the replacement of current settings, device selections, the queue, and pending listens. Qualifying playback stopped by the import is retained as a pending listen. If you do not import a token, the destination's existing token is kept; an imported token must first pass online validation. Stop reported playback and resolve any unsaved or import-preserved listens before replacing the token with a different one, to avoid sending them to another account.

Playback remains stopped after import. Restart any sleep timer and grant system permissions on the destination device; remembered DLNA devices must be available on its current network. Pending listens may upload automatically when reporting is enabled and a token is saved. Avoid uploading the same records from the source device or repeatedly restoring the same backup, which can create duplicates. Files that cannot be read, exceed 32 MiB, or use an unsupported format are not imported.

## Limitations

- DLNA discovery depends on local-network multicast; guest networks, AP isolation, and some VPNs may prevent devices from discovering one another.
- Emulators usually cannot discover DLNA devices reliably; a physical device is recommended.
- Media metadata, album grouping, and artwork quality depend on the media server.
- Online lyrics do not read lyric files or lyrics embedded in audio files.
- Initial loading of a large library or high-resolution artwork depends on the server and Wi-Fi conditions.

## Privacy

L's Music contains no ads, profiling, or telemetry SDK. Online lyrics and ListenBrainz are opt-in. See the [privacy notice](PRIVACY.md) for details.

## Development

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Without release-signing environment variables, the local release APK is unsigned by default. Validate DLNA behavior and optimized release builds on a physical device and a non-isolated Wi-Fi network.

Run playback and timer device tests in a separate app to keep existing accounts and listening history untouched: `./gradlew -I gradle/playback-qa.init.gradle :app:connectedDebugAndroidTest`. Set `ANDROID_SERIAL` first if multiple devices are connected. Afterwards, run `:app:assembleDebug` again to produce an APK with the normal application ID.

## Project information

- [MIT License](LICENSE)
- [Contributing](CONTRIBUTING.md)
- [Security reports](SECURITY.md)
- [Changelog](CHANGELOG.md)
- [Third-party notices](THIRD_PARTY_NOTICES.md)
