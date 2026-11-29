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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fittrack.app.domain.DayType
import com.fittrack.app.domain.GoalChoices
import com.fittrack.app.domain.TrackingStatus
import com.fittrack.app.domain.WeeklySchedule
import com.fittrack.app.ui.FitTrackUiState
import com.fittrack.app.ui.design.TrailCard
import com.fittrack.app.ui.design.TrailDivider
import com.fittrack.app.ui.design.TrailPill
import com.fittrack.app.ui.design.TrailPrimaryButton
import com.fittrack.app.ui.design.TrailSpace
import com.fittrack.app.ui.design.TrailStatusLabel
import com.fittrack.app.ui.design.TrailTheme
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val historyDateFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy")

@Composable
fun SettingsScreen(
    state: FitTrackUiState,
    permissionGranted: Boolean,
    onRequestPermission: () -> Unit,
    onGoalChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    notificationsBlocked: Boolean = false,
    onOpenNotificationSettings: () -> Unit = {},
    onScheduleChange: (WeeklySchedule) -> Unit = {},
    onOpenActivePlan: () -> Unit = {},
    onOpenEditor: () -> Unit = {},
    onOpenPendingSubmissions: () -> Unit = {},
    onImportJson: () -> Unit = {},
    onExportJson: () -> Unit = {}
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
        Text(
            text = "Settings",
            style = typography.title,
            color = colors.ink,
            modifier = Modifier.semantics { heading() }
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
                        selected = state.goal == goal,
                        onClick = { onGoalChange(goal) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }

        Spacer(modifier = Modifier.height(26.dp))

        Text(text = "Weekly schedule", style = typography.body, color = colors.ink)
        Text(
            text = "Exercise or Rest for each day. Advisory only, the daily goal always applies.",
            style = typography.caption,
            color = colors.muted,
            modifier = Modifier.padding(top = 2.dp, bottom = 12.dp)
        )

        WeeklyScheduleRows(
            schedule = state.schedule,
            onScheduleChange = onScheduleChange
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "The built-in programme rests on Sunday. A custom workout plan can prescribe " +
                "Sunday exercises.",
            style = typography.caption,
            color = colors.muted
        )

        Spacer(modifier = Modifier.height(26.dp))

        Text(text = "Workout plan", style = typography.body, color = colors.ink)
        Text(
            text = "Plans live on this device. An imported plan waits for your approval.",
            style = typography.caption,
            color = colors.muted,
            modifier = Modifier.padding(top = 2.dp, bottom = 12.dp)
        )

        WorkoutPlanSection(
            state = state,
            onOpenActivePlan = onOpenActivePlan,
            onOpenEditor = onOpenEditor,
            onOpenPendingSubmissions = onOpenPendingSubmissions,
            onImportJson = onImportJson,
            onExportJson = onExportJson
        )

        Spacer(modifier = Modifier.height(18.dp))

        TrailDivider()

        Spacer(modifier = Modifier.height(18.dp))

        Text(text = "Tracking", style = typography.body, color = colors.ink)
        Spacer(modifier = Modifier.height(12.dp))

        TrailStatusLabel(
            text = trackingLabel(state.trackingStatus),
            dotColor = if (state.trackingStatus == TrackingStatus.OK) {
                colors.muted
            } else {
                colors.warning
            }
        )
        Spacer(modifier = Modifier.height(8.dp))
        TrailStatusLabel(
            text = if (permissionGranted) {
                "Activity permission granted"
            } else {
                "Activity permission missing"
            },
            dotColor = if (permissionGranted) colors.muted else colors.warning
        )

        if (!permissionGranted) {
            Spacer(modifier = Modifier.height(12.dp))
            TrailPrimaryButton(
                text = "Allow activity permission",
                onClick = onRequestPermission,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (notificationsBlocked) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Notifications are blocked. Step tracking keeps running, but the tracking notification stays hidden.",
                style = typography.body,
                color = colors.warning
            )
            Spacer(modifier = Modifier.height(10.dp))
            TrailPrimaryButton(
                text = "Open notification settings",
                onClick = onOpenNotificationSettings,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        InfoRow(label = "Tracking started", value = trackingStartLabel(state.trackingStartedAt))
        InfoRow(label = "History starts", value = historyStartLabel(state.historyStartEpochDay))
    }
}

@Composable
private fun WeeklyScheduleRows(
    schedule: WeeklySchedule,
    onScheduleChange: (WeeklySchedule) -> Unit
) {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography

    (1..7).forEach { dayOfWeek ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = weekdayName(dayOfWeek),
                style = typography.body,
                color = colors.inkSoft,
                modifier = Modifier.weight(1f)
            )
            if (dayOfWeek == DayOfWeek.SUNDAY.value) {
                TrailPill(
                    text = "Rest",
                    selected = true,
                    onClick = { onScheduleChange(schedule.withType(dayOfWeek, DayType.REST)) }
                )
            } else {
                TrailPill(
                    text = "Exercise",
                    selected = schedule.typeFor(dayOfWeek) == DayType.EXERCISE,
                    onClick = { onScheduleChange(schedule.withType(dayOfWeek, DayType.EXERCISE)) },
                    modifier = Modifier.padding(end = 8.dp)
                )
                TrailPill(
                    text = "Rest",
                    selected = schedule.typeFor(dayOfWeek) == DayType.REST,
                    onClick = { onScheduleChange(schedule.withType(dayOfWeek, DayType.REST)) }
                )
            }
        }
    }
}

