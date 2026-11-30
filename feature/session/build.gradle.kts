plugins {
    alias(libs.plugins.lvl.android.feature)
}

android {
    namespace = "lvl.feature.session"
}

dependencies {
    implementation(project(":core:stats"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
}
