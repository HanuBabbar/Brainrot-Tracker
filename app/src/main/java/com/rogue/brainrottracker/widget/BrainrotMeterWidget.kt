package com.rogue.brainrottracker.widget

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.Button
import androidx.glance.ButtonDefaults
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.rogue.brainrottracker.MainActivity
import com.rogue.brainrottracker.data.local.AppDatabase
import com.rogue.brainrottracker.data.preferences.TrackingMode
import com.rogue.brainrottracker.data.preferences.UserSettings
import com.rogue.brainrottracker.data.repository.UsageRepository
import com.rogue.brainrottracker.service.BrainrotTrackerService
import com.rogue.brainrottracker.service.UsageStatsCollector
import com.rogue.brainrottracker.service.UsageStatsWorker
import com.rogue.brainrottracker.util.DateUtils
import com.rogue.brainrottracker.util.NotificationHelper
import kotlinx.coroutines.flow.first

private val WidgetBackground = ColorProvider(
    day = Color(0xFFFBFDF9),
    night = Color(0xFF191C1A)
)
private val WidgetTextColor = ColorProvider(
    day = Color(0xFF191C1A),
    night = Color(0xFFE1E3DF)
)
private val WidgetPrimaryColor = ColorProvider(
    day = Color(0xFF006C4C),
    night = Color(0xFF6CDBAC)
)
private val WidgetTrackColor = ColorProvider(
    day = Color(0xFFDBE5DD),
    night = Color(0xFF404943)
)

class BrainrotMeterWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appContext = context.applicationContext
        val database = AppDatabase.getDatabase(appContext)
        val userSettings = UserSettings(appContext)
        val notificationHelper = NotificationHelper(appContext)
        val repository = UsageRepository(database.usageDao(), userSettings, notificationHelper, database.sessionDao())
        val launchIntent = Intent().setComponent(ComponentName(appContext, MainActivity::class.java))
        val usageAccessGranted = UsageStatsCollector.hasUsageAccess(appContext)
        val accessibilityEnabled = BrainrotTrackerService.isServiceEnabled(appContext)

        provideContent {
            val preferredMode by userSettings.trackingMode.collectAsState(initial = null)
            val count by repository.getTodayTotal().collectAsState(initial = 0)
            val durationMs by repository.getTodayTotalDurationMs().collectAsState(initial = 0L)
            val swipeLimit by userSettings.dailyLimit.collectAsState(initial = UserSettings.DEFAULT_DAILY_SWIPE_LIMIT)
            val timeLimitMinutes by userSettings.dailyTimeLimitMinutes.collectAsState(initial = UserSettings.DEFAULT_DAILY_TIME_LIMIT_MINUTES)
            val strictMode by userSettings.strictModeEnabled.collectAsState(initial = false)

            val effectiveMode = UserSettings.resolveEffectiveMode(
                preferred = preferredMode,
                usageAccessGranted = usageAccessGranted,
                accessibilityEnabled = accessibilityEnabled,
                hasLegacyState = (count ?: 0) > 0
            )
            val showSwipes = effectiveMode != TrackingMode.USAGE_STATS && accessibilityEnabled

            GlanceTheme {
                if (showSwipes) {
                    val safeCount = count ?: 0
                    val progress = if (swipeLimit > 0) (safeCount.toFloat() / swipeLimit).coerceIn(0f, 1f) else 0f
                    WidgetContent(
                        launchIntent = launchIntent,
                        title = "Daily Limit",
                        valueLabel = "$safeCount / $swipeLimit",
                        progress = progress,
                        buttonText = if (strictMode) "Strict: ON" else "Strict: OFF",
                        buttonHighlighted = strictMode,
                        onButtonClick = actionRunCallback<ToggleStrictModeAction>(),
                    )
                } else {
                    val safeDurationMs = durationMs ?: 0L
                    val limitMs = timeLimitMinutes * 60_000L
                    val progress = if (limitMs > 0) (safeDurationMs.toFloat() / limitMs).coerceIn(0f, 1f) else 0f
                    WidgetContent(
                        launchIntent = launchIntent,
                        title = "Daily Time",
                        valueLabel = "${DateUtils.formatDuration(safeDurationMs)} / ${timeLimitMinutes}m",
                        progress = progress,
                        buttonText = "UPI-safe · Refresh",
                        buttonHighlighted = false,
                        onButtonClick = actionRunCallback<RefreshUsageStatsAction>(),
                    )
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun WidgetContent(
        launchIntent: Intent,
        title: String,
        valueLabel: String,
        progress: Float,
        buttonText: String,
        buttonHighlighted: Boolean,
        onButtonClick: androidx.glance.action.Action,
    ) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(WidgetBackground)
                .clickable(actionStartActivity(launchIntent))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = TextStyle(color = WidgetTextColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                )
                Spacer(modifier = GlanceModifier.defaultWeight())
                Text(
                    text = valueLabel,
                    style = TextStyle(color = WidgetTextColor, fontSize = 12.sp)
                )
            }
            Spacer(modifier = GlanceModifier.height(8.dp))
            LinearProgressIndicator(
                progress = progress,
                modifier = GlanceModifier.fillMaxWidth(),
                color = WidgetPrimaryColor,
                backgroundColor = WidgetTrackColor
            )
            Spacer(modifier = GlanceModifier.height(10.dp))
            Button(
                text = buttonText,
                onClick = onButtonClick,
                colors = ButtonDefaults.buttonColors(
                    backgroundColor = if (buttonHighlighted) WidgetPrimaryColor else WidgetTrackColor,
                    contentColor = if (buttonHighlighted) ColorProvider(Color.White, Color.Black) else WidgetTextColor
                ),
                modifier = GlanceModifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }
    }
}

class ToggleStrictModeAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val userSettings = UserSettings(context.applicationContext)
        val currentState = userSettings.strictModeEnabled.first()
        userSettings.setStrictModeEnabled(!currentState)
        BrainrotMeterWidget().update(context, glanceId)
    }
}

class RefreshUsageStatsAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        UsageStatsWorker.enqueueImmediate(context.applicationContext)
    }
}

class BrainrotMeterWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BrainrotMeterWidget()
}