private fun weekdayName(dayOfWeek: Int): String = when (dayOfWeek) {
    1 -> "Monday"
    2 -> "Tuesday"
    3 -> "Wednesday"
    4 -> "Thursday"
    5 -> "Friday"
    6 -> "Saturday"
    else -> "Sunday"
}

@Composable
private fun WorkoutPlanSection(
    state: FitTrackUiState,
    onOpenActivePlan: () -> Unit,
    onOpenEditor: () -> Unit,
    onOpenPendingSubmissions: () -> Unit,
    onImportJson: () -> Unit,
    onExportJson: () -> Unit
) {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography
    val plan = state.plan
    val active = plan.active

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TrailCard {
            Text(text = "Active plan", style = typography.label, color = colors.muted)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = active?.name ?: "Bodyweight programme",
                style = typography.title,
                color = colors.ink
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = active?.let {
                    "Version ${it.versionNumber} · Effective ${it.effectiveStart.format(historyDateFormatter)}"
                } ?: "Version 1 · Active since the start of your history",
                style = typography.caption,
                color = colors.muted
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TrailPill(text = "Manage plan", selected = false, onClick = onOpenEditor)
                TrailPill(text = "Details", selected = false, onClick = onOpenActivePlan)
            }
        }

        plan.upcoming?.let { upcoming ->
            TrailCard {
                Text(text = "Scheduled change", style = typography.label, color = colors.muted)
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = upcoming.name, style = typography.body, color = colors.ink)
                Text(
                    text = "Starts ${upcoming.effectiveStart.format(historyDateFormatter)}",
                    style = typography.caption,
                    color = colors.muted
                )
            }
        }

        TrailCard {
            Text(text = "Pending submissions", style = typography.label, color = colors.muted)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (plan.pending.isEmpty()) {
                    "No plan is waiting for review"
                } else {
                    "${plan.pending.size} waiting for review"
                },
                style = typography.body,
                color = colors.ink
            )
            Spacer(modifier = Modifier.height(12.dp))
            TrailPill(
                text = "Review",
                selected = false,
                onClick = onOpenPendingSubmissions
            )
        }

        ImportJsonCard(onImportJson = onImportJson)
        ExportJsonCard(onExportJson = onExportJson)
    }
}

/** The card that starts a JSON import. */
@Composable
internal fun ImportJsonCard(onImportJson: () -> Unit) {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography
    TrailCard {
        Text(text = "Import JSON", style = typography.label, color = colors.muted)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Choose a FitTrack plan file from this device.",
            style = typography.caption,
            color = colors.muted
        )
        Spacer(modifier = Modifier.height(12.dp))
        TrailPill(text = "Import JSON", selected = false, onClick = onImportJson)
    }
}

/** The card that writes the active plan into a file of the user. */
@Composable
internal fun ExportJsonCard(onExportJson: () -> Unit) {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography
    TrailCard {
        Text(text = "Export JSON", style = typography.label, color = colors.muted)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Save the active plan as a JSON file that FitTrack can import again.",
            style = typography.caption,
            color = colors.muted
        )
        Spacer(modifier = Modifier.height(12.dp))
        TrailPill(text = "Export JSON", selected = false, onClick = onExportJson)
    }
}

/** The message that reports the result of an import. */
@Composable
internal fun PlanFeedbackCard(message: String, onDismiss: () -> Unit) {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography
    TrailCard {
        Text(text = message, style = typography.body, color = colors.ink)
        Spacer(modifier = Modifier.height(10.dp))
        TrailPill(text = "Dismiss", selected = false, onClick = onDismiss)
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = typography.label, color = colors.muted)
        Text(text = value, style = typography.label, color = colors.inkSoft)
    }
}

private fun trackingStartLabel(trackingStartedAt: Long?): String {
    if (trackingStartedAt == null) return "Not started"
    val date = Instant.ofEpochMilli(trackingStartedAt).atZone(ZoneId.systemDefault()).toLocalDate()
    return date.format(historyDateFormatter)
}

private fun historyStartLabel(historyStartEpochDay: Long?): String {
    if (historyStartEpochDay == null) return "Not set"
    return LocalDate.ofEpochDay(historyStartEpochDay).format(historyDateFormatter)
}
