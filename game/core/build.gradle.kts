plugins {
    alias(libs.plugins.lvl.jvm.library)
}

dependencies {
    // gdx-ai's A* and libGDX's collections only: plain Java, no natives, so tests run on the JVM.
    api(libs.gdx)
    implementation(libs.gdx.ai)
}
