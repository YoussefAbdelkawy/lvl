package lvl.core.model

/** The six groups on the body map, each with its own level (spec section 7). */
enum class BodyGroup(val label: String) {
    CHEST("Chest"), BACK("Back"), SHOULDERS("Shoulders"), ARMS("Arms"), CORE("Core"), LEGS("Legs"),
}

/** Muscles the body map can draw (MuscleMap's parts). [svgId] is the part name in the path data. */
enum class Muscle(val label: String, val group: BodyGroup, val svgId: String) {
    CHEST("Chest", BodyGroup.CHEST, "chest"),
    SERRATUS("Serratus", BodyGroup.CHEST, "serratus"),
    UPPER_BACK("Upper back & lats", BodyGroup.BACK, "upper-back"),
    TRAPS("Traps", BodyGroup.BACK, "trapezius"),
    LOWER_BACK("Lower back", BodyGroup.BACK, "lower-back"),
    DELTOIDS("Shoulders", BodyGroup.SHOULDERS, "deltoids"),
    BICEPS("Biceps", BodyGroup.ARMS, "biceps"),
    TRICEPS("Triceps", BodyGroup.ARMS, "triceps"),
    FOREARMS("Forearms", BodyGroup.ARMS, "forearm"),
    ABS("Abs", BodyGroup.CORE, "abs"),
    OBLIQUES("Obliques", BodyGroup.CORE, "obliques"),
    HIP_FLEXORS("Hip flexors", BodyGroup.CORE, "hip-flexors"),
    QUADS("Quads", BodyGroup.LEGS, "quadriceps"),
    HAMSTRINGS("Hamstrings", BodyGroup.LEGS, "hamstring"),
    GLUTES("Glutes", BodyGroup.LEGS, "gluteal"),
    ADDUCTORS("Adductors", BodyGroup.LEGS, "adductors"),
    CALVES("Calves", BodyGroup.LEGS, "calves"),
    TIBIALIS("Shins", BodyGroup.LEGS, "tibialis"),
}
