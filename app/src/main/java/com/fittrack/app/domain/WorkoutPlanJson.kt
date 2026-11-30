package com.fittrack.app.domain

import java.security.MessageDigest
import java.time.DayOfWeek

/** The outcome of reading a workout plan document. */
sealed interface WorkoutPlanParseResult {
    data class Valid(val plan: WorkoutPlanDefinition) : WorkoutPlanParseResult

    data class Invalid(val errors: List<String>) : WorkoutPlanParseResult
}

/**
 * The FitTrack workout plan format.
 *
 * A document is only accepted when the format identifier and the schema version match, every
 * required field is present, every value has the expected type, every one of the seven weekdays
 * is defined and the programme is internally consistent. Unknown members are rejected instead of
 * being dropped, so an imported file can never lose data silently.
 *
 * A weekday that the document does not define is an error and not a rest day, so an incomplete
 * schedule can never be imported and never hides a missing training day.
 *
 * The `order` of an exercise is one based in the document, while the position inside a plan is
 * zero based, so the document and the plan use the numbering that each of them expects.
 */
object WorkoutPlanJson {
    const val FORMAT_ID = "fittrack-workout"
    const val SCHEMA_VERSION = 1

    const val MAX_FILE_BYTES = WorkoutPlanRules.MAX_FILE_BYTES
    const val MAX_DAYS = WorkoutPlanRules.MAX_DAYS
    const val MAX_EXERCISES_PER_DAY = WorkoutPlanRules.MAX_EXERCISES_PER_DAY
    const val MAX_TOTAL_EXERCISES = WorkoutPlanRules.MAX_TOTAL_EXERCISES
    const val MAX_DURATION_WEEKS = WorkoutPlanRules.MAX_DURATION_WEEKS
    const val MAX_SETS = WorkoutPlanRules.MAX_SETS
    const val MAX_REPETITIONS = WorkoutPlanRules.MAX_REPETITIONS
    const val MAX_DURATION_SECONDS = WorkoutPlanRules.MAX_DURATION_SECONDS
    const val MAX_REST_SECONDS = WorkoutPlanRules.MAX_REST_SECONDS
    const val MAX_PLAN_NAME_LENGTH = WorkoutPlanRules.MAX_PLAN_NAME_LENGTH
    const val MAX_DAY_NAME_LENGTH = WorkoutPlanRules.MAX_DAY_NAME_LENGTH
    const val MAX_EXERCISE_NAME_LENGTH = WorkoutPlanRules.MAX_EXERCISE_NAME_LENGTH
    const val MAX_DESCRIPTION_LENGTH = WorkoutPlanRules.MAX_DESCRIPTION_LENGTH
    const val MAX_EXERCISE_ID_LENGTH = WorkoutPlanRules.MAX_EXERCISE_ID_LENGTH

    private val weekdayNames = mapOf(
        "MONDAY" to DayOfWeek.MONDAY,
        "TUESDAY" to DayOfWeek.TUESDAY,
        "WEDNESDAY" to DayOfWeek.WEDNESDAY,
        "THURSDAY" to DayOfWeek.THURSDAY,
        "FRIDAY" to DayOfWeek.FRIDAY,
        "SATURDAY" to DayOfWeek.SATURDAY,
        "SUNDAY" to DayOfWeek.SUNDAY
    )

    private val exerciseIdPattern = WorkoutPlanRules.exerciseIdPattern

    fun parse(text: String): WorkoutPlanParseResult {
        if (text.toByteArray(Charsets.UTF_8).size > MAX_FILE_BYTES) {
            return WorkoutPlanParseResult.Invalid(
                listOf("The file is larger than the supported maximum of $MAX_FILE_BYTES bytes.")
            )
        }
        val root = try {
            JsonParser.parse(text)
        } catch (error: JsonParseException) {
            return WorkoutPlanParseResult.Invalid(listOf("The file is not valid JSON: ${error.message}"))
        }
        return parseRoot(root)
    }

