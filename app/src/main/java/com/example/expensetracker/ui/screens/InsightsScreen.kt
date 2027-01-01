package com.example.expensetracker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.expensetracker.R
import com.example.expensetracker.model.ExpenseUiState
import com.example.expensetracker.model.InsightsPeriod
import com.example.expensetracker.model.TransactionType
import com.example.expensetracker.model.buildPeriodChartPoints
import com.example.expensetracker.model.computeCategoryBreakdown
import com.example.expensetracker.model.computePaymentBreakdown
import com.example.expensetracker.model.filterTransactionsForPeriod
import com.example.expensetracker.model.formatCurrency
import com.example.expensetracker.ui.components.BudgetProgressBar
import com.example.expensetracker.ui.components.CategoryDonutChart
import com.example.expensetracker.ui.components.CategoryIconBadge
import com.example.expensetracker.ui.components.EmptyStateCard
import com.example.expensetracker.ui.components.IncomeExpenseComparisonBar
import com.example.expensetracker.ui.components.MonthSelectorBar
import com.example.expensetracker.ui.components.SpendingBarChart
import com.example.expensetracker.ui.theme.ExpenseRed
import com.example.expensetracker.ui.theme.IncomeGreen
import com.example.expensetracker.ui.theme.InvestBlue

@Composable
fun InsightsScreen(
    uiState: ExpenseUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onShiftYear: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var period by remember { mutableStateOf(InsightsPeriod.MONTH) }
    var selectedBarIndex by remember(period, uiState.selectedMonth) { mutableStateOf<Int?>(null) }

    val periodTransactions = remember(uiState.transactions, period, uiState.selectedMonth) {
        filterTransactionsForPeriod(uiState.transactions, period, uiState.selectedMonth)
    }
    val totalExpense = remember(periodTransactions) {
        periodTransactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountMinor }
    }
    val totalInvestment = remember(periodTransactions) {
        periodTransactions.filter { it.type == TransactionType.INVESTMENT }.sumOf { it.amountMinor }
    }
    val totalIncome = remember(periodTransactions) {
        periodTransactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amountMinor }
    }
    val chartPoints = remember(uiState.transactions, period, uiState.selectedMonth) {
        buildPeriodChartPoints(uiState.transactions, period, uiState.selectedMonth)
    }
    val categoryBreakdown = remember(periodTransactions) {
        computeCategoryBreakdown(periodTransactions, TransactionType.EXPENSE)
    }
    val investmentBreakdown = remember(periodTransactions) {
        computeCategoryBreakdown(periodTransactions, TransactionType.INVESTMENT)
    }
    val paymentBreakdown = remember(periodTransactions) {
        computePaymentBreakdown(periodTransactions, TransactionType.EXPENSE)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Insights",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // Period Switcher + Date Control
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        InsightsPeriod.entries.forEach { option ->
                            val selected = period == option
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.surface else Color.Transparent
                                    )
                                    .clickable { period = option }
                                    .padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }

                when (period) {
                    InsightsPeriod.WEEK -> Text(
                        text = "Last 7 days",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    InsightsPeriod.MONTH -> MonthSelectorBar(
                        selectedMonth = uiState.selectedMonth,
                        onPreviousMonth = onPreviousMonth,
                        onNextMonth = onNextMonth
                    )
                    InsightsPeriod.YEAR -> Surface(
                        shape = RoundedCornerShape(percent = 50),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { onShiftYear(-1) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_chevron_left),
                                    contentDescription = "Previous year",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = uiState.selectedMonth.year.toString(),
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(horizontal = 10.dp)
                            )
                            IconButton(
                                onClick = { onShiftYear(1) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_chevron_right),
                                    contentDescription = "Next year",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (periodTransactions.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No spending or investment data yet",
                    subtitle = "Add expenses, Car EMI, Gold, or investments to unlock trends and portfolio breakdowns.",
                    iconRes = R.drawable.ic_nav_insights
                )
            }
        } else {
            // Spending Trend Bar Chart
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = "Spending trend",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Tap any bar to inspect",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        SpendingBarChart(
                            points = chartPoints,
                            selectedIndex = selectedBarIndex,
                            onSelectIndex = { idx ->
                                selectedBarIndex = if (selectedBarIndex == idx) null else idx
                            },
                            currency = uiState.currency
                        )
                    }
                }
            }

            // Cash flow comparison (Income | Invested | Expenses)
            item {
                val savingsRatePct = if (totalIncome > 0L) {
                    (((totalIncome - totalExpense).toDouble() / totalIncome.toDouble()) * 100.0).toInt()
                } else {
                    0
                }
                val allTimeInvested = remember(uiState.transactions) {
                    uiState.transactions.filter { it.type == TransactionType.INVESTMENT }.sumOf { it.amountMinor }
                }
                val topCategory = categoryBreakdown.firstOrNull()

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = "Financial health",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        IncomeExpenseComparisonBar(
                            incomeMinor = totalIncome,
                            expenseMinor = totalExpense,
                            investmentMinor = totalInvestment,
                            currency = uiState.currency
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "Savings rate",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = if (totalIncome > 0L) "$savingsRatePct%" else "—",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = when {
                                            totalIncome <= 0L -> MaterialTheme.colorScheme.onSurface
                                            savingsRatePct >= 20 -> IncomeGreen
                                            else -> ExpenseRed
                                        }
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "All-time invested",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = formatCurrency(allTimeInvested, uiState.currency),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = InvestBlue,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        if (topCategory != null) {
                            Text(
                                text = "Top spend: ${topCategory.category.label} (${formatCurrency(topCategory.amountMinor, uiState.currency)} · ${(topCategory.share * 100).toInt()}%)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Investments Breakdown Donut + List
            if (investmentBreakdown.isNotEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Text(
                                text = "Investments",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                CategoryDonutChart(
                                    items = investmentBreakdown,
                                    totalAmountMinor = totalInvestment,
                                    currency = uiState.currency,
                                    centerLabel = "Total invested"
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                investmentBreakdown.forEach { item ->
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            CategoryIconBadge(
                                                category = item.category,
                                                size = 36.dp,
                                                iconSize = 18.dp
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = item.category.label,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = "${item.transactionCount} ${if (item.transactionCount == 1) "entry" else "entries"} · ${(item.share * 100).toInt()}%",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Text(
                                                text = formatCurrency(item.amountMinor, uiState.currency),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        BudgetProgressBar(
                                            progress = item.share,
                                            height = 6.dp,
                                            overrideBarColor = item.category.color
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Spending by Category Donut + Ranked List
            if (categoryBreakdown.isNotEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Text(
                                text = "Expenses by category",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                CategoryDonutChart(
                                    items = categoryBreakdown,
                                    totalAmountMinor = totalExpense,
                                    currency = uiState.currency
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                categoryBreakdown.forEach { item ->
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            CategoryIconBadge(
                                                category = item.category,
                                                size = 36.dp,
                                                iconSize = 18.dp
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = item.category.label,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = "${item.transactionCount} ${if (item.transactionCount == 1) "entry" else "entries"} · ${(item.share * 100).toInt()}%",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Text(
                                                text = formatCurrency(item.amountMinor, uiState.currency),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        BudgetProgressBar(
                                            progress = item.share,
                                            height = 6.dp,
                                            overrideBarColor = item.category.color
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Payment Method Breakdown
            if (paymentBreakdown.isNotEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Expenses by payment method",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            paymentBreakdown.forEach { item ->
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${item.method.label} (${item.transactionCount})",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${formatCurrency(item.amountMinor, uiState.currency)} · ${(item.share * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    BudgetProgressBar(
                                        progress = item.share,
                                        height = 6.dp,
                                        overrideBarColor = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}
