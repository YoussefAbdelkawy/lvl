package lvl.core.data

import android.content.Context

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.DayOfWeek
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import lvl.core.model.AthleteMode
import lvl.core.model.WeightUnit
import lvl.core.stats.Profile
import lvl.core.stats.Sex

private val Context.store by preferencesDataStore("settings")

data class Settings(
    val unit: WeightUnit = WeightUnit.KG,
    val mode: AthleteMode = AthleteMode.LIFTER,
    /** null = use the athlete mode's default. */
    val restSeconds: Int? = null,
    /** The days the user plans to train. Rest-day quests and reminders follow these; routines with pinned days win. */
    val trainingDays: Set<DayOfWeek> = DEFAULT_DAYS,
    /** Hides the game strips (quests, Essence) on Today: plain tracker. */
    val focusMode: Boolean = false,
    /** Training-day reminder, at most one a day. Minutes after midnight, local time. */
    val reminderOn: Boolean = true,
    val reminderMinutes: Int = 17 * 60,
    /** Onboarding finished (or skipped). */
    val onboarded: Boolean = false,
    /** Optional, for the health base formulas (max heart rate, fitness categories). Never leaves the phone. */
    val birthYear: Int? = null,
    val sex: Sex? = null,
    /** Gate sound effects and music. */
    val soundOn: Boolean = true,
    val musicOn: Boolean = true,
) {
    fun profile(today: LocalDate) = Profile(age = birthYear?.let { today.year - it }?.takeIf { it in 10..110 }, sex = sex)

    val effectiveRestSeconds: Int get() = restSeconds ?: defaultRest(mode)

    companion object {
        val DEFAULT_DAYS = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)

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
        val days = stringPreferencesKey("training_days")
        val focus = booleanPreferencesKey("focus_mode")
        val reminderOn = booleanPreferencesKey("reminder_on")
        val reminderMinutes = intPreferencesKey("reminder_minutes")
        val onboarded = booleanPreferencesKey("onboarded")
        val unanswered = intPreferencesKey("reminders_unanswered")
        val birthYear = intPreferencesKey("birth_year")
        val sex = stringPreferencesKey("sex")
        val soundOn = booleanPreferencesKey("sound_on")
        val musicOn = booleanPreferencesKey("music_on")
    }

    val settings: Flow<Settings> = context.store.data.map { p ->
        Settings(
            unit = p[Keys.unit]?.let { runCatching { WeightUnit.valueOf(it) }.getOrNull() } ?: WeightUnit.KG,
            mode = p[Keys.mode]?.let { runCatching { AthleteMode.valueOf(it) }.getOrNull() } ?: AthleteMode.LIFTER,
            restSeconds = p[Keys.rest],
            trainingDays = p[Keys.days]?.let(::parseDays) ?: Settings.DEFAULT_DAYS,
            focusMode = p[Keys.focus] ?: false,
            reminderOn = p[Keys.reminderOn] ?: true,
            reminderMinutes = p[Keys.reminderMinutes] ?: (17 * 60),
            onboarded = p[Keys.onboarded] ?: false,
            birthYear = p[Keys.birthYear],
            sex = p[Keys.sex]?.let { runCatching { Sex.valueOf(it) }.getOrNull() },
            soundOn = p[Keys.soundOn] ?: true,
            musicOn = p[Keys.musicOn] ?: true,
        )
    }

    suspend fun current(): Settings = settings.first()

    suspend fun setUnit(unit: WeightUnit) = edit { it[Keys.unit] = unit.name }
    suspend fun setMode(mode: AthleteMode) = edit { it[Keys.mode] = mode.name }
    suspend fun setRestSeconds(seconds: Int?) = edit { if (seconds == null) it.remove(Keys.rest) else it[Keys.rest] = seconds }

    suspend fun setTrainingDays(days: Set<DayOfWeek>) = edit { it[Keys.days] = days.sorted().joinToString(",") { d -> d.value.toString() } }
    suspend fun setFocusMode(on: Boolean) = edit { it[Keys.focus] = on }
    suspend fun setSound(on: Boolean) = edit { it[Keys.soundOn] = on }
    suspend fun setMusic(on: Boolean) = edit { it[Keys.musicOn] = on }
    suspend fun setReminder(on: Boolean, minutes: Int) = edit { it[Keys.reminderOn] = on; it[Keys.reminderMinutes] = minutes.coerceIn(0, 24 * 60 - 1) }
    suspend fun setOnboarded(done: Boolean) = edit { it[Keys.onboarded] = done }
    suspend fun setBirthYear(year: Int?) = edit { if (year == null) it.remove(Keys.birthYear) else it[Keys.birthYear] = year }
    suspend fun setSex(sex: Sex?) = edit { if (sex == null) it.remove(Keys.sex) else it[Keys.sex] = sex.name }

    /** Reminders sent since the app was last opened. After 2 ignored, reminders drop to weekly. */
    suspend fun unansweredReminders(): Int = context.store.data.first()[Keys.unanswered] ?: 0
    suspend fun reminderSent() = edit { it[Keys.unanswered] = (it[Keys.unanswered] ?: 0) + 1 }
    suspend fun appOpened() = edit { if ((it[Keys.unanswered] ?: 0) != 0) it[Keys.unanswered] = 0 }

    /** Forgets every setting (used by "Delete all data"). */
    suspend fun clear() = edit { it.clear() }

    /** Back to first-run defaults, keeping only bookkeeping (the seeded catalogue version). */
    suspend fun reset() = edit { p ->
        val catalogue = p[Keys.catalogue]
        p.clear()
        if (catalogue != null) p[Keys.catalogue] = catalogue
    }

    internal suspend fun catalogueVersion(): Int? = context.store.data.first()[Keys.catalogue]
    internal suspend fun setCatalogueVersion(v: Int) = edit { it[Keys.catalogue] = v }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.store.edit(block)
    }
}

/** "1,3,5" to Monday, Wednesday, Friday. Bad entries are skipped; an empty result falls back to the default. */
internal fun parseDays(raw: String): Set<DayOfWeek> =
    raw.split(',').mapNotNull { it.trim().toIntOrNull()?.takeIf { v -> v in 1..7 }?.let(DayOfWeek::of) }.toSet().ifEmpty { Settings.DEFAULT_DAYS }