    private fun parseRoot(root: JsonValue): WorkoutPlanParseResult {
        val errors = ErrorList()
        val rootObject = root as? JsonValue.JsonObject
        if (rootObject == null) {
            return WorkoutPlanParseResult.Invalid(listOf("The document must be a JSON object."))
        }
        rejectUnknownMembers(rootObject, setOf("format", "version", "plan"), "", errors)

        val format = rootObject.entries["format"]
        if (format == null) {
            errors.add("format: a format identifier is required.")
        } else if (format !is JsonValue.JsonString) {
            errors.add("format: must be a string.")
        } else if (format.value != FORMAT_ID) {
            errors.add(
                "format: '$FORMAT_ID' is required but '${format.value}' was found. " +
                    "This file was not created for FitTrack."
            )
        }

        val version = rootObject.entries["version"]
        if (version == null) {
            errors.add("version: a schema version is required.")
        } else {
            val number = version as? JsonValue.JsonNumber
            val parsed = number?.toIntOrNull()
            when {
                number == null -> errors.add("version: must be a number.")
                parsed == null -> errors.add("version: must be a whole number.")
                parsed != SCHEMA_VERSION -> errors.add(
                    "version: schema version $parsed is not supported. " +
                        "This build of FitTrack reads version $SCHEMA_VERSION."
                )
            }
        }

        val planValue = rootObject.entries["plan"]
        if (planValue == null) {
            errors.add("plan: a plan object is required.")
            return errors.toResult()
        }
        val planObject = planValue as? JsonValue.JsonObject
        if (planObject == null) {
            errors.add("plan: must be an object.")
            return errors.toResult()
        }
        rejectUnknownMembers(
            planObject,
            setOf("name", "description", "durationWeeks", "days"),
            "plan",
            errors
        )

        val name = readString(planObject, "name", "plan.name", MAX_PLAN_NAME_LENGTH, errors, required = true)
        val description = readString(
            planObject,
            "description",
            "plan.description",
            MAX_DESCRIPTION_LENGTH,
            errors,
            required = false
        )
        val durationWeeksValue = readInt(
            planObject,
            "durationWeeks",
            "plan.durationWeeks",
            errors,
            required = true
        )
        val durationWeeks = durationWeeksValue?.takeIf { it in 1..MAX_DURATION_WEEKS }
        if (durationWeeksValue != null && durationWeeks == null) {
            errors.add(
                "plan.durationWeeks: must be between 1 and $MAX_DURATION_WEEKS but was $durationWeeksValue."
            )
        }

        val daysValue = planObject.entries["days"]
        if (daysValue == null) {
            errors.add("plan.days: a list of days is required.")
            return errors.toResult()
        }
        val daysArray = daysValue as? JsonValue.JsonArray
        if (daysArray == null) {
            errors.add("plan.days: must be a list.")
            return errors.toResult()
        }
        if (daysArray.items.isEmpty()) {
            errors.add("plan.days: at least one day is required.")
        }
        if (daysArray.items.size > MAX_DAYS) {
            errors.add("plan.days: at most $MAX_DAYS days are supported but ${daysArray.items.size} were found.")
        }

        val days = ArrayList<PlanDayDefinition>(daysArray.items.size)
        val seenWeekdays = HashMap<Int, Int>()
        var totalExercises = 0
        daysArray.items.forEachIndexed { index, item ->
            val path = "plan.days[$index]"
            val dayObject = item as? JsonValue.JsonObject
            if (dayObject == null) {
                errors.add("$path: must be an object.")
                return@forEachIndexed
            }
            rejectUnknownMembers(
                dayObject,
                setOf("day", "name", "type", "exercises"),
                path,
                errors
            )

            val dayName = readString(dayObject, "day", "$path.day", MAX_DAY_NAME_LENGTH, errors, required = true)
            val dayOfWeek = dayName?.uppercase()?.let { weekdayNames[it] }
            if (dayName != null && dayOfWeek == null) {
                errors.add("$path.day: '$dayName' is not a weekday. Use MONDAY to SUNDAY.")
            } else if (dayOfWeek != null) {
                val previous = seenWeekdays.put(dayOfWeek.value, index)
                if (previous != null) {
                    errors.add(
                        "$path.day: ${dayName?.uppercase()} is already defined by plan.days[$previous]."
                    )
                }
            }

            val label = readString(dayObject, "name", "$path.name", MAX_DAY_NAME_LENGTH, errors, required = false)
            val typeValue = readString(dayObject, "type", "$path.type", 32, errors, required = true)
            val type = when (typeValue?.uppercase()) {
                "EXERCISE" -> DayType.EXERCISE
                "REST" -> DayType.REST
                null -> null
                else -> {
                    errors.add("$path.type: '$typeValue' is not supported. Use EXERCISE or REST.")
                    null
                }
            }

            val exercisesValue = dayObject.entries["exercises"]
            if (exercisesValue == null) {
                errors.add("$path.exercises: a list of exercises is required.")
                return@forEachIndexed
            }
            val exercisesArray = exercisesValue as? JsonValue.JsonArray
            if (exercisesArray == null) {
                errors.add("$path.exercises: must be a list.")
                return@forEachIndexed
            }
            if (exercisesArray.items.size > MAX_EXERCISES_PER_DAY) {
                errors.add(
                    "$path.exercises: at most $MAX_EXERCISES_PER_DAY exercises per day are supported " +
                        "but ${exercisesArray.items.size} were found."
                )
            }
            totalExercises += exercisesArray.items.size

            val exercises = readExercises(exercisesArray, path, durationWeeks, errors)
            if (type == DayType.REST && exercises.isNotEmpty()) {
                errors.add("$path.exercises: a REST day must not list exercises.")
            }
            if (type == DayType.EXERCISE && exercises.isEmpty() && exercisesArray.items.isEmpty()) {
                errors.add("$path.exercises: an EXERCISE day needs at least one exercise.")
            }

            if (dayOfWeek != null) {
                days.add(
                    PlanDayDefinition(
                        dayOfWeek = dayOfWeek.value,
                        name = label?.takeIf { it.isNotBlank() }
                            ?: if (type == DayType.REST) "Rest" else "Workout",
                        type = type ?: DayType.EXERCISE,
                        exercises = exercises
                    )
                )
            }
        }

        if (totalExercises > MAX_TOTAL_EXERCISES) {
            errors.add("plan.days: at most $MAX_TOTAL_EXERCISES exercises per plan are supported but $totalExercises were found.")
        }
        if (days.isNotEmpty() && days.none { it.type == DayType.EXERCISE }) {
            errors.add("plan.days: a plan needs at least one EXERCISE day.")
        }
        val missingWeekdays = DayOfWeek.entries.filterNot { day ->
            days.any { it.dayOfWeek == day.value }
        }
        if (missingWeekdays.isNotEmpty()) {
            errors.add(
                "plan.days: the plan has to define all seven weekdays. " +
                    "Missing: ${missingWeekdays.joinToString(", ") { weekdayLabel(it) }}."
            )
        }

        if (errors.hasErrors()) return errors.toResult()

        val weeks = durationWeeks ?: 1
        val plan = WorkoutPlanDefinition(
            name = name.orEmpty(),
            description = description,
            durationWeeks = weeks,
            days = days.sortedBy { it.dayOfWeek }
        )
        return WorkoutPlanParseResult.Valid(plan)
    }

