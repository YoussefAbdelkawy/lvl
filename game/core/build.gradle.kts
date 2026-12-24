plugins {
    alias(libs.plugins.lvl.jvm.library)
}

dependencies {
    // gdx-ai's A* and libGDX's collections only: plain Java, no natives, so tests run on the JVM.
    api(libs.gdx)
    // Skill definitions (names, costs, unlocks) are shared with the app's gear.
    api(project(":core:stats"))
    implementation(libs.gdx.ai)
}
