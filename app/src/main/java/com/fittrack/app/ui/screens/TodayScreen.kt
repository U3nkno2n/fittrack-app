package com.fittrack.app.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.fittrack.app.ui.FitTrackUiState
import com.fittrack.app.ui.todayDayState
import java.time.LocalDate

@Composable
fun TodayScreen(
    state: FitTrackUiState,
    modifier: Modifier = Modifier,
    onExerciseToggle: (LocalDate, String, Boolean) -> Unit = { _, _, _ -> }
) {
    val day = state.todayDayState()
    DayDashboard(
        date = day.date,
        day = day,
        goal = state.goal ?: 0,
        modifier = modifier,
        showTodayLabel = true,
        onExerciseToggle = onExerciseToggle
    )
}
