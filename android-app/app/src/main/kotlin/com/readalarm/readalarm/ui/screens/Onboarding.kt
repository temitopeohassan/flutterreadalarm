package com.readalarm.readalarm.ui.screens

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.AlarmOn
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readalarm.readalarm.data.logEvent
import com.readalarm.readalarm.ui.AppCard
import com.readalarm.readalarm.ui.AppColors
import com.readalarm.readalarm.ui.BodyText
import com.readalarm.readalarm.ui.BookCover
import com.readalarm.readalarm.ui.ChoiceChip
import com.readalarm.readalarm.ui.Gap
import com.readalarm.readalarm.ui.IconBadge
import com.readalarm.readalarm.ui.LocalActivity
import com.readalarm.readalarm.ui.LocalNav
import com.readalarm.readalarm.ui.LocalState
import com.readalarm.readalarm.ui.MutedText
import com.readalarm.readalarm.ui.PrimaryButton
import com.readalarm.readalarm.ui.Title
import com.readalarm.readalarm.ui.VGap

/** Six onboarding steps; on finish, the paywall (Premium or free), then the app. */
@Composable
fun OnboardingFlow() {
    val state = LocalState.current
    val nav = LocalNav.current
    var page by remember { mutableIntStateOf(0) }
    val count = 6
    fun next() {
        if (page < count - 1) page++
    }
    fun finish() {
        state.completeOnboarding()
        nav.paywall()
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(48.dp)) {
                if (page > 0) {
                    IconButton(onClick = { page-- }) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Back", Modifier.size(30.dp), tint = AppColors.navy)
                    }
                }
            }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center) {
                for (i in 0 until count) {
                    Box(
                        Modifier.padding(horizontal = 3.dp).size(if (i == page) 22.dp else 8.dp, 8.dp)
                            .background(if (i <= page) AppColors.orange else AppColors.switchOff, CircleShape),
                    )
                }
            }
            Spacer(Modifier.width(48.dp))
        }
        Box(Modifier.weight(1f)) {
            when (page) {
                0 -> Welcome(::next)
                1 -> PermissionStep(
                    "notifications", Icons.Rounded.NotificationsActive, "Control reading from your lock screen",
                    "Notifications let you pause, stop or snooze a session without unlocking your phone, and show your alarms.",
                    "Allow notifications", "Without this, you won't see reading controls.", ::next,
                )
                2 -> PermissionStep(
                    "exactAlarm", Icons.Rounded.AlarmOn, "Start reading on time",
                    "Allow alarms and reminders so your book starts at the exact minute you set, not whenever Android decides.",
                    "Open alarm settings", "Without this, alarms can start late or not at all.", ::next,
                )
                3 -> PermissionStep(
                    "battery", Icons.Rounded.BatteryChargingFull, "Keep reading with the screen off",
                    "Let ReadAlarm run in the background so Android's battery saver doesn't stop your book halfway through. " +
                        "It only runs during a session.",
                    "Allow background reading", "Without this, reading may stop after a few minutes.", ::next,
                )
                4 -> AutoStartGuide(::next)
                else -> FirstBook(::finish)
            }
        }
    }
}

@Composable
private fun StepPage(
    icon: ImageVector,
    title: String,
    body: String,
    primaryLabel: String,
    onPrimary: () -> Unit,
    secondaryLabel: String? = null,
    onSecondary: () -> Unit = {},
    skipConsequence: String? = null,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(24.dp, 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(1f))
            IconBadge(icon)
            VGap(28.dp)
            Title(title)
            VGap(12.dp)
            BodyText(body, center = true)
            Spacer(Modifier.weight(1f))
            VGap(24.dp)
            PrimaryButton(primaryLabel, onClick = onPrimary)
            if (secondaryLabel != null) TextButton(onClick = onSecondary) { Text(secondaryLabel, color = AppColors.textSecondary) }
            if (skipConsequence != null) MutedText(skipConsequence, center = true)
        }
    }
}

