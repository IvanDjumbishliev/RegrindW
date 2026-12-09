package app.focuszone.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import app.focuszone.core.FocusMode
import app.focuszone.core.FocusSettings
import app.focuszone.core.ThemeMode
import app.focuszone.ui.FocusViewModel
import app.focuszone.ui.components.DurationChips
import app.focuszone.ui.components.GlassCard
import app.focuszone.ui.components.ModeCard
import app.focuszone.ui.components.ScreenHeader
import app.focuszone.ui.components.SectionLabel
import app.focuszone.ui.theme.FocusBlue
import app.focuszone.ui.theme.FocusBlueBright
import app.focuszone.ui.theme.FocusBorder
import app.focuszone.ui.theme.FocusGreen
import app.focuszone.ui.theme.FocusRed
import app.focuszone.ui.theme.FocusText
import app.focuszone.ui.theme.FocusTextFaint
import app.focuszone.ui.theme.FocusTextMuted

@Composable
fun SettingsScreen(
    viewModel: FocusViewModel,
    settings: FocusSettings,
    onOpenApps: () -> Unit,
    onBack: () -> Unit,
) {
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    val usageAccess = remember(refresh) { viewModel.hasUsageAccess() }
    val accessibility = remember(refresh) { viewModel.isAccessibilityEnabled() }
    val socialGuard = remember(refresh) { viewModel.isSocialGuardEnabled() }
    val batteryExempt = remember(refresh) { viewModel.isIgnoringBatteryOptimizations() }
    var showClearDialog by remember { mutableStateOf(false) }
    var showSocialGuardSetup by rememberSaveable { mutableStateOf(false) }
    val socialRulesSelected = settings.tiktokChatOnly || settings.blockInstagramScrolling

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 16.dp,
            bottom = 32.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            ScreenHeader(eyebrow = "Preferences", title = "Settings", onBack = onBack)
        }

        item { SectionLabel("Focus defaults") }
        item {
            GlassCard(cornerRadius = 22) {
                Column(Modifier.padding(18.dp)) {
                    Text("Session length", color = FocusText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(10.dp))
                    DurationChips(
                        selectedMinutes = settings.defaultDurationMinutes,
                        onSelect = { minutes ->
                            viewModel.updateSettings { it.copy(defaultDurationMinutes = minutes) }
                        },
                    )
                    Spacer(Modifier.height(18.dp))
                    Text("Default mode", color = FocusText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FocusMode.entries.forEach { mode ->
                            ModeCard(
                                mode = mode,
                                selected = settings.focusMode == mode,
                                onClick = {
                                    viewModel.updateSettings { it.copy(focusMode = mode) }
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Chances", color = FocusText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Standard and Strict modes",
                                color = FocusTextMuted,
                                fontSize = 11.sp,
                            )
                        }
                        Text(
                            text = "${settings.allowedChances}",
                            color = FocusBlueBright,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Slider(
                        value = settings.allowedChances.toFloat(),
                        onValueChange = { value ->
                            viewModel.updateSettings {
                                it.copy(allowedChances = value.toInt().coerceIn(1, 5))
                            }
                        },
                        valueRange = 1f..5f,
                        steps = 3,
                        colors = SliderDefaults.colors(
                            thumbColor = FocusBlue,
                            activeTrackColor = FocusBlue,
                            inactiveTrackColor = Color(0x22FFFFFF),
                        ),
                    )
                }
            }
        }

        item { SectionLabel("Detection") }
        item {
            GlassCard(cornerRadius = 22) {
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Motion sensitivity", color = FocusText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = when {
                                    settings.motionSensitivity < 0.34f -> "Relaxed · tolerates desk vibration"
                                    settings.motionSensitivity > 0.66f -> "Sensitive · catches small lifts"
                                    else -> "Balanced · recommended"
                                },
                                color = FocusTextMuted,
                                fontSize = 11.sp,
                            )
                        }
                        Text(
                            text = "${(settings.motionSensitivity * 100).toInt()}%",
                            color = FocusBlueBright,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Slider(
                        value = settings.motionSensitivity,
                        onValueChange = { value ->
                            viewModel.updateSettings { it.copy(motionSensitivity = value) }
                        },
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = FocusBlue,
                            activeTrackColor = FocusBlue,
                            inactiveTrackColor = Color(0x22FFFFFF),
                        ),
                    )
                    ToggleRow(
                        title = "Haptic feedback",
                        subtitle = "Subtle confirmation and warning pulses",
                        checked = settings.hapticsEnabled,
                        onCheckedChange = { value ->
                            viewModel.updateSettings { it.copy(hapticsEnabled = value) }
                        },
                    )
                    ToggleRow(
                        title = "Sound cues",
                        subtitle = "Short offline tones for placement and warnings",
                        checked = settings.soundsEnabled,
                        onCheckedChange = { value ->
                            viewModel.updateSettings { it.copy(soundsEnabled = value) }
                        },
                    )
                    ToggleRow(
                        title = "Notifications",
                        subtitle = "Ongoing timer and focus reminders",
                        checked = settings.notificationsEnabled,
                        onCheckedChange = { value ->
                            viewModel.updateSettings { it.copy(notificationsEnabled = value) }
                        },
                    )
                    ToggleRow(
                        title = "AR focus zone",
                        subtitle = "Place a holographic zone on a real surface",
                        checked = settings.arEnabled,
                        onCheckedChange = { value ->
                            viewModel.updateSettings { it.copy(arEnabled = value) }
                        },
                    )
                }
            }
        }

        item { SectionLabel("Distraction guard · optional") }
        item {
            GlassCard(cornerRadius = 22) {
                Column(Modifier.padding(18.dp)) {
                    Text(
                        text = "Focus Zone only reads the name of the foreground app, and only while a session is active. It never reads messages, screen content, passwords or keystrokes.",
                        color = FocusTextMuted,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                    )
                    Spacer(Modifier.height(14.dp))
                    PermissionRow(
                        icon = Icons.Rounded.QueryStats,
                        title = "Usage access",
                        subtitle = if (usageAccess) "Granted · distraction detection works" else "Not granted · no app monitoring",
                        granted = usageAccess,
                        onClick = viewModel::openUsageAccessSettings,
                    )
                    Spacer(Modifier.height(10.dp))
                    PermissionRow(
                        icon = Icons.Rounded.Accessibility,
                        title = "App guard service",
                        subtitle = if (accessibility) "Enabled · reminders and optional home redirect" else "Disabled · optional enforcement",
                        granted = accessibility,
                        onClick = viewModel::openAccessibilitySettings,
                    )
                    Spacer(Modifier.height(14.dp))
                    ToggleRow(
                        title = "Enable distraction guard",
                        subtitle = "Show a reminder when a selected app opens",
                        checked = settings.appGuardEnabled,
                        onCheckedChange = { value ->
                            viewModel.updateSettings { it.copy(appGuardEnabled = value) }
                        },
                    )
                    ToggleRow(
                        title = "Return home in Strict mode",
                        subtitle = "Requires the accessibility service",
                        checked = settings.returnHomeEnabled,
                        onCheckedChange = { value ->
                            viewModel.updateSettings { it.copy(returnHomeEnabled = value) }
                        },
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenApps)
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Apps, contentDescription = null, tint = FocusTextMuted, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Watched apps", color = FocusText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text(
                                text = if (settings.selectedPackages.isEmpty()) {
                                    "None selected"
                                } else {
                                    "${settings.selectedPackages.size} selected"
                                },
                                color = FocusTextMuted,
                                fontSize = 11.sp,
                            )
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = FocusTextFaint)
                    }
                }
            }
        }

        item { SectionLabel("Social guard · optional") }
        item {
            GlassCard(cornerRadius = 22) {
                Column(Modifier.padding(18.dp)) {
                    Text(
                        "Social guard checks screen and control identifiers in supported apps. " +
                            "It does not read or save messages. Its restrictions apply even outside a focus session.",
                        color = FocusTextMuted,
                        fontSize = 12.sp,
                    )
                    Spacer(Modifier.height(12.dp))
                    PermissionRow(
                        icon = Icons.Rounded.Accessibility,
                        title = "Focus Zone social guard",
                        subtitle = when {
                            socialGuard -> "Enabled in Android Accessibility"
                            socialRulesSelected -> "Not blocking yet · finish setup"
                            else -> "Set up in Android Accessibility"
                        },
                        granted = socialGuard,
                        onClick = {
                            if (socialGuard) viewModel.openAccessibilitySettings()
                            else showSocialGuardSetup = true
                        },
                    )
                    ToggleRow(
                        title = "TikTok chat only",
                        subtitle = "Allow Inbox and conversations. Block feeds, videos, and other screens.",
                        checked = settings.tiktokChatOnly,
                        onCheckedChange = { enabled ->
                            viewModel.updateSettings { it.copy(tiktokChatOnly = enabled) }
                            if (enabled && !socialGuard) showSocialGuardSetup = true
                        },
                    )
                    ToggleRow(
                        title = "Block Instagram Reels and feeds",
                        subtitle = "Block Reels and scrolling on Home and Explore. Keep messages available.",
                        checked = settings.blockInstagramScrolling,
                        onCheckedChange = { enabled ->
                            viewModel.updateSettings { it.copy(blockInstagramScrolling = enabled) }
                            if (enabled && !socialGuard) showSocialGuardSetup = true
                        },
                    )
                }
            }
        }

        item { SectionLabel("Reliability") }
        item {
            GlassCard(cornerRadius = 22) {
                Column(Modifier.padding(18.dp)) {
                    PermissionRow(
                        icon = Icons.Rounded.Notifications,
                        title = "Notification settings",
                        subtitle = "Allow the ongoing timer to stay visible",
                        granted = true,
                        onClick = viewModel::openNotificationSettings,
                    )
                    Spacer(Modifier.height(10.dp))
                    PermissionRow(
                        icon = Icons.Rounded.BatterySaver,
                        title = "Battery optimization",
                        subtitle = if (batteryExempt) {
                            "Exempt · best chance of surviving OEM cleanup"
                        } else {
                            "Not exempt · some manufacturers may stop the timer"
                        },
                        granted = batteryExempt,
                        onClick = viewModel::openBatterySettings,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Security,
                            contentDescription = null,
                            tint = FocusGreen,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Offline by design. No account, no backend, no analytics.",
                            color = FocusTextMuted,
                            fontSize = 11.sp,
                        )
                    }
                }
            }
        }

        item { SectionLabel("Appearance") }
        item {
            GlassCard(cornerRadius = 22) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ThemeMode.entries.forEach { theme ->
                        val selected = settings.themeMode == theme
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .background(
                                    if (selected) Color(0x332F6BFF) else Color(0x0AFFFFFF),
                                    RoundedCornerShape(12.dp),
                                )
                                .clickable {
                                    viewModel.updateSettings { it.copy(themeMode = theme) }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = theme.name.lowercase().replaceFirstChar { it.uppercase() },
                                color = if (selected) FocusText else FocusTextMuted,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }

        item { SectionLabel("Data") }
        item {
            GlassCard(cornerRadius = 20) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showClearDialog = true }
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = FocusRed)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Clear session history", color = FocusText, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("Statistics and streaks will reset", color = FocusTextMuted, fontSize = 11.sp)
                    }
                }
            }
        }

        item {
            Text(
                text = "Focus Zone · local-first focus timer",
                color = FocusTextFaint,
                fontSize = 10.sp,
                modifier = Modifier.fillMaxWidth(),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }

    if (showSocialGuardSetup && !socialGuard) {
        AlertDialog(
            onDismissRequest = { showSocialGuardSetup = false },
            title = { Text("Finish Social guard setup") },
            text = {
                Text(
                    "Your switches are saved. To start blocking, open Android Accessibility, " +
                        "go to Installed apps or Downloaded apps, and turn on Focus Zone social guard. " +
                        "This is separate from Focus Wallet app blocking.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showSocialGuardSetup = false
                    viewModel.openAccessibilitySettings()
                }) { Text("Open Accessibility") }
            },
            dismissButton = {
                TextButton(onClick = { showSocialGuardSetup = false }) { Text("Later") }
            },
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = FocusText,
            textContentColor = FocusTextMuted,
            title = { Text("Clear all session history?") },
            text = { Text("This permanently deletes every completed, interrupted and cancelled session. Your settings stay untouched.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearHistory()
                    showClearDialog = false
                }) { Text("Clear", color = FocusRed) }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("Cancel", color = FocusTextMuted) }
            },
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = FocusText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = FocusTextMuted, fontSize = 11.sp, lineHeight = 15.sp)
        }
        Spacer(Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = FocusBlue,
                uncheckedThumbColor = FocusTextMuted,
                uncheckedTrackColor = Color(0x22FFFFFF),
                uncheckedBorderColor = Color(0x33FFFFFF),
            ),
        )
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(Color(0x08FFFFFF), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(34.dp)
                .background(
                    if (granted) FocusGreen.copy(alpha = 0.12f) else Color(0x142F6BFF),
                    CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (granted) FocusGreen else FocusBlue,
                modifier = Modifier.size(17.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = FocusText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = FocusTextMuted, fontSize = 10.sp, lineHeight = 14.sp)
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = FocusTextFaint)
    }
}
