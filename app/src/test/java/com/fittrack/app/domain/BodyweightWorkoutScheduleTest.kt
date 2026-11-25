package com.fittrack.app.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class BodyweightWorkoutScheduleTest {
    @Test
    fun allSevenWeekdaysAreRepresentedInMondayToSundayOrder() {
        val days = BodyweightWorkoutSchedule.days

        assertEquals(DayOfWeek.entries, days.map { it.dayOfWeek })
        assertEquals(
            listOf(
                "Push / Core",
                "Pull / Core",
                "Legs",
                "Walking / Mobility",
                "Full Body",
                "Skill / Core / Static Holds",
                "Full Rest"
            ),
            days.map { it.focus }
        )
        assertEquals(
            listOf(
                WorkoutDayKind.WORKOUT,
                WorkoutDayKind.WORKOUT,
                WorkoutDayKind.WORKOUT,
                WorkoutDayKind.WORKOUT,
                WorkoutDayKind.WORKOUT,
                WorkoutDayKind.WORKOUT,
                WorkoutDayKind.RECOVERY
            ),
            days.map { it.kind }
        )
    }

    @Test
    fun everyApprovedExerciseHasTheExpectedPrescription() {
        expectedExercises.forEach { (day, expected) ->
            assertEquals(
                "Exercises for $day",
                expected,
                BodyweightWorkoutSchedule.forDay(day).exercises
            )
        }
    }

    @Test
    fun everyPrescribedExerciseHasAStableUniqueIdWithinItsDay() {
        BodyweightWorkoutSchedule.days.forEach { day ->
            assertEquals(day.exercises.size, day.exercises.map { it.id }.distinct().size)
            day.exercises.forEach { exercise ->
                assertEquals(exercise.name, exercise.id)
            }
        }
    }

    @Test
    fun sundayIsRecoveryDayWithoutExercises() {
        val sunday = BodyweightWorkoutSchedule.forDay(DayOfWeek.SUNDAY)

        assertEquals(WorkoutDayKind.RECOVERY, sunday.kind)
        assertEquals("Full Rest", sunday.focus)
        assertTrue(sunday.exercises.isEmpty())
    }

    @Test
    fun scheduleRetrievalIsDeterministic() {
        val first = BodyweightWorkoutSchedule.forDay(DayOfWeek.WEDNESDAY)

        repeat(3) {
            assertSame(first, BodyweightWorkoutSchedule.forDay(DayOfWeek.WEDNESDAY))
        }
        assertEquals(
            expectedExercises.getValue(DayOfWeek.WEDNESDAY),
            first.exercises
        )
    }

    @Test
    fun weekdayLookupDoesNotShiftWithLocaleOrCalendarIndexing() {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-SA"))
            val dates = listOf(
                LocalDate.of(2026, 11, 23),
                LocalDate.of(2026, 11, 24),
                LocalDate.of(2026, 11, 25),
                LocalDate.of(2026, 11, 26),
                LocalDate.of(2026, 11, 27),
                LocalDate.of(2026, 11, 28),
                LocalDate.of(2026, 11, 29)
            )

            dates.forEachIndexed { index, date ->
                val expectedDay = DayOfWeek.entries[index]
                assertEquals(expectedDay, date.dayOfWeek)
                assertEquals(
                    expectedDay,
                    BodyweightWorkoutSchedule.forDay(date.dayOfWeek).dayOfWeek
                )
            }
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    private fun repetitions(
        name: String,
        sets: Int,
        repetitions: Int,
        detail: String? = null
    ) = WorkoutExercise(
        name,
        ExercisePrescription.Repetitions(
            sets = sets,
            repetitions = repetitions,
            detail = detail
        )
    )

    private fun duration(
        name: String,
        sets: Int?,
        amount: Int,
        unit: WorkoutTimeUnit,
        detail: String? = null
    ) = WorkoutExercise(
        name,
        ExercisePrescription.Duration(
            sets = sets,
            duration = WorkoutDuration(amount, unit),
            detail = detail
        )
    )

    private val expectedExercises: Map<DayOfWeek, List<WorkoutExercise>> = mapOf(
        DayOfWeek.MONDAY to listOf(
            repetitions("Push-ups", sets = 3, repetitions = 12),
            repetitions("Pike push-ups", sets = 3, repetitions = 8),
            repetitions("Diamond push-ups", sets = 2, repetitions = 8),
            duration("Plank", sets = 3, amount = 40, unit = WorkoutTimeUnit.SECONDS),
            repetitions("Dead bugs", sets = 3, repetitions = 12)
        ),
        DayOfWeek.TUESDAY to listOf(
            repetitions("Prone reverse snow angels", sets = 3, repetitions = 12),
            repetitions("Superman pulls", sets = 3, repetitions = 12),
            repetitions(
                "Prone Y-T-W raises",
                sets = 2,
                repetitions = 8,
                detail = "Each position"
            ),
            repetitions("Reverse crunches", sets = 3, repetitions = 12),
            duration(
                "Side plank",
                sets = 2,
                amount = 30,
                unit = WorkoutTimeUnit.SECONDS,
                detail = "Per side"
            )
        ),
        DayOfWeek.WEDNESDAY to listOf(
            repetitions("Bodyweight squats", sets = 3, repetitions = 15),
            repetitions("Reverse lunges", sets = 3, repetitions = 10, detail = "Per leg"),
            repetitions("Glute bridges", sets = 3, repetitions = 15),
            repetitions("Calf raises", sets = 3, repetitions = 20),
            duration("Wall sit", sets = 3, amount = 40, unit = WorkoutTimeUnit.SECONDS)
        ),
        DayOfWeek.THURSDAY to listOf(
            duration(
                "Brisk walk",
                sets = null,
                amount = 25,
                unit = WorkoutTimeUnit.MINUTES
            ),
            repetitions("Hip circles", sets = 2, repetitions = 10),
            repetitions("Cat-cow", sets = 2, repetitions = 12),
            repetitions(
                "World's greatest stretch",
                sets = 2,
                repetitions = 5,
                detail = "Per side"
            ),
            repetitions("Shoulder mobility", sets = 2, repetitions = 12)
        ),
        DayOfWeek.FRIDAY to listOf(
            repetitions("Push-ups", sets = 3, repetitions = 10),
            repetitions("Squats", sets = 3, repetitions = 15),
            repetitions("Reverse lunges", sets = 2, repetitions = 10, detail = "Per leg"),
            duration(
                "Mountain climbers",
                sets = 3,
                amount = 30,
                unit = WorkoutTimeUnit.SECONDS
            ),
            duration("Plank", sets = 3, amount = 40, unit = WorkoutTimeUnit.SECONDS)
        ),
        DayOfWeek.SATURDAY to listOf(
            duration("Bear hold", sets = 3, amount = 30, unit = WorkoutTimeUnit.SECONDS),
            duration(
                "Hollow body hold",
                sets = 3,
                amount = 25,
                unit = WorkoutTimeUnit.SECONDS
            ),
            duration(
                "Crow pose practice",
                sets = 3,
                amount = 15,
                unit = WorkoutTimeUnit.SECONDS
            ),
            duration(
                "Side plank",
                sets = 2,
                amount = 30,
                unit = WorkoutTimeUnit.SECONDS,
                detail = "Per side"
            ),
            duration(
                "Wall handstand hold",
                sets = 3,
                amount = 15,
                unit = WorkoutTimeUnit.SECONDS
            )
        ),
        DayOfWeek.SUNDAY to emptyList()
    )
}