@Composable
private fun Welcome(onNext: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp, 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1f))
        ReminderIllustration(260)
        VGap(28.dp)
        Title("Wake up to your book", size = 28)
        VGap(12.dp)
        BodyText(
            "Set a time and ReadAlarm reads your PDF or EPUB aloud, even with your phone locked. Tomorrow it picks up where you stopped.",
            center = true,
        )
        Spacer(Modifier.weight(1f))
        PrimaryButton("Get started", onClick = onNext)
        VGap(10.dp)
        MutedText("Takes about a minute. We'll ask for a few permissions the alarm needs.", center = true)
    }
}

@Composable
private fun PermissionStep(
    key: String, icon: ImageVector, title: String, body: String, ask: String, consequence: String, onNext: () -> Unit,
) {
    val state = LocalState.current
    val granted = state.permissions[key] == true
    StepPage(
        if (granted) Icons.Rounded.Check else icon, title, body,
        if (granted) "Continue" else ask,
        onPrimary = {
            if (!granted) state.requestPermission(key)
            onNext()
        },
        secondaryLabel = if (granted) null else "Skip for now",
        onSecondary = onNext,
        skipConsequence = if (granted) null else consequence,
    )
}

private val guides = linkedMapOf(
    "Tecno / Infinix / itel" to listOf(
        "Tap Open auto-start settings below. It opens Phone Master's Auto-start list (it isn't in Android's app settings).",
        "Find ReadAlarm and turn it on.",
        "If Phone Master opens on its home screen, look for Auto-start management (sometimes under Toolbox or App management).",
        "Then in Settings → Apps → ReadAlarm → Battery, allow background activity.",
    ),
    "Xiaomi / Redmi / Poco" to listOf(
        "Tap Open auto-start settings below. It opens the Autostart list.",
        "Find ReadAlarm and turn it on.",
        "If the list doesn't open: Settings → Apps → Manage apps → ReadAlarm → turn Autostart on.",
        "On the same page: Battery saver → No restrictions.",
    ),
    "Samsung" to listOf(
        "Samsung has no auto-start list. Tap Open auto-start settings below: it opens Battery.",
        "Tap Background usage limits.",
        "Remove ReadAlarm from Sleeping and Deep sleeping apps.",
        "Add ReadAlarm to Never sleeping apps.",
    ),
    "Oppo / Realme / OnePlus" to listOf(
        "Tap Open auto-start settings below. It opens the Auto launch (or Startup manager) list.",
        "Find ReadAlarm and turn it on.",
        "If the list doesn't open: Settings → Apps → Auto launch, or Settings → Battery → App battery management → " +
            "ReadAlarm → allow Auto launch and background activity.",
    ),
    "Vivo" to listOf(
        "Tap Open auto-start settings below. It opens the Autostart list in iManager.",
        "Find ReadAlarm and turn it on.",
        "If the list doesn't open: Settings → Apps → Autostart (or iManager → App manager → Autostart manager).",
        "Then Settings → Battery → Background power consumption → ReadAlarm → allow.",
    ),
    "Huawei / Honor" to listOf(
        "Tap Open auto-start settings below. It opens App launch.",
        "Find ReadAlarm and switch off \"Manage automatically\".",
        "In the box that appears, turn on Auto-launch, Secondary launch and Run in background.",
        "If it doesn't open: Settings → Battery → App launch.",
    ),
    "Other" to listOf(
        "Tap Open auto-start settings below. If your phone has an auto-start list, find ReadAlarm and turn it on.",
        "Otherwise it opens ReadAlarm's app page: tap Battery and choose Unrestricted.",
    ),
)

private fun brandFor(manufacturer: String): String {
    val m = manufacturer.lowercase()
    return when {
        listOf("tecno", "infinix", "itel", "transsion").any { it in m } -> "Tecno / Infinix / itel"
        listOf("xiaomi", "redmi", "poco").any { it in m } -> "Xiaomi / Redmi / Poco"
        "samsung" in m -> "Samsung"
        listOf("oppo", "realme", "oneplus").any { it in m } -> "Oppo / Realme / OnePlus"
        listOf("vivo", "iqoo").any { it in m } -> "Vivo"
        listOf("huawei", "honor").any { it in m } -> "Huawei / Honor"
        else -> "Other"
    }
}

