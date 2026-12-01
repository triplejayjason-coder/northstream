import java.io.File
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "ca.goattees.northstream.companion"
    compileSdk = 34

    defaultConfig {
        applicationId = "ca.goattees.northstream.companion"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"

        // Same read-only public API token as the TV app (see plan §14:
        // an APK secret is not confidential — this token grants
        // read-only access to public data only). Defaults to "" (no
        // Authorization header sent). Supply with
        // -PnorthstreamApiToken=<token> at build time; NEVER hard-code a
        // token value here or anywhere in the source.
        val apiToken = (project.findProperty("northstreamApiToken") as String?) ?: ""
        buildConfigField("String", "API_TOKEN", "\"$apiToken\"")
    }

    // Release signing: the SAME release keystore as the TV module
    // (~/workspace/northstream/northstream-signing.properties, 0600,
    // gitignored, never committed). Passwords are read here only and
    // are never printed, logged or written into any file.
    val signingPropsFile = rootProject.file("../northstream-signing.properties")
    val signingProps = Properties()
    if (signingPropsFile.exists()) {
        signingPropsFile.inputStream().use { signingProps.load(it) }
    }
    signingConfigs {
        if (signingPropsFile.exists()) {
            create("release") {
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

    // Release lint needs com.android.tools.lint:lint-gradle, which is
    // not in the offline dependency closure (same reason as the TV
    // module). Skip it for offline builds.
    lint {
        checkReleaseBuilds = false
    }
}

dependencies {
    // Phone (touch) UI only — plain Compose, no leanback, no
    // tv-material. There is no Material3 in the offline closure, so
    // the UI is built from foundation/ui primitives (see ui/Theme.kt).
    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.runtime:runtime")
    implementation("androidx.compose.animation:animation")

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.1")

    // API client. Retrofit is NOT in the offline closure: OkHttp is
    // used directly instead (same as the TV module).
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
}
