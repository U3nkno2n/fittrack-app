package com.fittrack.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fittrack.app.domain.ActivityDay
import com.fittrack.app.domain.ActivityLevel
import com.fittrack.app.domain.ExerciseActivityCalculator
import com.fittrack.app.domain.ExerciseActivitySummary
import com.fittrack.app.ui.design.TrailCard
import com.fittrack.app.ui.design.TrailDivider
import com.fittrack.app.ui.design.TrailPill
import com.fittrack.app.ui.design.TrailSpace
import com.fittrack.app.ui.design.TrailTheme
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** The touch target of a day. It is large enough to select a day reliably. */
private val cellTouchSize = 48.dp

/** The visible square of a day. It stays small, so the chart keeps its GitHub shape. */
private val cellVisualSize = 18.dp
private val columnWidth = cellTouchSize
private val weekdayLabelWidth = 30.dp
private val monthLabelHeight = 18.dp
private val monthFormatter = DateTimeFormatter.ofPattern("MMM")
private val fullDateFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy")

@Composable
fun ExerciseActivityScreen(
    summary: ExerciseActivitySummary,
    modifier: Modifier = Modifier,
    selectedDate: LocalDate? = null,
    onBack: () -> Unit = {},
    onSelectDate: (LocalDate) -> Unit = {}
) {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = TrailSpace.screen)
            .padding(top = TrailSpace.item, bottom = TrailSpace.section)
    ) {
        TrailPill(text = "Back", selected = false, onClick = onBack)
        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = "Training activity",
            style = typography.title,
            color = colors.ink,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            text = summaryRangeLabel(summary),
            style = typography.label,
            color = colors.muted,
            modifier = Modifier.padding(top = 2.dp)
        )

        Spacer(modifier = Modifier.height(20.dp))

        if (!summary.hasData) {
            TrailCard {
                Text(
                    text = "No training activity in this period yet.",
                    style = typography.body,
                    color = colors.ink
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "The chart fills in as soon as you check off the exercises of a day.",
                    style = typography.caption,
                    color = colors.muted
                )
            }
        } else {
            ActivityHeatmap(
                summary = summary,
                selectedDate = selectedDate,
                onSelectDate = onSelectDate
            )

            Spacer(modifier = Modifier.height(22.dp))

            ActivityLegend()
        }

        Spacer(modifier = Modifier.height(22.dp))

        TrailDivider()

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = "This period",
            style = typography.body,
            color = colors.ink,
            modifier = Modifier.semantics { heading() }
        )
        Spacer(modifier = Modifier.height(12.dp))

        ActivityMetricRow(
            label = "Workouts completed",
            value = summary.workoutsCompleted.toString()
        )
        ActivityMetricRow(
            label = "Exercise completion",
            value = "${summary.completionRate}%"
        )
        ActivityMetricRow(
            label = "Active training days",
            value = summary.activeTrainingDays.toString()
        )
        ActivityMetricRow(
            label = "Last 30 days",
            value = "${summary.workoutsLast30Days} workouts"
        )

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = "A day counts as completed when every prescribed exercise was checked off. " +
                "Rest days and days that were never tracked are shown separately.",
            style = typography.caption,
            color = colors.muted
        )
    }
}

