package com.rogue.brainrottracker.ui.dashboard

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberBottom
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberStart
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.marker.rememberDefaultCartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.common.component.rememberTextComponent
import com.patrykandpatrick.vico.compose.common.fill
import com.patrykandpatrick.vico.core.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.core.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.core.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.core.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.core.cartesian.data.columnSeries
import com.patrykandpatrick.vico.core.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.core.cartesian.marker.CartesianMarker
import com.patrykandpatrick.vico.core.cartesian.marker.CartesianMarkerVisibilityListener
import com.patrykandpatrick.vico.core.common.shape.CorneredShape
import com.rogue.brainrottracker.data.local.UsageEntity
import com.rogue.brainrottracker.data.preferences.TrackingMode
import com.rogue.brainrottracker.util.DateUtils
import kotlinx.coroutines.delay
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeeklyUsageScreen(
    viewModel: WeeklyUsageViewModel,
    onNavigateBack: () -> Unit
) {
    val weeklyData by viewModel.weeklyUsage.collectAsState()
    val today by viewModel.currentDate.collectAsState()
    val effectiveMode by viewModel.effectiveMode.collectAsState()
    val hasAnySwipeData by viewModel.hasAnySwipeData.collectAsState()
    val hasMixedSources by viewModel.hasMixedSources.collectAsState()
    val sessionStats by viewModel.todaySessionStats.collectAsState()

    BackHandler(onBack = onNavigateBack)

    val defaultMetric = if (effectiveMode == TrackingMode.USAGE_STATS) UsageChartMetric.TIME else UsageChartMetric.SWIPES
    var selectedMetric by remember(defaultMetric) { mutableStateOf(defaultMetric) }
    val activeMetric = if (selectedMetric == UsageChartMetric.SWIPES && !hasAnySwipeData) {
        UsageChartMetric.TIME
    } else {
        selectedMetric
    }

    val last7Dates = remember(today) {
        val (todayStart, _) = DateUtils.localDayBoundsMs(today)
        (6 downTo 0).map { back ->
            val cal = Calendar.getInstance().apply {
                timeInMillis = todayStart
                add(Calendar.DAY_OF_YEAR, -back)
            }
            DateUtils.formatIsoDate(cal.timeInMillis)
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text("Weekly Usage", fontWeight = FontWeight.Bold) }
            )
        }
    ) { padding ->
        if (weeklyData.isEmpty() && sessionStats.sessionCount == 0) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "No data yet.\nStart tracking to see your stats here.",
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Metric toggle (Time vs Swipes)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = activeMetric == UsageChartMetric.TIME,
                        onClick = { selectedMetric = UsageChartMetric.TIME },
                        label = { Text("Time", maxLines = 1) },
                        modifier = Modifier.weight(1f),
                    )
                    FilterChip(
                        selected = activeMetric == UsageChartMetric.SWIPES,
                        enabled = hasAnySwipeData,
                        onClick = { selectedMetric = UsageChartMetric.SWIPES },
                        label = { Text("Swipes", maxLines = 1) },
                        modifier = Modifier.weight(1f),
                    )
                }

                if (!hasAnySwipeData) {
                    Text(
                        text = "Swipe counts appear when Accessibility Mode is enabled.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                WeeklySummaryRow(
                    data = weeklyData,
                    allDates = last7Dates,
                    metric = activeMetric,
                    sessionStats = sessionStats,
                )

                WeeklyChartCard(
                    data = weeklyData,
                    allDates = last7Dates,
                    metric = activeMetric,
                    hasMixedSources = hasMixedSources,
                )

                PlatformBreakdownCard(
                    data = weeklyData,
                    metric = activeMetric,
                )
            }
        }
    }
}

private fun valueFor(entity: UsageEntity, metric: UsageChartMetric): Long =
    if (metric == UsageChartMetric.TIME) entity.durationMs / 60_000L else entity.count.toLong()

private fun formatMetric(value: Long, metric: UsageChartMetric): String =
    if (metric == UsageChartMetric.TIME) DateUtils.formatDuration(value * 60_000L) else "$value"

// ─── Summary stat chips at the top ───────────────────────────────────────────

