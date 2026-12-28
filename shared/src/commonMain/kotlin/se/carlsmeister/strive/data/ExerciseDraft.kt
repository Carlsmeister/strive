package se.carlsmeister.strive.data

/**
 * What the exercise form holds. [steps] is one step per line; storing it numbers the lines and drops a number already typed. A null [unit]
 * follows the app's default.
 */
internal data class ExerciseDraft(
    val name: String = "",
    val primary: Muscle? = null,
    val secondary: List<Muscle> = emptyList(),
    val pattern: String = "",
    val equipment: String = "",
    val type: ExerciseType = ExerciseType.WeightReps,
    val perSide: Boolean = false,
    val step: Double? = 2.5,
    val bar: Double? = null,
    val unit: WeightUnit? = null,
    val steps: String = "",
    val mark: Mark? = null,
    val alternativeId: Long? = null,
    val note: String = "",
) {
    /** Whether it can be saved. */
    val ready get() = name.isNotBlank() && primary != null

    /** With equipment [key], and its usual step and bar in the seed, or 2.5 where most have no step: the bar as it weighs in [shown]. */
    fun withEquipment(key: String, shown: WeightUnit): ExerciseDraft {
        val step = when (key) {
            "Hantlar" -> 2.0
            "Kettlebell" -> 4.0
            "Maskin" -> 5.0
            else -> 2.5
        }
        val bar = when (key) {
            "Skivstång" -> 20.0
            "EZ-stång" -> 7.5
            else -> null
        }
        return copy(equipment = key, step = step, bar = namedBar(bar, WeightUnit.Kg)?.weight(shown))
    }

    /**
     * With secondary [muscle] ticked, or unticked when it was. Those the form [opened] with keep that order, which in the seed is often not
     * [Muscle]'s, so a tick taken back is no change; new ones follow in [Muscle]'s.
     */
    fun withSecondary(muscle: Muscle, opened: List<Muscle>): ExerciseDraft {
        val ticked = if (muscle in secondary) secondary - muscle else secondary + muscle
        return copy(secondary = (opened + Muscle.entries).distinct().filter { it in ticked })
    }
}

/** Whether a set of the type holds a weight, so the form shows step and unit. */
internal val ExerciseType.weighs
    get() = this == ExerciseType.WeightReps || this == ExerciseType.BodyweightReps || this == ExerciseType.Distance

/** Whether a set of the type records reps and RIR; the others record seconds. */
internal val ExerciseType.countsReps get() = this != ExerciseType.Time && this != ExerciseType.Distance

/** The instructions in the app's language, or in the other when it has none. */
internal fun Exercise.stepsIn(swedish: Boolean) = if (swedish) stepsSv.ifEmpty { stepsEn } else stepsEn.ifEmpty { stepsSv }

/** The instructions one by one, as [stepsIn] finds them, without their numbers. */
internal fun Exercise.stepLines(swedish: Boolean) = bare(stepsIn(swedish))

// Not before a digit, so a step that starts with "2.5 kg" keeps it.
private val Number = Regex("""^\d+\.(?!\d)\s*""")

/** The steps without their numbers and blank lines. */
private fun bare(steps: String) = steps.lines().map { it.trim().replace(Number, "") }.filter { it.isNotEmpty() }

private fun numbered(steps: String) = bare(steps).mapIndexed { i, step -> "${i + 1}. $step" }.joinToString("\n")

/** The form as it opens on the exercise; a missing step reads 2.5, as WO-12 shows it. */
internal fun Exercise.draft(swedish: Boolean) = ExerciseDraft(
    name, primary, secondary, pattern, equipment, type, perSide, step ?: 2.5, bar, unit, stepLines(swedish).joinToString("\n"), mark,
    alternativeId, note.orEmpty(),
)

/** The exercise as saving [draft] stores it. Its steps go to the app's language, and only when they differ from what the form opened with. */
internal fun Exercise.with(draft: ExerciseDraft, swedish: Boolean): Exercise {
    val steps = numbered(draft.steps).takeIf { it != numbered(stepsIn(swedish)) }
    return copy(
        name = draft.name.trim(), primary = draft.primary!!, secondary = draft.secondary, pattern = draft.pattern, equipment = draft.equipment,
        type = draft.type, perSide = draft.perSide, step = draft.step.takeIf { draft.type.weighs },
        bar = draft.bar.takeIf { draft.type == ExerciseType.WeightReps }, unit = draft.unit.takeIf { draft.type.weighs },
        stepsEn = if (swedish) stepsEn else steps ?: stepsEn, stepsSv = if (swedish) steps ?: stepsSv else stepsSv,
        mark = draft.mark, alternativeId = draft.alternativeId, note = draft.note.trim().ifEmpty { null },
    )
}
