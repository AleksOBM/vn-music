# VN Music

<img alt="app_icon.png" height="100" src="composeApp/src/jvmMain/composeResources/drawable/app_icon.png" width="100"/>

VN Music is a desktop audio player built with Kotlin and Compose Multiplatform. It plays local
MP3, FLAC, OGG, and WAV files, organizes tracks into playlists, and supports Internet radio.
Add files, folders, or radio stream URLs by dragging them into the app. Multiple radio stream URLs
can be added at once from multiline text or from `.txt`, `.url`, `.m3u`, `.m3u8`, and `.pls` files.
Drop media on the tabs area to create a playlist, or on the track list to add it to the active
playlist. If a track is already in the playlist, VN Music selects it and scrolls it into view.
When a stream cannot be played, VN Music shows a clear playback error instead of crashing.
The tray icon uses the supplied PNG artwork without adding an extra border and trims only excess
transparent padding so it remains visible at tray size.
Tabs can be reordered by dragging them left or right with the left mouse button.
Tabs use the standard Compose `PointerIcon.Hand` cursor.

## Acknowledgements

Audio playback is powered by
[`io.github.kdroidfilter:composemediaplayer-audio`](https://github.com/kdroidFilter/composeMp3Player).

## Screenshots

| Light theme | Dark theme |
|---|---|
| <img alt="VN Music in light theme" height="400" src=".img/screen-light.png"/> | <img alt="VN Music in dark theme" height="400" src=".img/screen-dark.png"/> |

## Get the app

Check release-page: https://github.com/AleksOBM/vn-music/releases/tag/v1.0.0-alpha

It even works on windows 8.

Download a ready-made JAR from the project's **Releases** page when a release is available. If no
release is published yet, build the JAR from the source code using the instructions below. JAR
files are build artifacts and are not stored in the source tree.

The JAR does not include Java. The current build requires Java 21 or newer; Java 8 cannot run it.
Check the Java version with:

```shell
java -version
```

## Build and run from source

Install a compatible JDK, then run these commands from the project root.

### Run the app directly

Linux and macOS:

```shell
./gradlew :composeApp:run
```

Windows:

```powershell
.\gradlew.bat :composeApp:run
```

This is the easiest option for development. Gradle builds the app and runs it on the current
machine.

### Build a self-contained (Uber) JAR

Linux and macOS:

```shell
./gradlew :composeApp:packageUberJarForCurrentOS
```

Windows:

```powershell
.\gradlew.bat :composeApp:packageUberJarForCurrentOS
```

The JAR is written to `composeApp/build/compose/jars/`. Its name includes the target OS and
architecture, for example `io.github.aleksobm.vnmusic-linux-x64-1.0.0.jar`. Run it with:

```shell
java -jar composeApp/build/compose/jars/<jar-file>.jar
```

Build on the target operating system to get the matching artifact. The `packageUberJarForCurrentOS`
task targets the OS where it runs; a JAR built on Linux is not a Windows installer.

### Build a native installer

Native installers bundle a Java runtime and are specific to the target operating system. Build them
on that OS:

| Target | Command |
|---|---|
| Linux (`.deb`) | `./gradlew :composeApp:packageDeb` |
| Windows (`.msi`) | `.\gradlew.bat :composeApp:packageMsi` |
| macOS (`.dmg`) | `./gradlew :composeApp:packageDmg` |

The installer is written under `composeApp/build/compose/binaries/`. Installer packaging and
running it have not been verified on every operating system.

## License

This project is distributed under the MIT License. See [LICENSE.md](LICENSE.md).