@Composable
private fun WeeklySummaryRow(
    data: List<UsageEntity>,
    allDates: List<String>,
    metric: UsageChartMetric,
    sessionStats: SessionStats,
) {
    val byDate = remember(data, allDates, metric) {
        val grouped = data.groupBy { it.date }
        allDates.map { date ->
            date to grouped[date].orEmpty().sumOf { valueFor(it, metric) }
        }
    }

    val weekTotal = byDate.sumOf { it.second }
    val peakDay = byDate.maxByOrNull { it.second }?.takeIf { it.second > 0L }
    val peakDayName = peakDay?.first?.let { dateLabel(it) } ?: "—"
    val peakDayVal = peakDay?.second ?: 0L
    val bestDay = byDate.filter { it.second > 0L }.minByOrNull { it.second }
    val bestDayName = bestDay?.first?.let { dateLabel(it) } ?: "—"
    val bestDayVal = bestDay?.second ?: 0L

    val totalsByPlatform = remember(data, metric) {
        mapOf(
            "Instagram" to data.filter { it.platform == "Instagram" }.sumOf { valueFor(it, metric) },
            "YouTube"   to data.filter { it.platform == "YouTube"   }.sumOf { valueFor(it, metric) },
            "TikTok"    to data.filter { it.platform == "TikTok"    }.sumOf { valueFor(it, metric) },
        )
    }
    val topEntry = totalsByPlatform.maxByOrNull { it.value }?.takeIf { it.value > 0L }
    val topShort = when (topEntry?.key) {
        "Instagram" -> "IG"
        "YouTube"   -> "YT"
        "TikTok"    -> "TT"
        else        -> "—"
    }
    val topName = topEntry?.key ?: "None yet"
    val unitSuffix = if (metric == UsageChartMetric.TIME) "total" else "swipes"

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SummaryChip(
                label = "This week",
                value = formatMetric(weekTotal, metric),
                subtitle = unitSuffix,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.weight(1f)
            )
            SummaryChip(
                label = "Most used",
                value = topShort,
                subtitle = topName,
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SummaryChip(
                label = "Lightest day",
                value = bestDayName,
                subtitle = if (bestDay != null) "${formatMetric(bestDayVal, metric)} ${if (metric == UsageChartMetric.SWIPES) "swipes" else ""}".trim() else "—",
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.weight(1f)
            )
            SummaryChip(
                label = "Peak day",
                value = peakDayName,
                subtitle = if (peakDay != null) "${formatMetric(peakDayVal, metric)} ${if (metric == UsageChartMetric.SWIPES) "swipes" else ""}".trim() else "—",
                containerColor = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.weight(1f)
            )
        }

        // Today's session summary (now surfaced for both Time & Hybrid modes)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SummaryChip(
                label = "Today sessions",
                value = "${sessionStats.sessionCount}",
                subtitle = "opened",
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.weight(1f)
            )
            SummaryChip(
                label = "Avg session",
                value = "${sessionStats.averageMinutes}m",
                subtitle = "duration",
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.weight(1f)
            )
            SummaryChip(
                label = "Longest",
                value = "${sessionStats.longestMinutes}m",
                subtitle = "today",
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SummaryChip(
    label: String,
    value: String,
    subtitle: String,
    containerColor: Color,
    modifier: Modifier = Modifier
) {
    val contentColor = contentColorFor(containerColor)
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = containerColor
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.8f),
                maxLines = 1,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Black,
                color = contentColor,
                maxLines = 1,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.8f),
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}

// ─── Grouped bar chart card ───────────────────────────────────────────────────

