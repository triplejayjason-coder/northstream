import java.io.File
import java.util.Properties

plugins {
    id("com.android.application")
}

android {
    namespace = "ca.goattees.northstream"
    compileSdk = 34

    defaultConfig {
        applicationId = "ca.goattees.northstream"
        minSdk = 21
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0-diag"
    }

    // Release signing: properties live in
    // ~/workspace/northstream/northstream-signing.properties (0600,
    // never committed). Passwords are read here only and are never
    // printed, logged or written into any file. The keystore is the
    // EXISTING NorthStream release keystore — never create a new one.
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

    // Release lint needs com.android.tools.lint:lint-gradle, which is not
    // in the offline dependency closure. Skip it for offline builds.
    lint {
        checkReleaseBuilds = false
    }
}

// No dependencies: plain Android framework only. No Compose, no Media3,
// no OkHttp, no AndroidX, no native libraries.
