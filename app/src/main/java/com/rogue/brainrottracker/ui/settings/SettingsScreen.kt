package com.rogue.brainrottracker.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.rogue.brainrottracker.data.preferences.AuthMode
import com.rogue.brainrottracker.data.preferences.CPUMode
import com.rogue.brainrottracker.data.preferences.ThemeMode
import com.rogue.brainrottracker.data.preferences.TrackingMode
import com.rogue.brainrottracker.data.preferences.UserSettings
import com.rogue.brainrottracker.service.BrainrotTrackerService
import com.rogue.brainrottracker.service.UsageStatsCollector

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToProfile: () -> Unit,
    onNavigateToLogin: () -> Unit,
    onRequestAccessibilityDisclosure: () -> Unit = {},
) {
    val dailyLimit by viewModel.dailyLimit.collectAsState()
    val dailyTimeLimitMinutes by viewModel.dailyTimeLimitMinutes.collectAsState()
    val cpuMode by viewModel.cpuMode.collectAsState()
    val vibrationEnabled by viewModel.vibrationEnabled.collectAsState()
    val persistentNotificationEnabled by viewModel.persistentNotificationEnabled.collectAsState()
    val strictModeEnabled by viewModel.strictModeEnabled.collectAsState()
    val themeMode by viewModel.themeMode.collectAsState()
    val cooldownDurationMinutes by viewModel.cooldownDurationMinutes.collectAsState()
    val breatheScreenEnabled by viewModel.breatheScreenEnabled.collectAsState()
    val breatheIntervalReels by viewModel.breatheIntervalReels.collectAsState()
    val grayscaleRampEnabled by viewModel.grayscaleRampEnabled.collectAsState()
    val effectiveMode by viewModel.effectiveMode.collectAsState()
    val usageAccessGranted by viewModel.usageAccessGranted.collectAsState()
    val accessibilityEnabled by viewModel.accessibilityEnabled.collectAsState()
    val authMode by viewModel.authMode.collectAsState()

    BackHandler(onBack = onNavigateBack)

    val context = LocalContext.current
    var timeLimitInput by remember(dailyTimeLimitMinutes) { mutableStateOf(dailyTimeLimitMinutes.toString()) }
    var limitInput by remember(dailyLimit) { mutableStateOf(dailyLimit.toString()) }
    var cooldownInput by remember(cooldownDurationMinutes) { mutableStateOf(cooldownDurationMinutes.toString()) }
    var breatheIntervalInput by remember(breatheIntervalReels) { mutableStateOf(breatheIntervalReels.toString()) }

    val timeLimitError = timeLimitInput.toIntOrNull()?.let {
        it !in UserSettings.MIN_TIME_LIMIT_MINUTES..UserSettings.MAX_TIME_LIMIT_MINUTES
    } ?: true
    val swipeLimitError = limitInput.toIntOrNull()?.let { it !in 1..1000 } ?: true
    val cooldownError = cooldownInput.toIntOrNull()?.let { it !in 1..180 } ?: true
    val breatheError = breatheIntervalInput.toIntOrNull()?.let { it !in 1..200 } ?: true

    val selectedExactMode = effectiveMode == TrackingMode.HYBRID || effectiveMode == TrackingMode.ACCESSIBILITY_ONLY

    fun openAccessibilitySettings() {
        try {
            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        } catch (_: ActivityNotFoundException) {
            runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text("Settings") }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp)
        ) {
            // Profile / Login Section
            if (authMode == AuthMode.LOGGED_IN) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigateToProfile() },
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.medium
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(16.dp))
                            Column {
                                Text("Your Profile", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "Name, Friend Code, Log Out",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Go to Profile",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.medium
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Using Locally", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(
                            "Log in to sync your stats, compete with friends, and access the leaderboard.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = onNavigateToLogin,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Text("Log In & Sync Data")
                        }
                    }
                }
            }

            HorizontalDivider()

            // Tracking Mode Section (Hybrid: UsageStats vs Accessibility)
            Column(
                modifier = Modifier.selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Tracking Mode",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                TrackingModeOptionCard(
                    title = if (accessibilityEnabled) "Time & Sessions" else "Time & Sessions (Banking-safe)",
                    subtitle = if (accessibilityEnabled) {
                        "Accessibility is still on — disable it for UPI/banking apps."
                    } else {
                        "Tracks app time & sessions via Usage Access. Does not trigger UPI/banking blocks."
                    },
                    selected = !selectedExactMode,
                    permissionGranted = usageAccessGranted,
                    isErrorBadge = !usageAccessGranted && !selectedExactMode,
                    permissionLabel = when {
                        usageAccessGranted -> "Usage Access Granted"
                        selectedExactMode -> "Optional: Enable Usage Access for app time"
                        else -> "Tap to enable Usage Access"
                    },
                    secondaryActionLabel = if (accessibilityEnabled && !selectedExactMode) {
                        "Disable Accessibility for UPI"
                    } else {
                        null
                    },
                    onSecondaryAction = {
                        val intent = Intent(BrainrotTrackerService.ACTION_DISABLE_SERVICE).apply {
                            setPackage(context.packageName)
                        }
                        context.sendBroadcast(intent)
                    },
                    onSelect = {
                        viewModel.setTrackingMode(TrackingMode.USAGE_STATS)
                        if (!usageAccessGranted) {
                            UsageStatsCollector.openUsageAccessSettings(context)
                        }
                    },
                    onPermissionAction = {
                        if (selectedExactMode && !usageAccessGranted) {
                            viewModel.setTrackingMode(TrackingMode.HYBRID)
                        }
                        UsageStatsCollector.openUsageAccessSettings(context)
                    }
                )

                TrackingModeOptionCard(
                    title = "Exact Reels / Shorts Count",
                    subtitle = "Adds swipe counting, Breathe pauses, dim screen filter, and Strict Mode. May be blocked by UPI/banking apps.",
                    selected = selectedExactMode,
                    permissionGranted = accessibilityEnabled,
                    isErrorBadge = !accessibilityEnabled && selectedExactMode,
                    permissionLabel = if (accessibilityEnabled) "Accessibility On" else "Requires Accessibility Disclosure",
                    onSelect = {
                        if (accessibilityEnabled) {
                            viewModel.setTrackingMode(
                                if (usageAccessGranted) TrackingMode.HYBRID else TrackingMode.ACCESSIBILITY_ONLY
                            )
                        } else {
                            onRequestAccessibilityDisclosure()
                        }
                    },
                    onPermissionAction = {
                        if (accessibilityEnabled) {
                            openAccessibilitySettings()
                        } else {
                            onRequestAccessibilityDisclosure()
                        }
                    }
                )
            }

            HorizontalDivider()

            // Daily Time Limit Section (available in Time & Hybrid modes)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column {
                    Text(
                        text = "Daily Time Limit",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Get notified when your foreground time reaches this goal.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }

                OutlinedTextField(
                    value = timeLimitInput,
                    onValueChange = { input ->
                        val filtered = input.filter { it.isDigit() }
                        timeLimitInput = filtered
                        val parsed = filtered.toIntOrNull()
                        if (parsed != null && parsed in UserSettings.MIN_TIME_LIMIT_MINUTES..UserSettings.MAX_TIME_LIMIT_MINUTES) {
                            viewModel.setDailyTimeLimitMinutes(parsed)
                        }
                    },
                    isError = timeLimitError,
                    supportingText = {
                        if (timeLimitError) {
                            Text("Enter a value between ${UserSettings.MIN_TIME_LIMIT_MINUTES} and ${UserSettings.MAX_TIME_LIMIT_MINUTES} minutes")
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Daily Limit (minutes, 1-480)") },
                    singleLine = true
                )
            }

            HorizontalDivider()

            // Accessibility-Only Features (visually gated when Accessibility is off)
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Accessibility-Only Features",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (!accessibilityEnabled) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Text(
                                text = "Requires Accessibility",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                if (!accessibilityEnabled) {
                    TextButton(
                        onClick = onRequestAccessibilityDisclosure,
                        modifier = Modifier.padding(vertical = 0.dp)
                    ) {
                        Text("Enable Accessibility Mode to use these controls")
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (accessibilityEnabled) 1f else 0.5f),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    OutlinedTextField(
                        value = limitInput,
                        enabled = accessibilityEnabled,
                        onValueChange = { input ->
                            val filtered = input.filter { it.isDigit() }
                            limitInput = filtered
                            val parsed = filtered.toIntOrNull()
                            if (parsed != null && parsed in 1..1000) {
                                viewModel.setDailyLimit(parsed)
                            }
                        },
                        isError = accessibilityEnabled && swipeLimitError,
                        supportingText = {
                            if (accessibilityEnabled && swipeLimitError) {
                                Text("Enter a value between 1 and 1000 swipes")
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Max Swipes (1-1000)") },
                        singleLine = true
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Strict Mode (App Blocking)", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error)
                            Text(
                                "Automatically take you to the Home screen when you exceed your daily swipe limit.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                        Switch(
                            checked = strictModeEnabled,
                            enabled = accessibilityEnabled,
                            onCheckedChange = { viewModel.setStrictModeEnabled(it) }
                        )
                    }

                    if (strictModeEnabled && accessibilityEnabled) {
                        OutlinedTextField(
                            value = cooldownInput,
                            onValueChange = { input ->
                                val filtered = input.filter { it.isDigit() }
                                cooldownInput = filtered
                                val parsed = filtered.toIntOrNull()
                                if (parsed != null && parsed in 1..180) {
                                    viewModel.setCooldownDurationMinutes(parsed)
                                }
                            },
                            isError = cooldownError,
                            supportingText = {
                                Text(
                                    if (cooldownError) "Enter 1-180 minutes"
                                    else "How long the tracker blocks re-entry after you hit the limit."
                                )
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Cooldown Duration (minutes)") },
                            singleLine = true
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Breathe Screen", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Show a short breathing pause every few reels.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                        Switch(
                            checked = breatheScreenEnabled,
                            enabled = accessibilityEnabled,
                            onCheckedChange = { viewModel.setBreatheScreenEnabled(it) }
                        )
                    }

                    if (breatheScreenEnabled && accessibilityEnabled) {
                        OutlinedTextField(
                            value = breatheIntervalInput,
                            onValueChange = { input ->
                                val filtered = input.filter { it.isDigit() }
                                breatheIntervalInput = filtered
                                val parsed = filtered.toIntOrNull()
                                if (parsed != null && parsed in 1..200) {
                                    viewModel.setBreatheIntervalReels(parsed)
                                }
                            },
                            isError = breatheError,
                            supportingText = {
                                if (breatheError) Text("Enter 1-200 reels")
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Every N reels (1-200)") },
                            singleLine = true
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Dim Screen Filter", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Applies a subtle dim scrim overlay as you approach today's swipe limit.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                        Switch(
                            checked = grayscaleRampEnabled,
                            enabled = accessibilityEnabled,
                            onCheckedChange = { viewModel.setGrayscaleRampEnabled(it) }
                        )
                    }

                    Column(modifier = Modifier.selectableGroup()) {
                        Text(
                            text = "CPU Performance Mode",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Lower modes save battery but may miss swipes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        CPUMode.entries.forEach { mode ->
                            val description = when (mode) {
                                CPUMode.LOW    -> "Saves battery — may miss occasional swipes"
                                CPUMode.MEDIUM -> "Balanced — recommended for most users"
                                CPUMode.HIGH   -> "Maximum accuracy — uses more battery"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .selectable(
                                        selected = cpuMode == mode,
                                        enabled = accessibilityEnabled,
                                        role = Role.RadioButton,
                                        onClick = { viewModel.setCPUMode(mode) }
                                    )
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = cpuMode == mode,
                                    enabled = accessibilityEnabled,
                                    onClick = null
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = mode.name.lowercase().replaceFirstChar { it.uppercase() },
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                    Text(
                                        text = description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.outline
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            // Notifications Section
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Notifications",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Vibrate on limit reached", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Play a haptic pattern when you exceed your daily limit.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                    Switch(
                        checked = vibrationEnabled,
                        onCheckedChange = { viewModel.setVibrationEnabled(it) }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Persistent notification", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Show an ongoing notification to quickly disable Accessibility.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                    Switch(
                        checked = persistentNotificationEnabled,
                        enabled = accessibilityEnabled,
                        onCheckedChange = { viewModel.setPersistentNotificationEnabled(it) }
                    )
                }
            }

            HorizontalDivider()

            // Theme Selection Section
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "App Theme",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = themeMode == mode,
                            onClick = { viewModel.setThemeMode(mode) },
                            label = {
                                Text(
                                    mode.name.lowercase().replaceFirstChar { it.uppercase() },
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            HorizontalDivider()

            // Banking / UPI Compatibility Section
            if (!accessibilityEnabled) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "UPI Compatible",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "Banking & UPI Compatible",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "AccessibilityService is off, so banking and UPI apps will not be blocked.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column {
                        Text(
                            text = "Banking & UPI Mode",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = if (usageAccessGranted) {
                                "Some banking/UPI apps block Accessibility services. Pausing Accessibility lets you pay safely while Time & Sessions tracking keeps running."
                            } else {
                                "Some banking/UPI apps block Accessibility services. You can temporarily pause it below (tip: add the 'Pause UPI' Quick Settings tile for one-tap pausing)."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }

                    Button(
                        onClick = {
                            val intent = Intent(BrainrotTrackerService.ACTION_DISABLE_SERVICE).apply {
                                setPackage(context.packageName)
                            }
                            context.sendBroadcast(intent)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Disable Tracker")
                    }

                    OutlinedButton(
                        onClick = { openAccessibilitySettings() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Open Accessibility Settings")
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Warning,
                                contentDescription = "Warning",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = "Android requires manually re-enabling Accessibility in Settings after pausing. You can also use the 'Pause UPI' Quick Settings tile anytime.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun TrackingModeOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    permissionGranted: Boolean,
    isErrorBadge: Boolean,
    permissionLabel: String,
    secondaryActionLabel: String? = null,
    onSecondaryAction: () -> Unit = {},
    onSelect: () -> Unit,
    onPermissionAction: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onSelect
            ),
        shape = RoundedCornerShape(14.dp),
        border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            }
        )
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RadioButton(
                selected = selected,
                onClick = null,
                modifier = Modifier.padding(top = 2.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    onClick = onPermissionAction,
                    shape = RoundedCornerShape(50),
                    color = when {
                        permissionGranted -> MaterialTheme.colorScheme.secondaryContainer
                        isErrorBadge -> MaterialTheme.colorScheme.errorContainer
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Text(
                        text = permissionLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = when {
                            permissionGranted -> MaterialTheme.colorScheme.onSecondaryContainer
                            isErrorBadge -> MaterialTheme.colorScheme.onErrorContainer
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                if (secondaryActionLabel != null) {
                    TextButton(
                        onClick = onSecondaryAction,
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Text(
                            text = secondaryActionLabel,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}
