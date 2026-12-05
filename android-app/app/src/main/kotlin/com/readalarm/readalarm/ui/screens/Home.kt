package com.readalarm.readalarm.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readalarm.readalarm.AlarmSaveStatus
import com.readalarm.readalarm.AppState
import com.readalarm.readalarm.model.ReadingAlarm
import com.readalarm.readalarm.model.formatTime
import com.readalarm.readalarm.services.AdBanner
import com.readalarm.readalarm.ui.AppColors
import com.readalarm.readalarm.ui.AppSwitch
import com.readalarm.readalarm.ui.BodyText
import com.readalarm.readalarm.ui.BookCover
import com.readalarm.readalarm.ui.Gap
import com.readalarm.readalarm.ui.LocalNav
import com.readalarm.readalarm.ui.LocalState
import com.readalarm.readalarm.ui.MutedText
import com.readalarm.readalarm.ui.NavyHeader
import com.readalarm.readalarm.ui.Route
import com.readalarm.readalarm.ui.VGap
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.shadow

/** Home: the reading alarms, with on/off switches. */
@Composable
fun HomeScreen() {
    val state = LocalState.current
    val nav = LocalNav.current
    val next = state.nextAlarm
    var deleting by remember { mutableStateOf<ReadingAlarm?>(null) }
    Column(Modifier.fillMaxSize()) {
        NavyHeader(
            "ReadAlarm",
            leading = {
                IconButton(onClick = { next?.let { nav.push(Route.Reminder(it, autoStart = false)) } }, enabled = next != null) {
                    Icon(Icons.Rounded.Notifications, "Preview alarm screen", tint = Color.White)
                }
            },
            trailing = {
                Box(
                    Modifier.size(34.dp).background(AppColors.orange, CircleShape).clickable { nav.editAlarm() },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Add, "Add alarm", tint = Color.White) }
            },
        )
        if (state.missedRings.isNotEmpty()) MissedWarning()
        if (state.alarms.isEmpty()) {
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BodyText("No alarms yet. Add one and your book will start reading at that time.", center = true)
                VGap(16.dp)
                Button(onClick = { nav.editAlarm() }, colors = ButtonDefaults.buttonColors(containerColor = AppColors.orange)) {
                    Text("Add alarm")
                }
            }
        } else {
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp, 20.dp, 16.dp, 24.dp)) {
                item {
                    Text(
                        if (next == null) "Your reading alarms" else "Next: ${formatTime(next.time)}, ${next.book.title}",
                        Modifier.fillMaxWidth(), textAlign = TextAlign.Center, fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold, color = AppColors.textPrimary,
                    )
                    VGap(16.dp)
                }
                items(state.alarms, key = { it.id }) { alarm ->
                    AlarmCard(
                        alarm,
                        onClick = { nav.editAlarm(alarm) },
                        onLongClick = { deleting = alarm },
                        onToggle = { on ->
                            if (state.toggleAlarm(alarm, on) == AlarmSaveStatus.LIMIT_REACHED) nav.paywall()
                        },
                    )
                    VGap(14.dp)
                }
                item {
                    if (!state.isPremium) MutedText(freeAlarmNote(state.alarms.size), Modifier.fillMaxWidth(), center = true)
                    MutedText("Press and hold an alarm to delete it.", Modifier.fillMaxWidth().padding(top = 6.dp), center = true)
                }
            }
        }
    }
    deleting?.let { alarm ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete this alarm?") },
            text = { Text("${formatTime(alarm.time)} · ${alarm.scheduleLabel}\n${alarm.book.title}") },
            confirmButton = {
                TextButton(onClick = {
                    state.deleteAlarm(alarm)
                    deleting = null
                }) { Text("Delete", color = AppColors.orangeDark) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

private fun freeAlarmNote(count: Int): String {
    val limit = AppState.FREE_ALARM_LIMIT
    val noun = if (limit == 1) "alarm" else "alarms"
    return if (count <= limit) "$count of $limit free $noun used" else "The free plan includes $limit $noun. Upgrade to switch on more."
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlarmCard(alarm: ReadingAlarm, onClick: () -> Unit, onLongClick: () -> Unit, onToggle: (Boolean) -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Surface(Modifier.fillMaxWidth().shadow(6.dp, shape), shape = shape, color = AppColors.surface) {
        Row(
            Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BookCover(alarm.book, 50.dp)
            Gap(16.dp)
            Column(Modifier.weight(1f)) {
                Text(
                    formatTime(alarm.time), fontSize = 24.sp, fontWeight = FontWeight.Bold,
                    color = if (alarm.enabled) AppColors.textPrimary else AppColors.textMuted,
                )
                VGap(4.dp)
                Text("Read ${alarm.durationMin} min", fontSize = 14.sp, color = AppColors.textSecondary)
                VGap(2.dp)
                MutedText(alarm.scheduleLabel)
            }
            IconButton(onClick = onLongClick) { Icon(Icons.Rounded.Delete, "Delete alarm", tint = AppColors.textMuted) }
            AppSwitch(alarm.enabled, onToggle)
        }
    }
}

/** Alarms that didn't ring: said plainly, with what to do about it. */
@Composable
private fun MissedWarning() {
    val state = LocalState.current
    val nav = LocalNav.current
    val misses = state.missedRings
    val last = misses.last()
    val day = java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", java.util.Locale.getDefault())
    Column(
        Modifier.fillMaxWidth().padding(16.dp, 12.dp, 16.dp, 0.dp)
            .background(AppColors.peach, RoundedCornerShape(14.dp))
            .border(1.dp, AppColors.orange, RoundedCornerShape(14.dp)).padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Warning, null, tint = AppColors.orangeDark)
            Gap(10.dp)
            Text(
                if (misses.size == 1) {
                    "Your ${formatTime(last.due.toLocalTime())} alarm didn't ring on ${last.due.format(day)}"
                } else {
                    "${misses.size} alarms didn't ring, the last on ${last.due.format(day)} at ${formatTime(last.due.toLocalTime())}"
                },
                fontSize = 15.sp, fontWeight = FontWeight.Bold, color = AppColors.textPrimary,
            )
        }
        VGap(6.dp)
        BodyText(
            "Your phone closed ReadAlarm in the background, and Android didn't deliver the alarm to it." +
                if (state.needsAutoStart) " Allowing ReadAlarm to auto-start stops this." else
                    " Allowing background activity for ReadAlarm stops this.",
            size = 14,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { state.dismissMissed() }) { Text("Dismiss", color = AppColors.textSecondary) }
            TextButton(onClick = { nav.push(Route.AutoStart) }) {
                Text("Show me how", color = AppColors.orangeDark, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** The bottom banner for free users, with "Go ad-free". */
@Composable
fun AdBannerSlot() {
    val state = LocalState.current
    val nav = LocalNav.current
    if (state.isPremium) return
    Row(
        Modifier.fillMaxWidth().background(AppColors.surface).border(0.5.dp, AppColors.border).padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) { AdBanner() }
        TextButton(onClick = { nav.paywall() }) { Text("Go ad-free", color = AppColors.orange) }
    }
}
