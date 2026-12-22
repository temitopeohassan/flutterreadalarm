package com.readalarm.readalarm.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Forward
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readalarm.readalarm.model.ReadingAlarm
import com.readalarm.readalarm.model.formatClock
import com.readalarm.readalarm.model.formatTime
import com.readalarm.readalarm.reading.CompletedSession
import com.readalarm.readalarm.reading.ReadingService
import com.readalarm.readalarm.services.Ads
import com.readalarm.readalarm.ui.AppCard
import com.readalarm.readalarm.ui.AppColors
import com.readalarm.readalarm.ui.BookCover
import com.readalarm.readalarm.ui.ChoiceChip
import com.readalarm.readalarm.ui.Gap
import com.readalarm.readalarm.ui.IconBadge
import com.readalarm.readalarm.ui.LocalActivity
import com.readalarm.readalarm.ui.LocalNav
import com.readalarm.readalarm.ui.LocalState
import com.readalarm.readalarm.ui.MutedText
import com.readalarm.readalarm.ui.PrimaryButton
import com.readalarm.readalarm.ui.ProgressBar
import com.readalarm.readalarm.ui.VGap
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

/** The reminder when an alarm rings (over the lock screen). No ads. Reading
 *  starts by itself after 30 s if nobody taps anything. */
@Composable
fun ReminderScreen(alarm: ReadingAlarm, autoStart: Boolean) {
    val state = LocalState.current
    val nav = LocalNav.current
    var secondsLeft by remember { mutableStateOf(if (autoStart) 30 else null) }
    var acted by remember { mutableStateOf(false) }

    fun act(): Boolean {
        if (acted) return false
        acted = true
        secondsLeft = null
        return true
    }
    fun start() {
        if (!act()) return
        state.silenceAlarm(alarm)
        nav.read(state.findBook(alarm.book.id) ?: alarm.book, alarm.durationMin, replaceTop = true)
    }
    fun snooze() {
        if (!act()) return
        state.snoozeAlarm(alarm)
        nav.snack("Snoozed. Reading starts in 10 minutes.")
        nav.pop()
    }
    fun dismiss() {
        if (!act()) return
        state.silenceAlarm(alarm)
        nav.pop()
    }

    LaunchedEffect(Unit) {
        while (true) {
            val left = secondsLeft ?: break
            delay(1000)
            if (secondsLeft == null) break
            if (left - 1 <= 0) {
                start()
                break
            }
            secondsLeft = left - 1
        }
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp, 8.dp, 12.dp, 0.dp).height(52.dp)
                .background(AppColors.surface, RoundedCornerShape(14.dp)).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.width(48.dp))
            Text("ReadAlarm  •  Now", Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 15.sp, color = AppColors.navy)
            IconButton(onClick = ::dismiss) { Icon(Icons.Rounded.Close, "Dismiss", tint = AppColors.textMuted) }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp, 8.dp, 20.dp, 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            VGap(8.dp)
            ReminderIllustration()
            VGap(20.dp)
            Text("Reading reminder", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = AppColors.navy)
            VGap(6.dp)
            Text("Time to read!", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = AppColors.orange)
            VGap(24.dp)
            Column(
                Modifier.fillMaxWidth().background(AppColors.peach, RoundedCornerShape(16.dp))
                    .border(1.dp, AppColors.peachBorder, RoundedCornerShape(16.dp)).padding(16.dp, 20.dp, 16.dp, 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "${formatTime(alarm.time)} — Read ${alarm.durationMin} min", fontSize = 17.sp,
                    fontWeight = FontWeight.Bold, color = AppColors.textPrimary, textAlign = TextAlign.Center,
                )
                VGap(6.dp)
                Text(alarm.book.title, fontSize = 14.sp, color = AppColors.textSecondary, textAlign = TextAlign.Center)
                VGap(18.dp)
                Row {
                    Button(
                        onClick = ::start, Modifier.weight(1f).height(48.dp), shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AppColors.orange),
                    ) { Text("Start reading", fontWeight = FontWeight.SemiBold) }
                    Gap(12.dp)
                    OutlinedButton(
                        onClick = ::snooze, Modifier.weight(1f).height(48.dp), shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.4.dp, AppColors.orange),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = AppColors.surface, contentColor = AppColors.orange),
                    ) { Text("Snooze 10 min", fontWeight = FontWeight.SemiBold) }
                }
            }
            secondsLeft?.let {
                VGap(12.dp)
                Text("Reading starts by itself in $it s", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AppColors.navy)
            }
            VGap(14.dp)
            val minutes = state.minutesThisWeek
            if (minutes > 0) {
                Row(
                    Modifier.fillMaxWidth().background(AppColors.surface, RoundedCornerShape(14.dp))
                        .border(1.dp, AppColors.border, RoundedCornerShape(14.dp)).padding(16.dp, 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Eco, null, tint = AppColors.orange, modifier = Modifier.size(22.dp))
                    Gap(12.dp)
                    Text("You've listened for $minutes minutes this week. Keep going!", fontSize = 14.sp, color = AppColors.textPrimary)
                }
            }
        }
    }
}

