import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.CommonExtension
import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.getByType
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension

internal val Project.libs: VersionCatalog
    get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

private fun Project.lib(alias: String) = libs.findLibrary(alias).get()

private fun CommonExtension.androidCommon() {
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig.minSdk = 26
    defaultConfig.testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    compileOptions.sourceCompatibility = JavaVersion.VERSION_17
    compileOptions.targetCompatibility = JavaVersion.VERSION_17
    testOptions.unitTests.isIncludeAndroidResources = true
    lint.warningsAsErrors = false
    lint.abortOnError = true
    lint.disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
}

private fun Project.composeDeps() {
    pluginManager.apply("org.jetbrains.kotlin.plugin.compose")
    dependencies {
        val bom = platform(lib("androidx-compose-bom"))
        add("implementation", bom)
        add("testImplementation", bom)
        add("androidTestImplementation", bom)
        add("implementation", lib("androidx-compose-ui"))
        add("implementation", lib("androidx-compose-material3"))
        add("implementation", lib("androidx-compose-ui-tooling-preview"))
        add("debugImplementation", lib("androidx-compose-ui-tooling"))
        add("debugImplementation", lib("androidx-compose-ui-test-manifest"))
        add("testImplementation", lib("androidx-compose-ui-test-junit4"))
        add("testImplementation", lib("robolectric"))
        add("testImplementation", lib("androidx-test-core"))
        add("testImplementation", lib("androidx-test-ext-junit"))
    }
}

private fun Project.testDeps() {
    // Hilt generates test sources even in modules without tests yet.
    tasks.withType(org.gradle.api.tasks.testing.Test::class.java).configureEach { failOnNoDiscoveredTests.set(false) }
    dependencies {
        add("testImplementation", lib("junit"))
        add("testImplementation", lib("truth"))
        add("testImplementation", lib("kotlinx-coroutines-test"))
    }
}

private fun Project.hilt() {
    pluginManager.apply("com.google.devtools.ksp")
    pluginManager.apply("com.google.dagger.hilt.android")
    dependencies {
        add("implementation", lib("hilt-android"))
        add("ksp", lib("hilt-compiler"))
    }
}

class AndroidApplicationConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.android.application")
        extensions.configure<ApplicationExtension> {
            androidCommon()
            defaultConfig.targetSdk = 36
            buildFeatures.compose = true
        }
        composeDeps()
        testDeps()
        hilt()
    }
}

class AndroidLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.android.library")
        extensions.configure<LibraryExtension> {
            androidCommon()
        }
        testDeps()
    }
}

/** A screen module: Android library + Compose + Hilt + the shared core modules. */
class AndroidFeatureConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("lvl.android.library")
        extensions.configure<LibraryExtension> { buildFeatures.compose = true }
        composeDeps()
        hilt()
        dependencies {
            add("implementation", project(":core:model"))
            add("implementation", project(":core:designsystem"))
            add("implementation", project(":core:data"))
            add("implementation", lib("androidx-lifecycle-runtime-compose"))
            add("implementation", lib("androidx-lifecycle-viewmodel-compose"))
            add("implementation", lib("androidx-hilt-navigation-compose"))
            add("implementation", lib("androidx-navigation-compose"))
        }
    }
}

class JvmLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("org.jetbrains.kotlin.jvm")
        extensions.configure<org.gradle.api.plugins.JavaPluginExtension> {
            sourceCompatibility = JavaVersion.VERSION_17
            targetCompatibility = JavaVersion.VERSION_17
        }
        extensions.configure<KotlinJvmProjectExtension> { compilerOptions.jvmTarget.set(JvmTarget.JVM_17) }
        testDeps()
        // CI runs `testDebugUnitTest`, which only Android modules define. Alias it so plain JVM modules' tests run too.
        tasks.register("testDebugUnitTest") { dependsOn("test") }
        Unit
    }
}
