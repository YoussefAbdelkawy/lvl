plugins {
    alias(libs.plugins.lvl.android.application)
}

android {
    buildFeatures { buildConfig = true }
    namespace = "lvl.app"
    defaultConfig {
        applicationId = "io.github.youssefabdelkawy.lvl"
        versionCode = 1
        versionName = "0.1.0"
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:data"))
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
