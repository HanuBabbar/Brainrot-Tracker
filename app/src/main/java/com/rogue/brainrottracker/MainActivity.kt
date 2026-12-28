package com.rogue.brainrottracker

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.rogue.brainrottracker.data.local.AppDatabase
import com.rogue.brainrottracker.data.preferences.AuthMode
import com.rogue.brainrottracker.data.preferences.ThemeMode
import com.rogue.brainrottracker.data.preferences.TrackingMode
import com.rogue.brainrottracker.data.preferences.UserSettings
import com.rogue.brainrottracker.data.repository.UsageRepository
import com.rogue.brainrottracker.service.BrainrotTrackerService
import com.rogue.brainrottracker.service.UsageStatsCollector
import com.rogue.brainrottracker.service.UsageStatsWorker
import com.rogue.brainrottracker.ui.AppViewModel
import com.rogue.brainrottracker.ui.AppViewModelFactory
import com.rogue.brainrottracker.ui.Screen
import com.rogue.brainrottracker.ui.components.PermissionScreen
import com.rogue.brainrottracker.ui.components.TrackingModePickerScreen
import com.rogue.brainrottracker.ui.dashboard.DashboardScreen
import com.rogue.brainrottracker.ui.dashboard.DashboardViewModel
import com.rogue.brainrottracker.ui.dashboard.WeeklyUsageScreen
import com.rogue.brainrottracker.ui.dashboard.WeeklyUsageViewModel
import com.rogue.brainrottracker.ui.friends.FriendsScreen
import com.rogue.brainrottracker.ui.friends.FriendsViewModel
import com.rogue.brainrottracker.ui.leaderboard.LeaderboardScreen
import com.rogue.brainrottracker.ui.leaderboard.LeaderboardViewModel
import com.rogue.brainrottracker.ui.login.LoginScreen
import com.rogue.brainrottracker.ui.login.LoginViewModel
import com.rogue.brainrottracker.ui.settings.ProfileScreen
import com.rogue.brainrottracker.ui.settings.SettingsScreen
import com.rogue.brainrottracker.ui.settings.SettingsViewModel
import com.rogue.brainrottracker.ui.theme.BrainrotTrackerTheme
import com.rogue.brainrottracker.util.DateUtils
import com.rogue.brainrottracker.util.NotificationHelper

class MainActivity : ComponentActivity() {

    companion object {
        const val ACTION_PAUSE_FOR_UPI = "com.rogue.brainrottracker.ACTION_PAUSE_FOR_UPI"
    }

    private val userSettings by lazy { UserSettings(this) }
    private val repository by lazy {
        val database = AppDatabase.getDatabase(this)
        UsageRepository(database.usageDao(), userSettings, NotificationHelper(this), database.sessionDao())
    }
    private val viewModelFactory by lazy { AppViewModelFactory(userSettings, repository) }

    private val appViewModel: AppViewModel by viewModels { viewModelFactory }
    private val dashboardViewModel: DashboardViewModel by viewModels { viewModelFactory }
    private val weeklyUsageViewModel: WeeklyUsageViewModel by viewModels { viewModelFactory }
    private val settingsViewModel: SettingsViewModel by viewModels { viewModelFactory }
    private val loginViewModel: LoginViewModel by viewModels { viewModelFactory }
    private val friendsViewModel: FriendsViewModel by viewModels { viewModelFactory }
    private val leaderboardViewModel: LeaderboardViewModel by viewModels { viewModelFactory }

    private val pendingFriendCode = mutableStateOf<String?>(null)
    private val pendingOpenSettings = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        UsageStatsWorker.schedulePeriodic(this)
        handleIncomingIntent(intent)

