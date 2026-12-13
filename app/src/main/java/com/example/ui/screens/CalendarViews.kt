package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.times
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.Checkbox
import androidx.compose.ui.text.style.TextDecoration
import com.example.R
import com.example.data.model.CalendarEvent
import com.example.data.model.CalendarTask
import com.example.data.model.EnergyLevel
import com.example.data.model.EventType
import com.example.ui.theme.EnergyLowColor
import com.example.ui.theme.EnergyPeakColor
import com.example.ui.theme.EnergySteadyColor
import com.example.ui.theme.EventColorPalette
import com.example.ui.theme.MonoTimeStyle
import com.example.ui.theme.NowIndicatorRed
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

private val TIME_FMT = DateTimeFormatter.ofPattern("h:mm a")
private val SHORT_TIME_FMT = DateTimeFormatter.ofPattern("HH:mm")

@Composable
fun MiniMonthCalendar(
    selectedDate: LocalDate,
    events: List<CalendarEvent>,
    onSelectDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    val month = YearMonth.from(selectedDate)
    val firstDay = month.atDay(1)
    val startOffset = (firstDay.dayOfWeek.value % 7) // Sun = 0
    val daysInMonth = month.lengthOfMonth()
    val today = LocalDate.now()
    val eventDates = events.map { it.startDate() }.toSet()

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("mini_month_calendar"),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { onSelectDate(selectedDate.minusMonths(1)) },
                    modifier = Modifier.testTag("mini_month_prev")
                ) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month")
                }
                Text(
                    text = "${month.month.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${month.year}",
                    style = MaterialTheme.typography.titleMedium
                )
                IconButton(
                    onClick = { onSelectDate(selectedDate.plusMonths(1)) },
                    modifier = Modifier.testTag("mini_month_next")
                ) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month")
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                listOf("S", "M", "T", "W", "T", "F", "S").forEach { d ->
                    Text(
                        text = d,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))

            val totalCells = ((startOffset + daysInMonth + 6) / 7) * 7
            for (row in 0 until (totalCells / 7)) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    for (col in 0 until 7) {
                        val dayNum = row * 7 + col - startOffset + 1
                        if (dayNum in 1..daysInMonth) {
                            val cellDate = month.atDay(dayNum)
                            val isSelected = cellDate == selectedDate
                            val isToday = cellDate == today
                            val hasEvent = cellDate in eventDates
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clip(CircleShape)
                                    .clickable { onSelectDate(cellDate) },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    isSelected -> MaterialTheme.colorScheme.primary
                                                    isToday -> MaterialTheme.colorScheme.primaryContainer
                                                    else -> Color.Transparent
                                                }
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = dayNum.toString(),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = when {
                                                isSelected -> MaterialTheme.colorScheme.onPrimary
                                                isToday -> MaterialTheme.colorScheme.onPrimaryContainer
                                                else -> MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                    }
                                    if (hasEvent) {
                                        Box(
                                            modifier = Modifier
                                                .padding(top = 2.dp)
                                                .size(4.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primary)
                                        )
                                    }
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f).height(40.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ScheduleAgendaView(
    selectedDate: LocalDate,
    events: List<CalendarEvent>,
    onEventClick: (CalendarEvent) -> Unit,
    onCreateEventClick: () -> Unit,
    tasks: List<CalendarTask> = emptyList(),
    onToggleTask: (CalendarTask) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val zone = ZoneId.systemDefault()
    val cutoff = selectedDate.minusDays(1)
    val upcoming = events.filter { !it.startDate(zone).isBefore(cutoff) }
    val groupedEvents = upcoming.groupBy { it.startDate(zone) }
    val groupedTasks = tasks
        .filter { !it.isCompleted && it.dueEpochMillis != null }
        .mapNotNull { task ->
            val dueDate = Instant.ofEpochMilli(task.dueEpochMillis!!).atZone(zone).toLocalDate()
            if (!dueDate.isBefore(cutoff)) dueDate to task else null
        }
        .groupBy({ it.first }, { it.second })

    val allDates = (groupedEvents.keys + groupedTasks.keys).toSortedSet()

    if (allDates.isEmpty()) {
        EmptySchedulePlaceholder(
            selectedDate = selectedDate,
            onCreateEventClick = onCreateEventClick,
            modifier = modifier
        )
        return
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("schedule_agenda_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        allDates.forEach { date ->
            val dayTasks = groupedTasks[date].orEmpty()
            val dayEvents = groupedEvents[date].orEmpty()
            item(key = "header_$date") {
                DaySectionHeader(date = date)
            }
            items(dayTasks, key = { "agenda_task_${it.id}" }) { task ->
                AgendaTaskChipRow(task = task, onToggle = { onToggleTask(task) })
            }
            items(dayEvents, key = { it.id }) { event ->
                AgendaEventCard(event = event, onClick = { onEventClick(event) })
            }
        }
        item { Spacer(modifier = Modifier.height(84.dp)) }
    }
}

@Composable
private fun AgendaTaskChipRow(
    task: CalendarTask,
    onToggle: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("agenda_task_${task.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = task.isCompleted,
                onCheckedChange = { onToggle() }
            )
            Icon(
                imageVector = Icons.Default.TaskAlt,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Google Task • ~${task.estimatedMinutes}m",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                )
            }
        }
    }
}

