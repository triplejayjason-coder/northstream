import java.io.File
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "ca.goattees.northstream"
    compileSdk = 34

    defaultConfig {
        applicationId = "ca.goattees.northstream"
        minSdk = 21
        targetSdk = 34
        versionCode = 15
        versionName = "0.8.0"

        // Read-only public API token (see plan §14: an APK secret is not
        // confidential — this token grants read-only access to public data
        // only). Defaults to "" (no Authorization header sent). Supply with
        // -PnorthstreamApiToken=<token> at build time; NEVER hard-code a
        // token value here or anywhere in the source.
        val apiToken = (project.findProperty("northstreamApiToken") as String?) ?: ""
        buildConfigField("String", "API_TOKEN", "\"$apiToken\"")
    }

    // Release signing: properties live in
    // ~/workspace/northstream/northstream-signing.properties (0600,
    // gitignored, never committed). Passwords are read here only and are
    // never printed, logged or written into any file.
    val signingPropsFile = rootProject.file("../northstream-signing.properties")
    val signingProps = Properties()
    if (signingPropsFile.exists()) {
        signingPropsFile.inputStream().use { signingProps.load(it) }
    }
    signingConfigs {
        if (signingPropsFile.exists()) {
            create("release") {
                // The keystore sits next to the properties file (repo root),
                // not inside app/ — resolve it relative to the props file.
                storeFile = File(
                    signingPropsFile.parentFile,
                    signingProps.getProperty("storeFile", "northstream-release.keystore")
                )
                storePassword = signingProps.getProperty("storePassword")
                keyAlias = signingProps.getProperty("keyAlias")
                keyPassword = signingProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // No minification in the v0.1.0 skeleton: R8 + Compose for TV +
            // Media3 needs a proven rules set first. Revisit when the app
            // grows past the skeleton.
            isMinifyEnabled = false
            signingConfig = if (signingPropsFile.exists()) {
                signingConfigs.getByName("release")
            } else {
                null
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Release lint needs com.android.tools.lint:lint-gradle, which is not
    // in the offline dependency closure (same reason as GOAT Launcher v2).
    // Skip it for offline builds.
    lint {
        checkReleaseBuilds = false
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.tv:tv-material:1.0.0")
    implementation("androidx.graphics:graphics-shapes:1.0.1")

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.1")

    // Playback: Media3 ExoPlayer + OkHttp data source (media3-ui is NOT in
    // the offline closure, so the video surface is a plain SurfaceView via
    // AndroidView — see PlayerScreen).
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-datasource-okhttp:1.4.1")

    // Stream-format modules (v0.1.1 fix): DefaultMediaSourceFactory loads
    // these lazily by reflection — without them the app launches but the
    // first setMediaItem() with an .m3u8/.mpd/.ism/RTSP URL throws
    // IllegalStateException (ClassNotFoundException) and the app dies.
    // HLS is the crash that was hit on the reference device; DASH,
    // SmoothStreaming and RTSP are added now so the same crash class
    // cannot recur for those sources.
    implementation("androidx.media3:media3-exoplayer-hls:1.4.1")
    implementation("androidx.media3:media3-exoplayer-dash:1.4.1")
    implementation("androidx.media3:media3-exoplayer-smoothstreaming:1.4.1")
    implementation("androidx.media3:media3-exoplayer-rtsp:1.4.1")

    // Premium contract (v0.8.0, open-core): always present. The
    // contract holds interfaces + sync payload shapes only — no Pro
    // logic, no licence validation, no Premium screen.
    implementation(project(":proapi"))
    // Private Pro module (v0.8.0): present only in builds made with
    // the northstream-pro repo cloned into app/pro. Absent in every
    // public checkout — the app builds the free app alone (ProBridge
    // falls back to FreeProProvider and hides the Premium entry).
    if (findProject(":pro") != null) {
        implementation(project(":pro"))
    }

    // API client. Retrofit is NOT in the offline closure (plan §15
    // deviation): OkHttp is used directly instead.
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
}
