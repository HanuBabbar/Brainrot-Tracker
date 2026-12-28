package com.rogue.brainrottracker.ui.leaderboard

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rogue.brainrottracker.data.model.LeaderboardEntry
import com.rogue.brainrottracker.util.DateUtils
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeaderboardScreen(
    viewModel: LeaderboardViewModel,
    onNavigateBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsState()
    val pagerState = rememberPagerState(pageCount = { LeaderboardTab.entries.size })
    val coroutineScope = rememberCoroutineScope()

    BackHandler(onBack = onNavigateBack)

    LaunchedEffect(pagerState.currentPage) {
        val tab = LeaderboardTab.entries[pagerState.currentPage]
        viewModel.onTabSelected(tab)
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text("Hall of Shame", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                )
            )
        }
    ) { padding ->
        val isRefreshing = state.isLoadingGlobal || state.isLoadingFriends
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { viewModel.refresh() },
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Global / Friends tab toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    LeaderboardTab.entries.forEach { tab ->
                        val isSelected = pagerState.currentPage == tab.ordinal
                        val bgColor by animateColorAsState(
                            targetValue = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                            animationSpec = tween(200),
                            label = "tab_color"
                        )
                        val textColor by animateColorAsState(
                            targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            animationSpec = tween(200),
                            label = "text_color"
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(50))
                                .background(bgColor),
                            contentAlignment = Alignment.Center,
                        ) {
                            TextButton(
                                onClick = { coroutineScope.launch { pagerState.animateScrollToPage(tab.ordinal) } },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = if (tab == LeaderboardTab.GLOBAL) "Global" else "Friends",
                                    color = textColor,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                )
                            }
                        }
                    }
                }

                // Metric toggle (Time vs Swipes)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LeaderboardMetric.entries.forEach { metric ->
                        FilterChip(
                            selected = state.selectedMetric == metric,
                            onClick = { viewModel.onMetricSelected(metric) },
                            label = { Text(metric.label, maxLines = 1) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                if (state.date.isNotEmpty()) {
                    Text(
                        "Today — ${state.date}",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    val isLoading = if (page == 0) state.isLoadingGlobal else state.isLoadingFriends
                    val error = if (page == 0) state.errorGlobal else state.errorFriends
                    val myRank = if (page == 0) state.globalMyRank else state.friendsMyRank
                    val myDurationSeconds = if (page == 0) state.globalMyDurationSeconds else state.friendsMyDurationSeconds
                    val entries = if (page == 0) state.globalEntries else state.friendsEntries

                    LeaderboardPageContent(
                        isLoading = isLoading,
                        error = error,
                        entries = entries,
                        myRank = myRank,
                        myDurationSeconds = myDurationSeconds,
                        metric = state.selectedMetric,
                        isUsageStatsOnly = state.isUsageStatsOnly,
                        onRetry = { viewModel.refresh() },
                    )
                }
            }
        }
    }
}

@Composable
private fun LeaderboardPageContent(
    isLoading: Boolean,
    error: String?,
    entries: List<LeaderboardEntry>,
    myRank: Int?,
    myDurationSeconds: Int?,
    metric: LeaderboardMetric,
    isUsageStatsOnly: Boolean,
    onRetry: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        val showSwipeModePrompt = metric == LeaderboardMetric.SWIPES && isUsageStatsOnly && (myRank == null || myRank <= 0)
        if (showSwipeModePrompt) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                )
            ) {
                Text(
                    "Enable Accessibility Mode in Settings to rank on swipes.",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        } else if (myRank != null && myRank > 0) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                )
            ) {
                val rankText = if (metric == LeaderboardMetric.TIME && myDurationSeconds != null && myDurationSeconds > 0) {
                    "Your rank: #$myRank (${DateUtils.formatDuration(myDurationSeconds.toLong() * 1000L)})"
                } else {
                    "Your rank: #$myRank"
                }
                Text(
                    rankText,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }

        when {
            isLoading && entries.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            error != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        error,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = onRetry) {
                        Text("Retry")
                    }
                }
            }
            entries.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        if (metric == LeaderboardMetric.TIME) {
                            "No screen-time data yet for today.\nKeep tracking and pull to refresh."
                        } else {
                            "No swipe data yet for today.\nPull to refresh after scrolling."
                        },
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
            else -> {
                LeaderboardList(entries = entries, metric = metric)
            }
        }
    }
}

@Composable
private fun LeaderboardList(
    entries: List<LeaderboardEntry>,
    metric: LeaderboardMetric,
) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(entries, key = { index, e -> "${e.rank}_${index}_${e.name}" }) { _, entry ->
            LeaderboardRow(entry = entry, metric = metric)
        }
    }
}

@Composable
private fun LeaderboardRow(
    entry: LeaderboardEntry,
    metric: LeaderboardMetric,
) {
    val (badgeColors, rankText) = when (entry.rank) {
        1 -> Pair(
            Brush.horizontalGradient(listOf(Color(0xFFFFD700), Color(0xFFFF8F00))),
            "🥇"
        )
        2 -> Pair(
            Brush.horizontalGradient(listOf(Color(0xFFBDBDBD), Color(0xFF757575))),
            "🥈"
        )
        3 -> Pair(
            Brush.horizontalGradient(listOf(Color(0xFFCD7F32), Color(0xFF6D4C41))),
            "🥉"
        )
        else -> Pair(null, "#${entry.rank}")
    }

    val cardColor = if (entry.isMe) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = cardColor),
        elevation = CardDefaults.cardElevation(defaultElevation = if (entry.rank <= 3) 4.dp else 1.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .then(
                            if (badgeColors != null) {
                                Modifier.background(badgeColors)
                            } else {
                                Modifier.background(MaterialTheme.colorScheme.surface)
                            }
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        rankText,
                        fontSize = if (entry.rank <= 3) 20.sp else 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (badgeColors == null) MaterialTheme.colorScheme.onSurface else Color.White,
                        textAlign = TextAlign.Center,
                    )
                }

                Column {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            entry.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (entry.isMe) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = MaterialTheme.colorScheme.primary,
                            ) {
                                Text(
                                    " You ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier.padding(start = 12.dp),
            ) {
                val primaryVal = if (metric == LeaderboardMetric.TIME) {
                    DateUtils.formatDuration(entry.totalDurationSeconds.toLong() * 1000L)
                } else {
                    "${entry.totalCount}"
                }
                val unitLabel = if (metric == LeaderboardMetric.TIME) "today" else "scrolls"
                Text(
                    primaryVal,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                    color = if (entry.isMe) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
                Text(
                    unitLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (entry.isMe) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
