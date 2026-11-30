package com.fittrack.app.domain

import java.time.DayOfWeek

/**
 * The edits that the in-app workout editor can perform.
 *
 * Every edit returns a new definition, so the editor never mutates a stored plan. A plan is only
 * ever changed by saving a new version with an effective date.
 *
 * A plan always describes all seven weekdays. A weekday is a workout day or a rest day, it is
 * never missing, because a missing weekday would have to be guessed when the plan is used.
 */
object WorkoutPlanEditor {

    fun addExercise(
        definition: WorkoutPlanDefinition,
        dayOfWeek: Int,
        exercise: PlanExerciseDefinition
    ): WorkoutPlanDefinition = updateDay(definition, dayOfWeek) { day ->
        day.copy(exercises = day.exercises + exercise.copy(position = day.exercises.size))
    }

    fun removeExercise(
        definition: WorkoutPlanDefinition,
        dayOfWeek: Int,
        exerciseId: String
    ): WorkoutPlanDefinition = updateDay(definition, dayOfWeek) { day ->
        day.copy(
            exercises = day.exercises.filterNot { it.id == exerciseId }
                .mapIndexed { index, exercise -> exercise.copy(position = index) }
        )
    }

    fun updateExercise(
        definition: WorkoutPlanDefinition,
        dayOfWeek: Int,
        exerciseId: String,
        transform: (PlanExerciseDefinition) -> PlanExerciseDefinition
    ): WorkoutPlanDefinition = updateDay(definition, dayOfWeek) { day ->
        day.copy(
            exercises = day.exercises.map { exercise ->
                if (exercise.id == exerciseId) transform(exercise) else exercise
            }
        )
    }

    /** Moves an exercise to another weekday and puts it at [position] there. */
    fun moveExercise(
        definition: WorkoutPlanDefinition,
        fromDayOfWeek: Int,
        toDayOfWeek: Int,
        exerciseId: String,
        position: Int
    ): WorkoutPlanDefinition {
        val source = definition.dayFor(fromDayOfWeek) ?: return definition
        val exercise = source.exercises.firstOrNull { it.id == exerciseId } ?: return definition
        val without = removeExercise(definition, fromDayOfWeek, exerciseId)
        val base = if (without.dayFor(toDayOfWeek) == null) {
            addDay(without, toDayOfWeek, DayType.EXERCISE)
        } else {
            without
        }
        val target = base.dayFor(toDayOfWeek) ?: return definition
        val updated = target.copy(
            type = DayType.EXERCISE,
            exercises = target.exercises.toMutableList().apply {
                val index = position.coerceIn(0, size)
                add(index, exercise)
            }.mapIndexed { index, item -> item.copy(position = index) }
        )
        return replaceDay(base, toDayOfWeek, updated)
    }

    /** Moves an exercise one place up or down inside its day. */
    fun reorderExercise(
        definition: WorkoutPlanDefinition,
        dayOfWeek: Int,
        exerciseId: String,
        offset: Int
    ): WorkoutPlanDefinition {
        val day = definition.dayFor(dayOfWeek) ?: return definition
        val index = day.exercises.indexOfFirst { it.id == exerciseId }
        if (index < 0) return definition
        val target = (index + offset).coerceIn(0, day.exercises.lastIndex)
        if (target == index) return definition
        val reordered = day.exercises.toMutableList().apply {
            add(target, removeAt(index))
        }.mapIndexed { position, exercise -> exercise.copy(position = position) }
        return replaceDay(definition, dayOfWeek, day.copy(exercises = reordered))
    }

    /** Turns a weekday into a workout day or into a rest day. */
    fun setDayType(
        definition: WorkoutPlanDefinition,
        dayOfWeek: Int,
        type: DayType
    ): WorkoutPlanDefinition = updateDay(definition, dayOfWeek) { day ->
        if (type == DayType.REST) {
            day.copy(type = DayType.REST, name = day.name.ifBlank { "Rest" }, exercises = emptyList())
        } else {
            day.copy(type = DayType.EXERCISE, name = day.name.ifBlank { "Workout" })
        }
    }

