package lvl.app

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onRoot
import java.io.File

/**
 * Saves what the screen shows to app/build/screenshots/<name>.png. There is no emulator in CI's unit-test job
 * or in the sandbox this was built in, so these Robolectric captures are what PRs show for UI changes.
 */
fun ComposeTestRule.screenshot(name: String) {
    val dir = File("build/screenshots").apply { mkdirs() }
    File(dir, "$name.png").outputStream().use {
        onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
    }
}
