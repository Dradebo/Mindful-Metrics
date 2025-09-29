package com.ash.mindfulmetrics.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ash.mindfulmetrics.data.model.AppUsageStat
import com.ash.mindfulmetrics.data.model.GoalType
import com.ash.mindfulmetrics.ui.theme.*
import com.ash.mindfulmetrics.viewmodel.DashboardViewModel
import ir.ehsannarmani.compose_charts.LineChart
import ir.ehsannarmani.compose_charts.models.Line
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterialApi::class)
@Composable
fun EnhancedDashboardScreen(
    onSettingsClick: () -> Unit,
    onSpendingAnalysisClick: () -> Unit = {},
    onAppUsageAnalysisClick: () -> Unit = {},
    onMediaAnalysisClick: () -> Unit = {},
    dashboardViewModel: DashboardViewModel = viewModel()
) {
    val totalSpentToday by dashboardViewModel.totalSpentToday.collectAsState()
    val totalSpentThisWeek by dashboardViewModel.totalSpentThisWeek.collectAsState()
    val newImageCountToday by dashboardViewModel.newImageCountToday.collectAsState()
    val appUsageStatsToday by dashboardViewModel.appUsageStatsToday.collectAsState()
    val weeklySpendingGoal by dashboardViewModel.weeklySpendingGoal.collectAsState()
    val dailySpendingGoal by dashboardViewModel.dailySpendingGoal.collectAsState()

    var isRefreshing by remember { mutableStateOf(false) }

    val pullRefreshState = rememberPullRefreshState(
        refreshing = isRefreshing,
        onRefresh = {
            isRefreshing = true
            dashboardViewModel.refreshDashboardData()
        }
    )

    // Auto stop refreshing after data loads
    LaunchedEffect(totalSpentToday, newImageCountToday, appUsageStatsToday) {
        if (isRefreshing) {
            delay(1000) // Show refresh animation briefly
            isRefreshing = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pullRefresh(pullRefreshState)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            item {
                DashboardHeader()
            }

            // Spending Card
            item {
                SpendingMetricsCard(
                    todayAmount = totalSpentToday ?: 0.0,
                    weekAmount = totalSpentThisWeek ?: 0.0,
                    dailyGoal = dailySpendingGoal?.targetValue ?: 700.0,
                    weeklyGoal = weeklySpendingGoal?.targetValue ?: 5000.0,
                    onRefresh = { dashboardViewModel.manualRefreshSmsData() },
                    onClick = onSpendingAnalysisClick
                )
            }

            // App Usage Card
            item {
                AppUsageMetricsCard(
                    appUsageStats = appUsageStatsToday,
                    onRefresh = { dashboardViewModel.manualRefreshAppUsage() },
                    onClick = onAppUsageAnalysisClick
                )
            }

            // Media Card
            item {
                MediaMetricsCard(
                    todayCount = newImageCountToday ?: 0,
                    onRefresh = { dashboardViewModel.manualCheckForNewImages() },
                    onClick = onMediaAnalysisClick
                )
            }

            // Action Buttons
            item {
                ActionButtonsRow(
                    onRefreshAll = { dashboardViewModel.refreshDashboardData() },
                    onSettingsClick = onSettingsClick,
                    onDebugClick = { dashboardViewModel.debugCurrentState() },
                    onClearData = { dashboardViewModel.clearBadTransactionData() }
                )
            }
        }

        PullRefreshIndicator(
            refreshing = isRefreshing,
            state = pullRefreshState,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
}

@Composable
private fun DashboardHeader() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MindfulPrimary
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.Face,
                contentDescription = "Mindful Metrics",
                tint = Color.White,
                modifier = Modifier.size(32.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Mindful Metrics",
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Track your digital wellness",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.9f)
            )
        }
    }
}

