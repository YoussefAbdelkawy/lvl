import java.util.Properties

plugins {
    alias(libs.plugins.lvl.android.application)
}

// Release signing reads keystore.properties at the repo root (git-ignored, see keystore.properties.example).
// Without it, assembleRelease still works and produces an unsigned APK.
val keystoreProps = rootProject.file("keystore.properties").takeIf { it.exists() }
    ?.let { f -> Properties().apply { f.inputStream().use { load(it) } } }

android {
    buildFeatures { buildConfig = true }
    namespace = "lvl.app"
    defaultConfig {
        applicationId = "io.github.youssefabdelkawy.lvl"
        versionCode = 1
        versionName = "0.1.0"
    }
    signingConfigs {
        // A shared, public debug key (password "android"), so every CI test build installs over the last one.
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        if (keystoreProps != null) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }
    buildTypes {
        release {
            // Shrinking stays off until a release build has been run on a phone with R8 keep rules for libGDX,
            // Room and kotlinx.serialization. See docs/TODO-for-owner.md.
            isMinifyEnabled = false
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:data"))
    implementation(project(":core:stats"))
    implementation(project(":core:health"))
    implementation(project(":feature:today"))
    implementation(project(":feature:train"))
    implementation(project(":feature:session"))
    implementation(project(":feature:hunter"))
    implementation(project(":feature:onboarding"))
    implementation(project(":feature:settings"))
    implementation(project(":game"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.work.runtime)
}

dependencies {
    testImplementation(libs.hilt.android.testing)
    kspTest(libs.hilt.compiler)
}
