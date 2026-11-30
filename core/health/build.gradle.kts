plugins {
    alias(libs.plugins.lvl.android.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "lvl.core.health"
}

dependencies {
    api(libs.androidx.health.connect)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    api(libs.kotlinx.coroutines.core)
}

dependencies {
    api(project(":core:stats"))
}
