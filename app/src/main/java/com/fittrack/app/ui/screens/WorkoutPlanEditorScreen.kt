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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fittrack.app.domain.DayType
import com.fittrack.app.domain.ExerciseTarget
import com.fittrack.app.domain.PlanDayDefinition
import com.fittrack.app.domain.PlanExerciseDefinition
import com.fittrack.app.domain.ProgressionStep
import com.fittrack.app.domain.WorkoutPlanDefinition
import com.fittrack.app.domain.WorkoutPlanEditor
import com.fittrack.app.ui.design.TrailCard
import com.fittrack.app.ui.design.TrailDivider
import com.fittrack.app.ui.design.TrailPill
import com.fittrack.app.ui.design.TrailPrimaryButton
import com.fittrack.app.ui.design.TrailSpace
import com.fittrack.app.ui.design.TrailTextField
import com.fittrack.app.ui.design.TrailTheme
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * The in-app editor of a workout plan.
 *
 * The editor only works on a draft. Saving creates a new plan version with an effective date, so
 * the days that already happened keep the plan they were trained with.
 */
@Composable
fun WorkoutPlanEditorScreen(
    definition: WorkoutPlanDefinition,
    effectiveStart: LocalDate,
    today: LocalDate,
    modifier: Modifier = Modifier,
    errors: List<String> = emptyList(),
    saving: Boolean = false,
    onChange: ((WorkoutPlanDefinition) -> WorkoutPlanDefinition) -> Unit = {},
    onEffectiveStartChange: (LocalDate) -> Unit = {},
    onSave: () -> Unit = {},
    onBack: () -> Unit = {}
) {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography
    val days = definition.days.sortedBy { it.dayOfWeek }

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
            text = "Manage plan",
            style = typography.title,
            color = colors.ink,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            text = "Saving creates a new version. Days that already happened keep their plan.",
            style = typography.caption,
            color = colors.muted,
            modifier = Modifier.padding(top = 2.dp)
        )

        Spacer(modifier = Modifier.height(18.dp))

        TrailCard {
            TrailTextField(
                value = definition.name,
                onValueChange = { value -> onChange { current -> current.copy(name = value) } },
                label = "Plan name"
            )
            Spacer(modifier = Modifier.height(12.dp))
            TrailTextField(
                value = definition.description.orEmpty(),
                onValueChange = { value -> onChange { current -> current.copy(description = value) } },
                label = "Description"
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Programme length",
                    style = typography.label,
                    color = colors.muted,
                    modifier = Modifier.weight(1f)
                )
                TrailPill(
                    text = "−",
                    selected = false,
                    onClick = {
                        onChange { current -> WorkoutPlanEditor.setProgrammeDuration(current, current.durationWeeks - 1) }
                    }
                )
                Text(
                    text = "${definition.durationWeeks} weeks",
                    style = typography.label,
                    color = colors.inkSoft,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                TrailPill(
                    text = "+",
                    selected = false,
                    onClick = {
                        onChange { current -> WorkoutPlanEditor.setProgrammeDuration(current, current.durationWeeks + 1) }
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = "Effective start date",
            style = typography.body,
            color = colors.ink,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            text = "The new version starts on this date. Earlier days keep the plan they had.",
            style = typography.caption,
            color = colors.muted,
            modifier = Modifier.padding(top = 2.dp, bottom = 12.dp)
        )

        EffectiveDateChooser(
            selected = effectiveStart,
            today = today,
            onSelect = onEffectiveStartChange
        )

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "Weekdays",
            style = typography.body,
            color = colors.ink,
            modifier = Modifier.semantics { heading() }
        )
        Spacer(modifier = Modifier.height(10.dp))

        DayOfWeek.entries.forEach { day ->
            val dayDefinition = days.firstOrNull { it.dayOfWeek == day.value }
            if (dayDefinition == null) {
                MissingDayRow(
                    label = weekdayLabel(day.value),
                    onAdd = { onChange { current -> WorkoutPlanEditor.addDay(current, day.value) } }
                )
                Spacer(modifier = Modifier.height(10.dp))
            } else {
                PlanDayEditor(
                    day = dayDefinition,
                    programmeWeeks = definition.durationWeeks,
                    onChange = onChange
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        if (errors.isNotEmpty()) {
            TrailCard {
                Text(text = "The plan cannot be saved yet", style = typography.body, color = colors.warning)
                Spacer(modifier = Modifier.height(6.dp))
                errors.forEach { error ->
                    Text(text = "· $error", style = typography.caption, color = colors.warning)
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        TrailPrimaryButton(
            text = if (saving) "Saving…" else "Save plan",
            onClick = onSave,
            enabled = !saving,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun MissingDayRow(label: String, onAdd: () -> Unit) {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography
    TrailCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = label, style = typography.title, color = colors.ink)
                Text(
                    text = "Not part of this plan, so it is a rest day.",
                    style = typography.caption,
                    color = colors.muted
                )
            }
            TrailPill(text = "Add", selected = false, onClick = onAdd)
        }
    }
}

@Composable
private fun PlanDayEditor(
    day: PlanDayDefinition,
    programmeWeeks: Int,
    onChange: ((WorkoutPlanDefinition) -> WorkoutPlanDefinition) -> Unit
) {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography
    var expandedExercise by remember(day.dayOfWeek) { mutableStateOf<String?>(null) }

    TrailCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = weekdayLabel(day.dayOfWeek),
                style = typography.title,
                color = colors.ink,
                modifier = Modifier.weight(1f)
            )
            TrailPill(
                text = "Remove",
                selected = false,
                onClick = { onChange { current -> WorkoutPlanEditor.removeDay(current, day.dayOfWeek) } }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        DayTypeChooser(
            type = day.type,
            onSelect = { type ->
                onChange { current -> WorkoutPlanEditor.setDayType(current, day.dayOfWeek, type) }
            }
        )

        if (day.type == DayType.EXERCISE) {
            Spacer(modifier = Modifier.height(12.dp))
            TrailTextField(
                value = day.name,
                onValueChange = { value ->
                    onChange { current -> WorkoutPlanEditor.setDayName(current, day.dayOfWeek, value) }
                },
                label = "Day name"
            )
        }

        if (day.type == DayType.EXERCISE) {
            Spacer(modifier = Modifier.height(12.dp))
            day.exercises.sortedBy { it.position }.forEachIndexed { index, exercise ->
                if (index > 0) {
                    TrailDivider(modifier = Modifier.padding(vertical = 8.dp))
                }
                ExerciseEditorRow(
                    exercise = exercise,
                    dayOfWeek = day.dayOfWeek,
                    programmeWeeks = programmeWeeks,
                    expanded = expandedExercise == exercise.id,
                    onToggle = {
                        expandedExercise = if (expandedExercise == exercise.id) null else exercise.id
                    },
                    onChange = { updated ->
                        onChange { current ->
                            WorkoutPlanEditor.updateExercise(current, day.dayOfWeek, exercise.id) { updated }
                        }
                    },
                    onRemove = {
                        onChange { current -> WorkoutPlanEditor.removeExercise(current, day.dayOfWeek, exercise.id) }
                    },
                    onMoveUp = {
                        onChange { current ->
                            WorkoutPlanEditor.reorderExercise(current, day.dayOfWeek, exercise.id, -1)
                        }
                    },
                    onMoveDown = {
                        onChange { current ->
                            WorkoutPlanEditor.reorderExercise(current, day.dayOfWeek, exercise.id, 1)
                        }
                    },
                    onMoveToDay = { targetDay ->
                        onChange { current ->
                            WorkoutPlanEditor.moveExercise(
                                current,
                                day.dayOfWeek,
                                targetDay,
                                exercise.id,
                                0
                            )
                        }
                    }
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            TrailPill(
                text = "+ Add exercise",
                selected = false,
                onClick = {
                    onChange { current ->
                        val taken = current.dayFor(day.dayOfWeek)?.exercises?.map { it.id }?.toSet().orEmpty()
                        val exercise = PlanExerciseDefinition(
                            id = WorkoutPlanEditor.suggestedExerciseId("new exercise", taken),
                            name = "New exercise",
                            target = ExerciseTarget(sets = 1, repetitions = 1),
                            position = current.dayFor(day.dayOfWeek)?.exercises?.size ?: 0
                        )
                        WorkoutPlanEditor.addExercise(current, day.dayOfWeek, exercise)
                    }
                }
            )
        }
    }
}

@Composable
private fun ExerciseEditorRow(
    exercise: PlanExerciseDefinition,
    dayOfWeek: Int,
    programmeWeeks: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
    onChange: (PlanExerciseDefinition) -> Unit,
    onRemove: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onMoveToDay: (Int) -> Unit
) {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = exercise.name, style = typography.body, color = colors.ink)
                Text(
                    text = targetLabel(exercise.target),
                    style = typography.caption,
                    color = colors.muted
                )
            }
            TrailPill(
                text = if (expanded) "Done" else "Edit",
                selected = expanded,
                onClick = onToggle
            )
        }

        if (expanded) {
            Spacer(modifier = Modifier.height(12.dp))

            TrailTextField(
                value = exercise.name,
                onValueChange = { value -> onChange(exercise.copy(name = value)) },
                label = "Exercise name"
            )
            Spacer(modifier = Modifier.height(10.dp))
            TrailTextField(
                value = exercise.description.orEmpty(),
                onValueChange = { value -> onChange(exercise.copy(description = value)) },
                label = "Description"
            )
            Spacer(modifier = Modifier.height(10.dp))
            TrailTextField(
                value = exercise.id,
                onValueChange = { value -> onChange(exercise.copy(id = value.trim())) },
                label = "Identifier"
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TrailTextField(
                    value = exercise.target.sets?.toString().orEmpty(),
                    onValueChange = { value ->
                        onChange(
                            exercise.copy(
                                target = exercise.target.copy(sets = value.toIntOrNull())
                            )
                        )
                    },
                    label = "Sets",
                    digitsOnly = true,
                    modifier = Modifier.weight(1f)
                )
                if (exercise.target.repetitions != null || exercise.target.durationSeconds == null) {
                    TrailTextField(
                        value = exercise.target.repetitions?.toString().orEmpty(),
                        onValueChange = { value ->
                            onChange(
                                exercise.copy(
                                    target = exercise.target.copy(repetitions = value.toIntOrNull())
                                )
                            )
                        },
                        label = "Reps",
                        digitsOnly = true,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    TrailTextField(
                        value = exercise.target.durationSeconds?.toString().orEmpty(),
                        onValueChange = { value ->
                            onChange(
                                exercise.copy(
                                    target = exercise.target.copy(durationSeconds = value.toIntOrNull())
                                )
                            )
                        },
                        label = "Seconds",
                        digitsOnly = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                TrailTextField(
                    value = exercise.restSeconds?.toString().orEmpty(),
                    onValueChange = { value ->
                        onChange(exercise.copy(restSeconds = value.toIntOrNull()))
                    },
                    label = "Rest s",
                    digitsOnly = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TrailPill(text = "Move up", selected = false, onClick = onMoveUp)
                TrailPill(text = "Move down", selected = false, onClick = onMoveDown)
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "Move to another day",
                style = typography.caption,
                color = colors.muted
            )
            Spacer(modifier = Modifier.height(6.dp))
            DayOfWeek.entries.forEach { target ->
                if (target.value != dayOfWeek) {
                    TrailPill(
                        text = weekdayLabel(target.value),
                        selected = false,
                        onClick = { onMoveToDay(target.value) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Progression",
                style = typography.caption,
                color = colors.muted
            )
            Spacer(modifier = Modifier.height(6.dp))

            exercise.progression.forEach { step ->
                ProgressionRow(
                    step = step,
                    programmeWeeks = programmeWeeks,
                    onChange = { updated -> onChange(exercise.copy(progression = exercise.progression.map {
                        if (it.fromWeek == step.fromWeek) updated else it
                    })) },
                    onRemove = {
                        onChange(
                            exercise.copy(
                                progression = exercise.progression.filterNot { it.fromWeek == step.fromWeek }
                            )
                        )
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            TrailPill(
                text = "+ Add progression step",
                selected = false,
                onClick = {
                    val nextWeek = (exercise.progression.maxOfOrNull { it.toWeek } ?: 0) + 1
                    onChange(
                        exercise.copy(
                            progression = exercise.progression + ProgressionStep(
                                fromWeek = nextWeek.coerceAtMost(programmeWeeks),
                                toWeek = programmeWeeks,
                                target = exercise.target
                            )
                        )
                    )
                }
            )

            Spacer(modifier = Modifier.height(10.dp))

            TrailPill(text = "Remove exercise", selected = false, onClick = onRemove)
        }
    }
}

@Composable
private fun ProgressionRow(
    step: ProgressionStep,
    programmeWeeks: Int,
    onChange: (ProgressionStep) -> Unit,
    onRemove: () -> Unit
) {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography
    TrailCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Weeks ${step.fromWeek}–${step.toWeek}",
                style = typography.label,
                color = colors.inkSoft,
                modifier = Modifier.weight(1f)
            )
            TrailPill(text = "Remove", selected = false, onClick = onRemove)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TrailTextField(
                value = step.fromWeek.toString(),
                onValueChange = { value ->
                    onChange(step.copy(fromWeek = value.toIntOrNull() ?: step.fromWeek))
                },
                label = "From",
                digitsOnly = true,
                modifier = Modifier.weight(1f)
            )
            TrailTextField(
                value = step.toWeek.toString(),
                onValueChange = { value ->
                    onChange(step.copy(toWeek = value.toIntOrNull() ?: step.toWeek))
                },
                label = "To",
                digitsOnly = true,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TrailTextField(
                value = step.target.sets?.toString().orEmpty(),
                onValueChange = { value ->
                    onChange(step.copy(target = step.target.copy(sets = value.toIntOrNull())))
                },
                label = "Sets",
                digitsOnly = true,
                modifier = Modifier.weight(1f)
            )
            if (step.target.repetitions != null || step.target.durationSeconds == null) {
                TrailTextField(
                    value = step.target.repetitions?.toString().orEmpty(),
                    onValueChange = { value ->
                        onChange(step.copy(target = step.target.copy(repetitions = value.toIntOrNull())))
                    },
                    label = "Reps",
                    digitsOnly = true,
                    modifier = Modifier.weight(1f)
                )
            } else {
                TrailTextField(
                    value = step.target.durationSeconds?.toString().orEmpty(),
                    onValueChange = { value ->
                        onChange(step.copy(target = step.target.copy(durationSeconds = value.toIntOrNull())))
                    },
                    label = "Seconds",
                    digitsOnly = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Text(
            text = "Programme length is $programmeWeeks weeks.",
            style = typography.caption,
            color = colors.muted
        )
    }
}