    /** Adds a weekday to the plan. */
    fun addDay(
        definition: WorkoutPlanDefinition,
        dayOfWeek: Int,
        type: DayType = DayType.EXERCISE
    ): WorkoutPlanDefinition {
        if (definition.dayFor(dayOfWeek) != null) return definition
        val day = PlanDayDefinition(
            dayOfWeek = dayOfWeek,
            name = if (type == DayType.REST) "Rest" else "Workout",
            type = type,
            exercises = emptyList()
        )
        return definition.copy(days = (definition.days + day).sortedBy { it.dayOfWeek })
    }

    fun setProgrammeDuration(definition: WorkoutPlanDefinition, weeks: Int): WorkoutPlanDefinition =
        definition.copy(durationWeeks = weeks.coerceIn(1, WorkoutPlanJson.MAX_DURATION_WEEKS))

    fun setPlanName(definition: WorkoutPlanDefinition, name: String): WorkoutPlanDefinition =
        definition.copy(name = name)

    fun setPlanDescription(definition: WorkoutPlanDefinition, description: String?): WorkoutPlanDefinition =
        definition.copy(description = description?.takeIf { it.isNotBlank() })

    fun setDayName(definition: WorkoutPlanDefinition, dayOfWeek: Int, name: String): WorkoutPlanDefinition =
        updateDay(definition, dayOfWeek) { it.copy(name = name) }

    fun addProgressionStep(
        definition: WorkoutPlanDefinition,
        dayOfWeek: Int,
        exerciseId: String,
        step: ProgressionStep
    ): WorkoutPlanDefinition = updateExercise(definition, dayOfWeek, exerciseId) { exercise ->
        exercise.copy(
            progression = (exercise.progression + step).sortedBy { it.fromWeek }
        )
    }

    fun removeProgressionStep(
        definition: WorkoutPlanDefinition,
        dayOfWeek: Int,
        exerciseId: String,
        fromWeek: Int
    ): WorkoutPlanDefinition = updateExercise(definition, dayOfWeek, exerciseId) { exercise ->
        exercise.copy(progression = exercise.progression.filterNot { it.fromWeek == fromWeek })
    }

    fun updateProgressionStep(
        definition: WorkoutPlanDefinition,
        dayOfWeek: Int,
        exerciseId: String,
        fromWeek: Int,
        transform: (ProgressionStep) -> ProgressionStep
    ): WorkoutPlanDefinition = updateExercise(definition, dayOfWeek, exerciseId) { exercise ->
        exercise.copy(
            progression = exercise.progression.map { step ->
                if (step.fromWeek == fromWeek) transform(step) else step
            }.sortedBy { it.fromWeek }
        )
    }

    /**
     * Checks a definition before it is saved.
     *
     * The editor and the plan document share the same rules. The friendly checks below name the
     * field that has to be fixed, and the plan document is read back afterwards, so a value that
     * the parser would refuse can never be saved or exported.
     */
    fun validate(definition: WorkoutPlanDefinition): List<String> {
        val errors = fieldErrors(definition)
        if (errors.isNotEmpty()) return errors
        return when (val result = WorkoutPlanJson.parse(WorkoutPlanJson.canonicalJson(definition))) {
            is WorkoutPlanParseResult.Valid -> emptyList()
            is WorkoutPlanParseResult.Invalid -> result.errors
        }
    }

