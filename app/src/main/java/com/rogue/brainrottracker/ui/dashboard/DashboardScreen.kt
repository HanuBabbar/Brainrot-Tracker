package com.rogue.brainrottracker.ui.dashboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.EaseInOutCubic
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rogue.brainrottracker.R
import com.rogue.brainrottracker.data.local.UsageEntity
import com.rogue.brainrottracker.data.preferences.TrackingMode
import com.rogue.brainrottracker.util.DateUtils

// ── Platform metadata ──────────────────────────────────────────────────────────

private data class PlatformMeta(
    val key: String,
    val label: String,
    val iconResId: Int,
    val color: Color
)

@Composable
private fun platforms(): List<PlatformMeta> {
    return listOf(
        PlatformMeta("Instagram", "Instagram", R.drawable.ic_instagram, InstagramColor),
        PlatformMeta("YouTube",   "YouTube",   R.drawable.ic_youtube,   YouTubeColor),
        PlatformMeta("TikTok",    "TikTok",    R.drawable.ic_tiktok,    TikTokColor),
    )
}

// ── Screen ────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    onMenuClick: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onEnableAccessibility: () -> Unit = {},
    onOpenUsageAccess: () -> Unit = {},
) {
    val todayRows             by viewModel.todayUsageRows.collectAsState()
    val yesterdayRows         by viewModel.yesterdayUsageRows.collectAsState()
    val dailyLimit            by viewModel.dailyLimit.collectAsState()
    val dailyTimeLimitMinutes by viewModel.dailyTimeLimitMinutes.collectAsState()
    val isPerfectWeek         by viewModel.isPerfectWeek.collectAsState()
    val preferredMode         by viewModel.preferredMode.collectAsState()
    val effectiveMode         by viewModel.effectiveMode.collectAsState()
    val usageAccessGranted    by viewModel.usageAccessGranted.collectAsState()
    val accessibilityEnabled  by viewModel.accessibilityEnabled.collectAsState()
    val activeSessionMinutes  by viewModel.activeSessionMinutes.collectAsState()

    var isVisible by remember { mutableStateOf(false) }
    var setupBannerDismissed by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        isVisible = true
    }

    val isTimePrimary = effectiveMode == TrackingMode.USAGE_STATS
    val totalTodaySwipes = todayRows.values.sumOf { it.count }
    val totalTodayDurationMs = todayRows.values.sumOf { it.durationMs }
    val totalTodayMinutes = (totalTodayDurationMs / 60_000L).toInt()
    val isPausedHybrid = preferredMode == TrackingMode.HYBRID && !accessibilityEnabled && usageAccessGranted
    val noPermissions = !usageAccessGranted && !accessibilityEnabled

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text("Brainrot Tracker", fontWeight = FontWeight.Black) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // ── Compact tracking mode pill ─────────────────────────────
            TrackingModeStatusPill(
                effectiveMode = effectiveMode,
                accessibilityEnabled = accessibilityEnabled,
                isPausedHybrid = isPausedHybrid,
                noPermissions = noPermissions,
                onClick = onOpenSettings,
            )

            // ── Dismissible setup banner when neither permission is on ─
            if (noPermissions && !setupBannerDismissed) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Tracking isn't active yet",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        Text(
                            text = "Enable Usage Access for UPI-safe time tracking, or turn on Accessibility in Settings for exact swipe counts.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { setupBannerDismissed = true }) {
                                Text("Dismiss")
                            }
                            Button(onClick = onOpenUsageAccess) {
                                Text("Enable Usage Access")
                            }
                        }
                    }
                }
            }

            // ── Paused Accessibility banner (hybrid degraded cleanly) ──
            if (isPausedHybrid) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PauseCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = "Accessibility paused — showing app time",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                        TextButton(onClick = onEnableAccessibility) {
                            Text("Re-enable", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // ── Hero ring ──────────────────────────────────────────────
            AnimatedVisibility(
                visible = isVisible,
                enter = fadeIn(tween(500))
            ) {
                DailyProgressHero(
                    isTimePrimary = isTimePrimary,
                    totalSwipes = totalTodaySwipes,
                    swipeLimit = dailyLimit,
                    totalDurationMs = totalTodayDurationMs,
                    timeLimitMinutes = dailyTimeLimitMinutes,
                    activeSessionMinutes = activeSessionMinutes,
                )
            }

            if (isPerfectWeek) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            "🔥 7-Day Perfect Streak!",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }

            // ── Platform cards ─────────────────────────────────────────
            AnimatedVisibility(
                visible = isVisible,
                enter = fadeIn(tween(500, delayMillis = 100))
            ) {
                Text(
                    text = "Today's Breakdown",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            val platformList = platforms()
            val sortedPlatforms = platformList.sortedByDescending { meta ->
                val row = todayRows[meta.key]
                if (isTimePrimary) (row?.durationMs ?: 0L) else (row?.count?.toLong() ?: 0L)
            }

            if (sortedPlatforms.isNotEmpty()) {
                val heroPlatform = sortedPlatforms.first()
                val remainingPlatforms = sortedPlatforms.drop(1)

                AnimatedVisibility(
                    visible = isVisible,
                    enter = slideInVertically(initialOffsetY = { 50 }, animationSpec = tween(500, delayMillis = 200)) + fadeIn(tween(500, delayMillis = 200))
                ) {
                    PlatformCard(
                        meta = heroPlatform,
                        todayRow = todayRows[heroPlatform.key],
                        yesterdayRow = yesterdayRows[heroPlatform.key],
                        isTimePrimary = isTimePrimary,
                        swipeLimit = dailyLimit,
                        timeLimitMinutes = dailyTimeLimitMinutes,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (remainingPlatforms.isNotEmpty()) {
                    AnimatedVisibility(
                        visible = isVisible,
                        enter = slideInVertically(initialOffsetY = { 50 }, animationSpec = tween(500, delayMillis = 300)) + fadeIn(tween(500, delayMillis = 300))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            remainingPlatforms.forEach { meta ->
                                PlatformCard(
                                    meta = meta,
                                    todayRow = todayRows[meta.key],
                                    yesterdayRow = yesterdayRows[meta.key],
                                    isTimePrimary = isTimePrimary,
                                    swipeLimit = dailyLimit,
                                    timeLimitMinutes = dailyTimeLimitMinutes,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // ── Contextual message ─────────────────────────────────────
            AnimatedVisibility(
                visible = isVisible,
                enter = slideInVertically(initialOffsetY = { 50 }, animationSpec = tween(500, delayMillis = 400)) + fadeIn(tween(500, delayMillis = 400))
            ) {
                ContextualMessage(
                    isTimePrimary = isTimePrimary,
                    totalSwipes = totalTodaySwipes,
                    swipeLimit = dailyLimit,
                    totalMinutes = totalTodayMinutes,
                    timeLimitMinutes = dailyTimeLimitMinutes,
                )
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun TrackingModeStatusPill(
    effectiveMode: TrackingMode,
    accessibilityEnabled: Boolean,
    isPausedHybrid: Boolean,
    noPermissions: Boolean,
    onClick: () -> Unit,
) {
    val (label, icon, containerColor, contentColor) = when {
        noPermissions -> Quad(
            "Tracking Off · Tap to set up",
            Icons.Default.Warning,
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
        )
        effectiveMode == TrackingMode.USAGE_STATS && accessibilityEnabled -> Quad(
            "Accessibility ON · Tap for UPI",
            Icons.Default.Warning,
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
        )
        isPausedHybrid && !accessibilityEnabled -> Quad(
            "Time Tracking · UPI-safe (paused)",
            Icons.Default.Timer,
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
        )
        effectiveMode == TrackingMode.USAGE_STATS && !accessibilityEnabled -> Quad(
            "Time Tracking · UPI-safe",
            Icons.Default.Timer,
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
        )
        effectiveMode == TrackingMode.HYBRID -> Quad(
            "Exact Count · Hybrid",
            Icons.Default.Security,
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
        )
        else -> Quad(
            "Exact Count · Accessibility",
            Icons.Default.Security,
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = containerColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = contentColor
            )
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

// ── Hero: animated circular progress ring ─────────────────────────────────────

@Composable
private fun DailyProgressHero(
    isTimePrimary: Boolean,
    totalSwipes: Int,
    swipeLimit: Int,
    totalDurationMs: Long,
    timeLimitMinutes: Int,
    activeSessionMinutes: Int?,
) {
    val totalMinutes = (totalDurationMs / 60_000L).toInt()
    val rawFraction = if (isTimePrimary) {
        if (timeLimitMinutes > 0) totalMinutes.toFloat() / timeLimitMinutes.toFloat() else 0f
    } else {
        if (swipeLimit > 0) totalSwipes.toFloat() / swipeLimit.toFloat() else 0f
    }
    val baseFraction = rawFraction.coerceIn(0f, 1f)
    val overFraction = (rawFraction - 1f).coerceIn(0f, 1f)
    val isIdle = if (isTimePrimary) totalDurationMs < 60_000L else totalSwipes == 0

    val animatedBaseFraction by animateFloatAsState(
        targetValue = baseFraction,
        animationSpec = tween(durationMillis = 1200, easing = EaseOutCubic),
        label = "base_ring"
    )
    val animatedOverFraction by animateFloatAsState(
        targetValue = overFraction,
        animationSpec = tween(durationMillis = 1200, easing = EaseOutCubic),
        label = "over_ring"
    )
    val animatedSwipes by animateIntAsState(
        targetValue = totalSwipes,
        animationSpec = tween(durationMillis = 900),
        label = "count"
    )

    val pulseScale = if (isIdle) {
        val pulseAnim = rememberInfiniteTransition(label = "idle_pulse")
        val animated by pulseAnim.animateFloat(
            initialValue = 1f,
            targetValue = 1.05f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1400, easing = EaseInOutCubic),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulse_scale"
        )
        animated
    } else {
        1f
    }

    val ringColor1 = MaterialTheme.colorScheme.primary
    val ringColor2 = MaterialTheme.colorScheme.tertiary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val errorColor = MaterialTheme.colorScheme.error

    val statusText = when {
        rawFraction == 0f  -> "You're clean today!"
        rawFraction < 0.4f -> "Looking good"
        rawFraction < 0.7f -> "Getting there"
        rawFraction < 1f   -> "Almost at limit"
        else               -> "Limit reached"
    }

    val primaryText = when {
        isIdle && isTimePrimary -> "0m"
        isIdle                  -> "🌿"
        isTimePrimary           -> DateUtils.formatDuration(totalDurationMs)
        else                    -> "$animatedSwipes"
    }

    val secondaryText = when {
        isTimePrimary -> "of ${DateUtils.formatDuration(timeLimitMinutes.toLong() * 60_000L)} today"
        isIdle        -> "Ready to track"
        else          -> "of $swipeLimit swipes"
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(
                modifier = Modifier
                    .size(180.dp)
                    .graphicsLayer { scaleX = pulseScale; scaleY = pulseScale }
            ) {
                val strokeWidth = 18.dp.toPx()
                val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)

                drawArc(
                    color = trackColor,
                    startAngle = 135f,
                    sweepAngle = 270f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(strokeWidth, cap = StrokeCap.Round)
                )

                if (animatedBaseFraction > 0f) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            listOf(ringColor1, ringColor2, ringColor1),
                            center = Offset(size.width / 2f, size.height / 2f)
                        ),
                        startAngle = 135f,
                        sweepAngle = 270f * animatedBaseFraction,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(strokeWidth, cap = StrokeCap.Round)
                    )
                }

                if (animatedOverFraction > 0f) {
                    drawArc(
                        color = errorColor,
                        startAngle = 135f,
                        sweepAngle = 270f * animatedOverFraction,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(strokeWidth, cap = StrokeCap.Round)
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = primaryText,
                    style = if (primaryText.length > 4) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                )
                Text(
                    text = secondaryText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = if (rawFraction >= 1f) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
            ) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (rawFraction >= 1f) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            if (activeSessionMinutes != null && activeSessionMinutes > 0) {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Text(
                        text = "Active ${activeSessionMinutes}m",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Cross-metric hint when both time and swipes are tracked today
        if (!isTimePrimary && totalDurationMs >= 60_000L) {
            Text(
                text = "${DateUtils.formatDuration(totalDurationMs)} foreground time today",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else if (isTimePrimary && totalSwipes > 0) {
            Text(
                text = "$totalSwipes swipes also recorded today",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// ── Individual platform card ──────────────────────────────────────────────────

@Composable
private fun PlatformCard(
    meta: PlatformMeta,
    todayRow: UsageEntity?,
    yesterdayRow: UsageEntity?,
    isTimePrimary: Boolean,
    swipeLimit: Int,
    timeLimitMinutes: Int,
    modifier: Modifier = Modifier
) {
    val todaySwipes = todayRow?.count ?: 0
    val yesterdaySwipes = yesterdayRow?.count ?: 0
    val todayDurationMs = todayRow?.durationMs ?: 0L
    val yesterdayDurationMs = yesterdayRow?.durationMs ?: 0L
    val todayMinutes = (todayDurationMs / 60_000L).toInt()
    val yesterdayMinutes = (yesterdayDurationMs / 60_000L).toInt()

    val showTime = isTimePrimary || (todaySwipes == 0 && todayDurationMs > 0L)
    val rawFraction = if (showTime) {
        if (timeLimitMinutes > 0) todayMinutes.toFloat() / timeLimitMinutes.toFloat() else 0f
    } else {
        if (swipeLimit > 0) todaySwipes.toFloat() / swipeLimit.toFloat() else 0f
    }
    val baseFraction = rawFraction.coerceIn(0f, 1f)
    val overFraction = (rawFraction - 1f).coerceIn(0f, 1f)

    val animBaseProg by animateFloatAsState(baseFraction, tween(900), label = "bar_${meta.key}")
    val animOverProg by animateFloatAsState(overFraction, tween(900), label = "over_${meta.key}")
    val animCount by animateIntAsState(todaySwipes, tween(700), label = "count_${meta.key}")

    val delta = if (showTime) todayMinutes - yesterdayMinutes else todaySwipes - yesterdaySwipes
    val deltaText = if (showTime) {
        when {
            delta > 0 -> "+${delta}m vs yday"
            delta < 0 -> "${delta}m vs yday"
            else      -> "same as yday"
        }
    } else {
        when {
            delta > 0 -> "+$delta vs yday"
            delta < 0 -> "$delta vs yday"
            else      -> "same as yday"
        }
    }
    val deltaColor = when {
        delta > 0 -> MaterialTheme.colorScheme.error
        delta < 0 -> MaterialTheme.colorScheme.primary
        else      -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val isMixed = todaySwipes > 0 && todayDurationMs >= 60_000L

    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraLarge,
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    painter = painterResource(id = meta.iconResId),
                    contentDescription = meta.label,
                    modifier = Modifier.size(16.dp),
                    tint = meta.color
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = meta.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }

            Text(
                text = if (showTime) DateUtils.formatDuration(todayDurationMs) else "$animCount",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
                color = meta.color,
                maxLines = 1,
            )

            if (isMixed) {
                Text(
                    text = "$todaySwipes swipes \u00B7 ${DateUtils.formatDuration(todayDurationMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier.fillMaxWidth().height(4.dp)
                ) {
                    LinearProgressIndicator(
                        progress = { animBaseProg },
                        modifier = Modifier.fillMaxSize(),
                        color = meta.color,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        gapSize = 0.dp,
                        drawStopIndicator = {},
                    )
                    if (animOverProg > 0f) {
                        LinearProgressIndicator(
                            progress = { animOverProg },
                            modifier = Modifier.fillMaxSize(),
                            color = MaterialTheme.colorScheme.error,
                            trackColor = Color.Transparent,
                            gapSize = 0.dp,
                            drawStopIndicator = {},
                        )
                    }
                }
                val percentString = if (rawFraction > 1f) {
                    "${(rawFraction * 100).toInt()}% (+${((rawFraction - 1f) * 100).toInt()}%)"
                } else {
                    "${(baseFraction * 100).toInt()}% of limit"
                }
                Text(
                    text = percentString,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (rawFraction > 1f) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Text(
                text = deltaText,
                style = MaterialTheme.typography.labelSmall,
                color = deltaColor,
                textAlign = TextAlign.Center
            )
        }
    }
}

// ── Contextual message ────────────────────────────────────────────────────────

@Composable
private fun ContextualMessage(
    isTimePrimary: Boolean,
    totalSwipes: Int,
    swipeLimit: Int,
    totalMinutes: Int,
    timeLimitMinutes: Int,
) {
    val total = if (isTimePrimary) totalMinutes else totalSwipes
    val limit = if (isTimePrimary) timeLimitMinutes else swipeLimit
    val unit = if (isTimePrimary) "min" else "swipes"
    val fraction = if (limit > 0) total.toFloat() / limit.toFloat() else 0f

    val message = when {
        total == 0      -> "No tracked activity yet today. Enjoy the quiet!"
        fraction < 0.25 -> "Only $total $unit so far. You're doing great."
        fraction < 0.5  -> "$total $unit. Still in the safe zone, stay mindful."
        fraction < 0.75 -> "Halfway through your limit ($limit $unit). Good time for a break."
        fraction < 1f   -> "Almost at your $limit $unit limit. Time to put the phone down."
        else            -> "Limit reached ($total $unit). Tomorrow is a new day."
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(16.dp)
        )
    }
}
