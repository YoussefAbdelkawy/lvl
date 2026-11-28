plugins {
    alias(libs.plugins.lvl.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "lvl.core.designsystem"
    buildFeatures { compose = true }
}

dependencies {
    api(platform(libs.androidx.compose.bom))
    api(libs.androidx.compose.ui)
    api(libs.androidx.compose.material3)
    api(libs.androidx.compose.material.icons)
    api(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
