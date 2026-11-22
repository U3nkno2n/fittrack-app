package com.fittrack.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fittrack.app.domain.DayType
import com.fittrack.app.domain.GoalChoices
import com.fittrack.app.domain.ScheduleSelection
import com.fittrack.app.domain.WeeklySchedule
import java.time.DayOfWeek

@Composable
fun SetupScreen(
    schedule: WeeklySchedule,
    permissionGranted: Boolean,
    onRequestPermission: () -> Unit,
    onSave: (goal: Int, schedule: WeeklySchedule) -> Unit
) {
    var selectedGoal by remember { mutableStateOf<Int?>(null) }
    var selection by remember(schedule) { mutableStateOf(ScheduleSelection(schedule.byDayOfWeek)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(text = "Set up FitTrack", style = MaterialTheme.typography.headlineMedium)
        Text(
            text = "Choose your daily step goal. The goal applies every day, including Rest days.",
            style = MaterialTheme.typography.bodyMedium
        )

        GoalChoices.INITIAL_CHOICES.forEach { goal ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = selectedGoal == goal, onClick = { selectedGoal = goal })
                Text(text = "$goal steps")
            }
        }

        Text(text = "Weekly schedule (advisory only)", style = MaterialTheme.typography.titleMedium)
        Text(
            text = "Choose Exercise or Rest for each day. Rest days never lower or waive the daily step goal.",
            style = MaterialTheme.typography.bodySmall
        )

        DayOfWeek.entries.forEach { day ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = day.name.take(3),
                    modifier = Modifier.padding(end = 8.dp)
                )
                val chosen = selection.selections[day.value]
                FilterChip(
                    selected = chosen == DayType.EXERCISE,
                    onClick = { selection = selection.select(day.value, DayType.EXERCISE) },
                    label = { Text(text = "Exercise") }
                )
                FilterChip(
                    selected = chosen == DayType.REST,
                    onClick = { selection = selection.select(day.value, DayType.REST) },
                    label = { Text(text = "Rest") }
                )
            }
        }

        Text(
            text = "Schedule selected for ${selection.selectedDays} of 7 days",
            style = MaterialTheme.typography.bodySmall
        )

        if (!permissionGranted) {
            Text(
                text = "Activity permission is required before step tracking can run.",
                style = MaterialTheme.typography.bodyMedium
            )
            Button(onClick = onRequestPermission) {
                Text(text = "Allow activity permission")
            }
        }

        Button(
            onClick = {
                val goal = selectedGoal
                if (goal != null && selection.allDaysSelected) {
                    onSave(goal, selection.toSchedule())
                }
            },
            enabled = selectedGoal != null && selection.allDaysSelected
        ) {
            Text(text = "Save and start tracking")
        }
    }
}
