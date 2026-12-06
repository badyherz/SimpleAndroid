# Only used when isMinifyEnabled = true (see app/build.gradle.kts).

# Created by the Cast framework from the name in the manifest
-keep class com.simpleandroid.streambrowser.screens.cast.CastOptionsProvider { *; }

# Sheet pages are created from their class (SheetManager) and by the fragment manager after a restore
-keep class * extends com.simpleandroid.streambrowser.screens.sheet.SheetFragment { <init>(); }
-keep class com.simpleandroid.streambrowser.screens.browser.BrowserFragment { <init>(); }
-keep class com.simpleandroid.streambrowser.screens.cast.CastMiniControllerFragment { <init>(); }

# Custom views used in layouts
-keep class com.simpleandroid.streambrowser.screens.browser.Browser { <init>(...); }
-keep class com.simpleandroid.streambrowser.screens.player.PlayerGestureLayout { <init>(...); }
