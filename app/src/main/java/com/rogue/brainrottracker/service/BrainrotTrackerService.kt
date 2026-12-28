package com.rogue.brainrottracker.service

import android.accessibilityservice.AccessibilityService
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.rogue.brainrottracker.data.local.AppDatabase
import com.rogue.brainrottracker.data.preferences.UserSettings
import com.rogue.brainrottracker.data.repository.UsageRepository
import com.rogue.brainrottracker.service.engines.PlatformRegistry
import com.rogue.brainrottracker.service.engines.TrackedPlatform
import com.rogue.brainrottracker.ui.intervention.BreatheActivity
import com.rogue.brainrottracker.util.NotificationHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

class BrainrotTrackerService : AccessibilityService() {

    private var serviceScope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private lateinit var repository: UsageRepository
    private lateinit var userSettings: UserSettings
    private lateinit var notificationHelper: NotificationHelper
    private val screenFilter by lazy { ScreenFilterOverlay(this) }
    private var overlayHideJob: Job? = null
    private var receiverRegistered = false
    private val swipeMutex = Mutex()
    private var reelsSinceBreathe = 0
    @Volatile
    private var lastCooldownKickMs = 0L

    private val lastTreeCheckTimeByPackage = ConcurrentHashMap<String, Long>()

    @Volatile
    private var currentIntervalMs = 750L // Default Medium

    private lateinit var platforms: Map<String, TrackedPlatform>

    private fun scheduleOverlayAutoHide() {
        overlayHideJob?.cancel()
        overlayHideJob = serviceScope.launch {
            delay(5_000)
            screenFilter.hide()
        }
    }

    private fun cancelOverlayAndHide() {
        overlayHideJob?.cancel()
        overlayHideJob = null
        screenFilter.hide()
    }

