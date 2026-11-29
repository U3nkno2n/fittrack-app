package com.fittrack.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fittrack.app.domain.DayType
import com.fittrack.app.domain.GoalChoices
import com.fittrack.app.domain.ScheduleSelection
import com.fittrack.app.domain.WeeklySchedule
import com.fittrack.app.ui.design.TrailPrimaryButton
import com.fittrack.app.ui.design.TrailPill
import com.fittrack.app.ui.design.TrailSpace
import com.fittrack.app.ui.design.TrailTheme
import java.time.DayOfWeek
import java.text.NumberFormat

@Composable
fun SetupScreen(
    schedule: WeeklySchedule,
    permissionGranted: Boolean,
    onRequestPermission: () -> Unit,
    onSave: (goal: Int, schedule: WeeklySchedule) -> Unit
) {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography
    var selectedGoal by remember { mutableStateOf<Int?>(null) }
    var selection by remember(schedule) { mutableStateOf(ScheduleSelection(schedule.byDayOfWeek)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = TrailSpace.screen)
            .padding(top = TrailSpace.item, bottom = TrailSpace.section)
    ) {
        Text(
            text = "Set up FitTrack",
            style = typography.title,
            color = colors.ink,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            text = "Choose your daily step goal and the Exercise or Rest character of each weekday.",
            style = typography.body,
            color = colors.muted,
            modifier = Modifier.padding(top = 6.dp)
        )

        Spacer(modifier = Modifier.height(28.dp))

        Text(text = "Daily goal", style = typography.body, color = colors.ink)
        Text(
            text = "The goal applies every day, including Rest days.",
            style = typography.caption,
            color = colors.muted,
            modifier = Modifier.padding(top = 2.dp, bottom = 12.dp)
        )

        GoalChoices.INITIAL_CHOICES.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                pair.forEach { goal ->
                    TrailPill(
                        text = NumberFormat.getIntegerInstance().format(goal),
                        selected = selectedGoal == goal,
                        onClick = { selectedGoal = goal },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        Text(text = "Weekly schedule", style = typography.body, color = colors.ink)
        Text(
            text = "Every weekday needs an explicit choice. Rest days never lower or waive the daily goal.",
            style = typography.caption,
            color = colors.muted,
            modifier = Modifier.padding(top = 2.dp, bottom = 12.dp)
        )

        (1..7).forEach { dayOfWeek ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = setupWeekdayName(dayOfWeek),
                    style = typography.body,
                    color = colors.inkSoft,
                    modifier = Modifier.weight(1f)
                )
                if (dayOfWeek == DayOfWeek.SUNDAY.value) {
                    TrailPill(
                        text = "Rest",
                        selected = selection.selections[dayOfWeek] == DayType.REST,
                        onClick = { selection = selection.select(dayOfWeek, DayType.REST) }
                    )
                } else {
                    TrailPill(
                        text = "Exercise",
                        selected = selection.selections[dayOfWeek] == DayType.EXERCISE,
                        onClick = { selection = selection.select(dayOfWeek, DayType.EXERCISE) },
                        modifier = Modifier.padding(end = 8.dp)
                    )
                    TrailPill(
                        text = "Rest",
                        selected = selection.selections[dayOfWeek] == DayType.REST,
                        onClick = { selection = selection.select(dayOfWeek, DayType.REST) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = "The built-in programme rests on Sunday.",
            style = typography.caption,
            color = colors.muted
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = "Schedule selected for ${selection.selectedDays} of 7 days",
            style = typography.caption,
            color = colors.muted,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )

        if (!permissionGranted) {
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = "Activity permission is required before step tracking can run.",
                style = typography.body,
                color = colors.warning
            )
            Spacer(modifier = Modifier.height(10.dp))
            TrailPrimaryButton(text = "Allow activity permission", onClick = onRequestPermission)
        }

        Spacer(modifier = Modifier.height(26.dp))

        TrailPrimaryButton(
            text = "Save and start tracking",
            onClick = {
                val goal = selectedGoal
                if (goal != null && selection.allDaysSelected) {
                    onSave(goal, selection.toSchedule())
                }
            },
            enabled = permissionGranted && selectedGoal != null && selection.allDaysSelected,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

private fun setupWeekdayName(dayOfWeek: Int): String = when (dayOfWeek) {
    1 -> "Monday"
    2 -> "Tuesday"
    3 -> "Wednesday"
    4 -> "Thursday"
    5 -> "Friday"
    6 -> "Saturday"
    else -> "Sunday"
}
