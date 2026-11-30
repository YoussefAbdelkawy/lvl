plugins {
    alias(libs.plugins.lvl.android.feature)
}

android {
    namespace = "lvl.feature.train"
}

dependencies {
    implementation(libs.androidx.activity.compose)
}
