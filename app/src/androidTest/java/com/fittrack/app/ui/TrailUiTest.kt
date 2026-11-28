package com.fittrack.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fittrack.app.domain.DayRecord
import com.fittrack.app.domain.DayStatus
import com.fittrack.app.domain.DayType
import com.fittrack.app.domain.ExerciseCompletion
import com.fittrack.app.domain.FitTrackStateBuilder
import com.fittrack.app.domain.TrackingStatus
import com.fittrack.app.domain.WeeklySchedule
import com.fittrack.app.domain.WorkoutPlanner
import com.fittrack.app.ui.design.TrailBottomBar
import com.fittrack.app.ui.design.TrailTab
import com.fittrack.app.ui.design.TrailTheme
import com.fittrack.app.ui.screens.SettingsScreen
import com.fittrack.app.ui.screens.TodayScreen
import com.fittrack.app.ui.screens.WeekScreen
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TrailUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun todayScreenShowsStepsGoalProgressAndStreaks() {
        val state = FitTrackUiState(
            setupComplete = true,
            goal = 10_000,
            steps = 6_482,
            estimatedKcal = 226.87,
            currentStreak = 12,
            longestStreak = 21,
            dayType = DayType.EXERCISE,
            trackingStatus = TrackingStatus.OK,
            today = LocalDate.of(2024, 1, 1)
        )
        composeRule.setContent { TrailTheme { TodayScreen(state = state) } }

        composeRule.onNodeWithText(NumberFormat.getIntegerInstance().format(6_482)).assertIsDisplayed()
        composeRule.onNodeWithText("64% of daily goal").assertIsDisplayed()
        composeRule.onNodeWithText("Tracking").assertIsDisplayed()
        composeRule.onNodeWithText("Exercise day").assertIsDisplayed()
        composeRule.onNodeWithText("12").assertIsDisplayed()
        composeRule.onNodeWithText("21").assertIsDisplayed()
    }

    @Test
    fun todayScreenReportsPartialTrackingHonestly() {
        val state = FitTrackUiState(
            setupComplete = true,
            goal = 10_000,
            steps = 120,
            trackingStatus = TrackingStatus.PARTIAL
        )
        composeRule.setContent { TrailTheme { TodayScreen(state = state) } }
        composeRule.onNodeWithText("Partial tracking").assertIsDisplayed()
    }

    @Test
    fun workoutRowsToggleCompletionAndUpdateProgress() {
        val monday = LocalDate.of(2026, 11, 23)
        val plan = WorkoutPlanner.forDate(monday, DayType.EXERCISE)
        var completion by mutableStateOf(ExerciseCompletion.EMPTY)
        composeRule.setContent {
            TrailTheme {
                TodayScreen(
                    state = FitTrackUiState(
                        setupComplete = true,
                        goal = 10_000,
                        today = monday,
                        selectedDate = monday,
                        workoutPlan = plan,
                        exerciseCompletion = completion,
                        canEditWorkout = true
                    ),
                    onExerciseToggle = { date, exerciseId, completed ->
                        completion = ExerciseCompletion(completion.states + (exerciseId to completed))
                    }
                )
            }
        }

        composeRule.onNodeWithText("0/5 completed").assertIsDisplayed()
        composeRule.onNodeWithText("Push-ups").performScrollTo().performClick()
        composeRule.onNodeWithText("1/5 completed").assertIsDisplayed()
        composeRule.onNodeWithText("Push-ups").performScrollTo().performClick()
        composeRule.onNodeWithText("0/5 completed").assertIsDisplayed()
    }

    @Test
    fun restDaysDoNotShowAnExerciseChecklist() {
        val sunday = LocalDate.of(2026, 11, 29)
        val plan = WorkoutPlanner.forDate(sunday, DayType.EXERCISE)
        composeRule.setContent {
            TrailTheme {
                TodayScreen(
                    state = FitTrackUiState(
                        setupComplete = true,
                        goal = 10_000,
                        today = sunday,
                        selectedDate = sunday,
                        dayType = DayType.REST,
                        workoutPlan = plan
                    )
                )
            }
        }

        composeRule.onNodeWithText("Rest").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("Push-ups").fetchSemanticsNodes().size)
    }

    @Test
    fun todayScreenHasNoHistoricalDateSelector() {
        val monday = LocalDate.of(2026, 11, 23)
        val tuesday = monday.plusDays(1)
        val week = listOf(
            WeekDayUi(
                date = monday,
                dayOfWeek = monday.dayOfWeek,
                steps = 0,
                status = DayStatus.PENDING,
                dayType = DayType.EXERCISE,
                trackingStatus = TrackingStatus.OK,
                hasOverride = false,
                isToday = true
            ),
            WeekDayUi(
                date = tuesday,
                dayOfWeek = tuesday.dayOfWeek,
                steps = 0,
                status = DayStatus.PENDING,
                dayType = DayType.EXERCISE,
                trackingStatus = TrackingStatus.OK,
                hasOverride = false,
                isToday = false
            )
        )
        composeRule.setContent {
            TrailTheme {
                TodayScreen(
                    state = FitTrackUiState(
                        setupComplete = true,
                        goal = 10_000,
                        today = monday,
                        week = week
                    )
                )
            }
        }

        composeRule.onNodeWithText("TU").assertDoesNotExist()
        composeRule.onNodeWithText("WE").assertDoesNotExist()
    }

    @Test
    fun theBottomBarReportsTheSelectedTab() {
        var selected by mutableStateOf(TrailTab.TODAY)
        composeRule.setContent {
            TrailTheme { TrailBottomBar(selected = selected, onSelect = { selected = it }) }
        }
        composeRule.onNodeWithText("Today").assertIsDisplayed()
        composeRule.onNodeWithText("Week").performClick()
        composeRule.runOnIdle { assertEquals(TrailTab.WEEK, selected) }
        composeRule.onNodeWithText("Settings").performClick()
        composeRule.runOnIdle { assertEquals(TrailTab.SETTINGS, selected) }
    }

    @Test
    fun setupRequiresPermissionAndEveryChoiceBeforeSaving() {
        var permissionGranted by mutableStateOf(false)
        var permissionRequested = false
        var savedGoal: Int? = null
        composeRule.setContent {
            TrailTheme {
                SetupScreen(
                    schedule = WeeklySchedule.EMPTY,
                    permissionGranted = permissionGranted,
                    onRequestPermission = {
                        permissionRequested = true
                        permissionGranted = true
                    },
                    onSave = { goal, _ -> savedGoal = goal }
                )
            }
        }

        composeRule.onNodeWithText("Schedule selected for 0 of 7 days").assertIsDisplayed()
        composeRule.onNodeWithText("Save and start tracking").assertIsNotEnabled()
        composeRule.onNodeWithText("Allow activity permission").performScrollTo().performClick()
        composeRule.runOnIdle { assertEquals(true, permissionRequested) }

        composeRule.onNodeWithText(NumberFormat.getIntegerInstance().format(10_000)).performClick()
        composeRule.onNodeWithText("Save and start tracking").assertIsNotEnabled()

        repeat(6) { index ->
            composeRule.onAllNodesWithText("Exercise")[index].performScrollTo().performClick()
        }
        composeRule.onAllNodesWithText("Rest")[6].performScrollTo().performClick()
        composeRule.onNodeWithText("Schedule selected for 7 of 7 days").assertIsDisplayed()
        composeRule.onNodeWithText("Save and start tracking").assertIsEnabled()

        composeRule.onNodeWithText("Save and start tracking").performClick()
        composeRule.runOnIdle { assertEquals(10_000, savedGoal) }
    }

    @Test
    fun theWeekScreenListsTheSevenDaysOfTheCurrentWeek() {
        val today = LocalDate.now()
        val week = WeekPlan.build(
            today = today,
            goal = 10_000,
            schedule = WeeklySchedule.EMPTY.withType(today.dayOfWeek.value, DayType.EXERCISE),
            historyStart = today.minusDays(7),
            records = emptyList()
        )
        composeRule.setContent {
            TrailTheme {
                WeekScreen(state = FitTrackUiState(setupComplete = true, goal = 10_000, week = week), onSetDayType = { _, _ -> })
            }
        }

        listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN").forEach { label ->
            composeRule.onNodeWithText(label).assertIsDisplayed()
        }
        composeRule.onNodeWithText("Pending").assertIsDisplayed()
    }

    @Test
    fun selectingAWeekDayReportsItsExactDate() {
        val today = LocalDate.of(2026, 11, 25)
        val selectedDate = LocalDate.of(2026, 11, 24)
        val week = WeekPlan.build(
            today = today,
            goal = 10_000,
            schedule = WeeklySchedule.EMPTY,
            historyStart = today.minusDays(7),
            records = emptyList()
        )
        var openedDate: LocalDate? = null
        composeRule.setContent {
            TrailTheme {
                WeekScreen(
                    state = FitTrackUiState(setupComplete = true, goal = 10_000, week = week),
                    onSetDayType = { _, _ -> },
                    onSelectDay = { openedDate = it }
                )
            }
        }

        composeRule.onNodeWithContentDescription("Open history for 24 November 2026").performClick()

        composeRule.runOnIdle { assertEquals(selectedDate, openedDate) }
    }

    @Test
    fun historicalDetailShowsTheSelectedDateAndVisibleBack() {
        val today = LocalDate.of(2026, 11, 25)
        val selectedDate = LocalDate.of(2026, 11, 24)
        val historicalDay = FitTrackStateBuilder.build(
            records = listOf(DayRecord(selectedDate, 4_321, TrackingStatus.OK)),
            schedule = WeeklySchedule.EMPTY.withType(selectedDate.dayOfWeek.value, DayType.REST),
            goal = 10_000,
            today = today,
            historyStart = today.minusDays(7),
            storedLongestStreak = 0,
            selectedDate = selectedDate,
            exerciseTrackingStart = today
        )
        var cleared = false
        composeRule.setContent {
            TrailTheme {
                WeekScreen(
                    state = FitTrackUiState(
                        setupComplete = true,
                        goal = 10_000,
                        today = today,
                        historicalDay = historicalDay
                    ),
                    onSetDayType = { _, _ -> },
                    onClearHistoricalDate = { cleared = true }
                )
            }
        }

        composeRule.onNodeWithText("Tuesday, 24 November").assertIsDisplayed()
        composeRule.onNodeWithText(NumberFormat.getIntegerInstance().format(4_321)).assertIsDisplayed()
        composeRule.onNodeWithText("Back").assertIsDisplayed().performClick()

        composeRule.runOnIdle { assertEquals(true, cleared) }
    }

    @Test
    fun theSettingsScreenOffersTheFourGoalChoicesAndPersistsTheSelection() {
        var selectedGoal: Int? = null
        composeRule.setContent {
            TrailTheme {
                SettingsScreen(
                    state = FitTrackUiState(setupComplete = true, goal = 10_000),
                    permissionGranted = true,
                    onRequestPermission = {},
                    onGoalChange = { selectedGoal = it },
                    onScheduleChange = {}
                )
            }
        }

        listOf(4_000, 6_000, 8_000, 10_000).forEach { goal ->
            composeRule.onNodeWithText(NumberFormat.getIntegerInstance().format(goal)).assertIsDisplayed()
        }
        composeRule.onNodeWithText(NumberFormat.getIntegerInstance().format(8_000)).performClick()
        composeRule.runOnIdle { assertEquals(8_000, selectedGoal) }
        composeRule.onNodeWithText("Activity permission granted").assertIsDisplayed()
    }

    @Test
    fun weekOverrideCanBeEditedAndCleared() {
        val today = LocalDate.now()
        val week = WeekPlan.build(
            today = today,
            goal = 10_000,
            schedule = completeSchedule(),
            historyStart = today.minusDays(7),
            records = listOf(DayRecord(today, 100, TrackingStatus.OK, DayType.REST))
        )
        val selections = mutableListOf<DayType?>()
        var openedDate: LocalDate? = null
        composeRule.setContent {
            TrailTheme {
                WeekScreen(
                    state = FitTrackUiState(setupComplete = true, goal = 10_000, week = week),
                    onSetDayType = { _, dayType -> selections += dayType },
                    onSelectDay = { openedDate = it }
                )
            }
        }

        val todayIndex = today.dayOfWeek.value - 1
        composeRule.onAllNodesWithText("Edit")[todayIndex].performClick()
        composeRule.onAllNodes(hasText("Exercise") and hasClickAction())[0].performClick()
        composeRule.onAllNodesWithText("Edit")[todayIndex].performClick()
        composeRule.onNodeWithText("Use saved schedule").performClick()

        composeRule.runOnIdle {
            assertEquals(listOf(DayType.EXERCISE, null), selections)
            assertNull(openedDate)
        }
    }

    @Test
    fun settingsScheduleEditingReturnsTheCompleteSchedule() {
        val schedule = completeSchedule()
        var selectedSchedule: WeeklySchedule? = null
        composeRule.setContent {
            TrailTheme {
                SettingsScreen(
                    state = FitTrackUiState(setupComplete = true, goal = 10_000, schedule = schedule),
                    permissionGranted = true,
                    onRequestPermission = {},
                    onGoalChange = {},
                    onScheduleChange = { selectedSchedule = it }
                )
            }
        }

        composeRule.onAllNodes(hasText("Rest") and hasClickAction())[0].performClick()

        composeRule.runOnIdle {
            assertEquals(DayType.REST, selectedSchedule?.typeFor(1))
            assertEquals(DayType.EXERCISE, selectedSchedule?.typeFor(2))
            assertEquals(true, selectedSchedule?.isComplete)
        }
    }

    @Test
    fun settingsOffersPermissionRecoveryWhenPermissionIsMissing() {
        var permissionGranted by mutableStateOf(false)
        var permissionRequests = 0
        composeRule.setContent {
            TrailTheme {
                SettingsScreen(
                    state = FitTrackUiState(setupComplete = true, goal = 10_000),
                    permissionGranted = permissionGranted,
                    onRequestPermission = {
                        permissionRequests += 1
                        permissionGranted = true
                    },
                    onGoalChange = {},
                    onScheduleChange = {}
                )
            }
        }

        composeRule.onNodeWithText("Activity permission missing").assertIsDisplayed()
        composeRule.onNodeWithText("Allow activity permission").performScrollTo().performClick()
        composeRule.runOnIdle { assertEquals(1, permissionRequests) }
        composeRule.onNodeWithText("Activity permission granted").assertIsDisplayed()
    }

    @Test
    fun todayScreenUsesTheDateFromUiState() {
        val today = LocalDate.of(2024, 1, 7)
        composeRule.setContent {
            TrailTheme {
                TodayScreen(
                    state = FitTrackUiState(
                        setupComplete = true,
                        goal = 10_000,
                        steps = 0,
                        today = today
                    )
                )
            }
        }

        composeRule.onNodeWithText(today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM"))).assertIsDisplayed()
    }

    private fun completeSchedule(): WeeklySchedule =
        (1..7).fold(WeeklySchedule.EMPTY) { schedule, day ->
            schedule.withType(day, DayType.EXERCISE)
        }
}
