<p align="center">
  <img src="docs/logo.png" width="120" alt="SlayTube logo" />
</p>

<h1 align="center">SlayTube</h1>

<p align="center">
  Download videos and music from YouTube on Android.<br/>
  Up to 8K, MP3 and FLAC, ad-free player, music library and widgets.
</p>

<p align="center">
  <a href="https://github.com/slayter025/SlayTube/releases/latest"><b>⬇ Download the latest version</b></a>
  &nbsp;•&nbsp;
  <a href="INSTALL_PL.md">Instrukcja po polsku</a>
</p>

---

## Features

- **Videos up to 8K** in MP4 or MKV, with subtitles, chapters and metadata
- **Music** in MP3, M4A, OPUS, FLAC and WAV with album covers
- **Whole playlists and channels** in one tap
- **Cut a fragment** with a live preview before downloading
- **Built-in YouTube browser** without ads, plus sharing straight from the YouTube app
- **Player** with background playback, picture-in-picture, queue, shuffle, repeat and sleep timer
- **Music library** with artists, albums and your own playlists
- **Favorite channels** without a Google account: new videos in one place, optional auto-download (e.g. as MP3)
- **Scheduled downloads**: at night, only on Wi-Fi, only while charging
- **Set as ringtone, alarm or notification sound**
- **7 home screen widgets**: mini player, quick download, progress, recent downloads, favorites, stats
- **Dark and light theme**, bottom bar or side menu
- **Languages**: English, Polish, Spanish
- **Automatic updates** of the app (from GitHub) and of the download engine

## Installation

1. Open the [latest release](https://github.com/slayter025/SlayTube/releases/latest).
2. Download the APK for your phone:
   - `app-arm64-v8a-release.apk`: almost every phone from the last ~8 years (**pick this one if unsure**)
   - `app-armeabi-v7a-release.apk`: very old 32-bit phones
   - `app-x86_64-release.apk`: emulators and Chromebooks
3. Open the file and allow installing apps from your browser or file manager when Android asks.
4. If Google Play Protect shows a warning, tap **More details → Install anyway**. It appears for every app installed outside Google Play.

Requires **Android 10** or newer. The app is large (~100 MB) because the whole download engine and media module run locally on the phone.

Next versions are installed from inside the app: **Settings → Check for app updates**.

## Privacy

SlayTube does not collect any data. No accounts, no analytics, no trackers. The app connects only to YouTube and to GitHub (to check for updates). Bug reports are sent only when you choose to, by your own email app.

## Reporting bugs

In the app: **Settings → Report a problem**, or the bug icon on a failed download. You can also [open an issue](https://github.com/slayter025/SlayTube/issues).

## Building from source

1. Install [Android Studio](https://developer.android.com/studio) (recent version, JDK 17+).
2. Clone the repository and open the project folder.
3. Run the `app` configuration, or build from the command line:
   ```
   ./gradlew assembleDebug
   ```

## Disclaimer

SlayTube is not affiliated with YouTube or Google. Download only content you have the right to, for example your own videos or materials allowed by their authors. You are responsible for respecting copyright and the terms of service of the sites you use.

## License

SlayTube is free software licensed under the [GNU General Public License v3.0](LICENSE).

Built on [yt-dlp](https://github.com/yt-dlp/yt-dlp), [youtubedl-android](https://github.com/yausername/youtubedl-android), [FFmpeg](https://ffmpeg.org), Python, QuickJS, Jetpack Compose and Media3. Full list in the app: **Settings → Open source licenses**.

## Support

SlayTube is free and has no ads. If you like it, you can [buy me a coffee](https://buycoffee.to/slayter) ☕

Made by **Slayter** • [Slayter City TV on YouTube](https://www.youtube.com/@SlayterCityTV)
