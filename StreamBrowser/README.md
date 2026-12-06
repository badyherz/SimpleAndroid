# StreamBrowser

A small browser that finds the video streams of a web page. Play them in the full screen player, cast them to a Chromecast, or share the link. Bookmarks with folders, a searchable history, and a player that continues where you stopped.

* Android 13 (API 33) or newer, phones and tablets
* Light and dark mode (follows the system, or choose in **Customize**)
* Search with [Brave Search](https://search.brave.com/) (other engines in **Settings**)
* Needs internet access (it is a browser) and starts a notification-only service while it sends a video to a Cast device

Part of [SimpleAndroid](https://github.com/badyherz/SimpleAndroid).

Based on [StreamBrowser by nhcodes](https://github.com/nhcodes/StreamBrowser). This version has a new design and new features.

## Download

Signed APK files are on the [releases page of this app](https://github.com/badyherz/SimpleAndroid/releases?q=StreamBrowser). Open the newest release, download the `.apk` file under **Assets** on your phone and open it. Android asks once to allow installing apps from your browser or file manager.

## Using the app

* **Address bar:** type an address or search words. The **home** button next to the back button opens the search page. **Back**: tap = previous page, press and hold = list of recent pages. The refresh icon in the address bar reloads the page.
* **Menus** close when you tap their button again, the streams button, or the area above them.
* **Streams button** (middle of the bottom bar): lists the streams found on the page. Tap one to watch it in the small player (also with preview frames while seeking), then choose *Play* (full screen), *Cast*, *Share* or another quality. Tap the button again to close the sheet; tap it once more to continue with the same stream, as long as you stay on the page. The back arrow of the small player returns to the list.
* **Bookmarks:** the **+** button saves the current page into the open folder. The folder button creates a folder. Press and hold a bookmark and drag it onto a folder to move it there, onto the "back" row at the top of an open folder to move it out, or between other bookmarks to reorder. The three-dot button edits or deletes.
* **History:** every stream you play. Search by title or address. The history also keeps the playback positions; **Clear history** asks before it deletes everything.
* **Player:** pinch out = fill the screen (a little is cut off), keep pinching = zoom and drag to look around. Pinch in = back to filling the screen, pinch in again = normal view. Drag the seek bar to see preview frames. The gear opens the player settings inside the player (speed, quality, audio, subtitles, background); the system bars only appear when you swipe in from the screen edge.
* **Customize:** theme, player background (black, OLED black, blurred, color), skip interval, control timeout, preview frames, subtitle size.
* **Settings:** desktop mode, search engine, ad blocking (with your own block lists), redirect blocking (messages are off by default), resume playback, retry through the proxy when casting fails, clear cookies.

## Your data

Bookmarks, folders, history and settings are stored in the app's private storage and are included in Android's backup. Uninstalling the app deletes them.

## Build
You need [Android Studio](https://developer.android.com/studio) (current stable version) and [Git](https://git-scm.com/).

1. Get the sources:

   ```
   git clone https://github.com/badyherz/SimpleAndroid.git
   ```
# Gradle setup

The Gradle files that belong to the Android Studio version you use (wrapper, version catalog, root build files) are not part of this folder: they change with every Android Studio release. Take them from a new empty project, as described in `PORTING_GUIDE.md`.

1. In Android Studio create a throwaway project: **Empty Views Activity** (or *Empty Activity*), language **Java**, package `com.simpleandroid.streambrowser`, minimum SDK **API 33**.
2. Copy these files and folders from the throwaway project into `StreamBrowser/` next to `app/`:
   `gradle/` (with `libs.versions.toml` and the wrapper), `gradlew`, `gradlew.bat`, `gradle.properties`, `settings.gradle.kts`, `build.gradle.kts`.
3. In `settings.gradle.kts` set `rootProject.name = "StreamBrowser"`.
4. Replace the **whole** `app/src` folder of the throwaway project with `StreamBrowser/app/src` of this repository, and use `app/build.gradle.kts` and `app/proguard-rules.pro` from here. Compare `compileSdk` / `targetSdk` with the values Android Studio generated and use the generated values if they differ.
5. If a library version cannot be resolved, use the newest one that Android Studio suggests. The version that matters most is `play-services-cast-framework` (see the comment in `app/build.gradle.kts`).
6. **Sync Project**, then run the tests (`./gradlew testDebugUnitTest`) and start the app.

The app is plain Java with XML layouts. The wizard's version catalog may contain Kotlin or Compose entries; they are not used and can stay.

## License

The source code of this version is licensed under the [Apache License 2.0](LICENSE). [NOTICE](NOTICE) lists the
components that come with their own license. This is a modified version of
[StreamBrowser by nhcodes](https://github.com/nhcodes/StreamBrowser).

Casting uses Google's proprietary Cast SDK, which is not open source and needs Google Play services. It is optional: on a
phone without Google Play services the app works as usual and the cast button is not shown. The Cast SDK also reports
usage events to Google. Security problems: see [SECURITY.md](SECURITY.md).