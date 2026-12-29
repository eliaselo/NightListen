plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.elajazz.nightlisten"
    buildToolsVersion = "36.1.0"
    ndkVersion = "28.2.13676358"
    compileSdk {
        version = release(37) { minorApiLevel = 0 }
    }
    defaultConfig {
        applicationId = "com.elajazz.nightlisten"
        minSdk = 26
        targetSdk = 36
        versionCode = 12
        versionName = "0.9.1"
        // One kind of phone at a time: -Pabi=armeabi-v7a for old 32-bit ones, x86_64 for emulators.
        ndk { abiFilters += setOf(providers.gradleProperty("abi").getOrElse("arm64-v8a")) }
    }
    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            // This is the APK people try. Debuggable apps are slow on simple phones.
            isDebuggable = false
            // Chat apps refuse big files, so unused code of the libraries is left out.
            isMinifyEnabled = true
            proguardFiles("keep.pro")
        }
    }
    buildFeatures { compose = true }
    testOptions { unitTests.isReturnDefaultValues = true }
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.31.6"
        }
    }
    compileOptions {
        // The YouTube library needs newer Java features than older phones have.
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging {
        // Keeps the download of the app small: the engine of the natural voices is big.
        jniLibs.useLegacyPackaging = true
        resources.excludes += setOf("META-INF/{AL2.0,LGPL2.1}", "META-INF/DEPENDENCIES", "org/bouncycastle/pqc/**")
    }
}

kotlin { jvmToolchain(21) }

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.1.5")

    // Playing in the background and the lock-screen controls
    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-exoplayer-dash:1.11.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.11.1")
    implementation("androidx.media3:media3-session:1.11.1")

    // Finding the sound of a YouTube link
    implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.27.2")
    implementation("com.squareup.okhttp3:okhttp:5.3.2")

    // Reading the words of books
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    implementation("org.jsoup:jsoup:1.22.2")

    // The natural voices: the engine, and unpacking their download
    implementation("com.github.k2-fsa:sherpa-onnx-static-link-onnxruntime:2.0.4@aar")
    implementation("org.apache.commons:commons-compress:1.21") // Newer ones bring three more libraries

    // Screen
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.material3:material3:1.4.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-guava:1.11.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517") // Android's own is empty in tests
}
