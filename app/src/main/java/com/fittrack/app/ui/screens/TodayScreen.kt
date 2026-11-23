package com.fittrack.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fittrack.app.domain.DayType
import com.fittrack.app.domain.TrackingStatus
import com.fittrack.app.ui.FitTrackUiState
import com.fittrack.app.ui.design.TrailDayTypePill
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
                dayType = if (state.dayType == DayType.REST) "Rest day" else "Exercise day"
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
    }
}

internal fun trackingLabel(status: TrackingStatus): String = when (status) {
    TrackingStatus.OK -> "Tracking"
    TrackingStatus.PARTIAL -> "Partial tracking"
    TrackingStatus.NO_DATA -> "No data"
}
