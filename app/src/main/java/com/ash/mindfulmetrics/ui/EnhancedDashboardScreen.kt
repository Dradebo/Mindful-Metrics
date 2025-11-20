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
import com.ash.mindfulmetrics.data.model.AppUsageAnalytics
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
    val todayFinancials by dashboardViewModel.todayFinancials.collectAsState()
    val weekFinancials by dashboardViewModel.weekFinancials.collectAsState()
    val newImageCountToday by dashboardViewModel.newImageCountToday.collectAsState()
    val appUsageAnalytics by dashboardViewModel.appUsageAnalytics.collectAsState()
    val trackedApps by dashboardViewModel.trackedApps.collectAsState()

    var isRefreshing by remember { mutableStateOf(false) }

    val pullRefreshState = rememberPullRefreshState(
        refreshing = isRefreshing,
        onRefresh = {
            isRefreshing = true
            dashboardViewModel.refreshDashboardData()
        }
    )

    // Auto stop refreshing after data loads
    LaunchedEffect(todayFinancials, newImageCountToday, appUsageAnalytics) {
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
                    todaySpent = todayFinancials?.totalExpenses ?: 0.0,
                    weekSpent = weekFinancials?.totalExpenses ?: 0.0,
                    todayReceived = todayFinancials?.totalIncome ?: 0.0,
                    weekReceived = weekFinancials?.totalIncome ?: 0.0,
                onRefresh = { dashboardViewModel.refreshFinancialData() },
                    onClick = onSpendingAnalysisClick
                )
            }

            // App Usage Card
            item {
                AppUsageMetricsCard(
                    appUsageAnalytics = appUsageAnalytics,
                    trackedApps = trackedApps,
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
                    onClearData = { dashboardViewModel.clearBadTransactionData() },
                    onExportRejectedSms = {
                        dashboardViewModel.exportRejectedSms()
                        dashboardViewModel.getRejectedSmsStats()
                    },
                    onForceRescan = { dashboardViewModel.forceFullRescan() }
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
    todaySpent: Double,
    weekSpent: Double,
    todayReceived: Double,
    weekReceived: Double,
    onRefresh: () -> Unit,
    onClick: () -> Unit
) {
    ClickableMetricCard(
        title = "Money Tracking",
        icon = Icons.Default.ShoppingCart,
        color = MindfulPrimary,
        onActionClick = onRefresh,
        actionIcon = Icons.Default.Refresh,
        onClick = onClick
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // Today's transactions
            Text(
                text = "Today",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            MetricRow(
                label = "💸 Money Out (Spent)",
                value = "UGX ${String.format("%.0f", todaySpent)}"
            )

            MetricRow(
                label = "💰 Money In (Received)",
                value = "UGX ${String.format("%.0f", todayReceived)}"
            )

            val todayNet = todayReceived - todaySpent
            val todayNetColor = when {
                todayNet > 0 -> Color(0xFF4CAF50) // Green for positive
                todayNet < 0 -> Color(0xFFF44336) // Red for negative
                else -> MaterialTheme.colorScheme.onSurface // Neutral for zero
            }
            MetricRow(
                label = "📊 Net Today",
                value = "UGX ${String.format("%.0f", todayNet)}",
                valueColor = todayNetColor
            )

            Divider(modifier = Modifier.padding(vertical = 8.dp))

            // This week's transactions
            Text(
                text = "This Week",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            MetricRow(
                label = "💸 Money Out (Spent)",
                value = "UGX ${String.format("%.0f", weekSpent)}"
            )

            MetricRow(
                label = "💰 Money In (Received)",
                value = "UGX ${String.format("%.0f", weekReceived)}"
            )

            val weekNet = weekReceived - weekSpent
            val weekNetColor = when {
                weekNet > 0 -> Color(0xFF4CAF50) // Green for positive
                weekNet < 0 -> Color(0xFFF44336) // Red for negative
                else -> MaterialTheme.colorScheme.onSurface // Neutral for zero
            }
            MetricRow(
                label = "📊 Net This Week",
                value = "UGX ${String.format("%.0f", weekNet)}",
                valueColor = weekNetColor
            )

            // Behavioral insight
            Text(
                text = "Tap to see detailed financial analysis →",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun AppUsageMetricsCard(
    appUsageAnalytics: List<com.ash.mindfulmetrics.data.model.AppUsageAnalytics>,
    trackedApps: List<com.ash.mindfulmetrics.data.model.TrackedApp>,
    onRefresh: () -> Unit,
    onClick: () -> Unit
) {
    val totalTime = appUsageAnalytics.sumOf { it.totalForegroundTimeMs }

    // Create map of package names to usage analytics for quick lookup
    val usageMap = appUsageAnalytics.associateBy { it.packageName }

    ClickableMetricCard(
        title = "App Usage Analysis",
        icon = Icons.Default.Call,
        color = MindfulInfo,
        onActionClick = onRefresh,
        actionIcon = Icons.Default.Refresh,
        onClick = onClick
    ) {
        if (trackedApps.isEmpty()) {
            Text(
                text = "No apps being tracked. Configure in Settings.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Total screen time summary
                MetricRow(
                    label = "Total Screen Time",
                    value = if (totalTime > 0) formatMillisecondsToHoursMinutes(totalTime) else "0h 0m"
                )

                Divider(modifier = Modifier.padding(vertical = 4.dp))

                // Show all tracked apps with actual data or placeholders
                trackedApps.filter { it.isSelected }.take(5).forEach { trackedApp ->
                    val stat = usageMap[trackedApp.packageName]
                    val appName = trackedApp.appName
                    val timeFormatted = if (stat != null) {
                        formatMillisecondsToHoursMinutes(stat.totalForegroundTimeMs)
                    } else {
                        "No usage today"
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = appName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (stat != null) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            }
                        )
                        Text(
                            text = timeFormatted,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (stat != null) FontWeight.Medium else FontWeight.Normal,
                            color = if (stat != null) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            }
                        )
                    }
                }

                if (trackedApps.filter { it.isSelected }.size > 5) {
                    Text(
                        text = "Tap to see all ${trackedApps.filter { it.isSelected }.size} tracked apps →",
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
    value: String,
    valueColor: Color? = null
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
            fontWeight = FontWeight.Medium,
            color = valueColor ?: MaterialTheme.colorScheme.onSurface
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
    onClearData: () -> Unit,
    onExportRejectedSms: () -> Unit,
    onForceRescan: () -> Unit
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

        // Export Rejected SMS button - NEW
        Button(
            onClick = onExportRejectedSms,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFFFF9800) // Orange for visibility
            )
        ) {
            Icon(
                imageVector = Icons.Default.Email,
                contentDescription = "Export SMS",
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Export Rejected SMS")
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Force Full Rescan button - Recovery mechanism
        Button(
            onClick = onForceRescan,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFFFF5722) // Red for critical action
            )
        ) {
            Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = "Force Rescan",
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Force Full Rescan (Reset)")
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