@Composable
private fun WeeklyChartCard(
    data: List<UsageEntity>,
    allDates: List<String>,
    metric: UsageChartMetric,
    hasMixedSources: Boolean,
) {
    var selectedInfo by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(selectedInfo) {
        if (selectedInfo != null) {
            delay(2500)
            selectedInfo = null
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (metric == UsageChartMetric.TIME) "Last 7 Days (minutes)" else "Last 7 Days (swipes)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Tap a bar to see details",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                AnimatedVisibility(
                    visible = selectedInfo != null,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.inverseSurface
                    ) {
                        Text(
                            text = selectedInfo ?: "",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.inverseOnSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            VicoWeeklyChart(
                data = data,
                allDates = allDates,
                metric = metric,
                onBarTapped = { info -> selectedInfo = info }
            )

            Spacer(Modifier.height(12.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                LegendItem(color = InstagramColor, label = "Instagram")
                LegendItem(color = YouTubeColor,   label = "YouTube")
                LegendItem(color = TikTokColor,    label = "TikTok")
            }

            if (hasMixedSources) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Includes Usage Access time on days Accessibility was paused or off.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(color)
        )
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

// ─── Vico chart (grouped columns, IG + YT + TT per day, zero-filled) ──────────

@Composable
fun VicoWeeklyChart(
    data: List<UsageEntity>,
    allDates: List<String> = data.map { it.date }.distinct().sorted().takeLast(7),
    metric: UsageChartMetric = UsageChartMetric.SWIPES,
    onBarTapped: (String) -> Unit = {}
) {
    val igByDate = remember(data) { data.filter { it.platform == "Instagram" }.associateBy { it.date } }
    val ytByDate = remember(data) { data.filter { it.platform == "YouTube"   }.associateBy { it.date } }
    val ttByDate = remember(data) { data.filter { it.platform == "TikTok"    }.associateBy { it.date } }

    val igSeries = remember(allDates, igByDate, metric) {
        allDates.map { date -> igByDate[date]?.let { valueFor(it, metric).toFloat() } ?: 0f }
    }
    val ytSeries = remember(allDates, ytByDate, metric) {
        allDates.map { date -> ytByDate[date]?.let { valueFor(it, metric).toFloat() } ?: 0f }
    }
    val ttSeries = remember(allDates, ttByDate, metric) {
        allDates.map { date -> ttByDate[date]?.let { valueFor(it, metric).toFloat() } ?: 0f }
    }

    val modelProducer = remember { CartesianChartModelProducer() }

    LaunchedEffect(allDates, igSeries, ytSeries, ttSeries) {
        modelProducer.runTransaction {
            columnSeries {
                series(igSeries)
                series(ytSeries)
                series(ttSeries)
            }
        }
    }

    val bottomAxisFormatter = remember(allDates) {
        CartesianValueFormatter { _, value, _ ->
            allDates.getOrNull(value.toInt())?.let { dateLabel(it) } ?: ""
        }
    }

    val marker = rememberDefaultCartesianMarker(
        label = rememberTextComponent()
    )

    val markerListener = remember(allDates, igByDate, ytByDate, ttByDate, metric, onBarTapped) {
        object : CartesianMarkerVisibilityListener {
            override fun onShown(
                marker: CartesianMarker,
                targets: List<CartesianMarker.Target>
            ) {
                val xIndex = targets.firstOrNull()?.x?.toInt() ?: return
                val date = allDates.getOrNull(xIndex) ?: return
                val igVal = igByDate[date]?.let { valueFor(it, metric) } ?: 0L
                val ytVal = ytByDate[date]?.let { valueFor(it, metric) } ?: 0L
                val ttVal = ttByDate[date]?.let { valueFor(it, metric) } ?: 0L
                val dayName = dateLabel(date)
                val unit = if (metric == UsageChartMetric.TIME) "m" else ""
                val label = buildString {
                    append(dayName); append(":  ")
                    val parts = mutableListOf<String>()
                    if (igVal > 0L) parts += "IG ${igVal}$unit"
                    if (ytVal > 0L) parts += "YT ${ytVal}$unit"
                    if (ttVal > 0L) parts += "TT ${ttVal}$unit"
                    append(if (parts.isEmpty()) "No data" else parts.joinToString(" \u00B7 "))
                }
                onBarTapped(label)
            }
            override fun onHidden(marker: CartesianMarker) { /* intentionally blank */ }
        }
    }

    CartesianChartHost(
        chart = rememberCartesianChart(
            rememberColumnCartesianLayer(
                columnProvider = ColumnCartesianLayer.ColumnProvider.series(
                    rememberLineComponent(
                        fill = fill(InstagramColor),
                        thickness = 10.dp,
                        shape = CorneredShape.rounded(allDp = 4f)
                    ),
                    rememberLineComponent(
                        fill = fill(YouTubeColor),
                        thickness = 10.dp,
                        shape = CorneredShape.rounded(allDp = 4f)
                    ),
                    rememberLineComponent(
                        fill = fill(TikTokColor),
                        thickness = 10.dp,
                        shape = CorneredShape.rounded(allDp = 4f)
                    )
                )
            ),
            startAxis = VerticalAxis.rememberStart(),
            bottomAxis = HorizontalAxis.rememberBottom(valueFormatter = bottomAxisFormatter),
            marker = marker,
            markerVisibilityListener = markerListener
        ),
        modelProducer = modelProducer,
        modifier = Modifier
            .fillMaxWidth()
            .height(240.dp)
    )
}

// ─── Per-platform bar breakdown card ─────────────────────────────────────────

@Composable
private fun PlatformBreakdownCard(
    data: List<UsageEntity>,
    metric: UsageChartMetric,
) {
    val igTotal = data.filter { it.platform == "Instagram" }.sumOf { valueFor(it, metric) }
    val ytTotal = data.filter { it.platform == "YouTube"   }.sumOf { valueFor(it, metric) }
    val ttTotal = data.filter { it.platform == "TikTok"    }.sumOf { valueFor(it, metric) }
    val grandTotal = (igTotal + ytTotal + ttTotal).coerceAtLeast(1L)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                text = "Platform Split",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            PlatformBar(label = "Instagram", value = igTotal, total = grandTotal, metric = metric, color = InstagramColor)
            PlatformBar(label = "YouTube",   value = ytTotal, total = grandTotal, metric = metric, color = YouTubeColor)
            PlatformBar(label = "TikTok",    value = ttTotal, total = grandTotal, metric = metric, color = TikTokColor)
        }
    }
}

@Composable
private fun PlatformBar(
    label: String,
    value: Long,
    total: Long,
    metric: UsageChartMetric,
    color: Color
) {
    val fraction = (value.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    val valueText = if (metric == UsageChartMetric.TIME) {
        "${DateUtils.formatDuration(value * 60_000L)} \u00B7 ${(fraction * 100).toInt()}%"
    } else {
        "$value swipes \u00B7 ${(fraction * 100).toInt()}%"
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(
                valueText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(50))
                    .background(color)
            )
        }
    }
}

// ─── Helpers ──────────────────────────────────────────────────────────────────

private fun dateLabel(isoDate: String): String = try {
    val parts = isoDate.split("-")
    val cal = Calendar.getInstance().apply {
        set(Calendar.YEAR,         parts[0].toInt())
        set(Calendar.MONTH,        parts[1].toInt() - 1)
        set(Calendar.DAY_OF_MONTH, parts[2].toInt())
    }
    val days = arrayOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
    days[cal.get(Calendar.DAY_OF_WEEK) - 1]
} catch (_: Exception) {
    isoDate.takeLast(2)
}
