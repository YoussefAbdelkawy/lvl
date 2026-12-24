plugins {
    alias(libs.plugins.lvl.android.feature)
}

android {
    namespace = "lvl.feature.train"
}

dependencies {
    implementation(project(":core:stats"))
    implementation(project(":core:speech"))
    implementation(libs.androidx.activity.compose)
}
