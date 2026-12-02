package com.readalarm.readalarm.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlarmAdd
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.readalarm.readalarm.AppState
import com.readalarm.readalarm.services.BuyResult
import com.readalarm.readalarm.services.PremiumPlans
import com.readalarm.readalarm.ui.AppColors
import com.readalarm.readalarm.ui.Gap
import com.readalarm.readalarm.ui.LocalNav
import com.readalarm.readalarm.ui.LocalState
import com.readalarm.readalarm.ui.MutedText
import com.readalarm.readalarm.ui.Nav
import com.readalarm.readalarm.ui.PrimaryButton
import com.readalarm.readalarm.ui.VGap

enum class PaywallReason { FEATURE, DAILY_LIMIT }

private class Plan(val id: String, val name: String, val fallbackPrice: String, val period: String, val note: String)

private val plans = listOf(
    Plan(PremiumPlans.YEARLY, "Yearly", "₦12,000", "year", "Best value"),
    Plan(PremiumPlans.MONTHLY, "Monthly", "₦1,500", "month", "Cancel anytime"),
)

private val benefits = listOf(
    Icons.Rounded.AllInclusive to "Unlimited reading every day",
    Icons.Rounded.Block to "No ads, anywhere in the app",
    Icons.Rounded.LibraryBooks to "Unlimited books",
    Icons.Rounded.AlarmAdd to "Unlimited alarms",
    Icons.Rounded.Timer to "60-minute sessions",
    Icons.Rounded.RecordVoiceOver to "Every voice, plus pitch control",
    Icons.Rounded.Insights to "Full reading history",
)

/** Restores purchases, saying what was found. */
fun restorePurchases(state: AppState, nav: Nav) = state.refreshPurchases { found ->
    nav.snack(
        when (found) {
            true -> "Premium restored."
            false -> "No active subscription on this Google account."
            null -> "Couldn't reach Google Play. Please try again."
        },
    )
}

/** Premium: Google Play subscriptions. Closes once Premium starts. */
@Composable
fun PaywallScreen(reason: PaywallReason) {
    val state = LocalState.current
    val nav = LocalNav.current
    var selected by remember { mutableStateOf(PremiumPlans.YEARLY) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (state.storePrices.isEmpty()) state.loadPrices() }
    LaunchedEffect(state.isPremium) { if (state.isPremium) nav.stack.removeAll { it is com.readalarm.readalarm.ui.Route.Paywall } }

    fun purchase() {
        busy = true
        state.buyPremium(selected) { result ->
            busy = false
            when (result) {
                BuyResult.STARTED -> {}
                BuyResult.UNAVAILABLE -> nav.snack(
                    "Purchases aren't available. Install ReadAlarm from Google Play and sign in to the Play Store to subscribe.",
                )
                BuyResult.FAILED -> nav.snack("Couldn't open Google Play. Please try again.")
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxWidth().background(AppColors.navy).statusBarsPadding().padding(16.dp, 0.dp, 16.dp, 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                IconButton(onClick = { nav.pop() }) { Icon(Icons.Rounded.Close, "Close", tint = Color.White) }
            }
            Icon(Icons.Rounded.AutoStories, null, Modifier.size(44.dp), tint = AppColors.orange)
            VGap(10.dp)
            Text("ReadAlarm Premium", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
            VGap(4.dp)
            Text("No ads. Every feature. More reading.", fontSize = 15.sp, color = AppColors.navyText)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp, 20.dp, 20.dp, 8.dp)) {
            if (reason == PaywallReason.DAILY_LIMIT) DailyLimitNotice(state)
            for (p in plans) {
                PlanTile(p, "${state.storePrices[p.id] ?: p.fallbackPrice} / ${p.period}", p.id == selected) { selected = p.id }
                VGap(10.dp)
            }
            VGap(8.dp)
            for ((icon, text) in benefits) {
                Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(34.dp).background(AppColors.peach, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(icon, null, Modifier.size(18.dp), tint = AppColors.orange)
                    }
                    Gap(14.dp)
                    Text(text, fontSize = 15.sp, color = AppColors.textPrimary)
                }
            }
        }
        Column(Modifier.navigationBarsPadding().padding(20.dp, 8.dp, 20.dp, 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            PrimaryButton(if (busy) "Opening Google Play…" else "Continue", enabled = !busy) { purchase() }
            VGap(10.dp)
            OutlinedButton(
                onClick = { nav.pop() }, Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(14.dp),
                border = androidx.compose.foundation.BorderStroke(1.4.dp, AppColors.navy),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = AppColors.navy),
            ) { Text("Use The Free Version", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
            TextButton(onClick = { restorePurchases(state, nav) }) { Text("Restore purchases", color = AppColors.textSecondary) }
            MutedText("Billed through Google Play. Cancel anytime in Play Store subscriptions.", center = true, size = 11)
        }
    }
}

@Composable
private fun PlanTile(plan: Plan, price: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .background(if (selected) AppColors.peach else AppColors.surface, RoundedCornerShape(14.dp))
            .border(if (selected) 2.dp else 1.dp, if (selected) AppColors.orange else AppColors.border, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (selected) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked, null,
            tint = if (selected) AppColors.orange else AppColors.textMuted,
        )
        Gap(12.dp)
        Column(Modifier.weight(1f)) {
            Text(plan.name, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = AppColors.textPrimary)
            MutedText(plan.note)
        }
        Text(price, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = AppColors.textPrimary, textAlign = TextAlign.End)
    }
}

@Composable
private fun DailyLimitNotice(state: AppState) {
    val wait = state.untilFreeReset
    val hours = wait.toHours()
    val minutes = wait.toMinutes() % 60
    val waitText = if (hours > 0) "$hours h $minutes min" else "$minutes min"
    Row(
        Modifier.fillMaxWidth().padding(bottom = 16.dp).background(AppColors.peach, RoundedCornerShape(14.dp))
            .border(1.dp, AppColors.peachBorder, RoundedCornerShape(14.dp)).padding(14.dp),
    ) {
        Icon(Icons.Rounded.HourglassBottom, null, tint = AppColors.orange)
        Gap(12.dp)
        Column {
            Text(
                "You've used today's ${AppState.FREE_DAILY_READING.toMinutes()} free minutes",
                fontSize = 15.sp, fontWeight = FontWeight.Bold, color = AppColors.textPrimary,
            )
            VGap(4.dp)
            Text(
                "Free reading resets at midnight, in $waitText. Wait until then, or upgrade to Premium to keep reading now.",
                fontSize = 13.sp, color = AppColors.textSecondary, lineHeight = 18.sp,
            )
        }
    }
}