    private fun readExercises(
        array: JsonValue.JsonArray,
        dayPath: String,
        durationWeeks: Int?,
        errors: ErrorList
    ): List<PlanExerciseDefinition> {
        val exercises = ArrayList<PlanExerciseDefinition>(array.items.size)
        val seenIds = HashMap<String, Int>()
        val seenOrders = HashMap<Int, Int>()
        array.items.forEachIndexed { index, item ->
            val path = "$dayPath.exercises[$index]"
            val exerciseObject = item as? JsonValue.JsonObject
            if (exerciseObject == null) {
                errors.add("$path: must be an object.")
                return@forEachIndexed
            }
            rejectUnknownMembers(
                exerciseObject,
                setOf(
                    "id",
                    "name",
                    "description",
                    "sets",
                    "reps",
                    "durationSeconds",
                    "restSeconds",
                    "order",
                    "progression"
                ),
                path,
                errors
            )

            val id = readString(exerciseObject, "id", "$path.id", MAX_EXERCISE_ID_LENGTH, errors, required = true)
            if (id != null) {
                if (!exerciseIdPattern.matches(id)) {
                    errors.add(
                        "$path.id: '$id' is not a valid identifier. " +
                            "Use lowercase letters, digits and dashes, for example 'push-ups'."
                    )
                }
                val previous = seenIds.put(id, index)
                if (previous != null) {
                    errors.add("$path.id: '$id' is already used by ${dayPath}.exercises[$previous].")
                }
            }

            val name = readString(
                exerciseObject,
                "name",
                "$path.name",
                MAX_EXERCISE_NAME_LENGTH,
                errors,
                required = true
            )
            val description = readString(
                exerciseObject,
                "description",
                "$path.description",
                MAX_DESCRIPTION_LENGTH,
                errors,
                required = false
            )
            val sets = readBoundedInt(exerciseObject, "sets", "$path.sets", 1, MAX_SETS, errors)
            val repetitions = readBoundedInt(exerciseObject, "reps", "$path.reps", 1, MAX_REPETITIONS, errors)
            val durationSeconds = readBoundedInt(
                exerciseObject,
                "durationSeconds",
                "$path.durationSeconds",
                1,
                MAX_DURATION_SECONDS,
                errors
            )
            val restSeconds = readBoundedInt(
                exerciseObject,
                "restSeconds",
                "$path.restSeconds",
                0,
                MAX_REST_SECONDS,
                errors
            )
            val order = readBoundedInt(exerciseObject, "order", "$path.order", 1, MAX_DAYS * MAX_EXERCISES_PER_DAY, errors)
            if (order != null) {
                val previous = seenOrders.put(order, index)
                if (previous != null) {
                    errors.add("$path.order: $order is already used by ${dayPath}.exercises[$previous].")
                }
            }

            if (repetitions != null && durationSeconds != null) {
                errors.add("$path: use either reps or durationSeconds, not both.")
            }
            val hasRepetitionsKey = exerciseObject.entries.containsKey("reps")
            val hasDurationKey = exerciseObject.entries.containsKey("durationSeconds")
            if (!hasRepetitionsKey && !hasDurationKey) {
                errors.add("$path: a target is required, add reps or durationSeconds.")
            } else if (sets != null && repetitions == null && durationSeconds == null) {
                errors.add("$path: sets needs a target, add reps or durationSeconds.")
            }

            val progression = readProgression(exerciseObject, path, durationWeeks, repetitions != null, durationSeconds != null, errors)

            exercises.add(
                PlanExerciseDefinition(
                    id = id.orEmpty(),
                    name = name.orEmpty(),
                    description = description,
                    restSeconds = restSeconds,
                    target = ExerciseTarget(
                        sets = sets,
                        repetitions = repetitions,
                        durationSeconds = durationSeconds
                    ),
                    position = (order ?: index + 1) - 1,
                    progression = progression
                )
            )
        }
        return exercises.sortedBy { it.position }
    }

