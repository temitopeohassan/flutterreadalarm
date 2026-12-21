package com.readalarm.readalarm.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ShieldMoon
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalLibrary
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readalarm.readalarm.BuildConfig
import com.readalarm.readalarm.Diagnostics
import com.readalarm.readalarm.services.Ads
import com.readalarm.readalarm.services.Report
import com.readalarm.readalarm.ui.AppCard
import com.readalarm.readalarm.ui.AppColors
import com.readalarm.readalarm.ui.AppSwitch
import com.readalarm.readalarm.ui.BackButton
import com.readalarm.readalarm.ui.BookCover
import com.readalarm.readalarm.ui.Gap
import com.readalarm.readalarm.ui.LocalActivity
import com.readalarm.readalarm.ui.LocalNav
import com.readalarm.readalarm.ui.LocalState
import com.readalarm.readalarm.ui.MutedText
import com.readalarm.readalarm.ui.NavyHeader
import com.readalarm.readalarm.ui.PremiumChip
import com.readalarm.readalarm.ui.PrimaryButton
import com.readalarm.readalarm.ui.Route
import com.readalarm.readalarm.ui.SectionTitle
import com.readalarm.readalarm.ui.VGap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val tabs = listOf(
    Icons.Rounded.Home to "Home",
    Icons.Rounded.LocalLibrary to "Library",
    Icons.Rounded.BarChart to "Stats",
    Icons.Rounded.Settings to "Settings",
)

/** Bottom tabs: Home, Library, Stats, Settings. */
@Composable
fun MainShell() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            when (tab) {
                0 -> HomeScreen()
                1 -> LibraryScreen()
                2 -> StatsScreen()
                else -> SettingsScreen()
            }
        }
        // One banner for every tab, so switching tabs doesn't load new ads.
        AdBannerSlot()
        if (BuildConfig.DIAGNOSTICS) DiagnosticsBar()
        MiniPlayer()
        Row(
            Modifier.fillMaxWidth().background(AppColors.cream).border(0.5.dp, AppColors.border).navigationBarsPadding().height(64.dp),
        ) {
            tabs.forEachIndexed { i, (icon, label) ->
                val selected = i == tab
                Column(
                    Modifier.weight(1f).fillMaxSize().clickable { tab = i },
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(icon, label, tint = if (selected) AppColors.orange else AppColors.textMuted)
                    Text(
                        label, fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) AppColors.orange else AppColors.textMuted,
                    )
                }
            }
        }
    }
}

