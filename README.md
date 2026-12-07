# Just Lift

An Android workout tracker built with Kotlin and Jetpack Compose.

## Requirements

- JDK 17. The JDK bundled with Android Studio works:
  `export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"`
- Android SDK with platform 34. Android Studio writes its location to `local.properties` (`sdk.dir=...`) the first time you open the project.
- `adb` (from the SDK's `platform-tools`) for installing on a phone.

## Building the APK

### Debug build

```sh
./gradlew assembleDebug
```

Output: `app/build/outputs/apk/debug/app-debug.apk`

### Release build

The release build is minified and signed with a private key. Create `keystore.properties` in the project root (it is gitignored, so never commit it):

```properties
storeFile=/absolute/path/to/release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

Then:

```sh
./gradlew assembleRelease
```

Output: `app/build/outputs/apk/release/app-release.apk`

If `keystore.properties` is missing, the release APK comes out unsigned and Android won't install it.

> **Keep the same signing key.** Android only installs an update over an existing app when both are signed with the same key. A build signed with a different key can't upgrade the existing app: it has to be uninstalled first, and uninstalling deletes all workout data. Back up the keystore and its passwords.

## Installing on a phone

Turn on Developer options and USB debugging (or Wireless debugging) on the phone, connect it, then:

```sh
adb devices
adb install -r app/build/outputs/apk/release/app-release.apk
```

`-r` replaces the installed app and keeps its data.

For wireless debugging, the phone and computer must be on the same Wi-Fi network. Turn off VPNs if `adb` can't find the device. To pair a phone for the first time, go to **Wireless debugging → Pair device with pairing code** and run `adb pair <ip>:<port> <code>`.

## Tests

```sh
./gradlew test                  # unit tests
./gradlew connectedAndroidTest  # UI tests (needs a connected device or emulator)
```