    /** The problems of a definition that the editor itself can explain. */
    private fun fieldErrors(definition: WorkoutPlanDefinition): List<String> {
        val errors = ArrayList<String>()
        if (definition.name.isBlank()) {
            errors.add("The plan needs a name.")
        }
        if (definition.name.length > WorkoutPlanRules.MAX_PLAN_NAME_LENGTH) {
            errors.add(
                "The plan name must be at most ${WorkoutPlanRules.MAX_PLAN_NAME_LENGTH} characters."
            )
        }
        definition.description?.let { description ->
            if (description.length > WorkoutPlanRules.MAX_DESCRIPTION_LENGTH) {
                errors.add(
                    "The description must be at most ${WorkoutPlanRules.MAX_DESCRIPTION_LENGTH} characters."
                )
            }
        }
        if (definition.durationWeeks < 1 || definition.durationWeeks > WorkoutPlanRules.MAX_DURATION_WEEKS) {
            errors.add("The programme length must be between 1 and ${WorkoutPlanRules.MAX_DURATION_WEEKS} weeks.")
        }
        val seenDays = HashSet<Int>()
        var workoutDays = 0
        var exercises = 0
        definition.days.forEach { day ->
            if (!seenDays.add(day.dayOfWeek)) {
                errors.add("${weekdayName(day.dayOfWeek)} is planned twice.")
            }
            if (day.name.isBlank()) {
                errors.add("${weekdayName(day.dayOfWeek)} needs a name.")
            }
            if (day.type == DayType.EXERCISE) {
                workoutDays++
                if (day.exercises.isEmpty()) {
                    errors.add("${weekdayName(day.dayOfWeek)} is a workout day without an exercise.")
                }
            } else if (day.exercises.isNotEmpty()) {
                errors.add("${weekdayName(day.dayOfWeek)} is a rest day but still lists exercises.")
            }
            exercises += day.exercises.size
            val seenIds = HashSet<String>()
            day.exercises.forEach { exercise ->
                if (!seenIds.add(exercise.id)) {
                    errors.add("${weekdayName(day.dayOfWeek)} uses the exercise id '${exercise.id}' twice.")
                }
                if (exercise.id.isBlank()) {
                    errors.add("An exercise of ${weekdayName(day.dayOfWeek)} has no identifier.")
                } else if (!WorkoutPlanRules.isValidExerciseId(exercise.id)) {
                    errors.add(
                        "'${exercise.id}' is not a valid identifier. " +
                            "Use lowercase letters, digits and dashes, for example 'push-ups'."
                    )
                }
                if (exercise.name.isBlank()) {
                    errors.add("An exercise of ${weekdayName(day.dayOfWeek)} has no name.")
                }
                if (exercise.target.isEmpty()) {
                    errors.add("'${exercise.name}' has no target. Add repetitions or a duration.")
                }
                if (exercise.target.mixesTargets) {
                    errors.add(
                        "'${exercise.name}' counts repetitions and holds a duration at the same time. " +
                            "Use one of them."
                    )
                }
                var previousToWeek = 0
                exercise.progression.forEach { step ->
                    if (step.fromWeek < 1 || step.fromWeek > definition.durationWeeks) {
                        errors.add(
                            "'${exercise.name}' has a progression step outside the programme length."
                        )
                    }
                    if (step.toWeek < step.fromWeek || step.toWeek > definition.durationWeeks) {
                        errors.add(
                            "'${exercise.name}' has a progression step with an invalid week range."
                        )
                    }
                    if (step.fromWeek <= previousToWeek) {
                        errors.add("'${exercise.name}' has overlapping progression steps.")
                    }
                    if (step.target.mixesTargets) {
                        errors.add(
                            "A progression step of '${exercise.name}' counts repetitions and holds a " +
                                "duration at the same time. Use one of them."
                        )
                    }
                    previousToWeek = step.toWeek
                }
            }
        }
        if (workoutDays == 0) {
            errors.add("A plan needs at least one workout day.")
        }
        val missingDays = DayOfWeek.entries.filterNot { it.value in seenDays }
        if (missingDays.isNotEmpty()) {
            errors.add(
                "The plan has to define all seven weekdays. " +
                    "Missing: ${missingDays.joinToString(", ") { weekdayName(it.value) }}."
            )
        }
        if (exercises > WorkoutPlanRules.MAX_TOTAL_EXERCISES) {
            errors.add("A plan may hold at most ${WorkoutPlanRules.MAX_TOTAL_EXERCISES} exercises.")
        }
        return errors
    }

    /** A readable identifier for a new exercise. */
    fun suggestedExerciseId(name: String, taken: Set<String>): String =
        WorkoutPlanRules.suggestedExerciseId(name, taken)

    private fun updateDay(
        definition: WorkoutPlanDefinition,
        dayOfWeek: Int,
        transform: (PlanDayDefinition) -> PlanDayDefinition
    ): WorkoutPlanDefinition {
        val day = definition.dayFor(dayOfWeek) ?: return definition
        return replaceDay(definition, dayOfWeek, transform(day))
    }

    private fun replaceDay(
        definition: WorkoutPlanDefinition,
        dayOfWeek: Int,
        day: PlanDayDefinition
    ): WorkoutPlanDefinition = definition.copy(
        days = definition.days.map { if (it.dayOfWeek == dayOfWeek) day else it }
    )

    private fun weekdayName(dayOfWeek: Int): String =
        java.time.DayOfWeek.of(dayOfWeek).name.lowercase().replaceFirstChar { it.uppercase() }
}
