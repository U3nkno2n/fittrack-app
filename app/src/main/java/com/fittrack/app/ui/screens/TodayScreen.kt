package com.fittrack.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fittrack.app.domain.BodyweightWorkoutSchedule
import com.fittrack.app.domain.DayType
import com.fittrack.app.domain.ExercisePrescription
import com.fittrack.app.domain.TrackingStatus
import com.fittrack.app.domain.WorkoutDay
import com.fittrack.app.domain.WorkoutExercise
import com.fittrack.app.domain.WorkoutTimeUnit
import com.fittrack.app.ui.FitTrackUiState
import com.fittrack.app.ui.design.TrailDayTypePill
import com.fittrack.app.ui.design.TrailDivider
import com.fittrack.app.ui.design.TrailMetric
import com.fittrack.app.ui.design.TrailSpace
import com.fittrack.app.ui.design.TrailStatusLabel
import com.fittrack.app.ui.design.TrailTheme
import com.fittrack.app.ui.trail.TrailProgressIndicator
import java.text.NumberFormat
import java.time.format.DateTimeFormatter

private val dateFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM")

@Composable
fun TodayScreen(state: FitTrackUiState, modifier: Modifier = Modifier) {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography
    val goal = state.goal ?: 0
    val percent = if (goal > 0) (state.steps * 100) / goal else 0
    val workoutDay = BodyweightWorkoutSchedule.forDay(state.today.dayOfWeek)
    val isRecovery = isRecoveryDay(state.dayType)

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
                text = state.today.format(dateFormatter),
                style = typography.title,
                color = colors.ink
            )
            TrailDayTypePill(
                dayType = if (isRecovery) "Rest day" else "Exercise day",
                outlined = isRecovery
            )
        }

        Spacer(modifier = Modifier.height(34.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = "Steps today", style = typography.label, color = colors.muted)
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
            WorkoutSection(workoutDay)
        }
    }
}

@Composable
private fun WorkoutSection(workoutDay: WorkoutDay) {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography

    Text(text = "Today's workout", style = typography.body, color = colors.inkSoft)
    Spacer(modifier = Modifier.height(8.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = workoutDay.focus, style = typography.title, color = colors.ink)
        Text(
            text = "${workoutDay.exercises.size} exercises",
            style = typography.label,
            color = colors.muted
        )
    }

    Spacer(modifier = Modifier.height(12.dp))

    workoutDay.exercises.forEachIndexed { index, exercise ->
        WorkoutExerciseRow(
            exercise = exercise,
            isLast = index == workoutDay.exercises.lastIndex
        )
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
        text = "No workout planned today,\nLet your body recover.",
        style = typography.body,
        color = colors.muted
    )
}

@Composable
private fun WorkoutExerciseRow(exercise: WorkoutExercise, isLast: Boolean) {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .width(24.dp)
                .fillMaxHeight()
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val centerX = size.width / 2f
                val markerY = 11.dp.toPx()
                val lineEnd = if (isLast) markerY else size.height
                drawLine(
                    color = colors.ink,
                    start = Offset(centerX, 0f),
                    end = Offset(centerX, lineEnd),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawCircle(color = colors.background, radius = 9.dp.toPx(), center = Offset(centerX, markerY))
                drawCircle(
                    color = colors.ink,
                    radius = 8.dp.toPx(),
                    center = Offset(centerX, markerY),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 8.dp, end = 12.dp, bottom = 8.dp)
        ) {
            Text(text = exercise.name, style = typography.body, color = colors.ink)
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
            textAlign = TextAlign.End,
            modifier = Modifier.padding(top = 2.dp)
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

private fun ExercisePrescription.detail(): String? = when (this) {
    is ExercisePrescription.Repetitions -> detail
    is ExercisePrescription.Duration -> detail
}

internal fun trackingLabel(status: TrackingStatus): String = when (status) {
    TrackingStatus.OK -> "Tracking"
    TrackingStatus.PARTIAL -> "Partial tracking"
    TrackingStatus.NO_DATA -> "No data"
}
