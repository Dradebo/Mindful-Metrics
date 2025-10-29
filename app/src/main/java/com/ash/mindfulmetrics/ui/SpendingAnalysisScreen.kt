package com.ash.mindfulmetrics.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ash.mindfulmetrics.data.service.BalanceSheet
import com.ash.mindfulmetrics.data.service.IncomeStatement
import com.ash.mindfulmetrics.viewmodel.DashboardViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ir.ehsannarmani.compose_charts.LineChart
import ir.ehsannarmani.compose_charts.models.Line
import ir.ehsannarmani.compose_charts.PieChart
import ir.ehsannarmani.compose_charts.models.Pie
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.filled.ArrowUpward
import java.util.Calendar
import java.util.Date
import java.util.Locale
import com.ash.mindfulmetrics.data.service.RecipientBreakdown
import com.ash.mindfulmetrics.data.service.IncomeSourceBreakdown

enum class ChartPeriod {
    DAILY, WEEKLY, MONTHLY
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpendingAnalysisScreen(
    onBackClick: () -> Unit,
    dashboardViewModel: DashboardViewModel = viewModel()
) {
    var balanceSheet by remember { mutableStateOf<BalanceSheet?>(null) }
    var todayIncomeStatement by remember { mutableStateOf<IncomeStatement?>(null) }
    var weekIncomeStatement by remember { mutableStateOf<IncomeStatement?>(null) }
    var monthIncomeStatement by remember { mutableStateOf<IncomeStatement?>(null) }
    var expenseRecipientsToday by remember { mutableStateOf<List<RecipientBreakdown>>(emptyList()) }
    var expenseRecipientsWeek by remember { mutableStateOf<List<RecipientBreakdown>>(emptyList()) }
    var incomeSourcesToday by remember { mutableStateOf<List<IncomeSourceBreakdown>>(emptyList()) }
    var incomeSourcesWeek by remember { mutableStateOf<List<IncomeSourceBreakdown>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var refreshTriggered by remember { mutableStateOf(false) }
    var selectedPeriod by remember { mutableStateOf(ChartPeriod.DAILY) }

    val smsRefreshComplete by dashboardViewModel.smsRefreshComplete.collectAsState()

    // Load financial data initially and when refresh completes
    LaunchedEffect(smsRefreshComplete) {
        withContext(Dispatchers.IO) {
            try {
                balanceSheet = dashboardViewModel.getBalanceSheet()
                todayIncomeStatement = dashboardViewModel.getIncomeStatementForToday()
                weekIncomeStatement = dashboardViewModel.getIncomeStatementForThisWeek()
                monthIncomeStatement = dashboardViewModel.getIncomeStatementForThisMonth()
                expenseRecipientsToday = dashboardViewModel.getExpenseRecipientsForToday()
                expenseRecipientsWeek = dashboardViewModel.getExpenseRecipientsForThisWeek()
                incomeSourcesToday = dashboardViewModel.getIncomeSourcesForToday()
                incomeSourcesWeek = dashboardViewModel.getIncomeSourcesForThisWeek()

                // If no financial data exists and we haven't triggered a refresh yet, do it now
                val needsRefresh = todayIncomeStatement == null ||
                    (todayIncomeStatement?.totalExpenses == 0.0 && todayIncomeStatement?.totalIncome == 0.0)

                if (needsRefresh && !refreshTriggered) {
                    refreshTriggered = true
                    // Trigger refresh in viewModelScope - this won't be cancelled
                    dashboardViewModel.refreshFinancialData()
                    // Data will reload when smsRefreshComplete changes
                }
            } catch (e: Exception) {
                // Handle errors gracefully
            } finally {
                isLoading = false
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Financial Analysis") },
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
                modifier = Modifier.fillMaxSize(),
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
                // Balance Sheet Card
                item {
                    BalanceSheetCard(balanceSheet = balanceSheet)
                }

                // Today's Income Statement
                item {
                    IncomeStatementCard(
                        title = "Today's Financial Summary",
                        incomeStatement = todayIncomeStatement
                    )
                }

                // This Week's Income Statement
                item {
                    IncomeStatementCard(
                        title = "This Week's Financial Summary",
                        incomeStatement = weekIncomeStatement
                    )
                }

                // This Month's Income Statement
                item {
                    IncomeStatementCard(
                        title = "This Month's Financial Summary",
                        incomeStatement = monthIncomeStatement
                    )
                }

                // Transaction List with Today/Week toggle
                item {
                    TransactionListCard(dashboardViewModel = dashboardViewModel)
                }

                // Spending Trend Chart with toggles
                item {
                    SpendingTrendChart(
                        selectedPeriod = selectedPeriod,
                        onPeriodChange = { selectedPeriod = it },
                        todayIncomeStatement = todayIncomeStatement,
                        weekIncomeStatement = weekIncomeStatement,
                        monthIncomeStatement = monthIncomeStatement,
                        dashboardViewModel = dashboardViewModel
                    )
                }

                // Asset Breakdown
                item {
                    AssetBreakdownCard(balanceSheet = balanceSheet)
                }

                // Expense Recipients Pie Chart
                item {
                    ExpenseRecipientsPieChart(
                        todayRecipients = expenseRecipientsToday,
                        weekRecipients = expenseRecipientsWeek
                    )
                }

                // Income Sources Pie Chart
                item {
                    IncomeSourcesPieChart(
                        todaySources = incomeSourcesToday,
                        weekSources = incomeSourcesWeek
                    )
                }
            }
        }
    }
}

@Composable
private fun BalanceSheetCard(balanceSheet: BalanceSheet?) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Balance Sheet",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(12.dp))

            balanceSheet?.let { bs ->
                Text(
                    text = "Assets: UGX ${String.format("%.0f", bs.totalAssets)}",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Liabilities: UGX ${String.format("%.0f", bs.totalLiabilities)}",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Net Worth: UGX ${String.format("%.0f", bs.totalEquity)}",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (bs.totalEquity >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
            } ?: Text(
                text = "No balance sheet data available",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun IncomeStatementCard(title: String, incomeStatement: IncomeStatement?) {
    var expandedExpenses by remember { mutableStateOf(false) }
    var expandedIncome by remember { mutableStateOf(false) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(12.dp))

            incomeStatement?.let { statement ->
                Text(
                    text = "Total Income: UGX ${String.format("%.0f", statement.totalIncome)}",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Total Expenses: UGX ${String.format("%.0f", statement.totalExpenses)}",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.error
                )
                Text(
                    text = "Net Income: UGX ${String.format("%.0f", statement.netIncome)}",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (statement.netIncome >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )

                // Expense Categories Breakdown
                if (statement.expenses.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Divider()
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expandedExpenses = !expandedExpenses },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "📊 Expense Categories (${statement.expenses.size})",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (expandedExpenses) "▼" else "▶",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }

                    if (expandedExpenses) {
                        Spacer(modifier = Modifier.height(8.dp))
                        statement.expenses
                            .sortedByDescending { it.balance }
                            .forEach { expense ->
                                if (expense.balance > 0) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = expense.name,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = "UGX ${String.format("%.0f", expense.balance)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                    } else {
                        Spacer(modifier = Modifier.height(8.dp))
                        statement.expenses
                            .sortedByDescending { it.balance }
                            .take(3)
                            .forEach { expense ->
                                if (expense.balance > 0) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 2.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "• ${expense.name}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "UGX ${String.format("%.0f", expense.balance)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                    }
                }

                // Income Sources Breakdown
                if (statement.income.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Divider()
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expandedIncome = !expandedIncome },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "💰 Income Sources (${statement.income.size})",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (expandedIncome) "▼" else "▶",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }

                    if (expandedIncome) {
                        Spacer(modifier = Modifier.height(8.dp))
                        statement.income
                            .sortedByDescending { it.balance }
                            .forEach { income ->
                                if (income.balance > 0) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = income.name,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = "UGX ${String.format("%.0f", income.balance)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                    }
                }
            } ?: Text(
                text = "No transactions found for this period",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AssetBreakdownCard(balanceSheet: BalanceSheet?) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Asset Breakdown",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(12.dp))

            balanceSheet?.assets?.let { assets ->
                if (assets.isNotEmpty()) {
                    assets.forEach { asset ->
                        if (asset.balance > 0) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = asset.name,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = "UGX ${String.format("%.0f", asset.balance)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = "No assets to display",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } ?: Text(
                text = "Asset information unavailable",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ExpenseRecipientsPieChart(
    todayRecipients: List<RecipientBreakdown>,
    weekRecipients: List<RecipientBreakdown>
) {
    var showWeekly by remember { mutableStateOf(false) }
    val recipients = if (showWeekly) weekRecipients else todayRecipients

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Expense Recipients",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !showWeekly,
                    onClick = { showWeekly = false },
                    label = { Text("Today") }
                )
                FilterChip(
                    selected = showWeekly,
                    onClick = { showWeekly = true },
                    label = { Text("This Week") }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (recipients.size >= 2) {
                val colors = listOf(
                    Color(0xFFE57373), Color(0xFF64B5F6), Color(0xFF81C784),
                    Color(0xFFFFD54F), Color(0xFFBA68C8), Color(0xFFFF8A65)
                )

                val pieData = recipients.mapIndexed { index, recipient ->
                    Pie(
                        label = recipient.recipientName,
                        data = recipient.totalAmount,
                        color = colors[index % colors.size]
                    )
                }

                PieChart(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                    data = pieData
                )

                Spacer(modifier = Modifier.height(12.dp))

                recipients.forEachIndexed { index, recipient ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .background(
                                        color = colors[index % colors.size],
                                        shape = RoundedCornerShape(4.dp)
                                    )
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = recipient.recipientName,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        Text(
                            text = "UGX ${String.format("%.0f", recipient.totalAmount)}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            } else if (recipients.size == 1) {
                // Show single recipient without pie chart
                Text(
                    text = "Single recipient (pie chart needs 2+ items):",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                recipients.forEach { recipient ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = recipient.recipientName,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "UGX ${String.format("%.0f", recipient.totalAmount)}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            } else {
                Text(
                    text = "No expense data available",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun IncomeSourcesPieChart(
    todaySources: List<IncomeSourceBreakdown>,
    weekSources: List<IncomeSourceBreakdown>
) {
    var showWeekly by remember { mutableStateOf(false) }
    val sources = if (showWeekly) weekSources else todaySources

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Income Sources",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !showWeekly,
                    onClick = { showWeekly = false },
                    label = { Text("Today") }
                )
                FilterChip(
                    selected = showWeekly,
                    onClick = { showWeekly = true },
                    label = { Text("This Week") }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (sources.size >= 2) {
                val colors = listOf(
                    Color(0xFF66BB6A), Color(0xFF42A5F5), Color(0xFFAB47BC),
                    Color(0xFFFFCA28), Color(0xFF26A69A), Color(0xFFEF5350)
                )

                val pieData = sources.mapIndexed { index, source ->
                    Pie(
                        label = source.sourceName,
                        data = source.totalAmount,
                        color = colors[index % colors.size]
                    )
                }

                PieChart(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                    data = pieData
                )

                Spacer(modifier = Modifier.height(12.dp))

                sources.forEachIndexed { index, source ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .background(
                                        color = colors[index % colors.size],
                                        shape = RoundedCornerShape(4.dp)
                                    )
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = source.sourceName,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        Text(
                            text = "UGX ${String.format("%.0f", source.totalAmount)}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            } else if (sources.size == 1) {
                // Show single source without pie chart
                Text(
                    text = "Single income source (pie chart needs 2+ items):",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                sources.forEach { source ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = source.sourceName,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "UGX ${String.format("%.0f", source.totalAmount)}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            } else {
                Text(
                    text = "No income data available",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SpendingTrendChart(
    selectedPeriod: ChartPeriod,
    onPeriodChange: (ChartPeriod) -> Unit,
    todayIncomeStatement: IncomeStatement?,
    weekIncomeStatement: IncomeStatement?,
    monthIncomeStatement: IncomeStatement?,
    dashboardViewModel: DashboardViewModel = viewModel()
) {
    var dailyData by remember { mutableStateOf<List<Double>>(emptyList()) }
    var weeklyData by remember { mutableStateOf<List<Double>>(emptyList()) }
    var monthlyData by remember { mutableStateOf<List<Double>>(emptyList()) }

    // Load real data from database based on selected period
    LaunchedEffect(selectedPeriod) {
        withContext(Dispatchers.IO) {
            when (selectedPeriod) {
                ChartPeriod.DAILY -> {
                    dailyData = dashboardViewModel.getDailySpendingByHour()
                }
                ChartPeriod.WEEKLY -> {
                    weeklyData = dashboardViewModel.getWeeklySpendingByDay()
                }
                ChartPeriod.MONTHLY -> {
                    monthlyData = dashboardViewModel.getMonthlySpendingByDay()
                }
            }
        }
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Spending Trend",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(12.dp))

            // Period toggle buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ChartPeriod.values().forEach { period ->
                    FilterChip(
                        selected = selectedPeriod == period,
                        onClick = { onPeriodChange(period) },
                        label = {
                            Text(
                                text = when (period) {
                                    ChartPeriod.DAILY -> "Daily (Hours)"
                                    ChartPeriod.WEEKLY -> "Weekly (Days)"
                                    ChartPeriod.MONTHLY -> "Monthly (Days)"
                                }
                            )
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Use real chart data from database (not simulated)
            val chartData = when (selectedPeriod) {
                ChartPeriod.DAILY -> dailyData
                ChartPeriod.WEEKLY -> weeklyData
                ChartPeriod.MONTHLY -> monthlyData
            }

            if (chartData.isNotEmpty()) {
                LineChart(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                    data = listOf(
                        Line(
                            label = "Spending",
                            values = chartData,
                            color = SolidColor(MaterialTheme.colorScheme.primary)
                        )
                    )
                )

                Spacer(modifier = Modifier.height(8.dp))
                val subtitle = when (selectedPeriod) {
                    ChartPeriod.DAILY -> "24-hour spending breakdown for today"
                    ChartPeriod.WEEKLY -> "7-day spending pattern for this week"
                    ChartPeriod.MONTHLY -> "Monthly spending distribution"
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = "No spending data available for this period",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TransactionListCard(
    dashboardViewModel: DashboardViewModel = viewModel()
) {
    var showToday by remember { mutableStateOf(true) }
    var transactions by remember { mutableStateOf<List<com.ash.mindfulmetrics.data.model.TransactionDisplay>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    // Load transactions when period changes
    LaunchedEffect(showToday) {
        withContext(Dispatchers.IO) {
            isLoading = true
            val calendar = Calendar.getInstance()

            val endDate = System.currentTimeMillis()
            val startDate = if (showToday) {
                // Start of today
                calendar.set(Calendar.HOUR_OF_DAY, 0)
                calendar.set(Calendar.MINUTE, 0)
                calendar.set(Calendar.SECOND, 0)
                calendar.set(Calendar.MILLISECOND, 0)
                calendar.timeInMillis
            } else {
                // Start of this week (Monday)
                calendar.firstDayOfWeek = Calendar.MONDAY
                calendar.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
                calendar.set(Calendar.HOUR_OF_DAY, 0)
                calendar.set(Calendar.MINUTE, 0)
                calendar.set(Calendar.SECOND, 0)
                calendar.set(Calendar.MILLISECOND, 0)
                calendar.timeInMillis
            }

            transactions = dashboardViewModel.getTransactionsForPeriod(startDate, endDate)
            isLoading = false
        }
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header with period toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (showToday) "Today's Transactions" else "This Week's Transactions",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = showToday,
                        onClick = { showToday = true },
                        label = { Text("Today") }
                    )
                    FilterChip(
                        selected = !showToday,
                        onClick = { showToday = false },
                        label = { Text("Week") }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Transaction list or empty state
            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else if (transactions.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No transactions for this period",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    transactions.take(10).forEach { transaction ->
                        TransactionItem(transaction)
                    }
                    if (transactions.size > 10) {
                        Text(
                            text = "... and ${transactions.size - 10} more",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TransactionItem(transaction: com.ash.mindfulmetrics.data.model.TransactionDisplay) {
    val backgroundColor = when (transaction.transactionType) {
        com.ash.mindfulmetrics.data.model.TransactionType.INCOME ->
            Color(0xFF4CAF50).copy(alpha = 0.1f)  // Light green tint
        com.ash.mindfulmetrics.data.model.TransactionType.EXPENSE ->
            Color(0xFFF44336).copy(alpha = 0.1f)  // Light red tint
        else ->
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)  // Neutral tint
    }

    val iconColor = when (transaction.transactionType) {
        com.ash.mindfulmetrics.data.model.TransactionType.INCOME -> Color(0xFF4CAF50)
        com.ash.mindfulmetrics.data.model.TransactionType.EXPENSE -> Color(0xFFF44336)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val iconRotation = when (transaction.transactionType) {
        com.ash.mindfulmetrics.data.model.TransactionType.INCOME -> 0f    // ↑ up arrow
        com.ash.mindfulmetrics.data.model.TransactionType.EXPENSE -> 180f // ↓ down arrow
        else -> 90f // → right arrow for transfers
    }

    val amountPrefix = when (transaction.transactionType) {
        com.ash.mindfulmetrics.data.model.TransactionType.INCOME -> "+"
        com.ash.mindfulmetrics.data.model.TransactionType.EXPENSE -> "-"
        else -> ""
    }

    // Format timestamp
    val timeFormat = java.text.SimpleDateFormat("h:mm a", Locale.getDefault())
    val timeString = timeFormat.format(Date(transaction.transactionDate))

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = backgroundColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                // Icon
                Icon(
                    imageVector = Icons.Default.ArrowUpward,
                    contentDescription = transaction.transactionType.name,
                    tint = iconColor,
                    modifier = Modifier
                        .size(24.dp)
                        .graphicsLayer(rotationZ = iconRotation)
                )

                Column(modifier = Modifier.weight(1f)) {
                    // Description
                    Text(
                        text = transaction.description,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                    // Account flow
                    Text(
                        text = "${transaction.creditAccountName} → ${transaction.debitAccountName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                // Amount
                Text(
                    text = "$amountPrefix UGX ${String.format("%.0f", transaction.amount)}",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    color = iconColor
                )
                // Time
                Text(
                    text = timeString,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}