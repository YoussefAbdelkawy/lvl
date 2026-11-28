package lvl.core.data

import android.content.Context

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import lvl.core.model.AthleteMode
import lvl.core.model.WeightUnit

private val Context.store by preferencesDataStore("settings")

data class Settings(
    val unit: WeightUnit = WeightUnit.KG,
    val mode: AthleteMode = AthleteMode.LIFTER,
    /** null = use the athlete mode's default. */
    val restSeconds: Int? = null,
) {
    val effectiveRestSeconds: Int get() = restSeconds ?: defaultRest(mode)

    companion object {
        fun defaultRest(mode: AthleteMode) = when (mode) {
            AthleteMode.POWERLIFTER -> 180
            AthleteMode.CROSSFIT -> 60
            AthleteMode.RUNNER, AthleteMode.HYBRID -> 75
            AthleteMode.LIFTER -> 90
        }
    }
}

@Singleton
class SettingsRepository @Inject constructor(@ApplicationContext private val context: Context) {
    private object Keys {
        val unit = stringPreferencesKey("unit")
        val mode = stringPreferencesKey("athlete_mode")
        val rest = intPreferencesKey("rest_seconds")
        val catalogue = intPreferencesKey("catalogue_version")
    }

    val settings: Flow<Settings> = context.store.data.map { p ->
        Settings(
            unit = p[Keys.unit]?.let { runCatching { WeightUnit.valueOf(it) }.getOrNull() } ?: WeightUnit.KG,
            mode = p[Keys.mode]?.let { runCatching { AthleteMode.valueOf(it) }.getOrNull() } ?: AthleteMode.LIFTER,
            restSeconds = p[Keys.rest],
        )
    }

    suspend fun current(): Settings = settings.first()

    suspend fun setUnit(unit: WeightUnit) = edit { it[Keys.unit] = unit.name }
    suspend fun setMode(mode: AthleteMode) = edit { it[Keys.mode] = mode.name }
    suspend fun setRestSeconds(seconds: Int?) = edit { if (seconds == null) it.remove(Keys.rest) else it[Keys.rest] = seconds }

    internal suspend fun catalogueVersion(): Int? = context.store.data.first()[Keys.catalogue]
    internal suspend fun setCatalogueVersion(v: Int) = edit { it[Keys.catalogue] = v }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.store.edit(block)
    }
}

