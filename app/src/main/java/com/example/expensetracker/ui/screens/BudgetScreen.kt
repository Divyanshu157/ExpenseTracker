package com.example.expensetracker.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.expensetracker.R
import com.example.expensetracker.model.AppCurrency
import com.example.expensetracker.model.AppThemeMode
import com.example.expensetracker.model.ExpenseCategory
import com.example.expensetracker.model.ExpenseUiState
import com.example.expensetracker.model.PlannedItem
import com.example.expensetracker.model.TransactionType
import com.example.expensetracker.model.computeMonthSummary
import com.example.expensetracker.model.filterTransactionsForMonth
import com.example.expensetracker.model.formatCurrency
import com.example.expensetracker.model.formatDayOrdinal
import com.example.expensetracker.model.isPlannedItemLoggedInMonth
import com.example.expensetracker.model.minorToEditableString
import com.example.expensetracker.model.parseAmountToMinor
import com.example.expensetracker.ui.components.BudgetProgressBar
import com.example.expensetracker.ui.components.CategoryIconBadge
import com.example.expensetracker.ui.components.MonthSelectorBar
import com.example.expensetracker.ui.theme.ExpenseRed
import com.example.expensetracker.ui.theme.IncomeGreen
import com.example.expensetracker.ui.theme.InvestBlue
import com.example.expensetracker.ui.theme.WarningAmber

