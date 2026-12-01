plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "ca.goattees.northstream.proapi"
    compileSdk = 34

    defaultConfig {
        minSdk = 21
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
    }

    // Release lint needs com.android.tools.lint:lint-gradle, which is not
    // in the offline dependency closure (same reason as the :app module).
    // Skip it for offline builds.
    lint {
        checkReleaseBuilds = false
    }
}

// extractReleaseAnnotations resolves lint-gradle even with release
// lint off; the annotations it extracts only feed lint, so the task
// is disabled for offline builds (looked up after AGP creates it).
// syncReleaseLibJars still expects the typedefs file that task would
// have produced — this library declares no @IntDef typedefs, so an
// empty file is the correct content, produced by a small task the
// sync task depends on. (lint-gradle itself is absent from the
// offline closure; see the lint block above.)
val createEmptyTypedefs by tasks.registering {
    val typedefs = layout.buildDirectory.file(
        "intermediates/annotations_typedef_file/release/extractReleaseAnnotations/typedefs.txt"
    )
    outputs.file(typedefs)
    doLast {
        typedefs.get().asFile.parentFile.mkdirs()
        typedefs.get().asFile.writeText("")
    }
}
afterEvaluate {
    tasks.findByName("extractReleaseAnnotations")?.let { it.enabled = false }
    tasks.findByName("syncReleaseLibJars")?.dependsOn(createEmptyTypedefs)
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.compose.ui:ui")
    // The free fallback screens use foundation primitives (Column,
    // BasicText) — the contract module needs the dependency too.
    implementation("androidx.compose.foundation:foundation")
    // Pin the lifecycle-compose version the offline closure holds
    // (2.8.6): compose-ui's transitive 2.8.3 is not cached.
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    // Same for activity: compose-ui's transitive activity 1.7.0 is
    // not cached; the app pins activity-compose 1.9.2.
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.1")
}
