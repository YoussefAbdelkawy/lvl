package lvl.game

import android.app.Activity
import android.os.Bundle
import com.badlogic.gdx.backends.android.AndroidApplication
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration

class GameActivity : AndroidApplication() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val config = RunConfig.from(intent)
        initialize(
            SquareGame(config) { result ->
                runOnUiThread {
                    setResult(Activity.RESULT_OK, result.toIntent())
                    finish()
                }
            },
            AndroidApplicationConfiguration().apply { useImmersiveMode = true },
        )
    }
}
