# Build and run

VN Music requires Java 21 or newer. Check the installed version with:

```shell
java -version
```

Run these commands from the project root.

## Run the app directly

Linux and macOS:

```shell
./gradlew :composeApp:run
```

Windows:

```powershell
.\gradlew.bat :composeApp:run
```

Gradle builds the app and runs it on the current machine.

## Build a self-contained JAR

Linux and macOS:

```shell
./gradlew :composeApp:packageUberJarForCurrentOS
```

Windows:

```powershell
.\gradlew.bat :composeApp:packageUberJarForCurrentOS
```

The JAR is written to `composeApp/build/compose/jars/`. Run it with:

```shell
java -jar composeApp/build/compose/jars/<jar-file>.jar
```

Build on the target operating system to get the matching artifact. A JAR built on Linux is not a
Windows installer.

## Build a native installer

Native installers bundle a Java runtime and are specific to the target operating system:

| Target | Command |
|---|---|
| Linux (`.deb`) | `./gradlew :composeApp:packageDeb` |
| Windows (`.msi`) | `.\gradlew.bat :composeApp:packageMsi` |
| macOS (`.dmg`) | `./gradlew :composeApp:packageDmg` |

Installers are written under `composeApp/build/compose/binaries/`. Packaging and running them have
not been verified on every operating system.