    private val actionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_DISABLE_SERVICE -> {
                    Log.d(TAG, "Received disable intent. Disabling self.")
                    cancelOverlayAndHide()
                    notificationHelper.showAppDisabledNotification()
                    disableSelf()
                }
                ACTION_NOTIFICATION_DISMISSED -> {
                    Log.d(TAG, "Persistent notification dismissed.")
                }
                Intent.ACTION_DATE_CHANGED,
                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED -> {
                    Log.d(TAG, "Time changed. Refreshing UsageStats and widgets.")
                    UsageStatsWorker.enqueueImmediate(applicationContext)
                    serviceScope.launch {
                        try {
                            repository.updateWidgets()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.e(TAG, "Widget refresh after time change failed", e)
                        }
                    }
                }
            }
        }
    }

    companion object {
        private const val TAG = "BrainrotTracker"
        private const val COOLDOWN_KICK_THROTTLE_MS = 1_500L
        const val ACTION_DISABLE_SERVICE = "com.rogue.brainrottracker.ACTION_DISABLE_SERVICE"
        const val ACTION_NOTIFICATION_DISMISSED = "com.rogue.brainrottracker.ACTION_NOTIFICATION_DISMISSED"

        fun isServiceEnabled(context: Context): Boolean {
            val expectedComponent = ComponentName(context, BrainrotTrackerService::class.java)
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            return enabledServices
                .split(':')
                .mapNotNull { ComponentName.unflattenFromString(it.trim()) }
                .any { it == expectedComponent }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        val packageName = event.packageName?.toString() ?: return
        val platform = platforms[packageName] ?: return
        val now = System.currentTimeMillis()

        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                serviceScope.launch {
                    val cooldownUntil = userSettings.cooldownUntil.first()
                    val nowMs = System.currentTimeMillis()
                    if (nowMs < cooldownUntil) {
                        if (nowMs - lastCooldownKickMs >= COOLDOWN_KICK_THROTTLE_MS) {
                            lastCooldownKickMs = nowMs
                            val remainingMin = ((cooldownUntil - nowMs) / 60_000L).toInt() + 1
                            launch(Dispatchers.Main) {
                                Toast.makeText(
                                    applicationContext,
                                    "Cooldown active — ${remainingMin}m left",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                            performGlobalAction(GLOBAL_ACTION_HOME)
                        }
                        return@launch
                    }
                    platform.engine.onWindowFocused()
                }
            }

            AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                val root = rootInActiveWindow ?: return
                try {
                    platform.engine.detectSwipe(root) { saveSwipe(platform.displayName) }
                } catch (e: Exception) {
                    Log.e(TAG, "Error detecting scroll swipe for ${platform.displayName}", e)
                } finally {
                    @Suppress("DEPRECATION")
                    root.recycle()
                }
            }

            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                val lastCheck = lastTreeCheckTimeByPackage[packageName] ?: 0L
                if (now - lastCheck < currentIntervalMs) return
                lastTreeCheckTimeByPackage[packageName] = now

                val root = rootInActiveWindow ?: return
                try {
                    platform.engine.detectSwipe(root) { saveSwipe(platform.displayName) }
                } catch (e: Exception) {
                    Log.e(TAG, "Error detecting content swipe for ${platform.displayName}", e)
                } finally {
                    @Suppress("DEPRECATION")
                    root.recycle()
                }
            }
        }
    }

    private fun saveSwipe(platformDisplayName: String) {
        serviceScope.launch {
            swipeMutex.withLock {
                val result = repository.incrementUsage(platformDisplayName)

                // Coexistence: when Usage Access is granted, UsageStatsCollector is the single
                // source of truth for sessions. Fall back to swipe-gap sessions otherwise.
                if (!UsageStatsCollector.hasUsageAccess(applicationContext)) {
                    repository.trackSwipeForSession(platformDisplayName)
                }

                // Strict-mode limit hit — kick home immediately without flashing overlay/breathe screen.
                if (result.shouldBlock) {
                    cancelOverlayAndHide()
                    val cooldownMinutes = userSettings.cooldownDurationMinutes.first()
                    userSettings.setCooldownUntil(System.currentTimeMillis() + cooldownMinutes * 60_000L)
                    lastCooldownKickMs = System.currentTimeMillis()
                    launch(Dispatchers.Main) {
                        Toast.makeText(
                            applicationContext,
                            "Strict Mode: Daily Limit Exceeded! Cooldown for ${cooldownMinutes}m.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    performGlobalAction(GLOBAL_ACTION_HOME)
                    return@withLock
                }

                // Progressive dim scrim — ramps with today's fraction of the daily swipe limit.
                if (userSettings.grayscaleRampEnabled.first()) {
                    val fraction = if (result.dailyLimit > 0) result.totalCountToday.toFloat() / result.dailyLimit else 0f
                    screenFilter.updateIntensity(fraction)
                    screenFilter.show()
                    scheduleOverlayAutoHide()
                } else {
                    cancelOverlayAndHide()
                }

                // Breathe screen every N reels.
                if (userSettings.breatheScreenEnabled.first()) {
                    reelsSinceBreathe++
                    val interval = userSettings.breatheIntervalReels.first().coerceAtLeast(1)
                    if (reelsSinceBreathe >= interval) {
                        reelsSinceBreathe = 0
                        startActivity(
                            Intent(this@BrainrotTrackerService, BreatheActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onInterrupt() {
        cancelOverlayAndHide()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        cancelOverlayAndHide()
        serviceScope.cancel()
        return super.onUnbind(intent)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()

        if (serviceScope.coroutineContext[Job]?.isActive != true) {
            serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        }

        if (!receiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(ACTION_DISABLE_SERVICE)
                addAction(ACTION_NOTIFICATION_DISMISSED)
                addAction(Intent.ACTION_DATE_CHANGED)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            }
            ContextCompat.registerReceiver(this, actionReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiverRegistered = true
        }

        val appContext = applicationContext
        val database = AppDatabase.getDatabase(appContext)
        userSettings = UserSettings(appContext)
        notificationHelper = NotificationHelper(appContext)
        repository = UsageRepository(database.usageDao(), userSettings, notificationHelper, database.sessionDao())
        platforms = PlatformRegistry.build(resources)

        // Ensure periodic UsageStats + friend-request polling runs via WorkManager (Doze-friendly).
        UsageStatsWorker.schedulePeriodic(appContext)

        serviceScope.launch {
            launch {
                userSettings.cpuMode.collect { mode ->
                    currentIntervalMs = mode.intervalMs
                    Log.d(TAG, "CPU Mode: ${mode.name} (${mode.intervalMs}ms)")
                }
            }
            launch {
                userSettings.grayscaleRampEnabled.collect { enabled ->
                    if (!enabled) cancelOverlayAndHide()
                }
            }
            launch {
                userSettings.persistentNotificationEnabled.collect { enabled ->
                    val notificationManager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    if (enabled) {
                        val notification = notificationHelper.buildPersistentServiceNotification(
                            ACTION_DISABLE_SERVICE,
                            ACTION_NOTIFICATION_DISMISSED
                        )
                        notificationManager.notify(NotificationHelper.PERSISTENT_NOTIFICATION_ID, notification)
                    } else {
                        notificationManager.cancel(NotificationHelper.PERSISTENT_NOTIFICATION_ID)
                    }
                }
            }
        }

        Log.d(TAG, "Service ready — tracking: ${platforms.values.map { it.displayName }}")
    }

    override fun onDestroy() {
        cancelOverlayAndHide()
        serviceScope.cancel()
        if (receiverRegistered) {
            try {
                unregisterReceiver(actionReceiver)
            } catch (e: IllegalArgumentException) {
                Log.w(TAG, "Receiver already unregistered", e)
            }
            receiverRegistered = false
        }
        val notificationManager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancel(NotificationHelper.PERSISTENT_NOTIFICATION_ID)
        super.onDestroy()
    }
}
