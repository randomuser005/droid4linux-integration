# droid4linux Integration

An Android companion for [droid4linux](https://github.com/randomuser005/droid4linux). It adds **Linux folders** to Android Files and the system document picker. It also has a launcher screen that reports the number of connected folders.

**Built for Bliss OS 16.9.7 on x86-64. Other builds may not work.** The player needs the matching file bridge and APK from droid4linux 0.3.1 or later. The first compatible player is currently a local test build.

## Use it

1. With Android shut down, open the instance editor in the Linux manager. Under **Sharing**, add one or more folders.
2. Leave each folder on **Read only** or choose **Full access** for a dedicated writable folder. Full access lets Android create, modify, rename and delete the original Linux files. Back up important files before sharing.
3. Start the instance. Wait for Android and the Integration installation button in the sidebar. Click it once. It disappears after the package is detected. A Live session discards installed apps on shutdown.
4. Open **Files → Linux folders** on Android. Apps using the Android Storage Access Framework can open documents through the picker. The app also offers **Browse folders**. Some versions of Files open Recents first. Choose Linux folders from the navigation drawer.

The player exposes only the folders configured for that instance. The app uses a local Android socket and the player's ADB transport. It requests no network or broad storage permission. Files remain on Linux. Copies exported to Android Downloads are independent and persist after sharing stops. A paused or disconnected player cannot serve files.

## Compatibility and limits

The player verifies the installed package's SHA-256 digest against the APK embedded in the player. Install the matching APK. When testing a custom build, copy the signed APK to the player's guest directory and rebuild the player too. The provider runs for Android user 0. The host excludes symbolic links, limits a directory listing to 4,096 entries and rejects deletion of shared roots. Only empty directories can be deleted. Available operations also depend on the Android client and the Linux user's permissions. Use trusted guest images and applications.

## Build

Use JDK 21, Android SDK Platform 34 and Android SDK Build Tools 34. Set ANDROID_HOME, KEYSTORE (a private signing keystore path) and STORE_PASS (its password). Keep credentials outside the project. The key and keystore must use the same password. Set R8_JAR to a standalone R8 jar if needed. The tested build used D8 from R8 8.7.18.

```sh
bash build.sh
cd dist
sha256sum -c SHA256SUMS
```

The script compiles Java and resources, aligns the APK, signs it with apksigner and verifies it. The [release](https://github.com/randomuser005/droid4linux-integration/releases/latest) includes the signed APK and its checksum.

## Verification

On Bliss OS 16.9.7 FOSS, open two test shares in Files, one read-only and one writable. Verify that the provider rejects creation in the first. In the second, create a file, write some text, read it back, rename it and delete it. Verify the changes directly on the host. Stop the VM and revoke the writable permission before restarting.