        setContent {
            val themeMode by userSettings.themeMode.collectAsState(initial = ThemeMode.SYSTEM)
            val isDark = when (themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            val friendCodeEvent by pendingFriendCode
            val openSettingsEvent by pendingOpenSettings

            BrainrotTrackerTheme(darkTheme = isDark) {
                AppRoot(
                    appViewModel = appViewModel,
                    dashboardViewModel = dashboardViewModel,
                    weeklyUsageViewModel = weeklyUsageViewModel,
                    settingsViewModel = settingsViewModel,
                    loginViewModel = loginViewModel,
                    friendsViewModel = friendsViewModel,
                    leaderboardViewModel = leaderboardViewModel,
                    deepLinkFriendCode = friendCodeEvent,
                    onConsumeFriendCode = { pendingFriendCode.value = null },
                    openSettingsEvent = openSettingsEvent,
                    onConsumeOpenSettings = { pendingOpenSettings.value = false },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        intent ?: return
        when (intent.action) {
            ACTION_PAUSE_FOR_UPI -> {
                if (BrainrotTrackerService.isServiceEnabled(this)) {
                    val disableIntent = Intent(BrainrotTrackerService.ACTION_DISABLE_SERVICE).apply {
                        setPackage(packageName)
                    }
                    sendBroadcast(disableIntent)
                }
                pendingOpenSettings.value = true
            }
            Intent.ACTION_VIEW -> {
                val code = intent.data?.getQueryParameter("code")?.trim()?.uppercase()
                if (!code.isNullOrBlank()) {
                    pendingFriendCode.value = code
                }
            }
        }
    }
}

@Composable
fun AppRoot(
    appViewModel: AppViewModel,
    dashboardViewModel: DashboardViewModel,
    weeklyUsageViewModel: WeeklyUsageViewModel,
    settingsViewModel: SettingsViewModel,
    loginViewModel: LoginViewModel,
    friendsViewModel: FriendsViewModel,
    leaderboardViewModel: LeaderboardViewModel,
    deepLinkFriendCode: String? = null,
    onConsumeFriendCode: () -> Unit = {},
    openSettingsEvent: Boolean = false,
    onConsumeOpenSettings: () -> Unit = {},
) {
    val context = LocalContext.current
    val authMode by appViewModel.authMode.collectAsState()
    val hasDismissedDisclosure by settingsViewModel.hasDismissedDisclosure.collectAsState()
    val preferredMode by settingsViewModel.preferredMode.collectAsState()

    var currentScreen by remember { mutableStateOf<Screen>(Screen.Dashboard) }
    var previousScreen by remember { mutableStateOf<Screen>(Screen.Dashboard) }
    var showAccessibilityDisclosure by remember { mutableStateOf(false) }

    LaunchedEffect(deepLinkFriendCode, authMode) {
        if (deepLinkFriendCode != null && authMode != AuthMode.UNKNOWN) {
            currentScreen = Screen.Friends(deepLinkFriendCode)
            onConsumeFriendCode()
        }
    }

    LaunchedEffect(openSettingsEvent, authMode) {
        if (openSettingsEvent && authMode != AuthMode.UNKNOWN) {
            currentScreen = Screen.Settings
            onConsumeOpenSettings()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { isGranted ->
            Log.d("BrainrotTracker", "Notification permission granted: $isGranted")
        }
    )

    LaunchedEffect(Unit) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Live check for both Usage Access and Accessibility permissions
    var usageAccessGranted by remember { mutableStateOf(UsageStatsCollector.hasUsageAccess(context)) }
    var accessibilityEnabled by remember { mutableStateOf(BrainrotTrackerService.isServiceEnabled(context)) }

    fun refreshPermissions() {
        usageAccessGranted = UsageStatsCollector.hasUsageAccess(context)
        accessibilityEnabled = BrainrotTrackerService.isServiceEnabled(context)
        dashboardViewModel.updatePermissionStatus(usageAccessGranted, accessibilityEnabled)
        weeklyUsageViewModel.updatePermissionStatus(usageAccessGranted, accessibilityEnabled)
        settingsViewModel.updatePermissionStatus(usageAccessGranted, accessibilityEnabled)
        if (accessibilityEnabled && showAccessibilityDisclosure) {
            showAccessibilityDisclosure = false
        }
        if (usageAccessGranted) {
            UsageStatsWorker.enqueueImmediate(context)
        }
    }

    LaunchedEffect(Unit) {
        refreshPermissions()
    }

    // Midnight-aware date ticker so Dashboard & Weekly refresh automatically across midnight
    LaunchedEffect(context) {
        DateUtils.dateTickFlow(context).collect { today ->
            dashboardViewModel.updateCurrentDate(today)
            weeklyUsageViewModel.updateCurrentDate(today)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    when (authMode) {
        AuthMode.UNKNOWN -> {
            if (currentScreen is Screen.Login) {
                LoginScreen(
                    viewModel = loginViewModel,
                    onNavigateBack = { currentScreen = Screen.Dashboard },
                    onLoginSuccess = {
                        friendsViewModel.loadFriends()
                        leaderboardViewModel.refresh()
                        currentScreen = Screen.Dashboard
                    }
                )
            } else {
                AuthChoiceScreen(
                    onContinueOffline = { appViewModel.setAuthMode(AuthMode.OFFLINE) },
                    onLogIn = { currentScreen = Screen.Login }
                )
            }
        }
        AuthMode.OFFLINE, AuthMode.LOGGED_IN -> {
            val needsOnboardingGate = !usageAccessGranted && !accessibilityEnabled && !hasDismissedDisclosure
            when {
                showAccessibilityDisclosure -> {
                    PermissionScreen(
                        onAgree = {
                            settingsViewModel.setTrackingMode(
                                if (usageAccessGranted) TrackingMode.HYBRID else TrackingMode.ACCESSIBILITY_ONLY
                            )
                            settingsViewModel.setHasDismissedDisclosure(true)
                            showAccessibilityDisclosure = false
                        },
                        onDeny = {
                            if (preferredMode == null && !accessibilityEnabled) {
                                settingsViewModel.setTrackingMode(TrackingMode.USAGE_STATS)
                            }
                            showAccessibilityDisclosure = false
                        }
                    )
                }
                needsOnboardingGate -> {
                    TrackingModePickerScreen(
                        onSelectTimeTracking = {
                            settingsViewModel.setTrackingMode(TrackingMode.USAGE_STATS)
                            UsageStatsCollector.openUsageAccessSettings(context)
                        },
                        onSelectExactCount = {
                            showAccessibilityDisclosure = true
                        },
                        onSkip = {
                            settingsViewModel.setHasDismissedDisclosure(true)
                        }
                    )
                }
                else -> {
                    val showBottomBar = currentScreen !is Screen.Login && currentScreen !is Screen.Profile
                    Scaffold(
                        bottomBar = {
                            if (showBottomBar) {
                                val friendsState by friendsViewModel.uiState.collectAsState()
                                val pendingCount = friendsState.pendingRequests.size

                                NavigationBar {
                                    NavigationBarItem(
                                        icon = { Icon(Icons.Default.Home, contentDescription = "Dashboard") },
                                        label = { Text("Home", maxLines = 1) },
                                        selected = currentScreen is Screen.Dashboard,
                                        onClick = { currentScreen = Screen.Dashboard }
                                    )
                                    NavigationBarItem(
                                        icon = { Icon(Icons.Default.DateRange, contentDescription = "Stats") },
                                        label = { Text("Stats", maxLines = 1) },
                                        selected = currentScreen is Screen.WeeklyUsage,
                                        onClick = { currentScreen = Screen.WeeklyUsage }
                                    )
                                    NavigationBarItem(
                                        icon = {
                                            BadgedBox(
                                                badge = {
                                                    if (pendingCount > 0) Badge { Text("$pendingCount") }
                                                }
                                            ) {
                                                Icon(Icons.Default.Person, contentDescription = "Friends")
                                            }
                                        },
                                        label = { Text("Friends", maxLines = 1) },
                                        selected = currentScreen is Screen.Friends,
                                        onClick = {
                                            friendsViewModel.loadFriends()
                                            currentScreen = Screen.Friends()
                                        }
                                    )
                                    NavigationBarItem(
                                        icon = { Icon(Icons.Default.Star, contentDescription = "Leaderboard") },
                                        label = { Text("Ranks", maxLines = 1) },
                                        selected = currentScreen is Screen.Leaderboard,
                                        onClick = {
                                            if (currentScreen !is Screen.Leaderboard) {
                                                leaderboardViewModel.refresh()
                                                currentScreen = Screen.Leaderboard
                                            }
                                        }
                                    )
                                    NavigationBarItem(
                                        icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                                        label = { Text("Settings", maxLines = 1) },
                                        selected = currentScreen is Screen.Settings,
                                        onClick = { currentScreen = Screen.Settings }
                                    )
                                }
                            }
                        }
                    ) { paddingValues ->
                        Box(modifier = Modifier.padding(paddingValues)) {
                            AnimatedContent(
                                targetState = currentScreen,
                                transitionSpec = {
                                    fadeIn(animationSpec = tween(300)) togetherWith fadeOut(animationSpec = tween(300))
                                },
                                label = "screen_transition"
                            ) { targetScreen ->
                                when (targetScreen) {
                                    is Screen.Dashboard -> {
                                        DashboardScreen(
                                            viewModel = dashboardViewModel,
                                            onOpenSettings = { currentScreen = Screen.Settings },
                                            onEnableAccessibility = { showAccessibilityDisclosure = true },
                                            onOpenUsageAccess = { UsageStatsCollector.openUsageAccessSettings(context) },
                                        )
                                    }
                                    is Screen.WeeklyUsage -> {
                                        WeeklyUsageScreen(
                                            viewModel = weeklyUsageViewModel,
                                            onNavigateBack = { currentScreen = Screen.Dashboard }
                                        )
                                    }
                                    is Screen.Settings -> {
                                        SettingsScreen(
                                            viewModel = settingsViewModel,
                                            onNavigateBack = { currentScreen = Screen.Dashboard },
                                            onNavigateToProfile = { currentScreen = Screen.Profile },
                                            onNavigateToLogin = {
                                                previousScreen = Screen.Settings
                                                currentScreen = Screen.Login
                                            },
                                            onRequestAccessibilityDisclosure = {
                                                showAccessibilityDisclosure = true
                                            },
                                        )
                                    }
                                    is Screen.Profile -> {
                                        ProfileScreen(
                                            viewModel = settingsViewModel,
                                            onNavigateBack = { currentScreen = Screen.Settings },
                                            onLogout = {
                                                friendsViewModel.resetForLogout()
                                                previousScreen = Screen.Dashboard
                                                currentScreen = Screen.Dashboard
                                            }
                                        )
                                    }
                                    is Screen.Login -> {
                                        LoginScreen(
                                            viewModel = loginViewModel,
                                            onNavigateBack = { currentScreen = previousScreen },
                                            onLoginSuccess = {
                                                friendsViewModel.loadFriends()
                                                leaderboardViewModel.refresh()
                                                currentScreen = previousScreen
                                            }
                                        )
                                    }
                                    is Screen.Friends -> {
                                        FriendsScreen(
                                            viewModel = friendsViewModel,
                                            initialCode = targetScreen.initialCode,
                                            onNavigateBack = { currentScreen = Screen.Dashboard },
                                        )
                                    }
                                    is Screen.Leaderboard -> {
                                        LeaderboardScreen(
                                            viewModel = leaderboardViewModel,
                                            onNavigateBack = { currentScreen = Screen.Dashboard },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AuthChoiceScreen(onContinueOffline: () -> Unit, onLogIn: () -> Unit) {
    Surface(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
                            MaterialTheme.colorScheme.background
                        )
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Image(
                    painter = painterResource(id = R.mipmap.ic_launcher_foreground),
                    contentDescription = "App Logo",
                    modifier = Modifier.size(100.dp)
                )

                Spacer(modifier = Modifier.height(32.dp))

                Text(
                    text = "Brainrot Tracker",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Black
                )

                Text(
                    text = "Stop swiping. Start living.",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp, bottom = 48.dp)
                )

                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    AuthFeatureRow("Track Instagram, TikTok, and YouTube")
                    AuthFeatureRow("Compete with friends on the leaderboard")
                    AuthFeatureRow("Build better habits with strict limits")
                }

                Spacer(modifier = Modifier.height(48.dp))

                Button(
                    onClick = onLogIn,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text("Log In & Sync Data", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedButton(
                    onClick = onContinueOffline,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text("Use Locally (No Login)", fontSize = 16.sp)
                }
            }
        }
    }
}

@Composable
private fun AuthFeatureRow(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Default.Check,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