/** An open book on a peach wash with a morning sun. */
@Composable
fun ReminderIllustration(width: Int = 230) {
    Canvas(Modifier.size(width.dp, (width * 0.72f).dp)) {
        val w = size.width
        val h = size.height
        val peach = AppColors.peach
        drawOval(peach, Offset(w * 0.05f, h * 0.31f), Size(w * 0.9f, h * 0.62f))
        drawOval(peach, Offset(w * 0.075f, h * 0.275f), Size(w * 0.45f, h * 0.45f))
        val sun = Offset(w * 0.5f, h * 0.16f)
        val r = w * 0.07f
        val sunColor = Color(0xFFF7A868)
        drawCircle(sunColor, r, sun)
        for (i in 0 until 9) {
            val a = Math.PI + Math.PI / 8 * i
            val d = Offset(cos(a).toFloat(), sin(a).toFloat())
            drawLine(sunColor, sun + d * (r + 12f), sun + d * (r + 30f), 5f, StrokeCap.Round)
        }
        val top = h * 0.3f
        val bottom = h * 0.82f
        val bookW = w * 0.36f
        val cx = w * 0.5f
        drawOval(Color(0x22A0522D), Offset(cx - bookW * 1.05f, bottom), Size(bookW * 2.1f, 28f))
        val cover = Path().apply {
            moveTo(cx, bottom + 8)
            quadraticTo(cx - bookW * 0.5f, bottom - 12, cx - bookW - 12, bottom + 4)
            lineTo(cx - bookW - 12, top + 16)
            lineTo(cx + bookW + 12, top + 16)
            lineTo(cx + bookW + 12, bottom + 4)
            quadraticTo(cx + bookW * 0.5f, bottom - 12, cx, bottom + 8)
            close()
        }
        drawPath(cover, Color(0xFFD98B55))
        for (side in listOf(-1f, 1f)) {
            val page = Path().apply {
                moveTo(cx, bottom)
                quadraticTo(cx + side * bookW * 0.5f, bottom - 20, cx + side * bookW, bottom - 6)
                lineTo(cx + side * bookW, top)
                quadraticTo(cx + side * bookW * 0.5f, top - 20, cx, top + 10)
                close()
            }
            drawPath(page, Color.White)
            for (line in 1..5) {
                val y = top + (bottom - top) * line / 7f
                drawLine(
                    AppColors.peachBorder, Offset(cx + side * bookW * 0.15f, y),
                    Offset(cx + side * bookW * 0.85f, y), 4f, StrokeCap.Round,
                )
            }
        }
    }
}

