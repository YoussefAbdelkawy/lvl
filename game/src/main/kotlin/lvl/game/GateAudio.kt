package lvl.game

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.audio.Music
import com.badlogic.gdx.audio.Sound
import com.badlogic.gdx.utils.Disposable
import com.badlogic.gdx.utils.TimeUtils

/**
 * Gate sound: short effects and two music loops, all made in code by tools/audio/make_audio.py, so they're ours
 * and need no credits. Sound and music each follow the Settings switches. A missing file only means silence.
 */
class GateAudio(private val soundOn: Boolean, private val musicOn: Boolean) : Disposable {
    private val sounds = mutableMapOf<String, Sound>()
    private val lastPlayed = mutableMapOf<String, Long>()
    private var music: Music? = null
    private var track: String? = null

    fun load() {
        if (!soundOn) return
        SOUNDS.forEach { name ->
            runCatching { Gdx.audio.newSound(Gdx.files.internal("audio/$name.ogg")) }.onSuccess { sounds[name] = it }
        }
    }

    /** Plays [name], at most once every 40 ms so a crowd of hits doesn't turn into noise. */
    fun play(name: String, volume: Float = 1f, pitch: Float = 1f) {
        val sound = sounds[name] ?: return
        val now = TimeUtils.millis()
        if (now - (lastPlayed[name] ?: 0L) < 40L) return
        lastPlayed[name] = now
        sound.play(volume * 0.8f, pitch, 0f)
    }

    /** Switches the looping music to [name] ("gate" or "boss"); does nothing if it's already playing. */
    fun music(name: String) {
        if (!musicOn || track == name) return
        stopMusic()
        track = name
        music = runCatching { Gdx.audio.newMusic(Gdx.files.internal("audio/music_$name.ogg")) }.getOrNull()?.apply {
            isLooping = true
            volume = MUSIC_VOLUME
            play()
        }
    }

    fun stopMusic() {
        music?.stop()
        music?.dispose()
        music = null
        track = null
    }

    override fun dispose() {
        stopMusic()
        sounds.values.forEach { it.dispose() }
        sounds.clear()
    }

    companion object {
        const val MUSIC_VOLUME = 0.4f
        val SOUNDS = listOf(
            "hit", "crit", "dodge", "perfect", "skill", "boom", "warn", "impact", "hurt", "die",
            "lock", "clear", "portal", "boon", "victory", "defeat",
        )
    }
}
