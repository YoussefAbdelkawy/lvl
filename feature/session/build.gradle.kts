plugins {
    alias(libs.plugins.lvl.android.feature)
}

android {
    namespace = "lvl.feature.session"
}

dependencies {
    implementation(project(":core:stats"))
}
