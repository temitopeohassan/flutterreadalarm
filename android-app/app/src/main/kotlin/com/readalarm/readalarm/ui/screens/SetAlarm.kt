package com.readalarm.readalarm.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readalarm.readalarm.AlarmSaveStatus
import com.readalarm.readalarm.AppState
import com.readalarm.readalarm.model.BookInfo
import com.readalarm.readalarm.model.ReadingAlarm
import com.readalarm.readalarm.model.formatDay
import com.readalarm.readalarm.model.formatTime
import com.readalarm.readalarm.ui.AppColors
import com.readalarm.readalarm.ui.BackButton
import com.readalarm.readalarm.ui.BookCover
import com.readalarm.readalarm.ui.Gap
import com.readalarm.readalarm.ui.LocalNav
import com.readalarm.readalarm.ui.LocalState
import com.readalarm.readalarm.ui.MutedText
import com.readalarm.readalarm.ui.NavyHeader
import com.readalarm.readalarm.ui.PremiumChip
import com.readalarm.readalarm.ui.PrimaryButton
import com.readalarm.readalarm.ui.VGap
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

/** Create or edit an alarm. 60-minute sessions need Premium. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetAlarmScreen(initial: ReadingAlarm?, initialBook: BookInfo?) {
    val state = LocalState.current
    val nav = LocalNav.current
    if (state.books.isEmpty()) return
    val id = remember { initial?.id ?: (System.currentTimeMillis() * 1000).toString() }
    var book by remember {
        mutableStateOf(state.books.firstOrNull { it.id == (initial?.book?.id ?: initialBook?.id) } ?: state.books.first())
    }
    var durationIndex by remember {
        mutableIntStateOf(ReadingAlarm.ALLOWED_DURATIONS.indexOf(initial?.durationMin ?: 30).coerceAtLeast(0))
    }
    var repeat by remember { mutableStateOf(initial?.repeatDays ?: setOf(0, 2, 4)) }
    var date by remember { mutableStateOf(initial?.date) }
    val duration = ReadingAlarm.ALLOWED_DURATIONS[durationIndex]

    fun draft(time: LocalTime, d: LocalDate? = date) = ReadingAlarm(
        id = id, time = time, book = book, durationMin = duration, repeatDays = repeat,
        enabled = initial?.enabled ?: true, date = if (repeat.isEmpty()) d else null,
    )
    // A new alarm: 7:00 AM, or the next half hour free on the default days.
    var time by remember {
        mutableStateOf(initial?.time ?: firstFreeTime(state) { draft(it) })
    }
    val onceDay = draft(time).nextOccurrence(LocalDateTime.now()).toLocalDate()
    var clash by remember { mutableStateOf<ReadingAlarm?>(null) }
    var pickingDate by remember { mutableStateOf(false) }

    fun save() {
        val result = state.saveAlarm(draft(time, if (repeat.isEmpty()) onceDay else null))
        when (result.status) {
            AlarmSaveStatus.SAVED -> nav.pop()
            AlarmSaveStatus.LIMIT_REACHED -> nav.paywall()
            AlarmSaveStatus.IN_PAST -> nav.snack("That time has already passed. Pick a later time.")
            AlarmSaveStatus.CLASH -> clash = result.clash
        }
    }

    Column(Modifier.fillMaxSize()) {
        NavyHeader(if (initial == null) "Set new alarm" else "Edit alarm", titleSize = 19, leading = { BackButton { nav.pop() } })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp, 8.dp, 20.dp, 20.dp)) {
            Label("Time")
            TimeSpinner(time) { time = it }
            Label("Book")
            BookDropdown(state.books, book) { book = it }
            Label("Reading time")
            Text("$duration minutes", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AppColors.textPrimary)
            Slider(
                value = durationIndex.toFloat(),
                onValueChange = { v ->
                    val i = Math.round(v)
                    if (ReadingAlarm.ALLOWED_DURATIONS[i] == 60 && !state.has60MinAccess) nav.paywall() else durationIndex = i
                },
                valueRange = 0f..(ReadingAlarm.ALLOWED_DURATIONS.size - 1).toFloat(),
                steps = ReadingAlarm.ALLOWED_DURATIONS.size - 2,
                colors = SliderDefaults.colors(
                    thumbColor = AppColors.orange, activeTrackColor = AppColors.orange, inactiveTrackColor = AppColors.peach,
                    activeTickColor = Color.White, inactiveTickColor = AppColors.peachBorder,
                ),
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                for (v in ReadingAlarm.ALLOWED_DURATIONS) MutedText("$v", size = 13)
            }
            if (!state.has60MinAccess) {
                Box(Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.CenterEnd) { PremiumChip() }
            }
            Label("Repeat")
            RepeatDays(repeat) { d -> repeat = if (d in repeat) repeat - d else repeat + d }
            if (repeat.isEmpty()) {
                Label("Date")
                DateField(onceDay) { pickingDate = true }
                VGap(6.dp)
                MutedText("No repeat days: rings once on this date.")
            }
        }
        Box(Modifier.navigationBarsPadding().padding(20.dp, 8.dp, 20.dp, 16.dp)) {
            PrimaryButton("Save alarm") { save() }
        }
    }

    clash?.let { other ->
        AlertDialog(
            onDismissRequest = { clash = null },
            title = { Text("An alarm is already set for then") },
            text = {
                Text("${formatTime(other.time)} · ${other.scheduleLabel}\n${other.book.title}\n\nPick another time or day, or edit that alarm instead.")
            },
            confirmButton = { TextButton(onClick = { clash = null }) { Text("OK") } },
        )
    }
    if (pickingDate) {
        val today = LocalDate.now()
        val picker = rememberDatePickerState(
            initialSelectedDateMillis = maxOf(onceDay, today).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    val d = Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate()
                    return !d.isBefore(today) && !d.isAfter(today.plusDays(365))
                }
            },
        )
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(onClick = {
                    picker.selectedDateMillis?.let { date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    pickingDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickingDate = false }) { Text("Cancel") } },
        ) { DatePicker(picker, title = { Text("Alarm date", Modifier.padding(24.dp, 16.dp, 12.dp, 0.dp)) }) }
    }
}

private fun firstFreeTime(state: AppState, draft: (LocalTime) -> ReadingAlarm): LocalTime {
    var t = LocalTime.of(7, 0)
    repeat(48) {
        if (state.clashFor(draft(t)) == null) return t
        t = t.plusMinutes(30)
    }
    return LocalTime.of(7, 0)
}

@Composable
private fun Label(text: String) {
    Text(text, Modifier.padding(top = 20.dp, bottom = 10.dp), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = AppColors.navy)
}

/** Hour : minute : AM/PM as scrolling wheels: swipe to any value, or tap one. */
@Composable
private fun TimeSpinner(time: LocalTime, onChange: (LocalTime) -> Unit) {
    val h = time.hour % 12
    val hour12 = if (h == 0) 12 else h
    val pm = time.hour >= 12
    fun build(hour: Int, minute: Int, isPm: Boolean) =
        LocalTime.of((hour % 12) + if (isPm) 12 else 0, minute)
    Box(
        Modifier.fillMaxWidth().background(AppColors.surface, RoundedCornerShape(16.dp)).padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        // The selection band behind the middle row.
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(WHEEL_ROW)
                .background(AppColors.peach, RoundedCornerShape(12.dp)),
        )
        Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Wheel(
                values = (1..12).map { it.toString().padStart(2, '0') }, selected = hour12 - 1, loop = true,
                label = "Hour",
            ) { onChange(build(it + 1, time.minute, pm)) }
            Text(":", Modifier.padding(horizontal = 4.dp), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = AppColors.textMuted)
            Wheel(
                values = (0..59).map { it.toString().padStart(2, '0') }, selected = time.minute, loop = true,
                label = "Minute",
            ) { onChange(build(hour12, it, pm)) }
            Gap(12.dp)
            Wheel(values = listOf("AM", "PM"), selected = if (pm) 1 else 0, loop = false, label = "AM or PM") {
                onChange(build(hour12, time.minute, it == 1))
            }
        }
    }
}

