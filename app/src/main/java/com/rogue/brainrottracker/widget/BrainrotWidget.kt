package com.rogue.brainrottracker.widget

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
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
import com.rogue.brainrottracker.util.DateUtils
import com.rogue.brainrottracker.util.NotificationHelper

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

class BrainrotWidget : GlanceAppWidget() {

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
            val effectiveMode = UserSettings.resolveEffectiveMode(
                preferred = preferredMode,
                usageAccessGranted = usageAccessGranted,
                accessibilityEnabled = accessibilityEnabled,
                hasLegacyState = (count ?: 0) > 0
            )
            val showSwipes = effectiveMode != TrackingMode.USAGE_STATS && accessibilityEnabled

            GlanceTheme {
                if (showSwipes) {
                    WidgetContent(
                        launchIntent = launchIntent,
                        valueText = (count ?: 0).toString(),
                        unitLabel = "Swipes",
                    )
                } else {
                    WidgetContent(
                        launchIntent = launchIntent,
                        valueText = DateUtils.formatDuration(durationMs ?: 0L),
                        unitLabel = "Today",
                    )
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun WidgetContent(
        launchIntent: Intent,
        valueText: String,
        unitLabel: String,
    ) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(WidgetBackground)
                .clickable(actionStartActivity(launchIntent))
                .padding(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Brainrot",
                style = TextStyle(
                    color = WidgetTextColor,
                    fontSize = 10.sp
                )
            )
            Spacer(modifier = GlanceModifier.height(2.dp))
            Text(
                text = valueText,
                style = TextStyle(
                    color = WidgetPrimaryColor,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
            )
            Text(
                text = unitLabel,
                style = TextStyle(
                    color = WidgetTextColor,
                    fontSize = 9.sp
                )
            )
        }
    }
}

class BrainrotWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BrainrotWidget()
}
