package com.example.expensetracker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import com.example.expensetracker.model.openingBalanceMinor
import com.example.expensetracker.model.storageKey
import com.example.expensetracker.model.formatMonthLabel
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.expensetracker.R
import com.example.expensetracker.model.ExpenseCategory
import com.example.expensetracker.model.ExpenseTransaction
import com.example.expensetracker.model.ExpenseUiState
import com.example.expensetracker.model.LoanRecord
import com.example.expensetracker.model.PlannedItem
import com.example.expensetracker.model.TransactionType
import com.example.expensetracker.model.computeMonthSummary
import com.example.expensetracker.model.filterTransactionsForMonth
import com.example.expensetracker.model.formatCurrency
import com.example.expensetracker.model.formatDayHeaderLabel
import com.example.expensetracker.model.formatDayOrdinal
import com.example.expensetracker.model.formatTime
import com.example.expensetracker.model.isPlannedItemLoggedInMonth
import com.example.expensetracker.model.startOfDayMillis
import com.example.expensetracker.ui.components.BudgetProgressBar
import com.example.expensetracker.ui.components.CategoryIconBadge
import com.example.expensetracker.ui.components.EmptyStateCard
import com.example.expensetracker.ui.components.MonthSelectorBar
import com.example.expensetracker.ui.components.QuickStatCard
import com.example.expensetracker.ui.components.TransactionRow
import com.example.expensetracker.ui.theme.ExpenseRed
import com.example.expensetracker.ui.theme.HeroEnd
import com.example.expensetracker.ui.theme.HeroEndDark
import com.example.expensetracker.ui.theme.HeroStart
import com.example.expensetracker.ui.theme.HeroStartDark
import com.example.expensetracker.ui.theme.IncomeGreen
import com.example.expensetracker.ui.theme.InvestBlue
import com.example.expensetracker.ui.theme.WarningAmber
import java.util.Calendar

