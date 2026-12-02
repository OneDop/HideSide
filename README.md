<img width="300" height="300" alt="HideSide" src="https://github.com/user-attachments/assets/d7f16687-d110-4b7e-acaa-ffa741fd5f9b" />
<p align="center"></p>

# HideSide

**Use Instagram for messages and Stories without getting pulled into the feed.**

HideSide is a small Android app that covers the distracting parts of the Instagram app with a plain dark panel:

| Hidden | Still works |
|---|---|
| Home feed posts | Stories row |
| Reels tab | Messages (DMs) |
| Explore grid | Search (type to find someone) |
| Reels opened from DMs, links and profiles | Profiles, your own profile, posting |

You can turn each part on or off separately. While something is hidden, sound is muted, so videos playing underneath stay silent.

It's free, open source, and runs entirely on your phone. It has no internet permission, no accounts and no tracking.

> Not affiliated with, endorsed by, or connected to Instagram or Meta.

---

## How it works

Android doesn't let one app change another app's code, so HideSide can't remove anything from Instagram. Instead it uses Android's **Accessibility Service** API:

1. It reads the structure of Instagram's screen (tab bar, Stories row, Reels viewer and so on). It doesn't read any other app.
2. It works out which screen you're on ([`ScreenDetector.kt`](app/src/main/java/com/hideside/app/ScreenDetector.kt)).
3. It draws an opaque panel over the part to hide ([`OverlayController.kt`](app/src/main/java/com/hideside/app/OverlayController.kt)). The panel also blocks touches, so the hidden content can't be scrolled.
4. While the panel is showing, it mutes media sound ([`AudioMuter.kt`](app/src/main/java/com/hideside/app/AudioMuter.kt)) and restores it when the panel goes away. If media was already muted, it leaves it alone.

## Requirements

- Android 8.0 (API 26) or newer. Android 13+ is recommended because screen detection is more reliable there.
- The Instagram app (`com.instagram.android`)
- To build it: [Android Studio](https://developer.android.com/studio), or JDK 17+ and the Android SDK

Tested on a Samsung Galaxy A54 (Android 16) with Instagram 457.

## Download

Get the latest APK from the **[Releases page](https://github.com/OneDop/HideSide/releases/latest)**.

1. On your phone, open the release and download `HideSide-vX.Y.apk`.
2. Open the downloaded file. If Android asks, allow your browser or file manager to **install unknown apps**.
3. Follow [Set up on the phone](#set-up-on-the-phone) below.

There's no Play Store release, because Google Play doesn't allow this kind of Accessibility use.

> **Updating:** install the new APK over the old one. Your settings are kept. If you previously built HideSide yourself (debug build), uninstall that first, because it's signed with a different key.

## Build it yourself

### Option A: Android Studio
1. Clone the repo and open the folder in Android Studio.
2. Plug in your phone with [USB debugging](https://developer.android.com/studio/debug/dev-options) enabled.
3. Press **Run**.

### Option B: command line (Windows)
```powershell
git clone https://github.com/OneDop/HideSide.git
cd HideSide
.\gradlew.bat assembleDebug
adb install -r app\build\outputs\apk\debug\app-debug.apk
```
On macOS or Linux, use `./gradlew assembleDebug`.

If Gradle can't find the Android SDK, create a `local.properties` file in the project root:
```properties
sdk.dir=C\:\\Users\\YOU\\AppData\\Local\\Android\\Sdk
```

## Set up on the phone

1. Open **HideSide** and tap **Open Accessibility settings**.
2. Find **HideSide** (on Samsung it's under *Installed apps*) and turn it on.
3. **Android 13 and newer:** if HideSide is greyed out and says *Restricted setting*, go back to HideSide and tap **Open App info → ⋮ (top right) → Allow restricted settings**. Then repeat step 2.
4. Open Instagram.

The switches in the HideSide app take effect immediately:

- **HideSide on** turns everything on or off at once.
- **Home feed posts** covers everything below the Stories row.
- **Reels tab** covers the Reels tab.
- **Explore grid** covers the suggestion grid under the search bar.
- **Reels elsewhere** covers full-screen reels opened from DMs, links and profiles. The panel has a **Go back** button.
- **Mute while hidden** mutes media sound while a panel is showing.

The **Status** section at the top shows whether the accessibility service is running. Tap it to open Accessibility settings.

## Privacy

- HideSide only acts on Instagram's screen. It ignores other apps' content, except to notice when you leave Instagram.
- It stores only your switch settings, on the phone.
- It doesn't ask for the internet permission, so it can't send anything anywhere.
- **Debug builds** (what `assembleDebug` produces) log the structure of Instagram's screens to logcat to help with debugging (see below). That log can include short pieces of on-screen text such as usernames. It stays on your phone and is readable over USB debugging. The APKs on the Releases page are release builds and log nothing. To build one yourself, copy `keystore.properties.example` to `keystore.properties`, point it at your own signing key, and run `.\gradlew.bat assembleRelease`.

## Known limitations

- **Mute affects all media sound**, not only Instagram. Music from another app pauses or goes quiet while you're on a hidden Instagram screen.
- **Instagram updates can break detection.** Instagram's internal view names aren't public and sometimes change. See the next section.
- **Only English content descriptions are used as a fallback.** Detection mainly uses view IDs, which don't depend on language. If those change and your phone isn't in English, the fallback won't match.
- **Switching tabs:** the panel stays up for 0.6 s after you leave a hidden screen, so the feed doesn't flash through during Instagram's animations.

## When Instagram updates and something stops being hidden

1. Install a debug build and connect your phone over USB.
2. Run:
   ```powershell
   adb logcat -s HideSide HideSideDump
   ```
3. Open the Instagram screen that isn't hidden. `HideSide` lines show what was detected (`screen -> HOME_FEED`, `NONE`, …). `HideSideDump` lines show Instagram's view tree with IDs, for example `feed_tab … [SELECTED]`, `reels_tray_container`, `clips_viewer_view_pager`.
4. Update the ID sets at the top of [`ScreenDetector.kt`](app/src/main/java/com/hideside/app/ScreenDetector.kt), and add a case to [`ScreenDetectorTest.kt`](app/src/test/java/com/hideside/app/ScreenDetectorTest.kt).
5. Run the tests:
   ```powershell
   .\gradlew.bat testDebugUnitTest
   ```

Pull requests with updated IDs are welcome. Include your Instagram version, which is shown in *Settings → Apps → Instagram*.

## Project structure

```
app/src/main/java/com/hideside/app/
├── HideSideService.kt    Accessibility service: listens to Instagram, runs detection, shows/hides the panel
├── ScreenDetector.kt     Rules that decide what to cover (pure Kotlin, unit-tested)
├── NodeSnapshot.kt       Plain copy of the screen tree used by the detector
├── AndroidNodes.kt       Copies Android's AccessibilityNodeInfo into NodeSnapshot + debug dumper
├── OverlayController.kt  Draws the panel (TYPE_ACCESSIBILITY_OVERLAY, no "draw over apps" permission needed)
├── HideGrace.kt          Short delay before uncovering, to avoid flashes while switching tabs
├── AudioMuter.kt         Mutes/restores media sound while a panel is up
├── BlockPrefs.kt         Switch settings
└── MainActivity.kt       Settings screen
```

## Contributing

Issues and pull requests are welcome, especially for:
- updated view IDs after an Instagram update
- detection for other languages
- an option to blur the hidden area instead of covering it with a solid panel

## License

[MIT](LICENSE) © 2026 OneDop