    private fun readProgression(
        exerciseObject: JsonValue.JsonObject,
        path: String,
        durationWeeks: Int?,
        baseUsesRepetitions: Boolean,
        baseUsesDuration: Boolean,
        errors: ErrorList
    ): List<ProgressionStep> {
        val value = exerciseObject.entries["progression"] ?: return emptyList()
        val array = value as? JsonValue.JsonArray
        if (array == null) {
            errors.add("$path.progression: must be a list.")
            return emptyList()
        }
        val steps = ArrayList<ProgressionStep>(array.items.size)
        array.items.forEachIndexed { index, item ->
            val stepPath = "$path.progression[$index]"
            val stepObject = item as? JsonValue.JsonObject
            if (stepObject == null) {
                errors.add("$stepPath: must be an object.")
                return@forEachIndexed
            }
            rejectUnknownMembers(
                stepObject,
                setOf("fromWeek", "toWeek", "sets", "reps", "durationSeconds"),
                stepPath,
                errors
            )
            val fromWeek = readInt(stepObject, "fromWeek", "$stepPath.fromWeek", errors, required = true)
            val toWeek = readInt(stepObject, "toWeek", "$stepPath.toWeek", errors, required = false)
                ?: fromWeek
            if (fromWeek != null) {
                val weeks = durationWeeks ?: MAX_DURATION_WEEKS
                if (fromWeek < 1 || fromWeek > weeks) {
                    errors.add("$stepPath.fromWeek: must be between 1 and $weeks but was $fromWeek.")
                }
                if (toWeek != null && (toWeek < fromWeek || toWeek > weeks)) {
                    errors.add(
                        "$stepPath.toWeek: must be between $fromWeek and $weeks but was $toWeek."
                    )
                }
            }
            val sets = readBoundedInt(stepObject, "sets", "$stepPath.sets", 1, MAX_SETS, errors)
            val repetitions = readBoundedInt(stepObject, "reps", "$stepPath.reps", 1, MAX_REPETITIONS, errors)
            val durationSeconds = readBoundedInt(
                stepObject,
                "durationSeconds",
                "$stepPath.durationSeconds",
                1,
                MAX_DURATION_SECONDS,
                errors
            )
            if (repetitions != null && durationSeconds != null) {
                errors.add("$stepPath: use either reps or durationSeconds, not both.")
            }
            if (repetitions == null && durationSeconds == null) {
                errors.add("$stepPath: a target is required, add sets, reps or durationSeconds.")
            }
            if (repetitions != null && baseUsesDuration) {
                errors.add("$stepPath: this exercise is measured in a duration, use durationSeconds here.")
            }
            if (durationSeconds != null && baseUsesRepetitions) {
                errors.add("$stepPath: this exercise is measured in repetitions, use reps here.")
            }
            steps.add(
                ProgressionStep(
                    fromWeek = fromWeek ?: 1,
                    toWeek = toWeek ?: fromWeek ?: 1,
                    target = ExerciseTarget(
                        sets = sets,
                        repetitions = repetitions,
                        durationSeconds = durationSeconds
                    )
                )
            )
        }
        val sorted = steps.sortedBy { it.fromWeek }
        for (index in 1 until sorted.size) {
            val previous = sorted[index - 1]
            val current = sorted[index]
            if (current.fromWeek <= previous.toWeek) {
                errors.add(
                    "$path.progression: weeks ${current.fromWeek} to ${current.toWeek} overlap with " +
                        "weeks ${previous.fromWeek} to ${previous.toWeek}."
                )
            }
        }
        return sorted
    }