/** Shown while a book is being read and the player is minimised. */
@Composable
private fun MiniPlayer() {
    val state = LocalState.current
    val nav = LocalNav.current
    val reader = state.reader
    val book = reader.book ?: return
    Row(
        Modifier.fillMaxWidth().background(AppColors.navy).clickable { nav.read(book) }.padding(16.dp, 8.dp, 8.dp, 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BookCover(book, 30.dp)
        Gap(12.dp)
        Column(Modifier.weight(1f)) {
            Text(book.title, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color.White, fontWeight = FontWeight.SemiBold)
            Text(if (reader.playing) "Reading aloud" else "Paused", color = AppColors.navyText, fontSize = 12.sp)
        }
        IconButton(onClick = { reader.toggle() }) {
            Icon(if (reader.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (reader.playing) "Pause" else "Play", tint = Color.White)
        }
        IconButton(onClick = { reader.finish("stop") }) { Icon(Icons.Rounded.Stop, "Stop", tint = Color.White) }
    }
}

@Composable
private fun DiagnosticsBar() {
    val nav = LocalNav.current
    Row(
        Modifier.fillMaxWidth().background(AppColors.peach).clickable { nav.push(Route.Diagnostics) }.padding(10.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.BugReport, null, tint = AppColors.orangeDark)
        Gap(8.dp)
        Text("Generate Report", color = AppColors.orangeDark, fontWeight = FontWeight.SemiBold)
    }
}

private val permissionLabels = linkedMapOf(
    "notifications" to ("Notifications" to "Alarms and lock-screen reading controls"),
    "exactAlarm" to ("Alarms and reminders" to "Start on the exact minute"),
    "battery" to ("Background reading" to "Not stopped by battery saver"),
    "autoStart" to ("Auto-start" to "Phone brand settings"),
)

/** Settings: Premium, voice, alarm health, account. */
@Composable
fun SettingsScreen() {
    val state = LocalState.current
    val nav = LocalNav.current
    val activity = LocalActivity.current
    var about by remember { mutableStateOf(false) }
    var voiceMenu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        NavyHeader("Settings")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp, 20.dp, 16.dp, 24.dp)) {
            AppCard(color = AppColors.navy, onClick = if (state.purchased) null else ({ nav.paywall() })) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AutoStories, null, tint = AppColors.orange, modifier = Modifier.size(32.dp))
                    Gap(14.dp)
                    Column(Modifier.weight(1f)) {
                        val trial = state.trialActive && !state.purchased
                        Text(
                            when {
                                trial -> "Premium trial: ${state.trialDaysLeft} day${if (state.trialDaysLeft == 1) "" else "s"} left"
                                state.isPremium -> "Premium is active"
                                else -> "Go ad-free with Premium"
                            },
                            color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                        )
                        Text(
                            when {
                                trial -> "Subscribe to keep it. When the trial ends, only your first alarm is kept."
                                state.isPremium -> "No ads. Manage it in Google Play → Subscriptions."
                                else -> "Unlimited books, 60-min sessions, every voice."
                            },
                            color = AppColors.navyText, fontSize = 13.sp,
                        )
                    }
                    if (!state.purchased) Icon(Icons.Rounded.ChevronRight, null, tint = Color.White)
                }
            }
            VGap(24.dp)
            SectionTitle("Voice")
            AppCard {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Voice", Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = AppColors.textPrimary)
                        if (!state.isPremium) PremiumChip()
                    }
                    Box {
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                if (!state.isPremium) nav.paywall() else {
                                    state.loadVoices()
                                    voiceMenu = true
                                }
                            }.padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(state.voice?.label ?: "Default voice", Modifier.weight(1f), color = AppColors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Icon(Icons.Rounded.ChevronRight, null, tint = AppColors.textMuted)
                        }
                        DropdownMenu(voiceMenu, onDismissRequest = { voiceMenu = false }) {
                            DropdownMenuItem(text = { Text("Default voice") }, onClick = { state.chooseVoice(null); voiceMenu = false })
                            for (v in state.voices) {
                                DropdownMenuItem(text = { Text(v.label) }, onClick = { state.chooseVoice(v); voiceMenu = false })
                            }
                        }
                    }
                    HorizontalDivider(color = AppColors.border)
                    SliderRow("Speed", state.speed, locked = false, onLocked = {}) { state.changeSpeed(it) }
                    SliderRow("Pitch", state.pitch, locked = !state.isPremium, onLocked = { nav.paywall() }) { state.changePitch(it) }
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                        TextButton(onClick = { state.previewVoice() }, enabled = !state.reader.active) {
                            Icon(Icons.Rounded.PlayCircleOutline, null, tint = AppColors.orange)
                            Gap(6.dp)
                            Text("Preview voice", color = AppColors.orange)
                        }
                    }
                }
            }
            VGap(24.dp)
            SectionTitle("Alarm health") {
                Text(
                    if (state.allPermissionsGranted) "All set" else "Needs attention", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    color = if (state.allPermissionsGranted) Color(0xFF3E8E5E) else AppColors.orangeDark,
                )
            }
            AppCard(padding = 4.dp) {
                Column {
                    for ((key, labels) in permissionLabels) {
                        val ok = state.permissions[key] == true
                        // Auto-start can't be read from Android: say how sure we are.
                        val subtitle = if (key != "autoStart") labels.second else when (state.autoStartState) {
                            com.readalarm.readalarm.AutoStartState.NOT_NEEDED -> "Not needed on this phone"
                            com.readalarm.readalarm.AutoStartState.CONFIRMED -> "Turned on in the phone's settings"
                            com.readalarm.readalarm.AutoStartState.SELF_REPORTED -> "You turned it on (ReadAlarm can't check this on your phone)"
                            com.readalarm.readalarm.AutoStartState.NEEDED ->
                                if (state.missedRings.isNotEmpty()) "An alarm didn't ring: turn on auto-start" else labels.second
                        }
                        SettingRow(
                            if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Error, labels.first, subtitle,
                            iconTint = if (ok) Color(0xFF3E8E5E) else AppColors.orange,
                            trailing = if (ok) null else ({
                                TextButton(onClick = {
                                    if (key == "autoStart") nav.push(Route.AutoStart) else state.requestPermission(key)
                                }) { Text("Fix", color = AppColors.orange, fontWeight = FontWeight.SemiBold) }
                            }),
                        )
                    }
                    SettingRow(
                        Icons.Outlined.ShieldMoon, "Keep alarms ready",
                        "A quiet \"Next reading\" notification, so your phone doesn't close ReadAlarm and lose its alarms",
                        trailing = { AppSwitch(state.keepAlarmsReady, { state.setKeepAlarmsReady(it) }) },
                    )
                }
            }
            VGap(24.dp)
            SectionTitle("Account")
            AppCard(padding = 4.dp) {
                Column {
                    SettingRow(Icons.Rounded.Restore, "Restore purchases", onClick = { restorePurchases(state, nav) })
                    // Required where the law asks for ad consent (EEA, UK).
                    if (!state.isPremium && Ads.privacyOptionsRequired(activity)) {
                        SettingRow(Icons.Outlined.PrivacyTip, "Ad privacy options", onClick = { Ads.showPrivacyOptions(activity) })
                    }
                    SettingRow(
                        Icons.Outlined.BugReport, "Send a problem report", "Alarm and phone details, to help fix problems",
                        onClick = { nav.push(Route.Diagnostics) },
                    )
                    SettingRow(Icons.Outlined.Info, "About ReadAlarm", "Version ${BuildConfig.VERSION_NAME}", onClick = { about = true })
                }
            }
        }
    }
    if (about) {
        AlertDialog(
            onDismissRequest = { about = false },
            title = { Text("ReadAlarm") },
            text = { Text("Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n\nWake up to your book.") },
            confirmButton = { TextButton(onClick = { about = false }) { Text("OK") } },
        )
    }
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    iconTint: Color = AppColors.navy,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(12.dp, 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = iconTint)
        Gap(16.dp)
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, color = AppColors.textPrimary)
            if (subtitle != null) Text(subtitle, fontSize = 13.sp, color = AppColors.textSecondary, lineHeight = 18.sp)
        }
        trailing?.invoke()
    }
}

