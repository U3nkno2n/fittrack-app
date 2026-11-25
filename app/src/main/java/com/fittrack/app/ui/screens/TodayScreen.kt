package com.fittrack.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fittrack.app.domain.DayType
import com.fittrack.app.domain.ExerciseCompletion
import com.fittrack.app.domain.ExercisePrescription
import com.fittrack.app.domain.TrackingStatus
import com.fittrack.app.domain.WorkoutExercise
import com.fittrack.app.domain.WorkoutPlan
import com.fittrack.app.domain.WorkoutPlanner
import com.fittrack.app.domain.WorkoutTimeUnit
import com.fittrack.app.ui.FitTrackUiState
import com.fittrack.app.ui.WeekDayUi
import com.fittrack.app.ui.design.TrailDayTypePill
import com.fittrack.app.ui.design.TrailDivider
import com.fittrack.app.ui.design.TrailMetric
import com.fittrack.app.ui.design.TrailShapes
import com.fittrack.app.ui.design.TrailSpace
import com.fittrack.app.ui.design.TrailStatusLabel
import com.fittrack.app.ui.design.TrailTheme
import com.fittrack.app.ui.trail.TrailProgressIndicator
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val dateFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM")

@Composable
fun TodayScreen(
    state: FitTrackUiState,
    modifier: Modifier = Modifier,
    onSelectDate: (LocalDate) -> Unit = {},
    onExerciseToggle: (String, Boolean) -> Unit = { _, _ -> }
) {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography
    val goal = state.goal ?: 0
    val percent = if (goal > 0) (state.steps * 100) / goal else 0
    val workoutPlan = state.workoutPlan
        ?: WorkoutPlanner.forDate(state.selectedDate, state.dayType)
    val isRecovery = workoutPlan.dayType == DayType.REST

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = TrailSpace.screen)
            .padding(top = TrailSpace.item, bottom = TrailSpace.section),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = state.selectedDate.format(dateFormatter),
                style = typography.title,
                color = colors.ink
            )
            TrailDayTypePill(
                dayType = if (isRecovery) "Rest day" else "Exercise day",
                outlined = isRecovery
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        WeekDateSelector(
            days = state.week,
            selectedDate = state.selectedDate,
            onSelectDate = onSelectDate
        )

        Spacer(modifier = Modifier.height(26.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (state.selectedDate == state.today) "Steps today" else "Steps",
                style = typography.label,
                color = colors.muted
            )
            TrailStatusLabel(
                text = trackingLabel(state.trackingStatus),
                dotColor = if (state.trackingStatus == TrackingStatus.OK) {
                    colors.muted
                } else {
                    colors.warning
                }
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = NumberFormat.getIntegerInstance().format(state.steps),
            style = typography.display,
            color = colors.ink
        )

        Text(
            text = "$percent% of daily goal",
            style = typography.body,
            color = colors.muted
        )

        Spacer(modifier = Modifier.height(30.dp))

        TrailProgressIndicator(
            steps = state.steps,
            goal = goal,
            modifier = Modifier
                .fillMaxWidth()
                .height(196.dp),
            goalLabel = NumberFormat.getIntegerInstance().format(goal)
        )

        Spacer(modifier = Modifier.height(26.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            TrailMetric(
                label = "Estimated\ncalories",
                value = NumberFormat.getIntegerInstance().format(state.estimatedKcal.toInt()),
                unit = "kcal",
                modifier = Modifier.weight(1f)
            )
            TrailMetric(
                label = "Current\nstreak",
                value = state.currentStreak.toString(),
                unit = "days",
                modifier = Modifier.weight(1f)
            )
            TrailMetric(
                label = "Longest\nstreak",
                value = state.longestStreak.toString(),
                unit = "days",
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(32.dp))

        TrailDivider()

        Spacer(modifier = Modifier.height(18.dp))

        if (isRecovery) {
            RecoverySection()
        } else {
            WorkoutSection(
                plan = workoutPlan,
                completion = state.exerciseCompletion,
                canEdit = state.canEditWorkout,
                onExerciseToggle = onExerciseToggle
            )
        }
    }
}

@Composable
private fun WeekDateSelector(
    days: List<WeekDayUi>,
    selectedDate: LocalDate,
    onSelectDate: (LocalDate) -> Unit
) {
    if (days.isEmpty()) return
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        days.forEach { day ->
            val selected = day.date == selectedDate
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(TrailShapes.pill)
                    .background(if (selected) colors.accent else colors.surface)
                    .selectable(
                        selected = selected,
                        role = Role.Tab,
                        onClick = { onSelectDate(day.date) }
                    )
                    .padding(vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = day.dayOfWeek.name.take(2),
                    style = typography.caption,
                    color = if (selected) colors.onAccent else colors.muted
                )
                Text(
                    text = day.date.dayOfMonth.toString(),
                    style = typography.label,
                    color = if (selected) colors.onAccent else colors.inkSoft
                )
            }
        }
    }
}

