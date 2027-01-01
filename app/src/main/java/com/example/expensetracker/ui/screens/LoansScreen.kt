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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.example.expensetracker.model.ExpenseUiState
import com.example.expensetracker.model.LoanRecord
import com.example.expensetracker.model.formatCurrency
import com.example.expensetracker.model.formatFullDate
import com.example.expensetracker.model.startOfDayMillis
import com.example.expensetracker.ui.components.EmptyStateCard
import com.example.expensetracker.ui.theme.ExpenseRed
import com.example.expensetracker.ui.theme.IncomeGreen
import com.example.expensetracker.ui.theme.WarningAmber

@Composable
fun LoansScreen(
    uiState: ExpenseUiState,
    onAddLoan: () -> Unit,
    onEditLoan: (LoanRecord) -> Unit,
    onMarkPaidBack: (LoanRecord, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var showPaidBack by remember { mutableStateOf(false) }

    // IMPORTANT: Pending loans are NEVER filtered by month or year —
    // the COMPLETE pending list is always shown until marked paid back!
    val pendingLoans = remember(uiState.loans) {
        uiState.loans.filter { !it.isPaidBack }.sortedByDescending { it.lentDateMillis }
    }
    val paidLoans = remember(uiState.loans) {
        uiState.loans.filter { it.isPaidBack }.sortedByDescending { it.paidBackDateMillis ?: it.lentDateMillis }
    }
    val totalPendingMinor = remember(pendingLoans) { pendingLoans.sumOf { it.amountMinor } }
    val totalRecoveredMinor = remember(paidLoans) { paidLoans.sumOf { it.amountMinor } }
    val shownLoans = if (showPaidBack) paidLoans else pendingLoans

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Loans Given",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Always shows all unpaid loans",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Summary Hero Card
        item {
            val gradient = Brush.linearGradient(
                colors = listOf(Color(0xFF9C640C), Color(0xFF6B4208))
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(gradient)
                    .padding(20.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column {
                        Text(
                            text = "Total pending to receive",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                        Text(
                            text = formatCurrency(totalPendingMinor, uiState.currency),
                            style = MaterialTheme.typography.displaySmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "Active loans",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.78f)
                            )
                            Text(
                                text = "${pendingLoans.size}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "Paid back",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.78f)
                            )
                            Text(
                                text = "${formatCurrency(totalRecoveredMinor, uiState.currency)} (${paidLoans.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF8FF5C8)
                            )
                        }
                    }
                }
            }
        }

        // Pending / Paid Back Filter Chips
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !showPaidBack,
                    onClick = { showPaidBack = false },
                    label = { Text("Pending (${pendingLoans.size})") }
                )
                FilterChip(
                    selected = showPaidBack,
                    onClick = { showPaidBack = true },
                    label = { Text("Paid back (${paidLoans.size})") }
                )
            }
        }

        if (shownLoans.isEmpty()) {
            item {
                EmptyStateCard(
                    title = if (!showPaidBack) "No pending loans" else "No repaid loans yet",
                    subtitle = if (!showPaidBack) {
                        "Record money you lend to friends or family. It stays listed here always until you mark it paid back."
                    } else {
                        "Loans you mark as paid back move here for your record."
                    },
                    iconRes = R.drawable.ic_nav_loans,
                    primaryActionLabel = if (!showPaidBack) "Add loan" else null,
                    onPrimaryAction = if (!showPaidBack) onAddLoan else null
                )
            }
        } else {
            items(shownLoans, key = { it.id }) { loan ->
                val todayStart = startOfDayMillis(System.currentTimeMillis())
                val isOverdue = !loan.isPaidBack && loan.dueDateMillis != null &&
                    startOfDayMillis(loan.dueDateMillis) < todayStart

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onEditLoan(loan) }
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(
                                        (if (loan.isPaidBack) IncomeGreen else WarningAmber).copy(alpha = 0.16f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = loan.borrowerName.take(1).uppercase(),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (loan.isPaidBack) IncomeGreen else WarningAmber
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = loan.borrowerName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Lent ${formatFullDate(loan.lentDateMillis).substringAfter(", ")} · ${loan.paymentMethod.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = formatCurrency(loan.amountMinor, uiState.currency),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (loan.isPaidBack) IncomeGreen else MaterialTheme.colorScheme.onSurface
                            )
                        }

                        if (loan.note.isNotBlank() || loan.dueDateMillis != null || loan.isPaidBack) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    if (loan.note.isNotBlank()) {
                                        Text(
                                            text = loan.note,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (loan.isPaidBack && loan.paidBackDateMillis != null) {
                                        Text(
                                            text = "Paid back on ${formatFullDate(loan.paidBackDateMillis).substringAfter(", ")}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = IncomeGreen
                                        )
                                    } else if (loan.dueDateMillis != null) {
                                        Text(
                                            text = if (isOverdue) {
                                                "Overdue (was due ${formatFullDate(loan.dueDateMillis).substringAfter(", ")})"
                                            } else {
                                                "Due ${formatFullDate(loan.dueDateMillis).substringAfter(", ")}"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (isOverdue) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (isOverdue) ExpenseRed else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                if (!loan.isPaidBack) {
                                    FilledTonalButton(
                                        onClick = { onMarkPaidBack(loan, true) },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = IncomeGreen.copy(alpha = 0.16f),
                                            contentColor = IncomeGreen
                                        )
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_check),
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text("Mark paid", style = MaterialTheme.typography.labelMedium)
                                    }
                                } else {
                                    TextButton(
                                        onClick = { onMarkPaidBack(loan, false) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                    ) {
                                        Text("Reopen", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                FilledTonalButton(
                                    onClick = { onMarkPaidBack(loan, true) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = IncomeGreen.copy(alpha = 0.16f),
                                        contentColor = IncomeGreen
                                    )
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_check),
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("Mark paid", style = MaterialTheme.typography.labelMedium)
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
