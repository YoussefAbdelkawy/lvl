plugins {
    alias(libs.plugins.lvl.android.feature)
}

android {
    namespace = "lvl.feature.today"
}

dependencies {
    implementation(project(":core:stats"))
    implementation(project(":feature:hunter"))
}
