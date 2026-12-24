package lvl.core.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Training facts, appended to the `event` table and never changed. Draft values of sets not yet done are
 * not facts and live only in the workout_set table. Type names are stored, so never rename a @SerialName.
 */
@Serializable
sealed interface Event {
    @Serializable @SerialName("workout_started")
    data class WorkoutStarted(
        val workoutId: String,
        val routineId: Long?,
        val routineDayId: Long?,
        val name: String,
        val source: String,
        val startedAt: Long,
    ) : Event

    @Serializable @SerialName("set_logged")
    data class SetLogged(
        val workoutId: String,
        val setId: String,
        val slot: Int,
        val position: Int,
        val exerciseId: String,
        val type: String,
        val reps: Int? = null,
        val weightKg: Double? = null,
        val seconds: Int? = null,
        val meters: Int? = null,
        val isPr: Boolean = false,
        val doneAt: Long,
    ) : Event

    @Serializable @SerialName("set_unlogged")
    data class SetUnlogged(val workoutId: String, val setId: String) : Event

    @Serializable @SerialName("workout_finished")
    data class WorkoutFinished(val workoutId: String, val endedAt: Long) : Event

    @Serializable @SerialName("workout_discarded")
    data class WorkoutDiscarded(val workoutId: String) : Event

    /** A finished workout the user removed from their history. */
    @Serializable @SerialName("workout_deleted")
    data class WorkoutDeleted(val workoutId: String) : Event

    /** Bodyweight (kg), body fat (%) or a measurement (cm), see BodyMetric. */
    @Serializable @SerialName("body_logged")
    data class BodyLogged(val id: String, val kind: String, val value: Double, val at: Long) : Event

    @Serializable @SerialName("body_deleted")
    data class BodyDeleted(val id: String) : Event

    /** One day's steps, cardio minutes and heart rate from Health Connect. A later event for the same day replaces it. */
    @Serializable @SerialName("activity_synced")
    data class ActivitySynced(
        val day: String,
        val steps: Long,
        val cardioMinutes: Int,
        val avgHeartRate: Int? = null,
        val sleepMinutes: Int? = null,
        val hrvMs: Double? = null,
        val restingHr: Int? = null,
        val bedtimeMinute: Int? = null,
        val awakeMinutes: Int? = null,
        val deepRemMinutes: Int? = null,
    ) : Event

    /** A weekly quest the user chose for the week starting [week] (a Monday, ISO date). */
    @Serializable @SerialName("quest_picked")
    data class QuestPicked(val week: String, val questId: String) : Event

    /** The user asked for a new set of weekly offers. */
    @Serializable @SerialName("quests_rerolled")
    data class QuestsRerolled(val week: String) : Event

    /** "Not this week": no weekly quests for the week starting [week]. */
    @Serializable @SerialName("quests_skipped")
    data class QuestsSkipped(val week: String) : Event

    /** A finished quest's reward was collected. Claiming twice is ignored when the log is read. */
    @Serializable @SerialName("quest_claimed")
    data class QuestClaimed(val questId: String, val essence: Int, val at: Long) : Event

    /**
     * A gate run ended. [drops] and [shards] are stored as rolled, so tuning the loot tables never changes owned gear.
     */
    @Serializable @SerialName("gate_run")
    data class GateRun(
        val runSeed: Long,
        val rank: String,
        val cleared: Boolean,
        val durationMillis: Long,
        val drops: List<GearDrop> = emptyList(),
        val shards: Int = 0,
        val at: Long,
        /** The Gate Board gate this run was, when it came from the board (M6). Older runs have none. */
        val gateSeed: Long? = null,
    ) : Event

    @Serializable @SerialName("gear_equipped")
    data class GearEquipped(val itemId: String, val slot: String) : Event

    @Serializable @SerialName("gear_unequipped")
    data class GearUnequipped(val slot: String) : Event

    @Serializable @SerialName("gear_salvaged")
    data class GearSalvaged(val itemId: String) : Event

    /** Forge: the item's level was raised to [level] for [essence] Essence. */
    @Serializable @SerialName("gear_reattuned")
    data class GearReattuned(val itemId: String, val level: Int, val essence: Int) : Event

    /** Forge: one refine step for [essence] Essence. */
    @Serializable @SerialName("gear_refined")
    data class GearRefined(val itemId: String, val essence: Int) : Event

    /** Forge: affix [index] became [affix], rolled once and stored, for [essence] Essence and [shards] Shards. */
    @Serializable @SerialName("gear_rerolled")
    data class GearRerolled(val itemId: String, val index: Int, val affix: AffixDrop, val essence: Int, val shards: Int) : Event
}

/** A dropped item as stored in the log. Enum names are stored, so never rename GearSlot, Rarity or Stat entries. */
@Serializable
data class GearDrop(
    val id: String,
    val name: String,
    val slot: String,
    val rarity: String,
    val level: Int,
    val affixes: List<AffixDrop>,
    /** Skill name for Weapons and Relics; null on other slots and on drops from before skills. */
    val skill: String? = null,
)

@Serializable
data class AffixDrop(val stat: String, val percent: Double)

/** Forge facts that spend Essence; QuestRepository subtracts them from the Essence earned. */
internal val FORGE_EVENT_TYPES = listOf("gear_reattuned", "gear_refined", "gear_rerolled")

/** Gear facts, read straight from the log by GearRepository. */
internal val GEAR_EVENT_TYPES = listOf("gate_run", "gear_equipped", "gear_unequipped", "gear_salvaged") + FORGE_EVENT_TYPES

/** Quest choices are facts in the log with no table of their own; [QuestRepository] reads them back. */
internal val QUEST_EVENT_TYPES = listOf("quest_picked", "quests_rerolled", "quests_skipped", "quest_claimed")

internal val Event.typeName: String
    get() = when (this) {
        is Event.WorkoutStarted -> "workout_started"
        is Event.SetLogged -> "set_logged"
        is Event.SetUnlogged -> "set_unlogged"
        is Event.WorkoutFinished -> "workout_finished"
        is Event.WorkoutDiscarded -> "workout_discarded"
        is Event.WorkoutDeleted -> "workout_deleted"
        is Event.BodyLogged -> "body_logged"
        is Event.BodyDeleted -> "body_deleted"
        is Event.ActivitySynced -> "activity_synced"
        is Event.QuestPicked -> "quest_picked"
        is Event.QuestsRerolled -> "quests_rerolled"
        is Event.QuestsSkipped -> "quests_skipped"
        is Event.QuestClaimed -> "quest_claimed"
        is Event.GateRun -> "gate_run"
        is Event.GearEquipped -> "gear_equipped"
        is Event.GearUnequipped -> "gear_unequipped"
        is Event.GearSalvaged -> "gear_salvaged"
        is Event.GearReattuned -> "gear_reattuned"
        is Event.GearRefined -> "gear_refined"
        is Event.GearRerolled -> "gear_rerolled"
    }

/** Events say which kind they are under "event", because set_logged has a field named "type". */
internal val eventJson = kotlinx.serialization.json.Json { classDiscriminator = "event"; ignoreUnknownKeys = true }
