package com.ash.mindfulmetrics.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Face
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ash.mindfulmetrics.data.service.EnhancedAppUsage
import com.ash.mindfulmetrics.data.service.CategoryBreakdown
import com.ash.mindfulmetrics.data.service.ProductivityInsights
import com.ash.mindfulmetrics.viewmodel.DashboardViewModel
import java.text.SimpleDateFormat
import java.util.*
import ir.ehsannarmani.compose_charts.LineChart
import ir.ehsannarmani.compose_charts.models.Line
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppUsageAnalysisScreen(
    onBackClick: () -> Unit,
    dashboardViewModel: DashboardViewModel = viewModel()
) {
    val todayDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

    var detailedUsage by remember { mutableStateOf<List<EnhancedAppUsage>>(emptyList()) }
    var categoryBreakdown by remember { mutableStateOf<List<CategoryBreakdown>>(emptyList()) }
    var productivityInsights by remember { mutableStateOf<ProductivityInsights?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    // Load enhanced usage data
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            try {
                detailedUsage = dashboardViewModel.getDetailedAppUsage(todayDate)
                categoryBreakdown = dashboardViewModel.getCategoryBreakdown(todayDate)
                productivityInsights = dashboardViewModel.getProductivityInsights(todayDate)

                // If no app usage data exists, trigger a refresh
                if (detailedUsage.isEmpty()) {
                    withContext(Dispatchers.Main) {
                        dashboardViewModel.manualRefreshAppUsage()
                    }
                    // Reload after refresh
                    kotlinx.coroutines.delay(2000)
                    detailedUsage = dashboardViewModel.getDetailedAppUsage(todayDate)
                    categoryBreakdown = dashboardViewModel.getCategoryBreakdown(todayDate)
                    productivityInsights = dashboardViewModel.getProductivityInsights(todayDate)
                }
            } catch (e: Exception) {
                // Handle error gracefully
            } finally {
                isLoading = false
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("App Usage Analysis") },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Productivity Overview
                productivityInsights?.let { insights ->
                    item {
                        ProductivityOverviewCard(insights = insights, dashboardViewModel = dashboardViewModel)
                    }
                }

                // Category Breakdown
                if (categoryBreakdown.isNotEmpty()) {
                    item {
                        CategoryBreakdownCard(categories = categoryBreakdown, dashboardViewModel = dashboardViewModel)
                    }
                }

                // App Usage Chart
                if (detailedUsage.isNotEmpty()) {
                    item {
                        AppUsageChart(appUsage = detailedUsage.take(5))
                    }
                }

                // Detailed App Usage
                if (detailedUsage.isNotEmpty()) {
                    item {
                        Text(
                            text = "Individual App Usage",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Calculate total time for percentage calculation
                    val totalTime = detailedUsage.sumOf { it.totalForegroundTimeMs }

                    items(detailedUsage.sortedByDescending { it.totalForegroundTimeMs }) { appUsage ->
                        val usagePercentage = if (totalTime > 0) {
                            (appUsage.totalForegroundTimeMs.toDouble() / totalTime * 100)
                        } else 0.0

                        EnhancedAppUsageCard(
                            appUsage = appUsage.copy(usagePercentage = usagePercentage),
                            dashboardViewModel = dashboardViewModel
                        )
                    }
                } else {
                    item {
                        NoUsageDataCard()
                    }
                }
            }
        }
    }
}

@Composable
private fun ProductivityOverviewCard(
    insights: ProductivityInsights,
    dashboardViewModel: DashboardViewModel
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (insights.productivityScore >= 60) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.errorContainer
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Productivity Score",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = "${insights.productivityScore}%",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (insights.productivityScore >= 60) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Productive Time",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = dashboardViewModel.formatMillisecondsToHoursMinutes(insights.productiveTimeMs),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                }

                Column {
                    Text(
                        text = "Non-Productive Time",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = dashboardViewModel.formatMillisecondsToHoursMinutes(insights.nonProductiveTimeMs),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                }

                Column {
                    Text(
                        text = "Total Screen Time",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = dashboardViewModel.formatMillisecondsToHoursMinutes(insights.totalTimeMs),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryBreakdownCard(
    categories: List<CategoryBreakdown>,
    dashboardViewModel: DashboardViewModel
) {
    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Face,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Usage by Category",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            categories.forEach { category ->
                CategoryUsageRow(
                    category = category,
                    dashboardViewModel = dashboardViewModel
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun CategoryUsageRow(
    category: CategoryBreakdown,
    dashboardViewModel: DashboardViewModel
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(
                            if (category.isProductive) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.secondary
                        )
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = category.categoryDisplayName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "(${category.appCount})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = dashboardViewModel.formatMillisecondsToHoursMinutes(category.totalTimeMs),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "${String.format("%.1f", category.percentage)}%",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        LinearProgressIndicator(
            progress = { (category.percentage / 100).toFloat() },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp),
            color = if (category.isProductive) MaterialTheme.colorScheme.primary
                   else MaterialTheme.colorScheme.secondary,
        )
    }
}

@Composable
private fun EnhancedAppUsageCard(
    appUsage: EnhancedAppUsage,
    dashboardViewModel: DashboardViewModel
) {
    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = appUsage.appName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = appUsage.categoryDisplayName,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (appUsage.isProductive) MaterialTheme.colorScheme.primary
                           else MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (appUsage.packageName != appUsage.appName) {
                    Text(
                        text = appUsage.packageName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = dashboardViewModel.formatMillisecondsToHoursMinutes(appUsage.totalForegroundTimeMs),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "${String.format("%.1f", appUsage.usagePercentage)}%",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (appUsage.launchCount > 0) {
                    Text(
                        text = "${appUsage.launchCount} launches",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun NoUsageDataCard() {
    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "No Usage Data Available",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "To see detailed app usage analytics, please enable \"Usage Access\" permission for Mindful Metrics in your device settings.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Settings > Apps > Special access > Usage access > Mindful Metrics",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AppUsageChart(appUsage: List<EnhancedAppUsage>) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Top Apps Usage",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(12.dp))

            val chartData = appUsage.map { it.totalForegroundTimeMs.toDouble() / (1000 * 60) } // Convert to minutes

            if (chartData.any { it > 0 }) {
                LineChart(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                    data = listOf(
                        Line(
                            label = "Usage Time (minutes)",
                            values = chartData,
                            color = SolidColor(MaterialTheme.colorScheme.primary)
                        )
                    )
                )

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    appUsage.take(3).forEach { app ->
                        Text(
                            text = app.appName.take(8) + if (app.appName.length > 8) "..." else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                Text(
                    text = "No app usage data for visualization",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

