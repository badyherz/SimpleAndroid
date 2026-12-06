plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.simpleandroid.streambrowser"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.simpleandroid.streambrowser"
        minSdk = 33
        targetSdk = 37
        versionCode = 1
        versionName = "1.0.0"
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    signingConfigs {
        create("release") {
            val keystorePath = System.getenv("KEYSTORE_PATH")
            if (keystorePath != null) {
                storeFile = file(keystorePath)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // Off on purpose: this app uses Room, Media3, the Cast framework, WebView and fragments that are
            // created by class name. Turn it on (and test every screen of the release build) only if you want a
            // smaller APK; app/proguard-rules.pro already contains the rules this app needs.
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (System.getenv("KEYSTORE_PATH") != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    lint {
        // Media3 marks most of its player classes as @UnstableApi. The classes that use them are annotated.
        disable += "UnsafeOptInUsageError"
    }
}

dependencies {
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("com.google.android.material:material:1.13.0")
    implementation("androidx.recyclerview:recyclerview:1.4.0")
    implementation("androidx.fragment:fragment:1.8.9")
    implementation("androidx.activity:activity:1.10.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel:2.9.2")
    implementation("androidx.lifecycle:lifecycle-livedata:2.9.2")

    // WebView: a script that runs in every frame of a page (used to pause the video of the page)
    implementation("androidx.webkit:webkit:1.14.0")

    // Bookmarks, folders and history (Java: annotation processor)
    implementation("androidx.room:room-runtime:2.7.2")
    annotationProcessor("androidx.room:room-compiler:2.7.2")

    // Player
    implementation("androidx.media3:media3-exoplayer:1.8.0")
    implementation("androidx.media3:media3-exoplayer-hls:1.8.0")
    implementation("androidx.media3:media3-exoplayer-dash:1.8.0")
    implementation("androidx.media3:media3-ui:1.8.0")

    // Google Cast. The original app pinned 21.2.0 because 21.3.0 had session problems; if casting misbehaves
    // with this version, try 21.2.0 again.
    implementation("com.google.android.gms:play-services-cast-framework:22.1.0")

    testImplementation("junit:junit:4.13.2")
}
