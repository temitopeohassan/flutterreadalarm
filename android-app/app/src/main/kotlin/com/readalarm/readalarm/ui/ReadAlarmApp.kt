package com.readalarm.readalarm.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.readalarm.readalarm.AppState
import com.readalarm.readalarm.MainActivity
import com.readalarm.readalarm.model.BookInfo
import com.readalarm.readalarm.model.ReadingAlarm
import com.readalarm.readalarm.reading.CompletedSession
import com.readalarm.readalarm.reading.ReadingStart
import com.readalarm.readalarm.services.Ads
import com.readalarm.readalarm.ui.screens.AutoStartScreen
import com.readalarm.readalarm.ui.screens.DiagnosticsScreen
import com.readalarm.readalarm.ui.screens.MainShell
import com.readalarm.readalarm.ui.screens.NowPlayingScreen
import com.readalarm.readalarm.ui.screens.OnboardingFlow
import com.readalarm.readalarm.ui.screens.PaywallReason
import com.readalarm.readalarm.ui.screens.PaywallScreen
import com.readalarm.readalarm.ui.screens.ReminderScreen
import com.readalarm.readalarm.ui.screens.SessionCompleteScreen
import com.readalarm.readalarm.ui.screens.SetAlarmScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Screens shown over the tabs. */
sealed interface Route {
    data object NowPlaying : Route
    data class SetAlarm(val alarm: ReadingAlarm?, val book: BookInfo?) : Route
    data class Reminder(val alarm: ReadingAlarm, val autoStart: Boolean) : Route
    data class SessionComplete(val session: CompletedSession) : Route
    data class Paywall(val reason: PaywallReason) : Route
    data object Diagnostics : Route
    data object AutoStart : Route
}

/** A stack of screens over the tabs (or onboarding). */
class Nav(private val state: AppState, private val scope: CoroutineScope, val snackbar: SnackbarHostState) {
    val stack = mutableStateListOf<Route>()
    val top: Route? get() = stack.lastOrNull()

    fun push(r: Route) {
        stack += r
    }

    fun pop() {
        if (stack.isNotEmpty()) stack.removeAt(stack.size - 1)
    }

    fun replace(r: Route) {
        pop()
        push(r)
    }

    fun popToRoot() = stack.clear()

    fun snack(message: String) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(message)
        }
    }

    fun paywall(reason: PaywallReason = PaywallReason.FEATURE) = push(Route.Paywall(reason))

    /** Starts reading [book] (or resumes it) and shows the player. */
    fun read(book: BookInfo, durationMin: Int? = null, replaceTop: Boolean = false) {
        when (state.reader.start(book, durationMin)) {
            ReadingStart.STARTED -> if (replaceTop) replace(Route.NowPlaying) else if (top != Route.NowPlaying) push(Route.NowPlaying)
            ReadingStart.MISSING_TEXT -> snack("This book's text is missing. Import it again.")
            ReadingStart.DAILY_LIMIT -> paywall(PaywallReason.DAILY_LIMIT)
        }
    }

    /** Opens the alarm editor; free users at the alarm limit get the paywall. */
    fun editAlarm(existing: ReadingAlarm? = null, book: BookInfo? = null) {
        if (existing == null && !state.canAddAlarm) return paywall()
        if (state.books.isEmpty()) return snack("Add a book in Library first.")
        push(Route.SetAlarm(existing, book))
    }
}

val LocalState = staticCompositionLocalOf<AppState> { error("no state") }
val LocalNav = staticCompositionLocalOf<Nav> { error("no nav") }
val LocalActivity = staticCompositionLocalOf<MainActivity> { error("no activity") }

@Composable
fun ReadAlarmApp(state: AppState, activity: MainActivity) {
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val nav = remember { Nav(state, scope, snackbar) }

    // An alarm the user opened: the reminder, or straight to reading.
    val pending = state.pendingAlarm
    LaunchedEffect(pending) {
        val (alarm, action) = pending ?: return@LaunchedEffect
        state.pendingAlarm = null
        if (action == "start") {
            state.silenceAlarm(alarm)
            nav.read(state.findBook(alarm.book.id) ?: alarm.book, alarm.durationMin)
        } else {
            // Already showing this alarm, or already reading for it: leave it.
            val showing = nav.stack.any { it is Route.Reminder && it.alarm.id == alarm.id }
            val reading = state.reader.active && state.reader.bookId == alarm.book.id
            if (!showing && !reading) {
                nav.stack.removeAll { it is Route.Reminder }
                nav.push(Route.Reminder(alarm, autoStart = true))
            }
        }
    }
    // A purchase message.
    val notice = state.billingNotice
    LaunchedEffect(notice) {
        if (notice != null) {
            state.billingNotice = null
            nav.snack(notice)
        }
    }
    // Ads (and the consent form) start after onboarding, for free users only.
    LaunchedEffect(state.onboardingDone, state.isPremium) {
        if (state.onboardingDone && !state.isPremium) Ads.start(activity)
    }
    // A session ended: from the player, the summary; a free session that used
    // up today's reading also gets the paywall, wherever the user is.
    val completed = state.reader.lastCompleted
    LaunchedEffect(completed) {
        val done = completed ?: return@LaunchedEffect
        if (nav.top == Route.NowPlaying) nav.replace(Route.SessionComplete(done))
        if (done.reason == "limit") nav.paywall(PaywallReason.DAILY_LIMIT)
    }

    CompositionLocalProvider(LocalState provides state, LocalNav provides nav, LocalActivity provides activity) {
        ReadAlarmTheme {
            Box(Modifier.fillMaxSize().background(AppColors.cream)) {
                val top = nav.top
                BackHandler(enabled = top != null) { nav.pop() }
                AnimatedContent(
                    targetState = top ?: if (state.onboardingDone) "shell" else "onboarding",
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "screen",
                ) { screen ->
                    when (screen) {
                        "shell" -> MainShell()
                        "onboarding" -> OnboardingFlow()
                        Route.NowPlaying -> NowPlayingScreen()
                        is Route.SetAlarm -> SetAlarmScreen(screen.alarm, screen.book)
                        is Route.Reminder -> ReminderScreen(screen.alarm, screen.autoStart)
                        is Route.SessionComplete -> SessionCompleteScreen(screen.session)
                        is Route.Paywall -> PaywallScreen(screen.reason)
                        Route.Diagnostics -> DiagnosticsScreen()
                        Route.AutoStart -> AutoStartScreen()
                        else -> {}
                    }
                }
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 80.dp))
            }
        }
    }
}
