plugins {
    alias(libs.plugins.lvl.android.feature)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "lvl.feature.hunter"
}

dependencies {
    implementation(project(":core:stats"))
}