@Composable
fun BudgetScreen(
    uiState: ExpenseUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onAddPlannedItem: (ExpenseCategory, TransactionType, String) -> Unit,
    onEditPlannedItem: (PlannedItem) -> Unit,
    onLogPlannedItem: (PlannedItem) -> Unit,
    onSetMonthlyBudget: (Long) -> Unit,
    onSetCategoryBudget: (ExpenseCategory, Long) -> Unit,
    onSetCurrency: (AppCurrency) -> Unit,
    onSetThemeMode: (AppThemeMode) -> Unit,
    onBiometricChange: (Boolean) -> Unit,
    onRequestTogglePinLock: (Boolean) -> Unit,
    onRequestToggleDailyReminder: (Boolean) -> Unit,
    onRequestTogglePaymentDetect: (Boolean) -> Unit,
    onBackupJson: () -> Unit,
    onShareFullBackup: () -> Unit,
    onSaveMonthlyBackups: () -> Unit,
    onPickBackupFolder: () -> Unit,
    onToggleAutoMonthlyBackup: (Boolean) -> Unit,
    onRestoreJson: () -> Unit,
    onRestoreFolder: () -> Unit,
    onExportCsv: () -> Unit,
    onLoadSampleData: () -> Unit,
    onUndoDemo: () -> Unit,
    onClearAllData: () -> Unit,
    onResetAllData: () -> Unit,
    modifier: Modifier = Modifier
) {
    val monthTransactions = remember(uiState.transactions, uiState.selectedMonth) {
        filterTransactionsForMonth(uiState.transactions, uiState.selectedMonth)
    }
    val summary = remember(monthTransactions, uiState.selectedMonth) {
        computeMonthSummary(monthTransactions, uiState.selectedMonth)
    }
    val spentByCategory = remember(monthTransactions) {
        monthTransactions
            .filter { it.type == TransactionType.EXPENSE }
            .groupBy { it.category }
            .mapValues { (_, items) -> items.sumOf { it.amountMinor } }
    }

    var showMonthlyBudgetDialog by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<ExpenseCategory?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showMovePhoneDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                MonthSelectorBar(
                    selectedMonth = uiState.selectedMonth,
                    onPreviousMonth = onPreviousMonth,
                    onNextMonth = onNextMonth
                )
            }
        }

        // Monthly Plans Card (Car EMI, Gold, SIPs, Recurring)
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(vertical = 14.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Monthly plans",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Car EMI, Gold EMI, Other EMIs & SIPs",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = { onAddPlannedItem(ExpenseCategory.CAR_EMI, TransactionType.EXPENSE, "") }
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_add),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add")
                        }
                    }

                    // Quick setup presets for Car EMI, Gold, SIP
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AssistChip(
                            onClick = {
                                onAddPlannedItem(ExpenseCategory.CAR_EMI, TransactionType.EXPENSE, "Car EMI")
                            },
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(R.drawable.ic_cat_car_emi),
                                    contentDescription = null,
                                    tint = ExpenseCategory.CAR_EMI.color,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text("+ Car EMI") }
                        )
                        AssistChip(
                            onClick = {
                                onAddPlannedItem(ExpenseCategory.OTHER_EMI, TransactionType.EXPENSE, "")
                            },
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(R.drawable.ic_cat_emi),
                                    contentDescription = null,
                                    tint = ExpenseCategory.OTHER_EMI.color,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text("+ Other EMI") }
                        )
                        AssistChip(
                            onClick = {
                                onAddPlannedItem(ExpenseCategory.GOLD_EMI, TransactionType.EXPENSE, "Gold EMI")
                            },
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(R.drawable.ic_cat_gold),
                                    contentDescription = null,
                                    tint = ExpenseCategory.GOLD_EMI.color,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text("+ Gold EMI") }
                        )
                        AssistChip(
                            onClick = {
                                onAddPlannedItem(ExpenseCategory.GOLD, TransactionType.EXPENSE, "Gold Savings")
                            },
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(R.drawable.ic_cat_gold),
                                    contentDescription = null,
                                    tint = ExpenseCategory.GOLD.color,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text("+ Gold") }
                        )
                        AssistChip(
                            onClick = {
                                onAddPlannedItem(ExpenseCategory.MUTUAL_FUNDS, TransactionType.INVESTMENT, "Monthly SIP")
                            },
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(R.drawable.ic_cat_mutual_fund),
                                    contentDescription = null,
                                    tint = InvestBlue,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text("+ SIP Invest") }
                        )
                    }

                    if (uiState.plannedItems.isEmpty()) {
                        Text(
                            text = "Tap a preset above to set up recurring Car EMI, Gold, or SIP amounts for 1-tap monthly logging.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                        )
                    } else {
                        val totalPlannedExpense = uiState.plannedItems
                            .filter { it.type == TransactionType.EXPENSE }
                            .sumOf { it.amountMinor }
                        val totalPlannedInvest = uiState.plannedItems
                            .filter { it.type == TransactionType.INVESTMENT }
                            .sumOf { it.amountMinor }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (totalPlannedExpense > 0L) {
                                Text(
                                    text = "Fixed: ${formatCurrency(totalPlannedExpense, uiState.currency)}/mo",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ExpenseRed,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            if (totalPlannedInvest > 0L) {
                                Text(
                                    text = "Invest: ${formatCurrency(totalPlannedInvest, uiState.currency)}/mo",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InvestBlue,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        uiState.plannedItems.forEachIndexed { idx, plan ->
                            val isLogged = isPlannedItemLoggedInMonth(plan, monthTransactions)
                            val isInvest = plan.type == TransactionType.INVESTMENT
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onEditPlannedItem(plan) }
                                    .padding(horizontal = 18.dp, vertical = 10.dp),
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
                                        text = "${formatCurrency(plan.amountMinor, uiState.currency)} · ${formatDayOrdinal(plan.dayOfMonth)} · ${plan.paymentMethod.label}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                if (isLogged) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_check),
                                            contentDescription = "Logged",
                                            tint = IncomeGreen,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Done",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = IncomeGreen,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                } else {
                                    FilledTonalButton(
                                        onClick = { onLogPlannedItem(plan) },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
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
                            }
                            if (idx < uiState.plannedItems.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 68.dp, end = 18.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Overall Monthly Expense Budget Card
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Monthly expense limit",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (uiState.monthlyBudgetMinor > 0L) {
                                    formatCurrency(uiState.monthlyBudgetMinor, uiState.currency)
                                } else {
                                    "Not set"
                                },
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        TextButton(onClick = { showMonthlyBudgetDialog = true }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_edit),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (uiState.monthlyBudgetMinor > 0L) "Edit" else "Set limit")
                        }
                    }

                    if (uiState.monthlyBudgetMinor > 0L) {
                        val progress = summary.totalExpenseMinor.toFloat() / uiState.monthlyBudgetMinor.toFloat()
                        val remaining = uiState.monthlyBudgetMinor - summary.totalExpenseMinor
                        Spacer(modifier = Modifier.height(12.dp))
                        BudgetProgressBar(progress = progress, height = 10.dp)
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Spent ${formatCurrency(summary.totalExpenseMinor, uiState.currency)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (remaining >= 0) {
                                    "${formatCurrency(remaining, uiState.currency)} remaining"
                                } else {
                                    "Over by ${formatCurrency(-remaining, uiState.currency)}"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = when {
                                    remaining < 0 -> ExpenseRed
                                    progress >= 0.8f -> WarningAmber
                                    else -> IncomeGreen
                                }
                            )
                        }
                        if (remaining > 0 && summary.daysRemainingInMonth > 0) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Daily allowance: ${formatCurrency(remaining / summary.daysRemainingInMonth, uiState.currency)}/day for ${summary.daysRemainingInMonth} remaining days",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Set a target to see your live spending pace and safe daily allowance.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Category Budgets Card
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(vertical = 14.dp)) {
                    Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                        Text(
                            text = "Category limits",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Tap any category (including Car EMI, Other EMI & Gold) to set a cap",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))

                    val orderedCategories = remember(uiState.categoryBudgetsMinor, spentByCategory) {
                        ExpenseCategory.expenseCategories.sortedWith(
                            compareByDescending<ExpenseCategory> { uiState.categoryBudgetsMinor.containsKey(it) }
                                .thenByDescending {
                                    it == ExpenseCategory.CAR_EMI ||
                                        it == ExpenseCategory.GOLD_EMI ||
                                        it == ExpenseCategory.OTHER_EMI ||
                                        it == ExpenseCategory.GOLD
                                }
                                .thenByDescending { spentByCategory[it] ?: 0L }
                        )
                    }

                    orderedCategories.forEachIndexed { idx, category ->
                        val cap = uiState.categoryBudgetsMinor[category] ?: 0L
                        val spent = spentByCategory[category] ?: 0L
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { editingCategory = category }
                                .padding(horizontal = 18.dp, vertical = 11.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CategoryIconBadge(
                                    category = category,
                                    size = 38.dp,
                                    iconSize = 19.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = category.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (cap > 0L) {
                                            "${formatCurrency(spent, uiState.currency)} of ${formatCurrency(cap, uiState.currency)}"
                                        } else {
                                            "Spent ${formatCurrency(spent, uiState.currency)}"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (cap > 0L) {
                                    val pct = ((spent.toFloat() / cap.toFloat()) * 100).toInt()
                                    val statusColor = when {
                                        spent > cap -> ExpenseRed
                                        spent >= cap * 0.8f -> WarningAmber
                                        else -> IncomeGreen
                                    }
                                    Text(
                                        text = if (spent > cap) "Over ($pct%)" else "$pct%",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = statusColor
                                    )
                                } else {
                                    Text(
                                        text = "Set cap",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            if (cap > 0L) {
                                BudgetProgressBar(
                                    progress = spent.toFloat() / cap.toFloat(),
                                    height = 6.dp
                                )
                            }
                        }
                        if (idx < orderedCategories.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 68.dp, end = 18.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )
                        }
                    }
                }
            }
        }

        // Appearance & Currency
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
                        text = "Appearance & Currency",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AppThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = uiState.themeMode == mode,
                                onClick = { onSetThemeMode(mode) },
                                label = { Text(mode.label) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AppCurrency.supported.forEach { option ->
                            FilterChip(
                                selected = uiState.currency.code == option.code,
                                onClick = { onSetCurrency(option) },
                                label = { Text("${option.symbol} ${option.code}") }
                            )
                        }
                    }
                }
            }
        }

        // Security & Daily Reminder
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    Text(
                        text = "Security & Reminders",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                    )
                    SettingsSwitchRow(
                        title = "App PIN Lock",
                        subtitle = if (uiState.isPinLockEnabled) "4-digit PIN protects app launch" else "Lock app with a 4-digit PIN",
                        iconRes = R.drawable.ic_lock,
                        checked = uiState.isPinLockEnabled,
                        onCheckedChange = onRequestTogglePinLock
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 18.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    SettingsSwitchRow(
                        title = "Biometric unlock",
                        subtitle = if (uiState.isPinLockEnabled) "Use an enrolled biometric or your app PIN" else "Enable App PIN Lock first",
                        iconRes = R.drawable.ic_lock,
                        checked = uiState.biometricEnabled,
                        onCheckedChange = { if (uiState.isPinLockEnabled) onBiometricChange(it) else onRequestTogglePinLock(true) }
                    )
                    SettingsSwitchRow(
                        title = "Daily Reminder",
                        subtitle = if (uiState.isDailyReminderEnabled) "Local notification every day at 9:00 PM" else "Remind me nightly to log expenses",
                        iconRes = R.drawable.ic_bell,
                        checked = uiState.isDailyReminderEnabled,
                        onCheckedChange = onRequestToggleDailyReminder
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 18.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    SettingsSwitchRow(
                        title = "Auto-detect UPI payments",
                        subtitle = if (uiState.isPaymentDetectEnabled) {
                            "Active · Prompts on PhonePe, GPay, Paytm & bank alerts"
                        } else {
                            "Detect PhonePe / GPay payments offline & ask to log"
                        },
                        iconRes = R.drawable.ic_cat_emi,
                        checked = uiState.isPaymentDetectEnabled,
                        onCheckedChange = onRequestTogglePaymentDetect
                    )
                }
            }
        }

        // Data & Backup Actions
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) {
                        Text(
                            text = "Backup & Data",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "100% offline · Saved locally on this device (no internet permission)",
                            style = MaterialTheme.typography.bodySmall,
                            color = IncomeGreen
                        )
                    }
                    SettingsActionRow(
                        title = "Move data to a new phone",
                        subtitle = "Send a full backup via Quick Share, WhatsApp, Drive, or USB",
                        iconRes = R.drawable.ic_share,
                        onClick = { showMovePhoneDialog = true }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 18.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    SettingsActionRow(
                        title = if (uiState.backupFolderLabel != null) {
                            "Save monthly files (${uiState.backupFolderLabel})"
                        } else {
                            "Monthly backup to folder"
                        },
                        subtitle = "Creates 1 JSON + 1 CSV file per month (survives uninstall)",
                        iconRes = R.drawable.ic_backup,
                        onClick = onSaveMonthlyBackups
                    )
                    if (uiState.backupFolderLabel != null) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 18.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                        SettingsSwitchRow(
                            title = "Auto-update monthly file",
                            subtitle = "Updates current month in ${uiState.backupFolderLabel} after changes",
                            iconRes = R.drawable.ic_check,
                            checked = uiState.isAutoMonthlyBackupEnabled,
                            onCheckedChange = onToggleAutoMonthlyBackup
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 18.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                        SettingsActionRow(
                            title = "Change backup folder",
                            subtitle = "Pick a different folder in File Manager",
                            iconRes = R.drawable.ic_edit,
                            onClick = onPickBackupFolder
                        )
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 18.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    SettingsActionRow(
                        title = "Backup full file (JSON)",
                        subtitle = "Save everything (all months, plans & loans) into 1 file",
                        iconRes = R.drawable.ic_backup,
                        onClick = onBackupJson
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 18.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    SettingsActionRow(
                        title = "Restore from backup",
                        subtitle = "Restore either a full backup or a single monthly file",
                        iconRes = R.drawable.ic_restore,
                        onClick = onRestoreJson
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 18.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    SettingsActionRow(
                        title = "Restore entire backup folder",
                        subtitle = "Import all monthly DailyLedger_*.json files at once",
                        iconRes = R.drawable.ic_restore,
                        onClick = onRestoreFolder
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 18.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    SettingsActionRow(
                        title = "Export CSV",
                        subtitle = "Share your expenses, investments & income as CSV",
                        iconRes = R.drawable.ic_share,
                        enabled = uiState.transactions.isNotEmpty(),
                        onClick = onExportCsv
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 18.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    SettingsActionRow(
                        title = "Privacy policy & permissions",
                        subtitle = "Zero data collection · Daily Ledger v1.0",
                        iconRes = R.drawable.ic_shield,
                        onClick = { showPrivacyDialog = true }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 18.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    if (uiState.canLoadDemo || uiState.hasDemoData) {
                        if (uiState.hasDemoData) {
                            SettingsActionRow(
                                title = "Undo demo entries",
                                subtitle = "Remove unchanged demo entries, plans and budgets",
                                iconRes = R.drawable.ic_delete,
                                onClick = onUndoDemo
                            )
                        } else {
                            SettingsActionRow(
                                title = "Load demo entries",
                                subtitle = "Try sample transactions, plans and budgets",
                                iconRes = R.drawable.ic_nav_insights,
                                onClick = onLoadSampleData
                            )
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 18.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                    }
                    SettingsActionRow(
                        title = "Clear all transactions",
                        subtitle = "Remove entries only (keeps monthly plans, limits & loans)",
                        iconRes = R.drawable.ic_delete,
                        tint = ExpenseRed,
                        enabled = uiState.transactions.isNotEmpty(),
                        onClick = { showClearConfirm = true }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 18.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    val hasAnyData = uiState.transactions.isNotEmpty() ||
                        uiState.plannedItems.isNotEmpty() ||
                        uiState.loans.isNotEmpty() ||
                        uiState.monthlyBudgetMinor > 0L ||
                        uiState.categoryBudgetsMinor.isNotEmpty()
                    SettingsActionRow(
                        title = "Reset all data",
                        subtitle = "Fresh start: remove entries, plans, limits & loans",
                        iconRes = R.drawable.ic_delete,
                        tint = ExpenseRed,
                        enabled = hasAnyData,
                        onClick = { showResetConfirm = true }
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }

    if (showMonthlyBudgetDialog) {
        BudgetAmountDialog(
            title = "Monthly expense limit",
            currency = uiState.currency,
            currentAmountMinor = uiState.monthlyBudgetMinor,
            onDismiss = { showMonthlyBudgetDialog = false },
            onSave = { amountMinor ->
                onSetMonthlyBudget(amountMinor)
                showMonthlyBudgetDialog = false
            }
        )
    }

    editingCategory?.let { category ->
        BudgetAmountDialog(
            title = "${category.label} limit",
            currency = uiState.currency,
            currentAmountMinor = uiState.categoryBudgetsMinor[category] ?: 0L,
            onDismiss = { editingCategory = null },
            onSave = { amountMinor ->
                onSetCategoryBudget(category, amountMinor)
                editingCategory = null
            }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear all transactions?") },
            text = {
                Text("This permanently deletes all ${uiState.transactions.size} saved entries from this device. Your monthly plans stay saved.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearAllData()
                        showClearConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ExpenseRed)
                ) {
                    Text("Clear all")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Reset all data?") },
            text = {
                Text(
                    "This removes everything for a fresh start:\n" +
                        "• ${uiState.transactions.size} transactions\n" +
                        "• ${uiState.plannedItems.size} monthly plans\n" +
                        "• ${uiState.loans.size} loan records\n" +
                        "• Monthly & category limits\n\n" +
                        "Your currency, theme, and saved backup files in File Manager are not deleted."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onResetAllData()
                        showResetConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ExpenseRed)
                ) {
                    Text("Reset all")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showMovePhoneDialog) {
        AlertDialog(
            onDismissRequest = { showMovePhoneDialog = false },
            title = { Text("Move to a new phone") },
            text = {
                Text(
                    "Transfer all your expenses, EMIs, Gold, investments, monthly plans, budgets, and loans offline:\n\n" +
                        "1. On OLD phone: Tap 'Share backup' below and send the .json file to your new phone (Quick Share, WhatsApp to yourself, Google Drive, or USB).\n\n" +
                        "2. On NEW phone: Install Daily Ledger and open Settings → Restore from backup (or Restore entire backup folder if you copied your monthly folder).\n\n" +
                        "3. Pick the file — all your data restores instantly."
                )
            },
            confirmButton = {
                Button(onClick = {
                    showMovePhoneDialog = false
                    onShareFullBackup()
                }) {
                    Text("Share backup")
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        showMovePhoneDialog = false
                        onRestoreFolder()
                    }) {
                        Text("Restore folder")
                    }
                    TextButton(onClick = { showMovePhoneDialog = false }) {
                        Text("Close")
                    }
                }
            }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Privacy Policy · Daily Ledger") },
            text = {
                Text(
                    "Daily Ledger is a 100% offline personal finance app.\n\n" +
                        "• Zero data collection: We do not collect, transmit, sell, or share any personal or financial data.\n" +
                        "• No internet access: This app does not request the INTERNET permission.\n" +
                        "• Microphone (RECORD_AUDIO): Used only when you tap the mic for on-device voice commands.\n" +
                        "• Notifications (POST_NOTIFICATIONS): Used only for optional local daily reminders and payment-add prompts.\n" +
                        "• Notification Access (optional): Reads only PhonePe, Google Pay, Paytm, BHIM, Amazon Pay, and supported bank alerts on-device to prompt you to log expenses. Never leaves your phone.\n" +
                        "• Backups: JSON and CSV exports are saved only to the location you choose.\n\n" +
                        "Version 1.0"
                )
            },
            confirmButton = {
                Button(onClick = { showPrivacyDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    iconRes: Int,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun SettingsActionRow(
    title: String,
    subtitle: String,
    iconRes: Int,
    enabled: Boolean = true,
    tint: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit
) {
    val alpha = if (enabled) 1f else 0.4f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = tint.copy(alpha = alpha),
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha)
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha)
            )
        }
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun BudgetAmountDialog(
    title: String,
    currency: AppCurrency,
    currentAmountMinor: Long,
    onDismiss: () -> Unit,
    onSave: (Long) -> Unit
) {
    var text by remember(currentAmountMinor) {
        mutableStateOf(minorToEditableString(currentAmountMinor))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { input ->
                    val filtered = input.filter { it.isDigit() || it == '.' }
                    if (filtered.count { it == '.' } <= 1) {
                        text = filtered
                    }
                },
                prefix = { Text("${currency.symbol} ") },
                label = { Text("Monthly amount (0 to remove)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(onClick = {
                val parsed = if (text.isBlank() || text.trim() == "0") {
                    0L
                } else {
                    parseAmountToMinor(text) ?: 0L
                }
                onSave(parsed)
            }) {
                Text("Save")
            }
        },
        dismissButton = {
            Row {
                if (currentAmountMinor > 0L) {
                    TextButton(onClick = { onSave(0L) }) {
                        Text("Remove", color = ExpenseRed)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        }
    )
}
