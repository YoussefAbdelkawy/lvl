import com.android.build.api.variant.LibraryAndroidComponentsExtension

plugins {
    alias(libs.plugins.lvl.android.library)
}

android {
    namespace = "lvl.game"
}

// libGDX ships its native .so files inside jars; unpack them into jniLibs per ABI.
val natives: Configuration by configurations.creating
val abis = listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")

dependencies {
    api(libs.gdx)
    api(libs.gdx.backend.android)
    implementation(project(":game:core"))
    implementation(libs.androidx.activity)
    abis.forEach { natives("${libs.gdx.platform.get()}:natives-$it") }
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
}

abstract class CopyGdxNatives : DefaultTask() {
    @get:InputFiles abstract val jars: ConfigurableFileCollection
    @get:OutputDirectory abstract val outputDir: DirectoryProperty
    @get:Inject abstract val fs: FileSystemOperations
    @get:Inject abstract val archives: ArchiveOperations

    @TaskAction
    fun copy() {
        fs.delete { delete(outputDir) }
        jars.forEach { jar ->
            val abi = jar.name.substringAfter("natives-").removeSuffix(".jar")
            fs.copy {
                from(archives.zipTree(jar))
                include("*.so")
                into(outputDir.dir(abi))
            }
        }
    }
}

val copyGdxNatives = tasks.register<CopyGdxNatives>("copyGdxNatives") {
    jars.from(natives)
}

extensions.configure<LibraryAndroidComponentsExtension> {
    onVariants { variant ->
        variant.sources.jniLibs?.addGeneratedSourceDirectory(copyGdxNatives, CopyGdxNatives::outputDir)
    }
}
