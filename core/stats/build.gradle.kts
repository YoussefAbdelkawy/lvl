// Pure Kotlin on purpose: every stat formula lives here with no Android dependency,
// so a formula fix can be unit tested and replayed over the whole event log.
plugins {
    alias(libs.plugins.lvl.jvm.library)
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    api(project(":core:model"))
}
