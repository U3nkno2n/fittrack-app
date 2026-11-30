package com.fittrack.app.domain

import com.fittrack.app.domain.DayType
import com.fittrack.app.domain.ExerciseTarget
import com.fittrack.app.domain.PlanDayDefinition
import com.fittrack.app.domain.PlanExerciseDefinition
import com.fittrack.app.domain.WorkoutPlanDefinition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutPlanJsonTest {
    @Test
    fun readsTheDocumentedExample() {
        val result = WorkoutPlanJson.parse(VALID_PLAN)

        val plan = (result as WorkoutPlanParseResult.Valid).plan
        assertEquals("Progressive Bodyweight Programme", plan.name)
        assertEquals(8, plan.durationWeeks)
        assertEquals(7, plan.days.size)
        val monday = plan.dayFor(1)!!
        assertEquals(DayType.EXERCISE, monday.type)
        assertEquals("Push and Core", monday.name)
        assertEquals(2, monday.exercises.size)
        val pushUps = monday.exercises[0]
        assertEquals("push-ups", pushUps.id)
        assertEquals(3, pushUps.target.sets)
        assertEquals(12, pushUps.target.repetitions)
        val plank = monday.exercises[1]
        assertEquals(40, plank.target.durationSeconds)
        assertNull(plank.target.repetitions)
    }

    @Test
    fun rejectsAPlanThatDoesNotDefineEveryWeekday() {
        val incomplete = VALID_PLAN.replace(
            Regex(""",\s*\{\s*"day": "SUNDAY"[\s\S]*?\}"""),
            ""
        )

        val result = WorkoutPlanJson.parse(incomplete)

        val errors = (result as WorkoutPlanParseResult.Invalid).errors
        assertTrue(errors.any { it.contains("all seven weekdays") && it.contains("Sunday") })
    }

    @Test
    fun rejectsAPlanThatOnlyDescribesSunday() {
        val result = WorkoutPlanJson.parse(
            """
            {
              "format": "fittrack-workout",
              "version": 1,
              "plan": {
                "name": "Sunday only",
                "durationWeeks": 4,
                "days": [
                  {
                    "day": "SUNDAY",
                    "name": "Full Rest",
                    "type": "REST",
                    "exercises": []
                  }
                ]
              }
            }
            """.trimIndent()
        )

        val errors = (result as WorkoutPlanParseResult.Invalid).errors
        assertTrue(errors.any { it.contains("all seven weekdays") })
        assertTrue(errors.any { it.contains("Monday") })
    }

    @Test
    fun rejectsAnUnknownFormatIdentifier() {
        val result = WorkoutPlanJson.parse(VALID_PLAN.replace("fittrack-workout", "other-tool"))

        val errors = (result as WorkoutPlanParseResult.Invalid).errors
        assertTrue(errors.any { it.contains("fittrack-workout") })
    }

    @Test
    fun rejectsAnUnsupportedSchemaVersion() {
        val result = WorkoutPlanJson.parse(VALID_PLAN.replace("\"version\": 1", "\"version\": 2"))

        val errors = (result as WorkoutPlanParseResult.Invalid).errors
        assertTrue(errors.any { it.contains("schema version 2") })
    }

    @Test
    fun rejectsAMissingPlan() {
        val result = WorkoutPlanJson.parse("""{"format":"fittrack-workout","version":1}""")

        val errors = (result as WorkoutPlanParseResult.Invalid).errors
        assertTrue(errors.any { it.startsWith("plan:") })
    }

    @Test
    fun rejectsMalformedJson() {
        val result = WorkoutPlanJson.parse("{not json")

        val errors = (result as WorkoutPlanParseResult.Invalid).errors
        assertEquals(1, errors.size)
        assertTrue(errors.first().contains("not valid JSON"))
    }

    @Test
    fun rejectsAMissingRequiredField() {
        val result = WorkoutPlanJson.parse(
            """{"format":"fittrack-workout","version":1,"plan":{"days":[]}}"""
        )

        val errors = (result as WorkoutPlanParseResult.Invalid).errors
        assertTrue(errors.any { it.startsWith("plan.name:") })
        assertTrue(errors.any { it.startsWith("plan.durationWeeks:") })
    }

    @Test
    fun rejectsWrongDataTypes() {
        val result = WorkoutPlanJson.parse(
            """{"format":"fittrack-workout","version":1,"plan":{"name":5,"durationWeeks":"8","days":[]}}"""
        )

        val errors = (result as WorkoutPlanParseResult.Invalid).errors
        assertTrue(errors.any { it.startsWith("plan.name:") })
        assertTrue(errors.any { it.startsWith("plan.durationWeeks:") })
    }

    @Test
    fun rejectsDuplicateExerciseIdentifiersInsideADay() {
        val result = WorkoutPlanJson.parse(
            """
            {
              "format": "fittrack-workout",
              "version": 1,
              "plan": {
                "name": "Duplicate ids",
                "durationWeeks": 4,
                "days": [
                  {
                    "day": "MONDAY",
                    "type": "EXERCISE",
                    "exercises": [
                      {"id": "push-ups", "name": "Push-ups", "sets": 3, "reps": 10},
                      {"id": "push-ups", "name": "Push-ups again", "sets": 3, "reps": 8}
                    ]
                  }
                ]
              }
            }
            """.trimIndent()
        )

        val errors = (result as WorkoutPlanParseResult.Invalid).errors
        assertTrue(errors.any { it.contains("already used") })
    }

    @Test
    fun rejectsDuplicateWeekdays() {
        val result = WorkoutPlanJson.parse(
            """
            {
              "format": "fittrack-workout",
              "version": 1,
              "plan": {
                "name": "Duplicate days",
                "durationWeeks": 4,
                "days": [
                  {"day": "MONDAY", "type": "EXERCISE", "exercises": [{"id": "a", "name": "A", "sets": 1, "reps": 1}]},
                  {"day": "MONDAY", "type": "REST", "exercises": []}
                ]
              }
            }
            """.trimIndent()
        )

        val errors = (result as WorkoutPlanParseResult.Invalid).errors
        assertTrue(errors.any { it.contains("already defined") })
    }

    @Test
    fun rejectsAnInvalidWeekday() {
        val result = WorkoutPlanJson.parse(
            """
            {
              "format": "fittrack-workout",
              "version": 1,
              "plan": {
                "name": "Bad day",
                "durationWeeks": 4,
                "days": [{"day": "FUNDAY", "type": "REST", "exercises": []}]
              }
            }
            """.trimIndent()
        )

        val errors = (result as WorkoutPlanParseResult.Invalid).errors
        assertTrue(errors.any { it.contains("not a weekday") })
    }

    @Test
    fun rejectsNonPositiveTargets() {
        val result = WorkoutPlanJson.parse(
            """
            {
              "format": "fittrack-workout",
              "version": 1,
              "plan": {
                "name": "Bad target",
                "durationWeeks": 4,
                "days": [
                  {
                    "day": "MONDAY",
                    "type": "EXERCISE",
                    "exercises": [{"id": "a", "name": "A", "sets": 0, "reps": 5}]
                  }
                ]
              }
            }
            """.trimIndent()
        )

        val errors = (result as WorkoutPlanParseResult.Invalid).errors
        assertTrue(errors.any { it.contains("sets") })
    }

    @Test
    fun rejectsAnExerciseWithoutATarget() {
        val result = WorkoutPlanJson.parse(
            """
            {
              "format": "fittrack-workout",
              "version": 1,
              "plan": {
                "name": "No target",
                "durationWeeks": 4,
                "days": [
                  {
                    "day": "MONDAY",
                    "type": "EXERCISE",
                    "exercises": [{"id": "a", "name": "A"}]
                  }
                ]
              }
            }
            """.trimIndent()
        )

        val errors = (result as WorkoutPlanParseResult.Invalid).errors
        assertTrue(errors.any { it.contains("a target is required") })
    }

    @Test
    fun rejectsRepetitionsAndDurationAtTheSameTime() {
        val result = WorkoutPlanJson.parse(
            """
            {
              "format": "fittrack-workout",
              "version": 1,
              "plan": {
                "name": "Mixed target",
                "durationWeeks": 4,
                "days": [
                  {
                    "day": "MONDAY",
                    "type": "EXERCISE",
                    "exercises": [{"id": "a", "name": "A", "reps": 5, "durationSeconds": 30}]
                  }
                ]
              }
            }
            """.trimIndent()
        )

        val errors = (result as WorkoutPlanParseResult.Invalid).errors
        assertTrue(errors.any { it.contains("not both") })
    }

    @Test
    fun rejectsARestDayWithExercises() {
        val result = WorkoutPlanJson.parse(
            """
            {
              "format": "fittrack-workout",
              "version": 1,
              "plan": {
                "name": "Busy rest day",
                "durationWeeks": 4,
                "days": [
                  {
                    "day": "SUNDAY",
                    "type": "REST",
                    "exercises": [{"id": "a", "name": "A", "sets": 1, "reps": 1}]
                  },
                  {
                    "day": "MONDAY",
                    "type": "EXERCISE",
                    "exercises": [{"id": "b", "name": "B", "sets": 1, "reps": 1}]
                  }
                ]
              }
            }
            """.trimIndent()
        )

        val errors = (result as WorkoutPlanParseResult.Invalid).errors
        assertTrue(errors.any { it.contains("REST day must not list exercises") })
    }

    @Test
    fun rejectsAWorkoutDayWithoutExercises() {
        val result = WorkoutPlanJson.parse(
            """
            {
              "format": "fittrack-workout",
              "version": 1,
              "plan": {
                "name": "Empty workout day",
                "durationWeeks": 4,
                "days": [{"day": "MONDAY", "type": "EXERCISE", "exercises": []}]
              }
            }
            """.trimIndent()
        )

        val errors = (result as WorkoutPlanParseResult.Invalid).errors
        assertTrue(errors.any { it.contains("at least one exercise") })
    }

    @Test
    fun rejectsAPlanWithoutAWorkoutDay() {
        val result = WorkoutPlanJson.parse(
            """
            {
              "format": "fittrack-workout",
              "version": 1,
              "plan": {
                "name": "Only rest",
                "durationWeeks": 4,
                "days": [{"day": "SUNDAY", "type": "REST", "exercises": []}]
              }
            }
            """.trimIndent()
        )

        val errors = (result as WorkoutPlanParseResult.Invalid).errors
        assertTrue(errors.any { it.contains("at least one EXERCISE day") })
    }

    @Test
    fun rejectsUnknownMembersInsteadOfDroppingThem() {
        val result = WorkoutPlanJson.parse(
            """
            {
              "format": "fittrack-workout",
              "version": 1,
              "plan": {
                "name": "Extra field",
                "durationWeeks": 4,
                "days": [
                  {
                    "day": "MONDAY",
                    "type": "EXERCISE",
                    "exercises": [{"id": "a", "name": "A", "sets": 1, "reps": 1, "colour": "red"}]
                  }
                ]
              }
            }
            """.trimIndent()
        )

        val errors = (result as WorkoutPlanParseResult.Invalid).errors
        assertTrue(errors.any { it.contains("colour") })
    }

    @Test
    fun rejectsProgressionOutsideTheProgramme() {
        val result = WorkoutPlanJson.parse(
            """
            {
              "format": "fittrack-workout",
              "version": 1,
              "plan": {
                "name": "Long progression",
                "durationWeeks": 4,
                "days": [
                  {
                    "day": "MONDAY",
                    "type": "EXERCISE",
                    "exercises": [
                      {
                        "id": "a", "name": "A", "sets": 1, "reps": 5,
                        "progression": [{"fromWeek": 6, "toWeek": 8, "reps": 10}]
                      }
                    ]
                  }
                ]
              }
            }
            """.trimIndent()
        )

        val errors = (result as WorkoutPlanParseResult.Invalid).errors
        assertTrue(errors.any { it.contains("fromWeek") })
    }

    @Test
    fun rejectsOverlappingProgressionSteps() {
        val result = WorkoutPlanJson.parse(
            """
            {
              "format": "fittrack-workout",
              "version": 1,
              "plan": {
                "name": "Overlapping progression",
                "durationWeeks": 8,
                "days": [
                  {
                    "day": "MONDAY",
                    "type": "EXERCISE",
                    "exercises": [
                      {
                        "id": "a", "name": "A", "sets": 1, "reps": 5,
                        "progression": [
                          {"fromWeek": 1, "toWeek": 4, "reps": 10},
                          {"fromWeek": 3, "toWeek": 6, "reps": 12}
                        ]
                      }
                    ]
                  }
                ]
              }
            }
            """.trimIndent()
        )

        val errors = (result as WorkoutPlanParseResult.Invalid).errors
        assertTrue(errors.any { it.contains("overlap") })
    }

    @Test
    fun rejectsAFileThatIsTooLarge() {
        val padding = "x".repeat(WorkoutPlanJson.MAX_FILE_BYTES)
        val result = WorkoutPlanJson.parse("""{"padding":"$padding"}""")

        val errors = (result as WorkoutPlanParseResult.Invalid).errors
        assertTrue(errors.any { it.contains("larger than") })
    }

    @Test
    fun rejectsTooManyExercisesInOneDay() {
        val exercises = (1..(WorkoutPlanJson.MAX_EXERCISES_PER_DAY + 1)).joinToString(",") {
            """{"id":"e$it","name":"E$it","sets":1,"reps":1}"""
        }
        val result = WorkoutPlanJson.parse(
            """
            {
              "format": "fittrack-workout",
              "version": 1,
              "plan": {
                "name": "Too many",
                "durationWeeks": 4,
                "days": [{"day": "MONDAY", "type": "EXERCISE", "exercises": [$exercises]}]
              }
            }
            """.trimIndent()
        )

        val errors = (result as WorkoutPlanParseResult.Invalid).errors
        assertTrue(errors.any { it.contains("at most") })
    }

    @Test
    fun theCanonicalDocumentCanBeReadAgain() {
        val original = (WorkoutPlanJson.parse(VALID_PLAN) as WorkoutPlanParseResult.Valid).plan
        val canonical = WorkoutPlanJson.canonicalJson(original)

        val reread = WorkoutPlanJson.parse(canonical)
        assertTrue(reread is WorkoutPlanParseResult.Valid)
        assertEquals(original, (reread as WorkoutPlanParseResult.Valid).plan)
    }

    @Test
    fun aPlanThatWasBuiltInTheAppCanBeWrittenAndReadAgain() {
        val original = WorkoutPlanDefinition(
            name = "Edited plan",
            description = null,
            durationWeeks = 4,
            days = listOf(
                PlanDayDefinition(
                    dayOfWeek = 1,
                    name = "Push",
                    type = DayType.EXERCISE,
                    exercises = listOf(
                        PlanExerciseDefinition(
                            id = "push-ups",
                            name = "Push-ups",
                            target = ExerciseTarget(sets = 3, repetitions = 12),
                            position = 0
                        ),
                        PlanExerciseDefinition(
                            id = "plank",
                            name = "Plank",
                            target = ExerciseTarget(sets = 3, durationSeconds = 40),
                            position = 1
                        )
                    )
                )
            ) + (2..7).map { day ->
                PlanDayDefinition(
                    dayOfWeek = day,
                    name = "Rest",
                    type = DayType.REST,
                    exercises = emptyList()
                )
            }
        )

        val reread = WorkoutPlanJson.parse(WorkoutPlanJson.canonicalJson(original))

        assertTrue(reread is WorkoutPlanParseResult.Valid)
        assertEquals(original, (reread as WorkoutPlanParseResult.Valid).plan)
    }

    @Test
    fun theOrderOfAnExerciseIsOneBasedInTheDocument() {
        val plan = (WorkoutPlanJson.parse(VALID_PLAN) as WorkoutPlanParseResult.Valid).plan
        val document = WorkoutPlanJson.canonicalJson(plan)

        assertTrue(document.contains("\"order\":1"))
        assertFalse(document.contains("\"order\":0"))
    }

    @Test
    fun theFingerprintIsStableForTheSamePlan() {
        val first = (WorkoutPlanJson.parse(VALID_PLAN) as WorkoutPlanParseResult.Valid).plan
        val second = (WorkoutPlanJson.parse(VALID_PLAN) as WorkoutPlanParseResult.Valid).plan

        assertEquals(WorkoutPlanJson.fingerprint(first), WorkoutPlanJson.fingerprint(second))
    }

    @Test
    fun theFingerprintChangesWithThePlan() {
        val first = (WorkoutPlanJson.parse(VALID_PLAN) as WorkoutPlanParseResult.Valid).plan
        val second = (WorkoutPlanJson.parse(VALID_PLAN.replace("\"reps\": 12", "\"reps\": 14")) as WorkoutPlanParseResult.Valid).plan

        assertTrue(WorkoutPlanJson.fingerprint(first) != WorkoutPlanJson.fingerprint(second))
    }

    @Test
    fun reportsEveryProblemOfADocumentAtOnce() {
        val result = WorkoutPlanJson.parse(
            """
            {
              "format": "other",
              "version": 9,
              "plan": {"name": "", "durationWeeks": 0, "days": []}
            }
            """.trimIndent()
        )

        val errors = (result as WorkoutPlanParseResult.Invalid).errors
        assertTrue(errors.size >= 4)
        assertNotNull(errors.firstOrNull { it.contains("format") })
        assertTrue(errors.any { it.contains("version") })
        assertTrue(errors.any { it.contains("durationWeeks") })
    }

    companion object {
        val VALID_PLAN = """
            {
              "format": "fittrack-workout",
              "version": 1,
              "plan": {
                "name": "Progressive Bodyweight Programme",
                "description": "Eight weeks of push, pull and legs work.",
                "durationWeeks": 8,
                "days": [
                  {
                    "day": "MONDAY",
                    "name": "Push and Core",
                    "type": "EXERCISE",
                    "exercises": [
                      {
                        "id": "push-ups",
                        "name": "Push-ups",
                        "description": "Keep the elbows close to the body.",
                        "sets": 3,
                        "reps": 12,
                        "restSeconds": 60,
                        "order": 1,
                        "progression": [
                          {"fromWeek": 1, "toWeek": 2, "sets": 3, "reps": 10},
                          {"fromWeek": 3, "toWeek": 4, "sets": 3, "reps": 12},
                          {"fromWeek": 5, "toWeek": 8, "sets": 4, "reps": 12}
                        ]
                      },
                      {
                        "id": "plank",
                        "name": "Plank",
                        "sets": 3,
                        "durationSeconds": 40,
                        "restSeconds": 45,
                        "order": 2,
                        "progression": [
                          {"fromWeek": 1, "toWeek": 2, "durationSeconds": 30},
                          {"fromWeek": 3, "toWeek": 4, "durationSeconds": 40},
                          {"fromWeek": 5, "toWeek": 8, "durationSeconds": 50}
                        ]
                      }
                    ]
                  },
                  {
                    "day": "TUESDAY",
                    "name": "Pull and Core",
                    "type": "EXERCISE",
                    "exercises": [
                      {
                        "id": "superman-pulls",
                        "name": "Superman pulls",
                        "sets": 3,
                        "reps": 12,
                        "order": 1,
                        "progression": []
                      }
                    ]
                  },
                  {
                    "day": "WEDNESDAY",
                    "name": "Legs",
                    "type": "EXERCISE",
                    "exercises": [
                      {
                        "id": "squats",
                        "name": "Bodyweight squats",
                        "sets": 3,
                        "reps": 15,
                        "order": 1,
                        "progression": []
                      }
                    ]
                  },
                  {
                    "day": "THURSDAY",
                    "name": "Mobility",
                    "type": "REST",
                    "exercises": []
                  },
                  {
                    "day": "FRIDAY",
                    "name": "Full Body",
                    "type": "REST",
                    "exercises": []
                  },
                  {
                    "day": "SATURDAY",
                    "name": "Skill",
                    "type": "REST",
                    "exercises": []
                  },
                  {
                    "day": "SUNDAY",
                    "name": "Full Rest",
                    "type": "REST",
                    "exercises": []
                  }
                ]
              }
            }
        """.trimIndent()
    }
}