    private fun rejectUnknownMembers(
        obj: JsonValue.JsonObject,
        allowed: Set<String>,
        path: String,
        errors: ErrorList
    ) {
        val prefix = if (path.isEmpty()) "" else "$path."
        obj.entries.keys.filterNot { it in allowed }.forEach { unknown ->
            errors.add("$prefix$unknown: is not part of the FitTrack workout plan format.")
        }
    }

    private fun readString(
        obj: JsonValue.JsonObject,
        key: String,
        path: String,
        maxLength: Int,
        errors: ErrorList,
        required: Boolean
    ): String? {
        val value = obj.entries[key]
        if (value == null) {
            if (required) errors.add("$path: is required.")
            return null
        }
        if (value !is JsonValue.JsonString) {
            errors.add("$path: must be a string.")
            return null
        }
        if (value.value.isBlank()) {
            errors.add("$path: must not be empty.")
            return null
        }
        if (value.value.length > maxLength) {
            errors.add("$path: must be at most $maxLength characters but was ${value.value.length}.")
            return null
        }
        return value.value
    }

    private fun readInt(
        obj: JsonValue.JsonObject,
        key: String,
        path: String,
        errors: ErrorList,
        required: Boolean
    ): Int? {
        val value = obj.entries[key]
        if (value == null) {
            if (required) errors.add("$path: is required.")
            return null
        }
        val number = value as? JsonValue.JsonNumber
        if (number == null) {
            errors.add("$path: must be a number.")
            return null
        }
        val parsed = number.toIntOrNull()
        if (parsed == null) {
            errors.add("$path: must be a whole number.")
            return null
        }
        return parsed
    }

