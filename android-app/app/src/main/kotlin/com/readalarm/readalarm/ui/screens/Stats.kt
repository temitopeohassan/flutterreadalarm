package com.readalarm.readalarm.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readalarm.readalarm.model.formatTime
import com.readalarm.readalarm.model.relativeDay
import com.readalarm.readalarm.ui.AppCard
import com.readalarm.readalarm.ui.AppColors
import com.readalarm.readalarm.ui.BodyText
import com.readalarm.readalarm.ui.Gap
import com.readalarm.readalarm.ui.LocalNav
import com.readalarm.readalarm.ui.LocalState
import com.readalarm.readalarm.ui.MutedText
import com.readalarm.readalarm.ui.NavyHeader
import com.readalarm.readalarm.ui.SectionTitle
import com.readalarm.readalarm.ui.VGap
import java.time.LocalDate
import java.time.LocalDateTime

/** Stats: weekly minutes, streak, history (free: last 7 days; Premium: all). */
@Composable
fun StatsScreen() {
    val state = LocalState.current
    val nav = LocalNav.current
    val today = LocalDate.now()
    val days = (6 downTo 0).map { today.minusDays(it.toLong()) }
    val values = days.map(state::minutesOnDay)
    val max = maxOf(1, values.max())
    val cutoff = LocalDateTime.now().minusDays(7)
    val history = if (state.isPremium) state.sessions.toList() else state.sessions.filter { it.startedAt.isAfter(cutoff) }
    val hidden = state.sessions.size - history.size
    val letters = listOf("M", "T", "W", "T", "F", "S", "S")

    Column(Modifier.fillMaxSize()) {
        NavyHeader("Stats")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp, 20.dp, 16.dp, 24.dp)) {
            Row {
                StatTile("${state.minutesThisWeek}", "min this week", Icons.Rounded.Headphones, Modifier.weight(1f))
                Gap(12.dp)
                StatTile("${state.streakDays}", "day streak", Icons.Rounded.LocalFireDepartment, Modifier.weight(1f))
            }
            VGap(24.dp)
            SectionTitle("Last 7 days")
            AppCard(padding = 16.dp) {
                Row(Modifier.fillMaxWidth().height(150.dp), verticalAlignment = Alignment.Bottom) {
                    for (i in 0 until 7) {
                        val isToday = i == 6
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                            if (values[i] > 0) MutedText("${values[i]}", size = 11)
                            VGap(4.dp)
                            Box(
                                Modifier.width(18.dp).height((4 + 96f * values[i] / max).dp)
                                    .background(if (isToday) AppColors.orange else AppColors.peachBorder, RoundedCornerShape(6.dp)),
                            )
                            VGap(6.dp)
                            Text(
                                letters[days[i].dayOfWeek.value - 1], fontSize = 12.sp,
                                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                                color = if (isToday) AppColors.orange else AppColors.textMuted,
                            )
                        }
                    }
                }
            }
            VGap(24.dp)
            SectionTitle("Sessions")
            if (history.isEmpty()) BodyText("No sessions yet. Your first alarm will show up here.", size = 14)
            if (history.isNotEmpty()) {
                AppCard(padding = 0.dp) {
                    Column {
                        history.take(200).forEachIndexed { i, s ->
                            if (i > 0) HorizontalDivider(color = AppColors.border)
                            Row(Modifier.padding(16.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(s.bookTitle, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AppColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    MutedText("${relativeDay(s.startedAt)}, ${formatTime(s.startedAt.toLocalTime())}")
                                }
                                Text("${s.minutes} min", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AppColors.orange)
                            }
                        }
                    }
                }
            }
            if (hidden > 0) {
                VGap(12.dp)
                AppCard(onClick = { nav.paywall() }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Lock, null, tint = AppColors.orangeDark)
                        Gap(12.dp)
                        Text("$hidden older sessions. See your full history with Premium.", Modifier.weight(1f), fontSize = 14.sp, color = AppColors.textPrimary)
                        Icon(Icons.Rounded.ChevronRight, null, tint = AppColors.textMuted)
                    }
                }
            }
        }
        AdBannerSlot()
    }
}

@Composable
private fun StatTile(value: String, label: String, icon: ImageVector, modifier: Modifier) {
    AppCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = AppColors.orange, modifier = Modifier.padding(end = 12.dp))
            Column {
                Text(value, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = AppColors.textPrimary)
                MutedText(label)
            }
        }
    }
}