@Composable
private fun SliderRow(label: String, value: Float, locked: Boolean, onLocked: () -> Unit, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(56.dp), fontWeight = FontWeight.SemiBold, color = AppColors.textPrimary)
        Box(Modifier.weight(1f).then(if (locked) Modifier.clickable(onClick = onLocked) else Modifier)) {
            Slider(
                value = value, onValueChange = onChange, valueRange = 0.5f..2.0f, steps = 5, enabled = !locked,
                colors = SliderDefaults.colors(
                    thumbColor = AppColors.orange, activeTrackColor = AppColors.orange, inactiveTrackColor = AppColors.peach,
                    disabledThumbColor = AppColors.peachBorder, disabledActiveTrackColor = AppColors.peachBorder,
                    disabledInactiveTrackColor = AppColors.peach,
                ),
            )
        }
        Box(Modifier.width(84.dp), contentAlignment = Alignment.CenterEnd) {
            if (locked) PremiumChip() else Text("${"%.2f".format(value)}x", fontSize = 13.sp, color = AppColors.textSecondary)
        }
    }
}

/** The auto-start guide, from Settings. */
@Composable
fun AutoStartScreen() {
    val nav = LocalNav.current
    Column(Modifier.fillMaxSize()) {
        NavyHeader("Auto-start", leading = { BackButton { nav.pop() } })
        Box(Modifier.weight(1f).navigationBarsPadding()) { AutoStartGuide { nav.pop() } }
    }
}

/** Builds a diagnostics report and sends it by email. */
@Composable
fun DiagnosticsScreen() {
    val state = LocalState.current
    val nav = LocalNav.current
    val activity = LocalActivity.current
    val context = LocalContext.current
    var report by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        report = withContext(Dispatchers.IO) {
            try {
                Report.build(context, state, activity.autoStart)
            } catch (e: Exception) {
                "Report failed: ${e.javaClass.simpleName} ${e.message}"
            }
        }
    }
    fun copy(message: String = "Report copied.") {
        val cm = context.getSystemService(ClipboardManager::class.java)
        val full = report ?: ""
        try {
            cm.setPrimaryClip(ClipData.newPlainText(Report.SUBJECT, full))
            nav.snack(message)
        } catch (e: Exception) {
            // Too big for the clipboard: the findings and alarms.
            cm.setPrimaryClip(ClipData.newPlainText(Report.SUBJECT, Report.summary(full)))
            nav.snack("The report is too big to copy whole: its summary is copied. Use Send or Share for all of it.")
        }
    }
    val lines = remember(report) { report?.lines().orEmpty() }
    Column(Modifier.fillMaxSize()) {
        NavyHeader("Diagnostics report", titleSize = 19, leading = { BackButton { nav.pop() } })
        val text = report
        if (text == null) {
            Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = AppColors.orange)
                VGap(16.dp)
                Text("Generating report…", color = AppColors.textSecondary)
            }
        } else {
            // Line by line: as one block of text a long report is too big
            // to lay out, and the screen (buttons included) disappeared.
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                items(lines.size) { i ->
                    Text(lines[i], fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = AppColors.textPrimary, lineHeight = 14.sp)
                }
            }
        }
        Column(Modifier.navigationBarsPadding().padding(16.dp, 8.dp, 16.dp, 8.dp)) {
            PrimaryButton("Send report by email", icon = Icons.Outlined.Email, enabled = text != null) {
                when (Report.email(activity, text ?: "")) {
                    "email" -> {}
                    "share" -> nav.snack("No email app found, so it's shared instead. Send it to ${Report.EMAIL}.")
                    else -> copy("No email app found. The report is copied: paste it into an email to ${Report.EMAIL}, or into WhatsApp.")
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                TextButton(onClick = {
                    if (!Report.share(activity, text ?: "")) copy("Sharing isn't available. The report is copied.")
                }, enabled = text != null) {
                    Icon(Icons.Outlined.Share, null, Modifier.size(18.dp), tint = AppColors.orange)
                    Gap(6.dp)
                    Text("Share (WhatsApp…)", color = AppColors.orange)
                }
                TextButton(onClick = { copy() }, enabled = text != null) {
                    Icon(Icons.Rounded.ContentCopy, null, Modifier.size(18.dp), tint = AppColors.orange)
                    Gap(6.dp)
                    Text("Copy", color = AppColors.orange)
                }
            }
        }
    }
}
