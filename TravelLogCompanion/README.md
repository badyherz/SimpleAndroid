# TravelLog Companion

An Android app to rate the places you have visited: seven ratings from 0 to 10, a verdict (Good, OK or Bad), pictures, a short review and a quote for each place, plus a wishlist, rankings and statistics. It is the Android version of the desktop program *SP_TravelLog_Companion*.

* Android 13 (API 33) or newer, phones and tablets
* Light and dark mode (follows the system)
* Works completely offline. The app asks for no permissions and has no internet access.
* Starts in the language of the system if it is available (English and German are included), otherwise in English. The language can be changed in the settings, and more languages can be added (see below).

Part of [SimpleAndroid](https://github.com/badyherz/SimpleAndroid).

## Download

Signed APK files are on the [releases page of this app](https://github.com/badyherz/SimpleAndroid/releases?q=TravelLog+Companion). Open the newest release, download the `.apk` file under **Assets** on your phone and open it. Android asks once to allow installing apps from your browser or file manager.

## Overview layout

**Settings > Display** sets how many cards the overview shows per row (1, 2 or 3; the default is 1). The short review is always shown completely on every card.

## Your data, exports and backups

Entries, pictures and flag icons are stored in the app's private storage. Uninstalling the app deletes them. There are two ways to keep a copy, and they are meant for different things:

* **Settings > Backup** protects your *data* (entries, wishlist and rankings) but not the pictures or flag icons. Choose a folder outside the app, for example a new folder inside *Documents*, or a folder that a sync app such as Nextcloud or Syncthing uploads. The app saves a ZIP file there whenever you leave it and the data has changed, and keeps the newest 14. To restore, use **Settings > Import Data...** and choose one of the files.
* **Settings > Export Data...** makes a complete ZIP archive with the data, the pictures and the flag icons (or without the pictures). **Export Images Only...** exports just the pictures. These archives use the same format as the desktop program, so you can move your travel log between the desktop program and the phone in both directions with **Import Data...** (merge or replace) and **Import Images...**.

Android's own automatic backup (Google account) only keeps the small data files, never pictures, so it stays small. Moving to a new phone with the system's transfer tool keeps everything.

## Flag icons

Flag pictures are not included. To show flags instead of the country code, open **Settings > Import Flag Icons...** and choose picture files named after the two-letter country code (`DE.png`, `jp.jpg`, ...). The picture must be PNG, JPG or WebP with an aspect ratio of 3:2. The icons are stored in the app. **Flag Icon Requirements** in the same section repeats these rules. Exported data archives contain the flag icons, so they come along to the desktop program and back.

## Languages

The app follows the language of the system. To choose a language yourself, use **Settings > Language**. Languages are stored in a text file in the same format as the `languages.json` of the desktop program:

1. **Export Language File...** saves all languages as a file.
2. Copy the `English` block, rename it to the new language (the name should be what the language is called in that language, for example `Français`, so the app can pick it when the system uses it) and translate the texts. Keep the `{placeholders}` as they are.
3. **Import Language File...** adds the language. Texts that are missing or broken are shown in English. Importing a file with an existing language name updates that language.

The file may also contain the keys that start with `app.`. They are texts that only exist in the Android app; a desktop `languages.json` without them works as well (English is used for the missing ones). The bundled texts are in `app/src/main/assets/languages.json` (identical to the desktop file) and `languages_android.json`.

## Build it yourself

You need [Android Studio](https://developer.android.com/studio) (current stable version) and [Git](https://git-scm.com/).

1. Get the sources:

   ```
   git clone https://github.com/badyherz/SimpleAndroid.git
   ```

2. In Android Studio choose **File > Open** and select the folder `SimpleAndroid/TravelLog_Companion` (the one that contains `settings.gradle.kts`). Trust the project and wait until the Gradle sync has finished. If Android Studio offers to install missing SDK components, accept.
3. Start the app with the green triangle, on an emulator (**Tools > Device Manager**) or on a phone with USB debugging or Wireless debugging turned on.

To get an APK file:

* **Build > Build Bundle(s) / APK(s) > Build APK(s)**, or on the command line `./gradlew assembleDebug` (`gradlew.bat assembleDebug` on Windows). The file is created in `app/build/outputs/apk/debug/`.
* A debug APK is signed with a debug key. Releases are signed with the maintainer's key, so a self-built APK cannot be installed over a downloaded release (uninstall one before installing the other; export your data first).

The unit tests of the data layer run with `./gradlew test`.

## License

Free software under the GNU General Public License v3.0. See [LICENSE](../LICENSE) - GPL-3.0-only.
