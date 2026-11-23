package com.fittrack.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fittrack.app.domain.DayStatus
import com.fittrack.app.domain.DayType
import com.fittrack.app.ui.FitTrackUiState
import com.fittrack.app.ui.WeekDayUi
import com.fittrack.app.ui.design.TrailDivider
import com.fittrack.app.ui.design.TrailPill
import com.fittrack.app.ui.design.TrailSpace
import com.fittrack.app.ui.design.TrailTheme
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val rangeFormatter = DateTimeFormatter.ofPattern("d MMMM")

@Composable
fun WeekScreen(
    state: FitTrackUiState,
    onSetDayType: (LocalDate, DayType?) -> Unit,
    modifier: Modifier = Modifier
) {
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
        Text(text = "This week", style = typography.title, color = colors.ink)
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
            WeekDayRow(day = day, onSetDayType = onSetDayType)
        }
    }
}

@Composable
private fun WeekDayRow(
    day: WeekDayUi,
    onSetDayType: (LocalDate, DayType?) -> Unit
) {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography
    var editing by remember(day.date) { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = { editing = !editing }
                ),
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
                    text = statusLabel(day.status),
                    style = typography.caption,
                    color = if (day.status == DayStatus.TRACKING_GAP) colors.warning else colors.muted
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (day.dayType == DayType.REST) "Rest" else "Exercise",
                    style = typography.body,
                    color = colors.inkSoft,
                    textAlign = TextAlign.End
                )
                if (day.hasOverride) {
                    Text(
                        text = "edited",
                        style = typography.caption,
                        color = colors.muted
                    )
                }
            }
        }

        if (editing) {
            Row(
                modifier = Modifier.padding(top = 12.dp, start = 58.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TrailPill(
                    text = "Exercise",
                    selected = day.dayType == DayType.EXERCISE,
                    onClick = {
                        onSetDayType(day.date, DayType.EXERCISE)
                        editing = false
                    }
                )
                TrailPill(
                    text = "Rest",
                    selected = day.dayType == DayType.REST,
                    onClick = {
                        onSetDayType(day.date, DayType.REST)
                        editing = false
                    }
                )
            }
            if (day.hasOverride) {
                Spacer(modifier = Modifier.height(8.dp))
                TrailPill(
                    text = "Use saved schedule",
                    selected = false,
                    onClick = {
                        onSetDayType(day.date, null)
                        editing = false
                    },
                    modifier = Modifier.padding(start = 58.dp)
                )
            }
        }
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

private fun weekRangeLabel(days: List<WeekDayUi>): String {
    if (days.isEmpty()) return ""
    val first = days.first().date
    val last = days.last().date
    return "${first.format(rangeFormatter)} – ${last.format(rangeFormatter)}"
}
