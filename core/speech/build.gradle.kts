import com.android.build.api.variant.LibraryAndroidComponentsExtension
import java.io.IOException
import java.net.URI
import java.util.zip.CRC32C

// Speech to text that runs on the phone: Moonshine Voice (MIT). See docs/decisions/0022-describe-a-workout.md.
plugins {
    alias(libs.plugins.lvl.android.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "lvl.core.speech"
}

dependencies {
    implementation(libs.moonshine.voice)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    api(libs.kotlinx.coroutines.core)
}

/**
 * Puts the speech model into the APK at build time, so the app never needs the internet permission.
 * Every file is checked against the size and CRC32C that the library's own catalogue lists for this version.
 */
@CacheableTask
abstract class DownloadSpeechModel : DefaultTask() {
    @get:Input abstract val baseUrl: Property<String>

    /** File name to "size crc32c" (hex). */
    @get:Input abstract val files: MapProperty<String, String>
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction
    fun download() {
        val dir = outputDir.get().dir("speech_model").asFile
        dir.deleteRecursively()
        dir.mkdirs()
        files.get().forEach { (name, expected) ->
            val url = "${baseUrl.get()}/$name"
            var bytes: ByteArray? = null
            for (attempt in 1..4) {
                try {
                    val connection = URI(url).toURL().openConnection().apply { connectTimeout = 30_000; readTimeout = 120_000 }
                    bytes = connection.getInputStream().use { it.readBytes() }
                    break
                } catch (e: IOException) {
                    if (attempt == 4) throw GradleException("Couldn't download the speech model from $url", e)
                    Thread.sleep(attempt * 2_000L)
                }
            }
            val got = bytes!!.let { b -> "${b.size} %08x".format(CRC32C().apply { update(b) }.value) }
            if (got != expected) throw GradleException("$url changed: expected $expected, got $got")
            dir.resolve(name).writeBytes(bytes)
        }
    }
}

val downloadSpeechModel = tasks.register<DownloadSpeechModel>("downloadSpeechModel") {
    baseUrl = "https://download.moonshine.ai/model/tiny-streaming-en/quantized_26_11_02"
    files = mapOf(
        "adapter.ort" to "1319616 f2d2fd55",
        "cross_kv.ort" to "1287504 9f01a84f",
        "decoder_kv.ort" to "32748720 ae99fd2c",
        "encoder.ort" to "7675392 f63e06ea",
        "frontend.model.ort" to "23392 0314e7f5",
        "frontend.weights.ort" to "2093416 94da0e7e",
        "streaming_config.json" to "509 1c62f452",
        "tokenizer.bin" to "249974 07bb35d1",
    )
}

extensions.configure<LibraryAndroidComponentsExtension> {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(downloadSpeechModel, DownloadSpeechModel::outputDir)
    }
}
