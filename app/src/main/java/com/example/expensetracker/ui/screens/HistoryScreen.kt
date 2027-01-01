package com.example.expensetracker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import com.example.expensetracker.model.ExpenseCategory
import com.example.expensetracker.model.ExpenseTransaction
import com.example.expensetracker.model.ExpenseUiState
import com.example.expensetracker.model.HistoryPeriod
import com.example.expensetracker.model.TransactionFilter
import com.example.expensetracker.model.TransactionType
import com.example.expensetracker.model.filterTransactionsForMonth
import com.example.expensetracker.model.filterTransactionsForYear
import com.example.expensetracker.model.formatCurrency
import com.example.expensetracker.model.groupTransactionsByDate
import com.example.expensetracker.ui.components.EmptyStateCard
import com.example.expensetracker.ui.components.MonthSelectorBar
import com.example.expensetracker.ui.components.TransactionRow
import com.example.expensetracker.ui.theme.ExpenseRed
import com.example.expensetracker.ui.theme.IncomeGreen
import com.example.expensetracker.ui.theme.InvestBlue

@Composable
fun HistoryScreen(
    uiState: ExpenseUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onShiftYear: (Int) -> Unit,
    onEditTransaction: (ExpenseTransaction) -> Unit,
    onExportCsv: () -> Unit,
    modifier: Modifier = Modifier
) {
    var historyPeriod by remember { mutableStateOf(HistoryPeriod.MONTH) }
    var searchQuery by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf(TransactionFilter.ALL) }
    var selectedCategory by remember { mutableStateOf<ExpenseCategory?>(null) }

    val periodTransactions = remember(uiState.transactions, historyPeriod, uiState.selectedMonth) {
        when (historyPeriod) {
            HistoryPeriod.MONTH -> filterTransactionsForMonth(uiState.transactions, uiState.selectedMonth)
            HistoryPeriod.YEAR -> filterTransactionsForYear(uiState.transactions, uiState.selectedMonth.year)
        }
    }

    val availableCategories = remember(periodTransactions, typeFilter) {
        periodTransactions
            .filter {
                when (typeFilter) {
                    TransactionFilter.ALL -> true
                    TransactionFilter.EXPENSE -> it.type == TransactionType.EXPENSE
                    TransactionFilter.INVESTMENT -> it.type == TransactionType.INVESTMENT
                    TransactionFilter.INCOME -> it.type == TransactionType.INCOME
                }
            }
            .map { it.category }
            .distinct()
    }

    val filteredTransactions = remember(periodTransactions, searchQuery, typeFilter, selectedCategory) {
        val q = searchQuery.trim().lowercase()
        periodTransactions.filter { tx ->
            val matchesType = when (typeFilter) {
                TransactionFilter.ALL -> true
                TransactionFilter.EXPENSE -> tx.type == TransactionType.EXPENSE
                TransactionFilter.INVESTMENT -> tx.type == TransactionType.INVESTMENT
                TransactionFilter.INCOME -> tx.type == TransactionType.INCOME
            }
            val matchesCat = selectedCategory == null || tx.category == selectedCategory
            val matchesQuery = q.isEmpty() ||
                tx.title.lowercase().contains(q) ||
                tx.note.lowercase().contains(q) ||
                tx.category.label.lowercase().contains(q) ||
                tx.paymentMethod.label.lowercase().contains(q) ||
                tx.type.label.lowercase().contains(q)
            matchesType && matchesCat && matchesQuery
        }
    }

    val groups = remember(filteredTransactions) {
        groupTransactionsByDate(filteredTransactions)
    }

    val filteredExpense = filteredTransactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountMinor }
    val filteredInvest = filteredTransactions.filter { it.type == TransactionType.INVESTMENT }.sumOf { it.amountMinor }
    val filteredIncome = filteredTransactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amountMinor }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "History",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${filteredTransactions.size} entries · ${if (historyPeriod == HistoryPeriod.MONTH) "Monthly" else "Yearly"} view",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onExportCsv,
                    enabled = uiState.transactions.isNotEmpty()
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_share),
                        contentDescription = "Export CSV",
                        tint = if (uiState.transactions.isNotEmpty()) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        }
                    )
                }
            }
        }

        // Monthly / Yearly toggle
        item {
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
                    HistoryPeriod.entries.forEach { option ->
                        val selected = historyPeriod == option
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.surface else Color.Transparent
                                )
                                .clickable { historyPeriod = option }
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
        }

        // Month or Year picker + Summary Totals
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (historyPeriod == HistoryPeriod.MONTH) {
                    MonthSelectorBar(
                        selectedMonth = uiState.selectedMonth,
                        onPreviousMonth = onPreviousMonth,
                        onNextMonth = onNextMonth
                    )
                } else {
                    Surface(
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

                Column(horizontalAlignment = Alignment.End) {
                    if (filteredExpense > 0L) {
                        Text(
                            text = "-${formatCurrency(filteredExpense, uiState.currency)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = ExpenseRed
                        )
                    }
                    if (filteredInvest > 0L) {
                        Text(
                            text = "Inv ${formatCurrency(filteredInvest, uiState.currency)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = InvestBlue
                        )
                    }
                    if (filteredIncome > 0L) {
                        Text(
                            text = formatCurrency(filteredIncome, uiState.currency, showPlusSign = true),
                            style = MaterialTheme.typography.labelSmall,
                            color = IncomeGreen
                        )
                    }
                }
            }
        }

        // Search input
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search Car EMI, Gold, SIP, UPI...") },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_search),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_close),
                                contentDescription = "Clear search",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Type & Category Filter Chips
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TransactionFilter.entries.forEach { option ->
                        FilterChip(
                            selected = typeFilter == option,
                            onClick = {
                                typeFilter = option
                                if (selectedCategory != null &&
                                    ((option == TransactionFilter.EXPENSE && selectedCategory?.type != TransactionType.EXPENSE) ||
                                        (option == TransactionFilter.INVESTMENT && selectedCategory?.type != TransactionType.INVESTMENT) ||
                                        (option == TransactionFilter.INCOME && selectedCategory?.type != TransactionType.INCOME))
                                ) {
                                    selectedCategory = null
                                }
                            },
                            label = { Text(option.label) }
                        )
                    }
                }

                if (availableCategories.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        availableCategories.forEach { cat ->
                            val selected = selectedCategory == cat
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedCategory = if (selected) null else cat
                                },
                                leadingIcon = {
                                    Icon(
                                        painter = painterResource(cat.iconRes),
                                        contentDescription = null,
                                        tint = cat.color,
                                        modifier = Modifier.size(15.dp)
                                    )
                                },
                                label = { Text(cat.label) }
                            )
                        }
                    }
                }
            }
        }

        if (groups.isEmpty()) {
            item {
                EmptyStateCard(
                    title = if (periodTransactions.isEmpty()) {
                        "No records for this ${if (historyPeriod == HistoryPeriod.MONTH) "month" else "year"}"
                    } else {
                        "No matching entries"
                    },
                    subtitle = if (periodTransactions.isEmpty()) {
                        "Your expenses, Car EMI, Gold, investments, and income will show up here grouped by date."
                    } else {
                        "Try clearing your search text or category filters."
                    },
                    iconRes = R.drawable.ic_nav_history
                )
            }
        } else {
            items(groups, key = { it.dayStartMillis }) { group ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = group.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatCurrency(group.netMinor, uiState.currency, showPlusSign = group.netMinor > 0),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = when {
                                group.netMinor > 0 -> IncomeGreen
                                group.netMinor < 0 -> MaterialTheme.colorScheme.onSurface
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            group.transactions.forEachIndexed { idx, tx ->
                                TransactionRow(
                                    transaction = tx,
                                    currency = uiState.currency,
                                    onClick = { onEditTransaction(tx) }
                                )
                                if (idx < group.transactions.lastIndex) {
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
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}
