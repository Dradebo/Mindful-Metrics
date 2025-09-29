package com.ash.mindfulmetrics.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ash.mindfulmetrics.viewmodel.DashboardViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpendingAnalysisScreen(
    onBackClick: () -> Unit,
    dashboardViewModel: DashboardViewModel = viewModel()
) {
    val totalSpentToday by dashboardViewModel.totalSpentToday.collectAsState()
    val totalSpentThisWeek by dashboardViewModel.totalSpentThisWeek.collectAsState()
    val weeklySpendingGoal by dashboardViewModel.weeklySpendingGoal.collectAsState()
    val dailySpendingGoal by dashboardViewModel.dailySpendingGoal.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Spending Analysis") },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Today's Spending Card
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = "Today's Spending",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "UGX ${totalSpentToday?.let { String.format("%.0f", it) } ?: "0"}",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    val dailyGoal = dailySpendingGoal?.targetValue ?: 700.0
                    val todaySpent = totalSpentToday ?: 0.0
                    val dailyProgress = if (dailyGoal > 0) (todaySpent / dailyGoal).coerceAtMost(1.0) else 0.0

                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = dailyProgress.toFloat(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Goal: UGX ${String.format("%.0f", dailyGoal)}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            // This Week's Spending Card
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = "This Week's Spending",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "UGX ${totalSpentThisWeek?.let { String.format("%.0f", it) } ?: "0"}",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    val weeklyGoal = weeklySpendingGoal?.targetValue ?: 5000.0
                    val weekSpent = totalSpentThisWeek ?: 0.0
                    val weeklyProgress = if (weeklyGoal > 0) (weekSpent / weeklyGoal).coerceAtMost(1.0) else 0.0

                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = weeklyProgress.toFloat(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Goal: UGX ${String.format("%.0f", weeklyGoal)}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            // Insights Card
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = "Insights",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    val todaySpent = totalSpentToday ?: 0.0
                    val dailyGoal = dailySpendingGoal?.targetValue ?: 700.0
                    val weekSpent = totalSpentThisWeek ?: 0.0
                    val weeklyGoal = weeklySpendingGoal?.targetValue ?: 5000.0

                    if (todaySpent > dailyGoal) {
                        Text(
                            text = "⚠️ You've exceeded your daily spending goal by UGX ${String.format("%.0f", todaySpent - dailyGoal)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        Text(
                            text = "✅ You're within your daily spending goal. ${String.format("%.0f", dailyGoal - todaySpent)} UGX remaining.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    if (weekSpent > weeklyGoal) {
                        Text(
                            text = "⚠️ You've exceeded your weekly spending goal by UGX ${String.format("%.0f", weekSpent - weeklyGoal)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        Text(
                            text = "✅ You're within your weekly spending goal. ${String.format("%.0f", weeklyGoal - weekSpent)} UGX remaining.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}