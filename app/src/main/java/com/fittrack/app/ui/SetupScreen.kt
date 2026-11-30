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
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fittrack.app.domain.GoalChoices
import com.fittrack.app.ui.design.TrailPrimaryButton
import com.fittrack.app.ui.design.TrailPill
import com.fittrack.app.ui.design.TrailSpace
import com.fittrack.app.ui.design.TrailTheme
import java.text.NumberFormat

/**
 * The first screen of a new installation.
 *
 * It asks for the daily step goal and for the permission of the step counter. The training days
 * are not asked for, because the workout plan is the only authority of the schedule: the
 * built-in programme is used until a plan of the user is imported and approved.
 */
@Composable
fun SetupScreen(
    permissionGranted: Boolean,
    onRequestPermission: () -> Unit,
    onSave: (goal: Int) -> Unit
) {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography
    var selectedGoal by remember { mutableStateOf<Int?>(null) }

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
            text = "Choose your daily step goal. The built-in programme decides which days are " +
                "workout days until you import a plan of your own.",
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
                if (goal != null) {
                    onSave(goal)
                }
            },
            enabled = permissionGranted && selectedGoal != null,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