@Composable
private fun ActivityHeatmap(
    summary: ExerciseActivitySummary,
    selectedDate: LocalDate?,
    onSelectDate: (LocalDate) -> Unit
) {
    val columns = remember(summary.days) {
        ExerciseActivityCalculator.weekColumns(summary.days)
    }
    val horizontalScroll = rememberScrollState()

    Row(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.width(weekdayLabelWidth)) {
            Spacer(modifier = Modifier.height(monthLabelHeight))
            DayOfWeek.entries.forEach { day ->
                Box(
                    modifier = Modifier.size(cellTouchSize),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = day.name.take(1),
                        style = TrailTheme.typography.caption,
                        color = TrailTheme.colors.muted,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(horizontalScroll)
        ) {
            Row(modifier = Modifier.height(monthLabelHeight)) {
                columns.forEach { week ->
                    Box(
                        modifier = Modifier.width(columnWidth),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        val label = monthLabel(week.firstNotNullOfOrNull { it }?.date)
                        if (label != null) {
                            Text(
                                text = label,
                                style = TrailTheme.typography.caption,
                                color = TrailTheme.colors.muted,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            Row {
                columns.forEach { week ->
                    Column {
                        (0..6).forEach { index ->
                            val day = week.getOrNull(index)
                            if (day == null) {
                                Spacer(modifier = Modifier.size(cellTouchSize))
                            } else {
                                ActivityCell(
                                    day = day,
                                    selected = day.date == selectedDate,
                                    onSelectDate = onSelectDate
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityCell(
    day: ActivityDay,
    selected: Boolean,
    onSelectDate: (LocalDate) -> Unit
) {
    val colors = TrailTheme.colors
    val fill = activityColor(day.level, colors.surface, colors.halo, colors.rule, colors.accent, colors.muted)
    Box(
        modifier = Modifier
            .size(cellTouchSize)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = { onSelectDate(day.date) }
            )
            .semantics {
                contentDescription = activityDescription(day)
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(cellVisualSize)
                .clip(RoundedCornerShape(4.dp))
                .background(fill)
        ) {
            if (day.level == ActivityLevel.UNKNOWN) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val step = 4.dp.toPx()
                    var offset = -size.height
                    while (offset < size.width) {
                        drawLine(
                            color = colors.rule,
                            start = androidx.compose.ui.geometry.Offset(offset, size.height),
                            end = androidx.compose.ui.geometry.Offset(offset + size.height, 0f),
                            strokeWidth = 1.dp.toPx()
                        )
                        offset += step
                    }
                }
            }
            if (day.level == ActivityLevel.UNKNOWN || day.level == ActivityLevel.REST) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .border(
                            width = 1.dp,
                            color = colors.rule.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(4.dp)
                        )
                )
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .border(
                            width = 2.dp,
                            color = colors.ink,
                            shape = RoundedCornerShape(4.dp)
                        )
                )
            }
        }
    }
}

@Composable
private fun ActivityLegend() {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography
    val entries = listOf(
        ActivityLevel.NONE to "Nothing done",
        ActivityLevel.LOW to "Some done",
        ActivityLevel.MEDIUM to "Most done",
        ActivityLevel.HIGH to "All done",
        ActivityLevel.REST to "Rest day",
        ActivityLevel.UNKNOWN to "Not tracked"
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        entries.chunked(2).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                row.forEach { (level, label) ->
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LegendSwatch(level = level)
                        Text(
                            text = label,
                            style = typography.caption,
                            color = colors.muted,
                            modifier = Modifier.padding(start = 7.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendSwatch(level: ActivityLevel) {
    val colors = TrailTheme.colors
    Box(
        modifier = Modifier
            .size(12.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(activityColor(level, colors.surface, colors.halo, colors.rule, colors.accent, colors.muted))
            .border(
                width = 1.dp,
                color = colors.rule.copy(alpha = if (level == ActivityLevel.UNKNOWN) 0.55f else 0.35f),
                shape = RoundedCornerShape(3.dp)
            )
    )
}

@Composable
private fun ActivityMetricRow(label: String, value: String) {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = typography.label, color = colors.muted)
        Text(text = value, style = typography.label, color = colors.inkSoft)
    }
}

private fun activityColor(
    level: ActivityLevel,
    surface: Color,
    halo: Color,
    rule: Color,
    accent: Color,
    muted: Color
): Color = when (level) {
    ActivityLevel.NONE -> rule.copy(alpha = 0.9f)
    ActivityLevel.LOW -> halo
    ActivityLevel.MEDIUM -> muted.copy(alpha = 0.55f)
    ActivityLevel.HIGH -> accent
    ActivityLevel.REST -> surface
    ActivityLevel.UNKNOWN -> Color.Transparent
}

private fun activityDescription(day: ActivityDay): String {
    val date = day.date.format(fullDateFormatter)
    return when (day.level) {
        ActivityLevel.NONE -> "$date, workout missed"
        ActivityLevel.LOW -> "$date, ${day.completed} of ${day.prescribed} exercises completed"
        ActivityLevel.MEDIUM -> "$date, ${day.completed} of ${day.prescribed} exercises completed"
        ActivityLevel.HIGH -> "$date, workout completed"
        ActivityLevel.REST -> "$date, rest day"
        ActivityLevel.UNKNOWN -> "$date, not tracked"
    }
}

private fun monthLabel(date: LocalDate?): String? {
    if (date == null) return null
    val previous = date.minusDays(7)
    return if (previous.month != date.month) date.format(monthFormatter) else null
}

private fun summaryRangeLabel(summary: ExerciseActivitySummary): String {
    val formatter = DateTimeFormatter.ofPattern("d MMMM yyyy")
    return "${summary.start.format(formatter)} – ${summary.end.format(formatter)}"
}
