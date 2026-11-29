package com.fittrack.app.ui.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun TrailPill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val colors = TrailTheme.colors
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(TrailShapes.pill)
            .background(if (selected) colors.accent else colors.surface)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 18.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = TrailTheme.typography.body,
            color = when {
                !enabled -> colors.muted.copy(alpha = 0.5f)
                selected -> colors.onAccent
                else -> colors.inkSoft
            }
        )
    }
}

@Composable
fun TrailPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val colors = TrailTheme.colors
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .clip(TrailShapes.pill)
            .background(if (enabled) colors.accent else colors.rule.copy(alpha = 0.55f))
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 28.dp, vertical = 15.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = TrailTheme.typography.body,
            color = if (enabled) colors.onAccent else colors.background
        )
    }
}

@Composable
fun TrailMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    unit: String? = null
) {
    val colors = TrailTheme.colors
    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(colors.rule)
        )
        Text(
            text = label,
            style = TrailTheme.typography.label,
            color = colors.muted,
            modifier = Modifier.padding(top = 10.dp)
        )
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                style = TrailTheme.typography.metric,
                color = colors.ink
            )
            if (unit != null) {
                Text(
                    text = unit,
                    style = TrailTheme.typography.label,
                    color = colors.muted,
                    modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
                )
            }
        }
    }
}

@Composable
fun TrailStatusLabel(
    text: String,
    modifier: Modifier = Modifier,
    dotColor: Color = TrailTheme.colors.muted
) {
    val colors = TrailTheme.colors
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Canvas(modifier = Modifier.size(7.dp)) {
            drawCircle(color = dotColor, radius = size.minDimension / 2f)
        }
        Text(text = text, style = TrailTheme.typography.label, color = colors.muted)
    }
}

@Composable
fun TrailDayTypePill(
    dayType: String,
    modifier: Modifier = Modifier,
    outlined: Boolean = false
) {
    val colors = TrailTheme.colors
    Row(
        modifier = modifier
            .clip(TrailShapes.pill)
            .background(if (outlined) Color.Transparent else colors.accent)
            .then(
                if (outlined) {
                    Modifier.border(1.dp, colors.ink, TrailShapes.pill)
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Canvas(modifier = Modifier.size(7.dp)) {
            if (outlined) {
                drawCircle(
                    color = colors.ink,
                    radius = size.minDimension / 2f,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
                )
            } else {
                drawCircle(color = colors.onAccent, radius = size.minDimension / 2f)
            }
        }
        Text(
            text = dayType,
            style = TrailTheme.typography.label,
            color = if (outlined) colors.ink else colors.onAccent
        )
    }
}

@Composable
fun TrailDivider(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(TrailTheme.colors.rule.copy(alpha = 0.7f))
    )
}

@Composable
fun TrailCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(TrailShapes.sheet)
            .background(TrailTheme.colors.surface)
            .padding(16.dp)
    ) {
        Column(content = content)
    }
}

@Composable
fun TrailTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    digitsOnly: Boolean = false
) {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography
    Column(modifier = modifier) {
        Text(text = label, style = typography.caption, color = colors.muted)
        BasicTextField(
            value = value,
            onValueChange = { next ->
                onValueChange(if (digitsOnly) next.filter { it.isDigit() } else next)
            },
            singleLine = singleLine,
            textStyle = typography.body.copy(color = colors.ink),
            cursorBrush = SolidColor(colors.accent),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.background)
                .padding(horizontal = 14.dp, vertical = 11.dp)
        )
    }
}

enum class TrailTab(val label: String) {
    TODAY("Today"),
    WEEK("Week"),
    SETTINGS("Settings")
}

@Composable
fun TrailBottomBar(
    selected: TrailTab,
    onSelect: (TrailTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TrailTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.background)
            .padding(horizontal = TrailSpace.screen, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        TrailTab.entries.forEach { tab ->
            val isSelected = tab == selected
            Column(
                modifier = Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Tab,
                    onClick = { onSelect(tab) }
                ),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .clip(TrailShapes.pill)
                        .background(if (isSelected) colors.accent else Color.Transparent)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    TrailNavIcon(
                        tab = tab,
                        tint = if (isSelected) colors.onAccent else colors.muted
                    )
                }
                Text(
                    text = tab.label,
                    style = TrailTheme.typography.caption,
                    color = if (isSelected) colors.ink else colors.muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun TrailNavIcon(tab: TrailTab, tint: Color) {
    Canvas(modifier = Modifier.size(20.dp)) {
        when (tab) {
            TrailTab.TODAY -> {
                val radius = size.minDimension * 0.36f
                drawCircle(
                    color = tint,
                    radius = radius,
                    center = Offset(size.width / 2f, size.height / 2f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.8.dp.toPx())
                )
                drawCircle(
                    color = tint,
                    radius = radius * 0.34f,
                    center = Offset(size.width / 2f, size.height / 2f)
                )
            }

            TrailTab.WEEK -> {
                val widths = listOf(0.18f, 0.34f, 0.52f, 0.70f, 0.88f)
                val barWidth = size.width * 0.11f
                val gap = (size.width - barWidth * widths.size) / (widths.size - 1)
                widths.forEachIndexed { index, ratio ->
                    val height = size.height * ratio
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(index * (barWidth + gap), (size.height - height) / 2f),
                        size = Size(barWidth, height),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth / 2f)
                    )
                }
            }

            TrailTab.SETTINGS -> {
                val stroke = 1.8.dp.toPx()
                val knobRadius = size.minDimension * 0.16f
                val firstY = size.height * 0.32f
                val secondY = size.height * 0.68f
                drawLine(
                    color = tint,
                    start = Offset(size.width * 0.12f, firstY),
                    end = Offset(size.width * 0.88f, firstY),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = tint,
                    start = Offset(size.width * 0.12f, secondY),
                    end = Offset(size.width * 0.88f, secondY),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                drawCircle(
                    color = tint,
                    radius = knobRadius,
                    center = Offset(size.width * 0.36f, firstY)
                )
                drawCircle(
                    color = tint,
                    radius = knobRadius,
                    center = Offset(size.width * 0.66f, secondY)
                )
            }
        }
    }
}