/** Where to turn auto-start on by hand, when no app may open the screen. */
private val manualPaths = mapOf(
    "Tecno / Infinix / itel" to "Open the Phone Master app from your home screen → Toolbox → Auto-start management " +
        "(on some models: App management → Auto-start) → turn on ReadAlarm.",
    "Xiaomi / Redmi / Poco" to "Settings → Apps → Manage apps → ReadAlarm → turn on Autostart. " +
        "On the same page: Battery saver → No restrictions.",
    "Samsung" to "Settings → Battery (or Device care → Battery) → Background usage limits → Never sleeping apps → add ReadAlarm.",
    "Oppo / Realme / OnePlus" to "Settings → Apps → App management → ReadAlarm → Battery usage → turn on " +
        "Allow auto launch and Allow background activity.",
    "Vivo" to "Open i Manager → App manager → Autostart manager → turn on ReadAlarm. " +
        "Then Settings → Battery → Background power consumption → ReadAlarm → allow.",
    "Huawei / Honor" to "Settings → Battery → App launch → ReadAlarm → switch off Manage automatically, " +
        "then turn on Auto-launch, Secondary launch and Run in background.",
    "Other" to "Settings → Apps → ReadAlarm → Battery → Unrestricted (or Allow background activity).",
)

/** The phone maker's app that holds the setting, to open from its launcher entry. */
private val managerApps = mapOf(
    "Tecno / Infinix / itel" to listOf("com.transsion.phonemaster"),
    "Xiaomi / Redmi / Poco" to listOf("com.miui.securitycenter"),
    "Samsung" to listOf("com.samsung.android.lool", "com.samsung.android.sm"),
    "Oppo / Realme / OnePlus" to listOf("com.coloros.safecenter", "com.oplus.safecenter"),
    "Vivo" to listOf("com.iqoo.secure", "com.vivo.permissionmanager"),
    "Huawei / Honor" to listOf("com.huawei.systemmanager", "com.hihonor.systemmanager"),
)