private val WHEEL_ROW = 52.dp
private const val WHEEL_LOOPS = 400

/**
 * A vertical wheel showing three rows; the middle one is [selected].
 * Fling or drag to scroll, it snaps to a row; tap a row to jump to it.
 * [loop] wheels wrap around (59 → 00).
 */
@Composable
private fun Wheel(values: List<String>, selected: Int, loop: Boolean, label: String, onSelect: (Int) -> Unit) {
    val n = values.size
    val count = if (loop) n * WHEEL_LOOPS else n
    val start = if (loop) n * (WHEEL_LOOPS / 2) + selected else selected
    val list = rememberLazyListState(initialFirstVisibleItemIndex = start)
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val current by rememberUpdatedState(selected)
    val report by rememberUpdatedState(onSelect)

    // The row nearest the middle of the wheel.
    val centre by remember {
        derivedStateOf {
            val info = list.layoutInfo
            val mid = (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo.minByOrNull { kotlin.math.abs(it.offset + it.size / 2 - mid) }?.index ?: start
        }
    }
    LaunchedEffect(centre) { if (list.isScrollInProgress) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    // Report the value once the wheel comes to rest.
    LaunchedEffect(list) {
        snapshotFlow { list.isScrollInProgress }.filter { !it }.collect {
            val v = Math.floorMod(centre, n)
            if (v != current) report(v)
        }
    }
    // Follow a value set from outside (e.g. the editor's default time).
    LaunchedEffect(selected) {
        if (!list.isScrollInProgress && Math.floorMod(centre, n) != selected) {
            list.scrollToItem(if (loop) centre - Math.floorMod(centre, n) + selected else selected)
        }
    }

    LazyColumn(
        state = list,
        modifier = Modifier.width(76.dp).height(WHEEL_ROW * 3)
            .semantics { contentDescription = "$label: ${values[Math.floorMod(centre, n)]}" },
        contentPadding = PaddingValues(vertical = WHEEL_ROW),
        flingBehavior = rememberSnapFlingBehavior(list),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items(count) { i ->
            val isCentre = i == centre
            Box(
                Modifier.fillMaxWidth().height(WHEEL_ROW)
                    .clickable { scope.launch { list.animateScrollToItem(i) } },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    values[i % n],
                    fontSize = if (isCentre) 34.sp else 24.sp,
                    fontWeight = if (isCentre) FontWeight.Bold else FontWeight.Medium,
                    color = if (isCentre) AppColors.orange else AppColors.textMuted,
                )
            }
        }
    }
}

@Composable
private fun BookDropdown(books: List<BookInfo>, value: BookInfo, onChange: (BookInfo) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.fillMaxWidth().background(AppColors.surface, RoundedCornerShape(12.dp))
                .border(1.4.dp, AppColors.navy, RoundedCornerShape(12.dp)).clickable { open = true }.padding(12.dp, 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BookCover(value, 26.dp)
            Gap(12.dp)
            Text(value.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 15.sp, color = AppColors.textPrimary)
            Icon(Icons.Rounded.ArrowDropDown, null, tint = AppColors.navy)
        }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            for (b in books) {
                DropdownMenuItem(
                    text = { Text(b.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { BookCover(b, 22.dp) },
                    onClick = {
                        onChange(b)
                        open = false
                    },
                )
            }
        }
    }
}

@Composable
private fun RepeatDays(selected: Set<Int>, onToggle: (Int) -> Unit) {
    val letters = listOf("M", "T", "W", "T", "F", "S", "S")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        for (d in 0 until 7) {
            val on = d in selected
            Box(
                Modifier.size(40.dp).background(if (on) AppColors.orange else AppColors.surface, CircleShape)
                    .border(1.dp, if (on) AppColors.orange else AppColors.border, CircleShape).clickable { onToggle(d) },
                contentAlignment = Alignment.Center,
            ) {
                Text(letters[d], fontWeight = FontWeight.SemiBold, color = if (on) Color.White else AppColors.textSecondary)
            }
        }
    }
}

@Composable
private fun DateField(day: LocalDate, onClick: () -> Unit) {
    val label = when (ChronoUnit.DAYS.between(LocalDate.now(), day)) {
        0L -> "Today, ${formatDay(day)}"
        1L -> "Tomorrow, ${formatDay(day)}"
        else -> "${formatDay(day)} ${day.year}"
    }
    Row(
        Modifier.fillMaxWidth().height(52.dp).background(AppColors.surface, RoundedCornerShape(12.dp))
            .border(1.4.dp, AppColors.navy, RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Event, null, tint = AppColors.navy)
        Gap(12.dp)
        Text(label, Modifier.weight(1f), fontSize = 15.sp, color = AppColors.textPrimary)
        Icon(Icons.Rounded.EditCalendar, null, tint = AppColors.textMuted)
    }
}