/** The player. Reading continues when it's minimised or the phone is locked. No ads. */
@Composable
fun NowPlayingScreen() {
    val state = LocalState.current
    val nav = LocalNav.current
    val reader = state.reader
    @Suppress("UNUSED_VARIABLE") val tick = reader.tick // Recompose each second.
    val book = reader.book ?: return
    val remaining = reader.remainingMs
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { nav.pop() }) {
                Icon(Icons.Rounded.KeyboardArrowDown, "Minimise", Modifier.size(30.dp), tint = AppColors.navy)
            }
            Text(
                if (reader.durationMin == null) "Reading now" else "Alarm session", Modifier.weight(1f),
                textAlign = TextAlign.Center, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = AppColors.navy,
            )
            Spacer(Modifier.width(48.dp))
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(24.dp, 8.dp, 24.dp, 24.dp)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { BookCover(book, 140.dp) }
            VGap(20.dp)
            Text(book.title, Modifier.fillMaxWidth(), textAlign = TextAlign.Center, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = AppColors.textPrimary)
            VGap(4.dp)
            val chapter = reader.chapter
            Text(
                if (chapter.isEmpty()) book.author else "${book.author}  •  $chapter", Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center, fontSize = 14.sp, color = AppColors.textSecondary, maxLines = 2,
            )
            VGap(20.dp)
            AppCard {
                AnimatedContent(reader.index, label = "sentence") { _ ->
                    Text(reader.currentSentence, fontSize = 17.sp, lineHeight = 25.sp, color = AppColors.textPrimary)
                }
            }
            VGap(20.dp)
            ProgressBar(reader.progress)
            VGap(6.dp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                MutedText("${"%.1f".format(reader.progress * 100)}% of book")
                MutedText(if (remaining == null) formatClock(reader.elapsedMs / 1000) else "${formatClock((remaining + 999) / 1000)} left")
            }
            VGap(16.dp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { reader.skip(-1) }, Modifier.size(56.dp)) {
                    Icon(Icons.Rounded.Replay, "Previous sentence", Modifier.size(34.dp), tint = AppColors.navy)
                }
                Button(
                    onClick = { reader.toggle() }, Modifier.size(76.dp), shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.orange),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                ) {
                    Icon(
                        if (reader.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        if (reader.playing) "Pause" else "Play", Modifier.size(40.dp),
                    )
                }
                IconButton(onClick = { reader.skip(1) }, Modifier.size(56.dp)) {
                    Icon(Icons.Rounded.Forward, "Next sentence", Modifier.size(34.dp), tint = AppColors.navy)
                }
            }
            VGap(20.dp)
            Text("Speed", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AppColors.textPrimary)
            VGap(8.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (s in listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)) {
                    ChoiceChip("${s}x", state.speed == s, Modifier.weight(1f).border(1.dp, AppColors.border, RoundedCornerShape(12.dp))) {
                        state.changeSpeed(s)
                    }
                }
            }
            ReadingService.problem?.let {
                VGap(12.dp)
                Text(
                    "Background reading couldn't start, so reading may stop when the screen locks. ($it)",
                    fontSize = 13.sp, color = AppColors.orangeDark,
                )
            }
            state.freeReadingLeft?.let { left ->
                VGap(14.dp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.HourglassBottom, null, Modifier.size(18.dp), tint = AppColors.textSecondary)
                    Gap(8.dp)
                    Text("Free reading left today: ${formatClock(left.seconds)}", fontSize = 13.sp, color = AppColors.textSecondary)
                }
            }
            VGap(12.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.RecordVoiceOver, null, Modifier.size(18.dp), tint = AppColors.textSecondary)
                Gap(8.dp)
                Text(state.effectiveVoice?.label ?: "Default voice", fontSize = 13.sp, color = AppColors.textSecondary)
            }
            VGap(20.dp)
            OutlinedButton(
                onClick = { reader.finish("stop") }, Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, AppColors.border),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = AppColors.navy),
            ) { Text("Stop and save", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}

/** After a session; free users may see an interstitial when leaving. */
@Composable
fun SessionCompleteScreen(session: CompletedSession) {
    val state = LocalState.current
    val nav = LocalNav.current
    val activity = LocalActivity.current
    val book = state.findBook(session.bookId)
    val next = state.nextAlarm
    // Loaded now, for "Done": nothing is held in memory before a session ends.
    LaunchedEffect(Unit) { Ads.prepareInterstitial(activity, state.isPremium) }
    fun done() {
        Ads.maybeShowInterstitial(activity, state.isPremium)
        nav.stack.removeAll { it !is com.readalarm.readalarm.ui.Route.Paywall }
    }
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp, 16.dp, 24.dp, 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        IconBadge(Icons.Rounded.Check, 120.dp)
        VGap(24.dp)
        Text(
            if (session.reason == "finished") "Book finished!" else "Session complete",
            fontSize = 28.sp, fontWeight = FontWeight.Bold, color = AppColors.navy,
        )
        VGap(8.dp)
        Text("You listened for ${session.minutes} min", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = AppColors.orange)
        VGap(28.dp)
        if (book != null) {
            val gained = ((book.progress - session.progressBefore) * 100).coerceIn(0f, 100f)
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BookCover(book, 48.dp)
                    Gap(14.dp)
                    Column(Modifier.weight(1f)) {
                        Text(book.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = AppColors.textPrimary)
                        VGap(8.dp)
                        ProgressBar(book.progress)
                        VGap(6.dp)
                        MutedText("${(book.progress * 100).toInt()}% read  •  +${"%.1f".format(gained)}% today")
                    }
                }
            }
            VGap(12.dp)
        }
        AppCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.LocalFireDepartment, null, tint = AppColors.orange)
                Gap(12.dp)
                Text("${state.streakDays}-day streak. Your place is saved.", fontSize = 14.sp, color = AppColors.textPrimary)
            }
        }
        // The session used today's free minutes: say so, without a paywall.
        if (!state.isPremium && state.dailyLimitReached && session.reason != "limit") {
            VGap(12.dp)
            AppCard(color = AppColors.peach, onClick = { nav.paywall() }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.HourglassBottom, null, tint = AppColors.orange)
                    Gap(12.dp)
                    Text(
                        "That was today's ${com.readalarm.readalarm.AppState.FREE_DAILY_READING.toMinutes()} free minutes. " +
                            "Free reading is back at midnight, or go Premium for unlimited reading.",
                        Modifier.weight(1f), fontSize = 14.sp, color = AppColors.textPrimary, lineHeight = 19.sp,
                    )
                }
            }
        }
        Spacer(Modifier.weight(1f))
        if (next != null) {
            Text(
                "Next alarm: ${formatTime(next.time)}, ${next.book.title}", Modifier.padding(bottom = 12.dp),
                textAlign = TextAlign.Center, color = AppColors.textSecondary,
            )
        }
        PrimaryButton("Done") { done() }
    }
}
