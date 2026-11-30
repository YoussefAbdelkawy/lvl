package lvl.core.model

/** What can be logged about the body. Stored in kg, cm or %; shown in lb and inches when the unit is lb. */
enum class BodyMetric(val label: String, val kind: Kind) {
    BODYWEIGHT("Bodyweight", Kind.MASS),
    BODY_FAT("Body fat", Kind.PERCENT),
    WAIST("Waist", Kind.LENGTH),
    CHEST("Chest", Kind.LENGTH),
    HIPS("Hips", Kind.LENGTH),
    ARM("Arm", Kind.LENGTH),
    THIGH("Thigh", Kind.LENGTH),
    CALF("Calf", Kind.LENGTH),
    NECK("Neck", Kind.LENGTH),
    ;

    enum class Kind { MASS, LENGTH, PERCENT }

    fun unitLabel(unit: WeightUnit) = when (kind) {
        Kind.MASS -> unit.label
        Kind.LENGTH -> if (unit == WeightUnit.LB) "in" else "cm"
        Kind.PERCENT -> "%"
    }

    fun toDisplay(stored: Double, unit: WeightUnit) = when (kind) {
        Kind.MASS -> unit.fromKg(stored)
        Kind.LENGTH -> if (unit == WeightUnit.LB) stored / CM_PER_IN else stored
        Kind.PERCENT -> stored
    }

    fun toStored(shown: Double, unit: WeightUnit) = when (kind) {
        Kind.MASS -> unit.toKg(shown)
        Kind.LENGTH -> if (unit == WeightUnit.LB) shown * CM_PER_IN else shown
        Kind.PERCENT -> shown
    }

    companion object {
        const val CM_PER_IN = 2.54
    }
}

data class BodyEntry(val id: String, val metric: BodyMetric, val value: Double, val at: Long)