    private fun readBoundedInt(
        obj: JsonValue.JsonObject,
        key: String,
        path: String,
        min: Int,
        max: Int,
        errors: ErrorList
    ): Int? {
        val value = readInt(obj, key, path, errors, required = false) ?: return null
        if (value < min || value > max) {
            errors.add("$path: must be between $min and $max but was $value.")
            return null
        }
        return value
    }

    /** A stable fingerprint of a plan, used to recognise a duplicate submission. */
    fun fingerprint(plan: WorkoutPlanDefinition): String =
        sha256(canonicalJson(plan))

    /** A stable fingerprint of a raw document, used to recognise a duplicate invalid file. */
    fun textFingerprint(text: String): String = sha256(text)

    private fun sha256(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        return digest.digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }
    }

    /** Writes a plan back into the FitTrack format. The output is stable and can be re-imported. */
    fun canonicalJson(plan: WorkoutPlanDefinition): String {
        val days = plan.days.sortedBy { it.dayOfWeek }.joinToString(",") { day ->
            val exercises = day.exercises.sortedBy { it.position }.joinToString(",") { exercise ->
                val members = ArrayList<String>()
                members.add("\"id\":${quote(exercise.id)}")
                members.add("\"name\":${quote(exercise.name)}")
                exercise.description?.let { members.add("\"description\":${quote(it)}") }
                exercise.target.sets?.let { members.add("\"sets\":$it") }
                exercise.target.repetitions?.let { members.add("\"reps\":$it") }
                exercise.target.durationSeconds?.let { members.add("\"durationSeconds\":$it") }
                exercise.restSeconds?.let { members.add("\"restSeconds\":$it") }
                members.add("\"order\":${exercise.position + 1}")
                val steps = exercise.progression.joinToString(",") { step ->
                    val stepMembers = ArrayList<String>()
                    stepMembers.add("\"fromWeek\":${step.fromWeek}")
                    stepMembers.add("\"toWeek\":${step.toWeek}")
                    step.target.sets?.let { stepMembers.add("\"sets\":$it") }
                    step.target.repetitions?.let { stepMembers.add("\"reps\":$it") }
                    step.target.durationSeconds?.let { stepMembers.add("\"durationSeconds\":$it") }
                    stepMembers.joinToString(",", prefix = "{", postfix = "}")
                }
                members.add("\"progression\":[$steps]")
                members.joinToString(",", prefix = "{", postfix = "}")
            }
            val dayMembers = listOf(
                "\"day\":${quote(dayOfWeekName(day.dayOfWeek))}",
                "\"name\":${quote(day.name)}",
                "\"type\":${quote(day.type.name)}",
                "\"exercises\":[$exercises]"
            )
            dayMembers.joinToString(",", prefix = "{", postfix = "}")
        }
        val planMembers = ArrayList<String>()
        planMembers.add("\"name\":${quote(plan.name)}")
        plan.description?.let { planMembers.add("\"description\":${quote(it)}") }
        planMembers.add("\"durationWeeks\":${plan.durationWeeks}")
        planMembers.add("\"days\":[$days]")
        val root = listOf(
            "\"format\":${quote(FORMAT_ID)}",
            "\"version\":$SCHEMA_VERSION",
            "\"plan\":${planMembers.joinToString(",", prefix = "{", postfix = "}")}"
        )
        return root.joinToString(",", prefix = "{", postfix = "}")
    }

    fun dayOfWeekName(dayOfWeek: Int): String =
        DayOfWeek.of(dayOfWeek).name.uppercase()

    /** A readable weekday name for a validation message. */
    private fun weekdayLabel(day: DayOfWeek): String =
        day.name.lowercase().replaceFirstChar { it.uppercase() }

    private fun quote(value: String): String = buildString {
        append('"')
        value.forEach { character ->
            when (character) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (character.code < 0x20) {
                    append("\\u").append("%04x".format(character.code))
                } else {
                    append(character)
                }
            }
        }
        append('"')
    }

    private class ErrorList {
        private val messages = ArrayList<String>()

        fun add(message: String) {
            messages.add(message)
        }

        fun hasErrors(): Boolean = messages.isNotEmpty()

        fun toResult(): WorkoutPlanParseResult = WorkoutPlanParseResult.Invalid(messages.toList())
    }
}
