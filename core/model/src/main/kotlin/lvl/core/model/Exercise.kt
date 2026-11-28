package lvl.core.model

enum class Equipment(val label: String) {
    BARBELL("Barbell"), EZ_BAR("EZ bar"), TRAP_BAR("Trap bar"), DUMBBELL("Dumbbell"), KETTLEBELL("Kettlebell"),
    CABLE("Cable"), MACHINE("Machine"), SMITH("Smith machine"), BAND("Band"), BODYWEIGHT("Bodyweight"),
    OTHER("Other"), NONE("None"),
}

/** How a set of this exercise is recorded. */
enum class Tracking { WEIGHT_REPS, REPS, TIME, DISTANCE, CARDIO }

/** The stat family an exercise feeds (spec section 7). STRENGTH splits into STR or VIT by rep range. */
enum class StatFeed(val label: String) {
    STRENGTH("STR / VIT"), AGILITY("AGI"), STAMINA("STA"), SENSE("SENSE"),
}

data class Exercise(
    val id: String,
    val name: String,
    val equipment: Equipment,
    val primary: List<Muscle>,
    val secondary: List<Muscle>,
    val tracking: Tracking,
    val feeds: StatFeed,
    val description: String = "",
    val instructions: List<String> = emptyList(),
    val custom: Boolean = false,
)