@Composable
private fun SpendingMetricsCard(
    todayAmount: Double,
    weekAmount: Double,
    dailyGoal: Double,
    weeklyGoal: Double,
    onRefresh: () -> Unit,
    onClick: () -> Unit
) {
    ClickableMetricCard(
        title = "Spending Analysis",
        icon = Icons.Default.ShoppingCart,
        color = MindfulPrimary,
        onActionClick = onRefresh,
        actionIcon = Icons.Default.Refresh,
        onClick = onClick
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // Today spending
            MetricRow(
                label = "Today",
                value = "UGX ${String.format("%.0f", todayAmount)}"
            )

            // Week spending
            MetricRow(
                label = "This Week",
                value = "UGX ${String.format("%.0f", weekAmount)}"
            )

            // Weekly average
            val weeklyAverage = if (weekAmount > 0) weekAmount / 7 else 0.0
            MetricRow(
                label = "Daily Average (7 days)",
                value = "UGX ${String.format("%.0f", weeklyAverage)}"
            )

            // Behavioral insight
            Text(
                text = "Tap to see spending patterns →",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun AppUsageMetricsCard(
    appUsageStats: List<AppUsageStat>,
    onRefresh: () -> Unit,
    onClick: () -> Unit
) {
    val totalTime = appUsageStats.sumOf { it.totalForegroundTimeMs }

    ClickableMetricCard(
        title = "App Usage Analysis",
        icon = Icons.Default.Call,
        color = MindfulInfo,
        onActionClick = onRefresh,
        actionIcon = Icons.Default.Refresh,
        onClick = onClick
    ) {
        if (appUsageStats.isEmpty()) {
            Text(
                text = "No app usage data for today",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Total screen time summary
                MetricRow(
                    label = "Total Screen Time",
                    value = formatMillisecondsToHoursMinutes(totalTime)
                )

                // Top 2 apps
                appUsageStats.take(2).forEach { stat ->
                    val appName = stat.appPackageName.substringAfterLast(".").replaceFirstChar { it.uppercase() }
                    val timeFormatted = formatMillisecondsToHoursMinutes(stat.totalForegroundTimeMs)

                    MetricRow(
                        label = appName,
                        value = timeFormatted
                    )
                }

                if (appUsageStats.size > 2) {
                    Text(
                        text = "Tap to see all ${appUsageStats.size} apps →",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaMetricsCard(
    todayCount: Int,
    onRefresh: () -> Unit,
    onClick: () -> Unit
) {
    ClickableMetricCard(
        title = "Media Activity Analysis",
        icon = Icons.Default.MailOutline,
        color = MindfulSecondary,
        onActionClick = onRefresh,
        actionIcon = Icons.Default.Refresh,
        onClick = onClick
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MetricRow(
                label = "Images Today",
                value = todayCount.toString()
            )

            MetricRow(
                label = "This Week",
                value = "Loading..." // TODO: Add weekly count
            )

            Text(
                text = "Tap to see media patterns →",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun ClickableMetricCard(
    title: String,
    icon: ImageVector,
    color: Color,
    onActionClick: (() -> Unit)? = null,
    actionIcon: ImageVector? = null,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .then(
                                Modifier.padding(8.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = title,
                            tint = color,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (onActionClick != null && actionIcon != null) {
                    IconButton(onClick = onActionClick) {
                        Icon(
                            imageVector = actionIcon,
                            contentDescription = "Action",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            content()
        }
    }
}

@Composable
private fun MetricRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun MetricCard(
    title: String,
    icon: ImageVector,
    color: Color,
    onActionClick: (() -> Unit)? = null,
    actionIcon: ImageVector? = null,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .then(
                                Modifier.padding(8.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = title,
                            tint = color,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (onActionClick != null && actionIcon != null) {
                    IconButton(onClick = onActionClick) {
                        Icon(
                            imageVector = actionIcon,
                            contentDescription = "Action",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            content()
        }
    }
}

@Composable
private fun MetricItem(
    label: String,
    value: String,
    progress: Float,
    color: Color
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        LinearProgressIndicator(
            progress = progress,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = color,
            trackColor = color.copy(alpha = 0.2f)
        )
    }
}

@Composable
private fun ActionButtonsRow(
    onRefreshAll: () -> Unit,
    onSettingsClick: () -> Unit,
    onDebugClick: () -> Unit,
    onClearData: () -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onRefreshAll,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MindfulPrimary
                )
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Refresh",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Refresh All")
            }

            FloatingActionButton(
                onClick = onSettingsClick,
                containerColor = MindfulSecondary,
                contentColor = Color.White
            ) {
                Icon(Icons.Default.Settings, contentDescription = "Settings")
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Debug button for troubleshooting
            OutlinedButton(
                onClick = onDebugClick,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = "Debug",
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Debug")
            }

            // Clear bad data button
            OutlinedButton(
                onClick = onClearData,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MindfulError
                ),
                border = BorderStroke(1.dp, MindfulError)
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Clear Data",
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Clear Data")
            }
        }
    }
}

private fun formatMillisecondsToHoursMinutes(milliseconds: Long): String {
    val hours = java.util.concurrent.TimeUnit.MILLISECONDS.toHours(milliseconds)
    val minutes = java.util.concurrent.TimeUnit.MILLISECONDS.toMinutes(milliseconds) % 60
    return "${hours}h ${minutes}m"
}