@Composable
private fun WorkoutSection(
    plan: WorkoutPlan,
    completion: ExerciseCompletion,
    canEdit: Boolean,
    onExerciseToggle: (String, Boolean) -> Unit
) {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography
    val completedCount = completion.completedCount(plan.exercises)

    Text(text = "Workout", style = typography.body, color = colors.inkSoft)
    Spacer(modifier = Modifier.height(8.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = plan.focus, style = typography.title, color = colors.ink)
        Text(
            text = workoutProgressLabel(completedCount, plan.exercises.size),
            style = typography.label,
            color = colors.muted
        )
    }

    Spacer(modifier = Modifier.height(10.dp))

    LinearProgressIndicator(
        progress = { workoutProgressFraction(completedCount, plan.exercises.size) },
        modifier = Modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(TrailShapes.pill),
        color = colors.accent,
        trackColor = colors.rule.copy(alpha = 0.35f)
    )

    Spacer(modifier = Modifier.height(12.dp))

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(TrailShapes.sheet)
            .background(colors.surface)
    ) {
        plan.exercises.forEachIndexed { index, exercise ->
            WorkoutExerciseRow(
                exercise = exercise,
                isCompleted = completion.states[exercise.id] == true,
                enabled = canEdit,
                onToggle = { onExerciseToggle(exercise.id, it) }
            )
            if (index != plan.exercises.lastIndex) {
                TrailDivider(modifier = Modifier.padding(horizontal = 14.dp))
            }
        }
    }
}

@Composable
private fun RecoverySection() {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography

    Text(text = "Recovery", style = typography.body, color = colors.inkSoft)
    Spacer(modifier = Modifier.height(10.dp))
    Text(text = "Rest", style = typography.display, color = colors.ink)
    Spacer(modifier = Modifier.height(14.dp))
    Text(
        text = "No workout planned,\nLet your body recover.",
        style = typography.body,
        color = colors.muted
    )
}

@Composable
private fun WorkoutExerciseRow(
    exercise: WorkoutExercise,
    isCompleted: Boolean,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit
) {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .toggleable(
                value = isCompleted,
                enabled = enabled,
                role = Role.Checkbox,
                onValueChange = onToggle
            )
            .semantics(mergeDescendants = true) {
                stateDescription = if (isCompleted) "Completed" else "Not completed"
            }
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(26.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val radius = size.minDimension / 2f
                drawCircle(color = if (isCompleted) colors.accent else colors.surface)
                drawCircle(
                    color = if (isCompleted) colors.onAccent else colors.rule,
                    radius = radius - 1.dp.toPx(),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx())
                )
                if (isCompleted) {
                    val start = Offset(size.width * 0.28f, size.height * 0.52f)
                    val middle = Offset(size.width * 0.45f, size.height * 0.68f)
                    val end = Offset(size.width * 0.74f, size.height * 0.34f)
                    drawLine(colors.onAccent, start, middle, 1.8.dp.toPx(), StrokeCap.Round)
                    drawLine(colors.onAccent, middle, end, 1.8.dp.toPx(), StrokeCap.Round)
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp, end = 10.dp)
        ) {
            Text(
                text = exercise.name,
                style = typography.body,
                color = if (isCompleted) colors.muted else colors.ink
            )
            val detail = exercise.prescription.detail()
            if (detail != null) {
                Text(
                    text = detail,
                    style = typography.caption,
                    color = colors.muted,
                    modifier = Modifier.padding(top = 1.dp)
                )
            }
        }

        Text(
            text = prescriptionLabel(exercise.prescription),
            style = typography.label,
            color = colors.muted,
            textAlign = TextAlign.End
        )
    }
}

internal fun prescriptionLabel(prescription: ExercisePrescription): String = when (prescription) {
    is ExercisePrescription.Repetitions -> "${prescription.sets} × ${prescription.repetitions}"
    is ExercisePrescription.Duration -> buildString {
        prescription.sets?.let { append("$it × ") }
        append(prescription.duration.amount)
        append(if (prescription.duration.unit == WorkoutTimeUnit.SECONDS) " s" else " min")
    }
}

internal fun isRecoveryDay(dayType: DayType): Boolean = dayType == DayType.REST

internal fun workoutProgressLabel(completed: Int, total: Int): String = "$completed/$total completed"

internal fun workoutProgressFraction(completed: Int, total: Int): Float =
    if (total == 0) 0f else completed.toFloat() / total

private fun ExercisePrescription.detail(): String? = when (this) {
    is ExercisePrescription.Repetitions -> detail
    is ExercisePrescription.Duration -> detail
}

internal fun trackingLabel(status: TrackingStatus): String = when (status) {
    TrackingStatus.OK -> "Tracking"
    TrackingStatus.PARTIAL -> "Partial tracking"
    TrackingStatus.NO_DATA -> "No data"
}
