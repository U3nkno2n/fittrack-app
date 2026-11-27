package com.fittrack.app.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.fittrack.app.domain.DayRecord
import com.fittrack.app.domain.DayType
import com.fittrack.app.domain.ExerciseCompletion
import com.fittrack.app.domain.FitTrackStateBuilder
import com.fittrack.app.domain.TrackingStatus
import com.fittrack.app.domain.WeeklySchedule
import com.fittrack.app.ui.FitTrackUiState
import com.fittrack.app.ui.WeekPlan
import com.fittrack.app.ui.design.TrailTheme
import java.time.LocalDate

private val previewToday = LocalDate.of(2026, 11, 25)
private val previewGoal = 10_000

private val previewSchedule = WeeklySchedule.EMPTY
    .withType(1, DayType.EXERCISE)
    .withType(2, DayType.REST)
    .withType(3, DayType.REST)
    .withType(4, DayType.REST)
    .withType(5, DayType.REST)
    .withType(6, DayType.REST)
    .withType(7, DayType.REST)

private val previewRecords = listOf(
    DayRecord(previewToday, 6_543, TrackingStatus.OK),
    DayRecord(
        date = LocalDate.of(2026, 11, 23),
        steps = 11_204,
        trackingStatus = TrackingStatus.OK,
        exerciseCompletion = ExerciseCompletion(
            states = mapOf(
                "Push-ups" to true,
                "Squats" to true,
                "Plank" to false
            )
        )
    ),
    DayRecord(
        date = LocalDate.of(2026, 11, 24),
        steps = 3_210,
        trackingStatus = TrackingStatus.PARTIAL
    )
)

class NavigationScreensScreenshotTest {
    @PreviewTest
    @Preview(name = "today", widthDp = 411, heightDp = 891)
    @Composable
    fun today() {
        TrailTheme {
            TodayScreen(state = previewState())
        }
    }

    @PreviewTest
    @Preview(name = "week", widthDp = 411, heightDp = 891)
    @Composable
    fun week() {
        TrailTheme {
            WeekScreen(
                state = previewState(),
                onSetDayType = { _, _ -> },
                onSelectDay = { }
            )
        }
    }

    @PreviewTest
    @Preview(name = "historical-detail", widthDp = 411, heightDp = 891)
    @Composable
    fun historicalDetail() {
        TrailTheme {
            WeekScreen(
                state = previewState().copy(
                    historicalDay = FitTrackStateBuilder.build(
                        records = previewRecords,
                        schedule = previewSchedule,
                        goal = previewGoal,
                        today = previewToday,
                        historyStart = previewToday.minusDays(7),
                        storedLongestStreak = 7,
                        selectedDate = LocalDate.of(2026, 11, 23),
                        exerciseTrackingStart = previewToday
                    )
                ),
                onSetDayType = { _, _ -> },
                onSelectDay = { },
                onClearHistoricalDate = { }
            )
        }
    }
}

private fun previewState(): FitTrackUiState {
    val historyStart = previewToday.minusDays(7)
    return FitTrackUiState(
        setupComplete = true,
        goal = previewGoal,
        schedule = previewSchedule,
        today = previewToday,
        historyStartEpochDay = historyStart.toEpochDay(),
        week = WeekPlan.build(
            today = previewToday,
            goal = previewGoal,
            schedule = previewSchedule,
            historyStart = historyStart,
            records = previewRecords,
            exerciseTrackingStart = previewToday
        ),
        todayDay = FitTrackStateBuilder.build(
            records = previewRecords,
            schedule = previewSchedule,
            goal = previewGoal,
            today = previewToday,
            historyStart = historyStart,
            storedLongestStreak = 7,
            selectedDate = previewToday,
            exerciseTrackingStart = previewToday
        )
    )
}