@Composable
fun HomeScreen(
    uiState: ExpenseUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onCarryChange: (String, Boolean) -> Unit,
    onQuickAddCategory: (ExpenseCategory, TransactionType) -> Unit,
    onEditTransaction: (ExpenseTransaction) -> Unit,
    onLogPlannedItem: (PlannedItem) -> Unit,
    onMarkLoanPaidBack: (LoanRecord) -> Unit,
    onOpenLoans: () -> Unit,
    onSeeAllHistory: () -> Unit,
    onOpenBudget: () -> Unit,
    onRestoreBackup: () -> Unit,
    onLoadSampleData: () -> Unit,
    modifier: Modifier = Modifier
) {
    val monthTransactions = remember(uiState.transactions, uiState.selectedMonth) {
        filterTransactionsForMonth(uiState.transactions, uiState.selectedMonth)
    }
    val summary = remember(monthTransactions, uiState.selectedMonth) {
        computeMonthSummary(monthTransactions, uiState.selectedMonth)
    }
    val opening = remember(uiState.transactions, uiState.selectedMonth, uiState.carryMonths) {
        openingBalanceMinor(uiState.transactions, uiState.selectedMonth, uiState.carryMonths)
    }
    val leftover = opening + summary.netMinor
    val recentTransactions = remember(monthTransactions) {
        monthTransactions.sortedByDescending { it.timestampMillis }.take(8)
    }
    val pendingPlans = remember(uiState.plannedItems, monthTransactions) {
        uiState.plannedItems.filterNot { isPlannedItemLoggedInMonth(it, monthTransactions) }
    }
    val pendingLoans = remember(uiState.loans) {
        uiState.loans.filter { !it.isPaidBack }.sortedByDescending { it.lentDateMillis }
    }
    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 4..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            else -> "Good evening"
        }
    }
    val dark = isSystemInDarkTheme()
    val heroGradient = Brush.linearGradient(
        colors = if (dark) listOf(HeroStartDark, HeroEndDark) else listOf(HeroStart, HeroEnd)
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header + Month Picker
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = greeting,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Daily Ledger",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                MonthSelectorBar(
                    selectedMonth = uiState.selectedMonth,
                    onPreviousMonth = onPreviousMonth,
                    onNextMonth = onNextMonth
                )
            }
        }

        // Hero Monthly Summary Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(heroGradient)
                    .padding(20.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Spent this month",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = formatCurrency(summary.totalExpenseMinor, uiState.currency),
                        style = MaterialTheme.typography.displaySmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Income | Invested | Leftover split row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.11f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Income",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                            Text(
                                text = formatCurrency(summary.totalIncomeMinor, uiState.currency),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF7CF2CB),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Invested",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                            Text(
                                text = formatCurrency(summary.totalInvestmentMinor, uiState.currency),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFAAC4FF),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                text = "Leftover",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                            Text(
                                text = formatCurrency(leftover, uiState.currency, showPlusSign = leftover > 0),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (leftover >= 0) Color.White else Color(0xFFFF9AA3),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    if (opening > 0) {
                        Text("Carried in: ${formatCurrency(opening, uiState.currency)}",
                            color = Color.White, style = MaterialTheme.typography.bodySmall)
                    }
                    val key = uiState.selectedMonth.storageKey
                    val carrying = key in uiState.carryMonths
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Carry leftover to ${formatMonthLabel(uiState.selectedMonth.shifted(1))}",
                            modifier = Modifier.weight(1f),
                            color = Color.White, style = MaterialTheme.typography.bodyMedium
                        )
                        androidx.compose.material3.Switch(
                            checked = carrying,
                            enabled = carrying || leftover > 0,
                            onCheckedChange = { onCarryChange(key, it) }
                        )
                    }

                    // Budget Bar inside Hero Card
                    if (uiState.monthlyBudgetMinor > 0L) {
                        val progress = summary.totalExpenseMinor.toFloat() / uiState.monthlyBudgetMinor.toFloat()
                        val remaining = uiState.monthlyBudgetMinor - summary.totalExpenseMinor
                        val barColor = when {
                            progress >= 1f -> Color(0xFFFF7A85)
                            progress >= 0.8f -> Color(0xFFFFC857)
                            else -> Color(0xFF62E3B8)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenBudget),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (remaining >= 0) {
                                    "${formatCurrency(remaining, uiState.currency)} left of ${formatCurrency(uiState.monthlyBudgetMinor, uiState.currency)}"
                                } else {
                                    "Over budget by ${formatCurrency(-remaining, uiState.currency)}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.9f)
                            )
                            Text(
                                text = "${(progress * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = barColor
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        BudgetProgressBar(
                            progress = progress,
                            height = 7.dp,
                            trackColor = Color.White.copy(alpha = 0.18f),
                            overrideBarColor = barColor
                        )
                        if (remaining > 0 && summary.daysRemainingInMonth > 0) {
                            Spacer(modifier = Modifier.height(6.dp))
                            val dailySafe = remaining / summary.daysRemainingInMonth
                            Text(
                                text = "Safe to spend: ${formatCurrency(dailySafe, uiState.currency)}/day (${summary.daysRemainingInMonth}d left)",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onOpenBudget)
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Set up monthly budget, EMIs, Gold & SIP plans",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.8f)
                            )
                            Icon(
                                painter = painterResource(R.drawable.ic_chevron_right),
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.8f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        // Quick Stat Pills
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickStatCard(
                    label = "Today",
                    value = formatCurrency(summary.todayExpenseMinor, uiState.currency),
                    accentColor = ExpenseRed,
                    modifier = Modifier.weight(1f)
                )
                QuickStatCard(
                    label = "Invested",
                    value = formatCurrency(summary.totalInvestmentMinor, uiState.currency),
                    accentColor = InvestBlue,
                    modifier = Modifier.weight(1f)
                )
                QuickStatCard(
                    label = "Daily avg",
                    value = formatCurrency(summary.dailyAverageMinor, uiState.currency),
                    accentColor = IncomeGreen,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Pending Monthly Plans Strip (Car EMI, Gold, SIPs)
        if (pendingPlans.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(vertical = 12.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Due this month (${pendingPlans.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            TextButton(
                                onClick = onOpenBudget,
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                            ) {
                                Text("Manage")
                            }
                        }
                        pendingPlans.take(3).forEachIndexed { idx, plan ->
                            val isInvest = plan.type == TransactionType.INVESTMENT
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CategoryIconBadge(
                                    category = plan.category,
                                    size = 38.dp,
                                    iconSize = 18.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = plan.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${formatCurrency(plan.amountMinor, uiState.currency)} · Due ${formatDayOrdinal(plan.dayOfMonth)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                FilledTonalButton(
                                    onClick = { onLogPlannedItem(plan) },
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = (if (isInvest) InvestBlue else MaterialTheme.colorScheme.primary).copy(alpha = 0.14f),
                                        contentColor = if (isInvest) InvestBlue else MaterialTheme.colorScheme.primary
                                    )
                                ) {
                                    Text(
                                        text = if (isInvest) "Invest" else "Log",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                            if (idx < pendingPlans.take(3).lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 64.dp, end = 14.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Always-Complete Unpaid Loans Card (never filtered by month)
        if (pendingLoans.isNotEmpty()) {
            item {
                val totalLentPending = pendingLoans.sumOf { it.amountMinor }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(vertical = 12.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Loans pending (${pendingLoans.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${formatCurrency(totalLentPending, uiState.currency)} to receive",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = WarningAmber,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            TextButton(
                                onClick = onOpenLoans,
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                            ) {
                                Text("Manage")
                            }
                        }
                        pendingLoans.forEachIndexed { idx, loan ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onOpenLoans)
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = loan.borrowerName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = formatCurrency(loan.amountMinor, uiState.currency),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                FilledTonalButton(
                                    onClick = { onMarkLoanPaidBack(loan) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = IncomeGreen.copy(alpha = 0.14f),
                                        contentColor = IncomeGreen
                                    )
                                ) {
                                    Text("Paid back", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            if (idx < pendingLoans.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Quick Add Strip
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Quick add",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExpenseCategory.quickAddCategories.forEach { cat ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 1.dp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onQuickAddCategory(cat, TransactionType.EXPENSE) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Icon(
                                    painter = painterResource(cat.iconRes),
                                    contentDescription = null,
                                    tint = cat.color,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = cat.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = InvestBlue.copy(alpha = 0.14f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onQuickAddCategory(ExpenseCategory.MUTUAL_FUNDS, TransactionType.INVESTMENT) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_add),
                                contentDescription = null,
                                tint = InvestBlue,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Invest",
                                style = MaterialTheme.typography.labelMedium,
                                color = InvestBlue,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = IncomeGreen.copy(alpha = 0.14f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onQuickAddCategory(ExpenseCategory.SALARY, TransactionType.INCOME) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_add),
                                contentDescription = null,
                                tint = IncomeGreen,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Income",
                                style = MaterialTheme.typography.labelMedium,
                                color = IncomeGreen,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // Recent Entries Section
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent entries",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (monthTransactions.isNotEmpty()) {
                    TextButton(
                        onClick = onSeeAllHistory,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text("See all (${monthTransactions.size})")
                    }
                }
            }
        }

        if (recentTransactions.isEmpty()) {
            item {
                EmptyStateCard(
                    title = if (uiState.transactions.isEmpty()) "Start tracking today" else "No entries this month",
                    subtitle = if (uiState.transactions.isEmpty()) {
                        "Track daily expenses, Car EMI, Gold, and investments in ₹. Everything stays privately on your device."
                    } else {
                        "Add a new transaction or switch to another month."
                    },
                    iconRes = R.drawable.ic_nav_budget,
                    primaryActionLabel = "Add expense",
                    onPrimaryAction = { onQuickAddCategory(ExpenseCategory.FOOD, TransactionType.EXPENSE) },
                    secondaryActionLabel = if (uiState.transactions.isEmpty()) "Restore backup" else null,
                    onSecondaryAction = if (uiState.transactions.isEmpty()) onRestoreBackup else null
                )
                if (uiState.canLoadDemo) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        TextButton(onClick = onLoadSampleData) {
                            Text("Or load demo entries")
                        }
                    }
                }
            }
        } else {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        recentTransactions.forEachIndexed { index, tx ->
                            val dayLabel = formatDayHeaderLabel(startOfDayMillis(tx.timestampMillis))
                            val prefix = if (tx.type == TransactionType.INVESTMENT) "Invest · " else ""
                            TransactionRow(
                                transaction = tx,
                                currency = uiState.currency,
                                subtitleOverride = "$prefix${tx.category.label} · $dayLabel, ${formatTime(tx.timestampMillis)}",
                                onClick = { onEditTransaction(tx) }
                            )
                            if (index < recentTransactions.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 68.dp, end = 14.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}
