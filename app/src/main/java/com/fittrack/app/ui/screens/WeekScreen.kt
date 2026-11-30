package com.fittrack.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fittrack.app.domain.DayStatus
import com.fittrack.app.ui.FitTrackUiState
import com.fittrack.app.ui.WeekDayUi
import com.fittrack.app.ui.design.TrailDivider
import com.fittrack.app.ui.design.TrailSpace
import com.fittrack.app.ui.design.TrailTheme
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val rangeFormatter = DateTimeFormatter.ofPattern("d MMMM")
private val historyDateFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy")

@Composable
fun WeekScreen(
    state: FitTrackUiState,
    modifier: Modifier = Modifier,
    onSelectDay: (LocalDate) -> Unit = {},
    onClearHistoricalDate: () -> Unit = {},
    onExerciseToggle: (LocalDate, String, Boolean) -> Unit = { _, _, _ -> },
    showActivityChart: Boolean = false,
    onOpenActivityChart: () -> Unit = {},
    onCloseActivityChart: () -> Unit = {},
    activityChart: (@Composable () -> Unit)? = null
) {
    val historicalDay = state.historicalDay
    if (historicalDay != null) {
        BackHandler(onBack = onClearHistoricalDate)
        DayDashboard(
            date = historicalDay.date,
            day = historicalDay,
            goal = state.goal ?: 0,
            modifier = modifier,
            onBack = onClearHistoricalDate,
            onExerciseToggle = onExerciseToggle
        )
        return
    }

    if (showActivityChart && activityChart != null) {
        BackHandler(onBack = onCloseActivityChart)
        activityChart()
        return
    }

    val colors = TrailTheme.colors
    val typography = TrailTheme.typography
    val days = state.week

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = TrailSpace.screen)
            .padding(top = TrailSpace.item, bottom = TrailSpace.section)
    ) {
        Text(
            text = "This week",
            style = typography.title,
            color = colors.ink,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            text = weekRangeLabel(days),
            style = typography.label,
            color = colors.muted,
            modifier = Modifier.padding(top = 2.dp)
        )

        Spacer(modifier = Modifier.height(22.dp))

        days.forEachIndexed { index, day ->
            if (index > 0) {
                TrailDivider(modifier = Modifier.padding(vertical = 14.dp))
            }
            WeekDayRow(
                day = day,
                onSelectDay = onSelectDay
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        TrailDivider()

        Spacer(modifier = Modifier.height(18.dp))

        ActivityChartEntry(onClick = onOpenActivityChart)
    }
}

/**
 * One day of the week.
 *
 * The row is a history entry and not an editor. It shows the steps, the status and the workout
 * that the active plan prescribed for that date, and it opens the day when it is tapped.
 */
@Composable
private fun WeekDayRow(
    day: WeekDayUi,
    onSelectDay: (LocalDate) -> Unit
) {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = { onSelectDay(day.date) }
            )
            .semantics {
                contentDescription = "Open history for ${day.date.format(historyDateFormatter)}"
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.width(58.dp)) {
            Text(
                text = day.dayOfWeek.name.take(3).uppercase(),
                style = typography.caption,
                color = colors.muted
            )
            Text(
                text = day.date.dayOfMonth.toString(),
                style = typography.title,
                color = if (day.isToday) colors.ink else colors.inkSoft
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = NumberFormat.getIntegerInstance().format(day.steps),
                style = typography.title,
                color = colors.ink
            )
            Text(
                text = weekStatusLabel(day),
                style = typography.caption,
                color = if (day.status == DayStatus.TRACKING_GAP) colors.warning else colors.muted
            )
        }

        Text(
            text = day.focus,
            style = typography.body,
            color = colors.inkSoft,
            textAlign = TextAlign.End
        )
    }
}

@Composable
private fun ActivityChartEntry(onClick: () -> Unit) {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { contentDescription = "Open the training activity chart" },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = "Training activity", style = typography.body, color = colors.ink)
            Text(
                text = "See how consistently you trained",
                style = typography.caption,
                color = colors.muted,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        Text(text = "›", style = typography.title, color = colors.muted)
    }
}

internal fun statusLabel(status: DayStatus): String = when (status) {
    DayStatus.COMPLETED -> "Completed"
    DayStatus.PENDING -> "Pending"
    DayStatus.MISSED -> "Missed"
    DayStatus.TRACKING_GAP -> "Tracking gap"
    DayStatus.FUTURE -> "Upcoming"
    DayStatus.OUTSIDE_HISTORY -> "No history"
}

internal fun weekStatusLabel(day: WeekDayUi): String = when {
    day.status == DayStatus.MISSED && !day.hasActivityRecord -> "No record"
    else -> statusLabel(day.status)
}

private fun weekRangeLabel(days: List<WeekDayUi>): String {
    if (days.isEmpty()) return ""
    val first = days.first().date
    val last = days.last().date
    return "${first.format(rangeFormatter)} – ${last.format(rangeFormatter)}"
}
