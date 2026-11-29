package com.fittrack.app.domain

/**
 * The rules that every workout plan has to follow.
 *
 * The editor and the JSON parser share these rules, so a plan that the editor accepts is also a
 * valid plan document, and a document that the parser accepts is also a plan that the editor can
 * save. The limits live here, so the two routes can never drift apart.
 */
object WorkoutPlanRules {
    const val MAX_FILE_BYTES = 512 * 1024
    const val MAX_DAYS = 7
    const val MAX_EXERCISES_PER_DAY = 30
    const val MAX_TOTAL_EXERCISES = 200
    const val MAX_DURATION_WEEKS = 104
    const val MAX_SETS = 100
    const val MAX_REPETITIONS = 1_000
    const val MAX_DURATION_SECONDS = 86_400
    const val MAX_REST_SECONDS = 3_600
    const val MAX_PLAN_NAME_LENGTH = 120
    const val MAX_DAY_NAME_LENGTH = 80
    const val MAX_EXERCISE_NAME_LENGTH = 80
    const val MAX_DESCRIPTION_LENGTH = 1_000
    const val MAX_EXERCISE_ID_LENGTH = 64

    /** The documented shape of an exercise identifier. */
    val exerciseIdPattern = Regex("^[a-z0-9][a-z0-9-]*$")

    /** True when the identifier can be used as the key of a plan document. */
    fun isValidExerciseId(id: String): Boolean = exerciseIdPattern.matches(id)

    /** The readable identifier of a new exercise, for example 'push-ups'. */
    fun suggestedExerciseId(name: String, taken: Set<String>): String {
        val base = name.trim().lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .ifBlank { "exercise" }
            .take(MAX_EXERCISE_ID_LENGTH)
        if (base !in taken) return base
        var suffix = 2
        while ("$base-$suffix" in taken) suffix++
        return "$base-$suffix"
    }
}
