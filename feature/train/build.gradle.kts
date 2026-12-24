plugins {
    alias(libs.plugins.lvl.android.feature)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "lvl.feature.train"
}

dependencies {
    implementation(project(":core:stats"))
    implementation(project(":core:speech"))
    implementation(libs.androidx.activity.compose)
}
