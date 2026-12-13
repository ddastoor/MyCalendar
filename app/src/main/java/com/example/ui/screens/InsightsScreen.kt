package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.DailyAnalyticsPoint
import com.example.data.model.WeeklyAnalyticsReport
import com.example.ui.theme.EnergyLowColor
import com.example.ui.theme.EnergyPeakColor
import com.example.ui.theme.EnergySteadyColor
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.MonoTimeStyle
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val WEEK_FMT = DateTimeFormatter.ofPattern("MMM d")

@Composable
fun InsightsScreen(
    report: WeeklyAnalyticsReport,
    onPrevWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onProtectFocusBlock: () -> Unit,
    modifier: Modifier = Modifier
) {
    val meetingColor = MaterialTheme.colorScheme.primary
    val focusColor = MaterialTheme.colorScheme.tertiary
    val personalColor = MaterialTheme.colorScheme.secondary

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("insights_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Week switcher header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPrevWeek, modifier = Modifier.testTag("insights_prev_week")) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous week")
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Weekly Time Analytics", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "${report.weekStart.format(WEEK_FMT)} – ${report.weekStart.plusDays(6).format(WEEK_FMT)}",
                        style = MonoTimeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onNextWeek, modifier = Modifier.testTag("insights_next_week")) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next week")
                }
            }
        }

        // 2x2 KPI Metric Cards
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AnalyticsMetricCard(
                    label = "Meeting Load",
                    value = "${"%.1f".format(report.totalMeetingHours)}h",
                    subtitle = "${report.totalMeetingsCount} meeting(s)",
                    accent = meetingColor,
                    modifier = Modifier.weight(1f).testTag("metric_meeting_load")
                )
                AnalyticsMetricCard(
                    label = "Protected Focus",
                    value = "${"%.1f".format(report.totalFocusHours)}h",
                    subtitle = "Deep work blocks",
                    accent = focusColor,
                    modifier = Modifier.weight(1f).testTag("metric_focus_hours")
                )
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AnalyticsMetricCard(
                    label = "Fragmentation",
                    value = "${report.fragmentationScore}/100",
                    subtitle = if (report.fragmentationScore < 45) "Clean flow" else "High context switching",
                    accent = if (report.fragmentationScore < 45) focusColor else MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f).testTag("metric_fragmentation")
                )
                AnalyticsMetricCard(
                    label = "Busiest Day",
                    value = report.busiestDayLabel.take(3),
                    subtitle = report.busiestDayLabel,
                    accent = personalColor,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Stacked Daily Bar Chart (Jetpack Compose Canvas)
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth().testTag("weekly_stacked_chart")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Daily Schedule Breakdown", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        LegendDot(color = meetingColor, label = "Meetings")
                        LegendDot(color = focusColor, label = "Focus")
                        LegendDot(color = personalColor, label = "Personal")
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    WeeklyStackedBarChart(
                        points = report.dailyPoints,
                        meetingColor = meetingColor,
                        focusColor = focusColor,
                        personalColor = personalColor
                    )
                }
            }
        }

        // Energy Alignment Bar
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Bolt, contentDescription = null, tint = EnergyPeakColor)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Energy-Level Distribution", style = MaterialTheme.typography.titleMedium)
                    }
                    val total = (report.peakHoursUsed + report.steadyHoursUsed + report.lowHoursUsed).coerceAtLeast(0.1f)
                    val peakFrac = (report.peakHoursUsed / total).coerceIn(0f, 1f)
                    val steadyFrac = (report.steadyHoursUsed / total).coerceIn(0f, 1f)
                    val lowFrac = (report.lowHoursUsed / total).coerceIn(0f, 1f)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(16.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        if (peakFrac > 0.01f) {
                            Box(modifier = Modifier.weight(peakFrac).fillMaxSize().background(EnergyPeakColor))
                        }
                        if (steadyFrac > 0.01f) {
                            Box(modifier = Modifier.weight(steadyFrac).fillMaxSize().background(EnergySteadyColor))
                        }
                        if (lowFrac > 0.01f) {
                            Box(modifier = Modifier.weight(lowFrac).fillMaxSize().background(EnergyLowColor))
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Peak: ${"%.1f".format(report.peakHoursUsed)}h", style = MonoTimeStyle, color = EnergyPeakColor)
                        Text("Steady: ${"%.1f".format(report.steadyHoursUsed)}h", style = MonoTimeStyle, color = EnergySteadyColor)
                        Text("Low: ${"%.1f".format(report.lowHoursUsed)}h", style = MonoTimeStyle, color = EnergyLowColor)
                    }
                }
            }
        }

        // Coaching Insights + 1-Tap Focus Protection CTA
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Lightbulb, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Actionable Insights", style = MaterialTheme.typography.titleMedium)
            }
        }

        items(report.insights) { tip ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = tip,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }

        item {
            Button(
                onClick = onProtectFocusBlock,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("insights_protect_focus_button")
            ) {
                Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Protect a 90-Min Deep Work Sprint")
            }
        }

        item { Spacer(modifier = Modifier.height(72.dp)) }
    }
}

@Composable
private fun AnalyticsMetricCard(
    label: String,
    value: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(4.dp))
            Text(value, style = MonoMetricStyle, color = accent)
            Spacer(modifier = Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(modifier = Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun WeeklyStackedBarChart(
    points: List<DailyAnalyticsPoint>,
    meetingColor: Color,
    focusColor: Color,
    personalColor: Color
) {
    val maxHours = points.maxOfOrNull { it.meetingHours + it.focusHours + it.personalHours }
        ?.coerceAtLeast(4f) ?: 4f

    Column(modifier = Modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
        ) {
            val count = points.size.coerceAtLeast(1)
            val slotWidth = size.width / count
            val barWidth = (slotWidth * 0.48f).coerceAtMost(36.dp.toPx())

            points.forEachIndexed { index, pt ->
                val x = index * slotWidth + (slotWidth - barWidth) / 2f
                var currentBottom = size.height

                // Background rail
                drawRoundRect(
                    color = Color.Gray.copy(alpha = 0.12f),
                    topLeft = Offset(x, 0f),
                    size = Size(barWidth, size.height),
                    cornerRadius = CornerRadius(12f, 12f)
                )

                fun drawSegment(hours: Float, color: Color) {
                    if (hours <= 0.01f) return
                    val segHeight = (hours / maxHours) * size.height
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(x, (currentBottom - segHeight).coerceAtLeast(0f)),
                        size = Size(barWidth, segHeight),
                        cornerRadius = CornerRadius(10f, 10f)
                    )
                    currentBottom -= segHeight
                }

                drawSegment(pt.focusHours, focusColor)
                drawSegment(pt.meetingHours, meetingColor)
                drawSegment(pt.personalHours, personalColor)
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            points.forEach { pt ->
                Text(
                    text = pt.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }
}