/**
 * The phone maker's auto-start guide. Android has no way to read this
 * setting, so ReadAlarm records it only as far as it can tell: confirmed
 * if the setting's screen really opened, otherwise the user's own word,
 * and a missed alarm afterwards undoes either.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutoStartGuide(onNext: () -> Unit) {
    val state = LocalState.current
    val nav = LocalNav.current
    val activity = LocalActivity.current
    var brand by remember { mutableStateOf(brandFor("${Build.MANUFACTURER} ${Build.BRAND}")) }
    var opening by remember { mutableStateOf(false) }
    // null: not tried yet; true: a settings screen showed; false: none would open.
    var opened by remember { mutableStateOf<Boolean?>(if (state.autoStartScreenOpened) true else null) }
    val steps = guides.getValue(brand)
    val manager = managerApps[brand].orEmpty().firstOrNull { activity.packageManager.getLaunchIntentForPackage(it) != null }

    fun open() {
        opening = true
        activity.autoStart.open { result ->
            activity.runOnUiThread {
                opening = false
                logEvent("Auto-start settings: ${result["log"]}")
                when (result["kind"]) {
                    "autostart", "battery", "manager" -> {
                        opened = true
                        state.autoStartOpened()
                        when (result["kind"]) {
                            "battery" -> nav.snack("Open Background usage limits and add ReadAlarm to Never sleeping apps.")
                            "manager" -> nav.snack("Look for Auto-start management (sometimes under Toolbox or App management) and turn ReadAlarm on.")
                        }
                    }
                    // Nothing would open: say exactly where to go instead.
                    else -> opened = false
                }
            }
        }
    }

    /** Opens the maker's app the way the user would, from its launcher entry. */
    fun openManager(pkg: String) {
        val intent = activity.packageManager.getLaunchIntentForPackage(pkg) ?: return
        try {
            activity.startActivity(intent)
            logEvent("Auto-start: opened $pkg from its launcher entry")
        } catch (e: Exception) {
            nav.snack("Couldn't open it. Open it from your home screen instead.")
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp, 8.dp, 24.dp, 24.dp)) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { IconBadge(Icons.Rounded.PhoneAndroid, 88.dp) }
        VGap(20.dp)
        Title("One more step for your phone")
        VGap(8.dp)
        BodyText(
            "Some phone brands close apps in the background, and then their alarms don't arrive. Pick yours and follow the steps.",
            Modifier.fillMaxWidth(), center = true,
        )
        VGap(16.dp)
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (b in guides.keys) ChoiceChip(b, b == brand) { brand = b }
        }
        VGap(16.dp)
        if (opened == false) {
            // The phone wouldn't let ReadAlarm open the setting.
            AppCard(color = AppColors.peach) {
                Column {
                    Text("Your phone doesn't let apps open this setting", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = AppColors.textPrimary)
                    VGap(8.dp)
                    Text("Turn it on yourself:", fontSize = 14.sp, color = AppColors.textSecondary)
                    VGap(6.dp)
                    Text(manualPaths.getValue(brand), fontSize = 15.sp, color = AppColors.textPrimary, lineHeight = 22.sp)
                }
            }
            if (manager != null) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    TextButton(onClick = { openManager(manager) }) {
                        Icon(Icons.Rounded.OpenInNew, null, Modifier.size(18.dp), tint = AppColors.orange)
                        Gap(6.dp)
                        Text("Open ${if (brand.startsWith("Tecno")) "Phone Master" else "the phone's manager app"}", color = AppColors.orange)
                    }
                }
            }
            VGap(12.dp)
            PrimaryButton("I've turned it on there") {
                state.confirmAutoStart()
                onNext()
            }
            MutedText(
                "ReadAlarm can't check this setting on your phone. If an alarm doesn't ring, it will tell you.",
                Modifier.fillMaxWidth().padding(top = 6.dp), center = true,
            )
        } else {
            AppCard {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    steps.forEachIndexed { i, step ->
                        Row {
                            Box(Modifier.size(24.dp).background(AppColors.peach, CircleShape), contentAlignment = Alignment.Center) {
                                Text("${i + 1}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = AppColors.orangeDark)
                            }
                            Gap(12.dp)
                            Text(step, fontSize = 14.sp, color = AppColors.textPrimary, lineHeight = 20.sp)
                        }
                    }
                }
            }
            VGap(12.dp)
            if (opened == true) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    TextButton(onClick = ::open, enabled = !opening) {
                        Text(if (opening) "Opening…" else "Open it again", color = AppColors.orange)
                    }
                }
                PrimaryButton("I've turned it on") {
                    state.confirmAutoStart()
                    onNext()
                }
            } else {
                // Recorded only once the setting's screen has really opened.
                PrimaryButton(if (opening) "Opening…" else "Open auto-start settings", icon = Icons.Rounded.OpenInNew, enabled = !opening) { open() }
            }
        }
        TextButton(onClick = onNext, Modifier.fillMaxWidth()) { Text("Skip for now", color = AppColors.textSecondary) }
    }
}

@Composable
private fun FirstBook(onFinish: () -> Unit) {
    val state = LocalState.current
    var importing by remember { mutableStateOf(false) }
    val book = state.books.lastOrNull()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp, 16.dp)) {
        VGap(24.dp)
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { IconBadge(Icons.Rounded.UploadFile) }
        VGap(28.dp)
        Title("Add your first book")
        VGap(12.dp)
        BodyText("PDF or EPUB. ReadAlarm reads it aloud when your alarm goes off.", Modifier.fillMaxWidth(), center = true)
        VGap(28.dp)
        if (book == null) {
            PrimaryButton("Choose a PDF or EPUB", icon = Icons.Rounded.UploadFile) { importing = true }
        } else {
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BookCover(book, 44.dp)
                    Gap(14.dp)
                    Column(Modifier.weight(1f)) {
                        Text(book.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = AppColors.textPrimary)
                        Text("${book.format} · ${book.author}", fontSize = 13.sp, color = AppColors.textSecondary)
                    }
                    Icon(Icons.Rounded.CheckCircle, null, tint = AppColors.orange)
                }
            }
        }
        VGap(24.dp)
        PrimaryButton("Finish setup", enabled = book != null, onClick = onFinish)
        TextButton(onClick = onFinish, Modifier.fillMaxWidth()) { Text("Skip for now", color = AppColors.textSecondary) }
    }
    if (importing) ImportSheet { importing = false }
}
