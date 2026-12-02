# HideSide

A personal Android app that hides parts of the **Instagram** app:

- Home feed posts (Stories stay visible)
- Reels tab
- Explore grid (search still works)
- Reels opened from DMs, links and profiles

Each one has its own switch in the app.

## How it works
Android won't let one app change another app's code. Instead, HideSide runs an **Accessibility Service**. It reads Instagram's on-screen view tree, works out which screen you're on (`ScreenDetector.kt`), and draws an opaque panel over the distracting part (`OverlayController.kt`). It reads nothing from other apps and sends nothing over the network.

## Build and install
Use Android Studio, or a terminal from the project folder with JDK 17+:

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r app\build\outputs\apk\debug\app-debug.apk
```

Then, on the phone:
1. Open **HideSide** and tap **Open Accessibility settings**. Find HideSide and turn it on.
2. On **Android 13+**, HideSide may show up greyed out as a "Restricted setting". If it does, go to **App info → ⋮ → Allow restricted settings** and try step 1 again.

## When Instagram updates and something stops being hidden
Instagram's internal view IDs aren't documented and they can change. A debug build logs every new Instagram screen:

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" logcat -s HideSide HideSideDump
```

Open the screen that isn't hidden, look in the dump for the IDs (for example `feed_tab [SELECTED]`, `reels_tray_container`, `clips_viewer_view_pager`), and update the ID sets at the top of `ScreenDetector.kt`. Add a test for it in `ScreenDetectorTest.kt`.

Google Play doesn't allow this kind of Accessibility use, so the app is meant to be sideloaded for personal use.