@Composable
private fun DaySectionHeader(date: LocalDate) {
    val today = LocalDate.now()
    val tag = when (date) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        else -> date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CircleShape,
            color = if (date == today) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Text(
                text = date.dayOfMonth.toString(),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelLarge,
                color = if (date == today) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = "$tag, ${date.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())} ${date.dayOfMonth}",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun AgendaEventCard(
    event: CalendarEvent,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val swatch = EventColorPalette.byId(event.colorId)
    val bgColor = if (isDark) swatch.containerDark else swatch.containerLight
    val fgColor = if (isDark) swatch.onContainerDark else swatch.onContainerLight

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("event_card_${event.id}"),
        color = bgColor,
        shape = RoundedCornerShape(18.dp)
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(48.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(swatch.color)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = event.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = fgColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    EnergyBadgePill(energyLevel = event.energyLevel)
                }

                Spacer(modifier = Modifier.height(4.dp))
                val timeText = if (event.isAllDay) {
                    "All day"
                } else {
                    "${event.startDateTime().format(TIME_FMT)} – ${event.endDateTime().format(TIME_FMT)}"
                }
                Text(
                    text = timeText,
                    style = MonoTimeStyle,
                    color = fgColor.copy(alpha = 0.85f)
                )

                if (event.location.isNotBlank() || !event.meetLink.isNullOrBlank() || event.preBufferMinutes > 0 || event.attachments.isNotEmpty() || event.recurrenceRule != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (event.location.isNotBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(14.dp), tint = fgColor)
                                Spacer(modifier = Modifier.width(2.dp))
                                Text(
                                    text = event.location,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = fgColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (!event.meetLink.isNullOrBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Videocam, contentDescription = "Google Meet", modifier = Modifier.size(14.dp), tint = fgColor)
                                Spacer(modifier = Modifier.width(2.dp))
                                Text("Meet", style = MaterialTheme.typography.labelSmall, color = fgColor)
                            }
                        }
                        if (event.preBufferMinutes > 0 || event.postBufferMinutes > 0) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Shield, contentDescription = "Buffered", modifier = Modifier.size(14.dp), tint = fgColor)
                                Spacer(modifier = Modifier.width(2.dp))
                                Text(
                                    "${event.preBufferMinutes}m/${event.postBufferMinutes}m",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = fgColor
                                )
                            }
                        }
                        if (event.attachments.isNotEmpty()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.AttachFile, contentDescription = "Drive attachment", modifier = Modifier.size(14.dp), tint = fgColor)
                                Text("${event.attachments.size}", style = MaterialTheme.typography.labelSmall, color = fgColor)
                            }
                        }
                        if (event.recurrenceRule != null) {
                            Icon(Icons.Default.Repeat, contentDescription = "Recurring", modifier = Modifier.size(14.dp), tint = fgColor)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EnergyBadgePill(energyLevel: EnergyLevel) {
    val badgeColor = when (energyLevel) {
        EnergyLevel.PEAK -> EnergyPeakColor
        EnergyLevel.STEADY -> EnergySteadyColor
        EnergyLevel.LOW -> EnergyLowColor
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = badgeColor.copy(alpha = 0.16f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Bolt,
                contentDescription = energyLevel.label,
                tint = badgeColor,
                modifier = Modifier.size(12.dp)
            )
            Spacer(modifier = Modifier.width(2.dp))
            Text(
                text = energyLevel.shortLabel,
                style = MaterialTheme.typography.labelSmall,
                color = badgeColor,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun MultiDayTimeGridView(
    selectedDate: LocalDate,
    dayCount: Int,
    events: List<CalendarEvent>,
    onEventClick: (CalendarEvent) -> Unit,
    onEmptySlotClick: (LocalDate, Int) -> Unit,
    onDayHeaderClick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    val startDate = if (dayCount == 7) {
        selectedDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
    } else selectedDate
    val days = (0 until dayCount).map { startDate.plusDays(it.toLong()) }
    val today = LocalDate.now()
    val hourHeight: Dp = 64.dp
    val scrollState = rememberScrollState()
    val density = LocalDensity.current

    LaunchedEffect(dayCount) {
        // Scroll comfortably to 08:00 AM
        val targetPx = with(density) { (7.5f * hourHeight).toPx().toInt() }
        scrollState.scrollTo(targetPx)
    }

    val allDayByDay = days.associateWith { d -> events.filter { it.isAllDay && it.startDate() == d } }
    val hasAnyAllDay = allDayByDay.values.any { it.isNotEmpty() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("time_grid_view_$dayCount")
    ) {
        // Day column headers
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(start = 52.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
        ) {
            days.forEach { day ->
                val isToday = day == today
                val isSelected = day == selectedDate
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onDayHeaderClick(day) }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isToday -> MaterialTheme.colorScheme.primary
                                    isSelected -> MaterialTheme.colorScheme.primaryContainer
                                    else -> Color.Transparent
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = day.dayOfMonth.toString(),
                            style = MaterialTheme.typography.labelLarge,
                            color = when {
                                isToday -> MaterialTheme.colorScheme.onPrimary
                                isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }
            }
        }

        // All-day event strip
        if (hasAnyAllDay) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(start = 52.dp, end = 8.dp, top = 4.dp, bottom = 6.dp)
            ) {
                days.forEach { day ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        allDayByDay[day].orEmpty().take(2).forEach { ev ->
                            val swatch = EventColorPalette.byId(ev.colorId)
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onEventClick(ev) },
                                shape = RoundedCornerShape(6.dp),
                                color = swatch.color
                            ) {
                                Text(
                                    text = ev.title,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        // Scrollable 24-hour grid
        val gridLineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
        val isDark = isSystemInDarkTheme()

        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24 * hourHeight)
                    .padding(end = 8.dp)
            ) {
                // Time labels gutter
                Column(modifier = Modifier.width(52.dp)) {
                    for (hour in 0 until 24) {
                        Box(
                            modifier = Modifier
                                .height(hourHeight)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.TopEnd
                        ) {
                            Text(
                                text = String.format(Locale.US, "%02d:00", hour),
                                style = MonoTimeStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(end = 6.dp, top = 2.dp)
                            )
                        }
                    }
                }

                // Day columns
                days.forEach { day ->
                    val dayTimed = events.filter { !it.isAllDay && it.startDate() == day }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        // Hour background grid + clickable slot targets
                        Column(modifier = Modifier.fillMaxSize()) {
                            for (hour in 0 until 24) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(hourHeight)
                                        .border(0.5.dp, gridLineColor)
                                        .clickable { onEmptySlotClick(day, hour) }
                                )
                            }
                        }

                        // Events & Auto-Buffer hatched zones
                        dayTimed.forEach { ev ->
                            val startDt = ev.startDateTime(ZoneId.systemDefault())
                            val startMinutes = startDt.hour * 60 + startDt.minute
                            val durationMin = ev.durationMinutes.coerceAtLeast(25)
                            val topOffset = (startMinutes / 60f) * hourHeight
                            val blockHeight = (durationMin / 60f) * hourHeight
                            val swatch = EventColorPalette.byId(ev.colorId)
                            val cardBg = if (isDark) swatch.containerDark else swatch.containerLight
                            val cardFg = if (isDark) swatch.onContainerDark else swatch.onContainerLight

                            // Pre-buffer visual zone
                            if (ev.preBufferMinutes > 0) {
                                val bufHeight = (ev.preBufferMinutes / 60f) * hourHeight
                                val bufTop = (topOffset - bufHeight).coerceAtLeast(0.dp)
                                BufferZoneBar(
                                    color = swatch.color,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 2.dp)
                                        .offset(y = bufTop)
                                        .height(bufHeight)
                                )
                            }

                            // Post-buffer visual zone
                            if (ev.postBufferMinutes > 0) {
                                val bufHeight = (ev.postBufferMinutes / 60f) * hourHeight
                                BufferZoneBar(
                                    color = swatch.color,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 2.dp)
                                        .offset(y = topOffset + blockHeight)
                                        .height(bufHeight)
                                )
                            }

                            // Main Event Block
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 2.dp, vertical = 1.dp)
                                    .offset(y = topOffset)
                                    .height(blockHeight.coerceAtLeast(26.dp))
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onEventClick(ev) }
                                    .testTag("grid_event_${ev.id}"),
                                color = cardBg,
                                shape = RoundedCornerShape(10.dp),
                                tonalElevation = 1.dp
                            ) {
                                Row(modifier = Modifier.fillMaxSize()) {
                                    Box(
                                        modifier = Modifier
                                            .width(4.dp)
                                            .fillMaxHeight()
                                            .background(swatch.color)
                                    )
                                    Column(
                                        modifier = Modifier
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                            .fillMaxSize()
                                    ) {
                                        Text(
                                            text = ev.title,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = cardFg,
                                            maxLines = if (durationMin >= 45) 2 else 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (durationMin >= 40 && dayCount <= 3) {
                                            Text(
                                                text = "${startDt.format(SHORT_TIME_FMT)} • ${ev.eventType.label}",
                                                style = MonoTimeStyle,
                                                color = cardFg.copy(alpha = 0.78f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Current time indicator line
                        if (day == today) {
                            val now = LocalTime.now()
                            val nowOffset = ((now.hour * 60 + now.minute) / 60f) * hourHeight
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .offset(y = nowOffset)
                                    .height(10.dp)
                            ) {
                                drawCircle(color = NowIndicatorRed, radius = 5.dp.toPx(), center = Offset(4.dp.toPx(), 0f))
                                drawLine(
                                    color = NowIndicatorRed,
                                    start = Offset(4.dp.toPx(), 0f),
                                    end = Offset(size.width, 0f),
                                    strokeWidth = 2.dp.toPx()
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
private fun BufferZoneBar(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        drawRect(color = color.copy(alpha = 0.12f))
        drawLine(
            color = color.copy(alpha = 0.45f),
            start = Offset(0f, 0f),
            end = Offset(size.width, 0f),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
        )
    }
}

@Composable
fun MonthGridView(
    selectedDate: LocalDate,
    events: List<CalendarEvent>,
    onSelectDate: (LocalDate) -> Unit,
    onEventClick: (CalendarEvent) -> Unit,
    onCreateEventClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val month = YearMonth.from(selectedDate)
    val firstDay = month.atDay(1)
    val startOffset = firstDay.dayOfWeek.value % 7
    val daysInMonth = month.lengthOfMonth()
    val today = LocalDate.now()
    val eventsByDate = events.groupBy { it.startDate() }
    val selectedDayEvents = eventsByDate[selectedDate].orEmpty()

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("month_grid_view")
    ) {
        // Weekday header row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").forEach { d ->
                Text(
                    text = d,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        val totalCells = ((startOffset + daysInMonth + 6) / 7) * 7
        val rows = totalCells / 7
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
            for (r in 0 until rows) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    for (c in 0 until 7) {
                        val dayNum = r * 7 + c - startOffset + 1
                        if (dayNum in 1..daysInMonth) {
                            val cellDate = month.atDay(dayNum)
                            val cellEvents = eventsByDate[cellDate].orEmpty()
                            val isSelected = cellDate == selectedDate
                            val isToday = cellDate == today
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(58.dp)
                                    .padding(1.5.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        when {
                                            isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                            else -> MaterialTheme.colorScheme.surfaceContainerLowest
                                        }
                                    )
                                    .border(
                                        width = if (isSelected) 1.5.dp else 0.5.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable { onSelectDate(cellDate) }
                                    .padding(3.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = dayNum.toString(),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                cellEvents.take(2).forEach { ev ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 1.dp)
                                            .height(5.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(EventColorPalette.byId(ev.colorId).color)
                                    )
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f).height(58.dp))
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        // Selected day preview agenda below month grid
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = selectedDate.format(DateTimeFormatter.ofPattern("EEEE, MMM d")),
                style = MaterialTheme.typography.titleSmall
            )
            AssistChip(
                onClick = onCreateEventClick,
                label = { Text("+ Add") }
            )
        }

        if (selectedDayEvents.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Open day — tap + Add to schedule an event or focus sprint.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(selectedDayEvents, key = { it.id }) { ev ->
                    AgendaEventCard(event = ev, onClick = { onEventClick(ev) })
                }
                item { Spacer(modifier = Modifier.height(72.dp)) }
            }
        }
    }
}

@Composable
private fun EmptySchedulePlaceholder(
    selectedDate: LocalDate,
    onCreateEventClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_schedule_1797180938417),
                contentDescription = "Clear schedule illustration",
                modifier = Modifier
                    .fillMaxWidth(0.75f)
                    .height(170.dp),
                contentScale = ContentScale.Crop
            )
        }
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = "Clear horizon from ${selectedDate.format(DateTimeFormatter.ofPattern("MMM d"))}",
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Connect Google Calendar to sync your events, or use Quick-Add, Templates, or AI Smart Parse to plan your day.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(14.dp))
        AssistChip(
            onClick = onCreateEventClick,
            label = { Text("Create your first event") },
            modifier = Modifier.testTag("empty_state_create_event_button")
        )
    }
}
